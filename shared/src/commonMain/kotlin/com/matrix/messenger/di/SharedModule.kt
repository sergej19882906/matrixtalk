package com.matrix.messenger.di

import com.matrix.messenger.data.repository.CallRepository
import com.matrix.messenger.data.repository.GroupCallRepository
import com.matrix.messenger.data.repository.AuthRepository
import com.matrix.messenger.data.repository.AuthRepositoryImpl
import com.matrix.messenger.data.repository.MatrixRepository
import com.matrix.messenger.data.repository.MatrixRepositoryImpl
import com.matrix.messenger.ui.call.CallViewModel
import com.matrix.messenger.ui.call.CallHistoryViewModel
import com.matrix.messenger.ui.call.GroupCallViewModel
import com.matrix.messenger.ui.chat.ChatViewModel
import com.matrix.messenger.ui.chat.ThreadsViewModel
import com.matrix.messenger.ui.spaces.SpacesViewModel
import com.matrix.messenger.ui.home.HomeViewModel
import com.matrix.messenger.ui.login.LoginViewModel
import com.matrix.messenger.ui.login.RegisterViewModel
import com.matrix.messenger.ui.login.ForgotPasswordViewModel
import com.matrix.messenger.ui.rooms.RoomsCatalogViewModel
import com.matrix.messenger.ui.search.SearchViewModel
import com.matrix.messenger.ui.share.ShareTargetViewModel
import com.matrix.messenger.ui.update.UpdateViewModel
import com.matrix.messenger.ui.settings.DevicesViewModel
import com.matrix.messenger.ui.settings.SettingsViewModel
import org.koin.compose.viewmodel.dsl.viewModel
import org.koin.compose.viewmodel.dsl.viewModelOf
import org.koin.dsl.module

val sharedModule = module {
    single<MatrixRepository> {
        MatrixRepositoryImpl().also { repository ->
            repository.stopGroupCall = { get<GroupCallRepository>().endCall() }
        }
    }
    single<AuthRepository> { AuthRepositoryImpl() }
    // Explicit lambda (not singleOf): the engine is a default constructor parameter
    // and must not be resolved by Koin.
    single { CallRepository(get()) }
    // The group call keeps the media and the MatrixRTC membership of one room together.
    single { GroupCallRepository(get()) }
    viewModelOf(::LoginViewModel)
    viewModelOf(::RegisterViewModel)
    viewModelOf(::ForgotPasswordViewModel)
    viewModelOf(::HomeViewModel)
    viewModelOf(::ChatViewModel)
    viewModelOf(::CallViewModel)
    viewModelOf(::GroupCallViewModel)
    viewModelOf(::SettingsViewModel)
    viewModelOf(::DevicesViewModel)
    viewModelOf(::SearchViewModel)
    viewModelOf(::RoomsCatalogViewModel)
    viewModelOf(::ThreadsViewModel)
    viewModelOf(::CallHistoryViewModel)
    viewModelOf(::ShareTargetViewModel)
    viewModelOf(::UpdateViewModel)
    viewModel { (roomId: String) ->
        com.matrix.messenger.ui.room.RoomSettingsViewModel(get(), roomId)
    }
    viewModel { (accountId: String) ->
        com.matrix.messenger.ui.settings.AccountNotificationsViewModel(get(), accountId)
    }
    viewModel { (roomId: String) ->
        com.matrix.messenger.ui.room.RoomMediaViewModel(get(), roomId)
    }
    viewModel { (roomId: String, rootId: String) ->
        com.matrix.messenger.ui.chat.ThreadViewModel(get(), roomId, rootId)
    }
    viewModelOf(::SpacesViewModel)
    viewModel { (spaceId: String) ->
        com.matrix.messenger.ui.spaces.SpaceDetailViewModel(get(), spaceId)
    }
}
