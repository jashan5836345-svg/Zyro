package com.zyro.app

import android.content.Context
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

/**
 * Layer 4: Self-Healing & Recovery Memory for Zyro / Jarvis.
 * Tracks UI friction, element misses, stuck screens, and successful recovery actions
 * so Agent and PlaybookRunner can preemptively recover faster in future runs.
 */
object SelfHealingMemory {

    private const val PREFS_NAME = "zyro_layer4_healing_mem"
    private const val KEY_FRICTIONS = "friction_rules_json"
    private const val MAX_RULES = 40

    data class FrictionRule(
        val id: String,
        val packageName: String,
        val screenHint: String,
        val issueType: String,
        val recoveryAction: String,
        val hitCount: Int,
        val healedCount: Int,
        val lastSeenEpochMs: Long
    )

    @Volatile
    private var appCtx: Context? = null

    fun init(ctx: Context) {
        appCtx = ctx.applicationContext
    }

    fun warmUp(ctx: Context? = null) {
        if (ctx != null) appCtx = ctx.applicationContext
        val c = appCtx ?: return
        readRules(c)
    }

    private fun ctxOrNull(ctx: Context?): Context? {
        if (ctx != null) {
            appCtx = ctx.applicationContext
            return ctx.applicationContext
        }
        return appCtx
    }

    fun recordFriction(
        packageName: String,
        screenText: String,
        issueType: String,
        recoveryAction: String,
        healed: Boolean = false,
        ctx: Context? = null
    ) {
        val c = ctxOrNull(ctx) ?: return
        val pkg = packageName.trim().lowercase(Locale.ROOT).ifBlank { "general" }
        val cleanIssue = issueType.trim().lowercase(Locale.ROOT).ifBlank { "stuck" }
        val cleanRecovery = recoveryAction.trim().ifBlank { "scroll_down" }
        val screenHint = extractScreenHint(screenText)
        val ruleId = "$pkg|$cleanIssue|${screenHint.take(36)}"
        val now = System.currentTimeMillis()

        synchronized(this) {
            val map = readRules(c)
            val prev = map[ruleId]
            map[ruleId] = FrictionRule(
                id = ruleId,
                packageName = pkg,
                screenHint = screenHint,
                issueType = cleanIssue,
                recoveryAction = cleanRecovery,
                hitCount = (prev?.hitCount ?: 0) + 1,
                healedCount = (prev?.healedCount ?: 0) + if (healed) 1 else 0,
                lastSeenEpochMs = now
            )

            val trimmed = map.values
                .sortedWith(
                    compareByDescending<FrictionRule> { it.hitCount }
                        .thenByDescending { it.lastSeenEpochMs }
                )
                .take(MAX_RULES)
                .associateBy { it.id }

            writeRules(c, LinkedHashMap(trimmed))
        }
    }

    fun markHealed(
        packageName: String,
        screenText: String,
        recoveryAction: String,
        ctx: Context? = null
    ) {
        val c = ctxOrNull(ctx) ?: return
        val pkg = packageName.trim().lowercase(Locale.ROOT).ifBlank { "general" }
        val screenHint = extractScreenHint(screenText)
        val targetAction = recoveryAction.trim().lowercase(Locale.ROOT)

        synchronized(this) {
            val map = readRules(c)
            var changed = false
            for ((k, rule) in map) {
                if (rule.packageName.equals(pkg, ignoreCase = true) &&
                    (targetAction.isEmpty() || rule.recoveryAction.lowercase(Locale.ROOT).contains(targetAction)) &&
                    (screenHint.isEmpty() || rule.screenHint.contains(screenHint.take(20), ignoreCase = true))
                ) {
                    map[k] = rule.copy(
                        healedCount = rule.healedCount + 1,
                        lastSeenEpochMs = System.currentTimeMillis()
                    )
                    changed = true
                }
            }
            if (changed) writeRules(c, map)
        }
    }

    fun suggestRecovery(
        packageName: String,
        screenText: String,
        ctx: Context? = null
    ): FrictionRule? {
        val c = ctxOrNull(ctx) ?: return null
        val pkg = packageName.trim().lowercase(Locale.ROOT)
        if (pkg.isEmpty()) return null
        val screenHint = extractScreenHint(screenText).lowercase(Locale.ROOT)
        val rules = readRules(c).values.filter { it.packageName.equals(pkg, ignoreCase = true) }
        if (rules.isEmpty()) return null

        return rules
            .sortedWith(
                compareByDescending<FrictionRule> {
                    val hintMatch = if (screenHint.isNotEmpty() && it.screenHint.lowercase(Locale.ROOT).take(24)
                            .let { h -> h.isNotEmpty() && screenHint.contains(h) }
                    ) 1 else 0
                    hintMatch * 10 + it.healedCount + it.hitCount
                }.thenByDescending { it.lastSeenEpochMs }
            )
            .firstOrNull()
    }

    fun buildHealingContext(
        command: String,
        currentPkg: String,
        screenText: String,
        ctx: Context? = null
    ): String {
        val guide = AppPlaybook.detectAppFromCommand(command)
        val pkg = currentPkg.ifBlank { guide?.packageName ?: "" }
        val rule = suggestRecovery(pkg, screenText, ctx) ?: return ""
        return "Layer 4 Self-Healing Hint ($pkg): prior issue=\"${rule.issueType}\" on \"${rule.screenHint}\" (hits=${rule.hitCount}, healed=${rule.healedCount}) -> try \"${rule.recoveryAction}\" early if screen doesn't advance."
    }

    fun clearRules(ctx: Context? = null) {
        val c = ctxOrNull(ctx) ?: return
        c.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().apply()
    }

    private fun extractScreenHint(screenText: String): String {
        val clean = screenText
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("(scroll:") && !it.startsWith("(scrolling:") }
            .take(4)
            .joinToString(" | ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return clean.take(90)
    }

    private fun readRules(ctx: Context): LinkedHashMap<String, FrictionRule> {
        val out = LinkedHashMap<String, FrictionRule>()
        val raw = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_FRICTIONS, null) ?: return out
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id", "").trim()
                if (id.isEmpty()) continue
                out[id] = FrictionRule(
                    id = id,
                    packageName = obj.optString("packageName", ""),
                    screenHint = obj.optString("screenHint", ""),
                    issueType = obj.optString("issueType", ""),
                    recoveryAction = obj.optString("recoveryAction", ""),
                    hitCount = obj.optInt("hitCount", 0),
                    healedCount = obj.optInt("healedCount", 0),
                    lastSeenEpochMs = obj.optLong("lastSeenEpochMs", 0L)
                )
            }
        } catch (_: Exception) {
        }
        return out
    }

    private fun writeRules(ctx: Context, map: Map<String, FrictionRule>) {
        val arr = JSONArray()
        for (rule in map.values) {
            arr.put(
                JSONObject()
                    .put("id", rule.id)
                    .put("packageName", rule.packageName)
                    .put("screenHint", rule.screenHint)
                    .put("issueType", rule.issueType)
                    .put("recoveryAction", rule.recoveryAction)
                    .put("hitCount", rule.hitCount)
                    .put("healedCount", rule.healedCount)
                    .put("lastSeenEpochMs", rule.lastSeenEpochMs)
            )
        }
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_FRICTIONS, arr.toString())
            .apply()
    }
}
