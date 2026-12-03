package com.example.zeroedition.domain.usecase

import com.example.zeroedition.domain.model.*
import com.example.zeroedition.domain.repository.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit

/** Low-level network synchronization; RefreshNews applies foreground interval and maintenance. */
class SyncFeeds(private val network: NewsNetwork, private val decoder: FeedDecoder,
    private val store: SyncStore, private val clock: () -> Long = System::currentTimeMillis,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val sourceTimeoutMillis: Long = 25000) : FeedSynchronizer {
    private val mutex = Mutex()
    private val permits = Semaphore(4)
    override suspend operator fun invoke(languages: Set<String>): SyncReport = mutex.withLock {
        withContext(dispatcher) {
            supervisorScope {
                store.sources(languages).map { source -> async {
                    permits.withPermit {
                        try {
                            withTimeoutOrNull(sourceTimeoutMillis) {
                                val now = clock()
                                val response = network.download(source.url, source.etag, source.lastModified)
                                if (response.notModified) {
                                    store.notModified(source, response, now)
                                    SourceSyncResult(source.id, unchanged = true)
                                } else {
                                    val feed = decoder.parse(response.bytes, response.url, now)
                                    SourceSyncResult(source.id, inserted = store.persist(source, feed, response, now))
                                }
                            } ?: failed(source.id, "Tiempo de espera agotado")
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (error: Exception) {
                            failed(source.id, error.message?.take(250) ?: "Error de sincronización")
                        }
                    }
                } }.awaitAll().let(::SyncReport)
            }
        }
    }
    private suspend fun failed(id: String, message: String): SourceSyncResult {
        try { store.failure(id, clock(), message) }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { /* A database failure for one source must not cancel other feeds. */ }
        return SourceSyncResult(id, error = message)
    }
}
