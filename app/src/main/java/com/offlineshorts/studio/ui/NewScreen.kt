package com.offlineshorts.studio.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.offlineshorts.studio.data.Project
import com.offlineshorts.studio.engine.VideoKind
import com.offlineshorts.studio.gen.Catalog
import com.offlineshorts.studio.gen.Idea
import com.offlineshorts.studio.gen.Topic

@OptIn(ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun NewScreen(vm: StudioViewModel, kind: VideoKind, onBack: () -> Unit, onCreated: (Project) -> Unit) {
    val s = LocalStrings.current
    val ctx = LocalContext.current
    val settings = vm.settings.state.value
    var topic by rememberSaveable { mutableStateOf("") }
    var lang by rememberSaveable { mutableStateOf(settings.contentLang) }
    var option by rememberSaveable { mutableStateOf("auto") }
    var voice by rememberSaveable { mutableStateOf(settings.voice) }
    var look by rememberSaveable { mutableStateOf(settings.look) }
    var idea by androidx.compose.runtime.remember { mutableStateOf<Idea?>(null) }

    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = runCatching { ctx.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() } }.getOrNull()
        val p = text?.let { vm.import(it, lang, voice) }
        if (p == null) Toast.makeText(ctx, s.importBad, Toast.LENGTH_LONG).show() else onCreated(p)
    }

    fun pick(i: Idea) {
        idea = i
        topic = i.topic(lang)
        option = i.preset
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        BackBar(s.kindName(kind), onBack)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            OutlinedTextField(
                value = topic,
                onValueChange = { topic = it; idea = null },
                label = { Text(s.topic) },
                placeholder = { Text(s.topicHint) },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { pick(Catalog.random(kind)) }) {
                    Icon(Icons.Filled.Casino, null); Text(" " + s.surprise)
                }
                OutlinedButton(onClick = { importer.launch(arrayOf("application/json", "text/plain", "*/*")) }) {
                    Icon(Icons.Filled.FileOpen, null); Text(" " + s.importJson)
                }
            }
            Text(s.contentLang, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf("ar" to s.arabic, "en" to s.english).forEachIndexed { i, (code, name) ->
                    SegmentedButton(
                        selected = lang == code,
                        onClick = {
                            lang = code
                            idea?.let { topic = it.topic(code) }
                        },
                        shape = SegmentedButtonDefaults.itemShape(i, 2),
                    ) { Text(name) }
                }
            }
            Picker(s.style, option, Catalog.options(kind), { s.optionName(kind, it) }) { option = it }
            LookPicker(look) { look = it }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(s.voice, Modifier.weight(1f))
                Switch(checked = voice, onCheckedChange = { voice = it })
            }
            Button(
                onClick = {
                    val t = topic.ifBlank { Catalog.random(kind).topic(lang).also { topic = it } }
                    val l = if (topic.isNotBlank() && idea == null) Topic.langOf(t, lang) else lang
                    onCreated(vm.create(kind, t, l, option, voice, idea, look))
                },
                modifier = Modifier.fillMaxWidth().height(54.dp),
                colors = ButtonDefaults.buttonColors(containerColor = kindColor(kind)),
            ) {
                Icon(Icons.Filled.AutoAwesome, null); Text(" " + s.generate, style = MaterialTheme.typography.titleMedium)
            }
            SectionTitle(s.suggestions)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (i in Catalog.of(kind)) FilterChip(
                    selected = idea == i,
                    onClick = { pick(i) },
                    label = { Text(i.topic(lang)) },
                )
            }
        }
    }
}
