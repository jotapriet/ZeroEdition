package com.example.zeroedition.ui.screens

import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import com.example.zeroedition.domain.model.*
import com.example.zeroedition.ui.model.*
import com.example.zeroedition.ui.update.AppUpdateSettings

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable fun SettingsScreen(data: HubState.Ready, hub: HubViewModel, updateState: AppUpdateState,
    onCheckUpdates: () -> Unit, onShowUpdate: () -> Unit, onHiddenNews: () -> Unit) {
    val settings = data.preferences.settings
    var scale by remember(settings.readerFontScale) { mutableFloatStateOf(settings.readerFontScale) }
    Scaffold(topBar = { TopAppBar(title = { Text("Ajustes", fontFamily = FontFamily.Serif, style = MaterialTheme.typography.headlineMedium) }) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Text("Una edición a tu medida", style = MaterialTheme.typography.titleLarge)
            AppUpdateSettings(updateState, onCheckUpdates, onShowUpdate)
            OutlinedButton(onClick = onHiddenNews, modifier = Modifier.fillMaxWidth()) { Text("Noticias ocultas") }
            Text("Idiomas de lectura", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (data.sources.map { it.language } + settings.languages).distinct().sorted().forEach { code ->
                    FilterChip(selected = code in settings.languages, onClick = { hub.updateSettings {
                        val next = if (code in it.languages) it.languages - code else it.languages + code
                        if (next.isEmpty()) it else it.copy(languages = next)
                    } }, label = { Text(languageLabel(code)) })
                }
            }
            Text("Temas de interés", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                data.topics.forEach { topic -> FilterChip(selected = topic.id in settings.topicIds,
                    onClick = { hub.updateSettings {
                        val next = if (topic.id in it.topicIds) it.topicIds - topic.id else it.topicIds + topic.id
                        if (next.isEmpty()) it else it.copy(topicIds = next)
                    } }, label = { Text(topic.name) }) }
            }
            HorizontalDivider()
            Text("Actualizar al abrir", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RefreshInterval.entries.forEach { interval -> FilterChip(selected = interval == settings.refreshInterval,
                    onClick = { hub.updateSettings { it.copy(refreshInterval = interval) } }, label = { Text("Cada ${interval.hours} h") }) }
            }
            Text("Las fuentes se consultan al abrir la app o cuando tú lo pides. No se descargan noticias con la app cerrada.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            HorizontalDivider()
            Text("Apariencia", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.entries.forEach { mode -> FilterChip(selected = mode == settings.theme,
                    onClick = { hub.updateSettings { it.copy(theme = mode) } }, label = { Text(when(mode) { ThemeMode.SYSTEM -> "Sistema"; ThemeMode.LIGHT -> "Claro"; ThemeMode.DARK -> "Oscuro" }) }) }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text("Colores del dispositivo"); Text(if (Build.VERSION.SDK_INT >= 31) "Adapta la app a tu fondo de pantalla" else "Disponible desde Android 12",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                Switch(checked = settings.dynamicColor, enabled = Build.VERSION.SDK_INT >= 31,
                    modifier = Modifier.semantics { contentDescription = "Usar colores del dispositivo" },
                    onCheckedChange = { value -> hub.updateSettings { it.copy(dynamicColor = value) } })
            }
            Text("Tamaño de lectura · ${(scale * 100).toInt()} %", style = MaterialTheme.typography.titleMedium)
            Slider(value = scale, onValueChange = { scale = it }, valueRange = 0.8f..1.6f, steps = 7,
                onValueChangeFinished = { val value = scale; hub.updateSettings { it.copy(readerFontScale = value) } })
            Text("Las historias merecen su tiempo.", fontFamily = FontFamily.Serif, fontSize = (19 * scale).sp)
            HorizontalDivider()
            Text("Solo en tu dispositivo", style = MaterialTheme.typography.titleMedium)
            Text("Tus fuentes, preferencias y artículos guardados se almacenan aquí. No necesitas una cuenta. El contenido guardado se puede leer sin conexión.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(20.dp))
        }
    }
}
