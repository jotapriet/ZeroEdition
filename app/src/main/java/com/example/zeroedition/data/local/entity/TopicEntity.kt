package com.example.zeroedition.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "topics")
data class TopicEntity(@PrimaryKey val id: String, val name: String, val sortOrder: Int = 0)
