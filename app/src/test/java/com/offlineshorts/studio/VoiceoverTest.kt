package com.offlineshorts.studio

import android.graphics.Canvas
import com.offlineshorts.studio.audio.RATE
import com.offlineshorts.studio.audio.VoiceoverEngine
import com.offlineshorts.studio.video.VideoEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sin

class VoiceoverTest {
    private class Fake(override val duration: Double) : VideoEngine {
        override fun draw(canvas: Canvas, t: Double) {}
        override fun audio() = FloatArray((duration * RATE).toInt()) { 0.3f * sin(it * 0.01).toFloat() }
    }

    private fun tone(sec: Double) = FloatArray((sec * RATE).toInt()) { 0.5f * sin(it * 0.05).toFloat() }

    @Test
    fun longerVoiceExtendsVideoAndDucksMusic() {
        val e = VoiceoverEngine(Fake(2.0), tone(3.0))
        assertEquals(3.8, e.duration, 0.05)
        val a = e.audio()
        assertEquals((e.duration * RATE).toInt(), a.size)
        assertTrue(a.all { abs(it) <= 1f })
        // After the voice ends the looped music is back at (almost) full level.
        val tail = a.copyOfRange((3.6 * RATE).toInt(), a.size).maxOf { abs(it) }
        assertTrue("music should loop under a longer voice", tail > 0.2f)
    }

    @Test
    fun shorterVoiceKeepsVideoLength() {
        val e = VoiceoverEngine(Fake(10.0), tone(4.0))
        assertEquals(10.0, e.duration, 1e-9)
    }
}
