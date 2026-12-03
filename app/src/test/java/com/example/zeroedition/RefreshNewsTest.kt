package com.example.zeroedition

import com.example.zeroedition.domain.model.*
import com.example.zeroedition.domain.repository.*
import com.example.zeroedition.domain.usecase.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RefreshNewsTest {
    private class Prefs : UserPreferencesRepository {
        val flow = MutableStateFlow(UserPreferences(UserSettings(languages = setOf("EN"), topicIds = setOf("tech")), true))
        override val preferences: Flow<UserPreferences> = flow
        override suspend fun updateSettings(transform: (UserSettings) -> UserSettings) { flow.value = flow.value.copy(settings = transform(flow.value.settings)) }
        override suspend fun completeOnboarding(settings: UserSettings) { flow.value = flow.value.copy(settings = settings, onboardingCompleted = true) }
        override suspend fun recordRefresh(at: Long, successful: Boolean) {
            flow.value = flow.value.copy(lastRefreshAttemptAt = at, lastRefreshSuccessAt = if (successful) at else flow.value.lastRefreshSuccessAt)
        }
    }
    private val successful = SyncReport(listOf(SourceSyncResult("one", unchanged = true)))
    private class Sync(var report: SyncReport) : FeedSynchronizer {
        var calls = 0
        var action: suspend () -> Unit = {}
        override suspend fun invoke(languages: Set<String>): SyncReport {
            assertEquals(setOf("EN"), languages)
            calls++; action(); return report
        }
    }
    @Test fun firstOpenRefreshesSecondSkipsAndManualBypassesInterval() = runTest {
        val prefs = Prefs(); val sync = Sync(successful)
        var initialized = 0; var cleaned = 0
        val coordinator = RefreshNews(prefs, sync, LocalMaintenance { cleaned++; MaintenanceReport(0, 0, 0) }, { initialized++ }, { 100000L })
        assertEquals(RefreshReason.COMPLETED, coordinator.onOpen().reason)
        assertEquals(RefreshReason.NOT_DUE, coordinator.onOpen().reason)
        assertEquals(RefreshReason.COMPLETED, coordinator.manual().reason)
        assertEquals(2, sync.calls)
        assertEquals(1, initialized)
        assertEquals(3, cleaned)
        assertEquals(100000L, prefs.flow.value.lastRefreshSuccessAt)
        assertFalse(coordinator.state.value.running)
    }
    @Test fun concurrentOpenCallsRecheckIntervalAfterLock() = runTest {
        val prefs = Prefs(); val sync = Sync(successful)
        sync.action = { delay(100) }
        val coordinator = RefreshNews(prefs, sync, LocalMaintenance { MaintenanceReport(0, 0, 0) }, {}, { 100000L })
        val results = List(3) { async { coordinator.onOpen() } }.awaitAll()
        assertEquals(1, sync.calls)
        assertEquals(2, results.count { it.reason == RefreshReason.NOT_DUE })
    }
    @Test fun onboardingPreventsNetworkEvenOnManualRefresh() = runTest {
        val prefs = Prefs(); prefs.flow.value = prefs.flow.value.copy(onboardingCompleted = false)
        val sync = Sync(successful)
        val coordinator = RefreshNews(prefs, sync, LocalMaintenance { fail("No maintenance before onboarding"); MaintenanceReport(0, 0, 0) }, {})
        assertEquals(RefreshReason.ONBOARDING_REQUIRED, coordinator.onOpen().reason)
        assertEquals(RefreshReason.ONBOARDING_REQUIRED, coordinator.manual().reason)
        assertEquals(0, sync.calls)
    }
    @Test fun allSourceFailuresAreThrottledButNeverAdvanceLastSuccess() = runTest {
        val prefs = Prefs(); prefs.flow.value = prefs.flow.value.copy(lastRefreshSuccessAt = 50)
        val sync = Sync(SyncReport(listOf(SourceSyncResult("one", error = "offline"))))
        var cleaned = 0
        val coordinator = RefreshNews(prefs, sync, LocalMaintenance { cleaned++; MaintenanceReport(0, 0, 0) }, {}, { 100000L })
        assertEquals(1, coordinator.onOpen().sync!!.failures)
        assertEquals(50L, prefs.flow.value.lastRefreshSuccessAt)
        assertEquals(RefreshReason.NOT_DUE, coordinator.onOpen().reason)
        assertEquals(2, cleaned)
    }
    @Test fun globalNetworkFailureStillRunsMaintenanceAndRemainsReviewable() = runTest {
        val prefs = Prefs(); val sync = Sync(successful)
        sync.action = { error("Database unavailable") }
        var cleaned = false
        val coordinator = RefreshNews(prefs, sync, LocalMaintenance { cleaned = true; MaintenanceReport(0, 0, 0) }, {})
        val result = coordinator.onOpen()
        assertEquals(RefreshReason.FAILED, result.reason)
        assertTrue(cleaned)
        assertEquals(listOf("Database unavailable"), result.errors)
        assertNull(prefs.flow.value.lastRefreshAttemptAt)
    }
    @Test fun cancellationClearsRunningWithoutRecordingAttemptOrDoingMaintenance() = runTest {
        val prefs = Prefs(); val sync = Sync(successful)
        sync.action = { awaitCancellation() }
        val coordinator = RefreshNews(prefs, sync, LocalMaintenance { fail("No maintenance after cancellation"); MaintenanceReport(0, 0, 0) }, {})
        val job = launch { coordinator.onOpen() }
        runCurrent()
        assertTrue(coordinator.state.value.running)
        job.cancelAndJoin()
        assertFalse(coordinator.state.value.running)
        assertNull(prefs.flow.value.lastRefreshAttemptAt)
    }
    @Test fun intervalBoundaryAndClockRollbackAreHandled() {
        val prefs = Prefs().flow.value.copy(lastRefreshAttemptAt = 100000L)
        assertFalse(RefreshPolicy.isDue(prefs, 100000L + 3 * 3600000L - 1))
        assertTrue(RefreshPolicy.isDue(prefs, 100000L + 3 * 3600000L))
        assertTrue(RefreshPolicy.isDue(prefs, 99999L))
    }
}
