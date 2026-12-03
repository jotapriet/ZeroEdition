package com.example.zeroedition.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.zeroedition.ui.components.*
import com.example.zeroedition.ui.model.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun CoverageScreen(vm: CoverageViewModel, onBack: () -> Unit, onOpen: (String) -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    val now = rememberVisibleTime()
    Scaffold(topBar = { TopAppBar(title = { Text("Cobertura", fontFamily = FontFamily.Serif) },
        navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Volver a Edición") } }) }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding).testTag("coverage-articles"), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item { Text("Compara cómo cuentan esta noticia las fuentes que tienes activas. Aquí también aparecen las versiones que ya has leído.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            when (val current = state) {
                NewsListState.Loading -> item { NewsSkeletons() }
                is NewsListState.Error -> item { EmptyState("No se pudo cargar la cobertura", current.message, "Reintentar", vm::retry) }
                is NewsListState.Ready -> {
                    if (current.articles.isEmpty()) item { EmptyState("Sin cobertura disponible",
                        "Las versiones de esta noticia ya no están disponibles para tus fuentes y filtros actuales.", "Volver a Edición", onBack) }
                    items(current.articles, key = { it.id }) { article ->
                        OutlinedCard(onClick = { onOpen(article.id) }, modifier = Modifier.fillMaxWidth().testTag("coverage-${article.id}")) {
                            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("${article.sourceName} · ${article.language} · ${relativeTime(article.publishedAt, now)}",
                                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                Text(article.title, fontFamily = FontFamily.Serif, style = MaterialTheme.typography.titleLarge)
                                if (article.summary.isNotBlank()) Text(article.summary, maxLines = 3, style = MaterialTheme.typography.bodyMedium)
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text(if (article.isRead) "Leída" else "Sin leer", style = MaterialTheme.typography.labelMedium)
                                    if (article.isSaved) Text("Guardada", style = MaterialTheme.typography.labelMedium)
                                }
                                TextButton(onClick = { onOpen(article.id) }) { Text("Leer esta versión") }
                            }
                        }
                    }
                }
            }
        }
    }
}
