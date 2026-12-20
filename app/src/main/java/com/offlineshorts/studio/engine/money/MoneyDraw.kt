package com.offlineshorts.studio.engine.money

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import com.offlineshorts.studio.core.Blur
import com.offlineshorts.studio.core.Col
import com.offlineshorts.studio.core.Fonts
import com.offlineshorts.studio.core.Pen
import com.offlineshorts.studio.core.Pt
import com.offlineshorts.studio.core.TextKit
import com.offlineshorts.studio.core.isRtl
import com.offlineshorts.studio.core.pt
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** Port of the money skill's draw.py: dark stage, spotlights, white stickmen and growing props. */
object MoneyDraw {
    const val W = 1080
    const val H = 1920
    const val GROUND = 1240.0

    val COL: Map<String, Int> = mapOf(
        "bg" to Col.rgb(10, 10, 12), "floor" to Col.rgb(20, 20, 23), "line" to Col.rgb(58, 58, 64),
        "white" to Col.rgb(238, 238, 232), "gray" to Col.rgb(120, 120, 128), "dim" to Col.rgb(78, 78, 86),
        "gold" to Col.rgb(232, 184, 58), "gold2" to Col.rgb(170, 122, 28), "red" to Col.rgb(214, 52, 52), "green" to Col.rgb(66, 146, 92),
        "green2" to Col.rgb(40, 98, 60), "pot" to Col.rgb(170, 84, 52), "brick" to Col.rgb(122, 58, 40), "paper" to Col.rgb(236, 232, 220),
        "blue" to Col.rgb(90, 150, 230), "cyan" to Col.rgb(70, 210, 220), "pink" to Col.rgb(230, 80, 170), "yellow" to Col.rgb(245, 210, 80),
    )
    val TOK = mapOf('*' to "red", '^' to "gold", '_' to "green", '~' to "blue")

    fun c(name: String): Int = COL[name] ?: runCatching { Col.hex(name) }.getOrDefault(Color.WHITE)

    // ------------------------------------------------------------------ stage (static)
    fun stageBase(kind: String, seed: Int = 1): Bitmap {
        val img = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val cv = Canvas(img)
        cv.drawColor(c("bg"))
        val p = Pen(cv)
        var y = 0
        while (y < GROUND) {
            val v = (10 + 8 * (y / GROUND)).toInt()
            p.rect(0.0, y.toDouble(), W.toDouble(), y + 9.0, Col.rgb(v, v, v + 2))
            y += 8
        }
        p.rect(0.0, GROUND, W.toDouble(), H.toDouble(), c("floor"))
        y = GROUND.toInt()
        while (y < GROUND + 120) {
            val a = 1 - (y - GROUND) / 120
            val v = (20 + 14 * a).toInt()
            p.rect(0.0, y.toDouble(), W.toDouble(), y + 5.0, Col.rgb(v, v, v + 3))
            y += 4
        }
        p.line(0.0, GROUND, W.toDouble(), GROUND, 3.0, c("line"), caps = false)
        val rnd = Random(seed.toLong())
        repeat(70) {
            val x = rnd.nextInt(W).toDouble()
            val yy = (180 + rnd.nextInt((GROUND - 40 - 180).toInt())).toDouble()
            val v = 22 + rnd.nextInt(18)
            p.ellipseBox(x, yy, x + 2, yy + 2, Col.rgb(v, v, v))
        }
        if (kind == "houses") for ((x0, x1) in listOf(60 to 520, 560 to 1020)) house(p, x0.toDouble(), x1.toDouble())
        if (kind == "street") {
            p.line(920.0, 560.0, 920.0, GROUND, 9.0, Col.rgb(70, 70, 76), caps = false)
            p.line(920.0, 560.0, 880.0, 548.0, 9.0, Col.rgb(70, 70, 76), caps = false)
            p.rect(846.0, 540.0, 892.0, 560.0, Col.rgb(96, 96, 104), r = 6.0)
        }
        return img
    }

    private fun house(p: Pen, x0: Double, x1: Double) {
        val top = GROUND - 470
        val c = Col.rgb(88, 88, 96)
        p.rect(x0, top, x1, GROUND, null, c, 6.0)
        val mid = (x0 + x1) / 2
        p.poly(listOf(pt(x0 - 26, top + 3), pt(mid, top - 120), pt(x1 + 26, top + 3)), null, c, 6.0)
        p.line(x0 - 26, top + 3, x1 + 26, top + 3, 6.0, c, caps = false)
        p.rect(x0 + 6, top + 6, x1 - 6, GROUND - 3, Col.rgb(16, 16, 19))
        val wx = x0 + 40
        val wc = Col.rgb(70, 70, 78)
        p.rect(wx, top + 70, wx + 90, top + 160, null, wc, 5.0)
        p.line(wx + 45, top + 70, wx + 45, top + 160, 4.0, wc, caps = false)
        p.line(wx, top + 115, wx + 90, top + 115, 4.0, wc, caps = false)
        p.line(mid, top + 6, mid, top + 40, 3.0, wc, caps = false)
    }

    // ------------------------------------------------------------------ lights
    private const val HW = W / 2
    private const val HH = H / 2

    private fun maskCanvas(block: (Canvas, Paint) -> Unit): FloatArray {
        val bmp = Bitmap.createBitmap(HW, HH, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        block(Canvas(bmp), paint)
        val a = Blur.alphaOf(bmp)
        bmp.recycle()
        return a
    }

    private fun toFull(half: Bitmap): Bitmap {
        val full = Bitmap.createScaledBitmap(half, W, H, true)
        if (full != half) half.recycle()
        return full
    }

    private fun cone(apex: Pt, halfTop: Double, halfBottom: Double, bottomY: Double, color: Int, blur: Double = 38.0, strength: Double, pool: Boolean = true): Bitmap {
        val ax = apex.first / 2
        val ay = apex.second / 2
        val by = bottomY / 2
        var m = maskCanvas { cv, pp ->
            val path = Path()
            path.moveTo((ax - halfTop / 2).toFloat(), ay.toFloat())
            path.lineTo((ax + halfTop / 2).toFloat(), ay.toFloat())
            path.lineTo((ax + halfBottom / 2).toFloat(), by.toFloat())
            path.lineTo((ax - halfBottom / 2).toFloat(), by.toFloat())
            path.close()
            cv.drawPath(path, pp)
            if (pool) cv.drawOval((ax - halfBottom / 1.6).toFloat(), (by - 22).toFloat(), (ax + halfBottom / 1.6).toFloat(), (by + 26).toFloat(), pp)
        }
        m = Blur.gaussian(m, HW, HH, blur / 2)
        for (y in 0 until HH) {
            val v = 255.0 * (1 - y.toDouble() / (HH - 1))
            val g = (120 + v * 135 / 255) / 255.0
            for (x in 0 until HW) m[y * HW + x] = (m[y * HW + x] * g).toFloat()
        }
        return toFull(Blur.tint(m, HW, HH, Color.red(color), Color.green(color), Color.blue(color), strength))
    }

    private fun glow(x: Double, y: Double, r: Double, color: Int, strength: Double): Bitmap {
        var m = maskCanvas { cv, pp -> cv.drawOval((x / 2 - r / 2).toFloat(), (y / 2 - r / 2).toFloat(), (x / 2 + r / 2).toFloat(), (y / 2 + r / 2).toFloat(), pp) }
        m = Blur.gaussian(m, HW, HH, r / 3)
        return toFull(Blur.tint(m, HW, HH, Color.red(color), Color.green(color), Color.blue(color), strength))
    }

    private fun addBitmaps(a: Bitmap, b: Bitmap): Bitmap {
        val cv = Canvas(a)
        cv.drawBitmap(b, 0f, 0f, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD) })
        b.recycle()
        return a
    }

    /** Pre-built light layers; each frame adds them with a 0-1 intensity. */
    class Lights(kind: String) {
        private val L = HashMap<String, Bitmap>()
        private val disco = ArrayList<Bitmap>()
        private val addPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD) }

        init {
            when (kind) {
                "street" -> {
                    L["lamp"] = addBitmaps(cone(pt(868, 560), 30.0, 430.0, GROUND, Col.rgb(255, 214, 150), strength = 0.36), glow(868.0, 556.0, 80.0, Col.rgb(255, 230, 180), 0.8))
                    L["spot"] = cone(pt(300, 300), 24.0, 520.0, GROUND, Col.rgb(220, 220, 235), strength = 0.42)
                    L["spotR"] = cone(pt(760, 300), 24.0, 520.0, GROUND, Col.rgb(220, 220, 235), strength = 0.42)
                }
                "houses" -> {
                    L["spotL"] = cone(pt(290, GROUND - 430), 20.0, 380.0, GROUND, Col.rgb(255, 222, 170), strength = 0.5)
                    L["spotR"] = cone(pt(790, GROUND - 430), 20.0, 380.0, GROUND, Col.rgb(255, 222, 170), strength = 0.5)
                }
                else -> L["spot"] = cone(pt(470, 300), 24.0, 560.0, GROUND, Col.rgb(235, 225, 205), strength = 0.32)
            }
            val apex = if (kind != "houses") pt(250, 330) else pt(290, GROUND - 430)
            for ((col, dx) in listOf(Col.rgb(230, 70, 170) to -230, Col.rgb(245, 210, 70) to 0, Col.rgb(70, 200, 230) to 230)) {
                val ax = apex.first / 2
                val ay = apex.second / 2
                val bx = ax + dx / 2.0
                var m = maskCanvas { cv, pp ->
                    val path = Path()
                    path.moveTo((ax - 6).toFloat(), ay.toFloat())
                    path.lineTo((ax + 6).toFloat(), ay.toFloat())
                    path.lineTo((bx + 70).toFloat(), (GROUND / 2).toFloat())
                    path.lineTo((bx - 70).toFloat(), (GROUND / 2).toFloat())
                    path.close()
                    cv.drawPath(path, pp)
                }
                m = Blur.gaussian(m, HW, HH, 16.0)
                disco += toFull(Blur.tint(m, HW, HH, Color.red(col), Color.green(col), Color.blue(col), 0.42))
            }
            L["moon"] = glow(170.0, 300.0, 110.0, Col.rgb(190, 190, 225), 0.45)
        }

        private fun add(cv: Canvas, layer: Bitmap, v: Double) {
            val q = ((v * 20).roundToInt() / 20.0).toFloat()
            if (q <= 0f) return
            val cm = ColorMatrix().apply { setScale(q, q, q, 1f) }
            addPaint.colorFilter = ColorMatrixColorFilter(cm)
            cv.drawBitmap(layer, 0f, 0f, addPaint)
        }

        fun apply(cv: Canvas, levels: Map<String, Double>, t: Double) {
            for ((k, v) in levels) {
                if (v <= 0.02) continue
                if (k == "disco") {
                    for ((i, lay) in disco.withIndex()) add(cv, lay, v * (0.55 + 0.45 * sin(t * 3.1 + i * 2.1)))
                } else L[k]?.let { add(cv, it, min(1.0, v)) }
            }
        }
    }

    // ------------------------------------------------------------------ stickman
    val POSES: Map<String, Map<String, Pt>> = run {
        fun p(vararg v: Pair<String, Pair<Int, Int>>) = v.associate { (k, xy) -> k to pt(xy.first, xy.second) }
        mapOf(
            "stand" to p("hip" to (0 to -112), "neck" to (0 to -198), "head" to (0 to -232), "ae" to (14 to -156), "ah" to (18 to -112), "be" to (-14 to -156), "bh" to (-18 to -112), "ak" to (9 to -56), "af" to (16 to 0), "bk" to (-9 to -56), "bf" to (-16 to 0)),
            "give" to p("hip" to (0 to -112), "neck" to (2 to -198), "head" to (4 to -232), "ae" to (36 to -170), "ah" to (72 to -160), "be" to (-14 to -156), "bh" to (-18 to -112), "ak" to (9 to -56), "af" to (16 to 0), "bk" to (-9 to -56), "bf" to (-16 to 0)),
            "toss" to p("hip" to (0 to -112), "neck" to (4 to -198), "head" to (8 to -232), "ae" to (30 to -236), "ah" to (46 to -282), "be" to (-24 to -166), "bh" to (-44 to -138), "ak" to (12 to -56), "af" to (20 to 0), "bk" to (-8 to -56), "bf" to (-16 to 0)),
            "dance_a" to p("hip" to (-6 to -108), "neck" to (4 to -194), "head" to (8 to -228), "ae" to (34 to -230), "ah" to (40 to -278), "be" to (-34 to -170), "bh" to (-58 to -196), "ak" to (14 to -58), "af" to (22 to 0), "bk" to (-18 to -50), "bf" to (-16 to 0)),
            "dance_b" to p("hip" to (6 to -108), "neck" to (-4 to -194), "head" to (-8 to -228), "ae" to (34 to -170), "ah" to (58 to -196), "be" to (-34 to -230), "bh" to (-40 to -278), "ak" to (18 to -50), "af" to (16 to 0), "bk" to (-14 to -58), "bf" to (-22 to 0)),
            "plant" to p("hip" to (-6 to -66), "neck" to (30 to -140), "head" to (48 to -168), "ae" to (52 to -96), "ah" to (70 to -40), "be" to (22 to -100), "bh" to (30 to -60), "ak" to (34 to -54), "af" to (26 to 0), "bk" to (-26 to -36), "bf" to (-36 to 0)),
            "tend" to p("hip" to (0 to -112), "neck" to (10 to -196), "head" to (18 to -228), "ae" to (40 to -150), "ah" to (74 to -128), "be" to (16 to -150), "bh" to (40 to -122), "ak" to (9 to -56), "af" to (16 to 0), "bk" to (-9 to -56), "bf" to (-16 to 0)),
            "sad" to p("hip" to (0 to -108), "neck" to (8 to -186), "head" to (24 to -210), "ae" to (12 to -146), "ah" to (14 to -100), "be" to (-4 to -146), "bh" to (-8 to -100), "ak" to (12 to -54), "af" to (16 to 0), "bk" to (-6 to -54), "bf" to (-16 to 0)),
            "cheer" to p("hip" to (0 to -112), "neck" to (0 to -198), "head" to (0 to -232), "ae" to (34 to -238), "ah" to (54 to -280), "be" to (-34 to -238), "bh" to (-54 to -280), "ak" to (9 to -56), "af" to (16 to 0), "bk" to (-9 to -56), "bf" to (-16 to 0)),
            "think" to p("hip" to (0 to -112), "neck" to (0 to -198), "head" to (2 to -232), "ae" to (30 to -150), "ah" to (14 to -212), "be" to (-16 to -154), "bh" to (8 to -140), "ak" to (9 to -56), "af" to (16 to 0), "bk" to (-9 to -56), "bf" to (-16 to 0)),
            "phone" to p("hip" to (0 to -62), "neck" to (8 to -144), "head" to (22 to -170), "ae" to (36 to -96), "ah" to (52 to -130), "be" to (18 to -100), "bh" to (46 to -128), "ak" to (60 to -70), "af" to (88 to -10), "bk" to (54 to -62), "bf" to (78 to 0)),
            "beg" to p("hip" to (0 to -104), "neck" to (14 to -184), "head" to (30 to -206), "ae" to (40 to -142), "ah" to (74 to -138), "be" to (0 to -146), "bh" to (-4 to -100), "ak" to (14 to -52), "af" to (18 to 0), "bk" to (-4 to -54), "bf" to (-16 to 0)),
            "walk_a" to p("hip" to (0 to -110), "neck" to (6 to -196), "head" to (10 to -230), "ae" to (-10 to -156), "ah" to (-24 to -112), "be" to (24 to -154), "bh" to (40 to -116), "ak" to (22 to -58), "af" to (34 to 0), "bk" to (-12 to -54), "bf" to (-30 to 0)),
            "walk_b" to p("hip" to (0 to -110), "neck" to (6 to -196), "head" to (10 to -230), "ae" to (24 to -154), "ah" to (40 to -116), "be" to (-10 to -156), "bh" to (-24 to -112), "ak" to (-12 to -54), "af" to (-30 to 0), "bk" to (22 to -58), "bf" to (34 to 0)),
            "carry" to p("hip" to (0 to -112), "neck" to (0 to -198), "head" to (0 to -232), "ae" to (30 to -164), "ah" to (44 to -192), "be" to (24 to -164), "bh" to (36 to -192), "ak" to (9 to -56), "af" to (16 to 0), "bk" to (-9 to -56), "bf" to (-16 to 0)),
        )
    }
    private val JOINTS = POSES.getValue("stand").keys.toList()
    private val ANIM = mapOf("dance" to Triple("dance_a", "dance_b", 2.2), "walk" to Triple("walk_a", "walk_b", 3.0))
    val POSE_NAMES = listOf("stand", "give", "toss", "dance", "walk", "plant", "tend", "sad", "cheer", "think", "phone", "beg", "carry")

    fun poseAt(name: String, t: Double): Map<String, Pt> {
        ANIM[name]?.let { (a, b, hz) -> return blend(POSES.getValue(a), POSES.getValue(b), 0.5 + 0.5 * sin(t * hz * PI)) }
        return POSES[name] ?: POSES.getValue("stand")
    }

    fun blend(p: Map<String, Pt>, q: Map<String, Pt>, u: Double): Map<String, Pt> =
        JOINTS.associateWith { j -> pt(p.getValue(j).first + (q.getValue(j).first - p.getValue(j).first) * u, p.getValue(j).second + (q.getValue(j).second - p.getValue(j).second) * u) }

    fun stickman(p: Pen, x: Double, pose: Map<String, Pt>, face: Int = 1, tone: Int = c("white"), scale: Double = 1.0, alpha: Int = 255, bob: Double = 0.0, headR: Double = 31.0) {
        val w = 16 * scale
        val bobbed = setOf("neck", "head", "ae", "be", "ah", "bh")
        val P = pose.mapValues { (j, v) -> pt(x + v.first * face * scale, GROUND + (v.second + if (j in bobbed) bob else 0.0) * scale) }
        p.ellipseBox(x - 40 * scale, GROUND - 6, x + 40 * scale, GROUND + 8, Color.BLACK, alpha = (110 * alpha / 255.0).toInt())
        val dark = Col.shade(tone, 0.82)
        for ((a, b, cc) in listOf(Triple("neck", "be", "bh"), Triple("hip", "bk", "bf"))) p.line(listOf(P.getValue(a), P.getValue(b), P.getValue(cc)), w, dark, alpha)
        p.line(listOf(P.getValue("neck"), P.getValue("hip")), w * 1.05, tone, alpha)
        for ((a, b, cc) in listOf(Triple("hip", "ak", "af"), Triple("neck", "ae", "ah"))) p.line(listOf(P.getValue(a), P.getValue(b), P.getValue(cc)), w, tone, alpha)
        val (hx, hy) = P.getValue("head")
        p.circle(hx, hy, headR * scale, tone, alpha = alpha)
    }

    fun lying(p: Pen, x: Double, y: Double, tone: Int, face: Int) {
        val pts = mapOf(
            "head" to pt(x - 86 * face, y - 30), "neck" to pt(x - 54 * face, y - 12), "hip" to pt(x + 26 * face, y - 4),
            "k" to pt(x + 70 * face, y - 34), "f" to pt(x + 118 * face, y - 20), "e" to pt(x - 20 * face, y - 52), "h" to pt(x - 58 * face, y - 62),
        )
        p.line(listOf(pts.getValue("neck"), pts.getValue("hip")), 16.0, tone)
        p.line(listOf(pts.getValue("hip"), pts.getValue("k"), pts.getValue("f")), 16.0, tone)
        p.line(listOf(pts.getValue("neck"), pts.getValue("e"), pts.getValue("h")), 16.0, tone)
        p.circle(pts.getValue("head").first, pts.getValue("head").second, 30.0, tone)
    }

    // ------------------------------------------------------------------ props
    fun coinIcon(p: Pen, x: Double, y: Double, r: Double = 13.0, alpha: Int = 255, spin: Double = 0.0) {
        val sx = max(0.18, abs(cos(spin)))
        p.ellipseBox(x - r * sx, y - r, x + r * sx, y + r, c("gold"), c("gold2"), 3.0, alpha)
        if (sx > 0.5) p.ellipseBox(x - r * sx * 0.45, y - r * 0.45, x + r * sx * 0.45, y + r * 0.45, null, c("gold2"), 2.0, alpha)
    }

    fun pot(p: Pen, x: Double) {
        p.poly(listOf(pt(x - 46, GROUND - 70), pt(x + 46, GROUND - 70), pt(x + 34, GROUND), pt(x - 34, GROUND)), c("pot"), Col.rgb(110, 52, 32), 3.0)
        p.rect(x - 52, GROUND - 82, x + 52, GROUND - 66, Col.rgb(186, 96, 60), r = 4.0)
    }

    fun tree(p: Pen, x: Double, s: Double, fruit: Double, t: Double) {
        pot(p, x)
        val top = GROUND - 82
        if (s < 0.12) {
            val h = 20 + 200 * s
            p.line(x, top, x, top - h, 6.0, c("green"))
            p.ellipseBox(x - 30, top - h - 10, x, top - h + 8, c("green"))
            p.ellipseBox(x, top - h - 16, x + 32, top - h + 4, c("green"))
            return
        }
        val h = 90 + 400 * s
        p.line(x, top, x, top - h, 10 + 8 * s, Col.rgb(92, 62, 40))
        val R = 60 + 115 * s
        val cy = top - h - R * 0.35
        val sway = sin(t * 1.3) * 4
        val blobs = listOf(Triple(-0.75, 0.15, 0.62), Triple(0.75, 0.15, 0.62), Triple(0.0, -0.35, 0.78), Triple(-0.4, -0.05, 0.7), Triple(0.4, -0.05, 0.7), Triple(0.0, 0.25, 0.7))
        for ((bx, by, br) in blobs) p.circle(x + bx * R + sway, cy + by * R, br * R + 5, c("green2"))
        for ((bx, by, br) in blobs) p.circle(x + bx * R + sway, cy + by * R, br * R, c("green"))
        val rnd = Random(42)
        for (i in 0 until fruit.toInt()) {
            val a = rnd.nextDouble() * 2 * PI
            val d = 0.15 + rnd.nextDouble() * 0.7
            coinIcon(p, x + cos(a) * R * d * 1.05 + sway, cy + sin(a) * R * d * 0.7, 11 + 3 * s, spin = t * 2 + i)
        }
    }

    fun pile(p: Pen, x: Double, nIn: Double, kind: String = "coins") {
        val n = nIn.toInt()
        if (n <= 0) return
        if (kind == "bars" || n > 60) {
            val bars = if (kind != "bars") max(1, n / 6) else n
            var row = 0
            var y = GROUND
            var left = bars
            while (left > 0) {
                val k = min(left, max(1, 5 - row))
                for (i in 0 until k) {
                    val bx = x - (k - 1) * 30 + i * 60
                    p.poly(listOf(pt(bx - 26, y), pt(bx + 26, y), pt(bx + 18, y - 22), pt(bx - 18, y - 22)), c("gold"), c("gold2"), 3.0)
                }
                left -= k
                row++
                y -= 22
            }
            return
        }
        val rnd = Random(7)
        var row = 0
        var y = GROUND - 8
        var placed = 0
        val width = 8
        while (placed < n) {
            val k = max(1, width - row)
            for (i in 0 until k) {
                if (placed >= n) break
                val cx = x + (i - (k - 1) / 2.0) * 24 + (rnd.nextDouble() * 6 - 3)
                p.ellipseBox(cx - 13, y - 7, cx + 13, y + 7, c("gold"), c("gold2"), 2.0)
                placed++
            }
            row++
            y -= 11
        }
    }

    fun debtBag(p: Pen, x: Double, s: Double, label: String) {
        if (s <= 0.03) return
        val r = 40 + 70 * s
        val cy = GROUND - r * 0.92
        p.ellipseBox(x - r, cy - r * 0.9, x + r, cy + r * 0.92, c("red"), Col.rgb(150, 30, 30), 3.0)
        p.poly(listOf(pt(x - r * 0.28, cy - r * 0.86), pt(x + r * 0.28, cy - r * 0.86), pt(x + r * 0.14, cy - r * 1.12), pt(x - r * 0.14, cy - r * 1.12)), Col.rgb(180, 40, 40))
        p.line(x - r * 0.3, cy - r * 0.9, x + r * 0.3, cy - r * 0.9, 5.0, Col.rgb(120, 24, 24))
        val paint = TextKit.paint(Fonts.Face.MONO, (10 + 22 * s).toInt().toFloat(), label, c("white"))
        TextKit.center(p.canvas, label, x.toFloat(), (cy + 4).toFloat(), paint)
    }

    fun jar(p: Pen, x: Double, fill: Double) {
        val top = GROUND - 150
        val bot = GROUND
        p.rect(x - 50, top + 10, x + 50, bot, Col.rgb(30, 34, 40), Col.rgb(160, 170, 180), 4.0, 14.0, 160)
        val h = (bot - top - 20) * max(0.0, min(1.0, fill))
        if (h > 4) p.rect(x - 44, bot - h - 4, x + 44, bot - 6, c("gold"), r = 8.0)
        p.rect(x - 40, top, x + 40, top + 14, Col.rgb(110, 110, 120), r = 4.0)
    }

    fun tv(p: Pen, x: Double, t: Double) {
        p.rect(x - 70, GROUND - 210, x + 70, GROUND - 120, Col.rgb(26, 26, 30), Col.rgb(110, 110, 118), 4.0, 6.0)
        val cols = listOf("blue" to "pink", "yellow" to "cyan", "pink" to "blue")[(t * 2).toInt() % 3]
        p.rect(x - 60, GROUND - 202, x, GROUND - 128, c(cols.first), alpha = 150)
        p.rect(x, GROUND - 202, x + 60, GROUND - 128, c(cols.second), alpha = 150)
        p.line(x, GROUND - 120, x, GROUND - 70, 6.0, Col.rgb(90, 90, 98))
        p.rect(x - 50, GROUND - 72, x + 50, GROUND - 60, Col.rgb(70, 70, 78), r = 3.0)
    }

    fun car(p: Pen, x: Double, tone: Int) {
        val y = GROUND - 30
        p.poly(listOf(pt(x - 120, y), pt(x - 112, y - 48), pt(x - 60, y - 52), pt(x - 32, y - 92), pt(x + 50, y - 92), pt(x + 84, y - 52), pt(x + 124, y - 44), pt(x + 126, y)), tone)
        p.poly(listOf(pt(x - 22, y - 84), pt(x + 10, y - 84), pt(x + 10, y - 56), pt(x - 46, y - 56)), Col.rgb(40, 46, 56))
        p.poly(listOf(pt(x + 18, y - 84), pt(x + 44, y - 84), pt(x + 70, y - 56), pt(x + 18, y - 56)), Col.rgb(40, 46, 56))
        for (wx in listOf(x - 70, x + 74)) {
            p.circle(wx, y + 2, 26.0, Col.rgb(30, 30, 34))
            p.circle(wx, y + 2, 11.0, Col.rgb(120, 120, 128))
        }
    }

    fun bills(p: Pen, x: Double, nIn: Double, label: String) {
        val n = nIn.toInt()
        for (i in 0 until n) {
            val bx = x - 30 + i * 14
            val by = GROUND - 340 - i * 10
            p.rect(bx, by, bx + 82, by + 104, c("paper"), Col.rgb(180, 176, 166), 2.0, 4.0)
            for (k in 0 until 4) p.line(bx + 12, by + 26 + k * 18, bx + 70, by + 26 + k * 18, 4.0, if (k == 0) c("red") else Col.rgb(170, 166, 156))
        }
        if (n >= 1) {
            val paint = TextKit.paint(Fonts.Face.MONO, 15f, label, c("red"))
            TextKit.center(p.canvas, label, (x + 10 + (n - 1) * 7).toFloat(), (GROUND - 356 - (n - 1) * 10).toFloat(), paint)
        }
    }

    fun bags(p: Pen, x: Double, n: Int) {
        val cols = listOf("pink", "blue", "yellow", "cyan")
        for (i in 0 until n) {
            val bx = x + (i - (n - 1) / 2.0) * 56
            val cc = c(cols[i % 4])
            p.rect(bx - 24, GROUND - 76, bx + 24, GROUND, cc, r = 4.0)
            p.line(listOf(pt(bx - 12, GROUND - 76), pt(bx - 12, GROUND - 98), pt(bx + 12, GROUND - 98), pt(bx + 12, GROUND - 76)), 4.0, cc)
        }
    }

    fun hammock(p: Pen, x0: Double, x1: Double, tone: Int, face: Int) {
        val y = GROUND - 120
        p.line(x1, GROUND, x1, y - 60, 12.0, Col.rgb(92, 62, 40))
        val pts = listOf(pt(x0, y - 50)) + listOf(0.2, 0.4, 0.6, 0.8).map { u -> pt(x0 + (x1 - x0) * u, y + 40 * sin(PI * u)) } + listOf(pt(x1, y - 50))
        p.line(pts, 8.0, Col.rgb(210, 196, 160))
        lying(p, (x0 + x1) / 2, y + 28, tone, face)
    }

    fun cloud(p: Pen, x: Double, y: Double, s: Double, alpha: Int) {
        val cc = Col.rgb(52, 52, 60)
        for ((dx, dy, r) in listOf(Triple(-120, 10, 70), Triple(-40, -30, 90), Triple(60, -10, 80), Triple(140, 20, 60), Triple(0, 30, 80))) {
            p.circle(x + dx * s, y + dy * s, r * s, cc, alpha = alpha)
        }
    }

    fun rain(p: Pen, x0: Double, x1: Double, y0: Double, t: Double, alpha: Int) {
        val rnd = Random(5)
        val col = Col.rgb(150, 160, 180)
        repeat(70) {
            val rx = x0 + rnd.nextDouble() * (x1 - x0)
            val speed = 900 + rnd.nextDouble() * 400
            val ry = y0 + ((rnd.nextDouble() * 900 + t * speed) % (GROUND - y0))
            p.line(rx, ry, rx - 6, ry + 34, 2.2, col, alpha)
        }
    }

    fun sign(p: Pen, x: Double, text: String, col: Int) {
        if (text.isEmpty()) return
        val paint = TextKit.paint(Fonts.Face.MONO, 20f, text, col)
        val w = paint.measureText(text) + 36
        p.rect(x - w / 2, GROUND + 52, x + w / 2, GROUND + 92, Col.rgb(14, 14, 16), col, 3.0, 8.0)
        TextKit.center(p.canvas, text, x.toFloat(), (GROUND + 72).toFloat(), paint)
    }

    fun sparkle(p: Pen, x: Double, y: Double, u: Double) {
        val a = (255 * (1 - u)).toInt()
        for (k in 0 until 6) {
            val ang = k * PI / 3
            val r0 = 8 + 30 * u
            val r1 = 16 + 46 * u
            p.line(x + cos(ang) * r0, y + sin(ang) * r0, x + cos(ang) * r1, y + sin(ang) * r1, 4.0, c("yellow"), a)
        }
    }

    // ------------------------------------------------------------------ text
    /** '*TRIPS* VS ^GOLD^' -> [('TRIPS', red), (' VS ', white), ('GOLD', gold)] */
    fun parseTokens(line: String): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        val buf = StringBuilder()
        var col = "white"
        for (ch in line) {
            val tk = TOK[ch]
            if (tk != null) {
                if (buf.isNotEmpty()) out += buf.toString() to col
                buf.clear()
                col = if (col == "white") tk else "white"
            } else buf.append(ch)
        }
        if (buf.isNotEmpty()) out += buf.toString() to col
        return out
    }

    fun stripTokens(s: String) = s.replace(Regex("[*^_~]"), "")

    /** Draws a coloured line centred on the stage (right-to-left aware). */
    fun drawLine(cv: Canvas, y: Double, line: String, face: Fonts.Face, size: Float, alpha: Int = 255) {
        var parts = parseTokens(line)
        val rtl = isRtl(line)
        if (rtl) parts = parts.reversed()
        val paints = parts.map { (s, col) -> TextKit.paint(face, size, if (rtl) line else s, c(col)).also { it.alpha = alpha } }
        val widths = parts.mapIndexed { i, (s, _) -> paints[i].measureText(s) }
        var x = W / 2f - widths.sum() / 2f
        for ((i, part) in parts.withIndex()) {
            val p = paints[i]
            cv.drawText(part.first, x, TextKit.middleBaseline(y.toFloat(), p), p)
            x += widths[i]
        }
    }

    fun wrap(text: String, face: Fonts.Face, size: Float, maxw: Float): List<String> {
        val words = text.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val lines = ArrayList<String>()
        var cur = ""
        for (wd in words) {
            val test = "$cur $wd".trim()
            val p = TextKit.paint(face, size, test)
            if (p.measureText(stripTokens(test)) > maxw && cur.isNotEmpty()) {
                lines += cur
                cur = wd
            } else cur = test
        }
        if (cur.isNotEmpty()) lines += cur
        return lines
    }
}
