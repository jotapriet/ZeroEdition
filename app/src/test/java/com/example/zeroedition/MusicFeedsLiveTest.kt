package com.example.zeroedition

import com.example.zeroedition.data.local.seed.SeedCatalog
import com.example.zeroedition.data.remote.FeedParser
import com.example.zeroedition.data.remote.HttpNewsNetwork
import kotlinx.coroutines.*
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class MusicFeedsLiveTest {
    @Test fun musicCatalogWorksWithProductionClientAndParser() = runBlocking {
        assumeTrue(System.getenv("ZEROEDITION_LIVE_FEED_TEST") == "1")
        val catalog = Json.decodeFromString<SeedCatalog>(File("src/main/assets/catalog/sources.json").readText())
        val client = HttpNewsNetwork.createClient()
        try {
            val network = HttpNewsNetwork(HttpNewsNetwork.createService(client))
            val results = supervisorScope { catalog.sources.filter { "music" in it.topics }.map { source -> async {
                try {
                    val response = network.download(source.feedUrl)
                    val feed = FeedParser().parse(response.bytes, response.url, System.currentTimeMillis())
                    println("${source.id}: ${feed.items.size} articles")
                    source.id to feed.items.isNotEmpty()
                } catch (error: Exception) {
                    println("${source.id}: ${error.javaClass.simpleName}: ${error.message}")
                    source.id to false
                }
            } }.awaitAll() }
            assertEquals(8, results.size)
            assertTrue("Failed music feeds: ${results.filterNot { it.second }.map { it.first }}", results.all { it.second })
        } finally { client.dispatcher.executorService.shutdown(); client.connectionPool.evictAll() }
    }
}
