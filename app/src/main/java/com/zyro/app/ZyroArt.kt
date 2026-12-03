package com.zyro.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.util.Base64
import android.util.Log

/**
 * Provides Zyro's visual emblem/avatar with lazy in-memory caching.
 * Supports optional Base64 input and falls back cleanly to a crisp vector-drawn
 * emblem bitmap so rendering never fails if no external asset is present.
 */
object ZyroArt {

    private const val TAG = "ZyroArt"

    @Volatile
    private var cachedEmblem: Bitmap? = null

    /**
     * Returns a cached emblem [Bitmap] of the requested square [size] in pixels.
     */
    fun getEmblem(size: Int = 512, base64Source: String? = null): Bitmap {
        val safeSize = size.coerceIn(64, 2048)
        cachedEmblem?.let { existing ->
            if (!existing.isRecycled && existing.width == safeSize && existing.height == safeSize) {
                return existing
            }
        }

        val decoded = base64Source?.let { decodeBase64Safely(it) }
        val result = if (decoded != null) {
            Bitmap.createScaledBitmap(decoded, safeSize, safeSize, true).also {
                if (decoded != it && !decoded.isRecycled) {
                    decoded.recycle()
                }
            }
        } else {
            createZyroVectorBitmap(safeSize)
        }

        cachedEmblem = result
        return result
    }

    /**
     * Decodes a Base64 string (with or without data-URI prefix) without throwing.
     */
    fun decodeBase64Safely(rawBase64: String): Bitmap? {
        return try {
            val cleaned = rawBase64
                .substringAfter(",", rawBase64)
                .replace("\\s".toRegex(), "")
            if (cleaned.isEmpty()) return null

            val bytes = Base64.decode(cleaned, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (e: Exception) {
            Log.w(TAG, "Base64 decode failed, using fallback emblem", e)
            null
        }
    }

    /**
     * Clears any cached bitmap reference.
     */
    fun clearCache() {
        cachedEmblem?.let {
            if (!it.isRecycled) {
                it.recycle()
            }
        }
        cachedEmblem = null
    }

    private fun createZyroVectorBitmap(size: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val center = size / 2f
        val radius = size * 0.44f

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f,
                0f,
                size.toFloat(),
                size.toFloat(),
                intArrayOf(
                    Color.parseColor("#0F172A"),
                    Color.parseColor("#1E1B4B"),
                    Color.parseColor("#0EA5E9")
                ),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(center, center, radius, bgPaint)

        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#38BDF8")
            style = Paint.Style.STROKE
            strokeWidth = size * 0.025f
        }
        canvas.drawCircle(center, center, radius * 0.88f, ringPaint)

        val zPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = size * 0.055f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        val left = center - radius * 0.36f
        val right = center + radius * 0.36f
        val top = center - radius * 0.34f
        val bottom = center + radius * 0.34f

        canvas.drawLine(left, top, right, top, zPaint)
        canvas.drawLine(right, top, left, bottom, zPaint)
        canvas.drawLine(left, bottom, right, bottom, zPaint)

        return bitmap
    }
}