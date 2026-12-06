package com.zyro.app

import android.content.Context
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

/**
 * Layer 5: Goal, User Preference & Safety Guard Memory for Zyro / Jarvis.
 * - Tracks active multi-step goals and their status across turns.
 * - Stores user preferences/constraints (diet, budget caps, preferred defaults).
 * - Logs user approvals and rejections on risky actions (payments, orders, sends, deletes)
 *   so Agent and PlaybookRunner enforce user boundaries consistently.
 */
object GoalAndSafetyMemory {

    private const val PREFS_NAME = "zyro_layer5_goal_safety_mem"
    private const val KEY_PREFS = "user_preferences_json"
    private const val KEY_SAFETY_LOGS = "safety_decisions_json"
    private const val KEY_ACTIVE_GOAL = "active_goal_json"
    private const val MAX_PREFS = 30
    private const val MAX_SAFETY_LOGS = 40

    data class UserConstraint(
        val key: String,
        val value: String,
        val category: String,
        val updatedEpochMs: Long
    )

    data class SafetyDecision(
        val id: String,
        val packageName: String,
        val actionLabel: String,
        val approved: Boolean,
        val count: Int,
        val lastEpochMs: Long
    )

    data class ActiveGoal(
        val goalText: String,
        val targetPackage: String,
        val status: String,
        val updatedEpochMs: Long
    )

    @Volatile
    private var appCtx: Context? = null

    fun init(ctx: Context) {
        appCtx = ctx.applicationContext
    }

    fun warmUp(ctx: Context? = null) {
        if (ctx != null) appCtx = ctx.applicationContext
        val c = appCtx ?: return
        readConstraints(c)
        readSafetyDecisions(c)
        getActiveGoal(c)
    }

    private fun ctxOrNull(ctx: Context?): Context? {
        if (ctx != null) {
            appCtx = ctx.applicationContext
            return ctx.applicationContext
        }
        return appCtx
    }

    fun setActiveGoal(
        goalText: String,
        targetPackage: String = "",
        status: String = "in_progress",
        ctx: Context? = null
    ) {
        val c = ctxOrNull(ctx) ?: return
        val cleanGoal = goalText.trim()
        if (cleanGoal.isEmpty()) return
        val obj = JSONObject()
            .put("goalText", cleanGoal)
            .put("targetPackage", targetPackage.trim())
            .put("status", status.trim().ifBlank { "in_progress" })
            .put("updatedEpochMs", System.currentTimeMillis())

        c.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ACTIVE_GOAL, obj.toString())
            .apply()
    }

    fun completeActiveGoal(success: Boolean, ctx: Context? = null) {
        val c = ctxOrNull(ctx) ?: return
        val current = getActiveGoal(c) ?: return
        setActiveGoal(
            goalText = current.goalText,
            targetPackage = current.targetPackage,
            status = if (success) "completed" else "aborted",
            ctx = c
        )
    }

    fun getActiveGoal(ctx: Context? = null): ActiveGoal? {
        val c = ctxOrNull(ctx) ?: return null
        val raw = c.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_ACTIVE_GOAL, null) ?: return null
        return try {
            val obj = JSONObject(raw)
            val text = obj.optString("goalText", "").trim()
            if (text.isEmpty()) null
            else ActiveGoal(
                goalText = text,
                targetPackage = obj.optString("targetPackage", ""),
                status = obj.optString("status", "in_progress"),
                updatedEpochMs = obj.optLong("updatedEpochMs", 0L)
            )
        } catch (_: Exception) {
            null
        }
    }

    fun saveConstraint(
        key: String,
        value: String,
        category: String = "general",
        ctx: Context? = null
    ) {
        val c = ctxOrNull(ctx) ?: return
        val normKey = key.trim().lowercase(Locale.ROOT)
        val cleanVal = value.trim()
        if (normKey.isEmpty() || cleanVal.isEmpty()) return

        synchronized(this) {
            val map = readConstraints(c)
            map[normKey] = UserConstraint(
                key = normKey,
                value = cleanVal,
                category = category.trim().ifBlank { "general" },
                updatedEpochMs = System.currentTimeMillis()
            )
            val trimmed = map.values
                .sortedByDescending { it.updatedEpochMs }
                .take(MAX_PREFS)
                .associateBy { it.key }
            writeConstraints(c, LinkedHashMap(trimmed))
        }
    }

    fun learnFromHabitText(habitText: String, ctx: Context? = null) {
        val clean = habitText.trim()
        if (clean.isEmpty()) return
        val parts = clean.split(":", "=", limit = 2)
        if (parts.size == 2 && parts[0].trim().isNotEmpty() && parts[1].trim().isNotEmpty()) {
            saveConstraint(parts[0].trim(), parts[1].trim(), "learned_habit", ctx)
        } else {
            val key = "pref_${clean.lowercase(Locale.ROOT).take(28).replace(Regex("[^a-z0-9]+"), "_")}"
            saveConstraint(key, clean, "learned_habit", ctx)
        }
    }

    fun recordSafetyDecision(
        packageName: String,
        actionLabel: String,
        approved: Boolean,
        ctx: Context? = null
    ) {
        val c = ctxOrNull(ctx) ?: return
        val pkg = packageName.trim().ifBlank { "general" }
        val cleanLabel = actionLabel.trim().lowercase(Locale.ROOT).take(48)
        if (cleanLabel.isEmpty()) return
        val id = "$pkg|$cleanLabel|$approved"

        synchronized(this) {
            val map = readSafetyDecisions(c)
            val prev = map[id]
            map[id] = SafetyDecision(
                id = id,
                packageName = pkg,
                actionLabel = cleanLabel,
                approved = approved,
                count = (prev?.count ?: 0) + 1,
                lastEpochMs = System.currentTimeMillis()
            )
            val trimmed = map.values
                .sortedWith(
                    compareByDescending<SafetyDecision> { it.count }
                        .thenByDescending { it.lastEpochMs }
                )
                .take(MAX_SAFETY_LOGS)
                .associateBy { it.id }
            writeSafetyDecisions(c, LinkedHashMap(trimmed))
        }
    }

    fun isFrequentlyRejected(
        packageName: String,
        actionLabel: String,
        ctx: Context? = null
    ): Boolean {
        val c = ctxOrNull(ctx) ?: return false
        val pkg = packageName.trim().ifBlank { "general" }
        val target = actionLabel.trim().lowercase(Locale.ROOT)
        if (target.isEmpty()) return false

        return readSafetyDecisions(c).values.any {
            !it.approved &&
                it.count >= 2 &&
                (it.packageName == pkg || it.packageName == "general") &&
                (target.contains(it.actionLabel) || it.actionLabel.contains(target))
        }
    }

    fun buildGoalAndSafetyContext(
        command: String,
        currentPkg: String,
        ctx: Context? = null
    ): String {
        val c = ctxOrNull(ctx) ?: return ""
        val lines = ArrayList<String>()

        val goal = getActiveGoal(c)
        if (goal != null && goal.status == "in_progress") {
            lines.add("Active Goal: \"${goal.goalText}\" (pkg=${goal.targetPackage.ifBlank { "any" }})")
        }

        val prefs = readConstraints(c).values.take(6)
        if (prefs.isNotEmpty()) {
            val prefSummary = prefs.joinToString("; ") { "${it.key}=${it.value}" }
            lines.add("User Constraints/Preferences: $prefSummary")
        }

        val guide = AppPlaybook.detectAppFromCommand(command)
        val pkg = currentPkg.ifBlank { guide?.packageName ?: "" }
        val rejections = readSafetyDecisions(c).values
            .filter { !it.approved && (pkg.isEmpty() || it.packageName == pkg || it.packageName == "general") }
            .take(4)
        if (rejections.isNotEmpty()) {
            val rejSummary = rejections.joinToString(", ") { "\"${it.actionLabel}\" (${it.count}x)" }
            lines.add("Previously Rejected Risky Actions: $rejSummary -> do NOT auto-trigger without explicit user confirmation.")
        }

        if (lines.isEmpty()) return ""
        return "Layer 5 Goal & Safety Guard:\n" + lines.joinToString("\n")
    }

    fun clearAll(ctx: Context? = null) {
        val c = ctxOrNull(ctx) ?: return
        c.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().apply()
    }

    private fun readConstraints(ctx: Context): LinkedHashMap<String, UserConstraint> {
        val out = LinkedHashMap<String, UserConstraint>()
        val raw = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_PREFS, null) ?: return out
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val key = obj.optString("key", "").trim()
                if (key.isEmpty()) continue
                out[key] = UserConstraint(
                    key = key,
                    value = obj.optString("value", ""),
                    category = obj.optString("category", "general"),
                    updatedEpochMs = obj.optLong("updatedEpochMs", 0L)
                )
            }
        } catch (_: Exception) {
        }
        return out
    }

    private fun writeConstraints(ctx: Context, map: Map<String, UserConstraint>) {
        val arr = JSONArray()
        for (item in map.values) {
            arr.put(
                JSONObject()
                    .put("key", item.key)
                    .put("value", item.value)
                    .put("category", item.category)
                    .put("updatedEpochMs", item.updatedEpochMs)
            )
        }
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PREFS, arr.toString())
            .apply()
    }

    private fun readSafetyDecisions(ctx: Context): LinkedHashMap<String, SafetyDecision> {
        val out = LinkedHashMap<String, SafetyDecision>()
        val raw = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SAFETY_LOGS, null) ?: return out
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id", "").trim()
                if (id.isEmpty()) continue
                out[id] = SafetyDecision(
                    id = id,
                    packageName = obj.optString("packageName", ""),
                    actionLabel = obj.optString("actionLabel", ""),
                    approved = obj.optBoolean("approved", false),
                    count = obj.optInt("count", 0),
                    lastEpochMs = obj.optLong("lastEpochMs", 0L)
                )
            }
        } catch (_: Exception) {
        }
        return out
    }

    private fun writeSafetyDecisions(ctx: Context, map: Map<String, SafetyDecision>) {
        val arr = JSONArray()
        for (item in map.values) {
            arr.put(
                JSONObject()
                    .put("id", item.id)
                    .put("packageName", item.packageName)
                    .put("actionLabel", item.actionLabel)
                    .put("approved", item.approved)
                    .put("count", item.count)
                    .put("lastEpochMs", item.lastEpochMs)
            )
        }
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SAFETY_LOGS, arr.toString())
            .apply()
    }
}