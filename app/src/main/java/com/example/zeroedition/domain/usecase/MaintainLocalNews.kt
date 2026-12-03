package com.example.zeroedition.domain.usecase

import com.example.zeroedition.domain.model.MaintenanceReport
import com.example.zeroedition.domain.ranking.HeadlineRanker
import com.example.zeroedition.domain.repository.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class MaintainLocalNews(private val store: MaintenanceStore, private val ranker: HeadlineRanker,
    private val clock: () -> Long = System::currentTimeMillis,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default) : LocalMaintenance {
    private val mutex = Mutex()
    override suspend operator fun invoke(): MaintenanceReport = mutex.withLock {
        withContext(dispatcher) {
            val now = clock()
            val candidates = store.candidates((now - RANKING_AGE).coerceAtLeast(0), HeadlineRanker.MAX_CANDIDATES)
            ensureActive()
            val rankings = ranker.rank(candidates)
            ensureActive()
            store.apply(rankings, (now - RETENTION).coerceAtLeast(0), MAX_UNSAVED)
        }
    }
    companion object {
        const val RETENTION = 7 * 24 * 60 * 60 * 1000L
        const val RANKING_AGE = 48 * 60 * 60 * 1000L
        const val MAX_UNSAVED = 10000
    }
}
