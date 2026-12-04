package com.zyro.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Home screen design 2, "Arc Reactor". The artwork is the exact picture from the design preview, cut into layers
 * (glow, outer rings, inner rings, ticks, triangles, core) so that it looks the same, and each layer is turned,
 * pulsed and lit by Zyro's mode (idle / listening / thinking / speaking) and the voice level.
 */
class ReactorView(context: Context) : View(context) {
    var modeSource: (() -> Int)? = null
    var levelSource: (() -> Float)? = null
    var holo = false

    private val d = resources.displayMetrics.density
    private val bgP = Paint()
    private val layerP = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    // premium finish: a light that runs round the rings, and a soft dark rim for depth (the artwork itself is untouched)
    private val cometP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
    }
    private val vigP = Paint(Paint.ANTI_ALIAS_FLAG)

    // the surroundings of the reactor (the reactor itself is not touched): a light spill, a faint dot grid, slow dial rings,
    // drifting specks, a thin scan band and corner brackets
    private val spillP = Paint()
    private val gridP = Paint(Paint.FILTER_BITMAP_FLAG)
    private val dotP = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tickP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val scanP = Paint()
    private val arcP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val rectF = RectF()
    private var rot1 = 0f
    private var rot2 = 0f
    private var markerPhase = 0f
    private var gridB: Bitmap? = null
    private var spillKey = 0f
    private val specks = 36
    private val spX = FloatArray(specks)
    private val spY = FloatArray(specks)
    private val spV = FloatArray(specks)
    private val spS = FloatArray(specks)
    private val spR = FloatArray(specks)
    private var vigSize = 0f
    private val cometOuter = SweepGradient(
        0f, 0f,
        intArrayOf(Color.argb(0, 201, 248, 255), Color.argb(0, 201, 248, 255), Color.argb(110, 150, 235, 250), Color.argb(255, 236, 253, 255), Color.argb(0, 201, 248, 255)),
        floatArrayOf(0f, 0.6f, 0.86f, 0.995f, 1f)
    )
    private val cometInner = SweepGradient(
        0f, 0f,
        intArrayOf(Color.argb(0, 120, 221, 240), Color.argb(0, 120, 221, 240), Color.argb(120, 120, 221, 240), Color.argb(255, 200, 246, 255), Color.argb(0, 120, 221, 240)),
        floatArrayOf(0f, 0.7f, 0.9f, 0.995f, 1f)
    )

    @Volatile private var glowB: Bitmap? = null
    @Volatile private var outerB: Bitmap? = null
    @Volatile private var innerB: Bitmap? = null
    @Volatile private var ticksB: Bitmap? = null
    @Volatile private var triB: Bitmap? = null
    @Volatile private var coreB: Bitmap? = null
    @Volatile private var ready = false

    private var t = 0f
    private var last = 0L
    private var energy = 0.15f
    private var spinA = 0f
    private var spinB = 0f
    private var flare = 0f
    private var lastMode = -1
    private val shockAge = FloatArray(3) { 2f }
    private var shockNext = 0
    private var touchKick = 0f

    init {
        val rnd = kotlin.random.Random(11)
        for (i in 0 until specks) {
            spX[i] = rnd.nextFloat()
            spY[i] = rnd.nextFloat()
            spV[i] = 0.4f + rnd.nextFloat() * 0.9f
            spS[i] = 0.6f + rnd.nextFloat() * 1.8f
            spR[i] = 0.7f + rnd.nextFloat() * 1.3f
        }
        scanP.shader = LinearGradient(
            0f, 0f, 0f, 90f * d,
            intArrayOf(Color.argb(0, 90, 220, 255), Color.argb(30, 90, 220, 255), Color.argb(0, 90, 220, 255)), null, Shader.TileMode.CLAMP
        )
        // the pictures are decoded once, off the main thread
        Thread {
            try {
                val o = BitmapFactory.Options().apply { inScaled = false; inPreferredConfig = Bitmap.Config.ARGB_8888 }
                val r = resources
                glowB = BitmapFactory.decodeResource(r, R.drawable.reactor_glow, o)
                outerB = BitmapFactory.decodeResource(r, R.drawable.reactor_outer, o)
                innerB = BitmapFactory.decodeResource(r, R.drawable.reactor_inner, o)
                ticksB = BitmapFactory.decodeResource(r, R.drawable.reactor_ticks, o)
                triB = BitmapFactory.decodeResource(r, R.drawable.reactor_tri, o)
                coreB = BitmapFactory.decodeResource(r, R.drawable.reactor_core, o)
                ready = glowB != null && outerB != null && innerB != null && ticksB != null && triB != null && coreB != null
            } catch (e: Throwable) { ready = false }
            postInvalidate()
        }.start()
    }

    private fun lerp(a: Float, b: Float, x: Float) = a + (b - a) * x

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        buildGrid(w, h)
        // same background as the preview: an oval radial gradient (#06222e to #020b12), unit sized and stretched when drawn
        bgP.shader = RadialGradient(
            0f, 0f, 1f,
            intArrayOf(Color.rgb(6, 34, 46), Color.rgb(2, 11, 18), Color.rgb(2, 11, 18)),
            floatArrayOf(0f, 0.75f, 1f), Shader.TileMode.CLAMP
        )
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) {
            touchKick = 1f
            try { performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) } catch (x: Exception) { /* optional */ }
        }
        return super.onTouchEvent(e)
    }

    /** One picture layer, centred on the reactor, turned by [deg] and drawn at [scale] times its normal size. */
    private fun layer(c: Canvas, b: Bitmap?, size: Float, deg: Float, scale: Float, alpha: Float) {
        if (b == null) return
        val a = (alpha.coerceIn(0f, 1f) * 255).toInt()
        if (a <= 0) return
        layerP.alpha = a
        c.save()
        c.rotate(deg)
        val s = size / b.width * scale
        c.scale(s, s)
        c.drawBitmap(b, -b.width / 2f, -b.height / 2f, layerP)
        c.restore()
    }

    /** A faint honeycomb of hexagons, brightest round the reactor and fading out towards the edges; drawn once into a picture. */
    private fun buildGrid(w: Int, h: Int) {
        if (w <= 0 || h <= 0) { gridB = null; return }
        try {
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val cv = Canvas(bmp)
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 0.9f * d }
            val path = android.graphics.Path()
            val r = 15f * d
            val stepX = 1.5f * r
            val stepY = 1.7320508f * r
            val cx = w / 2f
            val cy = h * 0.45f
            var col = 0
            var x = 0f
            while (x < w + r) {
                var y = if (col % 2 == 0) 0f else stepY / 2f
                while (y < h + stepY) {
                    val dx = (x - cx) / w * 2f
                    val dy = (y - cy) / h * 1.5f
                    val fade = (1f - sqrt(dx * dx + dy * dy) / 1.05f).coerceIn(0f, 1f)
                    val a = (fade * fade * 72f).toInt()
                    if (a >= 4) {
                        p.color = Color.argb(a, 90, 200, 230)
                        path.rewind()
                        for (k in 0 until 6) {
                            val ang = Math.toRadians(60.0 * k).toFloat()
                            val px = x + r * cos(ang)
                            val py = y + r * sin(ang)
                            if (k == 0) path.moveTo(px, py) else path.lineTo(px, py)
                        }
                        path.close()
                        cv.drawPath(path, p)
                    }
                    y += stepY
                }
                x += stepX
                col++
            }
            gridB = bmp
        } catch (e: Throwable) { gridB = null }
    }

    /** An arc with a neon glow: the same arc drawn three times, wide and faint first, thin and bright last. */
    private fun glowArc(c: Canvas, r: Float, start: Float, sweep: Float, width: Float, cr: Int, cg: Int, cb: Int, a: Float) {
        rectF.set(-r, -r, r, r)
        for (k in 0..2) {
            val wk = width * (if (k == 0) 3.4f else if (k == 1) 1.9f else 1f)
            val ak = a * (if (k == 0) 0.10f else if (k == 1) 0.22f else 1f)
            arcP.strokeWidth = wk
            arcP.color = Color.argb((ak.coerceIn(0f, 1f) * 255).toInt(), cr, cg, cb)
            c.drawArc(rectF, start, sweep, false, arcP)
        }
    }

    private val ringsA = floatArrayOf(0f, 70f, 95f, 40f, 160f, 110f, 290f, 55f)
    private val ringsB = floatArrayOf(20f, 120f, 170f, 30f, 230f, 95f)

    /**
     * The surroundings of the reactor, in the style of a Jarvis head-up display (the reactor itself is not touched):
     * a light spill, a honeycomb, thin dial rings, broken glowing arcs that turn, power gauges above and below that rise with
     * the voice, rulers along the screen edges with a travelling marker, drifting specks, a scan band and corner brackets.
     */
    private fun drawBackdrop(c: Canvas, w: Float, h: Float, cx: Float, cy: Float, size: Float, en: Float, ie: Float, dt: Float) {
        rot1 += dt * (7f + 40f * en + 90f * flare)
        rot2 -= dt * (5f + 28f * en + 70f * flare)
        markerPhase += dt * (0.5f + 1.2f * en)

        // 1. a soft light spilling from the reactor onto the background
        val key = w * 3f + h * 7f + cy
        if (spillKey != key) {
            spillKey = key
            spillP.shader = RadialGradient(
                cx, cy, max(w, h) * 0.8f,
                intArrayOf(Color.argb(78, 40, 190, 245), Color.argb(30, 20, 110, 180), Color.argb(0, 10, 60, 110)),
                floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
            )
        }
        spillP.alpha = (((0.7f + 0.5f * en) * ie).coerceIn(0f, 1f) * 255).toInt()
        c.drawRect(0f, 0f, w, h, spillP)

        // 2. the honeycomb
        val gb = gridB
        if (gb != null) { gridP.alpha = (ie * 255).toInt(); c.drawBitmap(gb, 0f, 0f, gridP) }

        c.save()
        c.translate(cx, cy)

        // 3. thin dial rings with fine ticks that turn very slowly
        val ra = ((0.12f + 0.14f * en) * ie).coerceIn(0f, 1f)
        line.strokeWidth = 1f * d
        line.color = Color.argb((ra * 255).toInt(), 90, 215, 245)
        c.drawCircle(0f, 0f, size * 0.62f, line)
        line.color = Color.argb((ra * 0.8f * 255).toInt(), 90, 215, 245)
        c.drawCircle(0f, 0f, size * 0.98f, line)
        tickP.strokeWidth = 1.2f * d
        tickP.color = Color.argb((ra * 1.5f * 255).toInt().coerceAtMost(255), 110, 225, 250)
        val r2 = size * 0.80f
        for (i in 0 until 72) {
            c.save()
            c.rotate(i * 5f + t * 1.4f)
            val len = (if (i % 6 == 0) 9f else 4.5f) * d
            c.drawLine(0f, -r2, 0f, -r2 - len, tickP)
            c.restore()
        }

        // 4. two rings of broken, glowing arcs that turn in opposite directions (faster when thinking)
        val aArc = ((0.32f + 0.5f * en) * ie).coerceIn(0f, 1f)
        c.save()
        c.rotate(rot1)
        var i = 0
        while (i < ringsA.size) { glowArc(c, size * 0.74f, ringsA[i], ringsA[i + 1], 3f * d, 90, 220, 250, aArc); i += 2 }
        c.restore()
        c.save()
        c.rotate(rot2)
        i = 0
        while (i < ringsB.size) { glowArc(c, size * 0.855f, ringsB[i], ringsB[i + 1], 2f * d, 120, 230, 252, aArc * 0.85f); i += 2 }
        c.restore()

        // 5. power gauges above and below the reactor: a faint track and a bright level that rises with the voice
        val lvl = (0.3f + 0.7f * en).coerceIn(0f, 1f)
        val rg = size * 0.90f
        glowArc(c, rg, 220f, 100f, 2f * d, 90, 200, 235, 0.2f * ie)
        glowArc(c, rg, 40f, 100f, 2f * d, 90, 200, 235, 0.2f * ie)
        val half = 50f * lvl
        glowArc(c, rg, 270f - half, half * 2f, 3.2f * d, 160, 242, 255, 0.85f * ie)
        glowArc(c, rg, 90f - half, half * 2f, 3.2f * d, 160, 242, 255, 0.85f * ie)
        c.restore()

        // 6. rulers down both edges with a bright marker that travels up and down
        val top = 112f * d
        val bottom = h - 170f * d
        if (bottom > top) {
            tickP.strokeWidth = 1.2f * d
            val ruleA = (0.3f * ie).coerceIn(0f, 1f)
            val step = 12f * d
            var y = top
            var n = 0
            while (y <= bottom) {
                val len = (if (n % 5 == 0) 12f else 6f) * d
                tickP.color = Color.argb(((if (n % 5 == 0) ruleA else ruleA * 0.6f) * 255).toInt(), 110, 225, 250)
                c.drawLine(10f * d, y, 10f * d + len, y, tickP)
                c.drawLine(w - 10f * d, y, w - 10f * d - len, y, tickP)
                y += step
                n++
            }
            val my = top + (bottom - top) * (0.5f + 0.42f * sin(markerPhase))
            for (k in 0..2) {
                tickP.strokeWidth = (if (k == 0) 9f else if (k == 1) 5f else 2.2f) * d
                tickP.color = Color.argb(((if (k == 0) 0.12f else if (k == 1) 0.25f else 0.95f) * ie * 255).toInt(), 160, 242, 255)
                c.drawLine(10f * d, my, 10f * d + 16f * d, my, tickP)
                c.drawLine(w - 10f * d, my, w - 10f * d - 16f * d, my, tickP)
            }
        }

        // 7. a few specks drifting up, brighter and quicker with energy
        for (j in 0 until specks) {
            spY[j] -= dt * 0.012f * spV[j] * (1f + 3f * en)
            if (spY[j] < -0.02f) { spY[j] = 1.02f; spX[j] = (spX[j] + 0.37f) % 1f }
            val tw = 0.5f + 0.5f * sin(t * spS[j] + spX[j] * 12f)
            val aa = (0.1f + 0.3f * tw + 0.2f * en) * ie
            dotP.color = Color.argb((aa.coerceIn(0f, 1f) * 255).toInt(), 150, 235, 255)
            c.drawCircle(spX[j] * w, spY[j] * h, spR[j] * d, dotP)
        }

        // 8. a very faint band sweeping down the screen every few seconds
        val sy = ((t % 7f) / 7f) * (h + 180f * d) - 90f * d
        scanP.alpha = (ie * 255).toInt()
        c.save()
        c.translate(0f, sy)
        c.drawRect(0f, 0f, w, 90f * d, scanP)
        c.restore()

        // 9. glowing corner brackets frame the screen
        val m = 14f * d
        val l = 24f * d
        for (k in 0..1) {
            tickP.strokeWidth = (if (k == 0) 4.5f else 1.7f) * d
            tickP.color = Color.argb(((if (k == 0) 0.1f else 0.55f) * ie * 255).toInt(), 120, 228, 248)
            c.drawLine(m, m, m + l, m, tickP); c.drawLine(m, m, m, m + l, tickP)
            c.drawLine(w - m, m, w - m - l, m, tickP); c.drawLine(w - m, m, w - m, m + l, tickP)
            c.drawLine(m, h - m, m + l, h - m, tickP); c.drawLine(m, h - m, m, h - m - l, tickP)
            c.drawLine(w - m, h - m, w - m - l, h - m, tickP); c.drawLine(w - m, h - m, w - m, h - m - l, tickP)
        }
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val now = System.nanoTime()
        val dt = if (last == 0L) 0.016f else ((now - last) / 1e9f).coerceIn(0.001f, 0.05f)
        last = now
        t += dt

        val mode = modeSource?.invoke() ?: OrbView.IDLE
        val level = (levelSource?.invoke() ?: 0f).coerceIn(0f, 1f)
        val want = when (mode) {
            OrbView.LISTEN -> 0.25f + level * 0.75f
            OrbView.THINK -> 0.9f
            OrbView.SPEAK -> 0.4f + 0.35f * abs(sin(t * 7.3f) * cos(t * 3.1f)) + level * 0.3f
            else -> 0.12f + 0.04f * sin(t * 1.6f)
        }
        energy = lerp(energy, want, 1f - exp(-dt * (if (want > energy) 12f else 4f)))
        touchKick = lerp(touchKick, 0f, 1f - exp(-dt * 3f))
        val en = (energy + touchKick * 0.5f).coerceAtMost(1f)
        flare = lerp(flare, if (mode == OrbView.THINK) 1f else 0f, 1f - exp(-dt * 6f))

        if (mode != lastMode) {
            if (lastMode != -1 && mode != OrbView.IDLE) { shockAge[shockNext] = 0f; shockNext = (shockNext + 1) % shockAge.size }
            lastMode = mode
        }
        // resting speed = the preview (outer one turn in 40 s, inner the other way in 26 s); it speeds up with energy
        spinA += dt * (9f + 70f * en + 100f * flare)
        spinB -= dt * (13.8f + 55f * en + 130f * flare)

        // fade up out of the dark when the app opens
        val intro = (t / 1.5f).coerceIn(0f, 1f)
        val ie = 1f - (1f - intro) * (1f - intro) * (1f - intro)

        // background: oval gradient, 100% x 70% of the screen, centred at 50% 45%
        c.save()
        c.translate(w / 2f, h * 0.45f)
        c.scale(w, h * 0.7f)
        c.drawRect(-3f, -3f, 3f, 3f, bgP)
        c.restore()

        val cx = w / 2f
        val cy = if (holo) h * 0.5f else h * 0.45f
        // the preview's reactor box is 340 of 390 wide
        val size = min(w, h) * (340f / 390f) * (0.92f + 0.08f * ie) * (1f + 0.02f * en)

        drawBackdrop(c, w, h, cx, cy, size, en, ie, dt)

        c.save()
        c.translate(cx, cy)

        val pulse = 0.5f + 0.5f * sin(t * 2.6f + en * 2f)
        // depth: a soft dark rim round the reactor separates it from the background
        if (vigSize != size) {
            vigSize = size
            vigP.shader = RadialGradient(
                0f, 0f, size * 0.95f,
                intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, Color.argb(130, 0, 6, 10)),
                floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP
            )
        }
        c.drawCircle(0f, 0f, size * 0.95f, vigP)
        // glow
        layer(c, glowB, size, 0f, 1.04f + 0.06f * en, (0.9f + 0.3f * en) * ie)
        layer(c, glowB, size, 0f, 1f + 0.04f * en, (0.4f + 0.2f * en) * ie)
        // outer rings turn one way, inner rings the other
        layer(c, outerB, size, spinA, 1f, ie)
        layer(c, innerB, size, spinB, 1f, ie)
        layer(c, ticksB, size, 0f, 1f, ie)
        // triangles breathe like the preview
        layer(c, triB, size, 0f, 1f, (0.7f + 0.3f * pulse) * ie)
        // thinking: a second, white copy of the outer rings flashes on top
        if (flare > 0.02f) layer(c, outerB, size, -spinA * 1.6f, 1.03f, flare * 0.5f * ie)
        // the core grows and brightens with energy
        layer(c, coreB, size, 0f, 1f + 0.35f * en + 0.15f * flare, (0.75f + 0.25f * pulse) * ie)
        if (en > 0.55f) layer(c, coreB, size, 0f, 0.8f + 0.25f * en, (en - 0.55f) * 1.6f * ie)
        // soft bloom round the core
        layer(c, coreB, size, 0f, 1.25f + 0.35f * en, (0.38f + 0.1f * pulse) * ie)
        layer(c, coreB, size, 0f, 1.6f + 0.35f * en, (0.3f + 0.08f * pulse) * ie)

        // a light runs round the outer ring and a thinner one the other way round the inner ring; they speed up and brighten with energy
        val cometA = ((0.32f + 0.5f * en + 0.35f * flare) * ie).coerceIn(0f, 1f)
        if (cometA > 0.02f) {
            cometP.shader = cometOuter
            cometP.alpha = (cometA * 255).toInt()
            cometP.strokeWidth = size * 0.028f
            c.save()
            c.rotate(spinA * 2.2f + 40f)
            c.drawCircle(0f, 0f, size * 0.417f, cometP)
            c.restore()
            cometP.shader = cometInner
            cometP.alpha = (cometA * 0.85f * 255).toInt()
            cometP.strokeWidth = size * 0.012f
            c.save()
            c.rotate(spinB * 1.9f + 200f)
            c.drawCircle(0f, 0f, size * 0.333f, cometP)
            c.restore()
        }

        // shock rings when Zyro starts listening, thinking or speaking
        val R = size / 2f
        for (i in shockAge.indices) {
            if (shockAge[i] >= 1f) continue
            shockAge[i] += dt / 1.0f
            val f = shockAge[i].coerceIn(0f, 1f)
            line.strokeWidth = (4f * (1f - f) + 1f) * d
            line.color = Color.argb(((1f - f) * (1f - f) * 210).toInt(), 150, 240, 255)
            c.drawCircle(0f, 0f, R * (0.9f + f * 1.3f), line)
        }
        c.restore()

        if (intro < 1f) c.drawColor(Color.argb(((1f - ie) * 255).toInt(), 0, 0, 0))
        postInvalidateOnAnimation()
    }
}
