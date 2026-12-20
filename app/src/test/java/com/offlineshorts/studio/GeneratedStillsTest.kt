package com.offlineshorts.studio

import android.graphics.Bitmap
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.offlineshorts.studio.core.Fonts
import com.offlineshorts.studio.engine.EngineOptions
import com.offlineshorts.studio.engine.Engines
import com.offlineshorts.studio.engine.VideoKind
import com.offlineshorts.studio.gen.Catalog
import com.offlineshorts.studio.gen.ComedyGenerator
import com.offlineshorts.studio.video.FrameRenderer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

/** Every generator output (all built-in ideas, both languages, all premises) must prepare and render. */
class GeneratedStillsTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5)

    private val out = File(System.getProperty("stillsDir") ?: "build/stills").apply { mkdirs() }

    private fun check(kind: VideoKind, topic: String, lang: String, option: String, variant: Int, name: String?, at: List<Double> = emptyList()) = runBlocking {
        val json = Catalog.generate(kind, topic, lang, option, variant, "@test")
        val eng = Engines.prepare(kind, json, EngineOptions(lang, voice = false), null)
        assertTrue("$name ${eng.duration}", eng.duration in 8.0..40.0)
        val fr = FrameRenderer(eng, 270, 480)
        val times = at.ifEmpty { listOf(eng.duration * 0.5) }
        for (t in times) {
            val bmp = fr.render(t)
            if (name != null) File(out, "gen-$name-$t.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test fun allIdeas() {
        Fonts.initFromDir(File(System.getProperty("fontsDir")!!))
        for (kind in VideoKind.entries) for (idea in Catalog.of(kind)) for (lang in listOf("ar", "en")) {
            check(kind, idea.topic(lang), lang, idea.preset, 0, null)
        }
    }

    @Test fun freeTopics() {
        Fonts.initFromDir(File(System.getProperty("fontsDir")!!))
        val topics = listOf("ar" to "القطط", "ar" to "زحمة المرور يوم الخميس", "en" to "my neighbour's cat", "en" to "x")
        for ((lang, t) in topics) for (kind in VideoKind.entries) for (v in 0..3) check(kind, t, lang, "auto", v, null)
        for (p in ComedyGenerator.premiseIds.indices) for (lang in listOf("ar", "en")) {
            check(VideoKind.COMEDY, "الواجب", lang, "auto", p, null)
        }
    }

    @Test fun arabicStills() {
        Fonts.initFromDir(File(System.getProperty("fontsDir")!!))
        check(VideoKind.COMEDY, "حفر نفقًا من أجل الواي فاي", "ar", "jail", 0, "skit-ar", listOf(1.0, 4.0, 8.0))
        check(VideoKind.MONEY, "هاتف جديد كل سنة", "ar", "houses", 0, "houses-ar", listOf(1.5, 8.0, 16.0))
        check(VideoKind.MONEY, "اصرفه أم ازرعه", "ar", "street", 0, "street-ar", listOf(5.0, 20.0))
        check(VideoKind.MONEY, "ادفع لنفسك أولًا", "ar", "plain", 0, "plain-ar", listOf(1.5, 5.0, 19.0))
        check(VideoKind.PARKING, "ركن موازي في شارع مزدحم", "ar", "parallel", 0, "park-ar", listOf(1.0, 6.0, 12.0))
    }
}
