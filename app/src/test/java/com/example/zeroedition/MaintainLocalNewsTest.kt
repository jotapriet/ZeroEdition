package com.example.zeroedition

import com.example.zeroedition.domain.model.*
import com.example.zeroedition.domain.ranking.HeadlineRanker
import com.example.zeroedition.domain.repository.MaintenanceStore
import com.example.zeroedition.domain.usecase.MaintainLocalNews
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

class MaintainLocalNewsTest {
    @Test fun usesBoundedWindowAndSevenDayRetention() = runTest {
        val now = 2000000000L
        var applied = false
        val store = object : MaintenanceStore {
            override suspend fun candidates(since: Long, limit: Int): List<RankingCandidate> {
                assertEquals(now - MaintainLocalNews.RANKING_AGE, since)
                assertEquals(1000, limit)
                return listOf(RankingCandidate("a", "one", "ES", "Nueva noticia de tecnología local", now))
            }
            override suspend fun apply(rankings: List<ArticleRanking>, before: Long, maxUnsaved: Int): MaintenanceReport {
                assertEquals(now - 7 * 24 * 3600000L, before)
                assertEquals(10000, maxUnsaved)
                assertEquals("a", rankings.single().id)
                applied = true
                return MaintenanceReport(rankings.size, 4, 2)
            }
        }
        val result = MaintainLocalNews(store, HeadlineRanker(), { now }, StandardTestDispatcher(testScheduler))()
        assertTrue(applied)
        assertEquals(MaintenanceReport(1, 4, 2), result)
    }
}
