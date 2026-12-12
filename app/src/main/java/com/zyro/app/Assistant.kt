package com.zyro.app

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.telephony.TelephonyManager
import java.util.Collections
import java.util.Locale
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * Ties everything together: listens (Hindi + English), runs instant commands or asks the
 * brain, speaks the answer, and keeps doing that again and again - even when the app is
 * minimised - until you press Stop (or say "stop listening").
 */
class Assistant private constructor(private val app: Context) {
    init {
        CrashLog.install(app)
        Doctor.onStart(app)
    }

    companion object {
        @Volatile private var inst: Assistant? = null
        fun get(ctx: Context): Assistant {
            val a = ctx.applicationContext
            Prefs.init(a)
            Tv.init(a)
            Extras.init(a)
            Comms.init(a)
            Daily.init(a)
            Jarvis.init(a)
            Pro.init(a)
            Smart.init(a)
            Plus.init(a)
            Safety.init(a)
            Life.init(a)
            Stark.init(a)
            Agent.init(a)
            Live.init(a)
            Genius.init(a)
            return inst ?: synchronized(this) { inst ?: Assistant(a).also { inst = it } }
        }

        private val OFF_PHRASES = listOf(
            "stop listening", "listening band", "sunna band", "सुनना बंद", "सुनना बन्द",
            "बंद हो जाओ", "बंद हो जा", "good night", "गुड नाइट", "turn off micro", "micro band", "माइक्रो बंद"
        )
    }

    object FaceDownNotes {
        private val items: MutableList<String> = Collections.synchronizedList(ArrayList())

        fun add(note: String) {
            val cleaned = note.trim()
            if (cleaned.isNotEmpty()) {
                synchronized(items) {
                    items.add(cleaned)
                    if (items.size > 50) items.removeAt(0)
                }
            }
        }

        fun clear() {
            synchronized(items) { items.clear() }
        }

        fun isNotEmpty(): Boolean = synchronized(items) { items.isNotEmpty() }

        val size: Int
            get() = synchronized(items) { items.size }

        fun take(n: Int): List<String> = synchronized(items) { items.take(n) }
    }

    val hands = Hands(app)
    val voice = Voice(app)
    private val main = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var failures = 0
    private var generation = 0
    private var wakeLock: PowerManager.WakeLock? = null
    private var awakeUntil = 0L
    private var bargeRec: SpeechRecognizer? = null

    @Volatile var active = false
        private set

    @Volatile var level = 0f
    @Volatile var mode = OrbView.IDLE
        private set

    val transcript = StringBuilder()
    var onChange: (() -> Unit)? = null
    var status = "Ready"
        private set

    fun note(line: String) {
        Doctor.soft(app, line)
        main.post { log(line) }
    }

    fun logText(): String {
        val crash = CrashLog.last(app)
        return transcript.toString() + if (crash.isNotBlank()) "\n\n===== LAST CRASH =====\n" + crash else ""
    }

    @Volatile var liveActive = false
    private var liveMood = -1
    private var liveMoodAt = 0L

    fun setLive(enabled: Boolean) {
        liveActive = enabled
        main.post {
            if (enabled) {
                state("Live...", OrbView.LISTEN)
            } else if (active) {
                state("Listening...", OrbView.LISTEN)
            } else {
                state("Ready", OrbView.IDLE)
            }
        }
    }

    fun describePhoto(base64Jpeg: String) {
        if (base64Jpeg.isBlank()) return
        Thread {
            val prompt = "Describe what you see in this photo briefly in natural Hinglish (1-3 short sentences) [base64_jpeg_len=${base64Jpeg.length}]."
            val ans = try {
                Brain.quickText(prompt, 220, 12_000L, false)
            } catch (_: Exception) {
                null
            } ?: "फ़ोटो मिल गई, लेकिन अभी इसे समझ नहीं पाया।"
            main.post {
                log("${Prefs.friendName}: $ans")
                announce(ans)
            }
        }.start()
    }

    fun liveLevel(l: Float, m: Int) {
        level = l.coerceIn(0f, 1f)
        val now = System.currentTimeMillis()
        if (m != liveMood && now - liveMoodAt > 250) {
            liveMood = m
            liveMoodAt = now
            main.post { if (liveActive) state("Live...", m) }
        }
    }

    private fun log(line: String) {
        if (line.startsWith("${Prefs.friendName}: ")) Safety.lastSpoken = line.removePrefix("${Prefs.friendName}: ")
        transcript.append(line).append("\n\n")
        if (transcript.length > 20000) transcript.delete(0, transcript.length - 15000)
        onChange?.invoke()
    }

    private fun state(s: String, m: Int) {
        status = s
        mode = m
        onChange?.invoke()
    }

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) {
            if (!active || mode != OrbView.LISTEN) return
            generation++
            recognizer?.cancel()
            val msg = if (Prefs.jarvisMode) "सर, बैटरी कम हो रही है। चार्जर लगा लीजिए।" else "अरे, बैटरी कम हो रही है, चार्जर लगा लो!"
            log("${Prefs.friendName}: $msg")
            state("Speaking...", OrbView.SPEAK)
            speakThenListen(msg)
        }
    }

    private var batteryRegistered = false
    private var phoneRegistered = false
    private var lastRingNumber = ""
    private var ringHandled = false

    private val phoneReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) {
            val st = i?.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
            if (st == TelephonyManager.EXTRA_STATE_OFFHOOK || st == TelephonyManager.EXTRA_STATE_IDLE) {
                ringHandled = false
                lastRingNumber = ""
                return
            }
            if (st != TelephonyManager.EXTRA_STATE_RINGING || ringHandled) return
            val n = i.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER) ?: ""
            if (n.isNotBlank()) lastRingNumber = n
            main.postDelayed({
                if (ringHandled || !active) return@postDelayed
                ringHandled = true
                if (try { Busy.onRing(app, lastRingNumber) } catch (e: Exception) { false }) return@postDelayed
                val msg = Comms.incomingCallText(lastRingNumber) ?: return@postDelayed
                generation++
                recognizer?.cancel()
                awakeUntil = System.currentTimeMillis() + 25_000
                log("${Prefs.friendName}: $msg")
                state("Speaking...", OrbView.SPEAK)
                speakThenListen(msg)
            }, 1200)
        }
    }

    private val habitTick = object : Runnable {
        override fun run() {
            if (!active) return
            try { Pro.tick() } catch (e: Exception) {}
            try { Plus.tick() } catch (e: Exception) {}
            try { Safety.tick() } catch (e: Exception) {}
            try { Life.tick() } catch (e: Exception) {}
            try { Stark.tick() } catch (e: Exception) {}
            try { Nudge.tick(app) } catch (e: Exception) {}
            try { Cal.tick(app) } catch (e: Exception) {}
            if (mode == OrbView.LISTEN) {
                val q = Comms.habitOffer()
                if (q != null) {
                    generation++
                    recognizer?.cancel()
                    awakeUntil = System.currentTimeMillis() + 25_000
                    log("${Prefs.friendName}: $q")
                    state("Speaking...", OrbView.SPEAK)
                    speakThenListen(q)
                }
            }
            main.postDelayed(this, 60_000)
        }
    }

    private val announceQueue = ConcurrentLinkedQueue<String>()

    fun announce(text: String) {
        if (liveActive && Live.say(text)) return
        if (!active) return
        if (mode == OrbView.LISTEN && !Gestures.quiet()) {
            val m = announceQueue.poll() ?: text
            generation++
            recognizer?.cancel()
            awakeUntil = System.currentTimeMillis() + 25_000
            log("${Prefs.friendName}: $m")
            state("Speaking...", OrbView.SPEAK)
            speakThenListen(m)
        } else {
            announceQueue.add(text)
            main.postDelayed({
                if (mode == OrbView.LISTEN) {
                    val m = announceQueue.poll()
                    if (m != null) announce(m)
                }
            }, 2000)
        }
    }

    private fun greetThenListen() {
        if (!Prefs.jarvisMode) { listen(); return }
        val g = try { Jarvis.greeting(app) } catch (e: Exception) { null }
        if (g == null) { listen(); return }
        log("${Prefs.friendName}: $g")
        state("Speaking...", OrbView.SPEAK)
        speakThenListen(g)
    }

    fun startConversation() {
        main.post {
            if (active) return@post
            if (!batteryRegistered) {
                try {
                    app.registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_LOW))
                    batteryRegistered = true
                } catch (e: Exception) {}
            }
            if (!phoneRegistered) {
                try {
                    app.registerReceiver(phoneReceiver, IntentFilter(TelephonyManager.ACTION_PHONE_STATE_CHANGED))
                    phoneRegistered = true
                } catch (e: Exception) {}
            }
            main.postDelayed(habitTick, 60_000)
            Gestures.onFaceDown = { FaceDownNotes.clear() }
            Gestures.onFlipUp = {
                main.post {
                    if (active && FaceDownNotes.isNotEmpty()) {
                        val n = FaceDownNotes.size
                        val sum = FaceDownNotes.take(3).joinToString(". ")
                        FaceDownNotes.clear()
                        announce(if (n == 1) "आपके पीछे एक मैसेज आया था। $sum" else "आपके पीछे $n मैसेज आए थे। $sum")
                    }
                }
            }
            Gestures.start(app, hands)
            Pro.start(app, hands)
            active = true
            failures = 0
            awakeUntil = System.currentTimeMillis() + 30_000
            acquireWake()
            greetThenListen()
            main.postDelayed(drainTick, 2000)
        }
    }

    fun stopConversation() {
        main.post {
            if (batteryRegistered) {
                try { app.unregisterReceiver(batteryReceiver) } catch (e: Exception) {}
                batteryRegistered = false
            }
            if (phoneRegistered) {
                try { app.unregisterReceiver(phoneReceiver) } catch (e: Exception) {}
                phoneRegistered = false
            }
            main.removeCallbacks(habitTick)
            main.removeCallbacks(drainTick)
            Gestures.stop()
            AirControl.stop()
            Live.stop()
            Agent.cancel()
            Pro.stop(app)
            active = false
            generation++
            recognizer?.cancel()
            recognizer?.destroy()
            recognizer = null
            stopBarge()
            voice.stop()
            releaseWake()
            state("Ready", OrbView.IDLE)
            ListenService.stop(app)
        }
    }

    private fun listen() {
        if (!active || liveActive || Prefs.liveOnly) return
        if (app.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            log("Please allow the microphone first.")
            stopConversation()
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(app)) {
            log("This phone has no speech recognition.")
            stopConversation()
            return
        }
        recognizer?.destroy()
        val r = SpeechRecognizer.createSpeechRecognizer(app)
        r.setRecognitionListener(listener)
        recognizer = r
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "hi-IN")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, app.packageName)
            putExtra("android.speech.extras.SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS", 900L)
            putExtra("android.speech.extras.SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS", 700L)
        }
        state("Listening...", OrbView.LISTEN)
        r.startListening(intent)
    }

    private fun relisten(delayMs: Long) {
        if (!active) return
        state("Listening...", OrbView.LISTEN)
        main.postDelayed({ if (active) listen() }, delayMs)
    }

    private var speechStart = 0L
    private var rmsSum = 0f
    private var rmsCount = 0
    private var savedVol = -1

    private val faceDownNotes = ArrayList<String>()

    private val listener = object : RecognitionListener {
        override fun onResults(results: Bundle?) {
            if (!active) return
            val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
            if (text.isNullOrBlank()) { relisten(300); return }
            failures = 0
            speechStart = 0L
            heard(text.trim())
        }

        override fun onError(error: Int) {
            if (!active) return
            when (error) {
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                    log("Please allow the microphone first.")
                    stopConversation()
                }
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                    failures = 0
                    relisten(250)
                }
                else -> {
                    failures++
                    relisten((600L * failures).coerceAtMost(4000L))
                }
            }
        }

        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {
            speechStart = System.currentTimeMillis()
            rmsSum = 0f
            rmsCount = 0
        }
        override fun onRmsChanged(rmsdB: Float) {
            level = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
            if (speechStart != 0L) {
                rmsSum += rmsdB
                rmsCount++
            }
        }
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onPartialResults(partialResults: Bundle?) {}
        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    private fun wakeWords(): List<String> {
        val base = mutableListOf(
            "zyro", "ziro", "zairo", "jairo", "zero", "ज़ाइरो", "ज़ाइरो", "ज़ायरो", "ज़ायरो", "ज़ीरो", "जीरो", "जाइरो", "सायरो", "sayro",
            "sairo", "zayro", "jyro", "jiro", "zyra", "सायरो", "जायरो"
        )
        val n = Prefs.friendName.trim().lowercase(Locale.getDefault())
        if (n.length >= 3 && n !in base) base.add(n)
        if (Prefs.jarvisMode) base.addAll(listOf("jarvis", "jarwis", "javis", "जार्विस", "जार्विश", "जारविस", "जर्विस"))
        return base
    }

    private fun translateTurn(text: String) {
        val gen = ++generation
        state("Thinking...", OrbView.THINK)
        Thread {
            val r = try { Pro.translate(text) } catch (e: Exception) { null }
            main.post {
                if (gen != generation) return@post
                if (r == null) {
                    log("${Prefs.friendName}: (अनुवाद नहीं हो पाया)")
                    awakeUntil = System.currentTimeMillis() + 60_000
                    relisten(200)
                    return@post
                }
                log("${Prefs.friendName}: ${r.second}")
                state("Speaking...", OrbView.SPEAK)
                voice.overrideLang = r.first
                voice.speak(r.second) {
                    voice.overrideLang = null
                    awakeUntil = System.currentTimeMillis() + 60_000
                    if (active) listen() else state("Ready", OrbView.IDLE)
                }
            }
        }.start()
    }

    private fun heard(heardText: String) {
        if (Pro.translateLang != null) {
            awakeUntil = System.currentTimeMillis() + 60_000
            if (Pro.stopRequested(heardText)) {
                Pro.translateLang = null
                log("${Prefs.friendName}: अनुवादक बंद।")
                state("Speaking...", OrbView.SPEAK)
                speakThenListen("अनुवादक बंद।")
            } else {
                log("You: $heardText")
                translateTurn(heardText)
            }
            return
        }

        var text = heardText
        if (Prefs.wakeWord && System.currentTimeMillis() > awakeUntil) {
            val low = text.lowercase(Locale.getDefault())
            val w = wakeWords().firstOrNull { low.contains(it) }
            if (w != null) {
                val at = low.indexOf(w)
                text = (text.substring(0, at) + " " + text.substring(at + w.length)).trim()
            } else {
                relisten(250)
                return
            }
        }

        awakeUntil = System.currentTimeMillis() + 25_000
        log("You: $text")

        val lower = text.lowercase(Locale.getDefault())
        if (text.length < 30 && OFF_PHRASES.any { lower.contains(it) }) {
            val bye = "ठीक है, बाय! जब मन करे, फिर बुला लेना।"
            log("${Prefs.friendName}: $bye")
            state("Speaking...", OrbView.SPEAK)
            voice.speak(bye) { stopConversation() }
            return
        }

        think(text)
    }

    private val handsBridge by lazy {
        HandsBridge(
            executeStep = { step, landmarks, pkg ->
                try {
                    val prompt = "Execute this UI step in $pkg: $step (Landmarks: ${landmarks.joinToString(", ")})"
                    Brain.reply(hands, prompt, prompt.split(Regex("\\s+")), prompt).isNotBlank()
                } catch (_: Exception) { false }
            },
            pauseForUser = { reason ->
                main.post {
                    log("${Prefs.friendName}: $reason")
                    state("Speaking...", OrbView.SPEAK)
                    speakThenListen(reason)
                }
            }
        )
    }

    private fun think(text: String) {
        val gen = ++generation
        state("Thinking...", OrbView.THINK)
        val t0 = android.os.SystemClock.uptimeMillis()
        Thread {
            try { Soul.observe(text) } catch (e: Exception) {}
            val reply = try {
                val agentResult = Agent.handle(hands, text, text.split(Regex("\\s+")), text)
                if (agentResult != null) agentResult
                else {
                    val ctx = AppPlaybook.buildContextForCommand(text)
                    val enriched = if (ctx.isNotBlank()) "$text\n\n[APP PLAYBOOK]\n$ctx" else text
                    Brain.reply(hands, enriched, enriched.split(Regex("\\s+")), enriched)
                }
            } catch (e: Exception) { "सॉरी, कुछ गड़बड़ हो गई।" }

            val took = android.os.SystemClock.uptimeMillis() - t0
            main.post {
                if (gen != generation) return@post
                log("${took}ms | AI: ${Emotion.strip(reply)}")
                state("Speaking...", OrbView.SPEAK)
                speakThenListen(reply)
            }
        }.start()
    }

    private fun speakThenListen(reply: String) {
        awakeUntil = System.currentTimeMillis() + 25_000
        val my = generation
        voice.speak(reply) {
            if (my == generation) {
                awakeUntil = System.currentTimeMillis() + 25_000
                if (active) listen() else state("Ready", OrbView.IDLE)
            }
        }
        startBarge(my)
    }

    private val STOP_WORDS = setOf("रुको", "रुक", "ruko", "ruk", "चुप", "chup", "stop", "बस", "bas", "ठहरो", "thehro", "रुकिए")

    private fun startBarge(gen: Int) {
        if (!Prefs.bargeIn || !active || liveActive || Prefs.liveOnly) return
        main.post {
            if (!active || gen != generation) return@post
            try {
                bargeRec?.destroy()
                val r = SpeechRecognizer.createSpeechRecognizer(app)
                bargeRec = r
                r.setRecognitionListener(object : RecognitionListener {
                    private fun check(b: Bundle?) {
                        val list = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) ?: return
                        val tokens = list.joinToString(" ").lowercase(Locale.getDefault()).split(Regex("[\\s,.!?]+"))
                        if (tokens.any { it in STOP_WORDS }) {
                            stopBarge()
                            generation++
                            voice.stop()
                            state("Listening...", OrbView.LISTEN)
                            relisten(200)
                        }
                    }
                    override fun onResults(results: Bundle?) { check(results); restartBarge(gen) }
                    override fun onPartialResults(partialResults: Bundle?) { check(partialResults) }
                    override fun onError(error: Int) { if (active) restartBarge(gen) }
                    override fun onReadyForSpeech(params: Bundle?) {}
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {}
                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
                r.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, app.packageName)
                })
            } catch (e: Exception) {}
        }
    }

    private fun restartBarge(gen: Int) {
        main.postDelayed({
            if (active && gen == generation && mode == OrbView.SPEAK && bargeRec != null) startBarge(gen)
        }, 400)
    }

    private fun stopBarge() {
        try {
            bargeRec?.cancel()
            bargeRec?.destroy()
        } catch (e: Exception) {}
        bargeRec = null
    }

    private fun acquireWake() {
        try {
            val pm = app.getSystemService(Context.POWER_SERVICE) as PowerManager
            val wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "zyro:listening")
            wl.setReferenceCounted(false)
            wl.acquire()
            wakeLock = wl
        } catch (e: Exception) {}
    }

    private fun releaseWake() {
        try { wakeLock?.let { if (it.isHeld) it.release() } } catch (e: Exception) {}
        wakeLock = null
    }

    private val drainTick = object : Runnable {
        override fun run() {
            if (!active) return
            // Potential drain logic (log cleaning, etc.)
            main.postDelayed(this, 10000)
        }
    }
}