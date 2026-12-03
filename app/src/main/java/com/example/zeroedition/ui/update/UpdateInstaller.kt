package com.example.zeroedition.ui.update

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import java.io.File

fun updateInstallIntent(context: Context, path: String): Intent {
    val file = File(path).canonicalFile
    val directory = File(context.cacheDir, "updates").canonicalFile
    require(file.parentFile == directory && file.extension == "apk" && file.isFile) { "La descarga ya no está disponible. Vuelve a descargarla" }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
    return Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData = ClipData.newRawUri("Actualización de Zero Edition", uri) }
}

@Composable fun rememberUpdateInstaller(onError: (String, Boolean) -> Unit): (String) -> Unit {
    val context = LocalContext.current
    val reportError by rememberUpdatedState(onError)
    var pendingPath by rememberSaveable { mutableStateOf<String?>(null) }
    fun launch(path: String) {
        try { context.startActivity(updateInstallIntent(context, path)) }
        catch (error: Exception) { reportError(error.message ?: "No se pudo abrir el instalador de Android", error is IllegalArgumentException) }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val path = pendingPath
        pendingPath = null
        if (path != null && context.packageManager.canRequestPackageInstalls()) launch(path)
        else if (path != null) reportError("Para instalar la actualización, permite que Zero Edition instale aplicaciones y pulsa Instalar de nuevo", false)
    }
    return { path ->
        if (context.packageManager.canRequestPackageInstalls()) launch(path)
        else {
            pendingPath = path
            try { permission.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))) }
            catch (_: Exception) { pendingPath = null; reportError("No se pudo abrir el permiso de instalación de Android", false) }
        }
    }
}
