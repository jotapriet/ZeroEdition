package com.example.zeroedition.data.repository

import androidx.room.withTransaction
import com.example.zeroedition.data.local.NewsDatabase
import com.example.zeroedition.data.local.entity.*
import com.example.zeroedition.data.remote.UrlPolicy
import com.example.zeroedition.domain.model.*
import com.example.zeroedition.domain.repository.*
import kotlinx.coroutines.flow.first
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.security.MessageDigest

class RoomNewsStore(private val db: NewsDatabase) : SyncStore, ReaderStore, CustomSourceStore {
    override suspend fun sources(languages: Set<String>): List<SyncSource> = db.sourceDao().activeSources()
        .filter { languages.isEmpty() || it.language in languages }
        .map { SyncSource(it.id, it.feedUrl, it.language, it.etag, it.lastModified) }

    override suspend fun persist(source: SyncSource, feed: FeedDocument, response: Download, now: Long): Int = db.withTransaction {
        val topicIds = db.sourceDao().topicIds(source.id)
        var inserted = 0
        for (item in feed.items) {
            if (db.articleDao().isHidden(source.id, item.identity)) continue
            val existing = db.articleDao().findByIdentity(source.id, item.identity)
            val id = existing?.id ?: stableId("article", source.id + "\u0000" + item.identity)
            if (existing == null) {
                val article = ArticleEntity(id, source.id, item.identity, item.url, item.title, item.summary,
                    source.language, item.publishedAt, now, item.author, item.imageUrl)
                if (db.articleDao().insertMissing(listOf(article)).single() != -1L) inserted++
            }
            db.articleDao().insertTopics(topicIds.map { ArticleTopicCrossRef(id, it) })
        }
        db.sourceDao().recordAttempt(source.id, now, null)
        db.sourceDao().recordSuccess(source.id, now, response.etag, response.lastModified)
        inserted
    }
    override suspend fun notModified(source: SyncSource, response: Download, now: Long) = db.withTransaction {
        db.sourceDao().recordAttempt(source.id, now, null)
        db.sourceDao().recordSuccess(source.id, now, response.etag ?: source.etag, response.lastModified ?: source.lastModified)
    }
    override suspend fun failure(sourceId: String, now: Long, message: String) = db.sourceDao().recordAttempt(sourceId, now, message)
    override suspend fun get(id: String): ReaderArticle {
        val a = db.articleDao().observeById(id).first()?.article ?: throw NoSuchElementException("Artículo no encontrado")
        return ReaderArticle(a.id, a.canonicalUrl, a.title, a.summary, a.contentText, a.extractedTitle,
            a.author, a.imageUrl, a.extractionStatus, a.isSaved, a.isRead)
    }
    override suspend fun markRead(id: String, now: Long) = db.articleDao().setRead(id, true, now)
    override suspend fun store(id: String, content: CleanArticle, status: ExtractionStatus, now: Long, save: Boolean) = db.withTransaction {
        require(db.articleDao().observeById(id).first() != null) { "Artículo no encontrado" }
        db.articleDao().storeContent(id, content.text, content.title, content.author, content.imageUrl, status, now)
        if (save) db.articleDao().setSaved(id, true, now)
    }
    override suspend fun add(url: String, feed: FeedDocument, language: String, topicIds: Set<String>): String = db.withTransaction {
        val available = db.topicDao().observeAll().first().map { it.id }.toSet()
        require(topicIds.all { it in available }) { "Tema desconocido" }
        val canonical = UrlPolicy.canonical(url)
        require(!db.sourceDao().containsUrl(canonical)) { "Esta fuente ya existe" }
        val id = stableId("source", canonical)
        val publisher = canonical.toHttpUrl().host.removePrefix("www.")
        val blocked = db.sourceDao().isPublisherBlocked(publisher)
        db.sourceDao().insertCustom(SourceEntity(id, feed.title, canonical,
            feed.websiteUrl ?: canonical.toHttpUrl().newBuilder().encodedPath("/").query(null).build().toString(),
            publisher, language, isBlocked = blocked, isCustom = true))
        db.sourceDao().insertTopics(topicIds.map { SourceTopicCrossRef(id, it) })
        id
    }
    private fun stableId(prefix: String, input: String): String = prefix + ":" +
        MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
}
