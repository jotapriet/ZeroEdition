package com.example.zeroedition.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.ColumnInfo

/** Keep the dismissal independently of cached article bodies, so cleanup cannot resurrect it. */
@Entity(tableName = "hidden_articles", primaryKeys = ["sourceId", "identityKey"], foreignKeys = [
    ForeignKey(entity = SourceEntity::class, parentColumns = ["id"], childColumns = ["sourceId"], onDelete = ForeignKey.CASCADE)
])
data class HiddenArticleEntity(val sourceId: String, val identityKey: String, val hiddenAt: Long,
    @ColumnInfo(defaultValue = "''") val articleId: String = "",
    @ColumnInfo(defaultValue = "''") val title: String = "",
    @ColumnInfo(defaultValue = "''") val canonicalUrl: String = "",
    @ColumnInfo(defaultValue = "''") val summary: String = "",
    @ColumnInfo(defaultValue = "''") val language: String = "",
    @ColumnInfo(defaultValue = "0") val publishedAt: Long = 0,
    @ColumnInfo(defaultValue = "0") val isRead: Boolean = false,
    @ColumnInfo(defaultValue = "NULL") val readAt: Long? = null)
