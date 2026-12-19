package com.zyro.app

import android.os.SystemClock
import java.util.Locale

/**
 * WhatsAppDriver.kt
 * Fast WhatsApp navigation WITHOUT any AI call, built from a real screen recording of the app (60 steps):
 * bottom bar Chats / Updates / Communities / Calls, green "New chat" button, the three-dot menu
 * (Settings, Starred, Status privacy, Create channel), "My status", and in a chat the Attach sheet
 * (Gallery, Camera, Document ...). Every step taps the button with that label and checks the real screen first.
 *
 * Never run here (return null, so the normal flow with its confirmations handles them): sending or writing a
 * message to a person (Extras does that by contact name), calling, deleting, blocking, clearing, posting a status.
 */
object WhatsAppDriver {

    private const val PKG = "com.whatsapp"
    private val PUNCT_REGEX = Regex("[।,?!.]+")
    private val SPACE_REGEX = Regex("\\s+")

    private val VERBS = setOf(
        "search", "find", "dhundo", "dhundh", "khojo", "khoj", "dikhao", "dikha", "kar", "karo", "do", "de",
        "सर्च", "ढूंढो", "ढूँढो", "खोजो", "खोज", "दिखाओ", "कर", "करो", "दो", "दे"
    )
    private val FILLERS = setOf(
        "par", "pe", "me", "mein", "main", "ko", "ka", "ki", "ke", "for", "on", "in", "the", "app", "zyro",
        "please", "bhai", "chat", "पर", "पे", "में", "को", "का", "की", "के", "ऐप", "भाई", "चैट"
    )
    private val NAMES = setOf(
        "whatsapp", "व्हाट्सएप", "व्हाट्सऐप", "व्हाट्सअप", "वॉट्सऐप", "वॉट्सएप", "व्हाट्स", "whats"
    )

    private fun pause(ms: Long) {
        try { Thread.sleep(ms) } catch (_: InterruptedException) { Thread.currentThread().interrupt() }
    }

    private fun screen(h: Hands): String = try { h.readScreen() } catch (_: Exception) { "" }
    private fun inWhatsApp(s: String) = s.startsWith("App: $PKG")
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
        if (tok.size > 9) return null
        fun w(vararg k: String) = tok.any { x -> k.any { it == x } }

        val named = tok.any { it in NAMES } || t.contains("whats app")

        // never here: a person, a call, a deletion or a status post needs the normal flow and its confirmations
        if (w("bhejo", "send", "भेजो", "भेज", "message", "msg", "मैसेज", "call", "कॉल", "delete", "डिलीट",
                "block", "ब्लॉक", "clear", "hatao", "हटाओ", "lagao", "laga", "lagana", "daalo", "dalo", "upload",
                "post", "likho", "likh", "लगाओ", "लगा", "डालो", "अपलोड", "लिखो", "लिख")) return null

        val newChat = t.contains("new chat") || t.contains("naya chat") || t.contains("nayi chat") || t.contains("naye chat") ||
            t.contains("नई चैट") || t.contains("नया चैट")
        val statusPrivacy = t.contains("status privacy") || t.contains("स्टेटस प्राइवेसी")
        val myStatus = w("status", "स्टेटस") && w("my", "mera", "meri", "mere", "apna", "मेरा", "मेरी", "मेरे", "अपना")
        val updatesT = named && (w("updates", "update", "status", "स्टेटस", "अपडेट", "अपडेट्स"))
        val chatsT = named && w("chats", "chat", "चैट", "चैट्स") && !newChat
        val commT = named && w("communities", "community", "कम्युनिटी", "कम्युनिटीज")
        val callsT = named && w("calls", "कॉल्स")
        val settingsW = named && w("settings", "setting", "सेटिंग", "सेटिंग्स")
        val starredW = w("starred", "स्टार्ड") || t.contains("star wale")
        val attachW = w("attach", "attachment", "gallery", "अटैच", "गैलरी")
        val searchW = named && w("search", "सर्च", "dhundo", "ढूंढो", "khojo", "खोजो")

        val any = newChat || statusPrivacy || myStatus || updatesT || chatsT || commT || callsT ||
            settingsW || starredW || attachW || searchW
        if (!any) return null

        var s = screen(h)
        if (!inWhatsApp(s)) {
            if (!named) return null
            h.openApp("WhatsApp")
            Settle.foreground(h, PKG)
            s = screen(h)
            if (!inWhatsApp(s)) return null
        }

        // ----- search: type a name into the search bar (the results stay on screen) -----
        if (searchW) {
            val q = tok.filter { it !in VERBS && it !in FILLERS && it !in NAMES }.joinToString(" ")
            if (!tapAny(h, "Ask Meta AI or Search", "Search")) return null
            if (q.isBlank()) return "सर्च खोल दिया।"
            pause(120)
            return if (h.typeText(q).startsWith("Typed")) "WhatsApp में $q सर्च कर दिया।" else null
        }

        // ----- attach sheet inside a chat: stops before anything is chosen or sent -----
        if (attachW) {
            if (!seen(s, "Attach")) return null
            val target = when {
                w("camera", "कैमरा") -> "Camera"
                w("document", "documents", "डॉक्यूमेंट") -> "Document"
                w("location", "लोकेशन") -> "Location"
                w("audio", "ऑडियो") -> "Audio"
                w("poll", "पोल") -> "Poll"
                else -> "Gallery"
            }
            return if (tapAny(h, target)) "$target खोल दिया।" else "अटैच मेन्यू खुल गया।"
        }

        // ----- new chat -----
        if (newChat) {
            return if (tapAny(h, "New chat")) "नई चैट खोल दी।" else null
        }

        // ----- tabs -----
        if (myStatus) {
            if (!tapAny(h, "Updates")) return null
            return if (tapAny(h, "My status")) "आपका स्टेटस खोल दिया।" else "Updates खोल दिया।"
        }
        if (updatesT && !statusPrivacy && !settingsW && !starredW) {
            return if (tapAny(h, "Updates")) "Updates खोल दिया।" else null
        }
        if (chatsT && !settingsW && !starredW) {
            return if (tapAny(h, "Chats")) "Chats खोल दीं।" else null
        }
        if (commT) {
            return if (tapAny(h, "Communities")) "Communities खोल दीं।" else null
        }
        if (callsT && !settingsW) {
            return if (tapAny(h, "Calls")) "Calls खोल दिए।" else null
        }

        // ----- three-dot menu items: Settings / Starred / Status privacy -----
        if (statusPrivacy) {
            if (!tapAny(h, "Updates")) return null
            if (!tapAny(h, "More options", "More")) return null
            return if (tapAny(h, "Status privacy")) "Status privacy खोल दी।" else null
        }
        if (starredW) {
            if (!seen(s, "More options")) return null
            if (!tapAny(h, "More options", "More")) return null
            return if (tapAny(h, "Starred")) "Starred मैसेज खोल दिए।" else null
        }
        if (settingsW) {
            if (!tapAny(h, "More options", "More")) return null
            return if (tapAny(h, "Settings")) "WhatsApp की सेटिंग्स खोल दीं।" else null
        }
        return null
    }
}