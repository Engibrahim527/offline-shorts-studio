package com.offlineshorts.studio.audio

import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

const val RATE = 44100

/**
 * Sound effects and music made from math (a port of the skills' numpy sfx.py files).
 * No samples are used, so nothing has copyright problems and everything works offline.
 */
object Synth {
    fun n(sec: Double) = (RATE * sec).toInt()

    fun t(i: Int) = i.toDouble() / RATE

    /** sin(2*pi*cumsum(f)/RATE) for a frequency curve f(t). */
    inline fun chirp(len: Int, f: (Double) -> Double): DoubleArray {
        val out = DoubleArray(len)
        var acc = 0.0
        for (i in 0 until len) {
            acc += f(t(i))
            out[i] = sin(2 * PI * acc / RATE)
        }
        return out
    }

    fun env(n: Int, attack: Double = 0.005, release: Double? = null): DoubleArray {
        val e = DoubleArray(n) { 1.0 }
        val a = max(1, (RATE * attack).toInt())
        for (i in 0 until min(a, n)) e[i] = if (a == 1) 0.0 else i.toDouble() / (a - 1)
        if (release != null) {
            val r = min(n, (RATE * release).toInt())
            for (k in 0 until r) e[n - r + k] *= if (r == 1) 0.0 else 1.0 - k.toDouble() / (r - 1)
        }
        return e
    }

    fun noise(len: Int, seed: Long): DoubleArray {
        val r = Random(seed)
        return DoubleArray(len) { r.nextGaussian() }
    }

    /** numpy.convolve(x, ones(k)/k, mode='same') */
    fun boxSame(x: DoubleArray, k: Int): DoubleArray {
        val out = DoubleArray(x.size)
        val pre = DoubleArray(x.size + 1)
        for (i in x.indices) pre[i + 1] = pre[i] + x[i]
        val left = (k - 1) / 2
        for (i in x.indices) {
            // numpy 'same' centres the full convolution; window covers [i - (k-1) + off, i + off]
            val hi = min(x.size - 1, i + (k - 1 - left))
            val lo = max(0, i - left)
            out[i] = (pre[hi + 1] - pre[lo]) / k
        }
        return out
    }

    fun f32(x: DoubleArray) = FloatArray(x.size) { x[it].toFloat() }
}

object Sfx {
    private val cache = HashMap<String, FloatArray?>()

    fun get(name: String?): FloatArray? {
        if (name == null) return null
        return synchronized(cache) { cache.getOrPut(name) { make(name)?.let { Synth.f32(it) } } }
    }

    private fun make(name: String): DoubleArray? = when (name) {
        "pop" -> pop(0.6)
        "pop_soft" -> pop(0.5)
        "whoosh" -> whoosh(0.38, 18, 0.9, 7)
        "whoosh_soft" -> whoosh(0.42, 22, 1.2, 7)
        "boom" -> boom()
        "boing" -> boing()
        "ding" -> ding()
        "drum" -> drum()
        "tick" -> tick(0.4)
        "tick_soft" -> tick(0.3)
        "coin" -> coin()
        "cash" -> cash()
        "sparkle" -> sparkle()
        "thunder" -> thunder()
        "sad" -> sad()
        "rise" -> rise()
        "buzz" -> buzz()
        "beep" -> beep()
        "rewind" -> rewind()
        else -> null
    }

    private fun pop(vol: Double): DoubleArray {
        val n = Synth.n(0.09)
        val s = Synth.chirp(n) { t -> 900 * exp(-t * 30) + 250 }
        return DoubleArray(n) { vol * s[it] * exp(-Synth.t(it) * 40) }
    }

    private fun whoosh(sec: Double, k: Int, vol: Double, seed: Long): DoubleArray {
        val n = Synth.n(sec)
        val x = Synth.boxSame(Synth.noise(n, seed), k)
        val last = Synth.t(n - 1)
        return DoubleArray(n) { vol * x[it] * sin(PI * Synth.t(it) / last).pow(2) }
    }

    private fun boom(): DoubleArray {
        val n = Synth.n(0.7)
        val s = Synth.chirp(n) { t -> 120 * exp(-t * 6) + 42 }
        val out = DoubleArray(n) { s[it] * exp(-Synth.t(it) * 5) }
        val nz = Synth.noise(600, 3)
        for (i in 0 until 600) out[i] += nz[i] * (0.6 - 0.6 * i / 599.0)
        return DoubleArray(n) { 0.9 * out[it] }
    }

    private fun boing(): DoubleArray {
        val n = Synth.n(0.55)
        val last = Synth.t(n - 1)
        val s = Synth.chirp(n) { t -> 180 + 140 * t / last + 35 * sin(2 * PI * 14 * t) }
        val e = Synth.env(n)
        return DoubleArray(n) { 0.5 * s[it] * exp(-Synth.t(it) * 3.5) * e[it] }
    }

    private fun ding(): DoubleArray {
        val n = Synth.n(0.9)
        val e = Synth.env(n)
        return DoubleArray(n) {
            val t = Synth.t(it)
            val s = sin(2 * PI * 1320 * t) + 0.4 * sin(2 * PI * 2640 * t) + 0.2 * sin(2 * PI * 3960 * t)
            0.35 * s * exp(-t * 5) * e[it]
        }
    }

    private fun drum(): DoubleArray {
        val out = DoubleArray(Synth.n(1.1))
        for ((start, f0) in listOf(0.0 to 170.0, 0.18 to 120.0)) {
            val n = Synth.n(0.18)
            val hit = Synth.chirp(n) { t -> f0 * exp(-t * 9) + 60 }
            val i0 = (start * RATE).toInt()
            for (k in 0 until n) if (i0 + k < out.size) out[i0 + k] += 0.8 * hit[k] * exp(-Synth.t(k) * 18)
        }
        val n = Synth.n(0.7)
        val cym = Synth.noise(n, 5)
        val sm = Synth.boxSame(cym, 4)
        val i0 = (0.38 * RATE).toInt()
        for (k in 0 until n) if (i0 + k < out.size) out[i0 + k] += 0.5 * (cym[k] - sm[k]) * exp(-Synth.t(k) * 5)
        return out
    }

    private fun tick(vol: Double): DoubleArray {
        val n = Synth.n(0.03)
        return DoubleArray(n) { val t = Synth.t(it); vol * sin(2 * PI * 2200 * t) * exp(-t * 120) }
    }

    private fun coin(): DoubleArray {
        val n = Synth.n(0.45)
        return DoubleArray(n) {
            val t = Synth.t(it)
            0.22 * (sin(2 * PI * 2793 * t) + 0.6 * sin(2 * PI * 4186 * t) + 0.3 * sin(2 * PI * 6020 * t)) * exp(-t * 11)
        }
    }

    private fun cash(): DoubleArray {
        val out = DoubleArray(Synth.n(0.9))
        val r = Random(11)
        val c = coin()
        for (i in 0 until 7) {
            val st = (RATE * (i * 0.07 + r.nextDouble() * 0.03)).toInt()
            val g = 0.5 + r.nextDouble() * 0.5
            for (k in c.indices) if (st + k < out.size) out[st + k] += c[k] * g
        }
        return out
    }

    private fun sparkle(): DoubleArray {
        val n = Synth.n(1.0)
        return DoubleArray(n) {
            val t = Synth.t(it)
            0.16 * (sin(2 * PI * 1568 * t) * exp(-t * 5) + 0.7 * sin(2 * PI * 2093 * t) * exp(-t * 6) +
                0.4 * sin(2 * PI * 3136 * t) * exp(-t * 7))
        }
    }

    private fun thunder(): DoubleArray {
        val n = Synth.n(2.2)
        var x = Synth.noise(n, 3)
        for (k in intArrayOf(60, 120, 240)) x = Synth.boxSame(x, k)
        return DoubleArray(n) { val t = Synth.t(it); 3.5 * x[it] * exp(-t * 1.6) * (1 - exp(-t * 30)) }
    }

    private fun sad(): DoubleArray {
        val n = Synth.n(0.9)
        val last = Synth.t(n - 1)
        val s = Synth.chirp(n) { t -> 392 - 120 * t / last }
        return DoubleArray(n) { 0.18 * s[it] * exp(-Synth.t(it) * 2.2) }
    }

    private fun rise(): DoubleArray {
        val n = Synth.n(1.2)
        val last = Synth.t(n - 1)
        val s = Synth.chirp(n) { t -> 220 + 500 * (t / last).pow(2) }
        return DoubleArray(n) { 0.10 * s[it] * sin(PI * Synth.t(it) / last) }
    }

    private fun buzz(): DoubleArray {
        val n = Synth.n(0.42)
        val e = Synth.env(n, 0.005, 0.08)
        return DoubleArray(n) {
            val t = Synth.t(it)
            0.55 * (sign(sin(2 * PI * 110 * t)) * 0.35 + sign(sin(2 * PI * 116 * t)) * 0.35) * e[it]
        }
    }

    private fun beep(): DoubleArray {
        val n = Synth.n(0.11)
        val e = Synth.env(n, 0.004, 0.03)
        return DoubleArray(n) { 0.3 * sin(2 * PI * 1180 * Synth.t(it)) * e[it] }
    }

    private fun rewind(): DoubleArray {
        val n = Synth.n(0.7)
        val last = Synth.t(n - 1)
        val s = Synth.chirp(n) { t -> 1400 - 1000 * t / last }
        val e = Synth.env(n, 0.01, 0.1)
        return DoubleArray(n) { 0.22 * sign(s[it]) * e[it] }
    }

    /** Rain hiss for the money storm. */
    fun rain(sec: Double): FloatArray {
        val n = Synth.n(sec)
        val x = Synth.noise(n, 21)
        val sm = Synth.boxSame(x, 6)
        return FloatArray(n) { (0.05 * (x[it] - sm[it])).toFloat() }
    }
}

/** The calm / hopeful / tense music bed of the money skill (soft piano arpeggio over a pad). */
object Music {
    private data class Mood(val bpm: Double, val prog: List<Pair<Double, IntArray>>)

    private val MOODS = mapOf(
        "calm" to Mood(72.0, listOf(220.0 to intArrayOf(0, 3, 7, 10), 174.6 to intArrayOf(0, 4, 7, 11), 130.8 to intArrayOf(0, 4, 7, 11), 196.0 to intArrayOf(0, 4, 7, 10))),
        "hopeful" to Mood(80.0, listOf(130.8 to intArrayOf(0, 4, 7, 11), 196.0 to intArrayOf(0, 4, 7, 9), 220.0 to intArrayOf(0, 3, 7, 10), 174.6 to intArrayOf(0, 4, 7, 11))),
        "tense" to Mood(66.0, listOf(146.8 to intArrayOf(0, 3, 7), 138.6 to intArrayOf(0, 3, 7), 130.8 to intArrayOf(0, 3, 6), 146.8 to intArrayOf(0, 3, 7))),
    )

    val moods: List<String> get() = MOODS.keys.toList()

    fun music(sec: Double, mood: String): FloatArray {
        val m = MOODS[mood] ?: MOODS.getValue("calm")
        val out = DoubleArray(Synth.n(sec + 2))
        val beat = 60.0 / m.bpm
        val bar = beat * 4
        val order = intArrayOf(0, 2, 1, 3, 2, 1, 3, 2)
        var i = 0
        var tpos = 0.0
        val noteLen = Synth.n(1.4)
        while (tpos < sec) {
            val (root, shape) = m.prog[i % m.prog.size]
            val notes = shape.map { root * 2.0.pow(it / 12.0) }
            val padN = Synth.n(bar + 0.6)
            val padLast = Synth.t(padN - 1)
            val st = (tpos * RATE).toInt()
            for (k in 0 until padN) {
                if (st + k >= out.size) break
                val t = Synth.t(k)
                var p = 0.0
                for (f in notes.take(3)) p += sin(2 * PI * f / 2 * t)
                p = p / 3 * 0.05 * min(1.0, t / 0.6) * min(1.0, (padLast - t) / 0.6)
                out[st + k] += p
            }
            for ((k, idx) in order.withIndex()) {
                val f = notes[idx % notes.size] * (if (k % 4 == 3) 2 else 1)
                val s0 = ((tpos + k * beat / 2) * RATE).toInt()
                for (q in 0 until noteLen) {
                    if (s0 + q >= out.size) break
                    val t = Synth.t(q)
                    val s = sin(2 * PI * f * t) + 0.35 * sin(2 * PI * 2 * f * t) + 0.12 * sin(2 * PI * 3 * f * t)
                    out[s0 + q] += 0.06 * s * exp(-t * 2.4) * (1 - exp(-t * 400))
                }
            }
            tpos += bar
            i++
        }
        val len = Synth.n(sec)
        val res = FloatArray(len) { out[it].toFloat() }
        val fade = min(len, Synth.n(1.5))
        for (k in 0 until fade) res[len - fade + k] *= (1.0 - k.toDouble() / max(1, fade - 1)).toFloat()
        return res
    }
}

/** A mono float mix buffer with the same "put" semantics as the skills. */
class AudioMix(seconds: Double) {
    val data = FloatArray(max(1, (seconds * RATE).toInt()))

    fun put(sig: FloatArray?, t: Double, vol: Double = 1.0) {
        if (sig == null) return
        val i = (t * RATE).toInt()
        if (i >= data.size || i < 0) return
        val j = min(data.size, i + sig.size)
        val v = vol.toFloat()
        for (k in i until j) data[k] += sig[k - i] * v
    }

    fun scale(from: Int, to: Int, g: Float) {
        for (k in max(0, from) until min(data.size, to)) data[k] *= g
    }

    fun peak(): Float = data.maxOfOrNull { abs(it) } ?: 0f

    /** Normalise like the skills: only scale down when the peak goes over `limit`. */
    fun limit(limit: Float) {
        val p = peak()
        if (p > limit) {
            val g = limit / p
            for (k in data.indices) data[k] *= g
        }
    }

    fun toPcm16(): ShortArray = ShortArray(data.size) { (data[it].coerceIn(-1f, 1f) * 32767).toInt().toShort() }
}
