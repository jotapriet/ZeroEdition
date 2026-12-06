package com.example.zeroedition.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.unit.dp
import com.example.zeroedition.domain.model.NewsCard
import com.example.zeroedition.ui.model.*
import kotlinx.coroutines.delay

@Composable fun NewsPanel(panel: ListPanel, now: Long, saving: Set<String> = emptySet(),
    warning: String? = null, refreshing: Boolean = false, savedMode: Boolean = false,
    onEmptyAction: (EmptyAction) -> Unit, onRetry: () -> Unit, onSources: () -> Unit,
    onOpen: (NewsCard) -> Unit, onSave: (NewsCard) -> Unit, onRead: (NewsCard) -> Unit,
    onMute: (NewsCard) -> Unit, onShare: (NewsCard) -> Unit, onLoadMore: (() -> Unit)? = null,
    listState: LazyListState = rememberLazyListState(), onHide: ((NewsCard) -> Unit)? = null,
    onCoverage: ((NewsCard) -> Unit)? = null) {
    var warningDismissed by rememberSaveable(warning, refreshing) { mutableStateOf(false) }
    val showWarning = warning != null && panel is ListPanel.Content && !refreshing && !warningDismissed
    val accessibility = LocalAccessibilityManager.current
    LaunchedEffect(showWarning, warning, accessibility) {
        if (showWarning) {
            val timeout = accessibility?.calculateRecommendedTimeoutMillis(
                originalTimeoutMillis = 8_000L, containsIcons = true,
                containsText = true, containsControls = true) ?: 8_000L
            delay(timeout)
            warningDismissed = true
        }
    }
    Column(Modifier.fillMaxSize()) {
        if (showWarning) Box(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            RecoveryBanner("Algunas fuentes no se han actualizado", warning!!,
                "Reintentar actualización", onRetry, "Ver fuentes", onSources,
                onDismiss = { warningDismissed = true })
        }
        LazyColumn(Modifier.fillMaxWidth().weight(1f).testTag(if (savedMode) "saved-articles" else "edition-articles"), state = listState, contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        when (panel) {
            ListPanel.Loading -> item { NewsSkeletons() }
            is ListPanel.Failed -> item {
                EmptyState(if (savedMode) "No se pudo abrir tu biblioteca" else "No se pudo preparar la edición",
                    panel.message, "Reintentar", onRetry)
                if (!savedMode) TextButton(onClick = onSources, modifier = Modifier.fillMaxWidth()) { Text("Revisar fuentes") }
            }
            is ListPanel.Empty -> item { EmptyState(panel.title, panel.body, panel.label) { onEmptyAction(panel.action) } }
            is ListPanel.Content -> {
                items(panel.articles, key = { it.id }) { card -> ArticleCard(card, now, card.id in saving,
                    { onOpen(card) }, { onSave(card) }, { onRead(card) }, { onMute(card) }, { onShare(card) },
                    if (!savedMode && onHide != null) ({ onHide(card) }) else null,
                    if (!savedMode && onCoverage != null && card.coverageCount > 1) ({ onCoverage(card) }) else null) }
                if (onLoadMore != null) item { OutlinedButton(onClick = onLoadMore, modifier = Modifier.fillMaxWidth()) { Text("Cargar más noticias") } }
            }
        }
        }
    }
}
