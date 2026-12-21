package com.offlineshorts.studio.data

import android.content.Context
import com.offlineshorts.studio.engine.VideoKind
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** One video project: the topic, its generated (and maybe hand-edited) script, and the rendered MP4. */
data class Project(
    val id: String = UUID.randomUUID().toString().take(12),
    val kind: VideoKind,
    val title: String,
    val topic: String,
    val lang: String,
    val option: String = "auto",
    val variant: Int = 0,
    val script: String,
    val voice: Boolean = true,
    /** Visual style id (see Look). */
    val look: String = "classic",
    val created: Long = System.currentTimeMillis(),
    val updated: Long = System.currentTimeMillis(),
    val duration: Double = 0.0,
    val renderedAt: Long = 0,
) {
    fun json() = JSONObject(script)

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("kind", kind.id).put("title", title).put("topic", topic).put("lang", lang)
        .put("option", option).put("variant", variant).put("script", JSONObject(script)).put("voice", voice).put("look", look)
        .put("created", created).put("updated", updated).put("duration", duration).put("renderedAt", renderedAt)

    companion object {
        fun fromJson(o: JSONObject) = Project(
            id = o.getString("id"), kind = VideoKind.of(o.getString("kind")), title = o.optString("title"),
            topic = o.optString("topic"), lang = o.optString("lang", "ar"), option = o.optString("option", "auto"),
            variant = o.optInt("variant"), script = o.getJSONObject("script").toString(), voice = o.optBoolean("voice", true), look = o.optString("look", "classic"),
            created = o.optLong("created"), updated = o.optLong("updated"), duration = o.optDouble("duration", 0.0),
            renderedAt = o.optLong("renderedAt"),
        )

        /** Guesses the video type of an imported skill JSON file. */
        fun detectKind(o: JSONObject): VideoKind? = when {
            o.has("lines") -> VideoKind.COMEDY
            o.has("beats") -> VideoKind.MONEY
            o.has("method") -> VideoKind.PARKING
            else -> null
        }
    }
}

/** Stores projects as JSON files and videos as MP4 + JPG thumbnail in the app's private storage. */
class ProjectStore(context: Context) {
    private val dir = File(context.filesDir, "projects").apply { mkdirs() }
    val videoDir = File(context.filesDir, "videos").apply { mkdirs() }
    private val voDir = File(context.filesDir, "voiceovers").apply { mkdirs() }

    /** Imported voice-over audio of a project (any format Android can decode). */
    fun voiceover(id: String) = File(voDir, "$id.audio")
    fun hasVoiceover(id: String) = voiceover(id).let { it.exists() && it.length() > 0 }

    fun video(id: String) = File(videoDir, "$id.mp4")
    fun thumb(id: String) = File(videoDir, "$id.jpg")
    fun hasVideo(id: String) = video(id).let { it.exists() && it.length() > 0 }

    @Synchronized
    fun list(): List<Project> = dir.listFiles { f -> f.extension == "json" }.orEmpty()
        .mapNotNull { f -> runCatching { Project.fromJson(JSONObject(f.readText())) }.getOrNull() }
        .sortedByDescending { it.updated }

    @Synchronized
    fun get(id: String): Project? = File(dir, "$id.json").takeIf { it.exists() }
        ?.let { runCatching { Project.fromJson(JSONObject(it.readText())) }.getOrNull() }

    @Synchronized
    fun save(p: Project) {
        val f = File(dir, "${p.id}.json")
        val tmp = File(dir, "${p.id}.json.tmp")
        tmp.writeText(p.toJson().toString(1))
        tmp.renameTo(f)
    }

    @Synchronized
    fun delete(id: String) {
        File(dir, "$id.json").delete()
        video(id).delete()
        thumb(id).delete()
        voiceover(id).delete()
    }
}
