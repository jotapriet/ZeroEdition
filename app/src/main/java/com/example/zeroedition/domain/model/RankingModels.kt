package com.example.zeroedition.domain.model

data class RankingCandidate(val id: String, val publisherKey: String, val language: String,
    val title: String, val publishedAt: Long)
data class ArticleRanking(val id: String, val clusterKey: String?, val relatedSourceCount: Int,
    /** Additive hours of freshness; bounded so coverage cannot overwhelm recency. */
    val relevanceBoost: Double) {
    fun score(publishedAt: Long): Double = publishedAt / 3600000.0 + relevanceBoost
}
data class MaintenanceReport(val ranked: Int, val deletedOld: Int, val deletedOverflow: Int)
