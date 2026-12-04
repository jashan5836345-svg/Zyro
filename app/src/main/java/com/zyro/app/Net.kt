package com.zyro.app

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.provider.Settings
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

/**
 * Smart phone automations ("agar charger lage to...", "jab battery 20% se kam ho...")
 * plus quick web search / price / train / PNR / currency / dictionary lookups.
 */
object Net {

    const val OFFLINE_MSG = "इंटरनेट कनेक्शन नहीं है, कृपया वाई-फाई या मोबाइल डेटा चालू करें।"

    private var appCtx: Context? = null

    fun init(ctx: Context) {
        appCtx = ctx.applicationContext
    }

    fun online(ctx: Context? = appCtx): Boolean {
        val c = ctx ?: return false
        return try {
            val cm = c.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
            val active = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(active) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        } catch (_: Exception) {
            false
        }
    }

    private fun s(x: String) = Local.strip(x)

    fun handle(hands: Hands, t: String, words: List<String>, raw: String): String? {
        val ctx = appCtx ?: return null
        fun any(vararg w: String) = w.any { t.contains(s(it)) }

        ruleCmd(ctx, t, words, raw)?.let { return it }

        if (any("pnr", "पीएनआर")) {
            val m = Regex("\\b\\d{10}\\b").find(t)
            if (m != null) return lookup("Indian Railways PNR status for ${m.value}", "PNR ${m.value} की स्थिति")
        }

        if (any("train", "ट्रेन", "रेलगाड़ी", "रेलगाडी") &&
            any("kahan", "कहां", "कहाँ", "status", "स्टेटस", "kab aayegi", "कब आएगी", "time", "टाइम", "delay", "लेट")) {
            val q = raw.replace(Regex("(?i)(zyro|jarvis|micro|batao|बताओ|kahan hai|कहां है|कहाँ है|status)"), "").trim()
            if (q.length >= 3) return lookup("current running status and timing of train: $q", "$q की ट्रेन स्थिति")
        }

        if ((any("dollar", "डॉलर", "euro", "यूरो", "pound", "पाउंड", "dirham", "दिरहम", "yen", "येन") &&
                any("rupee", "rupees", "रुपये", "रुपया", "inr", "kitne", "कितने", "rate", "रेट", "भाव", "कीमत")) ||
            any("currency", "करेंसी", "exchange rate", "एक्सचेंज रेट")) {
            return lookup("current exchange rate to Indian Rupee INR for: $raw", "करेंसी रेट")
        }

        if (any("matlab kya", "मतलब क्या", "meaning of", "अर्थ क्या", "definition of", "परिभाषा")) {
            val word = raw.replace(
                Regex("(?i)(zyro|jarvis|micro|ka matlab kya hai|का मतलब क्या है|ka matlab|का मतलब|ka arth kya hai|का अर्थ क्या है|meaning of|kya hota hai|क्या होता है)"),
                ""
            ).trim()
            if (word.isNotBlank() && word.length < 60) {
                return lookup("Explain simply in Hindi/Hinglish what '$word' means, with one short example.", "$word का मतलब")
            }
        }

        if ((any("search karo", "सर्च करो", "google karo", "गूगल करो", "google par", "गूगल पर", "internet par", "इंटरनेट पर", "dhundo", "ढूंढो", "khojo", "खोजो") &&
                !any("youtube", "यूट्यूब", "instagram", "इंस्टाग्राम", "spotify", "स्पॉटिफाई", "contact", "कॉन्टैक्ट", "setting", "सेटिंग")) ||
            any("kaun hai", "कौन है", "kya hoti hai", "क्या होती है", "kya hota hai", "क्या होता है", "kab hua", "कब हुआ", "kahan hai", "कहां है", "कहाँ है")) {
            val q = raw.replace(
                Regex("(?i)^(zyro|jarvis|micro|hey|please| zara|ज़रा|जरा|google par|गूगल पर|internet par|इंटरनेट पर|search karo|सर्च करो|google karo|गूगल करो|dhundo|ढूंढो|khojo|खोजो|batao|बताओ)\\s*"),
                ""
            ).trim()
            if (q.length >= 2) {
                if (any("google kholo", "गूगल खोलो", "browser kholo", "ब्राउज़र खोलो")) return null
                return lookup(q, q.take(40))
            }
        }

        return null
    }

    private fun lookup(query: String, label: String): String {
        val ans = Brain.quickText(
            "Answer in 2 to 3 short, clear spoken sentences in Hindi/Hinglish (no markdown, no bullet points, no URLs). Use current facts if needed:\n$query",
            260
        )
        if (!ans.isNullOrBlank()) {
            return ans.replace(Regex("[*#_`]+"), "").replace(Regex("\\s+"), " ").trim().take(550)
        }
        val snippets = duckDuckGo(query)
        if (snippets.isNotEmpty()) {
            return "$label के बारे में मिला: " + snippets.joinToString("। ").take(450)
        }
        return "इंटरनेट से $label की जानकारी अभी नहीं मिल पाई। API key या नेटवर्क चेक करो।"
    }

    private fun duckDuckGo(q: String): List<String> {
        return try {
            val enc = URLEncoder.encode(q, "UTF-8")
            val c = URL("https://api.duckduckgo.com/?q=$enc&format=json&no_html=1&skip_disambig=1")
                .openConnection() as HttpURLConnection
            c.connectTimeout = 5000
            c.readTimeout = 6000
            c.setRequestProperty("User-Agent", "Zyro/1.0")
            val body = c.inputStream.bufferedReader().use { it.readText() }
            c.disconnect()
            val out = ArrayList<String>()
            val jo = JSONObject(body)
            val abs = jo.optString("AbstractText").trim()
            if (abs.isNotBlank()) out.add(abs)
            val rel = jo.optJSONArray("RelatedTopics")
            if (rel != null) {
                for (i in 0 until minOf(3, rel.length())) {
                    val txt = rel.optJSONObject(i)?.optString("Text")?.trim().orEmpty()
                    if (txt.isNotBlank() && out.size < 3) out.add(txt)
                }
            }
            out
        } catch (_: Exception) {
            emptyList()
        }
    }

    private data class Rule(
        val id: String,
        val trigger: String,
        val arg: String,
        val action: String,
        val label: String
    )

    private fun loadRules(): ArrayList<Rule> {
        val out = ArrayList<Rule>()
        try {
            val arr = JSONArray(Prefs.rules)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                out.add(
                    Rule(
                        o.optString("id"),
                        o.optString("trigger"),
                        o.optString("arg"),
                        o.optString("action"),
                        o.optString("label")
                    )
                )
            }
        } catch (_: Exception) { }
        return out
    }

    private fun saveRules(list: List<Rule>) {
        val arr = JSONArray()
        for (r in list) {
            arr.put(
                JSONObject()
                    .put("id", r.id)
                    .put("trigger", r.trigger)
                    .put("arg", r.arg)
                    .put("action", r.action)
                    .put("label", r.label)
            )
        }
        Prefs.rules = arr.toString()
    }

    private fun ruleCmd(ctx: Context, t: String, words: List<String>, raw: String): String? {
        fun any(vararg w: String) = w.any { t.contains(s(it)) }
        val rules = loadRules()

        if (any("rule", "रूल", "automation", "ऑटोमेशन", "जब भी", "jab bhi", "agar ", "अगर ")) {
            if (any("list", "लिस्ट", "kaun", "कौन", "kitne", "कितने", "dikhao", "दिखाओ", "batao", "बताओ") &&
                !any("banao", "बनाओ", "add", "जोड़ो", "set", "सेट", "hatao", "हटाओ", "delete", "डिलीट")) {
                if (rules.isEmpty()) return "अभी कोई automation rule नहीं बना है। ऐसे बोलो: जब चार्जर लगे तो बोलो चार्जिंग शुरू।"
                return "${rules.size} rule चालू हैं: " + rules.mapIndexed { idx, r -> "${idx + 1}. ${r.label}" }.joinToString("। ")
            }

            if (any("hatao", "हटाओ", "delete", "डिलीट", "mitao", "मिटाओ", "remove", "sab rule", "सारे रूल", "clear")) {
                if (any("sab", "सारे", "all", "सब")) {
                    saveRules(emptyList())
                    return "सारे automation rule हटा दिए।"
                }
                val n = words.firstNotNullOfOrNull { Local.numberOf(it) }
                if (n != null && n in 1..rules.size) {
                    val removed = rules.removeAt(n - 1)
                    saveRules(rules)
                    return "Rule हटा दिया: ${removed.label}"
                }
                if (rules.isNotEmpty()) {
                    val removed = rules.removeAt(rules.lastIndex)
                    saveRules(rules)
                    return "आख़िरी rule हटा दिया: ${removed.label}"
                }
                return "हटाने के लिए कोई rule नहीं है।"
            }

            val parsed = parseRule(t, raw)
            if (parsed != null) {
                rules.add(parsed)
                saveRules(rules)
                return "Rule सेव हो गया: ${parsed.label}"
            }
        }
        return null
    }

    private fun parseRule(t: String, raw: String): Rule? {
        fun any(vararg w: String) = w.any { t.contains(s(it)) }
        val trigger = when {
            any("charger", "चार्जर", "charging", "चार्जिंग") -> "charger"
            any("wifi", "वाईफाई", "वाई-फाई", "वाइफाई") -> "wifi"
            any("bluetooth", "ब्लूटूथ") -> "bluetooth"
            any("headphone", "हेडफोन", "earphone", "ईयरफोन", "इयरफोन") -> "headphone"
            any("battery", "बैटरी") && any("kam", "कम", "low", "नीचे", "se kam", "से कम") -> "battery_low"
            else -> null
        } ?: return null

        val pct = if (trigger == "battery_low") {
            Regex("(\\d{1,2})\\s*(?:%|percent|परसेंट|प्रतिशत)?").find(t)?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(5, 80) ?: 20
        } else 0

        val thenPart = raw.replace(Regex("(?i).*(?:to|तो|then)\\s+"), "").trim()
        if (thenPart.isBlank()) return null

        val lowThen = Local.strip(thenPart.lowercase(Locale.ROOT))
        val (action, arg) = when {
            lowThen.contains("torch") || lowThen.contains("टॉर्च") || lowThen.contains("flashlight") || lowThen.contains("फ्लैशलाइट") -> {
                val on = !(lowThen.contains("band") || lowThen.contains("बंद") || lowThen.contains("off"))
                "torch" to if (on) "on" else "off"
            }
            lowThen.contains("silent") || lowThen.contains("साइलेंट") -> "ringer" to "silent"
            lowThen.contains("vibrate") || lowThen.contains("वाइब्रेट") -> "ringer" to "vibrate"
            lowThen.contains("normal") || lowThen.contains("नॉर्मल") -> "ringer" to "normal"
            lowThen.contains("wifi") || lowThen.contains("वाईफाई") || lowThen.contains("वाई-फाई") -> {
                val on = !(lowThen.contains("band") || lowThen.contains("बंद") || lowThen.contains("off"))
                "setting_panel" to if (on) Settings.ACTION_WIFI_SETTINGS else Settings.ACTION_WIFI_SETTINGS
            }
            else -> {
                val spoken = thenPart.replace(Regex("(?i)^(bolo|बोलो|bol|बोल|kaho|कहो|say)\\s+"), "").trim().ifBlank { thenPart }
                "speak" to spoken
            }
        }

        val trigLabel = when (trigger) {
            "charger" -> "चार्जर लगे"
            "wifi" -> "वाई-फाई बदले"
            "bluetooth" -> "ब्लूटूथ बदले"
            "headphone" -> "हेडफोन लगे"
            "battery_low" -> "बैटरी $pct% से कम हो"
            else -> trigger
        }
        return Rule(
            id = System.currentTimeMillis().toString(),
            trigger = trigger,
            arg = if (trigger == "battery_low") pct.toString() else "",
            action = action,
            label = "जब $trigLabel तो $arg"
        )
    }

    private var lastLowBatBucket = -1

    fun fire(trigger: String, extra: String = "") {
        val ctx = appCtx ?: return
        val rules = loadRules()
        for (r in rules) {
            if (r.trigger != trigger) continue
            if (trigger == "battery_low") {
                val threshold = r.arg.toIntOrNull() ?: 20
                val level = extra.toIntOrNull() ?: currentBatteryPct(ctx)
                if (level < 0 || level > threshold) continue
                val bucket = level / 5
                if (bucket == lastLowBatBucket) continue
                lastLowBatBucket = bucket
            }
            runAction(ctx, r)
        }
    }

    private fun currentBatteryPct(ctx: Context): Int {
        val i = ctx.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return -1
        val lvl = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        return if (lvl >= 0 && scale > 0) lvl * 100 / scale else -1
    }

    private fun runAction(ctx: Context, r: Rule) {
        when (r.action) {
            "speak" -> Assistant.get(ctx).announce(r.arg)
            "torch" -> {
                val svc = ZyroService.instance ?: return
                Hands(svc).torch(r.arg == "on")
            }
            "ringer" -> {
                val am = ctx.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
                am.ringerMode = when (r.arg) {
                    "silent" -> android.media.AudioManager.RINGER_MODE_SILENT
                    "vibrate" -> android.media.AudioManager.RINGER_MODE_VIBRATE
                    else -> android.media.AudioManager.RINGER_MODE_NORMAL
                }
            }
            "setting_panel" -> {
                try {
                    ctx.startActivity(Intent(r.arg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (_: Exception) { }
            }
        }
    }
}
