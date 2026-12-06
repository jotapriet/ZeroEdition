package com.example.zeroedition

import com.example.zeroedition.domain.model.*
import com.example.zeroedition.domain.repository.*
import kotlinx.coroutines.flow.*

open class TestHubRepository : HubRepository {
    override suspend fun addTopic(name: String) = TopicOption("custom-test", name)
    override fun topics() = flowOf(emptyList<TopicOption>())
    override fun sources() = flowOf(emptyList<SourceInfo>())
    override fun edition(settings: UserSettings, topicId: String?, limit: Int) = flowOf(emptyList<NewsCard>())
    override fun coverage(query: CoverageQuery, settings: UserSettings) = flowOf(emptyList<NewsCard>())
    override fun saved(query: String, topicId: String?, limit: Int) = flowOf(emptyList<NewsCard>())
    override suspend fun setRead(id: String, read: Boolean) {}
    override suspend fun markAllRead() {}
    override suspend fun unsave(id: String) {}
    override fun hidden(limit: Int) = flowOf(emptyList<HiddenNews>())
    override suspend fun hide(id: String) = HiddenArticleKey("source", id)
    override suspend fun restore(key: HiddenArticleKey) = true
    override suspend fun setEnabled(id: String, enabled: Boolean) {}
    override suspend fun blockPublisher(publisherKey: String, blocked: Boolean) {}
}
class TestPreferences : UserPreferencesRepository {
    val state = MutableStateFlow(UserPreferences(UserSettings(topicIds = setOf("general")), onboardingCompleted = true))
    var failRead = false
    override val preferences = flow { if (failRead) throw java.io.IOException("No se pudieron leer los ajustes"); emitAll(state) }
    override suspend fun updateSettings(transform: (UserSettings) -> UserSettings) { state.update { it.copy(settings = transform(it.settings).validated()) } }
    override suspend fun completeOnboarding(settings: UserSettings) { state.update { it.copy(settings = settings, onboardingCompleted = true) } }
    override suspend fun recordRefresh(at: Long, successful: Boolean) { state.update { it.copy(lastRefreshAttemptAt = at, lastRefreshSuccessAt = if (successful) at else it.lastRefreshSuccessAt) } }
}
