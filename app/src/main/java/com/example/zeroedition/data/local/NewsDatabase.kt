package com.example.zeroedition.data.local

import androidx.room.*
import com.example.zeroedition.data.local.dao.*
import com.example.zeroedition.data.local.entity.*

@Database(entities = [TopicEntity::class, SourceEntity::class, ArticleEntity::class,
    SourceTopicCrossRef::class, ArticleTopicCrossRef::class, HiddenArticleEntity::class], version = 3, exportSchema = true)
@TypeConverters(RoomConverters::class)
abstract class NewsDatabase : RoomDatabase() {
    abstract fun topicDao(): TopicDao
    abstract fun sourceDao(): SourceDao
    abstract fun articleDao(): ArticleDao
}
