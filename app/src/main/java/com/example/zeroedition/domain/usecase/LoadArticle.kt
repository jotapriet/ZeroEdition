package com.example.zeroedition.domain.usecase

import com.example.zeroedition.domain.model.*
import com.example.zeroedition.domain.repository.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class LoadArticle(private val network: NewsNetwork, private val extractor: ArticleExtractor,
    private val store: ReaderStore, private val clock: () -> Long = System::currentTimeMillis,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO) {
    private val mutex = Mutex()
    /** Opening marks read; saving can reuse this entry point without marking read. */
    suspend operator fun invoke(id: String, save: Boolean = false, markRead: Boolean = true): ReaderArticle = mutex.withLock {
        withContext(dispatcher) {
            val article = store.get(id)
            if (markRead) store.markRead(id, clock())
            val cached = article.contentText?.takeIf {
                it.isNotBlank() && (article.status == ExtractionStatus.EXTRACTED || article.isSaved)
            }
            val content: CleanArticle
            val status: ExtractionStatus
            if (cached != null) {
                content = CleanArticle(article.extractedTitle ?: article.title, cached, article.author, article.imageUrl)
                status = article.status
            } else {
                val extracted = try {
                    val response = network.download(article.url)
                    extractor.extract(response.bytes, response.url)
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Exception) { null }
                content = extracted ?: CleanArticle(article.title,
                    article.summary.ifBlank { article.title }, article.author, article.imageUrl)
                status = if (extracted == null) ExtractionStatus.RSS_FALLBACK else ExtractionStatus.EXTRACTED
            }
            // Retry an unsaved RSS fallback on a later open, but saved fallback remains usable offline.
            if (cached == null || save) store.store(id, content, status, clock(), save)
            store.get(id)
        }
    }
}
