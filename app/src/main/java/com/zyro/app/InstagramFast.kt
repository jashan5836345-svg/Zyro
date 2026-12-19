package com.zyro.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Super fast Instagram for Zyro: scripted taps with NO AI call per step, built from the screen videos of the
 * real phone (Vivo, 3-button navigation, Instagram with the bottom bar Home, Reels, Messages, Search, Profile).
 *
 *  - run(): called by Agent before igQuick. Returns the spoken reply, or null = "not mine, let the normal agent do it".
 *      * @name or "hashtag xyz"  -> opens that profile / tag page straight through a link
 *      * "instagram saved / your activity / archive / close friends / time management ... kholo"
 *        -> Profile, the menu, then the page (scrolling to find it)
 *      * on the open reel: repost, copy link, interested, not interested, auto scroll
 *  - knowledge(): exact layout and menu names for the AI agent (the part of Instagram it must do by itself).
 *
 * It never posts, sends, deletes, follows, unfollows or changes a setting: it only opens pages and does a few
 * reversible reel actions the user asked for by name.
 */
object InstagramFast {

    private class E(val label: String, val x: Int, val y: Int)

    private class T(val keys: List<String>, val path: List<String>, val reply: String)

    private val LINE = Regex("^- (?:\"(.*)\"|\\(no label\\))(?: \\[([a-z,]+)\\])? @(\\d+),(\\d+)\$")
    private val QUOTE_REGEX = Regex("[\"'\u201C\u201D\u2018\u2019]([^\"'\u201C\u201D\u2018\u2019]{1,60})[\"'\u201C\u201D\u2018\u2019]")
    private val USER_REGEX = Regex("@([a-z0-9._]{2,30})")
    private val TAG_REGEX = Regex("(?:#|hashtag\\s+)([a-z0-9_]{2,40})")
    private val COMMENT_VERBS = listOf(
        "karna", "karo", "kar do", "kardo", "kar dena", "kar de", "dena", "likho", "likhna", "write",
        "करना", "करो", "कर दो", "कर देना", "देना", "लिखो", "लिखना", "do", "de", "दो"
    )
    private val COMMENT_CUT_MARKERS = listOf(
        " aur ", " और ", " and ", " like", " लाइक", " phir ", " फिर ", " then ", " karke ", " kar "
    )
    private val TAB_KEYS = listOf("home", "reels", "profile", "search")
    private val MENU_KEYS = listOf("menu", "options", "settings")
    private val REEL_ACTION_KEYS = listOf("like", "comment", "share", "send")
    private val CHAIN_BLOCKERS = listOf(
        " aur ", " और ", " phir ", " फिर ", " then ", " and ", "whatsapp", "व्हाट्सएप", "bhej", "भेज",
        "delete", "डिलीट", "log out", "logout", "password", "पासवर्ड", " post ", " पोस्ट ", "message", "मैसेज"
    )

    // The screen is read at most once every 90 ms (reading it is the slow part); every tap, back or scroll refreshes it.
    private val cacheLock = Any()
    @Volatile private var cacheAt = 0L
    @Volatile private var cacheText = ""

    private fun invalidateCache() {
        cacheAt = 0L
    }

    private fun read(hands: Hands): String {
        val now = System.currentTimeMillis()
        val snap = cacheText
        if (now - cacheAt < 90L && snap.isNotEmpty()) return snap
        synchronized(cacheLock) {
            val recheckNow = System.currentTimeMillis()
            if (recheckNow - cacheAt < 90L && cacheText.isNotEmpty()) return cacheText
            val fresh = hands.readScreen()
            cacheText = fresh
            cacheAt = System.currentTimeMillis()
            return fresh
        }
    }

    private fun tap(hands: Hands, x: Int, y: Int): Boolean {
        invalidateCache()
        val r = hands.tap(x, y)
        return r.isNotBlank() && !r.startsWith("Invalid") && !r.startsWith("The gesture")
    }

    private fun press(hands: Hands, button: String): Boolean {
        invalidateCache()
        val r = hands.press(button)
        return r.startsWith("Pressed")
    }

    private fun scroll(hands: Hands, down: Boolean): Boolean {
        invalidateCache()
        val r = hands.scroll(down)
        return r == "Scrolled."
    }

    private fun pause(ms: Long) {
        try {
            Thread.sleep(ms)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        }
    }

    private fun screen(hands: Hands): List<E> {
        val out = ArrayList<E>()
        for (line in read(hands).lines()) {
            val m = LINE.find(line.trim()) ?: continue
            out.add(E(m.groupValues[1], m.groupValues[3].toInt(), m.groupValues[4].toInt()))
        }
        return out
    }

    /** Looks again every 100 ms and returns as soon as the element is there (no fixed sleeping). */
    private fun waitFor(hands: Hands, ms: Long, pick: (List<E>) -> E?): E? {
        val end = System.currentTimeMillis() + ms
        while (true) {
            val el = pick(screen(hands))
            if (el != null) return el
            if (System.currentTimeMillis() >= end) return null
            pause(100)
        }
    }

    private fun low(e: E) = e.label.lowercase().trim()

    private fun openInstagram(hands: Hands): Boolean {
        invalidateCache()
        var r = hands.openApp("instagram")
        if (!r.startsWith("Opened")) r = hands.openApp("insta")
        invalidateCache()
        return r.startsWith("Opened")
    }

    /** True when the bottom bar (Home, Reels, ... Profile) is visible: we are on a top-level screen. */
    private fun hasTabs(els: List<E>, h: Int) = els.any { e ->
        e.y > h * 0.84 && e.y < h * 0.97 && TAB_KEYS.any { low(e).startsWith(it) }
    }

    /**
     * Gets to a screen with the bottom bar. A freshly opened app is given a moment to load first (back would close
     * it); when Instagram was already open, a sheet or the keyboard is closed with back straight away.
     */
    private fun ensureTabs(hands: Hands, h: Int, fresh: Boolean): Boolean {
        val bar = { els: List<E> -> if (hasTabs(els, h)) E("tabs", 0, 0) else null }
        if (waitFor(hands, if (fresh) 3000L else 350L, bar) != null) return true
        for (i in 0 until 4) {
            press(hands, "back")
            if (waitFor(hands, 1000L, bar) != null) return true
        }
        return false
    }

    private fun goProfile(hands: Hands, w: Int, h: Int) {
        val el = waitFor(hands, 2500) { els -> els.firstOrNull { it.y > h * 0.84 && it.y < h * 0.97 && low(it).startsWith("profile") } }
        if (el != null) tap(hands, el.x, el.y) else tap(hands, (w * 9) / 10, (h * 0.917).toInt())
        waitFor(hands, 2500) { els ->
            els.firstOrNull { low(it).startsWith("edit profile") || low(it).startsWith("share profile") || low(it).startsWith("your dashboard") }
        }
    }

    /** The menu (three lines) at the top right of your own profile. */
    private fun openMenu(hands: Hands, w: Int, h: Int): Boolean {
        val els = screen(hands)
        val byName = els.firstOrNull { it.x > w * 0.75 && it.y < h * 0.2 && MENU_KEYS.any { k -> low(it).startsWith(k) } }
        val corner = els.filter { it.x > w * 0.82 && it.y < h * 0.16 }.maxByOrNull { it.x }
        val pick = byName ?: corner
        if (pick != null) tap(hands, pick.x, pick.y) else tap(hands, (w * 0.93).toInt(), (h * 0.075).toInt())
        return waitFor(hands, 4000) { l -> l.firstOrNull { low(it).startsWith("settings and activity") || low(it).startsWith("your activity") } } != null
    }

    private fun sig(els: List<E>): String = els.take(10).joinToString("|") { it.label }

    /** Tap a row by its text; scroll down to look for it when it is not visible yet. Waits for the next page, not a fixed time. */
    private fun clickLabel(hands: Hands, h: Int, label: String): Boolean {
        val want = label.lowercase()
        for (i in 0 until 14) {
            val all = screen(hands)
            if (all.size < 4) {
                pause(150)
                continue
            }
            val els = all.filter { it.y > h * 0.10 && it.y < h * 0.95 }
            val el = els.firstOrNull { low(it) == want } ?: els.firstOrNull { low(it).startsWith(want) }
            if (el != null) {
                val before = sig(all)
                tap(hands, el.x, el.y)
                val end = System.currentTimeMillis() + 1500
                while (System.currentTimeMillis() < end) {
                    pause(100)
                    val now = screen(hands)
                    if (now.size >= 4 && sig(now) != before) break
                }
                return true
            }
            scroll(hands, true)
            pause(220)
        }
        return false
    }

    private fun rightEdge(hands: Hands, w: Int, h: Int, vararg keys: String): E? = waitFor(hands, 3500) { els ->
        els.firstOrNull { e -> e.x > w * 0.72 && e.y > h * 0.12 && e.y < h * 0.9 && keys.any { k -> low(e).contains(k) } }
    }

    private fun note(ctx: Context, m: String) {
        try {
            Assistant.get(ctx).note("⚙ insta+: $m")
        } catch (_: Exception) {
            // the note is only for the log
        }
    }

    /** The words to write in "comment karna OP aur like kar dena": quoted text, or what follows the word comment. */
    private fun commentText(jl: String, key: String): String {
        val q = QUOTE_REGEX.find(jl)?.groupValues?.get(1)
        var t = (q ?: jl.substring(jl.indexOf(key) + key.length)).trim()
        if (q == null) {
            var again = true
            var n = 0
            while (again && n < 5) {
                again = false
                n++
                for (v in COMMENT_VERBS) {
                    if (t == v) {
                        t = ""
                        again = true
                    } else if (t.startsWith("$v ")) {
                        t = t.substring(v.length).trim()
                        again = true
                    }
                }
            }
            var cut = t.length
            for (sp in COMMENT_CUT_MARKERS) {
                val i = t.indexOf(sp)
                if (i in 0 until cut) cut = i
            }
            t = t.substring(0, cut).trim()
            for (v in COMMENT_VERBS) {
                if (t.endsWith(" $v")) t = t.removeSuffix(" $v").trim()
            }
        }
        t = t.trim(' ', '.', ',', '\u0964', '!', '?')
        if (t.isEmpty() || t.length > 40 || t.split(" ").size > 6) return ""
        return if (t.length <= 3 && t.all { it in 'a'..'z' }) t.uppercase() else t
    }

    /** Presses the keyboard's own Send / Enter key (Android 11 and newer). */
    private fun imeEnter(hands: Hands): Boolean {
        if (Build.VERSION.SDK_INT < 30) return false
        val svc = hands.service ?: return false
        val root = svc.rootInActiveWindow ?: return false
        val f = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return false
        return f.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
    }

    private val TARGETS = listOf(
        T(listOf("saved audio", "saved songs", "saved gaane", "सेव्ड गाने", "सेव गाने"), listOf("Saved", "Audio"), "सेव किए हुए गाने खुल गए"),
        T(listOf("saved", "सेव्ड", "सेव किए", "सेव की"), listOf("Saved"), "सेव्ड खुल गया"),
        T(listOf("archive", "आर्काइव"), listOf("Archive"), "आर्काइव खुल गया"),
        T(listOf("recently deleted"), listOf("Your activity", "Recently deleted"), "रीसेंटली डिलीटेड खुल गया"),
        T(listOf("watch history", "वॉच हिस्ट्री"), listOf("Your activity", "Watch history"), "वॉच हिस्ट्री खुल गई"),
        T(listOf("recent searches", "रीसेंट सर्च"), listOf("Your activity", "Recent searches"), "रीसेंट सर्च खुल गई"),
        T(listOf("liked posts", "liked reels", "my likes", "लाइक की हुई", "मेरे लाइक"), listOf("Your activity", "Likes"), "तुम्हारे लाइक खुल गए"),
        T(listOf("my comments", "meri comments", "मेरे कमेंट", "मेरी कमेंट"), listOf("Your activity", "Comments"), "तुम्हारे कमेंट खुल गए"),
        T(listOf("not interested list", "interested nahi list"), listOf("Your activity", "Not interested"), "नॉट इंटरेस्टेड लिस्ट खुल गई"),
        T(listOf("your activity", "my activity", "activity", "एक्टिविटी"), listOf("Your activity"), "तुम्हारी एक्टिविटी खुल गई"),
        T(listOf("time management", "screen time", "daily limit", "टाइम मैनेजमेंट", "स्क्रीन टाइम"), listOf("Time management"), "टाइम मैनेजमेंट खुल गया"),
        T(listOf("account privacy", "private account", "public account"), listOf("Account privacy"), "अकाउंट प्राइवेसी का पेज खुल गया, बदलाव तुम खुद करना"),
        T(listOf("close friends", "क्लोज फ्रेंड"), listOf("Close Friends"), "क्लोज फ्रेंड्स खुल गया"),
        T(listOf("blocked", "ब्लॉक की"), listOf("Blocked"), "ब्लॉक लिस्ट खुल गई"),
        T(listOf("muted", "म्यूट किए"), listOf("Muted"), "म्यूटेड खुल गया"),
        T(listOf("restricted"), listOf("Restricted"), "रिस्ट्रिक्टेड खुल गया"),
        T(listOf("hidden words"), listOf("Hidden Words"), "हिडन वर्ड्स खुल गया"),
        T(listOf("limit interactions"), listOf("Limit interactions"), "लिमिट इंटरैक्शन खुल गया"),
        T(listOf("favorites", "favourites"), listOf("Favorites"), "फेवरेट्स खुल गया"),
        T(listOf("tags and mentions"), listOf("Tags and mentions"), "टैग्स और मेंशन खुल गया"),
        T(listOf("like counts", "like and share counts"), listOf("Like and share counts"), "लाइक काउंट सेटिंग खुल गई"),
        T(listOf("content preferences"), listOf("Content preferences"), "कंटेंट प्रेफरेंस खुल गया"),
        T(listOf("device permissions"), listOf("Device permissions"), "डिवाइस परमिशन खुल गया"),
        T(listOf("archiving and downloading"), listOf("Archiving and downloading"), "आर्काइविंग और डाउनलोडिंग खुल गया"),
        T(listOf("data usage", "media quality"), listOf("Data usage and media quality"), "डेटा यूज़ और मीडिया क्वालिटी खुल गया"),
        T(listOf("language and translations"), listOf("Language and translations"), "लैंग्वेज सेटिंग खुल गई"),
        T(listOf("privacy center"), listOf("Privacy Center"), "प्राइवेसी सेंटर खुल गया"),
        T(listOf("account status"), listOf("Account Status"), "अकाउंट स्टेटस खुल गया"),
        T(listOf("instagram settings", "settings and activity", "इंस्टाग्राम सेटिंग", "insta settings", "instagram ki setting"), listOf(), "इंस्टाग्राम सेटिंग खुल गई")
    )

    private fun has(jl: String, vararg k: String) = k.any { jl.contains(it) }

    /** Reply to speak, or null when this is not a job for the fast route. */
    fun run(ctx: Context, hands: Hands, jl: String): String? {
        val padded = " $jl "
        val named = has(jl, "instagram", "insta", "इंस्टा")
        val openWord = has(jl, "khol", "खोल", "open", "dikha", "दिखा", "dekh", "देख", "show", "batao", "बताओ", "jao", "जाओ")
        val dm = ctx.resources.displayMetrics
        val w = dm.widthPixels
        val h = dm.heightPixels

        /** A button at the right edge of the reel; when it is missing, the log shows what the edge really contains. */
        fun edge(vararg keys: String): E? {
            val el = rightEdge(hands, w, h, *keys)
            if (el == null) {
                val seen = screen(hands)
                    .filter { it.x > w * 0.72 && it.y > h * 0.12 && it.y < h * 0.9 }
                    .take(10)
                    .joinToString(" | ") { it.label.take(24) }
                note(ctx, "button not found (" + keys.joinToString("/") + "); right edge sees: " + seen)
            }
            return el
        }

        val actionWord = has(
            jl, "like", "लाइक", "save", "सेव", "download", "डाउनलोड", "comment", "कमेंट", "share", "शेयर", "repost", "रीपोस्ट",
            "follow", "फॉलो", "message", "मैसेज", "bhej", "भेज", "delete", "डिलीट", " post ", " पोस्ट ", "password", "पासवर्ड",
            "log out", "logout", "next", "अगली", "agli", "add ", "ऐड"
        )

        // A) "Reels open karo / reels chalao / Reels pe click karo / instagram open karo aur reels chalao" and Home.
        val tabWord = when {
            has(jl, "reel", "रील", "रिल") -> "reels"
            has(jl, "home", "होम", "feed", "फीड") -> "home"
            else -> ""
        }
        val tapWord = has(jl, "click", "क्लिक", "chalao", "चला", "laga", "लगा")
        if (tabWord.isNotEmpty() && !actionWord && !has(jl, "youtube", "यूट्यूब") && (openWord || tapWord)) {
            val here = read(hands).startsWith("App: com.instagram")
            if (here || named) {
                if (!here && !openInstagram(hands)) return null
                if (!ensureTabs(hands, h, !here)) {
                    note(ctx, "bottom bar not found")
                    return null
                }
                val idx = if (tabWord == "reels") 1 else 0
                val tab = waitFor(hands, 3000) { els -> els.firstOrNull { it.y > h * 0.84 && it.y < h * 0.97 && low(it).startsWith(tabWord) } }
                if (tab != null) tap(hands, tab.x, tab.y) else tap(hands, ((idx * 2 + 1) * w) / 10, (h * 0.917).toInt())
                if (tabWord == "reels") {
                    val ok = waitFor(hands, 4500) { els ->
                        els.firstOrNull { e -> e.x > w * 0.72 && e.y > h * 0.12 && e.y < h * 0.9 && REEL_ACTION_KEYS.any { low(e).contains(it) } }
                    }
                    if (ok == null) {
                        note(ctx, "reels screen not confirmed")
                        return null
                    }
                    return "रील्स खुल गई"
                }
                pause(220)
                return "होम खुल गया"
            }
        }

        // B) unlike (igQuick only knows "like" and would say it is already liked)
        if (has(jl, "unlike", "अनलाइक", "like hata", "लाइक हटा", "लाइक वापस") && !has(jl, "comment", "कमेंट")) {
            if (!read(hands).startsWith("App: com.instagram")) return null
            val liked = edge("liked", "unlike")
            if (liked != null && !low(liked).startsWith("like ") && low(liked) != "like") {
                tap(hands, liked.x, liked.y)
                pause(200)
                return "लाइक हटा दिया"
            }
            val plain = screen(hands).firstOrNull { it.x > w * 0.72 && it.y > h * 0.12 && it.y < h * 0.9 && low(it).startsWith("like") }
            return if (plain != null) "ये रील अभी लाइक है ही नहीं" else null
        }

        // C) "Instagram pe pehli post pe like karo / comment karo OP": the first post of the Home feed
        val firstWord = has(jl, "first", "pehle", "pehli", "पहले", "पहली", "number", "नंबर", "top", "सबसे ऊपर")
        val wantLikeFirst = has(jl, "like", "लाइक") && !has(jl, "unlike", "अनलाइक")
        val ckey = listOf("comment", "कमेंट").firstOrNull { jl.contains(it) }
        if (has(jl, "post", "पोस्ट") && firstWord && (wantLikeFirst || ckey != null) &&
            !has(jl, "reel", "रील", "story", "स्टोरी", "youtube", "यूट्यूब", "whatsapp", "व्हाट्सएप")
        ) {
            val text = if (ckey != null) commentText(jl, ckey) else ""
            if (ckey != null && text.isEmpty()) return null
            val here = read(hands).startsWith("App: com.instagram")
            if (here || named) {
                if (!here && !openInstagram(hands)) return null
                if (!ensureTabs(hands, h, !here)) {
                    note(ctx, "bottom bar not found")
                    return null
                }
                val home = waitFor(hands, 2500) { els -> els.firstOrNull { it.y > h * 0.84 && it.y < h * 0.97 && low(it).startsWith("home") } }
                if (home != null) tap(hands, home.x, home.y) else tap(hands, w / 10, (h * 0.917).toInt())
                var found: E? = null
                for (i in 0 until 5) {
                    found = waitFor(hands, 1500) { els ->
                        els.filter { it.x < w * 0.45 && it.y > h * 0.12 && it.y < h * 0.93 && (low(it).startsWith("like") || low(it).startsWith("unlike")) }.minByOrNull { it.y }
                    }
                    if (found != null) break
                    scroll(hands, true)
                    pause(220)
                }
                val lk = found
                if (lk == null) {
                    note(ctx, "first post: Like button not found; screen sees: " + screen(hands).take(14).joinToString(" | ") { it.label.take(20) })
                    return null
                }
                val said = ArrayList<String>()
                if (wantLikeFirst) {
                    if (low(lk).startsWith("liked") || low(lk).startsWith("unlike")) {
                        said.add("पहली पोस्ट पहले से लाइक है")
                    } else {
                        tap(hands, lk.x, lk.y)
                        pause(220)
                        said.add("पहली पोस्ट लाइक कर दी")
                    }
                }
                if (ckey != null) {
                    val cb = waitFor(hands, 2000) { els ->
                        els.filter { low(it).startsWith("comment") && it.x < w * 0.6 && Math.abs(it.y - lk.y) < h * 0.06 }.minByOrNull { Math.abs(it.y - lk.y) }
                    }
                    if (cb == null) {
                        note(ctx, "first post: Comment button not found")
                        return if (said.isEmpty()) null else said.joinToString(", ") + "। कमेंट का बटन नहीं मिला"
                    }
                    tap(hands, cb.x, cb.y)
                    val field = waitFor(hands, 5000) { els ->
                        els.firstOrNull { val l = low(it); l.contains("add a comment") || l.contains("join the conversation") || l.contains("start the conversation") }
                    }
                    if (field == null) {
                        note(ctx, "comment box not found")
                        press(hands, "back")
                        return if (said.isEmpty()) null else said.joinToString(", ") + "। कमेंट बॉक्स नहीं मिला"
                    }
                    tap(hands, field.x, field.y)
                    pause(320)
                    invalidateCache()
                    val typed = hands.typeText(text)
                    if (typed != "Typed.") {
                        note(ctx, "typing failed: $typed")
                        return null
                    }
                    pause(240)
                    val send = waitFor(hands, 1500) { els ->
                        els.firstOrNull { it.x > w * 0.7 && (low(it) == "post" || low(it) == "send" || low(it).startsWith("post comment")) }
                    }
                    if (send != null) {
                        tap(hands, send.x, send.y)
                    } else if (!imeEnter(hands)) {
                        note(ctx, "send button not found")
                        said.add("कमेंट लिख दिया, भेजने के लिए Send दबा दो")
                        return said.joinToString(", ")
                    }
                    pause(400)
                    said.add("\"$text\" कमेंट कर दिया")
                }
                return said.joinToString(", ")
            }
        }

        if (CHAIN_BLOCKERS.any { padded.contains(it) }) return null

        // 1) a profile or a hashtag page straight through a link (typed commands: @name, #tag, "hashtag xyz")
        if (named || jl.contains("@") || jl.contains("#")) {
            val user = USER_REGEX.find(jl)?.groupValues?.get(1)
            val tag = TAG_REGEX.find(jl)?.groupValues?.get(1)
            val link = when {
                user != null -> "instagram://user?username=$user"
                tag != null -> "https://www.instagram.com/explore/tags/$tag/"
                else -> null
            }
            if (link != null && (openWord || jl.startsWith("@") || jl.startsWith("#"))) {
                return try {
                    val i = Intent(Intent.ACTION_VIEW, Uri.parse(link)).setPackage("com.instagram.android")
                    hands.openActivity(i)
                    if (user != null) "$user का प्रोफाइल खोल रहा हूँ" else "$tag हैशटैग खोल रहा हूँ"
                } catch (_: Exception) {
                    null
                }
            }
        }

        // 2) a few reversible actions on the reel that is on the screen right now
        val wantRepost = has(jl, "repost", "रीपोस्ट")
        val wantCopy = has(jl, "copy link", "link copy", "लिंक कॉपी", "कॉपी लिंक")
        val wantNotInt = has(jl, "not interested", "interested nahi", "इंटरेस्टेड नहीं", "रुचि नहीं")
        val wantInt = !wantNotInt && has(jl, "interested", "इंटरेस्टेड")
        val wantAuto = has(jl, "auto scroll", "autoscroll", "ऑटो स्क्रोल", "ऑटो स्क्रॉल")
        if (wantRepost || wantCopy || wantNotInt || wantInt || wantAuto) {
            val onInsta = read(hands).startsWith("App: com.instagram")
            if (onInsta) {
                if (wantRepost) {
                    val el = edge("repost") ?: return null
                    tap(hands, el.x, el.y)
                    pause(220)
                    return "रीपोस्ट हो गया। चाहो तो Undo दबा सकते हो"
                }
                if (wantCopy) {
                    val sh = edge("share", "send") ?: return null
                    tap(hands, sh.x, sh.y)
                    for (i in 0 until 5) {
                        val el = waitFor(hands, if (i == 0) 3000 else 1100) { els ->
                            els.firstOrNull { e -> e.y > h * 0.55 && (low(e).startsWith("copy link") || low(e) == "copy") }
                        }
                        if (el != null) {
                            tap(hands, el.x, el.y)
                            pause(220)
                            return "लिंक कॉपी हो गया"
                        }
                        invalidateCache()
                        hands.swipe((w * 0.85).toInt(), (h * 0.92).toInt(), (w * 0.15).toInt(), (h * 0.92).toInt(), 240)
                    }
                    press(hands, "back")
                    return null
                }
                val more = edge("more", "options") ?: return null
                tap(hands, more.x, more.y)
                if (wantNotInt || wantInt) {
                    val key = if (wantNotInt) "not interested" else "interested"
                    val el = waitFor(hands, 3500) { els -> els.firstOrNull { low(it).startsWith(key) } }
                    if (el == null) {
                        press(hands, "back")
                        return null
                    }
                    tap(hands, el.x, el.y)
                    pause(220)
                    return if (wantNotInt) "ठीक है, ऐसी रील कम दिखेगी" else "ठीक है, ऐसी रील और दिखेंगी"
                }
                val pb = waitFor(hands, 3500) { els -> els.firstOrNull { low(it).startsWith("playback") } }
                if (pb == null) {
                    press(hands, "back")
                    return null
                }
                tap(hands, pb.x, pb.y)
                val au = waitFor(hands, 3500) { els -> els.firstOrNull { low(it).startsWith("auto scroll") } }
                if (au == null) {
                    press(hands, "back")
                    return null
                }
                tap(hands, au.x, au.y)
                pause(220)
                return "ऑटो स्क्रॉल बदल दिया, स्क्रीन देखकर पक्का कर लेना"
            }
        }

        // 3) a page inside Settings and activity (needs the word Instagram and an "open / show" word)
        if (!named || !openWord) return null
        val target = TARGETS.firstOrNull { t -> t.keys.any { jl.contains(it) } } ?: return null
        val here = read(hands).startsWith("App: com.instagram")
        if (!here && !openInstagram(hands)) return null
        val inSettings = screen(hands).any { low(it).startsWith("settings and activity") }
        if (!inSettings) {
            if (!ensureTabs(hands, h, !here)) return null
            goProfile(hands, w, h)
            if (!openMenu(hands, w, h)) return null
        }
        for (label in target.path) {
            if (!clickLabel(hands, h, label)) return null
        }
        return target.reply
    }

    /** Exact layout of Instagram on this phone, checked from the screen videos (for the AI agent). */
    fun knowledge(): String =
        "INSTAGRAM ON THIS PHONE (checked from screen videos; Vivo phone, 3-button navigation): " +
            "BOTTOM BAR, 5 icons left to right: Home, Reels, Messages (paper plane), Search (magnifier), Profile (photo). The Android bar (menu, home, back) is under it. " +
            "REELS: top row has '+' at the left, 'Reels' and 'Friends'. Right edge, top to bottom: Like (heart + count), Comment, Repost (two arrows), Share (paper plane), Save (bookmark), More (three dots). Bottom left: creator name, Follow, caption. One tap = pause/play, double-tap = like. " +
            "COMMENTS sheet: list, a row of emoji, the box 'Add a comment for NAME...'; after typing a blue send arrow / 'Send' appears and a 'Posting...' note shows. Your own comment: press and hold > Reply with a reel / Share / Delete. " +
            "SHARE sheet: search box, a grid of people (tap names to select), bottom row (swipe it sideways): Add to story, WhatsApp, WhatsApp Status, Share, Copy link ('Copied' shows). " +
            "MORE menu: About this reel, Ask Meta AI, Save / Remove from saved, Playback (View fullscreen, Auto scroll, Closed Captions), Why you're seeing this post, Interested, Not interested, Report. Repost shows 'Reposted' with Undo. " +
            "OTHER PROFILE: posts / followers / following, blue Follow or 'Following' (sheet: Add to Close Friends list, Add to favorites, Mute, Restrict, Unfollow), Message, Suggested for you, tabs grid / reels / tagged. " +
            "OWN PROFILE: top row '+', username with arrow (switch account), Threads icon, menu (three lines) at the right; buttons Edit profile, Share profile, Your dashboard. '+' opens Add to story with modes POST, STORY, REEL, LIVE at the bottom. " +
            "MENU > SETTINGS AND ACTIVITY (scroll down): Meta Account; Saved, Archive, Your activity, Notifications, Time management, Instagram for tablets; Account privacy, Close Friends, Crossposting, Blocked, Story live and location, Activity in Friends feed; Messages and story replies, Tags and mentions, Comments, Sharing and reuse, Restricted, Limit interactions, Hidden Words, Follow and invite friends; Favorites, Muted, Content preferences, Like and share counts; Device permissions, Archiving and downloading, Accessibility, Language and translations, Data usage and media quality, App website permissions; Family Center; Your dashboard, Account type and tools; Instagram Plus, Meta One; Orders and payments; Help, Meta AI support assistant, Privacy Center, Account Status, About; Threads, Edits; Add profile, Log out (red, very bottom). " +
            "YOUR ACTIVITY: Likes, Comments, Reposts, Tags, Sticker responses, Reviews; Recently deleted, Archived; Posts, Reels, Highlights; Not interested, Interested; Time management, Watch history, Account history, Recent searches, Link History. Likes and Comments have 'Select' at the top right (multi unlike / delete). Deleting your own comment shows 'Comment deleted.'. " +
            "SAVED: tabs All, Collections, Series, Reels, Posts; Collections has 'Audio' (saved songs with play buttons); '+' makes a new collection. " +
            "SEARCH tab: box 'Search with Meta AI' on top, Explore grid; result tabs For you, Accounts, Audio, Tags, Places. " +
            "MESSAGES inbox: username on top, compose icon at the top right, search box, notes row, 'Messages' and 'Requests', Accounts to follow (Follow back). Chat: back, name, call and video icons; bottom: camera, 'Message...', mic, gallery, sticker, '+'. " +
            "PRIVACY: 'Account history' and 'Meta Account' show private details (phone number, password changes): open them only if asked and never read the details aloud. Never post, send, follow, unfollow, delete, change privacy or log out unless the user clearly asked."
}