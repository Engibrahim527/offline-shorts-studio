package com.offlineshorts.studio.engine.money

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.offlineshorts.studio.audio.AudioMix
import com.offlineshorts.studio.audio.Music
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
import com.offlineshorts.studio.engine.mergeJson
import com.offlineshorts.studio.engine.optList
import com.offlineshorts.studio.engine.strList
import com.offlineshorts.studio.video.VideoEngine
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Port of the money-mindset renderer. A story is a list of beats; numbers glide from the last
 * beat to the new one so the world grows on screen. Same JSON as the skill (story-format.md).
 */
class MoneyEngine private constructor(private val st: JSONObject, private val states: List<JSONObject>, private val lang: String) : VideoEngine {

    companion object {
        const val W = 1080.0
        private val G = MoneyDraw.GROUND
        val SIDES = listOf("left", "right")
        val NUM_PROPS = listOf("tree", "fruit", "pile", "bars", "debt", "jar", "bills", "bags")
        val FLAG_PROPS = listOf("tv", "car", "hammock", "phone")
        val OFFS = mapOf("tree" to -150.0, "pile" to 100.0, "bars" to 100.0, "debt" to -120.0, "jar" to 105.0, "tv" to -150.0, "car" to -150.0, "bills" to -70.0, "bags" to 90.0)

        private fun defaultSide(side: String) = JSONObject().apply {
            put("x", if (side == "left") 290 else 790)
            put("face", if (side == "left") 1 else -1)
            put("pose", "stand"); put("tone", "white"); put("show", true)
            put("props", JSONObject()); put("flow", "none"); put("sign", ""); put("at", JSONObject())
        }

        fun ease(u: Double): Double {
            val v = u.coerceIn(0.0, 1.0)
            return v * v * (3 - 2 * v)
        }

        /** Expands beats into full states (everything not repeated stays the same). */
        fun load(st: JSONObject): List<JSONObject> {
            var cur = JSONObject().apply {
                put("left", mergeJson(defaultSide("left"), st.optJSONObject("cast")?.optJSONObject("left")))
                put("right", mergeJson(defaultSide("right"), st.optJSONObject("cast")?.optJSONObject("right")))
                put("lights", JSONObject()); put("storm", 0); put("crowd", 0)
                put("label", ""); put("quote", ""); put("title", JSONArray()); put("tag", ""); put("say", ""); put("end", false)
            }
            val out = ArrayList<JSONObject>()
            for (b in st.optList("beats")) {
                val nxt = JSONObject(cur.toString())
                nxt.put("say", "")
                nxt.put("sfx", JSONArray())
                for (k in b.keys()) {
                    val v = b.get(k)
                    when {
                        k in SIDES -> nxt.put(k, mergeJson(nxt.getJSONObject(k), v as? JSONObject))
                        k == "lights" -> nxt.put("lights", mergeJson(nxt.getJSONObject("lights"), v as? JSONObject))
                        else -> nxt.put(k, v)
                    }
                }
                nxt.put("dur", b.optDouble("dur", 3.0))
                out += nxt
                cur = nxt
            }
            require(out.isNotEmpty()) { "The story has no beats" }
            return out
        }

        suspend fun prepare(json: JSONObject, opt: EngineOptions, voice: VoiceProvider?): MoneyEngine {
            val lang = json.optString("lang", opt.lang)
            val states = load(json)
            val pcms = HashMap<Int, FloatArray>()
            if (opt.voice && voice != null) {
                val narrator = json.optJSONObject("narrator") ?: JSONObject()
                val spec = VoiceSpec(lang, 0, narrator.optDouble("cartoon", 1.0).toFloat(), narrator.optDouble("speed", 1.0).toFloat(), narrator.optString("android").ifEmpty { null })
                for ((i, b) in states.withIndex()) {
                    val say = b.optString("say")
                    if (say.isEmpty()) continue
                    val pcm = runCatching { voice.speak(MoneyDraw.stripTokens(say), spec) }.getOrNull() ?: continue
                    pcms[i] = pcm
                    b.put("dur", max(b.getDouble("dur"), pcm.size.toDouble() / RATE + 0.7))
                }
            }
            var t = 0.0
            for (b in states) {
                b.put("t0", t)
                t += b.getDouble("dur")
            }
            return MoneyEngine(json, states, lang).also { it.pcms = pcms; it.len = t }
        }
    }

    private var pcms: Map<Int, FloatArray> = emptyMap()
    private var len = 0.0
    override val duration: Double get() = len

    private val stage = st.optString("stage", "street")
    private val base: Bitmap by lazy { MoneyDraw.stageBase(stage, st.optInt("seed", 1)) }
    private val lights: MoneyDraw.Lights by lazy { MoneyDraw.Lights(stage) }

    private class Coin(val t: Double, val side: String, val flow: String, val k: Int)
    private class Event(val t: Double, val name: String, val gain: Double)

    private val coins = ArrayList<Coin>()
    private val events = ArrayList<Event>()
    private var planned = false

    private fun planCoins() {
        if (planned) return
        planned = true
        for (b in states) {
            val t0 = b.getDouble("t0")
            val dur = b.getDouble("dur")
            for (side in SIDES) {
                val s = b.getJSONObject(side)
                val flow = s.optString("flow", "none")
                if (flow == "none") continue
                val rate = s.optDouble("rate", 0.5).coerceAtLeast(0.1)
                var k = 0
                while (true) {
                    val ts = t0 + 0.35 + k * rate
                    if (ts > t0 + dur - 0.7) break
                    coins += Coin(ts, side, flow, k)
                    val snd = mapOf("save" to "coin", "harvest" to "coin", "payday" to "coin", "spend" to "pop_soft")[flow]
                    if (snd != null) events += Event(ts + if (flow != "spend") 0.75 else 0.05, snd, if (flow == "spend") 0.3 else 0.45)
                    k++
                }
            }
        }
    }

    // ------------------------------------------------------------------ state at time t
    private class SideState(
        val x: Double, val face: Int, val tone: Int, val show: Boolean, val flow: String, val sign: String, val signc: String?,
        val pose: String, val ppose: String, val at: JSONObject, val props: Map<String, Double>, val flags: Map<String, Any?>, val pu: Double,
    )

    private class Scene(
        val i: Int, val cur: JSONObject, val prev: JSONObject, val lt: Double, val u: Double, val lights: Map<String, Double>,
        val storm: Double, val crowdA: Double, val sides: Map<String, SideState>,
    )

    private fun num(prev: JSONObject, cur: JSONObject, key: String, u: Double): Double {
        val a = prev.optDouble(key, 0.0).let { if (it.isNaN()) 0.0 else it }
        val b = cur.optDouble(key, 0.0).let { if (it.isNaN()) 0.0 else it }
        return a + (b - a) * u
    }

    private fun sceneAt(t: Double): Scene {
        var i = 0
        while (i + 1 < states.size && states[i + 1].getDouble("t0") <= t) i++
        val cur = states[i]
        val prev = if (i > 0) states[i - 1] else cur
        val lt = t - cur.getDouble("t0")
        val u = ease(lt / cur.optDouble("ease", 1.1))
        val lights = HashMap<String, Double>()
        val pl = prev.getJSONObject("lights")
        val cl = cur.getJSONObject("lights")
        for (k in pl.keys().asSequence() + cl.keys().asSequence()) lights[k] = num(pl, cl, k, u)
        val sides = SIDES.associateWith { side ->
            val p = prev.getJSONObject(side)
            val c = cur.getJSONObject(side)
            val pp = p.optJSONObject("props") ?: JSONObject()
            val cp = c.optJSONObject("props") ?: JSONObject()
            SideState(
                num(p, c, "x", u), c.optInt("face", 1), MoneyDraw.c(c.optString("tone", "white")), c.optBoolean("show", true),
                c.optString("flow", "none"), c.optString("sign", ""), c.optString("signc").ifEmpty { null },
                c.optString("pose", "stand"), p.optString("pose", "stand"), c.optJSONObject("at") ?: JSONObject(),
                NUM_PROPS.associateWith { num(pp, cp, it, u) }, FLAG_PROPS.associateWith { cp.opt(it) }, ease(lt / 0.55),
            )
        }
        return Scene(i, cur, prev, lt, u, lights, num(prev, cur, "storm", u), num(prev, cur, "crowd", u), sides)
    }

    private fun flag(v: Any?): Boolean = when (v) {
        null -> false
        is Number -> v.toDouble() != 0.0
        is Boolean -> v
        is String -> v.isNotEmpty() && v != "0"
        else -> true
    }

    // ------------------------------------------------------------------ text
    private fun textLayer(cv: Canvas, sc: Scene) {
        val cur = sc.cur
        val prev = sc.prev
        val lt = sc.lt
        fun fade(key: String): Int {
            if (sc.i > 0 && cur.opt(key)?.toString() == prev.opt(key)?.toString()) return 255
            return (255 * ease(lt / 0.45)).toInt()
        }
        val title = cur.strList("title")
        var y = 160.0
        val tag = cur.optString("tag")
        if (tag.isNotEmpty()) {
            val p = TextKit.paint(Fonts.Face.MONO, 22f, tag, Col.rgb(200, 200, 206))
            val w = p.measureText(tag) + 40
            val a = fade("tag")
            Pen(cv).rect(W / 2 - w / 2, y - 22, W / 2 + w / 2, y + 22, null, Col.rgb(170, 170, 176), 3.0, 22.0, a)
            p.alpha = a
            TextKit.center(cv, tag, (W / 2).toFloat(), y.toFloat(), p)
            y += 80
        }
        if (title.isNotEmpty()) {
            val a = fade("title")
            for (ln in title) {
                MoneyDraw.drawLine(cv, y, ln, Fonts.Face.MONO, fitSize(ln, Fonts.Face.MONO, 70f, 1000f), a)
                y += 92
            }
            y += 20
        }
        val label = cur.optString("label")
        if (label.isNotEmpty()) {
            val p = TextKit.paint(Fonts.Face.MONO, 30f, label, Col.rgb(170, 170, 178))
            p.alpha = fade("label")
            if (!isRtl(label)) p.letterSpacing = 10f / 30f
            TextKit.center(cv, label, (W / 2).toFloat(), max(y, 210.0).toFloat(), p)
        }
        val quote = cur.optString("quote")
        if (quote.isNotEmpty()) {
            val a = fade("quote")
            val qy = cur.optDouble("quote_y", 1420.0)
            for ((k, ln) in quote.split("\n").withIndex()) {
                MoneyDraw.drawLine(cv, qy + k * 82, ln, Fonts.Face.ITALIC, fitSize(ln, Fonts.Face.ITALIC, 62f, 1020f), a)
            }
        }
        val say = cur.optString("say")
        if (say.isNotEmpty() && st.optBoolean("captions", true)) {
            val a = (255 * ease(lt / 0.3)).toInt()
            for ((k, ln) in MoneyDraw.wrap(say, Fonts.Face.BLACK, 46f, 900f).take(3).withIndex()) {
                MoneyDraw.drawLine(cv, cur.optDouble("say_y", 1600.0) + k * 62, ln, Fonts.Face.BLACK, 46f, a)
            }
        }
        val handle = st.optString("handle")
        if (handle.isNotEmpty()) {
            TextKit.center(cv, handle, (W / 2).toFloat(), 1790f, TextKit.paint(Fonts.Face.MONO, 22f, handle, Col.rgb(90, 90, 98)))
        }
    }

    /** Long titles (other languages, user text) shrink so they never leave the frame. */
    private fun fitSize(line: String, face: Fonts.Face, size: Float, maxw: Float): Float {
        val s = MoneyDraw.stripTokens(line)
        val w = TextKit.paint(face, size, s).measureText(s)
        return if (w > maxw) size * maxw / w else size
    }

    // ------------------------------------------------------------------ frames
    private fun anchor(s: SideState, k: String): Double = s.x + s.at.optDouble(k, OFFS[k] ?: 0.0) * s.face

    private fun target(sc: Scene, side: String, flow: String): Pt {
        val s = sc.sides.getValue(side)
        val curProps = sc.cur.getJSONObject(side).optJSONObject("props") ?: JSONObject()
        if (flow == "save" || flow == "harvest") {
            for (k in listOf("pile", "bars", "jar")) {
                if ((s.props[k] ?: 0.0) > 0 || flag(curProps.opt(k))) {
                    return pt(anchor(s, k), G - 40 - min(60.0, s.props["pile"] ?: 0.0).pow(0.5) * 9)
                }
            }
            if ((s.props["tree"] ?: 0.0) > 0 || flag(curProps.opt("tree"))) return pt(anchor(s, "tree"), G - 90)
            return pt(anchor(s, "pile"), G - 20)
        }
        if (flow == "spend") return pt(s.x - 60 * s.face + 40, 360)
        return pt(s.x + 40 * s.face, G - 170)
    }

    private val darkPaint = Paint()

    override fun draw(canvas: Canvas, t: Double) {
        planCoins()
        val sc = sceneAt(t)
        canvas.drawBitmap(base, 0f, 0f, null)
        var lv: Map<String, Double> = sc.lights
        val storm = sc.storm
        if (storm > 0.05) lv = lv.mapValues { (_, v) -> v * (1 - 0.6 * storm) }
        lights.apply(canvas, lv, t)
        if (storm > 0.05 && sc.cur.optBoolean("lightning") && sc.lt > 0.2 && sc.lt < 0.32) {
            darkPaint.color = Color.argb(128, 60, 60, 80)
            canvas.drawRect(0f, 0f, W.toFloat(), MoneyDraw.H.toFloat(), darkPaint)
        }
        val pen = Pen(canvas)
        val moon = lv["moon"] ?: 0.0
        if (moon > 0.05) {
            pen.circle(170.0, 300.0, 26.0, Col.rgb(210, 210, 222), alpha = (255 * min(1.0, moon)).toInt())
            pen.circle(162.0, 292.0, 6.0, Col.rgb(180, 180, 194), alpha = (255 * min(1.0, moon)).toInt())
        }
        if (storm > 0.05) {
            MoneyDraw.cloud(pen, 330.0, 400.0, 1.2, (255 * min(1.0, storm)).toInt())
            MoneyDraw.rain(pen, 0.0, 620.0, 440.0, t, (190 * min(1.0, storm)).toInt())
        }
        val n = sc.crowdA.roundToInt()
        val lx = sc.sides.getValue("left").x
        for (k in 0 until n) {
            val ox = (if (k % 2 == 0) 1 else -1) * (70 + 55 * (k / 2))
            val ph = t * 2.2 + k * 1.7
            MoneyDraw.stickman(pen, lx + ox, MoneyDraw.poseAt("dance", ph / 2.2), if (ox < 0) 1 else -1, MoneyDraw.c("gray"), 0.95, 235)
        }
        for (side in SIDES) drawSide(pen, sc, side, t)
        drawCoins(pen, sc, t)
        textLayer(canvas, sc)
    }

    private fun drawSide(pen: Pen, sc: Scene, side: String, t: Double) {
        val s = sc.sides.getValue(side)
        val P = s.props
        val ar = lang == "ar"
        if (P.getValue("tree") > 0.01) MoneyDraw.tree(pen, anchor(s, "tree"), P.getValue("tree"), P.getValue("fruit"), t)
        if (flag(s.flags["tv"])) MoneyDraw.tv(pen, anchor(s, "tv"), t)
        if (flag(s.flags["car"])) MoneyDraw.car(pen, anchor(s, "car"), if (s.flags["car"] != "owned") MoneyDraw.c("gray") else Col.rgb(150, 150, 160))
        if (P.getValue("debt") > 0.02) MoneyDraw.debtBag(pen, anchor(s, "debt"), min(1.6, P.getValue("debt")), if (ar) "دَين" else "DEBT")
        if (P.getValue("bills") >= 1) MoneyDraw.bills(pen, anchor(s, "bills"), P.getValue("bills"), if (ar) "فواتير" else "BILLS")
        if (P.getValue("jar") > 0.01) MoneyDraw.jar(pen, anchor(s, "jar"), P.getValue("jar"))
        if (P.getValue("pile") >= 1) MoneyDraw.pile(pen, anchor(s, "pile"), P.getValue("pile"))
        if (P.getValue("bars") >= 1) MoneyDraw.pile(pen, anchor(s, "bars"), P.getValue("bars"), "bars")
        if (P.getValue("bags") >= 1) MoneyDraw.bags(pen, anchor(s, "bags"), P.getValue("bags").toInt())
        if (!s.show) return
        val hammock = flag(s.flags["hammock"])
        if (hammock) {
            MoneyDraw.hammock(pen, anchor(s, "tree"), s.x, s.tone, s.face)
        } else {
            val pose = MoneyDraw.blend(MoneyDraw.poseAt(s.ppose, t), MoneyDraw.poseAt(s.pose, t), s.pu)
            val bob = sin(t * 2.0 + if (side == "left") 0.0 else 1.3) * 2.5
            MoneyDraw.stickman(pen, s.x, pose, s.face, s.tone, bob = bob)
            if (flag(s.flags["phone"])) {
                val hx = s.x + pose.getValue("ah").first * s.face
                val hy = G + pose.getValue("ah").second
                pen.rect(hx - 12, hy - 22, hx + 12, hy + 18, Col.rgb(30, 40, 60), Col.rgb(150, 190, 255), 3.0, 4.0)
            }
        }
        val signX = if (!hammock) s.x else (s.x + anchor(s, "tree")) / 2
        MoneyDraw.sign(pen, signX, s.sign, MoneyDraw.c(s.signc ?: if (side == "left") "red" else "gold"))
    }

    private fun drawCoins(pen: Pen, sc: Scene, t: Double) {
        for (c in coins) {
            val u = (t - c.t) / 0.8
            if (u < 0 || u > 1) continue
            val s = sc.sides.getValue(c.side)
            val pose = MoneyDraw.poseAt(s.pose, t)
            val hand = pt(s.x + pose.getValue("ah").first * s.face, G + pose.getValue("ah").second)
            val p0: Pt
            val p2: Pt
            when (c.flow) {
                "payday" -> {
                    p0 = pt(hand.first + (c.k % 3 - 1) * 30, 200)
                    p2 = hand
                }
                "harvest" -> {
                    val tx = anchor(s, "tree")
                    val tr = s.props.getValue("tree")
                    val h = 90 + 400 * tr
                    val R = 60 + 115 * tr
                    p0 = pt(tx + ((c.k * 37) % 100 - 50) / 100.0 * R, G - 82 - h - R * 0.2)
                    p2 = target(sc, c.side, "save")
                }
                else -> {
                    p0 = hand
                    p2 = target(sc, c.side, c.flow)
                }
            }
            val mid = pt((p0.first + p2.first) / 2, min(p0.second, p2.second) - if (c.flow != "payday") 160 else 0)
            val x = (1 - u).pow(2) * p0.first + 2 * (1 - u) * u * mid.first + u * u * p2.first
            val y = (1 - u).pow(2) * p0.second + 2 * (1 - u) * u * mid.second + u * u * p2.second
            if (c.flow == "spend") {
                MoneyDraw.coinIcon(pen, x, y, 14.0, (255 * (1 - u).pow(0.6)).toInt(), t * 9)
                if (u > 0.7) MoneyDraw.sparkle(pen, x, y, (u - 0.7) / 0.3)
            } else MoneyDraw.coinIcon(pen, x, y, 14.0, 255, t * 9)
        }
    }

    // ------------------------------------------------------------------ audio
    override fun audio(): FloatArray {
        planCoins()
        val mix = AudioMix(len + 0.5)
        val mood = st.optString("music", "calm")
        if (mood != "none") {
            val m = Music.music(len + 0.5, mood)
            for (k in 0 until min(m.size, mix.data.size)) mix.data[k] += 1.5f * m[k]
        }
        for (e in events) mix.put(Sfx.get(e.name), e.t, e.gain)
        for ((i, b) in states.withIndex()) {
            val t0 = b.getDouble("t0")
            for (name in b.strList("sfx")) mix.put(Sfx.get(if (name == "pop") "pop_soft" else if (name == "whoosh") "whoosh_soft" else if (name == "tick") "tick_soft" else name), t0 + 0.05)
            if (b.optDouble("storm", 0.0) > 0.3) mix.put(Sfx.rain(b.getDouble("dur")), t0, min(1.0, b.optDouble("storm", 0.0)))
            if (b.optBoolean("lightning")) mix.put(Sfx.get("thunder"), t0 + 0.2)
            pcms[i]?.let { pcm ->
                val i0 = ((t0 + 0.25) * RATE).toInt()
                mix.scale(i0, i0 + pcm.size, 0.55f)
                mix.put(pcm, t0 + 0.25)
            }
        }
        val peak = mix.peak().takeIf { it > 0 } ?: 1f
        val g = 1f / max(1f, peak / 0.89f)
        for (k in mix.data.indices) mix.data[k] *= g
        return mix.data
    }
}
