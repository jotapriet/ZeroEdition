package com.example.zeroedition.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""CREATE TABLE IF NOT EXISTS hidden_articles (
            sourceId TEXT NOT NULL, identityKey TEXT NOT NULL, hiddenAt INTEGER NOT NULL,
            PRIMARY KEY(sourceId, identityKey),
            FOREIGN KEY(sourceId) REFERENCES sources(id) ON UPDATE NO ACTION ON DELETE CASCADE)""")
    }
}

val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        listOf("articleId", "title", "canonicalUrl", "summary", "language").forEach {
            db.execSQL("ALTER TABLE hidden_articles ADD COLUMN $it TEXT NOT NULL DEFAULT ''")
        }
        db.execSQL("ALTER TABLE hidden_articles ADD COLUMN publishedAt INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE hidden_articles ADD COLUMN isRead INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE hidden_articles ADD COLUMN readAt INTEGER DEFAULT NULL")
        // Backfill existing decisions while their article metadata is still cached.
        val fields = mapOf("articleId" to "a.id", "title" to "a.title", "canonicalUrl" to "a.canonicalUrl",
            "summary" to "substr(a.summary, 1, 2000)", "language" to "a.language",
            "publishedAt" to "a.publishedAt", "isRead" to "a.isRead", "readAt" to "a.readAt")
        val assignments = fields.entries.joinToString(", ") { (column, value) ->
            "$column = (SELECT $value FROM articles a WHERE a.sourceId = hidden_articles.sourceId AND a.identityKey = hidden_articles.identityKey)"
        }
        db.execSQL("""UPDATE hidden_articles SET $assignments WHERE EXISTS
            (SELECT 1 FROM articles a WHERE a.sourceId = hidden_articles.sourceId AND a.identityKey = hidden_articles.identityKey)""")
    }
}
