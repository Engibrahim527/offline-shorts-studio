package com.offlineshorts.studio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.offlineshorts.studio.data.Project
import com.offlineshorts.studio.engine.VideoKind
import com.offlineshorts.studio.engine.comedy.SkitDraw
import com.offlineshorts.studio.gen.ComedyGenerator
import com.offlineshorts.studio.gen.MoneyGenerator
import com.offlineshorts.studio.gen.ParkingGenerator
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

@Composable
fun EditorScreen(vm: StudioViewModel, id: String, onBack: () -> Unit, onRender: (String) -> Unit) {
    val s = LocalStrings.current
    var project by remember { mutableStateOf(vm.project(id)) }
    val p = project ?: run { LaunchedEffect(Unit) { onBack() }; return }
    var script by remember(p.variant) { mutableStateOf(p.script) }
    var showJson by remember { mutableStateOf(false) }
    var askDelete by remember { mutableStateOf(false) }

    // Auto-save (debounced) after every edit.
    LaunchedEffect(script, p.title, p.voice) {
        delay(400)
        val cur = vm.project(id) ?: return@LaunchedEffect
        if (cur.script != script || cur.title != p.title || cur.voice != p.voice) project = vm.save(p.copy(script = script))
    }

    fun edit(f: (JSONObject) -> Unit) {
        val j = JSONObject(script)
        f(j)
        script = j.toString()
    }

    if (askDelete) AlertDialog(
        onDismissRequest = { askDelete = false },
        text = { Text(s.deleteAsk) },
        confirmButton = { TextButton(onClick = { vm.delete(id); askDelete = false; onBack() }) { Text(s.delete) } },
        dismissButton = { TextButton(onClick = { askDelete = false }) { Text(s.cancel) } },
    )

    Column(Modifier.fillMaxSize().imePadding()) {
        BackBar(s.editor, onBack) {
            IconButton(onClick = { askDelete = true }) { Icon(Icons.Filled.Delete, s.delete) }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PreviewPlayer(p.kind, script, p.lang, Modifier.fillMaxWidth(0.72f).align(Alignment.CenterHorizontally), com.offlineshorts.studio.video.Look.of(p.look))
            LookPicker(p.look) { v -> project = vm.save(p.copy(script = script, look = v)) }
            OutlinedTextField(p.title, { project = p.copy(title = it) }, label = { Text(s.title) }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (p.topic.isNotBlank()) OutlinedButton(onClick = {
                    project = vm.regenerate(p.copy(script = script))
                }) { Icon(Icons.Filled.Refresh, null); Text(" " + s.regenerate) }
                Text(s.voice, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                Switch(p.voice, { project = p.copy(voice = it) })
            }
            VoiceoverCard(vm, id)
            val json = remember(script) { runCatching { JSONObject(script) }.getOrNull() }
            if (json != null) when (p.kind) {
                VideoKind.COMEDY -> ComedyEditor(json, ::edit)
                VideoKind.MONEY -> MoneyEditor(json, ::edit)
                VideoKind.PARKING -> ParkingEditor(json, ::edit)
            }
            TextButton(onClick = { showJson = !showJson }) { Text(s.advanced) }
            if (showJson) JsonEditor(script) { script = it }
            androidx.compose.foundation.layout.Spacer(Modifier.height(12.dp))
        }
        Button(
            onClick = {
                vm.save(p.copy(script = script))
                onRender(id)
            },
            modifier = Modifier.fillMaxWidth().padding(16.dp).height(54.dp),
            colors = ButtonDefaults.buttonColors(containerColor = kindColor(p.kind)),
        ) { Icon(Icons.Filled.Movie, null); Text(" " + s.render, style = MaterialTheme.typography.titleMedium) }
    }
}

@Composable
private fun JsonEditor(script: String, onApply: (String) -> Unit) {
    val s = LocalStrings.current
    var text by remember(script) { mutableStateOf(runCatching { JSONObject(script).toString(2) }.getOrDefault(script)) }
    var bad by remember { mutableStateOf(false) }
    Column {
        OutlinedTextField(
            text, { text = it; bad = false },
            modifier = Modifier.fillMaxWidth().heightInCompat(),
            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            isError = bad,
            supportingText = { if (bad) Text(s.badJson) },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
        )
        Button(onClick = {
            val j = runCatching { JSONObject(text) }.getOrNull()
            if (j == null) bad = true else onApply(j.toString())
        }) { Text(s.applyJson) }
    }
}

private fun Modifier.heightInCompat() = this.then(Modifier.height(320.dp))

@Composable
private fun EditCard(content: @Composable () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

// ------------------------------------------------------------------ comedy

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ComedyEditor(j: JSONObject, edit: ((JSONObject) -> Unit) -> Unit) {
    val s = LocalStrings.current
    Picker(s.scene, j.optString("scene", "plain"), ComedyGenerator.SCENES, { s.optionName(VideoKind.COMEDY, it) }) { v -> edit { it.put("scene", v) } }
    SectionTitle(s.lines)
    Text(s.tokensHelp, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    val lines = j.optJSONArray("lines") ?: JSONArray()
    for (i in 0 until lines.length()) {
        val ln = lines.getJSONObject(i)
        EditCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${i + 1}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(end = 8.dp))
                for (who in listOf("a", "b")) FilterChip(
                    selected = ln.optString("who", "a") == who,
                    onClick = { edit { it.getJSONArray("lines").getJSONObject(i).put("who", who) } },
                    label = { Text(s.character + " " + who.uppercase()) },
                    modifier = Modifier.padding(end = 6.dp),
                )
                androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                IconButton(onClick = { edit { it.getJSONArray("lines").remove(i) } }) { Icon(Icons.Filled.Close, s.delete) }
            }
            OutlinedTextField(ln.optString("say"), { v -> edit { it.getJSONArray("lines").getJSONObject(i).put("say", v) } }, modifier = Modifier.fillMaxWidth())
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Picker(s.face, ln.optString("face", "normal"), SkitDraw.FACES, { it }) { v -> edit { it.getJSONArray("lines").getJSONObject(i).put("face", v) } }
                Picker(s.pose, ln.optString("pose", "idle"), SkitDraw.POSES.keys.toList(), { it }) { v -> edit { it.getJSONArray("lines").getJSONObject(i).put("pose", v) } }
                Picker(s.shot, ln.optString("shot", "wide"), listOf("wide", "medium", "close"), { it }) { v -> edit { it.getJSONArray("lines").getJSONObject(i).put("shot", v) } }
            }
        }
    }
    OutlinedButton(onClick = {
        edit {
            val arr = it.optJSONArray("lines") ?: JSONArray().also { a -> it.put("lines", a) }
            val lastWho = if (arr.length() > 0) arr.getJSONObject(arr.length() - 1).optString("who", "a") else "b"
            arr.put(JSONObject().put("who", if (lastWho == "a") "b" else "a").put("say", "...").put("face", "normal").put("pose", "idle").put("shot", "medium"))
        }
    }) { Icon(Icons.Filled.Add, null); Text(" " + s.addLine) }
}

// ------------------------------------------------------------------ money

@Composable
private fun MoneyEditor(j: JSONObject, edit: ((JSONObject) -> Unit) -> Unit) {
    val s = LocalStrings.current
    Picker(s.style, j.optString("stage", "street"), MoneyGenerator.TEMPLATES, { s.optionName(VideoKind.MONEY, it) }) { v -> edit { it.put("stage", v) } }
    SectionTitle(s.beats)
    Text(s.tokensHelp, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    val beats = j.optJSONArray("beats") ?: JSONArray()
    for (i in 0 until beats.length()) {
        val b = beats.getJSONObject(i)
        EditCard {
            Text("${i + 1} · ${"%.1f".format(b.optDouble("dur", 3.0))} ${s.seconds}", style = MaterialTheme.typography.titleSmall)
            OutlinedTextField(b.optString("label"), { v -> edit { it.getJSONArray("beats").getJSONObject(i).put("label", v) } }, label = { Text(s.label) }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            if (b.has("quote") || i == beats.length() - 1) OutlinedTextField(
                b.optString("quote"), { v -> edit { it.getJSONArray("beats").getJSONObject(i).put("quote", v) } },
                label = { Text(s.quote) }, modifier = Modifier.fillMaxWidth(),
            )
            if (b.has("say") || j.optString("voice") != "none") OutlinedTextField(
                b.optString("say"), { v -> edit { it.getJSONArray("beats").getJSONObject(i).put("say", v) } },
                label = { Text(s.say) }, modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

// ------------------------------------------------------------------ parking

private val CAR_COLORS = listOf("#f4c430", "#2f7de1", "#e03131", "#2f9e44", "#f76707", "#7048e8", "#e9ecef", "#343a40", "#adb5bd")

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ParkingEditor(j: JSONObject, edit: ((JSONObject) -> Unit) -> Unit) {
    val s = LocalStrings.current
    val method = j.optString("method", "reverse_bay")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Picker(s.method, method, ParkingGenerator.METHODS, { s.optionName(VideoKind.PARKING, it) }) { v -> edit { it.put("method", v) } }
        val wr = j.opt("wrong")
        val mistake = if (wr is JSONObject) wr.optString("mistake", "early") else "none"
        Picker(s.mistake, mistake, listOf("early", "late", "none"), {
            when (it) { "early" -> s.mistakeEarly; "late" -> s.mistakeLate; else -> s.mistakeNone }
        }) { v -> edit { if (v == "none") it.put("wrong", false) else it.put("wrong", JSONObject().put("mistake", v)) } }
        if (method != "parallel") Picker(s.bay, j.optInt("slot", 3).toString(), (1..5).map { it.toString() }, { it }) { v -> edit { it.put("slot", v.toInt()) } }
    }
    Text(s.carColor, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val cur = j.optString("car", "#f4c430").lowercase()
        for (c in CAR_COLORS) {
            val col = Color(android.graphics.Color.parseColor(c))
            Box(
                Modifier.size(38.dp).clip(CircleShape).background(col)
                    .border(if (cur == c) 3.dp else 1.dp, if (cur == c) MaterialTheme.colorScheme.primary else Color.Gray, CircleShape)
                    .clickable { edit { it.put("car", c) } },
            )
        }
    }
    OutlinedTextField(
        j.optString("title"), { v -> edit { it.put("title", v) } }, label = { Text(s.title) },
        modifier = Modifier.fillMaxWidth().widthIn(max = 600.dp), singleLine = true,
    )
}

/** Import a ready voice-over (MP3/M4A/WAV… e.g. made on a TTS website) to use instead of the generated voice. */
@Composable
private fun VoiceoverCard(vm: StudioViewModel, id: String) {
    val s = LocalStrings.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val file = remember(id) { vm.store.voiceover(id) }
    var seconds by remember(id) { mutableStateOf(if (vm.store.hasVoiceover(id)) audioSeconds(file) else null) }
    var error by remember { mutableStateOf<String?>(null) }
    val picker = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val tmp = java.io.File(file.parentFile, "$id.tmp")
            runCatching {
                ctx.contentResolver.openInputStream(uri)!!.use { i -> tmp.outputStream().use { i.copyTo(it) } }
                val sec = audioSeconds(tmp) ?: throw IllegalArgumentException()
                tmp.renameTo(file)
                sec
            }.onSuccess { seconds = it; error = null }.onFailure { tmp.delete(); error = s.voiceoverBad }
        }
    }
    androidx.compose.material3.Card(colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(12.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(s.voiceoverTitle, style = MaterialTheme.typography.titleSmall)
            Text(seconds?.let { s.voiceoverOn(it) } ?: s.voiceoverTip, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { picker.launch(arrayOf("audio/*")) }) { Text(if (seconds == null) s.voiceoverImport else s.voiceoverReplace) }
                if (seconds != null) TextButton(onClick = { file.delete(); seconds = null }) { Text(s.voiceoverRemove) }
            }
        }
    }
}

/** Length of an audio file in seconds, or null if Android can't read it. */
private fun audioSeconds(f: java.io.File): Double? = runCatching {
    val ex = android.media.MediaExtractor()
    try {
        ex.setDataSource(f.absolutePath)
        val fmt = (0 until ex.trackCount).map { ex.getTrackFormat(it) }
            .first { it.getString(android.media.MediaFormat.KEY_MIME)?.startsWith("audio/") == true }
        fmt.getLong(android.media.MediaFormat.KEY_DURATION) / 1_000_000.0
    } finally {
        ex.release()
    }
}.getOrNull()

/** Horizontal row of visual styles with a colour swatch each. */
@Composable
fun LookPicker(value: String, onPick: (String) -> Unit) {
    val s = LocalStrings.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(s.lookTitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (l in com.offlineshorts.studio.video.Look.entries) {
                androidx.compose.material3.FilterChip(
                    selected = l.id == value, onClick = { onPick(l.id) },
                    label = { Text(l.label(s.lang)) },
                    leadingIcon = {
                        androidx.compose.foundation.layout.Box(
                            Modifier.height(14.dp).width(14.dp)
                                .androidx_bg(androidx.compose.ui.graphics.Color(l.swatch)),
                        )
                    },
                )
            }
        }
    }
}

private fun Modifier.androidx_bg(c: androidx.compose.ui.graphics.Color) =
    this.then(Modifier.background(c, androidx.compose.foundation.shape.CircleShape).border(1.dp, androidx.compose.ui.graphics.Color(0x33000000), androidx.compose.foundation.shape.CircleShape))
