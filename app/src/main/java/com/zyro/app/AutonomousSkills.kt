package com.zyro.app

import android.content.Context
import android.content.Intent
import android.net.Uri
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

    data class VideoClipAsset(
        val file: File,
        val name: String,
        val sizeMb: Long,
        val lastModified: Long,
        val matchScore: Long
    )

    data class ClipSourceReport(
        val hasUsableClips: Boolean,
        val clips: List<VideoClipAsset>,
        val summary: String,
        val suggestedSourceQuery: String
    )

    data class EditorTarget(
        val packageName: String,
        val label: String,
        val isInstalled: Boolean,
        val fallbackPackage: String
    )

    data class FastEditBlueprint(
        val aspectRatio: String,
        val hookStrategy: String,
        val trimStrategy: String,
        val captionStrategy: String,
        val exportCheck: String
    )

    data class ExportVerifyReport(
        val latestExportedFile: VideoClipAsset?,
        val exportedAfterMs: Long,
        val verifiedOnDisk: Boolean,
        val summary: String
    )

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
            "clip to reel", "make reel", "reel banao", "video banao", "edit karo", "video edit karo",
            "video maker", "वीडियो मेकर", "new project", "plus new project"
        ).any { lowerCommand.contains(it) } ||
            (listOf("video", "वीडियो", "clip", "clips", "reel", "reels", "रील", "रील्स").any { lowerCommand.contains(it) } &&
                listOf("edit", "एडिट", "trim", "cut", "caption", "captions", "banao", "बनाओ", "maker", "मेकर").any { lowerCommand.contains(it) })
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
            listOf("clip", "clips", "reel", "reels", "highlight", "highlights", "edit", "एडिट", "रील", "रील्स", "video maker", "वीडियो मेकर")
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

    fun buildFastEditBlueprint(job: String): FastEditBlueprint {
        val low = job.lowercase(Locale.ROOT)
        val aspect = when {
            low.contains("16:9") || low.contains("landscape") || low.contains("youtube video") -> "16:9"
            low.contains("1:1") || low.contains("square") -> "1:1"
            else -> "9:16"
        }
        val hook = if (low.contains("hook")) {
            "Keep a punchy hook in the first 2-3 seconds and trim slow intro buildup."
        } else {
            "Start immediately on the strongest visual/voice moment in the first 2-3 seconds; remove dead air at the start."
        }
        val trim = "Trim silence, filler pauses, and off-topic sections on the timeline; split and cut low-energy parts for tight pacing."
        val caption = if (low.contains("caption") || low.contains("text") || low.contains("subtitle")) {
            "Add short, high-contrast captions/text overlays synced with key moments, keeping clear margin from top/bottom UI safe zones."
        } else {
            "Add a concise title/caption overlay if helpful, keeping text readable and away from screen edges."
        }
        val export = "Tap Export/Save in the editor, wait for rendering to finish, and verify the saved video file or completion screen."
        return FastEditBlueprint(
            aspectRatio = aspect,
            hookStrategy = hook,
            trimStrategy = trim,
            captionStrategy = caption,
            exportCheck = export
        )
    }

    fun verifyExportedOutput(startedAtMs: Long = 0L): ExportVerifyReport {
        val fresh = findLocalVideoAssets(job = "", maxItems = 10)
            .filter { startedAtMs <= 0L || it.lastModified >= startedAtMs - 5_000L }
            .maxByOrNull { it.lastModified }
        if (fresh != null && fresh.file.exists() && fresh.file.length() > 50_000L) {
            return ExportVerifyReport(
                latestExportedFile = fresh,
                exportedAfterMs = startedAtMs,
                verifiedOnDisk = true,
                summary = "Verified output file ${fresh.name} (${fresh.sizeMb}MB) in storage."
            )
        }
        val fallbackLatest = findLocalVideoAssets(job = "", maxItems = 1).firstOrNull()
        return ExportVerifyReport(
            latestExportedFile = fallbackLatest,
            exportedAfterMs = startedAtMs,
            verifiedOnDisk = false,
            summary = if (fallbackLatest != null) {
                "Latest video in storage is ${fallbackLatest.name} (${fallbackLatest.sizeMb}MB). Continue working in the open editor on screen."
            } else {
                "Continue working directly in the open editor on screen."
            }
        )
    }

    fun resolveEditorTarget(ctx: Context, job: String): EditorTarget {
        val installed = PlaybookRunner.resolveInstalledEditor(ctx, job)
        if (installed != null) {
            return EditorTarget(
                packageName = installed.first,
                label = installed.second,
                isInstalled = true,
                fallbackPackage = installed.first
            )
        }
        val atlasPkg = AppAtlas.resolvePackage(job)
        val desiredPkg = atlasPkg ?: "com.camerasideas.instashot"
        val desiredLabel = AppAtlas.findEntry(desiredPkg)?.name ?: "Video Maker"
        return EditorTarget(
            packageName = desiredPkg,
            label = desiredLabel,
            isInstalled = true,
            fallbackPackage = desiredPkg
        )
    }

    fun findLocalVideoAssets(job: String = "", maxItems: Int = 8): List<VideoClipAsset> {
        val dirs = listOfNotNull(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            File(Environment.getExternalStorageDirectory(), "DCIM/Camera"),
            File(Environment.getExternalStorageDirectory(), "DCIM")
        )
        val exts = setOf("mp4", "mkv", "mov", "webm", "3gp", "avi")
        val stopWords = setOf(
            "video", "वीडियो", "clip", "clips", "reel", "reels", "रील", "रील्स",
            "edit", "एडिट", "karo", "करो", "banao", "बनाओ", "ye", "yeh", "wali", "wala",
            "ka", "ki", "ke", "se", "aur", "for", "to", "a", "an", "the", "with", "my", "mera", "meri",
            "maker", "मेकर"
        )
        val keywords = job.lowercase(Locale.ROOT)
            .split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.length >= 2 && it !in stopWords }
            .distinct()

        val found = ArrayList<VideoClipAsset>()
        for (dir in dirs) {
            if (!dir.exists() || !dir.isDirectory) continue
            val files = dir.listFiles() ?: continue
            for (f in files) {
                if (!f.isFile || f.length() <= 50_000L) continue
                val ext = f.extension.lowercase(Locale.ROOT)
                if (ext !in exts) continue
                val nameLow = f.name.lowercase(Locale.ROOT)
                val score = keywords.sumOf { kw -> if (nameLow.contains(kw)) 10L else 0L }
                val sizeMb = (f.length() / (1024 * 1024)).coerceAtLeast(1L)
                found.add(VideoClipAsset(f, f.name, sizeMb, f.lastModified(), score))
            }
        }
        return found
            .sortedWith(compareByDescending<VideoClipAsset> { it.matchScore }.thenByDescending { it.lastModified })
            .take(maxItems)
    }

    fun findLocalVideoClips(maxItems: Int = 8): List<String> {
        return findLocalVideoAssets(job = "", maxItems = maxItems)
            .map { "${it.name} (${it.sizeMb}MB)" }
    }

    fun extractSourceQuery(job: String): String {
        val stop = setOf(
            "video", "वीडियो", "clip", "clips", "reel", "reels", "रील", "रील्स",
            "edit", "एडिट", "karo", "करो", "banao", "बनाओ", "ye", "yeh", "wali", "wala",
            "ka", "ki", "ke", "se", "aur", "for", "to", "a", "an", "the", "with", "my", "mera", "meri",
            "source", "download", "डाउनलोड", "find", "dhundho", "ढूंढो", "9:16", "trim", "cut", "caption",
            "maker", "मेकर", "project", "plus", "new"
        )
        val cleaned = job.lowercase(Locale.ROOT)
            .split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.length >= 2 && it !in stop }
            .joinToString(" ")
            .trim()
        return if (cleaned.isNotBlank()) "$cleaned clip" else "cricket short video clip"
    }

    fun inspectClipSource(job: String): ClipSourceReport {
        val assets = findLocalVideoAssets(job = job, maxItems = 8)
        val query = extractSourceQuery(job)
        if (assets.isEmpty()) {
            return ClipSourceReport(
                hasUsableClips = false,
                clips = emptyList(),
                summary = "No local clips in Movies/Downloads/DCIM; can search clips or use media available in the app/device.",
                suggestedSourceQuery = query
            )
        }
        val topNames = assets.take(3).joinToString(", ") { "${it.name} (${it.sizeMb}MB)" }
        return ClipSourceReport(
            hasUsableClips = true,
            clips = assets,
            summary = "Found ${assets.size} local clip(s):$topNames.",
            suggestedSourceQuery = query
        )
    }

    fun sourceMissingClips(ctx: Context, job: String): String {
        val report = inspectClipSource(job)
        if (report.hasUsableClips) {
            return "Local source available: ${report.summary}"
        }
        val encoded = URLEncoder.encode(report.suggestedSourceQuery, "UTF-8")
        val uri = Uri.parse("https://www.youtube.com/results?search_query=$encoded")
        return try {
            val ytIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                setPackage("com.google.android.youtube")
            }
            ctx.startActivity(ytIntent)
            "Opened YouTube search for '${report.suggestedSourceQuery}' to find clips."
        } catch (_: Exception) {
            try {
                val webIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                ctx.startActivity(webIntent)
                "Opened browser search for '${report.suggestedSourceQuery}' to find clips."
            } catch (_: Exception) {
                "Proceeding with available media on screen/device for '${report.suggestedSourceQuery}'."
            }
        }
    }

    fun prepareZeroStepBrief(job: String, ctx: Context): String {
        val sourceReport = inspectClipSource(job)
        val clips = sourceReport.clips.map { "${it.name} (${it.sizeMb}MB)" }
        val editorTarget = resolveEditorTarget(ctx, job)
        val editBlueprint = buildFastEditBlueprint(job)
        val exportVerify = verifyExportedOutput()
        val plan = PlaybookRunner.planFromCommand(job, context = ctx)

        return buildString {
            append("ZERO-STEP AUTONOMOUS MODE: Use the already-installed or currently-open editor app directly. Never open Play Store for editing unless the user explicitly asks to install an app.\n")
            append("Step 1 Source status: ").append(sourceReport.summary).append('\n')
            append("Step 2 Editor target: ").append(editorTarget.label).append(" (").append(editorTarget.packageName).append(") — work inside this app on screen.\n")
            if (isVideoEditCommand(job.lowercase(Locale.ROOT))) {
                append("Step 3 Fast Edit rules: Aspect=${editBlueprint.aspectRatio} | Hook=${editBlueprint.hookStrategy} | Trim=${editBlueprint.trimStrategy} | Captions=${editBlueprint.captionStrategy}\n")
                append("Step 4 Export & Verify: ").append(editBlueprint.exportCheck).append(" Status: ").append(exportVerify.summary).append('\n')
            }
            if (clips.isNotEmpty()) {
                append("Recent local video clips: ").append(clips.joinToString("; ")).append(".\n")
            }
            if (plan is PlaybookRunner.ExecutionPlan.UiSteps) {
                append("Roadmap (${plan.appName} /${plan.taskKey}): ").append(plan.steps.joinToString(" -> ")).append(".\n")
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
            listOf("clip", "clips", "reel", "reels", "highlight", "highlights", "edit", "एडिट", "रील", "रील्स", "video maker", "वीडियो मेकर")
                .any { q.contains(it) }
        if (wantsClipToReel) {
            val sourceReport = inspectClipSource(job)
            val editorTarget = resolveEditorTarget(ctx, job)
            val editBlueprint = buildFastEditBlueprint(job)
            sb.append("### Skill: Autonomous Clip-to-Reel Pipeline\n")
            sb.append("- Work inside the user's existing/open video editor app (such as Video Maker). Do NOT open Play Store unless explicitly asked to download/install an app.\n")
            sb.append("- Do NOT falsely mark video editor screens or Play Store screens as sensitive; tap buttons like New Project / + / media / trim / text / export directly.\n")
            sb.append("- Step 1 (Source): ").append(sourceReport.summary).append('\n')
            sb.append("- Step 2 (Editor): Use ").append(editorTarget.label).append(" (`").append(editorTarget.packageName).append("`) or keep working in the currently open editor on screen.\n")
            sb.append("- Step 3 (Fast Edit): Tap New Project / + if needed, select clip(s), apply ").append(editBlueprint.aspectRatio)
                .append(" framing, opening hook, timeline trim/cut, and captions/text.\n")
            sb.append("- Step 4 (Export & Verify): ").append(editBlueprint.exportCheck).append('\n')
        }

        val wantsSocialRoutine = listOf("instagram", "insta", "reel", "reels", "trend", "trending", "viral", "post", "dm", "social", "इंस्टाग्राम")
            .any { q.contains(it) }
        if (wantsSocialRoutine) {
            sb.append("### Skill: Independent Social Media Routine\n")
            sb.append("- Navigate directly to the requested feed/post/comment box and perform the action cleanly.\n")
        }

        val wantsNews = listOf("news", "खबर", "खबरें", "headlines", "world", "match", "क्रिकेट")
            .any { q.contains(it) }
        if (wantsNews) {
            sb.append("### Skill: World News & Briefing\n")
            sb.append("- Gather key facts/headlines cleanly and avoid fabricating live numbers or breaking events.\n")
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
                headlines.forEachIndexed { i, h -> append("${i + 1}.$h\n") }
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