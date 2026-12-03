package com.example.zeroedition.data.local

import androidx.test.platform.app.InstrumentationRegistry
import com.example.zeroedition.data.remote.FeedParser
import com.example.zeroedition.data.remote.HttpNewsNetwork
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Assert.assertTrue
import org.junit.Test

/** Explicit opt-in; never depends on Internet in the normal instrumentation suite. */
class JenesaispopLiveTest {
    @Test fun downloadsAndParsesOnAndroid() = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("liveFeeds") == "1")
        val client = HttpNewsNetwork.createClient()
        try {
            val response = HttpNewsNetwork(HttpNewsNetwork.createService(client)).download("https://jenesaispop.com/feed/")
            val feed = FeedParser().parse(response.bytes, response.url, System.currentTimeMillis())
            assertTrue(feed.items.isNotEmpty())
        } finally {
            client.dispatcher.executorService.shutdown()
            client.connectionPool.evictAll()
        }
    }
}
