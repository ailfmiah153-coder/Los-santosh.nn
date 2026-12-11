package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Driver",
    val cash: Long = 25000L,
    val xp: Long = 0L,
    val missionsCompleted: Long = 0L,
    val outfitColor: String = "gold",
    val favoriteVehicle: String = "supercar",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MultiplayerLobby(
    @DocumentId val id: String = "",
    val hostId: String = "",
    val name: String = "Los Santosh Free Roam",
    val visibility: String = "public",
    val weather: String = "sunset",
    val maxPlayers: Long = 12L,
    val memberUids: List<String> = emptyList(),
    val activePlayersCount: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LobbyPlayerDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val lobbyId: String = "",
    val lobbyVisibility: String = "public",
    val displayName: String = "Driver",
    val x: Double = 0.0,
    val y: Double = 0.0,
    val z: Double = 32.0,
    val yaw: Double = 0.0,
    val speed: Double = 0.0,
    val inVehicle: Boolean = false,
    val vehicleType: String = "supercar",
    val vehicleColor: String = "gold",
    val wantedStars: Long = 0L,
    val talking: Boolean = false,
    val voiceLevel: Double = 0.0,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VoicePacketDoc(
    @DocumentId val id: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val lobbyId: String = "",
    val lobbyVisibility: String = "public",
    val audioBase64: String = "",
    val sampleRate: Long = 8000L,
    val durationMs: Long = 450L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LobbyChatMessage(
    @DocumentId val id: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val lobbyId: String = "",
    val lobbyVisibility: String = "public",
    val text: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CustomMissionDoc(
    @DocumentId val id: String = "",
    val creatorId: String = "",
    val creatorName: String = "",
    val title: String = "",
    val description: String = "",
    val missionType: String = "race",
    val district: String = "Downtown Los Santosh",
    val rewardCash: Long = 10000L,
    val timeLimitSec: Long = 90L,
    val targetX: Double = 0.0,
    val targetZ: Double = -240.0,
    val published: Boolean = true,
    val playsCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
