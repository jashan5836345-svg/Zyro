package com.zyro.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import java.util.Locale

/**
 * Instagram automation skills & workflows for Zyro.
 * Uses private val for multi-line/interpolated strings so Kotlin never throws
 * "Const 'val' initializer should be a constant value".
 */
object InstagramSkills {

    private val RULES: String = """
        - Always verify the user is inside Instagram before tapping feed/reels/profile controls.
        - When scrolling Reels, swipe vertically on the main feed area rather than horizontal tab strips.
        - Never auto-post comments, DMs, follows/unfollows, or purchases without explicit confirmation.
        - If a screen shows a login wall, OTP, or security challenge, pause and ask the user.
    """.trimIndent()

    private val LINKS: Map<String, String> = mapOf(
        "reels" to "https://www.instagram.com/reels/",
        "explore" to "https://www.instagram.com/explore/",
        "direct" to "https://www.instagram.com/direct/inbox/"
    )

    private val PRO_MAP: Map<String, String> = mapOf(
        "reel" to "Next reel / scroll feed",
        "reels" to "Next reel / scroll feed",
        "like" to "Like current reel or post",
        "save" to "Save current reel or post",
        "search" to "Open search and look up query",
        "profile" to "Open user profile tab",
        "messages" to "Open Instagram direct messages"
    )

    fun rulesSummary(): String = RULES

    fun describeIntent(rawQuery: String): String {
        val cleaned = rawQuery.lowercase(Locale.ROOT).trim()
        val matched = PRO_MAP.entries.firstOrNull { (key, _) -> cleaned.contains(key) }?.value
        return matched ?: "General Instagram navigation"
    }

    fun openSection(ctx: Context, hands: Hands, section: String): String {
        val key = section.lowercase(Locale.ROOT).trim()
        val url = LINKS[key]
        if (url != null) {
            return try {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    setPackage("com.instagram.android")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                ctx.startActivity(intent)
                "Opened Instagram $key."
            } catch (_: Exception) {
                hands.openApp("Instagram")
            }
        }
        return hands.openApp("Instagram")
    }

    fun nextReel(ctx: Context, hands: Hands): String {
        val dm = ctx.resources.displayMetrics
        val x = dm.widthPixels / 2
        val yStart = (dm.heightPixels * 0.78f).toInt()
        val yEnd = (dm.heightPixels * 0.24f).toInt()
        val res = hands.swipe(x, yStart, x, yEnd, 330)
        return if (res == "Done." || res == "Scrolled.") "Moved to next reel." else res
    }
}