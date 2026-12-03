package com.example.zeroedition.di

import com.example.zeroedition.data.remote.*
import com.example.zeroedition.data.repository.RoomNewsStore
import com.example.zeroedition.domain.repository.*
import com.example.zeroedition.domain.usecase.*
import org.koin.dsl.module

val networkModule = module {
    single { HttpNewsNetwork.createClient() }
    single { HttpNewsNetwork.createService(get()) }
    single<NewsNetwork> { HttpNewsNetwork(get()) }
    single<FeedDecoder> { FeedParser() }
    single<ArticleExtractor> { ReadabilityExtractor() }
    single { RoomNewsStore(get()) }
    single<SyncStore> { get<RoomNewsStore>() }
    single<ReaderStore> { get<RoomNewsStore>() }
    single<CustomSourceStore> { get<RoomNewsStore>() }
    single { SyncFeeds(get(), get(), get()) }
    single { LoadArticle(get(), get(), get()) }
    single { AddCustomSource(get(), get(), get()) }
}
