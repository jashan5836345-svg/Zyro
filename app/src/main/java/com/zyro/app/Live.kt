package com.zyro.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.Handler
import android.os.Looper
import android.util.Base64
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * Live voice mode: a real streamed conversation with Gemini Live.
 * The mic is streamed continuously, the answer is played as it arrives and
 * you can interrupt at any time. Gemini can also run phone commands and the phone agent.
 */
object Live {

    private var appCtx: Context? = null
    private var hands: Hands? = null

    @Volatile var active = false
        private set
    @Volatile private var ws: WebSocket? = null
    @Volatile private var ready = false
    @Volatile private var gen = 0
    private var rec: AudioRecord? = null
    private var track: AudioTrack? = null
    private var aec: AcousticEchoCanceler? = null
    private var ns: NoiseSuppressor? = null
    private val playQ = LinkedBlockingQueue<ByteArray>()
    @Volatile private var lastPlay = 0L
    @Volatile private var lastActivity = 0L
    private var startedAt = 0L
    private var oldMode = AudioManager.MODE_NORMAL
    private var oldSpeaker = false
    private val outText = StringBuilder()
    private val inText = StringBuilder()
    @Volatile private var modelTry = 0
    @Volatile private var endAfterTurn = false
    @Volatile private var devFired = false
    @Volatile private var watchFired = false
    @Volatile private var sharing = false
    @Volatile private var noCompress = false
    @Volatile private var restarting = false
    @Volatile private var plain = false
    private val reconnects = ArrayList<Long>()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val ioPool = Executors.newCachedThreadPool { r ->
        Thread(r, "zyro-live-io").apply { isDaemon = true }
    }

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .pingInterval(20, TimeUnit.SECONDS)
            .build()
    }

    fun init(ctx: Context) {
        appCtx = ctx.applicationContext
    }

    private fun noise(t: String): String {
        val x = t.replace(Regex("<!--.*?-->|<no speech>|\\{pause\\}|<noise>|<silence>", RegexOption.IGNORE_CASE), "")
        val bare = x.trim().trim('.', '!', '?').lowercase()
        if (bare == "no speech" || bare == "silence" || bare == "no speech detected") return ""
        return x
    }

    private fun wantsStop(x: String): Boolean {
        val l = x.lowercase()
        return listOf("ruko", "ruk ja", "rok do", "rok ", "stop", "cancel", "band kar", "band ", "chhod do", "बंद", "रुको", "रुक ", "रोक", "छोड़ दो").any { l.contains(it) }
    }

    private fun s(x: String) = Local.strip(x)

    fun handle(hands: Hands, t: String, words: List<String>, raw: String): String? {
        val ctx = appCtx ?: return null
        fun any(vararg w: String) = w.any { t.contains(s(it)) }
        if (any("live model", "लाइव मॉडल")) {
            val m = Regex("""gemini[\w.\-]+""").find(raw.lowercase())?.value
            if (m != null) {
                Prefs.liveModel = m
                return "लाइव मॉडल बदलकर $m कर दिया।"
            }
            return "अभी लाइव मॉडल ${Prefs.liveModel} है।"
        }
        if (any("live voice", "लाइव वॉइस", "live awaaz", "लाइव आवाज़", "live awaz", "लाइव आवाज")) {
            val names = listOf("Charon", "Puck", "Kore", "Fenrir", "Aoede", "Orus", "Leda", "Zephyr", "Algenib", "Achird", "Sulafat", "Gacrux")
            val v = names.firstOrNull { raw.contains(it, ignoreCase = true) }
            if (v != null) {
                Prefs.liveVoice = v
                return "लाइव आवाज़ अब $v है। अगली बार लाइव शुरू करने पर सुनाई देगी।"
            }
            return "अभी लाइव आवाज़ ${Prefs.liveVoice} है। बदलने के लिए बोलो: live voice, और नाम, जैसे Puck, Kore, Fenrir, Aoede या Orus।"
        }
        if (any("live mode", "लाइव मोड", "live baat", "लाइव बात", "seedhi baat", "सीधी बात", "live chat", "लाइव चैट", "live conversation", "लाइव कन्वर्सेशन")) {
            if (any("band", "बंद", "stop", "khatam", "खत्म", "off")) {
                return if (active) { stop(); "लाइव मोड बंद।" } else "लाइव मोड चालू ही नहीं है।"
            }
            return start(ctx, hands, 300L)
        }
        return null
    }

    // ------------------------------------------------------------------ start / stop

    fun start(ctx: Context, h: Hands, delayMs: Long = 300L): String {
        if (active) return "लाइव मोड पहले से चालू है।"
        if (!Net.online(ctx)) return "नेट नहीं है, इसलिए लाइव मोड नहीं चल सकता। नेट आने पर फिर बोलना। तब तक कॉल, अलार्म, टाइमर, ऐप खोलना जैसे काम नॉर्मल मोड में कर सकता हूँ।"
        if (Prefs.geminiKey.isBlank() && Prefs.liveProxy.isBlank()) return "लाइव के लिए Gemini key (या JARVIS server) चाहिए। सेटिंग में डालो।"
        if (ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return "पहले माइक की अनुमति दो।"
        hands = h
        appCtx = ctx.applicationContext
        active = true
        ready = false
        endAfterTurn = false
        modelTry = 0
        plain = false
        noCompress = false
        val my = ++gen
        startedAt = System.currentTimeMillis()
        lastActivity = startedAt
        ioPool.execute {
            if (delayMs > 0) {
                try { Thread.sleep(delayMs) } catch (_: InterruptedException) { return@execute }
            }
            if (active && my == gen) {
                Assistant.get(ctx).setLive(true)
                Assistant.get(ctx).note("${Prefs.friendName}: (लाइव मोड शुरू हो रहा है…)")
                openSocket(my)
            }
        }
        return "ठीक है, लाइव मोड चालू करता हूँ।"
    }

    private fun wantsStopWatch(x: String): Boolean {
        val l = Local.strip(x.lowercase(Locale.ROOT))
        return listOf("screen dekhna band", "screen share band", "screen dekhna roko", "स्क्रीन देखना बंद", "स्क्रीन शेयर बंद", "स्क्रीन देखना रोको").any { l.contains(Local.strip(it)) }
    }

    private fun wantsWatch(x: String): Boolean {
        if (wantsStopWatch(x)) return false
        val l = Local.strip(x.lowercase(Locale.ROOT))
        return listOf("meri screen dekh", "mera screen dekh", "screen dekh", "screen share", "screen par kya", "screen pe kya", "स्क्रीन देख", "स्क्रीन शेयर", "स्क्रीन पर क्या", "स्क्रीन पे क्या").any { l.contains(Local.strip(it)) }
    }

    private fun passwordOnScreen(): Boolean {
        val root = (try { hands?.service?.rootInActiveWindow } catch (_: Exception) { null }) ?: return false
        fun walk(n: android.view.accessibility.AccessibilityNodeInfo, d: Int): Boolean {
            if (d > 25) return false
            if (n.isPassword) return true
            for (i in 0 until n.childCount) {
                val c = n.getChild(i) ?: continue
                if (walk(c, d + 1)) return true
            }
            return false
        }
        return walk(root, 0)
    }

    private fun shareScreen(seconds: Int): String {
        val c = appCtx ?: return "स्क्रीन देखना अभी शुरू नहीं हो पाया।"
        if (!active || !ready) return "पहले लाइव मोड चालू करो, फिर बोलो मेरी स्क्रीन देखो।"
        if (!Vision.on) return Vision.ask(c)
        if (sharing) return "स्क्रीन पहले से दिख रही है।"
        sharing = true
        val my = gen
        ioPool.execute {
            val end = System.currentTimeMillis() + seconds * 1000L
            try {
                while (sharing && active && ready && my == gen && System.currentTimeMillis() < end) {
                    if (!passwordOnScreen()) {
                        val b = Vision.grab()
                        if (b != null) {
                            val msg = JSONObject().put(
                                "realtimeInput",
                                JSONObject().put("video", JSONObject().put("data", b).put("mimeType", "image/jpeg"))
                            )
                            try { ws?.send(msg.toString()) } catch (_: Exception) { break }
                        }
                    }
                    try { Thread.sleep(1000) } catch (_: InterruptedException) { break }
                }
            } finally {
                sharing = false
            }
        }
        return "ठीक है, अब मैं तुम्हारी स्क्रीन देख रहा हूँ, $seconds सेकंड तक। बंद करना हो तो बोलो स्क्रीन देखना बंद करो।"
    }

    private fun startDev(raw: String) {
        val c = appCtx ?: return
        val h = hands ?: return
        ioPool.execute {
            val msg = try { Dev.handle(c, h, Local.strip(raw.lowercase(Locale.ROOT)), raw) } catch (e: Exception) { "अपग्रेड शुरू नहीं हो पाया: ${e.message}" }
            stop()
            if (!msg.isNullOrBlank()) try { Assistant.get(c).announce(msg) } catch (_: Exception) {}
        }
    }

    fun stop() {
        if (!active) return
        active = false
        ready = false
        sharing = false
        gen++
        try { ws?.close(1000, "bye") } catch (_: Exception) {}
        ws = null
        releaseAudio()
        ioPool.execute { try { Memory.learn(true) } catch (_: Exception) {} }
        val c = appCtx ?: return
        Assistant.get(c).setLive(false)
        if (!restarting) Assistant.get(c).note("${Prefs.friendName}: (लाइव मोड बंद)")
        if (Prefs.liveOnly && !restarting) ListenService.stop(c)
    }

    private fun softRestart() {
        val c = appCtx ?: return
        val h = hands ?: return
        if (!active || restarting) return
        restarting = true
        stop()
        mainHandler.postDelayed({
            restarting = false
            start(c, h, 0L)
        }, 400)
    }

    private fun reconnectOk(): Boolean {
        val now = System.currentTimeMillis()
        reconnects.removeAll { now - it > 120_000L }
        if (reconnects.size >= 3) return false
        reconnects.add(now)
        return true
    }

    private fun models(): List<String> = listOf(Prefs.liveModel, "gemini-3.1-flash-live-preview").distinct()

    // ------------------------------------------------------------------ socket

    private fun openSocket(my: Int) {
        val model = models().getOrNull(modelTry) ?: run {
            fail("कोई लाइव मॉडल नहीं चला। 'live model <नाम>' बोलकर नया नाम दो।")
            return
        }
        val proxy = Prefs.liveProxy.trim()
        val url = if (proxy.isNotEmpty()) {
            proxy + (if (proxy.contains("?")) "&" else "?") + "token=" + URLEncoder.encode(Prefs.liveToken, "UTF-8")
        } else {
            "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent?key=" + Prefs.geminiKey
        }
        val req = Request.Builder().url(url).build()
        ws = client.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (my != gen) return
                webSocket.send(setupJson(model).toString())
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (my == gen) onServer(my, webSocket, text)
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                if (my == gen) onServer(my, webSocket, bytes.utf8())
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (my != gen || !active) return
                try { appCtx?.let { Assistant.get(it).note("⚙ live closed: $code ${reason.take(80)} (ready=$ready)") } } catch (_: Exception) {}
                if (!ready && !noCompress) {
                    noCompress = true
                    openSocket(my)
                } else if (!ready && !plain) {
                    plain = true
                    openSocket(my)
                } else if (!ready && modelTry + 1 < models().size) {
                    modelTry++
                    openSocket(my)
                } else if (!ready) {
                    fail("लाइव कनेक्ट नहीं हुआ ($code ${reason.take(120)})।")
                } else if (reconnectOk()) {
                    softRestart()
                } else {
                    fail("लाइव कनेक्शन बंद हो गया।")
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (my != gen || !active) return
                try { appCtx?.let { Assistant.get(it).note("⚙ live failure: ${t.message?.take(80)} (ready=$ready)") } } catch (_: Exception) {}
                if (!ready && !noCompress) {
                    noCompress = true
                    openSocket(my)
                } else if (!ready && !plain) {
                    plain = true
                    openSocket(my)
                } else if (!ready && modelTry + 1 < models().size) {
                    modelTry++
                    openSocket(my)
                } else if (ready && reconnectOk()) {
                    softRestart()
                } else {
                    fail("लाइव कनेक्शन में दिक्कत: ${t.message ?: "unknown"}")
                }
            }
        })
    }

    fun say(text: String): Boolean {
        val s = ws ?: return false
        if (!active || !ready || text.isBlank()) return false
        val msg = JSONObject().put(
            "clientContent",
            JSONObject()
                .put(
                    "turns",
                    JSONArray().put(
                        JSONObject().put("role", "user").put(
                            "parts",
                            JSONArray().put(
                                JSONObject().put(
                                    "text",
                                    "[System notice: deliver this background update cleanly in one short sentence, separate from any unrelated user topic; no tool call] $text"
                                )
                            )
                        )
                    )
                )
                .put("turnComplete", true)
        )
        return try { s.send(msg.toString()) } catch (_: Exception) { false }
    }

    private fun fail(msg: String) {
        val c = appCtx
        stop()
        if (c != null) {
            Assistant.get(c).note("${Prefs.friendName}: $msg")
            Assistant.get(c).announce(msg)
        }
    }

    private fun setupJson(model: String): JSONObject {
        val persona = StringBuilder(2048)
        persona.append("You are ").append(Prefs.friendName).append(", a fast Android voice assistant like Jarvis. ")
        persona.append("Reply in natural Hinglish, concise and warm (1-2 short sentences unless asked). ")
        if (Prefs.jarvisMode) persona.append("Address the user as sir occasionally. ")
        persona.append("Tools: phone_command for simple phone actions/settings/messages/calls/search; agent_task for multi-step app jobs (do not narrate filler, say only 'ठीक है' if started). ")
        persona.append("Call stop_agent on stop/ruko/band karo. Call watch_screen for live screen viewing, read_screen for current screen text, remember to save facts, search_web for live facts, end_live to stop. ")
        persona.append("Treat Sid, Sayro, Zairo, Zero, Jyro, Cairo as your name. Never invent tool results or restrictions. ")
        persona.append(Soul.block())
        val now = Calendar.getInstance()
        val hr = now.get(Calendar.HOUR_OF_DAY)
        val part = when { hr < 5 -> "late night"; hr < 12 -> "morning"; hr < 16 -> "afternoon"; hr < 20 -> "evening"; else -> "night" }
        persona.append("Time: ").append(SimpleDateFormat("EEEE d MMM yyyy, h:mm a", Locale.ENGLISH).format(Date())).append(" ($part, India). ")
        if (Prefs.userName.isNotBlank()) persona.append("User: ").append(Prefs.userName).append(". ")
        try {
            val fa = JSONArray(Prefs.userFacts)
            if (fa.length() > 0) {
                persona.append("Facts: ")
                for (i in maxOf(0, fa.length() - 12) until fa.length()) persona.append(fa.getJSONObject(i).optString("t")).append("; ")
            }
        } catch (_: Exception) {}
        try {
            val seen = HashSet<String>()
            val mf = Memory.facts().takeLast(16).filter { seen.add(it.lowercase()) }
            if (mf.isNotEmpty()) {
                persona.append("Memory: ").append(Mind.grouped(mf.map { it.take(120) }).replace("\n", " ")).append(" ")
            }
            val hist = Memory.history().takeLast(4)
            if (hist.isNotEmpty()) {
                persona.append("Recent: ")
                hist.forEach { (r, t) -> persona.append(if (r == "assistant") "A:" else "U:").append(t.take(100)).append(" | ") }
            }
        } catch (_: Exception) {}
        Smart.persona?.let { persona.append("Style: ").append(it).append(" ") }

        val fn = JSONArray()
            .put(decl("phone_command", "Run a phone command in the user's words.", "command", "Command in Hindi/English"))
            .put(decl("agent_task", "Run a multi-step app task with the phone agent.", "task", "Full task"))
            .put(JSONObject().put("name", "watch_screen").put("description", "Watch the user's phone screen live for ~2 minutes."))
            .put(JSONObject().put("name", "stop_agent").put("description", "Stop the running phone agent immediately."))
            .put(decl("search_web", "Search the live web for current facts.", "query", "Search query"))
            .put(JSONObject().put("name", "read_screen").put("description", "Read current screen text."))
            .put(decl("remember", "Save a short user fact.", "fact", "Short fact"))
            .put(JSONObject().put("name", "end_live").put("description", "End live voice mode."))

        return JSONObject().put(
            "setup",
            JSONObject()
                .put("model", "models/$model")
                .put(
                    "generationConfig",
                    JSONObject().put("responseModalities", JSONArray().put("AUDIO")).also { g ->
                        if (!plain) {
                            g.put(
                                "speechConfig",
                                JSONObject().put(
                                    "voiceConfig",
                                    JSONObject().put("prebuiltVoiceConfig", JSONObject().put("voiceName", Prefs.liveVoice))
                                )
                            )
                        }
                    }
                )
                .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", persona.toString()))))
                .put("tools", JSONArray().put(JSONObject().put("functionDeclarations", fn)))
                .put("inputAudioTranscription", JSONObject())
                .put("outputAudioTranscription", JSONObject())
                .also { s ->
                    if (!noCompress) s.put("contextWindowCompression", JSONObject().put("slidingWindow", JSONObject()))
                }
        )
    }

    private fun decl(name: String, desc: String, param: String, pdesc: String): JSONObject =
        JSONObject().put("name", name).put("description", desc).put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put("properties", JSONObject().put(param, JSONObject().put("type", "STRING").put("description", pdesc)))
                .put("required", JSONArray().put(param))
        )

    // ------------------------------------------------------------------ incoming

    private fun onServer(my: Int, socket: WebSocket, text: String) {
        val j = try { JSONObject(text) } catch (_: Exception) { return }
        if (j.has("setupComplete")) {
            ready = true
            startAudio(my, socket)
            return
        }
        j.optJSONObject("serverContent")?.let { sc ->
            if (sc.optBoolean("interrupted", false)) {
                playQ.clear()
                try { track?.pause(); track?.flush(); track?.play() } catch (_: Exception) {}
            }
            sc.optJSONObject("modelTurn")?.optJSONArray("parts")?.let { ps ->
                for (i in 0 until ps.length()) {
                    val d = ps.optJSONObject(i)?.optJSONObject("inlineData")?.optString("data", "") ?: ""
                    if (d.isNotEmpty()) {
                        playQ.offer(Base64.decode(d, Base64.DEFAULT))
                        lastActivity = System.currentTimeMillis()
                    }
                }
            }
            sc.optJSONObject("inputTranscription")?.optString("text")?.let { x0 ->
                val it = noise(x0)
                if (it.isNotEmpty()) {
                    inText.append(it)
                    lastActivity = System.currentTimeMillis()
                    if (Agent.running && wantsStop(inText.toString())) Agent.cancel()
                    if (!devFired && Dev.matches(inText.toString())) { devFired = true; startDev(inText.toString()) }
                    if (!watchFired && wantsWatch(inText.toString())) {
                        watchFired = true
                        val r = shareScreen(120)
                        appCtx?.let { c -> Assistant.get(c).note("👁 $r") }
                    }
                    if (sharing && wantsStopWatch(inText.toString())) sharing = false
                }
            }
            sc.optJSONObject("outputTranscription")?.optString("text")?.let { x0 ->
                val it = noise(x0)
                if (it.isNotEmpty()) outText.append(it)
            }
            if (sc.optBoolean("turnComplete", false)) {
                val c = appCtx
                if (c != null) {
                    val u = inText.toString().trim()
                    val m = outText.toString().trim()
                    if (u.isNotEmpty()) Assistant.get(c).note("You: $u")
                    if (m.isNotEmpty()) Assistant.get(c).note("${Prefs.friendName}: $m")
                    if (u.length > 3 && m.isNotEmpty()) {
                        ioPool.execute { try { Soul.observe(u); Memory.addTurn(u, m); Memory.learn() } catch (_: Exception) {} }
                    }
                }
                inText.setLength(0)
                outText.setLength(0)
                devFired = false
                watchFired = false
                if (endAfterTurn) {
                    mainHandler.postDelayed({ stop() }, 1200)
                }
            }
        }
        j.optJSONObject("toolCall")?.optJSONArray("functionCalls")?.let { calls ->
            for (i in 0 until calls.length()) {
                val call = calls.optJSONObject(i) ?: continue
                ioPool.execute { runTool(my, socket, call) }
            }
        }
        if (j.has("goAway")) softRestart()
    }

    private fun runTool(my: Int, socket: WebSocket, call: JSONObject) {
        val id = call.optString("id")
        val name = call.optString("name")
        val args = call.optJSONObject("args") ?: JSONObject()
        val h = hands
        val result: String = try {
            when (name) {
                "phone_command" -> {
                    val cmd = args.optString("command")
                    if (!VoicePrint.allowed() && !Local.strip(cmd).let { it.contains("voice") || it.contains(Local.strip("आवाज़")) }) {
                        "BLOCKED: the voice did not match the owner."
                    } else if (h == null || cmd.isBlank()) {
                        "no command"
                    } else {
                        val pending = if (Agent.running) {
                            val norm = Local.strip(cmd.lowercase(Locale.ROOT))
                            val toks = norm.split(Regex("\\s+")).filter { it.isNotBlank() }
                            Agent.handlePending(cmd, toks)
                        } else null
                        if (pending != null) {
                            pending
                        } else {
                            val r = (try { TurboRoute.tryFastCommand(h, cmd) } catch (_: Exception) { null })
                                ?: (try { AppLinks.tryHandle(h, cmd) } catch (_: Exception) { null })
                                ?: Extras.chain(h, cmd) { Brain.reply(h, it, it.split(Regex("\\s+")), it) }
                                ?: Local.handle(h, cmd)
                            when {
                                r == null -> "That was not a phone command."
                                r.isBlank() -> "done"
                                else -> r
                            }
                        }
                    }
                }
                "agent_task" -> {
                    val c = appCtx
                    val task = args.optString("task")
                    if (!VoicePrint.allowed()) "BLOCKED: the voice did not match the owner."
                    else if (inText.toString().trim().let { it.isNotEmpty() && it.split(Regex("\\s+")).size < 3 }) "BLOCKED: too short for a task."
                    else if (h == null || c == null || task.isBlank()) "no task"
                    else {
                        val fast = try { TurboRoute.tryFastCommand(h, task) ?: AppLinks.tryHandle(h, task) } catch (_: Exception) { null }
                        if (fast != null) "done: $fast"
                        else {
                            val r = Agent.start(c, h, task)
                            if (Agent.running) "STARTED. Say only ठीक है and stay silent until [System notice]." else r
                        }
                    }
                }
                "search_web" -> {
                    val q = args.optString("query")
                    (Brain.quickText("Answer briefly (max 3 sentences) using live web data: $q", 260, 7000L, true)
                        ?: Brain.quickText("Answer briefly (max 3 sentences) from memory, note it may be old: $q", 260, 7000L, false)
                        ?: "search failed")
                }
                "read_screen" -> if (h == null) "no screen access" else h.readScreen().take(2200)
                "remember" -> {
                    val f = args.optString("fact")
                    if (f.isBlank()) "nothing to remember" else {
                        val arr = try { JSONArray(Prefs.userFacts) } catch (_: Exception) { JSONArray() }
                        arr.put(JSONObject().put("t", f).put("ts", System.currentTimeMillis()))
                        val keep = JSONArray()
                        for (i in maxOf(0, arr.length() - 100) until arr.length()) keep.put(arr.get(i))
                        Prefs.userFacts = keep.toString()
                        try { Memory.addFact(f) } catch (_: Exception) {}
                        "saved"
                    }
                }
                "watch_screen" -> shareScreen(120)
                "stop_agent" -> if (Agent.running) { Agent.cancel(); "stopped" } else "no agent is running"
                "end_live" -> {
                    endAfterTurn = true
                    "ok, ending after your goodbye"
                }
                else -> "unknown tool"
            }
        } catch (e: Exception) {
            "tool error: ${e.message}"
        }
        if (my != gen) return
        val resp = JSONObject().put(
            "toolResponse",
            JSONObject().put(
                "functionResponses",
                JSONArray().put(
                    JSONObject().put("id", id).put("name", name).put("response", JSONObject().put("result", result.take(800)))
                )
            )
        )
        try { socket.send(resp.toString()) } catch (_: Exception) {}
    }

    // ------------------------------------------------------------------ audio

    private fun startAudio(my: Int, socket: WebSocket) {
        val c = appCtx ?: return
        try {
            val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            oldMode = am.mode
            oldSpeaker = am.isSpeakerphoneOn
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            am.isSpeakerphoneOn = true

            val inRate = 16000
            val minIn = AudioRecord.getMinBufferSize(inRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val r = AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                inRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minIn * 2, 8192)
            )
            if (r.state != AudioRecord.STATE_INITIALIZED) {
                fail("माइक चालू नहीं हो पाया। शायद कोई और ऐप उसे इस्तेमाल कर रहा है।")
                return
            }
            rec = r
            val hasAec = AcousticEchoCanceler.isAvailable()
            try { if (hasAec) aec = AcousticEchoCanceler.create(r.audioSessionId)?.also { it.enabled = true } } catch (_: Exception) {}
            try { if (NoiseSuppressor.isAvailable()) ns = NoiseSuppressor.create(r.audioSessionId)?.also { it.enabled = true } } catch (_: Exception) {}

            val outRate = 24000
            val minOut = AudioTrack.getMinBufferSize(outRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val t = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(outRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(maxOf(minOut * 3, 12288))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
            track = t
            t.play()
            r.startRecording()

            // mic -> server
            ioPool.execute {
                val buf = ByteArray(1280)
                val vpCarry = VoicePrint.Carry()
                while (active && my == gen) {
                    val n = r.read(buf, 0, buf.size)
                    if (n <= 0) continue
                    val now = System.currentTimeMillis()
                    val level = rms(buf, n)
                    if (now - lastPlay > 400) appCtx?.let { Assistant.get(it).liveLevel(level / 4500f, OrbView.LISTEN) }
                    val playing = playQ.isNotEmpty() || now - lastPlay < (if (hasAec) 650 else 500)
                    if (playing && level < (if (hasAec) 6500f else 99999f)) continue
                    try { VoicePrint.feed(buf, n, vpCarry) } catch (_: Exception) {}
                    val msg = JSONObject().put(
                        "realtimeInput",
                        JSONObject().put(
                            "audio",
                            JSONObject()
                                .put("data", Base64.encodeToString(buf, 0, n, Base64.NO_WRAP))
                                .put("mimeType", "audio/pcm;rate=16000")
                        )
                    )
                    try { socket.send(msg.toString()) } catch (_: Exception) { break }
                }
            }

            // server -> speaker
            ioPool.execute {
                while (active && my == gen) {
                    val chunk = playQ.poll(200, TimeUnit.MILLISECONDS) ?: continue
                    lastPlay = System.currentTimeMillis()
                    appCtx?.let { Assistant.get(it).liveLevel(rms(chunk, chunk.size) / 6000f, OrbView.SPEAK) }
                    try { t.write(chunk, 0, chunk.size) } catch (_: Exception) { break }
                    lastPlay = System.currentTimeMillis()
                }
            }

            // watchdog: 14 min hard limit, 3 min silence
            ioPool.execute {
                while (active && my == gen) {
                    try { Thread.sleep(5000) } catch (_: InterruptedException) { break }
                    val now = System.currentTimeMillis()
                    val age = now - startedAt
                    val quiet = now - lastActivity > 4000 && now - lastPlay > 2500
                    if (now - lastActivity < 3 * 60_000L && ((age > 12 * 60_000L && quiet) || age > 14 * 60_000L)) {
                        softRestart()
                        break
                    }
                    if (now - lastActivity > 3 * 60_000L) {
                        val cc = appCtx
                        stop()
                        cc?.let { Assistant.get(it).announce("लाइव मोड बंद कर दिया।") }
                        break
                    }
                }
            }
            appCtx?.let { Assistant.get(it).note("${Prefs.friendName}: (लाइव चालू — बोलिए)") }
        } catch (e: Exception) {
            fail("ऑडियो शुरू नहीं हो पाया: ${e.message}")
        }
    }

    private fun rms(b: ByteArray, n: Int): Float {
        var sum = 0.0
        var i = 0
        val cnt = n / 2
        while (i + 1 < n) {
            val s = ((b[i + 1].toInt() shl 8) or (b[i].toInt() and 0xFF)).toShort().toInt()
            sum += s.toDouble() * s
            i += 2
        }
        return if (cnt == 0) 0f else Math.sqrt(sum / cnt).toFloat()
    }

    private fun releaseAudio() {
        try { rec?.stop() } catch (_: Exception) {}
        try { rec?.release() } catch (_: Exception) {}
        rec = null
        try { aec?.release() } catch (_: Exception) {}
        try { ns?.release() } catch (_: Exception) {}
        aec = null
        ns = null
        try { track?.stop() } catch (_: Exception) {}
        try { track?.release() } catch (_: Exception) {}
        track = null
        playQ.clear()
        val c = appCtx ?: return
        try {
            val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.isSpeakerphoneOn = oldSpeaker
            am.mode = oldMode
        } catch (_: Exception) {}
    }
}