package com.offlineshorts.studio.core

import android.content.res.AssetManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import kotlin.math.max

/** Output stage size used by every engine (portrait 9:16). Engines always draw in these units. */
const val STAGE_W = 1080
const val STAGE_H = 1920

/** Colour helpers shared by all engines. */
object Col {
    fun hex(c: String): Int {
        var s = c.trim().removePrefix("#")
        if (s.length == 3) s = s.map { "$it$it" }.joinToString("")
        return Color.rgb(s.substring(0, 2).toInt(16), s.substring(2, 4).toInt(16), s.substring(4, 6).toInt(16))
    }

    fun rgb(r: Int, g: Int, b: Int) = Color.rgb(r.coerceIn(0, 255), g.coerceIn(0, 255), b.coerceIn(0, 255))

    fun withAlpha(c: Int, a: Int) = Color.argb(a.coerceIn(0, 255), Color.red(c), Color.green(c), Color.blue(c))

    fun mix(a: Int, b: Int, t: Double): Int = rgb(
        (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt(),
        (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt(),
        (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt(),
    )

    fun shade(c: Int, k: Double) = rgb((Color.red(c) * k).toInt(), (Color.green(c) * k).toInt(), (Color.blue(c) * k).toInt())
}

/** True when the text holds Arabic (or other right-to-left) letters. */
fun isRtl(s: String): Boolean = s.any { ch ->
    val b = Character.getDirectionality(ch)
    b == Character.DIRECTIONALITY_RIGHT_TO_LEFT || b == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC
}

/**
 * Font families of the original skills (Inter, DejaVu Sans Mono) plus Cairo for Arabic.
 * Every text call goes through [Fonts.forText], so Arabic words automatically use Cairo.
 */
object Fonts {
    enum class Face { BLACK, BOLD, ITALIC, MONO }

    private val cache = HashMap<String, Typeface>()
    private var assets: AssetManager? = null
    private var dir: java.io.File? = null

    fun init(am: AssetManager) {
        assets = am
    }

    /** Load the fonts from a folder instead of the APK assets (used by the JVM render tests). */
    fun initFromDir(folder: java.io.File) {
        dir = folder
    }

    private fun load(key: String, block: () -> Typeface): Typeface = synchronized(cache) {
        cache.getOrPut(key) { runCatching(block).getOrElse { Typeface.DEFAULT_BOLD } }
    }

    fun latin(face: Face): Typeface {
        val file = when (face) {
            Face.BLACK -> "Inter-Black.otf"
            Face.BOLD -> "Inter-Bold.otf"
            Face.ITALIC -> "Inter-ExtraBoldItalic.otf"
            Face.MONO -> "DejaVuSansMono-Bold.ttf"
        }
        dir?.let { d -> return load(file) { Typeface.createFromFile(java.io.File(d, file)) } }
        val am = assets ?: return Typeface.DEFAULT_BOLD
        return load(file) { Typeface.createFromAsset(am, "fonts/$file") }
    }

    fun arabic(weight: Int = 900): Typeface {
        dir?.let { d ->
            return load("cairo$weight") {
                Typeface.Builder(java.io.File(d, "Cairo.ttf")).setFontVariationSettings("'wght' $weight").build() ?: Typeface.DEFAULT_BOLD
            }
        }
        val am = assets ?: return Typeface.DEFAULT_BOLD
        return load("cairo$weight") {
            Typeface.Builder(am, "fonts/Cairo.ttf").setFontVariationSettings("'wght' $weight").build()
                ?: Typeface.DEFAULT_BOLD
        }
    }

    fun forText(text: String, face: Face): Typeface =
        if (isRtl(text)) arabic(if (face == Face.BOLD || face == Face.MONO) 800 else 900) else latin(face)
}

/** Small text helpers that mirror Pillow's anchors ('mm', 'lm', 'la'). */
object TextKit {
    fun paint(face: Fonts.Face, size: Float, text: String, color: Int = Color.WHITE): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Fonts.forText(text, face)
            textSize = size
            this.color = color
        }

    fun width(text: String, p: Paint): Float = p.measureText(text)

    /** Baseline for a vertical-middle anchor ('m'). */
    fun middleBaseline(cy: Float, p: Paint): Float {
        val fm = p.fontMetrics
        return cy - (fm.ascent + fm.descent) / 2f
    }

    /** Baseline for a top anchor ('a' = ascender). */
    fun topBaseline(top: Float, p: Paint): Float = top - p.fontMetrics.ascent

    /**
     * Draws text with an outline, like Pillow's stroke_width (radius, in px).
     */
    fun drawStroked(c: Canvas, text: String, x: Float, y: Float, p: Paint, stroke: Float, strokeColor: Int) {
        if (stroke > 0f) {
            val sp = Paint(p).apply {
                style = Paint.Style.STROKE
                strokeWidth = stroke * 2f
                strokeJoin = Paint.Join.ROUND
                strokeCap = Paint.Cap.ROUND
                color = strokeColor
                alpha = Color.alpha(strokeColor) * p.alpha / 255
            }
            c.drawText(text, x, y, sp)
        }
        c.drawText(text, x, y, p)
    }

    /** Draw text centred on (cx, cy) like Pillow anchor 'mm'. */
    fun center(c: Canvas, text: String, cx: Float, cy: Float, p: Paint, stroke: Float = 0f, strokeColor: Int = Color.BLACK) {
        val w = p.measureText(text)
        drawStroked(c, text, cx - w / 2f, middleBaseline(cy, p), p, stroke, strokeColor)
    }
}

/**
 * A pen that mirrors the Pillow helpers of the skills: lines with round caps, ellipses whose
 * outline sits inside the box (Pillow style), polygons with a stroked outline, arcs, rounded rects.
 * Coordinates are whatever the canvas matrix says (engines set world transforms on the canvas).
 */
class Pen(var canvas: Canvas) {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()
    private val rect = RectF()

    private fun alphaOf(color: Int, alpha: Int) = Col.withAlpha(color, Color.alpha(color) * alpha / 255)

    fun line(pts: List<Pair<Double, Double>>, width: Double, color: Int, alpha: Int = 255, caps: Boolean = true) {
        if (pts.isEmpty()) return
        stroke.color = alphaOf(color, alpha)
        stroke.strokeWidth = width.toFloat()
        stroke.strokeCap = if (caps) Paint.Cap.ROUND else Paint.Cap.BUTT
        path.reset()
        path.moveTo(pts[0].first.toFloat(), pts[0].second.toFloat())
        for (i in 1 until pts.size) path.lineTo(pts[i].first.toFloat(), pts[i].second.toFloat())
        if (pts.size == 1) path.lineTo(pts[0].first.toFloat() + 0.01f, pts[0].second.toFloat())
        canvas.drawPath(path, stroke)
    }

    fun line(x0: Double, y0: Double, x1: Double, y1: Double, width: Double, color: Int, alpha: Int = 255, caps: Boolean = true) =
        line(listOf(x0 to y0, x1 to y1), width, color, alpha, caps)

    fun poly(pts: List<Pair<Double, Double>>, fillColor: Int?, outline: Int? = null, width: Double = 0.0, alpha: Int = 255) {
        path.reset()
        path.moveTo(pts[0].first.toFloat(), pts[0].second.toFloat())
        for (i in 1 until pts.size) path.lineTo(pts[i].first.toFloat(), pts[i].second.toFloat())
        path.close()
        if (fillColor != null) {
            fill.color = alphaOf(fillColor, alpha)
            canvas.drawPath(path, fill)
        }
        if (outline != null && width > 0) {
            stroke.color = alphaOf(outline, alpha)
            stroke.strokeWidth = width.toFloat()
            stroke.strokeCap = Paint.Cap.ROUND
            canvas.drawPath(path, stroke)
        }
    }

    /** Pillow-style ellipse from a bounding box: outline is drawn inside the box. */
    fun ellipseBox(x0: Double, y0: Double, x1: Double, y1: Double, fillColor: Int?, outline: Int? = null, width: Double = 0.0, alpha: Int = 255) {
        rect.set(x0.toFloat(), y0.toFloat(), x1.toFloat(), y1.toFloat())
        rect.sort()
        if (fillColor != null) {
            fill.color = alphaOf(fillColor, alpha)
            canvas.drawOval(rect, fill)
        }
        if (outline != null && width > 0) {
            val h = (width / 2).toFloat()
            rect.inset(h, h)
            stroke.color = alphaOf(outline, alpha)
            stroke.strokeWidth = width.toFloat()
            canvas.drawOval(rect, stroke)
        }
    }

    fun ellipse(cx: Double, cy: Double, rx: Double, ry: Double, fillColor: Int?, outline: Int? = null, width: Double = 0.0, alpha: Int = 255) =
        ellipseBox(cx - rx, cy - ry, cx + rx, cy + ry, fillColor, outline, width, alpha)

    fun circle(cx: Double, cy: Double, r: Double, fillColor: Int?, outline: Int? = null, width: Double = 0.0, alpha: Int = 255) =
        ellipse(cx, cy, r, r, fillColor, outline, width, alpha)

    /** Pillow arc: angles in degrees, clockwise from 3 o'clock; stroke inside the box. */
    fun arc(cx: Double, cy: Double, rx: Double, ry: Double, a0: Double, a1: Double, width: Double, color: Int) {
        val h = width / 2
        rect.set((cx - rx + h).toFloat(), (cy - ry + h).toFloat(), (cx + rx - h).toFloat(), (cy + ry - h).toFloat())
        rect.sort()
        stroke.color = color
        stroke.strokeWidth = width.toFloat()
        stroke.strokeCap = Paint.Cap.BUTT
        canvas.drawArc(rect, a0.toFloat(), (a1 - a0).toFloat(), false, stroke)
    }

    fun rect(x0: Double, y0: Double, x1: Double, y1: Double, fillColor: Int?, outline: Int? = null, width: Double = 0.0, r: Double = 0.0, alpha: Int = 255) {
        rect.set(x0.toFloat(), y0.toFloat(), x1.toFloat(), y1.toFloat())
        rect.sort()
        if (fillColor != null) {
            fill.color = alphaOf(fillColor, alpha)
            if (r > 0) canvas.drawRoundRect(rect, r.toFloat(), r.toFloat(), fill) else canvas.drawRect(rect, fill)
        }
        if (outline != null && width > 0) {
            val h = (width / 2).toFloat()
            rect.inset(h, h)
            stroke.color = alphaOf(outline, alpha)
            stroke.strokeWidth = width.toFloat()
            stroke.strokeJoin = Paint.Join.MITER
            val rr = max(0.0, r - width / 2).toFloat()
            if (r > 0) canvas.drawRoundRect(rect, rr, rr, stroke) else canvas.drawRect(rect, stroke)
            stroke.strokeJoin = Paint.Join.ROUND
        }
    }
}

typealias Pt = Pair<Double, Double>

fun pt(x: Number, y: Number): Pt = x.toDouble() to y.toDouble()
