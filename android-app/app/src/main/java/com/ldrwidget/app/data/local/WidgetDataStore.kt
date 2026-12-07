package com.ldrwidget.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.ldrwidget.app.data.model.MomentType
import com.ldrwidget.app.data.model.WidgetState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.widgetPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "ldr_widget_state",
)

class WidgetDataStore(private val context: Context) {

    private object Keys {
        val ROOM_ID = stringPreferencesKey("room_id")
        val PARTNER_UID = stringPreferencesKey("partner_uid")
        val PARTNER_NAME = stringPreferencesKey("partner_name")
        val SENDER_NAME = stringPreferencesKey("sender_name")
        val MOMENT_TYPE = stringPreferencesKey("moment_type")
        val IMAGE_URL = stringPreferencesKey("image_url")
        val LOCAL_IMAGE_PATH = stringPreferencesKey("local_image_path")
        val CAPTION = stringPreferencesKey("caption")
        val MOMENT_CREATED_AT = longPreferencesKey("moment_created_at")
        val PARTNER_MOOD = stringPreferencesKey("partner_mood")
        val PARTNER_MOOD_UPDATED_AT = longPreferencesKey("partner_mood_updated_at")
        val LAST_SYNCED_AT = longPreferencesKey("last_synced_at")
    }

    val stateFlow: Flow<WidgetState> = context.widgetPrefsDataStore.data.map { prefs ->
        prefs.toWidgetState()
    }

    suspend fun getState(): WidgetState = stateFlow.first()

    suspend fun updateRoomMetadata(
        roomId: String,
        partnerUid: String,
        partnerName: String,
    ) {
        context.widgetPrefsDataStore.edit { prefs ->
            prefs[Keys.ROOM_ID] = roomId
            prefs[Keys.PARTNER_UID] = partnerUid
            if (partnerName.isNotBlank()) {
                prefs[Keys.PARTNER_NAME] = partnerName
            }
        }
    }

    /**
     * Updates visual moment data WITHOUT clearing partnerMood.
     */
    suspend fun updateMoment(
        roomId: String? = null,
        senderName: String? = null,
        momentType: String? = null,
        imageUrl: String? = null,
        localImagePath: String? = null,
        caption: String? = null,
        momentCreatedAt: Long? = null,
    ) {
        context.widgetPrefsDataStore.edit { prefs ->
            roomId?.let { prefs[Keys.ROOM_ID] = it }
            senderName?.takeIf { it.isNotBlank() }?.let { prefs[Keys.SENDER_NAME] = it }
            momentType?.takeIf { it.isNotBlank() }?.let { prefs[Keys.MOMENT_TYPE] = it }
            imageUrl?.let { prefs[Keys.IMAGE_URL] = it }
            localImagePath?.let { prefs[Keys.LOCAL_IMAGE_PATH] = it }
            caption?.let { prefs[Keys.CAPTION] = it }
            momentCreatedAt?.let { prefs[Keys.MOMENT_CREATED_AT] = it }
            prefs[Keys.LAST_SYNCED_AT] = System.currentTimeMillis()
        }
    }

    /**
     * Updates partner mood badge WITHOUT overwriting latestMoment photo/caption.
     */
    suspend fun updatePartnerMood(
        partnerName: String? = null,
        mood: String,
        moodUpdatedAt: Long = System.currentTimeMillis(),
    ) {
        context.widgetPrefsDataStore.edit { prefs ->
            partnerName?.takeIf { it.isNotBlank() }?.let { prefs[Keys.PARTNER_NAME] = it }
            prefs[Keys.PARTNER_MOOD] = mood
            prefs[Keys.PARTNER_MOOD_UPDATED_AT] = moodUpdatedAt
            prefs[Keys.LAST_SYNCED_AT] = System.currentTimeMillis()
        }
    }

    suspend fun clear() {
        context.widgetPrefsDataStore.edit { it.clear() }
    }

    private fun Preferences.toWidgetState(): WidgetState {
        return WidgetState(
            roomId = this[Keys.ROOM_ID].orEmpty(),
            partnerUid = this[Keys.PARTNER_UID].orEmpty(),
            partnerName = this[Keys.PARTNER_NAME].orEmpty().ifBlank { "Pasangan" },
            senderName = this[Keys.SENDER_NAME].orEmpty(),
            momentType = this[Keys.MOMENT_TYPE].orEmpty().ifBlank { MomentType.PHOTO.name },
            imageUrl = this[Keys.IMAGE_URL].orEmpty(),
            localImagePath = this[Keys.LOCAL_IMAGE_PATH].orEmpty(),
            caption = this[Keys.CAPTION].orEmpty(),
            momentCreatedAt = this[Keys.MOMENT_CREATED_AT] ?: 0L,
            partnerMood = this[Keys.PARTNER_MOOD].orEmpty(),
            partnerMoodUpdatedAt = this[Keys.PARTNER_MOOD_UPDATED_AT] ?: 0L,
            lastSyncedAt = this[Keys.LAST_SYNCED_AT] ?: 0L,
        )
    }
}
