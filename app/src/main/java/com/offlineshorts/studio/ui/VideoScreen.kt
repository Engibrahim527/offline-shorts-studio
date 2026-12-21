package com.offlineshorts.studio.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.offlineshorts.studio.data.Project
import com.offlineshorts.studio.gen.Catalog
import com.offlineshorts.studio.render.Phase
import com.offlineshorts.studio.render.RenderQueue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.rememberCoroutineScope
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VideoScreen(vm: StudioViewModel, id: String, onBack: () -> Unit, onEdit: () -> Unit) {
    val s = LocalStrings.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val jobs by RenderQueue.jobs.collectAsStateWithLifecycle()
    val job = jobs[id]
    var p by remember { mutableStateOf(vm.project(id)) }
    LaunchedEffect(job?.phase) { p = vm.project(id); vm.refresh() }
    val project = p ?: run { LaunchedEffect(Unit) { onBack() }; return }
    val file = vm.store.video(id)
    val ready = job?.active != true && file.exists() && project.renderedAt > 0
    var askDelete by remember { mutableStateOf(false) }

    val legacyWrite = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) scope.launch { saveToGallery(ctx, file, project, s) }
    }

    if (askDelete) AlertDialog(
        onDismissRequest = { askDelete = false },
        text = { Text(s.deleteAsk) },
        confirmButton = { TextButton(onClick = { vm.delete(id); askDelete = false; onBack() }) { Text(s.delete) } },
        dismissButton = { TextButton(onClick = { askDelete = false }) { Text(s.cancel) } },
    )

    Column(Modifier.fillMaxSize()) {
        BackBar(project.title, onBack) {
            IconButton(onClick = { askDelete = true }) { Icon(Icons.Filled.Delete, s.delete) }
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (job?.active == true) {
                Text(phaseText(job) ?: "", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.secondary)
                if (job.phase == Phase.ENCODING) LinearProgressIndicator(progress = { job.progress }, Modifier.fillMaxWidth())
                else LinearProgressIndicator(Modifier.fillMaxWidth())
                PreviewPlayer(project.kind, project.script, project.lang, Modifier.fillMaxWidth(0.7f).align(Alignment.CenterHorizontally), com.offlineshorts.studio.video.Look.of(project.look))
                OutlinedButton(onClick = { RenderQueue.cancel(ctx, id) }) { Icon(Icons.Filled.Stop, null); Text(" " + s.stop) }
            } else {
                if (job?.phase == Phase.FAILED) Text("${s.failed}: ${job.error}", color = MaterialTheme.colorScheme.error)
                if (job?.phase == Phase.DONE && job.error != null) Text(job.error, color = MaterialTheme.colorScheme.tertiary, style = MaterialTheme.typography.bodySmall)
                if (ready) {
                    Box(Modifier.fillMaxWidth(0.78f).aspectRatio(9f / 16f).align(Alignment.CenterHorizontally)) {
                        AndroidView(
                            factory = { c ->
                                VideoView(c).apply {
                                    val mc = MediaController(c)
                                    mc.setAnchorView(this)
                                    setMediaController(mc)
                                    setOnPreparedListener { it.isLooping = true; start() }
                                }
                            },
                            update = { v -> if (v.tag != project.renderedAt) { v.tag = project.renderedAt; v.setVideoPath(file.path) } },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Text("${"%.1f".format(project.duration)} ${s.seconds} · ${file.length() / 1024} KB", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { share(ctx, file, Catalog.postCaption(project.kind, project.title, project.lang)) }) { Icon(Icons.Filled.Share, null); Text(" " + s.share) }
                        FilledTonalButton(onClick = {
                            if (Build.VERSION.SDK_INT < 29 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                                legacyWrite.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                            } else scope.launch { saveToGallery(ctx, file, project, s) }
                        }) { Icon(Icons.Filled.Download, null); Text(" " + s.saveGallery) }
                        OutlinedButton(onClick = {
                            val cm = ctx.getSystemService(ClipboardManager::class.java)
                            cm.setPrimaryClip(ClipData.newPlainText("caption", Catalog.postCaption(project.kind, project.title, project.lang)))
                            Toast.makeText(ctx, s.copied, Toast.LENGTH_SHORT).show()
                        }) { Icon(Icons.Filled.ContentCopy, null); Text(" " + s.copyCaption) }
                    }
                } else Text(s.notRendered, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onEdit) { Icon(Icons.Filled.Edit, null); Text(" " + s.edit) }
                    OutlinedButton(onClick = { vm.render(id) }) { Icon(Icons.Filled.Refresh, null); Text(" " + if (ready) s.rerender else s.render) }
                }
            }
        }
    }
}

private fun share(ctx: Context, file: File, caption: String) {
    val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
    val i = Intent(Intent.ACTION_SEND).setType("video/mp4").putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_TEXT, caption)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    ctx.startActivity(Intent.createChooser(i, null))
}

/** Copies the MP4 into the shared gallery (Movies/ShortsStudio). */
private suspend fun saveToGallery(ctx: Context, file: File, p: Project, s: Strings) {
    val ok = withContext(Dispatchers.IO) {
        runCatching {
            val name = "shorts_" + p.title.replace(Regex("[^\\p{L}\\p{N}]+"), "_").take(40) + "_" + System.currentTimeMillis() / 1000 + ".mp4"
            if (Build.VERSION.SDK_INT >= 29) {
                val cv = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, name)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/ShortsStudio")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
                val cr = ctx.contentResolver
                val uri: Uri = cr.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, cv)!!
                cr.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
                cv.clear()
                cv.put(MediaStore.Video.Media.IS_PENDING, 0)
                cr.update(uri, cv, null, null)
            } else {
                @Suppress("DEPRECATION")
                val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "ShortsStudio").apply { mkdirs() }
                val dst = File(dir, name)
                file.copyTo(dst, overwrite = true)
                android.media.MediaScannerConnection.scanFile(ctx, arrayOf(dst.path), arrayOf("video/mp4"), null)
            }
        }.isSuccess
    }
    Toast.makeText(ctx, if (ok) s.saved else s.failed, Toast.LENGTH_LONG).show()
}
