package com.zyro.app

import android.os.SystemClock

/**
 * Settle.kt
 * Replaces fixed "sleep 900 ms after every tap" with "go on as soon as the screen has really changed and
 * stopped moving". A quiet screen now costs about 150-250 ms per step instead of 900 ms; an app launch goes on the
 * moment the app is on screen. ZyroService calls [mark] on every accessibility event.
 */
object Settle {
    @Volatile var lastEvent = 0L
    @Volatile private var seen = false

    fun mark() {
        lastEvent = SystemClock.uptimeMillis()
        seen = true
    }

    private fun nap(ms: Long) {
        try { Thread.sleep(ms) } catch (_: InterruptedException) { Thread.currentThread().interrupt() }
    }

    /** After a tap made at [t0] (uptimeMillis): wait for the first change (at most [firstMs]), then until quiet. */
    fun after(t0: Long, firstMs: Long = 380, quietMs: Long = 110, maxMs: Long = 1000) {
        if (!seen) { nap(600); return }
        val end = t0 + maxMs
        while (lastEvent < t0 && SystemClock.uptimeMillis() < t0 + firstMs) nap(20)
        while (SystemClock.uptimeMillis() < end && SystemClock.uptimeMillis() - lastEvent < quietMs) nap(20)
    }

    /** Drop-in for a fixed sleep after an action: a short head start, then until the screen is quiet. */
    fun quick(maxMs: Long = 700, minMs: Long = 90, quietMs: Long = 110) {
        if (!seen) { nap(maxOf(minMs, 450)); return }
        val t0 = SystemClock.uptimeMillis()
        nap(minMs)
        val end = t0 + maxMs
        while (SystemClock.uptimeMillis() < end && SystemClock.uptimeMillis() - lastEvent < quietMs) nap(20)
    }

    /** After launching an app: wait until one of [prefixes] is the package on screen, then until quiet. */
    fun foreground(h: Hands, vararg prefixes: String, maxMs: Long = 4500) {
        if (prefixes.isEmpty()) { quick(2500, 600); return }
        val t0 = SystemClock.uptimeMillis()
        while (SystemClock.uptimeMillis() - t0 < maxMs) {
            val p = try { h.service?.rootInActiveWindow?.packageName?.toString() ?: "" } catch (_: Exception) { "" }
            if (prefixes.any { p.startsWith(it) }) break
            nap(80)
        }
        quick(1200, 250)
    }
}
