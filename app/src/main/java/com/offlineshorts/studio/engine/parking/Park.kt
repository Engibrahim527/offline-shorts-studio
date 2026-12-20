package com.offlineshorts.studio.engine.parking

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import com.offlineshorts.studio.core.Blur
import com.offlineshorts.studio.core.Col
import com.offlineshorts.studio.core.Pen
import com.offlineshorts.studio.core.Pt
import com.offlineshorts.studio.core.pt
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

/**
 * Port of park.py: top-down parking world, car sprites, scenes and a bicycle-model path planner.
 * Angles in degrees, 0 = facing right (east), 90 = facing down (south).
 */
object Park {
    const val W = 1080
    const val H = 1920
    const val CAR_L = 236.0
    const val CAR_W = 108.0
    const val WHEELBASE = 150.0
    const val REAR_TO_AXLE = 52.0
    const val AXLE_TO_CENTER = CAR_L / 2 - REAR_TO_AXLE
    const val MAX_STEER = 35.0
    val R_MIN = WHEELBASE / tan(Math.toRadians(MAX_STEER))

    private val GRASS = Col.hex("#6f7d1e")
    private val GRASS2 = Col.hex("#66731a")
    private val ASPHALT = Col.hex("#3b3c41")
    private val LINE = Col.hex("#f2f2f2")
    private val CURB = Col.hex("#b9bcc4")
    private val WALK = Col.hex("#9a9ea8")
    private val YELLOW = Col.hex("#f4c430")

    // ------------------------------------------------------------------ car sprite
    private val sprites = HashMap<String, Bitmap>()
    const val PAD = 26.0

    /** Car pointing UP. lights: null | "reverse" | "brake". */
    fun carSprite(color: Int, steer: Double = 0.0, lights: String? = null): Bitmap {
        val st = (steer / 5).roundToInt() * 5
        val key = "$color/$st/$lights"
        sprites[key]?.let { return it }
        if (sprites.size > 200) sprites.clear()
        val w = (CAR_W + PAD * 2).toInt()
        val h = (CAR_L + PAD * 2).toInt()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val p = Pen(cv)
        val x0 = PAD
        val y0 = PAD
        val x1 = PAD + CAR_W
        val y1 = PAD + CAR_L
        val cx = (x0 + x1) / 2
        // soft shadow + light glow
        val maskBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Pen(Canvas(maskBmp)).rect(x0 + 4, y0 + 8, x1 + 4, y1 + 8, Color.argb(120, 0, 0, 0), r = 30.0)
        val sh = Blur.shadow(Blur.gaussian(Blur.alphaOf(maskBmp), w, h, 8.0), w, h, Color.BLACK)
        maskBmp.recycle()
        if (lights == "reverse" || lights == "brake") {
            val gb = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val gc = if (lights == "reverse") Color.argb(90, 255, 255, 255) else Color.argb(110, 255, 40, 40)
            Pen(Canvas(gb)).ellipseBox(x0, y1 - 8, x1, y1 + 22, gc)
            val glow = Blur.shadow(Blur.gaussian(Blur.alphaOf(gb), w, h, 9.0), w, h, gc)
            gb.recycle()
            cv.drawBitmap(glow, 0f, 0f, null)
            glow.recycle()
        }
        cv.drawBitmap(sh, 0f, 0f, null)
        sh.recycle()
        // wheels (front ones turn with the steering)
        val ww = 16.0
        val wl = 40.0
        val fy = y0 + 52
        val ry = y1 - REAR_TO_AXLE
        val wheelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = Col.rgb(20, 20, 22) }
        fun wheel(wx: Double, wy: Double, ang: Double) {
            val s = cv.save()
            cv.translate(wx.toFloat(), wy.toFloat())
            cv.rotate(ang.toFloat())
            cv.drawRoundRect(RectF((-ww / 2).toFloat(), (-wl / 2).toFloat(), (ww / 2).toFloat(), (wl / 2).toFloat()), 5f, 5f, wheelPaint)
            cv.restoreToCount(s)
        }
        for (side in intArrayOf(-1, 1)) {
            wheel(cx + side * (CAR_W / 2 - 3), fy, st.toDouble())
            wheel(cx + side * (CAR_W / 2 - 3), ry, 0.0)
        }
        p.rect(x0, y0, x1, y1, Col.shade(color, 0.82), r = 34.0)
        p.rect(x0 + 4, y0 + 3, x1 - 4, y1 - 3, color, r = 31.0)
        p.rect(cx - 30, y0 + 14, cx + 30, y0 + 58, Col.shade(color, 1.08), r = 16.0)
        val glass = Col.rgb(28, 32, 40)
        p.poly(listOf(pt(x0 + 14, y0 + 86), pt(x1 - 14, y0 + 86), pt(x1 - 22, y0 + 118), pt(x0 + 22, y0 + 118)), glass)
        p.rect(x0 + 20, y0 + 118, x1 - 20, y1 - 62, Col.shade(color, 0.93), r = 10.0)
        p.poly(listOf(pt(x0 + 22, y1 - 62), pt(x1 - 22, y1 - 62), pt(x1 - 16, y1 - 40), pt(x0 + 16, y1 - 40)), glass)
        for (side in intArrayOf(-1, 1)) {
            val xa = cx + side * (CAR_W / 2 - 8)
            val xb = cx + side * (CAR_W / 2 - 16)
            p.poly(listOf(pt(xa, y0 + 98), pt(xb, y0 + 122), pt(xb, y1 - 66), pt(xa, y1 - 48)), glass)
            val mx = cx + side * (CAR_W / 2 + 6)
            p.ellipseBox(mx - 9, y0 + 84, mx + 9, y0 + 98, Col.shade(color, 0.75))
        }
        for (side in intArrayOf(-1, 1)) {
            val hx = cx + side * (CAR_W / 2 - 22)
            p.rect(hx - 14, y0 + 4, hx + 14, y0 + 12, Col.rgb(255, 246, 210), r = 4.0)
            val tail = if (lights == "brake") Col.rgb(255, 60, 60) else Col.rgb(190, 30, 40)
            p.rect(hx - 15, y1 - 11, hx + 15, y1 - 4, tail, r = 4.0)
            if (lights == "reverse") p.rect(hx - 5, y1 - 11, hx + 5, y1 - 4, Color.WHITE, r = 3.0)
        }
        sprites[key] = bmp
        return bmp
    }

    private val carPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

    fun pasteCar(cv: Canvas, color: Int, center: Pt, heading: Double, steer: Double = 0.0, lights: String? = null) {
        val spr = carSprite(color, steer, lights)
        val s = cv.save()
        cv.translate(center.first.toFloat(), center.second.toFloat())
        cv.rotate((heading + 90).toFloat())
        cv.drawBitmap(spr, -spr.width / 2f, -spr.height / 2f, carPaint)
        cv.restoreToCount(s)
    }

    // ------------------------------------------------------------------ kinematics
    fun carCenter(axle: Pt, heading: Double): Pt {
        val a = Math.toRadians(heading)
        return pt(axle.first + cos(a) * AXLE_TO_CENTER, axle.second + sin(a) * AXLE_TO_CENTER)
    }

    /** A point on the car: fwd px ahead of the rear axle, side px to the right. */
    fun bodyPoint(axle: Pt, heading: Double, fwd: Double, side: Double): Pt {
        val a = Math.toRadians(heading)
        return pt(axle.first + cos(a) * fwd - sin(a) * side, axle.second + sin(a) * fwd + cos(a) * side)
    }

    fun mirrorPoint(axle: Pt, heading: Double, side: Int): Pt = bodyPoint(axle, heading, CAR_L - REAR_TO_AXLE - 90, side * (CAR_W / 2 + 6))

    /** Move the rear axle ds px (negative = reverse) with a fixed steering angle (exact arc). */
    fun advance(axle: Pt, heading: Double, ds: Double, steer: Double): Pair<Pt, Double> {
        val k = tan(Math.toRadians(steer)) / WHEELBASE
        val a = Math.toRadians(heading)
        if (kotlin.math.abs(k) < 1e-9) return pt(axle.first + cos(a) * ds, axle.second + sin(a) * ds) to heading
        val a2 = a + k * ds
        val x = axle.first + (sin(a2) - sin(a)) / k
        val y = axle.second - (cos(a2) - cos(a)) / k
        return pt(x, y) to Math.toDegrees(a2)
    }

    // ------------------------------------------------------------------ scenes + plans
    class Seg(val kind: String, val ds: Double, val steer: Double, val gear: String)

    class LotLayout(val bayW: Double = 158.0, val n: Int = 7) {
        val top0 = 430.0
        val open = 760.0
        val aisle1 = 1330.0
        val bot1 = aisle1 + 330
        val off = (W - bayW * n) / 2
        val bays = (0 until n).map { off + bayW * (it + 0.5) }
    }

    class StreetLayout {
        val walk0 = 470.0
        val curb = 640.0
        val laneMid = 730.0
        val travelMid = 940.0
        val center = 1075.0
        val oppMid = 1200.0
        val oppPark = 1400.0
        val road1 = 1490.0
        val walk1 = 1660.0
    }

    class Plan(
        val scene: String, val lot: LotLayout?, val street: StreetLayout?, val start: Pt, val heading: Double,
        val segs: List<Seg>, val slot: Int?, val endHeading: Double, val target: Pt,
        val frontCar: Double = 0.0, val backCar: Double = 0.0, val alpha: Double = 45.0,
    )

    fun planBay(method: String, slot: Int, error: Double = 0.0): Plan {
        val L = LotLayout()
        val sx = L.bays[slot]
        val bayCy = (L.top0 + L.open) / 2
        val R = R_MIN
        val ya = L.open + 40 + R
        val start = pt(-CAR_L, ya)
        val segs = ArrayList<Seg>()
        val endHeading: Double
        if (method == "forward_bay") {
            val stopX = sx - R - error
            segs += Seg("approach", stopX - start.first, 0.0, "D")
            segs += Seg("turn", R * PI / 2, -MAX_STEER, "D")
            val finalAxleY = bayCy + AXLE_TO_CENTER
            segs += Seg("straighten", (L.open + 40) - finalAxleY, 0.0, "D")
            endHeading = -90.0
        } else {
            val stopX = sx + R + error
            segs += Seg("approach", stopX - start.first, 0.0, "D")
            segs += Seg("turn", -R * PI / 2, -MAX_STEER, "R")
            val finalAxleY = bayCy - AXLE_TO_CENTER
            segs += Seg("straighten", -((L.open + 40) - finalAxleY), 0.0, "R")
            endHeading = 90.0
        }
        return Plan("lot", L, null, start, 0.0, segs, slot, endHeading, pt(sx, bayCy))
    }

    /** Reverse parallel parking into the gap at the curb. */
    fun planParallel(error: Double = 0.0, targetX: Double = 600.0): Plan {
        val S = StreetLayout()
        val R = R_MIN
        val yt = S.travelMid
        val yp = S.laneMid
        val d = yt - yp
        val alpha = acos(1 - d / (2 * R))
        val back = 2 * R * sin(alpha)
        val finalAxleX = targetX - AXLE_TO_CENTER
        val stopX = finalAxleX + back + error
        val start = pt(-CAR_L, yt)
        val segs = listOf(
            Seg("approach", stopX - start.first, 0.0, "D"),
            Seg("turn", -R * alpha, -MAX_STEER, "R"),
            Seg("counter", -R * alpha, MAX_STEER, "R"),
        )
        val ourRearAtStop = stopX - error - REAR_TO_AXLE
        val frontCenterX = ourRearAtStop + CAR_L / 2
        val backCenterX = targetX - CAR_L - 70
        return Plan("street", null, S, start, 0.0, segs, null, 0.0, pt(targetX, yp), frontCenterX, backCenterX, Math.toDegrees(alpha))
    }

    // ------------------------------------------------------------------ backgrounds
    fun dashed(p: Pen, x0: Double, y0: Double, x1: Double, y1: Double, color: Int, width: Double, dash: Double = 26.0, gap: Double = 20.0, alpha: Int = 255) {
        val L = hypot(x1 - x0, y1 - y0)
        if (L == 0.0) return
        val ux = (x1 - x0) / L
        val uy = (y1 - y0) / L
        var t = 0.0
        while (t < L) {
            val t2 = min(L, t + dash)
            p.line(x0 + ux * t, y0 + uy * t, x0 + ux * t2, y0 + uy * t2, width, color, alpha, caps = false)
            t += dash + gap
        }
    }

    private fun grass(p: Pen) {
        p.canvas.drawColor(GRASS)
        var i = 0
        while (i < H) {
            p.rect(0.0, i.toDouble(), W.toDouble(), i + 45.0, GRASS2)
            i += 90
        }
    }

    fun drawLot(plan: Plan, parked: List<Int>, emptyExtra: Set<Int> = emptySet()): Bitmap {
        val L = plan.lot!!
        val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val p = Pen(cv)
        grass(p)
        p.rect(0.0, L.top0 - 20, W.toDouble(), L.bot1 + 20, ASPHALT)
        for ((y0, y1) in listOf(L.top0 to L.open, L.aisle1 to L.bot1)) {
            for (i in 0..L.n) {
                val x = L.off + L.bayW * i
                p.line(x, y0, x, y1, 5.0, LINE, caps = false)
            }
            val yb = if (y0 == L.top0) y0 else y1
            p.line(L.off, yb, W - L.off, yb, 5.0, LINE, caps = false)
        }
        dashed(p, 40.0, (L.open + L.aisle1) / 2, W - 40.0, (L.open + L.aisle1) / 2, YELLOW, 4.0, 40.0, 34.0)
        var k = 0
        for ((row, ys) in listOf("top" to (L.top0 to L.open), "bot" to (L.aisle1 to L.bot1))) {
            for ((i, bx) in L.bays.withIndex()) {
                if (row == "top" && (i == plan.slot || i in emptyExtra)) continue
                val col = parked[k % parked.size]
                k++
                val heading = if ((i + if (row == "bot") 1 else 0) % 2 == 1) 90.0 else -90.0
                pasteCar(cv, col, pt(bx, (ys.first + ys.second) / 2), heading)
            }
        }
        return bmp
    }

    fun streetParked(plan: Plan): List<Triple<Double, Double, Double>> {
        val S = plan.street!!
        val cars = arrayListOf(
            Triple(plan.frontCar, S.laneMid, 0.0), Triple(plan.backCar, S.laneMid, 0.0),
            Triple(plan.backCar - CAR_L - 80, S.laneMid, 0.0), Triple(plan.frontCar + CAR_L + 70, S.laneMid, 0.0),
        )
        for (x in listOf(140.0, 420.0, 740.0, 1010.0)) cars += Triple(x, S.oppPark, 180.0)
        return cars
    }

    fun drawStreet(plan: Plan, parked: List<Int>): Bitmap {
        val S = plan.street!!
        val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val p = Pen(cv)
        grass(p)
        for ((a, b) in listOf(S.walk0 to S.curb, S.road1 to S.walk1)) {
            p.rect(0.0, a, W.toDouble(), b, WALK)
            var x = 0
            while (x < W) {
                p.line(x.toDouble(), a, x.toDouble(), b, 2.0, Col.shade(WALK, 0.88), caps = false)
                x += 90
            }
        }
        p.rect(0.0, S.curb, W.toDouble(), S.road1, ASPHALT)
        p.rect(0.0, S.curb - 8, W.toDouble(), S.curb, CURB)
        p.rect(0.0, S.road1, W.toDouble(), S.road1 + 8, CURB)
        for (y in listOf(S.laneMid + 90, S.oppPark - 90)) p.line(0.0, y, W.toDouble(), y, 4.0, LINE, caps = false)
        dashed(p, 0.0, S.center, W.toDouble(), S.center, YELLOW, 5.0, 50.0, 36.0)
        for ((i, c) in streetParked(plan).withIndex()) pasteCar(cv, parked[i % parked.size], pt(c.first, c.second), c.third)
        pasteCar(cv, parked.last(), pt(W - 90.0, S.oppMid), 180.0)
        return bmp
    }

    /** Axis-aligned boxes the moving car must not touch (parked cars, curb). */
    fun obstacles(plan: Plan): List<DoubleArray> {
        val boxes = ArrayList<DoubleArray>()
        if (plan.scene == "lot") {
            val L = plan.lot!!
            for ((row, ys) in listOf("top" to (L.top0 to L.open), "bot" to (L.aisle1 to L.bot1))) {
                val cy = (ys.first + ys.second) / 2
                for ((i, bx) in L.bays.withIndex()) {
                    if (row == "top" && i == plan.slot) continue
                    boxes += doubleArrayOf(bx - CAR_W / 2, cy - CAR_L / 2, bx + CAR_W / 2, cy + CAR_L / 2)
                }
            }
        } else {
            for ((x, y, _) in streetParked(plan)) boxes += doubleArrayOf(x - CAR_L / 2, y - CAR_W / 2, x + CAR_L / 2, y + CAR_W / 2)
            boxes += doubleArrayOf(-2000.0, -2000.0, 4000.0, plan.street!!.curb)
        }
        return boxes
    }

    /** True if the car body at this pose overlaps any box (outline sampled every ~20 px). */
    fun hits(axle: Pt, heading: Double, boxes: List<DoubleArray>): Boolean {
        val pts = ArrayList<Pt>()
        for (fx in listOf(-REAR_TO_AXLE, CAR_L - REAR_TO_AXLE)) for (k in 0 until 7) pts += bodyPoint(axle, heading, fx, -CAR_W / 2 + CAR_W * k / 6)
        for (k in 1 until 12) {
            val fwd = -REAR_TO_AXLE + CAR_L * k / 12
            pts += bodyPoint(axle, heading, fwd, -CAR_W / 2)
            pts += bodyPoint(axle, heading, fwd, CAR_W / 2)
        }
        for (b in boxes) for ((x, y) in pts) if (x > b[0] + 4 && x < b[2] - 4 && y > b[1] + 4 && y < b[3] - 4) return true
        return false
    }

    // ------------------------------------------------------------------ HUD pieces
    fun steeringWheel(size: Int = 170): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val p = Pen(cv)
        val k = size / 190.0
        val c = size / 2.0
        val r = c - 6 * k
        p.ellipseBox(c - r, c - r, c + r, c + r, null, Col.rgb(25, 26, 30), 22 * k)
        p.ellipseBox(c - r + 4 * k, c - r + 4 * k, c + r - 4 * k, c + r - 4 * k, null, Col.rgb(70, 72, 80), 6 * k)
        val hub = 34 * k
        p.ellipseBox(c - hub, c - hub * 0.8, c + hub, c + hub * 0.9, Col.rgb(30, 31, 36))
        for (ang in listOf(180.0, 0.0, 90.0)) {
            val a = Math.toRadians(ang)
            p.line(c, c, c + cos(a) * (r - 8 * k), c + sin(a) * (r - 8 * k), 20 * k, Col.rgb(30, 31, 36), caps = false)
        }
        p.rect(c - 9 * k, c - r - 2 * k, c + 9 * k, c - r + 22 * k, Col.rgb(244, 196, 48), r = 4 * k)
        p.ellipseBox(c - 12 * k, c - 10 * k, c + 12 * k, c + 10 * k, Col.rgb(244, 196, 48))
        return bmp
    }
}
