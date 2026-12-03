package com.example.zeroedition.domain.repository

import com.example.zeroedition.domain.model.*

interface NewsNetwork {
    suspend fun download(url: String, etag: String? = null, modified: String? = null): Download
}
interface FeedDecoder { fun parse(bytes: ByteArray, baseUrl: String, now: Long): FeedDocument }
interface ArticleExtractor { fun extract(bytes: ByteArray, baseUrl: String): CleanArticle }
interface SyncStore {
    suspend fun sources(languages: Set<String>): List<SyncSource>
    suspend fun persist(source: SyncSource, feed: FeedDocument, response: Download, now: Long): Int
    suspend fun notModified(source: SyncSource, response: Download, now: Long)
    suspend fun failure(sourceId: String, now: Long, message: String)
}
interface ReaderStore {
    suspend fun get(id: String): ReaderArticle
    suspend fun markRead(id: String, now: Long)
    /** Atomically persist content and, when requested, the saved state. */
    suspend fun store(id: String, content: CleanArticle, status: ExtractionStatus, now: Long, save: Boolean)
}
interface CustomSourceStore {
    suspend fun add(url: String, feed: FeedDocument, language: String, topicIds: Set<String>): String
}
