package com.offlineshorts.studio.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.SentimentVerySatisfied
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.offlineshorts.studio.data.Project
import com.offlineshorts.studio.engine.VideoKind
import com.offlineshorts.studio.render.Phase
import com.offlineshorts.studio.render.RenderJob
import java.io.File

fun kindIcon(k: VideoKind): ImageVector = when (k) {
    VideoKind.COMEDY -> Icons.Filled.SentimentVerySatisfied
    VideoKind.MONEY -> Icons.Filled.Savings
    VideoKind.PARKING -> Icons.Filled.DirectionsCar
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackBar(title: String, onBack: () -> Unit, actions: @Composable () -> Unit = {}) {
    TopAppBar(
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null) } },
        actions = { actions() },
    )
}

@Composable
fun Thumb(file: File, stamp: Long, kind: VideoKind, modifier: Modifier = Modifier) {
    val bmp = remember(file.path, stamp) { if (file.exists()) runCatching { BitmapFactory.decodeFile(file.path)?.asImageBitmap() }.getOrNull() else null }
    Box(modifier.clip(RoundedCornerShape(10.dp)).background(kindColor(kind).copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
        if (bmp != null) Image(bmp, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else Icon(kindIcon(kind), null, tint = kindColor(kind), modifier = Modifier.size(30.dp))
    }
}

private fun Modifier.fillMaxSize() = this.then(Modifier.fillMaxWidth())

@Composable
fun phaseText(job: RenderJob?): String? {
    val s = LocalStrings.current
    return when (job?.phase) {
        Phase.QUEUED -> s.phaseQueued
        Phase.VOICE -> s.phaseVoice
        Phase.ENCODING -> "${s.phaseEncoding} ${(job.progress * 100).toInt()}%"
        Phase.FAILED -> s.failed
        Phase.CANCELLED -> s.cancelled
        else -> null
    }
}

@Composable
fun ProjectRow(p: Project, thumb: File, job: RenderJob?, onClick: () -> Unit) {
    val s = LocalStrings.current
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Thumb(thumb, p.renderedAt, p.kind, Modifier.size(width = 54.dp, height = 96.dp))
            Column(Modifier.padding(horizontal = 12.dp).weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(p.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(kindIcon(p.kind), null, tint = kindColor(p.kind), modifier = Modifier.size(16.dp))
                    Text(" " + s.kindName(p.kind) + " · " + (if (p.lang == "ar") "AR" else "EN"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                val ph = phaseText(job)
                when {
                    job?.active == true -> {
                        Text(ph ?: "", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                        LinearProgressIndicator(progress = { job.progress }, modifier = Modifier.fillMaxWidth())
                    }
                    ph != null -> Text(ph, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
                    p.renderedAt > 0 && thumb.exists() -> Text(
                        "▶ ${"%.1f".format(p.duration)} ${s.seconds}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
                    )
                    else -> Text(s.notRendered, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Icon(Icons.Filled.Movie, null, tint = MaterialTheme.colorScheme.outline)
        }
    }
}

/** A labelled dropdown of string options. */
@Composable
fun Picker(label: String, value: String, options: List<String>, name: (String) -> String, modifier: Modifier = Modifier, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box {
            OutlinedButton(onClick = { open = true }) { Text(name(value), maxLines = 1) }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                for (o in options) DropdownMenuItem(text = { Text(name(o)) }, onClick = { open = false; onPick(o) })
            }
        }
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
}

@Composable
fun Spacer8() = androidx.compose.foundation.layout.Spacer(Modifier.width(8.dp))

fun Modifier.clickableNoRipple(onClick: () -> Unit) = this.clickable(onClick = onClick)
