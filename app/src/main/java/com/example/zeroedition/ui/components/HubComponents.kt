package com.example.zeroedition.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import coil.compose.AsyncImage
import com.example.zeroedition.domain.model.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@Composable fun EmptyState(title: String, body: String, action: String? = null, onAction: () -> Unit = {}) {
    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(Icons.AutoMirrored.Outlined.Article, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary)
        Text(title, style = MaterialTheme.typography.titleLarge, fontFamily = FontFamily.Serif, textAlign = TextAlign.Center)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (action != null) OutlinedButton(onClick = onAction) { Text(action) }
    }
}
@Composable fun TopicChips(topics: List<TopicOption>, selected: String?, firstLabel: String = "Todos", onSelect: (String?) -> Unit) {
    LazyRow(Modifier.testTag("topic-filters"), contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item { FilterChip(selected = selected == null, onClick = { onSelect(null) }, label = { Text(firstLabel) }) }
        items(topics, key = { it.id }) { topic ->
            FilterChip(selected = selected == topic.id, onClick = { onSelect(topic.id) }, label = { Text(topic.name) })
        }
    }
}
fun relativeTime(at: Long?, now: Long): String {
    if (at == null) return "Sin actualizar"
    val minutes = ((now - at).coerceAtLeast(0) / 60000)
    return when { minutes < 1 -> "ahora"; minutes < 60 -> "hace $minutes min"
        minutes < 1440 -> "hace ${minutes / 60} h"; else -> "hace ${minutes / 1440} días" }
}
@Composable fun rememberVisibleTime(): Long {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val now by produceState(System.currentTimeMillis(), lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) { value = System.currentTimeMillis(); delay(60000) }
        }
    }
    return now
}
@Composable fun ArticleImage(url: String?, modifier: Modifier = Modifier) {
    var failed by remember(url) { mutableStateOf(false) }
    if (url != null && !failed) AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop,
        modifier = modifier.clip(RoundedCornerShape(12.dp)), onError = { failed = true })
}
@Composable fun ArticleCard(card: NewsCard, now: Long, saving: Boolean, onOpen: () -> Unit,
    onSave: () -> Unit, onRead: () -> Unit, onMute: () -> Unit, onShare: () -> Unit, onHide: (() -> Unit)? = null,
    onCoverage: (() -> Unit)? = null) {
    var menuExpanded by remember(card.id) { mutableStateOf(false) }
    OutlinedCard(onClick = onOpen, modifier = Modifier.fillMaxWidth().testTag("article-${card.id}"), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(card.sourceName, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${card.language} · ${relativeTime(card.publishedAt, now)}", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(card.title, fontFamily = FontFamily.Serif, fontSize = 22.sp, lineHeight = 28.sp,
                        fontWeight = if (card.isRead) FontWeight.Normal else FontWeight.SemiBold,
                        color = if (card.isRead) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                    if (card.summary.isNotBlank()) Text(card.summary, style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                ArticleImage(card.imageUrl, Modifier.size(88.dp))
            }
            if (card.relatedSourceCount > 1) Surface(color = MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(6.dp)) {
                Text("En ${card.relatedSourceCount} medios", Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelSmall)
            }
            if (onCoverage != null && card.coverageCount > 1) TextButton(onClick = onCoverage) {
                Icon(Icons.AutoMirrored.Outlined.LibraryBooks, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
                Text(if (card.relatedSourceCount > 1) "Ver cobertura de otros medios" else "Ver versiones de esta noticia")
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onSave, enabled = !saving) {
                    if (saving) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    else Icon(if (card.isSaved) Icons.Outlined.BookmarkAdded else Icons.Outlined.BookmarkBorder, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp)); Text(if (saving) "Guardando…" else if (card.isSaved) "Guardado" else "Guardar")
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onRead) {
                    Icon(if (card.isRead) Icons.Outlined.MarkEmailRead else Icons.Outlined.MarkEmailUnread,
                        if (card.isRead) "Marcar como no leída" else "Marcar como leída")
                }
                if (onHide != null) IconButton(onClick = onHide) { Icon(Icons.Outlined.VisibilityOff,
                    if (card.coverageCount > 1) "Ocultar esta versión" else "Ocultar noticia") }
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(Icons.Outlined.MoreVert, "Más opciones de la noticia")
                    }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        DropdownMenuItem(text = { Text("Compartir noticia") },
                            leadingIcon = { Icon(Icons.Outlined.Share, null) },
                            onClick = { menuExpanded = false; onShare() })
                        DropdownMenuItem(text = { Text("Silenciar medio") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Outlined.VolumeOff, null) },
                            onClick = { menuExpanded = false; onMute() })
                    }
                }
            }
        }
    }
}
