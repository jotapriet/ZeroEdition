package com.example.zeroedition.ui.model

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.zeroedition.domain.model.*
import com.example.zeroedition.domain.repository.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*

@OptIn(ExperimentalCoroutinesApi::class)
class CoverageViewModel(private val query: CoverageQuery, private val repository: HubRepository,
    preferences: UserPreferencesRepository) : ViewModel() {
    private val revision = MutableStateFlow(0)
    val state: StateFlow<NewsListState> = revision.flatMapLatest {
        preferences.preferences.map { it.settings }.distinctUntilChanged().flatMapLatest { settings ->
            repository.coverage(query, settings).map<List<NewsCard>, NewsListState> { NewsListState.Ready(it) }
        }.onStart { emit(NewsListState.Loading) }
            .catch { emit(NewsListState.Error(it.message ?: "No se pudo cargar la cobertura")) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), NewsListState.Loading)
    fun retry() { revision.update { it + 1 } }
}
