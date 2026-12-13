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

    @Volatile var isLiveActive = false
        private set

    fun addListener(l: Listener) {
        listeners.add(l)
    }

    fun removeListener(l: Listener) {
        listeners.remove(l)
    }

    fun note(text: String) {
        if (text.isBlank()) return
        main.post { listeners.forEach { it.onNote(text) } }
    }

    fun announce(text: String) {
        if (text.isBlank()) return
        main.post { listeners.forEach { it.onAnnounce(text) } }
    }

    fun setLive(active: Boolean) {
        isLiveActive = active
        main.post { listeners.forEach { it.onLiveChanged(active) } }
    }

    fun liveLevel(level: Float, state: Int) {
        main.post { listeners.forEach { it.onLiveLevel(level, state) } }
    }

    fun cancel() {
        try { Live.stop() } catch (_: Exception) {}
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