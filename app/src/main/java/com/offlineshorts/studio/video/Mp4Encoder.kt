package com.offlineshorts.studio.video

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaMuxer
import com.offlineshorts.studio.audio.RATE
import com.offlineshorts.studio.core.STAGE_H
import com.offlineshorts.studio.core.STAGE_W
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.min

/** A finished, ready-to-render video: the engines produce one of these. */
interface VideoEngine {
    /** Total length in seconds. */
    val duration: Double

    /** Draw the frame at time [t] on a canvas whose units are the 1080x1920 stage. */
    fun draw(canvas: Canvas, t: Double)

    /** The full mono soundtrack at 44.1 kHz, values in -1..1. */
    fun audio(): FloatArray
}

enum class Quality(val width: Int, val height: Int, val fps: Int, val bitrate: Int) {
    HIGH(1080, 1920, 30, 10_000_000),
    MEDIUM(720, 1280, 30, 5_000_000),
    DRAFT(540, 960, 15, 2_000_000),
}

/** Renders one frame of an engine into a bitmap of any output size. */
class FrameRenderer(private val engine: VideoEngine, val width: Int, val height: Int) {
    val bitmap: Bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    private val canvas = Canvas(bitmap)
    private val sx = width.toFloat() / STAGE_W
    private val sy = height.toFloat() / STAGE_H

    private val look = (engine as? LookEngine)?.look ?: Look.CLASSIC
    private val painter = if (look == Look.CLASSIC) null else LookPainter(look, width, height).also { it.lastTarget = bitmap }
    private val src: Bitmap? = if (painter != null) Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888) else null
    private val srcCanvas = src?.let { Canvas(it) }

    init {
        // Measure whether the video is mostly dark or light, so styles can adapt (paper vs. board).
        if (painter != null) {
            val probe = Bitmap.createBitmap(54, 96, Bitmap.Config.ARGB_8888)
            val pc = Canvas(probe)
            var sum = 0.0
            val times = listOf(0.15, 0.4, 0.65, 0.9)
            for (f in times) {
                pc.drawColor(Color.BLACK)
                val s = pc.save()
                pc.scale(54f / STAGE_W, 96f / STAGE_H)
                runCatching { engine.draw(pc, engine.duration * f) }
                pc.restoreToCount(s)
                val px = IntArray(54 * 96)
                probe.getPixels(px, 0, 54, 0, 0, 54, 96)
                for (c in px) sum += (0.2126 * ((c shr 16) and 255) + 0.7152 * ((c shr 8) and 255) + 0.0722 * (c and 255)) / 255.0
            }
            painter.darkScene = sum / (times.size * 54 * 96) < 0.42
        }
    }

    fun render(t: Double): Bitmap {
        val c = srcCanvas ?: canvas
        c.drawColor(Color.BLACK)
        val save = c.save()
        c.scale(sx, sy)
        engine.draw(c, t)
        c.restoreToCount(save)
        if (painter != null && src != null) {
            canvas.drawColor(Color.WHITE)
            painter.apply(src, canvas, t)
        }
        return bitmap
    }
}

/**
 * Hardware H.264 + AAC encoder writing an MP4 with MediaMuxer. Frames are converted from ARGB
 * to the encoder's YUV 4:2:0 layout through [android.media.Image] planes, which works for both
 * planar (I420) and semi-planar (NV12/NV21) encoders and gives exact frame timestamps.
 */
object Mp4Encoder {
    private const val TIMEOUT_US = 10_000L

    /** Picks a size the device's AVC encoder supports, starting from the wanted quality. */
    fun supportedQuality(wanted: Quality): Quality {
        val caps = runCatching {
            MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filter { it.isEncoder && it.supportedTypes.any { t -> t.equals(MediaFormat.MIMETYPE_VIDEO_AVC, true) } }
                .map { it.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC).videoCapabilities }
        }.getOrDefault(emptyList())
        if (caps.isEmpty()) return wanted
        for (q in Quality.entries.dropWhile { it != wanted }) {
            if (caps.any { it.isSizeSupported(q.width, q.height) }) return q
        }
        return Quality.DRAFT
    }

    suspend fun encode(engine: VideoEngine, out: File, wanted: Quality, onProgress: (Float) -> Unit) {
        val q = supportedQuality(wanted)
        out.parentFile?.mkdirs()
        val tmp = File(out.parentFile, out.name + ".part")
        tmp.delete()
        val muxer = MediaMuxer(tmp.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var ok = false
        try {
            onProgress(0f)
            val audio = encodeAudio(engine.audio())
            encodeVideo(engine, q, muxer, audio, onProgress)
            ok = true
        } finally {
            runCatching { muxer.stop() }
            runCatching { muxer.release() }
            if (ok) {
                out.delete()
                tmp.renameTo(out)
            } else tmp.delete()
        }
        onProgress(1f)
    }

    private class Sample(val data: ByteArray, val ptsUs: Long, val flags: Int)
    private class EncodedAudio(val format: MediaFormat, val samples: List<Sample>)

    private fun encodeAudio(pcmF: FloatArray): EncodedAudio {
        val fmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, RATE, 1).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 160_000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        codec.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()
        val pcm = ByteBuffer.allocate(pcmF.size * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        for (v in pcmF) pcm.putShort((v.coerceIn(-1f, 1f) * 32767).toInt().toShort())
        val bytes = pcm.array()
        val samples = ArrayList<Sample>()
        var outFormat: MediaFormat? = null
        var pos = 0
        var inputDone = false
        val info = MediaCodec.BufferInfo()
        while (true) {
            if (!inputDone) {
                val ii = codec.dequeueInputBuffer(TIMEOUT_US)
                if (ii >= 0) {
                    val buf = codec.getInputBuffer(ii)!!
                    buf.clear()
                    val n = min(buf.capacity() / 2 * 2, bytes.size - pos)
                    val pts = pos / 2L * 1_000_000L / RATE
                    if (n <= 0) {
                        codec.queueInputBuffer(ii, 0, 0, pts, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        buf.put(bytes, pos, n)
                        codec.queueInputBuffer(ii, 0, n, pts, 0)
                        pos += n
                    }
                }
            }
            val oi = codec.dequeueOutputBuffer(info, TIMEOUT_US)
            when {
                oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> outFormat = codec.outputFormat
                oi >= 0 -> {
                    val ob = codec.getOutputBuffer(oi)!!
                    if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0 && info.size > 0) {
                        val arr = ByteArray(info.size)
                        ob.position(info.offset)
                        ob.get(arr)
                        samples += Sample(arr, info.presentationTimeUs, info.flags)
                    }
                    codec.releaseOutputBuffer(oi, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
            }
        }
        codec.stop()
        codec.release()
        return EncodedAudio(outFormat ?: codec.outputFormat, samples)
    }

    private suspend fun encodeVideo(engine: VideoEngine, q: Quality, muxer: MediaMuxer, audio: EncodedAudio, onProgress: (Float) -> Unit) {
        val fmt = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, q.width, q.height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            setInteger(MediaFormat.KEY_BIT_RATE, q.bitrate)
            setInteger(MediaFormat.KEY_FRAME_RATE, q.fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        codec.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()
        val frames = (engine.duration * q.fps).toInt().coerceAtLeast(1)
        val fr = FrameRenderer(engine, q.width, q.height)
        val argb = IntArray(q.width * q.height)
        val info = MediaCodec.BufferInfo()
        var vTrack = -1
        var aTrack = -1
        var started = false
        var aIdx = 0
        var frame = 0
        var inputDone = false
        val pendingVideo = ArrayList<Sample>()

        fun writeAudioUpTo(ptsUs: Long) {
            while (aIdx < audio.samples.size && audio.samples[aIdx].ptsUs <= ptsUs) {
                val s = audio.samples[aIdx++]
                val bi = MediaCodec.BufferInfo().apply { set(0, s.data.size, s.ptsUs, s.flags) }
                muxer.writeSampleData(aTrack, ByteBuffer.wrap(s.data), bi)
            }
        }

        try {
            while (true) {
                currentCoroutineContext().ensureActive()
                if (!inputDone) {
                    val ii = codec.dequeueInputBuffer(TIMEOUT_US)
                    if (ii >= 0) {
                        val pts = frame * 1_000_000L / q.fps
                        if (frame >= frames) {
                            codec.queueInputBuffer(ii, 0, 0, pts, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            val bmp = fr.render(frame.toDouble() / q.fps)
                            bmp.getPixels(argb, 0, q.width, 0, 0, q.width, q.height)
                            // Read the buffer's real size first (strides/padding), then fill through the Image view.
                            val cap = codec.getInputBuffer(ii)?.capacity() ?: 0
                            val image = codec.getInputImage(ii)!!
                            Yuv.fill(image, argb, q.width, q.height)
                            codec.queueInputBuffer(ii, 0, if (cap > 0) cap else Yuv.size(q.width, q.height), pts, 0)
                            frame++
                            onProgress(0.02f + 0.97f * frame / frames)
                        }
                    }
                }
                val oi = codec.dequeueOutputBuffer(info, TIMEOUT_US)
                if (oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    vTrack = muxer.addTrack(codec.outputFormat)
                    aTrack = muxer.addTrack(audio.format)
                    muxer.start()
                    started = true
                    for (s in pendingVideo) {
                        writeAudioUpTo(s.ptsUs)
                        muxer.writeSampleData(vTrack, ByteBuffer.wrap(s.data), MediaCodec.BufferInfo().apply { set(0, s.data.size, s.ptsUs, s.flags) })
                    }
                    pendingVideo.clear()
                } else if (oi >= 0) {
                    val ob = codec.getOutputBuffer(oi)!!
                    if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0 && info.size > 0) {
                        if (started) {
                            writeAudioUpTo(info.presentationTimeUs)
                            ob.position(info.offset)
                            ob.limit(info.offset + info.size)
                            muxer.writeSampleData(vTrack, ob, info)
                        } else {
                            val arr = ByteArray(info.size)
                            ob.position(info.offset)
                            ob.get(arr)
                            pendingVideo += Sample(arr, info.presentationTimeUs, info.flags)
                        }
                    }
                    codec.releaseOutputBuffer(oi, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
            }
            if (started) writeAudioUpTo(Long.MAX_VALUE)
        } finally {
            runCatching { codec.stop() }
            codec.release()
            fr.bitmap.recycle()
        }
    }
}

/** ARGB_8888 -> YUV 4:2:0 (BT.601 limited range) into an encoder input [android.media.Image]. */
object Yuv {
    fun size(w: Int, h: Int) = w * h * 3 / 2

    fun fill(image: android.media.Image, argb: IntArray, w: Int, h: Int) {
        val planes = image.planes
        val yP = planes[0]
        val uP = planes[1]
        val vP = planes[2]
        val yBuf = yP.buffer
        val yRow = yP.rowStride
        val yPix = yP.pixelStride
        val yLine = ByteArray(if (yPix == 1) w else 0)
        for (j in 0 until h) {
            val off = j * w
            if (yPix == 1) {
                for (i in 0 until w) {
                    val c = argb[off + i]
                    val r = (c shr 16) and 0xff
                    val g = (c shr 8) and 0xff
                    val b = c and 0xff
                    yLine[i] = (((66 * r + 129 * g + 25 * b + 128) shr 8) + 16).toByte()
                }
                yBuf.position(j * yRow)
                yBuf.put(yLine, 0, w)
            } else {
                for (i in 0 until w) {
                    val c = argb[off + i]
                    val r = (c shr 16) and 0xff
                    val g = (c shr 8) and 0xff
                    val b = c and 0xff
                    yBuf.put(j * yRow + i * yPix, (((66 * r + 129 * g + 25 * b + 128) shr 8) + 16).toByte())
                }
            }
        }
        val uBuf = uP.buffer
        val vBuf = vP.buffer
        val uRow = uP.rowStride
        val vRow = vP.rowStride
        val uPix = uP.pixelStride
        val vPix = vP.pixelStride
        val cw = w / 2
        val ch = h / 2
        for (j in 0 until ch) {
            for (i in 0 until cw) {
                // average the 2x2 block
                var r = 0
                var g = 0
                var b = 0
                for (dy in 0..1) for (dx in 0..1) {
                    val c = argb[(j * 2 + dy) * w + i * 2 + dx]
                    r += (c shr 16) and 0xff
                    g += (c shr 8) and 0xff
                    b += c and 0xff
                }
                r = r shr 2
                g = g shr 2
                b = b shr 2
                val u = (((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128).coerceIn(0, 255)
                val v = (((112 * r - 94 * g - 18 * b + 128) shr 8) + 128).coerceIn(0, 255)
                val ui = j * uRow + i * uPix
                val vi = j * vRow + i * vPix
                if (ui < uBuf.limit()) uBuf.put(ui, u.toByte())
                if (vi < vBuf.limit()) vBuf.put(vi, v.toByte())
            }
        }
    }
}
