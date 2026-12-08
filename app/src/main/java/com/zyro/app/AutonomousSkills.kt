package com.zyro.app

import android.content.Context
import android.os.Environment
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

object AutonomousSkills {

    private var lastBriefing: String = ""
    private var lastBriefingAt: Long = 0L

    fun warmUp(ctx: Context? = null) {
        if (lastBriefing.isNotEmpty() && System.currentTimeMillis() - lastBriefingAt > 30 * 60_000L) {
            lastBriefing = ""
        }
    }

    fun isVideoEditCommand(lowerCommand: String): Boolean {
        return listOf(
            "video edit", "edit video", "ye wali video edit", "yeh wali video edit",
            "clip to reel", "make reel", "reel banao", "video banao", "edit karo", "video edit karo"
        ).any { lowerCommand.contains(it) } ||
            (listOf("video", "वीडियो", "clip", "clips", "reel", "reels", "रील", "रील्स").any { lowerCommand.contains(it) } &&
                listOf("edit", "एडिट", "trim", "cut", "caption", "captions", "banao", "बनाओ").any { lowerCommand.contains(it) })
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
        val clipOrReel = isVideoEditCommand(lowerCommand) ||
            listOf("clip", "clips", "reel", "reels", "highlight", "highlights", "edit", "एडिट", "रील", "रील्स")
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

    fun findLocalVideoClips(maxItems: Int = 8): List<String> {
        val dirs = listOfNotNull(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            File(Environment.getExternalStorageDirectory(), "DCIM/Camera"),
            File(Environment.getExternalStorageDirectory(), "DCIM")
        )
        val exts = setOf("mp4", "mkv", "mov", "webm", "3gp", "avi")
        val found = ArrayList<File>()
        for (dir in dirs) {
            if (!dir.exists() || !dir.isDirectory) continue
            val files = dir.listFiles() ?: continue
            for (f in files) {
                if (f.isFile && f.length() > 50_000L) {
                    val ext = f.extension.lowercase(Locale.ROOT)
                    if (ext in exts) found.add(f)
                }
            }
        }
        return found.sortedByDescending { it.lastModified() }
            .take(maxItems)
            .map { "${it.name} (${it.length() / (1024 * 1024).coerceAtLeast(1)}MB)" }
    }

    fun prepareZeroStepBrief(job: String, ctx: Context): String {
        val clips = findLocalVideoClips()
        val editor = PlaybookRunner.resolveInstalledEditor(ctx)
        val plan = PlaybookRunner.planFromCommand(job, context = ctx)
        val geminiDirection = if (Prefs.hasGemini && isVideoEditCommand(job.lowercase(Locale.ROOT))) {
            Brain.quickText(
                "Task: \"$job\". Local clips found: ${if (clips.isEmpty()) "none" else clips.joinToString(", ")}. " +
                    "Installed editor: ${editor?.second ?: "none"}. " +
                    "Write a concise 4-line zero-step execution plan: clip sourcing if needed, editor choice, pacing/cuts/captions, and export check. Plain text only.",
                180
            )?.trim().orEmpty()
        } else {
            ""
        }

        return buildString {
            append("ZERO-STEP AUTONOMOUS MODE: Do not ask the user step-by-step; figure out missing clips/apps and execute end-to-end.\n")
            if (editor != null) append("Detected video editor: ${editor.second} (${editor.first}).\n")
            else append("No video editor pre-detected; check/install a video editor via Play Store if editing requires it.\n")
            if (clips.isNotEmpty()) {
                append("Recent local video clips: ").append(clips.joinToString("; ")).append(".\n")
            } else {
                append("No local video clips found in standard folders; source clips via YouTube/browser/app if extra clips are needed.\n")
            }
            if (plan is PlaybookRunner.ExecutionPlan.UiSteps) {
                append("Roadmap (${plan.appName} / ${plan.taskKey}): ").append(plan.steps.joinToString(" -> ")).append(".\n")
            }
            if (geminiDirection.isNotBlank()) {
                append("Gemini execution plan:\n").append(geminiDirection).append('\n')
            }
        }.trim()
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

        val wantsClipToReel = isVideoEditCommand(q) ||
            listOf("clip", "clips", "reel", "reels", "highlight", "highlights", "edit", "एडिट", "रील", "रील्स")
                .any { q.contains(it) }
        if (wantsClipToReel) {
            sb.append("### Skill: Autonomous Clip-to-Reel Pipeline\n")
            sb.append("- Act autonomously without asking step-by-step instructions unless a critical choice is truly blocked.\n")
            sb.append("- Step 1 (Source): Check Gallery/Movies/Downloads for target/source clips; if missing or insufficient, search YouTube/Browser or check apps to source needed clips.\n")
            sb.append("- Step 2 (Editor): Open an installed video editor (VN `com.frontrow.vlog`, CapCut `com.lemon.lvoverseas`, InShot `com.camerasideas.instashot`, or YouCut). If none is installed, open Play Store (`com.android.vending`) and install one.\n")
            sb.append("- Step 3 (Fast Edit): Start new project, load media, trim/cut dead air, keep strong opening hook, add captions/transitions cleanly, and format for target aspect ratio (9:16 for reels).\n")
            sb.append("- Step 4 (Export & Verify): Export to device storage and confirm output before posting/sharing.\n")
            sb.append("- Always ask user confirmation before final posting/publishing/sending externally.\n")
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
```[cite: 1]

Agli file (`Agent.kt`) bhejun?