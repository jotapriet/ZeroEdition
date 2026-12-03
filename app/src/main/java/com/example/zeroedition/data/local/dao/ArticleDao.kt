package com.example.zeroedition.data.local.dao

import androidx.room.*
import com.example.zeroedition.data.local.entity.*
import com.example.zeroedition.domain.model.ExtractionStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface ArticleDao {
    @Query("""INSERT OR IGNORE INTO hidden_articles (sourceId, identityKey, hiddenAt,
        articleId, title, canonicalUrl, summary, language, publishedAt, isRead, readAt)
        SELECT sourceId, identityKey, :at, id, title, canonicalUrl, substr(summary, 1, 2000), language, publishedAt, isRead, readAt
        FROM articles WHERE id = :id""")
    suspend fun hide(id: String, at: Long)
    @Query("SELECT * FROM hidden_articles WHERE sourceId = :sourceId AND identityKey = :identityKey")
    suspend fun hiddenByIdentity(sourceId: String, identityKey: String): HiddenArticleEntity?
    @Query("DELETE FROM hidden_articles WHERE sourceId = :sourceId AND identityKey = :identityKey")
    suspend fun restoreHidden(sourceId: String, identityKey: String)
    @Query("UPDATE articles SET fetchedAt = :at WHERE id = :id")
    suspend fun renewCache(id: String, at: Long)
    @Query("""SELECT h.sourceId, h.identityKey, h.hiddenAt, s.name AS sourceName,
        COALESCE(NULLIF(a.title, ''), NULLIF(h.title, ''), 'Noticia oculta') AS title,
        (a.id IS NOT NULL OR (h.articleId != '' AND h.title != '' AND h.canonicalUrl != '')) AS canRestoreImmediately
        FROM hidden_articles h JOIN sources s ON s.id = h.sourceId
        LEFT JOIN articles a ON a.sourceId = h.sourceId AND a.identityKey = h.identityKey
        ORDER BY h.hiddenAt DESC, h.sourceId, h.identityKey LIMIT :limit""")
    fun observeHidden(limit: Int): Flow<List<com.example.zeroedition.data.local.HiddenArticleRow>>
    @Query("SELECT EXISTS(SELECT 1 FROM hidden_articles WHERE sourceId = :sourceId AND identityKey = :identityKey)")
    suspend fun isHidden(sourceId: String, identityKey: String): Boolean
    @Query("""WITH eligible AS (
        SELECT a.id, a.sourceId, a.publishedAt, a.isRead, a.clusterKey, a.relevanceBoost,
            lower(CASE WHEN lower(s.publisherKey) LIKE 'www.%' THEN substr(s.publisherKey, 5) ELSE s.publisherKey END) AS publisher
        FROM articles a JOIN sources s ON s.id = a.sourceId
        WHERE s.isEnabled = 1 AND s.isBlocked = 0 AND a.language IN (:languages)
        AND NOT EXISTS (SELECT 1 FROM hidden_articles h WHERE h.sourceId = a.sourceId AND h.identityKey = a.identityKey)
        AND (:allTopics = 1 OR EXISTS (SELECT 1 FROM article_topics t WHERE t.articleId = a.id AND t.topicId IN (:topicIds)))
        AND (:topicId IS NULL OR EXISTS (SELECT 1 FROM article_topics t WHERE t.articleId = a.id AND t.topicId = :topicId))
    ), totals AS (
        SELECT clusterKey, count(*) AS coverageCount, count(DISTINCT publisher) AS relatedSourceCount
        FROM eligible WHERE clusterKey IS NOT NULL GROUP BY clusterKey
    ), visible AS (
        SELECT * FROM eligible WHERE :hideRead = 0 OR isRead = 0
    ), newest AS (
        SELECT clusterKey, max(publishedAt) AS publishedAt FROM visible WHERE clusterKey IS NOT NULL GROUP BY clusterKey
    ), representatives AS (
        SELECT min(v.id) AS id FROM visible v JOIN newest n ON v.clusterKey = n.clusterKey AND v.publishedAt = n.publishedAt GROUP BY v.clusterKey
        UNION ALL SELECT id FROM visible WHERE clusterKey IS NULL
    )
    SELECT a.id, a.sourceId, s.name AS sourceName, s.publisherKey, a.title, a.summary,
        a.imageUrl, a.publishedAt, a.language, a.isRead, a.isSaved, a.canonicalUrl AS url, a.clusterKey,
        COALESCE(t.relatedSourceCount, 1) AS relatedSourceCount, COALESCE(t.coverageCount, 1) AS coverageCount
    FROM representatives r JOIN articles a ON a.id = r.id JOIN sources s ON s.id = a.sourceId
    LEFT JOIN totals t ON t.clusterKey = a.clusterKey
    ORDER BY (a.publishedAt / 3600000.0 + a.relevanceBoost) DESC, a.id LIMIT :limit""")
    fun observeCards(languages: List<String>, topicIds: List<String>, allTopics: Boolean, topicId: String?,
        hideRead: Boolean, limit: Int): Flow<List<com.example.zeroedition.domain.model.NewsCard>>

    @Query("""SELECT a.id, a.sourceId, s.name AS sourceName, s.publisherKey, a.title, a.summary,
        a.imageUrl, a.publishedAt, a.language, a.isRead, a.isSaved, a.canonicalUrl AS url, a.clusterKey,
        a.relatedSourceCount, 1 AS coverageCount FROM articles a JOIN sources s ON s.id = a.sourceId
        WHERE (a.id = :articleId OR a.clusterKey = (SELECT clusterKey FROM articles WHERE id = :articleId))
        AND s.isEnabled = 1 AND s.isBlocked = 0 AND a.language IN (:languages)
        AND NOT EXISTS (SELECT 1 FROM hidden_articles h WHERE h.sourceId = a.sourceId AND h.identityKey = a.identityKey)
        AND (:allTopics = 1 OR EXISTS (SELECT 1 FROM article_topics t WHERE t.articleId = a.id AND t.topicId IN (:topicIds)))
        AND (:topicId IS NULL OR EXISTS (SELECT 1 FROM article_topics t WHERE t.articleId = a.id AND t.topicId = :topicId))
        ORDER BY a.publishedAt DESC, a.id LIMIT 1000""")
    fun observeCoverage(articleId: String, languages: List<String>, topicIds: List<String>, allTopics: Boolean,
        topicId: String?): Flow<List<com.example.zeroedition.domain.model.NewsCard>>
    @Query("""SELECT a.id, a.sourceId, s.name AS sourceName, s.publisherKey, a.title, a.summary,
        a.imageUrl, a.publishedAt, a.language, a.isRead, a.isSaved, a.canonicalUrl AS url, a.relatedSourceCount, a.clusterKey, 1 AS coverageCount
        FROM articles a JOIN sources s ON s.id = a.sourceId WHERE a.isSaved = 1
        AND (:topicId IS NULL OR EXISTS (SELECT 1 FROM article_topics t WHERE t.articleId = a.id AND t.topicId = :topicId))
        AND (instr(lower(a.title), lower(:query)) > 0 OR instr(lower(COALESCE(a.contentText, a.summary)), lower(:query)) > 0)
        ORDER BY a.savedAt DESC, a.id LIMIT :limit""")
    fun observeSavedCards(query: String, topicId: String?, limit: Int): Flow<List<com.example.zeroedition.domain.model.NewsCard>>
    @Query("""SELECT a.id, s.publisherKey, a.language, a.title, a.publishedAt FROM articles a
        JOIN sources s ON s.id = a.sourceId WHERE a.publishedAt >= :since
        AND NOT EXISTS (SELECT 1 FROM hidden_articles h WHERE h.sourceId = a.sourceId AND h.identityKey = a.identityKey)
        AND s.isEnabled = 1 AND s.isBlocked = 0 ORDER BY a.publishedAt DESC, a.id LIMIT :limit""")
    suspend fun rankingCandidates(since: Long, limit: Int): List<com.example.zeroedition.data.local.RankingRow>
    @Query("UPDATE articles SET clusterKey = NULL, relatedSourceCount = 1, relevanceBoost = 0 WHERE clusterKey IS NOT NULL OR relatedSourceCount != 1 OR relevanceBoost != 0")
    suspend fun resetRankings()
    @Query("""DELETE FROM articles WHERE isSaved = 0 AND id IN
        (SELECT id FROM articles WHERE isSaved = 0 ORDER BY publishedAt DESC, id LIMIT -1 OFFSET :keep)""")
    suspend fun deleteOverflowUnsaved(keep: Int): Int
    @Transaction
    @Query("""SELECT a.* FROM articles a JOIN sources s ON s.id = a.sourceId
        WHERE s.isEnabled = 1 AND s.isBlocked = 0 AND (:hideRead = 0 OR a.isRead = 0)
        AND NOT EXISTS (SELECT 1 FROM hidden_articles h WHERE h.sourceId = a.sourceId AND h.identityKey = a.identityKey)
        AND a.language IN (:languages)
        AND (:topicId IS NULL OR EXISTS (SELECT 1 FROM article_topics t WHERE t.articleId = a.id AND t.topicId = :topicId))
        ORDER BY (a.publishedAt / 3600000.0 + a.relevanceBoost) DESC, a.id LIMIT :limit""")
    fun observeEdition(languages: List<String>, topicId: String? = null, hideRead: Boolean = false, limit: Int = 200): Flow<List<ArticleWithRelations>>

    @Transaction
    @Query("""SELECT a.* FROM articles a WHERE a.isSaved = 1
        AND (:topicId IS NULL OR EXISTS (SELECT 1 FROM article_topics t WHERE t.articleId = a.id AND t.topicId = :topicId))
        AND (instr(lower(a.title), lower(:query)) > 0 OR instr(lower(COALESCE(a.contentText, a.summary)), lower(:query)) > 0)
        ORDER BY a.savedAt DESC, a.id LIMIT :limit""")
    fun observeSaved(query: String = "", topicId: String? = null, limit: Int = 200): Flow<List<ArticleWithRelations>>

    @Transaction @Query("SELECT * FROM articles WHERE id = :id")
    fun observeById(id: String): Flow<ArticleWithRelations?>
    @Query("SELECT * FROM articles WHERE sourceId = :sourceId AND identityKey = :identityKey LIMIT 1")
    suspend fun findByIdentity(sourceId: String, identityKey: String): ArticleEntity?
    // IGNORE preserves read/saved state and extracted content across repeated synchronizations.
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMissing(articles: List<ArticleEntity>): List<Long>
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTopics(topics: List<ArticleTopicCrossRef>)
    @Query("UPDATE articles SET isRead = :read, readAt = CASE WHEN :read THEN :at ELSE NULL END WHERE id = :id")
    suspend fun setRead(id: String, read: Boolean, at: Long)
    @Query("UPDATE articles SET isRead = 1, readAt = :at WHERE isRead = 0 AND sourceId IN (SELECT id FROM sources WHERE isEnabled = 1 AND isBlocked = 0)")
    suspend fun markAllRead(at: Long)
    @Query("UPDATE articles SET isSaved = :saved, savedAt = CASE WHEN :saved THEN :at ELSE NULL END WHERE id = :id")
    suspend fun setSaved(id: String, saved: Boolean, at: Long)
    @Query("UPDATE articles SET contentText = :text, extractedTitle = :title, author = COALESCE(:author, author), imageUrl = COALESCE(:image, imageUrl), extractionStatus = :status, extractedAt = :at WHERE id = :id")
    suspend fun storeContent(id: String, text: String, title: String?, author: String?, image: String?, status: ExtractionStatus, at: Long)
    @Query("UPDATE articles SET clusterKey = :cluster, relatedSourceCount = :count, relevanceBoost = :boost WHERE id = :id")
    suspend fun updateRanking(id: String, cluster: String?, count: Int, boost: Double)
    @Query("SELECT * FROM articles WHERE publishedAt >= :since ORDER BY publishedAt DESC LIMIT :limit")
    suspend fun recentForRanking(since: Long, limit: Int = 1000): List<ArticleEntity>
    @Query("DELETE FROM articles WHERE isSaved = 0 AND publishedAt < :before AND fetchedAt < :before")
    suspend fun deleteOldUnsaved(before: Long): Int
}
