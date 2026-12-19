package com.zyro.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import java.net.URLEncoder
import java.util.Locale

/**
 * PlaybookRunner.kt
 * File 2 of 3: User ke command ko samajhkar sabse tez execution plan banata hai
 * (ya toh seedha Deep-Link Intent ya phir AppPlaybook ke UI steps).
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

    private val TASK_KEYWORD_MAP: List<Pair<String, List<String>>> = listOf(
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

    private val NAV_KEYWORDS = listOf("to ", "for ", "navigate ")
    private val SPOTIFY_KEYWORDS = listOf("play ", "song ", "search ")
    private val YT_KEYWORDS = listOf("play ", "watch ", "search ")

    fun planFromCommand(
        rawCommand: String,
        targetQuery: String? = null,
        phoneOrUser: String? = null,
        destination: String? = null
    ): ExecutionPlan {
        val guide = AppPlaybook.detectAppFromCommand(rawCommand)
            ?: return ExecutionPlan.FallbackLaunch(
                packageName = "",
                reason = "No matching app found in AppPlaybook for command: $rawCommand"
            )

        val lower = rawCommand.lowercase(Locale.ROOT)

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
                val dest = destination ?: targetQuery ?: extractAfterKeyword(lower, NAV_KEYWORDS)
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
                val q = targetQuery ?: extractAfterKeyword(lower, SPOTIFY_KEYWORDS)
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
                val q = targetQuery ?: extractAfterKeyword(lower, YT_KEYWORDS)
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
        val steps = guide.workflows[taskKey]
            ?: guide.workflows.values.firstOrNull()
            ?: listOf("Open ${guide.name} (${guide.packageName}) and perform requested action")

        return ExecutionPlan.UiSteps(
            appName = guide.name,
            packageName = guide.packageName,
            taskKey = taskKey,
            steps = steps,
            uiLandmarks = guide.uiLandmarks,
            safetyWarning = guide.warnings
        )
    }

    fun launchApp(context: Context, packageName: String): Boolean {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(launchIntent)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun inferTaskKey(lower: String, guide: AppPlaybook.AppGuide): String {
        for ((candidateKey, words) in TASK_KEYWORD_MAP) {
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