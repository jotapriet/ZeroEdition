package com.example.zeroedition.domain.model

data class TopicOption(val id: String, val name: String)
data class SourceInfo(val id: String, val name: String, val language: String, val publisherKey: String,
    val feedUrl: String, val enabled: Boolean, val blocked: Boolean, val topics: List<TopicOption>, val lastError: String?)
/** Room projection omits extracted bodies from scrolling lists. */
data class NewsCard(val id: String, val sourceId: String, val sourceName: String, val publisherKey: String,
    val title: String, val summary: String, val imageUrl: String?, val publishedAt: Long, val language: String,
    val isRead: Boolean, val isSaved: Boolean, val relatedSourceCount: Int, val url: String,
    val clusterKey: String? = null, val coverageCount: Int = 1)

data class CoverageQuery(val articleId: String, val topicId: String? = null)
