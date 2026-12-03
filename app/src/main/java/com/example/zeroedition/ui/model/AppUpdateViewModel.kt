package com.example.zeroedition.ui.model

import androidx.lifecycle.ViewModel
import com.example.zeroedition.domain.model.*
import com.example.zeroedition.domain.repository.AppUpdates
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class AppUpdateState(val installed: InstalledApp, val available: AppUpdate? = null,
    val checking: Boolean = false, val downloading: Boolean = false, val progress: Int = 0,
    val readyPath: String? = null, val message: String? = null, val error: String? = null, val showDialog: Boolean = false)

class AppUpdateViewModel(private val updates: AppUpdates, installed: InstalledApp) : ViewModel() {
    private val mutableState = MutableStateFlow(AppUpdateState(installed))
    val state = mutableState.asStateFlow()
    private var foregroundScope: CoroutineScope? = null
    private var work: Job? = null
    private var startupChecked = false
    private var manualCheck = false

    /** Activity STARTED owns all work; no timers, jobs, service or background download. */
    suspend fun foreground(): Unit = coroutineScope {
        foregroundScope = this
        if (!startupChecked) check(manual = false)
        try { awaitCancellation() } finally { foregroundScope = null }
    }

    fun check(manual: Boolean = true) {
        if (state.value.downloading) return
        if (state.value.checking) { if (manual) manualCheck = true; return }
        val scope = foregroundScope ?: return
        manualCheck = manual
        mutableState.update { it.copy(checking = true, message = null, error = null) }
        work = scope.launch {
            try {
                val latest = updates.latest()?.takeIf { it.isNewerThan(state.value.installed) }
                startupChecked = true
                mutableState.update { it.copy(available = latest, readyPath = null,
                    showDialog = latest != null, message = if (manualCheck && latest == null) "Ya tienes la última versión disponible" else null) }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) {
                startupChecked = true
                if (manualCheck) mutableState.update { it.copy(error = "No se pudo comprobar la actualización. ${error.message ?: "Comprueba tu conexión e inténtalo de nuevo"}") }
            } finally { mutableState.update { it.copy(checking = false) } }
        }
    }

    fun show() { mutableState.update { it.copy(showDialog = it.available != null) } }
    fun dismiss() { mutableState.update { it.copy(showDialog = false) } }
    fun download() {
        if (state.value.checking || state.value.downloading) return
        val update = state.value.available ?: return
        val scope = foregroundScope ?: return
        mutableState.update { it.copy(downloading = true, progress = 0, readyPath = null, error = null, message = null, showDialog = true) }
        work = scope.launch {
            try {
                val path = updates.download(update) { progress -> mutableState.update { it.copy(progress = progress) } }
                mutableState.update { it.copy(readyPath = path, progress = 100) }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) { mutableState.update { it.copy(error = "No se pudo preparar la actualización. ${error.message ?: "Inténtalo de nuevo"}") } }
            finally { mutableState.update { it.copy(downloading = false) } }
        }
    }
    fun cancelDownload() {
        if (state.value.downloading) { work?.cancel(); mutableState.update { it.copy(message = "Descarga cancelada") } }
    }
    fun installationError(message: String, discardDownload: Boolean) {
        mutableState.update { it.copy(error = message, readyPath = if (discardDownload) null else it.readyPath) }
    }
}
