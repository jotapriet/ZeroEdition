package com.example.zeroedition.di

import com.example.zeroedition.data.update.*
import com.example.zeroedition.domain.repository.AppUpdates
import com.example.zeroedition.ui.model.AppUpdateViewModel
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val updateModule = module {
    single { UpdateTransport() }
    single { ApkVerifier(androidContext()) }
    single<AppUpdates> { GitHubAppUpdates(androidContext(), get(), get()) }
    viewModel { AppUpdateViewModel(get(), get<ApkVerifier>().installed()) }
}
