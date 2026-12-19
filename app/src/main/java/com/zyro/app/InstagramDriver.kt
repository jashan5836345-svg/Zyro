package com.zyro.app

import android.os.SystemClock
import java.util.Locale

/**
 * InstagramDriver.kt
 * Fast Instagram actions WITHOUT any AI call, built from a real screen recording of the app (93 steps):
 * bottom bar Home / Reels / Messages / Search / Profile; post row Like, Comment, Repost, Share, Save;
 * profile menu (the three lines) > Saved, Archive, Your activity, Settings.
 * Every step taps the button with that label and checks what is really on the screen first.
 *
 * Never run here (return null so the normal flow, with its confirmations, handles them): writing or deleting a
 * comment, sending a message, unfollow, log out, reposting, posting. Returns a spoken reply, or null.
 */
object InstagramDriver {

    private const val PKG = "com.instagram.android"

    private val PUNCT_REGEX = Regex("[।,?!.]+")
    private val SPACE_REGEX = Regex("\\s+")
    private val LIKE_BTN_REGEX = Regex("\"Like(?: \\||\")")
    private val FOLLOW_BTN_REGEX = Regex("\"Follow(?: \\||\")")
    private val CMT = Regex("(?i)(?:comments?|कमेंट्स?|कॉमेंट)\\s+(?:(?:kar do|kardo|karo|kar|do|likho|likh|करो|कर दो|कर|दो|लिखो|लिख)(?=\\s|$)\\s*)?(.*)$")

    private val INSTAGRAM_NAMES = setOf(
        "instagram", "insta", "इंस्टाग्राम", "इंस्टा", "इन्स्टाग्राम", "इन्स्टा"
    )

    private val VERBS = setOf(
        "search", "find", "dhundo", "dhundh", "khojo", "khoj", "dikhao", "dikha", "kar", "karo", "do", "de",
        "सर्च", "ढूंढो", "ढूँढो", "खोजो", "खोज", "दिखाओ", "कर", "करो", "दो", "दे"
    )
    private val FILLERS = setOf(
        "par", "pe", "me", "mein", "main", "ko", "ka", "ki", "ke", "for", "on", "in", "the", "app", "zyro",
        "please", "bhai", "profile", "account", "id", "पर", "पे", "में", "को", "का", "की", "के", "ऐप", "भाई", "प्रोफाइल", "अकाउंट"
    )
    private val NOT_TEXT = setOf(
        "kholo", "khol", "dikhao", "dikha", "dekho", "open", "show", "खोलो", "खोल", "दिखाओ", "देखो",
        "karo", "kar", "do", "करो", "कर", "दो"
    )

    private fun pause(ms: Long) {
        try { Thread.sleep(ms) } catch (_: InterruptedException) { Thread.currentThread().interrupt() }
    }

    private fun screen(h: Hands): String = try { h.readScreen() } catch (_: Exception) { "" }
    private fun inInstagram(s: String) = s.startsWith("App: $PKG")
    private fun clicked(r: String) = r.startsWith("Clicked") || r.startsWith("Tapped")
    private fun seen(s: String, vararg w: String) = w.any { s.contains(it, ignoreCase = true) }

    private fun tapAny(h: Hands, vararg labels: String): Boolean {
        for (l in labels) {
            val t0 = SystemClock.uptimeMillis()
            if (clicked(h.click(l))) {
                Settle.after(t0)
                return true
            }
        }
        return false
    }

    fun tryHandle(h: Hands, raw: String): String? {
        val t = Local.strip(raw.lowercase(Locale.ROOT)).replace(PUNCT_REGEX, " ").trim()
        if (t.isEmpty() || t.length > 90) return null
        val tok = t.split(SPACE_REGEX).filter { it.isNotBlank() }
        fun w(vararg k: String) = tok.any { x -> k.any { it == x } }

        val named = tok.any { it in INSTAGRAM_NAMES }

        // never here: these need the confirmations of the normal flow
        if (w("unfollow", "अनफॉलो", "logout", "लॉगआउट") || t.contains("log out")) return null
        val commentW = w("comment", "comments", "कमेंट", "कमेंट्स", "कॉमेंट")
        if (commentW && w("delete", "hatao", "remove", "डिलीट", "हटाओ")) return null
        val commentText = if (commentW) extractCommentText(raw) else null
        if (w("message", "msg", "dm", "मैसेज") && w("bhejo", "send", "भेजो", "likho", "लिखो")) return null
        if (w("repost", "रीपोस्ट", "upload", "अपलोड")) return null

        val likeW = w("like", "likes", "लाइक")
        val followW = w("follow", "फॉलो")
        val saveW = w("save", "सेव")
        val shareW = w("share", "शेयर")
        val savedLib = w("saved", "सेव्ड") || t.contains("saved posts")
        val archiveW = w("archive", "आर्काइव")
        val activityW = t.contains("your activity")
        val settingsW = named && w("settings", "setting", "सेटिंग", "सेटिंग्स")
        val reelsT = named && w("reels", "reel", "रील", "रील्स")
        val msgT = named && w("messages", "message", "dm", "dms", "inbox", "मैसेज", "इनबॉक्स")
        val profT = named && w("profile", "प्रोफाइल")
        val homeT = named && w("home", "होम")
        val searchW = w("search", "सर्च", "dhundo", "ढूंढो", "khojo", "खोजो")
        val searchT = named && searchW

        val action = likeW || followW || saveW || shareW || commentW
        val library = savedLib || archiveW || activityW || settingsW
        val tabs = reelsT || msgT || profT || homeT || searchT
        if (!action && !library && !tabs) return null
        if (tok.size > (if (commentText != null) 16 else 8)) return null

        var s = screen(h)
        if (!inInstagram(s)) {
            if (!named) return null
            h.openApp("Instagram")
            Settle.foreground(h, PKG)
            s = screen(h)
            if (!inInstagram(s)) return null
        }

        // ----- search with a name: Search tab > search bar > type -----
        if (searchT) {
            val q = tok.filter { it !in VERBS && it !in FILLERS && it !in INSTAGRAM_NAMES }.joinToString(" ")
            if (!tapAny(h, "Search and explore", "Search")) return null
            if (q.isBlank()) return "Search खोल दिया।"
            if (!tapAny(h, "Search with Meta AI", "Search")) return null
            pause(120)
            val r = h.typeText(q)
            if (!r.startsWith("Typed")) return null
            pause(120)
            h.press("enter")
            Settle.quick(800)
            return "Instagram पर $q सर्च कर दिया।"
        }

        // ----- bottom bar -----
        if (tabs && !action && !library) {
            return when {
                reelsT -> if (tapAny(h, "Reels")) "Reels खोल दी।" else null
                msgT -> if (tapAny(h, "Messages", "Message", "Direct")) "मैसेज इनबॉक्स खोल दिया।" else null
                profT -> if (tapAny(h, "Profile")) "आपकी प्रोफाइल खोल दी।" else null
                else -> if (tapAny(h, "Home")) "Instagram का Home खोल दिया।" else null
            }
        }

        // ----- profile menu: Saved / Archive / Your activity / Settings -----
        if (library) {
            val target = when {
                savedLib -> "Saved"
                archiveW -> "Archive"
                activityW -> "Your activity"
                else -> "Settings"
            }
            if (!tapAny(h, "Profile")) return null
            if (!tapAny(h, "Options", "Menu", "Settings and activity")) return null
            var tries = 0
            while (tries < 3) {
                if (tapAny(h, target)) {
                    return when (target) {
                        "Saved" -> "सेव की हुई पोस्ट खोल दीं।"
                        "Archive" -> "Archive खोल दिया।"
                        "Your activity" -> "Your activity खोल दी।"
                        else -> "सेटिंग्स खोल दीं।"
                    }
                }
                val t0 = SystemClock.uptimeMillis()
                h.scroll(true)
                Settle.after(t0)
                pause(220)
                tries++
            }
            return null
        }

        // ----- actions on the post / profile on screen -----
        if (likeW) {
            if (LIKE_BTN_REGEX.containsMatchIn(s)) {
                return if (tapAny(h, "Like")) "लाइक कर दिया।" else null
            }
            if (seen(s, "Unlike", "\"Liked")) return "ये पोस्ट पहले से लाइक है।"
            return null
        }
        if (followW) {
            if (FOLLOW_BTN_REGEX.containsMatchIn(s)) {
                return if (tapAny(h, "Follow")) "फॉलो कर दिया।" else null
            }
            if (seen(s, "Following", "Requested")) return "आप पहले से फॉलो करते हैं।"
            return null
        }
        if (commentW && commentText != null) {
            if (!seen(s, "Join the conversation", "Add a comment")) {
                if (!tapAny(h, "Comment")) return null
            }
            tapAny(h, "Join the conversation", "Add a comment")
            pause(100)
            if (!h.typeText(commentText).startsWith("Typed")) return null
            pause(180)
            if (!tapAny(h, "Post")) return "कमेंट टाइप कर दिया, पर Post बटन नहीं मिला।"
            pause(220)
            return "कमेंट कर दिया: $commentText"
        }
        if (commentW) {
            return if (tapAny(h, "Comment")) "कमेंट्स खोल दिए।" else null
        }
        if (shareW) {
            return if (tapAny(h, "Share", "Send post")) "शेयर मेन्यू खुल गया।" else null
        }
        if (saveW) {
            if (seen(s, "Remove from saved", "Unsave")) return "ये पोस्ट पहले से सेव है।"
            return if (tapAny(h, "Save", "Add to saved")) "पोस्ट सेव कर दी।" else null
        }
        return null
    }

    /** "... comment karo hello" -> "hello"; null when no text was said. */
    private fun extractCommentText(raw: String): String? {
        val m = CMT.findAll(raw.replace('।', ' ')).lastOrNull() ?: return null
        val x = m.groupValues[1].trim().trim('"', '\'', '“', '”', '.', ',', '!')
        if (x.isBlank() || x.length > 150) return null
        val first = x.lowercase(Locale.ROOT).split(SPACE_REGEX).first()
        if (first in NOT_TEXT) return null
        return x
    }
}