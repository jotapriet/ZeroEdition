package com.example.zeroedition

import com.example.zeroedition.domain.model.*
import com.example.zeroedition.domain.repository.*
import com.example.zeroedition.domain.usecase.LoadArticle
import com.example.zeroedition.ui.model.ReaderViewModel
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

class ReaderViewModelTest {
    private class Store : ReaderStore {
        var article = ReaderArticle("a", "https://example.com/a", "Title", "Summary", "Cached text", "Title", null, null, ExtractionStatus.EXTRACTED, false)
        var failSave = true
        override suspend fun get(id: String) = article
        override suspend fun markRead(id: String, now: Long) { article = article.copy(isRead = true) }
        override suspend fun store(id: String, content: CleanArticle, status: ExtractionStatus, now: Long, save: Boolean) {
            if (save && failSave) throw java.io.IOException("No se pudo guardar")
            article = article.copy(isSaved = save || article.isSaved, contentText = content.text)
        }
    }
    @Test fun retryAfterSaveFailureRetriesSaveAndKeepsReadableContent() = runTest {
        val store = Store()
        val network = object : NewsNetwork {
            override suspend fun download(url: String, etag: String?, modified: String?): Download = error("Cached content must not download")
        }
        val extractor = object : ArticleExtractor {
            override fun extract(bytes: ByteArray, baseUrl: String): CleanArticle = error("Cached content must not extract")
        }
        val vm = ReaderViewModel("a", LoadArticle(network, extractor, store, dispatcher = StandardTestDispatcher(testScheduler)), TestHubRepository())
        val job = backgroundScope.launch { vm.foreground() }
        testScheduler.runCurrent()
        assertNotNull(vm.state.value.article)
        vm.save(); testScheduler.runCurrent()
        assertEquals("No se pudo guardar", vm.state.value.error)
        assertEquals("Cached text", vm.state.value.article!!.contentText)
        assertFalse(vm.state.value.article!!.isSaved)
        store.failSave = false
        vm.retry(); testScheduler.runCurrent()
        assertTrue(vm.state.value.article!!.isSaved)
        assertNull(vm.state.value.error)
        job.cancelAndJoin()
        assertFalse(vm.state.value.busy)
    }
}
