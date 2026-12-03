package com.example.zeroedition

import com.example.zeroedition.data.update.GitHubReleaseParser
import com.example.zeroedition.data.update.ApkIdentity
import com.example.zeroedition.data.update.requireCompatibleUpdate
import com.example.zeroedition.domain.model.*
import com.example.zeroedition.domain.repository.AppUpdates
import com.example.zeroedition.ui.model.AppUpdateViewModel
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AppUpdateTest {
    @get:Rule val main = MainDispatcherRule()
    private val current = InstalledApp(2, "1.1.0")
    private val release = AppUpdate("1.2.0", 3, "- Nuevas mejoras", "https://github.com/jotapriet/ZeroEdition/releases/download/v1.2.0/ZeroEdition.apk", 10, "a".repeat(64), "https://github.com/jotapriet/ZeroEdition/releases/tag/v1.2.0")
    private class Updates(var next: AppUpdate? = null) : AppUpdates {
        var fail = false
        var checks = 0
        var downloads = 0
        var wait = false
        var cancelled = false
        override suspend fun latest(): AppUpdate? {
            checks++
            if (fail) error("Sin conexión")
            if (wait) awaitCancellation()
            return next
        }
        override suspend fun download(update: AppUpdate, onProgress: (Int) -> Unit): String {
            downloads++
            onProgress(40)
            try { if (wait) awaitCancellation() } finally { cancelled = true }
            return "/private/verified.apk"
        }
    }
    @Test fun versionCodeIsAuthoritativeAndLegacyTagsAreComparedNumerically() {
        assertTrue(release.isNewerThan(current))
        assertFalse(release.copy(versionName = "99.0", versionCode = 1).isNewerThan(current))
        assertFalse(release.copy(versionCode = 2).isNewerThan(current))
        assertFalse(release.copy(versionCode = null, versionName = "1.0.0").isNewerThan(InstalledApp(1, "1.0")))
        assertTrue(release.copy(versionCode = null, versionName = "v1.10.0").isNewerThan(InstalledApp(1, "1.9.9")))
    }
    @Test fun startupIsSilentUnlessANewerApkExistsAndNeverDownloadsAutomatically() = runTest(main.dispatcher) {
        val source = Updates(release)
        val vm = AppUpdateViewModel(source, current)
        val foreground = backgroundScope.launch { vm.foreground() }
        runCurrent()
        assertTrue(vm.state.value.showDialog)
        assertEquals(release.notes, vm.state.value.available!!.notes)
        assertEquals(0, source.downloads)
        vm.dismiss(); assertFalse(vm.state.value.showDialog)
        vm.show(); assertTrue(vm.state.value.showDialog)
        foreground.cancelAndJoin()
        val second = backgroundScope.launch { vm.foreground() }; runCurrent()
        assertEquals(1, source.checks)
        second.cancelAndJoin()
    }
    @Test fun offlineStartupHasNoErrorOrDialogButManualRetryReportsFailure() = runTest(main.dispatcher) {
        val source = Updates().apply { fail = true }
        val vm = AppUpdateViewModel(source, current)
        val foreground = backgroundScope.launch { vm.foreground() }; runCurrent()
        assertFalse(vm.state.value.showDialog)
        assertNull(vm.state.value.error)
        assertNull(vm.state.value.message)
        vm.check(); runCurrent()
        assertNotNull(vm.state.value.error)
        foreground.cancelAndJoin()
    }
    @Test fun equalOrOlderReleaseDoesNotPromptAndManualCheckConfirmsLatest() = runTest(main.dispatcher) {
        val source = Updates(release.copy(versionCode = 1))
        val vm = AppUpdateViewModel(source, current)
        val foreground = backgroundScope.launch { vm.foreground() }; runCurrent()
        assertNull(vm.state.value.available)
        assertNull(vm.state.value.message)
        vm.check(); runCurrent()
        assertEquals("Ya tienes la última versión disponible", vm.state.value.message)
        foreground.cancelAndJoin()
    }
    @Test fun downloadRequiresAnActionAndCancelsWhenActivityStops() = runTest(main.dispatcher) {
        val source = Updates(release)
        val vm = AppUpdateViewModel(source, current)
        val foreground = backgroundScope.launch { vm.foreground() }; runCurrent()
        source.wait = true
        vm.download(); runCurrent()
        assertEquals(1, source.downloads)
        assertEquals(40, vm.state.value.progress)
        assertTrue(vm.state.value.downloading)
        foreground.cancelAndJoin()
        assertTrue(source.cancelled)
        assertFalse(vm.state.value.downloading)
        assertNull(vm.state.value.readyPath)
    }
    @Test fun onlySuccessfulVerifiedDownloadBecomesInstallable() = runTest(main.dispatcher) {
        val source = Updates(release)
        val vm = AppUpdateViewModel(source, current)
        val foreground = backgroundScope.launch { vm.foreground() }; runCurrent()
        vm.download(); runCurrent()
        assertEquals("/private/verified.apk", vm.state.value.readyPath)
        assertEquals(100, vm.state.value.progress)
        vm.installationError("Permiso pendiente", false)
        assertNotNull(vm.state.value.readyPath)
        vm.installationError("La caché ya no existe", true)
        assertNull(vm.state.value.readyPath)
        foreground.cancelAndJoin()
    }
    private fun metadata(extra: String = "", url: String = release.apkUrl) = """{"tag_name":"v1.2.0","body":"- Mejoras de lectura","draft":false,"assets":[{"name":"ZeroEdition.apk","size":10,"digest":"sha256:${"a".repeat(64)}","browser_download_url":"$url"}]$extra}"""
    @Test fun parsesNotesAndRealApkVersionFromManifest() {
        val manifest = """{"packageName":"com.example.zeroedition","assetName":"ZeroEdition.apk","versionName":"1.2.0","versionCode":3,"sha256":"${"a".repeat(64)}"}"""
        val parsed = GitHubReleaseParser.parse(GitHubReleaseParser.parseRelease(metadata()), manifest)!!
        assertEquals(3L, parsed.versionCode)
        assertEquals("- Mejoras de lectura", parsed.notes)
        assertEquals(release.apkUrl, parsed.apkUrl)
    }
    @Test fun rejectsForeignApkUrlAndMismatchedDigest() {
        assertThrows(IllegalArgumentException::class.java) {
            GitHubReleaseParser.parse(GitHubReleaseParser.parseRelease(metadata(url = "https://example.com/ZeroEdition.apk")))
        }
        val manifest = """{"packageName":"com.example.zeroedition","assetName":"ZeroEdition.apk","versionName":"1.2.0","versionCode":3,"sha256":"${"b".repeat(64)}"}"""
        assertThrows(IllegalArgumentException::class.java) { GitHubReleaseParser.parse(GitHubReleaseParser.parseRelease(metadata()), manifest) }
    }
    @Test fun ignoresDraftsAndPrereleasesAndReleasesWithoutApk() {
        assertNull(GitHubReleaseParser.parse(GitHubReleaseParser.parseRelease(metadata().replace("\"draft\":false", "\"draft\":true"))))
        assertNull(GitHubReleaseParser.parse(GitHubReleaseParser.parseRelease(metadata(extra = ",\"prerelease\":true"))))
        assertNull(GitHubReleaseParser.parse(GitHubReleaseParser.parseRelease("""{"assets":[]}""")))
    }
    @Test fun apkIdentityRejectsDowngradeForeignPackageAndDebugReleaseSignatureMismatch() {
        val installed = ApkIdentity("com.example.zeroedition", 2, "1.1.0", 29, setOf("release-key"), setOf("release-key"), false)
        val valid = installed.copy(code = 3, name = "1.2.0")
        requireCompatibleUpdate(installed, valid, release, 29)
        listOf(valid.copy(code = 2), valid.copy(packageName = "another.app"), valid.copy(minSdk = 35),
            valid.copy(signers = setOf("debug-key"), history = setOf("debug-key"))).forEach { invalid ->
            assertThrows(IllegalArgumentException::class.java) { requireCompatibleUpdate(installed, invalid, release, 29) }
        }
        requireCompatibleUpdate(installed, valid.copy(signers = setOf("rotated-key"), history = setOf("release-key", "rotated-key")), release, 29)
    }
}
