package com.offlineshorts.studio.data

import android.content.Context
import com.offlineshorts.studio.video.Quality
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
)

/** App settings in SharedPreferences, exposed as a StateFlow for the UI. */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val sys = if (Locale.getDefault().language == "ar") "ar" else "en"
    private val _state = MutableStateFlow(read())
    val state: StateFlow<AppSettings> = _state

    private fun read() = AppSettings(
        uiLang = prefs.getString("uiLang", sys)!!,
        contentLang = prefs.getString("contentLang", sys)!!,
        handle = prefs.getString("handle", "")!!,
        quality = runCatching { Quality.valueOf(prefs.getString("quality", Quality.HIGH.name)!!) }.getOrDefault(Quality.HIGH),
        voice = prefs.getBoolean("voice", true),
    )

    fun update(f: (AppSettings) -> AppSettings) {
        val s = f(_state.value)
        prefs.edit().putString("uiLang", s.uiLang).putString("contentLang", s.contentLang).putString("handle", s.handle)
            .putString("quality", s.quality.name).putBoolean("voice", s.voice).apply()
        _state.value = s
    }
}
