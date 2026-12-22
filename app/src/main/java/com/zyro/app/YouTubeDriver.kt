package com.zyro.app

import android.content.Intent
import android.net.Uri
import java.util.Locale

/**
 * YouTubeDriver.kt
 * Fast, exact YouTube actions WITHOUT any AI call: every step is "tap the button with this label", checked against
 * what is really on the screen (the flow comes from a screen recording of the real app: Like, Dislike, Subscribe,
 * Comments > Newest, Share, Save > Watch later, More > Download, tabs Home / Shorts / Subscriptions / You,
 * You > Downloads / History / Watch later / Your videos).
 *
 * Safe by design: it never posts or deletes a comment, never unsubscribes and never buys anything. Those commands
 * return null here, so the normal flow (with its confirmations) handles them. Returns a spoken reply, or null when
 * the command is not for this driver.
 */
object YouTubeDriver {

    private const val PKG = "com.google.android.youtube"

    private fun pause(ms: Long) {
        try { Thread.sleep(ms) } catch (_: InterruptedException) { Thread.currentThread().interrupt() }
    }

    private fun screen(h: Hands): String = try { h.readScreen() } catch (_: Exception) { "" }

    private fun inYouTube(s: String) = s.startsWith("App: $PKG")

    private fun clicked(r: String) = r.startsWith("Clicked") || r.startsWith("Tapped")

    private fun seen(s: String, vararg w: String) = w.any { s.contains(it, ignoreCase = true) }

    /** Taps the first label that exists on the real screen. */
    private fun tapAny(h: Hands, vararg labels: String): Boolean {
        for (l in labels) {
            val t0 = android.os.SystemClock.uptimeMillis()
            if (clicked(h.click(l))) {
                Settle.after(t0)
                return true
            }
        }
        return false
    }

    /** Fallback when the Shorts button label is not found: the link youtube.com/shorts opens the Shorts feed in the app. */
    private fun openShortsLink(h: Hands): Boolean {
        return try {
            val i = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/shorts")).setPackage(PKG)
            if (i.resolveActivity(h.appContext.packageManager) == null) return false
            h.openActivity(i)
            Settle.foreground(h, PKG)
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Opens the "..." row of the video page (Download / Save / Report live there on current versions). */
    private fun openMore(h: Hands): Boolean = tapAny(h, "More actions", "More options", "More")

    fun tryHandle(h: Hands, raw: String): String? {
        val t = Local.strip(raw.lowercase(Locale.ROOT)).replace(Regex("[।,?!.]+"), " ").trim()
        if (t.isEmpty() || t.length > 90) return null
        val tok = t.split(Regex("\\s+")).filter { it.isNotBlank() }
        fun w(vararg k: String) = tok.any { x -> k.any { it == x } }

        val named = w("youtube", "yt", "यूट्यूब", "यूटूब", "युट्यूब")

        // commands this driver must never run: they need the confirmations of the normal flow
        if (w("unsubscribe", "अनसब्सक्राइब")) return null
        val commentW = w("comment", "comments", "कमेंट", "कमेंट्स", "कॉमेंट")
        if (commentW && w("likho", "likh", "write", "post", "type", "delete", "hatao", "remove", "लिखो", "लिख", "पोस्ट", "डिलीट", "हटाओ")) return null

        val dislikeW = w("dislike", "डिसलाइक")
        val likeW = !dislikeW && w("like", "likes", "लाइक")
        val subW = w("subscribe", "subscribed", "सब्सक्राइब")
        val newestW = commentW && w("newest", "latest", "naye", "nayi", "नए", "नई", "लेटेस्ट")
        val shareW = w("share", "शेयर")
        val saveW = w("save", "सेव") || t.contains("watch later") || t.contains("बाद में")
        val downloadsW = w("downloads", "डाउनलोड्स") || (w("download", "डाउनलोड") && w("kholo", "khol", "dikhao", "dekho", "open", "खोलो", "दिखाओ", "देखो"))
        val downloadW = !downloadsW && w("download", "डाउनलोड")
        val historyW = w("history", "हिस्ट्री")
        val yourVideosW = t.contains("your videos") || t.contains("meri videos") || t.contains("मेरे वीडियो")
        val watchLaterW = t.contains("watch later") || t.contains("बाद में देखें")
        val tabShorts = w("shorts", "शॉर्ट्स", "शॉर्ट") || t.contains("shorts") || t.contains("शॉर्ट") || t.contains("शार्ट")
        val tabSubs = w("subscriptions", "सब्सक्रिप्शन", "सब्सक्रिप्शंस")
        val tabHome = w("home", "होम")
        val tabYou = w("you", "library", "लाइब्रेरी")

        val contextual = likeW || dislikeW || subW || commentW || shareW || downloadW || (saveW && !historyW)
        val library = downloadsW || historyW || yourVideosW || (watchLaterW && !saveW)
        val tabs = named && (tabShorts || tabSubs || tabHome || tabYou)
        if (!contextual && !library && !tabs) return null
        if (tok.size > 8) return null

        // make sure YouTube is the app on screen (open it only when the user named YouTube)
        var s = screen(h)
        if (!inYouTube(s)) {
            if (!named) return null
            h.openApp("YouTube")
            Settle.foreground(h, PKG)
            s = screen(h)
            if (!inYouTube(s)) return null
        }

        // ----- tabs -----
        if (tabs && !contextual && !library) {
            return when {
                tabShorts -> if (tapAny(h, "Shorts") || openShortsLink(h)) "Shorts खोल दिया।" else null
                tabSubs -> if (tapAny(h, "Subscriptions")) "Subscriptions खोल दिया।" else null
                tabHome -> if (tapAny(h, "Home")) "YouTube का Home खोल दिया।" else null
                else -> if (tapAny(h, "You", "Library")) "You टैब खोल दिया।" else null
            }
        }

        // ----- library: You tab > Downloads / History / Watch later / Your videos -----
        if (library) {
            val target = when {
                downloadsW -> "Downloads"
                yourVideosW -> "Your videos"
                watchLaterW -> "Watch later"
                else -> "History"
            }
            if (!tapAny(h, "You", "Library")) return null
            var tries = 0
            while (tries < 3) {
                if (tapAny(h, target)) {
                    return when (target) {
                        "Downloads" -> "डाउनलोड्स खोल दिए।"
                        "Your videos" -> "आपके वीडियो खोल दिए।"
                        "Watch later" -> "Watch later खोल दिया।"
                        else -> "हिस्ट्री खोल दी।"
                    }
                }
                h.scroll(true)
                pause(300)
                tries++
            }
            return null
        }

        // ----- actions on the video that is open -----
        if (likeW) {
            if (seen(s, "like this video")) {
                return if (tapAny(h, "like this video")) "लाइक कर दिया।" else null
            }
            if (seen(s, "remove like", "unlike", "liked")) return "ये वीडियो पहले से लाइक है।"
            return null
        }
        if (dislikeW) {
            if (seen(s, "dislike this video")) {
                return if (tapAny(h, "dislike this video")) "डिसलाइक कर दिया।" else null
            }
            if (seen(s, "remove dislike", "undo dislike")) return "ये वीडियो पहले से डिसलाइक है।"
            return null
        }
        if (subW) {
            val hasButton = Regex("\"Subscribe(?: to[^\"]*)?(?: \\||\")").containsMatchIn(s)
            if (hasButton) {
                return if (tapAny(h, "Subscribe")) "सब्सक्राइब कर दिया।" else null
            }
            if (seen(s, "subscribed")) return "आप पहले से सब्सक्राइब हैं।"
            return null
        }
        if (commentW) {
            if (!seen(s, "newest") && !seen(s, "Comment...")) {
                if (!tapAny(h, "Comments")) return null
            }
            if (newestW) {
                return if (tapAny(h, "Newest")) "कमेंट्स नए वाले पहले दिखा दिए।" else "कमेंट्स खुल गए।"
            }
            return "कमेंट्स खोल दिए।"
        }
        if (shareW) {
            return if (tapAny(h, "Share")) "शेयर मेन्यू खुल गया।" else null
        }
        if (downloadW) {
            if (!tapAny(h, "Download")) {
                if (!openMore(h) || !tapAny(h, "Download")) return null
            }
            return "डाउनलोड शुरू कर दिया।"
        }
        if (saveW) {
            if (!tapAny(h, "Save")) {
                if (!openMore(h) || !tapAny(h, "Save")) return null
            }
            val after = screen(h)
            if (seen(after, "Saved to Watch later")) return "Watch later में सेव कर दिया।"
            if (tapAny(h, "Watch later")) return "Watch later में सेव कर दिया।"
            return "सेव मेन्यू खुल गया।"
        }
        return null
    }
}
