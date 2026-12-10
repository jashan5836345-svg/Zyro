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
                "No brand-new file detected yet; latest video in storage is ${fallbackLatest.name} (${fallbackLatest.sizeMb}MB). Check editor export progress or UI completion."
            } else {
                "No video file detected in storage yet; complete Export in editor and verify output on screen."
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
                fallbackPackage = "com.android.vending"
            )
        }
        val atlasPkg = AppAtlas.resolvePackage(job)
        val editorPkgs = setOf(
            "com.frontrow.vlog",
            "com.lemon.lvoverseas",
            "com.camerasideas.instashot",
            "com.ryzenrise.youcut",
            "com.nexstreaming.app.kinemasterfree",
            "com.xinmei365.video"
        )
        val desiredPkg = if (atlasPkg in editorPkgs && atlasPkg != null) atlasPkg else "com.frontrow.vlog"
        val desiredLabel = AppAtlas.findEntry(desiredPkg)?.name ?: "VN"
        return EditorTarget(
            packageName = desiredPkg,
            label = desiredLabel,
            isInstalled = false,
            fallbackPackage = "com.android.vending"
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
            "ka", "ki", "ke", "se", "aur", "for", "to", "a", "an", "the", "with", "my", "mera", "meri"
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
            "source", "download", "डाउनलोड", "find", "dhundho", "ढूंढो", "9:16", "trim", "cut", "caption"
        )
        val cleaned = job.lowercase(Locale.ROOT)
            .split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.length >= 2 && it !in stop }
            .joinToString(" ")
            .trim()
        return if (cleaned.isNotBlank()) "$cleaned clip" else "trending short video clip"
    }

    fun inspectClipSource(job: String): ClipSourceReport {
        val assets = findLocalVideoAssets(job = job, maxItems = 8)
        val query = extractSourceQuery(job)
        if (assets.isEmpty()) {
            return ClipSourceReport(
                hasUsableClips = false,
                clips = emptyList(),
                summary = "No usable local clips in Movies/Downloads/DCIM; source needed via YouTube/browser/app.",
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
            "No local clips found; opened YouTube search for '${report.suggestedSourceQuery}' to source clips."
        } catch (_: Exception) {
            try {
                val webIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                ctx.startActivity(webIntent)
                "No local clips found; opened browser search for '${report.suggestedSourceQuery}' to source clips."
            } catch (_: Exception) {
                "No local clips found and could not auto-open YouTube/browser for '${report.suggestedSourceQuery}'."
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
        val geminiDirection = if (Prefs.hasGemini && isVideoEditCommand(job.lowercase(Locale.ROOT))) {
            Brain.quickText(
                "Task: \"$job\". Local clips found: ${if (clips.isEmpty()) "none" else clips.joinToString(", ")}. " +
                    "Editor target: ${if (editorTarget.isInstalled) "${editorTarget.label} (${editorTarget.packageName})" else "none installed -> fallback ${editorTarget.fallbackPackage}"}. " +
                    "Target aspect: ${editBlueprint.aspectRatio}. " +
                    "Write a concise 4-line zero-step execution plan: clip sourcing if needed, editor choice, hook/trim/captions/aspect edit, and export+verify check. Plain text only.",
                180
            )?.trim().orEmpty()
        } else {
            ""
        }

        return buildString {
            append("ZERO-STEP AUTONOMOUS MODE: Execute directly without excuses or step-by-step stalling; adapt to whatever is on screen and finish.\n")
            append("Step 1 Source status: ").append(sourceReport.summary).append('\n')
            if (!sourceReport.hasUsableClips) {
                append("Step 1 Action hint: Source clips using query \"${sourceReport.suggestedSourceQuery}\" via YouTube/Browser or available app.\n")
            }
            if (editorTarget.isInstalled) {
                append("Step 2 Editor status: Installed editor ready -> ${editorTarget.label} (${editorTarget.packageName}).\n")
            } else {
                append("Step 2 Editor status: No video editor installed; open Play Store (${editorTarget.fallbackPackage}) to install ${editorTarget.label} or another editor.\n")
            }
            if (isVideoEditCommand(job.lowercase(Locale.ROOT))) {
                append("Step 3 Fast Edit rules: Aspect=${editBlueprint.aspectRatio} | Hook=${editBlueprint.hookStrategy} | Trim=${editBlueprint.trimStrategy} | Captions=${editBlueprint.captionStrategy}\n")
                append("Step 4 Export & Verify: ").append(editBlueprint.exportCheck).append(" Status: ").append(exportVerify.summary).append('\n')
            }
            if (clips.isNotEmpty()) {
                append("Recent local video clips: ").append(clips.joinToString("; ")).append(".\n")
            } else {
                append("No local video clips found in standard folders; source clips via YouTube/browser/app if extra clips are needed.\n")
            }
            if (plan is PlaybookRunner.ExecutionPlan.UiSteps) {
                append("Roadmap (${plan.appName} /${plan.taskKey}): ").append(plan.steps.joinToString(" -> ")).append(".\n")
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
            val sourceReport = inspectClipSource(job)
            val editorTarget = resolveEditorTarget(ctx, job)
            val editBlueprint = buildFastEditBlueprint(job)
            val editorLine = if (editorTarget.isInstalled) {
                "Open installed video editor ${editorTarget.label} (`${editorTarget.packageName}`)."
            } else {
                "No video editor installed; open Play Store (`${editorTarget.fallbackPackage}`) and install VN, CapCut, InShot, or YouCut."
            }
            sb.append("### Skill: Autonomous Clip-to-Reel Pipeline\n")
            sb.append("- Push forward actively on every step; do not make excuses or stop early unless genuinely blocked.\n")
            sb.append("- Step 1 (Source): ").append(sourceReport.summary)
            sb.append(" If missing or insufficient, search YouTube/Browser (query: \"${sourceReport.suggestedSourceQuery}\") or check apps to source needed clips.\n")
            sb.append("- Step 2 (Editor): ").append(editorLine).append('\n')
            sb.append("- Step 3 (Fast Edit): Start new project, load media, and apply all four edit pillars:\n")
            sb.append("  * Aspect & Framing: Set ${editBlueprint.aspectRatio} and center key subjects cleanly.\n")
            sb.append("  * Opening Hook: ").append(editBlueprint.hookStrategy).append('\n')
            sb.append("  * Timeline Trimming: ").append(editBlueprint.trimStrategy).append('\n')
            sb.append("  * Captions & Overlays: ").append(editBlueprint.captionStrategy).append('\n')
            sb.append("- Step 4 (Export & Verify): ").append(editBlueprint.exportCheck)
            sb.append(" Confirm export finished/saved cleanly; only ask confirmation if posting/publishing/sending externally.\n")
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