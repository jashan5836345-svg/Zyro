package com.zyro.app

import android.content.Context
import android.content.Intent
import android.net.Uri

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

    private fun pause(ms: Long) {
        try {
            Thread.sleep(ms)
        } catch (e: InterruptedException) {
            // ignore
        }
    }

    private fun screen(hands: Hands): List<E> {
        val out = ArrayList<E>()
        for (line in hands.readScreen().lines()) {
            val m = LINE.find(line.trim()) ?: continue
            out.add(E(m.groupValues[1], m.groupValues[3].toInt(), m.groupValues[4].toInt()))
        }
        return out
    }

    private fun waitFor(hands: Hands, ms: Long, pick: (List<E>) -> E?): E? {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) {
            val el = pick(screen(hands))
            if (el != null) return el
            pause(250)
        }
        return null
    }

    private fun low(e: E) = e.label.lowercase().trim()

    private fun openInstagram(hands: Hands): Boolean {
        var r = hands.openApp("instagram")
        if (!r.startsWith("Opened")) r = hands.openApp("insta")
        return r.startsWith("Opened")
    }

    /** True when the bottom bar (Home, Reels, ... Profile) is visible: we are on a top-level screen. */
    private fun hasTabs(els: List<E>, h: Int) = els.any { e ->
        e.y > h * 0.84 && e.y < h * 0.97 && listOf("home", "reels", "profile", "search").any { low(e).startsWith(it) }
    }

    private fun ensureTabs(hands: Hands, h: Int): Boolean {
        for (i in 0 until 5) {
            if (hasTabs(screen(hands), h)) return true
            hands.press("back")
            pause(600)
        }
        return hasTabs(screen(hands), h)
    }

    private fun goProfile(hands: Hands, w: Int, h: Int) {
        val el = waitFor(hands, 3500) { els -> els.firstOrNull { it.y > h * 0.84 && it.y < h * 0.97 && low(it).startsWith("profile") } }
        if (el != null) hands.tap(el.x, el.y) else hands.tap((w * 9) / 10, (h * 0.917).toInt())
        pause(1100)
    }

    /** The menu (three lines) at the top right of your own profile. */
    private fun openMenu(hands: Hands, w: Int, h: Int): Boolean {
        val els = screen(hands)
        val byName = els.firstOrNull { it.x > w * 0.75 && it.y < h * 0.2 && listOf("menu", "options", "settings").any { k -> low(it).startsWith(k) } }
        val corner = els.filter { it.x > w * 0.82 && it.y < h * 0.16 }.maxByOrNull { it.x }
        val pick = byName ?: corner
        if (pick != null) hands.tap(pick.x, pick.y) else hands.tap((w * 0.93).toInt(), (h * 0.075).toInt())
        return waitFor(hands, 4000) { l -> l.firstOrNull { low(it).startsWith("settings and activity") || low(it).startsWith("your activity") } } != null
    }

    /** Tap a row by its text; scroll down to look for it when it is not visible yet. */
    private fun clickLabel(hands: Hands, h: Int, label: String): Boolean {
        val want = label.lowercase()
        for (i in 0 until 10) {
            val els = screen(hands).filter { it.y > h * 0.10 && it.y < h * 0.95 }
            val el = els.firstOrNull { low(it) == want } ?: els.firstOrNull { low(it).startsWith(want) }
            if (el != null) {
                hands.tap(el.x, el.y)
                pause(900)
                return true
            }
            hands.scroll(true)
            pause(450)
        }
        return false
    }

    private fun rightEdge(hands: Hands, w: Int, h: Int, vararg keys: String): E? = waitFor(hands, 3500) { els ->
        els.firstOrNull { e -> e.x > w * 0.8 && e.y > h * 0.12 && e.y < h * 0.9 && keys.any { k -> low(e).startsWith(k) } }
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
        val chain = listOf(" aur ", " और ", " phir ", " फिर ", " then ", " and ", "whatsapp", "व्हाट्सएप", "bhej", "भेज", "delete", "डिलीट", "log out", "logout", "password", "पासवर्ड", " post ", " पोस्ट ", "message", "मैसेज")
        if (chain.any { padded.contains(it) }) return null
        val named = has(jl, "instagram", "insta", "इंस्टा")
        val openWord = has(jl, "khol", "खोल", "open", "dikha", "दिखा", "dekh", "देख", "show", "batao", "बताओ", "jao", "जाओ")
        val dm = ctx.resources.displayMetrics
        val w = dm.widthPixels
        val h = dm.heightPixels

        // 1) a profile or a hashtag page straight through a link (typed commands: @name, #tag, "hashtag xyz")
        if (named || jl.contains("@") || jl.contains("#")) {
            val user = Regex("@([a-z0-9._]{2,30})").find(jl)?.groupValues?.get(1)
            val tag = Regex("(?:#|hashtag\\s+)([a-z0-9_]{2,40})").find(jl)?.groupValues?.get(1)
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
                } catch (e: Exception) {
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
            val onInsta = hands.readScreen().startsWith("App: com.instagram")
            if (onInsta) {
                if (wantRepost) {
                    val el = rightEdge(hands, w, h, "repost") ?: return null
                    hands.tap(el.x, el.y)
                    pause(600)
                    return "रीपोस्ट हो गया। चाहो तो Undo दबा सकते हो"
                }
                if (wantCopy) {
                    val sh = rightEdge(hands, w, h, "share", "send") ?: return null
                    hands.tap(sh.x, sh.y)
                    for (i in 0 until 5) {
                        val el = waitFor(hands, if (i == 0) 3000 else 1100) { els ->
                            els.firstOrNull { e -> e.y > h * 0.55 && (low(e).startsWith("copy link") || low(e) == "copy") }
                        }
                        if (el != null) {
                            hands.tap(el.x, el.y)
                            pause(500)
                            return "लिंक कॉपी हो गया"
                        }
                        hands.swipe((w * 0.85).toInt(), (h * 0.92).toInt(), (w * 0.15).toInt(), (h * 0.92).toInt(), 250)
                    }
                    hands.press("back")
                    return null
                }
                val more = rightEdge(hands, w, h, "more", "options") ?: return null
                hands.tap(more.x, more.y)
                if (wantNotInt || wantInt) {
                    val key = if (wantNotInt) "not interested" else "interested"
                    val el = waitFor(hands, 3500) { els -> els.firstOrNull { low(it).startsWith(key) } }
                    if (el == null) {
                        hands.press("back")
                        return null
                    }
                    hands.tap(el.x, el.y)
                    pause(500)
                    return if (wantNotInt) "ठीक है, ऐसी रील कम दिखेगी" else "ठीक है, ऐसी रील और दिखेंगी"
                }
                val pb = waitFor(hands, 3500) { els -> els.firstOrNull { low(it).startsWith("playback") } }
                if (pb == null) {
                    hands.press("back")
                    return null
                }
                hands.tap(pb.x, pb.y)
                val au = waitFor(hands, 3500) { els -> els.firstOrNull { low(it).startsWith("auto scroll") } }
                if (au == null) {
                    hands.press("back")
                    return null
                }
                hands.tap(au.x, au.y)
                pause(500)
                return "ऑटो स्क्रॉल बदल दिया, स्क्रीन देखकर पक्का कर लेना"
            }
        }

        // 3) a page inside Settings and activity (needs the word Instagram and an "open / show" word)
        if (!named || !openWord) return null
        val target = TARGETS.firstOrNull { t -> t.keys.any { jl.contains(it) } } ?: return null
        if (!openInstagram(hands)) return null
        pause(1300)
        if (!ensureTabs(hands, h)) return null
        goProfile(hands, w, h)
        if (!openMenu(hands, w, h)) return null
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
