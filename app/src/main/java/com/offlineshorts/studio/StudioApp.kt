package com.offlineshorts.studio

import android.app.Application
import com.offlineshorts.studio.core.Fonts
import com.offlineshorts.studio.data.ProjectStore
import com.offlineshorts.studio.data.SettingsStore
import com.offlineshorts.studio.ui.Strings

class StudioApp : Application() {
    lateinit var store: ProjectStore
        private set
    lateinit var settings: SettingsStore
        private set

    fun strings(): Strings = Strings.of(settings.state.value.uiLang)

    override fun onCreate() {
        super.onCreate()
        Fonts.init(assets)
        store = ProjectStore(this)
        settings = SettingsStore(this)
    }
}
