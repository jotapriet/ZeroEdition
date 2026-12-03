package com.example.zeroedition.ui.model

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.zeroedition.domain.model.HiddenNews
import com.example.zeroedition.domain.repository.HubRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*

sealed interface HiddenNewsState {
    data object Loading : HiddenNewsState
    data class Ready(val articles: List<HiddenNews>) : HiddenNewsState
    data class Error(val message: String) : HiddenNewsState
}
@OptIn(ExperimentalCoroutinesApi::class)
class HiddenNewsViewModel(private val repository: HubRepository) : ViewModel() {
    private val limit = MutableStateFlow(200)
    private val revision = MutableStateFlow(0)
    val state: StateFlow<HiddenNewsState> = revision.flatMapLatest {
        limit.flatMapLatest { count -> repository.hidden(count)
            .map<List<HiddenNews>, HiddenNewsState> { HiddenNewsState.Ready(it) }
            .onStart { emit(HiddenNewsState.Loading) }
        }.catch { emit(HiddenNewsState.Error(it.message ?: "No se pudieron cargar las noticias ocultas")) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HiddenNewsState.Loading)
    fun retry() { revision.update { it + 1 } }
    fun loadMore() { limit.update { (it + 200).coerceAtMost(10000) } }
    fun canLoadMore(size: Int) = size >= limit.value && size < 10000
}
