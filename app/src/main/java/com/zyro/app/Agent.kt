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

/**
 * Phone agent: "Zyro, Zomato par 2 biryani order karo".
 * Loop: read the screen -> ask Gemini what to do next -> do it -> repeat.
 * Risky steps (paying, ordering, sending, deleting) always need a spoken "haan".
 * It never types into password fields and never works inside payment apps.
 */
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
    }

    fun warmUp(ctx: Context? = null) {
        if (ctx != null) appCtx = ctx.applicationContext
    }

    private fun low(x: String) = x.lowercase(Locale.ROOT)

    private val APPS = listOf(
        "zomato", "swiggy", "blinkit", "zepto", "instamart", "amazon", "flipkart", "myntra", "meesho", "uber", "ola", "rapido",
        "irctc", "makemytrip", "redbus", "bookmyshow", "youtube", "instagram", "spotify", "maps", "netflix", "hotstar", "jiohotstar", "jio hotstar", "gmail", "prime video", "sonyliv", "zee5", "whatsapp", "telegram",
        "जोमैटो", "ज़ोमैटो", "स्विगी", "ब्लिंकिट", "ज़ेप्टो", "अमेज़न", "अमेजन", "फ्लिपकार्ट", "मिंत्रा", "उबर", "ओला", "रैपिडो"
    )
    private val ACTS = listOf(
        "order", "book", "buy", "search", "download", "install", "comment", "ऑर्डर", "बुक", "खरीद", "मंगा", "मँगा", "मंगवा", "ढूंढ", "खोज",
        "mangwa", "manga", "kharid", "dhundh", "khoj", "add to cart", "cart", "कमेंट"
    )
    private val ACTS2 = listOf("chalu", "चालू", "chala", "चला", "laga", "लगा", "play", "login", "log in", "लॉगिन", "dekh", "देख", "match", "मैच", "sign in", "comment", "कमेंट")
    private val TRIGGERS = listOf(
        "agent", "एजेंट", "autopilot", "ऑटोपायलट", "khud kar", "खुद कर", "apne aap kar", "अपने आप कर", "mere liye kar", "मेरे लिए कर"
    )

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
        val tn = Local.strip(rl)
        val explicit = TRIGGERS.any { tn.contains(Local.strip(it)) }
        val smart = !explicit && APPS.any { tn.contains(Local.strip(it)) } && ACTS.any { tn.contains(Local.strip(it)) } &&
            (rl.contains(" par ") || rl.contains(" पर ") || rl.contains(" me ") || rl.contains(" में ") || rl.contains(" on ") || rl.contains(" se ") || rl.contains(" से ") || rl.contains("reel") || rl.contains("रील"))
        val heavy = !explicit && !smart && APPS.any { tn.contains(Local.strip(it)) } && ACTS2.any { tn.contains(Local.strip(it)) } &&
            (tn.contains(Local.strip("login")) || tn.contains(Local.strip("लॉगिन")) || tn.contains(Local.strip("karke")) || tn.contains(Local.strip("करके")) || raw.trim().split(Regex("\\s+")).size >= 6)
        val connectors = listOf("phir", "फिर", "uske baad", "उसके बाद", "then", "jakar", "जाकर", "jaakar", "karke", "करके", "aur ", " और ")
        val multi = !explicit && !smart && raw.trim().split(Regex("\\s+")).size >= 7 &&
            connectors.any { tn.contains(Local.strip(it)) } &&
            listOf("open", "kholo", "खोल", "baat", "बात", "upload", "bhej", "भेज", "search", "ढूंढ", "download", "लिख", "likh", "comment", "कमेंट").any { tn.contains(Local.strip(it)) }
        if (!explicit && !smart && !multi && !heavy) return null
        if (running) {
            cancel()
            var w = 0
            while (running && w < 30) {
                Thread.sleep(100)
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
        if (job.length < 4) return "बताओ क्या करना है? जैसे: एजेंट, ज़ोमैटो पर दो बिरयानी ऑर्डर करो।"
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
        awaiting = null
        answer = null
        userReply = null
        task = job
        keepAwake(true)
        Thread {
            try {
                loop(ctx, hands, job)
            } catch (e: Exception) {
                AppContextMemory.recordTaskOutcome(job, success = false, note = e.message ?: "exception", ctx = ctx)
                say("काम के बीच में दिक्कत आ गई: ${e.message}")
            } finally {
                running = false
                awaiting = null
                keepAwake(false)
            }
        }.start()
        return "ठीक है, शुरू करता हूँ। बीच में रोकना हो तो बोलो रुको।"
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
        val list = ArrayList<El>()
        var canDown = false
        var canUp = false
        fun walk(n: AccessibilityNodeInfo, depth: Int) {
            if (depth > 30) return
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
                n.text?.toString()?.take(50),
                n.contentDescription?.toString()?.take(50)
            ).filter { it.isNotBlank() }.joinToString(" | ")
            val interesting = label.isNotEmpty() || n.isClickable || n.isEditable
            if (interesting && n.isVisibleToUser) {
                val r = Rect()
                n.getBoundsInScreen(r)
                if (r.width() > 0 && r.height() > 0) list.add(El(list.size + 1, n, label, r, n.isClickable, n.isEditable))
            }
            for (i in 0 until n.childCount) {
                val c = n.getChild(i) ?: continue
                walk(c, depth + 1)
            }
        }
        walk(root, 0)
        if (list.size > 55) {
            val raw = ArrayList(list)
            val picked = HashSet<Int>()
            fun take(max: Int, pred: (El) -> Boolean) {
                var c = 0
                for (e in raw) {
                    if (picked.size >= 55 || c >= max) break
                    if (e.id !in picked && pred(e)) {
                        picked.add(e.id)
                        c++
                    }
                }
            }
            take(10) { it.editable }
            take(32) { it.clickable && it.label.isNotEmpty() }
            take(8) { it.clickable && it.label.isEmpty() }
            take(55) { true }
            list.clear()
            raw.filter { it.id in picked }.forEachIndexed { i, e ->
                list.add(El(i + 1, e.node, e.label, e.r, e.clickable, e.editable))
            }
        }
        val sb = StringBuilder()
        for (e in list) {
            sb.append(e.id).append(": ")
            sb.append(if (e.label.isEmpty()) "(no label @${e.r.centerX()},${e.r.centerY()})" else "\"" + e.label + "\"")
            val f = ArrayList<String>()
            if (e.clickable) f.add("tap")
            if (e.editable) f.add("input")
            if (f.isNotEmpty()) sb.append(" [").append(f.joinToString(",")).append("]")
            sb.append('\n')
        }
        if (canDown || canUp) {
            sb.append("(scrolling: more content below = ").append(if (canDown) "yes" else "no")
                .append(", more above = ").append(if (canUp) "yes" else "no").append(")\n")
        }
        return Triple(pkg, list, sb.toString())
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
        while (answer == null && !cancelled && System.currentTimeMillis() < end) Thread.sleep(250)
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
        while (userReply == null && !cancelled && System.currentTimeMillis() < end) Thread.sleep(250)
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
            Thread.sleep(220)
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
                Thread.sleep(160)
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
        fun fl(m: String) {
            try {
                Assistant.get(ctx).note("⚙ fast download: $m")
            } catch (_: Exception) {
            }
        }
        val e = URLEncoder.encode(q, "UTF-8")
        val sp = if (latest) "&sp=CAISAhAB" else "&sp=EgIQAQ%253D%253D"
        try {
            val i = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=$e$sp"))
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            i.setPackage("com.google.android.youtube")
            ctx.startActivity(i)
        } catch (_: Exception) {
            fl("could not open the search link")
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
            val more = waitEl(hands, if (idx == 0) 10_000 else 3000) { els -> moreBtns(els).getOrNull(idx) } ?: break
            Thread.sleep(600)
            tapEl(hands, more)
            dl = waitEl(hands, 2500, dlPick)
            if (dl == null) {
                hands.tap(more.r.centerX(), more.r.centerY())
                dl = waitEl(hands, 2000, dlPick)
            }
            if (dl != null) break
            val o = observe(hands)
            val sheet = o?.second?.any {
                val l = low(it.label)
                l.contains("share") || l.contains("report") || l.contains("save to") || l.contains("play next")
            } == true
            fl("video ${idx + 1}: its menu has no 'Download video'" + (if (sheet) " (live or not allowed); trying the next video" else ""))
            if (sheet) {
                hands.press("back")
                Thread.sleep(500)
            }
        }
        if (dl == null) {
            val seen = try {
                (observe(hands)?.second ?: emptyList()).map { it.label.trim().take(20) }.filter { it.isNotEmpty() }.distinct().take(14).joinToString(" | ")
            } catch (_: Exception) {
                ""
            }
            fl("step 1/2 failed. On screen: $seen")
            return null
        }
        tapEl(hands, dl)
        val want = if (low144) "144p" else "360p"
        val opt = waitEl(hands, 3000) { els -> els.firstOrNull { low(it.label).contains(want) } }
        if (opt != null) {
            tapEl(hands, opt)
            Thread.sleep(250)
            val go = waitEl(hands, 1800) { els -> els.filter { low(it.label).trim() == "download" }.maxByOrNull { it.r.top } }
            if (go != null) {
                tapEl(hands, go)
            } else {
                val c = waitEl(hands, 1500) { els -> els.firstOrNull { low(it.label).trim() == "cancel" } }
                if (c == null) {
                    fl("step 4 failed: dialog has no Download or Cancel button")
                    return null
                }
                hands.tap(c.r.centerX() + (dm.widthPixels * 0.457).toInt(), c.r.centerY())
                fl("pressed the spot right of Cancel")
            }
        } else {
            val directGo = waitEl(hands, 1200) { els ->
                els.firstOrNull { val l = low(it.label).trim(); l == "download" || l.startsWith("downloading") }
            }
            if (directGo == null) {
                fl("no quality dialog and no Download button; falling back to agent")
                return null
            }
            if (low(directGo.label).trim() == "download") tapEl(hands, directGo)
            fl("started download directly")
        }
        Thread.sleep(700)
        return "डाउनलोड शुरू हो गया ($want)। YouTube में You टैब, फिर Downloads में दिखेगा।"
    }

    private fun tryReflexPopup(hands: Hands, els: List<El>): Boolean {
        for (e in els) {
            val l = low(e.label).trim()
            if (l in REFLEX_ALWAYS || l in REFLEX_SOFT) {
                tapEl(hands, e)
                Thread.sleep(350)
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
        val guidance = AppPlaybook.buildContextForCommand("$job $pkg")
        val atlasHint = AppAtlas.hintFor("$job $pkg")
        val memCtx = AppContextMemory.buildMemoryContext(job, pkg, ctx)
        val skillCtx = AutonomousSkills.buildSkillContext(job, pkg, ctx)
        val habits = getHabits(ctx)
        val hist = if (actionHistory.isEmpty()) "none" else actionHistory.joinToString(" -> ")

        val extraContext = listOfNotNull(
            guidance.takeIf { it.isNotBlank() },
            atlasHint.takeIf { it.isNotBlank() }?.let { "APP ATLAS HINT: $it" },
            memCtx.takeIf { it.isNotBlank() },
            skillCtx.takeIf { it.isNotBlank() }
        ).joinToString("\n")

        val systemPrompt = """
You are Jarvis, an ultra-fast, autonomous Android screen agent inside Zyro.
Return ONLY one valid JSON object containing a short `plan` and a `steps` array of 1 to 3 consecutive actions that can execute without waiting for a screen reload.
Do not repeat an identical tap/scroll that already failed to change the screen; try a different visible element, scroll direction, or fail clearly if the target control is unavailable.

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
    {"action":"wait","seconds":<1..3>,"reason":"<short>"},
    {"action":"done","say":"<hindi/hinglish completion message>","remember":"<optional habit to save>"},
    {"action":"fail","say":"<hindi/hinglish reason>"}
  ]
}
$extraContext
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
            connectTimeout = 10_000
            readTimeout = 18_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        }

        val body = JSONObject().apply {
            put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt))))
            put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", userPrompt)))))
            put("generationConfig", JSONObject().apply {
                put("temperature", 0.15)
                put("responseMimeType", "application/json")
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

    private fun runSingleAction(ctx: Context, hands: Hands, els: List<El>, cmd: JSONObject, pkg: String): String? {
        val action = low(cmd.optString("action", ""))
        val reason = cmd.optString("reason", "")
        when (action) {
            "done" -> {
                val mem = cmd.optString("remember", "").trim()
                if (mem.isNotEmpty()) rememberHabit(ctx, mem)
                val msg = cmd.optString("say", "काम पूरा हो गया।").ifBlank { "काम पूरा हो गया।" }
                AppContextMemory.recordTaskOutcome(task, packageName = pkg, success = true, note = msg, ctx = ctx)
                say(msg)
                return "DONE"
            }
            "fail" -> {
                val msg = cmd.optString("say", "यह काम पूरा नहीं हो पाया।").ifBlank { "यह काम पूरा नहीं हो पाया।" }
                AppContextMemory.recordTaskOutcome(task, packageName = pkg, success = false, note = msg, ctx = ctx)
                say(msg)
                return "DONE"
            }
            "ask_user" -> {
                val q = cmd.optString("question", "आगे क्या करूँ?").ifBlank { "आगे क्या करूँ?" }
                val reply = askUser(q)
                if (reply == null) {
                    say("ठीक है, रोक दिया।")
                    return "DONE"
                }
                recordHistory("User: $reply")
                progress = "$progress | User replied: $reply".takeLast(400)
                return "BREAK_BATCH"
            }
            "wait" -> {
                val secs = cmd.optInt("seconds", 1).coerceIn(1, 3)
                Thread.sleep(secs * 1000L)
                return "OK"
            }
            "press" -> {
                val key = low(cmd.optString("key", "back"))
                hands.press(key)
                Thread.sleep(420)
                recordHistory("press($key)")
                return "BREAK_BATCH"
            }
            "open_app" -> {
                val app = cmd.optString("app", "").trim()
                if (app.isEmpty()) return null
                val resolvedPkg = AppAtlas.resolvePackage(app) ?: app
                if (low(resolvedPkg) in BLOCKED_PKGS || low(app) in BLOCKED_PKGS) {
                    say("सुरक्षा कारणों से इस ऐप पर काम नहीं कर सकता।")
                    return "DONE"
                }
                hands.openApp(app)
                Thread.sleep(950)
                recordHistory("open($app)")
                return "BREAK_BATCH"
            }
            "scroll" -> {
                val dir = low(cmd.optString("dir", "down"))
                scrollDir(hands, dir)
                Thread.sleep(500)
                recordHistory("scroll($dir)")
                return "BREAK_BATCH"
            }
            "tap" -> {
                val id = cmd.optInt("id", -1)
                val el = els.firstOrNull { it.id == id } ?: return null
                if (el.label.contains("(password field)", ignoreCase = true)) {
                    say("पासवर्ड फील्ड पर मैं अपने आप टैप नहीं करूँगा।")
                    return "DONE"
                }
                if (risky(el.label) || risky(reason)) {
                    val ok = confirm("\"${el.label.ifBlank { reason }}\" पर क्लिक करूँ?")
                    if (!ok) {
                        say("ठीक है, रोक दिया।")
                        return "DONE"
                    }
                }
                tapEl(hands, el)
                Thread.sleep(480)
                recordHistory("tap(${el.label.ifBlank { "#$id" }.take(22)})")
                return "OK"
            }
            "input" -> {
                val id = cmd.optInt("id", -1)
                val text = cmd.optString("text", "")
                val submit = cmd.optBoolean("submit", false)
                val el = els.firstOrNull { it.id == id } ?: return null
                if (el.label.contains("(password field)", ignoreCase = true)) {
                    say("पासवर्ड फील्ड में मैं टाइप नहीं करूँगा।")
                    return "DONE"
                }
                if (risky(text) || risky(reason)) {
                    val ok = confirm("क्या मैं \"$text\" लिख दूँ?")
                    if (!ok) {
                        say("ठीक है, रोक दिया।")
                        return "DONE"
                    }
                }
                typeIntoEl(hands, el, text)
                if (submit) {
                    Thread.sleep(180)
                    hands.press("enter")
                }
                Thread.sleep(480)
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

        for (step in 1..maxSteps) {
            if (cancelled) {
                say("काम रोक दिया।")
                return
            }
            val obs = observe(hands)
            if (obs == null) {
                Thread.sleep(450)
                continue
            }
            val (pkg, els, screenText) = obs
            if (pkg in BLOCKED_PKGS) {
                say("सुरक्षा के कारण इस स्क्रीन पर एजेंट नहीं चल सकता।")
                return
            }

            if (tryReflexPopup(hands, els)) {
                lastSignature = ""
                sameScreenCount = 0
                continue
            }

            val sig = "$pkg|$screenText"
            if (sig == lastSignature) {
                sameScreenCount++
            } else {
                lastSignature = sig
                sameScreenCount = 0
                recoveryHint = ""
            }

            if (sameScreenCount == 2) {
                scrollDir(hands, "down")
                Thread.sleep(500)
                recoveryHint = "Previous tap did not change the screen; scrolled down once. Pick a different visible button or input field."
                continue
            } else if (sameScreenCount >= 4) {
                val msg = "यह स्क्रीन आगे नहीं बढ़ रही है, इसलिए मैंने काम यहीं रोक दिया है।"
                AppContextMemory.recordTaskOutcome(job, packageName = pkg, success = false, note = "stuck on same screen", ctx = ctx)
                say(msg)
                return
            }

            val response = askGeminiPlan(ctx, job, pkg, screenText, step, recoveryHint)
            if (response == null) {
                Thread.sleep(600)
                continue
            }

            planText = response.optString("plan", planText)
            val stepsArr = response.optJSONArray("steps")
            if (stepsArr == null || stepsArr.length() == 0) {
                val status = runSingleAction(ctx, hands, els, response, pkg)
                if (status == "DONE") return
                if (status == null) {
                    recoveryHint = "Previous planned element ID was not found on screen; choose an exact visible ID from the list."
                }
                continue
            }

            for (i in 0 until stepsArr.length().coerceAtMost(3)) {
                if (cancelled) {
                    say("काम रोक दिया।")
                    return
                }
                val cmd = stepsArr.optJSONObject(i) ?: continue
                val status = runSingleAction(ctx, hands, els, cmd, pkg)
                if (status == "DONE") return
                if (status == "BREAK_BATCH") break
                if (status == null) {
                    recoveryHint = "An element ID in the previous batch was invalid; choose exact visible IDs from the current screen."
                    break
                }
            }
        }

        val okMore = confirm("अभी तक काफी कदम हो चुके हैं, क्या मैं और आगे जारी रखूँ?")
        if (!okMore) {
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
                AppContextMemory.recordTaskOutcome(job, packageName = "com.google.android.youtube", success = true, note = "ytFastDownload", ctx = ctx)
                say(res)
                return
            }
        }

        val guess = fastGuess(jl)
        if (guess != null && guess.first == "youtube") {
            val e = URLEncoder.encode(guess.second, "UTF-8")
            val r = hands.openUri("[https://www.youtube.com/results?search_query=$e](https://www.youtube.com/results?search_query=$e)")
            if (r.startsWith("Opened") || r.isEmpty()) {
                AppContextMemory.recordTaskOutcome(job, packageName = "com.google.android.youtube", success = true, note = "fastGuess youtube", ctx = ctx)
                say("YouTube पर ${guess.second} ढूँढ दिया।")
                return
            }
        }
        if (guess != null && guess.first == "google") {
            AppContextMemory.recordTaskOutcome(job, packageName = "com.android.chrome", success = true, note = "fastGuess google", ctx = ctx)
            say(hands.webSearch(guess.second))
            return
        }
        if (guess != null && guess.first !in DEEP_APPS) {
            hands.openApp(guess.first)
            Thread.sleep(750)
        }

        runStepCycle(ctx, hands, job, 50)
    }
}