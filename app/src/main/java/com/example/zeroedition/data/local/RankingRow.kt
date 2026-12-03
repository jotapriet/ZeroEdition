package com.example.zeroedition.data.local

/** Lightweight projection: never load cached article bodies for ranking. */
data class RankingRow(val id: String, val publisherKey: String, val language: String,
    val title: String, val publishedAt: Long)
