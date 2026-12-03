package com.example.zeroedition.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.zeroedition.ui.components.*
import com.example.zeroedition.ui.model.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun HiddenNewsScreen(vm: HiddenNewsViewModel, hub: HubViewModel, onBack: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    val restoring by hub.restoring.collectAsStateWithLifecycle()
    val now = rememberVisibleTime()
    Scaffold(topBar = { TopAppBar(title = { Text("Noticias ocultas", fontFamily = FontFamily.Serif) },
        navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Volver a Ajustes") } }) }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item { Text("Restaura una noticia para permitir que vuelva a aparecer en Edición. Se respetan tus filtros y las fuentes que tienes activas.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            when (val current = state) {
                HiddenNewsState.Loading -> item { NewsSkeletons() }
                is HiddenNewsState.Error -> item { EmptyState("No se pudieron cargar las noticias ocultas", current.message, "Reintentar", vm::retry) }
                is HiddenNewsState.Ready -> {
                    if (current.articles.isEmpty()) item { EmptyState("No tienes noticias ocultas",
                        "Las noticias que ocultes desde Edición aparecerán aquí para que puedas recuperarlas.") }
                    items(current.articles, key = { "${it.key.sourceId.length}:${it.key.sourceId}${it.key.identityKey}" }) { article ->
                        OutlinedCard(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("${article.sourceName} · ${relativeTime(article.hiddenAt, now)}", style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary)
                                Text(article.title, fontFamily = FontFamily.Serif, style = MaterialTheme.typography.titleLarge)
                                if (!article.canRestoreImmediately) Text("Esta noticia antigua ya no tiene una copia local. Al restaurarla podrá entrar de nuevo cuando la publique su fuente.",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                TextButton(onClick = { hub.restoreHidden(article.key) }, enabled = article.key !in restoring) {
                                    if (article.key in restoring) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                    else Icon(Icons.Outlined.Visibility, null, Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp)); Text(if (article.key in restoring) "Restaurando…" else "Restaurar")
                                }
                            }
                        }
                    }
                    if (vm.canLoadMore(current.articles.size)) item {
                        OutlinedButton(onClick = vm::loadMore, modifier = Modifier.fillMaxWidth()) { Text("Cargar más noticias ocultas") }
                    }
                }
            }
        }
    }
}
