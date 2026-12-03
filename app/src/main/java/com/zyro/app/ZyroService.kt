package com.zyro.app

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent

/**
 * Gives the AI friend its "hands": permission to see the screen, tap, type and scroll.
 * All the thinking and talking lives in [Assistant]; this service only connects it
 * to the accessibility system.
 */
class ZyroService : AccessibilityService() {

    companion object {
        @Volatile var instance: ZyroService? = null
            private set

        @Volatile var lastEventAt: Long = 0L
            private set

        val isConnected: Boolean
            get() = instance != null
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        attachToAssistant()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        lastEventAt = System.currentTimeMillis()
        if (Teach.recording) {
            try {
                Teach.onEvent(event)
            } catch (_: Exception) {
                // Keep accessibility stream resilient if a recording hook fails
            }
        }
    }

    override fun onInterrupt() {
        // Re-ensure service reference stays synced when interrupted by system
        if (instance === this) {
            attachToAssistant()
        }
    }

    override fun onUnbind(intent: Intent?): Boolean {
        detach()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        detach()
        super.onDestroy()
    }

    private fun attachToAssistant() {
        try {
            Assistant.get(this).hands.service = this
        } catch (_: Exception) {
            // Assistant may initialize later during early boot
        }
    }

    private fun detach() {
        if (instance === this) {
            instance = null
        }
        try {
            val assistant = Assistant.get(this)
            if (assistant.hands.service === this) {
                assistant.hands.service = null
            }
        } catch (_: Exception) {
            // Ignore cleanup errors during teardown
        }
    }
}