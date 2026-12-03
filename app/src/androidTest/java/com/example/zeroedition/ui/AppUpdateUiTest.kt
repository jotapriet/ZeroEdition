package com.example.zeroedition.ui

import android.content.Intent
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.example.zeroedition.domain.model.*
import com.example.zeroedition.domain.repository.AppUpdates
import com.example.zeroedition.ui.model.AppUpdateViewModel
import com.example.zeroedition.ui.theme.EditionTheme
import com.example.zeroedition.ui.update.*
import com.example.zeroedition.data.update.ApkVerifier
import kotlinx.coroutines.awaitCancellation
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.security.MessageDigest

class AppUpdateUiTest {
    @get:Rule val compose = createComposeRule()
    @Test fun newerVersionShowsChangesAndDownloadRequiresExplicitConfirmation() {
        var downloads = 0
        val release = AppUpdate("1.2.0", 3, "- Compartir desde Edición\n- Mejoras en lectura", "https://github.com/jotapriet/ZeroEdition/releases/download/v1.2.0/ZeroEdition.apk", 100, "a".repeat(64), "https://github.com/jotapriet/ZeroEdition/releases/tag/v1.2.0")
        val vm = AppUpdateViewModel(object : AppUpdates {
            override suspend fun latest() = release
            override suspend fun download(update: AppUpdate, onProgress: (Int) -> Unit): String {
                downloads++; onProgress(42); awaitCancellation()
            }
        }, InstalledApp(2, "1.1.0"))
        compose.setContent {
            LaunchedEffect(vm) { vm.foreground() }
            val state by vm.state.collectAsState()
            EditionTheme(UserSettings(dynamicColor = false)) {
                AppUpdateSettings(state, { vm.check() }, vm::show)
                if (state.showDialog) AppUpdateDialog(state, vm)
            }
        }
        compose.onNodeWithText("Actualización disponible").assertIsDisplayed()
        compose.onNodeWithText("Últimos cambios").assertIsDisplayed()
        compose.onNodeWithText(release.notes).assertIsDisplayed()
        assertEquals(0, downloads)
        compose.onNodeWithText("Más tarde").performClick()
        compose.onNodeWithText("Actualizar aplicación").assertIsDisplayed()
        compose.onNodeWithText("Ver cambios y actualizar").performClick()
        compose.onNodeWithText("Actualizar", useUnmergedTree = true).performClick()
        compose.onNodeWithText("Descargando… 42 %").assertIsDisplayed()
        assertEquals(1, downloads)
        compose.onNodeWithText("Cancelar descarga").performClick()
        assertEquals("Descarga cancelada", vm.state.value.message)
        compose.onNodeWithText("Actualizar", useUnmergedTree = true).assertIsDisplayed()
    }
    @Test fun installerExposesOnlyUpdateCacheViaReadOnlyContentUri() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(context.cacheDir, "updates").apply { mkdirs() }
        val apk = File(directory, "intent-test.apk").apply { writeText("test fixture") }
        val outside = File(context.cacheDir, "outside.apk").apply { writeText("outside") }
        try {
            val intent = updateInstallIntent(context, apk.path)
            assertEquals(Intent.ACTION_VIEW, intent.action)
            assertEquals("content", intent.data!!.scheme)
            assertEquals("${context.packageName}.updates", intent.data!!.authority)
            assertEquals("application/vnd.android.package-archive", intent.type)
            assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
            assertFalse(intent.flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION != 0)
            assertThrows(IllegalArgumentException::class.java) { updateInstallIntent(context, outside.path) }
        } finally { apk.delete(); outside.delete() }
    }
    @Test fun apkVerifierRejectsIncompleteOrTamperedDownload() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val installedApk = File(context.applicationInfo.sourceDir)
        val update = AppUpdate("future", 99, "", "", installedApk.length(), "0".repeat(64), "")
        assertThrows(IllegalArgumentException::class.java) { ApkVerifier(context).verify(installedApk, update) }
        assertThrows(IllegalArgumentException::class.java) { ApkVerifier(context).verify(installedApk, update.copy(size = 1)) }
    }
    @Test fun apkVerifierReadsActualApkVersionAndRejectsSameVersion() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val apk = File(context.applicationInfo.sourceDir)
        val digest = MessageDigest.getInstance("SHA-256")
        apk.inputStream().use { input -> val buffer = ByteArray(8192); while (true) {
            val count = input.read(buffer); if (count < 0) break; digest.update(buffer, 0, count)
        } }
        val update = AppUpdate("future", null, "", "", apk.length(), digest.digest().joinToString("") { "%02x".format(it) }, "")
        val error = assertThrows(IllegalArgumentException::class.java) { ApkVerifier(context).verify(apk, update) }
        assertTrue(error.message!!.contains("no es más reciente"))
    }
}
