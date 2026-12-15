package com.zyro.app

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.Rect
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityNodeInfo
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.atomic.AtomicBoolean
import org.json.JSONArray
import org.json.JSONObject

/**
 * Turns a spoken request into actions on the phone.
 * Runs a small JSON loop with the Gemini model: look at the screen (or do a
 * direct action), do one thing, look again, and reply when finished.
 */
class Agent(
    private val hands: Hands,
    private val askModel: (systemPrompt: String, userPrompt: String) -> String
) {
    private val pool = Executors.newCachedThreadPool()
    private val main = Handler(Looper.getMainLooper())
    private val running = AtomicBoolean(false)
    @Volatile private var currentTask: Future<*>? = null
    @Volatile var onSpeak: ((String) -> Unit)? = null
    @Volatile var onStatus: ((String) -> Unit)? = null
    @Volatile var onStep: ((step: Int, maxSteps: Int, actionSummary: String) -> Unit)? = null
    @Volatile var onAppOpened: ((appName: String, packageName: String) -> Unit)? = null
    @Volatile var onAskConfirm: ((prompt: String, onDecision: (Boolean) -> Unit) -> Unit)? = null
    @Volatile var onDone: ((summary: String, ok: Boolean) -> Unit)? = null
    private val confirmLock = Object()
    @Volatile private var pendingConfirmDecision: Boolean? = null

    fun supplyConfirmation(yes: Boolean) {
        synchronized(confirmLock) {
            pendingConfirmDecision = yes
            confirmLock.notifyAll()
        }
    }

    private fun awaitConfirmation(prompt: String): Boolean {
        val cb = onAskConfirm ?: return false
        synchronized(confirmLock) { pendingConfirmDecision = null }
        main.post {
            cb(prompt) { decided ->
                synchronized(confirmLock) {
                    pendingConfirmDecision = decided
                    confirmLock.notifyAll()
                }
            }
        }
        val deadline = System.currentTimeMillis() + 25_000L
        synchronized(confirmLock) {
            while (pendingConfirmDecision == null && System.currentTimeMillis() < deadline) {
                val rem = (deadline - System.currentTimeMillis()).coerceAtLeast(50L)
                confirmLock.wait(rem)
            }
            val ans = pendingConfirmDecision ?: false
            pendingConfirmDecision = null
            return ans
        }
    }

    private val systemPrompt = """
You are Zyro, an AI friend controlling this Android phone for the user.
Reply with ONLY one JSON object per turn - no markdown fences, no extra text.

Actions:
- {"action":"open_app","app":"<name>"}
- {"action":"tap","x":123,"y":456} - or {"action":"tap","element":"<text>"} to tap a visible item by text/label
- {"action":"type","text":"<what to type>","submit":false} - types into the focused box (or first text box); set submit:true to press enter/search after typing
- {"action":"scroll","direction":"down"} - direction: "up" or "down"
- {"action":"press","button":"<name>"} - back, home, recents, notifications, quick_settings, lock_screen, screenshot, power_menu, enter
- {"action":"swipe","x1":100,"y1":800,"x2":100,"y2":200,"duration_ms":300}
- {"action":"volume","level":"up"} - up, down, or max
- {"action":"torch","on":true}
- {"action":"brightness","level":80} - 0..100, or {"action":"brightness","delta":20} for relative change
- {"action":"settings","page":"wifi"} - wifi, bluetooth, airplane, location, display, sound, battery, apps, hotspot
- {"action":"call","contact":"<name or number>"} - calls a contact or number
- {"action":"web_search","query":"<search text>"}
- {"action":"open_uri","uri":"<http/https/tel/sms/mailto/geo/whatsapp link>"}
- {"action":"alarm","hour":7,"minute":30,"label":""} - 24-hour time
- {"action":"timer","seconds":300,"label":""}
- {"action":"ask_user","question":"<short question>"} - when something is unclear or missing
- {"action":"done","message":"<short reply in the user's language>"} - when the task is finished

Guidelines:
- Match the user's language in "done" and "ask_user" (Hindi, Hinglish, or English).
- You do NOT have a built-in list of commands: combine these actions to handle any request.
- Always read the screen carefully before tapping or typing. If a needed button or item isn't visible yet, scroll or press back.
- Never type passwords, PINs, or payment details, and never complete a money transfer, payment, order placement, or message/email send unless the user clearly asked and confirmed.
- Keep "done" messages brief, natural, and helpful.
""".trim()

    fun isBusy(): Boolean = running.get()

    fun cancel() {
        currentTask?.cancel(true)
        running.set(false)
    }

    fun run(goal: String) {
        val clean = goal.trim()
        if (clean.isEmpty()) return
        currentTask?.cancel(true)
        currentTask = pool.submit {
            running.set(true)
            try {
                executeGoal(clean)
            } catch (_: InterruptedException) {
                main.post { onDone?.invoke("Cancelled.", false) }
            } catch (e: Exception) {
                main.post { onDone?.invoke("Something went wrong: ${e.message ?: "error"}", false) }
            } finally {
                running.set(false)
            }
        }
    }

    private fun speak(text: String) {
        val t = text.trim()
        if (t.isNotEmpty()) main.post { onSpeak?.invoke(t) }
    }

    private fun status(text: String) {
        main.post { onStatus?.invoke(text) }
    }

    private fun step(i: Int, max: Int, summary: String) {
        main.post { onStep?.invoke(i, max, summary) }
    }

    private fun finish(message: String, ok: Boolean) {
        val t = message.trim().ifEmpty { if (ok) "Done." else "Couldn't finish that." }
        main.post {
            onSpeak?.invoke(t)
            onDone?.invoke(t, ok)
        }
    }

    private fun isHindi(s: String): Boolean = s.any { it in '\u0900'..'\u097F' }

    private val sensitivePlaybookPackages: Set<String> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        AppPlaybook.apps
            .filter { it.category.equals("Payments", true) || it.category.equals("Banking", true) }
            .map { it.packageName }
            .toSet()
    }

    private val BLOCKED_PKGS = setOf(
        "com.phonepe.app", "com.google.android.apps.nbu.paisa.user", "net.one97.paytm",
        "in.org.npci.upiapp", "com.sbi.lotusintouch", "com.snapwork.hdfc",
        "com.csam.icici.bank.imobile", "com.axis.mobile", "com.msf.kbank.mobile",
        "com.dreamplug.androidapp", "com.freecharge.android", "com.mobikwik_new",
        "com.naviapp", "money.super.app", "com.fampay.in", "money.jupiter.android",
        "com.epifi.paisa", "indwin.c3.shareapp", "com.uli.pnb", "com.bankofbaroda.mconnect",
        "com.canarabank.mobility", "com.unionbank.ecommerce.mobile.android",
        "com.indus.indusmobile", "com.idfcfirstbank.mobile", "com.yesbank.mobile.android",
        "com.IndianBank.IndOASIS", "com.au.bank"
    ) + sensitivePlaybookPackages

    private val PAY_WORDS = setOf(
        "pay", "send money", "transfer", "buy now", "place order", "checkout", "confirm payment",
        "payment", "upi", "pin", "mpin", "otp", "password", "passcode",
        "पैसे भेजो", "पेमेंट", "भुगतान", "पिन", "ओटीपी", "पासवर्ड", "खरीदो", "ऑर्डर करो"
    )

    private val SEND_WORDS = listOf(
        "send", "post", "tweet", "publish", "submit", "share", "reply", "comment",
        "भेज", "भेजो", "पोस्ट", "कमेंट", "रिप्लाई", "शेयर"
    )

    private fun hasSendIntent(g: String): Boolean {
        val l = g.lowercase(Locale.ROOT)
        return SEND_WORDS.any { w -> l.contains(w) }
    }

    private fun isFinalSendOrPayLabel(lbl: String, goal: String): Boolean {
        val l = lbl.lowercase(Locale.ROOT).trim()
        if (l.isEmpty()) return false
        if (PAY_WORDS.any { l.contains(it) }) return true
        if (l in setOf("send", "post", "tweet", "publish", "submit", "place order", "buy now", "pay now", "भेजें", "भेजो", "पोस्ट करें")) {
            return !hasSendIntent(goal)
        }
        return false
    }

    private fun isPaymentGoal(g: String): Boolean {
        val l = g.lowercase(Locale.ROOT)
        return PAY_WORDS.any { l.contains(it) }
    }

    private fun norm(s: String): String =
        Normalizer.normalize(s.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace("\u093C", "")
            .replace(Regex("[^\\p{L}\\p{N}]+"), "")

    private fun runInstant(goal: String): String? {
        val t = goal.trim()
        val l = t.lowercase(Locale.ROOT)
        val hi = isHindi(t)
        val n = norm(t)

        val isOpen = l.startsWith("open ") || l.startsWith("launch ") || l.startsWith("start ") ||
            t.startsWith("खोलो ") || t.startsWith("खोल ") || t.startsWith("ओपन ") || t.startsWith("स्टार्ट ")
        val hasActionTail = Regex("\\b(search|find|play|watch|scroll|like|comment|message|dm|chat|call|send|book|order|check|set)\\b", RegexOption.IGNORE_CASE).containsMatchIn(l) ||
            Regex("(सर्च|खोजो|चलाओ|देखो|स्क्रॉल|लाइक|कमेंट|मैसेज|चैट|कॉल|भेजो|बुक|ऑर्डर|चेक)").containsMatchIn(t)
        if (isOpen && !hasActionTail) {
            val rawName = t
                .removePrefix("open ").removePrefix("launch ").removePrefix("start ")
                .removePrefix("खोलो ").removePrefix("खोल ").removePrefix("ओपन ").removePrefix("स्टार्ट ")
                .removeSuffix(" app").removeSuffix(" ऐप").trim()
            if (rawName.isNotEmpty()) {
                val matchedPlaybook = AppPlaybook.findApp(rawName)
                val pkg = matchedPlaybook?.packageName ?: ""
                if (pkg in BLOCKED_PKGS) {
                    return if (hi) "सुरक्षा के कारण मैं पेमेंट या बैंकिंग ऐप सीधे नहीं खोल सकता।"
                    else "I can't open payment or banking apps for your safety."
                }
                val res = hands.openApp(rawName)
                if (!res.startsWith("No installed app") && !res.startsWith("No app name")) {
                    val display = matchedPlaybook?.name ?: rawName
                    main.post { onAppOpened?.invoke(display, pkg) }
                    return if (hi) "$display खोल दिया।" else "Opened $display."
                }
            }
        }

        val ytMatch = Regex("^(?:search|play|find|watch)\\s+(.+?)\\s+(?:on|in)\\s+(?:youtube|yt)$", RegexOption.IGNORE_CASE).find(t)
            ?: Regex("^(.+?)\\s+(?:youtube|yt)\\s*(?:par|pe|mein|me)?\\s*(?:search|chalao|chala|dikhao|play)?$", RegexOption.IGNORE_CASE).find(t)
            ?: Regex("^(?:यूट्यूब|यूटयूब|यूटूब)\\s*(?:पर|पे|में)?\\s*(.+?)\\s*(?:सर्च|चलाओ|दिखाओ|खोजो)?$").find(t)
        if (ytMatch != null) {
            val q = ytMatch.groupValues[1].trim()
            if (q.isNotEmpty() && q.length <= 80 && !q.equals("youtube", true) && !q.equals("yt", true)) {
                val e = Uri.encode(q)
                hands.openUri("https://www.youtube.com/results?search_query=$e")
                return if (hi) "यूट्यूब पर $q ढूंढ रहा हूँ।" else "Searching YouTube for $q."
            }
        }

        if (n in setOf("volumeup", "increasevolume", "louder", "आवाजबढ़ाओ", "वॉल्यूमबढ़ाओ", "आवाजतेजकरो")) {
            hands.volume("up")
            return if (hi) "आवाज बढ़ा दी।" else "Volume up."
        }
        if (n in setOf("volumedown", "decreasevolume", "lowervolume", "आवाजकमकरो", "वॉल्यूमकमकरो")) {
            hands.volume("down")
            return if (hi) "आवाज कम कर दी।" else "Volume down."
        }
        if (n in setOf("maxvolume", "fullvolume", "volume100", "फुलआवाज", "पूरीआवाज")) {
            hands.volume("max")
            return if (hi) "आवाज फुल कर दी।" else "Volume maxed."
        }
        if (n in setOf("torchon", "flashlighton", "turnontorch", "turnonflashlight", "टॉर्चऑनकरो", "टॉर्चजलाओ", "फ्लैशलाइटऑनकरो")) {
            hands.torch(true)
            return if (hi) "टॉर्च चालू कर दी।" else "Torch on."
        }
        if (n in setOf("torchoff", "flashlightoff", "turnofftorch", "turnoffflashlight", "टॉर्चबंदकरो", "टॉर्चबुझाओ", "फ्लैशलाइटबंदकरो")) {
            hands.torch(false)
            return if (hi) "टॉर्च बंद कर दी।" else "Torch off."
        }
        if (n in setOf("goback", "back", "पीछेजाओ", "बैककरो")) {
            hands.press("back")
            return if (hi) "पीछे आ गए।" else "Went back."
        }
        if (n in setOf("gohome", "home", "homescreen", "होमपरजाओ", "होमस्क्रीन")) {
            hands.press("home")
            return if (hi) "होम स्क्रीन पर आ गए।" else "Went home."
        }
        if (n in setOf("takescreenshot", "screenshot", "स्क्रीनशॉटलो", "स्क्रीनशॉट")) {
            hands.press("screenshot")
            return if (hi) "स्क्रीनशॉट ले लिया।" else "Screenshot taken."
        }
        val bNum = Regex("(?:brightness|ब्राइटनेस)\\s*(?:to|at|करो|रखो)?\\s*(\\d{1,3})\\s*%?").find(l)
        if (bNum != null) {
            val v = bNum.groupValues[1].toInt().coerceIn(0, 100)
            hands.brightness(v)
            return if (hi) "ब्राइटनेस $v\% कर दी।" else "Brightness $v%."
        }
        if (n in setOf("increasebrightness", "brighter", "ब्राइटनेसपढ़ाओ", "ब्राइटनेसतेजकरो", "ब्राइटनेसज्यादाकरो")) {
            hands.brightness(null, +20)
            return if (hi) "ब्राइटनेस बढ़ा दी।" else "Brightness up."
        }
        if (n in setOf("decreasebrightness", "dimmer", "ब्राइटनेसकमकरो")) {
            hands.brightness(null, -20)
            return if (hi) "ब्राइटनेस कम कर दी।" else "Brightness down."
        }
        val alarmM = Regex("(?:set\\s+(?:an?\\s+)?alarm|अलार्म\\s*(?:लगाओ|सेट\\s*करो))\\s*(?:for|at|का|को)?\\s*(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm|सुबह|शाम|रात)?", RegexOption.IGNORE_CASE).find(t)
        if (alarmM != null) {
            var h = alarmM.groupValues[1].toInt()
            val min = alarmM.groupValues[2].ifEmpty { "0" }.toInt()
            val mer = alarmM.groupValues[3].lowercase(Locale.ROOT)
            if ((mer == "pm" || mer == "शाम" || mer == "रात") && h in 1..11) h += 12
            if ((mer == "am" || mer == "सुबह") && h == 12) h = 0
            if (h in 0..23 && min in 0..59) {
                hands.setAlarm(h, min, "")
                return if (hi) "%02d:%02d का अलार्म लगा दिया।".format(h, min) else "Alarm set for %02d:%02d.".format(h, min)
            }
        }
        val timerM = Regex("(?:set\\s+(?:a\\s+)?timer|टाइमर\\s*(?:लगाओ|सेट\\s*करो))\\s*(?:for|of|का|को)?\\s*(\\d+)\\s*(seconds?|secs?|sec|s|minutes?|mins?|min|m|hours?|hrs?|hr|h|सेकंड|मिनट|घंटे|घंटा)", RegexOption.IGNORE_CASE).find(t)
        if (timerM != null) {
            val amt = timerM.groupValues[1].toInt()
            val unit = timerM.groupValues[2].lowercase(Locale.ROOT)
            val secs = when {
                unit.startsWith("h") || unit.startsWith("घंट") -> amt * 3600
                unit.startsWith("m") || unit.startsWith("मिन") -> amt * 60
                else -> amt
            }
            if (secs in 1..86400) {
                hands.setTimer(secs, "")
                return if (hi) "$amt$unit का टाइमर शुरू कर दिया।" else "Timer set for $amt$unit."
            }
        }
        return null
    }

    private fun executeGoal(goal: String) {
        val instant = runInstant(goal)
        if (instant != null) {
            step(1, 1, instant)
            finish(instant, true)
            return
        }

        val detectedApp = AppPlaybook.detectAppFromCommand(goal)
        if (detectedApp != null) {
            main.post { onAppOpened?.invoke(detectedApp.name, detectedApp.packageName) }
        }
        val playbookCtx = AppPlaybook.buildContextForCommand(goal)
        val atlasCtx = AppAtlas.hintFor(goal)
        val memCtx = AppContextMemory.contextFor(hands.appContext, goal)
        val combinedHints = listOf(playbookCtx, atlasCtx, memCtx).filter { it.isNotBlank() }.joinToString("\n\n")

        val maxSteps = 12
        val history = ArrayList<String>()
        var lastScreen = ""
        var lastGoal = goal

        for (i in 1..maxSteps) {
            if (Thread.currentThread().isInterrupted) return
            status("Looking at screen… ($i/$maxSteps)")
            val screen = hands.readScreen()
            lastScreen = screen
            val activePkg = screen.lineSequence().firstOrNull()?.removePrefix("App: ")?.trim() ?: ""

            val skillRes = AutonomousSkills.tryHandle(hands, lastGoal, screen, history)
            if (skillRes != null) {
                history.add("Step $i [skill]:${skillRes.summary}")
                step(i, maxSteps, skillRes.summary)
                if (skillRes.done) {
                    AppContextMemory.recordSuccess(hands.appContext, activePkg, lastGoal, skillRes.summary)
                    finish(skillRes.reply ?: skillRes.summary, true)
                    return
                }
                Thread.sleep(550)
                continue
            }

            val prompt = buildString {
                append("User request: ").append(lastGoal).append('\n')
                if (combinedHints.isNotBlank()) {
                    append('\n').append(combinedHints).append('\n')
                }
                if (history.isNotEmpty()) {
                    append("\nWhat you have done so far:\n")
                    for (h in history.takeLast(6)) append("- ").append(h).append('\n')
                }
                append("\nCurrent screen:\n").append(screen)
            }

            status("Thinking… ($i/$maxSteps)")
            val raw = askModel(systemPrompt, prompt)
            val obj = parseAction(raw)
            if (obj == null) {
                history.add("Model returned invalid JSON: ${raw.take(120)}")
                if (i == maxSteps) {
                    finish("I had trouble deciding the next step.", false)
                    return
                }
                continue
            }

            val act = obj.optString("action", "").lowercase(Locale.ROOT).trim()
            if (act == "done") {
                val msg = obj.optString("message", "").ifBlank { "Done." }
                AppContextMemory.recordSuccess(hands.appContext, activePkg, lastGoal, msg)
                step(i, maxSteps, "Done")
                finish(msg, true)
                return
            }

            if (act == "ask_user") {
                val q = obj.optString("question", "").ifBlank { "Could you clarify?" }
                step(i, maxSteps, "Asked: $q")
                speak(q)
                if (onAskConfirm != null) {
                    val ok = awaitConfirmation(q)
                    if (ok) {
                        lastGoal = "$lastGoal (User confirmed: yes)"
                        history.add("User confirmed: yes")
                        continue
                    } else {
                        finish("Okay, stopped.", false)
                        return
                    }
                }
                finish(q, true)
                return
            }

            if (act == "open_app") {
                val appName = obj.optString("app", "").trim()
                val pb = AppPlaybook.findApp(appName)
                val pkg = pb?.packageName ?: ""
                if (pkg in BLOCKED_PKGS || isPaymentGoal(lastGoal)) {
                    finish(
                        if (isHindi(lastGoal)) "सुरक्षा के कारण मैं पेमेंट या बैंकिंग ऐप पर आगे नहीं बढ़ सकता।"
                        else "I can't proceed in payment or banking apps for your safety.",
                        false
                    )
                    return
                }
            }

            if (act == "tap") {
                val el = obj.optString("element", "").trim()
                if (el.isNotEmpty() && isFinalSendOrPayLabel(el, lastGoal)) {
                    val ok = if (onAskConfirm != null) awaitConfirmation("Confirm \"$el\"?") else false
                    if (!ok) {
                        finish("Stopped before \"$el\" – please confirm if you want me to proceed.", false)
                        return
                    }
                }
            }

            status("Doing $act… ($i/$maxSteps)")
            val result = perform(obj)
            history.add("Step $i: $act ->$result")
            step(i, maxSteps, "$act:$result")
            Thread.sleep(650)
        }

        val fallback = summarizeFromScreen(lastScreen, lastGoal)
        finish(fallback, fallback.isNotBlank())
    }

    private fun summarizeFromScreen(screen: String, goal: String): String {
        val hi = isHindi(goal)
        val lines = screen.lines().drop(1)
            .mapNotNull { Regex("\"([^\"]+)\"").find(it)?.groupValues?.get(1) }
            .map { it.split(" | ").first().trim() }
            .filter { it.length in 2..60 && !it.startsWith("http") }
            .distinct()
            .take(5)
        if (lines.isEmpty()) return if (hi) "स्क्रीन पर जानकारी नहीं मिल सकी।" else "Couldn't read the result on screen."
        return if (hi) "स्क्रीन पर यह दिखा: ${lines.joinToString(", ")}。" else "On screen: ${lines.joinToString(", ")}."
    }

    private fun perform(o: JSONObject): String = when (o.optString("action", "").lowercase(Locale.ROOT).trim()) {
        "open_app" -> {
            val appName = o.optString("app", "")
            val pb = AppPlaybook.findApp(appName)
            val res = hands.openApp(appName)
            if (!res.startsWith("No installed app") && !res.startsWith("No app name")) {
                main.post { onAppOpened?.invoke(pb?.name ?: appName, pb?.packageName ?: "") }
            }
            res
        }
        "tap" -> {
            val el = o.optString("element", "").trim()
            if (el.isNotEmpty()) {
                findElementCenter(el)?.let { (x, y) -> hands.tap(x, y) } ?: hands.click(el)
            } else {
                val x = o.optInt("x", -1)
                val y = o.optInt("y", -1)
                if (x < 0 || y < 0) "Missing tap coordinates." else hands.tap(x, y)
            }
        }
        "type" -> {
            val txt = o.optString("text", "")
            val tRes = hands.typeText(txt)
            if (o.optBoolean("submit", false) && tRes == "Typed.") {
                Thread.sleep(250)
                hands.press("enter")
            }
            tRes
        }
        "scroll" -> hands.scroll(!o.optString("direction", "down").equals("up", true))
        "press" -> hands.press(o.optString("button", ""))
        "swipe" -> hands.swipe(
            o.optInt("x1", -1), o.optInt("y1", -1),
            o.optInt("x2", -1), o.optInt("y2", -1),
            o.optInt("duration_ms", 300)
        )
        "volume" -> hands.volume(o.optString("level", "up"))
        "torch" -> hands.torch(o.optBoolean("on", true))
        "brightness" -> {
            val lvl = if (o.has("level") && !o.isNull("level")) o.optInt("level") else null
            hands.brightness(lvl, o.optInt("delta", 0))
        }
        "settings" -> hands.openSettings(o.optString("page", ""))
        "call" -> {
            val raw = o.optString("contact", "").trim()
            val digits = raw.filter { it.isDigit() || it == '+' }
            if (digits.length >= 3 && digits.count { it.isDigit() } >= 3) {
                hands.callNumber(digits)
            } else {
                val match = hands.findContact(raw)
                if (match != null) hands.callNumber(match.second)
                else "No contact named \"$raw\"."
            }
        }
        "web_search" -> hands.webSearch(o.optString("query", ""))
        "open_uri" -> hands.openUri(o.optString("uri", ""))
        "alarm" -> hands.setAlarm(o.optInt("hour", -1), o.optInt("minute", 0), o.optString("label", ""))
        "timer" -> hands.setTimer(o.optInt("seconds", 0), o.optString("label", ""))
        else -> "Unknown action."
    }

    private fun findElementCenter(query: String): Pair<Int, Int>? {
        val svc = hands.service ?: return null
        val root = svc.rootInActiveWindow ?: return null
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) return null
        var best: Pair<Int, Int>? = null
        var bestScore = -1

        fun walk(n: AccessibilityNodeInfo, depth: Int) {
            if (depth > 30) return
            if (n.isVisibleToUser) {
                val txt = (n.text?.toString() ?: "").trim().lowercase(Locale.ROOT)
                val desc = (n.contentDescription?.toString() ?: "").trim().lowercase(Locale.ROOT)
                val score = when {
                    txt == q || desc == q -> 100
                    txt.startsWith(q) || desc.startsWith(q) -> 80
                    txt.contains(q) || desc.contains(q) -> 60
                    else -> -1
                }
                if (score > bestScore) {
                    var target: AccessibilityNodeInfo? = n
                    while (target != null && !target.isClickable && !target.isEditable) {
                        target = target.parent
                    }
                    val r = Rect()
                    (target ?: n).getBoundsInScreen(r)
                    if (r.width() > 0 && r.height() > 0) {
                        bestScore = score
                        best = r.centerX() to r.centerY()
                    }
                }
            }
            for (i in 0 until n.childCount) {
                val c = n.getChild(i) ?: continue
                walk(c, depth + 1)
            }
        }

        walk(root, 0)
        return best
    }

    private fun parseAction(raw: String): JSONObject? {
        val s = raw.trim()
        val unfenced = s.removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        try {
            return JSONObject(unfenced)
        } catch (_: Exception) { }
        val start = unfenced.indexOf('{')
        if (start < 0) return null
        var depth = 0
        var inString = false
        var escaped = false
        for (idx in start until unfenced.length) {
            val ch = unfenced[idx]
            if (escaped) {
                escaped = false
                continue
            }
            if (ch == '\\' && inString) {
                escaped = true
                continue
            }
            if (ch == '"') {
                inString = !inString
                continue
            }
            if (!inString) {
                if (ch == '{') depth++
                else if (ch == '}') {
                    depth--
                    if (depth == 0) {
                        return try {
                            JSONObject(unfenced.substring(start, idx + 1))
                        } catch (_: Exception) {
                            null
                        }
                    }
                }
            }
        }
        return null
    }
}