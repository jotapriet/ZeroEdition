package com.example.zeroedition.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.example.zeroedition.domain.model.*

@OptIn(ExperimentalLayoutApi::class)
@Composable fun OnboardingScreen(topics: List<TopicOption>, languages: List<String>, busy: Boolean,
    onComplete: (UserSettings) -> Unit) {
    var selectedLanguages by rememberSaveable { mutableStateOf(listOf("ES")) }
    var selectedTopics by rememberSaveable { mutableStateOf(listOf("general", "technology")) }
    var hours by rememberSaveable { mutableIntStateOf(3) }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Text("ZERO EDITION", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Text("Tu mundo.\nTu edición.", style = MaterialTheme.typography.displaySmall, fontFamily = FontFamily.Serif)
            Text("Elige qué quieres leer. Sin cuentas, sin ruido y con tus noticias siempre a mano.",
                style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("01 · Idiomas", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                languages.forEach { language -> FilterChip(selected = language in selectedLanguages,
                    onClick = { selectedLanguages = toggle(selectedLanguages, language) }, label = { Text(languageLabel(language)) }) }
            }
            Text("02 · Tus intereses", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                topics.forEach { topic -> FilterChip(selected = topic.id in selectedTopics,
                    onClick = { selectedTopics = toggle(selectedTopics, topic.id) }, label = { Text(topic.name) }) }
            }
            Text("03 · Actualizar al abrir", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RefreshInterval.entries.forEach { interval -> FilterChip(selected = hours == interval.hours.toInt(),
                    onClick = { hours = interval.hours.toInt() }, label = { Text("Cada ${interval.hours} h") }) }
            }
            Text("Solo se comprobarán las fuentes cuando abras la app o actualices manualmente. Guarda artículos para leerlos sin conexión.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = { onComplete(UserSettings(languages = selectedLanguages.toSet(),
                topicIds = selectedTopics.toSet(), refreshInterval = RefreshInterval.entries.first { it.hours.toInt() == hours })) },
                enabled = !busy && selectedLanguages.isNotEmpty() && selectedTopics.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
                Text(if (busy) "Preparando tu edición…" else "Crear mi edición")
                Spacer(Modifier.width(10.dp)); Icon(Icons.AutoMirrored.Outlined.ArrowForward, null)
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
internal fun toggle(items: List<String>, value: String): List<String> = if (value in items) items - value else items + value
internal fun languageLabel(code: String): String = when(code) { "ES" -> "Español · ES"; "EN" -> "English · EN"; "JA" -> "日本語 · JA"; else -> code }
