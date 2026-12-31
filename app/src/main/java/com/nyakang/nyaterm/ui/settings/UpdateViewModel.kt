package com.nyakang.nyaterm.ui.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nyakang.nyaterm.BuildConfig
import com.nyakang.nyaterm.core.update.UpdateRepository
import com.nyakang.nyaterm.core.update.UpdateUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

internal class UpdateViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = viewModelScope.async(Dispatchers.IO) {
        UpdateRepository.open(application, BuildConfig.VERSION_NAME)
    }
    val state = flow { emitAll(repository.await().state) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, UpdateUiState())

    fun check(manual: Boolean) {
        viewModelScope.launch { repository.await().check(manual) }
    }

    fun setAutomatic(enabled: Boolean) {
        viewModelScope.launch { repository.await().setAutomatic(enabled) }
    }

    fun markViewed(version: String) {
        viewModelScope.launch { repository.await().markViewed(version) }
    }
}
