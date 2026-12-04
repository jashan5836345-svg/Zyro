package com.zyro.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * "Is app ko seekho": Zyro opens the app on the screen and looks around SAFELY, like a person getting to know it:
 * it taps only the bottom tabs and a few top-bar icons (never anything that posts, sends, buys, deletes, calls or
 * signs out), reads every label it sees, scrolls once, and writes a small map of the app to its memory.
 * Next time Know.forTask() puts that map in front of the agent, so it goes straight to the right place.
 * Banking / payment apps, Settings and Zyro itself are never explored.
 */
object AppExplorer {

    private class E(val label: String, val x: Int, val y: Int)

    private val LINE = Regex("^- (?:\"(.*)\"|\\(no label\\))(?: \\[([a-z,]+)\\])? @(\\d+),(\\d+)\$")

    @Volatile private var appCtx: Context? = null
    @Volatile private var busy = false

    fun attach(ctx: Context) {
        appCtx = ctx.applicationContext
    }

    private val DANGER = listOf(
        "delete", "remove", "post", "send", "share", "buy", "pay", "order", "confirm", "log out", "logout", "sign out", "uninstall",
        "report", "block", "unfollow", "follow", "call", "dial", "install", "subscribe", "donate", "submit", "clear", "reset", "erase",
        "factory", "publish", "upload", "book", "cart", "checkout", "cancel", "stop", "record", "live", "create", "camera", "sell", "wallet", "+"
    )

    private val SKIP_PKG = listOf(
        "bank", "pay", "wallet", "upi", "paytm", "phonepe", "gpay", "finance", "credit", "loan", "insurance", "com.android.settings",
        "com.zyro", "packageinstaller", "com.android.vending", "systemui"
    )

    private val PHRASES = listOf(
        "app seekho", "app ko seekho", "learn this app", "explore this app", "explore the app", "app samjho", "app ko samjho", "app explore",
        "ऐप सीखो", "ऐप को सीखो", "इस ऐप को सीखो", "ऐप समझो", "इस ऐप को समझो", "ऐप एक्सप्लोर", "एप सीखो", "एप को सीखो"
    )

    private val STOP = setOf(
        "app", "ko", "seekho", "samjho", "learn", "explore", "this", "the", "is", "iss", "ye", "yeh", "apna", "zyro", "jarvis", "please",
        "kar", "karo", "do", "de", "ऐप", "एप", "को", "सीखो", "समझो", "इस", "ये", "करो", "एक्सप्लोर", "तुम"
    )

    private fun dir(ctx: Context) = File(ctx.filesDir, "appmap")

    private fun pause(ms: Long) {
        try {
            Thread.sleep(ms)
        } catch (e: InterruptedException) {
            // ignore
        }
    }

    private fun parse(text: String): List<E> {
        val out = ArrayList<E>()
        for (line in text.lines()) {
            val m = LINE.find(line.trim()) ?: continue
            out.add(E(m.groupValues[1], m.groupValues[3].toInt(), m.groupValues[4].toInt()))
        }
        return out
    }

    private fun pkgOf(text: String): String {
        val first = text.lineSequence().firstOrNull() ?: return ""
        if (!first.startsWith("App: ")) return ""
        return first.removePrefix("App: ").trim().split(" ").firstOrNull() ?: ""
    }

    private fun danger(label: String): Boolean {
        val l = label.lowercase()
        return DANGER.any { l.contains(it) }
    }

    private fun appLabel(ctx: Context, pkg: String): String = try {
        val pm = ctx.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    } catch (e: Exception) {
        pkg
    }

    /** What Zyro learned about this app, for the agent's prompt, or "" when it has not explored it. */
    fun hint(pkg: String): String {
        val ctx = appCtx ?: return ""
        if (pkg.isEmpty()) return ""
        return try {
            val f = File(dir(ctx), "$pkg.json")
            if (!f.exists()) return ""
            val j = JSONObject(f.readText())
            val arr = j.optJSONArray("screens") ?: return ""
            val sb = StringBuilder("LEARNED MAP OF " + j.optString("label", pkg) + " (Zyro explored it before; use it to go straight to the right place instead of searching): ")
            for (i in 0 until arr.length()) {
                val s = arr.getJSONObject(i)
                sb.append(s.optString("via")).append(" shows: ")
                val ls = s.optJSONArray("labels")
                if (ls != null) {
                    val n = minOf(ls.length(), 22)
                    for (k in 0 until n) {
                        sb.append(ls.getString(k))
                        if (k < n - 1) sb.append(", ")
                    }
                }
                sb.append(". ")
            }
            sb.toString().take(2200)
        } catch (e: Exception) {
            ""
        }
    }

    /** Spoken reply, or null when this is not an "explore this app" command. */
    fun run(ctx: Context, hands: Hands, jl: String): String? {
        if (PHRASES.none { jl.contains(it) }) return null
        if (busy) return "मैं अभी एक ऐप सीख रहा हूँ, थोड़ा रुको"
        busy = true
        try {
            val tokens = jl.split(Regex("[\\s,.!?\u0964]+")).filter { it.isNotEmpty() }
            val name = tokens.filter { it !in STOP }.joinToString(" ")
            if (name.length >= 3) {
                hands.openApp(name)
                pause(1800)
            }
            val dm = ctx.resources.displayMetrics
            val h = dm.heightPixels
            val t0 = System.currentTimeMillis()
            fun over() = System.currentTimeMillis() - t0 > 100_000L || Thread.currentThread().isInterrupted

            val first = hands.readScreen()
            val pkg = pkgOf(first)
            if (pkg.isEmpty() || SKIP_PKG.any { pkg.contains(it) }) return "इस ऐप को मैं नहीं सीखूँगा: बैंक, पेमेंट, सेटिंग्स या खुद Zyro"
            val label = appLabel(ctx, pkg)
            val screens = JSONArray()

            fun record(via: String, els: List<E>) {
                val labels = els.map { it.label.trim() }.filter { it.isNotEmpty() && it.length <= 40 }.distinct().take(30)
                if (labels.size < 2 || screens.length() >= 40) return
                screens.put(JSONObject().put("via", via).put("labels", JSONArray(labels)))
            }

            fun sig(els: List<E>) = els.take(10).joinToString("|") { it.label }

            fun tapAndRead(x: Int, y: Int, before: String): String {
                hands.tap(x, y)
                val end = System.currentTimeMillis() + 1600
                var text = hands.readScreen()
                while (System.currentTimeMillis() < end) {
                    pause(120)
                    text = hands.readScreen()
                    if (sig(parse(text)) != before) break
                }
                pause(250)
                return hands.readScreen()
            }

            val base = parse(first)
            record("The start screen", base)

            // 1) every bottom tab: open it, read it, scroll once
            val tabs = base.filter { it.y > h * 0.85 && it.y < h * 0.98 && it.label.isNotBlank() && it.label.length <= 25 && !danger(it.label) }
                .sortedBy { it.x }.distinctBy { it.label.lowercase() }.take(6)
            var last = first
            for (t in tabs) {
                if (over()) break
                val text = tapAndRead(t.x, t.y, sig(parse(last)))
                if (pkgOf(text) != pkg) {
                    hands.press("back")
                    pause(600)
                    continue
                }
                last = text
                record("Tab '" + t.label.take(30) + "'", parse(text))
                hands.scroll(true)
                pause(500)
                record("Tab '" + t.label.take(30) + "' scrolled down", parse(hands.readScreen()))
                hands.scroll(false)
                pause(300)
            }

            // 2) a few top-bar icons of the screen we are on (menus show where things are); then back
            val topEls = parse(hands.readScreen()).filter { it.y < h * 0.14 && it.label.isNotBlank() && it.label.length <= 30 && !danger(it.label) }
                .distinctBy { it.label.lowercase() }.take(4)
            for (t in topEls) {
                if (over()) break
                val cur = hands.readScreen()
                val text = tapAndRead(t.x, t.y, sig(parse(cur)))
                if (pkgOf(text) != pkg) {
                    hands.press("back")
                    pause(600)
                    continue
                }
                if (sig(parse(text)) != sig(parse(cur))) {
                    record("Top button '" + t.label.take(30) + "'", parse(text))
                    hands.press("back")
                    pause(700)
                    if (pkgOf(hands.readScreen()) != pkg) {
                        hands.openApp(label)
                        pause(1500)
                    }
                }
            }

            if (screens.length() == 0) return "इस ऐप में मुझे कुछ सीखने लायक नहीं मिला। शायद ऐप की स्क्रीन पढ़ी नहीं जा रही"
            val d = dir(ctx)
            d.mkdirs()
            File(d, "$pkg.json").writeText(
                JSONObject().put("pkg", pkg).put("label", label).put("learned", System.currentTimeMillis()).put("screens", screens).toString()
            )
            return label + " सीख लिया: " + screens.length() + " स्क्रीन याद कर लीं। अब मैं इसमें सीधे सही जगह जाऊँगा"
        } finally {
            busy = false
        }
    }
}
