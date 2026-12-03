package com.example.zeroedition.domain.model

data class FeedItem(val identity: String, val url: String, val title: String, val summary: String,
    val publishedAt: Long, val author: String? = null, val imageUrl: String? = null)
data class FeedDocument(val title: String, val websiteUrl: String?, val items: List<FeedItem>)
data class SyncSource(val id: String, val url: String, val language: String,
    val etag: String?, val lastModified: String?)
data class SourceSyncResult(val sourceId: String, val inserted: Int = 0,
    val unchanged: Boolean = false, val error: String? = null)
data class SyncReport(val results: List<SourceSyncResult>) {
    val inserted: Int get() = results.sumOf { it.inserted }
    val failures: Int get() = results.count { it.error != null }
}
data class Download(val bytes: ByteArray, val url: String, val etag: String? = null,
    val lastModified: String? = null, val notModified: Boolean = false)
data class CleanArticle(val title: String?, val text: String, val author: String?, val imageUrl: String?)
data class ReaderArticle(val id: String, val url: String, val title: String, val summary: String,
    val contentText: String?, val extractedTitle: String?, val author: String?, val imageUrl: String?,
    val status: ExtractionStatus, val isSaved: Boolean, val isRead: Boolean = false)
