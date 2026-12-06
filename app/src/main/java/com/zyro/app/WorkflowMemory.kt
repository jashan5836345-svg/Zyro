package com.zyro.app

import android.content.Context
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

/**
 * Layer 3: Multi-Step Workflow & Sequence Memory for Zyro / Jarvis.
 * Stores proven action sequences/plans for completed commands so repeated or similar
 * workflows can reuse learned step hints and avoid repeating failed paths.
 */
object WorkflowMemory {

    private const val PREFS_NAME = "zyro_layer3_workflow_mem"
    private const val KEY_WORKFLOWS = "learned_workflows_json"
    private const val MAX_WORKFLOWS = 35
    private const val MAX_STEPS = 8

    data class LearnedWorkflow(
        val id: String,
        val packageName: String,
        val intentKey: String,
        val sampleCommand: String,
        val steps: List<String>,
        val successCount: Int,
        val failureCount: Int,
        val lastUsedEpochMs: Long
    )

    @Volatile
    private var appCtx: Context? = null

    fun init(ctx: Context) {
        appCtx = ctx.applicationContext
    }

    fun warmUp(ctx: Context? = null) {
        if (ctx != null) appCtx = ctx.applicationContext
        val c = appCtx ?: return
        readWorkflows(c)
    }

    private fun ctxOrNull(ctx: Context?): Context? {
        if (ctx != null) {
            appCtx = ctx.applicationContext
            return ctx.applicationContext
        }
        return appCtx
    }

    fun recordWorkflow(
        command: String,
        packageName: String,
        steps: List<String>,
        success: Boolean,
        ctx: Context? = null
    ) {
        val c = ctxOrNull(ctx) ?: return
        val cleanCmd = command.trim()
        if (cleanCmd.isEmpty()) return

        val now = System.currentTimeMillis()
        val guide = AppPlaybook.detectAppFromCommand(cleanCmd)
        val pkg = packageName.ifBlank { guide?.packageName ?: "general" }
        val intentKey = inferIntentKey(cleanCmd, pkg)
        val workflowId = "$pkg|$intentKey"
        val cleanSteps = steps.map { it.trim() }.filter { it.isNotEmpty() }.take(MAX_STEPS)

        synchronized(this) {
            val map = readWorkflows(c)
            val prev = map[workflowId]
            val mergedSteps = if (success && cleanSteps.isNotEmpty()) {
                cleanSteps
            } else {
                prev?.steps ?: cleanSteps
            }

            map[workflowId] = LearnedWorkflow(
                id = workflowId,
                packageName = pkg,
                intentKey = intentKey,
                sampleCommand = if (success || prev == null) cleanCmd.take(140) else prev.sampleCommand,
                steps = mergedSteps,
                successCount = (prev?.successCount ?: 0) + if (success) 1 else 0,
                failureCount = (prev?.failureCount ?: 0) + if (!success) 1 else 0,
                lastUsedEpochMs = now
            )

            val trimmed = map.values
                .sortedWith(
                    compareByDescending<LearnedWorkflow> { it.successCount - it.failureCount }
                        .thenByDescending { it.lastUsedEpochMs }
                )
                .take(MAX_WORKFLOWS)
                .associateBy { it.id }

            writeWorkflows(c, LinkedHashMap(trimmed))
        }
    }

    fun findMatchingWorkflow(
        command: String,
        currentPkg: String = "",
        ctx: Context? = null
    ): LearnedWorkflow? {
        val c = ctxOrNull(ctx) ?: return null
        val cleanCmd = command.trim()
        if (cleanCmd.isEmpty()) return null

        val guide = AppPlaybook.detectAppFromCommand(cleanCmd)
        val pkg = currentPkg.ifBlank { guide?.packageName ?: "general" }
        val intentKey = inferIntentKey(cleanCmd, pkg)
        val exactId = "$pkg|$intentKey"

        val workflows = readWorkflows(c)
        workflows[exactId]?.let { if (it.successCount > 0 && it.steps.isNotEmpty()) return it }

        return workflows.values
            .filter { it.packageName == pkg && it.successCount > 0 && it.steps.isNotEmpty() }
            .maxByOrNull { it.successCount - it.failureCount }
    }

    fun buildWorkflowContext(
        command: String,
        currentPkg: String = "",
        ctx: Context? = null
    ): String {
        val wf = findMatchingWorkflow(command, currentPkg, ctx) ?: return ""
        val joinedSteps = wf.steps.mapIndexed { idx, s -> "${idx + 1}. $s" }.joinToString(" -> ")
        return "Layer 3 Learned Workflow (${wf.intentKey}, ok=${wf.successCount}, fail=${wf.failureCount}): $joinedSteps"
    }

    fun clearWorkflows(ctx: Context? = null) {
        val c = ctxOrNull(ctx) ?: return
        c.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().apply()
    }

    private fun inferIntentKey(command: String, pkg: String): String {
        val q = command.lowercase(Locale.ROOT)
        return when {
            listOf("download", "डाउनलोड").any { q.contains(it) } -> "download"
            listOf("order", "mangwa", "manga", "ऑर्डर", "मंगा", "मंगवा").any { q.contains(it) } -> "order"
            listOf("search", "dhundh", "khoj", "ढूंढ", "खोज", "play", "laga", "लगा").any { q.contains(it) } -> "search_play"
            listOf("message", "msg", "dm", "chat", "bhej", "मैसेज", "भेज").any { q.contains(it) } -> "message"
            listOf("call", "dial", "कॉल").any { q.contains(it) } -> "call"
            listOf("navigate", "map", "directions", "मैप", "रस्ता").any { q.contains(it) } -> "navigate"
            else -> "task_${pkg.substringAfterLast('.')}"
        }
    }

    private fun readWorkflows(ctx: Context): LinkedHashMap<String, LearnedWorkflow> {
        val out = LinkedHashMap<String, LearnedWorkflow>()
        val raw = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_WORKFLOWS, null) ?: return out
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id", "").trim()
                if (id.isEmpty()) continue
                val stepsArr = obj.optJSONArray("steps") ?: JSONArray()
                val stepsList = ArrayList<String>(stepsArr.length())
                for (j in 0 until stepsArr.length()) {
                    val st = stepsArr.optString(j, "").trim()
                    if (st.isNotEmpty()) stepsList.add(st)
                }
                out[id] = LearnedWorkflow(
                    id = id,
                    packageName = obj.optString("packageName", ""),
                    intentKey = obj.optString("intentKey", ""),
                    sampleCommand = obj.optString("sampleCommand", ""),
                    steps = stepsList,
                    successCount = obj.optInt("successCount", 0),
                    failureCount = obj.optInt("failureCount", 0),
                    lastUsedEpochMs = obj.optLong("lastUsedEpochMs", 0L)
                )
            }
        } catch (_: Exception) {
        }
        return out
    }

    private fun writeWorkflows(ctx: Context, map: Map<String, LearnedWorkflow>) {
        val arr = JSONArray()
        for (wf in map.values) {
            val stepsArr = JSONArray()
            for (s in wf.steps) stepsArr.put(s)
            arr.put(
                JSONObject()
                    .put("id", wf.id)
                    .put("packageName", wf.packageName)
                    .put("intentKey", wf.intentKey)
                    .put("sampleCommand", wf.sampleCommand)
                    .put("steps", stepsArr)
                    .put("successCount", wf.successCount)
                    .put("failureCount", wf.failureCount)
                    .put("lastUsedEpochMs", wf.lastUsedEpochMs)
            )
        }
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_WORKFLOWS, arr.toString())
            .apply()
    }
}