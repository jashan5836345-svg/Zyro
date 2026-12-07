package com.zyro.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

object Agent {

    private var appCtx: Context? = null

    @Volatile var running = false
        private set
    @Volatile private var cancelled = false
    val wasCancelled: Boolean get() = cancelled
    @Volatile var lastSay = ""
    @Volatile private var awaiting: String? = null
    @Volatile private var answer: Boolean? = null
    @Volatile private var userReply: String? = null
    @Volatile private var task = ""
    @Volatile private var planText = ""
    @Volatile private var progress = ""
    @Volatile private var currentPkg = ""
    @Volatile private var outcomeRecorded = false

    private val actionHistory = ArrayDeque<String>()

    private class El(
        val id: Int,
        val node: AccessibilityNodeInfo,
        val label: String,
        val r: Rect,
        val clickable: Boolean,
        val editable: Boolean
    )

    internal val BLOCKED_PKGS = listOf(
        "com.google.android.apps.nbu.paisa.user", "com.phonepe.app", "net.one97.paytm", "in.org.npci.upiapp",
        "com.sbi.upi", "com.csam.icici.bank.imobile", "com.snapwork.hdfc", "com.axis.mobile", "com.dreamplug.androidapp",
        "com.freecharge.android", "com.amazon.mShop.android.shopping.pay", "com.android.settings", "com.android.packageinstaller",
        "com.google.android.packageinstaller", "com.android.vending"
    )

    private val RISKY = listOf(
        "pay", "place order", "order now", "buy", "purchase", "checkout", "send", "delete", "remove",
        "transfer", "book", "subscribe", "continue to pay", "upi", "tweet", "uninstall", "factory",
        "भुगतान", "पेमेंट", "ऑर्डर", "खरीद", "भेज", "हटा", "डिलीट", "बुक"
    )

    fun init(ctx: Context) {
        appCtx = ctx.applicationContext
        AppContextMemory.init(ctx.applicationContext)
        WorkflowMemory.init(ctx.applicationContext)
        SelfHealingMemory.init(ctx.applicationContext)
        GoalAndSafetyMemory.init(ctx.applicationContext)
        AutonomousSkills.warmUp(ctx.applicationContext)
    }

    fun warmUp(ctx: Context? = null) {
        if (ctx != null) {
            appCtx = ctx.applicationContext
            AppContextMemory.warmUp(ctx.applicationContext)
            WorkflowMemory.warmUp(ctx.applicationContext)
            SelfHealingMemory.warmUp(ctx.applicationContext)
            GoalAndSafetyMemory.warmUp(ctx.applicationContext)
            AutonomousSkills.warmUp(ctx.applicationContext)
        } else {
            AppContextMemory.warmUp()
            WorkflowMemory.warmUp()
            SelfHealingMemory.warmUp()
            GoalAndSafetyMemory.warmUp()
            AutonomousSkills.warmUp()
        }
    }

    private fun low(x: String) = x.lowercase(Locale.ROOT)

    private val APPS = listOf(
        "zomato", "swiggy", "blinkit", "zepto", "instamart", "amazon", "flipkart", "myntra", "meesho", "uber", "ola", "rapido",
        "irctc", "makemytrip", "redbus", "bookmyshow", "youtube", "instagram", "spotify", "maps", "netflix", "hotstar", "jiohotstar", "jio hotstar", "gmail", "prime video", "sonyliv", "zee5", "whatsapp", "telegram",
        "जोमैटो", "ज़ोमैटो", "स्विगी", "ब्लिंकिट", "ज़ेप्टो", "अमेज़न", "अमेजन", "फ्लिपकार्ट", "मिंत्रा", "उबर", "ओला", "रैपिडो"
    )
    private val ACTS = listOf(
        "order", "book", "buy", "search", "download", "install", "ऑर्डर", "बुक", "खरीद", "मंगा", "मँगा", "मंगवा", "ढूंढ", "खोज",
        "mangwa", "manga", "kharid", "dhundh", "khoj", "add to cart", "cart"
    )
    private val ACTS2 = listOf("chalu", "चालू", "chala", "चला", "laga", "लगा", "play", "login", "log in", "लॉगिन", "dekh", "देख", "match", "मैच", "sign in")
    private val TRIGGERS = listOf(
        "agent", "एजेंट", "jarvis", "जार्विस", "autopilot", "ऑटोपायलट", "khud kar", "खुद कर", "apne aap kar", "अपने आप कर", "mere liye kar", "मेरे लिए कर"
    )

    fun detectAppFromCommand(command: String): String? {
        val q = low(command)
        return APPS.firstOrNull { app -> q.contains(low(app)) }
    }

    fun handle(hands: Hands, t: String, words: List<String>, raw: String): String? {
        val ctx = appCtx ?: return null
        val rl = low(raw)
        if (running && (rl.contains("agent status") || rl.contains("kya kar rahe") || rl.contains("क्या कर रहे"))) {
            return "मैं अभी आपका काम कर रहा हूँ: $task"
        }
        if (listOf("zyro check", "health check", "ज़ीरो चेक", "जीरो चेक", "सब चेक", "sab check", "self check", "diagnos").any { rl.contains(it) }) {
            return Health.run(ctx, hands)
        }
        if (listOf("vision", "विज़न", "विजन").any { rl.contains(it) }) {
            if (listOf("band", "बंद", "off", "stop").any { rl.contains(it) }) return Vision.stop(ctx)
            if (listOf("chalu", "चालू", "on", "start", "shuru", "शुरू").any { rl.contains(it) }) return Vision.ask(ctx)
        }
        if (AutonomousSkills.isNewsBriefingCommand(rl)) {
            return AutonomousSkills.runNewsBriefing(ctx, raw)
        }
        val tn = Local.strip(rl)
        val explicit = TRIGGERS.any { tn.contains(Local.strip(it)) }
        val skillTrigger = AutonomousSkills.isAutonomousSkillCommand(rl)
        val smart = !explicit && APPS.any { tn.contains(Local.strip(it)) } && ACTS.any { tn.contains(Local.strip(it)) } &&
            (rl.contains(" par ") || rl.contains(" पर ") || rl.contains(" me ") || rl.contains(" में ") || rl.contains(" on ") || rl.contains(" se ") || rl.contains(" से "))
        val heavy = !explicit && !smart && APPS.any { tn.contains(Local.strip(it)) } && ACTS2.any { tn.contains(Local.strip(it)) } &&
            (tn.contains(Local.strip("login")) || tn.contains(Local.strip("लॉगिन")) || tn.contains(Local.strip("karke")) || tn.contains(Local.strip("करके")) || raw.trim().split(Regex("\\s+")).size >= 6)
        val connectors = listOf("phir", "फिर", "uske baad", "उसके बाद", "then", "jakar", "जाकर", "jaakar", "karke", "करके")
        val multi = !explicit && !smart && raw.trim().split(Regex("\\s+")).size >= 9 &&
            connectors.any { tn.contains(Local.strip(it)) } &&
            listOf("open", "kholo", "खोल", "baat", "बात", "upload", "bhej", "भेज", "search", "ढूंढ", "download", "लिख", "likh").any { tn.contains(Local.strip(it)) }
        if (!explicit && !skillTrigger && !smart && !multi && !heavy) return null
        if (running) {
            cancel()
            var w = 0
            while (running && w < 20) {
                Thread.sleep(75)
                w++
            }
            if (running) return "मैं पहले से एक काम कर रहा हूँ। उसे रोकना हो तो बोलो रुको।"
        }
        var job = raw.trim()
        for (tr in TRIGGERS) {
            val i = low(job).indexOf(tr)
            if (i >= 0) {
                job = (job.substring(0, i) + " " + job.substring(i + tr.length)).trim()
                break
            }
        }
        job = job.trim(' ', ',', ':', '.')
        if (job.length < 4) return "बताओ क्या करना है? जैसे: जार्विस, ज़ोमैटो पर दो बिरयानी ऑर्डर करो।"
        return start(ctx, hands, job)
    }

    private val YES = listOf("haan", "han", "yes", "ha", "ji", "ok", "okay", "kar do", "karo", "हाँ", "हां", "हा", "जी", "ठीक", "ओके", "कर दो", "करो", "confirm", "कन्फर्म")
    private val NO = listOf("nahi", "nahin", "no", "mat", "ruko", "ruk", "stop", "cancel", "band", "नहीं", "मत", "रुको", "रुक", "बंद", "कैंसिल", "छोड़")

    fun handlePending(t: String, words: List<String>): String? {
        if (!running) return null
        val ws = words.map { Local.strip(it) }
        val no = NO.any { ws.contains(Local.strip(it)) }
        val yes = YES.any { ws.contains(Local.strip(it)) }
        if (awaiting != null) {
            if (no && !yes) {
                answer = false
                return "ठीक है, रोक दिया।"
            }
            if (yes) {
                answer = true
                return "ठीक है।"
            }
            if (awaiting == "ask") {
                userReply = t
                return "ठीक है।"
            }
            return null
        }
        if (no && ws.size <= 4) {
            cancel()
            return "ठीक है, काम रोक दिया।"
        }
        return null
    }

    fun cancel() {
        if (!running) return
        cancelled = true
        answer = false
        userReply = ""
    }

    fun start(ctx: Context, hands: Hands, job: String): String {
        if (!Prefs.hasGemini) return "एजेंट के लिए Gemini key चाहिए। सेटिंग में डालो।"
        if (hands.service == null) return "एजेंट के लिए Accessibility में Zyro चालू करो।"
        if (running) return "मैं पहले से एक काम कर रहा हूँ।"
        running = true
        cancelled = false
        outcomeRecorded = false
        currentPkg = ""
        awaiting = null
        answer = null
        userReply = null
        task = job
        val guide = AppPlaybook.detectAppFromCommand(job)
        GoalAndSafetyMemory.setActiveGoal(
            goalText = job,
            targetPackage = guide?.packageName ?: "",
            status = "in_progress",
            ctx = ctx
        )
        keepAwake(true)
        Thread {
            try {
                loop(ctx, hands, job)
            } catch (e: Exception) {
                recordOutcomeOnce(ctx, job, success = false, note = e.message ?: "exception")
                say("काम के बीच में दिक्कत आ गई: ${e.message}")
            } finally {
                if (cancelled && !outcomeRecorded) {
                    recordOutcomeOnce(ctx, job, success = false, note = "cancelled by user")
                }
                running = false
                awaiting = null
                keepAwake(false)
            }
        }.start()
        return "ठीक है, शुरू करता हूँ। बीच में रोकना हो तो बोलो रुको।"
    }

    private fun recordOutcomeOnce(
        ctx: Context,
        job: String,
        success: Boolean,
        note: String,
        pkgOverride: String = "",
        explicitSteps: List<String>? = null
    ) {
        if (outcomeRecorded) return
        outcomeRecorded = true
        val resolvedPkg = pkgOverride.ifBlank { currentPkg }
        val guide = AppPlaybook.detectAppFromCommand(job)
        val finalPkg = resolvedPkg.ifBlank { guide?.packageName ?: "" }

        AppContextMemory.recordTaskOutcome(
            command = job,
            packageName = finalPkg,
            appName = guide?.name ?: "",
            success = success,
            note = note,
            ctx = ctx
        )

        val stepsToSave = explicitSteps ?: actionHistory.toList()
        WorkflowMemory.recordWorkflow(
            command = job,
            packageName = finalPkg,
            steps = stepsToSave,
            success = success,
            ctx = ctx
        )

        GoalAndSafetyMemory.completeActiveGoal(success = success, ctx = ctx)
    }

    private fun say(text: String) {
        val c = appCtx ?: return
        lastSay = text
        Assistant.get(c).announce(text)
    }

    private fun rememberHabit(ctx: Context, entry: String) {
        try {
            val sp = ctx.getSharedPreferences("zyro_jarvis_mem", Context.MODE_PRIVATE)
            val prev = sp.getString("habits", "") ?: ""
            val lines = (prev.split("\n").filter { it.isNotBlank() } + entry).takeLast(12)
            sp.edit().putString("habits", lines.joinToString("\n")).apply()
            GoalAndSafetyMemory.learnFromHabitText(entry, ctx)
        } catch (_: Exception) {
        }
    }

    private fun getHabits(ctx: Context): String {
        return try {
            ctx.getSharedPreferences("zyro_jarvis_mem", Context.MODE_PRIVATE)
                .getString("habits", "")?.takeIf { it.isNotBlank() } ?: "none"
        } catch (_: Exception) {
            "none"
        }
    }

    private fun recordHistory(item: String) {
        if (actionHistory.size >= 8) actionHistory.removeFirst()
        actionHistory.addLast(item)
    }

    private fun observe(hands: Hands): Triple<String, List<El>, String>? {
        val svc = hands.service ?: return null
        var root = svc.rootInActiveWindow
        if (root == null) {
            try {
                root = svc.windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
                    .sortedByDescending { if (it.isActive) 2 else if (it.isFocused) 1 else 0 }
                    .firstNotNullOfOrNull { it.root }
            } catch (_: Exception) {
            }
        }
        if (root == null) return null
        val pkg = root.packageName?.toString() ?: ""
        if (pkg.isNotBlank()) currentPkg = pkg
        val list = ArrayList<El>()
        val contextTexts = ArrayList<String>()
        var canDown = false
        var canUp = false
        fun walk(n: AccessibilityNodeInfo, depth: Int) {
            if (depth > 28) return
            if (n.isScrollable && n.isVisibleToUser) {
                try {
                    for (ac in n.actionList) {
                        if (ac.id == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) canDown = true
                        if (ac.id == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) canUp = true
                    }
                } catch (_: Exception) {
                }
            }
            if (list.size >= 130) return
            val label = if (n.isPassword) "(password field)" else listOfNotNull(
                n.text?.toString()?.take(60),
                n.contentDescription?.toString()?.take(60)
            ).filter { it.isNotBlank() }.joinToString(" | ")
            val interesting = label.isNotEmpty() || n.isClickable || n.isEditable
            if (interesting && n.isVisibleToUser) {
                val r = Rect()
                n.getBoundsInScreen(r)
                if (r.width() > 0 && r.height() > 0) {
                    if (n.isClickable || n.isEditable) {
                        list.add(El(list.size + 1, n, label, r, n.isClickable, n.isEditable))
                    } else if (label.isNotEmpty() && contextTexts.size < 22) {
                        contextTexts.add(label)
                    }
                }
            }
            for (i in 0 until n.childCount) {
                val c = n.getChild(i) ?: continue
                walk(c, depth + 1)
            }
        }
        walk(root, 0)
        if (list.size > 56) {
            val raw = ArrayList(list)
            val picked = HashSet<Int>()
            fun take(max: Int, pred: (El) -> Boolean) {
                var c = 0
                for (e in raw) {
                    if (picked.size >= 56 || c >= max) break
                    if (e.id !in picked && pred(e)) {
                        picked.add(e.id)
                        c++
                    }
                }
            }
            take(12) { it.editable }
            take(36) { it.clickable && it.label.isNotEmpty() }
            take(8) { it.clickable && it.label.isEmpty() }
            take(56) { true }
            list.clear()
            raw.filter { it.id in picked }.forEachIndexed { i, e ->
                list.add(El(i + 1, e.node, e.label, e.r, e.clickable, e.editable))
            }
        }
        val sb = StringBuilder()
        if (contextTexts.isNotEmpty()) {
            sb.append("Visible info/prices: ").append(contextTexts.distinct().take(16).joinToString(" | ")).append('\n')
        }
        for (e in list) {
            sb.append(e.id).append(": ")
            sb.append(if (e.label.isEmpty()) "(icon @${e.r.centerX()},${e.r.centerY()})" else "\"" + e.label + "\"")
            val f = ArrayList<String>()
            if (e.clickable) f.add("tap")
            if (e.editable) f.add("input")
            if (f.isNotEmpty()) sb.append(" [").append(f.joinToString(",")).append("]")
            sb.append('\n')
        }
        if (canDown || canUp) {
            sb.append("(scroll: down=").append(if (canDown) "yes" else "no")
                .append(", up=").append(if (canUp) "yes" else "no").append(")\n")
        }
        return Triple(pkg, list, sb.toString())
    }

    private fun screenSnapshot(hands: Hands): String {
        val o = observe(hands) ?: return ""
        return o.first + "|" + o.third
    }

    private fun waitForScreenChange(hands: Hands, beforeSnap: String, maxWaitMs: Long = 1200, minWaitMs: Long = 80): Boolean {
        val start = System.currentTimeMillis()
        if (minWaitMs > 0) Thread.sleep(minWaitMs)
        while (!cancelled && System.currentTimeMillis() - start < maxWaitMs) {
            val now = screenSnapshot(hands)
            if (now.isNotEmpty() && now != beforeSnap) return true
            Thread.sleep(70)
        }
        return false
    }

    private fun risky(label: String): Boolean {
        val l = low(label)
        if (l.isEmpty()) return false
        return RISKY.any { l.contains(it) }
    }

    private fun confirm(question: String): Boolean {
        answer = null
        awaiting = "confirm"
        say(question)
        val end = System.currentTimeMillis() + 45_000
        while (answer == null && !cancelled && System.currentTimeMillis() < end) Thread.sleep(200)
        val a = answer == true
        awaiting = null
        answer = null
        return a
    }

    private fun askUser(question: String): String? {
        userReply = null
        awaiting = "ask"
        say(question)
        val end = System.currentTimeMillis() + 60_000
        while (userReply == null && !cancelled && System.currentTimeMillis() < end) Thread.sleep(200)
        val r = userReply
        awaiting = null
        userReply = null
        return if (cancelled || r.isNullOrBlank()) null else r
    }

    private val REFLEX_ALWAYS = setOf("while using the app", "only this time", "no thanks", "no, thanks", "skip ad", "skip ads", "got it", "dismiss", "not now", "maybe later", "अभी नहीं")
    private val REFLEX_SOFT = setOf("skip", "later", "close", "बाद में", "छोड़ें")

    private var wl: PowerManager.WakeLock? = null

    private fun keepAwake(on: Boolean) {
        val c = appCtx ?: return
        try {
            wl?.let { if (it.isHeld) it.release() }
            wl = null
            if (on) {
                val pm = c.getSystemService(Context.POWER_SERVICE) as PowerManager
                @Suppress("DEPRECATION")
                val w = pm.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP, "zyro:agent")
                w.acquire(16 * 60_000L)
                wl = w
            }
        } catch (_: Exception) {
        }
    }

    private val DEEP_APPS = listOf("youtube", "maps", "spotify", "amazon", "flipkart", "google", "यूट्यूब", "मैप", "स्पोटिफाई", "अमेज़न", "अमेजन", "फ्लिपकार्ट", "गूगल", "play store", "playstore", "प्ले स्टोर", "netflix", "नेटफ्लिक्स", "reddit", "रेडिट", "pinterest", "पिंटरेस्ट")

    private val FAST_STOP = setOf(
        "khol", "kholo", "खोल", "खोलो", "open", "search", "serch", "karo", "kar", "करो", "कर", "dhundo", "dhoondo", "ढूंढो", "ढूँढो", "dhundh", "chalao", "chala", "चलाओ", "चला",
        "play", "laga", "lagao", "लगाओ", "लगा", "dekho", "dikhao", "दिखाओ", "देखो", "par", "pe", "पर", "पे", "mein", "me", "में", "ka", "ki", "ke", "ko", "का", "की", "के", "को",
        "wahan", "वहां", "वहाँ", "jaldi", "जल्दी", "please", "plz", "zara", "ज़रा", "जरा", "mujhe", "मुझे", "ek", "एक", "ab", "अब", "me", "app", "ऐप", "एप", "bhai", "यार", "yaar", "sunao", "सुनाओ",
        "youtube", "यूट्यूब", "maps", "map", "मैप", "मैप्स", "spotify", "स्पोटिफाई", "amazon", "अमेज़न", "अमेजन", "flipkart", "फ्लिपकार्ट", "google", "गूगल", "play", "store", "playstore", "प्ले", "स्टोर", "install", "इंस्टॉल", "netflix", "नेटफ्लिक्स", "reddit", "रेडिट", "pinterest", "पिंटरेस्ट"
    )

    private fun fastGuess(jl: String): Pair<String, String>? {
        val words = jl.split(Regex("[\\s,।.!?]+")).filter { it.isNotEmpty() }
        if (words.size > 9) return null
        val blockers = listOf("download", "डाउनलोड", "message", "मैसेज", "call", "कॉल", "whatsapp", "व्हाट्सएप", " aur ", " और ", " phir ", " फिर ", " then ", " and ", "like", "लाइक", "comment", "कमेंट", "share", "शेयर", "subscribe", "सब्सक्राइब", "order", "ऑर्डर", "buy", "खरीद")
        val padded = " $jl "
        if (blockers.any { padded.contains(it) }) return null
        val app = when {
            jl.contains("youtube") || jl.contains("यूट्यूब") -> "youtube"
            jl.contains("spotify") || jl.contains("स्पोटिफाई") -> "spotify"
            jl.contains("flipkart") || jl.contains("फ्लिपकार्ट") -> "flipkart"
            jl.contains("netflix") || jl.contains("नेटफ्लिक्स") -> "netflix"
            jl.contains("reddit") || jl.contains("रेडिट") -> "reddit"
            jl.contains("pinterest") || jl.contains("पिंटरेस्ट") -> "pinterest"
            jl.contains("amazon") || jl.contains("अमेज़न") || jl.contains("अमेजन") -> "amazon"
            jl.contains("play store") || jl.contains("playstore") || jl.contains("प्ले स्टोर") -> "playstore"
            jl.contains("maps") || jl.contains("मैप") -> "maps"
            jl.contains("google") || jl.contains("गूगल") -> "google"
            else -> return null
        }
        val q = words.filter { it !in FAST_STOP }.joinToString(" ")
        if (q.isEmpty() || q.split(" ").size > 7) return null
        if (app == "youtube" && q.split(" ").all { it in setOf("shorts", "short", "शॉर्ट्स", "शॉर्ट", "शार्ट्स", "reels", "रील्स") }) return null
        return Pair(app, q)
    }

    private val YT_DL_STOP = setOf(
        "download", "डाउनलोड", "video", "वीडियो", "videos", "360p", "144p", "360", "144", "quality", "क्वालिटी", "nai", "nayi", "naya", "नई", "नयी", "नया", "new", "latest",
        "wali", "वाली", "hai", "है", "karke", "करके", "chahiye", "चाहिए", "do", "दो", "de", "दे", "se", "से", "jaldi", "जल्दी", "quickly", "fast"
    )

    private fun ytDownloadPlan(jl: String): Triple<String, Boolean, Boolean>? {
        if (!(jl.contains("youtube") || jl.contains("यूट्यूब"))) return null
        if (!(jl.contains("download") || jl.contains("डाउनलोड"))) return null
        val padded = " $jl "
        if (listOf(" aur ", " और ", " phir ", " फिर ", " then ", " and ", "whatsapp", "share", "शेयर", "send", "bhej", "भेज", "short", "शॉर्ट").any { padded.contains(it) }) return null
        val latest = listOf("nai ", "nayi", "naya", "नई", "नयी", "नया", "new", "latest").any { padded.contains(it) }
        val low144 = jl.contains("144")
        val words = jl.split(Regex("[\\s,।.!?]+")).filter { it.isNotEmpty() }
        if (words.any { it in setOf("meri", "mera", "mere", "मेरी", "मेरा", "मेरे", "apni", "apna", "अपनी", "अपना", "my") }) return null
        val q = words.filter { it !in FAST_STOP && it !in YT_DL_STOP }.joinToString(" ")
        if (q.isEmpty() || q.split(" ").size > 6) return null
        return Triple(q, latest, low144)
    }

    private fun waitEl(hands: Hands, ms: Long, pick: (List<El>) -> El?): El? {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end && !cancelled) {
            val o = observe(hands)
            val el = o?.second?.let(pick)
            if (el != null) return el
            Thread.sleep(110)
        }
        return null
    }

    private fun tapEl(hands: Hands, el: El) {
        if (el.clickable && el.node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return
        hands.tap(el.r.centerX(), el.r.centerY())
    }

    private fun typeIntoEl(hands: Hands, el: El, text: String) {
        try {
            if (!el.node.isFocused) {
                el.node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
                hands.tap(el.r.centerX(), el.r.centerY())
                Thread.sleep(80)
            }
            val args = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
            }
            if (el.node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) return
            val cm = appCtx?.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("zyro_input", text))
            if (el.node.performAction(AccessibilityNodeInfo.ACTION_PASTE)) return
        } catch (_: Exception) {
        }
        hands.tap(el.r.centerX(), el.r.centerY())
    }

    private fun scrollDir(hands: Hands, dir: String) {
        when (dir) {
            "up" -> hands.press("scroll_up")
            "left" -> hands.press("swipe_left")
            "right" -> hands.press("swipe_right")
            else -> hands.press("scroll_down")
        }
    }

    private fun ytFastDownload(ctx: Context, hands: Hands, q: String, latest: Boolean, low144: Boolean): String? {
        val e = URLEncoder.encode(q, "UTF-8")
        val sp = if (latest) "&sp=CAISAhAB" else "&sp=EgIQAQ%253D%253D"
        try {
            val i = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=$e$sp")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                setPackage("com.google.android.youtube")
            }
            ctx.startActivity(i)
        } catch (_: Exception) {
            return null
        }
        val dm = ctx.resources.displayMetrics
        fun moreBtns(els: List<El>) = els.filter {
            val l = low(it.label)
            (l.contains("more options") || l.contains("action menu") || l == "more") && it.r.top > dm.heightPixels * 0.2 && it.r.centerX() > dm.widthPixels * 0.75
        }.sortedBy { it.r.top }
        var dl: El? = null
        val dlPick = { els: List<El> ->
            els.firstOrNull {
                val l = low(it.label)
                l.contains("download") && !l.contains("downloads") && !l.contains("downloaded")
            }
        }
        for (idx in 0..3) {
            val more = waitEl(hands, if (idx == 0) 7_500 else 2200) { els -> moreBtns(els).getOrNull(idx) } ?: break
            tapEl(hands, more)
            dl = waitEl(hands, 1800, dlPick)
            if (dl == null) {
                hands.tap(more.r.centerX(), more.r.centerY())
                dl = waitEl(hands, 1400, dlPick)
            }
            if (dl != null) break
            val o = observe(hands)
            val sheet = o?.second?.any {
                val l = low(it.label)
                l.contains("share") || l.contains("report") || l.contains("save to") || l.contains("play next")
            } == true
            if (sheet) {
                hands.press("back")
                Thread.sleep(180)
            }
        }
        if (dl == null) return null
        tapEl(hands, dl)
        val want = if (low144) "144p" else "360p"
        val opt = waitEl(hands, 2200) { els -> els.firstOrNull { low(it.label).contains(want) } }
        if (opt != null) {
            tapEl(hands, opt)
            val go = waitEl(hands, 1400) { els -> els.filter { low(it.label).trim() == "download" }.maxByOrNull { it.r.top } }
            if (go != null) {
                tapEl(hands, go)
            } else {
                val c = waitEl(hands, 1200) { els -> els.firstOrNull { low(it.label).trim() == "cancel" } } ?: return null
                hands.tap(c.r.centerX() + (dm.widthPixels * 0.457).toInt(), c.r.centerY())
            }
        } else {
            val directGo = waitEl(hands, 1000) { els ->
                els.firstOrNull { val l = low(it.label).trim(); l == "download" || l.startsWith("downloading") }
            } ?: return null
            if (low(directGo.label).trim() == "download") tapEl(hands, directGo)
        }
        Thread.sleep(250)
        return "डाउनलोड शुरू हो गया ($want)। YouTube में You टैब, फिर Downloads में दिखेगा।"
    }

    private fun tryReflexPopup(hands: Hands, pkg: String, screenText: String, els: List<El>): Boolean {
        val ctx = appCtx
        for (e in els) {
            val l = low(e.label).trim()
            if (l in REFLEX_ALWAYS || l in REFLEX_SOFT) {
                val before = "$pkg|$screenText"
                tapEl(hands, e)
                waitForScreenChange(hands, before, maxWaitMs = 500, minWaitMs = 60)
                if (ctx != null) {
                    SelfHealingMemory.markHealed(pkg, screenText, "dismiss_popup(\"$l\")", ctx)
                }
                return true
            }
        }
        return false
    }

    private fun askGeminiPlan(
        ctx: Context,
        job: String,
        pkg: String,
        screenText: String,
        step: Int,
        recoveryHint: String = ""
    ): JSONObject? {
        val key = Prefs.apiKey.trim()
        if (key.isEmpty()) return null
        val guidance = AppPlaybook.buildContextForCommand("$job$pkg")
        val layer2Memory = AppContextMemory.buildMemoryContext(job, pkg, ctx)
        val layer3Workflow = WorkflowMemory.buildWorkflowContext(job, pkg, ctx)
        val layer4Healing = SelfHealingMemory.buildHealingContext(job, pkg, screenText, ctx)
        val layer5GoalSafety = GoalAndSafetyMemory.buildGoalAndSafetyContext(job, pkg, ctx)
        val skillContext = AutonomousSkills.buildSkillContext(job, pkg, ctx)
        val habits = getHabits(ctx)
        val hist = if (actionHistory.isEmpty()) "none" else actionHistory.joinToString(" -> ")

        val systemPrompt = """
You are Jarvis, an ultra-fast, autonomous Android screen agent inside Zyro.
Return ONLY one valid JSON object containing a short `plan` and a `steps` array of 1 to 4 consecutive actions that can execute without waiting for a screen reload (for example: tap a search bar, then input text with submit=true in ONE turn).

JSON format:
{
  "plan": "<1-line current goal>",
  "steps": [
    {"action":"tap","id":<int>,"reason":"<short>"},
    {"action":"input","id":<int>,"text":"<string>","submit":<bool>,"reason":"<short>"},
    {"action":"scroll","dir":"down"|"up"|"left"|"right","reason":"<short>"},
    {"action":"press","key":"back"|"home"|"enter","reason":"<short>"},
    {"action":"open_app","app":"<name>","reason":"<short>"},
    {"action":"ask_user","question":"<hindi/hinglish question>"},
    {"action":"wait","seconds":<1..2>,"reason":"<short>"},
    {"action":"done","say":"<hindi/hinglish completion message>","remember":"<optional habit to save>"},
    {"action":"fail","say":"<hindi/hinglish reason>"}
  ]
}

Rules:
- Batch safe steps together (e.g. tap input field + type query + submit=true) so tasks finish fast.
- Stop the batch right before any screen navigation, risky action (payment/order/send/delete), or `ask_user`.
- Never enter passwords, PINs, or OTPs.
- Use Visible info/prices to verify items and mention exact amounts before final confirmation.
- Pick only IDs listed on screen.
$guidance${if (layer2Memory.isNotBlank()) layer2Memory else ""}
${if (layer3Workflow.isNotBlank()) layer3Workflow else ""}
${if (layer4Healing.isNotBlank()) layer4Healing else ""}
${if (layer5GoalSafety.isNotBlank()) layer5GoalSafety else ""}
${if (skillContext.isNotBlank()) skillContext else ""}
""".trimIndent()

        val userPrompt = """
Task: $job
User habits/memory: $habits
Current package: $pkg
Step cycle: $step
Recent actions: $hist
Recovery hint: ${recoveryHint.ifEmpty { "none" }}
Screen:
$screenText
""".trimIndent()

        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=${URLEncoder.encode(key, "UTF-8")}")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 8_000
            readTimeout = 16_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        }

        val body = JSONObject().apply {
            put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt))))
            put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", userPrompt)))))
            put("generationConfig", JSONObject().apply {
                put("temperature", 0.1)
                put("responseMimeType", "application/json")
                put("thinkingConfig", JSONObject().put("thinkingBudget", 0))
            })
        }

        return try {
            OutputStreamWriter(conn.outputStream, "UTF-8").use { it.write(body.toString()) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val raw = stream?.let { BufferedReader(InputStreamReader(it, "UTF-8")).use { br -> br.readText() } } ?: return null
            if (code !in 200..299) return null
            val text = JSONObject(raw)
                .optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?.optJSONObject(0)
                ?.optString("text")
                ?.trim()
                ?: return null
            val cleaned = text.removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
            val start = cleaned.indexOf('{')
            val end = cleaned.lastIndexOf('}')
            if (start >= 0 && end > start) JSONObject(cleaned.substring(start, end + 1)) else null
        } catch (_: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }

    private fun runSingleAction(ctx: Context, hands: Hands, els: List<El>, cmd: JSONObject): String? {
        val action = low(cmd.optString("action", ""))
        val reason = cmd.optString("reason", "")
        when (action) {
            "done" -> {
                val mem = cmd.optString("remember", "").trim()
                if (mem.isNotEmpty()) rememberHabit(ctx, mem)
                val msg = cmd.optString("say", "काम पूरा हो गया।").ifBlank { "काम पूरा हो गया।" }
                recordOutcomeOnce(ctx, task, success = true, note = mem.ifBlank { msg })
                say(msg)
                return "DONE"
            }
            "fail" -> {
                val msg = cmd.optString("say", "यह काम पूरा नहीं हो पाया।").ifBlank { "यह काम पूरा नहीं हो पाया।" }
                recordOutcomeOnce(ctx, task, success = false, note = msg)
                say(msg)
                return "DONE"
            }
            "ask_user" -> {
                val q = cmd.optString("question", "आगे क्या करूँ?").ifBlank { "आगे क्या करूँ?" }
                val reply = askUser(q)
                if (reply == null) {
                    recordOutcomeOnce(ctx, task, success = false, note = "user did not answer")
                    say("ठीक है, रोक दिया।")
                    return "DONE"
                }
                recordHistory("User: $reply")
                progress = "$progress | User replied: $reply".takeLast(400)
                return "BREAK_BATCH"
            }
            "wait" -> {
                val secs = cmd.optInt("seconds", 1).coerceIn(1, 2)
                Thread.sleep(secs * 1000L)
                return "OK"
            }
            "press" -> {
                val key = low(cmd.optString("key", "back"))
                val before = screenSnapshot(hands)
                hands.press(key)
                waitForScreenChange(hands, before, maxWaitMs = 700, minWaitMs = 60)
                recordHistory("press($key)")
                return "OK"
            }
            "open_app" -> {
                val app = cmd.optString("app", "").trim()
                if (app.isEmpty()) return null
                if (low(app) in BLOCKED_PKGS) {
                    recordOutcomeOnce(ctx, task, success = false, note = "blocked app: $app")
                    say("सुरक्षा कारणों से इस ऐप पर काम नहीं कर सकता।")
                    return "DONE"
                }
                val before = screenSnapshot(hands)
                hands.openApp(app)
                waitForScreenChange(hands, before, maxWaitMs = 1300, minWaitMs = 120)
                recordHistory("open($app)")
                return "BREAK_BATCH"
            }
            "scroll" -> {
                val dir = low(cmd.optString("dir", "down"))
                val before = screenSnapshot(hands)
                scrollDir(hands, dir)
                waitForScreenChange(hands, before, maxWaitMs = 750, minWaitMs = 60)
                recordHistory("scroll($dir)")
                return "BREAK_BATCH"
            }
            "tap" -> {
                val id = cmd.optInt("id", -1)
                val el = els.firstOrNull { it.id == id } ?: return null
                if (el.label.contains("(password field)", ignoreCase = true)) {
                    recordOutcomeOnce(ctx, task, success = false, note = "password field guard")
                    say("पासवर्ड फील्ड पर मैं अपने आप टैप नहीं करूँगा।")
                    return "DONE"
                }
                val actionDesc = el.label.ifBlank { reason }
                if (risky(el.label) || risky(reason)) {
                    val repeatedNo = GoalAndSafetyMemory.isFrequentlyRejected(currentPkg, actionDesc, ctx)
                    val promptText = if (repeatedNo) {
                        "पहले आपने \"$actionDesc\" को कई बार मना किया था। क्या पक्का इस पर क्लिक करूँ?"
                    } else {
                        "\"$actionDesc\" पर क्लिक करूँ?"
                    }
                    val ok = confirm(promptText)
                    GoalAndSafetyMemory.recordSafetyDecision(currentPkg, actionDesc, ok, ctx)
                    if (!ok) {
                        recordOutcomeOnce(ctx, task, success = false, note = "declined risky tap")
                        say("ठीक है, रोक दिया।")
                        return "DONE"
                    }
                }
                val before = screenSnapshot(hands)
                tapEl(hands, el)
                waitForScreenChange(hands, before, maxWaitMs = 800, minWaitMs = 50)
                recordHistory("tap(${el.label.ifBlank { "#$id" }.take(22)})")
                return "OK"
            }
            "input" -> {
                val id = cmd.optInt("id", -1)
                val text = cmd.optString("text", "")
                val submit = cmd.optBoolean("submit", false)
                val el = els.firstOrNull { it.id == id } ?: return null
                if (el.label.contains("(password field)", ignoreCase = true)) {
                    recordOutcomeOnce(ctx, task, success = false, note = "password input guard")
                    say("पासवर्ड फील्ड में मैं टाइप नहीं करूँगा।")
                    return "DONE"
                }
                val inputDesc = text.ifBlank { reason }
                if (risky(text) || risky(reason)) {
                    val repeatedNo = GoalAndSafetyMemory.isFrequentlyRejected(currentPkg, inputDesc, ctx)
                    val promptText = if (repeatedNo) {
                        "पहले आपने \"$inputDesc\" को कई बार मना किया था। क्या पक्का यह लिख दूँ?"
                    } else {
                        "क्या मैं \"$text\" लिख दूँ?"
                    }
                    val ok = confirm(promptText)
                    GoalAndSafetyMemory.recordSafetyDecision(currentPkg, inputDesc, ok, ctx)
                    if (!ok) {
                        recordOutcomeOnce(ctx, task, success = false, note = "declined risky input")
                        say("ठीक है, रोक दिया।")
                        return "DONE"
                    }
                }
                val before = screenSnapshot(hands)
                typeIntoEl(hands, el, text)
                if (submit) {
                    Thread.sleep(70)
                    hands.press("enter")
                }
                waitForScreenChange(hands, before, maxWaitMs = 900, minWaitMs = 50)
                recordHistory("input(\"$text\")")
                return if (submit) "BREAK_BATCH" else "OK"
            }
            else -> return null
        }
    }

    private fun runStepCycle(ctx: Context, hands: Hands, job: String, maxSteps: Int) {
        var lastSignature = ""
        var sameScreenCount = 0
        var recoveryHint = ""
        var pendingHealingAction = ""
        var pendingHealingScreen = ""
        var openedTargetFallback = false

        for (step in 1..maxSteps) {
            if (cancelled) {
                recordOutcomeOnce(ctx, job, success = false, note = "cancelled")
                say("काम रोक दिया।")
                return
            }
            val obs = observe(hands)
            if (obs == null) {
                Thread.sleep(160)
                continue
            }
            val (pkg, els, screenText) = obs
            if (pkg in BLOCKED_PKGS) {
                recordOutcomeOnce(ctx, job, success = false, note = "blocked package: $pkg", pkgOverride = pkg)
                say("सुरक्षा के कारण इस स्क्रीन पर एजेंट नहीं चल सकता।")
                return
            }

            if (tryReflexPopup(hands, pkg, screenText, els)) {
                continue
            }

            val sig = "$pkg|$screenText"
            if (sig == lastSignature) {
                sameScreenCount++
            } else {
                if (pendingHealingAction.isNotEmpty()) {
                    SelfHealingMemory.markHealed(pkg, pendingHealingScreen, pendingHealingAction, ctx)
                    pendingHealingAction = ""
                    pendingHealingScreen = ""
                }
                lastSignature = sig
                sameScreenCount = 0
                recoveryHint = ""
            }

            if (sameScreenCount == 2) {
                val before = sig
                scrollDir(hands, "down")
                waitForScreenChange(hands, before, maxWaitMs = 700, minWaitMs = 60)
                SelfHealingMemory.recordFriction(pkg, screenText, "stuck_screen", "scroll_down", healed = false, ctx = ctx)
                pendingHealingAction = "scroll_down"
                pendingHealingScreen = screenText
                recoveryHint = "Screen did not change after previous action; auto-scrolled down. Try another element or approach."
                continue
            } else if (sameScreenCount == 4) {
                val before = sig
                hands.press("back")
                waitForScreenChange(hands, before, maxWaitMs = 700, minWaitMs = 60)
                SelfHealingMemory.recordFriction(pkg, screenText, "stuck_screen", "press_back", healed = false, ctx = ctx)
                pendingHealingAction = "press_back"
                pendingHealingScreen = screenText
                recoveryHint = "Still stuck on same screen; pressed Back. Re-evaluate path from current screen."
                continue
            } else if (sameScreenCount >= 6) {
                SelfHealingMemory.recordFriction(pkg, screenText, "repeated_stall", "retry_from_scratch", healed = false, ctx = ctx)
                val okRetry = confirm("यह स्क्रीन बार-बार एक ही जगह रुक रही है, क्या मैं फिर से कोशिश करूँ?")
                if (!okRetry) {
                    recordOutcomeOnce(ctx, job, success = false, note = "stuck on screen", pkgOverride = pkg)
                    say("ठीक है, रोक दिया।")
                    return
                }
                sameScreenCount = 0
                recoveryHint = "User asked to retry from scratch. Try an alternate button or search."
            }

            var response = askGeminiPlan(ctx, job, pkg, screenText, step, recoveryHint)
            if (response == null) {
                Thread.sleep(250)
                response = askGeminiPlan(ctx, job, pkg, screenText, step, recoveryHint)
            }
            if (response == null) {
                val targetApp = detectAppFromCommand(job)
                if (!openedTargetFallback && targetApp != null) {
                    openedTargetFallback = true
                    val before = screenSnapshot(hands)
                    hands.openApp(targetApp)
                    recordHistory("fallback_open($targetApp)")
                    waitForScreenChange(hands, before, maxWaitMs = 1300, minWaitMs = 120)
                    recoveryHint = "Opened $targetApp via fallback after empty model response."
                    continue
                }
                if (els.isNotEmpty() && step <= 2) {
                    val before = screenSnapshot(hands)
                    scrollDir(hands, "down")
                    recordHistory("fallback_scroll_down")
                    waitForScreenChange(hands, before, maxWaitMs = 750, minWaitMs = 60)
                    recoveryHint = "Scrolled down once to refresh UI nodes after model timeout."
                    continue
                }
                recordOutcomeOnce(ctx, job, success = false, note = "no model response", pkgOverride = pkg)
                if (step == 1) {
                    say("स्क्रीन पर काम करने के लिए ready हूँ, लेकिन जवाब नहीं मिल पाया।")
                } else {
                    say("आगे का कदम समझ नहीं आया, रुक गया।")
                }
                return
            }

            planText = response.optString("plan", planText)
            val stepsArr = response.optJSONArray("steps")
            if (stepsArr == null || stepsArr.length() == 0) {
                val status = runSingleAction(ctx, hands, els, response)
                if (status == "DONE") return
                if (status == null) sameScreenCount++
                continue
            }

            for (i in 0 until stepsArr.length().coerceAtMost(4)) {
                if (cancelled) {
                    recordOutcomeOnce(ctx, job, success = false, note = "cancelled mid-batch", pkgOverride = pkg)
                    say("काम रोक दिया।")
                    return
                }
                val cmd = stepsArr.optJSONObject(i) ?: continue
                val status = runSingleAction(ctx, hands, els, cmd)
                if (status == "DONE") return
                if (status == "BREAK_BATCH") break
                if (status == null) {
                    SelfHealingMemory.recordFriction(pkg, screenText, "missing_target_or_action", cmd.optString("action", "unknown"), healed = false, ctx = ctx)
                    sameScreenCount++
                    break
                }
            }
        }

        val okMore = confirm("अभी तक काफी कदम हो चुके हैं, क्या मैं और आगे जारी रखूँ?")
        if (!okMore) {
            recordOutcomeOnce(ctx, job, success = false, note = "stopped at step limit")
            say("ठीक है, रोक दिया।")
            return
        }
        runStepCycle(ctx, hands, job, maxSteps)
    }

    private fun loop(ctx: Context, hands: Hands, job: String) {
        progress = ""
        planText = ""
        actionHistory.clear()
        val jl = low(job)

        val dlPlan = ytDownloadPlan(jl)
        if (dlPlan != null) {
            val res = ytFastDownload(ctx, hands, dlPlan.first, dlPlan.second, dlPlan.third)
            if (res != null) {
                recordOutcomeOnce(
                    ctx,
                    job,
                    success = true,
                    note = "ytFastDownload",
                    pkgOverride = "com.google.android.youtube",
                    explicitSteps = listOf("open_search(\"$job\")", "tap_more", "tap_download", "select_quality")
                )
                say(res)
                return
            }
        }

        val runnerPlan = PlaybookRunner.planFromCommand(job, context = ctx)
        if (runnerPlan is PlaybookRunner.ExecutionPlan.DirectIntent && runnerPlan.packageName !in BLOCKED_PKGS) {
            try {
                ctx.startActivity(runnerPlan.intent)
                currentPkg = runnerPlan.packageName
                recordOutcomeOnce(
                    ctx,
                    job,
                    success = true,
                    note = "PlaybookRunner DirectIntent: ${runnerPlan.summary}",
                    pkgOverride = runnerPlan.packageName,
                    explicitSteps = listOf("direct_intent(${runnerPlan.packageName})")
                )
                say("${runnerPlan.appName} में खोल दिया।")
                return
            } catch (_: Exception) {
            }
        }

        val guess = fastGuess(jl)
        if (guess != null && guess.first == "youtube") {
            val e = URLEncoder.encode(guess.second, "UTF-8")
            val r = hands.openUri("[https://www.youtube.com/results?search_query=$e](https://www.youtube.com/results?search_query=$e)")
            if (r.startsWith("Opened") || r.isEmpty()) {
                recordOutcomeOnce(
                    ctx,
                    job,
                    success = true,
                    note = "yt fast search",
                    pkgOverride = "com.google.android.youtube",
                    explicitSteps = listOf("open_youtube_search(\"${guess.second}\")")
                )
                say("YouTube पर ${guess.second} ढूँढ दिया।")
                return
            }
        }
        if (guess != null && guess.first == "google") {
            val out = hands.webSearch(guess.second)
            recordOutcomeOnce(
                ctx,
                job,
                success = true,
                note = "google fast search",
                pkgOverride = "com.google.android.googlequicksearchbox",
                explicitSteps = listOf("google_web_search(\"${guess.second}\")")
            )
            say(out)
            return
        }
        if (guess != null && guess.first !in DEEP_APPS) {
            val before = screenSnapshot(hands)
            hands.openApp(guess.first)
            recordHistory("open(${guess.first})")
            waitForScreenChange(hands, before, maxWaitMs = 950, minWaitMs = 80)
        }

        runStepCycle(ctx, hands, job, 50)
    }
}