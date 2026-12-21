package com.offlineshorts.studio.render

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.offlineshorts.studio.MainActivity
import com.offlineshorts.studio.R
import com.offlineshorts.studio.StudioApp
import com.offlineshorts.studio.audio.AndroidSpeech
import com.offlineshorts.studio.audio.CloudEngine
import com.offlineshorts.studio.audio.CloudSpeech
import com.offlineshorts.studio.audio.AudioDecoder
import com.offlineshorts.studio.audio.VoiceoverEngine
import com.offlineshorts.studio.engine.EngineOptions
import com.offlineshorts.studio.engine.Engines
import com.offlineshorts.studio.video.FrameRenderer
import com.offlineshorts.studio.video.Mp4Encoder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Foreground service that renders queued projects one after another, fully offline:
 * offline TTS → engine → H.264/AAC MP4 + thumbnail. Keeps working when the app is in the background.
 */
class RenderService : Service() {
    companion object {
        const val ACTION_RENDER = "render"
        const val ACTION_CANCEL = "cancel"
        const val EXTRA_ID = "id"
        private const val CHANNEL = "render"
        private const val NOTIF_ID = 42
        private const val DONE_ID = 43
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var worker: Job? = null
    private var currentId: String? = null
    private var currentJob: Job? = null
    private var speech: AndroidSpeech? = null
    /** Set when the online voice failed and the phone voice was used instead. */
    private var voiceWarning: String? = null
    private var wake: PowerManager.WakeLock? = null
    private val app get() = application as StudioApp

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, app.strings().renderChannel, NotificationManager.IMPORTANCE_LOW))
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val id = intent?.getStringExtra(EXTRA_ID)
        when (intent?.action) {
            ACTION_CANCEL -> {
                if (id != null) {
                    if (id == currentId) currentJob?.cancel()
                    else if (RenderQueue.jobs.value[id]?.phase == Phase.QUEUED) RenderQueue.set(RenderJob(id, Phase.CANCELLED))
                }
                if (worker?.isActive != true) stopSelf()
            }
            else -> {
                startInForeground(notification(app.strings().rendering, 0f, true))
                if (worker?.isActive != true) worker = scope.launch { loop() }
            }
        }
        return START_NOT_STICKY
    }

    private fun startInForeground(n: Notification) {
        val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
        ServiceCompat.startForeground(this, NOTIF_ID, n, type)
    }

    private suspend fun loop() {
        wake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "shorts:render").apply { acquire(60 * 60 * 1000L) }
        try {
            while (true) {
                val id = RenderQueue.next() ?: break
                currentId = id
                val job = scope.launch { renderOne(id) }
                currentJob = job
                job.join()
                if (job.isCancelled && RenderQueue.jobs.value[id]?.phase?.let { it != Phase.DONE && it != Phase.FAILED } == true) {
                    RenderQueue.set(RenderJob(id, Phase.CANCELLED))
                }
            }
        } finally {
            currentId = null
            runCatching { wake?.release() }
            speech?.shutdown()
            speech = null
            withContext(Dispatchers.Main) {
                ServiceCompat.stopForeground(this@RenderService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    private suspend fun renderOne(id: String) {
        val store = app.store
        val s = app.settings.state.value
        val p = store.get(id) ?: run { RenderQueue.set(RenderJob(id, Phase.FAILED, error = "Project not found")); return }
        try {
            RenderQueue.set(RenderJob(id, Phase.VOICE, 0f))
            update(p.title, 0f, true)
            val json = p.json()
            if (s.handle.isNotBlank() && !json.has("handle")) json.put("handle", s.handle)
            val imported = if (store.hasVoiceover(id)) AudioDecoder.decode(store.voiceover(id)) else null
            val device = if (p.voice && imported == null) (speech ?: AndroidSpeech(this, s.preferredVoices(), s.cartoon).also { speech = it }) else null
            val cloud = if (device != null && s.engine != CloudEngine.DEVICE) CloudSpeech(this, app.settings.cloudConfig(s), device, s.cartoon) else null
            val base = Engines.prepare(p.kind, json, EngineOptions(p.lang, p.voice && imported == null), cloud ?: device)
            val voiced = if (imported != null && imported.isNotEmpty()) VoiceoverEngine(base, imported) else base
            val engine = com.offlineshorts.studio.video.LookEngine.wrap(voiced, com.offlineshorts.studio.video.Look.of(p.look))
            voiceWarning = cloud?.lastError?.let { app.strings().cloudFellBack(it) }
            RenderQueue.set(RenderJob(id, Phase.ENCODING, 0f))
            var last = -1
            Mp4Encoder.encode(engine, store.video(id), s.quality) { f ->
                RenderQueue.set(RenderJob(id, Phase.ENCODING, f))
                val pct = (f * 100).toInt()
                if (pct != last) {
                    last = pct
                    update(p.title, f, false)
                }
            }
            val thumb = FrameRenderer(engine, 360, 640).render(engine.duration * 0.4)
            store.thumb(id).outputStream().use { thumb.compress(Bitmap.CompressFormat.JPEG, 88, it) }
            store.save(store.get(id)!!.copy(duration = engine.duration, renderedAt = System.currentTimeMillis()))
            RenderQueue.set(RenderJob(id, Phase.DONE, 1f, error = voiceWarning))
            notifyDone(id, p.title)
        } catch (e: CancellationException) {
            RenderQueue.set(RenderJob(id, Phase.CANCELLED))
            throw e
        } catch (e: Throwable) {
            RenderQueue.set(RenderJob(id, Phase.FAILED, error = e.message ?: e.javaClass.simpleName))
        }
    }

    private fun openApp(id: String?): PendingIntent {
        val i = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if (id != null) i.putExtra(MainActivity.EXTRA_OPEN, id)
        return PendingIntent.getActivity(this, id?.hashCode() ?: 0, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun notification(title: String, progress: Float, indeterminate: Boolean): Notification =
        NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_render)
            .setContentTitle(title)
            .setContentText(app.strings().rendering)
            .setProgress(100, (progress * 100).toInt(), indeterminate)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openApp(currentId))
            .build()

    private fun update(title: String, f: Float, indeterminate: Boolean) {
        runCatching { getSystemService(NotificationManager::class.java).notify(NOTIF_ID, notification(title, f, indeterminate)) }
    }

    private fun notifyDone(id: String, title: String) {
        val n = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_render)
            .setContentTitle(app.strings().videoReady)
            .setContentText(voiceWarning?.let { "$title · $it" } ?: title)
            .setStyle(NotificationCompat.BigTextStyle().bigText(voiceWarning?.let { "$title\n$it" } ?: title))
            .setAutoCancel(true)
            .setContentIntent(openApp(id))
            .build()
        runCatching { getSystemService(NotificationManager::class.java).notify(DONE_ID, n) }
    }

    override fun onDestroy() {
        scope.cancel()
        runCatching { wake?.takeIf { it.isHeld }?.release() }
        speech?.shutdown()
        super.onDestroy()
    }
}
