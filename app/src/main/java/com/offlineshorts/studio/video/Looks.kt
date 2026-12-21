package com.offlineshorts.studio.video

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin

/**
 * Visual styles ("looks") applied on top of any of the three video types, so every story can be told
 * as a chalkboard lesson, a retro TV broadcast, a pixel game and so on. The style ideas follow the
 * open-source stickman projects Stickman Studio and Stickman Video Director (both MIT); the code is our own.
 */
enum class Look(val id: String, val ar: String, val en: String, val swatch: Int) {
    CLASSIC("classic", "كلاسيكي", "Classic", 0xFFFFFFFF.toInt()),
    WHITEBOARD("whiteboard", "سبّورة بيضاء", "Whiteboard", 0xFFF8FAFC.toInt()),
    CHALKBOARD("chalkboard", "سبّورة طباشير", "Chalkboard", 0xFF1F3A2E.toInt()),
    SKETCH("sketch", "رسم بالرصاص", "Pencil sketch", 0xFFE7E5E4.toInt()),
    NOTEBOOK("notebook", "دفتر مدرسي", "Notebook", 0xFFFFF8E1.toInt()),
    COMIC("comic", "قصص مصورة", "Pop comic", 0xFFFACC15.toInt()),
    NEON("neon", "نيون ليلي", "Neon night", 0xFF00F0FF.toInt()),
    RETRO_TV("retro_tv", "تلفاز قديم", "Retro TV", 0xFF6B7280.toInt()),
    PIXEL("pixel", "بكسل أركيد", "Pixel arcade", 0xFF22C55E.toInt()),
    NOIR("noir", "أبيض وأسود سينمائي", "Film noir", 0xFF111111.toInt()),
    AMBER("amber", "عنبري دافئ", "Amber glow", 0xFFF59E0B.toInt()),
    BLUEPRINT("blueprint", "مخطط هندسي", "Blueprint", 0xFF1E3A8A.toInt());

    fun label(lang: String) = if (lang == "ar") ar else en

    companion object {
        fun of(id: String?) = entries.firstOrNull { it.id == id } ?: CLASSIC
    }
}

/** A video engine with a look. [FrameRenderer] applies the look after drawing the inner engine. */
class LookEngine(val inner: VideoEngine, val look: Look) : VideoEngine {
    override val duration get() = inner.duration
    override fun draw(canvas: Canvas, t: Double) = inner.draw(canvas, t)
    override fun audio() = inner.audio()

    companion object {
        fun wrap(e: VideoEngine, look: Look): VideoEngine = if (look == Look.CLASSIC) e else LookEngine(e, look)
    }
}

/** Post-processing for one output size. Overlay textures are built once and reused for every frame. */
class LookPainter(private val look: Look, private val w: Int, private val h: Int) {
    private val px = w / 1080f
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val plain = Paint()
    private val grains = HashMap<Int, Bitmap>()
    /** Average brightness of the scene is low (dark backgrounds): paper looks invert it, board looks keep it. */
    var darkScene = false
    private val dots: Bitmap by lazy { halftone((10 * px).toInt().coerceAtLeast(4)) }
    private val small: Bitmap by lazy { Bitmap.createBitmap(max(1, w / 8), max(1, h / 8), Bitmap.Config.ARGB_8888) }
    private val tiny: Bitmap by lazy { Bitmap.createBitmap(max(1, (w / (8 * px)).toInt()), max(1, (h / (8 * px)).toInt()), Bitmap.Config.ARGB_8888) }

    fun apply(src: Bitmap, dst: Canvas, t: Double) {
        val frame = floor(t * 30).toInt()
        when (look) {
            Look.CLASSIC -> dst.drawBitmap(src, 0f, 0f, null)
            Look.WHITEBOARD -> {
                boil(src, dst, t, cm { toLight(); contrast(1.25f, 0.95f); saturation(0.85f) })
                grainOver(dst, frame, 14, PorterDuff.Mode.MULTIPLY)
            }
            Look.CHALKBOARD -> {
                dst.drawColor(0xFF22392E.toInt())
                boil(src, dst, t, cm { toDark(); saturation(0.45f); scale(0.92f, 0.96f, 0.9f) }, PorterDuff.Mode.SCREEN)
                grainOver(dst, frame, 26, PorterDuff.Mode.SCREEN)
                vignette(dst, 0.55f)
            }
            Look.SKETCH -> {
                boil(src, dst, t, cm { toLight(); saturation(0f); contrast(1.3f, 1f); lift(0.15f) })
                grainOver(dst, frame, 34, PorterDuff.Mode.MULTIPLY)
                dst.drawColor(0xFFF6F0E4.toInt(), PorterDuff.Mode.MULTIPLY)
            }
            Look.NOTEBOOK -> {
                boil(src, dst, t, cm { toLight(); contrast(1.1f, 1f) })
                ruled(dst)
                dst.drawColor(0xFFFFF4D6.toInt(), PorterDuff.Mode.MULTIPLY)
                grainOver(dst, frame, 12, PorterDuff.Mode.MULTIPLY)
            }
            Look.COMIC -> {
                draw(src, dst, cm { saturation(1.55f); contrast(1.3f, 1f) })
                posterize(dst, 5)
                plain.shader = BitmapShader(dots, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
                plain.xfermode = PorterDuffXfermode(PorterDuff.Mode.MULTIPLY)
                plain.alpha = 70
                dst.drawRect(0f, 0f, w.toFloat(), h.toFloat(), plain)
                reset(plain)
                dst.drawColor(0xFFFFF6D5.toInt(), PorterDuff.Mode.MULTIPLY)
            }
            Look.NEON -> {
                draw(src, dst, cm { toDark(); saturation(1.8f); contrast(1.2f, 0.9f) })
                glow(dst, 0.9f)
                grid(dst, 0x2600F0FF, 90)
            }
            Look.RETRO_TV -> {
                // Chromatic split: red left, green centre, blue right.
                dst.drawColor(Color.BLACK)
                val off = 3f * px
                val add = Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD) }
                add.colorFilter = ColorMatrixColorFilter(cm { saturation(0.8f); channel(1f, 0f, 0f) }); dst.drawBitmap(src, -off, 0f, add)
                add.colorFilter = ColorMatrixColorFilter(cm { saturation(0.8f); channel(0f, 1f, 0f) }); dst.drawBitmap(src, 0f, 0f, add)
                add.colorFilter = ColorMatrixColorFilter(cm { saturation(0.8f); channel(0f, 0f, 1f) }); dst.drawBitmap(src, off, 0f, add)
                scanlines(dst, 4, 70)
                grainOver(dst, frame, 30, PorterDuff.Mode.SCREEN)
                // Occasional rolling bright band.
                val y = ((t * 0.35) % 1.0 * h * 1.4 - h * 0.2).toFloat()
                plain.color = 0x12FFFFFF; dst.drawRect(0f, y, w.toFloat(), y + h * 0.06f, plain); reset(plain)
                vignette(dst, 0.75f)
                bezel(dst)
            }
            Look.PIXEL -> {
                Canvas(tiny).drawBitmap(src, null, Rect(0, 0, tiny.width, tiny.height), Paint(Paint.FILTER_BITMAP_FLAG))
                posterize(tiny, 4)
                dst.drawBitmap(tiny, null, Rect(0, 0, w, h), Paint().apply { isFilterBitmap = false })
                scanlines(dst, max(2, (8 * px).toInt()), 28)
            }
            Look.NOIR -> {
                val flick = 1f + 0.04f * sin(t * 23).toFloat() * sin(t * 7.3).toFloat()
                draw(src, dst, cm { saturation(0f); contrast(1.55f, 0.85f * flick) })
                grainOver(dst, frame, 40, PorterDuff.Mode.OVERLAY)
                vignette(dst, 0.85f)
            }
            Look.AMBER -> {
                draw(src, dst, cm { saturation(0f); contrast(1.2f, 1f); duotone(0xFF2A1406.toInt(), 0xFFFFC46B.toInt()) })
                glow(dst, 0.35f)
                grainOver(dst, frame, 26, PorterDuff.Mode.OVERLAY)
                vignette(dst, 0.7f)
            }
            Look.BLUEPRINT -> {
                draw(src, dst, cm { toDark(); saturation(0f); contrast(1.3f, 1f); duotone(0xFF0B2A6F.toInt(), 0xFFE0F2FE.toInt()) })
                grid(dst, 0x33BAE6FD, 54)
                grid(dst, 0x22BAE6FD, 18)
            }
        }
    }

    // ------------------------------------------------------------------ building blocks

    private fun MatrixBuilder.toLight() { if (darkScene) lightInvert() }
    private fun MatrixBuilder.toDark() { if (!darkScene) lightInvert() }

    private fun draw(src: Bitmap, dst: Canvas, m: ColorMatrix) {
        paint.colorFilter = ColorMatrixColorFilter(m)
        dst.drawBitmap(src, 0f, 0f, paint)
        paint.colorFilter = null
    }

    /**
     * Hand-drawn "line boil": the whole picture shifts and tilts by a hair 8 times a second, like redrawn
     * animation frames. Drawn in one piece, so text and lines are never sliced.
     */
    private fun boil(src: Bitmap, dst: Canvas, t: Double, m: ColorMatrix, mode: PorterDuff.Mode? = null) {
        paint.colorFilter = ColorMatrixColorFilter(m)
        if (mode != null) paint.xfermode = PorterDuffXfermode(mode)
        val step = floor(t * 8)
        val amp = 1.5f * px
        val dx = amp * sin(step * 2.1).toFloat()
        val dy = amp * sin(step * 1.3 + 1.0).toFloat()
        val deg = 0.12f * sin(step * 1.7 + 2.0).toFloat()
        val mx = Matrix()
        // Slightly enlarged so the shifted picture never shows an empty edge.
        mx.setScale(1.006f, 1.006f, w / 2f, h / 2f)
        mx.postRotate(deg, w / 2f, h / 2f)
        mx.postTranslate(dx, dy)
        dst.drawBitmap(src, mx, paint)
        reset(paint)
    }

    @Suppress("UNUSED_PARAMETER")
    private fun grainOver(dst: Canvas, frame: Int, alpha: Int, mode: PorterDuff.Mode) {
        // The strength is baked into the texture's own alpha (some renderers ignore paint alpha with shaders).
        val grain = grains.getOrPut(alpha) { noise(256, 7, alpha) }
        val sh = BitmapShader(grain, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        val r = java.util.Random(frame * 7919L)
        sh.setLocalMatrix(Matrix().apply { setScale(max(1f, 2 * px), max(1f, 2 * px)); postTranslate(r.nextInt(256).toFloat(), r.nextInt(256).toFloat()) })
        plain.shader = sh
        dst.drawRect(0f, 0f, w.toFloat(), h.toFloat(), plain)
        reset(plain)
    }

    private fun vignette(dst: Canvas, strength: Float) {
        plain.shader = RadialGradient(w / 2f, h / 2f, h * 0.72f, intArrayOf(0x00000000, 0x00000000, Color.argb((255 * strength).toInt(), 0, 0, 0)),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        dst.drawRect(0f, 0f, w.toFloat(), h.toFloat(), plain)
        reset(plain)
    }

    private fun scanlines(dst: Canvas, every: Int, alpha: Int) {
        plain.color = Color.argb(alpha, 0, 0, 0)
        val th = max(1f, every / 2f)
        var y = 0f
        while (y < h) {
            dst.drawRect(0f, y, w.toFloat(), y + th, plain)
            y += every
        }
        reset(plain)
    }

    private fun grid(dst: Canvas, color: Int, cell: Int) {
        plain.color = color
        plain.strokeWidth = max(1f, px * 1.5f)
        val c = cell * px
        var x = 0f
        while (x < w) { dst.drawLine(x, 0f, x, h.toFloat(), plain); x += c }
        var y = 0f
        while (y < h) { dst.drawLine(0f, y, w.toFloat(), y, plain); y += c }
        reset(plain)
    }

    private fun ruled(dst: Canvas) {
        plain.xfermode = PorterDuffXfermode(PorterDuff.Mode.MULTIPLY)
        plain.strokeWidth = max(1f, 2.5f * px)
        plain.color = 0xFFB9D3F0.toInt()
        val gap = 64 * px
        var y = 180 * px
        while (y < h) { dst.drawLine(0f, y, w.toFloat(), y, plain); y += gap }
        plain.color = 0xFFF2A0A0.toInt()
        dst.drawLine(110 * px, 0f, 110 * px, h.toFloat(), plain)
        reset(plain)
    }

    private fun bezel(dst: Canvas) {
        val r = 70 * px
        val path = android.graphics.Path().apply {
            fillType = android.graphics.Path.FillType.EVEN_ODD
            addRect(0f, 0f, w.toFloat(), h.toFloat(), android.graphics.Path.Direction.CW)
            addRoundRect(RectF(14 * px, 14 * px, w - 14 * px, h - 14 * px), r, r, android.graphics.Path.Direction.CW)
        }
        plain.color = 0xFF0A0A0A.toInt()
        dst.drawPath(path, plain)
        reset(plain)
    }

    /** Soft bloom: a blurred low-res copy added on top. */
    private fun glow(dst: Canvas, strength: Float) {
        val sc = Canvas(small)
        sc.drawColor(Color.BLACK, PorterDuff.Mode.SRC)
        sc.drawBitmap(lastTarget ?: return, null, Rect(0, 0, small.width, small.height), Paint(Paint.FILTER_BITMAP_FLAG))
        val blurred = Bitmap.createScaledBitmap(Bitmap.createScaledBitmap(small, max(1, small.width / 3), max(1, small.height / 3), true), small.width, small.height, true)
        plain.xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
        plain.alpha = (255 * strength).toInt().coerceIn(0, 255)
        plain.isFilterBitmap = true
        dst.drawBitmap(blurred, null, Rect(0, 0, w, h), plain)
        reset(plain)
    }

    /** Set by [FrameRenderer] so effects that read back the frame (glow) can see it. */
    var lastTarget: Bitmap? = null

    private fun posterize(dst: Canvas, levels: Int) = lastTarget?.let { posterize(it, levels) }

    private fun posterize(b: Bitmap, levels: Int) {
        val n = b.width * b.height
        val px = IntArray(n)
        b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
        val step = 255f / (levels - 1)
        val lut = IntArray(256) { ((Math.round(it / step) * step).toInt()).coerceIn(0, 255) }
        for (i in 0 until n) {
            val c = px[i]
            px[i] = (c and 0xFF000000.toInt()) or (lut[(c shr 16) and 255] shl 16) or (lut[(c shr 8) and 255] shl 8) or lut[c and 255]
        }
        b.setPixels(px, 0, b.width, 0, 0, b.width, b.height)
    }

    private fun reset(p: Paint) {
        p.shader = null; p.xfermode = null; p.colorFilter = null; p.alpha = 255; p.color = Color.BLACK; p.strokeWidth = 0f
    }

    companion object {
        /** Film grain: random light and dark specks whose opacity is at most [strength] (0..255). */
        private fun noise(size: Int, seed: Long, strength: Int): Bitmap {
            val r = java.util.Random(seed)
            val px = IntArray(size * size) {
                val g = r.nextGaussian()
                val a = (kotlin.math.abs(g) * strength * 0.5).toInt().coerceIn(0, 255)
                if (g > 0) Color.argb(a, 255, 255, 255) else Color.argb(a, 0, 0, 0)
            }
            return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
        }

        private fun halftone(cell: Int): Bitmap {
            val b = Bitmap.createBitmap(cell, cell, Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            c.drawColor(Color.WHITE)
            c.drawCircle(cell / 2f, cell / 2f, cell * 0.28f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF9CA3AF.toInt() })
            return b
        }

        /** Builds a ColorMatrix step by step (each step is applied after the previous ones). */
        private inline fun cm(f: MatrixBuilder.() -> Unit) = MatrixBuilder().apply(f).m
    }
}

/** Small DSL over [ColorMatrix]; every call post-concatenates. */
class MatrixBuilder {
    val m = ColorMatrix()
    private fun post(a: FloatArray) = m.postConcat(ColorMatrix(a))

    fun saturation(s: Float) = m.postConcat(ColorMatrix().apply { setSaturation(s) })

    /** Contrast around mid grey, then a brightness multiplier. */
    fun contrast(c: Float, bright: Float) {
        val o = 128f * (1 - c)
        post(floatArrayOf(c * bright, 0f, 0f, 0f, o, 0f, c * bright, 0f, 0f, o, 0f, 0f, c * bright, 0f, o, 0f, 0f, 0f, 1f, 0f))
    }

    fun scale(r: Float, g: Float, b: Float) = post(floatArrayOf(r, 0f, 0f, 0f, 0f, 0f, g, 0f, 0f, 0f, 0f, 0f, b, 0f, 0f, 0f, 0f, 0f, 1f, 0f))

    fun channel(r: Float, g: Float, b: Float) = scale(r, g, b)

    /** Raises the blacks (graphite instead of ink). */
    fun lift(a: Float) = post(floatArrayOf(1 - a, 0f, 0f, 0f, 255 * a, 0f, 1 - a, 0f, 0f, 255 * a, 0f, 0f, 1 - a, 0f, 255 * a, 0f, 0f, 0f, 1f, 0f))

    /** Dark becomes light and light becomes dark, while hues stay the same (white paper -> black board). */
    fun lightInvert() {
        post(floatArrayOf(-1f, 0f, 0f, 0f, 255f, 0f, -1f, 0f, 0f, 255f, 0f, 0f, -1f, 0f, 255f, 0f, 0f, 0f, 1f, 0f))
        post(floatArrayOf(-0.574f, 1.43f, 0.144f, 0f, 0f, 0.426f, 0.43f, 0.144f, 0f, 0f, 0.426f, 1.43f, -0.856f, 0f, 0f, 0f, 0f, 0f, 1f, 0f))
    }

    /** Maps grey levels from [dark] to [light] (expects a grey input). */
    fun duotone(dark: Int, light: Int) {
        fun ch(shift: Int, c: Int) = (c shr shift) and 255
        val r0 = ch(16, dark); val g0 = ch(8, dark); val b0 = ch(0, dark)
        val r1 = ch(16, light); val g1 = ch(8, light); val b1 = ch(0, light)
        post(floatArrayOf(
            (r1 - r0) / 255f, 0f, 0f, 0f, r0.toFloat(),
            (g1 - g0) / 255f, 0f, 0f, 0f, g0.toFloat(),
            (b1 - b0) / 255f, 0f, 0f, 0f, b0.toFloat(),
            0f, 0f, 0f, 1f, 0f,
        ))
    }
}
