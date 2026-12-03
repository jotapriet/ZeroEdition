package com.example.zeroedition.di

import com.example.zeroedition.data.local.seed.CatalogSeeder
import com.example.zeroedition.data.preferences.*
import com.example.zeroedition.data.repository.RoomMaintenanceStore
import com.example.zeroedition.domain.ranking.HeadlineRanker
import com.example.zeroedition.domain.repository.*
import com.example.zeroedition.domain.usecase.*
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

val localNewsModule = module {
    single<UserPreferencesRepository> { DataStoreUserPreferences(androidContext().newsPreferences) }
    single<MaintenanceStore> { RoomMaintenanceStore(get()) }
    single { HeadlineRanker() }
    single<LocalMaintenance> { MaintainLocalNews(get(), get()) }
    single<FeedSynchronizer> { get<SyncFeeds>() }
    single {
        val seeder = get<CatalogSeeder>()
        RefreshNews(get(), get(), get(), initializeCatalog = { seeder.seed() })
    }
}
