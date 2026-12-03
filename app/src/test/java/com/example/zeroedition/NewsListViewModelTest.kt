package com.example.zeroedition

import androidx.lifecycle.ViewModelStore
import com.example.zeroedition.domain.model.*
import com.example.zeroedition.ui.model.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NewsListViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    @Test fun preferencesIoFailureCanBeRetriedWithoutCrashing() = runTest {
        val prefs = TestPreferences().apply { failRead = true }
        val vm = NewsListViewModel(TestHubRepository(), prefs, false)
        val store = ViewModelStore().apply { put("list", vm) }
        try {
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect() }
            runCurrent()
            assertTrue(vm.state.value is NewsListState.Error)
            prefs.failRead = false; vm.retry()
            advanceTimeBy(300); runCurrent()
            assertEquals(NewsListState.Ready(emptyList()), vm.state.value)
        } finally { store.clear() }
    }
    @Test fun searchDebouncesAndCancelsObsoleteQueriesAndResetsBatchSize() = runTest {
        val calls = mutableListOf<Triple<String, String?, Int>>()
        var cancelled = 0
        val repo = object : TestHubRepository() {
            override fun saved(query: String, topicId: String?, limit: Int) = flow<List<NewsCard>> {
                calls += Triple(query, topicId, limit)
                emit(emptyList())
                try { awaitCancellation() } finally { cancelled++ }
            }
        }
        val vm = NewsListViewModel(repo, TestPreferences(), true)
        val store = ViewModelStore().apply { put("list", vm) }
        try {
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect() }
            advanceTimeBy(300); runCurrent()
            vm.loadMore(); runCurrent()
            assertEquals(400, calls.last().third)
            vm.search("k"); advanceTimeBy(100)
            vm.search("kotlin"); advanceTimeBy(100)
            assertFalse(calls.any { it.first == "k" || it.first == "kotlin" })
            advanceTimeBy(200); runCurrent()
            assertEquals(Triple("kotlin", null, 200), calls.last())
            assertTrue(cancelled >= 2)
            vm.chooseTopic("tech"); runCurrent()
            assertEquals(Triple("kotlin", "tech", 200), calls.last())
        } finally { store.clear() }
    }
    @Test fun sourceQueryFailureCanBeRetriedAndExplicitTopicOverridesInterests() = runTest {
        var fail = true
        var selected: String? = null
        val prefs = TestPreferences()
        val repo = object : TestHubRepository() {
            override fun edition(settings: UserSettings, topicId: String?, limit: Int) = flow<List<NewsCard>> {
                selected = topicId
                if (fail) throw java.io.IOException("Room unavailable")
                emit(emptyList())
            }
        }
        val vm = NewsListViewModel(repo, prefs, false)
        val store = ViewModelStore().apply { put("list", vm) }
        try {
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect() }
            vm.chooseTopic("general")
            advanceTimeBy(300); runCurrent()
            assertTrue(vm.state.value is NewsListState.Error)
            fail = false; vm.retry(); advanceTimeBy(300); runCurrent()
            assertTrue(vm.state.value is NewsListState.Ready)
            assertEquals("general", selected)
            prefs.updateSettings { it.copy(topicIds = setOf("tech")) }; runCurrent()
            assertEquals("general", selected)
        } finally { store.clear() }
    }
}
