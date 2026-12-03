package com.zyro.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import org.json.JSONArray
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Small "wow" features:
 *  - Clipboard brain: read it aloud, summarise, translate, rewrite, paste it, or push it to GitHub.
 *  - Watch list: "Papa ka message aaye to turant bata dena" - spoken the moment it arrives.
 *  - "screen ka text copy karo" - everything readable on screen goes to the clipboard.
 */
object Wow {

    private val CLIP = listOf("clipboard", "क्लिपबोर्ड", "क्लिप बोर्ड", "clip board", "क्लिपबोड")
    private val GH = listOf("github", "गिटहब", "गिट हब", "git hub", "गिथब")
    private val workers = Executors.newCachedThreadPool { r ->
        Thread(r, "Zyro-WowWorker").apply { isDaemon = true }
    }

    @Volatile private var lastAlert = ""
    @Volatile private var lastAlertAt = 0L

    private fun has(t: String, list: List<String>) = list.any { t.contains(Local.strip(it)) }

    private fun clip(ctx: Context): String? {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
        val primaryClip = try {
            cm.primaryClip
        } catch (_: Exception) {
            null
        } ?: return null
        if (primaryClip.itemCount == 0) return null
        return primaryClip.getItemAt(0)?.coerceToText(ctx)?.toString()?.takeIf { it.isNotBlank() }
    }

    private fun setClip(ctx: Context, text: String) {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        try {
            cm.setPrimaryClip(ClipData.newPlainText("Zyro", text))
        } catch (_: Exception) {
            // Ignore clipboard write restrictions if background-blocked
        }
    }

    private fun say(ctx: Context, text: String) {
        if (text.isNotBlank()) {
            Assistant.get(ctx).announce(text)
        }
    }

    fun handle(ctx: Context, hands: Hands, t: String, raw: String): String? {
        watchCommand(ctx, raw)?.let { return it }

        // ----- copy what is on the screen -----
        val onScreenTarget = t.contains("screen") || t.contains(Local.strip("स्क्रीन"))
        val wantsCopy = has(t, listOf("copy", "कॉपी", "kapi"))
        val wantsText = has(t, listOf("text", "टेक्स्ट", "likha", "लिखा", "sab", "सब"))
        if (onScreenTarget && wantsCopy && wantsText) {
            val screenText = hands.readScreen()
            if (screenText.isBlank() || screenText.startsWith("The screen") || screenText.contains("Accessibility")) {
                return "स्क्रीन पढ़ नहीं पाया।"
            }
            setClip(ctx, screenText)
            return "स्क्रीन का टेक्स्ट कॉपी कर लिया।"
        }

        if (!has(t, CLIP)) return null

        // ----- paste -----
        if (has(t, listOf("paste", "पेस्ट", "yahan likho", "यहाँ लिखो", "यहां लिखो", "type"))) {
            val currentClip = clip(ctx)
                ?: return "क्लिपबोर्ड खाली है, या Android ने उसे पढ़ने नहीं दिया।"
            val result = hands.typeText(currentClip)
            return if (result.startsWith("Typed") || result.startsWith("Done") || result.contains("ok", true)) {
                ""
            } else {
                "यहाँ टाइप नहीं हो पाया।"
            }
        }

        val currentClip = clip(ctx)
            ?: return "क्लिपबोर्ड खाली है। पहले कुछ कॉपी करो। (नए Android में ऐप खुला हो तभी क्लिपबोर्ड दिखता है।)"
        val body = currentClip.take(6000)
        val appContext = ctx.applicationContext

        workers.execute {
            try {
                when {
                    has(t, GH) -> {
                        val repo = Regex(
                            "([A-Za-z0-9._-]+)\\s+(?:naam\\s+(?:ke|ka|ki|se)\\s+|name\\s+)?(?:repo|repository|रेपो)",
                            RegexOption.IGNORE_CASE
                        ).find(raw)?.groupValues?.get(1)
                            ?.takeIf { !it.equals("a", true) && !it.equals("ek", true) && !it.equals("new", true) }
                            ?: "zyro-notes"

                        val rawName = Brain.quickText(
                            "Give one good file name with extension for this content. Output only the file name, no spaces, no explanation.\n\n" +
                                body.take(800),
                            20
                        ) ?: "clipboard.txt"
                        val fileName = rawName
                            .trim()
                            .trim('`', '"', '\'')
                            .replace(Regex("[^A-Za-z0-9._-]"), "-")
                            .ifBlank { "clipboard.txt" }
                        say(appContext, Github.pushText(currentClip, fileName, repo))
                    }

                    has(t, listOf("padho", "पढ़ो", "padh", "पढ", "sunao", "सुनाओ", "read", "kya hai", "क्या है")) -> {
                        say(appContext, body.take(500))
                    }

                    has(t, listOf("summary", "summarize", "saar", "सार", "short", "chhota", "छोटा", "samjhao", "समझाओ")) -> {
                        val summary = Brain.quickText(
                            "Summarise this in Hinglish (Hindi words in Devanagari, English words in English), at most 3 short sentences:\n\n$body",
                            200
                        )
                        say(appContext, summary ?: "सार नहीं बन पाया।")
                    }

                    else -> {
                        val transformed = Brain.quickText(
                            "The user said (voice): \"$raw\". The text on their clipboard is below. Do exactly what they asked with that text " +
                                "(translate, rewrite, fix, shorten, explain...). Output ONLY the resulting text.\n\n$body",
                            1500,
                            12000L,
                            false
                        )
                        if (transformed.isNullOrBlank()) {
                            say(appContext, "नहीं हो पाया।")
                        } else {
                            setClip(appContext, transformed.trim())
                            say(appContext, "हो गया, क्लिपबोर्ड में कॉपी है।")
                        }
                    }
                }
            } catch (_: Exception) {
                say(appContext, "क्लिपबोर्ड का काम नहीं हुआ।")
            }
        }
        return ""
    }

    // ---------------------------------------------------------------- watch list

    @Synchronized
    private fun names(): MutableList<String> {
        val arr = try {
            JSONArray(Prefs.watchList)
        } catch (_: Exception) {
            JSONArray()
        }
        return MutableList(arr.length()) { idx -> arr.optString(idx) }.filter { it.isNotBlank() }.toMutableList()
    }

    @Synchronized
    private fun save(list: List<String>) {
        Prefs.watchList = JSONArray(list.distinct()).toString()
    }

    private fun watchCommand(ctx: Context, raw: String): String? {
        val low = raw.lowercase(Locale.ROOT)
        val msg = listOf("message", "msg", "मैसेज", "मेसेज", "whatsapp", "व्हाट्सएप", "व्हाट्सऐप")
        val come = listOf("aaye to", "aye to", "aaya to", "आए तो", "आये तो", "आया तो", "आने पर", "aane par", "aaye toh")
        val tell = listOf("bata", "बता", "bol", "बोल", "sunao", "सुना", "alert", "बताना")

        if (
            low.contains("watch list") ||
            low.contains("वॉच लिस्ट") ||
            low.contains("kinpar nazar") ||
            low.contains("किन पर नज़र") ||
            low.contains("किन पर नजर")
        ) {
            val currentNames = names()
            return if (currentNames.isEmpty()) {
                "अभी किसी पर नज़र नहीं रख रहा।"
            } else {
                "इन पर नज़र है: " + currentNames.joinToString(", ")
            }
        }

        if (
            (low.contains("nazar") || low.contains("नज़र") || low.contains("नजर") || low.contains("watch")) &&
            (low.contains("hatao") || low.contains("हटाओ") || low.contains("mat rakho") || low.contains("मत रखो"))
        ) {
            val currentNames = names()
            val hit = currentNames.firstOrNull { low.contains(it.lowercase(Locale.ROOT)) }
            if (hit != null) {
                currentNames.remove(hit)
                save(currentNames)
                return "ठीक है, $hit को लिस्ट से हटा दिया।"
            }
            return null
        }

        if (come.any { low.contains(it) } && msg.any { low.contains(it) } && tell.any { low.contains(it) }) {
            val match = Regex(
                "^(.*?)\\s+(?:ka|ki|ke|का|की|के)\\s+(?:${msg.joinToString("|")})",
                RegexOption.IGNORE_CASE
            ).find(raw.trim()) ?: return null

            var name = match.groupValues[1].trim()
            val prefixes = listOf("zyro", "ज़ायरो", "जायरो", "agar", "अगर", "jab", "जब", "yaar", "यार", "sun", "सुन")
            for (prefix in prefixes) {
                if (name.lowercase(Locale.ROOT).startsWith(prefix)) {
                    name = name.substring(prefix.length).trim()
                }
            }
            if (name.isBlank() || name.split(Regex("\\s+")).size > 3) return null

            val currentNames = names()
            if (currentNames.none { it.equals(name, ignoreCase = true) }) {
                currentNames.add(name)
                save(currentNames)
            }
            return "ठीक है, $name का मैसेज आते ही बता दूँगा।"
        }
        return null
    }

    /** Called for every message notification (before anything else). */
    fun onNotification(ctx: Context, title: String, text: String) {
        if (title.isBlank()) return
        val currentNames = names()
        if (currentNames.isEmpty()) return

        val titleLower = title.lowercase(Locale.ROOT)
        val hit = currentNames.firstOrNull { titleLower.contains(it.lowercase(Locale.ROOT)) } ?: return

        val now = System.currentTimeMillis()
        synchronized(this) {
            if (hit == lastAlert && now - lastAlertAt < 8_000L) return
            lastAlert = hit
            lastAlertAt = now
        }
        say(ctx, "$hit का मैसेज आया: " + text.take(140))
    }
}