package com.offlineshorts.studio

import com.offlineshorts.studio.audio.AndroidSpeech
import com.offlineshorts.studio.audio.Wav
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class AudioTest {
    @Test fun resampleIsClean() {
        for (from in listOf(16000, 22050, 24000)) {
            val f = 3000.0
            val x = FloatArray(from) { (0.8 * sin(2 * PI * f * it / from)).toFloat() }
            val t0 = System.nanoTime()
            val y = Wav.resample(x, from, 44100)
            val ms = (System.nanoTime() - t0) / 1e6
            assertEquals(44100, y.size)
            var err = 0.0
            for (k in 2000 until 42000) err = maxOf(err, abs(y[k] - 0.8 * sin(2 * PI * f * k / 44100)))
            println("from=$from maxErr=$err time=${ms}ms")
            assertTrue("error $err", err < 0.01)
        }
    }

    @Test fun naturalPitch() {
        assertEquals(1f, AndroidSpeech.effectivePitch(1f, false), 1e-6f)
        assertTrue(AndroidSpeech.effectivePitch(1.4f, false) <= 1.1f)
        assertEquals(1.4f, AndroidSpeech.effectivePitch(1.4f, true), 1e-6f)
    }
}
