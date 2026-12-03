package com.example.zeroedition.data.local.seed

import android.content.Context
import androidx.room.withTransaction
import com.example.zeroedition.data.local.NewsDatabase
import com.example.zeroedition.data.local.entity.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URI
import com.example.zeroedition.domain.repository.CatalogInitializer

@Serializable
data class SeedCatalog(val version: Int, val topics: List<SeedTopic>, val sources: List<SeedSource>)
@Serializable
data class SeedTopic(val id: String, val name: String, val sortOrder: Int)
@Serializable
data class SeedSource(val id: String, val name: String, val feedUrl: String, val websiteUrl: String,
    val publisherKey: String, val language: String, val topics: List<String>)

class CatalogSeeder(private val context: Context, private val database: NewsDatabase) : CatalogInitializer {
    /** Call on first foreground initialization, before reading sources. Safe to repeat. No network. */
    override suspend fun seed() = withContext(Dispatchers.IO) {
        val catalog = context.assets.open("catalog/sources.json").bufferedReader().use {
            Json.decodeFromString<SeedCatalog>(it.readText())
        }
        require(catalog.version in 1..2)
        val topicIds = catalog.topics.map { it.id }.toSet()
        require(topicIds.size == catalog.topics.size)
        require(catalog.sources.map { it.id }.distinct().size == catalog.sources.size)
        require(catalog.sources.map { it.feedUrl }.distinct().size == catalog.sources.size)
        catalog.sources.forEach { source ->
            require(source.topics.isNotEmpty() && source.topics.all { it in topicIds })
            require(source.language.matches(Regex("[A-Z]{2,3}")))
            listOf(source.feedUrl, source.websiteUrl).forEach { url ->
                val uri = URI(url)
                require(uri.scheme == "https" && !uri.host.isNullOrBlank() && uri.userInfo == null)
            }
        }
        database.withTransaction {
            database.topicDao().insertMissing(catalog.topics.map { TopicEntity(it.id, it.name, it.sortOrder) })
            database.sourceDao().insertMissing(catalog.sources.map {
                SourceEntity(it.id, it.name, it.feedUrl, it.websiteUrl, it.publisherKey, it.language,
                    isBlocked = database.sourceDao().isPublisherBlocked(it.publisherKey))
            })
            database.sourceDao().insertTopics(catalog.sources.flatMap { source ->
                source.topics.map { SourceTopicCrossRef(source.id, it) }
            })
        }
    }
}
