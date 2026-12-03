package com.example.zeroedition.data.local

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.example.zeroedition.data.local.entity.*
import com.example.zeroedition.data.local.seed.CatalogSeeder
import com.example.zeroedition.data.repository.RoomHubRepository
import com.example.zeroedition.domain.model.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class EventCoverageTest {
    private lateinit var db: NewsDatabase
    @Before fun create() { db = Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext, NewsDatabase::class.java).build() }
    @After fun close() { db.close() }
    private suspend fun seedStories() {
        db.topicDao().insertMissing(listOf(TopicEntity("general", "General"), TopicEntity("music", "Música")))
        db.sourceDao().insertMissing(listOf(
            SourceEntity("one", "One", "https://one.com/feed", "https://one.com", "one.com", "ES"),
            SourceEntity("two", "Two", "https://two.com/feed", "https://two.com", "two.com", "ES")))
        fun article(id: String, source: String, at: Long, group: String? = "event", saved: Boolean = false) = ArticleEntity(
            id, source, id, "https://example.com/$id", "Title $id", "Summary", "ES", at, at,
            isSaved = saved, savedAt = if (saved) at else null, clusterKey = group, relevanceBoost = if (group != null) 0.5 else 0.0)
        db.articleDao().insertMissing(listOf(article("a", "one", 10, saved = true), article("b", "two", 20, saved = true),
            article("d", "one", 19), article("c", "one", 15, null), article("m", "one", 30, null)))
        db.articleDao().insertTopics(listOf("a", "b", "c", "d").map { ArticleTopicCrossRef(it, "general") } + ArticleTopicCrossRef("m", "music"))
    }
    @Test fun oneCardPerEventAndLimitAppliesAfterGrouping() = runBlocking {
        seedStories()
        val repo = RoomHubRepository(db)
        val settings = UserSettings(topicIds = setOf("general"))
        assertEquals("https://example.com/b", repo.edition(settings, null, 2).first().first().url)
        val cards = repo.edition(settings, null, 2).first()
        assertEquals(listOf("b", "c"), cards.map { it.id })
        assertEquals(3, cards.first().coverageCount)
        assertEquals(2, cards.first().relatedSourceCount)
        assertEquals(listOf("b", "d", "a"), repo.coverage(CoverageQuery("b"), settings).first().map { it.id })
        assertEquals(2, repo.saved("", null, 200).first().size)
    }
    @Test fun unreadRepresentativeAndCoverageRespectHiddenAndBlockedSources() = runBlocking {
        seedStories()
        val repo = RoomHubRepository(db)
        val settings = UserSettings(topicIds = setOf("general"), hideRead = true)
        db.articleDao().setRead("b", true, 21)
        val card = repo.edition(settings, null, 200).first().first()
        assertEquals("d", card.id)
        assertEquals(3, card.coverageCount)
        assertTrue(repo.coverage(CoverageQuery("d"), settings).first().first { it.id == "b" }.isRead)
        repo.hide("d")
        db.sourceDao().setPublisherBlocked("two.com", true)
        val event = repo.edition(settings, null, 200).first().first { it.clusterKey == "event" }
        assertEquals("a", event.id)
        assertEquals(1, event.coverageCount)
        assertEquals(1, event.relatedSourceCount)
        assertEquals(listOf("a"), repo.coverage(CoverageQuery("a"), settings).first().map { it.id })
        assertEquals(2, repo.saved("", null, 200).first().size)
    }
    @Test fun explicitMusicFilterOverridesPreferredTopics() = runBlocking {
        seedStories()
        val repo = RoomHubRepository(db)
        val settings = UserSettings(topicIds = setOf("general"))
        assertFalse(repo.edition(settings, null, 200).first().any { it.id == "m" })
        assertEquals(listOf("m"), repo.edition(settings, "music", 200).first().map { it.id })
        assertEquals(listOf("m"), repo.coverage(CoverageQuery("m", "music"), settings).first().map { it.id })
    }
    @Test fun catalogUpgradeAddsMusicAndPreservesExistingPublisherBlocks() = runBlocking {
        db.sourceDao().insertMissing(listOf(SourceEntity("en-guardian", "The Guardian", "https://www.theguardian.com/international/rss",
            "https://theguardian.com", "theguardian.com", "EN", isEnabled = false, isBlocked = true)))
        CatalogSeeder(InstrumentationRegistry.getInstrumentation().targetContext, db).seed()
        val sources = db.sourceDao().observeAll().first()
        assertTrue(db.topicDao().observeAll().first().any { it.id == "music" && it.name == "Música" })
        val music = sources.filter { it.topics.any { topic -> topic.id == "music" } }
        assertEquals(8, music.size)
        assertEquals(setOf("ES", "EN"), music.map { it.source.language }.toSet())
        assertTrue(sources.first { it.source.id == "en-guardian-music" }.source.isBlocked)
        assertFalse(sources.first { it.source.id == "en-guardian" }.source.isEnabled)
    }
}
