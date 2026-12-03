package com.example.zeroedition.data.local.dao

import androidx.room.*
import com.example.zeroedition.data.local.entity.TopicEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TopicDao {
    @Query("SELECT * FROM topics ORDER BY sortOrder, name")
    fun observeAll(): Flow<List<TopicEntity>>
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMissing(topics: List<TopicEntity>)
}
