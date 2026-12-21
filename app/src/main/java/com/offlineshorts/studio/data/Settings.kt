package com.offlineshorts.studio.data

import android.content.Context
import com.offlineshorts.studio.audio.CloudApi
import com.offlineshorts.studio.audio.CloudConfig
import com.offlineshorts.studio.audio.CloudEngine
import com.offlineshorts.studio.video.Quality
import org.json.JSONObject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

data class AppSettings(
    /** Language of the app screens: "ar" or "en". */
    val uiLang: String,
    /** Default language of the generated videos. */
    val contentLang: String,
    /** Watermark / end-card handle, e.g. "@mychannel". Empty = none. */
    val handle: String,
    val quality: Quality,
    /** Speak the lines with the phone's offline voice. */
    val voice: Boolean,
    /** Exaggerated cartoon pitch for comedy characters (off = clearer, natural speech). */
    val cartoon: Boolean = false,
    /** Chosen offline voice name per language ("" = best available). */
    val voiceAr: String = "",
    val voiceEn: String = "",
    /** Online voice service ("device" = the phone's own voice). */
    /** Visual style for new videos. */
    val look: String = "classic",
    val cloud: String = CloudEngine.ELEVENLABS.id,
    val cloudModel: String = CloudApi.ELEVEN_MODELS.first(),
    val azureRegion: String = "",
    /** Chosen online voice id per language and service ("" = automatic). */
    val cloudVoices: Map<String, String> = emptyMap(),
) {
    val engine get() = CloudEngine.of(cloud)
    fun cloudVoice(lang: String) = cloudVoices["$cloud.$lang"].orEmpty()

    fun preferredVoices(): Map<String, String> = buildMap {
        if (voiceAr.isNotBlank()) put("ar", voiceAr)
        if (voiceEn.isNotBlank()) put("en", voiceEn)
    }
}

/** App settings in SharedPreferences, exposed as a StateFlow for the UI. */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    /** Encrypted API keys, one per service. */
    val vault = KeyVault(context)
    private val sys = if (Locale.getDefault().language == "ar") "ar" else "en"
    private val _state = MutableStateFlow(read())
    val state: StateFlow<AppSettings> = _state

    private fun read() = AppSettings(
        uiLang = prefs.getString("uiLang", sys)!!,
        contentLang = prefs.getString("contentLang", sys)!!,
        handle = prefs.getString("handle", "")!!,
        quality = runCatching { Quality.valueOf(prefs.getString("quality", Quality.HIGH.name)!!) }.getOrDefault(Quality.HIGH),
        voice = prefs.getBoolean("voice", true),
        cartoon = prefs.getBoolean("cartoon", false),
        voiceAr = prefs.getString("voiceAr", "")!!,
        voiceEn = prefs.getString("voiceEn", "")!!,
        look = prefs.getString("look", "classic")!!,
        cloud = prefs.getString("cloud", CloudEngine.ELEVENLABS.id)!!,
        cloudModel = prefs.getString("cloudModel", CloudApi.ELEVEN_MODELS.first())!!,
        azureRegion = prefs.getString("azureRegion", "")!!,
        cloudVoices = runCatching { JSONObject(prefs.getString("cloudVoices", "{}")!!).let { o -> o.keys().asSequence().associateWith { o.getString(it) } } }.getOrDefault(emptyMap()),
    )

    fun apiKey(engine: CloudEngine) = vault.get("key.${engine.id}")
    fun setApiKey(engine: CloudEngine, key: String) = vault.put("key.${engine.id}", key)

    /** Ready-to-use online voice settings (key included) for a render or a test. */
    fun cloudConfig(s: AppSettings = _state.value): CloudConfig = CloudConfig(
        s.engine, if (s.engine == CloudEngine.DEVICE) "" else apiKey(s.engine), s.azureRegion.trim(), s.cloudModel,
        mapOf("ar" to s.cloudVoice("ar"), "en" to s.cloudVoice("en")),
    )

    fun update(f: (AppSettings) -> AppSettings) {
        val s = f(_state.value)
        prefs.edit().putString("uiLang", s.uiLang).putString("contentLang", s.contentLang).putString("handle", s.handle)
            .putString("quality", s.quality.name).putBoolean("voice", s.voice)
            .putBoolean("cartoon", s.cartoon).putString("voiceAr", s.voiceAr).putString("voiceEn", s.voiceEn)
            .putString("look", s.look).putString("cloud", s.cloud).putString("cloudModel", s.cloudModel).putString("azureRegion", s.azureRegion)
            .putString("cloudVoices", JSONObject(s.cloudVoices).toString()).apply()
        _state.value = s
    }
}
