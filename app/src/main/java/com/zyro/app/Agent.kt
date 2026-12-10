package com.zyro.app

import android.content.Context
import android.graphics.Rect
import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo
import org.json.JSONObject
import java.util.Locale

object Agent {

    private var appCtx: Context? = null

    @Volatile var running = false
        private set
    @Volatile private var visionAsked = 0L
    @Volatile private var cancelled = false
    val wasCancelled: Boolean get() = cancelled
    @Volatile var lastSay = ""
    @Volatile private var awaiting: String? = null
    @Volatile private var answer: Boolean? = null
    @Volatile private var userReply: String? = null

    private class El(val id: Int, val node: AccessibilityNodeInfo, val label: String, val r: Rect, val clickable: Boolean, val editable: Boolean)

    internal val BLOCKED_PKGS = listOf(
        "com.google.android.apps.nbu.paisa.user", "com.phonepe.app", "net.one97.paytm", "in.org.npci.upiapp",
        "com.sbi.upi", "com.csam.icici.bank.imobile", "com.snapwork.hdfc", "com.axis.mobile", "com.dreamplug.androidapp",
        "com.freecharge.android", "com.amazon.mShop.android.shopping.pay", "com.android.settings", "com.android.packageinstaller",
        "com.google.android.packageinstaller", "com.android.vending"
    )

    private val RISKY = listOf(
        "pay", "place order", "order now", "buy", "purchase", "checkout", "send", "delete", "remove",
        "transfer", "book", "subscribe", "continue to pay", "upi", "tweet", "uninstall", "factory", "publish", "post",
        "भुगतान", "पेमेंट", "ऑर्डर", "खरीद", "भेज", "हटा", "डिलीट", "बुक", "पोस्ट"
    )

    fun init(ctx: Context) {
        appCtx = ctx.applicationContext
    }

    private fun low(x: String) = x.lowercase(Locale.ROOT)

    private val APPS = listOf(
        "zomato", "swiggy", "blinkit", "zepto", "instamart", "amazon", "flipkart", "myntra", "meesho", "uber", "ola", "rapido",
        "irctc", "makemytrip", "redbus", "bookmyshow", "youtube", "instagram", "spotify", "maps", "netflix", "hotstar", "jiohotstar", "jio hotstar", "gmail", "prime video", "sonyliv", "zee5", "whatsapp", "telegram",
        "vn", "capcut", "inshot", "youcut", "kinemaster", "video maker", "वीडियो मेकर",
        "जोमैटो", "ज़ोमैटो", "स्विगी", "ब्लिंकिट", "ज़ेप्टो", "अमेज़न", "अमेजन", "फ्लिपकार्ट", "मिंत्रा", "उबर", "ओला", "रैपिडो"
    )
    private val ACTS = listOf(
        "order", "book", "buy", "search", "download", "install", "edit", "ऑर्डर", "बुक", "खरीद", "मंगा", "मँगा", "मंगवा", "ढूंढ", "खोज",
        "mangwa", "manga", "kharid", "dhundh", "khoj", "add to cart", "cart", "एडिट"
    )
    private val ACTS2 = listOf("chalu", "चालू", "chala", "चला", "laga", "लगा", "play", "login", "log in", "लॉगिन", "dekh", "देख", "match", "मैच", "sign in", "banao", "बनाओ")
    private val TRIGGERS = listOf(
        "agent", "एजेंट", "autopilot", "ऑटोपायलट", "khud kar", "खुद कर", "apne aap kar", "अपने आप कर", "mere liye kar", "मेरे लिए कर"
    )

    fun handle(hands: Hands, t: String, words: List<String>, raw: String): String? {
        val ctx = appCtx ?: return null
        val rl = low(raw)
        if (running && (rl.contains("agent status") || rl.contains("kya kar rahe") || rl.contains("क्या कर रहे"))) {
            return "मैं अभी आपका काम कर रहा हूँ: $task"
        }
        if (listOf("zyro check", "health check", "ज़ीरो चेक", "जीरो चेक", "सब चेक", "sab check", "self check", "diagnos").any { rl.contains(it) }) return Health.run(ctx, hands)
        if (listOf("vision", "विज़न", "विजन").any { rl.contains(it) }) {
            if (listOf("band", "बंद", "off", "stop").any { rl.contains(it) }) return Vision.stop(ctx)
            if (listOf("chalu", "चालू", "on", "start", "shuru", "शुरू").any { rl.contains(it) }) return Vision.ask(ctx)
        }
        val tn = Local.strip(rl)
        val explicit = TRIGGERS.any { tn.contains(Local.strip(it)) }
        val autonomousSkill = AutonomousSkills.isAutonomousSkillCommand(rl) || AutonomousSkills.isVideoEditCommand(rl)
        val smart = !explicit && APPS.any { tn.contains(Local.strip(it)) } && ACTS.any { tn.contains(Local.strip(it)) } &&
            (rl.contains(" par ") || rl.contains(" पर ") || rl.contains(" me ") || rl.contains(" में ") || rl.contains(" on ") || rl.contains(" se ") || rl.contains(" से ") || autonomousSkill)
        val heavy = !explicit && !smart && APPS.any { tn.contains(Local.strip(it)) } && ACTS2.any { tn.contains(Local.strip(it)) } &&
            (tn.contains(Local.strip("login")) || tn.contains(Local.strip("लॉगिन")) || tn.contains(Local.strip("karke")) || tn.contains(Local.strip("करके")) || raw.trim().split(Regex("\\s+")).size >= 6)
        val connectors = listOf("phir", "फिर", "uske baad", "उसके बाद", "then", "jakar", "जाकर", "jaakar", "karke", "करके")
        val multi = !explicit && !smart && raw.trim().split(Regex("\\s+")).size >= 9 &&
            connectors.any { tn.contains(Local.strip(it)) } &&
            listOf("open", "kholo", "खोल", "baat", "बात", "upload", "bhej", "भेज", "search", "ढूंढ", "download", "लिख", "likh", "edit", "एडिट").any { tn.contains(Local.strip(it)) }
        if (!explicit && !autonomousSkill && !smart && !multi && !heavy) return null
        if (running) {
            cancel()
            var w = 0
            while (running && w < 30) { Thread.sleep(100); w++ }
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
        if (job.length < 4) return "बताओ क्या करना है? जैसे: एजेंट, ज़ोमैटो पर दो बिरयानी ऑर्डर करो या यह वाली वीडियो एडिट करो।"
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

    @Volatile private var task = ""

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
        GoalAndSafetyMemory.setActiveGoal(goalText = job, targetPackage = "", status = "in_progress", ctx = ctx)
        keepAwake(true)
        Thread {
            try { loop(ctx, hands, job) }
            catch (e: Exception) {
                GoalAndSafetyMemory.completeActiveGoal(success = false, ctx = ctx)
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
        val clean = text.trim()
        if (clean.isEmpty()) return
        lastSay = clean
        Assistant.get(c).announce(clean)
    }

    private fun observe(hands: Hands): Triple<String, List<El>, String>? {
        val svc = hands.service ?: return null
        var root = svc.rootInActiveWindow
        if (root == null) {
            try {
                root = svc.windows.filter { it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION }
                    .sortedByDescending { if (it.isActive) 2 else if (it.isFocused) 1 else 0 }
                    .firstNotNullOfOrNull { it.root }
            } catch (_: Exception) {}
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
                } catch (_: Exception) {}
            }
            if (list.size >= 130) return
            val label = if (n.isPassword) "(password field)" else listOfNotNull(n.text?.toString()?.take(50), n.contentDescription?.toString()?.take(50))
                .filter { it.isNotBlank() }.joinToString(" | ")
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
                    if (e.id !in picked && pred(e)) { picked.add(e.id); c++ }
                }
            }
            take(10) { it.editable }
            take(32) { it.clickable && it.label.isNotEmpty() }
            take(8) { it.clickable && it.label.isEmpty() }
            take(55) { true }
            list.clear()
            raw.filter { it.id in picked }.forEachIndexed { i, e -> list.add(El(i + 1, e.node, e.label, e.r, e.clickable, e.editable)) }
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
        if (canDown || canUp) sb.append("(scrolling: more content below = ").append(if (canDown) "yes" else "no")
            .append(", more above = ").append(if (canUp) "yes" else "no").append(")\n")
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

    @Volatile private var planText = ""
    @Volatile private var progress = ""
    private var planThread: Thread? = null

    private var wl: android.os.PowerManager.WakeLock? = null

    private fun keepAwake(on: Boolean) {
        val c = appCtx ?: return
        try {
            wl?.let { if (it.isHeld) it.release() }
            wl = null
            if (on) {
                val pm = c.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
                @Suppress("DEPRECATION")
                val w = pm.newWakeLock(android.os.PowerManager.SCREEN_BRIGHT_WAKE_LOCK or android.os.PowerManager.ACQUIRE_CAUSES_WAKEUP, "zyro:agent")
                w.acquire(16 * 60_000L)
                wl = w
            }
        } catch (_: Exception) {}
    }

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

    private fun ytFastDownload(ctx: Context, hands: Hands, q: String, latest: Boolean, low144: Boolean): String? {
        fun fl(m: String) { try { Assistant.get(ctx).note("⚙ fast download: $m") } catch (_: Exception) { } }
        val e = java.net.URLEncoder.encode(q, "UTF-8")
        val sp = if (latest) "&sp=CAISAhAB" else "&sp=EgIQAQ%253D%253D"
        try {
            val i = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://www.youtube.com/results?search_query=$e$sp"))
            i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            i.setPackage("com.google.android.youtube")
            ctx.startActivity(i)
        } catch (_: Exception) { fl("could not open the search link"); return null }
        val dm = ctx.resources.displayMetrics
        fun moreBtns(els: List<El>) = els.filter {
            val l = low(it.label)
            (l.contains("more options") || l.contains("action menu") || l == "more") && it.r.top > dm.heightPixels * 0.2 && it.r.centerX() > dm.widthPixels * 0.75
        }.sortedBy { it.r.top }
        var dl: El? = null
        val dlPick = { els: List<El> -> els.firstOrNull { val l = low(it.label); l.contains("download") && !l.contains("downloads") && !l.contains("downloaded") } }
        for (idx in 0..3) {
            val more = waitEl(hands, if (idx == 0) 9_000 else 2500) { els -> moreBtns(els).getOrNull(idx) } ?: break
            Thread.sleep(500)
            tapEl(hands, more)
            dl = waitEl(hands, 2200, dlPick)
            if (dl == null) {
                hands.tap(more.r.centerX(), more.r.centerY())
                dl = waitEl(hands, 1800, dlPick)
            }
            if (dl != null) break
            val o = observe(hands)
            val sheet = o?.second?.any { val l = low(it.label); l.contains("share") || l.contains("report") || l.contains("save to") || l.contains("play next") } == true
            fl("video ${idx + 1}: its menu has no 'Download video'" + (if (sheet) " (live or not allowed); trying the next video" else ""))
            if (sheet) { hands.press("back"); Thread.sleep(450) }
        }
        if (dl == null) {
            val seen = try { (observe(hands)?.second ?: emptyList()).map { it.label.trim().take(20) }.filter { it.isNotEmpty() }.distinct().take(14).joinToString(" | ") } catch (_: Exception) { "" }
            fl("step 1/2 failed. On screen: $seen")
            return null
        }
        tapEl(hands, dl)
        val want = if (low144) "144p" else "360p"
        val opt = waitEl(hands, 2600) { els -> els.firstOrNull { low(it.label).contains(want) } }
        if (opt != null) {
            tapEl(hands, opt)
            Thread.sleep(250)
            val go = waitEl(hands, 1600) { els -> els.filter { low(it.label).trim() == "download" }.maxByOrNull { it.r.top } }
            if (go != null) tapEl(hands, go)
            else {
                val c = waitEl(hands, 1400) { els -> els.firstOrNull { low(it.label).trim() == "cancel" } }
                if (c == null) { fl("step 4 failed: dialog has no Download or Cancel button"); return null }
                hands.tap(c.r.centerX() + (dm.widthPixels * 0.457).toInt(), c.r.centerY())
                fl("pressed the spot right of Cancel")
            }
        } else fl("no quality dialog; assumed the download started directly")
        Thread.sleep(600)
        AppContextMemory.recordTaskOutcome("youtube download $q", "com.google.android.youtube", "YouTube", true, "fast download $want", ctx)
        return "डाउनलोड शुरू हो गया ($want)। YouTube में You टैब, फिर Downloads में दिखेगा।"
    }

    private val IG_STOP = setOf("instagram", "insta", "इंस्टाग्राम", "इंस्टा", "account", "अकाउंट", "profile", "प्रोफाइल", "id", "आईडी", "wala", "wali", "वाला", "वाली", "ka", "ki", "ko", "ke",
        "ye", "yeh", "ise", "is", "isko", "इसको", "इसे", "reel", "reels", "रील", "रील्स", "search", "dhundo", "dhoondo", "khojo", "ढूंढो", "ढूँढो", "खोजो", "karo", "kar", "करो", "कर", "tab", "टैब")

    private fun igQuick(ctx: Context, hands: Hands, jl: String): String? {
        val named = jl.contains("instagram") || jl.contains("insta") || jl.contains("इंस्टा")
        val reelWord = (jl.contains("reel") || jl.contains("रील")) && !jl.contains("youtube") && !jl.contains("यूट्यूब")
        if (!named && !reelWord) return null
        val padded = " $jl "
        if (listOf(" aur ", " और ", " phir ", " फिर ", " then ", " and ", "whatsapp", "व्हाट्सएप", "bhej", "भेज", "comment", "कमेंट", "message", "मैसेज", "post", "पोस्ट", "delete", "डिलीट", "log out", "logout", "password").any { padded.contains(it) }) return null
        fun has(vararg k: String) = k.any { jl.contains(it) }
        val dm = ctx.resources.displayMetrics
        val w = dm.widthPixels
        val h = dm.heightPixels
        fun fl(m: String) { try { Assistant.get(ctx).note("⚙ insta: $m") } catch (_: Exception) { } }
        val wantDl = has("download", "डाउनलोड")
        val wantLike = has("like", "लाइक")
        val wantSave = !wantDl && has("save", "सेव")
        val wantNext = has("next", "agli", "अगली", "अगला", "agla", "dusri", "दूसरी", "skip")
        val wantSearch = !wantDl && has("search", "dhund", "dhond", "ढूं", "ढूँ", "khoj", "खोज")
        val openWord = has("khol", "खोल", "open", "chala", "चला", "dekh", "देख", "dikha", "दिखा", "laga", "लगा", "play")
        val tabName = when {
            has("reel", "रील") -> 1
            has("message", "मैसेज", "inbox", "dm") -> 2
            has("saved", "सेव्ड") -> 5
            has("profile", "प्रोफाइल") -> 4
            has("home", "होम", "feed", "फीड") -> 0
            else -> -1
        }
        val acting = wantDl || wantLike || wantSave || wantNext
        if (!acting && !wantSearch && !(openWord && (tabName >= 0 || named))) return null

        val r = openSmart(hands, "instagram")
        if (!r.startsWith("Opened")) return null
        Thread.sleep(800)
        fun bottomTab(i: Int, names: List<String>): String {
            val el = waitEl(hands, 4500) { els -> els.firstOrNull { e -> e.r.top > h * 0.84 && e.r.bottom < h * 0.97 && names.any { low(e.label).trim().startsWith(it) } } }
            if (el != null) return tapEl(hands, el)
            return hands.tap(((i * 2 + 1) * w) / 10, (h * 0.917).toInt())
        }
        fun goTab(t: Int) {
            when (t) {
                0 -> bottomTab(0, listOf("home"))
                1 -> bottomTab(1, listOf("reels", "reel"))
                2 -> bottomTab(2, listOf("messages", "message", "direct"))
                3 -> bottomTab(3, listOf("search", "explore"))
                4 -> bottomTab(4, listOf("profile"))
            }
        }
        fun rightEdge(vararg keys: String): El? = waitEl(hands, 3200) { els ->
            els.firstOrNull { e -> e.r.centerX() > w * 0.8 && e.r.centerY() > h * 0.12 && e.r.centerY() < h * 0.9 && keys.any { k -> low(e.label).trim().startsWith(k) } }
        }

        if (wantLike || wantSave || wantDl || wantNext) {
            if (openWord && has("reel", "रील") && !wantNext) { goTab(1); Thread.sleep(1300) }
            if (wantNext) {
                hands.swipe(w / 2, (h * 0.75).toInt(), w / 2, (h * 0.25).toInt(), 250)
                Thread.sleep(800)
                if (!wantLike && !wantSave && !wantDl) return "अगली रील।"
            }
            if (wantLike) {
                val liked = rightEdge("liked", "unlike")
                if (liked != null) return "ये रील पहले से लाइक है।"
                val el = rightEdge("like")
                if (el == null) { fl("like button not found"); return null }
                tapEl(hands, el); Thread.sleep(450)
                return "लाइक कर दिया।"
            }
            if (wantSave) {
                val el = rightEdge("save", "add to saved", "bookmark")
                if (el == null) { fl("save button not found"); return null }
                tapEl(hands, el); Thread.sleep(450)
                return "सेव कर दिया।"
            }
            if (wantDl) {
                val sh = rightEdge("share", "send") ?: run { fl("share button not found"); return null }
                tapEl(hands, sh)
                var dl: El? = null
                for (i in 0 until 4) {
                    dl = waitEl(hands, if (i == 0) 3200 else 1100) { els -> els.firstOrNull { e -> val l = low(e.label).trim(); l.startsWith("download") && !l.startsWith("downloads") && e.r.top > h * 0.55 } }
                    if (dl != null) break
                    hands.swipe((w * 0.85).toInt(), (h * 0.92).toInt(), (w * 0.15).toInt(), (h * 0.92).toInt(), 250)
                    Thread.sleep(450)
                }
                if (dl == null) { hands.press("back"); return "इस रील में Download का ऑप्शन नहीं है, बनाने वाले ने बंद किया है।" }
                tapEl(hands, dl)
                Thread.sleep(1300)
                return "डाउनलोड शुरू कर दिया, गैलरी में दिखेगा।"
            }
        }
        if (wantSearch) {
            val q = jl.split(Regex("[\\s,।.!?]+")).filter { it.isNotEmpty() && it !in FAST_STOP && it !in IG_STOP }.joinToString(" ")
            if (q.isEmpty() || q.split(" ").size > 5) return null
            goTab(3)
            val box = waitEl(hands, 4500) { els -> els.firstOrNull { e -> e.r.top < h * 0.25 && low(e.label).contains("search") } } ?: run { fl("search box not found"); return null }
            tapEl(hands, box); Thread.sleep(450)
            hands.typeText(q)
            val first = q.split(" ")[0]
            val res = waitEl(hands, 5500) { els -> els.firstOrNull { e -> !e.editable && e.r.top > h * 0.12 && e.r.top < h * 0.6 && low(e.label).contains(first) && !low(e.label).contains("search") } }
            if (res == null) { fl("no result row for $q"); return null }
            tapEl(hands, res); Thread.sleep(1000)
            return "$q का अकाउंट खोल दिया।"
        }
        if (tabName == 5) {
            goTab(4)
            val menu = waitEl(hands, 4500) { els -> els.firstOrNull { e -> e.r.top < h * 0.15 && e.r.centerX() > w * 0.85 && (low(e.label).contains("menu") || low(e.label).contains("options") || low(e.label).contains("settings")) } }
            if (menu == null) hands.tap((w * 0.93).toInt(), (h * 0.075).toInt()) else tapEl(hands, menu)
            val sv = waitEl(hands, 3500) { els -> els.firstOrNull { e -> low(e.label).trim().startsWith("saved") } } ?: return null
            tapEl(hands, sv)
            return "Saved खोल दिया।"
        }
        if (tabName >= 0) { goTab(tabName); return when (tabName) { 1 -> "Reels खोल दी।"; 2 -> "Messages खोल दिए।"; 4 -> "Profile खोल दी।"; else -> "Home खोल दिया।" } }
        return "Instagram खोल दिया।"
    }

    private val WA_STOP = setOf("whatsapp", "व्हाट्सएप", "व्हाट्सऐप", "वॉट्सऐप", "वाट्सएप", "chat", "चैट", "chats", "kholo", "खोलो", "khol", "खोल", "open", "karo", "kar", "करो", "कर", "ka", "ki", "ke", "ko", "का", "की", "के", "को",
        "dikha", "dikhao", "दिखाओ", "dekho", "देखो", "status", "स्टेटस", "wala", "wali", "वाला", "वाली", "me", "mein", "में", "pe", "par", "पर", "se", "से", "ye", "is", "isko", "tab", "टैब", "unread", "favorites", "groups")

    private fun waQuick(ctx: Context, hands: Hands, jl: String): String? {
        if (!(jl.contains("whatsapp") || jl.contains("व्हाट्सएप") || jl.contains("व्हाट्सऐप") || jl.contains("वॉट्सऐप") || jl.contains("वाट्सएप"))) return null
        val padded = " $jl "
        if (listOf(" aur ", " और ", " phir ", " फिर ", " then ", " and ", "bhej", "भेज", "send", "likh", "लिख", "message", "मैसेज", "call", "कॉल", "voice", "वॉइस", "block", "ब्लॉक", "delete", "डिलीट", "clear", "post", "पोस्ट", "payment", "पेमेंट", "password", "logout", "log out", "download", "डाउनलोड").any { padded.contains(it) }) return null
        fun has(vararg k: String) = k.any { jl.contains(it) }
        val dm = ctx.resources.displayMetrics
        val w = dm.widthPixels
        val h = dm.heightPixels
        fun fl(m: String) { try { Assistant.get(ctx).note("⚙ whatsapp: $m") } catch (_: Exception) { } }
        val chip = when {
            has("unread", "अनरीड", "अनपढ़ी") -> "unread"
            has("favorite", "favourite", "फेवरेट") -> "favorites"
            has("group", "ग्रुप") -> "groups"
            else -> ""
        }
        val tab = when {
            has("calls", "call history", "call log", "कॉल हिस्ट्री", "कॉल लॉग") -> 3
            has("communit", "कम्युनिटी") -> 2
            has("updates", "अपडेट", "status", "स्टेटस") -> 1
            has("settings", "सेटिंग") -> 9
            else -> 0
        }
        val q = jl.split(Regex("[\\s,।.!?]+")).filter { it.isNotEmpty() && it !in FAST_STOP && it !in WA_STOP }.joinToString(" ")
        val openChat = has("chat", "चैट") && q.isNotEmpty() && chip.isEmpty()
        val statusOf = has("status", "स्टेटस") && q.isNotEmpty()
        val openWord = has("khol", "खोल", "open", "dikha", "दिखा", "dekh", "देख", "chala", "चला", "laga", "लगा", "show")
        if (!openWord && !openChat && !statusOf) return null
        if (q.split(" ").size > 4) return null

        val r = openSmart(hands, "whatsapp")
        if (!r.startsWith("Opened")) return null
        Thread.sleep(800)
        val tabNames = listOf("chats", "updates", "communities", "calls")
        fun bottomTab(i: Int): Boolean {
            for (attempt in 0 until 3) {
                val el = waitEl(hands, if (attempt == 0) 2800 else 1600) { els -> els.firstOrNull { e -> e.r.top > h * 0.84 && e.r.bottom < h * 0.97 && low(e.label).trim().startsWith(tabNames[i]) } }
                if (el != null) { tapEl(hands, el); return true }
                hands.press("back"); Thread.sleep(450)
            }
            hands.tap(((i * 2 + 1) * w) / 8, (h * 0.915).toInt())
            return true
        }
        fun menuSettings(): String? {
            val more = waitEl(hands, 3500) { els -> els.firstOrNull { e -> e.r.top < h * 0.14 && e.r.centerX() > w * 0.88 && (low(e.label).contains("more options") || low(e.label).contains("menu")) } }
            if (more == null) hands.tap((w * 0.95).toInt(), (h * 0.075).toInt()) else tapEl(hands, more)
            val st = waitEl(hands, 3500) { els -> els.firstOrNull { e -> low(e.label).trim() == "settings" } } ?: run { fl("Settings item not found"); return null }
            tapEl(hands, st)
            return "WhatsApp Settings खोल दी।"
        }

        if (tab == 9) { bottomTab(0); return menuSettings() }
        if (statusOf) {
            bottomTab(1)
            val row = waitEl(hands, 4500) { els -> els.firstOrNull { e -> !e.editable && e.r.top > h * 0.12 && e.r.top < h * 0.65 && low(e.label).contains(q) } }
            if (row == null) { fl("no status matching $q"); return null }
            tapEl(hands, row)
            return "$q का स्टेटस खोल दिया।"
        }
        if (tab > 0) {
            bottomTab(tab)
            return when (tab) { 1 -> "Updates खोल दिए।"; 2 -> "Communities खोल दीं।"; else -> "Calls खोल दीं।" }
        }
        bottomTab(0)
        if (chip.isNotEmpty()) {
            val ch = waitEl(hands, 3500) { els -> els.firstOrNull { e -> e.r.top > h * 0.12 && e.r.top < h * 0.35 && low(e.label).contains(chip) } }
            if (ch == null) { fl("filter chip '$chip' not found"); return null }
            tapEl(hands, ch)
            return "WhatsApp $chip खोल दिए।"
        }
        if (q.isEmpty()) return "WhatsApp खोल दिया।"
        val box = waitEl(hands, 3500) { els -> els.firstOrNull { e -> e.editable || (e.r.top < h * 0.25 && low(e.label).contains("search")) } }
        if (box != null) { tapEl(hands, box); Thread.sleep(350); hands.typeText(q) }
        else { fl("search box not found; scanning visible chats") }
        val row = waitEl(hands, 4500) { els -> els.firstOrNull { e -> !e.editable && e.r.top > h * 0.12 && e.r.top < h * 0.78 && low(e.label).contains(q) && !low(e.label).contains("search") } }
        if (row == null) { fl("no chat matching $q"); return null }
        tapEl(hands, row)
        return "$q की चैट खोल दी।"
    }

    private fun deepOpen(ctx: Context, hands: Hands, app: String, q: String): String? {
        fun fl(m: String) { try { Assistant.get(ctx).note("⚙ fast path: $m") } catch (_: Exception) { } }
        val e = java.net.URLEncoder.encode(q, "UTF-8")
        val uri: String
        val pkg: String?
        val spoken: String
        when (app) {
            "youtube" -> {
                val ql = low(q)
                val shorts = ql.contains("shorts") || ql.contains("short") || ql.contains("शॉर्ट्स") || ql.contains("शॉर्ट") || ql.contains("शार्ट्स") || ql.contains("reels") || ql.contains("रील्स")
                uri = if (shorts) "https://www.youtube.com/shorts" else "https://www.youtube.com/results?search_query=$e"
                pkg = "com.google.android.youtube"
                spoken = if (shorts) "YouTube Shorts खोल दिए।" else "YouTube पर $q खोल दिया।"
            }
            "maps" -> {
                uri = "https://www.google.com/maps/search/?api=1&query=$e"
                pkg = "com.google.android.apps.maps"
                spoken = "Maps पर $q खोल दिया।"
            }
            "spotify" -> {
                uri = "https://open.spotify.com/search/$e"
                pkg = "com.spotify.music"
                spoken = "Spotify पर $q खोल दिया।"
            }
            "amazon" -> {
                uri = "https://www.amazon.in/s?k=$e"
                pkg = "com.amazon.mShop.android.shopping"
                spoken = "Amazon पर $q खोल दिया।"
            }
            "flipkart" -> {
                uri = "https://www.flipkart.com/search?q=$e"
                pkg = "com.flipkart.android"
                spoken = "Flipkart पर $q खोल दिया।"
            }
            "playstore" -> {
                uri = "https://play.google.com/store/search?q=$e&c=apps"
                pkg = "com.android.vending"
                spoken = "Play Store पर $q खोल दिया।"
            }
            "netflix" -> {
                uri = "https://www.netflix.com/search?q=$e"
                pkg = "com.netflix.mediaclient"
                spoken = "Netflix पर $q खोल दिया।"
            }
            "reddit" -> {
                uri = "https://www.reddit.com/search/?q=$e"
                pkg = "com.reddit.frontpage"
                spoken = "Reddit पर $q खोल दिया।"
            }
            "pinterest" -> {
                uri = "https://www.pinterest.com/search/pins/?q=$e"
                pkg = "com.pinterest"
                spoken = "Pinterest पर $q खोल दिया।"
            }
            "google" -> {
                uri = "https://www.google.com/search?q=$e"
                pkg = null
                spoken = "$q सर्च कर दिया।"
            }
            else -> return null
        }
        try {
            val i = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(uri))
            i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            if (pkg != null) i.setPackage(pkg)
            ctx.startActivity(i)
            Thread.sleep(700)
            val o = observe(hands)
            val curPkg = o?.first ?: ""
            val n = o?.second?.size ?: 0
            if (pkg != null && curPkg != pkg) {
                fl("opened link, but app is '$curPkg' instead of $app ($n elements); falling back to AI")
                return null
            }
            if (n < 3) {
                fl("opened $app, but screen looks empty ($n elements); falling back to AI")
                return null
            }
            AppContextMemory.recordTaskOutcome("open $q", curPkg.ifBlank { pkg ?: "browser" }, app, true, "deepOpen", ctx)
            return spoken
        } catch (ex: Exception) {
            fl("deep link failed (${ex.javaClass.simpleName}); falling back to AI")
            return null
        }
    }

    private fun fastPlan(ctx: Context, job: String) {
        planText = ""
        progress = ""
        planThread = Thread {
            try {
                val p = Brain.quickText(
                    "Android screen agent. Task: \"$job\".\n" +
                        "Write a short numbered plan (max 6 steps, 8 words each). Plain text only.", 220
                )
                if (!cancelled && !p.isNullOrBlank()) planText = p.trim()
            } catch (_: Exception) {}
        }.apply { isDaemon = true; start() }
    }

    private fun loop(ctx: Context, hands: Hands, job: String) {
        val jl = low(job)
        val igRes = igQuick(ctx, hands, jl)
        if (igRes != null) {
            GoalAndSafetyMemory.completeActiveGoal(success = true, ctx = ctx)
            say(igRes)
            return
        }
        val waRes = waQuick(ctx, hands, jl)
        if (waRes != null) {
            GoalAndSafetyMemory.completeActiveGoal(success = true, ctx = ctx)
            say(waRes)
            return
        }
        val ytDl = ytDownloadPlan(jl)
        if (ytDl != null) {
            val fastDl = ytFastDownload(ctx, hands, ytDl.first, ytDl.second, ytDl.third)
            if (fastDl != null) {
                GoalAndSafetyMemory.completeActiveGoal(success = true, ctx = ctx)
                say(fastDl)
                return
            }
        }
        val guess = fastGuess(jl)
        if (guess != null) {
            val fast = deepOpen(ctx, hands, guess.first, guess.second)
            if (fast != null) {
                GoalAndSafetyMemory.completeActiveGoal(success = true, ctx = ctx)
                say(fast)
                return
            }
        }
        val isVideoEdit = AutonomousSkills.isVideoEditCommand(jl)
        val sourceReport = if (isVideoEdit) {
            val rep = AutonomousSkills.inspectClipSource(job)
            if (!rep.hasUsableClips) {
                val srcAction = AutonomousSkills.sourceMissingClips(ctx, job)
                try { Assistant.get(ctx).note("⚙ step 1 source: $srcAction") } catch (_: Exception) {}
                Thread.sleep(900)
            }
            rep
        } else null
        var editorLaunchedInStep2 = false
        if (isVideoEdit && sourceReport?.hasUsableClips == true) {
            val step2Msg = PlaybookRunner.launchStep2Editor(ctx, job)
            editorLaunchedInStep2 = step2Msg.startsWith("Launched")
            try { Assistant.get(ctx).note("⚙ step 2 editor: $step2Msg") } catch (_: Exception) {}
            Thread.sleep(1100)
        }
        val zeroStepBrief = AutonomousSkills.prepareZeroStepBrief(job, ctx)
        fastPlan(ctx, job)
        val history = ArrayList<String>()
        if (sourceReport != null) {
            history.add("Step 1 (Source): ${sourceReport.summary}")
        }
        if (editorLaunchedInStep2) {
            val ed = AutonomousSkills.resolveEditorTarget(ctx, job)
            history.add("Step 2 (Editor): opened ${ed.label} (${ed.packageName})")
        }
        var lastSig = ""
        var same = 0
        var lastAction = ""
        val seen = HashMap<String, Int>()
        var visionUsed = false
        var apiMisses = 0
        val maxSteps = if (AutonomousSkills.isAutonomousSkillCommand(jl) || isVideoEdit) 42 else 36

        var step = 1
        while (step <= maxSteps) {
            if (cancelled) {
                GoalAndSafetyMemory.completeActiveGoal(success = false, ctx = ctx)
                say("रोक दिया।")
                return
            }
            val obs = observe(hands)
            if (obs == null) {
                Thread.sleep(700)
                step++
                continue
            }
            val (pkg, els, screen) = obs
            val hit = reflex(hands, els)
            if (hit != null) {
                history.add("Step $step: auto-dismissed \"$hit\"")
                Thread.sleep(600)
                step++
                continue
            }
            if (pkg in BLOCKED_PKGS) {
                GoalAndSafetyMemory.completeActiveGoal(success = false, ctx = ctx)
                say("यह स्क्रीन संवेदनशील है, यहाँ मैं आगे नहीं बढ़ूँगा। आप खुद कर लें।")
                return
            }

            val sig = "$pkg|${els.take(12).joinToString("/") { it.label.take(18) }}"
            if (sig == lastSig) same++ else { same = 0; lastSig = sig }
            val count = (seen[sig] ?: 0) + 1
            seen[sig] = count

            val p = planText
            val planBlock = if (p.isNotEmpty()) "\nPlan:\n$p\n" else ""
            val progBlock = if (progress.isNotEmpty()) "Progress so far: $progress\n" else ""
            val skillBlock = AutonomousSkills.buildSkillContext(job, pkg, ctx)

            val prompt = buildString {
                append("You are Zyro, an autonomous Android screen agent in India.\n")
                append("Goal: \"")
                append(job)
                append("\"\n")
                append(zeroStepBrief)
                append('\n')
                if (skillBlock.isNotBlank()) {
                    append(skillBlock)
                    append('\n')
                }
                append("Step ")
                append(step)
                append("/")
                append(maxSteps)
                append(". Current app: ")
                append(pkg)
                append('\n')
                append(planBlock)
                append(progBlock)
                if (history.isNotEmpty()) {
                    append("Recent:\n")
                    append(history.takeLast(6).joinToString("\n"))
                    append('\n')
                }
                if (same >= 2 || count >= 3) {
                    append("NOTE: screen has not changed (")
                    append(same)
                    append(" times, seen ")
                    append(count)
                    append(" times). Try a DIFFERENT element, scroll, or back.\n")
                }
                append("Screen elements:\n")
                append(screen)
                append('\n')
                append("Reply with ONE JSON object only (no markdown, no extra text):\n")
                append("{\"thought\":\"short reason\",\"progress\":\"what is done so far (or empty)\",\"action\":\"tap|type|scroll|back|home|open_app|wait|ask_user|done\",\"id\":number,\"text\":\"...\",\"dir\":\"down|up\",\"app\":\"...\",\"say\":\"...\"}\n")
                append("Rules:\n")
                append("- tap: needs \"id\". Use \"type\" for typing into an input field (\"id\" optional if one is focused, \"text\" required).\n")
                append("- scroll: \"dir\" is \"down\" or \"up\".\n")
                append("- open_app: \"app\" is app name or package.\n")
                append("- ask_user: ONLY when login, OTP, password, account choice, or an unclear preference genuinely needs the user; put question in \"say\".\n")
                append("- done: ONLY when the goal is genuinely achieved on screen; put spoken summary in \"say\".\n")
                append("- For autonomous editing/social/news tasks, execute steps proactively rather than asking how to proceed.")
            }

            val raw = askGemini(ctx, prompt)
            if (raw == null) {
                apiMisses++
                history.add("Step $step: temporary model timeout/empty response")
                if (apiMisses >= 5) {
                    GoalAndSafetyMemory.completeActiveGoal(success = false, ctx = ctx)
                    say("जवाब नहीं मिल पाया, काम रोक रहा हूँ।")
                    return
                }
                Thread.sleep(1000)
                step++
                continue
            }
            apiMisses = 0
            val obj = parseJson(raw)
            if (obj == null) {
                history.add("Step $step: bad output")
                step++
                continue
            }
            val thought = obj.optString("thought")
            val prog = obj.optString("progress").trim()
            if (prog.isNotEmpty()) progress = prog
            val act = low(obj.optString("action").trim())
            val id = obj.optInt("id", -1)
            val text = obj.optString("text")
            val dir = if (low(obj.optString("dir")) == "up") "up" else "down"
            val appName = obj.optString("app").trim()
            val sayMsg = obj.optString("say").trim()

            if (act == "done") {
                val msg = if (sayMsg.isNotEmpty()) sayMsg else "काम पूरा हो गया।"
                AppContextMemory.recordTaskOutcome(job, pkg, appName.ifBlank { pkg }, true, msg, ctx)
                GoalAndSafetyMemory.completeActiveGoal(success = true, ctx = ctx)
                say(msg)
                return
            }
            if (act == "ask_user") {
                val q = if (sayMsg.isNotEmpty()) sayMsg else "क्या करूँ, बताइए?"
                val ans = askUser(q)
                if (ans == null) {
                    GoalAndSafetyMemory.completeActiveGoal(success = false, ctx = ctx)
                    say("रोक दिया।")
                    return
                }
                history.add("Step $step: asked \"$q\" -> user replied \"$ans\"")
                step++
                continue
            }

            val target = els.firstOrNull { it.id == id }
            if ((act == "tap" || act == "type") && id != -1 && target == null) {
                history.add("Step $step: id $id not on screen")
                step++
                continue
            }
            val checkLabel = when (act) {
                "tap" -> target?.label ?: ""
                "type" -> "${target?.label ?: ""} $text"
                "open_app" -> appName
                else -> ""
            }
            if (risky(checkLabel)) {
                val desc = if (checkLabel.isNotBlank()) checkLabel else act
                if (!confirm("क्या मैं '$desc' कर दूँ?")) {
                    GoalAndSafetyMemory.completeActiveGoal(success = false, ctx = ctx)
                    say("ठीक है, रोक दिया।")
                    return
                }
            }

            val stepSig = "$act|$id|${low(text).take(16)}|$dir|${low(appName)}"
            if (stepSig == lastAction && same >= 3) {
                hands.press("back")
                history.add("Step $step: repeated action, pressed back")
                same = 0
                lastAction = ""
                Thread.sleep(900)
                step++
                continue
            }
            lastAction = stepSig

            if (act == "tap") {
                if (target == null) {
                    history.add("Step $step: missing id")
                    step++
                    continue
                }
                val how = tapEl(hands, target)
                history.add("Step $step: tap #${target.id} \"${target.label.take(24)}\" ($how) [$thought]")
                Thread.sleep(1100)
            } else if (act == "type") {
                if (text.isEmpty()) {
                    history.add("Step $step: empty text")
                    step++
                    continue
                }
                if (target != null && !target.editable) {
                    tapEl(hands, target)
                    Thread.sleep(500)
                } else if (target != null) {
                    tapEl(hands, target)
                    Thread.sleep(250)
                }
                hands.typeText(text)
                history.add("Step $step: typed \"$text\"")
                Thread.sleep(1100)
            } else if (act == "scroll") {
                val dm = ctx.resources.displayMetrics
                val w = dm.widthPixels
                val h = dm.heightPixels
                if (dir == "down") hands.swipe(w / 2, (h * 0.72).toInt(), w / 2, (h * 0.28).toInt(), 350)
                else hands.swipe(w / 2, (h * 0.28).toInt(), w / 2, (h * 0.72).toInt(), 350)
                history.add("Step $step: scroll $dir")
                Thread.sleep(900)
            } else if (act == "back") {
                hands.press("back")
                history.add("Step $step: back")
                Thread.sleep(900)
            } else if (act == "home") {
                hands.press("home")
                history.add("Step $step: home")
                Thread.sleep(900)
            } else if (act == "open_app") {
                if (appName.isEmpty()) {
                    history.add("Step $step: missing app")
                    step++
                    continue
                }
                val res = openSmart(hands, appName)
                history.add("Step $step: open_app \"$appName\" -> $res")
                Thread.sleep(1500)
            } else if (act == "wait") {
                history.add("Step $step: wait")
                Thread.sleep(1500)
            } else {
                history.add("Step $step: unknown action \"$act\"")
            }

            if ((same >= 4 || count >= 4) && !visionUsed) {
                val now = System.currentTimeMillis()
                if (now - visionAsked > 60_000) {
                    visionAsked = now
                    visionUsed = true
                    say("स्क्रीन पर साफ़ नहीं दिख रहा, विज़न से देखता हूँ।")
                    val shot = takeShot(ctx, hands)
                    if (shot != null) {
                        val v = askVision(ctx, shot, job)
                        if (!v.isNullOrBlank()) {
                            history.add("Vision hint: $v")
                        }
                    }
                }
            }
            step++
        }
        AppContextMemory.recordTaskOutcome(job, "", "", false, "max steps reached", ctx)
        GoalAndSafetyMemory.completeActiveGoal(success = false, ctx = ctx)
        say("काफ़ी कोशिश की, पर काम पूरा नहीं हो पाया। आप चाहें तो थोड़ा और साफ़ बता दें।")
    }

    private fun tapEl(hands: Hands, el: El): String {
        if (el.clickable && performClick(el.node)) return "node"
        var p = el.node.parent
        var hops = 0
        while (p != null && hops < 4) {
            if (p.isClickable && performClick(p)) return "parent"
            p = p.parent
            hops++
        }
        hands.tap(el.r.centerX(), el.r.centerY())
        return "tap@${el.r.centerX()},${el.r.centerY()}"
    }

    private fun performClick(n: AccessibilityNodeInfo): Boolean {
        return try { n.performAction(AccessibilityNodeInfo.ACTION_CLICK) } catch (_: Exception) { false }
    }

    private fun reflex(hands: Hands, els: List<El>): String? {
        for (e in els) {
            val l = low(e.label).trim()
            if (l.isEmpty()) continue
            if (l in REFLEX_ALWAYS || REFLEX_ALWAYS.any { l.startsWith("$it ") || l.startsWith("$it,") }) {
                if (performClick(e.node)) return e.label
            }
            if (l in REFLEX_SOFT && e.r.top > 200) {
                if (performClick(e.node)) return e.label
            }
        }
        return null
    }

    private fun openSmart(hands: Hands, name: String): String {
        val c = appCtx ?: return hands.openApp(name)
        val nl = low(name).trim()
        val alias = when {
            nl.contains("youtube") || nl.contains("यूट्यूब") -> "com.google.android.youtube"
            nl.contains("whatsapp") || nl.contains("व्हाट्सएप") || nl.contains("व्हाट्सऐप") -> "com.whatsapp"
            nl.contains("instagram") || nl.contains("इंस्टाग्राम") || nl == "insta" -> "com.instagram.android"
            nl.contains("spotify") || nl.contains("स्पोटिफाई") -> "com.spotify.music"
            nl.contains("maps") || nl.contains("मैप") -> "com.google.android.apps.maps"
            nl.contains("gmail") || nl.contains("जीमेल") -> "com.google.android.gm"
            nl.contains("chrome") || nl.contains("क्रोम") -> "com.android.chrome"
            nl.contains("zomato") || nl.contains("ज़ोमैटो") || nl.contains("जोमैटो") -> "com.application.zomato"
            nl.contains("swiggy") || nl.contains("स्विगी") -> "in.swiggy.android"
            nl.contains("blinkit") || nl.contains("ब्लिंकिट") -> "com.grofers.customerapp"
            nl.contains("zepto") || nl.contains("ज़ेप्टो") -> "com.zeptoconeuro.app"
            nl.contains("amazon") || nl.contains("अमेज़न") || nl.contains("अमेजन") -> "in.amazon.mShop.android.shopping"
            nl.contains("flipkart") || nl.contains("फ्लिपकार्ट") -> "com.flipkart.android"
            nl.contains("netflix") || nl.contains("नेटफ्लिक्स") -> "com.netflix.mediaclient"
            nl.contains("telegram") || nl.contains("टेलीग्राम") -> "org.telegram.messenger"
            nl.contains("vn") || nl.contains("वीएन") -> "com.frontrow.vlog"
            nl.contains("capcut") || nl.contains("कैपकट") -> "com.lemon.lvoverseas"
            nl.contains("inshot") || nl.contains("इनशॉट") -> "com.camerasideas.instashot"
            nl.contains("youcut") || nl.contains("यूकट") -> "com.ryzenrise.youcut"
            nl.contains("kinemaster") || nl.contains("काइनमास्टर") -> "com.nexstreaming.app.kinemasterfree"
            else -> null
        }
        val pm = c.packageManager
        if (alias != null) {
            val intent = pm.getLaunchIntentForPackage(alias)
            if (intent != null) {
                intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                c.startActivity(intent)
                return "Opened $name"
            }
        }
        if (nl.contains("video maker") || nl.contains("वीडियो मेकर") || nl.contains("video editor") || nl.contains("वीडियो एडिटर")) {
            val resolved = PlaybookRunner.resolveInstalledEditor(c, name)
            if (resolved != null) {
                val intent = pm.getLaunchIntentForPackage(resolved.first)
                if (intent != null) {
                    intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    c.startActivity(intent)
                    return "Opened ${resolved.first}"
                }
            }
        }
        return hands.openApp(name)
    }

    private fun parseJson(raw: String): JSONObject? {
        var s = raw.trim()
        if (s.startsWith("```")) {
            val firstNl = s.indexOf('\n')
            if (firstNl > 0) s = s.substring(firstNl + 1)
            val lastFence = s.lastIndexOf("```")
            if (lastFence >= 0) s = s.substring(0, lastFence)
            s = s.trim()
        }
        val start = s.indexOf('{')
        val end = s.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return try { JSONObject(s.substring(start, end + 1)) } catch (_: Exception) { null }
    }

    private fun askGemini(ctx: Context, prompt: String): String? {
        val key = Prefs.apiKey.trim()
        if (key.isEmpty()) return null
        val direct = try {
            val url = java.net.URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=${java.net.URLEncoder.encode(key, "UTF-8")}")
            val conn = (url.openConnection() as java.net.HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 10_000
                readTimeout = 25_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }
            val body = JSONObject().apply {
                put("contents", org.json.JSONArray().put(JSONObject().put("parts", org.json.JSONArray().put(JSONObject().put("text", prompt)))))
                put("generationConfig", JSONObject().apply {
                    put("temperature", 0.2)
                    put("responseMimeType", "application/json")
                })
            }
            val raw = try {
                conn.outputStream.use { os -> os.write(body.toString().toByteArray(Charsets.UTF_8)) }
                if (conn.responseCode !in 200..299) null
                else conn.inputStream.use { ins -> java.io.BufferedReader(java.io.InputStreamReader(ins, "UTF-8")).use { it.readText() } }
            } finally {
                conn.disconnect()
            }
            raw?.let {
                JSONObject(it)
                    .optJSONArray("candidates")
                    ?.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts")
                    ?.optJSONObject(0)
                    ?.optString("text")
                    ?.trim()
            }
        } catch (_: Exception) { null }
        if (!direct.isNullOrEmpty()) return direct
        return try {
            Brain.quickJson(prompt, 400, 20000, false)?.trim()?.takeIf { it.isNotEmpty() }
        } catch (_: Exception) { null }
    }

    private fun takeShot(ctx: Context, hands: Hands): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val svc = hands.service ?: return null
        val latch = java.util.concurrent.CountDownLatch(1)
        var b64: String? = null
        try {
            svc.takeScreenshot(
                android.view.Display.DEFAULT_DISPLAY,
                ctx.mainExecutor,
                object : android.accessibilityservice.AccessibilityService.TakeScreenshotCallback {
                    override fun onSuccess(result: android.accessibilityservice.AccessibilityService.ScreenshotResult) {
                        try {
                            val bmp = android.graphics.Bitmap.wrapHardwareBuffer(result.hardwareBuffer, result.colorSpace)
                                ?.copy(android.graphics.Bitmap.Config.ARGB_8888, false)
                            result.hardwareBuffer.close()
                            if (bmp != null) {
                                val scaled = android.graphics.Bitmap.createScaledBitmap(bmp, (bmp.width * 0.5f).toInt().coerceAtLeast(1), (bmp.height * 0.5f).toInt().coerceAtLeast(1), true)
                                val out = java.io.ByteArrayOutputStream()
                                scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, 65, out)
                                b64 = android.util.Base64.encodeToString(out.toByteArray(), android.util.Base64.NO_WRAP)
                            }
                        } catch (_: Exception) {}
                        latch.countDown()
                    }
                    override fun onFailure(errorCode: Int) { latch.countDown() }
                }
            )
            latch.await(3, java.util.concurrent.TimeUnit.SECONDS)
        } catch (_: Exception) {}
        return b64
    }

    private fun askVision(ctx: Context, jpegBase64: String, job: String): String? {
        val key = Prefs.apiKey.trim()
        if (key.isEmpty()) return null
        return try {
            val url = java.net.URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=${java.net.URLEncoder.encode(key, "UTF-8")}")
            val conn = (url.openConnection() as java.net.HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 10_000
                readTimeout = 20_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }
            val parts = org.json.JSONArray()
                .put(JSONObject().put("inlineData", JSONObject().put("mimeType", "image/jpeg").put("data", jpegBase64)))
                .put(JSONObject().put("text", "Goal: \"$job\". Screen seems stuck. In 1 short sentence, what is on screen and what action/button should be tapped next?"))
            val body = JSONObject().apply {
                put("contents", org.json.JSONArray().put(JSONObject().put("parts", parts)))
                put("generationConfig", JSONObject().apply {
                    put("temperature", 0.2)
                    put("thinkingConfig", JSONObject().put("thinkingBudget", 0))
                })
            }
            val raw = try {
                conn.outputStream.use { os -> os.write(body.toString().toByteArray(Charsets.UTF_8)) }
                if (conn.responseCode !in 200..299) return null
                conn.inputStream.use { ins -> java.io.BufferedReader(java.io.InputStreamReader(ins, "UTF-8")).use { it.readText() } }
            } finally {
                conn.disconnect()
            }
            JSONObject(raw)
                .optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?.optJSONObject(0)
                ?.optString("text")
                ?.trim()
        } catch (_: Exception) { null }
    }
}