package com.example.zeroedition.ui.model

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.zeroedition.domain.model.*
import com.example.zeroedition.domain.repository.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.*

sealed interface NewsListState {
    data object Loading : NewsListState
    data class Ready(val articles: List<NewsCard>) : NewsListState
    data class Error(val message: String) : NewsListState
}
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class NewsListViewModel(private val repository: HubRepository, prefs: UserPreferencesRepository,
    private val savedMode: Boolean) : ViewModel() {
    val topic = MutableStateFlow<String?>(null)
    val query = MutableStateFlow("")
    private val limit = MutableStateFlow(200)
    private val revision = MutableStateFlow(0)
    private val inputs = combine(prefs.preferences, topic, query.debounce(250), limit) { p, t, q, l ->
        ListInputs(p.settings, t, q, l)
    }.distinctUntilChanged()
    val state: StateFlow<NewsListState> = revision.flatMapLatest { inputs.flatMapLatest { input ->
        val selected = input.topic
        val flow = if (savedMode) repository.saved(input.query.trim(), selected, input.limit)
            else repository.edition(input.settings, selected, input.limit)
        flow.map<List<NewsCard>, NewsListState> { NewsListState.Ready(it) }
            .onStart { emit(NewsListState.Loading) }
            .catch { emit(NewsListState.Error(it.message ?: "No se pudieron cargar las noticias")) }
    }.catch { emit(NewsListState.Error(it.message ?: "No se pudieron leer tus preferencias")) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), NewsListState.Loading)
    fun chooseTopic(id: String?) { topic.value = id; limit.value = 200 }
    fun search(text: String) { query.value = text.take(200); limit.value = 200 }
    fun loadMore() { limit.update { (it + 200).coerceAtMost(if (savedMode) 10000 else 2000) } }
    fun canLoadMore(size: Int) = size >= limit.value && size < if (savedMode) 10000 else 2000
    fun retry() { revision.update { it + 1 } }
    private data class ListInputs(val settings: UserSettings, val topic: String?, val query: String, val limit: Int)
}
