package com.example.zeroedition.domain.repository

import com.example.zeroedition.domain.model.*
import kotlinx.coroutines.flow.Flow

interface UserPreferencesRepository {
    val preferences: Flow<UserPreferences>
    suspend fun updateSettings(transform: (UserSettings) -> UserSettings)
    suspend fun completeOnboarding(settings: UserSettings)
    suspend fun recordRefresh(at: Long, successful: Boolean)
}
fun interface CatalogInitializer {
    suspend fun seed()
}
interface MaintenanceStore {
    suspend fun candidates(since: Long, limit: Int): List<RankingCandidate>
    /** Reset stale rankings, write current ones, prune unsaved articles; one transaction. */
    suspend fun apply(rankings: List<ArticleRanking>, before: Long, maxUnsaved: Int): MaintenanceReport
}
interface FeedSynchronizer {
    suspend operator fun invoke(languages: Set<String> = emptySet()): SyncReport
}
fun interface LocalMaintenance {
    suspend operator fun invoke(): MaintenanceReport
}
