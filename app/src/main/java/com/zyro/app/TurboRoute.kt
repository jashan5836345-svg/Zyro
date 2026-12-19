package com.zyro.app

import android.content.Intent
import android.net.Uri
import java.net.URLEncoder
import java.util.Locale

/**
 * Fast command shortcut layer for Zyro.
 * Executes direct app launches, YouTube/Google searches, and quick screen actions
 * without waiting on multi-step planner loops when intent is clear.
 */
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

    private val YT_TOKENS = setOf("youtube", "yt", "यूट्यूब", "यूटूब")
    private val GOOGLE_TOKENS = setOf("google", "गूगल")
    private val MEDIA_FILLERS = setOf("video", "वीडियो", "song", "गाना", "shorts", "शॉर्ट्स")

    fun tryFastCommand(hands: Hands, raw: String): String? {
        val clean = Local.strip(raw.lowercase(Locale.ROOT))
            .replace(Regex("[।,?!.;\"']+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (clean.isBlank()) return null

        val tokens = clean.split(' ')
        if (tokens.size > 12) return null

        var hasYt = false
        var hasGoogle = false
        var hasOpen = false
        var hasSearch = false
        for (tok in tokens) {
            if (tok in YT_TOKENS) hasYt = true
            if (tok in GOOGLE_TOKENS) hasGoogle = true
            if (tok in OPEN_VERBS) hasOpen = true
            if (tok in SEARCH_VERBS) hasSearch = true
        }

        if (hasYt && hasSearch) {
            val query = tokens.filter {
                it !in YT_TOKENS && it !in SEARCH_VERBS && it !in FILLERS && it !in MEDIA_FILLERS
            }.joinToString(" ").trim()
            if (query.isNotEmpty()) return openYouTubeSearch(hands, query)
        }

        if (hasGoogle && hasSearch) {
            val query = tokens.filter {
                it !in GOOGLE_TOKENS && it !in SEARCH_VERBS && it !in FILLERS
            }.joinToString(" ").trim()
            if (query.isNotEmpty()) return openGoogleSearch(hands, query)
        }

        if (hasOpen && tokens.size <= 6) {
            val appName = tokens.filter { it !in OPEN_VERBS && it !in FILLERS }.joinToString(" ").trim()
            if (appName.isNotEmpty()) {
                val entry = AppAtlas.findEntry(appName)
                if (entry != null) return launchPackage(hands, entry.pkg, entry.name)
            }
        }

        return null
    }

    private fun launchPackage(hands: Hands, pkg: String, displayName: String): String {
        return try {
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
    }

    private fun openYouTubeSearch(hands: Hands, query: String): String {
        return try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val uri = Uri.parse("https://www.youtube.com/results?search_query=$encoded")
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                setPackage("com.google.android.youtube")
            }
            hands.openActivity(intent)
            "YouTube पर $query खोल दिया।"
        } catch (_: Exception) {
            openGoogleSearch(hands, "$query youtube")
        }
    }

    private fun openGoogleSearch(hands: Hands, query: String): String {
        return try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val uri = Uri.parse("https://www.google.com/search?q=$encoded")
            hands.openActivity(Intent(Intent.ACTION_VIEW, uri))
            "$query सर्च खोल दिया।"
        } catch (e: Exception) {
            "सर्च नहीं खुल पाया: ${e.message}"
        }
    }
}