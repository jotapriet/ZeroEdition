package com.example.zeroedition.data.local

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import com.example.zeroedition.data.repository.RoomHubRepository
import com.example.zeroedition.domain.model.UserSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class HiddenArticlesMigrationTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    @get:Rule val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), NewsDatabase::class.java)
    @After fun cleanup() { context.deleteDatabase(NAME) }

    @Test fun versionTwoHiddenRecordsAreBackfilledAndOrphansCanBeUnblocked() = runBlocking {
        helper.createDatabase(NAME, 2).apply {
            execSQL("""INSERT INTO sources (id,name,feedUrl,websiteUrl,publisherKey,language,isEnabled,isBlocked,isCustom)
                VALUES ('s','Source','https://example.com/feed','https://example.com','example.com','ES',1,0,0)""")
            execSQL("""INSERT INTO articles (id,sourceId,identityKey,canonicalUrl,title,summary,language,publishedAt,fetchedAt,
                extractionStatus,isRead,isSaved,relatedSourceCount,relevanceBoost)
                VALUES ('a','s','guid:a','https://example.com/a','Old hidden title','RSS summary','ES',1,2,'NOT_ATTEMPTED',1,0,1,0)""")
            execSQL("INSERT INTO hidden_articles (sourceId,identityKey,hiddenAt) VALUES ('s','guid:a',3),('s','guid:orphan',4)")
            close()
        }
        helper.runMigrationsAndValidate(NAME, 3, true, MIGRATION_2_3).close()
        val db = Room.databaseBuilder(context, NewsDatabase::class.java, NAME).addMigrations(MIGRATION_1_2, MIGRATION_2_3).build()
        try {
            val repository = RoomHubRepository(db)
            val hidden = repository.hidden(200).first()
            assertEquals(2, hidden.size)
            assertEquals("Old hidden title", hidden.first { it.key.identityKey == "guid:a" }.title)
            assertFalse(hidden.first { it.key.identityKey == "guid:orphan" }.canRestoreImmediately)
            assertEquals(1, db.articleDao().deleteOldUnsaved(10))
            assertTrue(repository.restore(com.example.zeroedition.domain.model.HiddenArticleKey("s", "guid:a")))
            assertEquals("Old hidden title", db.articleDao().observeById("a").first()!!.article.title)
            assertFalse(repository.restore(com.example.zeroedition.domain.model.HiddenArticleKey("s", "guid:orphan")))
            assertTrue(repository.hidden(200).first().isEmpty())
        } finally { db.close() }
    }

    @Test fun upgradePreservesSavedContentAndHiddenDecisionSurvivesReopening() = runBlocking {
        helper.createDatabase(NAME, 1).apply {
            execSQL("""INSERT INTO sources (id,name,feedUrl,websiteUrl,publisherKey,language,isEnabled,isBlocked,isCustom)
                VALUES ('s','Source','https://example.com/feed','https://example.com','example.com','ES',1,0,0)""")
            execSQL("""INSERT INTO articles (id,sourceId,identityKey,canonicalUrl,title,summary,language,publishedAt,fetchedAt,
                contentText,extractionStatus,isRead,isSaved,relatedSourceCount,relevanceBoost)
                VALUES ('a','s','guid:a','https://example.com/a','Title','Summary','ES',1,2,'Offline text','EXTRACTED',1,1,1,0)""")
            close()
        }
        helper.runMigrationsAndValidate(NAME, 3, true, MIGRATION_1_2, MIGRATION_2_3).close()
        fun open() = Room.databaseBuilder(context, NewsDatabase::class.java, NAME).addMigrations(MIGRATION_1_2, MIGRATION_2_3).build()
        val first = open()
        try {
            val db = first
            val article = db.articleDao().observeById("a").first()!!.article
            assertEquals("Offline text", article.contentText)
            assertTrue(article.isSaved && article.isRead)
            val repository = RoomHubRepository(db)
            assertEquals(1, repository.edition(UserSettings(), null, 200).first().size)
            repository.hide("a")
            assertTrue(repository.edition(UserSettings(), null, 200).first().isEmpty())
            assertEquals(1, repository.saved("", null, 200).first().size)
        } finally { first.close() }
        val reopened = open()
        try {
            val db = reopened
            assertTrue(db.articleDao().isHidden("s", "guid:a"))
            assertTrue(RoomHubRepository(db).edition(UserSettings(), null, 200).first().isEmpty())
            assertEquals("Offline text", db.articleDao().observeById("a").first()!!.article.contentText)
        } finally { reopened.close() }
    }
    companion object { private const val NAME = "hidden-articles-migration-test.db" }
}
