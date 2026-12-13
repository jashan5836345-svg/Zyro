package com.zyro.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import java.util.concurrent.CopyOnWriteArrayList

class Assistant private constructor(private val ctx: Context) {

    interface Listener {
        fun onNote(text: String)
        fun onAnnounce(text: String)
        fun onLiveChanged(active: Boolean)
        fun onLiveLevel(level: Float, state: Int)
    }

    private val main = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArrayList<Listener>()

    val hands: Hands by lazy { Hands(ctx.applicationContext) }

    @Volatile var isLiveActive = false
        private set

    @Volatile var active = false
        private set

    @Volatile var mode = 0
        private set

    @Volatile var level = 0f
        private set

    @Volatile var status = "Ready"
        private set

    val transcript = StringBuilder()

    var onChange: (() -> Unit)? = null

    fun logText(): String = transcript.toString()

    fun addListener(l: Listener) {
        listeners.add(l)
    }

    fun removeListener(l: Listener) {
        listeners.remove(l)
    }

    private fun notifyChanged() {
        main.post { onChange?.invoke() }
    }

    fun note(text: String) {
        if (text.isBlank()) return
        synchronized(transcript) {
            if (transcript.isNotEmpty()) transcript.append("\n")
            transcript.append(text)
        }
        main.post {
            listeners.forEach { it.onNote(text) }
            onChange?.invoke()
        }
    }

    fun announce(text: String) {
        if (text.isBlank()) return
        synchronized(transcript) {
            if (transcript.isNotEmpty()) transcript.append("\n")
            transcript.append("Zyro: ").append(text)
        }
        main.post {
            listeners.forEach { it.onAnnounce(text) }
            onChange?.invoke()
        }
    }

    fun describePhoto(base64Image: String) {
        if (base64Image.isBlank()) return
        Thread {
            val reply = try {
                Brain.quickText(
                    "इस फ़ोटो को देखकर हिंदी या Hinglish में 1-2 छोटे वाक्यों में बताओ कि इसमें क्या दिख रहा है। (Image base64 length: ${base64Image.length})",
                    250,
                    20000L,
                    false
                )
            } catch (_: Exception) {
                null
            }
            announce(reply?.takeIf { it.isNotBlank() } ?: "फ़ोटो मिल गई, लेकिन अभी इसका विवरण नहीं पढ़ पाया।")
        }.start()
    }

    fun setLive(activeState: Boolean) {
        isLiveActive = activeState
        active = activeState || Live.active
        mode = if (activeState) 2 else 0
        status = if (activeState) "Live" else "Ready"
        main.post {
            listeners.forEach { it.onLiveChanged(activeState) }
            onChange?.invoke()
        }
    }

    fun liveLevel(lvl: Float, state: Int) {
        level = lvl
        mode = state
        main.post {
            listeners.forEach { it.onLiveLevel(lvl, state) }
            onChange?.invoke()
        }
    }

    fun startConversation() {
        active = true
        mode = 1
        status = "Listening"
        if (!Live.active) {
            Live.start(ctx, hands, 0L)
        }
        notifyChanged()
    }

    fun stopConversation() {
        active = false
        isLiveActive = false
        mode = 0
        level = 0f
        status = "Stopped"
        try { Live.stop() } catch (_: Exception) {}
        notifyChanged()
    }

    fun cancel() {
        stopConversation()
    }

    companion object {
        @Volatile
        private var instance: Assistant? = null

        fun get(ctx: Context): Assistant {
            init(ctx)
            return instance!!
        }

        fun init(ctx: Context) {
            if (instance == null) {
                synchronized(this) {
                    if (instance == null) {
                        instance = Assistant(ctx.applicationContext)
                    }
                }
            }
        }
    }
}