package com.ldrwidget.app.ui.pairing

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

data class PairingUiState(
    val selectedTab: Int = 0, // 0 = Buat Kode, 1 = Masukkan Kode
    val activeInviteCode: String? = null,
    val inputCode: String = "",
    val isLoading: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
)

class PairingViewModel(
    private val authRepository: AuthRepository,
    private val roomRepository: RoomRepository,
    initialInviteCode: String?,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        PairingUiState(activeInviteCode = initialInviteCode),
    )
    val uiState: StateFlow<PairingUiState> = _uiState.asStateFlow()

    fun syncExistingInviteCode(code: String?) {
        if (!code.isNullOrBlank() && _uiState.value.activeInviteCode != code) {
            _uiState.update { it.copy(activeInviteCode = code) }
        }
    }

    fun selectTab(index: Int) {
        _uiState.update { it.copy(selectedTab = index, errorMessage = null, statusMessage = null) }
    }

    fun onInputCodeChange(raw: String) {
        val cleaned = raw.uppercase().filter { it.isLetterOrDigit() }.take(6)
        _uiState.update { it.copy(inputCode = cleaned, errorMessage = null) }
    }

    fun generateOrRefreshCode() {
        val uid = authRepository.currentUser?.uid ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, statusMessage = null) }
            runCatching {
                roomRepository.createOrReuseInviteCode(uid)
            }.onSuccess { invite ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        activeInviteCode = invite.code,
                        statusMessage = "Kode berlaku 24 jam, kirim ke pasangan",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = err.localizedMessage ?: "Gagal membuat kode pasangan.",
                    )
                }
            }
        }
    }

    fun joinWithCode() {
        val uid = authRepository.currentUser?.uid ?: return
        val code = _uiState.value.inputCode
        if (code.length != 6) {
            _uiState.update { it.copy(errorMessage = "Masukkan 6 karakter kode dari pasanganmu.") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, statusMessage = null) }
            runCatching {
                roomRepository.joinWithInviteCode(uid, code)
            }.onSuccess {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        statusMessage = "Terhubung dengan pasangan",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = err.localizedMessage ?: "Kode tidak valid atau sudah kedaluwarsa.",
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

    class Factory(
        private val authRepository: AuthRepository,
        private val roomRepository: RoomRepository,
        private val initialInviteCode: String?,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return PairingViewModel(authRepository, roomRepository, initialInviteCode) as T
        }
    }
}
