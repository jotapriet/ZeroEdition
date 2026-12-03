package com.example.zeroedition.data.repository

import androidx.room.withTransaction
import com.example.zeroedition.data.local.NewsDatabase
import com.example.zeroedition.domain.model.*
import com.example.zeroedition.domain.repository.MaintenanceStore

class RoomMaintenanceStore(private val db: NewsDatabase) : MaintenanceStore {
    override suspend fun candidates(since: Long, limit: Int): List<RankingCandidate> =
        db.articleDao().rankingCandidates(since, limit).map {
            RankingCandidate(it.id, it.publisherKey, it.language, it.title, it.publishedAt)
        }
    override suspend fun apply(rankings: List<ArticleRanking>, before: Long, maxUnsaved: Int): MaintenanceReport = db.withTransaction {
        require(maxUnsaved > 0)
        db.articleDao().resetRankings()
        rankings.forEach { db.articleDao().updateRanking(it.id, it.clusterKey, it.relatedSourceCount, it.relevanceBoost) }
        val old = db.articleDao().deleteOldUnsaved(before)
        val overflow = db.articleDao().deleteOverflowUnsaved(maxUnsaved)
        MaintenanceReport(rankings.size, old, overflow)
    }
}
