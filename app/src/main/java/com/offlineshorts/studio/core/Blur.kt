package com.offlineshorts.studio.core

import android.graphics.Bitmap
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * A fast Gaussian blur (three box passes) on a single-channel float image. Used for the soft
 * spotlights and car shadows: it is deterministic and does not depend on GPU support.
 */
object Blur {
    private fun boxes(sigma: Double, n: Int = 3): IntArray {
        val wIdeal = sqrt(12 * sigma * sigma / n + 1)
        var wl = floor(wIdeal).toInt()
        if (wl % 2 == 0) wl--
        val wu = wl + 2
        val mIdeal = (12 * sigma * sigma - n * wl * wl - 4 * n * wl - 3 * n) / (-4 * wl - 4)
        val m = mIdeal.roundToInt()
        return IntArray(n) { if (it < m) wl else wu }
    }

    fun gaussian(src: FloatArray, w: Int, h: Int, sigma: Double): FloatArray {
        if (sigma < 0.5) return src.copyOf()
        var a = src.copyOf()
        var b = FloatArray(src.size)
        for (bs in boxes(sigma)) {
            val r = (bs - 1) / 2
            boxH(a, b, w, h, r)
            boxV(b, a, w, h, r)
        }
        return a
    }

    private fun boxH(s: FloatArray, d: FloatArray, w: Int, h: Int, r: Int) {
        val inv = 1f / (r + r + 1)
        for (y in 0 until h) {
            val row = y * w
            var acc = 0f
            for (k in -r..r) acc += s[row + min(w - 1, max(0, k))]
            for (x in 0 until w) {
                d[row + x] = acc * inv
                acc += s[row + min(w - 1, x + r + 1)] - s[row + max(0, x - r)]
            }
        }
    }

    private fun boxV(s: FloatArray, d: FloatArray, w: Int, h: Int, r: Int) {
        val inv = 1f / (r + r + 1)
        for (x in 0 until w) {
            var acc = 0f
            for (k in -r..r) acc += s[min(h - 1, max(0, k)) * w + x]
            for (y in 0 until h) {
                d[y * w + x] = acc * inv
                acc += s[min(h - 1, y + r + 1) * w + x] - s[max(0, y - r) * w + x]
            }
        }
    }

    /** Alpha channel of a bitmap as 0..255 floats. */
    fun alphaOf(bmp: Bitmap): FloatArray {
        val px = IntArray(bmp.width * bmp.height)
        bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        return FloatArray(px.size) { ((px[it] ushr 24) and 0xff).toFloat() }
    }

    /** Builds an opaque RGB bitmap: colour * mask/255 * strength (like Image.merge of point()). */
    fun tint(mask: FloatArray, w: Int, h: Int, r: Int, g: Int, b: Int, strength: Double): Bitmap {
        val px = IntArray(w * h) {
            val m = mask[it] / 255f * strength.toFloat()
            val rr = (m * r).toInt().coerceIn(0, 255)
            val gg = (m * g).toInt().coerceIn(0, 255)
            val bb = (m * b).toInt().coerceIn(0, 255)
            (0xff shl 24) or (rr shl 16) or (gg shl 8) or bb
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    /** Blurred alpha copy: colour (r,g,b) with alpha = blurred mask (for shadows). */
    fun shadow(mask: FloatArray, w: Int, h: Int, color: Int): Bitmap {
        val rgb = color and 0xffffff
        val px = IntArray(w * h) { (mask[it].toInt().coerceIn(0, 255) shl 24) or rgb }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }
}
