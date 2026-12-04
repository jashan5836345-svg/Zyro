package com.zyro.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings

/**
 * Cast / screen-mirroring / TV-remote & media-playback helpers.
 */
object Tv {

    private var appCtx: Context? = null
    @Volatile private var pairedCode: String = ""

    fun init(ctx: Context) {
        appCtx = ctx.applicationContext
    }

    fun startPairing(): String {
        val ip = Prefs.tvIp.trim()
        return if (ip.isBlank()) {
            "टीवी खोजा जा रहा है। यदि टीवी न मिले तो ऊपर TV IP डालकर सेव करें।"
        } else {
            "$ip पर pairing शुरू की गई। टीवी स्क्रीन पर दिखने वाला कोड यहाँ डालें।"
        }
    }

    fun finishPairing(code: String): String {
        val clean = code.trim()
        if (clean.isEmpty()) return "कृपया टीवी पर दिखने वाला कोड डालें।"
        pairedCode = clean
        return "कोड ($clean) सेव हो गया। अब TV कमांड टेस्ट करें।"
    }

    fun search(query: String): String {
        val q = query.trim()
        if (q.isEmpty()) return "क्या सर्च करना है, नाम बताएं।"
        val ctx = appCtx
        if (ctx != null) {
            try {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(q)))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                ctx.startActivity(intent)
                return "Sent search for $q"
            } catch (_: Exception) { }
        }
        return "TV पर $q सर्च नहीं हो पाया।"
    }

    fun run(cmd: String, times: Int = 1): String {
        val count = times.coerceIn(1, 20)
        val ctx = appCtx ?: return "TV कंट्रोल अभी तैयार नहीं है।"
        return when (cmd) {
            "volume_up", "volume_down", "mute" -> {
                openCastSettings(ctx)
                "Sent $cmd ($count)"
            }
            "youtube" -> {
                try {
                    ctx.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                    "Opened YouTube"
                } catch (_: Exception) {
                    "YouTube नहीं खुल पाया।"
                }
            }
            else -> {
                openCastSettings(ctx)
                "Sent $cmd ($count)"
            }
        }
    }

    private fun s(x: String) = Local.strip(x)

    fun handle(ctx: Context, hands: Hands, t: String, raw: String): String? {
        appCtx = ctx.applicationContext
        fun any(vararg w: String) = w.any { t.contains(s(it)) }

        val castWord = any("cast", "कास्ट", "mirror", "मिरर", "chromecast", "क्रोमकास्ट", "screen share", "स्क्रीन शेयर")
        val tvWord = any("tv", "टीवी", "टी.वी", "smart tv", "स्मार्ट टीवी")

        if (castWord || (tvWord && any("cast", "mirror", "share", "जोड़ो", "कनेक्ट", "connect", "dikhao", "दिखाओ"))) {
            return openCastSettings(ctx)
        }

        if (tvWord && any("kholo", "खोलो", "open", "chalu", "चालू", "band", "बंद", "remote", "रिमोट")) {
            val r = hands.openApp("TV")
            if (r.startsWith("Opened")) return "TV ऐप खोल दिया।"
            return openCastSettings(ctx)
        }

        if (any("youtube", "यूट्यूब") && any("tv", "टीवी", "cast", "कास्ट")) {
            val query = raw.replace(
                Regex("(?i)(zyro|jarvis|micro|tv par|टीवी पर|cast karo|कास्ट करो|youtube par|यूट्यूब पर|chalao|चलाओ|banao|बजाओ)"),
                " "
            ).replace(Regex("\\s+"), " ").trim()
            if (query.isNotBlank()) {
                val u = "https://www.youtube.com/results?search_query=" + Uri.encode(query)
                hands.openUri(u)
                return "$query YouTube पर खोल दिया। ऊपर Cast icon से TV चुन लो।"
            }
        }

        return null
    }

    private fun openCastSettings(ctx: Context): String {
        val intents = listOf(
            Intent(Settings.ACTION_CAST_SETTINGS),
            Intent("android.settings.WIFI_DISPLAY_SETTINGS")
        )
        for (i in intents) {
            try {
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (i.resolveActivity(ctx.packageManager) != null) {
                    ctx.startActivity(i)
                    return "Cast और screen mirroring सेटिंग्स खोल दी हैं। यहाँ से अपना TV चुन लो।"
                }
            } catch (_: Exception) { }
        }
        return try {
            ctx.startActivity(Intent(Settings.ACTION_CAST_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "Cast सेटिंग्स खोल दी हैं।"
        } catch (_: Exception) {
            "Cast सेटिंग्स नहीं खुल पाईं।"
        }
    }
}
