package com.offlineshorts.studio.audio

import android.graphics.Canvas
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import com.offlineshorts.studio.video.VideoEngine
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Decodes any audio file Android can read (MP3, M4A/AAC, WAV, OGG, OPUS, FLAC) to mono 44.1 kHz floats. */
object AudioDecoder {
    fun decode(file: File, maxSeconds: Int = 600): FloatArray {
        val ex = MediaExtractor()
        try {
            ex.setDataSource(file.absolutePath)
            val track = (0 until ex.trackCount).firstOrNull { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true }
                ?: throw IllegalArgumentException("no audio track")
            ex.selectTrack(track)
            val fmt = ex.getTrackFormat(track)
            val codec = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME)!!)
            codec.configure(fmt, null, null, 0)
            codec.start()
            var rate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var floatPcm = false
            val out = ByteArrayOutputStream()
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            val limit = maxSeconds.toLong() * 48000 * 2 * 2
            try {
                while (true) {
                    if (!inputDone) {
                        val i = codec.dequeueInputBuffer(10_000)
                        if (i >= 0) {
                            val buf = codec.getInputBuffer(i)!!
                            val n = ex.readSampleData(buf, 0)
                            if (n < 0) {
                                codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(i, 0, n, ex.sampleTime, 0)
                                ex.advance()
                            }
                        }
                    }
                    val o = codec.dequeueOutputBuffer(info, 10_000)
                    if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        codec.outputFormat.let { f ->
                            rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                            floatPcm = f.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                                f.getInteger(MediaFormat.KEY_PCM_ENCODING) == android.media.AudioFormat.ENCODING_PCM_FLOAT
                        }
                    } else if (o >= 0) {
                        if (info.size > 0) {
                            val b = codec.getOutputBuffer(o)!!
                            val bytes = ByteArray(info.size)
                            b.position(info.offset)
                            b.get(bytes)
                            out.write(bytes)
                        }
                        codec.releaseOutputBuffer(o, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0 || out.size() > limit) break
                    }
                }
            } finally {
                codec.stop()
                codec.release()
            }
            val bb = java.nio.ByteBuffer.wrap(out.toByteArray()).order(ByteOrder.LITTLE_ENDIAN)
            val ch = max(1, channels)
            val mono = if (floatPcm) {
                val fb = bb.asFloatBuffer()
                FloatArray(fb.remaining() / ch) { f -> var acc = 0f; for (c in 0 until ch) acc += fb.get(f * ch + c); acc / ch }
            } else {
                val sb = bb.asShortBuffer()
                FloatArray(sb.remaining() / ch) { f -> var acc = 0f; for (c in 0 until ch) acc += sb.get(f * ch + c) / 32768f; acc / ch }
            }
            return Wav.resample(mono, rate)
        } finally {
            ex.release()
        }
    }
}

/**
 * Puts an imported voice-over (e.g. made on a TTS website) on top of a rendered video.
 * The video's own music and effects stay underneath, ducked while the voice speaks.
 * If the voice is longer than the animation, the animation is slowed to fit it and the music loops.
 */
class VoiceoverEngine(private val inner: VideoEngine, voice: FloatArray) : VideoEngine {
    private val voice = normalize(Wav.trim(voice))
    private val voiceSec = this.voice.size.toDouble() / RATE
    override val duration: Double = max(inner.duration, voiceSec + 0.8)
    /** < 1 when the animation is slowed down to match a longer voice. */
    private val speed = inner.duration / duration

    override fun draw(canvas: Canvas, t: Double) = inner.draw(canvas, min(t * speed, inner.duration - 1e-3))

    override fun audio(): FloatArray {
        val bed = inner.audio()
        val n = (duration * RATE).toInt()
        val out = FloatArray(n)
        val lead = (0.25 * RATE).toInt()
        // Background: the video's own soundtrack, looped with a short crossfade if the video got longer.
        if (bed.isNotEmpty()) {
            val xf = min(bed.size / 4, RATE / 2)
            val period = max(1, bed.size - xf)
            for (i in 0 until n) {
                val k = i / period
                val p = i - k * period
                var v = bed[p]
                if (k > 0 && p < xf) v = v * (p.toFloat() / xf) + bed[min(bed.size - 1, period + p)] * (1 - p.toFloat() / xf)
                out[i] = v
            }
        }
        // Duck the background under the voice (smooth envelope, 150 ms attack / 400 ms release).
        val env = FloatArray(n)
        val win = RATE / 50
        for (i in voice.indices step win) {
            var e = 0f
            for (j in i until min(voice.size, i + win)) e = max(e, abs(voice[j]))
            val on = if (e > 0.02f) 1f else 0f
            for (j in i until min(voice.size, i + win)) if (j + lead < n) env[j + lead] = on
        }
        var g = 0f
        val att = 1f / (0.15f * RATE)
        val rel = 1f / (0.4f * RATE)
        for (i in 0 until n) {
            g = if (env[i] > g) min(env[i], g + att) else max(env[i], g - rel)
            out[i] *= 1f - 0.7f * g
        }
        for (i in voice.indices) if (i + lead < n) out[i + lead] += voice[i]
        // Soft limiter.
        for (i in 0 until n) out[i] = (out[i] / (1f + abs(out[i]) * 0.15f)).coerceIn(-1f, 1f)
        return out
    }

    private fun normalize(x: FloatArray): FloatArray {
        if (x.isEmpty()) return x
        var sum = 0.0
        for (v in x) sum += v * v
        val rms = sqrt(sum / x.size).toFloat()
        var peak = 0f
        for (v in x) peak = max(peak, abs(v))
        if (peak < 1e-4f) return x
        val gain = min(0.2f / max(rms, 1e-4f), 0.92f / peak)
        return FloatArray(x.size) { x[it] * gain }
    }
}
