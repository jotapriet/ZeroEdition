package com.example.zeroedition

import com.example.zeroedition.data.local.seed.SeedCatalog
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.net.URI

class CatalogTest {
    @Test fun bundledCatalogHasValidUniqueSourcesAndCompleteTopicCoverage() {
        val catalog = Json.decodeFromString<SeedCatalog>(
            File("src/main/assets/catalog/sources.json").readText()
        )
        assertEquals(2, catalog.version)
        assertTrue(catalog.sources.size >= 25)
        assertEquals(catalog.sources.size, catalog.sources.map { it.id }.toSet().size)
        assertEquals(catalog.sources.size, catalog.sources.map { it.feedUrl }.toSet().size)
        assertEquals(setOf("ES", "EN"), catalog.sources.map { it.language }.toSet())
        val topics = catalog.topics.map { it.id }.toSet()
        assertTrue("music" in topics)
        val music = catalog.sources.filter { "music" in it.topics }
        assertTrue(music.count { it.language == "ES" } >= 3)
        assertTrue(music.count { it.language == "EN" } >= 3)
        assertEquals(topics, catalog.sources.flatMap { it.topics }.toSet())
        catalog.sources.forEach { source ->
            assertTrue(source.topics.isNotEmpty())
            listOf(source.feedUrl, source.websiteUrl).forEach { url ->
                val uri = URI(url)
                assertEquals("https", uri.scheme)
                assertFalse(uri.host.isNullOrBlank())
                assertNull(uri.userInfo)
            }
        }
    }
}
