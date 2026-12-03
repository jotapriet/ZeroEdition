package com.example.zeroedition.data.local.dao

import androidx.room.*
import com.example.zeroedition.data.local.entity.*
import kotlinx.coroutines.flow.Flow

@Dao
interface SourceDao {
    @Query("SELECT topicId FROM source_topics WHERE sourceId = :sourceId")
    suspend fun topicIds(sourceId: String): List<String>
    @Query("SELECT EXISTS(SELECT 1 FROM sources WHERE feedUrl = :url)")
    suspend fun containsUrl(url: String): Boolean
    @Query("SELECT EXISTS(SELECT 1 FROM sources WHERE publisherKey = :publisher AND isBlocked = 1)")
    suspend fun isPublisherBlocked(publisher: String): Boolean
    @Transaction @Query("SELECT * FROM sources ORDER BY name")
    fun observeAll(): Flow<List<SourceWithTopics>>
    @Query("SELECT * FROM sources WHERE isEnabled = 1 AND isBlocked = 0")
    suspend fun activeSources(): List<SourceEntity>
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMissing(sources: List<SourceEntity>)
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTopics(topics: List<SourceTopicCrossRef>)
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCustom(source: SourceEntity)
    @Query("UPDATE sources SET isEnabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: String, enabled: Boolean)
    @Query("UPDATE sources SET isBlocked = :blocked WHERE publisherKey = :publisherKey")
    suspend fun setPublisherBlocked(publisherKey: String, blocked: Boolean)
    @Query("UPDATE sources SET lastAttemptAt = :attemptAt, lastError = :error WHERE id = :id")
    suspend fun recordAttempt(id: String, attemptAt: Long, error: String?)
    @Query("UPDATE sources SET lastSuccessAt = :at, lastError = NULL, etag = :etag, lastModified = :modified WHERE id = :id")
    suspend fun recordSuccess(id: String, at: Long, etag: String?, modified: String?)
}
