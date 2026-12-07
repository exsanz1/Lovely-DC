package com.ldrwidget.app.data.repository

import android.content.Context
import androidx.glance.appwidget.updateAll
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.ldrwidget.app.BuildConfig
import com.ldrwidget.app.data.local.WidgetDataStore
import com.ldrwidget.app.data.model.InviteInfo
import com.ldrwidget.app.data.model.LatestMoment
import com.ldrwidget.app.data.model.MemberMood
import com.ldrwidget.app.data.model.MomentHistoryItem
import com.ldrwidget.app.data.model.MomentType
import com.ldrwidget.app.data.model.RoomData
import com.ldrwidget.app.data.model.UserProfile
import com.ldrwidget.app.data.remote.CloudinarySignRequestDto
import com.ldrwidget.app.data.remote.CloudinaryUploader
import com.ldrwidget.app.data.remote.NotifyPayloadDto
import com.ldrwidget.app.data.remote.NotifyRequestDto
import com.ldrwidget.app.data.remote.WorkerApiService
import com.ldrwidget.app.util.ImageUtils
import com.ldrwidget.app.widget.CoupleWidget
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.security.SecureRandom

class RoomRepository(
    private val context: Context,
    private val firestore: FirebaseFirestore,
    private val authRepository: AuthRepository,
    private val cloudinaryUploader: CloudinaryUploader,
    private val workerApiService: WorkerApiService?,
    private val widgetDataStore: WidgetDataStore,
) {
    private val secureRandom = SecureRandom()

    fun observeUser(uid: String): Flow<UserProfile?> = callbackFlow {
        val reg = firestore.collection("users").document(uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(null)
                    return@addSnapshotListener
                }
                trySend(snapshot?.toUserProfile())
            }
        awaitClose { reg.remove() }
    }

    fun observeRoom(roomId: String): Flow<RoomData?> = callbackFlow {
        val reg = firestore.collection("rooms").document(roomId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(null)
                    return@addSnapshotListener
                }
                trySend(snapshot?.toRoomData())
            }
        awaitClose { reg.remove() }
    }

    fun observeRecentMoments(roomId: String, limit: Long = 30L): Flow<List<MomentHistoryItem>> =
        callbackFlow {
            val reg = firestore.collection("rooms")
                .document(roomId)
                .collection("moments")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(limit)
                .addSnapshotListener { snapshot, error ->
                    if (error != null || snapshot == null) {
                        trySend(emptyList())
                        return@addSnapshotListener
                    }
                    val items = snapshot.documents.mapNotNull { doc ->
                        val imageUrl = doc.getString("imageUrl") ?: return@mapNotNull null
                        MomentHistoryItem(
                            id = doc.id,
                            senderUid = doc.getString("senderUid").orEmpty(),
                            type = MomentType.fromString(doc.getString("type")),
                            imageUrl = imageUrl,
                            caption = doc.getString("caption"),
                            createdAtMillis = doc.getTimestamp("createdAt")?.toDate()?.time ?: 0L,
                        )
                    }
                    trySend(items)
                }
            awaitClose { reg.remove() }
        }

    suspend fun fetchUserOnce(uid: String): UserProfile? {
        return runCatching {
            firestore.collection("users").document(uid).get().await().toUserProfile()
        }.getOrNull()
    }

    suspend fun fetchRoomOnce(roomId: String): RoomData? {
        return runCatching {
            firestore.collection("rooms").document(roomId).get().await().toRoomData()
        }.getOrNull()
    }

    /**
     * User A creates (or reuses an existing unpaired) room + 6-char invite code
     * + sets users/{uid}.roomId in ONE atomic WriteBatch (prevents orphan rooms).
     */
    suspend fun createOrReuseInviteCode(uid: String): InviteInfo {
        val userRef = firestore.collection("users").document(uid)
        val userSnap = userRef.get().await()
        if (!userSnap.exists()) {
            authRepository.currentUser?.let { authRepository.ensureUserProfileDocument(it) }
        }

        val existingRoomId = userSnap.getString("roomId")
        val now = Timestamp.now()
        val expiresAt = Timestamp(now.seconds + INVITE_TTL_SECONDS, now.nanoseconds)
        val newCode = generateInviteCode()
        val newInviteRef = firestore.collection("invites").document(newCode)

        if (!existingRoomId.isNullOrBlank()) {
            val existingRoomRef = firestore.collection("rooms").document(existingRoomId)
            val existingRoom = runCatching { existingRoomRef.get().await().toRoomData() }.getOrNull()

            if (existingRoom != null && existingRoom.memberUids == listOf(uid)) {
                val canSafelyReuse = !existingRoom.activeInviteCode.isNullOrBlank() &&
                    existingRoom.latestMoment == null

                if (canSafelyReuse) {
                    // Reuse existing never-paired room (no orphan room, widgetSecret never exposed)
                    val oldCode = existingRoom.activeInviteCode
                    val oldInviteExists = if (!oldCode.isNullOrBlank() && oldCode != newCode) {
                        runCatching {
                            firestore.collection("invites").document(oldCode).get().await().exists()
                        }.getOrDefault(false)
                    } else {
                        false
                    }

                    val batch = firestore.batch()
                    if (oldInviteExists && !oldCode.isNullOrBlank()) {
                        batch.delete(firestore.collection("invites").document(oldCode))
                    }
                    batch.update(existingRoomRef, mapOf("activeInviteCode" to newCode))
                    batch.set(
                        newInviteRef,
                        mapOf(
                            "creatorUid" to uid,
                            "roomId" to existingRoomId,
                            "createdAt" to now,
                            "expiresAt" to expiresAt,
                        ),
                    )
                    batch.commit().await()

                    return InviteInfo(
                        code = newCode,
                        creatorUid = uid,
                        roomId = existingRoomId,
                        createdAtMillis = now.toDate().time,
                        expiresAtMillis = expiresAt.toDate().time,
                    )
                } else {
                    // Previously paired room after unpair: delete it so a fresh widgetSecret is generated
                    runCatching { existingRoomRef.delete().await() }
                }
            }
        }

        // Create fresh room + invite + link users/{uid}.roomId in a single WriteBatch
        val roomRef = firestore.collection("rooms").document()
        val widgetSecret = generateWidgetSecret()

        val batch = firestore.batch()
        batch.set(
            roomRef,
            mapOf(
                "memberUids" to listOf(uid),
                "widgetSecret" to widgetSecret,
                "activeInviteCode" to newCode,
                "createdAt" to now,
                "latestMoment" to null,
                "memberMoods" to emptyMap<String, Any>(),
            ),
        )
        batch.set(
            newInviteRef,
            mapOf(
                "creatorUid" to uid,
                "roomId" to roomRef.id,
                "createdAt" to now,
                "expiresAt" to expiresAt,
            ),
        )
        batch.update(
            userRef,
            mapOf(
                "roomId" to roomRef.id,
                "updatedAt" to now,
            ),
        )
        batch.commit().await()

        return InviteInfo(
            code = newCode,
            creatorUid = uid,
            roomId = roomRef.id,
            createdAtMillis = now.toDate().time,
            expiresAtMillis = expiresAt.toDate().time,
        )
    }

    /**
     * User B joins via 6-char invite code inside a Firestore Transaction:
     * - Reads ONLY invites/{code} (no read on rooms/{roomId} needed!)
     * - Appends uidB to rooms/{roomId}.memberUids & clears activeInviteCode
     * - Writes ONLY users/{uidB}.roomId (NEVER touches users/{uidA})
     * - Deletes invites/{code}
     */
    suspend fun joinWithInviteCode(uid: String, rawCode: String): String {
        val code = rawCode.trim().uppercase()
        require(INVITE_CODE_REGEX.matches(code)) {
            "Kode pasangan harus 6 karakter huruf besar/angka."
        }

        val userRef = firestore.collection("users").document(uid)
        val userSnap = userRef.get().await()
        if (!userSnap.exists()) {
            authRepository.currentUser?.let { authRepository.ensureUserProfileDocument(it) }
        }

        // Clean up any leftover solo room owned by User B before joining User A's room
        val previousRoomId = userSnap.getString("roomId")
        if (!previousRoomId.isNullOrBlank()) {
            val prevRoom = fetchRoomOnce(previousRoomId)
            if (prevRoom != null && prevRoom.memberUids == listOf(uid)) {
                val oldCode = prevRoom.activeInviteCode
                val oldInviteExists = if (!oldCode.isNullOrBlank()) {
                    runCatching {
                        firestore.collection("invites").document(oldCode).get().await().exists()
                    }.getOrDefault(false)
                } else {
                    false
                }

                val cleanupBatch = firestore.batch()
                if (oldInviteExists && !oldCode.isNullOrBlank()) {
                    cleanupBatch.delete(firestore.collection("invites").document(oldCode))
                }
                cleanupBatch.delete(firestore.collection("rooms").document(previousRoomId))
                cleanupBatch.update(
                    userRef,
                    mapOf("roomId" to null, "updatedAt" to Timestamp.now()),
                )
                runCatching { cleanupBatch.commit().await() }
            }
        }

        val inviteRef = firestore.collection("invites").document(code)

        return firestore.runTransaction { tx ->
            val inviteSnap = tx.get(inviteRef)
            if (!inviteSnap.exists()) {
                throw IllegalArgumentException("Kode tidak ditemukan atau sudah digunakan.")
            }

            val creatorUid = inviteSnap.getString("creatorUid").orEmpty()
            if (creatorUid == uid) {
                throw IllegalArgumentException("Kamu tidak bisa memasukkan kode milikmu sendiri.")
            }

            val expiresAt = inviteSnap.getTimestamp("expiresAt")
            if (expiresAt == null || expiresAt.toDate().time <= System.currentTimeMillis()) {
                throw IllegalArgumentException("Kode sudah kedaluwarsa. Minta pasangan buat kode baru.")
            }

            val roomId = inviteSnap.getString("roomId")
                ?: throw IllegalStateException("Data kode tidak valid.")

            val roomRef = firestore.collection("rooms").document(roomId)

            tx.update(
                roomRef,
                mapOf(
                    "memberUids" to FieldValue.arrayUnion(uid),
                    "activeInviteCode" to null,
                ),
            )
            tx.update(
                userRef,
                mapOf(
                    "roomId" to roomId,
                    "updatedAt" to Timestamp.now(),
                ),
            )
            tx.delete(inviteRef)
            roomId
        }.await()
    }

    /**
     * Unpair: removes ONLY caller's UID from rooms/{roomId}.memberUids
     * and resets users/{uid}.roomId = null.
     */
    suspend fun unpair(uid: String, roomId: String) {
        val batch = firestore.batch()
        batch.update(
            firestore.collection("rooms").document(roomId),
            mapOf("memberUids" to FieldValue.arrayRemove(uid)),
        )
        batch.update(
            firestore.collection("users").document(uid),
            mapOf(
                "roomId" to null,
                "updatedAt" to Timestamp.now(),
            ),
        )
        batch.commit().await()

        resetLocalWidgetState()
    }

    /**
     * Auto-cleanup when the partner has already unpaired (memberUids.size < 2 && activeInviteCode == null).
     */
    suspend fun cleanupAfterPartnerLeft(uid: String, roomId: String) {
        val batch = firestore.batch()
        batch.delete(firestore.collection("rooms").document(roomId))
        batch.update(
            firestore.collection("users").document(uid),
            mapOf(
                "roomId" to null,
                "updatedAt" to Timestamp.now(),
            ),
        )
        runCatching { batch.commit().await() }
        resetLocalWidgetState()
    }

    suspend fun resetLocalWidgetState() {
        widgetDataStore.clear()
        ImageUtils.clearWidgetCache(context)
        runCatching { CoupleWidget().updateAll(context) }
    }

    /**
     * Requests a signed upload ticket from Cloudflare Worker, uploads compressed photo/doodle
     * to Cloudinary, updates ONLY `latestMoment` + appends to `moments` history, then notifies partner.
     */
    suspend fun sendMoment(
        uid: String,
        roomId: String,
        type: MomentType,
        jpegBytes: ByteArray,
        caption: String?,
    ): String {
        val api = workerApiService
            ?: error("WORKER_BASE_URL belum diisi di local.properties.")
        val idToken = authRepository.getFreshIdToken()
            ?: error("Sesi login tidak valid.")

        val signResponse = api.getCloudinaryUploadSignature(
            bearerToken = "Bearer $idToken",
            request = CloudinarySignRequestDto(roomId = roomId),
        )
        val signBody = signResponse.body()
        if (!signResponse.isSuccessful || signBody == null || !signBody.ok) {
            val detail = signBody?.error ?: "HTTP ${signResponse.code()}"
            error("Gagal meminta izin upload ($detail).")
        }

        val imageUrl = cloudinaryUploader.uploadSignedImage(jpegBytes, signBody)
        val cleanCaption = caption?.trim()?.take(40)?.ifBlank { null }
        val now = Timestamp.now()

        val momentMap = hashMapOf<String, Any?>(
            "senderUid" to uid,
            "type" to type.name,
            "imageUrl" to imageUrl,
            "caption" to cleanCaption,
            "createdAt" to now,
        )

        val roomRef = firestore.collection("rooms").document(roomId)
        val historyRef = roomRef.collection("moments").document()

        val batch = firestore.batch()
        batch.update(roomRef, mapOf("latestMoment" to momentMap))
        batch.set(historyRef, momentMap)
        batch.commit().await()

        notifyPartnerBestEffort(
            roomId = roomId,
            type = "MOMENT",
            payload = NotifyPayloadDto(
                imageUrl = imageUrl,
                caption = cleanCaption,
                momentType = type.name,
            ),
        )
        return imageUrl
    }

    /**
     * Updates ONLY `memberMoods.{uid}` without touching `latestMoment`.
     */
    suspend fun updateMood(uid: String, roomId: String, moodLabel: String) {
        val cleanMood = moodLabel.trim().take(30)
        require(cleanMood.isNotBlank()) { "Mood tidak boleh kosong." }

        firestore.collection("rooms").document(roomId)
            .update(
                "memberMoods.$uid",
                mapOf(
                    "mood" to cleanMood,
                    "updatedAt" to Timestamp.now(),
                ),
            )
            .await()

        notifyPartnerBestEffort(
            roomId = roomId,
            type = "MOOD",
            payload = NotifyPayloadDto(mood = cleanMood),
        )
    }

    /**
     * Sends an instant Heartbeat Poke notification via Cloudflare Worker FCM.
     */
    suspend fun sendPoke(roomId: String): Boolean {
        val api = workerApiService
            ?: error("WORKER_BASE_URL belum diisi di local.properties.")
        val idToken = authRepository.getFreshIdToken()
            ?: error("Sesi login tidak valid.")

        val response = api.notifyPartner(
            bearerToken = "Bearer $idToken",
            request = NotifyRequestDto(roomId = roomId, type = "POKE"),
        )
        if (!response.isSuccessful) {
            error("Gagal mengirim Poke (HTTP ${response.code()}).")
        }
        return response.body()?.delivered == true
    }

    private suspend fun notifyPartnerBestEffort(
        roomId: String,
        type: String,
        payload: NotifyPayloadDto,
    ) {
        val api = workerApiService ?: return
        if (BuildConfig.WORKER_BASE_URL.isBlank()) return
        runCatching {
            val idToken = authRepository.getFreshIdToken() ?: return@runCatching
            api.notifyPartner(
                bearerToken = "Bearer $idToken",
                request = NotifyRequestDto(
                    roomId = roomId,
                    type = type,
                    payload = payload,
                ),
            )
        }
    }

    private fun generateInviteCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return buildString(6) {
            repeat(6) {
                append(chars[secureRandom.nextInt(chars.length)])
            }
        }
    }

    private fun generateWidgetSecret(): String {
        val chars = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
        return buildString(32) {
            repeat(32) {
                append(chars[secureRandom.nextInt(chars.length)])
            }
        }
    }

    companion object {
        private const val INVITE_TTL_SECONDS = 24L * 60L * 60L
        private val INVITE_CODE_REGEX = Regex("^[A-Z0-9]{6}$")
    }
}

private fun DocumentSnapshot.toUserProfile(): UserProfile? {
    if (!exists()) return null
    return UserProfile(
        uid = id,
        displayName = getString("displayName").orEmpty().ifBlank { "Pengguna" },
        photoUrl = getString("photoUrl"),
        fcmToken = getString("fcmToken").orEmpty(),
        roomId = getString("roomId"),
        updatedAtMillis = getTimestamp("updatedAt")?.toDate()?.time ?: 0L,
    )
}

@Suppress("UNCHECKED_CAST")
private fun DocumentSnapshot.toRoomData(): RoomData? {
    if (!exists()) return null

    val members = (get("memberUids") as? List<*>)
        ?.mapNotNull { it as? String }
        ?: emptyList()

    val rawMoment = get("latestMoment") as? Map<String, Any?>
    val latestMoment = rawMoment?.let { map ->
        val imageUrl = map["imageUrl"] as? String
        if (imageUrl.isNullOrBlank()) {
            null
        } else {
            LatestMoment(
                senderUid = (map["senderUid"] as? String).orEmpty(),
                type = MomentType.fromString(map["type"] as? String),
                imageUrl = imageUrl,
                caption = map["caption"] as? String,
                createdAtMillis = (map["createdAt"] as? Timestamp)?.toDate()?.time ?: 0L,
            )
        }
    }

    val rawMoods = get("memberMoods") as? Map<String, Any?>
    val memberMoods = buildMap {
        rawMoods?.forEach { (uid, entry) ->
            val map = entry as? Map<String, Any?> ?: return@forEach
            val mood = map["mood"] as? String ?: return@forEach
            val updatedAt = (map["updatedAt"] as? Timestamp)?.toDate()?.time ?: 0L
            put(uid, MemberMood(mood = mood, updatedAtMillis = updatedAt))
        }
    }

    return RoomData(
        roomId = id,
        memberUids = members,
        widgetSecret = getString("widgetSecret").orEmpty(),
        activeInviteCode = getString("activeInviteCode"),
        createdAtMillis = getTimestamp("createdAt")?.toDate()?.time ?: 0L,
        latestMoment = latestMoment,
        memberMoods = memberMoods,
    )
}
