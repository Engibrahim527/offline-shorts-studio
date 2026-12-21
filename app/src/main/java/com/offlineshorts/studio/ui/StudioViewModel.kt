package com.offlineshorts.studio.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.offlineshorts.studio.StudioApp
import com.offlineshorts.studio.data.Project
import com.offlineshorts.studio.engine.VideoKind
import com.offlineshorts.studio.gen.Catalog
import com.offlineshorts.studio.gen.Idea
import com.offlineshorts.studio.gen.ParkingGenerator
import com.offlineshorts.studio.render.RenderQueue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

class StudioViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as StudioApp
    val store = app.store
    val settings = app.settings

    private val _projects = MutableStateFlow(store.list())
    val projects: StateFlow<List<Project>> = _projects

    fun refresh() {
        _projects.value = store.list()
    }

    fun project(id: String): Project? = store.get(id)

    /** Writes a script for the topic (or loads the bundled example for a built-in idea) and saves a new project. */
    fun create(kind: VideoKind, topic: String, lang: String, option: String, voice: Boolean, idea: Idea? = null, look: String = settings.state.value.look): Project {
        val handle = settings.state.value.handle.ifBlank { null }
        val clean = topic.trim()
        val script = idea?.example?.takeIf { lang == "en" && idea.topic(lang) == clean && (option == "auto" || option == idea.preset) }
            ?.let { path -> runCatching { JSONObject(app.assets.open("examples/$path").bufferedReader().readText()) }.getOrNull() }
            ?.also { j -> j.put("lang", "en"); if (handle != null) j.put("handle", handle) else j.remove("handle") }
            ?: Catalog.generate(kind, clean, lang, option, 0, handle, voice)
        val title = titleOf(kind, clean, lang, script)
        val p = Project(kind = kind, title = title, topic = clean, lang = lang, option = option, script = script.toString(), voice = voice, look = look)
        store.save(p)
        refresh()
        return p
    }

    private fun titleOf(kind: VideoKind, topic: String, lang: String, script: JSONObject): String = when {
        topic.isNotBlank() -> topic
        kind == VideoKind.PARKING -> ParkingGenerator.defaultTitle(script.optString("method"), lang)
        else -> script.optString("title").ifBlank { Strings.of(lang).kindName(kind) }
    }

    /** Same topic, next variation of the script. */
    fun regenerate(p: Project): Project {
        val v = p.variant + 1
        val script = Catalog.generate(p.kind, p.topic.ifBlank { p.title }, p.lang, p.option, v, settings.state.value.handle.ifBlank { null }, p.voice)
        return save(p.copy(variant = v, script = script.toString()))
    }

    fun save(p: Project): Project {
        val n = p.copy(updated = System.currentTimeMillis())
        store.save(n)
        refresh()
        return n
    }

    fun import(text: String, lang: String, voice: Boolean): Project? {
        val j = runCatching { JSONObject(text) }.getOrNull() ?: return null
        val kind = Project.detectKind(j) ?: return null
        val l = j.optString("lang").ifBlank { lang }
        val title = j.optString("title").ifBlank { Strings.of(l).kindName(kind) }
        val p = Project(kind = kind, title = title, topic = "", lang = l, script = j.toString(), voice = voice, look = settings.state.value.look)
        store.save(p)
        refresh()
        return p
    }

    fun delete(id: String) {
        RenderQueue.cancel(app, id)
        store.delete(id)
        RenderQueue.clear(id)
        refresh()
    }

    fun render(id: String) {
        RenderQueue.enqueue(app, id)
    }
}
