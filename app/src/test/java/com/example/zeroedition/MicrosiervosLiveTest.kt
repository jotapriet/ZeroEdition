package com.example.zeroedition

import com.example.zeroedition.data.remote.FeedParser
import com.example.zeroedition.data.remote.HttpNewsNetwork
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Opt-in public-network probe; regular unit tests stay deterministic and offline. */
class MicrosiervosLiveTest {
    @Test fun liveClientDownloadsAndParsesMicrosiervos() = runBlocking {
        assumeTrue(System.getenv("ZEROEDITION_LIVE_FEED_TEST") == "1")
        val client = HttpNewsNetwork.createClient()
        try {
            val network = HttpNewsNetwork(HttpNewsNetwork.createService(client))
            val response = network.download("https://www.microsiervos.com/index.xml")
            val feed = FeedParser().parse(response.bytes, response.url, System.currentTimeMillis())
            println("Microsiervos: bytes=${response.bytes.size}, articles=${feed.items.size}, etag=${response.etag}")
            assertTrue("Expected usable articles", feed.items.isNotEmpty())
            assertTrue(feed.items.all { it.url.startsWith("https://") })
            val conditional = network.download(response.url, response.etag, response.lastModified)
            if (!conditional.notModified) assertTrue(FeedParser().parse(conditional.bytes, conditional.url, System.currentTimeMillis()).items.isNotEmpty())
            println("Conditional request: notModified=${conditional.notModified}")
        } finally { client.dispatcher.executorService.shutdown(); client.connectionPool.evictAll() }
    }
}
