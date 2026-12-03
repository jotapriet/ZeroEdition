package com.example.zeroedition.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.example.zeroedition.domain.model.*
import com.example.zeroedition.ui.components.*
import com.example.zeroedition.ui.model.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun ReaderScreen(vm: ReaderViewModel, hub: HubViewModel, settings: UserSettings, onBack: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val context = LocalContext.current
    LaunchedEffect(vm, lifecycle) { lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { vm.foreground() } }
    var menu by remember { mutableStateOf(false) }
    val article = state.article
    fun openOriginal() {
        if (article == null) return
        try { CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(context, Uri.parse(article.url)) }
        catch (_: ActivityNotFoundException) { hub.notify("No hay un navegador disponible") }
        catch (_: SecurityException) { hub.notify("No se pudo abrir el navegador") }
    }
    Scaffold(topBar = { TopAppBar(title = { Text("Lectura", fontFamily = FontFamily.Serif) },
        navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Volver") } },
        actions = {
            IconButton(onClick = vm::save, enabled = article != null && !state.busy) {
                Icon(if (article?.isSaved == true) Icons.Outlined.BookmarkAdded else Icons.Outlined.BookmarkBorder,
                    if (article?.isSaved == true) "Quitar de guardados" else "Guardar para leer sin conexión")
            }
            IconButton(onClick = {
                if (article != null) try { context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"; putExtra(Intent.EXTRA_TEXT, "${article.title}\n${article.url}")
                }, "Compartir noticia")) } catch (_: ActivityNotFoundException) { hub.notify("No hay aplicaciones para compartir") }
            }, enabled = article != null) { Icon(Icons.Outlined.Share, "Compartir noticia") }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "Más opciones de lectura") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Abrir en navegador original") }, onClick = { menu = false; openOriginal() }, enabled = article != null)
                    DropdownMenuItem(text = { Text(if (article?.isRead == true) "Marcar como no leída" else "Marcar como leída") },
                        onClick = { menu = false; vm.toggleRead() }, enabled = article != null)
                }
            }
        }) }) { padding ->
        if (state.loading && article == null) ReaderSkeleton(Modifier.padding(padding))
        else if (article == null) Box(Modifier.padding(padding)) {
            EmptyState("No se pudo abrir la noticia", state.error ?: "El artículo ya no está disponible en este dispositivo.", "Reintentar", vm::retry)
        } else {
            val paragraphs = remember(article.contentText) { article.contentText.orEmpty().split(Regex("\n\\s*\n")).filter { it.isNotBlank() } }
            LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)) {
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Text("A TU RITMO", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        TextButton(onClick = { hub.updateSettings { it.copy(readerFontScale = (it.readerFontScale - 0.1f).coerceAtLeast(0.8f)) } },
                            enabled = settings.readerFontScale > 0.8f, modifier = Modifier.semantics { contentDescription = "Reducir tamaño de lectura" }) { Text("A−", fontSize = 18.sp) }
                        TextButton(onClick = { hub.updateSettings { it.copy(readerFontScale = (it.readerFontScale + 0.1f).coerceAtMost(1.6f)) } },
                            enabled = settings.readerFontScale < 1.6f, modifier = Modifier.semantics { contentDescription = "Aumentar tamaño de lectura" }) { Text("A+", fontSize = 22.sp) }
                    }
                }
                item { SelectionContainer { Text(article.extractedTitle ?: article.title, fontFamily = FontFamily.Serif,
                    style = MaterialTheme.typography.headlineLarge, lineHeight = 38.sp) } }
                article.author?.let { author -> item { Text(author, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
                item {
                    OutlinedButton(onClick = { openOriginal() }) { Icon(Icons.Outlined.OpenInBrowser, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Abrir original") }
                }
                if (article.status == ExtractionStatus.RSS_FALLBACK) item {
                    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.medium) {
                        Text("Mostramos el resumen de la fuente porque no se pudo extraer el artículo completo. Puedes leerlo en su web original.",
                            Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (state.busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                state.error?.let { error -> item { RecoveryBanner("No se pudo completar la acción", error,
                    "Reintentar acción", vm::retry, enabled = !state.busy) } }
                itemsIndexed(paragraphs) { _, text -> SelectionContainer { Text(text, fontFamily = FontFamily.Serif,
                    fontSize = (19 * settings.readerFontScale).sp, lineHeight = (31 * settings.readerFontScale).sp) } }
                item { HorizontalDivider(); Text(if (article.isSaved) "Guardado en este dispositivo · disponible sin conexión" else "Guarda esta noticia para tenerla siempre a mano.",
                    Modifier.padding(vertical = 20.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }
}
