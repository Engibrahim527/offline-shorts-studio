package com.offlineshorts.studio.engine

import com.offlineshorts.studio.audio.VoiceProvider
import com.offlineshorts.studio.engine.comedy.SkitEngine
import com.offlineshorts.studio.engine.money.MoneyEngine
import com.offlineshorts.studio.engine.parking.ParkingEngine
import com.offlineshorts.studio.video.VideoEngine
import org.json.JSONArray
import org.json.JSONObject

/** The three video types, one per skill. New types only need a new entry + engine + generator. */
enum class VideoKind(val id: String) {
    COMEDY("comedy"),
    MONEY("money"),
    PARKING("parking");

    companion object {
        fun of(id: String) = entries.firstOrNull { it.id == id } ?: COMEDY
    }
}

/** Options that apply to every engine. */
data class EngineOptions(
    /** Content language: "ar" or "en" (decides TTS voice and the end-card wording). */
    val lang: String = "ar",
    /** Speak the lines with the offline TTS voice. */
    val voice: Boolean = true,
)

object Engines {
    /** Turns a project's JSON (same format as the skills) into a renderable video. */
    suspend fun prepare(kind: VideoKind, json: JSONObject, opt: EngineOptions, voice: VoiceProvider?): VideoEngine = when (kind) {
        VideoKind.COMEDY -> SkitEngine.prepare(json, opt, voice)
        VideoKind.MONEY -> MoneyEngine.prepare(json, opt, voice)
        VideoKind.PARKING -> ParkingEngine.prepare(json, opt, voice)
    }
}

// ------------------------------------------------------------------ tiny org.json helpers

/** A string or a list of strings -> list. */
fun JSONObject.strList(key: String): List<String> = when (val v = opt(key)) {
    is String -> if (v.isEmpty()) emptyList() else listOf(v)
    is JSONArray -> (0 until v.length()).map { v.optString(it) }.filter { it.isNotEmpty() }
    else -> emptyList()
}

fun JSONObject.optList(key: String): List<JSONObject> = when (val v = opt(key)) {
    is JSONArray -> (0 until v.length()).mapNotNull { v.optJSONObject(it) }
    else -> emptyList()
}

/** Deep merge like the money skill's merge(): dicts merge, everything else replaces. */
fun mergeJson(base: JSONObject, new: JSONObject?): JSONObject {
    val out = JSONObject(base.toString())
    if (new == null) return out
    for (k in new.keys()) {
        val v = new.get(k)
        val o = out.opt(k)
        if (v is JSONObject && o is JSONObject) out.put(k, mergeJson(o, v)) else out.put(k, v)
    }
    return out
}
