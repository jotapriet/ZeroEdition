package com.example.zeroedition.ui.model

import com.example.zeroedition.domain.model.NewsCard

enum class EmptyAction { REFRESH, SOURCES, EDITION, CLEAR_FILTERS }
sealed interface ListPanel {
    data object Loading : ListPanel
    data class Content(val articles: List<NewsCard>) : ListPanel
    data class Empty(val title: String, val body: String, val label: String, val action: EmptyAction) : ListPanel
    data class Failed(val message: String) : ListPanel
}
data class ListContext(val saved: Boolean, val refreshing: Boolean = false, val activeSources: Boolean = true,
    val filtered: Boolean = false, val failedSources: Int = 0, val refreshError: String? = null)

/** Pure presentation policy: remote failure never hides usable local articles. */
fun presentList(state: NewsListState, context: ListContext): ListPanel = when (state) {
    NewsListState.Loading -> ListPanel.Loading
    is NewsListState.Error -> ListPanel.Failed(state.message)
    is NewsListState.Ready -> when {
        state.articles.isNotEmpty() -> ListPanel.Content(state.articles)
        context.saved && context.filtered -> ListPanel.Empty("No encontramos coincidencias",
            "Prueba otra búsqueda o vuelve a mostrar todos los temas.", "Limpiar filtros", EmptyAction.CLEAR_FILTERS)
        context.saved -> ListPanel.Empty("Tus próximas lecturas, aquí",
            "Guarda una noticia desde Edición para leerla más tarde, incluso sin conexión.", "Explorar edición", EmptyAction.EDITION)
        !context.activeSources -> ListPanel.Empty("Sin fuentes activas",
            "Activa algún medio para tus idiomas y temas, o añade una fuente RSS.", "Revisar fuentes", EmptyAction.SOURCES)
        context.refreshing -> ListPanel.Loading
        context.refreshError != null || context.failedSources > 0 -> ListPanel.Failed(
            context.refreshError ?: "No se han podido consultar algunas fuentes. Revisa tu conexión o el estado de los medios.")
        context.filtered -> ListPanel.Empty("Sin noticias para estos filtros",
            "Prueba a mostrar las leídas o elige otro tema.", "Limpiar filtros", EmptyAction.CLEAR_FILTERS)
        else -> ListPanel.Empty("Tu edición está por llegar",
            "Aún no hay noticias disponibles. Puedes consultar tus fuentes de nuevo cuando quieras.", "Actualizar noticias", EmptyAction.REFRESH)
    }
}
