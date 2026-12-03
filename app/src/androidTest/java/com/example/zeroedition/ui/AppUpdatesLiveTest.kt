package com.example.zeroedition.ui

import androidx.test.platform.app.InstrumentationRegistry
import com.example.zeroedition.data.update.*
import com.example.zeroedition.domain.model.isNewerThan
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** Opt-in diagnostics against the real public GitHub release; never runs in offline suites. */
class AppUpdatesLiveTest {
    @Test fun productionClientReadsGithubAndVerifiesDownloadedApkBeforeRejectingOldVersion() = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("liveUpdates") == "1")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val verifier = ApkVerifier(context)
        val updates = GitHubAppUpdates(context, UpdateTransport(), verifier)
        val release = requireNotNull(updates.latest())
        assertTrue(release.apkUrl.startsWith("https://github.com/jotapriet/ZeroEdition/releases/download/"))
        assertEquals(64, release.sha256.length)
        println("GitHub release version: ${release.versionName}")
        if (!release.isNewerThan(verifier.installed())) {
            try { updates.download(release) {}; fail("Same or older APK must never be installable") }
            catch (error: IllegalArgumentException) { assertTrue(error.message!!.contains("no es más reciente")) }
            assertFalse(File(context.cacheDir, "updates").listFiles().orEmpty().any { it.extension in setOf("apk", "part") })
        }
    }
}
