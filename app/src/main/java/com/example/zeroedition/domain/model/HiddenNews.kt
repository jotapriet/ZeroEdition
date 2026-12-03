package com.example.zeroedition.domain.model

data class HiddenArticleKey(val sourceId: String, val identityKey: String)
data class HiddenNews(val key: HiddenArticleKey, val title: String, val sourceName: String,
    val hiddenAt: Long, val canRestoreImmediately: Boolean)
