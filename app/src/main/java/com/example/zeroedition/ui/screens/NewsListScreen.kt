package com.example.zeroedition.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.zeroedition.domain.model.*
import com.example.zeroedition.ui.components.*
import com.example.zeroedition.ui.model.*
import com.example.zeroedition.ui.share.shareArticle

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun NewsListScreen(savedMode: Boolean, vm: NewsListViewModel, hub: HubViewModel, data: HubState.Ready,
    onOpen: (String) -> Unit, onSources: () -> Unit, onEdition: () -> Unit,
    listState: LazyListState = rememberLazyListState(), scrollToTop: Boolean = false,
    onScrolledToTop: () -> Unit = {}, onCoverage: (String, String?) -> Unit = { _, _ -> }) {
    LaunchedEffect(scrollToTop, listState) {
        if (scrollToTop) {
            listState.scrollToItem(0)
            onScrolledToTop()
        }
    }
    val list by vm.state.collectAsStateWithLifecycle()
    val topic by vm.topic.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val refreshing by hub.refresh.collectAsStateWithLifecycle()
    val saving by hub.saving.collectAsStateWithLifecycle()
    val now = rememberVisibleTime()
    val androidContext = LocalContext.current
    val settings = data.preferences.settings
    val topics = data.topics
    val selectedTopic = topic?.takeIf { id -> topics.any { it.id == id } }
    val activeSources = data.sources.filter { source -> source.enabled && !source.blocked && source.language in settings.languages &&
        source.topics.any { if (selectedTopic != null) it.id == selectedTopic else settings.topicIds.isEmpty() || it.id in settings.topicIds } }
    val failedCount = activeSources.count { it.lastError != null }
    val refreshError = refreshing.lastResult?.errors?.takeIf { it.isNotEmpty() }?.joinToString(" · ")
    val context = ListContext(savedMode, refreshing.running, activeSources.isNotEmpty(),
        if (savedMode) query.isNotBlank() || selectedTopic != null else settings.hideRead || selectedTopic != null, failedCount, refreshError)
    val panel = presentList(list, context)
    val warning = if (refreshError != null) "$refreshError. Tus noticias anteriores siguen disponibles."
        else if (failedCount > 0) "$failedCount fuentes pendientes. Mostramos las noticias disponibles en tu dispositivo." else null
    val retry = { vm.retry(); if (!savedMode) hub.refresh() }
    val onEmpty: (EmptyAction) -> Unit = { action -> when(action) {
        EmptyAction.SOURCES -> onSources()
        EmptyAction.EDITION -> onEdition()
        EmptyAction.REFRESH -> hub.refresh()
        EmptyAction.CLEAR_FILTERS -> {
            vm.chooseTopic(null); vm.search("")
            if (!savedMode) hub.updateSettings { it.copy(hideRead = false) }
        }
    } }
    val render: @Composable () -> Unit = {
        NewsPanel(panel, now, saving, if (savedMode) null else warning, refreshing.running, savedMode,
            onEmpty, retry, onSources, { onOpen(it.id) }, hub::save, hub::setRead,
            { hub.block(it.publisherKey, true) }, { shareArticle(androidContext, it.title, it.url, hub::notify) },
            if (panel is ListPanel.Content && vm.canLoadMore(panel.articles.size)) vm::loadMore else null,
            listState = listState, onHide = hub::hide, onCoverage = { onCoverage(it.id, selectedTopic) })
    }
    Scaffold(topBar = { TopAppBar(title = {
        Column { Text(if (savedMode) "Guardados" else "Edición", style = MaterialTheme.typography.headlineMedium, fontFamily = FontFamily.Serif)
            Text(if (savedMode) "Tu biblioteca sin conexión" else data.preferences.lastRefreshSuccessAt?.let { "Actualizado ${relativeTime(it, now)}" } ?: "Tu primera edición te espera",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }, actions = { if (!savedMode) {
        IconButton(onClick = hub::refresh, enabled = !refreshing.running) { Icon(Icons.Outlined.Refresh, "Actualizar noticias") }
        IconButton(onClick = hub::markAllRead) { Icon(Icons.Outlined.DoneAll, "Marcar todo como leído") }
    } }) }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (savedMode) OutlinedTextField(value = query, onValueChange = vm::search, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                singleLine = true, label = { Text("Buscar en guardados") }, leadingIcon = { Icon(Icons.Outlined.Search, null) },
                trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { vm.search("") }) { Icon(Icons.Outlined.Close, "Borrar búsqueda") } })
            TopicChips(topics, selectedTopic, firstLabel = if (!savedMode && settings.topicIds.isNotEmpty()) "Mis temas" else "Todos", onSelect = vm::chooseTopic)
            if (!savedMode) Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = settings.hideRead, onClick = { hub.updateSettings { it.copy(hideRead = !it.hideRead) } },
                    label = { Text(if (settings.hideRead) "Solo sin leer" else "Mostrar leídas") },
                    leadingIcon = { Icon(Icons.Outlined.FilterList, null, Modifier.size(18.dp)) })
                if (refreshing.running) Text("Actualizando fuentes…", Modifier.padding(top = 16.dp), style = MaterialTheme.typography.labelMedium)
            }
            if (savedMode) render()
            else PullToRefreshBox(isRefreshing = refreshing.running, onRefresh = hub::refresh, modifier = Modifier.weight(1f)) {
                render()
            }
        }
    }
}
