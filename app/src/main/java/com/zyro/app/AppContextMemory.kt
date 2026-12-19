package com.zyro.app

import android.content.Context
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

/**
 * Layer 2: Contextual & Habit Memory for Zyro / Jarvis.
 * Tracks per-app usage counts, last successful/failed tasks, preferred apps per category,
 * and concise prompt context so Agent & PlaybookRunner adapt across sessions.
 */
object AppContextMemory {

    private const val PREFS_NAME = "zyro_layer2_context_mem"
    private const val KEY_APP_STATS = "app_stats_json"
    private const val KEY_RECENT_OUTCOMES = "recent_outcomes_json"
    private const val MAX_OUTCOMES = 20

    data class AppUsageStat(
        val packageName: String,
        val appName: String,
        val category: String,
        val successCount: Int,
        val failureCount: Int,
        val lastUsedEpochMs: Long,
        val lastTask: String
    )

    data class TaskOutcome(
        val timestampEpochMs: Long,
        val command: String,
        val packageName: String,
        val appName: String,
        val success: Boolean,
        val note: String
    )

    @Volatile
    private var appCtx: Context? = null

    @Volatile
    private var loaded = false

    private val lock = Any()
    private val statsCache = LinkedHashMap<String, AppUsageStat>()
    private val outcomesCache = ArrayList<TaskOutcome>(MAX_OUTCOMES)

    fun init(ctx: Context) {
        appCtx = ctx.applicationContext
    }

    fun warmUp(ctx: Context? = null) {
        val c = ctxOrNull(ctx) ?: return
        ensureLoaded(c)
    }

    private fun ctxOrNull(ctx: Context?): Context? {
        if (ctx != null) {
            appCtx = ctx.applicationContext
            return ctx.applicationContext
        }
        return appCtx
    }

    private fun ensureLoaded(ctx: Context) {
        if (loaded) return
        synchronized(lock) {
            if (loaded) return
            val sp = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            statsCache.clear()
            outcomesCache.clear()
            parseStats(sp.getString(KEY_APP_STATS, null), statsCache)
            parseOutcomes(sp.getString(KEY_RECENT_OUTCOMES, null), outcomesCache)
            loaded = true
        }
    }

    fun recordTaskOutcome(
        command: String,
        packageName: String = "",
        appName: String = "",
        success: Boolean,
        note: String = "",
        ctx: Context? = null
    ) {
        val c = ctxOrNull(ctx) ?: return
        val now = System.currentTimeMillis()
        val guide = AppPlaybook.detectAppFromCommand(command)
        val resolvedPkg = packageName.ifBlank { guide?.packageName ?: "unknown" }
        val resolvedName = appName.ifBlank { guide?.name ?: resolvedPkg }
        val resolvedCat = guide?.category ?: "General"

        synchronized(lock) {
            ensureLoaded(c)
            val prev = statsCache[resolvedPkg]
            statsCache[resolvedPkg] = AppUsageStat(
                packageName = resolvedPkg,
                appName = resolvedName,
                category = resolvedCat,
                successCount = (prev?.successCount ?: 0) + if (success) 1 else 0,
                failureCount = (prev?.failureCount ?: 0) + if (!success) 1 else 0,
                lastUsedEpochMs = now,
                lastTask = command.trim().take(120)
            )

            outcomesCache.add(
                TaskOutcome(
                    timestampEpochMs = now,
                    command = command.trim().take(160),
                    packageName = resolvedPkg,
                    appName = resolvedName,
                    success = success,
                    note = note.trim().take(140)
                )
            )
            while (outcomesCache.size > MAX_OUTCOMES) {
                outcomesCache.removeAt(0)
            }

            persistLocked(c)
        }
    }

    fun getPreferredAppForCategory(category: String, ctx: Context? = null): AppUsageStat? {
        val c = ctxOrNull(ctx) ?: return null
        val target = category.trim().lowercase(Locale.ROOT)
        if (target.isEmpty()) return null
        synchronized(lock) {
            ensureLoaded(c)
            return statsCache.values
                .filter { it.category.lowercase(Locale.ROOT).contains(target) && it.packageName != "unknown" }
                .maxWithOrNull(compareBy<AppUsageStat> { it.successCount - it.failureCount }.thenBy { it.lastUsedEpochMs })
        }
    }

    fun getTopUsedApps(limit: Int = 5, ctx: Context? = null): List<AppUsageStat> {
        val c = ctxOrNull(ctx) ?: return emptyList()
        synchronized(lock) {
            ensureLoaded(c)
            return statsCache.values
                .filter { it.packageName != "unknown" }
                .sortedWith(compareByDescending<AppUsageStat> { it.successCount }.thenByDescending { it.lastUsedEpochMs })
                .take(limit.coerceAtLeast(1))
        }
    }

    fun buildMemoryContext(command: String, currentPkg: String = "", ctx: Context? = null): String {
        val c = ctxOrNull(ctx) ?: return ""
        val statsSnapshot: List<AppUsageStat>
        val outcomesSnapshot: List<TaskOutcome>
        synchronized(lock) {
            ensureLoaded(c)
            if (statsCache.isEmpty() && outcomesCache.isEmpty()) return ""
            statsSnapshot = statsCache.values.toList()
            outcomesSnapshot = outcomesCache.toList()
        }

        val q = command.lowercase(Locale.ROOT)
        val sb = StringBuilder()

        val topApps = statsSnapshot
            .filter { it.packageName != "unknown" }
            .sortedWith(compareByDescending<AppUsageStat> { it.successCount }.thenByDescending { it.lastUsedEpochMs })
            .take(4)
        if (topApps.isNotEmpty()) {
            val summary = topApps.joinToString(", ") { "${it.appName} (ok=${it.successCount}, fail=${it.failureCount})" }
            sb.append("Layer 2 Frequent Apps: ").append(summary).append('\n')
        }

        val matchingStat = statsSnapshot.firstOrNull { st ->
            st.packageName == currentPkg ||
                (st.appName.isNotBlank() && q.contains(st.appName.lowercase(Locale.ROOT)))
        }
        if (matchingStat != null) {
            sb.append("Layer 2 App History (").append(matchingStat.appName).append("): last task=\"")
                .append(matchingStat.lastTask).append("\", ok=").append(matchingStat.successCount)
                .append(", fail=").append(matchingStat.failureCount).append('\n')
        }

        val recentFail = outcomesSnapshot.lastOrNull {
            !it.success && (it.packageName == currentPkg || q.contains(it.appName.lowercase(Locale.ROOT)))
        }
        if (recentFail != null) {
            sb.append("Layer 2 Recent Friction: on ").append(recentFail.appName).append(" task \"")
                .append(recentFail.command).append("\" had issue")
            if (recentFail.note.isNotBlank()) sb.append(" (").append(recentFail.note).append(")")
            sb.append(". Prefer clean selectors or fallback search.\n")
        }

        return sb.toString().trim()
    }

    fun clearMemory(ctx: Context? = null) {
        val c = ctxOrNull(ctx) ?: return
        synchronized(lock) {
            statsCache.clear()
            outcomesCache.clear()
            loaded = true
            c.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().apply()
        }
    }

    private fun persistLocked(ctx: Context) {
        val statsArr = JSONArray()
        for (st in statsCache.values) {
            statsArr.put(
                JSONObject()
                    .put("packageName", st.packageName)
                    .put("appName", st.appName)
                    .put("category", st.category)
                    .put("successCount", st.successCount)
                    .put("failureCount", st.failureCount)
                    .put("lastUsedEpochMs", st.lastUsedEpochMs)
                    .put("lastTask", st.lastTask)
            )
        }
        val outcomesArr = JSONArray()
        for (it in outcomesCache) {
            outcomesArr.put(
                JSONObject()
                    .put("timestampEpochMs", it.timestampEpochMs)
                    .put("command", it.command)
                    .put("packageName", it.packageName)
                    .put("appName", it.appName)
                    .put("success", it.success)
                    .put("note", it.note)
            )
        }
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_APP_STATS, statsArr.toString())
            .putString(KEY_RECENT_OUTCOMES, outcomesArr.toString())
            .apply()
    }

    private fun parseStats(raw: String?, out: LinkedHashMap<String, AppUsageStat>) {
        if (raw.isNullOrBlank()) return
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val pkg = obj.optString("packageName", "").trim()
                if (pkg.isEmpty()) continue
                out[pkg] = AppUsageStat(
                    packageName = pkg,
                    appName = obj.optString("appName", pkg),
                    category = obj.optString("category", "General"),
                    successCount = obj.optInt("successCount", 0),
                    failureCount = obj.optInt("failureCount", 0),
                    lastUsedEpochMs = obj.optLong("lastUsedEpochMs", 0L),
                    lastTask = obj.optString("lastTask", "")
                )
            }
        } catch (_: Exception) {
        }
    }

    private fun parseOutcomes(raw: String?, out: ArrayList<TaskOutcome>) {
        if (raw.isNullOrBlank()) return
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                out.add(
                    TaskOutcome(
                        timestampEpochMs = obj.optLong("timestampEpochMs", 0L),
                        command = obj.optString("command", ""),
                        packageName = obj.optString("packageName", ""),
                        appName = obj.optString("appName", ""),
                        success = obj.optBoolean("success", false),
                        note = obj.optString("note", "")
                    )
                )
            }
            while (out.size > MAX_OUTCOMES) {
                out.removeAt(0)
            }
        } catch (_: Exception) {
        }
    }
}