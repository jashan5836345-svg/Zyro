package com.zyro.app

import android.app.Activity
import android.app.Dialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/** Your Cloudflare Worker address. Change this one line to your own (https://...workers.dev). */
const val ZYRO_SERVER = "https://zyro.jashan4677633.workers.dev"

/** Where the money goes. The payment button and QR work from these even before the server is set up;
 *  if the server sends its own UPI ID (the UPI_ID secret), that one is used instead. */
const val ZYRO_UPI = "lakhwindersingh65321@okhdfcbank"
const val ZYRO_PAYEE = "Lakhwinder Singh"

/**
 * The subscription lock. Users bring their own Gemini key, but Zyro only works while Premium is active.
 * [active] is true only until the expiry date the server last confirmed; [refresh] asks the server again
 * (no network = the last confirmed date still counts, so Zyro keeps working until it runs out).
 */
object Premium {
    private fun sp(ctx: Context) = ctx.applicationContext.getSharedPreferences("zyro_sub", Context.MODE_PRIVATE)

    fun devId(ctx: Context): String {
        val p = sp(ctx)
        var d = p.getString("dev", "") ?: ""
        if (d.isBlank()) {
            d = UUID.randomUUID().toString().replace("-", "").take(20)
            p.edit().putString("dev", d).apply()
        }
        return d
    }

    fun expiry(ctx: Context): Long = sp(ctx).getLong("exp", 0L)

    fun save(ctx: Context, exp: Long) {
        sp(ctx).edit().putLong("exp", exp).apply()
    }

    fun active(ctx: Context): Boolean = expiry(ctx) > System.currentTimeMillis()

    const val LOCKED_MSG = "Zyro चलाने के लिए Premium चाहिए। ऐप खोलकर सब्सक्रिप्शन लो।"

    /** Asks the server for the current expiry and stores it. Silent when there is no network. */
    fun refresh(ctx: Context) {
        val app = ctx.applicationContext
        Thread {
            try {
                val c = URL(ZYRO_SERVER.trimEnd('/') + "/pay/status?dev=" + devId(app)).openConnection() as HttpURLConnection
                c.connectTimeout = 6000
                c.readTimeout = 8000
                if (c.responseCode == 200) {
                    val body = c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    save(app, JSONObject(body).optLong("exp", 0L))
                }
                c.disconnect()
            } catch (_: Exception) {
            }
        }.start()
    }
}

/**
 * Zyro Premium screen, laid out like Claude's upgrade flow: a plan card, then "Premium लो" opens a sheet from the
 * bottom with the ways to pay (UPI app, QR, licence key, ask someone else). After paying, the user types the
 * 12-digit UTR and the app switches itself on once the owner approves it on the server's /admin page.
 * The user's own Gemini key stays in Settings; nothing about it goes through this server.
 */
class SubscribeActivity : Activity() {

    private companion object {
        val BG = Color.rgb(2, 11, 18)
        val GOLD = Color.rgb(60, 210, 250)
        val SOFT = Color.rgb(222, 236, 255)
        val DIM = Color.rgb(150, 150, 165)
    }

    private val ui = Handler(Looper.getMainLooper())
    private var polling = false
    private var gate = false
    private var closing = false

    private lateinit var statusView: TextView
    private lateinit var infoView: TextView
    private lateinit var planPrice: TextView
    private lateinit var utrField: EditText
    private lateinit var contactField: EditText
    private lateinit var sendBtn: Button

    private var qrBitmap: Bitmap? = null
    private var upi = ZYRO_UPI
    private var payee = ZYRO_PAYEE
    private var price = 200
    private var days = 30

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun tv(t: String, size: Float, color: Int) = TextView(this).apply {
        text = t
        textSize = size
        setTextColor(color)
        setPadding(0, dp(6), 0, dp(4))
    }

    private fun fieldView(hint: String) = EditText(this).apply {
        this.hint = hint
        setSingleLine(true)
        setTextColor(SOFT)
        setHintTextColor(DIM)
        backgroundTintList = ColorStateList.valueOf(Color.argb(150, 60, 210, 250))
    }

    private fun btn(t: String, filled: Boolean, action: () -> Unit) = Button(this).apply {
        text = t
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

    private fun http(method: String, path: String, body: String? = null): Pair<Int, String> {
        return try {
            val c = URL(ZYRO_SERVER.trimEnd('/') + path).openConnection() as HttpURLConnection
            c.requestMethod = method
            c.connectTimeout = 8000
            c.readTimeout = 12000
            if (body != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            c.disconnect()
            Pair(code, text)
        } catch (_: Exception) {
            Pair(0, "")
        }
    }

    private fun upiLink(): String {
        fun e(s: String) = URLEncoder.encode(s, "UTF-8")
        return "upi://pay?pa=" + e(upi) + "&pn=" + e(payee) + "&am=" + price + "&cu=INR&tn=" + e("Zyro " + Premium.devId(this).take(6))
    }

    private fun makeQr(text: String): Bitmap? {
        return try {
            val size = 640
            val m = com.google.zxing.qrcode.QRCodeWriter().encode(text, com.google.zxing.BarcodeFormat.QR_CODE, size, size)
            val px = IntArray(size * size)
            for (y in 0 until size) for (x in 0 until size) px[y * size + x] = if (m.get(x, y)) Color.BLACK else Color.WHITE
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            bmp.setPixels(px, 0, size, 0, 0, size, size)
            bmp
        } catch (_: Exception) {
            null
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Assistant.get(this)
        gate = intent.getBooleanExtra("gate", false)
        window.statusBarColor = BG
        window.navigationBarColor = BG

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(BG)
            setPadding(dp(18), dp(30), dp(18), dp(28))
        }

        box.addView(tv("Zyro Premium", 26f, GOLD))
        box.addView(tv("अपना plan चुनो। Gemini key आप खुद Settings में डालोगे, वो हमें नहीं दिखती।", 14f, SOFT))
        statusView = tv("", 15f, SOFT)
        box.addView(statusView)

        // plan card
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(16))
            background = GradientDrawable().apply {
                cornerRadius = dp(18).toFloat()
                setColor(Color.argb(28, 60, 210, 250))
                setStroke(dp(2), GOLD)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(14) }
        }
        card.addView(tv("Pro", 20f, SOFT))
        card.addView(tv("रोज़ के कामों के लिए", 13f, DIM))
        planPrice = tv("", 24f, GOLD)
        card.addView(planPrice)
        infoView = tv("", 13f, DIM)
        card.addView(infoView)
        box.addView(card)

        box.addView(btn("Premium लो", true) { showMethods() })

        box.addView(tv("Premium में क्या मिलता है:", 14f, SOFT))
        for (f in listOf(
            "Live voice और Phone Agent",
            "YouTube, Instagram, WhatsApp पर तेज़ कमांड",
            "190+ apps के कमांड",
            "आपकी Gemini key आपके फोन पर रहती है"
        )) box.addView(tv("✓  $f", 14f, SOFT))

        box.addView(tv("पेमेंट के बाद", 16f, GOLD))
        utrField = fieldView("UTR / Transaction ID (12 अंक)").apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            filters = arrayOf(InputFilter.LengthFilter(12))
        }
        box.addView(utrField)
        contactField = fieldView("आपका नाम या WhatsApp नंबर")
        box.addView(contactField)
        sendBtn = btn("पेमेंट हो गया, भेजो", true) { sendRequest() }
        box.addView(sendBtn)
        box.addView(tv("UTR पेमेंट का 12 अंक का सबूत नंबर है। हम इसे अपने बैंक में मिलाकर Premium चालू करते हैं।", 12f, DIM))
        box.addView(btn("UTR क्या है? कहाँ मिलेगा?", false) { showUtrHelp() })

        setContentView(ScrollView(this).apply {
            setBackgroundColor(BG)
            addView(box)
        })

        showPay()
        loadInfo()
    }

    private fun showPay() {
        planPrice.text = "₹$price"
        if (upi.isBlank()) {
            infoView.text = "पेमेंट अभी चालू नहीं है।"
            return
        }
        infoView.text = "हर $days दिन के लिए"
        qrBitmap = makeQr(upiLink())
    }

    private fun rowView(title: String, sub: String, tag: String = "", enabled: Boolean = true, click: () -> Unit): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(Color.argb(15, 60, 210, 250))
                setStroke(dp(1), Color.argb(90, 60, 210, 250))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
            alpha = if (enabled) 1f else 0.5f
            if (enabled) setOnClickListener { click() }
        }
        row.addView(tv(if (tag.isNotBlank()) "$title   ·   $tag" else title, 15f, SOFT))
        row.addView(tv(sub, 12f, DIM))
        return row
    }

    /** The sheet from the bottom: ways to pay. */
    private fun showMethods() {
        val dlg = Dialog(this)
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val r = dp(22).toFloat()
        val sheet = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(24))
            background = GradientDrawable().apply {
                setColor(Color.rgb(7, 26, 38))
                cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
            }
        }
        sheet.addView(tv("पेमेंट का तरीका चुनो", 18f, GOLD))
        sheet.addView(tv("Zyro Premium · ₹$price हर $days दिन", 13f, DIM))

        sheet.addView(rowView("UPI ऐप से पेमेंट", "GPay / PhonePe / Paytm खुलेगा, ₹$price पहले से भरा होगा", "सबसे आसान") {
            dlg.dismiss()
            payWithApp()
        })

        val qr = ImageView(this).apply {
            visibility = View.GONE
            setBackgroundColor(Color.WHITE)
            setPadding(dp(8), dp(8), dp(8), dp(8))
            layoutParams = LinearLayout.LayoutParams(dp(220), dp(220)).apply {
                topMargin = dp(10)
                gravity = Gravity.CENTER_HORIZONTAL
            }
            setImageBitmap(qrBitmap)
        }
        sheet.addView(rowView("QR स्कैन करो", "दूसरे फोन से स्कैन करो, या screenshot लेकर गैलरी से स्कैन करो") {
            qr.visibility = if (qr.visibility == View.GONE) View.VISIBLE else View.GONE
        })
        sheet.addView(qr)

        val keyBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        val keyField = fieldView("ZYRO-XXXX-XXXX-XXXX")
        keyBox.addView(keyField)
        keyBox.addView(btn("Key लगाओ", false) { activateKey(keyField.text.toString().trim()) { dlg.dismiss() } })
        sheet.addView(rowView("Licence key / Redeem code", "कैश या दोस्त से मिली key यहाँ लगाओ") {
            keyBox.visibility = if (keyBox.visibility == View.GONE) View.VISIBLE else View.GONE
        })
        sheet.addView(keyBox)

        sheet.addView(rowView("किसी और से पेमेंट करवाओ", "UPI की जानकारी शेयर करो, वो पे करेगा। UTR आप डालोगे") {
            dlg.dismiss()
            shareRequest()
        })
        sheet.addView(rowView("Card", "Visa / Mastercard से पेमेंट", "जल्द आ रहा है", false) { })

        dlg.setContentView(ScrollView(this).apply { addView(sheet) })
        dlg.window?.apply {
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setGravity(Gravity.BOTTOM)
            setBackgroundDrawableResource(android.R.color.transparent)
            setDimAmount(0.55f)
        }
        dlg.show()
    }

    /** Full explanation of the UTR number, shown from the button under the UTR box. */
    private fun showUtrHelp() {
        val dlg = Dialog(this)
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val r = dp(22).toFloat()
        val sheet = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(20))
            background = GradientDrawable().apply {
                setColor(Color.rgb(7, 26, 38))
                cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
            }
        }
        fun head(t: String) = sheet.addView(tv(t, 16f, GOLD))
        fun body(t: String) = sheet.addView(tv(t, 14f, SOFT))
        sheet.addView(tv("UTR क्या है?", 21f, GOLD))
        body("UTR (UPI Reference Number) आपके पेमेंट का 12 अंक का नंबर है। हर UPI पेमेंट का अपना अलग नंबर होता है। ये आपके पेमेंट का सबूत है। इसी से हम अपने बैंक में देखते हैं कि आपका ₹$price आया है, और फिर आपका Premium चालू करते हैं।")
        head("कैसा दिखता है")
        body("जैसे: 412345678901\nसिर्फ 12 अंक। कोई अक्षर या खाली जगह नहीं।")
        head("कहाँ मिलेगा")
        body("• GPay: पेमेंट होने के बाद उस पेमेंट पर टैप करो। \"UPI transaction ID\" के सामने वाला 12 अंक का नंबर।\n\n• PhonePe: History में उस पेमेंट पर टैप करो। \"UTR\" के सामने वाला नंबर।\n\n• Paytm: Balance & History में उस पेमेंट पर टैप करो। \"UPI Ref No\" के सामने वाला नंबर।\n\n• बैंक का SMS: \"UPI Ref No\" या \"Ref No\" के बाद 12 अंक का नंबर।")
        body("(हर ऐप में नाम थोड़ा अलग हो सकता है, पर नंबर हमेशा 12 अंक का होता है।)")
        head("ध्यान रखें")
        body("• सिर्फ 12 अंक का नंबर डालो। \"Google transaction ID\" (CICAxx...) या \"Order ID\" मत डालो।\n• नंबर को दबाए रखकर Copy करो और यहाँ Paste करो। इससे गलती नहीं होती।\n• पूरे ₹$price ही भेजो।\n• गलत नंबर डालोगे तो Premium चालू नहीं होगा। सही नंबर से दोबारा भेज सकते हो।\n• Premium चालू होने में कुछ मिनट लग सकते हैं।")
        sheet.addView(btn("समझ गया", true) { dlg.dismiss() })

        dlg.setContentView(ScrollView(this).apply { addView(sheet) })
        dlg.window?.apply {
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, (resources.displayMetrics.heightPixels * 0.88f).toInt())
            setGravity(Gravity.BOTTOM)
            setBackgroundDrawableResource(android.R.color.transparent)
            setDimAmount(0.55f)
        }
        dlg.show()
    }

    override fun onResume() {
        super.onResume()
        polling = true
        pollLoop()
    }

    override fun onPause() {
        polling = false
        super.onPause()
    }

    override fun onBackPressed() {
        // locked: Back closes Zyro instead of letting the user into the app without Premium
        if (gate && !Premium.active(this)) finishAffinity() else super.onBackPressed()
    }

    private fun toast(t: String) = runOnUiThread { Toast.makeText(this, t, Toast.LENGTH_LONG).show() }

    private fun loadInfo() {
        Thread {
            val (code, body) = http("GET", "/pay/info")
            runOnUiThread {
                if (code != 200) return@runOnUiThread // keep the built-in UPI ID and price
                try {
                    val j = JSONObject(body)
                    val su = j.optString("upi")
                    if (su.isNotBlank()) upi = su
                    val sn = j.optString("payee")
                    if (sn.isNotBlank() && su.isNotBlank()) payee = sn
                    price = j.optInt("price", price)
                    days = j.optInt("days", days)
                    showPay()
                } catch (_: Exception) {
                }
            }
        }.start()
    }

    private fun payWithApp() {
        if (upi.isBlank()) { toast("पेमेंट की जानकारी अभी नहीं आई।"); return }
        try {
            startActivityForResult(Intent.createChooser(Intent(Intent.ACTION_VIEW, Uri.parse(upiLink())), "UPI ऐप चुनो"), 7)
        } catch (_: ActivityNotFoundException) {
            toast("कोई UPI ऐप नहीं मिला। QR स्कैन करो।")
        }
    }

    private fun shareRequest() {
        if (upi.isBlank()) { toast("पेमेंट की जानकारी अभी नहीं आई।"); return }
        val t = "Zyro Premium के लिए ₹$price भेजो।\nUPI ID: $upi (नाम: $payee)\n" + upiLink()
        startActivity(
            Intent.createChooser(
                Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, t)
                },
                "किससे पेमेंट करवाना है?"
            )
        )
    }

    /** Back from the UPI app: if it reports a successful payment, the 12-digit reference is filled in for the user. */
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != 7) return
        val raw = data?.getStringExtra("response") ?: data?.getStringExtra("Status") ?: ""
        val ok = raw.contains("SUCCESS", ignoreCase = true)
        val ref = Regex("(?i)(?:ApprovalRefNo|txnRef|rrn)=([0-9]{12})").find(raw)?.groupValues?.get(1)
        if (ok && ref != null) utrField.setText(ref)
        utrField.requestFocus()
        toast(if (ok) "पेमेंट हो गया। नाम/नंबर लिखकर 'भेजो' दबाओ।" else "अगर पेमेंट हो गया हो तो UTR डालकर 'भेजो' दबाओ।")
    }

    private fun sendRequest() {
        val utr = utrField.text.toString().trim()
        val contact = contactField.text.toString().trim()
        if (!Regex("^\\d{12}$").matches(utr)) { toast("UTR 12 अंक का होना चाहिए।"); return }
        if (contact.isBlank()) { toast("अपना नाम या नंबर लिखो।"); return }
        sendBtn.isEnabled = false
        val b = JSONObject().put("dev", Premium.devId(this)).put("utr", utr).put("contact", contact).toString()
        Thread {
            val (code, body) = http("POST", "/pay/request", b)
            runOnUiThread {
                sendBtn.isEnabled = true
                if (code == 200) {
                    statusView.text = "request भेज दी। हम पेमेंट चेक कर रहे हैं, थोड़ी देर में Premium चालू हो जाएगा।"
                    utrField.setText("")
                } else {
                    val err = try { JSONObject(body).optString("error") } catch (_: Exception) { "" }
                    toast(if (err.isNotBlank()) err else "भेज नहीं पाए। इंटरनेट चेक करो।")
                }
            }
        }.start()
    }

    private fun activateKey(key: String, done: () -> Unit) {
        if (key.length < 6) { toast("पूरी key लिखो।"); return }
        val b = JSONObject().put("dev", Premium.devId(this)).put("key", key).toString()
        Thread {
            val (code, body) = http("POST", "/license/activate", b)
            runOnUiThread {
                if (code == 200) {
                    try {
                        val exp = JSONObject(body).optLong("exp", 0L)
                        Premium.save(this, exp)
                        applyStatus("approved", exp)
                        done()
                    } catch (_: Exception) {
                        toast("सर्वर का जवाब समझ नहीं आया।")
                    }
                } else {
                    val err = try { JSONObject(body).optString("error") } catch (_: Exception) { "" }
                    toast(if (err.isNotBlank()) err else "key नहीं लगी। इंटरनेट चेक करो।")
                }
            }
        }.start()
    }

    private fun pollLoop() {
        if (!polling) return
        Thread {
            val (code, body) = http("GET", "/pay/status?dev=" + Premium.devId(this))
            runOnUiThread {
                if (code == 200) {
                    try {
                        val j = JSONObject(body)
                        val exp = j.optLong("exp", 0L)
                        Premium.save(this, exp)
                        applyStatus(j.optString("status"), exp)
                    } catch (_: Exception) {
                    }
                }
                if (polling) ui.postDelayed({ pollLoop() }, 6000)
            }
        }.start()
    }

    private fun applyStatus(st: String, exp: Long) {
        if (exp > System.currentTimeMillis()) {
            val d = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(exp))
            statusView.text = "Premium चालू है। $d तक।" + (if (st == "pending") "\nनया पेमेंट चेक हो रहा है।" else "")
            if (gate && !closing) {
                closing = true
                ui.postDelayed({ finish() }, 1800)
            }
        } else when (st) {
            "pending" -> statusView.text = "आपका पेमेंट चेक हो रहा है..."
            "rejected" -> statusView.text = "पेमेंट नहीं मिला। सही UTR से दोबारा भेजो।"
            else -> statusView.text = if (exp > 0) "Premium खत्म हो गया। रिन्यू करो।" else "Premium चालू नहीं है।"
        }
    }
}
