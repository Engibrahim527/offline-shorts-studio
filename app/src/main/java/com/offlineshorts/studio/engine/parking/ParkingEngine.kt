package com.offlineshorts.studio.engine.parking

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import com.offlineshorts.studio.audio.AudioMix
import com.offlineshorts.studio.audio.RATE
import com.offlineshorts.studio.audio.Sfx
import com.offlineshorts.studio.audio.VoiceProvider
import com.offlineshorts.studio.audio.VoiceSpec
import com.offlineshorts.studio.core.Col
import com.offlineshorts.studio.core.Fonts
import com.offlineshorts.studio.core.Pen
import com.offlineshorts.studio.core.Pt
import com.offlineshorts.studio.core.TextKit
import com.offlineshorts.studio.core.isRtl
import com.offlineshorts.studio.core.pt
import com.offlineshorts.studio.engine.EngineOptions
import com.offlineshorts.studio.engine.strList
import com.offlineshorts.studio.video.VideoEngine
import org.json.JSONObject
import java.util.Random
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** Port of the parking tutorial renderer. Same lesson JSON as the skill (lesson-format.md). */
class ParkingEngine private constructor(
    private val cfg: JSONObject, private val plan: Park.Plan, private val ph: List<Phase>, private val total: Double, private val lang: String,
) : VideoEngine {

    enum class PillKind { TIP, MISTAKE, RETRY, STEP, DONE, NONE }

    class Pose(val axle: Pt, val hd: Double, val steer: Double, val gear: String)

    class Phase(
        val kind: String, val text: String, val pill: String, val pillKind: PillKind, val pcm: FloatArray?, val dur: Double,
        val poses: List<Pose> = emptyList(), val i: Int = 0, val seg: Park.Seg? = null, val axle: Pt = pt(0, 0), val hd: Double = 0.0,
        val prev: Double = 0.0, val pre: Double = 0.0, val motion: Double = 0.0,
    ) {
        var t0 = 0.0
    }

    companion object {
        const val W = 1080.0
        const val H = 1920.0
        val HILITE = Col.hex("#ffd43b")
        val ORANGE = Col.rgb(255, 166, 43)
        val GREEN = Col.rgb(61, 220, 132)
        val RED = Col.rgb(255, 59, 59)
        val METHODS = listOf("reverse_bay", "forward_bay", "parallel")

        val TIPS_EN = mapOf(
            "reverse_bay" to mapOf(
                "intro" to "How to *reverse* into a parking bay",
                "approach" to "Drive past the empty bay. Stop when your *mirror* reaches the red line.",
                "turn" to "Full lock *{dir}* and reverse slowly.",
                "straighten" to "Car straight? *Straighten* the wheel and reverse in.",
                "done" to "*Perfect!* Parked nose-out.",
                "early" to "Turning too *early* hits the car next to you.",
                "late" to "Turning too *late* hits the car on the other side.",
            ),
            "forward_bay" to mapOf(
                "intro" to "How to drive *forward* into a parking bay",
                "approach" to "Drive slowly. Start turning when your *mirror* reaches the red line.",
                "turn" to "Full lock *{dir}* and roll in slowly.",
                "straighten" to "Straighten the wheel and drive *forward* to the end.",
                "done" to "*Perfect!* Straight in the bay.",
                "early" to "Turning too *early* clips the parked car.",
                "late" to "Turning too *late* swings you into the next bay.",
            ),
            "parallel" to mapOf(
                "intro" to "How to *parallel* park in 3 moves",
                "approach" to "Stop when your *rear bumper* lines up with the car in front.",
                "turn" to "Full lock *{dir}* and reverse until the car is at about *{angle}°*.",
                "counter" to "Now full lock *{dir}* and keep reversing.",
                "done" to "*Perfect!* Parallel parked.",
                "early" to "Reverse too *early* and you hit the car behind.",
                "late" to "Reverse too *late* and you hit the car in front.",
            ),
        )

        val TIPS_AR = mapOf(
            "reverse_bay" to mapOf(
                "intro" to "كيف تركن *بالرجوع* داخل الموقف",
                "approach" to "تجاوز الموقف الفارغ. توقف عندما تصل *المرآة* إلى الخط الأحمر.",
                "turn" to "لف المقود *{dir}* بالكامل وارجع ببطء.",
                "straighten" to "السيارة مستقيمة؟ *عدّل* المقود وارجع للداخل.",
                "done" to "*ممتاز!* ركنت ومقدمة السيارة للخارج.",
                "early" to "اللف *مبكرًا* يصدم السيارة المجاورة لك.",
                "late" to "اللف *متأخرًا* يصدم السيارة في الجهة الأخرى.",
            ),
            "forward_bay" to mapOf(
                "intro" to "كيف تدخل الموقف *للأمام*",
                "approach" to "سر ببطء. ابدأ اللف عندما تصل *المرآة* إلى الخط الأحمر.",
                "turn" to "لف المقود *{dir}* بالكامل وادخل ببطء.",
                "straighten" to "عدّل المقود وتقدّم *للأمام* حتى النهاية.",
                "done" to "*ممتاز!* السيارة مستقيمة داخل الموقف.",
                "early" to "اللف *مبكرًا* يحتك بالسيارة المركونة.",
                "late" to "اللف *متأخرًا* يدخلك في الموقف المجاور.",
            ),
            "parallel" to mapOf(
                "intro" to "كيف تركن *بالتوازي* في 3 حركات",
                "approach" to "توقف عندما يتحاذى *الصدام الخلفي* مع السيارة الأمامية.",
                "turn" to "لف المقود *{dir}* بالكامل وارجع حتى تصبح الزاوية *{angle}°* تقريبًا.",
                "counter" to "الآن لف المقود *{dir}* بالكامل واستمر بالرجوع.",
                "done" to "*ممتاز!* ركنت بالتوازي.",
                "early" to "الرجوع *مبكرًا* يصدم السيارة الخلفية.",
                "late" to "الرجوع *متأخرًا* يصدم السيارة الأمامية.",
            ),
        )

        val ERRORS = mapOf(
            "reverse_bay/early" to -115.0, "reverse_bay/late" to 115.0, "forward_bay/early" to 115.0,
            "forward_bay/late" to -115.0, "parallel/early" to -170.0, "parallel/late" to 170.0,
        )

        fun ease(f: Double): Double {
            val v = f.coerceIn(0.0, 1.0)
            return v * v * (3 - 2 * v)
        }

        fun makePlan(cfg: JSONObject, error: Double = 0.0): Park.Plan {
            val m = cfg.optString("method", "reverse_bay")
            if (m == "parallel") return Park.planParallel(error, cfg.optDouble("target_x", 600.0))
            require(m == "reverse_bay" || m == "forward_bay") { "method must be reverse_bay, forward_bay or parallel" }
            val slot = cfg.optInt("slot", 3).coerceIn(1, 5)
            require(slot in 0 until Park.LotLayout().n) { "slot must be 0-6" }
            return Park.planBay(m, slot, error)
        }

        private fun tipText(cfg: JSONObject, lang: String, plan: Park.Plan, key: String, seg: Park.Seg? = null): String {
            val method = cfg.optString("method", "reverse_bay")
            val base = (if (lang == "ar") TIPS_AR else TIPS_EN).getValue(method)
            val custom = cfg.optJSONObject("tips")
            val s = custom?.optString(key)?.takeIf { it.isNotEmpty() } ?: base[key] ?: ""
            val left = (seg?.steer ?: 0.0) < 0
            val dir = if (lang == "ar") (if (left) "يسارًا" else "يمينًا") else (if (left) "left" else "right")
            return s.replace("{dir}", dir).replace("{angle}", ((plan.alpha / 5).roundToInt() * 5).toString())
        }

        suspend fun prepare(json: JSONObject, opt: EngineOptions, voice: VoiceProvider?): ParkingEngine {
            val cfg = JSONObject(json.toString())
            val lang = cfg.optString("lang", opt.lang)
            val ar = lang == "ar"
            val plan = makePlan(cfg)
            val speed = cfg.optDouble("speed", 240.0)
            val narrator = cfg.optJSONObject("narrator") ?: JSONObject()
            val spec = VoiceSpec(lang, 0, narrator.optDouble("cartoon", 1.0).toFloat(), narrator.optDouble("speed", 1.0).toFloat(), narrator.optString("android").ifEmpty { null })
            suspend fun say(text: String): FloatArray? {
                val clean = text.replace("*", "")
                if (!opt.voice || voice == null || clean.isBlank()) return null
                return runCatching { voice.speak(clean, spec) }.getOrNull()
            }
            fun vdur(p: FloatArray?) = if (p == null) 0.0 else p.size.toDouble() / RATE
            val ph = ArrayList<Phase>()
            var t = 0.0
            fun add(p: Phase) {
                p.t0 = t
                ph += p
                t += p.dur
            }
            val intro = tipText(cfg, lang, plan, "intro")
            var p = say(intro)
            add(Phase("intro", intro, if (ar) "نصيحة ركن" else "PARKING TIP", PillKind.TIP, p, max(1.7, vdur(p) + 0.35)))

            val wr = cfg.opt("wrong")
            if (wr != null && wr != JSONObject.NULL && wr != false) {
                val wo = wr as? JSONObject
                val mistake = wo?.optString("mistake", "early")?.ifEmpty { "early" } ?: "early"
                val err = wo?.optDouble("error")?.takeIf { !it.isNaN() } ?: ERRORS["${cfg.optString("method", "reverse_bay")}/$mistake"] ?: -115.0
                val wp = makePlan(cfg, err)
                val boxes = Park.obstacles(wp)
                val poses = ArrayList<Pose>()
                var axle = wp.start
                var hd = wp.heading
                var crashed = false
                for ((i, sg) in wp.segs.withIndex()) {
                    val n = max(2, (abs(sg.ds) / 6).toInt())
                    for (k in 0..n) {
                        val (a, h) = Park.advance(axle, hd, sg.ds * k / n, sg.steer)
                        poses += Pose(a, h, if (i > 0 || k > n - 3) sg.steer else 0.0, sg.gear)
                        if (i > 0 && Park.hits(a, h, boxes)) {
                            crashed = true
                            break
                        }
                    }
                    if (crashed) break
                    val nx = Park.advance(axle, hd, sg.ds, sg.steer)
                    axle = nx.first
                    hd = nx.second
                }
                val driveT = poses.size * 6 / (speed * 1.6)
                add(Phase("wrong_drive", if (ar) "شاهد *الخطأ* الشائع" else "Watch the common *mistake*", if (ar) "خطأ" else "MISTAKE", PillKind.MISTAKE, null, driveT, poses))
                val txt = wo?.optString("say")?.ifEmpty { null } ?: tipText(cfg, lang, plan, mistake)
                p = say(txt)
                add(Phase("wrong_hit", txt, if (ar) "خطأ" else "MISTAKE", PillKind.MISTAKE, p, max(1.3, vdur(p) + 0.35), poses))
                add(Phase("rewind", if (ar) "الآن الطريقة *الصحيحة*" else "Now the *right* way", if (ar) "حاول مجددًا" else "TRY AGAIN", PillKind.RETRY, null, 0.9, poses))
            }
            var axle = plan.start
            var hd = plan.heading
            var prev = 0.0
            val nseg = plan.segs.size
            for ((i, sg) in plan.segs.withIndex()) {
                val txt = tipText(cfg, lang, plan, sg.kind, sg)
                p = say(txt)
                val pre = if (sg.steer != prev || i == 0) 0.5 else 0.2
                val motion = abs(sg.ds) / (speed * if (sg.gear == "R") 0.72 else 1.0)
                val pill = if (ar) "خطوة ${i + 1}/$nseg" else "STEP ${i + 1}/$nseg"
                add(Phase("step", txt, pill, PillKind.STEP, p, max(pre + motion + 0.2, vdur(p) + 0.35), i = i, seg = sg, axle = axle, hd = hd, prev = prev, pre = pre, motion = motion))
                val nx = Park.advance(axle, hd, sg.ds, sg.steer)
                axle = nx.first
                hd = nx.second
                prev = sg.steer
            }
            val done = tipText(cfg, lang, plan, "done")
            p = say(done)
            add(Phase("done", done, if (ar) "تم" else "DONE", PillKind.DONE, p, max(1.6, vdur(p) + 0.5), axle = axle, hd = hd))
            if (cfg.optString("handle").isNotEmpty() && cfg.optBoolean("endcard", true)) add(Phase("card", "", "", PillKind.NONE, null, 1.4))
            return ParkingEngine(cfg, plan, ph, t, lang)
        }
    }

    override val duration: Double get() = total
    private val ar = lang == "ar"

    private val bg: Bitmap
    private val car: Int = runCatching { Col.hex(cfg.optString("car", "#f4c430")) }.getOrDefault(Col.hex("#f4c430"))
    private val wheel = Park.steeringWheel(170)
    private val box: DoubleArray

    init {
        var cols = cfg.strList("parked").mapNotNull { runCatching { Col.hex(it) }.getOrNull() }
        if (cols.isEmpty()) cols = listOf("#f2f2f2", "#d4d8de", "#2b2d33", "#f2f2f2", "#9aa3ad", "#ece9e1", "#f2f2f2").map { Col.hex(it) }
        cols = cols.toMutableList().also { java.util.Collections.shuffle(it, Random(cfg.optLong("seed", 4))) }
        bg = if (plan.scene == "street") Park.drawStreet(plan, cols) else Park.drawLot(plan, cols)
        box = if (plan.scene == "lot") {
            val L = plan.lot!!
            val sx = plan.target.first
            doubleArrayOf(sx - L.bayW / 2 + 10, L.top0 + 10, sx + L.bayW / 2 - 10, L.open - 6)
        } else {
            val S = plan.street!!
            doubleArrayOf(plan.backCar + Park.CAR_L / 2 + 14, S.laneMid - 78, plan.frontCar - Park.CAR_L / 2 - 14, S.laneMid + 78)
        }
    }

    private fun phase(t: Double): Phase {
        var cur = ph[0]
        for (p in ph) if (t >= p.t0) cur = p
        return cur
    }

    private class LivePose(val axle: Pt, val hd: Double, val steer: Double, val gear: String, val moving: Boolean)

    private fun pose(p: Phase, t: Double): LivePose? {
        val lt = t - p.t0
        when (p.kind) {
            "wrong_drive", "wrong_hit", "rewind" -> {
                val ps = p.poses
                if (ps.isEmpty()) return null
                val (idx, moving) = when (p.kind) {
                    "wrong_drive" -> min(ps.size - 1, (lt / p.dur * (ps.size - 1)).toInt()) to true
                    "wrong_hit" -> ps.size - 1 to false
                    else -> max(0, ((1 - lt / p.dur) * (ps.size - 1)).toInt()) to true
                }
                val q = ps[idx]
                return LivePose(q.axle, q.hd, q.steer, q.gear, moving)
            }
            "step" -> {
                val sg = p.seg!!
                if (lt < p.pre) {
                    val f = ease(lt / p.pre)
                    val st = p.prev + (sg.steer - p.prev) * f
                    val prevGear = if (p.i > 0) plan.segs[p.i - 1].gear else "D"
                    return LivePose(p.axle, p.hd, st, if (f > 0.5) sg.gear else prevGear, false)
                }
                val f = ease((lt - p.pre) / max(0.01, p.motion))
                val (a, h) = Park.advance(p.axle, p.hd, sg.ds * f, sg.steer)
                return LivePose(a, h, sg.steer, sg.gear, f < 1.0)
            }
            "done" -> return LivePose(p.axle, p.hd, 0.0, "P", false)
        }
        return null
    }

    private val shakeBuf: Bitmap by lazy { Bitmap.createBitmap(W.toInt(), H.toInt(), Bitmap.Config.ARGB_8888) }

    override fun draw(canvas: Canvas, t: Double) {
        val p = phase(t)
        if (p.kind == "card") {
            card(canvas)
            return
        }
        val lt = t - p.t0
        val shake = p.kind == "wrong_hit" && lt < 0.3
        val cv = if (shake) Canvas(shakeBuf) else canvas
        cv.drawBitmap(bg, 0f, 0f, null)
        val pen = Pen(cv)
        if (p.kind == "done") {
            pen.rect(box[0], box[1], box[2], box[3], Col.withAlpha(GREEN, 70))
            pen.rect(box[0], box[1], box[2], box[3], null, GREEN, 7.0)
        } else {
            val a = (150 + 105 * (0.5 + 0.5 * sin(t * 5))).toInt()
            dashedRect(pen, box, Col.withAlpha(ORANGE, a), 6.0, 24.0, 16.0)
        }
        val pose = pose(p, t)
        if (pose != null && showCue(p, lt)) cue(pen, pose)
        if (pose != null) {
            val lights = if (pose.gear == "R" && pose.moving) "reverse" else if (!pose.moving && p.kind != "done") "brake" else null
            Park.pasteCar(cv, car, Park.carCenter(pose.axle, pose.hd), pose.hd, pose.steer, lights)
        }
        if (p.kind == "wrong_hit" || p.kind == "done") stamps(pen, p, pose, lt)
        hud(cv, p, pose)
        if (shake) {
            val a = 16 * (1 - lt / 0.3)
            canvas.drawColor(Color.BLACK)
            canvas.drawBitmap(shakeBuf, (-a * sin(t * 90)).toFloat(), (-a * cos(t * 70)).toFloat(), null)
        }
        if (p.kind == "rewind") canvas.drawColor(Color.argb(40, 40, 60, 140))
    }

    private fun dashedRect(pen: Pen, b: DoubleArray, color: Int, width: Double, dash: Double, gap: Double) {
        val (x0, y0, x1, y1) = listOf(b[0], b[1], b[2], b[3])
        for ((a, c) in listOf(pt(x0, y0) to pt(x1, y0), pt(x1, y0) to pt(x1, y1), pt(x1, y1) to pt(x0, y1), pt(x0, y1) to pt(x0, y0))) {
            Park.dashed(pen, a.first, a.second, c.first, c.second, color, width, dash, gap)
        }
    }

    private fun showCue(p: Phase, lt: Double): Boolean {
        if (p.kind == "step" && p.seg!!.kind == "approach") return lt > p.pre + p.motion * 0.5
        if (p.kind == "step" && p.i == 1) return lt < p.pre + 0.25
        return false
    }

    private fun cue(pen: Pen, pose: LivePose) {
        if (plan.scene == "lot") {
            val m = Park.mirrorPoint(pose.axle, pose.hd, -1)
            val y0 = plan.lot!!.open
            pen.line(m.first, y0, m.first, m.second, 6.0, RED, caps = false)
            pen.circle(m.first, m.second, 9.0, RED)
        } else {
            val x = plan.frontCar - Park.CAR_L / 2
            pen.line(x, plan.street!!.curb, x, plan.street.travelMid + 70, 6.0, RED, caps = false)
        }
    }

    private fun stamps(pen: Pen, p: Phase, pose: LivePose?, lt: Double) {
        if (p.kind == "wrong_hit" && pose != null) {
            val c = Park.carCenter(pose.axle, pose.hd)
            val s = 1 + 0.35 * max(0.0, 1 - lt / 0.18)
            val r = 64 * s
            pen.ellipse(c.first, c.second, r, r, Color.argb(235, 235, 40, 50), Color.WHITE, r * 0.12)
            val k = r * 0.45
            pen.line(c.first - k, c.second - k, c.first + k, c.second + k, r * 0.22, Color.WHITE, caps = false)
            pen.line(c.first + k, c.second - k, c.first - k, c.second + k, r * 0.22, Color.WHITE, caps = false)
        }
        if (p.kind == "done") {
            val s = 1 + 0.35 * max(0.0, 1 - lt / 0.2)
            val cx = (box[0] + box[2]) / 2
            val cy = if (plan.scene == "street") box[1] - 70 else box[1] - 4
            val r = 58 * s
            pen.ellipse(cx, cy, r, r, Color.argb(240, 40, 190, 105), Color.WHITE, r * 0.12)
            pen.line(listOf(pt(cx - r * 0.45, cy + r * 0.02), pt(cx - r * 0.1, cy + r * 0.38), pt(cx + r * 0.5, cy - r * 0.35)), r * 0.2, Color.WHITE)
        }
    }

    private val wheelPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

    private fun pill(cv: Canvas, x: Float, y: Float, text: String, bg: Int, rightAlign: Boolean, size: Float = 26f): Float {
        val p = TextKit.paint(Fonts.Face.BLACK, size, text, Col.hex("#0b0e1a"))
        val w = p.measureText(text)
        val left = if (rightAlign) x - (w + 30) else x
        cv.drawRoundRect(RectF(left, y, left + w + 30, y + size + 18), (size + 18) / 2, (size + 18) / 2, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bg })
        cv.drawText(text, left + 15, TextKit.middleBaseline(y + (size + 18) / 2, p), p)
        return w + 30
    }

    /** Word-wrapped caption with highlighted *keywords*; right-to-left text is right-aligned. */
    private fun drawRich(cv: Canvas, x: Float, y: Float, text: String, size: Float, maxw: Float, right: Float) {
        val rtl = isRtl(text)
        val words = text.split(Regex("\\s+")).filter { it.isNotEmpty() }.map { it.replace("*", "") to it.contains('*') }
        val paint = TextKit.paint(Fonts.Face.BLACK, size, text)
        val sp = paint.measureText(" ")
        val lines = ArrayList<MutableList<Pair<Pair<String, Boolean>, Float>>>()
        var cur = mutableListOf<Pair<Pair<String, Boolean>, Float>>()
        var cw = 0f
        for (w in words) {
            val wd = paint.measureText(w.first)
            if (cur.isNotEmpty() && cw + sp + wd > maxw) {
                lines += cur
                cur = mutableListOf()
                cw = 0f
            }
            cur += w to wd
            cw += wd + if (cur.size > 1) sp else 0f
        }
        if (cur.isNotEmpty()) lines += cur
        val lh = (size * 1.18f).toInt()
        val stroke = max(3f, (size / 12).toInt().toFloat())
        for ((li, ln) in lines.withIndex()) {
            val base = TextKit.topBaseline(y + li * lh, paint)
            if (rtl) {
                var xx = right
                for ((w, wd) in ln) {
                    paint.color = if (w.second) HILITE else Color.WHITE
                    TextKit.drawStroked(cv, w.first, xx - wd, base, paint, stroke, Col.rgb(16, 18, 14))
                    xx -= wd + sp
                }
            } else {
                var xx = x
                for ((w, wd) in ln) {
                    paint.color = if (w.second) HILITE else Color.WHITE
                    TextKit.drawStroked(cv, w.first, xx, base, paint, stroke, Col.rgb(16, 18, 14))
                    xx += wd + sp
                }
            }
        }
    }

    private fun hud(cv: Canvas, p: Phase, pose: LivePose?) {
        val st = pose?.steer ?: 0.0
        val gear = pose?.gear ?: "P"
        val s = cv.save()
        cv.translate(75f + wheel.width / 2f, 140f + wheel.height / 2f)
        cv.rotate((st / Park.MAX_STEER * 450).toFloat())
        cv.drawBitmap(wheel, -wheel.width / 2f, -wheel.height / 2f, wheelPaint)
        cv.restoreToCount(s)
        val gc = mapOf("D" to Col.rgb(61, 220, 132), "R" to Col.rgb(255, 70, 70), "P" to Col.rgb(160, 168, 180)).getValue(gear)
        val lbl = if (ar) mapOf("D" to "D · قيادة", "R" to "R · رجوع", "P" to "P · توقف").getValue(gear)
        else mapOf("D" to "D · DRIVE", "R" to "R · REVERSE", "P" to "P · PARK").getValue(gear)
        val f = TextKit.paint(Fonts.Face.BLACK, 26f, lbl, Col.hex("#0b0e1a"))
        val w = f.measureText(lbl)
        cv.drawRoundRect(RectF(160 - w / 2 - 16, 322f, 160 + w / 2 + 16, 360f), 19f, 19f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = gc })
        cv.drawText(lbl, 160 - w / 2, TextKit.middleBaseline(341f, f), f)
        if (pose != null && abs(st) > 3) {
            val left = st < 0
            val txt = if (ar) (if (abs(st) > 30) "لف كامل " else "لف ") + (if (left) "يسار" else "يمين")
            else (if (abs(st) > 30) "FULL LOCK " else "TURN ") + (if (left) "LEFT" else "RIGHT")
            val f2 = TextKit.paint(Fonts.Face.BLACK, 22f, txt, Color.WHITE)
            val w2 = f2.measureText(txt)
            TextKit.drawStroked(cv, txt, 160 - w2 / 2, TextKit.topBaseline(372f, f2), f2, 3f, Col.rgb(16, 18, 14))
        }
        val x0 = 300f
        val colr = when (p.pillKind) {
            PillKind.MISTAKE -> Col.rgb(255, 70, 70)
            PillKind.RETRY -> Col.rgb(110, 160, 255)
            PillKind.DONE -> Col.rgb(61, 220, 132)
            else -> Col.rgb(255, 212, 59)
        }
        val rtl = isRtl(p.text) || ar
        if (p.pill.isNotEmpty()) pill(cv, if (rtl) (W - 40).toFloat() else x0, 150f, p.pill, colr, rtl)
        val size = if (p.text.length < 48) 58f else 50f
        drawRich(cv, x0, 210f, p.text, size, (W - x0 - 40).toFloat(), (W - 40).toFloat())
        val handle = cfg.optString("handle")
        if (handle.isNotEmpty()) {
            val hp = TextKit.paint(Fonts.Face.BLACK, 30f, handle, Color.argb(200, 255, 255, 255))
            TextKit.center(cv, handle, (W / 2).toFloat(), (H - 150).toFloat(), hp, 3f, Col.rgb(16, 18, 14))
        }
    }

    private fun card(cv: Canvas) {
        cv.drawColor(Col.rgb(14, 15, 24))
        val l1 = if (ar) "تابعني للمزيد من" else "FOLLOW FOR MORE"
        val l2 = if (ar) "نصائح الركن" else "PARKING TIPS"
        TextKit.center(cv, l1, (W / 2).toFloat(), (H * 0.42).toFloat(), TextKit.paint(Fonts.Face.BLACK, 70f, l1))
        TextKit.center(cv, l2, (W / 2).toFloat(), (H * 0.47).toFloat(), TextKit.paint(Fonts.Face.BLACK, 70f, l2, HILITE))
        cv.drawRoundRect(RectF((W / 2 - 330).toFloat(), (H * 0.53).toFloat(), (W / 2 + 330).toFloat(), (H * 0.53 + 110).toFloat()), 55f, 55f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Col.hex("#ff3b6b") })
        val handle = cfg.optString("handle")
        TextKit.center(cv, handle, (W / 2).toFloat(), (H * 0.53 + 55).toFloat(), TextKit.paint(Fonts.Face.BLACK, 58f, handle))
    }

    // ------------------------------------------------------------------ audio
    override fun audio(): FloatArray {
        val mix = AudioMix(total + 0.5)
        for (p in ph) {
            mix.put(p.pcm, p.t0 + 0.1)
            when (p.kind) {
                "wrong_hit" -> mix.put(Sfx.get("buzz"), p.t0, 0.7)
                "rewind" -> mix.put(Sfx.get("rewind"), p.t0, 0.6)
                "done" -> mix.put(Sfx.get("ding"), p.t0, 0.7)
                "card" -> mix.put(Sfx.get("pop"), p.t0, 0.6)
                "step" -> {
                    if (p.seg!!.steer != p.prev) mix.put(Sfx.get("tick"), p.t0 + 0.05, 0.8)
                    if (p.seg.gear == "R") {
                        var tt = p.t0 + p.pre
                        while (tt < p.t0 + p.pre + p.motion) {
                            mix.put(Sfx.get("beep"), tt, 0.55)
                            tt += 0.42
                        }
                    }
                }
            }
        }
        mix.limit(0.95f)
        return mix.data
    }
}
