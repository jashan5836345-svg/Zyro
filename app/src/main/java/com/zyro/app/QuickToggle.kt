package com.zyro.app

import android.accessibilityservice.AccessibilityService
import android.app.NotificationManager
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.res.Configuration
import android.location.LocationManager
import android.net.wifi.WifiManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings

/**
 * Turns phone features on or off like a person would: opens the Quick Settings panel, taps the tile, checks the
 * result and closes the panel. Android does not let an app flip Wi-Fi, Bluetooth and similar switches directly, so
 * this uses the accessibility service. It reads the real state first (nothing is tapped if it is already right) and
 * checks it again afterwards. If anything is unclear it returns null and the old route (open the Settings page) runs.
 */
object QuickToggle {

    private class F(val id: String, val keys: List<String>, val tiles: List<String>, val name: String)

    private class E(val label: String, val x: Int, val y: Int)

    private val FEATURES = listOf(
        F("wifi", listOf("wifi", "wi-fi", "वाईफाई", "वाई-फाई", "वाई फाई"), listOf("wi-fi", "wifi", "wlan", "internet"), "वाई-फाई"),
        F("bluetooth", listOf("bluetooth", "ब्लूटूथ", "ब्लू टूथ"), listOf("bluetooth"), "ब्लूटूथ"),
        F("location", listOf("location", "लोकेशन", "gps", "जीपीएस"), listOf("location", "gps"), "लोकेशन"),
        F("airplane", listOf("airplane", "flight mode", "एयरप्लेन", "फ्लाइट मोड"), listOf("airplane", "flight mode", "aeroplane"), "एयरप्लेन मोड"),
        F("hotspot", listOf("hotspot", "हॉटस्पॉट"), listOf("hotspot", "tethering"), "हॉटस्पॉट"),
        F("dnd", listOf("do not disturb", "dnd", "डू नॉट डिस्टर्ब"), listOf("do not disturb", "dnd"), "डू नॉट डिस्टर्ब"),
        F("rotate", listOf("auto rotate", "autorotate", "auto-rotate", "ऑटो रोटेट"), listOf("auto-rotate", "auto rotate", "rotation", "portrait", "landscape"), "ऑटो रोटेट"),
        F("saver", listOf("battery saver", "power saving", "बैटरी सेवर", "पावर सेविंग"), listOf("battery saver", "power saving", "power saver"), "बैटरी सेवर"),
        F("dark", listOf("dark mode", "dark theme", "डार्क मोड", "डार्क थीम"), listOf("dark theme", "dark mode"), "डार्क मोड"),
        F("data", listOf("mobile data", "मोबाइल डेटा", "cellular data"), listOf("mobile data", "cellular data"), "मोबाइल डेटा")
    )

    private val ON_WORDS = setOf("on", "chalu", "चालू", "start", "enable", "चला", "लगा", "ऑन", "चालु")
    private val OFF_WORDS = setOf("off", "band", "बंद", "बन्द", "disable", "bujha", "बुझा", "हटा", "ऑफ", "ऑफ़")

    private val LINE = Regex("^- (?:\"(.*)\"|\\(no label\\))(?: \\[([a-z,]+)\\])? @(\\d+),(\\d+)\$")

    private fun pause(ms: Long) {
        try {
            Thread.sleep(ms)
        } catch (e: InterruptedException) {
            // ignore
        }
    }

    private fun screen(hands: Hands): List<E> {
        val out = ArrayList<E>()
        for (line in hands.readScreen().lines()) {
            val m = LINE.find(line.trim()) ?: continue
            out.add(E(m.groupValues[1], m.groupValues[3].toInt(), m.groupValues[4].toInt()))
        }
        return out
    }

    /** The real on/off state from the system, or null when it cannot be read. */
    private fun state(ctx: Context, id: String): Boolean? = try {
        when (id) {
            "wifi" -> (ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager).isWifiEnabled
            "bluetooth" -> BluetoothAdapter.getDefaultAdapter()?.isEnabled
            "location" -> if (Build.VERSION.SDK_INT >= 28) (ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager).isLocationEnabled else null
            "airplane" -> Settings.Global.getInt(ctx.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1
            "dnd" -> (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
            "rotate" -> Settings.System.getInt(ctx.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
            "saver" -> (ctx.getSystemService(Context.POWER_SERVICE) as PowerManager).isPowerSaveMode
            "dark" -> (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            else -> null
        }
    } catch (e: Throwable) {
        null
    }

    /** On or off as written on the tile ("Wi-Fi, On"), or null. */
    private fun tileState(label: String): Boolean? {
        val l = label.lowercase()
        val on = Regex("(^|[ ,.:])on($|[ ,.:])").containsMatchIn(l)
        val off = Regex("(^|[ ,.:])off($|[ ,.:])").containsMatchIn(l)
        return when {
            on && !off -> true
            off && !on -> false
            else -> null
        }
    }

    private fun findTile(hands: Hands, f: F, ms: Long): E? {
        val end = System.currentTimeMillis() + ms
        while (true) {
            val el = screen(hands).firstOrNull { e -> val l = e.label.lowercase().trim(); f.tiles.any { l.startsWith(it) } }
            if (el != null) return el
            if (System.currentTimeMillis() >= end) return null
            pause(150)
        }
    }

    /** Spoken reply, or null when this is not a simple "<feature> on / off" command (then the old route runs). */
    fun run(hands: Hands, jl: String): String? {
        if (jl.contains("settings") || jl.contains("setting") || jl.contains("सेटिंग")) return null
        val f = FEATURES.firstOrNull { ft -> ft.keys.any { jl.contains(it) } } ?: return null
        val tokens = jl.split(Regex("[\\s,.!?\u0964]+"))
        val off = tokens.any { it in OFF_WORDS }
        val on = !off && tokens.any { it in ON_WORDS }
        if (!on && !off) return null
        val want = on
        val ctx = hands.appContext
        val svc = hands.service ?: return null
        val before = state(ctx, f.id)
        if (before != null && before == want) return f.name + (if (want) " पहले से चालू है" else " पहले से बंद है")

        svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS)
        val tile = findTile(hands, f, 3500)
        if (tile == null) {
            svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
            return null
        }
        val tileBefore = tileState(tile.label)
        if (before == null && tileBefore != null && tileBefore == want) {
            svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
            return f.name + (if (want) " पहले से चालू है" else " पहले से बंद है")
        }
        hands.tap(tile.x, tile.y)

        // check the result: the system state when it can be read, otherwise what the tile says now
        var ok = false
        val end = System.currentTimeMillis() + 3000
        while (System.currentTimeMillis() < end) {
            pause(250)
            val now = state(ctx, f.id)
            if (now != null) {
                if (now == want) {
                    ok = true
                    break
                }
            } else {
                val t2 = findTile(hands, f, 400)
                val s = if (t2 != null) tileState(t2.label) else null
                if (s != null && s == want) {
                    ok = true
                    break
                }
            }
        }
        pause(300)
        svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        return if (ok) f.name + (if (want) " चालू कर दिया" else " बंद कर दिया")
        else f.name + " का टाइल दबाया, पर बदला नहीं। एक बार स्क्रीन देख लो"
    }
}
