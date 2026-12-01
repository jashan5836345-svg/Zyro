package com.zyro.app

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

object Brain {

    @Volatile
    var lastFail: Int = 0
        private set

    private val FAST_MODELS = listOf(
        "gemini-2.5-flash-lite",
        "gemini-2.0-flash-lite"
    )

    private val STANDARD_MODELS = listOf(
        "gemini-2.5-flash",
        "gemini-2.0-flash",
        "gemini-2.5-flash-lite"
    )

    fun quickText(
        prompt: String,
        maxTokens: Int = 256,
        timeoutMs: Long = 9000L,
        preferFast: Boolean = true
    ): String? {
        return callGemini(
            prompt = prompt,
            maxTokens = maxTokens,
            timeoutMs = timeoutMs,
            preferFast = preferFast,
            jsonOnly = false,
            imageBase64 = null
        )
    }

    fun quickJson(
        prompt: String,
        maxTokens: Int = 260,
        maxTotalMs: Long = 11000L,
        preferFast: Boolean = false,
        imageBase64: String? = null
    ): String? {
        return callGemini(
            prompt = prompt,
            maxTokens = maxTokens,
            timeoutMs = maxTotalMs,
            preferFast = preferFast,
            jsonOnly = true,
            imageBase64 = imageBase64
        )
    }

    private fun callGemini(
        prompt: String,
        maxTokens: Int,
        timeoutMs: Long,
        preferFast: Boolean,
        jsonOnly: Boolean,
        imageBase64: String?
    ): String? {
        val key = Prefs.geminiKey.trim()
        if (key.isEmpty()) {
            lastFail = -1
            return null
        }

        val models = if (preferFast && imageBase64 == null) FAST_MODELS else STANDARD_MODELS
        val deadline = System.currentTimeMillis() + timeoutMs.coerceIn(2500L, 16000L)
        lastFail = 0

        for (model in models) {
            val remaining = deadline - System.currentTimeMillis()
            if (remaining < 1200L) break
            val perCallTimeout = remaining.coerceAtMost(8500L).toInt().coerceAtLeast(1200)
            val res = requestModel(
                apiKey = key,
                model = model,
                prompt = prompt,
                maxTokens = maxTokens,
                timeoutMs = perCallTimeout,
                jsonOnly = jsonOnly,
                imageBase64 = imageBase64
            )
            if (res != null) return res
            if (lastFail == 401 || lastFail == 403 || lastFail == -1) break
        }
        return null
    }

    private fun requestModel(
        apiKey: String,
        model: String,
        prompt: String,
        maxTokens: Int,
        timeoutMs: Int,
        jsonOnly: Boolean,
        imageBase64: String?
    ): String? {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = minOf(timeoutMs, 5000)
                readTimeout = timeoutMs
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }

            val parts = JSONArray().apply {
                if (!imageBase64.isNullOrBlank()) {
                    val cleanB64 = imageBase64.substringAfter("base64,", imageBase64).trim()
                    if (cleanB64.isNotEmpty()) {
                        try {
                            Base64.decode(cleanB64, Base64.DEFAULT)
                            put(
                                JSONObject().put(
                                    "inlineData",
                                    JSONObject()
                                        .put("mimeType", "image/jpeg")
                                        .put("data", cleanB64)
                                )
                            )
                        } catch (_: Exception) {
                        }
                    }
                }
                put(JSONObject().put("text", prompt))
            }

            val genConfig = JSONObject()
                .put("maxOutputTokens", maxTokens)
                .put("temperature", 0.2)
            if (jsonOnly) {
                genConfig.put("responseMimeType", "application/json")
            }

            val body = JSONObject()
                .put("contents", JSONArray().put(JSONObject().put("parts", parts)))
                .put("generationConfig", genConfig)
                .toString()

            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(body)
                writer.flush()
            }

            val code = conn.responseCode
            if (code !in 200..299) {
                lastFail = code
                null
            } else {
                val raw = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
                extractText(raw)
            }
        } catch (_: java.net.SocketTimeoutException) {
            lastFail = 408
            null
        } catch (_: Exception) {
            if (lastFail == 0) lastFail = 0
            null
        } finally {
            try {
                conn?.disconnect()
            } catch (_: Exception) {
            }
        }
    }

    private fun extractText(rawJson: String): String? {
        return try {
            val root = JSONObject(rawJson)
            val candidates = root.optJSONArray("candidates") ?: return null
            if (candidates.length() == 0) return null
            val content = candidates.optJSONObject(0)?.optJSONObject("content") ?: return null
            val parts = content.optJSONArray("parts") ?: return null
            val sb = StringBuilder()
            for (i in 0 until parts.length()) {
                val t = parts.optJSONObject(i)?.optString("text", "") ?: ""
                if (t.isNotEmpty()) sb.append(t)
            }
            val out = sb.toString().trim()
            if (out.isEmpty()) null else out
        } catch (_: Exception) {
            null
        }
    }

    fun reply(
        hands: Hands,
        text: String,
        words: List<String>,
        raw: String
    ): String {
        val clean = text.trim()
        if (clean.isEmpty()) return "जी, बोलिए?"
        val lower = clean.lowercase(Locale.ROOT)
        if (lower == "ping" || lower == "test") return "सब ठीक चल रहा है।"
        return quickText(
            prompt = "Reply briefly and helpfully in the same language (Hindi/Hinglish/English) as the user: \"$raw\"",
            maxTokens = 140,
            timeoutMs = 7500L,
            preferFast = true
        ) ?: "अभी जवाब लेने में थोड़ी दिक्कत आ रही है, कृपया दोबारा बोलें।"
    }
}