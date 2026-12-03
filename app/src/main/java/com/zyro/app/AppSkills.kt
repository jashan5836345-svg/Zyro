package com.zyro.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log

/**
 * Central skill definition for Zyro's device and app automation capabilities.
 */
data class AppSkill(
    val id: String,
    val name: String,
    val targetApp: String,
    val description: String,
    val aliases: List<String>,
    val action: suspend (Context, Map<String, String>) -> SkillResult
)

data class SkillResult(
    val success: Boolean,
    val message: String,
    val data: Map<String, Any> = emptyMap()
)

/**
 * Registry of available app skills that Zyro can match from voice/text intents
 * and execute cleanly.
 */
object AppSkills {

    private const val TAG = "AppSkills"

    private val registry = mutableMapOf<String, AppSkill>()

    init {
        registerDefaultSkills()
    }

    fun register(skill: AppSkill) {
        registry[skill.id.lowercase()] = skill
        Log.d(TAG, "Registered skill: ${skill.id} (${skill.name})")
    }

    fun getAll(): List<AppSkill> = registry.values.toList()

    fun findById(id: String): AppSkill? = registry[id.lowercase()]

    fun matchQuery(query: String): AppSkill? {
        val normalized = query.trim().lowercase()
        if (normalized.isEmpty()) return null

        return registry.values.firstOrNull { skill ->
            normalized == skill.id.lowercase() ||
                normalized == skill.name.lowercase() ||
                skill.aliases.any { alias -> normalized.contains(alias.lowercase()) }
        }
    }

    suspend fun execute(
        context: Context,
        skillId: String,
        params: Map<String, String> = emptyMap()
    ): SkillResult {
        val skill = findById(skillId)
            ?: return SkillResult(false, "Skill '$skillId' not found.")

        return try {
            Log.d(TAG, "Executing skill: ${skill.id} with params: $params")
            skill.action(context, params)
        } catch (e: Exception) {
            Log.e(TAG, "Failed executing skill: ${skill.id}", e)
            SkillResult(false, "Error running ${skill.name}: ${e.localizedMessage ?: "Unknown error"}")
        }
    }

    private fun registerDefaultSkills() {
        register(
            AppSkill(
                id = "open_app",
                name = "Open App",
                targetApp = "system",
                description = "Launches an installed Android application by package name.",
                aliases = listOf("open app", "launch app", "app kholo", "start app")
            ) { context, params ->
                val packageName = params["packageName"]?.trim().orEmpty()
                if (packageName.isEmpty()) {
                    return@AppSkill SkillResult(false, "Missing 'packageName' parameter.")
                }
                val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
                    ?: return@AppSkill SkillResult(false, "App not installed: $packageName")

                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launchIntent)
                SkillResult(true, "Opened $packageName")
            }
        )

        register(
            AppSkill(
                id = "open_instagram",
                name = "Open Instagram",
                targetApp = "com.instagram.android",
                description = "Opens Instagram directly or navigates to a specific screen/URI.",
                aliases = listOf("open instagram", "insta kholo", "instagram open karo")
            ) { context, params ->
                val uriString = params["uri"] ?: "https://www.instagram.com/"
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uriString)).apply {
                    setPackage("com.instagram.android")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }

                if (intent.resolveActivity(context.packageManager) != null) {
                    context.startActivity(intent)
                    SkillResult(true, "Opened Instagram.")
                } else {
                    val fallback = Intent(Intent.ACTION_VIEW, Uri.parse(uriString)).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(fallback)
                    SkillResult(true, "Opened Instagram in browser fallback.")
                }
            }
        )

        register(
            AppSkill(
                id = "open_reels",
                name = "Open Instagram Reels",
                targetApp = "com.instagram.android",
                description = "Opens Instagram Reels feed.",
                aliases = listOf("reels chalao", "open reels", "reels dikhao", "scroll reels")
            ) { context, _ ->
                val reelsIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.instagram.com/reels/")).apply {
                    setPackage("com.instagram.android")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val targetIntent = if (reelsIntent.resolveActivity(context.packageManager) != null) {
                    reelsIntent
                } else {
                    Intent(Intent.ACTION_VIEW, Uri.parse("https://www.instagram.com/reels/")).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                }
                context.startActivity(targetIntent)
                SkillResult(true, "Launched Instagram Reels.")
            }
        )

        register(
            AppSkill(
                id = "search_instagram",
                name = "Search Instagram",
                targetApp = "com.instagram.android",
                description = "Opens Instagram explore/search view for a query.",
                aliases = listOf("insta search", "search instagram", "instagram par search karo")
            ) { context, params ->
                val query = params["query"]?.trim().orEmpty()
                val uri = if (query.isNotEmpty()) {
                    Uri.parse("https://www.instagram.com/explore/search/keyword/?q=${Uri.encode(query)}")
                } else {
                    Uri.parse("https://www.instagram.com/explore/")
                }
                val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                SkillResult(true, "Opened Instagram search${if (query.isNotEmpty()) " for '$query'" else ""}.")
            }
        )
    }
}