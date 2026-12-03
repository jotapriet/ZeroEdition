package com.example.zeroedition.data.local.entity

import androidx.room.*
import com.example.zeroedition.domain.model.ExtractionStatus

@Entity(tableName = "articles", foreignKeys = [ForeignKey(entity = SourceEntity::class,
    parentColumns = ["id"], childColumns = ["sourceId"], onDelete = ForeignKey.RESTRICT)],
    indices = [Index("sourceId"), Index(value = ["sourceId", "identityKey"], unique = true),
        Index("canonicalUrl"), Index("publishedAt"), Index(value = ["isSaved", "publishedAt"]),
        Index(value = ["isRead", "publishedAt"]), Index("clusterKey")])
data class ArticleEntity(
    @PrimaryKey val id: String,
    val sourceId: String,
    /** Feed GUID, or normalized URL when absent. Scoped to source. */
    val identityKey: String,
    val canonicalUrl: String,
    val title: String,
    val summary: String,
    val language: String,
    val publishedAt: Long,
    val fetchedAt: Long,
    val author: String? = null,
    val imageUrl: String? = null,
    /** Plain text, with paragraphs separated by blank lines; never executable HTML. */
    val contentText: String? = null,
    val extractedTitle: String? = null,
    val extractedAt: Long? = null,
    val extractionStatus: ExtractionStatus = ExtractionStatus.NOT_ATTEMPTED,
    val isRead: Boolean = false,
    val readAt: Long? = null,
    val isSaved: Boolean = false,
    val savedAt: Long? = null,
    val clusterKey: String? = null,
    val relatedSourceCount: Int = 1,
    val relevanceBoost: Double = 0.0
)

@Entity(tableName = "article_topics", primaryKeys = ["articleId", "topicId"],
    foreignKeys = [ForeignKey(entity = ArticleEntity::class, parentColumns = ["id"], childColumns = ["articleId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = TopicEntity::class, parentColumns = ["id"], childColumns = ["topicId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("topicId")])
data class ArticleTopicCrossRef(val articleId: String, val topicId: String)

data class ArticleWithRelations(
    @Embedded val article: ArticleEntity,
    @Relation(parentColumn = "sourceId", entityColumn = "id") val source: SourceEntity,
    @Relation(parentColumn = "id", entityColumn = "id", associateBy = Junction(ArticleTopicCrossRef::class, parentColumn = "articleId", entityColumn = "topicId"))
    val topics: List<TopicEntity>
)
