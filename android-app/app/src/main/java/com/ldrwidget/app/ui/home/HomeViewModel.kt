package com.ldrwidget.app.ui.home

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.ldrwidget.app.data.local.WidgetDataStore
import com.ldrwidget.app.data.model.LatestMoment
import com.ldrwidget.app.data.model.MemberMood
import com.ldrwidget.app.data.model.MomentHistoryItem
import com.ldrwidget.app.data.model.MomentType
import com.ldrwidget.app.data.model.RoomData
import com.ldrwidget.app.data.model.UserProfile
import com.ldrwidget.app.data.repository.RoomRepository
import com.ldrwidget.app.util.ImageUtils
import com.ldrwidget.app.widget.CoupleWidget
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.io.File

data class HomeUiState(
    val myUid: String = "",
    val myProfile: UserProfile? = null,
    val partnerProfile: UserProfile? = null,
    val room: RoomData? = null,
    val recentMoments: List<MomentHistoryItem> = emptyList(),
    val isSendingMoment: Boolean = false,
    val isSendingPoke: Boolean = false,
    val updatingMoodLabel: String? = null,
    val feedbackMessage: String? = null,
) {
    val latestMoment: LatestMoment?
        get() = room?.latestMoment

    val myMood: MemberMood?
        get() = room?.memberMoods?.get(myUid)

    val partnerMood: MemberMood?
        get() = room?.partnerUid(myUid)?.let { room.memberMoods[it] }

    val partnerName: String
        get() = partnerProfile?.displayName?.ifBlank { "Pasangan" } ?: "Pasangan"
}

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(
    private val appContext: Context,
    private val myUid: String,
    private val roomId: String,
    private val roomRepository: RoomRepository,
    private val widgetDataStore: WidgetDataStore,
    private val okHttpClient: OkHttpClient,
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState(myUid = myUid))
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private val partnerUidFlow = MutableStateFlow<String?>(null)

    init {
        observeMyProfile()
        observeRoom()
        observePartnerProfile()
        observeMomentsHistory()
    }

    private fun observeMyProfile() {
        viewModelScope.launch {
            roomRepository.observeUser(myUid).collectLatest { profile ->
                _uiState.update { it.copy(myProfile = profile) }
            }
        }
    }

    private fun observeRoom() {
        viewModelScope.launch {
            roomRepository.observeRoom(roomId).collectLatest { room ->
                _uiState.update { it.copy(room = room) }
                val partnerUid = room?.partnerUid(myUid)
                partnerUidFlow.value = partnerUid

                if (room != null && room.isPaired) {
                    syncRoomToLocalWidget(room)
                }
            }
        }
    }

    private fun observePartnerProfile() {
        viewModelScope.launch {
            partnerUidFlow.flatMapLatest { partnerUid ->
                if (partnerUid.isNullOrBlank()) flowOf(null)
                else roomRepository.observeUser(partnerUid)
            }.collectLatest { partner ->
                _uiState.update { it.copy(partnerProfile = partner) }
                if (partner != null) {
                    widgetDataStore.updateRoomMetadata(
                        roomId = roomId,
                        partnerUid = partner.uid,
                        partnerName = partner.displayName,
                    )
                    runCatching { CoupleWidget().updateAll(appContext) }
                }
            }
        }
    }

    private fun observeMomentsHistory() {
        viewModelScope.launch {
            roomRepository.observeRecentMoments(roomId, limit = 30L).collectLatest { moments ->
                _uiState.update { it.copy(recentMoments = moments) }
            }
        }
    }

    private suspend fun syncRoomToLocalWidget(room: RoomData) {
        val partnerUid = room.partnerUid(myUid).orEmpty()
        val partnerName = _uiState.value.partnerName
        val myName = _uiState.value.myProfile?.displayName ?: "Aku"
        val local = widgetDataStore.getState()

        widgetDataStore.updateRoomMetadata(roomId, partnerUid, partnerName)

        var shouldUpdateWidget = false

        room.latestMoment?.let { latest ->
            val fileExists = local.localImagePath.isNotBlank() && File(local.localImagePath).exists()
            val needsImage = latest.imageUrl != local.imageUrl || !fileExists
            val needsMeta = latest.caption.orEmpty() != local.caption ||
                latest.createdAtMillis != local.momentCreatedAt

            if (needsImage || needsMeta) {
                val savedPath = if (needsImage) {
                    runCatching {
                        ImageUtils.downloadAndSaveWidgetBitmap(
                            context = appContext,
                            okHttpClient = okHttpClient,
                            imageUrl = latest.imageUrl,
                            maxDimension = ImageUtils.MAX_WIDGET_DIMENSION,
                        )
                    }.getOrNull() ?: local.localImagePath
                } else {
                    local.localImagePath
                }

                val senderName = if (latest.senderUid == myUid) myName else partnerName
                widgetDataStore.updateMoment(
                    roomId = roomId,
                    senderName = senderName,
                    momentType = latest.type.name,
                    imageUrl = latest.imageUrl,
                    localImagePath = savedPath,
                    caption = latest.caption.orEmpty(),
                    momentCreatedAt = latest.createdAtMillis,
                )
                shouldUpdateWidget = true
            }
        }

        room.memberMoods[partnerUid]?.let { partnerMood ->
            if (partnerMood.mood != local.partnerMood ||
                partnerMood.updatedAtMillis != local.partnerMoodUpdatedAt
            ) {
                widgetDataStore.updatePartnerMood(
                    partnerName = partnerName,
                    mood = partnerMood.mood,
                    moodUpdatedAt = partnerMood.updatedAtMillis,
                )
                shouldUpdateWidget = true
            }
        }

        if (shouldUpdateWidget) {
            runCatching { CoupleWidget().updateAll(appContext) }
        }
    }

    fun sendPhotoFromUri(uri: Uri, caption: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSendingMoment = true, feedbackMessage = null) }
            runCatching {
                val compressed = ImageUtils.compressUriForUpload(appContext, uri)
                roomRepository.sendMoment(
                    uid = myUid,
                    roomId = roomId,
                    type = MomentType.PHOTO,
                    jpegBytes = compressed,
                    caption = caption,
                )
            }.onSuccess {
                _uiState.update {
                    it.copy(
                        isSendingMoment = false,
                        feedbackMessage = "Foto terkirim ke bingkai pasangan",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSendingMoment = false,
                        feedbackMessage = err.localizedMessage ?: "Gagal mengirim foto.",
                    )
                }
            }
        }
    }

    fun sendDoodleBitmap(bitmap: Bitmap, caption: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSendingMoment = true, feedbackMessage = null) }
            runCatching {
                val compressed = ImageUtils.compressBitmapForUpload(bitmap)
                roomRepository.sendMoment(
                    uid = myUid,
                    roomId = roomId,
                    type = MomentType.DOODLE,
                    jpegBytes = compressed,
                    caption = caption,
                )
            }.onSuccess {
                _uiState.update {
                    it.copy(
                        isSendingMoment = false,
                        feedbackMessage = "Coretan terkirim ke bingkai pasangan",
                    )
                }
                onSuccess()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSendingMoment = false,
                        feedbackMessage = err.localizedMessage ?: "Gagal mengirim doodle.",
                    )
                }
            }
        }
    }

    fun updateMyMood(moodLabel: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(updatingMoodLabel = moodLabel) }
            runCatching {
                roomRepository.updateMood(uid = myUid, roomId = roomId, moodLabel = moodLabel)
            }.onSuccess {
                _uiState.update {
                    it.copy(
                        updatingMoodLabel = null,
                        feedbackMessage = "Status diubah ke $moodLabel",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        updatingMoodLabel = null,
                        feedbackMessage = err.localizedMessage ?: "Gagal memperbarui mood.",
                    )
                }
            }
        }
    }

    fun sendPoke() {
        viewModelScope.launch {
            _uiState.update { it.copy(isSendingPoke = true) }
            runCatching {
                roomRepository.sendPoke(roomId)
            }.onSuccess { delivered ->
                _uiState.update {
                    it.copy(
                        isSendingPoke = false,
                        feedbackMessage = if (delivered) {
                            "Detak jantung terkirim ke ${_uiState.value.partnerName}"
                        } else {
                            "Terkirim, notifikasi pasangan belum aktif"
                        },
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSendingPoke = false,
                        feedbackMessage = err.localizedMessage ?: "Gagal mengirim detak jantung.",
                    )
                }
            }
        }
    }

    fun clearFeedback() {
        _uiState.update { it.copy(feedbackMessage = null) }
    }

    class Factory(
        private val appContext: Context,
        private val myUid: String,
        private val roomId: String,
        private val roomRepository: RoomRepository,
        private val widgetDataStore: WidgetDataStore,
        private val okHttpClient: OkHttpClient,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HomeViewModel(
                appContext = appContext,
                myUid = myUid,
                roomId = roomId,
                roomRepository = roomRepository,
                widgetDataStore = widgetDataStore,
                okHttpClient = okHttpClient,
            ) as T
        }
    }
}
