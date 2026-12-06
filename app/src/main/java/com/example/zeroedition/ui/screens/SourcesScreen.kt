package com.example.zeroedition.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.zeroedition.domain.model.*
import com.example.zeroedition.ui.components.*
import com.example.zeroedition.ui.model.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun SourcesScreen(data: HubState.Ready, hub: HubViewModel) {
    var blocked by rememberSaveable { mutableStateOf(false) }
    var topic by rememberSaveable { mutableStateOf<String?>(null) }
    var language by rememberSaveable { mutableStateOf<String?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var creatingTopic by rememberSaveable { mutableStateOf(false) }
    var topicBaseline by rememberSaveable { mutableIntStateOf(0) }
    val topicState by hub.addingTopic.collectAsStateWithLifecycle()
    val openTopic = { hub.dismissTopicError(); topicBaseline = topicState.completed; creatingTopic = true }
    LaunchedEffect(creatingTopic, topicState.completed) {
        if (creatingTopic && topicState.completed > topicBaseline) creatingTopic = false
    }
    var addBaseline by rememberSaveable { mutableIntStateOf(0) }
    val addState by hub.adding.collectAsStateWithLifecycle()
    LaunchedEffect(adding, addState.completed) { if (adding && addState.completed > addBaseline) adding = false }
    val filtered = data.sources.filter { it.blocked == blocked && (topic == null || it.topics.any { t -> t.id == topic }) && (language == null || language == it.language) }
    Scaffold(topBar = { TopAppBar(title = { Text("Fuentes", fontFamily = FontFamily.Serif, style = MaterialTheme.typography.headlineMedium) },
        actions = { IconButton(onClick = { hub.dismissAddError(); addBaseline = addState.completed; adding = true }) { Icon(Icons.Outlined.Add, "Añadir fuente RSS") } }) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !blocked, onClick = { blocked = false }, label = { Text("Tus fuentes") })
                FilterChip(selected = blocked, onClick = { blocked = true }, label = { Text("Silenciados") })
            }
            TextButton(onClick = openTopic, modifier = Modifier.padding(horizontal = 12.dp)) {
                Icon(Icons.Outlined.Add, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp)); Text("Crear tema personalizado")
            }
            TopicChips(data.topics, topic) { topic = it }
            androidx.compose.foundation.lazy.LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { FilterChip(selected = language == null, onClick = { language = null }, label = { Text("Todos los idiomas") }) }
                items(data.sources.map { it.language }.distinct().sorted()) { code ->
                    FilterChip(selected = language == code, onClick = { language = code }, label = { Text(code) })
                }
            }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (filtered.isEmpty()) item { EmptyState(if (blocked) "Sin medios silenciados" else "Sin fuentes para estos filtros",
                    if (blocked) "Aquí podrás volver a activar los medios que silencies." else "Prueba otro idioma o tema, o añade tu propia fuente RSS.") }
                items(filtered, key = { it.id }) { source ->
                    OutlinedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(source.name, style = MaterialTheme.typography.titleMedium)
                                    Text("${source.language} · ${source.topics.joinToString { it.name }}", style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (!blocked) Switch(checked = source.enabled, onCheckedChange = { hub.setEnabled(source, it) },
                                    modifier = Modifier.semantics { contentDescription = "Activar ${source.name}" })
                            }
                            if (source.lastError != null) Text("Último intento: ${source.lastError}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            TextButton(onClick = { hub.block(source.publisherKey, !blocked) }) {
                                Icon(if (blocked) Icons.AutoMirrored.Outlined.VolumeUp else Icons.AutoMirrored.Outlined.VolumeOff, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp)); Text(if (blocked) "Desbloquear medio" else "Silenciar medio")
                            }
                        }
                    }
                }
            }
        }
    }
    if (adding) AddFeedDialog(data.topics, addState, onDismiss = { if (!addState.running) adding = false },
        onAdd = hub::addFeed, onCreateTopic = openTopic)
    if (creatingTopic) AddTopicDialog(topicState,
        onDismiss = { if (!topicState.running) creatingTopic = false }, onAdd = hub::addTopic)
}
@Composable private fun AddTopicDialog(state: AddFeedState, onDismiss: () -> Unit, onAdd: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Crear tema personalizado") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Elige un nombre y después añade tus fuentes RSS a este tema.")
            OutlinedTextField(value = name, onValueChange = { name = it.take(60) },
                label = { Text("Nombre del tema") }, singleLine = true, enabled = !state.running)
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }, confirmButton = { TextButton(onClick = { onAdd(name) }, enabled = name.isNotBlank() && !state.running) {
        Text(if (state.running) "Creando…" else "Crear tema")
    } }, dismissButton = { TextButton(onClick = onDismiss, enabled = !state.running) { Text("Cancelar") } })
}
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun AddFeedDialog(topics: List<TopicOption>, state: AddFeedState, onDismiss: () -> Unit,
    onAdd: (String, String, Set<String>) -> Unit, onCreateTopic: () -> Unit) {
    var url by rememberSaveable { mutableStateOf("") }
    var language by rememberSaveable { mutableStateOf("ES") }
    var selected by rememberSaveable { mutableStateOf(listOf<String>()) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Añadir fuente RSS") }, text = {
        androidx.compose.foundation.lazy.LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { Text("Pega una URL RSS o Atom. Comprobaremos el feed y detectaremos su nombre.") }
            item { OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("URL HTTPS del feed") },
                singleLine = true, enabled = !state.running, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)) }
            item { OutlinedTextField(value = language, onValueChange = { language = it.uppercase().filter(Char::isLetter).take(3) },
                label = { Text("Idioma · ES, EN, JA…") }, singleLine = true, enabled = !state.running) }
            item { Text("Temas", style = MaterialTheme.typography.titleSmall) }
            item { TextButton(onClick = onCreateTopic, enabled = !state.running) { Text("Crear tema personalizado") } }
            item { FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                topics.forEach { topic -> FilterChip(selected = topic.id in selected, enabled = !state.running,
                    onClick = { selected = toggle(selected, topic.id) }, label = { Text(topic.name) }) }
            } }
            state.error?.let { error -> item { Text(error, color = MaterialTheme.colorScheme.error) } }
            if (state.running) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        }
    }, confirmButton = { TextButton(onClick = { onAdd(url.trim(), language, selected.toSet()) },
        enabled = !state.running && url.isNotBlank() && language.length in 2..3 && selected.isNotEmpty()) { Text(if (state.running) "Validando…" else "Validar y añadir") } },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !state.running) { Text("Cancelar") } })
}
