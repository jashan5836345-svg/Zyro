package com.zyro.app

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

/** Everything that used to clutter the home screen lives here. */
class SettingsActivity : Activity() {

    private companion object {
        val BG = Color.rgb(2, 11, 18)
        val GOLD = Color.rgb(60, 210, 250)
        val SOFT = Color.rgb(222, 236, 255)
        val DIM = Color.rgb(150, 150, 165)
    }

    private lateinit var assistant: Assistant
    private lateinit var statusView: TextView
    private lateinit var proxyUrl: EditText
    private lateinit var proxyToken: EditText
    private lateinit var githubTok: EditText
    private lateinit var logView: TextView
    private lateinit var logScroll: ScrollView
    private lateinit var apiKey: EditText
    private lateinit var geminiKey: EditText
    private lateinit var groqKey: EditText
    private lateinit var cerebrasKey: EditText
    private lateinit var friendName: EditText
    private lateinit var userName: EditText
    private lateinit var customVoice: CheckBox
    private lateinit var voiceKey: EditText
    private lateinit var voiceId: EditText

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        assistant = Assistant.get(this)
        window.statusBarColor = BG
        window.navigationBarColor = BG

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(BG)
            setPadding(dp(18), dp(34), dp(18), dp(28))
        }

        fun label(text: String, size: Float = 13f) = TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(DIM)
            letterSpacing = 0.06f
            setPadding(0, dp(18), 0, dp(4))
        }

        fun section(title: String) = TextView(this).apply {
            this.text = title
            textSize = 12f
            letterSpacing = 0.14f
            setTextColor(Color.rgb(127, 169, 186))
            setPadding(dp(4), dp(26), 0, dp(10))
            tag = "hdr"
        }

        fun field(hint: String, secret: Boolean = false, value: String = "") = EditText(this).apply {
            this.hint = hint
            setText(value)
            setSingleLine(true)
            setTextColor(SOFT)
            setHintTextColor(DIM)
            backgroundTintList = ColorStateList.valueOf(Color.argb(150, 60, 210, 250))
            inputType = if (secret) {
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            } else {
                InputType.TYPE_CLASS_TEXT
            }
        }

        fun button(text: String, filled: Boolean = false, action: () -> Unit) = Button(this).apply {
            this.text = text
            isAllCaps = false
            setTextColor(if (filled) BG else GOLD)
            background = GradientDrawable().apply {
                cornerRadius = dp(26).toFloat()
                setColor(if (filled) GOLD else Color.argb(20, 60, 210, 250))
                setStroke(dp(1), Color.argb(if (filled) 0 else 120, 60, 210, 250))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
            setOnClickListener { action() }
        }

        box.addView(IconView(this, IconView.BACK).apply {
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
            setOnClickListener { finish() }
        })

        statusView = TextView(this).apply {
            textSize = 14f
            setTextColor(SOFT)
            setPadding(0, dp(10), 0, dp(4))
        }
        box.addView(statusView)

        box.addView(section("CONVERSATION"))
        logScroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(220))
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(Color.argb(22, 60, 210, 250))
                setStroke(dp(1), Color.argb(90, 60, 210, 250))
            }
        }
        logView = TextView(this).apply {
            textSize = 15f
            setTextColor(SOFT)
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        logScroll.addView(logView)
        box.addView(logScroll)

        box.addView(section("SETUP (DO ONCE)"))
        box.addView(button("1. Allow microphone, notifications, contacts, calls") { Perms.request(this) })
        box.addView(button("2. Turn ON Zyro in Accessibility") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })
        box.addView(button("3. Allow Zyro to keep running in background") {
            try {
                startActivity(
                    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
                )
            } catch (_: Exception) {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        })
        box.addView(button("4. Allow display over other apps (helps open apps)") {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        })

        box.addView(button("Zyro check (find what is wrong)") {
            val a = Assistant.get(this)
            Toast.makeText(this, "Checking...", Toast.LENGTH_SHORT).show()
            Thread {
                val r = try {
                    Health.run(applicationContext, a.hands)
                } catch (e: Exception) {
                    "Check failed: ${e.message}"
                }
                runOnUiThread {
                    if (!isFinishing) Toast.makeText(this, r, Toast.LENGTH_LONG).show()
                }
            }.start()
        })
        box.addView(button("Copy log (send it to Claude)") {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("Zyro log", Assistant.get(this).logText()))
            Toast.makeText(this, "Log copied. Paste it in the chat.", Toast.LENGTH_LONG).show()
        })
        box.addView(button("Agent vision: ON (agent can see the screen picture)") {
            Toast.makeText(this, Vision.ask(this), Toast.LENGTH_LONG).show()
        })
        box.addView(button("Agent vision: OFF") {
            Toast.makeText(this, Vision.stop(this), Toast.LENGTH_SHORT).show()
        })
        box.addView(button("Air control: start / stop (hand gestures)") {
            val a = Assistant.get(this)
            val r = if (AirControl.running) AirControl.stop() else AirControl.start(this, a.hands)
            Toast.makeText(this, r, Toast.LENGTH_LONG).show()
        })

        box.addView(button("Allow Zyro to read notifications (optional)") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        })

        box.addView(section("VOICE OPTIONS"))
        fun option(text: String, on: Boolean, set: (Boolean) -> Unit) = Switch(this).apply {
            this.text = text
            setTextColor(SOFT)
            textSize = 15f
            setPadding(0, dp(12), 0, dp(12))
            val checked = intArrayOf(android.R.attr.state_checked)
            thumbTintList = ColorStateList(arrayOf(checked, intArrayOf()), intArrayOf(GOLD, Color.rgb(120, 130, 145)))
            trackTintList = ColorStateList(arrayOf(checked, intArrayOf()), intArrayOf(Color.argb(140, 60, 210, 250), Color.argb(90, 120, 130, 145)))
            isChecked = on
            setOnCheckedChangeListener { _, v -> set(v) }
        }
        box.addView(option("Jarvis style (calm, formal, calls me Sir) - restart Zyro after changing", Prefs.jarvisMode) { Prefs.jarvisMode = it })
        box.addView(option("Wake word: answer only after I say \"Hey Zyro\"", Prefs.wakeWord) { Prefs.wakeWord = it })
        box.addView(option("Wake the screen when I say \"Hey Zyro\" and the phone is asleep", Prefs.autoWake) { Prefs.autoWake = it })
        box.addView(option("Let me interrupt Zyro by saying \"ruko\" / \"stop\"", Prefs.bargeIn) { Prefs.bargeIn = it })
        box.addView(option("Start Zyro automatically when the phone restarts", Prefs.autoStart) { Prefs.autoStart = it })
        box.addView(option("Shake the phone twice to toggle the torch", Prefs.shakeTorch) { Prefs.shakeTorch = it })
        box.addView(option("Face down = Zyro stays quiet and collects messages", Prefs.faceDownQuiet) { Prefs.faceDownQuiet = it })
        box.addView(option("Pocket mode: read new messages aloud, do not wake the screen", Prefs.pocketMode) { Prefs.pocketMode = it })

        box.addView(section("SMART TV (ANDROID TV / AIWA), OPTIONAL"))
        box.addView(label("Turn the TV on and connect it to this phone's hotspot (or the same Wi-Fi)."))
        val tvIpField = field("TV IP address (only if the TV is not found), e.g. 192.168.1.25", value = Prefs.tvIp)
        box.addView(tvIpField)
        box.addView(button("Save TV IP") {
            Prefs.tvIp = tvIpField.text.toString().trim()
            Toast.makeText(this, if (Prefs.tvIp.isBlank()) "TV IP cleared (auto search)" else "TV IP saved", Toast.LENGTH_SHORT).show()
        })
        box.addView(button("5. Pair my TV - show code on TV") {
            Toast.makeText(this, "Looking for the TV...", Toast.LENGTH_SHORT).show()
            Thread {
                val r = Tv.startPairing()
                runOnUiThread {
                    if (!isFinishing) Toast.makeText(this, r, Toast.LENGTH_LONG).show()
                }
            }.start()
        })
        val tvCode = field("code shown on the TV")
        box.addView(tvCode)
        box.addView(button("6. Confirm TV code") {
            val c = tvCode.text.toString()
            Thread {
                val r = Tv.finishPairing(c)
                runOnUiThread {
                    if (!isFinishing) Toast.makeText(this, r, Toast.LENGTH_LONG).show()
                }
            }.start()
        })
        box.addView(button("Test TV: volume up") {
            Thread {
                val r = Tv.run("volume_up")
                runOnUiThread {
                    if (!isFinishing) Toast.makeText(this, r, Toast.LENGTH_LONG).show()
                }
            }.start()
        })

        box.addView(section("AI KEYS"))
        box.addView(label("Free Gemini key (BEST free brain) - get it at aistudio.google.com"))
        box.addView(button("Key कैसे बनाएँ? (आसान गाइड)", filled = true) { startActivity(Intent(this, KeyGuruActivity::class.java)) })
        geminiKey = field("paste Gemini key here (extra keys: separate with a comma)", secret = true, value = Prefs.geminiKeysRaw)
        box.addView(geminiKey)

        box.addView(label("Groq key (FAST free brain for the agent) - get it at console.groq.com"))
        groqKey = field("paste Groq key here (starts with gsk_)", secret = true, value = Prefs.groqKey)
        box.addView(groqKey)
        box.addView(label("Cerebras key (optional second fast brain) - cloud.cerebras.ai"))
        cerebrasKey = field("paste Cerebras key here (optional)", secret = true, value = Prefs.cerebrasKey)
        box.addView(cerebrasKey)

        box.addView(section("ZYRO SERVER (OPTIONAL)"))
        box.addView(label("Hides your key. Worker URL like wss://xxx.workers.dev"))
        proxyUrl = field("wss://your-worker.workers.dev", value = Prefs.liveProxy)
        box.addView(proxyUrl)
        proxyToken = field("server password (APP_TOKEN)", secret = true, value = Prefs.liveToken)
        box.addView(proxyToken)

        box.addView(section("GITHUB AND CLAUDE"))
        box.addView(label("GITHUB token (for 'GitHub par repo banao / files upload karo') - github.com > Settings > Developer settings > Tokens, repo permission"))
        githubTok = field("ghp_... or github_pat_...", secret = true, value = Prefs.githubToken)
        box.addView(githubTok)

        box.addView(label("Claude API key (optional)"))
        apiKey = field("leave empty if not needed", secret = true, value = Prefs.apiKey)
        box.addView(apiKey)

        box.addView(section("NAMES"))
        box.addView(label("Friend's name"))
        friendName = field("Zyro", value = Prefs.friendName)
        box.addView(friendName)

        box.addView(label("Your name"))
        userName = field("Your name", value = Prefs.userName)
        box.addView(userName)

        box.addView(section("CUSTOM VOICE (ELEVENLABS)"))
        customVoice = CheckBox(this).apply {
            text = "Use my custom voice"
            setTextColor(SOFT)
            buttonTintList = ColorStateList.valueOf(GOLD)
            isChecked = Prefs.customVoice
        }
        box.addView(customVoice)
        voiceKey = field("ElevenLabs API key", secret = true, value = Prefs.voiceKey)
        box.addView(voiceKey)
        voiceId = field("Voice ID", value = Prefs.voiceId)
        box.addView(voiceId)

        box.addView(button("Save settings", filled = true) { saveSettings() }.apply { tag = "free" })
        box.addView(button("Forget everything (delete memory)") {
            Memory.clearAll()
            Toast.makeText(this, "Memory cleared", Toast.LENGTH_SHORT).show()
        }.apply { tag = "free" })

        glassify(box)
        box.background = GradientDrawable().apply {
            gradientType = GradientDrawable.RADIAL_GRADIENT
            gradientRadius = dp(520).toFloat()
            setGradientCenter(0.5f, 0.06f)
            setColors(intArrayOf(Color.rgb(11, 43, 61), Color.rgb(4, 20, 31), BG))
        }

        setContentView(ScrollView(this).apply {
            setBackgroundColor(BG)
            isFillViewport = true
            addView(box)
        })
    }

    /** Premium finish: every section header (tagged 'hdr') starts a glass card that holds the views up to the next header. */
    private fun glassify(box: LinearLayout) {
        val items = ArrayList<View>()
        for (i in 0 until box.childCount) items.add(box.getChildAt(i))
        box.removeAllViews()
        var card: LinearLayout? = null
        for (v in items) {
            when (v.tag) {
                "hdr" -> {
                    box.addView(v)
                    card = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(dp(14), dp(6), dp(14), dp(14))
                        background = GradientDrawable().apply {
                            cornerRadius = dp(20).toFloat()
                            setColor(Color.argb(150, 16, 34, 48))
                            setStroke(dp(1), Color.argb(42, 60, 210, 250))
                        }
                    }
                    box.addView(card)
                }
                "free" -> {
                    card = null
                    box.addView(v)
                }
                else -> {
                    val c = card
                    if (c != null) c.addView(v) else box.addView(v)
                }
            }
        }
    }

    private fun saveSettings() {
        Prefs.geminiKeysRaw = geminiKey.text.toString().trim()
        Prefs.groqKey = groqKey.text.toString().trim()
        Prefs.cerebrasKey = cerebrasKey.text.toString().trim()
        Prefs.apiKey = apiKey.text.toString().trim()
        Prefs.liveProxy = proxyUrl.text.toString().trim()
        Prefs.liveToken = proxyToken.text.toString().trim()
        Prefs.githubToken = githubTok.text.toString().trim()
        Prefs.friendName = friendName.text.toString().trim().ifBlank { "Zyro" }
        Prefs.userName = userName.text.toString().trim()
        Prefs.customVoice = customVoice.isChecked
        Prefs.voiceKey = voiceKey.text.toString().trim()
        Prefs.voiceId = voiceId.text.toString().trim()
        Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show()
        refresh()
    }

    override fun onResume() {
        super.onResume()
        assistant.onChange = { refresh() }
        refresh()
    }

    override fun onPause() {
        assistant.onChange = null
        super.onPause()
    }

    private fun refresh() {
        val hands = if (ZyroService.instance != null) "phone control ON" else "phone control OFF"
        statusView.text = "${assistant.status}  •  $hands"
        logView.text = assistant.transcript.toString()
        logScroll.post { logScroll.fullScroll(View.FOCUS_DOWN) }
    }
}
