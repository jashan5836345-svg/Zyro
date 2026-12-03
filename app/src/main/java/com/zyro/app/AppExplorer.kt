package com.zyro.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

object AppExplorer {

    private data class Element(val label: String, val x: Int, val y: Int)

    private val LINE_REGEX = Regex("^- (?:\"(.*)\"|\\(no label\\))(?: \\[([a-z,]+)\\])? @(\\d+),(\\d+)\$")

    @Volatile private var appCtx: Context? = null
    private val busy = AtomicBoolean(false)

    fun attach(ctx: Context) {
        appCtx = ctx.applicationContext
    }

    private val DANGER_KEYWORDS = listOf(
        "delete", "remove", "post", "send", "share", "buy", "pay", "order", "confirm",
        "log out", "logout", "sign out", "uninstall", "report", "block", "unfollow",
        "follow", "call", "dial", "install", "subscribe", "donate", "submit", "clear",
        "reset", "erase", "factory", "publish", "upload", "book", "cart", "checkout",
        "cancel", "stop", "record", "live", "create", "camera", "sell", "wallet", "+"
    )

    private val SKIP_PACKAGES = listOf(
        "bank", "pay", "wallet", "upi", "paytm", "phonepe", "gpay", "finance",
        "credit", "loan", "insurance", "com.android.settings", "com.zyro",
        "packageinstaller", "com.android.vending", "systemui"
    )

    private val TRIGGER_PHRASES = listOf(
        "app seekho", "app ko seekho", "learn this app", "explore this app",
        "explore the app", "app samjho", "app ko samjho", "app explore"
    )

    private val STOP_WORDS = setOf(
        "app", "ko", "seekho", "samjho", "learn", "explore", "this", "the",
        "is", "iss", "ye", "yeh", "apna", "zyro", "jarvis", "please",
        "kar", "karo", "do", "de", "kar", "tum"
    )

    private fun mapDir(ctx: Context) = File(ctx.filesDir, "appmap")

    private fun pause(ms: Long) {
        try {
            Thread.sleep(ms)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        }
    }

    private fun parse(text: String): List<Element> {
        val out = ArrayList<Element>()
        for (line in text.lines()) {
            val match = LINE_REGEX.find(line.trim()) ?: continue
            val x = match.groupValues[3].toIntOrNull() ?: continue
            val y = match.groupValues[4].toIntOrNull() ?: continue
            out.add(Element(match.groupValues[1], x, y))
        }
        return out
    }

    private fun pkgOf(text: String): String {
        val first = text.lineSequence().firstOrNull() ?: return ""
        if (!first.startsWith("App: ")) return ""
        return first.removePrefix("App: ").trim().split(" ").firstOrNull() ?: ""
    }

    private fun isRisky(label: String): Boolean {
        val lower = label.lowercase(Locale.ROOT)
        return DANGER_KEYWORDS.any { lower.contains(it) }
    }

    private fun appLabel(ctx: Context, pkg: String): String = try {
        val pm = ctx.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    } catch (_: Exception) {
        pkg
    }

    fun hint(pkg: String): String {
        val ctx = appCtx ?: return ""
        if (pkg.isEmpty()) return ""
        return try {
            val file = File(mapDir(ctx), "$pkg.json")
            if (!file.exists()) return ""
            val root = JSONObject(file.readText())
            val screens = root.optJSONArray("screens") ?: return ""
            val sb = StringBuilder(
                "LEARNED MAP OF " + root.optString("label", pkg) +
                    " (use this map to navigate directly when relevant): "
            )
            for (i in 0 until screens.length()) {
                val screen = screens.optJSONObject(i) ?: continue
                sb.append(screen.optString("via")).append(" shows: ")
                val labels = screen.optJSONArray("labels")
                if (labels != null) {
                    val count = minOf(labels.length(), 22)
                    for (k in 0 until count) {
                        sb.append(labels.optString(k))
                        if (k < count - 1) sb.append(", ")
                    }
                }
                sb.append(". ")
            }
            sb.toString().take(2200)
        } catch (_: Exception) {
            ""
        }
    }

    fun run(ctx: Context, hands: Hands, jl: String): String? {
        if (TRIGGER_PHRASES.none { jl.contains(it) }) return null
        if (!busy.compareAndSet(false, true)) return "मैं अभी एक ऐप सीख रहा हूँ, थोड़ा रुको"
        try {
            val tokens = jl.split(Regex("[\\s,.!?\u0964]+")).filter { it.isNotEmpty() }
            val targetName = tokens.filter { it !in STOP_WORDS }.joinToString(" ")
            if (targetName.length >= 3) {
                hands.openApp(targetName)
                pause(1800)
            }
            val dm = ctx.resources.displayMetrics
            val height = dm.heightPixels
            val startTime = System.currentTimeMillis()
            fun isTimedOut() = System.currentTimeMillis() - startTime > 100_000L || Thread.currentThread().isInterrupted

            val initialScreen = hands.readScreen()
            val pkg = pkgOf(initialScreen)
            if (pkg.isEmpty() || SKIP_PACKAGES.any { pkg.contains(it) }) {
                return "इस ऐप को मैं नहीं सीखूँगा: बैंक, पेमेंट, सेटिंग्स या खुद Zyro"
            }
            val label = appLabel(ctx, pkg)
            val screens = JSONArray()

            fun record(via: String, elements: List<Element>) {
                val labels = elements.map { it.label.trim() }
                    .filter { it.isNotEmpty() && it.length <= 40 }
                    .distinct()
                    .take(30)
                if (labels.size < 2 || screens.length() >= 40) return
                screens.put(JSONObject().put("via", via).put("labels", JSONArray(labels)))
            }

            fun signature(elements: List<Element>) = elements.take(10).joinToString("|") { it.label }

            fun tapAndRead(x: Int, y: Int, beforeSig: String): String {
                hands.tap(x, y)
                val deadline = System.currentTimeMillis() + 1600
                var current = hands.readScreen()
                while (System.currentTimeMillis() < deadline && !Thread.currentThread().isInterrupted) {
                    pause(120)
                    current = hands.readScreen()
                    if (signature(parse(current)) != beforeSig) break
                }
                pause(250)
                return hands.readScreen()
            }

            val baseElements = parse(initialScreen)
            record("Start screen", baseElements)

            val tabs = baseElements
                .filter {
                    it.y > height * 0.85 &&
                        it.y < height * 0.98 &&
                        it.label.isNotBlank() &&
                        it.label.length <= 25 &&
                        !isRisky(it.label)
                }
                .sortedBy { it.x }
                .distinctBy { it.label.lowercase(Locale.ROOT) }
                .take(6)

            var lastScreen = initialScreen
            for (tab in tabs) {
                if (isTimedOut()) break
                val nextScreen = tapAndRead(tab.x, tab.y, signature(parse(lastScreen)))
                if (pkgOf(nextScreen) != pkg) {
                    hands.press("back")
                    pause(600)
                    continue
                }
                lastScreen = nextScreen
                val tabName = tab.label.take(30)
                record("Tab '$tabName'", parse(nextScreen))
                hands.scroll(true)
                pause(500)
                record("Tab '$tabName' scrolled down", parse(hands.readScreen()))
                hands.scroll(false)
                pause(300)
            }

            val topElements = parse(hands.readScreen())
                .filter {
                    it.y < height * 0.14 &&
                        it.label.isNotBlank() &&
                        it.label.length <= 30 &&
                        !isRisky(it.label)
                }
                .distinctBy { it.label.lowercase(Locale.ROOT) }
                .take(4)

            for (top in topElements) {
                if (isTimedOut()) break
                val currentScreen = hands.readScreen()
                val currentSig = signature(parse(currentScreen))
                val nextScreen = tapAndRead(top.x, top.y, currentSig)
                if (pkgOf(nextScreen) != pkg) {
                    hands.press("back")
                    pause(600)
                    continue
                }
                if (signature(parse(nextScreen)) != currentSig) {
                    record("Top button '${top.label.take(30)}'", parse(nextScreen))
                    hands.press("back")
                    pause(700)
                    if (pkgOf(hands.readScreen()) != pkg) {
                        hands.openApp(label)
                        pause(1500)
                    }
                }
            }

            if (screens.length() == 0) {
                return "इस ऐप में मुझे कुछ सीखने लायक नहीं मिला। शायद ऐप की स्क्रीन पढ़ी नहीं जा रही"
            }

            val dir = mapDir(ctx)
            dir.mkdirs()
            File(dir, "$pkg.json").writeText(
                JSONObject()
                    .put("pkg", pkg)
                    .put("label", label)
                    .put("learned", System.currentTimeMillis())
                    .put("screens", screens)
                    .toString()
            )
            return "$label सीख लिया: ${screens.length()} स्क्रीन याद कर लीं। अब मैं इसमें सीधे सही जगह जाऊँगा"
        } finally {
            busy.set(false)
        }
    }
}