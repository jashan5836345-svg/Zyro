package com.zyro.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.telephony.SmsManager
import android.widget.Toast
import java.util.concurrent.Executors

/**
 * Keeps Zyro alive and listening when the app is minimised or the screen is off.
 * Start it once; it keeps running (with a small notification) until you press Stop.
 */
class ListenService : Service() {

    companion object {
        private const val CHANNEL = "micro_listen"
        private const val NOTIF_ID = 77
        const val ACTION_STOP = "com.zyro.app.STOP"
        const val ACTION_FIND = "com.zyro.app.FIND"
        const val ACTION_FIND_STOP = "com.zyro.app.FIND_STOP"

        fun start(ctx: Context) {
            ctx.startForegroundService(Intent(ctx, ListenService::class.java))
        }

        fun stop(ctx: Context) {
            ctx.stopService(Intent(ctx, ListenService::class.java))
        }
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val ioPool = Executors.newSingleThreadExecutor { r ->
        Thread(r, "zyro-listen-io").apply { isDaemon = true }
    }
    private val findStopRunnable = Runnable {
        FindMe.stop(this)
        if (!Assistant.get(this).active) stopSelf()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_FIND_STOP -> {
                mainHandler.removeCallbacks(findStopRunnable)
                FindMe.stop(this)
                if (!Assistant.get(this).active) stopSelf()
                return START_NOT_STICKY
            }

            ACTION_FIND -> {
                try {
                    goForeground()
                } catch (_: Exception) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                FindMe.ring(this)
                val to = intent.getStringExtra("to")
                if (!to.isNullOrBlank()) {
                    val app = applicationContext
                    ioPool.execute {
                        try {
                            val loc = Safety.fresh(app)
                            val text = "Zyro: your phone is ringing now. " +
                                if (loc != null) "Location: " + Safety.link(loc) else "Location not found yet."
                            val sm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                app.getSystemService(SmsManager::class.java)
                            } else {
                                @Suppress("DEPRECATION")
                                SmsManager.getDefault()
                            }
                            sm?.sendMultipartTextMessage(to, null, sm.divideMessage(text), null, null)
                        } catch (_: Exception) {
                            // the ringing is the important part
                        }
                    }
                }
                mainHandler.removeCallbacks(findStopRunnable)
                mainHandler.postDelayed(findStopRunnable, 90_000L)
                return START_NOT_STICKY
            }

            ACTION_STOP -> {
                mainHandler.removeCallbacks(findStopRunnable)
                Live.stop()
                Assistant.get(this).stopConversation()
                stopSelf()
                return START_NOT_STICKY
            }
        }

        try {
            goForeground()
        } catch (_: Exception) {
            stopSelf()
            return START_NOT_STICKY
        }

        val assistant = Assistant.get(this)
        if (Prefs.liveOnly) {
            val res = Live.start(this, assistant.hands, 0L)
            if (!res.startsWith("ठीक है")) {
                mainHandler.post {
                    Toast.makeText(applicationContext, res, Toast.LENGTH_LONG).show()
                }
                stopSelf()
            }
        } else {
            assistant.startConversation()
        }
        return START_NOT_STICKY
    }

    private fun goForeground() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Zyro listening", NotificationManager.IMPORTANCE_LOW)
        )
        val stopIntent = PendingIntent.getService(
            this, 1,
            Intent(this, ListenService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val openIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        @Suppress("DEPRECATION")
        val notif = Notification.Builder(this, CHANNEL)
            .setContentTitle("Zyro is live")
            .setContentText("Just talk. Tap Stop to end.")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_media_pause, "Stop", stopIntent)
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            val cam = Build.VERSION.SDK_INT >= 30 &&
                checkSelfPermission(android.Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
            val serviceType = ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or
                (if (cam) ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA else 0)
            startForeground(NOTIF_ID, notif, serviceType)
        } else {
            startForeground(NOTIF_ID, notif)
        }
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(findStopRunnable)
        ioPool.shutdownNow()
        val assistant = Assistant.get(this)
        if (assistant.active) assistant.stopConversation()
        super.onDestroy()
    }
}