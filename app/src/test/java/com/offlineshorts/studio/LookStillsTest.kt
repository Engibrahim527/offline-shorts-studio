package com.offlineshorts.studio

import android.graphics.Bitmap
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.offlineshorts.studio.core.Fonts
import com.offlineshorts.studio.engine.EngineOptions
import com.offlineshorts.studio.engine.Engines
import com.offlineshorts.studio.engine.VideoKind
import com.offlineshorts.studio.gen.Catalog
import com.offlineshorts.studio.video.FrameRenderer
import com.offlineshorts.studio.video.Look
import com.offlineshorts.studio.video.LookEngine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

/** Every visual style renders every video type, and actually changes the picture. */
class LookStillsTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5)

    private val out = File(System.getProperty("stillsDir") ?: "build/stills").apply { mkdirs() }

    @Test fun allLooks() = runBlocking {
        Fonts.initFromDir(File(System.getProperty("fontsDir")!!))
        val cases = listOf(
            Triple(VideoKind.COMEDY, "حفر نفقًا من أجل الواي فاي", 4.0),
            Triple(VideoKind.MONEY, "هاتف جديد كل سنة", 8.0),
            Triple(VideoKind.PARKING, "ركن موازي في شارع مزدحم", 6.0),
        )
        for ((kind, topic, t) in cases) {
            val eng = Engines.prepare(kind, Catalog.generate(kind, topic, "ar", "auto", 0, "@test"), EngineOptions("ar", voice = false), null)
            val base = FrameRenderer(eng, 270, 480).render(t).copy(Bitmap.Config.ARGB_8888, false)
            for (look in Look.entries) {
                val bmp = FrameRenderer(LookEngine.wrap(eng, look), 270, 480).render(t)
                File(out, "look-${kind.id}-${look.id}.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                if (look != Look.CLASSIC) assertTrue("${look.id} should change the frame", !bmp.sameAs(base))
            }
        }
    }
}
