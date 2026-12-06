package com.example.zeroedition.domain.repository

import com.example.zeroedition.domain.model.*
import kotlinx.coroutines.flow.Flow

interface HubRepository {
    fun topics(): Flow<List<TopicOption>>
    suspend fun addTopic(name: String): TopicOption
    fun sources(): Flow<List<SourceInfo>>
    fun edition(settings: UserSettings, topicId: String?, limit: Int): Flow<List<NewsCard>>
    fun coverage(query: CoverageQuery, settings: UserSettings): Flow<List<NewsCard>>
    fun saved(query: String, topicId: String?, limit: Int): Flow<List<NewsCard>>
    suspend fun setRead(id: String, read: Boolean)
    suspend fun markAllRead()
    suspend fun unsave(id: String)
    fun hidden(limit: Int): Flow<List<HiddenNews>>
    suspend fun hide(id: String): HiddenArticleKey
    /** Returns true when the restored article is available locally. */
    suspend fun restore(key: HiddenArticleKey): Boolean
    suspend fun setEnabled(id: String, enabled: Boolean)
    suspend fun blockPublisher(publisherKey: String, blocked: Boolean)
}
