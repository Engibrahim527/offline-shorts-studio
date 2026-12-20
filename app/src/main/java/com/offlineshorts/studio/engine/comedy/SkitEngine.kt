package com.offlineshorts.studio.engine.comedy

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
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
import com.offlineshorts.studio.core.TextKit
import com.offlineshorts.studio.core.isRtl
import com.offlineshorts.studio.engine.EngineOptions
import com.offlineshorts.studio.engine.optList
import com.offlineshorts.studio.engine.strList
import com.offlineshorts.studio.video.VideoEngine
import org.json.JSONObject
import java.util.Random
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Port of the stickman comedy skit renderer (render.py). Input is the same skit JSON as the skill.
 */
class SkitEngine private constructor(private val sk: Skit) : VideoEngine {

    class Member(
        val name: String, var x: Double, var scale: Double, var facing: Int, val slot: Int,
        val outfit: String, val head: String, val shirt: String?, val pants: String?,
        val face: String, val pose: String, val voice: JSONObject,
    )

    class React(val face: String?, val pose: String?, val mark: String?, val isDict: Boolean)

    class Line(
        val who: String, val say: String, val face: String?, val pose: String?, val shot: String, val focus: String?,
        val mark: String?, val reactAll: React?, val react: Map<String, React>, val sfx: List<String>,
        val afterSfx: String?, val shake: Boolean, val flash: Boolean, val pause: Double,
    ) {
        val words: List<Pair<String, Boolean>> = say.split(Regex("\\s+")).filter { it.isNotEmpty() }.map { w ->
            w.replace("*", "") to (w.startsWith("*") || w.trimEnd('?', '!', '.', ',', '؟', '،').endsWith("*"))
        }
        val tts: String = say.replace("*", "")
        var pcm: FloatArray? = null
        var dur = 0.0
        var t0 = 0.0
        var t1 = 0.0
        var env = DoubleArray(0)
        var caps: List<Pair<Double, List<Pair<String, Boolean>>>> = emptyList()
    }

    class Skit(
        val scene: String, val props: Set<String>, val sign: String?, val handle: String?, val endcard: Boolean,
        val endShot: String?, val lead: Double, val tail: Double, val captionY: Double,
        val cast: LinkedHashMap<String, Member>, val lines: List<Line>, val lang: String,
    ) {
        var endLines = 0.0
        var card = 0.0
        var total = 0.0
    }

    companion object {
        val HILITE = listOf("#ff3b6b", "#27e0c4", "#ffd43b").map { Col.hex(it) }
        const val W = 1080.0
        const val H = 1920.0
        const val FPS = 30

        fun parse(json: JSONObject, lang: String): Skit {
            val castJ = json.getJSONObject("cast")
            val names = castJ.keys().asSequence().toList()
            val xs = when (names.size) {
                1 -> listOf(540.0)
                2 -> listOf(300.0, 780.0)
                3 -> listOf(210.0, 540.0, 870.0)
                else -> names.indices.map { 200 + it * 680.0 / max(1, names.size - 1) }
            }
            val cast = LinkedHashMap<String, Member>()
            names.forEachIndexed { i, n ->
                val c = castJ.getJSONObject(n)
                val x = c.optDouble("x", xs[i])
                cast[n] = Member(
                    n, x, c.optDouble("scale", 1.3), c.optInt("facing", if (x < 540) 1 else -1), i,
                    c.optString("outfit", "casual"), c.optString("head", "#ffffff"),
                    c.optString("shirt").ifEmpty { null }, c.optString("pants").ifEmpty { null },
                    c.optString("face", "normal"), c.optString("pose", "idle"), c.optJSONObject("voice") ?: JSONObject(),
                )
            }
            val lines = json.getJSONArray("lines").let { arr ->
                (0 until arr.length()).map { k ->
                    val l = arr.getJSONObject(k)
                    val who = l.getString("who")
                    require(who in cast) { "Line speaker '$who' is not in cast $names" }
                    var reactAll: React? = null
                    val react = HashMap<String, React>()
                    when (val r = l.opt("react")) {
                        is String -> reactAll = React(r, null, null, false)
                        is JSONObject -> for (n in r.keys()) {
                            when (val v = r.get(n)) {
                                is String -> react[n] = React(v, null, null, false)
                                is JSONObject -> react[n] = React(v.optString("face").ifEmpty { null }, v.optString("pose").ifEmpty { null }, v.optString("mark").ifEmpty { null }, true)
                            }
                        }
                    }
                    Line(
                        who, l.getString("say"), l.optString("face").ifEmpty { null }, l.optString("pose").ifEmpty { null },
                        l.optString("shot", "wide"), l.optString("focus").ifEmpty { null }, l.optString("mark").ifEmpty { null },
                        reactAll, react, l.strList("sfx"), l.optString("after_sfx").ifEmpty { null },
                        l.optBoolean("shake"), l.optBoolean("flash"), l.optDouble("pause", 0.2),
                    )
                }
            }
            return Skit(
                json.optString("scene", "jail"), json.strList("props").toSet(), json.optString("sign").ifEmpty { null },
                json.optString("handle").ifEmpty { null }, json.optBoolean("endcard", true), json.optString("end_shot").ifEmpty { null },
                json.optDouble("lead", 0.25), json.optDouble("tail", 1.1), json.optDouble("caption_y", 0.70), cast, lines,
                json.optString("lang", lang),
            )
        }

        /** Builds audio (voice-over through the offline TTS when enabled) and the timeline. */
        suspend fun prepare(json: JSONObject, opt: EngineOptions, voice: VoiceProvider?): SkitEngine {
            val sk = parse(json, opt.lang)
            for (ln in sk.lines) {
                var pcm: FloatArray? = null
                if (opt.voice && voice != null) {
                    val m = sk.cast.getValue(ln.who)
                    val spec = VoiceSpec(
                        lang = sk.lang, slot = m.slot,
                        pitch = (m.voice.optDouble("cartoon", defaultPitch(m.slot))).toFloat(),
                        rate = m.voice.optDouble("speed", 1.05).toFloat(),
                        voiceName = m.voice.optString("android").ifEmpty { null },
                    )
                    pcm = runCatching { voice.speak(ln.tts, spec) }.getOrNull()
                }
                ln.pcm = pcm
                ln.dur = if (pcm == null) 0.3 + 0.3 * ln.words.size else pcm.size.toDouble() / RATE
            }
            var t = sk.lead
            for (ln in sk.lines) {
                ln.t0 = t
                ln.t1 = t + ln.dur
                t = ln.t1 + ln.pause
            }
            sk.endLines = sk.lines.last().t1 + sk.tail
            sk.card = if (sk.handle != null && sk.endcard) 1.4 else 0.0
            sk.total = sk.endLines + sk.card
            return SkitEngine(sk)
        }

        /** Different characters get a different voice colour by default. */
        private fun defaultPitch(slot: Int) = listOf(0.95, 1.2, 1.4, 0.85)[slot % 4]
    }

    override val duration: Double get() = sk.total

    private val bgCache = HashMap<String, Bitmap>()
    private val capCache = HashMap<Pair<Int, Int>, Bitmap>()
    private val blinks: Map<String, List<Double>>
    private val tmpMatrix = Matrix()
    private val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

    init {
        val rnd = Random(11)
        blinks = sk.cast.keys.associateWith { (0 until 60).map { k -> 0.8 + rnd.nextDouble() * 2.4 + k * 3.1 } }
        for (ln in sk.lines) {
            ln.env = envelope(ln)
            ln.caps = chunks(ln)
        }
    }

    // ------------------------------------------------------------------ audio
    override fun audio(): FloatArray {
        val mix = AudioMix(sk.total + 0.5)
        var prev: String? = null
        for (ln in sk.lines) {
            mix.put(ln.pcm, ln.t0)
            if (prev != null && ln.shot != prev && (ln.shot == "close" || ln.shot == "medium")) {
                mix.put(Sfx.get("whoosh"), max(0.0, ln.t0 - 0.18), 0.22)
            }
            prev = ln.shot
            for (s in ln.sfx) mix.put(Sfx.get(s), ln.t0, 0.55)
            ln.afterSfx?.let { mix.put(Sfx.get(it), ln.t1 + 0.05, 0.6) }
        }
        if (sk.card > 0) mix.put(Sfx.get("pop"), sk.endLines, 0.6)
        mix.limit(0.95f)
        return mix.data
    }

    private fun envelope(ln: Line): DoubleArray {
        val frames = ceil(ln.dur * FPS).toInt() + 1
        val pcm = ln.pcm ?: return DoubleArray(frames) { i -> if (i % 5 != 0) 0.55 + 0.45 * sin(i * 2.1) else 0.15 }
        val hop = RATE / FPS
        val rms = DoubleArray(frames) { i ->
            val a = i * hop
            val b = min(pcm.size, (i + 1) * hop)
            if (a >= b) 0.0 else {
                var s = 0.0
                for (k in a until b) s += pcm[k] * pcm[k]
                sqrt(s / (b - a) + 1e-9)
            }
        }
        val sorted = rms.sorted()
        val ref = percentile(sorted, 90.0).takeIf { it > 0 } ?: 1.0
        return DoubleArray(frames) { (rms[it] / ref).coerceIn(0.0, 1.0) }
    }

    private fun percentile(sorted: List<Double>, p: Double): Double {
        if (sorted.isEmpty()) return 0.0
        val pos = (sorted.size - 1) * p / 100
        val lo = pos.toInt()
        val hi = min(sorted.size - 1, lo + 1)
        return sorted[lo] + (sorted[hi] - sorted[lo]) * (pos - lo)
    }

    // ------------------------------------------------------------------ camera
    private data class Cam(val cx: Double, val cy: Double, val z: Double)

    private fun shotCam(ln: Line, shotOverride: String? = null): Cam {
        val shot = shotOverride ?: ln.shot
        val who = sk.cast[ln.focus ?: ln.who] ?: sk.cast.getValue(ln.who)
        val s = who.scale
        var (cx, cy, z) = when (shot) {
            "close" -> Triple(who.x + who.facing * 25 * s, SkitDraw.FLOOR - 560 * s, 2.35)
            "medium" -> Triple(who.x + who.facing * 60 * s, SkitDraw.FLOOR - 430 * s, 1.55)
            else -> Triple(540.0, 960.0, 1.0)
        }
        val hw = W / 2 / z
        val hh = H / 2 / z
        cx = min(max(cx, -560 + hw), W + 560 - hw)
        cy = min(max(cy, -380 + hh), H + 760 - hh)
        return Cam(cx, cy, z)
    }

    /** Canvas transform for a camera: world -> stage pixels. */
    private fun applyCam(c: Canvas, cx: Double, cy: Double, z: Double, ox: Double, oy: Double) {
        c.translate((W / 2 + ox).toFloat(), (H / 2 + oy).toFloat())
        c.scale(z.toFloat(), z.toFloat())
        c.translate(-cx.toFloat(), -cy.toFloat())
    }

    private fun bg(cam: Cam): Bitmap {
        val key = "%.2f,%.2f,%.2f".format(cam.cx, cam.cy, cam.z)
        return bgCache.getOrPut(key) {
            if (bgCache.size > 10) bgCache.clear()
            val bmp = Bitmap.createBitmap(W.toInt(), H.toInt(), Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            c.drawColor(Color.WHITE)
            applyCam(c, cam.cx, cam.cy, cam.z, 0.0, 0.0)
            val pen = Pen(c)
            (SkitDraw.SCENES[sk.scene] ?: SkitDraw.SCENES.getValue("plain"))(pen, sk.props)
            sk.sign?.let { SkitDraw.drawSign(pen, it) }
            bmp
        }
    }

    // ------------------------------------------------------------------ captions
    private fun chunks(ln: Line): List<Pair<Double, List<Pair<String, Boolean>>>> {
        val out = ArrayList<List<Pair<String, Boolean>>>()
        var cur = ArrayList<Pair<String, Boolean>>()
        for (w in ln.words) {
            if (cur.isNotEmpty() && (cur.size >= 3 || (cur + w).joinToString(" ") { it.first }.length > 15)) {
                out += cur
                cur = ArrayList()
            }
            cur += w
        }
        if (cur.isNotEmpty()) out += cur
        val total = ln.words.sumOf { it.first.length + 2 }.toDouble().coerceAtLeast(1.0)
        var t = 0.0
        return out.map { c ->
            val share = c.sumOf { it.first.length + 2 } / total
            val r = t * ln.dur to c
            t += share
            r
        }
    }

    private fun captionImg(words: List<Pair<String, Boolean>>, colorI: Int): Bitmap {
        val rtl = words.any { isRtl(it.first) }
        val toks = words.map { (w, hl) -> w.uppercase() to hl }
        val paints = toks.map { (t, _) -> TextKit.paint(Fonts.Face.BLACK, 96f, t) }
        val space = paints.firstOrNull()?.measureText(" ") ?: 24f
        val widths = toks.mapIndexed { i, (t, _) -> paints[i].measureText(t) + space }
        val lines = ArrayList<MutableList<Int>>()
        var cur = mutableListOf<Int>()
        var cw = 0f
        for (i in toks.indices) {
            if (cur.isNotEmpty() && cw + widths[i] > 940) {
                lines += cur
                cur = mutableListOf()
                cw = 0f
            }
            cur += i
            cw += widths[i]
        }
        lines += cur
        val lh = 112
        val bmp = Bitmap.createBitmap(1000, lh * lines.size + 40, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        for ((li, ln) in lines.withIndex()) {
            val order = if (rtl) ln.reversed() else ln
            var x = (1000 - order.sumOf { widths[it].toDouble() }.toFloat() + space) / 2
            val y = 20f + li * lh
            for (i in order) {
                val (tok, hl) = toks[i]
                val p = paints[i]
                val base = TextKit.topBaseline(y, p)
                val shadow = Paint(p).apply { color = Color.argb(150, 0, 0, 0) }
                TextKit.drawStroked(c, tok, x + 5, base + 7, shadow, 10f, Color.argb(150, 0, 0, 0))
                p.color = if (hl) HILITE[colorI % HILITE.size] else Color.WHITE
                TextKit.drawStroked(c, tok, x, base, p, 10f, Col.rgb(15, 15, 20))
                x += widths[i]
            }
        }
        return bmp
    }

    // ------------------------------------------------------------------ frames
    private fun stateAt(t: Double): Int {
        var idx = 0
        for ((i, ln) in sk.lines.withIndex()) if (t >= ln.t0 - 0.05) idx = i
        return idx
    }

    override fun draw(canvas: Canvas, t: Double) {
        if (sk.card > 0 && t >= sk.endLines) {
            card(canvas, t - sk.endLines)
            return
        }
        val idx = stateAt(t)
        val ln = sk.lines[idx]
        var cam = shotCam(ln)
        if (sk.endShot != null && idx == sk.lines.size - 1 && t > ln.t1 + 0.3) cam = shotCam(ln, sk.endShot)
        val nextT0 = if (idx + 1 < sk.lines.size) sk.lines[idx + 1].t0 else sk.endLines
        val span = max(0.4, nextT0 - ln.t0)
        val prog = min(1.0, max(0.0, (t - ln.t0) / span))
        var m = 1 + 0.045 * prog
        var ox = 0.0
        var oy = 0.0
        if (ln.shake && t - ln.t0 >= 0 && t - ln.t0 < 0.5) {
            val a = 22 * (1 - (t - ln.t0) / 0.5)
            ox = a * sin(t * 93)
            oy = a * cos(t * 71)
            m += 0.06
        }
        val base = bg(cam)
        val cw = W / m
        val ch = H / m
        val x0 = min(max(0.0, (W - cw) / 2 - ox / m), W - cw)
        val y0 = min(max(0.0, (H - ch) / 2 - oy / m), H - ch)
        tmpMatrix.reset()
        tmpMatrix.setTranslate(-x0.toFloat(), -y0.toFloat())
        tmpMatrix.postScale((W / cw).toFloat(), (H / ch).toFloat())
        canvas.drawBitmap(base, tmpMatrix, bmpPaint)

        val save = canvas.save()
        applyCam(canvas, cam.cx, cam.cy, cam.z * m, ox, oy)
        people(Pen(canvas), t, idx, ln)
        canvas.restoreToCount(save)
        if (ln.flash && t - ln.t0 >= 0 && t - ln.t0 < 0.09) canvas.drawColor(Color.argb(170, 255, 255, 255))
        caption(canvas, t, idx, ln)
        sk.handle?.let {
            val p = TextKit.paint(Fonts.Face.BLACK, 32f, it, Color.argb(190, 255, 255, 255))
            TextKit.drawStroked(canvas, it, 44f, TextKit.middleBaseline((H * 0.115).toFloat(), p), p, 3f, Color.argb(140, 0, 0, 0))
        }
    }

    private class Cur(var face: String, var pose: String, var mark: String?)

    private fun people(pen: Pen, t: Double, idx: Int, ln: Line) {
        val cur = sk.cast.mapValues { (_, c) -> Cur(c.face, c.pose, null) }
        for (j in 0..idx) {
            val l = sk.lines[j]
            if (j == idx && t < l.t0) break
            val sp = cur.getValue(l.who)
            sp.face = l.face ?: sp.face
            sp.pose = l.pose ?: "idle"
            sp.mark = if (j == idx) l.mark else null
            for (n in sk.cast.keys) {
                if (n == l.who) continue
                val rv = l.reactAll ?: l.react[n]
                val cn = cur.getValue(n)
                if (rv != null && !rv.isDict) {
                    rv.face?.let { cn.face = it }
                } else if (rv != null) {
                    rv.face?.let { cn.face = it }
                    rv.pose?.let { cn.pose = it }
                    if (j == idx) cn.mark = rv.mark
                }
                if (j == idx && (rv == null || !rv.isDict)) cn.mark = null
            }
        }
        val spk = sk.cast.getValue(ln.who)
        for ((n, c) in sk.cast) {
            val talking = n == ln.who && t >= ln.t0 && t <= ln.t1
            var amp = 0.0
            if (talking) {
                val i = ((t - ln.t0) * FPS).toInt()
                amp = ln.env[min(i, ln.env.size - 1)]
            }
            val target = if (n != ln.who) spk else sk.cast.values.filter { it.name != n }.minByOrNull { abs(it.x - c.x) } ?: c
            val look = if (target.x > c.x) 1.0 else -1.0
            val blink = blinks.getValue(n).any { b -> b <= t && t < b + 0.12 }
            val bob = sin(t * 2.4 + c.slot) * 4
            val st = SkitDraw.ManState(
                c.x, SkitDraw.FLOOR + bob * 0.3, c.facing, c.outfit, c.head, c.shirt, c.pants,
                cur.getValue(n).face, cur.getValue(n).pose, amp, blink, c.scale, look, t,
            )
            SkitDraw.stickman(pen, st)
            cur.getValue(n).mark?.let { mk ->
                val r = 92 * c.scale
                SkitDraw.mark(pen, mk, c.x, SkitDraw.FLOOR - 540 * c.scale - r * 1.5, r)
            }
        }
    }

    private fun caption(canvas: Canvas, t: Double, idx: Int, ln: Line) {
        if (!(t >= ln.t0 && t <= ln.t1 + 0.25)) return
        var k = 0
        for ((i, cp) in ln.caps.withIndex()) if (t - ln.t0 >= cp.first) k = i
        if (ln.caps.isEmpty()) return
        val img = capCache.getOrPut(idx to k) { captionImg(ln.caps[k].second, idx) }
        val age = t - ln.t0 - ln.caps[k].first
        val s = 1 + 0.16 * max(0.0, 1 - age / 0.12)
        val w = img.width * s
        val h = img.height * s
        val y = H * sk.captionY
        val dst = RectF(((W - w) / 2).roundToInt().toFloat(), (y - h / 2).roundToInt().toFloat(), 0f, 0f)
        dst.right = (dst.left + w).toFloat()
        dst.bottom = (dst.top + h).toFloat()
        canvas.drawBitmap(img, null, dst, bmpPaint)
    }

    private fun card(canvas: Canvas, t: Double) {
        canvas.drawColor(Col.rgb(14, 15, 24))
        val s = min(1.0, t / 0.25)
        val follow = (sk.lang == "ar").let { if (it) "تابعني للجزء الثاني" else "FOLLOW FOR PART 2" }
        val p = TextKit.paint(Fonts.Face.BLACK, (70 * (0.8 + 0.2 * s)).toFloat(), follow)
        TextKit.center(canvas, follow, (W / 2).toFloat(), (H * 0.43).toFloat(), p)
        val rp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Col.hex("#ff3b6b") }
        canvas.drawRoundRect(RectF((W / 2 - 330).toFloat(), (H * 0.5).toFloat(), (W / 2 + 330).toFloat(), (H * 0.5 + 110).toFloat()), 55f, 55f, rp)
        val handle = sk.handle ?: ""
        TextKit.center(canvas, handle, (W / 2).toFloat(), (H * 0.5 + 55).toFloat(), TextKit.paint(Fonts.Face.BLACK, 58f, handle))
    }
}
