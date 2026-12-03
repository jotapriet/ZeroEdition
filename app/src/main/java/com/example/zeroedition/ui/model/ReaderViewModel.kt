package com.example.zeroedition.ui.model

import androidx.lifecycle.ViewModel
import com.example.zeroedition.domain.model.ReaderArticle
import com.example.zeroedition.domain.repository.HubRepository
import com.example.zeroedition.domain.usecase.LoadArticle
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class ReaderState(val article: ReaderArticle? = null, val loading: Boolean = true,
    val busy: Boolean = false, val error: String? = null)
private enum class ReaderAction { LOAD, SAVE, READ }
class ReaderViewModel(private val id: String, private val load: LoadArticle, private val repository: HubRepository) : ViewModel() {
    private val mutableState = MutableStateFlow(ReaderState())
    val state = mutableState.asStateFlow()
    private val actions = MutableSharedFlow<ReaderAction>(extraBufferCapacity = 2)
    private var failedAction: ReaderAction? = null
    suspend fun foreground() {
        actions.onStart { emit(ReaderAction.LOAD) }.collect { action ->
            try {
                mutableState.update { it.copy(error = null) }
                when (action) {
                    ReaderAction.LOAD -> {
                        mutableState.update { it.copy(loading = it.article == null, error = null) }
                        val article = load(id)
                        mutableState.value = ReaderState(article, loading = false)
                    }
                    ReaderAction.SAVE -> {
                        val article = mutableState.value.article ?: return@collect
                        mutableState.update { it.copy(busy = true, error = null) }
                        if (article.isSaved) {
                            repository.unsave(id)
                            mutableState.update { it.copy(article = article.copy(isSaved = false)) }
                        } else {
                            val saved = load(id, save = true, markRead = false)
                            mutableState.update { it.copy(article = saved) }
                        }
                    }
                    ReaderAction.READ -> {
                        val article = mutableState.value.article ?: return@collect
                        repository.setRead(id, !article.isRead)
                        mutableState.update { it.copy(article = article.copy(isRead = !article.isRead)) }
                    }
                }
                failedAction = null
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) {
                failedAction = action
                mutableState.update { it.copy(error = error.message ?: "No se pudo completar la operación") }
            }
            finally { mutableState.update { it.copy(loading = false, busy = false) } }
        }
    }
    fun retry() { actions.tryEmit(failedAction ?: ReaderAction.LOAD) }
    fun save() { if (!state.value.busy) actions.tryEmit(ReaderAction.SAVE) }
    fun toggleRead() { actions.tryEmit(ReaderAction.READ) }
}
