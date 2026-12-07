package com.ldrwidget.app.data.model

enum class MomentType {
    PHOTO,
    DOODLE;

    companion object {
        fun fromString(raw: String?): MomentType {
            return if (raw.equals("DOODLE", ignoreCase = true)) DOODLE else PHOTO
        }
    }
}

data class UserProfile(
    val uid: String = "",
    val displayName: String = "",
    val photoUrl: String? = null,
    val fcmToken: String = "",
    val roomId: String? = null,
    val updatedAtMillis: Long = 0L,
)

data class InviteInfo(
    val code: String = "",
    val creatorUid: String = "",
    val roomId: String = "",
    val createdAtMillis: Long = 0L,
    val expiresAtMillis: Long = 0L,
)

data class LatestMoment(
    val senderUid: String = "",
    val type: MomentType = MomentType.PHOTO,
    val imageUrl: String = "",
    val caption: String? = null,
    val createdAtMillis: Long = 0L,
)

data class MomentHistoryItem(
    val id: String = "",
    val senderUid: String = "",
    val type: MomentType = MomentType.PHOTO,
    val imageUrl: String = "",
    val caption: String? = null,
    val createdAtMillis: Long = 0L,
)

data class MemberMood(
    val mood: String = "",
    val updatedAtMillis: Long = 0L,
)

data class RoomData(
    val roomId: String = "",
    val memberUids: List<String> = emptyList(),
    val widgetSecret: String = "",
    val activeInviteCode: String? = null,
    val createdAtMillis: Long = 0L,
    val latestMoment: LatestMoment? = null,
    val memberMoods: Map<String, MemberMood> = emptyMap(),
) {
    val isPaired: Boolean
        get() = memberUids.size >= 2

    fun partnerUid(myUid: String): String? = memberUids.firstOrNull { it != myUid }
}

enum class MoodIconKey {
    MISS_YOU,
    WORK,
    MEAL,
    FREE_CALL,
    SLEEP,
    HUG,
}

data class MoodPreset(
    val label: String,
    val iconKey: MoodIconKey,
)

object MoodPresets {
    val items = listOf(
        MoodPreset(label = "Kangen", iconKey = MoodIconKey.MISS_YOU),
        MoodPreset(label = "Lagi kerja", iconKey = MoodIconKey.WORK),
        MoodPreset(label = "Makan", iconKey = MoodIconKey.MEAL),
        MoodPreset(label = "Siap telepon", iconKey = MoodIconKey.FREE_CALL),
        MoodPreset(label = "Ngantuk", iconKey = MoodIconKey.SLEEP),
        MoodPreset(label = "Butuh peluk", iconKey = MoodIconKey.HUG),
    )

    fun iconKeyFor(moodLabel: String): MoodIconKey {
        return items.firstOrNull { it.label.equals(moodLabel, ignoreCase = true) }?.iconKey
            ?: when {
                moodLabel.contains("call", ignoreCase = true) ||
                    moodLabel.contains("telepon", ignoreCase = true) -> MoodIconKey.FREE_CALL
                moodLabel.contains("tidur", ignoreCase = true) ||
                    moodLabel.contains("ngantuk", ignoreCase = true) -> MoodIconKey.SLEEP
                moodLabel.contains("kerja", ignoreCase = true) -> MoodIconKey.WORK
                moodLabel.contains("makan", ignoreCase = true) -> MoodIconKey.MEAL
                moodLabel.contains("peluk", ignoreCase = true) -> MoodIconKey.HUG
                else -> MoodIconKey.MISS_YOU
            }
    }
}

data class WidgetState(
    val roomId: String = "",
    val partnerUid: String = "",
    val partnerName: String = "Pasangan",
    val senderName: String = "",
    val momentType: String = MomentType.PHOTO.name,
    val imageUrl: String = "",
    val localImagePath: String = "",
    val caption: String = "",
    val momentCreatedAt: Long = 0L,
    val partnerMood: String = "",
    val partnerMoodUpdatedAt: Long = 0L,
    val lastSyncedAt: Long = 0L,
)
