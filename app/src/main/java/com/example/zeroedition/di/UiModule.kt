package com.example.zeroedition.di

import com.example.zeroedition.data.repository.RoomHubRepository
import com.example.zeroedition.domain.repository.HubRepository
import com.example.zeroedition.domain.model.CoverageQuery
import com.example.zeroedition.ui.model.*
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val uiModule = module {
    single<HubRepository> { RoomHubRepository(get()) }
    viewModel { HubViewModel(get(), get(), get(), get(), get(), get(), get()) }
    viewModel { (saved: Boolean) -> NewsListViewModel(get(), get(), saved) }
    viewModel { (id: String) -> ReaderViewModel(id, get(), get()) }
    viewModel { HiddenNewsViewModel(get()) }
    viewModel { (query: CoverageQuery) -> CoverageViewModel(query, get(), get()) }
}
