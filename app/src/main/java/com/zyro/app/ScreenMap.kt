package com.zyro.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * "Screen map lo": saves the buttons and texts of the screen that is open (any app) into a file on the phone.
 * Open an app, go to a screen, say it, move on to the next screen. "Screen map bhejo" copies everything and opens the share menu,
 * so the real names of the buttons on THIS phone can be turned into fast, exact paths. Long digit strings (OTPs, card and phone
 * numbers) are replaced by '#', and password fields are not read.
 *   screen map lo / screen map bhejo / screen map saaf karo
 */
object ScreenMap {

    private fun file(ctx: Context) = File(ctx.applicationContext.filesDir, "screenmap.txt")

    fun handle(ctx: Context, hands: Hands, t: String): String? {
        fun has(vararg w: String) = w.any { t.contains(Local.strip(it)) }
        if (!has("screen map", "स्क्रीन मैप", "screen save karo", "स्क्रीन सेव")) return null
        val f = file(ctx)

        if (has("saaf", "साफ", "delete", "clear", "hatao", "हटाओ")) {
            val had = f.exists()
            val ok = !had || f.delete()
            return if (had && ok) "स्क्रीन मैप साफ कर दिया।" else if (!had) "साफ करने को कुछ नहीं था।" else "साफ नहीं कर पाया।"
        }

        if (has("bhejo", "भेजो", "share", "copy", "कॉपी", "nikalo", "निकालो", "dikhao", "दिखाओ")) {
            val text = try {
                if (f.exists()) f.readText() else ""
            } catch (_: Exception) {
                ""
            }
            if (text.isBlank()) return "अभी कोई स्क्रीन नहीं सेव की। किसी ऐप की स्क्रीन खोलकर बोलो: screen map लो।"
            try {
                val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("zyro screen map", text))
            } catch (_: Exception) {
                /* sharing still works */
            }
            try {
                val send = Intent(Intent.ACTION_SEND)
                    .setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, text)
                    .putExtra(Intent.EXTRA_SUBJECT, "Zyro screen map")
                hands.openActivity(Intent.createChooser(send, "Screen map भेजो"))
            } catch (_: Exception) {
                try {
                    val send = Intent(Intent.ACTION_SEND)
                        .setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, text)
                        .putExtra(Intent.EXTRA_SUBJECT, "Zyro screen map")
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    ctx.startActivity(Intent.createChooser(send, "Screen map भेजो").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (_: Exception) {
                    /* the clipboard copy is enough */
                }
            }
            return "${count(text)} स्क्रीन का मैप कॉपी हो गया और शेयर मेन्यू खुल गया।"
        }

        val screen = try {
            hands.readScreen()
        } catch (_: Exception) {
            ""
        }
        if (screen.isBlank()) return "स्क्रीन पढ़ नहीं पाया। Accessibility चालू है?"
        val safe = screen.replace(Regex("\\d{4,}"), "#")
        val stamp = SimpleDateFormat("dd MMM HH:mm", Locale.US).format(Date())
        val prev = try {
            if (f.exists()) f.readText() else ""
        } catch (_: Exception) {
            ""
        }
        var all = prev + "=== SCREEN $stamp ===\n" + safe + "\n\n"
        if (all.length > 200_000) all = all.takeLast(150_000)
        try {
            f.writeText(all)
        } catch (_: Exception) {
            return "सेव नहीं कर पाया।"
        }
        return "स्क्रीन सेव हो गई, अब तक ${count(all)} स्क्रीन। अगली स्क्रीन पर जाकर फिर बोलो, या बोलो: screen map भेजो।"
    }

    private fun count(text: String) = Regex("=== SCREEN").findAll(text).count()
}