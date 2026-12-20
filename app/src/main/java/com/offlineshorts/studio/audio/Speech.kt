package com.offlineshorts.studio.audio

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import java.io.DataInputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * How one line should sound. `slot` picks a different installed voice per character,
 * `pitch` > 1 is the skills' "cartoon" setting, `rate` > 1 is faster speech.
 */
data class VoiceSpec(val lang: String, val slot: Int = 0, val pitch: Float = 1f, val rate: Float = 1f, val voiceName: String? = null)

/** Something that turns text into mono 44.1 kHz float PCM (silence already trimmed). */
interface VoiceProvider {
    suspend fun speak(text: String, spec: VoiceSpec): FloatArray?
}

/** WAV helpers: read 16-bit PCM WAV, resample, trim silence (same -45 dB rule as the skills' ffmpeg filter). */
object Wav {
    fun read(file: File): Pair<FloatArray, Int> {
        val bytes = file.readBytes()
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        require(bytes.size > 12 && String(bytes, 0, 4) == "RIFF") { "not a WAV file" }
        var pos = 12
        var channels = 1
        var rate = 22050
        var bits = 16
        var data: FloatArray? = null
        while (pos + 8 <= bytes.size) {
            val id = String(bytes, pos, 4)
            var size = bb.getInt(pos + 4)
            val body = pos + 8
            if (size < 0 || body + size > bytes.size) size = bytes.size - body
            when (id) {
                "fmt " -> {
                    channels = bb.getShort(body + 2).toInt()
                    rate = bb.getInt(body + 4)
                    bits = bb.getShort(body + 14).toInt()
                }
                "data" -> {
                    val frameBytes = channels * (bits / 8)
                    val frames = size / frameBytes
                    data = FloatArray(frames) { f ->
                        var acc = 0f
                        for (c in 0 until channels) {
                            val o = body + f * frameBytes + c * (bits / 8)
                            acc += when (bits) {
                                8 -> ((bytes[o].toInt() and 0xff) - 128) / 128f
                                16 -> bb.getShort(o) / 32768f
                                32 -> bb.getInt(o) / 2147483648f
                                else -> 0f
                            }
                        }
                        acc / channels
                    }
                }
            }
            pos = body + size + (size and 1)
        }
        return (data ?: FloatArray(0)) to rate
    }

    fun write(file: File, pcm: ShortArray, rate: Int = RATE) {
        RandomAccessFile(file, "rw").use { f ->
            f.setLength(0)
            val bb = ByteBuffer.allocate(44 + pcm.size * 2).order(ByteOrder.LITTLE_ENDIAN)
            bb.put("RIFF".toByteArray()).putInt(36 + pcm.size * 2).put("WAVE".toByteArray())
            bb.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(rate).putInt(rate * 2).putShort(2).putShort(16)
            bb.put("data".toByteArray()).putInt(pcm.size * 2)
            for (s in pcm) bb.putShort(s)
            f.write(bb.array())
        }
    }

    /**
     * Band-limited resampling (Kaiser-windowed sinc, 16 zero crossings each side). The plain linear
     * interpolation used before added audible roughness when stretching 22/24 kHz TTS to 44.1 kHz.
     */
    fun resample(x: FloatArray, from: Int, to: Int = RATE): FloatArray {
        if (from == to || x.isEmpty()) return x
        val n = (x.size.toLong() * to / from).toInt()
        val step = from.toDouble() / to
        val cutoff = min(1.0, to.toDouble() / from) * 0.97
        val zc = 16
        val half = (zc / cutoff).toInt() + 1
        return FloatArray(n) { k ->
            val p = k * step
            val c = p.toInt()
            var acc = 0.0
            var wsum = 0.0
            for (j in c - half + 1..c + half) {
                if (j < 0 || j >= x.size) continue
                val d = (p - j) * cutoff
                val u = (p - j) / half
                if (u <= -1.0 || u >= 1.0) continue
                val sinc = if (abs(d) < 1e-9) 1.0 else Math.sin(Math.PI * d) / (Math.PI * d)
                val w = KAISER[(abs(u) * (KAISER.size - 1)).toInt()]
                val h = sinc * w
                acc += x[j] * h
                wsum += h
            }
            (if (wsum > 1e-9) acc / wsum else 0.0).toFloat()
        }
    }

    /** Kaiser window (beta 8.6) sampled on |u| in 0..1. */
    private val KAISER: DoubleArray by lazy {
        val beta = 8.6
        val i0b = besselI0(beta)
        DoubleArray(2048) { i -> val u = i / 2047.0; besselI0(beta * Math.sqrt(1 - u * u)) / i0b }
    }

    private fun besselI0(x: Double): Double {
        var sum = 1.0
        var term = 1.0
        val q = x * x / 4
        for (k in 1..30) {
            term *= q / (k * k)
            sum += term
            if (term < 1e-12 * sum) break
        }
        return sum
    }

    /** Short fades so a trimmed clip never starts or ends with a click. */
    fun fade(x: FloatArray, ms: Int = 12): FloatArray {
        val n = min(x.size / 2, RATE * ms / 1000)
        for (i in 0 until n) {
            val g = i.toFloat() / n
            x[i] *= g
            x[x.size - 1 - i] *= g
        }
        return x
    }

    /** Remove leading and trailing silence below -45 dB. */
    fun trim(x: FloatArray, thresholdDb: Double = -45.0): FloatArray {
        val th = Math.pow(10.0, thresholdDb / 20).toFloat()
        var a = 0
        while (a < x.size && abs(x[a]) < th) a++
        var b = x.size - 1
        while (b > a && abs(x[b]) < th) b--
        return if (a >= b) FloatArray(0) else x.copyOfRange(max(0, a - 64), min(x.size, b + 64))
    }
}

/**
 * Offline text-to-speech through Android's own engine (Google TTS, Samsung TTS ...).
 * Voices that need a network connection are never used, so the app stays 100% offline.
 */
class AndroidSpeech(
    private val context: Context,
    /** Voice chosen in Settings for each language ("ar" -> voice name); used for the narrator / first character. */
    private val preferred: Map<String, String> = emptyMap(),
    /** false = natural voices: the skills' cartoon pitch is softened so speech stays clear. */
    private val cartoon: Boolean = false,
) : VoiceProvider {
    private var tts: TextToSpeech? = null
    private val cacheDir = File(context.cacheDir, CACHE).apply { mkdirs() }

    companion object {
        const val CACHE = "voice-cache-v2"

        /** Pitch actually used: in natural mode only a light touch of the cartoon pitch is kept. */
        fun effectivePitch(p: Float, cartoon: Boolean): Float =
            if (cartoon) p.coerceIn(0.5f, 2f) else (1f + (p - 1f) * 0.3f).coerceIn(0.9f, 1.1f)
    }
    private var pending: CancellableContinuation<Boolean>? = null

    private suspend fun engine(): TextToSpeech? {
        tts?.let { return it }
        var created: TextToSpeech? = null
        val ok = withTimeout(15_000) {
            suspendCancellableCoroutine { cont ->
                created = TextToSpeech(context.applicationContext) { status -> if (cont.isActive) cont.resume(status == TextToSpeech.SUCCESS) }
            }
        }
        if (!ok) {
            created?.shutdown()
            return null
        }
        tts = created
        created!!.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) { pending?.takeIf { it.isActive }?.resume(true) }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) { pending?.takeIf { it.isActive }?.resume(false) }
            override fun onError(utteranceId: String?, errorCode: Int) { pending?.takeIf { it.isActive }?.resume(false) }
        })
        return created
    }

    /** Offline voices installed for a language (e.g. "ar", "en"). */
    suspend fun offlineVoices(lang: String): List<Voice> {
        val e = engine() ?: return emptyList()
        return runCatching {
            e.voices.orEmpty().filter { v ->
                v.locale.language == Locale(lang).language && !v.isNetworkConnectionRequired &&
                    !v.features.orEmpty().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
            }.sortedWith(compareByDescending<Voice> { it.quality }.thenBy { it.latency }.thenBy { it.name })
        }.getOrDefault(emptyList())
    }

    /** Is any offline voice ready for this language? */
    suspend fun isLanguageReady(lang: String): Boolean {
        val e = engine() ?: return false
        if (offlineVoices(lang).isNotEmpty()) return true
        val r = e.isLanguageAvailable(Locale(lang))
        return r >= TextToSpeech.LANG_AVAILABLE
    }

    /** Best voices first; the chosen Settings voice is moved to the front. */
    private suspend fun ranked(lang: String): List<Voice> {
        val all = offlineVoices(lang)
        if (all.isEmpty()) return all
        // Keep only the best quality tier when there are enough voices in it (legacy voices sound robotic).
        val top = all.first().quality
        val good = all.filter { it.quality >= top - 100 }.let { if (it.size >= 2) it else all }
        val pref = preferred[lang]?.let { n -> all.firstOrNull { it.name == n } }
        return if (pref != null) listOf(pref) + good.filter { it.name != pref.name } else good
    }

    override suspend fun speak(text: String, spec: VoiceSpec): FloatArray? {
        if (text.isBlank()) return null
        val e = engine() ?: return null
        val voices = ranked(spec.lang)
        val voice = voices.firstOrNull { it.name == spec.voiceName } ?: voices.getOrNull(spec.slot % max(1, voices.size))
        val pitch = effectivePitch(spec.pitch, cartoon)
        val rate = spec.rate.coerceIn(0.7f, 1.4f)
        val key = MessageDigest.getInstance("SHA-1").digest("$text|${spec.lang}|${voice?.name}|$pitch|$rate".toByteArray())
            .joinToString("") { "%02x".format(it) }.take(24)
        val cached = File(cacheDir, "$key.pcm")
        if (cached.exists() && cached.length() > 0) return readFloats(cached)
        if (voice != null) e.voice = voice else e.language = Locale(spec.lang)
        e.setPitch(pitch)
        e.setSpeechRate(rate)
        val out = File(cacheDir, "$key.wav")
        val ok = withTimeout(60_000) {
            suspendCancellableCoroutine { cont ->
                pending = cont
                val r = e.synthesizeToFile(text, Bundle(), out, key)
                if (r != TextToSpeech.SUCCESS && cont.isActive) cont.resume(false)
            }
        }
        pending = null
        if (!ok || !out.exists() || out.length() < 100) return null
        val (raw, srcRate) = runCatching { Wav.read(out) }.getOrElse { return null }
        out.delete()
        val pcm = Wav.trim(Wav.resample(raw, srcRate))
        if (pcm.isEmpty()) return null
        Wav.fade(pcm)
        writeFloats(cached, pcm)
        return pcm
    }

    /** Speaks a sample sentence through the phone speaker (Settings "test" button). */
    suspend fun preview(lang: String, voiceName: String?, text: String) {
        val e = engine() ?: return
        val v = offlineVoices(lang).firstOrNull { it.name == voiceName } ?: ranked(lang).firstOrNull()
        if (v != null) e.voice = v else e.language = Locale(lang)
        e.setPitch(1f)
        e.setSpeechRate(1f)
        e.speak(text, TextToSpeech.QUEUE_FLUSH, null, "preview")
    }

    fun shutdown() {
        tts?.shutdown()
        tts = null
    }

    private fun writeFloats(f: File, x: FloatArray) {
        val bb = ByteBuffer.allocate(x.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        bb.asFloatBuffer().put(x)
        f.writeBytes(bb.array())
    }

    private fun readFloats(f: File): FloatArray {
        val bytes = DataInputStream(f.inputStream()).use { it.readBytes() }
        val fb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
        return FloatArray(fb.remaining()).also { fb.get(it) }
    }
}
