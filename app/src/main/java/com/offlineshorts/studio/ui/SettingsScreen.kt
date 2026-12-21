package com.offlineshorts.studio.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.offlineshorts.studio.BuildConfig
import com.offlineshorts.studio.audio.AndroidSpeech
import com.offlineshorts.studio.audio.CloudApi
import com.offlineshorts.studio.audio.CloudEngine
import com.offlineshorts.studio.audio.CloudSpeech
import com.offlineshorts.studio.audio.CloudVoice
import com.offlineshorts.studio.audio.VoiceSpec
import com.offlineshorts.studio.data.AppSettings
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.offlineshorts.studio.video.Quality
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: StudioViewModel) {
    val s = LocalStrings.current
    val ctx = LocalContext.current
    val st by vm.settings.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var voices by remember { mutableStateOf<String?>(null) }
    var license by remember { mutableStateOf<String?>(null) }
    val speech = remember { AndroidSpeech(ctx.applicationContext) }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { speech.shutdown() } }

    license?.let { name ->
        val text = remember(name) { runCatching { ctx.assets.open("licenses/$name").bufferedReader().readText() }.getOrDefault("") }
        AlertDialog(
            onDismissRequest = { license = null },
            title = { Text(name) },
            text = { Text(text, Modifier.verticalScroll(rememberScrollState()), style = MaterialTheme.typography.bodySmall) },
            confirmButton = { TextButton(onClick = { license = null }) { Text(s.ok) } },
        )
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(s.settings, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black, modifier = Modifier.padding(top = 24.dp))

        LangRow(s.uiLanguage, st.uiLang) { v -> vm.settings.update { it.copy(uiLang = v) } }
        LangRow(s.defaultContentLang, st.contentLang) { v -> vm.settings.update { it.copy(contentLang = v) } }

        OutlinedTextField(
            st.handle, { v -> vm.settings.update { it.copy(handle = v.trim().take(30)) } },
            label = { Text(s.handle) }, placeholder = { Text("@mychannel") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
        )

        Text(s.quality, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            val qs = listOf(Quality.HIGH to s.qHigh, Quality.MEDIUM to s.qMedium, Quality.DRAFT to s.qDraft)
            qs.forEachIndexed { i, (q, name) ->
                SegmentedButton(selected = st.quality == q, onClick = { vm.settings.update { it.copy(quality = q) } }, shape = SegmentedButtonDefaults.itemShape(i, qs.size)) {
                    Text(name, style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        Picker(s.lookDefault, st.look, com.offlineshorts.studio.video.Look.entries.map { it.id },
            { com.offlineshorts.studio.video.Look.of(it).label(s.lang) }) { v -> vm.settings.update { it.copy(look = v) } }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(s.voiceDefault, Modifier.weight(1f))
            Switch(st.voice, { v -> vm.settings.update { it.copy(voice = v) } })
        }

        CloudVoiceCard(vm, st, s)

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
            Column(Modifier.padding(14.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(s.ttsTitle, style = MaterialTheme.typography.titleMedium)
                Text(s.voiceTip, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                VoicePicker("ar", st.voiceAr, speech, s) { v -> vm.settings.update { it.copy(voiceAr = v) } }
                VoicePicker("en", st.voiceEn, speech, s) { v -> vm.settings.update { it.copy(voiceEn = v) } }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(s.cartoonVoices, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Switch(st.cartoon, { v -> vm.settings.update { it.copy(cartoon = v) } })
                }
                voices?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        scope.launch {
                            val ar = speech.offlineVoices("ar").size
                            val en = speech.offlineVoices("en").size
                            voices = buildString {
                                appendLine(s.ttsCount("ar", ar))
                                appendLine(s.ttsCount("en", en))
                                if (ar == 0 || en == 0) append(s.ttsNone)
                            }.trim()
                        }
                    }) { Text(s.ttsCheck) }
                    OutlinedButton(onClick = { open(ctx, Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)) }) { Text(s.ttsInstall) }
                    OutlinedButton(onClick = { open(ctx, Intent("com.android.settings.TTS_SETTINGS")) }) { Text(s.ttsSettings) }
                    OutlinedButton(onClick = {
                        File(ctx.cacheDir, AndroidSpeech.CACHE).deleteRecursively()
                        File(ctx.cacheDir, "voice-cache").deleteRecursively()
                        File(ctx.cacheDir, CloudSpeech.CACHE).deleteRecursively()
                    }) { Text(s.clearVoiceCache) }
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
            Column(Modifier.padding(14.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(s.about, style = MaterialTheme.typography.titleMedium)
                Text(s.aboutText, style = MaterialTheme.typography.bodyMedium)
                Text("${s.version} ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(s.licenses, style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (f in ctx.assets.list("licenses").orEmpty()) TextButton(onClick = { license = f }) { Text(f.removeSuffix(".txt")) }
                }
            }
        }
    }
}

@Composable
private fun LangRow(label: String, value: String, onPick: (String) -> Unit) {
    val s = LocalStrings.current
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            listOf("ar" to s.arabic, "en" to s.english).forEachIndexed { i, (code, name) ->
                SegmentedButton(selected = value == code, onClick = { onPick(code) }, shape = SegmentedButtonDefaults.itemShape(i, 2)) { Text(name) }
            }
        }
    }
}

private fun open(ctx: Context, i: Intent) {
    try {
        ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}

/** Lists the phone's offline voices for a language (best first) with a test button. */
@Composable
private fun VoicePicker(lang: String, value: String, speech: AndroidSpeech, s: Strings, onPick: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf<List<android.speech.tts.Voice>>(emptyList()) }
    androidx.compose.runtime.LaunchedEffect(lang) { list = speech.offlineVoices(lang) }
    val names = listOf("") + list.map { it.name }
    fun label(n: String): String {
        if (n.isEmpty()) return s.bestVoice
        val v = list.firstOrNull { it.name == n } ?: return n
        val idx = list.indexOf(v) + 1
        return "${if (lang == "ar") s.arabic else s.english} $idx · ${s.quality(v.quality)} · ${v.locale.country}"
    }
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        com.offlineshorts.studio.ui.Picker("${s.voiceFor} ${if (lang == "ar") s.arabic else s.english}", value, names, ::label, Modifier.weight(1f), onPick)
        OutlinedButton(onClick = {
            scope.launch { speech.preview(lang, value.ifBlank { null }, if (lang == "ar") s.sampleAr else s.sampleEn) }
        }) { Text(s.test) }
    }
}

/** Online studio voice: service, encrypted API key, voice per language and a test button. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CloudVoiceCard(vm: StudioViewModel, st: AppSettings, s: Strings) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val engine = st.engine
    var keyText by remember(engine) { mutableStateOf("") }
    var hasKey by remember(engine) { mutableStateOf(vm.settings.apiKey(engine).isNotBlank()) }
    var status by remember(engine) { mutableStateOf<String?>(null) }
    val lists = remember(engine) { androidx.compose.runtime.mutableStateMapOf<String, List<CloudVoice>>() }

    fun load() {
        status = s.loading
        scope.launch {
            val cfg = vm.settings.cloudConfig()
            runCatching {
                for (l in listOf("ar", "en")) lists[l] = CloudApi.voices(cfg, l)
            }.onSuccess { status = s.voicesLoaded(lists.values.maxOfOrNull { it.size } ?: 0) }
                .onFailure { status = s.cloudError(it.message) }
        }
    }
    androidx.compose.runtime.LaunchedEffect(engine, hasKey, st.azureRegion) { if (hasKey && vm.settings.cloudConfig().ready) load() }

    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.padding(14.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(s.cloudTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(s.cloudTip, style = MaterialTheme.typography.bodySmall)
            Picker(s.cloudService, engine.id, CloudEngine.entries.map { it.id }, { id ->
                CloudEngine.of(id).let { if (it == CloudEngine.DEVICE) s.cloudDevice else it.label }
            }) { v -> vm.settings.update { it.copy(cloud = v) } }
            if (engine != CloudEngine.DEVICE) {
                Text(s.cloudHelp(engine.id), style = MaterialTheme.typography.bodySmall)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        keyText, { keyText = it.trim() }, label = { Text(s.apiKey) }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(), modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(enabled = keyText.isNotBlank(), onClick = {
                        vm.settings.setApiKey(engine, keyText)
                        keyText = ""
                        hasKey = true
                    }) { Text(s.saveKey) }
                }
                Text(if (hasKey) s.keySaved else s.keyMissing, style = MaterialTheme.typography.labelMedium)
                if (engine == CloudEngine.AZURE) {
                    OutlinedTextField(st.azureRegion, { v -> vm.settings.update { it.copy(azureRegion = v.trim().lowercase()) } },
                        label = { Text(s.azureRegion) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                if (engine == CloudEngine.ELEVENLABS) {
                    Picker(s.elevenModel, st.cloudModel, CloudApi.ELEVEN_MODELS, { it }) { v -> vm.settings.update { it.copy(cloudModel = v) } }
                }
                for (lang in listOf("ar", "en")) {
                    val list = lists[lang].orEmpty()
                    val current = st.cloudVoice(lang)
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Picker("${s.voiceFor} ${if (lang == "ar") s.arabic else s.english}", current, listOf("") + list.map { it.id },
                            { id -> if (id.isEmpty()) s.bestVoice else list.firstOrNull { it.id == id }?.label ?: id }, Modifier.weight(1f)) { v ->
                            vm.settings.update { it.copy(cloudVoices = it.cloudVoices + ("${it.cloud}.$lang" to v)) }
                        }
                        OutlinedButton(enabled = hasKey, onClick = {
                            status = s.loading
                            scope.launch {
                                val cfg = vm.settings.cloudConfig()
                                val sp = CloudSpeech(ctx.applicationContext, cfg, null, false)
                                val pcm = sp.speak(if (lang == "ar") s.sampleAr else s.sampleEn, VoiceSpec(lang))
                                if (pcm != null) {
                                    status = null
                                    CloudApi.play(pcm, 44100)
                                } else status = s.cloudError(sp.lastError)
                            }
                        }) { Text(s.test) }
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(enabled = hasKey, onClick = { load() }) { Text(s.loadVoices) }
                }
                status?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}
