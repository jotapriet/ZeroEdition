package com.example.zeroedition.domain.usecase

import com.example.zeroedition.domain.model.*
import com.example.zeroedition.domain.repository.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Call only from foreground lifecycle/user actions. Merely constructing or observing this class does no work. */
class RefreshNews(private val preferences: UserPreferencesRepository, private val sync: FeedSynchronizer,
    private val maintenance: LocalMaintenance, private val initializeCatalog: suspend () -> Unit,
    private val clock: () -> Long = System::currentTimeMillis) {
    private val mutex = Mutex()
    private val mutableState = MutableStateFlow(RefreshState())
    val state: StateFlow<RefreshState> = mutableState.asStateFlow()
    private var initialized = false

    suspend fun onOpen(): RefreshResult = refresh(force = false)
    suspend fun manual(): RefreshResult = refresh(force = true)

    private suspend fun refresh(force: Boolean): RefreshResult = mutex.withLock {
        mutableState.value = mutableState.value.copy(running = true)
        try {
            if (!initialized) { initializeCatalog(); initialized = true }
            val snapshot = preferences.preferences.first()
            val result = if (!snapshot.onboardingCompleted) RefreshResult(RefreshReason.ONBOARDING_REQUIRED)
                else runRefresh(snapshot, force)
            mutableState.value = RefreshState(lastResult = result)
            result
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            val result = RefreshResult(RefreshReason.FAILED, errors = listOf(message(error)))
            mutableState.value = RefreshState(lastResult = result)
            result
        } finally {
            mutableState.value = mutableState.value.copy(running = false)
        }
    }
    private suspend fun runRefresh(snapshot: UserPreferences, force: Boolean): RefreshResult {
        val errors = mutableListOf<String>()
        val due = force || RefreshPolicy.isDue(snapshot, clock())
        var report: SyncReport? = null
        if (due) {
            try {
                report = sync(snapshot.settings.languages)
                if (report.results.isNotEmpty()) preferences.recordRefresh(clock(), report.results.any { it.error == null })
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) { errors += message(error) }
        }
        // Local maintenance still runs offline, after all-source failures, and when refresh is not due.
        val maintenanceReport = try { maintenance() }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) { errors += message(error); null }
        val reason = when {
            errors.isNotEmpty() -> RefreshReason.FAILED
            !due -> RefreshReason.NOT_DUE
            else -> RefreshReason.COMPLETED
        }
        return RefreshResult(reason, report, maintenanceReport, errors)
    }
    private fun message(error: Exception): String = error.message?.take(250) ?: "Error de actualización local"
}
