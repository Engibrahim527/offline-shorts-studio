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

    fun resample(x: FloatArray, from: Int, to: Int = RATE): FloatArray {
        if (from == to || x.isEmpty()) return x
        val n = (x.size.toLong() * to / from).toInt()
        val step = from.toDouble() / to
        return FloatArray(n) {
            val p = it * step
            val i = p.toInt()
            val f = (p - i).toFloat()
            val a = x[min(i, x.size - 1)]
            val b = x[min(i + 1, x.size - 1)]
            a + (b - a) * f
        }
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
class AndroidSpeech(private val context: Context) : VoiceProvider {
    private var tts: TextToSpeech? = null
    private val cacheDir = File(context.cacheDir, "voice-cache").apply { mkdirs() }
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
            }.sortedBy { it.name }
        }.getOrDefault(emptyList())
    }

    /** Is any offline voice ready for this language? */
    suspend fun isLanguageReady(lang: String): Boolean {
        val e = engine() ?: return false
        if (offlineVoices(lang).isNotEmpty()) return true
        val r = e.isLanguageAvailable(Locale(lang))
        return r >= TextToSpeech.LANG_AVAILABLE
    }

    override suspend fun speak(text: String, spec: VoiceSpec): FloatArray? {
        if (text.isBlank()) return null
        val key = MessageDigest.getInstance("SHA-1").digest("$text|$spec".toByteArray()).joinToString("") { "%02x".format(it) }.take(20)
        val cached = File(cacheDir, "$key.pcm")
        if (cached.exists() && cached.length() > 0) return readFloats(cached)
        val e = engine() ?: return null
        val voices = offlineVoices(spec.lang)
        val voice = voices.firstOrNull { it.name == spec.voiceName } ?: voices.getOrNull(spec.slot % max(1, voices.size))
        if (voice != null) e.voice = voice else e.language = Locale(spec.lang)
        e.setPitch(spec.pitch)
        e.setSpeechRate(spec.rate)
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
        val (raw, rate) = runCatching { Wav.read(out) }.getOrElse { return null }
        out.delete()
        val pcm = Wav.trim(Wav.resample(raw, rate))
        if (pcm.isEmpty()) return null
        writeFloats(cached, pcm)
        return pcm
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
