package com.offlineshorts.studio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.offlineshorts.studio.data.Project
import com.offlineshorts.studio.engine.VideoKind
import com.offlineshorts.studio.render.RenderQueue

@Composable
fun HomeScreen(vm: StudioViewModel, onKind: (VideoKind) -> Unit, onOpen: (Project) -> Unit) {
    val s = LocalStrings.current
    val projects by vm.projects.collectAsStateWithLifecycle()
    val jobs by RenderQueue.jobs.collectAsStateWithLifecycle()
    LaunchedEffect(jobs) { vm.refresh() }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var update by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<com.offlineshorts.studio.data.Updates.Latest?>(null) }
    LaunchedEffect(Unit) { update = com.offlineshorts.studio.data.Updates.check() }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Column(Modifier.padding(top = 24.dp, bottom = 8.dp)) {
                Text(s.appName, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Black)
                Text(s.tagline, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        update?.let { u ->
            item {
                Card(
                    onClick = {
                        runCatching {
                            ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(u.apk))
                                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(s.updateTitle(u.version), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(s.updateText, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        items(VideoKind.entries) { k -> KindCard(k, s) { onKind(k) } }
        item { SectionTitle(s.recent) }
        if (projects.isEmpty()) item { Text(s.noProjects, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(projects.take(5), key = { it.id }) { p -> ProjectRow(p, vm.store.thumb(p.id), jobs[p.id]) { onOpen(p) } }
    }
}

@Composable
private fun KindCard(k: VideoKind, s: Strings, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = kindColor(k).copy(alpha = 0.14f)),
    ) {
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(56.dp).clip(CircleShape).background(kindColor(k)), contentAlignment = Alignment.Center) {
                Icon(kindIcon(k), null, tint = MaterialTheme.colorScheme.background, modifier = Modifier.size(32.dp))
            }
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(s.kindName(k), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(s.kindDesc(k), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = kindColor(k))
        }
    }
}

@Composable
fun LibraryScreen(vm: StudioViewModel, onOpen: (Project) -> Unit) {
    val s = LocalStrings.current
    val projects by vm.projects.collectAsStateWithLifecycle()
    val jobs by RenderQueue.jobs.collectAsStateWithLifecycle()
    LaunchedEffect(jobs) { vm.refresh() }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var update by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<com.offlineshorts.studio.data.Updates.Latest?>(null) }
    LaunchedEffect(Unit) { update = com.offlineshorts.studio.data.Updates.check() }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text(s.tabLibrary, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black, modifier = Modifier.padding(top = 24.dp, bottom = 8.dp))
        }
        if (projects.isEmpty()) item { Text(s.noProjects, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(projects, key = { it.id }) { p -> ProjectRow(p, vm.store.thumb(p.id), jobs[p.id]) { onOpen(p) } }
    }
}
