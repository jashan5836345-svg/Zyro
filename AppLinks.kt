package com.zyro.app

import android.content.Intent
import android.net.Uri
import java.net.URLEncoder
import java.util.Locale

/**
 * AppLinks.kt
 * Instant "search inside an app" commands through deep links. No AI call, no screen tapping:
 * "amazon par iphone case dhundo", "flipkart pe shoes", "spotify par arijit ke gaane",
 * "maps mein lal qila", "play store par calculator", "navigate to station".
 * Returns a spoken reply when it handled the command, or null so the normal flow goes on.
 */
object AppLinks {

    private val VERBS = setOf(
        "search", "find", "play", "show", "open", "buy", "order", "dhundo", "dhundh", "dhoondo", "khojo", "khoj",
        "dikhao", "dikha", "chalao", "chala", "bajao", "baja", "kharido", "mangao", "mangwao", "lagao", "laga",
        "सर्च", "ढूंढो", "ढूँढो", "ढूंढ", "खोजो", "खोज", "दिखाओ", "दिखा", "चलाओ", "चला", "बजाओ", "बजा",
        "खरीदो", "मंगाओ", "मंगवाओ", "लगाओ", "लगा", "खोलो", "खोल", "kholo", "khol"
    )

    private val NAV_WORDS = setOf(
        "navigate", "navigation", "directions", "route", "rasta", "raasta",
        "नेविगेट", "रास्ता", "रूट"
    )

    private val FILLERS = setOf(
        "please", "plz", "zyro", "jarvis", "जायरो", "bhai", "yaar", "jara", "zara", "me", "mein", "main", "par", "pe", "ko",
        "ka", "ki", "ke", "se", "liye", "for", "on", "in", "to", "the", "a", "an", "app", "aur", "hai", "chahiye",
        "wala", "wali", "wale", "kar", "karo", "do", "de", "dena", "mujhe", "meri", "mera", "mere", "gaana", "gaane",
        "song", "songs", "ज़ायरो", "ज़ायरो", "जार्विस", "भाई", "यार", "जरा", "ज़रा", "में", "मैं", "पर", "पे", "को",
        "का", "की", "के", "से", "लिए", "ऐप", "एप", "और", "है", "चाहिए", "वाला", "वाली", "वाले", "कर", "करो",
        "दो", "दे", "मुझे", "मेरा", "मेरी", "मेरे", "गाना", "गाने"
    )

    private class Target(
        val names: Set<String>,
        val pkg: String,
        val label: String,
        val searchUrl: (String) -> String
    )

    private val TARGETS = listOf(
        Target(setOf("amazon", "अमेज़न", "अमेजन", "अमेज़ॉन", "अमेजॉन"), "in.amazon.mShop.android.shopping", "Amazon") {
            "https://www.amazon.in/s?k=" + enc(it)
        },
        Target(setOf("flipkart", "फ्लिपकार्ट", "फ्लिपकार्ड"), "com.flipkart.android", "Flipkart") {
            "https://www.flipkart.com/search?q=" + enc(it)
        },
        Target(setOf("spotify", "स्पॉटिफाई", "स्पोटिफाई"), "com.spotify.music", "Spotify") {
            "spotify:search:" + Uri.encode(it)
        },
        Target(setOf("maps", "map", "मैप", "मैप्स", "नक्शा", "नक्शे"), "com.google.android.apps.maps", "Maps") {
            "https://www.google.com/maps/search/?api=1&query=" + enc(it)
        }
    )

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    private fun clean(raw: String): List<String> =
        Local.strip(raw.lowercase(Locale.ROOT))
            .replace(Regex("[।,?!.;\"']+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .split(" ")
            .filter { it.isNotBlank() }

    fun tryHandle(hands: Hands, raw: String): String? {
        // exact, label-based YouTube actions (like, subscribe, comments, download, tabs ...)
        try { YouTubeDriver.tryHandle(hands, raw)?.let { return it } } catch (_: Exception) { }
        try { InstagramDriver.tryHandle(hands, raw)?.let { return it } } catch (_: Exception) { }
        try { WhatsAppDriver.tryHandle(hands, raw)?.let { return it } } catch (_: Exception) { }
        try { AppCatalog.tryHandle(hands, raw)?.let { return it } } catch (_: Exception) { }
        val tokens = clean(raw)
        if (tokens.isEmpty() || tokens.size > 12) return null
        val joined = " " + tokens.joinToString(" ") + " "

        // Play Store: "play store par calculator dhundo" (the word "play" must not be read as a verb here)
        val ps = listOf(" play store ", " playstore ", " प्ले स्टोर ", " प्लेस्टोर ")
        val psHit = ps.firstOrNull { joined.contains(it) }
        if (psHit != null) {
            val rest = joined.replace(psHit, " ").trim().split(" ")
                .filter { it.isNotBlank() && it !in VERBS && it !in FILLERS }
                .joinToString(" ")
            if (rest.isBlank()) return null
            return openLink(hands, "market://search?q=" + enc(rest), "com.android.vending", "Play Store पर $rest ढूँढ दिया।")
        }

        // Maps navigation: "navigate to red fort", "lal qila ka rasta"
        val hasMaps = tokens.any { it in TARGETS[3].names }
        val hasNav = tokens.any { it in NAV_WORDS }
        if (hasNav || hasMaps) {
            val dest = tokens.filter { it !in NAV_WORDS && it !in TARGETS[3].names && it !in VERBS && it !in FILLERS }
                .joinToString(" ")
            if (dest.isNotBlank() && (hasNav || tokens.any { it in VERBS })) {
                val uri = if (hasNav) "google.navigation:q=" + Uri.encode(dest)
                else "https://www.google.com/maps/search/?api=1&query=" + enc(dest)
                val msg = if (hasNav) "$dest का रास्ता खोल दिया।" else "Maps पर $dest ढूँढ दिया।"
                return openLink(hands, uri, "com.google.android.apps.maps", msg)
            }
        }

        // Shopping / music search inside a named app
        for (t in TARGETS) {
            if (t.label == "Maps") continue
            if (tokens.none { it in t.names }) continue
            val q = tokens.filter { it !in t.names && it !in VERBS && it !in FILLERS }.joinToString(" ")
            if (q.isBlank()) return null // plain "open amazon": the normal app opener does it
            return openLink(hands, t.searchUrl(q), t.pkg, "${t.label} पर $q ढूँढ दिया।")
        }
        return null
    }

    private fun openLink(hands: Hands, uri: String, pkg: String, okMsg: String): String? {
        val installed = try {
            hands.appContext.packageManager.getLaunchIntentForPackage(pkg) != null
        } catch (_: Exception) {
            false
        }
        return try {
            val i = Intent(Intent.ACTION_VIEW, Uri.parse(uri))
            if (installed) i.setPackage(pkg)
            hands.openActivity(i)
            okMsg
        } catch (_: Exception) {
            // app cannot take that link: try without forcing the app (browser or any handler)
            try {
                hands.openActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri)))
                okMsg
            } catch (_: Exception) {
                null
            }
        }
    }
}
