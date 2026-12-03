package com.example.zeroedition

import com.example.zeroedition.data.remote.FeedParser
import com.example.zeroedition.domain.model.*
import com.example.zeroedition.domain.repository.*
import com.example.zeroedition.domain.usecase.AddCustomSource
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

class AddCustomSourceTest {
    private class Store : CustomSourceStore {
        var added = false
        override suspend fun add(url: String, feed: FeedDocument, language: String, topicIds: Set<String>): String {
            added = true
            assertEquals("Detected title", feed.title)
            assertEquals("https://example.com/final-feed", url)
            assertEquals(setOf("tech"), topicIds)
            return "source-id"
        }
    }
    @Test fun detectsTitleAndUsesValidatedFinalFeedUrl() = runTest {
        val store = Store()
        val network = object : NewsNetwork {
            override suspend fun download(url: String, etag: String?, modified: String?) = Download(
                "<rss><channel><title>Detected title</title></channel></rss>".toByteArray(), "https://example.com/final-feed")
        }
        val id = AddCustomSource(network, FeedParser(), store, dispatcher = StandardTestDispatcher(testScheduler))(
            "https://example.com/feed", "EN", setOf("tech"))
        assertEquals("source-id", id)
        assertTrue(store.added)
    }
    @Test fun htmlErrorPageIsNeverSavedAsFeed() = runTest {
        val store = Store()
        val network = object : NewsNetwork {
            override suspend fun download(url: String, etag: String?, modified: String?) = Download(
                "<html><title>Error</title><body>Denied</body></html>".toByteArray(), url)
        }
        try {
            AddCustomSource(network, FeedParser(), store, dispatcher = StandardTestDispatcher(testScheduler))(
                "https://example.com", "ES", setOf("tech"))
            fail("Expected invalid feed")
        } catch (_: IllegalArgumentException) { }
        assertFalse(store.added)
    }
}
