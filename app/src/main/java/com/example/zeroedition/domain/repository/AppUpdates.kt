package com.example.zeroedition.domain.repository

import com.example.zeroedition.domain.model.AppUpdate

interface AppUpdates {
    suspend fun latest(): AppUpdate?
    /** Returns the private path of an APK whose identity, version, digest and signature were verified. */
    suspend fun download(update: AppUpdate, onProgress: (Int) -> Unit): String
}
