package com.example.zeroedition

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.example.zeroedition.data.preferences.DataStoreUserPreferences
import com.example.zeroedition.domain.model.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DataStoreUserPreferencesTest {
    @get:Rule val folder = TemporaryFolder()
    @Test fun defaultsAndOnboardingPersistAcrossStoreRecreation() = runTest {
        val file = folder.newFolder().resolve("settings.preferences_pb")
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        val first = DataStoreUserPreferences(PreferenceDataStoreFactory.create(scope = scope, produceFile = { file }))
        assertEquals(UserPreferences(), first.preferences.first())
        first.completeOnboarding(UserSettings(languages = setOf("es", " en "), topicIds = setOf("technology"),
            refreshInterval = RefreshInterval.SIX_HOURS, theme = ThemeMode.DARK, dynamicColor = false, readerFontScale = 1.4f))
        first.recordRefresh(100, true)
        first.recordRefresh(200, false)
        scope.cancel()
        scope.coroutineContext[Job]!!.join()
        val reopened = DataStoreUserPreferences(PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { file }))
        val p = reopened.preferences.first()
        assertTrue(p.onboardingCompleted)
        assertEquals(setOf("ES", "EN"), p.settings.languages)
        assertEquals(setOf("technology"), p.settings.topicIds)
        assertEquals(RefreshInterval.SIX_HOURS, p.settings.refreshInterval)
        assertEquals(ThemeMode.DARK, p.settings.theme)
        assertEquals(1.4f, p.settings.readerFontScale)
        assertFalse(p.settings.dynamicColor)
        assertEquals(200L, p.lastRefreshAttemptAt)
        assertEquals(100L, p.lastRefreshSuccessAt)
    }
    @Test fun fieldUpdatesPreserveMetadataAndLanguageChangeInvalidatesInterval() = runTest {
        val file = folder.newFolder().resolve("settings.preferences_pb")
        val repo = DataStoreUserPreferences(PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { file }))
        repo.completeOnboarding(UserSettings(topicIds = setOf("general")))
        repo.recordRefresh(100, true)
        repo.updateSettings { it.copy(hideRead = true, readerFontScale = 1.2f) }
        assertEquals(100L, repo.preferences.first().lastRefreshAttemptAt)
        repo.updateSettings { it.copy(languages = setOf("EN")) }
        val p = repo.preferences.first()
        assertTrue(p.settings.hideRead)
        assertNull(p.lastRefreshAttemptAt)
        assertEquals(100L, p.lastRefreshSuccessAt)
    }
    @Test fun invalidChangesAreAtomicAndDoNotEraseSettings() = runTest {
        val file = folder.newFolder().resolve("settings.preferences_pb")
        val repo = DataStoreUserPreferences(PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { file }))
        repo.completeOnboarding(UserSettings(topicIds = setOf("general")))
        val before = repo.preferences.first()
        try { repo.updateSettings { it.copy(languages = emptySet()) }; fail("Expected invalid languages") }
        catch (_: IllegalArgumentException) { }
        try { repo.updateSettings { it.copy(readerFontScale = Float.NaN) }; fail("Expected invalid scale") }
        catch (_: IllegalArgumentException) { }
        try { repo.updateSettings { it.copy(topicIds = emptySet()) }; fail("Expected topics") }
        catch (_: IllegalArgumentException) { }
        assertEquals(before, repo.preferences.first())
    }
}
