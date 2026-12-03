package com.example.zeroedition.data.local

data class HiddenArticleRow(val sourceId: String, val identityKey: String, val title: String,
    val sourceName: String, val hiddenAt: Long, val canRestoreImmediately: Boolean)
