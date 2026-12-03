package com.example.zeroedition.ui.update

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.zeroedition.ui.model.AppUpdateState
import com.example.zeroedition.ui.model.AppUpdateViewModel

@Composable fun AppUpdateSettings(state: AppUpdateState, onCheck: () -> Unit, onShow: () -> Unit) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Actualizar aplicación", style = MaterialTheme.typography.titleMedium)
            Text("Versión instalada: ${state.installed.versionName}", style = MaterialTheme.typography.bodyMedium)
            Text("Comprueba la última APK publicada en GitHub. Las descargas solo empiezan cuando tú lo pides.", style = MaterialTheme.typography.bodySmall)
            state.available?.let {
                Text("Versión ${it.versionName} disponible", color = MaterialTheme.colorScheme.primary)
                Button(onClick = onShow) { Text(if (state.downloading) "Ver descarga" else if (state.readyPath != null) "Instalar actualización" else "Ver cambios y actualizar") }
            }
            OutlinedButton(onClick = onCheck, enabled = !state.checking && !state.downloading) {
                if (state.checking) { CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp); Spacer(Modifier.width(8.dp)) }
                Text(if (state.checking) "Comprobando…" else "Buscar actualizaciones")
            }
            state.message?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

@Composable fun AppUpdateDialog(state: AppUpdateState, vm: AppUpdateViewModel) {
    val release = state.available ?: return
    val install = rememberUpdateInstaller(vm::installationError)
    val scroll = rememberScrollState()
    LaunchedEffect(state.downloading, state.readyPath, state.error) {
        if (state.downloading || state.readyPath != null || state.error != null) scroll.scrollTo(0)
    }
    AlertDialog(onDismissRequest = vm::dismiss,
        title = { Text("Actualización disponible") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("Zero Edition ${release.versionName}", style = MaterialTheme.typography.titleMedium)
                Text("Tu versión: ${state.installed.versionName} · Descarga: ${String.format(java.util.Locale.ROOT, "%.1f", release.size / 1048576.0)} MB")
                if (state.downloading) {
                    LinearProgressIndicator(progress = { state.progress / 100f }, modifier = Modifier.fillMaxWidth())
                    Text(if (state.progress == 100) "Verificando la APK…" else "Descargando… ${state.progress} %")
                }
                if (state.readyPath != null) Text("Descarga verificada. Android te pedirá confirmar la instalación; puede solicitar permiso para instalar desde Zero Edition.")
                state.message?.let { Text(it) }
                state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Text("Últimos cambios", style = MaterialTheme.typography.titleSmall)
                Text(release.notes.ifBlank { "El autor no ha añadido una lista de cambios para esta versión." }
                    .replace(Regex("(?m)^#{1,6}\\s+"), "").replace("**", ""))
            }
        },
        confirmButton = {
            if (state.downloading) TextButton(onClick = vm::cancelDownload) { Text("Cancelar descarga") }
            else Button(onClick = { state.readyPath?.let(install) ?: vm.download() }) {
                Text(if (state.readyPath != null) "Instalar actualización" else "Actualizar")
            }
        },
        dismissButton = { TextButton(onClick = vm::dismiss) { Text("Más tarde") } })
}
