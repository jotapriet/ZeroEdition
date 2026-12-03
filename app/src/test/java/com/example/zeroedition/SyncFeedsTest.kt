package com.example.zeroedition

import com.example.zeroedition.domain.model.*
import com.example.zeroedition.domain.repository.*
import com.example.zeroedition.domain.usecase.SyncFeeds
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class SyncFeedsTest {
    private class Store(val all: List<SyncSource>) : SyncStore {
        val saved = mutableListOf<String>()
        val failed = mutableListOf<String>()
        val unchanged = mutableListOf<String>()
        override suspend fun sources(languages: Set<String>) = all.filter { languages.isEmpty() || it.language in languages }
        override suspend fun persist(source: SyncSource, feed: FeedDocument, response: Download, now: Long): Int { saved += source.id; return 1 }
        override suspend fun notModified(source: SyncSource, response: Download, now: Long) { unchanged += source.id }
        override suspend fun failure(sourceId: String, now: Long, message: String) { failed += sourceId }
    }
    private fun sources(count: Int) = (1..count).map { SyncSource("$it", "https://example.com/$it", "ES", "tag", "date") }
    private val decoder = object : FeedDecoder {
        override fun parse(bytes: ByteArray, baseUrl: String, now: Long): FeedDocument {
            if (bytes.contentEquals(byteArrayOf(0))) error("Invalid XML")
            return FeedDocument("Feed", null, emptyList())
        }
    }
    @Test fun networkAndParsingFailureDoNotAbortOtherSourcesOr304() = runTest {
        val store = Store(sources(4))
        val network = object : NewsNetwork {
            override suspend fun download(url: String, etag: String?, modified: String?): Download {
                assertEquals("tag", etag)
                return when (url.last()) {
                    '1' -> throw IOException("offline")
                    '2' -> Download(byteArrayOf(0), url)
                    '3' -> Download(byteArrayOf(1), url, notModified = true)
                    else -> Download(byteArrayOf(1), url)
                }
            }
        }
        val result = SyncFeeds(network, decoder, store, dispatcher = StandardTestDispatcher(testScheduler))()
        assertEquals(2, result.failures)
        assertEquals(listOf("4"), store.saved)
        assertEquals(listOf("3"), store.unchanged)
    }
    @Test fun boundsConcurrencyAndConvertsSourceTimeoutToFailure() = runTest {
        val store = Store(sources(9))
        var active = 0
        var peak = 0
        val network = object : NewsNetwork {
            override suspend fun download(url: String, etag: String?, modified: String?): Download {
                active++; peak = maxOf(peak, active)
                try { delay(if (url.endsWith("/1")) 1000 else 10); return Download(byteArrayOf(1), url) }
                finally { active-- }
            }
        }
        val result = SyncFeeds(network, decoder, store, dispatcher = StandardTestDispatcher(testScheduler), sourceTimeoutMillis = 100)()
        assertEquals(4, peak)
        assertEquals(1, result.failures)
        assertEquals(8, store.saved.size)
    }
    @Test fun callerCancellationStopsChildrenWithoutPersistingFailure() = runTest {
        val store = Store(sources(5))
        var cancelled = 0
        val network = object : NewsNetwork {
            override suspend fun download(url: String, etag: String?, modified: String?): Download {
                try { awaitCancellation() } finally { cancelled++ }
            }
        }
        val useCase = SyncFeeds(network, decoder, store, dispatcher = StandardTestDispatcher(testScheduler))
        val job = launch { useCase() }
        runCurrent()
        job.cancelAndJoin()
        assertEquals(4, cancelled)
        assertTrue(store.failed.isEmpty())
    }
}
