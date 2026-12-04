package com.zyro.app

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Multi-step voice missions ("subah 7 baje whatsapp khol kar mummy ko good morning bhejo")
 * with voice confirmation before sending or calling.
 */
object Mission {

    private data class Plan(
        val summary: String,
        val steps: List<Step>,
        val risky: Boolean
    )

    private data class Step(
        val kind: String,
        val target: String,
        val text: String,
        val seconds: Int
    )

    @Volatile private var pending: Plan? = null
    @Volatile private var pendingAt = 0L

    fun handle(ctx: Context, hands: Hands, t: String, raw: String): String? {
        fun any(vararg w: String) = w.any { t.contains(Local.strip(it)) }
        val looksMulti = (any("baje", "बजे", "minute", "मिनट", "ghante", "घंटे", "ghanta", "घंटा") &&
            any("khol", "खोल", "bhej", "भेज", "call", "कॉल", "chalao", "चलाओ", "play", "बजाओ", "search", "सर्च")) ||
            (any("aur ", "और ", "phir ", "फिर ", "then ") &&
                any("whatsapp", "व्हाट्सएप", "व्हाट्सऐप", "call", "कॉल", "message", "मैसेज", "youtube", "यूट्यूब", "alarm", "अलार्म"))
        if (!looksMulti) return null

        val plan = buildPlan(raw) ?: return null
        if (plan.steps.isEmpty()) return null

        if (plan.risky) {
            pending = plan
            pendingAt = System.currentTimeMillis()
            return "यह काम थोड़ा बड़ा है: ${plan.summary}। क्या मैं यह प्लान पक्का कर दूँ? हाँ या नहीं बोलो।"
        }
        execute(ctx, hands, plan)
        return "ठीक है, शुरू कर रहा हूँ: ${plan.summary}।"
    }

    fun handlePending(t: String, words: List<String>): String? {
        val p = pending ?: return null
        if (System.currentTimeMillis() - pendingAt > 90_000L) {
            pending = null
            return null
        }
        val ws = words.map { Local.strip(it) }
        val no = listOf("nahi", "nahin", "no", "mat", "cancel", "नहीं", "मत", "कैंसिल").any { ws.contains(Local.strip(it)) }
        val yes = listOf("haan", "han", "yes", "ok", "okay", "karo", "kardo", "हाँ", "हां", "ठीक", "ओके", "करो").any { ws.contains(Local.strip(it)) }
        if (no) {
            pending = null
            return "ठीक है, कैंसिल कर दिया।"
        }
        if (yes) {
            pending = null
            val ctx = Extras.appContext()
            val svc = ZyroService.instance
            if (ctx != null && svc != null) {
                execute(ctx, Hands(svc), p)
                return "ठीक है, चला रहा हूँ: ${p.summary}।"
            }
            return "अभी सर्विस तैयार नहीं है।"
        }
        return null
    }

    private fun buildPlan(raw: String): Plan? {
        val prompt = """Convert this Hindi/Hinglish voice request into a JSON execution plan.
Request: "$raw"
Return ONLY JSON:
{
  "summary": "short Hindi/Hinglish description",
  "risky": true or false (true if sending messages, making calls, or changing settings),
  "steps": [
    {"kind": "wait_alarm" | "open_app" | "whatsapp" | "call" | "search" | "speak", "target": "app/contact/query", "text": "message or speech", "seconds": 0}
  ]
}
If it is just a single simple command, return {"steps":[]}."""
        val out = Brain.quickJson(prompt, maxTokens = 350, maxTotalMs = 8000L, preferFast = true) ?: return null
        return try {
            val s = out.indexOf('{')
            val e = out.lastIndexOf('}')
            if (s < 0 || e <= s) return null
            val jo = JSONObject(out.substring(s, e + 1))
            val arr = jo.optJSONArray("steps") ?: JSONArray()
            if (arr.length() < 2) return null
            val steps = ArrayList<Step>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val kind = o.optString("kind").trim()
                if (kind.isBlank()) continue
                steps.add(
                    Step(
                        kind = kind,
                        target = o.optString("target").trim(),
                        text = o.optString("text").trim(),
                        seconds = o.optInt("seconds", 0).coerceIn(0, 86400)
                    )
                )
            }
            if (steps.size < 2) return null
            val summary = jo.optString("summary").trim().ifBlank { raw.take(60) }
            val risky = jo.optBoolean("risky", true)
            Plan(summary, steps, risky)
        } catch (_: Exception) {
            null
        }
    }

    private fun execute(ctx: Context, hands: Hands, plan: Plan) {
        Thread {
            try {
                for (st in plan.steps) {
                    if (st.seconds > 0) {
                        val ms = minOf(st.seconds * 1000L, 120_000L)
                        Thread.sleep(ms)
                    }
                    when (st.kind) {
                        "open_app" -> if (st.target.isNotBlank()) hands.openApp(st.target)
                        "whatsapp" -> {
                            val c = if (hands.hasContactsPermission()) hands.findContact(st.target) else null
                            val digits = c?.second?.filter { it.isDigit() }?.let { if (it.length == 10) "91$it" else it }.orEmpty()
                            val uri = if (digits.length >= 8) {
                                "whatsapp://send?phone=$digits&text=" + Uri.encode(st.text)
                            } else {
                                "whatsapp://send?text=" + Uri.encode(st.text)
                            }
                            hands.openUri(uri)
                        }
                        "call" -> {
                            val c = if (hands.hasContactsPermission()) hands.findContact(st.target) else null
                            val num = c?.second ?: st.target
                            if (num.isNotBlank()) hands.callNumber(num)
                        }
                        "search" -> {
                            if (st.target.isNotBlank()) Local.handle(hands, "search ${st.target}")
                        }
                        "speak" -> {
                            if (st.text.isNotBlank()) Assistant.get(ctx).announce(st.text)
                        }
                    }
                    Thread.sleep(700)
                }
                val stamp = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
                Assistant.get(ctx).note("Mission ($stamp): ${plan.summary}")
            } catch (_: Exception) { }
        }.start()
    }
}