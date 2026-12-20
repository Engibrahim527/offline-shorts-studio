package com.offlineshorts.studio.render

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

enum class Phase { QUEUED, VOICE, ENCODING, DONE, FAILED, CANCELLED }

data class RenderJob(val projectId: String, val phase: Phase, val progress: Float = 0f, val error: String? = null) {
    val active get() = phase == Phase.QUEUED || phase == Phase.VOICE || phase == Phase.ENCODING
}

/** The render jobs of this app session; the UI observes [jobs], the service does the work. */
object RenderQueue {
    private val _jobs = MutableStateFlow<Map<String, RenderJob>>(emptyMap())
    val jobs: StateFlow<Map<String, RenderJob>> = _jobs

    fun enqueue(context: Context, projectId: String) {
        if (_jobs.value[projectId]?.active == true) return
        set(RenderJob(projectId, Phase.QUEUED))
        val i = Intent(context, RenderService::class.java).setAction(RenderService.ACTION_RENDER).putExtra(RenderService.EXTRA_ID, projectId)
        ContextCompat.startForegroundService(context, i)
    }

    fun cancel(context: Context, projectId: String) {
        val i = Intent(context, RenderService::class.java).setAction(RenderService.ACTION_CANCEL).putExtra(RenderService.EXTRA_ID, projectId)
        context.startService(i)
    }

    fun clear(projectId: String) = _jobs.update { it - projectId }

    internal fun set(job: RenderJob) = _jobs.update { it + (job.projectId to job) }

    internal fun next(): String? = _jobs.value.values.firstOrNull { it.phase == Phase.QUEUED }?.projectId
}
