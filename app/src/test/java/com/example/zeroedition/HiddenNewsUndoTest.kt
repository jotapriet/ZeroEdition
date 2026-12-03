package com.example.zeroedition

import androidx.lifecycle.ViewModelStore
import com.example.zeroedition.domain.model.*
import com.example.zeroedition.domain.repository.*
import com.example.zeroedition.domain.usecase.*
import com.example.zeroedition.ui.model.HubViewModel
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HiddenNewsUndoTest {
    @get:Rule val main = MainDispatcherRule()
    private fun vm(repository: HubRepository): HubViewModel {
        val prefs = TestPreferences()
        val maintenance = LocalMaintenance { MaintenanceReport(0, 0, 0) }
        val network = object : NewsNetwork {
            override suspend fun download(url: String, etag: String?, modified: String?): Download = error("Undo must not use network")
        }
        val readerStore = object : ReaderStore {
            override suspend fun get(id: String): ReaderArticle = error("No reader needed")
            override suspend fun markRead(id: String, now: Long) = error("No reader needed")
            override suspend fun store(id: String, content: CleanArticle, status: ExtractionStatus, now: Long, save: Boolean) = error("No reader needed")
        }
        val extractor = object : ArticleExtractor { override fun extract(bytes: ByteArray, baseUrl: String): CleanArticle = error("No extraction needed") }
        val decoder = object : FeedDecoder { override fun parse(bytes: ByteArray, baseUrl: String, now: Long): FeedDocument = error("No feeds needed") }
        val custom = object : CustomSourceStore { override suspend fun add(url: String, feed: FeedDocument, language: String, topicIds: Set<String>): String = error("No custom source needed") }
        val sync = object : FeedSynchronizer { override suspend fun invoke(languages: Set<String>) = SyncReport(emptyList()) }
        return HubViewModel(prefs, repository, CatalogInitializer {}, RefreshNews(prefs, sync, maintenance, {}),
            LoadArticle(network, extractor, readerStore), AddCustomSource(network, decoder, custom), maintenance)
    }
    private fun card(id: String) = NewsCard(id, "source", "Source", "source", "Title", "Summary", null, 1, "ES", false, false, 1, url = "https://example.com/noticia")

    @Test fun rapidHidesKeepCorrectUndoTargetAndOldDismissCannotEraseNewNotice() = runTest {
        val restored = mutableListOf<HiddenArticleKey>()
        val repo = object : TestHubRepository() {
            override suspend fun restore(key: HiddenArticleKey): Boolean { restored += key; return true }
        }
        val vm = vm(repo)
        val store = ViewModelStore().apply { put("hub", vm) }
        try {
            vm.hide(card("one")); runCurrent()
            val first = vm.notice.value!!
            vm.hide(card("two")); runCurrent()
            val second = vm.notice.value!!
            assertNotEquals(first.id, second.id)
            assertEquals(HiddenArticleKey("source", "two"), second.undo)
            vm.dismissNotice(first.id)
            assertEquals(second, vm.notice.value)
            vm.restoreHidden(second.undo!!); runCurrent()
            assertEquals(listOf(HiddenArticleKey("source", "two")), restored)
            assertEquals("Noticia restaurada", vm.notice.value!!.message)
            vm.dismissNotice(second.id)
            assertEquals("Noticia restaurada", vm.notice.value!!.message)
        } finally { store.clear() }
    }
    @Test fun duplicateRestoreIsPreventedAndFailureCanBeRetried() = runTest {
        var calls = 0
        var fail = true
        val repo = object : TestHubRepository() {
            override suspend fun restore(key: HiddenArticleKey): Boolean {
                calls++; delay(100)
                if (fail) throw java.io.IOException("No se pudo restaurar")
                return true
            }
        }
        val vm = vm(repo)
        val store = ViewModelStore().apply { put("hub", vm) }
        val key = HiddenArticleKey("source", "one")
        try {
            vm.restoreHidden(key); vm.restoreHidden(key)
            assertTrue(key in vm.restoring.value)
            advanceTimeBy(150); runCurrent()
            assertEquals(1, calls)
            assertTrue(vm.restoring.value.isEmpty())
            assertEquals("No se pudo restaurar", vm.notice.value!!.message)
            fail = false
            vm.restoreHidden(key); advanceTimeBy(150); runCurrent()
            assertEquals(2, calls)
            assertEquals("Noticia restaurada", vm.notice.value!!.message)
        } finally { store.clear() }
    }
}
