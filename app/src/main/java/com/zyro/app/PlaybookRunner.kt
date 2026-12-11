package com.zyro.app

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import java.net.URLEncoder
import java.util.Locale

object PlaybookRunner {

    sealed class ExecutionPlan {
        data class DirectIntent(
            val appName: String,
            val packageName: String,
            val intent: Intent,
            val summary: String
        ) : ExecutionPlan()

        data class UiSteps(
            val appName: String,
            val packageName: String,
            val taskKey: String,
            val steps: List<String>,
            val uiLandmarks: List<String>,
            val safetyWarning: String
        ) : ExecutionPlan()

        data class FallbackLaunch(
            val packageName: String,
            val reason: String
        ) : ExecutionPlan()
    }

    fun planFromCommand(
        rawCommand: String,
        targetQuery: String? = null,
        phoneOrUser: String? = null,
        destination: String? = null,
        context: Context? = null
    ): ExecutionPlan {
        val lower = rawCommand.lowercase(Locale.ROOT)
        val explicitInstallRequest = listOf("play store", "download app", "install app", "install karo", "download karo app")
            .any { lower.contains(it) } &&
            !listOf("video download", "reel download", "video maker mein", "video maker app").any { lower.contains(it) }

        if (AutonomousSkills.isVideoEditCommand(lower)) {
            val sourceReport = AutonomousSkills.inspectClipSource(rawCommand)
            val editor = resolveInstalledEditor(context, rawCommand)
            val editBlueprint = AutonomousSkills.buildFastEditBlueprint(rawCommand)
            val verifyReport = AutonomousSkills.verifyExportedOutput()

            val step1Text = if (sourceReport.hasUsableClips) {
                "Step 1 (Source): ${sourceReport.summary} Use matched clip or media inside the editor"
            } else {
                "Step 1 (Source): ${sourceReport.summary} Search/source clips if needed or use available media in app"
            }
            val step2Text = when {
                editor != null -> "Step 2 (Editor): Use ${editor.second} (${editor.first}) directly without opening Play Store"
                explicitInstallRequest -> "Step 2 (Editor): Open Play Store (com.android.vending) as requested to install an editor"
                else -> "Step 2 (Editor): Work inside the open or available Video Maker / video editor app on screen without opening Play Store"
            }
            val step3Text = "Step 3 (Fast Edit): Tap New Project / + if needed, load media, set ${editBlueprint.aspectRatio} framing, open with hook (${editBlueprint.hookStrategy}), trim/cut (${editBlueprint.trimStrategy}), and add captions (${editBlueprint.captionStrategy})"
            val step4Text = "Step 4 (Export & Verify): ${editBlueprint.exportCheck}. ${verifyReport.summary}"

            val steps = listOf(
                step1Text,
                step2Text,
                step3Text,
                step4Text
            )
            val landmarks = listOf("New Project", "+", "Gallery", "Media", "Ratio / Canvas", "9:16", "Timeline", "Trim / Split", "Text / Captions", "Export", "Save")
            val hint = if (context != null) {
                GoalAndSafetyMemory.buildGoalAndSafetyContext(rawCommand, editor?.first ?: "com.camerasideas.instashot", context)
                    .replace("\n", " ; ")
            } else {
                ""
            }
            return ExecutionPlan.UiSteps(
                appName = editor?.second ?: "Video Maker",
                packageName = editor?.first ?: "",
                taskKey = "edit_video_autonomous",
                steps = steps,
                uiLandmarks = landmarks,
                safetyWarning = if (hint.isBlank()) {
                    "Proceed directly on screen; confirm only before external posting/publishing/sending"
                } else {
                    "$hint ; Proceed directly on screen; confirm only before external posting/publishing/sending"
                }
            )
        }

        val guide = AppPlaybook.detectAppFromCommand(rawCommand) ?: resolvePreferredGuide(lower, context)
            ?: return ExecutionPlan.FallbackLaunch(
                packageName = "",
                reason = "No matching app found in AppPlaybook, AppContextMemory, or WorkflowMemory for command: $rawCommand"
            )

        when (guide.packageName) {
            "com.whatsapp" -> {
                val cleanTarget = phoneOrUser?.filter { it.isDigit() }
                if (!cleanTarget.isNullOrEmpty()) {
                    val encoded = targetQuery?.let { "?text=" + URLEncoder.encode(it, "UTF-8") } ?: ""
                    return ExecutionPlan.DirectIntent(
                        appName = guide.name,
                        packageName = guide.packageName,
                        intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$cleanTarget$encoded")).apply {
                            setPackage(guide.packageName)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        },
                        summary = "Direct WhatsApp chat link for $cleanTarget"
                    )
                }
            }

            "com.google.android.apps.maps" -> {
                val dest = destination ?: targetQuery ?: extractAfterKeyword(lower, listOf("to ", "for ", "navigate ", "par ", "pe "))
                if (!dest.isNullOrBlank()) {
                    return ExecutionPlan.DirectIntent(
                        appName = guide.name,
                        packageName = guide.packageName,
                        intent = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=${Uri.encode(dest.trim())}")).apply {
                            setPackage(guide.packageName)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        },
                        summary = "Direct Google Maps navigation to ${dest.trim()}"
                    )
                }
            }

            "com.google.android.dialer" -> {
                val number = phoneOrUser?.filter { it.isDigit() || it == '+' }
                if (!number.isNullOrBlank()) {
                    return ExecutionPlan.DirectIntent(
                        appName = guide.name,
                        packageName = guide.packageName,
                        intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        },
                        summary = "Direct dialer for $number"
                    )
                }
            }

            "com.spotify.music" -> {
                val q = targetQuery ?: extractAfterKeyword(lower, listOf("play ", "song ", "search ", "chalao ", "chala "))
                if (!q.isNullOrBlank()) {
                    return ExecutionPlan.DirectIntent(
                        appName = guide.name,
                        packageName = guide.packageName,
                        intent = Intent(Intent.ACTION_VIEW, Uri.parse("spotify:search:${Uri.encode(q.trim())}")).apply {
                            setPackage(guide.packageName)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        },
                        summary = "Direct Spotify search for ${q.trim()}"
                    )
                }
            }

            "com.google.android.youtube" -> {
                val q = targetQuery ?: extractAfterKeyword(lower, listOf("play ", "watch ", "search ", "chalao ", "chala "))
                if (!q.isNullOrBlank()) {
                    return ExecutionPlan.DirectIntent(
                        appName = guide.name,
                        packageName = guide.packageName,
                        intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=${Uri.encode(q.trim())}")).apply {
                            setPackage(guide.packageName)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        },
                        summary = "Direct YouTube search for ${q.trim()}"
                    )
                }
            }
        }

        val taskKey = inferTaskKey(lower, guide)
        val playbookSteps = guide.workflows[taskKey]
            ?: guide.workflows.values.firstOrNull()
            ?: listOf("Open ${guide.name} (${guide.packageName}) and perform requested action")

        val learned = WorkflowMemory.findMatchingWorkflow(rawCommand, guide.packageName, context)
        val combinedSteps = if (learned != null && learned.steps.isNotEmpty()) {
            (learned.steps.map { "[Learned] $it" } + playbookSteps).distinct()
        } else {
            playbookSteps
        }

        val healingRule = SelfHealingMemory.suggestRecovery(guide.packageName, guide.uiLandmarks.joinToString(" | "), context)
        val layer5Hint = if (context != null) {
            GoalAndSafetyMemory.buildGoalAndSafetyContext(rawCommand, guide.packageName, context)
        } else {
            ""
        }

        val combinedWarning = buildString {
            if (guide.warnings.isNotBlank()) append(guide.warnings.trim())
            if (healingRule != null) {
                if (isNotEmpty()) append(" | ")
                append("Healing hint: ${healingRule.recoveryAction} (${healingRule.issueType})")
            }
            if (layer5Hint.isNotBlank()) {
                if (isNotEmpty()) append(" | ")
                append(layer5Hint.replace("\n", " ; "))
            }
        }

        return ExecutionPlan.UiSteps(
            appName = guide.name,
            packageName = guide.packageName,
            taskKey = taskKey,
            steps = combinedSteps,
            uiLandmarks = guide.uiLandmarks,
            safetyWarning = combinedWarning
        )
    }

    private val editorCandidates: List<Pair<String, String>> = listOf(
        "com.camerasideas.instashot" to "Video Maker",
        "com.frontrow.vlog" to "VN",
        "com.lemon.lvoverseas" to "CapCut",
        "com.ryzenrise.youcut" to "YouCut",
        "com.nexstreaming.app.kinemasterfree" to "KineMaster",
        "com.xinmei365.video" to "VivaVideo"
    )

    internal fun resolveInstalledEditor(context: Context?, command: String = ""): Pair<String, String>? {
        val ctx = context ?: return null
        val lowCmd = command.lowercase(Locale.ROOT)
        for ((pkg, label) in editorCandidates) {
            val key = label.lowercase(Locale.ROOT)
            if (lowCmd.contains(key) && ctx.packageManager.getLaunchIntentForPackage(pkg) != null) {
                return pkg to label
            }
        }
        val atlasResolved = AppAtlas.resolvePackage(command)
        if (!atlasResolved.isNullOrBlank() && ctx.packageManager.getLaunchIntentForPackage(atlasResolved) != null) {
            val label = AppAtlas.findEntry(atlasResolved)?.name ?: "Video Maker"
            return atlasResolved to label
        }
        for ((pkg, label) in editorCandidates) {
            if (ctx.packageManager.getLaunchIntentForPackage(pkg) != null) return pkg to label
        }
        return findInstalledVideoEditorByScan(ctx)
    }

    private fun findInstalledVideoEditorByScan(ctx: Context): Pair<String, String>? {
        return try {
            val pm = ctx.packageManager
            val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val resolveList = pm.queryIntentActivities(mainIntent, PackageManager.MATCH_ALL)
            val editorHints = listOf("video maker", "video editor", "reel maker", "vlog", "capcut", "inshot", "youcut", "kinemaster", "vivavideo", "editor")
            for (info in resolveList) {
                val pkg = info.activityInfo?.packageName.orEmpty()
                if (pkg.isBlank() || pkg == "com.android.vending" || pkg == ctx.packageName) continue
                val label = info.loadLabel(pm)?.toString()?.trim().orEmpty()
                val combined = "${label.lowercase(Locale.ROOT)} ${pkg.lowercase(Locale.ROOT)}"
                if (editorHints.any { combined.contains(it) }) {
                    return pkg to label.ifBlank { "Video Maker" }
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    internal fun launchStep2Editor(context: Context, command: String = ""): String {
        val editor = resolveInstalledEditor(context, command)
        if (editor != null) {
            val ok = launchApp(context, editor.first, command)
            return if (ok) "Launched ${editor.second} (${editor.first}) for Step 2 editing."
            else "Found ${editor.second} (${editor.first}) but launch intent failed."
        }
        val wantsStore = command.lowercase(Locale.ROOT).let { low ->
            low.contains("play store") || low.contains("install") || low.contains("download app")
        }
        if (!wantsStore) {
            return "Working directly with the open/available editor on screen without opening Play Store."
        }
        return try {
            val storeIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/search?q=video+editor&c=apps")).apply {
                setPackage("com.android.vending")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(storeIntent)
            "Opened Play Store search for video editors."
        } catch (_: Exception) {
            "Play Store could not be opened; continuing on current screen."
        }
    }

    fun launchApp(context: Context, packageName: String, command: String = ""): Boolean {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
        if (launchIntent == null) {
            if (command.isNotBlank()) {
                SelfHealingMemory.recordFriction(
                    packageName = packageName,
                    screenText = command,
                    issueType = "launch_intent_missing",
                    recoveryAction = "open_app_via_launcher_or_search",
                    healed = false,
                    ctx = context
                )
            }
            return false
        }
        val resolvedName = AppPlaybook.detectAppFromCommand(command)?.name
            ?: packageName.substringAfterLast('.')
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launchIntent)
        SelfHealingMemory.markHealed(packageName, command, "launch_app", context)
        if (command.isNotBlank()) {
            GoalAndSafetyMemory.setActiveGoal(
                goalText = command,
                targetPackage = packageName,
                status = "in_progress",
                ctx = context
            )
            AppContextMemory.recordTaskOutcome(
                command = command,
                packageName = packageName,
                appName = resolvedName,
                success = true,
                note = "launched via PlaybookRunner",
                ctx = context
            )
            WorkflowMemory.recordWorkflow(
                command = command,
                packageName = packageName,
                steps = listOf("launch_app($packageName)"),
                success = true,
                ctx = context
            )
        }
        return true
    }

    private fun resolvePreferredGuide(lower: String, context: Context?): AppPlaybook.AppGuide? {
        val categoryHints = listOf(
            "Food" to listOf("food", "khana", "eat", "biryani", "pizza", "burger", "order"),
            "Grocery" to listOf("grocery", "sabzi", "milk", "vegetables"),
            "Ride" to listOf("cab", "auto", "bike", "ride", "drop", "pickup"),
            "Music" to listOf("song", "music", "gaana", "playlist"),
            "Video" to listOf("video", "watch", "shorts", "movie"),
            "Maps" to listOf("navigate", "directions", "map", "rasta")
        )
        for ((category, keywords) in categoryHints) {
            if (keywords.any { lower.contains(it) }) {
                val pref = AppContextMemory.getPreferredAppForCategory(category, context)
                if (pref != null && pref.packageName.isNotBlank()) {
                    val byPkg = findGuideForPreferredApp(pref.packageName, pref.appName)
                    if (byPkg != null) return byPkg
                }
            }
        }
        return null
    }

    private fun findGuideForPreferredApp(packageName: String, appName: String): AppPlaybook.AppGuide? {
        if (appName.isNotBlank()) {
            AppPlaybook.detectAppFromCommand(appName)?.let { return it }
        }
        val pkgTail = packageName.substringAfterLast('.').lowercase(Locale.ROOT)
        return if (pkgTail.isNotBlank() && pkgTail.length >= 3) AppPlaybook.detectAppFromCommand(pkgTail) else null
    }

    private fun inferTaskKey(lower: String, guide: AppPlaybook.AppGuide): String {
        val keywordMap = listOf(
            "send_message" to listOf("message", "msg", "text", "dm", "chat", "bhej", "likh"),
            "send_dm" to listOf("dm", "message", "bhej"),
            "send_sms" to listOf("sms", "text"),
            "send_email" to listOf("email", "mail", "gmail"),
            "voice_call" to listOf("call", "voice call", "phone"),
            "video_call" to listOf("video call"),
            "call_number" to listOf("call", "dial", "phone"),
            "scan_qr" to listOf("qr", "scan"),
            "pay_contact" to listOf("pay", "bhej", "send money", "transfer"),
            "pay_number" to listOf("pay", "number", "recharge"),
            "check_balance" to listOf("balance", "bank", "paise"),
            "order_food" to listOf("order", "food", "khana", "mangwa", "eat"),
            "order_grocery" to listOf("grocery", "sabzi", "milk", "order", "mangwa"),
            "book_ride" to listOf("cab", "auto", "bike", "ride", "book", "uber", "ola", "rapido"),
            "start_navigation" to listOf("navigate", "navigation", "directions", "map", "rasta"),
            "play_video" to listOf("video", "play", "watch", "dekh"),
            "play_song" to listOf("song", "music", "gaana", "play", "sun"),
            "search_trains" to listOf("train", "irctc", "ticket"),
            "check_live_status" to listOf("live train", "where is my train", "status"),
            "search_product" to listOf("search", "buy", "product", "amazon", "flipkart"),
            "toggle_wifi" to listOf("wifi", "wi-fi"),
            "toggle_bluetooth" to listOf("bluetooth"),
            "set_alarm" to listOf("alarm", "wake")
        )
        for ((candidateKey, words) in keywordMap) {
            if (guide.workflows.containsKey(candidateKey) && words.any { lower.contains(it) }) return candidateKey
        }
        return guide.workflows.keys.firstOrNull() ?: "default"
    }

    private fun extractAfterKeyword(lower: String, keywords: List<String>): String? {
        for (kw in keywords) {
            val idx = lower.indexOf(kw)
            if (idx >= 0) {
                val tail = lower.substring(idx + kw.length).trim()
                if (tail.isNotEmpty()) return tail
            }
        }
        return null
    }
}