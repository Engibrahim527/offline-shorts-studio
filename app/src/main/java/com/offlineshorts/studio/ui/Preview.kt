package com.offlineshorts.studio.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import com.offlineshorts.studio.engine.EngineOptions
import com.offlineshorts.studio.engine.Engines
import com.offlineshorts.studio.engine.VideoKind
import com.offlineshorts.studio.video.FrameRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Silent live preview: the real engine drawn at low resolution, with a play button and a scrubber.
 * Re-prepares (debounced) whenever the script changes.
 */
@Composable
fun PreviewPlayer(kind: VideoKind, script: String, lang: String, modifier: Modifier = Modifier, look: com.offlineshorts.studio.video.Look = com.offlineshorts.studio.video.Look.CLASSIC) {
    val s = LocalStrings.current
    var renderer by remember { mutableStateOf<FrameRenderer?>(null) }
    var duration by remember { mutableDoubleStateOf(1.0) }
    var t by remember { mutableDoubleStateOf(1.0) }
    var frame by remember { mutableStateOf<ImageBitmap?>(null) }
    var playing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val lock = remember { Mutex() }

    suspend fun draw(at: Double) {
        val r = renderer ?: return
        frame = withContext(Dispatchers.Default) {
            lock.withLock { r.render(at).copy(android.graphics.Bitmap.Config.ARGB_8888, false).asImageBitmap() }
        }
    }

    LaunchedEffect(script, lang, look) {
        delay(350)
        val r = withContext(Dispatchers.Default) {
            runCatching {
                val eng = Engines.prepare(kind, JSONObject(script), EngineOptions(lang, voice = false), null)
                FrameRenderer(com.offlineshorts.studio.video.LookEngine.wrap(eng, look), 360, 640) to eng.duration
            }
        }
        r.onSuccess { (fr, d) ->
            error = null
            renderer = fr
            duration = d
            t = t.coerceIn(0.0, d)
            draw(t)
        }.onFailure { error = it.message ?: it.javaClass.simpleName }
    }

    LaunchedEffect(playing) {
        if (!playing) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (playing) {
            val now = withFrameNanos { it }
            t += (now - last) / 1e9
            last = now
            if (t >= duration) {
                t = duration
                playing = false
            }
            draw(t)
        }
    }

    Column(modifier) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(9f / 16f).clip(RoundedCornerShape(14.dp)).background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            val f = frame
            when {
                error != null -> Text(error!!, color = MaterialTheme.colorScheme.error)
                f != null -> Image(f, null, Modifier.fillMaxSize())
                else -> CircularProgressIndicator()
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(48.dp)) {
            IconButton(onClick = {
                if (!playing && t >= duration - 0.05) t = 0.0
                playing = !playing
            }) { Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, s.preview) }
            Slider(
                value = (t / duration).toFloat().coerceIn(0f, 1f),
                onValueChange = { playing = false; t = it * duration },
                modifier = Modifier.weight(1f),
            )
            Text("%.1f".format(t), style = MaterialTheme.typography.labelMedium)
        }
    }

    LaunchedEffect(t, playing) { if (!playing) draw(t) }
}
