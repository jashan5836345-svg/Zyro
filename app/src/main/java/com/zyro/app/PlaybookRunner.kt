package com.zyro.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import java.net.URLEncoder
import java.util.Locale

/**
 * PlaybookRunner.kt
 * User ke command, Layer 2 context memory, Layer 3 learned workflows, Layer 4 self-healing
 * hints, aur Layer 5 goal/safety context ko samajhkar sabse tez execution plan banata hai
 * (DirectIntent, UiSteps, ya FallbackLaunch).
 */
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
        val detectedGuide = AppPlaybook.detectAppFromCommand(rawCommand)
        val guide = detectedGuide ?: resolvePreferredGuide(lower, context)
            ?: return ExecutionPlan.FallbackLaunch(
                packageName = "",
                reason = "No matching app found in AppPlaybook, AppContextMemory, or WorkflowMemory for command: $rawCommand"
            )

        when (guide.packageName) {
            "com.whatsapp" -> {
                val cleanTarget = phoneOrUser?.filter { it.isDigit() }
                if (!cleanTarget.isNullOrEmpty()) {
                    val encoded = targetQuery?.let {
                        "?text=" + URLEncoder.encode(it, "UTF-8")
                    } ?: ""
                    val uri = Uri.parse("https://wa.me/$cleanTarget$encoded")
                    return ExecutionPlan.DirectIntent(
                        appName = guide.name,
                        packageName = guide.packageName,
                        intent = Intent(Intent.ACTION_VIEW, uri).apply {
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
                    val uri = Uri.parse("google.navigation:q=${Uri.encode(dest.trim())}")
                    return ExecutionPlan.DirectIntent(
                        appName = guide.name,
                        packageName = guide.packageName,
                        intent = Intent(Intent.ACTION_VIEW, uri).apply {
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
                    val uri = Uri.parse("tel:$number")
                    return ExecutionPlan.DirectIntent(
                        appName = guide.name,
                        packageName = guide.packageName,
                        intent = Intent(Intent.ACTION_DIAL, uri).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        },
                        summary = "Direct dialer for $number"
                    )
                }
            }

            "com.spotify.music" -> {
                val q = targetQuery ?: extractAfterKeyword(lower, listOf("play ", "song ", "search ", "chalao ", "chala "))
                if (!q.isNullOrBlank()) {
                    val uri = Uri.parse("spotify:search:${Uri.encode(q.trim())}")
                    return ExecutionPlan.DirectIntent(
                        appName = guide.name,
                        packageName = guide.packageName,
                        intent = Intent(Intent.ACTION_VIEW, uri).apply {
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
                    val uri = Uri.parse("https://www.youtube.com/results?search_query=${Uri.encode(q.trim())}")
                    return ExecutionPlan.DirectIntent(
                        appName = guide.name,
                        packageName = guide.packageName,
                        intent = Intent(Intent.ACTION_VIEW, uri).apply {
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
            val byName = AppPlaybook.detectAppFromCommand(appName)
            if (byName != null) return byName
        }
        val pkgTail = packageName.substringAfterLast('.').lowercase(Locale.ROOT)
        if (pkgTail.isNotBlank() && pkgTail.length >= 3) {
            return AppPlaybook.detectAppFromCommand(pkgTail)
        }
        return null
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
            if (guide.workflows.containsKey(candidateKey) && words.any { lower.contains(it) }) {
                return candidateKey
            }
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