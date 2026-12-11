package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class LosSantoshRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    // -------------------------------------------------------------------------
    // 1. Player Profile
    // -------------------------------------------------------------------------

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    logFlowErrorIfSignedIn(error, OperationType.GET, path, userId)
                    throw error
                }
        )
    }

    suspend fun ensureUserProfile(userId: String, displayName: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user profile creation." }
            val ref = db.collection("users").document(uid)
            val snap = ref.get().await()
            if (!snap.exists()) {
                val safeName = displayName.trim().ifBlank { "Santosh Driver" }.take(40)
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "cash" to 25000L,
                    "xp" to 0L,
                    "missionsCompleted" to 0L,
                    "outfitColor" to "gold",
                    "favoriteVehicle" to "supercar",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun awardCashAndXp(
        userId: String,
        deltaCash: Long,
        deltaXp: Long,
        missionCompleted: Boolean
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user profile update." }
            val updates = mutableMapOf<String, Any>(
                "cash" to FieldValue.increment(deltaCash.coerceAtLeast(0L)),
                "xp" to FieldValue.increment(deltaXp.coerceAtLeast(0L)),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (missionCompleted) {
                updates["missionsCompleted"] = FieldValue.increment(1L)
            }
            db.collection("users").document(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateCustomization(
        userId: String,
        displayName: String,
        outfitColor: String,
        favoriteVehicle: String
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user profile customization." }
            val safeName = displayName.trim().ifBlank { "Santosh Driver" }.take(40)
            db.collection("users").document(uid).update(
                mapOf(
                    "displayName" to safeName,
                    "outfitColor" to outfitColor.take(20),
                    "favoriteVehicle" to favoriteVehicle.take(30),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // 2. Multiplayer Lobbies, Live 3D Player Sync, Voice Chat & Radio Feed
    // -------------------------------------------------------------------------

    fun observePublicLobbies(currentUserId: String): Flow<List<MultiplayerLobby>> = flow {
        val path = "lobbies"
        emitAll(
            db.collection("lobbies")
                .whereEqualTo("visibility", "public")
                .snapshots()
                .map { snap ->
                    snap.toObjects(MultiplayerLobby::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logFlowErrorIfSignedIn(error, OperationType.LIST, path, currentUserId)
                    throw error
                }
        )
    }

    suspend fun createLobby(
        name: String,
        weatherKey: String,
        visibility: String = "public"
    ): Result<MultiplayerLobby> {
        var docPath = "lobbies"
        return try {
            val uid = requireUserId()
            val safeName = name.trim().ifBlank { "Los Santosh Free Roam" }.take(40)
            require(safeName.length >= 2) { "Lobby name must be at least 2 characters." }
            val safeVisibility = if (visibility == "private") "private" else "public"
            val safeWeather = if (weatherKey in listOf("sunset", "noon", "midnight", "rain")) weatherKey else "sunset"
            val docRef = db.collection("lobbies").document()
            docPath = docRef.path
            val payload = mapOf(
                "hostId" to uid,
                "name" to safeName,
                "visibility" to safeVisibility,
                "weather" to safeWeather,
                "maxPlayers" to 12L,
                "memberUids" to listOf(uid),
                "activePlayersCount" to 1L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(
                MultiplayerLobby(
                    id = docRef.id,
                    hostId = uid,
                    name = safeName,
                    visibility = safeVisibility,
                    weather = safeWeather,
                    maxPlayers = 12L,
                    memberUids = listOf(uid),
                    activePlayersCount = 1L
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun joinLobby(lobby: MultiplayerLobby): Result<Unit> {
        val path = "lobbies/${lobby.id}"
        return try {
            val uid = requireUserId()
            val updatedMembers = (lobby.memberUids + uid).distinct().take(16)
            db.collection("lobbies").document(lobby.id).update(
                mapOf(
                    "memberUids" to updatedMembers,
                    "activePlayersCount" to updatedMembers.size.toLong(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun leaveLobby(lobby: MultiplayerLobby): Result<Unit> {
        val path = "lobbies/${lobby.id}"
        return try {
            val uid = requireUserId()
            // Remove live player document first
            runCatching {
                db.collection("lobbies").document(lobby.id)
                    .collection("players").document(uid)
                    .delete().await()
            }
            val updatedMembers = lobby.memberUids.filter { it != uid }
            db.collection("lobbies").document(lobby.id).update(
                mapOf(
                    "memberUids" to updatedMembers,
                    "activePlayersCount" to updatedMembers.size.toLong(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeLobbyPlayers(
        lobbyId: String,
        lobbyVisibility: String,
        currentUserId: String
    ): Flow<List<LobbyPlayerDoc>> = flow {
        val path = "lobbies/$lobbyId/players"
        val baseQuery = db.collection("lobbies").document(lobbyId)
            .collection("players")
            .whereEqualTo("lobbyId", lobbyId)
        val alignedQuery = if (lobbyVisibility == "public") {
            baseQuery.whereEqualTo("lobbyVisibility", "public")
        } else {
            baseQuery.whereEqualTo("userId", currentUserId)
        }
        emitAll(
            alignedQuery.snapshots()
                .map { snap ->
                    snap.toObjects(LobbyPlayerDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logFlowErrorIfSignedIn(error, OperationType.LIST, path, currentUserId)
                    throw error
                }
        )
    }

    suspend fun syncPlayerState(
        lobbyId: String,
        lobbyVisibility: String,
        displayName: String,
        x: Double,
        y: Double,
        z: Double,
        yaw: Double,
        speed: Double,
        inVehicle: Boolean,
        vehicleType: String,
        vehicleColor: String,
        wantedStars: Int,
        talking: Boolean,
        voiceLevel: Double
    ): Result<Unit> {
        var path = "lobbies/$lobbyId/players"
        return try {
            val uid = requireUserId()
            val ref = db.collection("lobbies").document(lobbyId)
                .collection("players").document(uid)
            path = ref.path
            val payload = mapOf(
                "userId" to uid,
                "lobbyId" to lobbyId,
                "lobbyVisibility" to (if (lobbyVisibility == "private") "private" else "public"),
                "displayName" to displayName.trim().ifBlank { "Driver" }.take(40),
                "x" to x.coerceIn(-999.0, 999.0),
                "y" to y.coerceIn(-49.0, 499.0),
                "z" to z.coerceIn(-999.0, 999.0),
                "yaw" to ((yaw % 360.0)).coerceIn(-719.0, 719.0),
                "speed" to speed.coerceIn(-49.0, 349.0),
                "inVehicle" to inVehicle,
                "vehicleType" to vehicleType.take(24),
                "vehicleColor" to vehicleColor.take(20),
                "wantedStars" to wantedStars.coerceIn(0, 5).toLong(),
                "talking" to talking,
                "voiceLevel" to voiceLevel.coerceIn(0.0, 1.0),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeVoicePackets(
        lobbyId: String,
        lobbyVisibility: String,
        currentUserId: String
    ): Flow<List<VoicePacketDoc>> = flow {
        val path = "lobbies/$lobbyId/voice_packets"
        val baseQuery = db.collection("lobbies").document(lobbyId)
            .collection("voice_packets")
            .whereEqualTo("lobbyId", lobbyId)
        val alignedQuery = if (lobbyVisibility == "public") {
            baseQuery.whereEqualTo("lobbyVisibility", "public")
        } else {
            baseQuery.whereEqualTo("senderId", currentUserId)
        }
        emitAll(
            alignedQuery.snapshots()
                .map { snap ->
                    snap.toObjects(VoicePacketDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                        .take(15)
                }
                .catch { error ->
                    logFlowErrorIfSignedIn(error, OperationType.LIST, path, currentUserId)
                    throw error
                }
        )
    }

    suspend fun sendVoicePacket(
        lobbyId: String,
        lobbyVisibility: String,
        senderName: String,
        audioBase64: String,
        sampleRate: Int,
        durationMs: Int
    ): Result<Unit> {
        var path = "lobbies/$lobbyId/voice_packets"
        return try {
            val uid = requireUserId()
            require(audioBase64.isNotEmpty() && audioBase64.length <= 24000) { "Voice chunk out of bounds." }
            val ref = db.collection("lobbies").document(lobbyId)
                .collection("voice_packets").document()
            path = ref.path
            val payload = mapOf(
                "senderId" to uid,
                "senderName" to senderName.trim().ifBlank { "Driver" }.take(40),
                "lobbyId" to lobbyId,
                "lobbyVisibility" to (if (lobbyVisibility == "private") "private" else "public"),
                "audioBase64" to audioBase64,
                "sampleRate" to sampleRate.coerceIn(4000, 16000).toLong(),
                "durationMs" to durationMs.coerceIn(50, 2000).toLong(),
                "createdAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observeLobbyMessages(
        lobbyId: String,
        lobbyVisibility: String,
        currentUserId: String
    ): Flow<List<LobbyChatMessage>> = flow {
        val path = "lobbies/$lobbyId/messages"
        val baseQuery = db.collection("lobbies").document(lobbyId)
            .collection("messages")
            .whereEqualTo("lobbyId", lobbyId)
        val alignedQuery = if (lobbyVisibility == "public") {
            baseQuery.whereEqualTo("lobbyVisibility", "public")
        } else {
            baseQuery.whereEqualTo("senderId", currentUserId)
        }
        emitAll(
            alignedQuery.snapshots()
                .map { snap ->
                    snap.toObjects(LobbyChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                        .take(30)
                }
                .catch { error ->
                    logFlowErrorIfSignedIn(error, OperationType.LIST, path, currentUserId)
                    throw error
                }
        )
    }

    suspend fun sendLobbyMessage(
        lobbyId: String,
        lobbyVisibility: String,
        senderName: String,
        text: String
    ): Result<Unit> {
        var path = "lobbies/$lobbyId/messages"
        return try {
            val uid = requireUserId()
            val clean = text.trim().take(200)
            require(clean.isNotEmpty()) { "Message cannot be empty." }
            val ref = db.collection("lobbies").document(lobbyId)
                .collection("messages").document()
            path = ref.path
            val payload = mapOf(
                "senderId" to uid,
                "senderName" to senderName.trim().ifBlank { "Driver" }.take(40),
                "lobbyId" to lobbyId,
                "lobbyVisibility" to (if (lobbyVisibility == "private") "private" else "public"),
                "text" to clean,
                "createdAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // 3. Custom Missions
    // -------------------------------------------------------------------------

    fun observeCommunityMissions(currentUserId: String): Flow<List<CustomMissionDoc>> = flow {
        val path = "custom_missions"
        emitAll(
            db.collection("custom_missions")
                .whereEqualTo("published", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(CustomMissionDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logFlowErrorIfSignedIn(error, OperationType.LIST, path, currentUserId)
                    throw error
                }
        )
    }

    fun observeMyMissions(userId: String): Flow<List<CustomMissionDoc>> = flow {
        val path = "custom_missions"
        emitAll(
            db.collection("custom_missions")
                .whereEqualTo("creatorId", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(CustomMissionDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logFlowErrorIfSignedIn(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun createCustomMission(
        creatorName: String,
        title: String,
        description: String,
        missionType: String,
        district: String,
        rewardCash: Int,
        timeLimitSec: Int,
        targetX: Float,
        targetZ: Float,
        published: Boolean
    ): Result<CustomMissionDoc> {
        var docPath = "custom_missions"
        return try {
            val uid = requireUserId()
            val safeTitle = title.trim().take(50)
            require(safeTitle.length >= 3) { "Mission title must be at least 3 characters." }
            val safeDesc = description.trim().ifBlank { "Custom Los Santosh contract." }.take(200)
            val safeType = if (missionType in listOf("race", "heist", "stunt", "escape")) missionType else "race"
            val ref = db.collection("custom_missions").document()
            docPath = ref.path
            val payload = mapOf(
                "creatorId" to uid,
                "creatorName" to creatorName.trim().ifBlank { "Driver" }.take(40),
                "title" to safeTitle,
                "description" to safeDesc,
                "missionType" to safeType,
                "district" to district.trim().ifBlank { "Downtown Los Santosh" }.take(40),
                "rewardCash" to rewardCash.coerceIn(500, 100000).toLong(),
                "timeLimitSec" to timeLimitSec.coerceIn(20, 600).toLong(),
                "targetX" to targetX.toDouble().coerceIn(-450.0, 450.0),
                "targetZ" to targetZ.toDouble().coerceIn(-450.0, 450.0),
                "published" to published,
                "playsCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(
                CustomMissionDoc(
                    id = ref.id,
                    creatorId = uid,
                    creatorName = creatorName,
                    title = safeTitle,
                    description = safeDesc,
                    missionType = safeType,
                    district = district,
                    rewardCash = rewardCash.toLong(),
                    timeLimitSec = timeLimitSec.toLong(),
                    targetX = targetX.toDouble(),
                    targetZ = targetZ.toDouble(),
                    published = published,
                    playsCount = 0L
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun incrementMissionPlays(missionId: String): Result<Unit> {
        val path = "custom_missions/$missionId"
        return try {
            requireUserId()
            db.collection("custom_missions").document(missionId).update(
                mapOf(
                    "playsCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCustomMission(missionId: String): Result<Unit> {
        val path = "custom_missions/$missionId"
        return try {
            requireUserId()
            db.collection("custom_missions").document(missionId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun logFlowErrorIfSignedIn(
        error: Throwable,
        op: OperationType,
        path: String,
        expectedUid: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }
}
