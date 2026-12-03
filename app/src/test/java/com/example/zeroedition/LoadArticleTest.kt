package com.example.zeroedition

import com.example.zeroedition.domain.model.*
import com.example.zeroedition.domain.repository.*
import com.example.zeroedition.domain.usecase.LoadArticle
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class LoadArticleTest {
    private class Store : ReaderStore {
        var article = ReaderArticle("a", "https://example.com/a", "Title", "RSS summary", null, null, null, null, ExtractionStatus.NOT_ATTEMPTED, false)
        var read = false
        override suspend fun get(id: String) = article
        override suspend fun markRead(id: String, now: Long) { read = true }
        override suspend fun store(id: String, content: CleanArticle, status: ExtractionStatus, now: Long, save: Boolean) {
            article = article.copy(contentText = content.text, extractedTitle = content.title, status = status, isSaved = save || article.isSaved)
        }
    }
    private val extractor = object : ArticleExtractor {
        override fun extract(bytes: ByteArray, baseUrl: String) = CleanArticle("Clean", "Clean article paragraphs", "Author", null)
    }
    @Test fun savesExtractedContentAndReusesItOffline() = runTest {
        val store = Store()
        var calls = 0
        val network = object : NewsNetwork {
            override suspend fun download(url: String, etag: String?, modified: String?): Download {
                calls++; if (calls > 1) throw IOException("offline")
                return Download(byteArrayOf(1), url)
            }
        }
        val reader = LoadArticle(network, extractor, store, dispatcher = StandardTestDispatcher(testScheduler))
        assertEquals(ExtractionStatus.EXTRACTED, reader("a", save = true).status)
        assertTrue(store.read)
        assertTrue(store.article.isSaved)
        assertEquals("Clean article paragraphs", reader("a").contentText)
        assertEquals(1, calls)
    }
    @Test fun failureSavesRssFallbackWithoutMarkingRead() = runTest {
        val store = Store()
        val network = object : NewsNetwork {
            override suspend fun download(url: String, etag: String?, modified: String?): Download = throw IOException("offline")
        }
        val article = LoadArticle(network, extractor, store, dispatcher = StandardTestDispatcher(testScheduler))("a", save = true, markRead = false)
        assertEquals("RSS summary", article.contentText)
        assertEquals(ExtractionStatus.RSS_FALLBACK, article.status)
        assertTrue(article.isSaved)
        assertFalse(store.read)
    }
    @Test fun cancellationDoesNotSaveFallback() = runTest {
        val store = Store()
        val network = object : NewsNetwork {
            override suspend fun download(url: String, etag: String?, modified: String?): Download = throw CancellationException()
        }
        try {
            LoadArticle(network, extractor, store, dispatcher = StandardTestDispatcher(testScheduler))("a", save = true)
            fail("Expected cancellation")
        } catch (_: CancellationException) { }
        assertNull(store.article.contentText)
        assertFalse(store.article.isSaved)
    }
}
