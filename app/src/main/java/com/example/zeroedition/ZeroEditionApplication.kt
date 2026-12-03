package com.example.zeroedition

import android.app.Application
import com.example.zeroedition.di.databaseModule
import com.example.zeroedition.di.networkModule
import com.example.zeroedition.di.localNewsModule
import com.example.zeroedition.di.uiModule
import com.example.zeroedition.di.updateModule
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import okhttp3.OkHttpClient
import org.koin.android.ext.android.getKoin
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class ZeroEditionApplication : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        startKoin { androidContext(this@ZeroEditionApplication); modules(databaseModule, networkModule, localNewsModule, uiModule, updateModule) }
    }
    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .okHttpClient { getKoin().get<OkHttpClient>().newBuilder().addInterceptor { chain ->
            chain.proceed(chain.request().newBuilder().header("Accept", "image/*").build())
        }.build() }
        .diskCache { DiskCache.Builder().directory(cacheDir.resolve("thumbnails")).maxSizeBytes(32L * 1024 * 1024).build() }
        .build()
}
