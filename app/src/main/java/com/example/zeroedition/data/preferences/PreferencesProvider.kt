package com.example.zeroedition.data.preferences

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore

/** One DataStore per application/file. No periodic work or eagerly collected application scope. */
val Context.newsPreferences by preferencesDataStore(
    name = "zero_edition",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)
