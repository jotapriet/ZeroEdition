package com.example.zeroedition.data.repository

import com.example.zeroedition.data.local.NewsDatabase
import com.example.zeroedition.data.local.entity.ArticleEntity
import com.example.zeroedition.data.local.entity.ArticleTopicCrossRef
import androidx.room.withTransaction
import com.example.zeroedition.domain.model.*
import com.example.zeroedition.domain.repository.HubRepository
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first

class RoomHubRepository(private val db: NewsDatabase) : HubRepository {
    override suspend fun addTopic(name: String): TopicOption = db.withTransaction {
        val cleaned = name.trim().replace(Regex("\\s+"), " ")
        require(cleaned.length in 1..60) { "El tema debe tener entre 1 y 60 caracteres" }
        val existing = db.topicDao().observeAll().first()
        require(existing.none { it.name.equals(cleaned, ignoreCase = true) }) { "Ya existe un tema con ese nombre" }
        val topic = com.example.zeroedition.data.local.entity.TopicEntity(
            "custom-${java.util.UUID.randomUUID()}", cleaned, (existing.maxOfOrNull { it.sortOrder } ?: 0) + 1)
        db.topicDao().insertMissing(listOf(topic))
        TopicOption(topic.id, topic.name)
    }
    override fun topics() = db.topicDao().observeAll().map { list -> list.map { TopicOption(it.id, it.name) } }
    override fun sources() = db.sourceDao().observeAll().map { list -> list.map {
        val s = it.source
        SourceInfo(s.id, s.name, s.language, s.publisherKey, s.feedUrl, s.isEnabled, s.isBlocked,
            it.topics.map { t -> TopicOption(t.id, t.name) }, s.lastError)
    } }
    override fun edition(settings: UserSettings, topicId: String?, limit: Int) = db.articleDao().observeCards(
        settings.languages.toList(), settings.topicIds.toList(), settings.topicIds.isEmpty() || topicId != null, topicId,
        settings.hideRead, limit.coerceIn(1, 2000))
    override fun coverage(query: CoverageQuery, settings: UserSettings) = db.articleDao().observeCoverage(query.articleId,
        settings.languages.toList(), settings.topicIds.toList(), settings.topicIds.isEmpty() || query.topicId != null, query.topicId)
    override fun saved(query: String, topicId: String?, limit: Int) =
        db.articleDao().observeSavedCards(query.take(200), topicId, limit.coerceIn(1, 10000))
    override suspend fun setRead(id: String, read: Boolean) = db.articleDao().setRead(id, read, System.currentTimeMillis())
    override suspend fun markAllRead() = db.articleDao().markAllRead(System.currentTimeMillis())
    override suspend fun unsave(id: String) = db.articleDao().setSaved(id, false, System.currentTimeMillis())
    override fun hidden(limit: Int) = db.articleDao().observeHidden(limit.coerceIn(1, 10000)).map { rows ->
        rows.map { HiddenNews(HiddenArticleKey(it.sourceId, it.identityKey), it.title, it.sourceName, it.hiddenAt, it.canRestoreImmediately) }
    }
    override suspend fun hide(id: String): HiddenArticleKey = db.withTransaction {
        val article = db.articleDao().observeById(id).first()?.article ?: throw NoSuchElementException("La noticia ya no está disponible")
        db.articleDao().hide(id, System.currentTimeMillis())
        HiddenArticleKey(article.sourceId, article.identityKey)
    }
    override suspend fun restore(key: HiddenArticleKey): Boolean = db.withTransaction {
        val dao = db.articleDao()
        val snapshot = dao.hiddenByIdentity(key.sourceId, key.identityKey)
        var article = dao.findByIdentity(key.sourceId, key.identityKey)
        val now = System.currentTimeMillis()
        if (article == null && snapshot != null && snapshot.articleId.isNotBlank() && snapshot.title.isNotBlank() && snapshot.canonicalUrl.isNotBlank()) {
            val recovered = ArticleEntity(snapshot.articleId, key.sourceId, key.identityKey, snapshot.canonicalUrl,
                snapshot.title, snapshot.summary, snapshot.language, snapshot.publishedAt, now,
                isRead = snapshot.isRead, readAt = snapshot.readAt)
            dao.insertMissing(listOf(recovered))
            dao.insertTopics(db.sourceDao().topicIds(key.sourceId).map { ArticleTopicCrossRef(recovered.id, it) })
            article = recovered
        }
        if (article != null) dao.renewCache(article.id, now)
        dao.restoreHidden(key.sourceId, key.identityKey)
        article != null
    }
    override suspend fun setEnabled(id: String, enabled: Boolean) = db.sourceDao().setEnabled(id, enabled)
    override suspend fun blockPublisher(publisherKey: String, blocked: Boolean) = db.sourceDao().setPublisherBlocked(publisherKey, blocked)
}
