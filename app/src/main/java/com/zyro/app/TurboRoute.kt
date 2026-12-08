package com.zyro.app

import android.content.Intent
import android.net.Uri
import java.net.URLEncoder
import java.util.Locale

object TurboRoute {

    private val OPEN_VERBS = setOf(
        "open", "launch", "start", "khol", "kholo", "chalu", "chala", "chalao",
        "खोल", "खोलो", "चालू", "चला", "चलाओ", "लॉन्च"
    )

    private val SEARCH_VERBS = setOf(
        "search", "play", "dhundh", "dhundo", "dhoondo", "banao", "chalao",
        "सर्च", "ढूंढ", "ढूंढो", "ढूँढो", "खोज", "खोजो", "बजाओ", "चलाओ", "दिखाओ"
    )

    private val FILLERS = setOf(
        "please", "plz", "zyro", "jarvis", "bhai", "yaar", "jara", "zara",
        "me", "mein", "par", "pe", "ko", "ka", "ki", "ke", "se", "app", "ऐप", "एप",
        "kar", "karo", "do", "de", "the", "a", "an", "for", "on", "in"
    )

    fun tryFastCommand(hands: Hands, raw: String): String? {
        val clean = Local.strip(raw.lowercase(Locale.ROOT))
            .replace(Regex("[।,?!.;\"']+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (clean.isBlank()) return null

        if (AutonomousSkills.isNewsBriefingCommand(clean)) {
            return AutonomousSkills.runNewsBriefing(hands.appContext, raw)
        }

        val tokens = clean.split(" ")
        if (tokens.size > 10) return null

        val hasYt = tokens.any { it in setOf("youtube", "yt", "यूट्यूब", "यूटूब") }
        val hasSearch = tokens.any { it in SEARCH_VERBS }
        if (hasYt && hasSearch) {
            val query = tokens.filter {
                it !in setOf("youtube", "yt", "यूट्यूब", "यूटूब") &&
                    it !in SEARCH_VERBS &&
                    it !in FILLERS &&
                    it !in setOf("video", "वीडियो", "song", "गाना", "shorts", "शॉर्ट्स")
            }.joinToString(" ").trim()
            if (query.isNotEmpty()) return openYouTubeSearch(hands, query)
        }

        val hasGoogle = tokens.any { it in setOf("google", "गूगल") }
        if (hasGoogle && hasSearch) {
            val query = tokens.filter {
                it !in setOf("google", "गूगल") && it !in SEARCH_VERBS && it !in FILLERS
            }.joinToString(" ").trim()
            if (query.isNotEmpty()) return openGoogleSearch(hands, query)
        }

        val hasOpen = tokens.any { it in OPEN_VERBS }
        if (hasOpen && tokens.size <= 5) {
            val appName = tokens.filter { it !in OPEN_VERBS && it !in FILLERS }.joinToString(" ").trim()
            val entry = AppAtlas.findEntry(appName)
            if (entry != null) return launchPackage(hands, entry.pkg, entry.name)
        }

        return null
    }

    private fun launchPackage(hands: Hands, pkg: String, displayName: String): String = try {
        val intent = hands.appContext.packageManager.getLaunchIntentForPackage(pkg)
        if (intent != null) {
            hands.openActivity(intent)
            "$displayName खोल दिया।"
        } else {
            hands.openApp(displayName)
        }
    } catch (_: Exception) {
        hands.openApp(displayName)
    }

    private fun openYouTubeSearch(hands: Hands, query: String): String = try {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=$encoded")).apply {
            setPackage("com.google.android.youtube")
        }
        hands.openActivity(intent)
        "YouTube पर $query खोल दिया।"
    } catch (_: Exception) {
        openGoogleSearch(hands, "$query youtube")
    }

    private fun openGoogleSearch(hands: Hands, query: String): String = try {
        val encoded = URLEncoder.encode(query, "UTF-8")
        hands.openActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=$encoded")))
        "$query सर्च खोल दिया।"
    } catch (e: Exception) {
        "सर्च नहीं खुल पाया: ${e.message}"
    }
}
```[cite: 1]

Agli file (`PlaybookRunner.kt`) bhejun?