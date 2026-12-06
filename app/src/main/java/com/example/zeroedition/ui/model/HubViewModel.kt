package com.example.zeroedition.ui.model

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.zeroedition.domain.model.*
import com.example.zeroedition.domain.repository.*
import com.example.zeroedition.domain.usecase.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

sealed interface HubState {
    data object Loading : HubState
    data class Ready(val preferences: UserPreferences, val topics: List<TopicOption>, val sources: List<SourceInfo>) : HubState
    data class Error(val message: String) : HubState
}
data class AddFeedState(val running: Boolean = false, val error: String? = null, val completed: Int = 0)
data class HubNotice(val id: Long, val message: String, val undo: HiddenArticleKey? = null)
private sealed interface Command {
    data object Refresh : Command
    data class Save(val card: NewsCard) : Command
    data class Add(val url: String, val language: String, val topics: Set<String>) : Command
}
class HubViewModel(private val prefs: UserPreferencesRepository, private val repository: HubRepository,
    private val seeder: CatalogInitializer, private val refreshNews: RefreshNews, private val reader: LoadArticle,
    private val addSource: AddCustomSource, private val maintenance: LocalMaintenance) : ViewModel() {
    private val mutableState = MutableStateFlow<HubState>(HubState.Loading)
    val state = mutableState.asStateFlow()
    val refresh = refreshNews.state
    private val mutableNotice = MutableStateFlow<HubNotice?>(null)
    val notice = mutableNotice.asStateFlow()
    private var noticeSequence = 0L
    private val mutableRestoring = MutableStateFlow<Set<HiddenArticleKey>>(emptySet())
    val restoring = mutableRestoring.asStateFlow()
    private val mutableSaving = MutableStateFlow<Set<String>>(emptySet())
    val saving = mutableSaving.asStateFlow()
    private val mutableAdd = MutableStateFlow(AddFeedState())
    val adding = mutableAdd.asStateFlow()
    private val mutableTopicAdd = MutableStateFlow(AddFeedState())
    val addingTopic = mutableTopicAdd.asStateFlow()
    fun dismissTopicError() { mutableTopicAdd.update { it.copy(error = null) } }
    fun addTopic(name: String) {
        if (mutableTopicAdd.value.running) return
        mutableTopicAdd.update { it.copy(running = true, error = null) }
        viewModelScope.launch {
            try {
                val topic = repository.addTopic(name)
                prefs.updateSettings { settings ->
                    if (settings.topicIds.isEmpty()) settings else settings.copy(topicIds = settings.topicIds + topic.id)
                }
                mutableTopicAdd.update { it.copy(completed = it.completed + 1) }
                notify("Tema creado. Añade una fuente RSS y selecciona este tema")
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) { mutableTopicAdd.update { it.copy(error = message(error)) } }
            finally { mutableTopicAdd.update { it.copy(running = false) } }
        }
    }
    private val mutableOnboarding = MutableStateFlow(false)
    val onboardingBusy = mutableOnboarding.asStateFlow()
    private val commands = MutableSharedFlow<Command>(extraBufferCapacity = 16)
    private var startup: Job? = null
    init { retry() }
    fun retry() {
        startup?.cancel()
        startup = viewModelScope.launch {
            mutableState.value = HubState.Loading
            try {
                seeder.seed()
                combine(prefs.preferences, repository.topics(), repository.sources()) { p, topics, sources -> HubState.Ready(p, topics, sources) }
                    .collect { mutableState.value = it }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) { mutableState.value = HubState.Error(message(error)) }
        }
    }
    /** Activity repeatOnLifecycle(STARTED) owns this scope, including all user-triggered downloads. */
    suspend fun foreground(): Unit = supervisorScope {
        launch { handleRefresh(false) }
        commands.collect { command -> launch {
            when (command) {
                Command.Refresh -> if (!refresh.value.running) handleRefresh(true)
                is Command.Save -> {
                    if (command.card.id in mutableSaving.value) return@launch
                    mutableSaving.update { it + command.card.id }
                    try { reader(command.card.id, save = true, markRead = false); notify("Artículo guardado para leer sin conexión") }
                    catch (cancelled: CancellationException) { throw cancelled }
                    catch (error: Exception) { notify(message(error)) }
                    finally { mutableSaving.update { it - command.card.id } }
                }
                is Command.Add -> {
                    if (mutableAdd.value.running) return@launch
                    mutableAdd.update { it.copy(running = true, error = null) }
                    try {
                        addSource(command.url, command.language, command.topics)
                        mutableAdd.update { it.copy(completed = it.completed + 1) }
                        notify("Fuente añadida. Actualiza la edición para descargar sus noticias")
                    } catch (cancelled: CancellationException) { throw cancelled }
                    catch (error: Exception) { mutableAdd.update { it.copy(error = message(error)) } }
                    finally { mutableAdd.update { it.copy(running = false) } }
                }
            }
        } }
    }
    private suspend fun handleRefresh(manual: Boolean) {
        val result = if (manual) refreshNews.manual() else refreshNews.onOpen()
        when {
            result.errors.isNotEmpty() -> notify(result.errors.joinToString(" · "))
            (result.sync?.failures ?: 0) > 0 -> notify("${result.sync!!.failures} fuentes no se han actualizado. Puedes consultar el detalle en Fuentes")
            manual && result.reason == RefreshReason.COMPLETED -> notify("Edición actualizada · ${result.sync?.inserted ?: 0} noticias nuevas")
        }
    }
    fun refresh() { commands.tryEmit(Command.Refresh) }
    fun save(card: NewsCard) {
        if (card.isSaved) local { repository.unsave(card.id) } else commands.tryEmit(Command.Save(card))
    }
    fun addFeed(url: String, language: String, topics: Set<String>) { commands.tryEmit(Command.Add(url, language, topics)) }
    fun dismissAddError() { mutableAdd.update { it.copy(error = null) } }
    fun finishOnboarding(settings: UserSettings) {
        if (mutableOnboarding.value) return
        mutableOnboarding.value = true
        viewModelScope.launch {
            try { prefs.completeOnboarding(settings); refresh() }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) { notify(message(error)) }
            finally { mutableOnboarding.value = false }
        }
    }
    fun updateSettings(transform: (UserSettings) -> UserSettings) = local { prefs.updateSettings(transform) }
    fun setRead(card: NewsCard) = local { repository.setRead(card.id, !card.isRead) }
    fun hide(card: NewsCard) = local {
        val key = repository.hide(card.id)
        mutableNotice.value = HubNotice(++noticeSequence, "Noticia oculta", undo = key)
        maintenance()
    }
    fun restoreHidden(key: HiddenArticleKey) {
        if (key in mutableRestoring.value) return
        mutableRestoring.update { it + key }
        viewModelScope.launch {
            try {
                val available = repository.restore(key)
                notify(if (available) "Noticia restaurada" else "Ocultación retirada. Actualiza la fuente para recuperar la noticia")
                maintenance()
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) { notify(message(error)) }
            finally { mutableRestoring.update { it - key } }
        }
    }
    fun markAllRead() = local { repository.markAllRead(); notify("Todas las noticias marcadas como leídas") }
    fun setEnabled(source: SourceInfo, enabled: Boolean) = local { repository.setEnabled(source.id, enabled); maintenance() }
    fun block(key: String, blocked: Boolean) = local { repository.blockPublisher(key, blocked); maintenance() }
    private fun local(action: suspend () -> Unit) { viewModelScope.launch {
        try { action() } catch (cancelled: CancellationException) { throw cancelled }
        catch (error: Exception) { notify(message(error)) }
    } }
    fun dismissNotice(id: Long) { mutableNotice.update { if (it?.id == id) null else it } }
    fun notify(message: String) { mutableNotice.value = HubNotice(++noticeSequence, message) }
    private fun message(error: Exception) = error.message?.take(250) ?: "No se pudo completar la operación"
}
