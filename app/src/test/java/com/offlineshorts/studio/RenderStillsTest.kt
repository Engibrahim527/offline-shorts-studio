package com.offlineshorts.studio

import android.graphics.Bitmap
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.offlineshorts.studio.core.Fonts
import com.offlineshorts.studio.engine.EngineOptions
import com.offlineshorts.studio.engine.Engines
import com.offlineshorts.studio.engine.VideoKind
import com.offlineshorts.studio.video.FrameRenderer
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

/**
 * Renders stills of the bundled skill examples on the JVM with the real Android graphics stack
 * (layoutlib through Paparazzi). Writes PNGs to -DstillsDir so they can be checked by eye.
 */
class RenderStillsTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5)

    private val assets = File(System.getProperty("assetsDir")!!)
    private val out = File(System.getProperty("stillsDir") ?: "build/stills").apply { mkdirs() }

    private fun still(kind: VideoKind, json: JSONObject, name: String, times: List<Double>, lang: String = "en") = runBlocking {
        Fonts.initFromDir(File(System.getProperty("fontsDir")!!))
        val eng = Engines.prepare(kind, json, EngineOptions(lang, voice = false), null)
        assertTrue(eng.duration > 5)
        val fr = FrameRenderer(eng, 540, 960)
        for (t in times) {
            val bmp = fr.render(t)
            File(out, "$name-$t.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        val a = eng.audio()
        assertTrue(a.isNotEmpty() && a.maxOf { kotlin.math.abs(it) } > 0.05f)
        println("$name duration=${eng.duration}")
    }

    private fun asset(path: String) = JSONObject(File(assets, path).readText())

    @Test fun comedy() = still(VideoKind.COMEDY, asset("examples/comedy/tunnel-wifi.json"), "skit", listOf(1.0, 5.0, 9.0, 12.5))
    @Test fun money() = still(VideoKind.MONEY, asset("examples/money/plant-vs-spend.json"), "money", listOf(2.0, 9.0, 20.0))
    @Test fun houses() = still(VideoKind.MONEY, asset("examples/money/upgrades-vs-savings.json"), "houses", listOf(12.0))
    @Test fun parking() = still(VideoKind.PARKING, asset("examples/parking/reverse-bay.json"), "park", listOf(2.5, 5.0, 9.0, 16.0))
    @Test fun parallel() = still(VideoKind.PARKING, asset("examples/parking/parallel-park.json"), "parallel", listOf(10.0))
}
