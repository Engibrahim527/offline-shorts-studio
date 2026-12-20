package com.offlineshorts.studio.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import kotlin.math.max

/** Online voice services. DEVICE = the phone's own text-to-speech (no internet needed). */
enum class CloudEngine(val id: String, val label: String) {
    DEVICE("device", "Phone"),
    ELEVENLABS("elevenlabs", "ElevenLabs"),
    GOOGLE("google", "Google Cloud"),
    AZURE("azure", "Microsoft Azure");

    companion object {
        fun of(id: String?) = entries.firstOrNull { it.id == id } ?: DEVICE
    }
}

/** One voice offered by a service. */
data class CloudVoice(val id: String, val name: String, val lang: String, val gender: String = "", val rank: Int = 0) {
    val label get() = listOf(name, gender.lowercase().takeIf { it.isNotBlank() && it != "unspecified" }, lang.takeIf { it.isNotBlank() })
        .filterNotNull().joinToString(" · ")
}

/** Everything needed to call a service (API key included: never logged, never written to project files). */
data class CloudConfig(
    val engine: CloudEngine,
    val key: String,
    /** Azure region, e.g. "westeurope". */
    val region: String = "",
    /** ElevenLabs model, e.g. "eleven_multilingual_v2". */
    val model: String = CloudApi.ELEVEN_MODELS.first(),
    /** Chosen voice id per language ("" = automatic). */
    val voices: Map<String, String> = emptyMap(),
) {
    val ready get() = engine != CloudEngine.DEVICE && key.isNotBlank() && (engine != CloudEngine.AZURE || region.isNotBlank())
}

class CloudException(msg: String) : Exception(msg)

/** Thin HTTP clients for the three services. All return mono float PCM + its sample rate. */
object CloudApi {
    val ELEVEN_MODELS = listOf("eleven_multilingual_v2", "eleven_v3", "eleven_flash_v2_5", "eleven_turbo_v2_5")
    private const val TIMEOUT = 45_000

    private fun http(url: String, method: String = "GET", headers: Map<String, String> = emptyMap(), body: String? = null): ByteArray {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = TIMEOUT
            c.readTimeout = TIMEOUT
            c.setRequestProperty("User-Agent", "ShortsStudio")
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            if (body != null) {
                c.doOutput = true
                c.outputStream.use { it.write(body.toByteArray()) }
            }
            val code = c.responseCode
            if (code !in 200..299) {
                val err = runCatching { c.errorStream?.use { String(it.readBytes()) } }.getOrNull().orEmpty()
                throw CloudException("HTTP $code ${errMessage(err)}".trim())
            }
            return c.inputStream.use { it.readBytes() }
        } finally {
            c.disconnect()
        }
    }

    /** Pulls the human-readable part out of a JSON error body. */
    private fun errMessage(body: String): String = runCatching {
        val o = JSONObject(body)
        val d = o.opt("detail") ?: o.opt("error")
        when (d) {
            is JSONObject -> d.optString("message").ifBlank { d.optString("status") }
            is String -> d
            else -> body
        }
    }.getOrDefault(body).take(200)

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun pcm16(bytes: ByteArray, offset: Int = 0): FloatArray {
        val bb = ByteBuffer.wrap(bytes, offset, bytes.size - offset).order(ByteOrder.LITTLE_ENDIAN)
        return FloatArray((bytes.size - offset) / 2) { bb.short / 32768f }
    }

    // ------------------------------------------------------------------ voices

    suspend fun voices(cfg: CloudConfig, lang: String): List<CloudVoice> = withContext(Dispatchers.IO) {
        when (cfg.engine) {
            CloudEngine.ELEVENLABS -> {
                // ElevenLabs voices are multilingual: every voice can speak every language.
                val o = JSONObject(String(http("https://api.elevenlabs.io/v1/voices", headers = mapOf("xi-api-key" to cfg.key))))
                val a = o.optJSONArray("voices") ?: JSONArray()
                (0 until a.length()).map { a.getJSONObject(it) }.map { v ->
                    val labels = v.optJSONObject("labels")
                    val accent = labels?.optString("accent").orEmpty()
                    val r = (if (v.optString("category") == "premade") 0 else 10) + (if (accent.contains("arab", true) && lang == "ar") 20 else 0)
                    CloudVoice(v.getString("voice_id"), v.optString("name"), accent, labels?.optString("gender").orEmpty(), r)
                }.sortedWith(compareByDescending<CloudVoice> { it.rank }.thenBy { it.name })
            }
            CloudEngine.GOOGLE -> {
                val o = JSONObject(String(http("https://texttospeech.googleapis.com/v1/voices?languageCode=$lang&key=${enc(cfg.key)}")))
                val a = o.optJSONArray("voices") ?: JSONArray()
                (0 until a.length()).map { a.getJSONObject(it) }.map { v ->
                    val name = v.getString("name")
                    val lc = v.optJSONArray("languageCodes")?.optString(0).orEmpty()
                    CloudVoice(name, name.substringAfter("$lc-"), lc, v.optString("ssmlGender"), googleRank(name))
                }.filter { it.lang.startsWith(lang) }.sortedWith(compareByDescending<CloudVoice> { it.rank }.thenBy { it.id })
            }
            CloudEngine.AZURE -> {
                val a = JSONArray(String(http("https://${cfg.region}.tts.speech.microsoft.com/cognitiveservices/voices/list",
                    headers = mapOf("Ocp-Apim-Subscription-Key" to cfg.key))))
                (0 until a.length()).map { a.getJSONObject(it) }.filter { it.optString("Locale").startsWith("$lang-") }.map { v ->
                    val type = v.optString("VoiceType")
                    val short = v.getString("ShortName")
                    val r = (if (type.contains("Neural")) 10 else 0) + (if (short.contains("HD")) 5 else 0) + (if (short.startsWith("ar-SA") || short.startsWith("en-US")) 2 else 0)
                    CloudVoice(short, v.optString("LocalName").ifBlank { v.optString("DisplayName") }, v.optString("Locale"), v.optString("Gender"), r)
                }.sortedWith(compareByDescending<CloudVoice> { it.rank }.thenBy { it.id })
            }
            CloudEngine.DEVICE -> emptyList()
        }
    }

    private fun googleRank(name: String) = when {
        name.contains("Chirp3-HD") -> 50
        name.contains("Chirp-HD") || name.contains("Chirp") -> 40
        name.contains("Studio") -> 30
        name.contains("Neural2") -> 20
        name.contains("Wavenet") -> 10
        else -> 0
    }

    // ------------------------------------------------------------------ synthesis

    /** Returns (pcm, sampleRate). `rate` 1 = normal speed, `pitch` 1 = natural pitch. */
    suspend fun synthesize(cfg: CloudConfig, text: String, lang: String, voiceId: String, rate: Float, pitch: Float): Pair<FloatArray, Int> =
        withContext(Dispatchers.IO) {
            when (cfg.engine) {
                CloudEngine.ELEVENLABS -> {
                    val settings = JSONObject().put("stability", 0.45).put("similarity_boost", 0.8).put("style", 0.15)
                        .put("use_speaker_boost", true).put("speed", rate.coerceIn(0.7f, 1.2f).toDouble())
                    val body = JSONObject().put("text", text).put("model_id", cfg.model).put("voice_settings", settings)
                    if (cfg.model != "eleven_multilingual_v2" && cfg.model != "eleven_v3") body.put("language_code", lang)
                    val bytes = http("https://api.elevenlabs.io/v1/text-to-speech/${enc(voiceId)}?output_format=pcm_24000", "POST",
                        mapOf("xi-api-key" to cfg.key, "Content-Type" to "application/json", "Accept" to "audio/pcm"), body.toString())
                    pcm16(bytes) to 24000
                }
                CloudEngine.GOOGLE -> {
                    val audio = JSONObject().put("audioEncoding", "LINEAR16").put("sampleRateHertz", 24000)
                        .put("speakingRate", rate.coerceIn(0.5f, 2f).toDouble())
                    // Chirp voices reject the pitch parameter.
                    if (!voiceId.contains("Chirp") && pitch != 1f) audio.put("pitch", ((pitch - 1f) * 12f).coerceIn(-20f, 20f).toDouble())
                    val lc = voiceId.split("-").take(2).joinToString("-")
                    val body = JSONObject().put("input", JSONObject().put("text", text))
                        .put("voice", JSONObject().put("languageCode", lc).put("name", voiceId)).put("audioConfig", audio)
                    val o = JSONObject(String(http("https://texttospeech.googleapis.com/v1/text:synthesize?key=${enc(cfg.key)}", "POST",
                        mapOf("Content-Type" to "application/json"), body.toString())))
                    val wav = Base64.decode(o.getString("audioContent"), Base64.DEFAULT)
                    pcm16(wav, if (wav.size > 44 && String(wav, 0, 4) == "RIFF") 44 else 0) to 24000
                }
                CloudEngine.AZURE -> {
                    val lc = voiceId.split("-").take(2).joinToString("-")
                    val pct = ((rate - 1f) * 100).toInt()
                    val pitchPct = ((pitch - 1f) * 50).toInt()
                    val ssml = "<speak version='1.0' xml:lang='$lc'><voice name='$voiceId'>" +
                        "<prosody rate='${if (pct >= 0) "+" else ""}$pct%' pitch='${if (pitchPct >= 0) "+" else ""}$pitchPct%'>${xml(text)}</prosody></voice></speak>"
                    val wav = http("https://${cfg.region}.tts.speech.microsoft.com/cognitiveservices/v1", "POST", mapOf(
                        "Ocp-Apim-Subscription-Key" to cfg.key, "Content-Type" to "application/ssml+xml",
                        "X-Microsoft-OutputFormat" to "riff-24khz-16bit-mono-pcm"), ssml)
                    pcm16(wav, if (wav.size > 44 && String(wav, 0, 4) == "RIFF") 44 else 0) to 24000
                }
                CloudEngine.DEVICE -> throw CloudException("device engine")
            }
        }

    private fun xml(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("'", "&apos;").replace("\"", "&quot;")

    /** Plays PCM through the speaker (Settings "test" button). */
    suspend fun play(pcm: FloatArray, rate: Int) = withContext(Dispatchers.IO) {
        val shorts = ShortArray(pcm.size) { (pcm[it].coerceIn(-1f, 1f) * 32767).toInt().toShort() }
        val track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(max(shorts.size * 2, 4096)).build()
        try {
            track.write(shorts, 0, shorts.size)
            track.play()
            Thread.sleep(shorts.size * 1000L / rate + 300)
        } finally {
            track.release()
        }
    }
}

/**
 * Voice-over from an online service. Different comedy characters get different voices of the same language.
 * If the service fails (no internet, quota, wrong key) the line falls back to the phone's own voice,
 * so a render never breaks; [lastError] tells the UI why.
 */
class CloudSpeech(context: Context, private val cfg: CloudConfig, private val fallback: VoiceProvider?, private val cartoon: Boolean) : VoiceProvider {
    private val cacheDir = File(context.cacheDir, CACHE).apply { mkdirs() }
    private val lists = HashMap<String, List<CloudVoice>>()
    var lastError: String? = null
        private set
    private var offline = false

    companion object {
        const val CACHE = "cloud-voice-cache"
    }

    private suspend fun voicesFor(lang: String): List<String> {
        val chosen = cfg.voices[lang].orEmpty()
        val list = lists.getOrPut(lang) { runCatching { CloudApi.voices(cfg, lang) }.getOrElse { lastError = it.message; emptyList() } }
        val ids = list.map { it.id }
        return if (chosen.isNotBlank()) listOf(chosen) + ids.filter { it != chosen } else ids
    }

    override suspend fun speak(text: String, spec: VoiceSpec): FloatArray? {
        if (text.isBlank()) return null
        if (!cfg.ready || offline) return fallback?.speak(text, spec)
        return try {
            val ids = voicesFor(spec.lang)
            if (ids.isEmpty()) throw CloudException(lastError ?: "no voices")
            val voice = ids[spec.slot % ids.size]
            // Characters already differ by voice; keep a light pitch touch only in cartoon mode.
            val pitch = if (cartoon) spec.pitch.coerceIn(0.7f, 1.5f) else 1f
            val rate = spec.rate.coerceIn(0.7f, 1.3f)
            val key = MessageDigest.getInstance("SHA-1").digest("${cfg.engine.id}|${cfg.model}|$voice|$text|$pitch|$rate".toByteArray())
                .joinToString("") { "%02x".format(it) }.take(24)
            val cached = File(cacheDir, "$key.pcm")
            if (cached.exists() && cached.length() > 0) return PcmFile.read(cached)
            val (raw, sr) = CloudApi.synthesize(cfg, text, spec.lang, voice, rate, pitch)
            val pcm = Wav.trim(Wav.resample(raw, sr))
            if (pcm.isEmpty()) throw CloudException("empty audio")
            Wav.fade(pcm)
            PcmFile.write(cached, pcm)
            pcm
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            lastError = e.message
            // Network down: stop trying for the rest of this render.
            if (e is java.io.IOException) offline = true
            fallback?.speak(text, spec)
        }
    }
}

/** Raw little-endian float files used by the voice caches. */
object PcmFile {
    fun write(f: File, x: FloatArray) {
        val bb = ByteBuffer.allocate(x.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        bb.asFloatBuffer().put(x)
        f.writeBytes(bb.array())
    }

    fun read(f: File): FloatArray {
        val fb = ByteBuffer.wrap(f.readBytes()).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
        return FloatArray(fb.remaining()).also { fb.get(it) }
    }
}
