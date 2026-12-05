package com.zyro.app

import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.ArrayDeque
import java.util.Locale

/**
 * Jarvis-grade Gemini + Groq brain with multi-turn memory, natural spoken style,
 * safe fallback, and full compatibility with Zyro callers.
 */
object Brain {

    private const val TAG = "ZyroBrain"

    private const val DEFAULT_GEMINI_MODEL = "gemini-2.5-flash"
    private const val FALLBACK_GEMINI_MODEL = "gemini-2.0-flash"
    private const val DEFAULT_GROQ_MODEL = "llama-3.3-70b-versatile"

    private data class Turn(val role: String, val text: String)

    private val history = ArrayDeque<Turn>()
    private const val MAX_HISTORY = 10

    @Volatile
    var lastFail: String = ""
        private set

    fun clearHistory() {
        synchronized(history) {
            history.clear()
        }
    }

    private fun recordTurn(role: String, text: String) {
        val clean = text.trim()
        if (clean.isBlank()) return
        synchronized(history) {
            if (history.size >= MAX_HISTORY) history.removeFirst()
            history.addLast(Turn(role, clean))
        }
    }

    private fun historySnapshot(): List<Turn> {
        synchronized(history) {
            return history.toList()
        }
    }

    private fun resolveGeminiModel(): String {
        return try {
            val field = Prefs::class.java.declaredFields.firstOrNull {
                it.name.contains("geminiModel", ignoreCase = true) || it.name.contains("model", ignoreCase = true)
            }
            if (field != null) {
                field.isAccessible = true
                val raw = (field.get(Prefs) as? String)?.trim().orEmpty()
                if (raw.isNotBlank() && !raw.contains("1.5", ignoreCase = true) && !raw.contains("pro-vision", ignoreCase = true)) {
                    raw
                } else {
                    DEFAULT_GEMINI_MODEL
                }
            } else {
                DEFAULT_GEMINI_MODEL
            }
        } catch (_: Exception) {
            DEFAULT_GEMINI_MODEL
        }
    }

    private fun resolveGroqKey(): String {
        return try {
            val field = Prefs::class.java.declaredFields.firstOrNull {
                it.name.contains("groq", ignoreCase = true) && it.name.contains("key", ignoreCase = true)
            }
            if (field != null) {
                field.isAccessible = true
                (field.get(Prefs) as? String)?.trim().orEmpty()
            } else ""
        } catch (_: Exception) {
            ""
        }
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
        val priorTurns = historySnapshot()

        val geminiKey = resolveGeminiKey()
        if (geminiKey.isNotBlank()) {
            val primaryModel = resolveGeminiModel()
            val geminiRes = callGemini(
                apiKey = geminiKey,
                model = primaryModel,
                systemInstruction = systemInstruction,
                userPrompt = cleanPrompt,
                historyTurns = priorTurns,
                maxTokens = 450,
                imageBase64 = null
            )
            if (geminiRes.text != null) {
                val out = sanitizeSpokenText(geminiRes.text)
                recordTurn("user", cleanPrompt)
                recordTurn("model", out)
                return out
            }

            if (geminiRes.notFound && primaryModel != FALLBACK_GEMINI_MODEL) {
                val retryRes = callGemini(
                    apiKey = geminiKey,
                    model = FALLBACK_GEMINI_MODEL,
                    systemInstruction = systemInstruction,
                    userPrompt = cleanPrompt,
                    historyTurns = priorTurns,
                    maxTokens = 450,
                    imageBase64 = null
                )
                if (retryRes.text != null) {
                    val out = sanitizeSpokenText(retryRes.text)
                    recordTurn("user", cleanPrompt)
                    recordTurn("model", out)
                    return out
                }
            }
        }

        val groqKey = resolveGroqKey()
        if (groqKey.isNotBlank()) {
            val groqText = callGroq(
                apiKey = groqKey,
                model = DEFAULT_GROQ_MODEL,
                systemInstruction = systemInstruction,
                userPrompt = cleanPrompt,
                historyTurns = priorTurns,
                maxTokens = 450
            )
            if (!groqText.isNullOrBlank()) {
                val out = sanitizeSpokenText(groqText)
                recordTurn("user", cleanPrompt)
                recordTurn("model", out)
                return out
            }
        }

        if (lastFail.isBlank()) {
            lastFail = "No AI response"
        }
        return "अभी AI सर्वर से जवाब नहीं मिल पाया है, थोड़ी देर बाद फिर कोशिश करते हैं।"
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
        val systemInstruction = "You are a sharp, concise Jarvis-style assistant. Reply directly, naturally, and cleanly."
        val timeout = maxTotalMs.toInt().coerceIn(3000, 25000)

        val geminiKey = resolveGeminiKey()
        if (geminiKey.isNotBlank()) {
            val model = if (preferFast) DEFAULT_GEMINI_MODEL else resolveGeminiModel()
            val res = callGemini(
                apiKey = geminiKey,
                model = model,
                systemInstruction = systemInstruction,
                userPrompt = cleanPrompt,
                historyTurns = emptyList(),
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
                    historyTurns = emptyList(),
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
        return quickText(
            prompt = prompt,
            maxTokens = maxTokens,
            maxTotalMs = maxTotalMs,
            preferFast = preferFast,
            imageBase64 = imageBase64
        )
    }

    internal fun sanitizeSpokenText(raw: String): String {
        return raw
            .replace(Regex("```[\\s\\S]*?```"), " ")
            .replace(Regex("`([^`]*)`"), "$1")
            .replace(Regex("\\*\\*([^*]*)\\*\\*"), "$1")
            .replace(Regex("[*#_~]+"), " ")
            .replace(Regex("https?://\\S+"), "लिंक")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun buildSystemPrompt(userPrompt: String): String {
        val name = try { Prefs.friendName.ifBlank { "Zyro" } } catch (_: Exception) { "Zyro" }
        val jarvisStyle = try {
            if (Prefs.jarvisMode) {
                "Act like Jarvis: composed, sharp, proactive, and helpful, without being dramatic or robotic."
            } else {
                "Act like a smart, friendly, sharp personal companion."
            }
        } catch (_: Exception) {
            "Act like a sharp, helpful personal assistant."
        }
        val langHint = if (userPrompt.any { it.code in 0x0900..0x097F }) {
            "Reply naturally in clear Hindi/Hinglish matching the user."
        } else {
            "Reply clearly and naturally in Hindi/Hinglish or English matching the user."
        }
        return "You are $name, an autonomous Android voice & screen assistant. $jarvisStyle $langHint Keep spoken answers crisp (1-3 short sentences unless asked for detail), natural for TTS, with no markdown symbols."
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
        historyTurns: List<Turn>,
        maxTokens: Int,
        imageBase64: String?,
        timeoutMs: Int = 15000
    ): GeminiResult {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }

            val contents = JSONArray()
            if (imageBase64.isNullOrBlank()) {
                for (turn in historyTurns) {
                    contents.put(
                        JSONObject()
                            .put("role", turn.role)
                            .put("parts", JSONArray().put(JSONObject().put("text", turn.text)))
                    )
                }
            }

            val currentParts = JSONArray().apply {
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
            contents.put(JSONObject().put("role", "user").put("parts", currentParts))

            val body = JSONObject().apply {
                put(
                    "systemInstruction",
                    JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemInstruction)))
                )
                put("contents", contents)
                put(
                    "generationConfig",
                    JSONObject()
                        .put("maxOutputTokens", maxTokens)
                        .put("temperature", 0.35)
                )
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
        historyTurns: List<Turn>,
        maxTokens: Int,
        timeoutMs: Int = 12000
    ): String? {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL("https://api.groq.com/openai/v1/chat/completions")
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
                for (turn in historyTurns) {
                    val role = if (turn.role == "model") "assistant" else turn.role
                    put(JSONObject().put("role", role).put("content", turn.text))
                }
                put(JSONObject().put("role", "user").put("content", userPrompt))
            }

            val body = JSONObject().apply {
                put("model", model)
                put("messages", messages)
                put("max_tokens", maxTokens)
                put("temperature", 0.35)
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