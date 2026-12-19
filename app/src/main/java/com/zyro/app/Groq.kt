package com.zyro.app

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

/**
 * Very fast free AI services with an OpenAI-style API (Groq first, Cerebras second). Text-only calls try them first
 * and anything that fails (limit, network, bad answer) falls through to the next one and finally to Gemini.
 */
object Groq {
    private class Prov(
        val name: String,
        val url: String,
        val key: () -> String,
        val models: List<String>,
        val tokenField: String
    )

    private val PROVS = listOf(
        Prov(
            "groq",
            "https://api.groq.com/openai/v1/chat/completions",
            { Prefs.groqKey },
            listOf("llama-3.3-70b-versatile", "openai/gpt-oss-120b", "llama-3.1-8b-instant"),
            "max_tokens"
        ),
        Prov(
            "cerebras",
            "https://api.cerebras.ai/v1/chat/completions",
            { Prefs.cerebrasKey },
            listOf("gpt-oss-120b", "llama3.1-8b", "qwen-3-32b"),
            "max_completion_tokens"
        )
    )

    private val restUntil = ConcurrentHashMap<String, Long>()
    private val offUntil = ConcurrentHashMap<String, Long>()

    /** HTTP code of the last failed call (0 = network, 401/403 = bad key, 429 = limit). */
    @Volatile var lastFail = 0
    /** Which service answered last, for the log. */
    @Volatile var lastProvider = ""

    private fun usable(p: Prov): Boolean =
        p.key().isNotBlank() && System.currentTimeMillis() >= (offUntil[p.name] ?: 0L)

    val ready: Boolean get() = PROVS.any { usable(it) }

    fun chat(prompt: String, maxTokens: Int, timeoutMs: Int, json: Boolean): String? {
        val clampedTimeout = timeoutMs.coerceIn(1500, 12000)
        for (prov in PROVS) {
            if (!usable(prov)) continue
            val out = ask(prov, prompt, maxTokens, clampedTimeout, json)
            if (out != null) {
                lastProvider = prov.name
                return out
            }
        }
        return null
    }

    /** Used by "Zyro check": asks one service directly and returns the time in ms, or null. */
    fun ping(which: String): Long? {
        val prov = PROVS.firstOrNull { it.name == which } ?: return null
        if (prov.key().isBlank()) return null
        offUntil.remove(prov.name)
        val t0 = System.currentTimeMillis()
        return if (ask(prov, "Reply with exactly {\"a\":1}", 20, 7000, true) != null) {
            System.currentTimeMillis() - t0
        } else {
            null
        }
    }

    private fun ask(prov: Prov, prompt: String, maxTokens: Int, timeoutMs: Int, json: Boolean): String? {
        val now = System.currentTimeMillis()
        val key = prov.key().trim()
        if (key.isEmpty()) return null

        for (model in prov.models) {
            val rk = "${prov.name}/$model"
            if ((restUntil[rk] ?: 0L) > now) continue
            val reasoning = model.startsWith("openai/") || model.startsWith("gpt-oss")
            val formats = if (json) listOf(true, false) else listOf(false)
            for (withFormat in formats) {
                var c: HttpURLConnection? = null
                try {
                    val body = JSONObject()
                        .put("model", model)
                        .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", prompt)))
                        .put(prov.tokenField, if (reasoning) maxTokens + 200 else maxTokens)
                        .put("temperature", 0.2)
                    if (reasoning) body.put("reasoning_effort", "low")
                    if (withFormat) body.put("response_format", JSONObject().put("type", "json_object"))

                    c = (URL(prov.url).openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        connectTimeout = 3000
                        readTimeout = timeoutMs
                        doOutput = true
                        setRequestProperty("content-type", "application/json")
                        setRequestProperty("authorization", "Bearer $key")
                    }
                    c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                    val code = c.responseCode
                    val text = (if (code in 200..299) c.inputStream else c.errorStream)
                        ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
                    if (code in 200..299) {
                        val out = JSONObject(text)
                            .optJSONArray("choices")
                            ?.optJSONObject(0)
                            ?.optJSONObject("message")
                            ?.optString("content", "") ?: ""
                        if (out.isNotBlank()) {
                            lastFail = 0
                            return out
                        }
                        break
                    }
                    lastFail = code
                    when (code) {
                        401, 403 -> {
                            offUntil[prov.name] = System.currentTimeMillis() + 10 * 60_000L
                            return null
                        }
                        429 -> {
                            restUntil[rk] = System.currentTimeMillis() + 30_000L
                            break
                        }
                        400 -> {
                            if (withFormat) continue
                            restUntil[rk] = System.currentTimeMillis() + 10 * 60_000L
                            break
                        }
                        404 -> {
                            restUntil[rk] = System.currentTimeMillis() + 30_000L
                            break
                        }
                        else -> break
                    }
                } catch (_: Exception) {
                    lastFail = 0
                    break
                } finally {
                    c?.disconnect()
                }
            }
        }
        return null
    }
}