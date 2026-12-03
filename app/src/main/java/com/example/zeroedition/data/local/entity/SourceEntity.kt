package com.example.zeroedition.data.local.entity

import androidx.room.*

@Entity(tableName = "sources", indices = [Index(value = ["feedUrl"], unique = true), Index("publisherKey"), Index("language")])
data class SourceEntity(
    @PrimaryKey val id: String,
    val name: String,
    val feedUrl: String,
    val websiteUrl: String,
    val publisherKey: String,
    val language: String,
    val isEnabled: Boolean = true,
    val isBlocked: Boolean = false,
    val isCustom: Boolean = false,
    val lastAttemptAt: Long? = null,
    val lastSuccessAt: Long? = null,
    val etag: String? = null,
    val lastModified: String? = null,
    val lastError: String? = null
)

@Entity(tableName = "source_topics", primaryKeys = ["sourceId", "topicId"],
    foreignKeys = [ForeignKey(entity = SourceEntity::class, parentColumns = ["id"], childColumns = ["sourceId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = TopicEntity::class, parentColumns = ["id"], childColumns = ["topicId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("topicId")])
data class SourceTopicCrossRef(val sourceId: String, val topicId: String)

data class SourceWithTopics(
    @Embedded val source: SourceEntity,
    @Relation(parentColumn = "id", entityColumn = "id", associateBy = Junction(SourceTopicCrossRef::class, parentColumn = "sourceId", entityColumn = "topicId"))
    val topics: List<TopicEntity>
)
