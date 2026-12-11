package com.zyro.app

import android.content.Context
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

/**
 * AutonomousSkills.kt
 * High-level autonomous capabilities for Zyro:
 * 1. Clip-to-Reel Pipeline (source clips -> install/open editor -> 9:16 viral edit -> export)
 * 2. World News & Briefing Skill (fetch/summarize headlines + optional share)
 * 3. Independent Social Media Routine (trends/feed check + safe confirmation before post/DM)
 */
object AutonomousSkills {

    private var lastBriefing: String = ""
    private var lastBriefingAt: Long = 0L

    fun warmUp(ctx: Context? = null) {
        if (lastBriefing.isNotEmpty() && System.currentTimeMillis() - lastBriefingAt > 30 * 60_000L) {
            lastBriefing = ""
        }
    }

    fun isNewsBriefingCommand(lowerCommand: String): Boolean {
        val newsKeywords = listOf(
            "world news", "latest news", "news briefing", "aaj ki khabar", "aaj ki khabrein",
            "taza khabar", "breaking news", "headlines", "news sunao", "खबरें सुनाओ",
            "ताज़ा खबर", "ताजा खबर", "दुनिया की खबर", "न्यूज़ सुनाओ"
        )
        val hasShareOrPost = listOf("post", "share", "send", "bhej", "reel", "instagram", "whatsapp", "telegram")
            .any { lowerCommand.contains(it) }
        return !hasShareOrPost && newsKeywords.any { lowerCommand.contains(it) }
    }

    fun isAutonomousSkillCommand(lowerCommand: String): Boolean {
        val clipOrReel = listOf("clip", "clips", "reel", "reels", "highlight", "highlights", "edit", "एडिट", "रील", "रील्स")
            .any { lowerCommand.contains(it) }
        val socialRoutine = listOf("instagram", "insta", "x (twitter)", "twitter", "threads", "social", "इंस्टाग्राम", "रील्स")
            .any { lowerCommand.contains(it) } &&
            listOf("trend", "trending", "viral", "routine", "feed", "post", "dm", "reply", "कंटेंट", "ट्रेंड", "वायरल")
                .any { lowerCommand.contains(it) }
        val newsToSocial = listOf("news", "खबर", "खबरें", "headlines")
            .any { lowerCommand.contains(it) } &&
            listOf("post", "share", "reel", "instagram", "whatsapp", "telegram", "भेज", "शेयर")
                .any { lowerCommand.contains(it) }
        return clipOrReel || socialRoutine || newsToSocial
    }

    fun runNewsBriefing(ctx: Context, rawCommand: String): String {
        val topic = extractTopic(rawCommand)
        val cachedValid = lastBriefing.isNotBlank() && (System.currentTimeMillis() - lastBriefingAt) < 10 * 60_000L
        if (cachedValid && topic.isBlank()) {
            return lastBriefing
        }

        val headlines = fetchTopHeadlines(topic)
        if (headlines.isEmpty()) {
            return "अभी ताज़ा खबरें fetch नहीं हो पाईं, थोड़ा बाद फिर से पूछें।"
        }

        val summary = summarizeBriefing(headlines, topic) ?: headlines.take(4).joinToString(" । ")
        if (topic.isBlank()) {
            lastBriefing = summary
            lastBriefingAt = System.currentTimeMillis()
        }
        GoalAndSafetyMemory.setActiveGoal(
            goalText = "News briefing: ${topic.ifBlank { "world & top headlines" }}",
            targetPackage = "com.google.android.googlequicksearchbox",
            status = "completed",
            ctx = ctx
        )
        return summary
    }

    fun buildSkillContext(job: String, pkg: String, ctx: Context): String {
        val q = job.lowercase(Locale.ROOT)
        val sb = StringBuilder()

        val wantsClipToReel = listOf("clip", "clips", "reel", "reels", "highlight", "highlights", "edit", "एडिट", "रील", "रील्स")
            .any { q.contains(it) }
        if (wantsClipToReel) {
            sb.append("### Skill: Autonomous Clip-to-Reel Pipeline\n")
            sb.append("- Step 1 (Source): If clips are not in Gallery/Files, search YouTube/Browser for matching clips or check existing media.\n")
            sb.append("- Step 2 (Editor): Use an installed video editor (CapCut `com.lemon.lvoverseas`, VN `com.frontrow.vlog`, InShot `com.camerasideas.instashot`, or YouCut). If missing, open Play Store (`com.android.vending`), search, and install it.\n")
            sb.append("- Step 3 (Viral Edit): Set 9:16 vertical aspect ratio, hook viewer in first 1-3 seconds, trim dead air, add crisp captions/cuts, and keep pacing tight for Instagram Reels.\n")
            sb.append("- Step 4 (Export & Verify): Export video to device storage and verify it appears in Gallery/Files before opening Instagram/posting.\n")
            sb.append("- Always ask user confirmation before final posting/publishing.\n")
        }

        val wantsSocialRoutine = listOf("instagram", "insta", "reel", "reels", "trend", "trending", "viral", "post", "dm", "social", "इंस्टाग्राम")
            .any { q.contains(it) }
        if (wantsSocialRoutine) {
            sb.append("### Skill: Independent Social Media Routine\n")
            sb.append("- Check current trends/search/feed first to align hook, audio, and format with short-form engagement patterns.\n")
            sb.append("- Prepare media/caption/recipient clearly on screen.\n")
            sb.append("- Strict Gate: Always ask user confirmation before publishing a post/reel or sending any DM/message.\n")
        }

        val wantsNews = listOf("news", "खबर", "खबरें", "headlines", "world", "match", "क्रिकेट")
            .any { q.contains(it) }
        if (wantsNews) {
            sb.append("### Skill: World News & Briefing\n")
            sb.append("- Gather key facts/headlines cleanly and avoid fabricating live numbers or breaking events.\n")
            sb.append("- Ask user confirmation before sharing news/posts publicly or to chats.\n")
        }

        return sb.toString().trim()
    }

    private fun extractTopic(rawCommand: String): String {
        val cleaned = rawCommand
            .lowercase(Locale.ROOT)
            .replace(Regex("\\b(world news|latest news|news briefing|breaking news|headlines|news|aaj ki khabar|aaj ki khabrein|taza khabar|taaza khabar|duniya ki khabar|sunao|batao|dikhao|खबरें|खबर|सुनाओ|बताओ)\\b"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return if (cleaned.length >= 2) cleaned else ""
    }

    private fun fetchTopHeadlines(topic: String): List<String> {
        return try {
            val rssUrl = if (topic.isNotBlank()) {
                "https://news.google.com/rss/search?q=${URLEncoder.encode(topic, "UTF-8")}&hl=hi&gl=IN&ceid=IN:hi"
            } else {
                "https://news.google.com/rss?hl=hi&gl=IN&ceid=IN:hi"
            }
            val url = URL(rssUrl)
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5_000
                readTimeout = 7_000
                setRequestProperty("User-Agent", "Mozilla/5.0")
            }
            val xml = conn.inputStream.use { stream ->
                BufferedReader(InputStreamReader(stream, "UTF-8")).use { it.readText() }
            }
            conn.disconnect()

            val items = ArrayList<String>()
            val itemRegex = Regex("<item>.*?</item>", setOf(RegexOption.DOT_MATCHES_ALL))
            val titleRegex = Regex("<title><!\\[CDATA\\[(.*?)\\]\\]></title>|<title>(.*?)</title>", setOf(RegexOption.DOT_MATCHES_ALL))
            for (m in itemRegex.findAll(xml)) {
                val tm = titleRegex.find(m.value) ?: continue
                val rawTitle = (tm.groups[1]?.value ?: tm.groups[2]?.value ?: "")
                    .replace("&amp;", "&")
                    .replace("&quot;", "\"")
                    .replace("&#39;", "'")
                    .trim()
                if (rawTitle.isNotBlank() && !rawTitle.equals("Google News", ignoreCase = true)) {
                    items.add(rawTitle)
                    if (items.size >= 6) break
                }
            }
            items
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun summarizeBriefing(headlines: List<String>, topic: String): String? {
        val key = Prefs.apiKey.trim()
        if (key.isEmpty()) return null
        return try {
            val prompt = buildString {
                append("Summarize these headlines concisely in natural Hindi/Hinglish for a voice assistant briefing (max 4 short points, no markdown symbols):\n")
                if (topic.isNotBlank()) append("Focus topic: $topic\n")
                headlines.forEachIndexed { i, h -> append("${i + 1}. $h\n") }
            }
            val url = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=${URLEncoder.encode(key, "UTF-8")}")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 6_000
                readTimeout = 10_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }
            val body = JSONObject().apply {
                put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))))
                put("generationConfig", JSONObject().apply {
                    put("temperature", 0.2)
                    put("thinkingConfig", JSONObject().put("thinkingBudget", 0))
                })
            }
            val raw = try {
                conn.outputStream.use { os -> os.write(body.toString().toByteArray(Charsets.UTF_8)) }
                if (conn.responseCode !in 200..299) return null
                conn.inputStream.use { ins -> BufferedReader(InputStreamReader(ins, "UTF-8")).use { it.readText() } }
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
                ?.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }
}