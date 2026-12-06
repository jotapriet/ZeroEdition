package com.example.zeroedition.data.local

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.example.zeroedition.data.local.entity.*
import com.example.zeroedition.data.local.seed.CatalogSeeder
import com.example.zeroedition.data.repository.RoomNewsStore
import com.example.zeroedition.data.repository.RoomMaintenanceStore
import com.example.zeroedition.domain.ranking.HeadlineRanker
import com.example.zeroedition.domain.model.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class NewsDatabaseTest {
    private lateinit var db: NewsDatabase
    @Before fun create() {
        db = Room.inMemoryDatabaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext, NewsDatabase::class.java
        ).build()
    }
    @After fun close() = db.close()

    @Test fun customTopicCanBeAssignedToUserFeedAndRejectsDuplicateNames() = runBlocking {
        val repository = com.example.zeroedition.data.repository.RoomHubRepository(db)
        val topic = repository.addTopic("  Astronomía   amateur  ")
        assertEquals("Astronomía amateur", topic.name)
        val sourceId = RoomNewsStore(db).add("https://example.com/custom.xml",
            FeedDocument("Mi fuente", "https://example.com", emptyList()), "ES", setOf(topic.id))
        assertEquals(listOf(topic), repository.sources().first().single { it.id == sourceId }.topics)
        try {
            repository.addTopic("astronomía amateur")
            fail("Debe rechazar nombres duplicados")
        } catch (_: IllegalArgumentException) { }
        assertEquals(listOf(topic), repository.topics().first())
    }

    @Test fun restoringAfterCacheEvictionRebuildsMetadataAndKeepsOriginalReadState() = runBlocking {
        val now = System.currentTimeMillis()
        val old = now - 8 * 24 * 3600000L
        db.topicDao().insertMissing(listOf(TopicEntity("tech", "Tecnología")))
        db.sourceDao().insertMissing(listOf(SourceEntity("s", "Source", "https://example.com/feed", "https://example.com", "example.com", "ES")))
        db.sourceDao().insertTopics(listOf(SourceTopicCrossRef("s", "tech")))
        db.articleDao().insertMissing(listOf(ArticleEntity("a", "s", "guid:a", "https://example.com/a", "Recoverable title", "Offline summary", "ES",
            old, old, isRead = true, readAt = old)))
        val repository = com.example.zeroedition.data.repository.RoomHubRepository(db)
        val key = repository.hide("a")
        assertEquals(1, db.articleDao().deleteOldUnsaved(now - 7 * 24 * 3600000L))
        val hidden = repository.hidden(200).first().single()
        assertEquals("Recoverable title", hidden.title)
        assertTrue(hidden.canRestoreImmediately)
        assertTrue(repository.restore(key))
        assertTrue(repository.restore(key)) // Idempotent undo/restore.
        val restored = db.articleDao().observeById("a").first()!!
        assertEquals("Offline summary", restored.article.summary)
        assertEquals(old, restored.article.publishedAt)
        assertTrue(restored.article.isRead)
        assertEquals(old, restored.article.readAt)
        assertFalse(restored.article.isSaved)
        assertEquals(listOf("tech"), restored.topics.map { it.id })
        assertTrue(repository.hidden(200).first().isEmpty())
        assertEquals(0, db.articleDao().deleteOldUnsaved(now - 7 * 24 * 3600000L))
        assertEquals(1, repository.edition(UserSettings(), null, 200).first().size)
        assertTrue(repository.edition(UserSettings(hideRead = true), null, 200).first().isEmpty())
    }

    @Test fun restoringCachedSavedArticlePreservesOfflineBodyAndSavedState() = runBlocking {
        db.sourceDao().insertMissing(listOf(SourceEntity("s", "Source", "https://example.com/feed", "https://example.com", "example.com", "ES")))
        db.articleDao().insertMissing(listOf(ArticleEntity("a", "s", "guid:a", "https://example.com/a", "Title", "Summary", "ES", 1, 2,
            contentText = "Full offline content", extractionStatus = ExtractionStatus.EXTRACTED, isRead = true, readAt = 3, isSaved = true, savedAt = 4)))
        val repository = com.example.zeroedition.data.repository.RoomHubRepository(db)
        val key = repository.hide("a")
        assertTrue(repository.restore(key))
        val article = db.articleDao().observeById("a").first()!!.article
        assertTrue(article.isSaved && article.isRead)
        assertEquals(4L, article.savedAt)
        assertEquals(3L, article.readAt)
        assertEquals("Full offline content", article.contentText)
        assertEquals(ExtractionStatus.EXTRACTED, article.extractionStatus)
    }

    @Test fun hiddenArticlesStayOutOfEditionAfterRefreshAndCacheCleanup() = runBlocking {
        db.sourceDao().insertMissing(listOf(
            SourceEntity("s", "Source", "https://example.com/feed", "https://example.com", "example.com", "ES"),
            SourceEntity("other", "Other", "https://other.com/feed", "https://other.com", "other.com", "ES")))
        val store = RoomNewsStore(db)
        val source = store.sources(emptySet()).first { it.id == "s" }
        val feed = FeedDocument("Feed", null, listOf(
            FeedItem("saved", "https://example.com/a", "Saved", "Summary", 1),
            FeedItem("hidden", "https://example.com/b", "Hidden", "Summary", 1),
            FeedItem("visible", "https://example.com/c", "Visible", "Summary", 30)))
        val download = Download(byteArrayOf(1), source.url)
        assertEquals(3, store.persist(source, feed, download, 20))
        val saved = db.articleDao().findByIdentity("s", "saved")!!
        val hidden = db.articleDao().findByIdentity("s", "hidden")!!
        store.store(saved.id, CleanArticle("Saved", "Offline text", null, null), ExtractionStatus.EXTRACTED, 21, true)
        val repository = com.example.zeroedition.data.repository.RoomHubRepository(db)
        repository.hide(saved.id)
        repository.hide(hidden.id)
        repository.hide(hidden.id) // Repeated taps are idempotent.
        assertEquals(listOf("Visible"), repository.edition(UserSettings(), null, 200).first().map { it.title })
        assertEquals(listOf("Visible"), db.articleDao().observeEdition(listOf("ES")).first().map { it.article.title })
        assertEquals(listOf("Visible"), db.articleDao().rankingCandidates(0, 1000).map { it.title })
        assertEquals("Offline text", repository.saved("", null, 200).first().single().let {
            db.articleDao().observeById(it.id).first()!!.article.contentText
        })
        assertFalse(db.articleDao().observeById(saved.id).first()!!.article.isRead)
        assertEquals(1, db.articleDao().deleteOldUnsaved(25))
        assertTrue(db.articleDao().isHidden("s", "hidden"))
        assertEquals(0, store.persist(source, feed, download, 30))
        assertNull(db.articleDao().findByIdentity("s", "hidden"))
        // The same identity from another source is an independent article.
        val other = store.sources(emptySet()).first { it.id == "other" }
        assertEquals(1, store.persist(other, feed.copy(items = listOf(feed.items[1])), download, 40))
        assertEquals(2, repository.edition(UserSettings(), null, 200).first().size)
    }

    @Test fun maintenancePrunesByAgeAndCountButAlwaysKeepsSaved() = runBlocking {
        db.sourceDao().insertMissing(listOf(SourceEntity("s", "Source", "https://example.com/feed", "https://example.com", "example.com", "ES")))
        val cutoff = 1000000000L
        fun article(id: String, at: Long, saved: Boolean = false) = ArticleEntity(id, "s", id,
            "https://example.com/$id", "Title", "Summary", "ES", at, at, isSaved = saved,
            clusterKey = "stale", relatedSourceCount = 8, relevanceBoost = 2.0)
        db.articleDao().insertMissing(listOf(article("old", cutoff - 1), article("saved", cutoff - 1, true),
            article("boundary", cutoff), article("new1", cutoff + 1), article("new2", cutoff + 2)))
        val store = RoomMaintenanceStore(db)
        val report = store.apply(listOf(ArticleRanking("new2", null, 1, 0.0)), cutoff, 2)
        assertEquals(1, report.deletedOld)
        assertEquals(1, report.deletedOverflow)
        assertNull(db.articleDao().observeById("old").first())
        assertNull(db.articleDao().observeById("boundary").first())
        assertNotNull(db.articleDao().observeById("saved").first())
        val saved = db.articleDao().observeById("saved").first()!!.article
        assertNull(saved.clusterKey)
        assertEquals(1, saved.relatedSourceCount)
        assertEquals(0.0, saved.relevanceBoost, 0.0)
        assertNotNull(db.articleDao().observeById("new1").first())
        assertNotNull(db.articleDao().observeById("new2").first())
    }

    @Test fun disabledAndBlockedSourcesDoNotBoostCoverageAndStaleRankingsAreCleared() = runBlocking {
        db.sourceDao().insertMissing(listOf(
            SourceEntity("s1", "One", "https://one.com/feed", "https://one.com", "one.com", "ES"),
            SourceEntity("s2", "Two", "https://two.com/feed", "https://two.com", "two.com", "ES")))
        db.articleDao().insertMissing(listOf("s1", "s2").map { source ->
            ArticleEntity(source, source, "id", "https://example.com/$source", "Gobierno aprueba nueva ley vivienda", "Summary", "ES", 100, 100)
        })
        val store = RoomMaintenanceStore(db)
        val ranker = HeadlineRanker()
        store.apply(ranker.rank(store.candidates(0, 1000)), 0, 10000)
        assertEquals(2, db.articleDao().observeById("s1").first()!!.article.relatedSourceCount)
        db.sourceDao().setPublisherBlocked("two.com", true)
        assertEquals(listOf("s1"), store.candidates(0, 1000).map { it.id })
        store.apply(ranker.rank(store.candidates(0, 1000)), 0, 10000)
        assertEquals(1, db.articleDao().observeById("s1").first()!!.article.relatedSourceCount)
        assertNull(db.articleDao().observeById("s2").first()!!.article.clusterKey)
        db.sourceDao().setEnabled("s1", false)
        assertTrue(store.candidates(0, 1000).isEmpty())
    }

    @Test fun synchronizationPreservesOfflineCopyAndConditionalMetadata() = runBlocking {
        db.topicDao().insertMissing(listOf(TopicEntity("tech", "Tecnología")))
        db.sourceDao().insertMissing(listOf(SourceEntity("s", "Source", "https://example.com/feed", "https://example.com", "example.com", "ES")))
        db.sourceDao().insertTopics(listOf(SourceTopicCrossRef("s", "tech")))
        val store = RoomNewsStore(db)
        val source = store.sources(emptySet()).single()
        val feed = FeedDocument("Feed", null, listOf(FeedItem("guid:1", "https://example.com/a", "Title", "Summary", 100)))
        val response = Download(byteArrayOf(1), source.url, "etag", "modified")
        assertEquals(1, store.persist(source, feed, response, 200))
        val id = db.articleDao().observeEdition(listOf("ES")).first().single().article.id
        store.store(id, CleanArticle("Clean", "Offline text", null, null), ExtractionStatus.EXTRACTED, 210, true)
        store.markRead(id, 220)
        assertEquals(0, store.persist(source, feed, response, 300))
        val saved = db.articleDao().observeSaved().first().single()
        assertEquals(id, saved.article.id)
        assertEquals("Offline text", saved.article.contentText)
        assertTrue(saved.article.isRead)
        assertEquals(listOf("tech"), saved.topics.map { it.id })
        val updated = store.sources(emptySet()).single()
        assertEquals("etag", updated.etag)
        store.notModified(updated, Download(ByteArray(0), source.url, notModified = true), 400)
        assertEquals("etag", store.sources(emptySet()).single().etag)
    }

    @Test fun seedIsIdempotentAndPreservesUserChoices() = runBlocking {
        val seeder = CatalogSeeder(InstrumentationRegistry.getInstrumentation().targetContext, db)
        seeder.seed()
        val before = db.sourceDao().observeAll().first()
        assertTrue(before.size >= 25)
        assertTrue(before.all { it.topics.isNotEmpty() })
        val source = before.first().source
        db.sourceDao().setEnabled(source.id, false)
        db.sourceDao().setPublisherBlocked(source.publisherKey, true)
        seeder.seed()
        val after = db.sourceDao().observeAll().first()
        assertEquals(before.size, after.size)
        assertFalse(after.first { it.source.id == source.id }.source.isEnabled)
        assertTrue(after.filter { it.source.publisherKey == source.publisherKey }.all { it.source.isBlocked })
    }

    @Test fun duplicatesAndCleanupPreserveSavedContentAndRelations() = runBlocking {
        db.topicDao().insertMissing(listOf(TopicEntity("tech", "Tecnología")))
        db.sourceDao().insertMissing(listOf(SourceEntity("s", "Source", "https://example.com/rss", "https://example.com", "example.com", "ES")))
        val article = ArticleEntity("a", "s", "guid", "https://example.com/a", "Título", "Resumen", "ES", 1, 2,
            contentText = "Texto offline", isRead = true, isSaved = true, savedAt = 3)
        db.articleDao().insertMissing(listOf(article, article.copy(id = "other", isSaved = false)))
        db.articleDao().insertTopics(listOf(ArticleTopicCrossRef("a", "tech")))
        assertEquals(1, db.articleDao().observeSaved().first().size)
        db.articleDao().insertMissing(listOf(article.copy(isRead = false, isSaved = false, contentText = null)))
        assertEquals(0, db.articleDao().deleteOldUnsaved(100))
        val saved = db.articleDao().observeSaved(query = "offline", topicId = "tech").first().single()
        assertTrue(saved.article.isRead)
        assertEquals("Texto offline", saved.article.contentText)
        db.sourceDao().setPublisherBlocked("example.com", true)
        assertTrue(db.articleDao().observeEdition(listOf("ES")).first().isEmpty())
        assertEquals(1, db.articleDao().observeSaved().first().size)
        db.articleDao().setSaved("a", false, 4)
        assertEquals(1, db.articleDao().deleteOldUnsaved(100))
        assertNull(db.articleDao().observeById("a").first())
    }
}
