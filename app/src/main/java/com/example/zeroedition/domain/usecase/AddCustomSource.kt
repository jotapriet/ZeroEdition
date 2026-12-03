package com.example.zeroedition.domain.usecase

import com.example.zeroedition.domain.repository.*
import kotlinx.coroutines.*

class AddCustomSource(private val network: NewsNetwork, private val decoder: FeedDecoder,
    private val store: CustomSourceStore, private val clock: () -> Long = System::currentTimeMillis,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO) {
    suspend operator fun invoke(url: String, language: String, topics: Set<String>): String = withContext(dispatcher) {
        require(language.matches(Regex("[A-Z]{2,3}"))) { "Idioma inválido" }
        require(topics.isNotEmpty()) { "Selecciona al menos un tema" }
        val response = network.download(url.trim())
        val feed = decoder.parse(response.bytes, response.url, clock())
        require(feed.title.isNotBlank()) { "El feed no contiene título" }
        store.add(response.url, feed, language, topics)
    }
}
