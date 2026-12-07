package com.ldrwidget.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.ldrwidget.app.data.repository.AuthRepository
import com.ldrwidget.app.data.repository.RoomRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val displayNameInput: String = "",
    val isSavingName: Boolean = false,
    val isUnpairing: Boolean = false,
    val message: String? = null,
)

class SettingsViewModel(
    initialDisplayName: String,
    private val authRepository: AuthRepository,
    private val roomRepository: RoomRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        SettingsUiState(displayNameInput = initialDisplayName),
    )
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    fun onDisplayNameChange(value: String) {
        _uiState.update { it.copy(displayNameInput = value.take(50)) }
    }

    fun saveDisplayName() {
        val trimmed = _uiState.value.displayNameInput.trim()
        if (trimmed.isBlank()) {
            _uiState.update { it.copy(message = "Nama panggilan tidak boleh kosong") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSavingName = true) }
            runCatching {
                authRepository.updateDisplayName(trimmed)
            }.onSuccess {
                _uiState.update {
                    it.copy(isSavingName = false, message = "Nama panggilan disimpan")
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSavingName = false,
                        message = err.localizedMessage ?: "Gagal menyimpan nama",
                    )
                }
            }
        }
    }

    fun unpair(roomId: String, onDone: () -> Unit) {
        val uid = authRepository.currentUser?.uid ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isUnpairing = true) }
            runCatching {
                roomRepository.unpair(uid, roomId)
            }.onSuccess {
                _uiState.update { it.copy(isUnpairing = false) }
                onDone()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isUnpairing = false,
                        message = err.localizedMessage ?: "Gagal memutus koneksi.",
                    )
                }
            }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            roomRepository.resetLocalWidgetState()
            authRepository.signOut()
        }
    }

    fun clearMessage() {
        _uiState.update { it.copy(message = null) }
    }

    class Factory(
        private val initialDisplayName: String,
        private val authRepository: AuthRepository,
        private val roomRepository: RoomRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(initialDisplayName, authRepository, roomRepository) as T
        }
    }
}
