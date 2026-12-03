package com.example.zeroedition.di

import androidx.room.Room
import com.example.zeroedition.data.local.NewsDatabase
import com.example.zeroedition.data.local.MIGRATION_1_2
import com.example.zeroedition.data.local.MIGRATION_2_3
import com.example.zeroedition.data.local.seed.CatalogSeeder
import com.example.zeroedition.domain.repository.CatalogInitializer
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

val databaseModule = module {
    single { Room.databaseBuilder(androidContext(), NewsDatabase::class.java, "zero-edition.db").addMigrations(MIGRATION_1_2, MIGRATION_2_3).build() }
    single { get<NewsDatabase>().topicDao() }
    single { get<NewsDatabase>().sourceDao() }
    single { get<NewsDatabase>().articleDao() }
    single { CatalogSeeder(androidContext(), get()) }
    single<CatalogInitializer> { get<CatalogSeeder>() }
}
