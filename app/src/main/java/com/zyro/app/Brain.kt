package com.zyro.app

import android.util.Log
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import org.json.JSONArray
import org.json.JSONObject

/**
 * Gemini + Groq brain with up-to-date default models, safe fallback,
 * and compatibility with Zyro callers (reply, quickJson, quickText, lastFail).
 */
object Brain {

    private const val TAG = "ZyroBrain"

    private const val DEFAULT_GEMINI_MODEL = "gemini-2.5-flash"
    private const val FALLBACK_GEMINI_MODEL = "gemini-2.0-flash"
    private const val DEFAULT_GROQ_MODEL = "llama-3.3-70b-versatile"

    @Volatile
    var lastFail: String = ""
        private set

    private fun readPrefsStringProperty(vararg names: String): String {
        for (name in names) {
            try {
                val getterName = "get" + name.replaceFirstChar { it.uppercaseChar() }
                val method = Prefs::class.java.methods.firstOrNull {
                    it.name.equals(getterName, ignoreCase = true) && it.parameterCount == 0
                }
                if (method != null) {
                    val v = (method.invoke(Prefs) as? String)?.trim().orEmpty()
                    if (v.isNotBlank()) return v
                }
            } catch (_: Exception) {
            }
            try {
                val field = Prefs::class.java.declaredFields.firstOrNull {
                    it.name.equals(name, ignoreCase = true)
                }
                if (field != null) {
                    field.isAccessible = true
                    val v = (field.get(Prefs) as? String)?.trim().orEmpty()
                    if (v.isNotBlank()) return v
                }
            } catch (_: Exception) {
            }
        }
        return ""
    }

    private fun resolveGeminiModel(): String {
        val raw = readPrefsStringProperty("geminiModel", "model", "defaultModel")
        return if (
            raw.isNotBlank() &&
            !raw.contains("1.5", ignoreCase = true) &&
            !raw.contains("pro-vision", ignoreCase = true)
        ) {
            raw
        } else {
            DEFAULT_GEMINI_MODEL
        }
    }

    private fun resolveGroqKey(): String {
        return readPrefsStringProperty("groqKey", "groqApiKey", "groq")
    }

    private fun resolveGeminiKey(): String {
        return try {
            val raw = Prefs.geminiKeysRaw
            val parts = raw.split(",", ";", "\n", " ", "\t")
            parts.map { it.trim() }
                .firstOrNull { it.startsWith("AIza") || it.length > 20 }
                .orEmpty()
        } catch (_: Exception) {
            ""
        }
    }

    fun reply(
        hands: Hands,
        prompt: String,
        tokens: List<String>,
        rawText: String
    ): String {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isBlank()) return ""

        lastFail = ""
        val systemInstruction = buildSystemPrompt(cleanPrompt)

        val geminiKey = resolveGeminiKey()
        if (geminiKey.isNotBlank()) {
            val primaryModel = resolveGeminiModel()
            val geminiRes = callGemini(
                apiKey = geminiKey,
                model = primaryModel,
                systemInstruction = systemInstruction,
                userPrompt = cleanPrompt,
                maxTokens = 512,
                imageBase64 = null
            )
            if (geminiRes.text != null) return geminiRes.text.trim()

            if (geminiRes.notFound && primaryModel != FALLBACK_GEMINI_MODEL) {
                val retryRes = callGemini(
                    apiKey = geminiKey,
                    model = FALLBACK_GEMINI_MODEL,
                    systemInstruction = systemInstruction,
                    userPrompt = cleanPrompt,
                    maxTokens = 512,
                    imageBase64 = null
                )
                if (retryRes.text != null) return retryRes.text.trim()
            }
        }

        val groqKey = resolveGroqKey()
        if (groqKey.isNotBlank()) {
            val groqText = callGroq(
                apiKey = groqKey,
                model = DEFAULT_GROQ_MODEL,
                systemInstruction = systemInstruction,
                userPrompt = cleanPrompt,
                maxTokens = 512
            )
            if (!groqText.isNullOrBlank()) return groqText.trim()
        }

        if (lastFail.isBlank()) {
            lastFail = "No AI response"
        }
        return "Abhi AI server se jawab nahi mil paya, thodi der baad try karein."
    }

    fun quickText(
        prompt: String,
        maxTokens: Int = 300,
        maxTotalMs: Long = 10000L,
        preferFast: Boolean = true,
        imageBase64: String? = null
    ): String? {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isBlank()) return null

        lastFail = ""
        val systemInstruction = "You are a concise assistant. Reply directly and clearly."
        val timeout = maxTotalMs.toInt().coerceIn(3000, 25000)

        val geminiKey = resolveGeminiKey()
        if (geminiKey.isNotBlank()) {
            val model = if (preferFast) DEFAULT_GEMINI_MODEL else resolveGeminiModel()
            val res = callGemini(
                apiKey = geminiKey,
                model = model,
                systemInstruction = systemInstruction,
                userPrompt = cleanPrompt,
                maxTokens = maxTokens,
                imageBase64 = imageBase64,
                timeoutMs = timeout
            )
            if (!res.text.isNullOrBlank()) return res.text.trim()
        }

        if (imageBase64.isNullOrBlank()) {
            val groqKey = resolveGroqKey()
            if (groqKey.isNotBlank()) {
                val groqText = callGroq(
                    apiKey = groqKey,
                    model = DEFAULT_GROQ_MODEL,
                    systemInstruction = systemInstruction,
                    userPrompt = cleanPrompt,
                    maxTokens = maxTokens,
                    timeoutMs = timeout
                )
                if (!groqText.isNullOrBlank()) return groqText.trim()
            }
        }

        if (lastFail.isBlank()) {
            lastFail = "No quickText response"
        }
        return null
    }

    fun quickJson(
        prompt: String,
        maxTokens: Int = 400,
        maxTotalMs: Long = 12000L,
        preferFast: Boolean = false,
        imageBase64: String? = null
    ): String? {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isBlank()) return null

        lastFail = ""
        val jsonSystemInstruction = "You are a concise assistant. Return ONLY valid JSON without markdown code fences."
        val timeout = maxTotalMs.toInt().coerceIn(3000, 25000)

        val geminiKey = resolveGeminiKey()
        if (geminiKey.isNotBlank()) {
            val model = if (preferFast) DEFAULT_GEMINI_MODEL else resolveGeminiModel()
            val res = callGemini(
                apiKey = geminiKey,
                model = model,
                systemInstruction = jsonSystemInstruction,
                userPrompt = cleanPrompt,
                maxTokens = maxTokens,
                imageBase64 = imageBase64,
                timeoutMs = timeout,
                jsonMode = true
            )
            if (!res.text.isNullOrBlank()) {
                val cleaned = res.text.trim()
                    .removePrefix("```json")
                    .removePrefix("```")
                    .removeSuffix("```")
                    .trim()
                return cleaned
            }
        }

        return quickText(
            prompt = cleanPrompt,
            maxTokens = maxTokens,
            maxTotalMs = maxTotalMs,
            preferFast = preferFast,
            imageBase64 = imageBase64
        )
    }

    private fun buildSystemPrompt(userPrompt: String): String {
        val name = try { Prefs.friendName.ifBlank { "Zyro" } } catch (_: Exception) { "Zyro" }
        val langHint = if (userPrompt.any { it.code in 0x0900..0x097F }) {
            "Reply naturally in clear Hindi/Hinglish matching the user."
        } else {
            "Reply clearly and concisely in Hindi/Hinglish or English matching the user."
        }
        return "You are $name, an Android voice & screen assistant for Zyro. $langHint Keep responses crisp, helpful, and easy to speak aloud."
    }

    private data class GeminiResult(
        val text: String?,
        val notFound: Boolean = false
    )

    private fun callGemini(
        apiKey: String,
        model: String,
        systemInstruction: String,
        userPrompt: String,
        maxTokens: Int,
        imageBase64: String?,
        timeoutMs: Int = 15000,
        jsonMode: Boolean = false
    ): GeminiResult {
        var conn: HttpURLConnection? = null
        return try {
            val encodedKey = URLEncoder.encode(apiKey, "UTF-8")
            val url = URL("[https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$encodedKey](https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$encodedKey)")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }

            val parts = JSONArray().apply {
                put(JSONObject().put("text", userPrompt))
                if (!imageBase64.isNullOrBlank()) {
                    put(
                        JSONObject().put(
                            "inlineData",
                            JSONObject()
                                .put("mimeType", "image/jpeg")
                                .put("data", imageBase64)
                        )
                    )
                }
            }

            val genConfig = JSONObject()
                .put("maxOutputTokens", maxTokens)
                .put("temperature", if (jsonMode) 0.15 else 0.4)
            if (jsonMode) {
                genConfig.put("responseMimeType", "application/json")
            }

            val body = JSONObject().apply {
                put(
                    "systemInstruction",
                    JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemInstruction)))
                )
                put("contents", JSONArray().put(JSONObject().put("parts", parts)))
                put("generationConfig", genConfig)
            }

            OutputStreamWriter(conn.outputStream, "UTF-8").use { it.write(body.toString()) }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val raw = stream?.let { s ->
                BufferedReader(InputStreamReader(s, "UTF-8")).use { it.readText() }
            }.orEmpty()

            if (code !in 200..299) {
                lastFail = "Gemini HTTP $code ($model)"
                Log.w(TAG, "Gemini HTTP $code ($model): $raw")
                return GeminiResult(text = null, notFound = code == 404)
            }

            val json = JSONObject(raw)
            val candidates = json.optJSONArray("candidates") ?: return GeminiResult(null)
            if (candidates.length() == 0) return GeminiResult(null)
            val content = candidates.optJSONObject(0)?.optJSONObject("content") ?: return GeminiResult(null)
            val respParts = content.optJSONArray("parts") ?: return GeminiResult(null)

            val sb = StringBuilder()
            for (i in 0 until respParts.length()) {
                val t = respParts.optJSONObject(i)?.optString("text", "").orEmpty()
                if (t.isNotBlank()) sb.append(t)
            }
            val finalText = sb.toString().trim()
            if (finalText.isBlank()) GeminiResult(null) else GeminiResult(finalText)
        } catch (e: Exception) {
            lastFail = e.message ?: "Gemini error"
            Log.e(TAG, "Gemini call failed ($model): ${e.message}", e)
            GeminiResult(null)
        } finally {
            try { conn?.disconnect() } catch (_: Exception) { }
        }
    }

    private fun callGroq(
        apiKey: String,
        model: String,
        systemInstruction: String,
        userPrompt: String,
        maxTokens: Int,
        timeoutMs: Int = 12000
    ): String? {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL("[https://api.groq.com/openai/v1/chat/completions](https://api.groq.com/openai/v1/chat/completions)")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Authorization", "Bearer $apiKey")
            }

            val messages = JSONArray().apply {
                put(JSONObject().put("role", "system").put("content", systemInstruction))
                put(JSONObject().put("role", "user").put("content", userPrompt))
            }

            val body = JSONObject().apply {
                put("model", model)
                put("messages", messages)
                put("max_tokens", maxTokens)
                put("temperature", 0.4)
            }

            OutputStreamWriter(conn.outputStream, "UTF-8").use { it.write(body.toString()) }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val raw = stream?.let { s ->
                BufferedReader(InputStreamReader(s, "UTF-8")).use { it.readText() }
            }.orEmpty()

            if (code !in 200..299) {
                lastFail = "Groq HTTP $code ($model)"
                Log.w(TAG, "Groq HTTP $code ($model): $raw")
                return null
            }

            val choices = JSONObject(raw).optJSONArray("choices") ?: return null
            if (choices.length() == 0) return null
            choices.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content", "")
                ?.trim()
                ?.takeIf { it.isNotBlank() }
        } catch (e: Exception) {
            lastFail = e.message ?: "Groq error"
            Log.e(TAG, "Groq call failed ($model): ${e.message}", e)
            null
        } finally {
            try { conn?.disconnect() } catch (_: Exception) { }
        }
    }
}
```[cite: 8]

Ab aap batayein—kya ab aap in updates ko build/test karna chahenge, ya kisi aur file mein sudhar karna hai?