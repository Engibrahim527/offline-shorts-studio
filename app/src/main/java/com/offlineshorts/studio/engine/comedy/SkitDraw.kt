package com.offlineshorts.studio.engine.comedy

import android.graphics.Paint
import com.offlineshorts.studio.core.Col
import com.offlineshorts.studio.core.Fonts
import com.offlineshorts.studio.core.Pen
import com.offlineshorts.studio.core.Pt
import com.offlineshorts.studio.core.TextKit
import com.offlineshorts.studio.core.pt
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Port of the comedy skill's draw.py. Everything is drawn in WORLD units of the 1080x1920
 * stage; the caller sets the camera transform on the canvas.
 */
object SkitDraw {
    const val W = 1080.0
    const val H = 1920.0
    const val FLOOR = 1500.0
    val INK = Col.rgb(17, 17, 22)

    private fun c(h: String) = Col.hex(h)

    /** Outlined clothed limb: black outline, coloured fill. */
    fun limb(p: Pen, pts: List<Pt>, color: Int, width: Double) {
        p.line(pts, width + 12, INK)
        p.line(pts, width, color)
    }

    // the Python Pen draws polygons with an optional outline through line() (round joins)
    private fun poly(p: Pen, pts: List<Pt>, fill: Int?, width: Double = 0.0) = p.poly(pts, fill, INK, width)

    private fun rect(p: Pen, x0: Number, y0: Number, x1: Number, y1: Number, fill: Int, width: Double = 0.0) =
        poly(p, listOf(pt(x0, y0), pt(x1, y0), pt(x1, y1), pt(x0, y1)), fill, width)

    private fun hline(p: Pen, pts: List<Pt>, w: Double, col: Int = INK, caps: Boolean = true) = p.line(pts, w, col, caps = caps)

    // ---------------------------------------------------------------- backgrounds
    fun bgJail(p: Pen, props: Set<String>) {
        rect(p, -600, -400, W + 600, FLOOR - 260, c("#cfd5df"))
        for (row in 0 until 40) {
            val y = 300.0 + row * 46
            if (y > FLOOR - 260) break
            hline(p, listOf(pt(-600, y), pt(W + 600, y)), 2.0, c("#b9c0cc"), false)
            val off = if (row % 2 == 1) 0 else 55
            var x = -600 + off
            while (x < W + 600) {
                hline(p, listOf(pt(x, y), pt(x, y + 46)), 2.0, c("#b9c0cc"), false)
                x += 110
            }
        }
        rect(p, -600, -400, W + 600, 330, c("#aeb6c4"))
        rect(p, -600, 300, W + 600, 330, c("#8c95a6"))
        var x = -600
        while (x < W + 600) {
            hline(p, listOf(pt(x, 120), pt(x, 300)), 8.0, c("#7b8496"), false)
            x += 70
        }
        hline(p, listOf(pt(-600, 120), pt(W + 600, 120)), 12.0, c("#7b8496"), false)
        for (lx in intArrayOf(250, 830)) {
            hline(p, listOf(pt(lx, 330), pt(lx, 420)), 5.0, c("#444444"))
            poly(p, listOf(pt(lx - 70, 470), pt(lx + 70, 470), pt(lx + 30, 420), pt(lx - 30, 420)), c("#3d4250"), 4.0)
            p.ellipse(lx.toDouble(), 478.0, 40.0, 12.0, c("#ffe9a6"))
        }
        rect(p, 40, 1000, 420, 1080, c("#2f6fd6"), 5.0)
        rect(p, 40, 1080, 420, 1100, c("#6b7385"))
        rect(p, 40, 1100, 60, FLOOR - 120, c("#6b7385"))
        rect(p, 400, 1100, 420, FLOOR - 120, c("#6b7385"))
        rect(p, 40, 1120, 420, 1200, c("#2f6fd6"), 5.0)
        x = 640
        while (x < 1040) {
            hline(p, listOf(pt(x, 560), pt(x, FLOOR - 250)), 14.0, c("#7c8597"), false)
            x += 52
        }
        hline(p, listOf(pt(620, 560), pt(1060, 560)), 18.0, c("#6d7688"), false)
        rect(p, 820, 640, 930, 700, c("#8fe0ff"), 4.0)
        rect(p, -600, FLOOR - 260, W + 600, H + 800, c("#dfe2ea"))
        hline(p, listOf(pt(-600, FLOOR - 120), pt(W + 600, FLOOR - 120)), 10.0, c("#f2c230"), false)
        for (ex in intArrayOf(180, 520, 880)) p.ellipse(ex.toDouble(), FLOOR + 120, 120.0, 18.0, c("#eef0f5"))
        if ("hole" in props) {
            val hp = listOf(pt(470, 1130), pt(520, 1060), pt(620, 1050), pt(680, 1100), pt(690, 1200), pt(620, 1235), pt(500, 1228))
            poly(p, hp, c("#2b2b33"), 6.0)
            for ((rx, ry) in listOf(480 to 1265, 545 to 1278, 650 to 1272, 700 to 1255)) {
                p.ellipse(rx.toDouble(), ry.toDouble(), 22.0, 12.0, c("#9aa1ad"), INK, 3.0)
            }
        }
    }

    fun bgOffice(p: Pen, props: Set<String>) {
        rect(p, -600, -400, W + 600, FLOOR - 250, c("#efe3cf"))
        rect(p, -600, FLOOR - 330, W + 600, FLOOR - 250, c("#d7c3a3"))
        rect(p, 120, 420, 620, 900, c("#8fd3ff"), 8.0)
        p.ellipse(250.0, 520.0, 55.0, 55.0, c("#fff6c8"))
        p.ellipse(470.0, 840.0, 170.0, 110.0, c("#5cbf6a"))
        hline(p, listOf(pt(370, 420), pt(370, 900)), 8.0)
        hline(p, listOf(pt(120, 660), pt(620, 660)), 8.0)
        rect(p, 720, 380, 1000, 1000, c("#9b6a3f"), 7.0)
        val books = listOf("#d94a4a", "#3b7dd8", "#f0b429", "#43a35c", "#8e5bd8").map { c(it) }
        for ((i, y) in intArrayOf(520, 680, 840).withIndex()) {
            hline(p, listOf(pt(720, y), pt(1000, y)), 7.0)
            for (j in 0 until 5) {
                rect(p, 745 + j * 48, y - 120 + (j % 2) * 15, 780 + j * 48, y - 4, books[(i + j) % 5], 3.0)
            }
        }
        rect(p, -600, FLOOR - 250, W + 600, H + 800, c("#b98552"))
        var x = -600
        while (x < W + 600) {
            hline(p, listOf(pt(x, FLOOR - 250), pt(x - 60, H + 800)), 3.0, c("#a67444"), false)
            x += 160
        }
        rect(p, 560, 1170, 1060, 1230, c("#7a4a26"), 6.0)
        rect(p, 590, 1230, 1030, 1420, c("#8d5a30"), 6.0)
        rect(p, 700, 1080, 860, 1170, c("#2c2f3a"), 5.0)
        p.ellipse(140.0, 1330.0, 70.0, 30.0, c("#7a4a26"), INK, 5.0)
        poly(p, listOf(pt(90, 1330), pt(190, 1330), pt(170, 1440), pt(110, 1440)), c("#d1704a"), 5.0)
        for (a in intArrayOf(-60, -20, 20, 60)) {
            p.ellipse(140.0 + a, 1250 - abs(a) * 0.4, 32.0, 70.0, c("#43a35c"), INK, 4.0)
        }
    }

    fun bgHome(p: Pen, props: Set<String>) {
        rect(p, -600, -400, W + 600, FLOOR - 250, c("#f6dcb8"))
        rect(p, 150, 450, 520, 820, c("#1f2b55"), 8.0)
        p.ellipse(420.0, 540.0, 45.0, 45.0, c("#fff3c4"))
        hline(p, listOf(pt(335, 450), pt(335, 820)), 7.0)
        rect(p, 640, 480, 920, 700, c("#7fc4e8"), 8.0)
        poly(p, listOf(pt(650, 690), pt(760, 560), pt(860, 690)), c("#4aa564"))
        rect(p, -600, FLOOR - 250, W + 600, H + 800, c("#c99a6b"))
        rect(p, 60, 1080, 620, 1300, c("#3b67c9"), 8.0)
        rect(p, 40, 1000, 640, 1100, c("#3158ad"), 8.0)
        rect(p, 60, 1300, 100, 1360, c("#5a3a1f"))
        rect(p, 580, 1300, 620, 1360, c("#5a3a1f"))
        hline(p, listOf(pt(880, 1000), pt(880, 1300)), 8.0)
        poly(p, listOf(pt(820, 1000), pt(940, 1000), pt(910, 900), pt(850, 900)), c("#ffd36b"), 6.0)
        p.ellipse(880.0, 1300.0, 60.0, 14.0, c("#5a3a1f"))
    }

    fun bgPark(p: Pen, props: Set<String>) {
        for (i in 0 until 12) rect(p, -600, -400 + i * 140, W + 600, -260 + i * 140, Col.mix(c("#5ab8ff"), c("#cdeeff"), i / 11.0))
        for ((x, y) in listOf(200 to 380, 760 to 260, 520 to 600)) {
            for ((dx, r) in listOf(-50 to 50, 0 to 70, 55 to 48)) p.ellipse((x + dx).toDouble(), y.toDouble(), r.toDouble(), r * 0.8, c("#ffffff"))
        }
        rect(p, -600, FLOOR - 420, W + 600, H + 800, c("#79c95a"))
        for (x in intArrayOf(60, 980)) {
            rect(p, x - 22, 900, x + 22, FLOOR - 300, c("#7a4a26"), 5.0)
            p.ellipse(x.toDouble(), 840.0, 150.0, 140.0, c("#3f9b45"), INK, 6.0)
        }
        poly(p, listOf(pt(300, FLOOR - 420), pt(780, FLOOR - 420), pt(1300, H + 800), pt(-200, H + 800)), c("#e9d6a8"))
        rect(p, 640, 1090, 980, 1120, c("#a0662f"), 5.0)
        rect(p, 640, 1150, 980, 1180, c("#a0662f"), 5.0)
        hline(p, listOf(pt(670, 1180), pt(670, 1260)), 10.0)
        hline(p, listOf(pt(950, 1180), pt(950, 1260)), 10.0)
    }

    fun bgPlain(p: Pen, props: Set<String>) {
        for (i in 0 until 16) rect(p, -600, -400 + i * 190, W + 600, -210 + i * 190, Col.mix(c("#ffe6a8"), c("#ff9fb8"), i / 15.0))
        rect(p, -600, FLOOR - 40, W + 600, H + 800, c("#f0c987"))
    }

    val SCENES: Map<String, (Pen, Set<String>) -> Unit> = mapOf(
        "jail" to ::bgJail, "office" to ::bgOffice, "home" to ::bgHome, "park" to ::bgPark, "plain" to ::bgPlain,
    )

    fun drawSign(p: Pen, text: String) {
        rect(p, 300, 175, 780, 325, c("#fff8e6"), 8.0)
        val s = text.uppercase()
        val paint = TextKit.paint(Fonts.Face.BLACK, 84f, s, INK)
        // shrink long signs so they stay on the board
        val w = paint.measureText(s)
        if (w > 440f) paint.textSize = 84f * 440f / w
        TextKit.center(p.canvas, s, 540f, 250f, paint)
    }

    // ---------------------------------------------------------------- characters
    data class Outfit(val shirt: String, val pants: String)

    val OUTFITS = mapOf(
        "prisoner" to Outfit("#ff8a1f", "#ff8a1f"),
        "police" to Outfit("#253a7a", "#1d2c5c"),
        "suit" to Outfit("#2b2d36", "#22242c"),
        "casual" to Outfit("#e8413c", "#2f5fb3"),
        "doctor" to Outfit("#f4f7fb", "#3d8fd6"),
        "chef" to Outfit("#ffffff", "#33343d"),
    )

    /** arm poses: (elbow, hand) offsets from the shoulder for the FRONT and BACK arm. */
    val POSES: Map<String, Pair<Pair<Pt, Pt>, Pair<Pt, Pt>>> = mapOf(
        "idle" to ((pt(22, 95) to pt(30, 185)) to (pt(-22, 95) to pt(-30, 185))),
        "point" to ((pt(95, 15) to pt(190, -5)) to (pt(-22, 95) to pt(-30, 185))),
        "shrug" to ((pt(80, 70) to pt(120, -5)) to (pt(-80, 70) to pt(-120, -5))),
        "up" to ((pt(70, -60) to pt(95, -175)) to (pt(-70, -60) to pt(-95, -175))),
        "hips" to ((pt(75, 70) to pt(35, 170)) to (pt(-75, 70) to pt(-35, 170))),
        "facepalm" to ((pt(70, 10) to pt(-5, -150)) to (pt(-22, 95) to pt(-30, 185))),
        "think" to ((pt(75, 60) to pt(-18, -42)) to (pt(-22, 95) to pt(-30, 185))),
        "wave" to ((pt(70, -40) to pt(120, -160)) to (pt(-22, 95) to pt(-30, 185))),
    )

    val FACES = listOf("normal", "happy", "angry", "shock", "smug", "sad", "scared", "think")

    class ManState(
        val x: Double, val y: Double, val facing: Int, val outfit: String, val head: String,
        val shirt: String?, val pants: String?, val face: String, val pose: String, val talk: Double,
        val blink: Boolean, val scale: Double, val look: Double, val t: Double,
    )

    fun stickman(p: Pen, st: ManState) {
        val s = st.scale
        val f = st.facing
        val x = st.x
        val y = st.y
        val base = OUTFITS[st.outfit] ?: OUTFITS.getValue("casual")
        val shirt = c(st.shirt ?: base.shirt)
        val pants = c(st.pants ?: base.pants)
        val r = 92 * s
        val hip = y - 235 * s
        val sho = y - 425 * s
        var hy = y - 540 * s
        for (side in intArrayOf(-1, 1)) {
            limb(p, listOf(pt(x + side * 22 * s, hip), pt(x + side * 40 * s, y - 25 * s)), pants, 40 * s)
            p.ellipse(x + side * 40 * s + f * 18 * s, y - 14 * s, 38 * s, 18 * s, INK)
        }
        val (fa, ba) = POSES[st.pose] ?: POSES.getValue("idle")
        val sl = pt(x - f * 50 * s, sho + 18 * s)
        val sr = pt(x + f * 50 * s, sho + 18 * s)
        fun arm(sh: Pt, el: Pt, hd: Pt) {
            val e = pt(sh.first + f * el.first * s, sh.second + el.second * s)
            val h = pt(sh.first + f * hd.first * s, sh.second + hd.second * s)
            limb(p, listOf(sh, e), shirt, 30 * s)
            p.line(listOf(e, h), 15 * s, INK)
            p.ellipse(h.first, h.second, 21 * s, 21 * s, Col.hex("#ffffff"), INK, 6 * s)
        }
        arm(sl, ba.first, ba.second)
        poly(p, listOf(pt(x - 62 * s, sho), pt(x + 62 * s, sho), pt(x + 56 * s, hip + 12 * s), pt(x - 56 * s, hip + 12 * s)), shirt, 7 * s)
        when (st.outfit) {
            "prisoner" -> {
                p.line(listOf(pt(x - 22 * s, sho), pt(x, sho + 45 * s), pt(x + 22 * s, sho)), 6 * s, INK)
                p.line(listOf(pt(x, sho + 45 * s), pt(x, hip)), 4 * s, INK)
                rect(p, x + f * 18 * s, sho + 70 * s, x + f * 46 * s, sho + 92 * s, Col.hex("#ffffff"), 3 * s)
            }
            "police" -> {
                p.line(listOf(pt(x - 56 * s, hip - 4 * s), pt(x + 56 * s, hip - 4 * s)), 14 * s, INK)
                rect(p, x - 12 * s, hip - 12 * s, x + 12 * s, hip + 4 * s, c("#d8b23a"), 3 * s)
                p.ellipse(x + f * 32 * s, sho + 55 * s, 13 * s, 15 * s, c("#f2c84b"), INK, 3 * s)
                p.line(listOf(pt(x, sho + 5 * s), pt(x, sho + 120 * s)), 9 * s, INK)
            }
            "suit" -> {
                poly(p, listOf(pt(x - 18 * s, sho), pt(x + 18 * s, sho), pt(x, sho + 110 * s)), Col.hex("#ffffff"))
                poly(p, listOf(pt(x - 8 * s, sho + 10 * s), pt(x + 8 * s, sho + 10 * s), pt(x + 10 * s, sho + 95 * s), pt(x, sho + 110 * s), pt(x - 10 * s, sho + 95 * s)), c("#d93a3a"), 3 * s)
            }
            "doctor" -> {
                p.line(listOf(pt(x, sho), pt(x, hip + 10 * s)), 4 * s, INK)
                p.ellipse(x + f * 30 * s, sho + 70 * s, 16 * s, 16 * s, c("#cfd8e3"), INK, 4 * s)
            }
        }
        val hb = sin(st.t * 13) * 5 * s * st.talk
        val hx = x
        hy += hb
        p.line(listOf(pt(x, sho - 6 * s), pt(x, hy + r * 0.8)), 15 * s, INK)
        val head = c(st.head)
        p.ellipse(hx, hy, r, r, head, INK, 8 * s)
        if (st.outfit == "police") {
            poly(p, listOf(pt(hx - r * 0.88, hy - r * 0.62), pt(hx + r * 0.88, hy - r * 0.62), pt(hx + r * 1.12, hy - r * 1.3), pt(hx - r * 1.12, hy - r * 1.3)), c("#22336e"), 6 * s)
            p.line(listOf(pt(hx - r * 0.9, hy - r * 0.66), pt(hx + r * 0.9, hy - r * 0.66)), 12 * s, c("#111318"))
            p.ellipse(hx + f * r * 0.35, hy - r * 0.6, r * 0.72, r * 0.12, c("#111318"), INK, 4 * s)
            p.ellipse(hx, hy - r * 0.96, r * 0.16, r * 0.19, c("#f2c84b"), INK, 3 * s)
        } else if (st.outfit == "chef") {
            rect(p, hx - r * 0.7, hy - r * 1.35, hx + r * 0.7, hy - r * 0.7, Col.hex("#ffffff"), 6 * s)
            p.ellipse(hx, hy - r * 1.4, r * 0.85, r * 0.45, Col.hex("#ffffff"), INK, 6 * s)
        }
        face(p, hx + f * r * 0.12, hy + r * 0.05, r, f, st, head)
        arm(sr, fa.first, fa.second)
    }

    private fun face(p: Pen, cx: Double, cy: Double, r: Double, f: Int, st: ManState, head: Int) {
        val fc = st.face
        val talk = st.talk
        val look = st.look * 0.35
        val big = if (fc == "shock" || fc == "scared") 1.25 else 1.0
        val erx = r * 0.25 * big
        val ery = r * 0.32 * big
        val eyes = listOf(pt(cx - r * 0.3, cy - r * 0.12), pt(cx + r * 0.3, cy - r * 0.12))
        val white = Col.hex("#ffffff")
        for ((i, e) in eyes.withIndex()) {
            val (ex, ey) = e
            if (fc == "happy" || st.blink) {
                p.arc(ex, ey + ery * 0.2, erx, ery * 0.7, 200.0, 340.0, r * 0.07, INK)
                continue
            }
            p.ellipse(ex, ey, erx, ery, white, INK, r * 0.065)
            val pr = r * (if (fc == "shock" || fc == "scared") 0.07 else 0.11)
            p.ellipse(ex + look * erx, ey + ery * 0.15, pr, pr * 1.15, INK)
            p.ellipse(ex + look * erx - pr * 0.35, ey + ery * 0.15 - pr * 0.4, pr * 0.3, pr * 0.3, white)
            if (fc == "smug") {
                p.poly(listOf(pt(ex - erx - 4, ey - ery - 6), pt(ex + erx + 4, ey - ery - 6), pt(ex + erx + 4, ey - ery * 0.05), pt(ex - erx - 4, ey + ery * 0.05)), head)
                p.line(listOf(pt(ex - erx, ey + ery * 0.05), pt(ex + erx, ey - ery * 0.05)), r * 0.06, INK)
            }
            if (fc == "angry") {
                val side = if (i == 0) -1 else 1
                p.poly(listOf(pt(ex - erx - 6, ey - ery - 8), pt(ex + erx + 6, ey - ery - 8), pt(ex + side * erx, ey - ery * 0.1), pt(ex - side * erx, ey - ery * 0.75)), head)
            }
        }
        for ((i, e) in eyes.withIndex()) {
            val (ex, ey) = e
            val side = if (i == 0) -1 else 1
            val by = ey - ery - r * 0.12
            when {
                fc == "angry" -> p.line(listOf(pt(ex - side * erx * 1.1, by - r * 0.08), pt(ex + side * erx * 0.2, by + r * 0.12)), r * 0.11, INK)
                fc == "sad" || fc == "scared" -> p.line(listOf(pt(ex + side * erx, by + r * 0.06), pt(ex - side * erx * 0.3, by - r * 0.12)), r * 0.08, INK)
                fc == "shock" -> p.arc(ex, by - r * 0.12, erx, r * 0.12, 200.0, 340.0, r * 0.07, INK)
                fc == "smug" && i == 1 -> p.arc(ex, by - r * 0.08, erx, r * 0.12, 200.0, 340.0, r * 0.08, INK)
                fc == "think" -> {
                    val dy = if (i == 1) r * 0.1 else 0.0
                    p.line(listOf(pt(ex - erx, by - dy), pt(ex + erx, by - dy)), r * 0.07, INK)
                }
            }
        }
        val mx = cx
        val my = cy + r * 0.48
        val mouth = c("#7a1d2a")
        if (talk > 0.08 || fc == "shock" || fc == "scared") {
            val h = if (fc != "shock" && fc != "scared") r * (0.12 + 0.3 * minOf(1.0, talk)) else r * (0.22 + 0.15 * talk)
            val wdt = r * (if (fc != "angry") 0.3 else 0.42)
            p.ellipse(mx, my, wdt, h, mouth, INK, r * 0.06)
            if (h > r * 0.15) p.ellipse(mx, my + h * 0.45, wdt * 0.55, h * 0.35, c("#e8596b"))
            if (fc == "angry") p.line(listOf(pt(mx - wdt * 0.8, my - h * 0.45), pt(mx + wdt * 0.8, my - h * 0.45)), r * 0.06, white)
        } else if (fc == "happy") {
            p.poly(listOf(pt(mx - r * 0.35, my - r * 0.08), pt(mx + r * 0.35, my - r * 0.08), pt(mx + r * 0.18, my + r * 0.2), pt(mx - r * 0.18, my + r * 0.2)), mouth, INK, r * 0.06)
        } else if (fc == "smug") {
            p.arc(mx + f * r * 0.08, my - r * 0.2, r * 0.3, r * 0.2, 20.0, 150.0, r * 0.07, INK)
        } else if (fc == "sad" || fc == "angry") {
            p.arc(mx, my + r * 0.12, r * 0.26, r * 0.16, 200.0, 340.0, r * 0.07, INK)
        } else if (fc == "think") {
            p.line(listOf(pt(mx - r * 0.18, my), pt(mx + r * 0.2, my - r * 0.05)), r * 0.07, INK)
        } else {
            p.arc(mx, my - r * 0.15, r * 0.24, r * 0.16, 30.0, 150.0, r * 0.07, INK)
        }
        if (fc == "sad") p.ellipse(eyes[0].first - erx * 0.3, eyes[0].second + ery * 1.3, r * 0.07, r * 0.12, c("#59b8ff"))
    }

    /** Expression marks above a head: ? ! sweat anger sparkle. */
    fun mark(p: Pen, kind: String, x: Double, top: Double, r: Double) {
        when (kind) {
            "?", "!" -> {
                val paint = TextKit.paint(Fonts.Face.BLACK, (r * 1.25).toFloat(), kind, Col.hex("#ffffff"))
                paint.style = Paint.Style.FILL
                TextKit.center(p.canvas, kind, (x + r * 0.95).toFloat(), (top + r * 0.1).toFloat(), paint, 11f, INK)
            }
            "sweat" -> p.ellipse(x + r * 1.05, top + r * 0.55, r * 0.13, r * 0.2, c("#7fd0ff"), INK, 4.0)
            "anger" -> {
                val cx = x + r * 1.05
                val cy = top + r * 1.1
                val rr = r * 0.24
                for (a in 0 until 4) {
                    val ang = PI / 4 + a * PI / 2
                    p.line(listOf(pt(cx + cos(ang) * rr * 0.3, cy + sin(ang) * rr * 0.3), pt(cx + cos(ang) * rr, cy + sin(ang) * rr)), 9.0, c("#e0283c"))
                }
            }
            "sparkle" -> {
                for ((dx, dy, rf) in listOf(Triple(-1.2, 0.1, 0.18), Triple(1.25, -0.2, 0.22), Triple(1.0, 0.7, 0.12))) {
                    val cx = x + dx * r
                    val cy = top + dy * r
                    val rr = rf * r
                    poly(p, listOf(pt(cx, cy - rr), pt(cx + rr * 0.25, cy - rr * 0.25), pt(cx + rr, cy), pt(cx + rr * 0.25, cy + rr * 0.25), pt(cx, cy + rr), pt(cx - rr * 0.25, cy + rr * 0.25), pt(cx - rr, cy), pt(cx - rr * 0.25, cy - rr * 0.25)), c("#fff4a8"), 3.0)
                }
            }
        }
    }
}
