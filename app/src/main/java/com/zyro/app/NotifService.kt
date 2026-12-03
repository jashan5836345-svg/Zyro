package com.zyro.app

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/** Keeps the latest notifications in memory (never saved or sent anywhere) so Zyro can read them out. */
class NotifService : NotificationListenerService() {

    class LastMsg(
        val pkg: String,
        val app: String,
        val title: String,
        val text: String,
        val action: Notification.Action?,
        val at: Long
    )

    companion object {
        @Volatile var last: LastMsg? = null
        val recent = ArrayList<String>()

        /** One notification kept in memory for "kisi ka message aaya?" (24 h, 80 items, never saved or sent anywhere). */
        class Item(
            val pkg: String,
            val app: String,
            val who: String,
            val text: String,
            val at: Long,
            val chat: Boolean
        )

        val log = ArrayList<Item>()
        private val MSG_APPS = setOf(
            "com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger", "com.facebook.orca",
            "com.google.android.apps.messaging", "com.android.mms", "com.samsung.android.messaging"
        )
    }

    override fun onCreate() {
        super.onCreate()
        try {
            Prefs.init(applicationContext)
        } catch (_: Exception) {
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        try {
            Prefs.init(applicationContext)
        } catch (_: Exception) {
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val s = sbn ?: return
        if (s.packageName == packageName) return
        val n = s.notification ?: return
        if (n.flags and Notification.FLAG_ONGOING_EVENT != 0) return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val e = n.extras ?: return

        val title = e.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim() ?: ""
        val rawText = e.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim() ?: ""
        val bigText = e.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim() ?: ""
        val text = if (bigText.length > rawText.length) bigText else rawText
        if (title.isBlank() && text.isBlank()) return

        val app = try {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(s.packageName, 0)).toString()
        } catch (_: Exception) {
            s.packageName
        }

        try {
            Pro.onNotification(app, title, text)
        } catch (_: Exception) {
            /* rules are optional */
        }

        val isChat = n.category == Notification.CATEGORY_MESSAGE || s.packageName in MSG_APPS
        if ((Prefs.readAloud || Gestures.pocketActive()) && isChat) {
            val say = (if (title.isBlank()) "$app पर नया मैसेज: $text" else "$app पर $title: $text").take(170)
            try {
                Assistant.get(applicationContext).announce(say)
            } catch (_: Exception) {
            }
        }

        if (isChat) {
            try {
                Wow.onNotification(applicationContext, title, text)
            } catch (_: Exception) {
            }
            val act = n.actions?.firstOrNull { action ->
                val ri = action.remoteInputs
                ri != null && ri.isNotEmpty()
            }
            if (act != null) {
                val now = System.currentTimeMillis()
                last = LastMsg(s.packageName, app, title, text, act, now)
                try {
                    Genius.onMessage(applicationContext, s.packageName, title, text, act)
                } catch (_: Exception) {
                }
            }
        }

        val now = System.currentTimeMillis()
        val cut = now - 24 * 3600_000L
        synchronized(log) {
            val dup = log.lastOrNull()?.let {
                it.pkg == s.packageName && it.who == title && it.text == text && (now - it.at) < 4000L
            } ?: false
            if (!dup) {
                log.add(Item(s.packageName, app, title, text, now, isChat))
            }
            log.removeAll { it.at < cut }
            while (log.size > 80) log.removeAt(0)
        }
        synchronized(recent) {
            val line = "$app: $title $text".trim()
            if (recent.lastOrNull() != line) {
                recent.add(line)
            }
            while (recent.size > 20) recent.removeAt(0)
        }
    }
}