package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CustomMissionDoc
import com.example.data.LobbyChatMessage
import com.example.data.LobbyPlayerDoc
import com.example.data.LosSantoshRepository
import com.example.data.MultiplayerLobby
import com.example.data.UserProfile
import com.example.game.CameraMode
import com.example.game.GameSimulation
import com.example.game.HudSnapshot
import com.example.game.RemotePlayerAvatar
import com.example.game.StoryMissionPreset
import com.example.game.VehicleType
import com.example.game.WeatherPreset
import com.example.voice.VoiceChatManager
import com.example.voice.VoiceUiState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

class LosSantoshViewModel(
    private val repository: LosSantoshRepository,
    val currentUserId: String,
    initialDisplayName: String
) : ViewModel() {

    private val defaultDisplayName = initialDisplayName.trim().ifBlank { "Santosh Driver" }.take(40)

    val simulation = GameSimulation(
        onCashEarned = { amount, missionCompleted ->
            viewModelScope.launch {
                val xpGain = if (missionCompleted) 250L else 60L
                repository.awardCashAndXp(currentUserId, amount.toLong(), xpGain, missionCompleted)
            }
        }
    )

    val voiceManager = VoiceChatManager { audioBase64, sampleRate, durationMs ->
        val lobby = _activeLobby.value ?: return@VoiceChatManager
        val name = currentDisplayName()
        viewModelScope.launch {
            repository.sendVoicePacket(
                lobbyId = lobby.id,
                lobbyVisibility = lobby.visibility,
                senderName = name,
                audioBase64 = audioBase64,
                sampleRate = sampleRate,
                durationMs = durationMs
            )
        }
    }

    val voiceState: StateFlow<VoiceUiState> = voiceManager.state

    private val _hudState = MutableStateFlow(HudSnapshot())
    val hudState: StateFlow<HudSnapshot> = _hudState.asStateFlow()

    private val _activeLobby = MutableStateFlow<MultiplayerLobby?>(null)
    val activeLobby: StateFlow<MultiplayerLobby?> = _activeLobby.asStateFlow()

    private val _lobbyPlayers = MutableStateFlow<List<LobbyPlayerDoc>>(emptyList())
    val lobbyPlayers: StateFlow<List<LobbyPlayerDoc>> = _lobbyPlayers.asStateFlow()

    private val _lobbyMessages = MutableStateFlow<List<LobbyChatMessage>>(emptyList())
    val lobbyMessages: StateFlow<List<LobbyChatMessage>> = _lobbyMessages.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    val userProfile: StateFlow<UiState<UserProfile?>> = repository.observeUserProfile(currentUserId)
        .map<UserProfile?, UiState<UserProfile?>> { profile ->
            if (profile != null) {
                simulation.playerOutfitColorKey = profile.outfitColor
            }
            UiState.Success(profile)
        }
        .catch { error -> handleFlowError(error, "Failed to observe player profile") { emit(UiState.Error(it)) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val publicLobbies: StateFlow<UiState<List<MultiplayerLobby>>> = repository.observePublicLobbies(currentUserId)
        .map<List<MultiplayerLobby>, UiState<List<MultiplayerLobby>>> { UiState.Success(it) }
        .catch { error -> handleFlowError(error, "Failed to load online lobbies") { emit(UiState.Error(it)) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val communityMissions: StateFlow<UiState<List<CustomMissionDoc>>> = repository.observeCommunityMissions(currentUserId)
        .map<List<CustomMissionDoc>, UiState<List<CustomMissionDoc>>> { UiState.Success(it) }
        .catch { error -> handleFlowError(error, "Failed to load custom missions") { emit(UiState.Error(it)) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val myMissions: StateFlow<UiState<List<CustomMissionDoc>>> = repository.observeMyMissions(currentUserId)
        .map<List<CustomMissionDoc>, UiState<List<CustomMissionDoc>>> { UiState.Success(it) }
        .catch { error -> handleFlowError(error, "Failed to load your missions") { emit(UiState.Error(it)) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    private var lobbyPlayersJob: Job? = null
    private var lobbyVoiceJob: Job? = null
    private var lobbyChatJob: Job? = null
    private var positionSyncJob: Job? = null

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(currentUserId, defaultDisplayName)
        }
        // Smooth 15Hz HUD snapshot loop for Compose UI
        viewModelScope.launch {
            while (isActive) {
                _hudState.value = simulation.buildHudSnapshot()
                delay(66L)
            }
        }
    }

    fun currentDisplayName(): String {
        val state = userProfile.value
        return if (state is UiState.Success && !state.data?.displayName.isNullOrBlank()) {
            state.data!!.displayName
        } else {
            defaultDisplayName
        }
    }

    fun showStatus(msg: String) {
        _statusBanner.value = msg
        viewModelScope.launch {
            delay(3200L)
            if (_statusBanner.value == msg) _statusBanner.value = null
        }
    }

    // -------------------------------------------------------------------------
    // Gameplay Controls & Actions
    // -------------------------------------------------------------------------

    fun onToggleVehicle() {
        val entered = simulation.toggleEnterExitVehicle()
        if (entered) {
            val name = simulation.activeVehicle?.type?.displayName ?: "Vehicle"
            showStatus("Entered $name")
        }
    }

    fun onJump() {
        simulation.jump()
    }

    fun onHonk() {
        simulation.honkHorn()
    }

    fun onCycleCamera() {
        val mode = simulation.cycleCameraMode()
        showStatus("Camera: ${mode.label}")
    }

    fun onSelectWeather(preset: WeatherPreset) {
        simulation.weather = preset
        showStatus("Weather: ${preset.label}")
    }

    fun onSpawnVehicle(type: VehicleType, colorKey: String) {
        simulation.spawnAndEnterVehicle(type, colorKey)
    }

    fun onSetWaypoint(x: Float, z: Float) {
        simulation.setWaypoint(x, z)
        showStatus("GPS Waypoint Set")
    }

    fun onFastTravel(x: Float, z: Float) {
        simulation.fastTravelTo(x, z)
    }

    fun onClearWanted() {
        simulation.clearWantedLevel()
        showStatus("Wanted Level Cleared")
    }

    fun onTriggerChase() {
        simulation.triggerWantedChase()
        showStatus("LSPD Alerted! Evade Pursuit!")
    }

    fun onStartStoryMission(preset: StoryMissionPreset) {
        simulation.startMission(
            id = preset.id,
            title = preset.title,
            description = preset.description,
            missionType = preset.missionType,
            district = preset.district,
            rewardCash = preset.rewardCash,
            timeLimitSec = preset.timeLimitSec,
            targetX = preset.targetX,
            targetZ = preset.targetZ,
            isCustom = false
        )
    }

    fun onStartCustomMission(doc: CustomMissionDoc) {
        simulation.startMission(
            id = doc.id,
            title = doc.title,
            description = doc.description,
            missionType = doc.missionType,
            district = doc.district,
            rewardCash = doc.rewardCash.toInt(),
            timeLimitSec = doc.timeLimitSec.toInt(),
            targetX = doc.targetX.toFloat(),
            targetZ = doc.targetZ.toFloat(),
            isCustom = true
        )
        if (doc.id.isNotBlank()) {
            viewModelScope.launch {
                repository.incrementMissionPlays(doc.id)
            }
        }
    }

    fun onCreateCustomMission(
        title: String,
        description: String,
        missionType: String,
        district: String,
        rewardCash: Int,
        timeLimitSec: Int,
        targetX: Float,
        targetZ: Float,
        published: Boolean,
        launchImmediately: Boolean
    ) {
        viewModelScope.launch {
            val result = repository.createCustomMission(
                creatorName = currentDisplayName(),
                title = title,
                description = description,
                missionType = missionType,
                district = district,
                rewardCash = rewardCash,
                timeLimitSec = timeLimitSec,
                targetX = targetX,
                targetZ = targetZ,
                published = published
            )
            result.onSuccess { created ->
                showStatus("Mission \"${created.title}\" saved to cloud!")
                if (launchImmediately) {
                    onStartCustomMission(created)
                }
            }.onFailure { err ->
                showStatus(err.localizedMessage ?: "Could not save custom mission.")
            }
        }
    }

    fun onDeleteCustomMission(missionId: String) {
        viewModelScope.launch {
            repository.deleteCustomMission(missionId)
                .onSuccess { showStatus("Custom mission removed.") }
                .onFailure { showStatus(it.localizedMessage ?: "Failed to delete mission.") }
        }
    }

    fun onSaveCustomization(displayName: String, outfitColor: String, favoriteVehicle: String) {
        simulation.playerOutfitColorKey = outfitColor
        viewModelScope.launch {
            repository.updateCustomization(currentUserId, displayName, outfitColor, favoriteVehicle)
                .onSuccess { showStatus("Profile & style saved!") }
                .onFailure { showStatus(it.localizedMessage ?: "Failed to update profile.") }
        }
    }

    // -------------------------------------------------------------------------
    // Online Multiplayer & Voice Chat Session Lifecycle
    // -------------------------------------------------------------------------

    fun onCreateLobby(name: String, visibility: String = "public") {
        viewModelScope.launch {
            val res = repository.createLobby(name, simulation.weather.key, visibility)
            res.onSuccess { lobby ->
                attachToLobby(lobby)
                showStatus("Hosting Online Session: ${lobby.name}")
            }.onFailure { err ->
                showStatus(err.localizedMessage ?: "Failed to create lobby.")
            }
        }
    }

    fun onJoinLobby(lobby: MultiplayerLobby) {
        viewModelScope.launch {
            val res = repository.joinLobby(lobby)
            res.onSuccess {
                attachToLobby(lobby)
                simulation.weather = WeatherPreset.fromKey(lobby.weather)
                showStatus("Joined Session: ${lobby.name}")
            }.onFailure { err ->
                showStatus(err.localizedMessage ?: "Failed to join lobby.")
            }
        }
    }

    fun onLeaveLobby() {
        val current = _activeLobby.value ?: return
        detachLobbyListeners()
        _activeLobby.value = null
        viewModelScope.launch {
            repository.leaveLobby(current)
            showStatus("Left online session (Solo Free Roam)")
        }
    }

    fun onSendLobbyChat(text: String) {
        val lobby = _activeLobby.value ?: return
        viewModelScope.launch {
            repository.sendLobbyMessage(lobby.id, lobby.visibility, currentDisplayName(), text)
                .onFailure { showStatus(it.localizedMessage ?: "Failed to send message.") }
        }
    }

    private fun attachToLobby(lobby: MultiplayerLobby) {
        detachLobbyListeners()
        _activeLobby.value = lobby

        // 1. Live 3D Players Observer
        lobbyPlayersJob = viewModelScope.launch {
            repository.observeLobbyPlayers(lobby.id, lobby.visibility, currentUserId)
                .catch { err ->
                    val fsErr = generateSequence(err) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && err is CancellationException) throw err
                    Log.w(TAG, "Lobby players stream error", fsErr ?: err)
                }
                .collect { docs ->
                    _lobbyPlayers.value = docs
                    simulation.remotePlayers = docs
                        .filter { it.userId != currentUserId }
                        .map { d ->
                            RemotePlayerAvatar(
                                userId = d.userId,
                                displayName = d.displayName,
                                x = d.x.toFloat(),
                                y = d.y.toFloat(),
                                z = d.z.toFloat(),
                                yawDeg = d.yaw.toFloat(),
                                speedKmh = d.speed.toFloat(),
                                inVehicle = d.inVehicle,
                                vehicleType = VehicleType.fromKey(d.vehicleType),
                                vehicleColorKey = d.vehicleColor,
                                wantedStars = d.wantedStars.toInt(),
                                talking = d.talking,
                                voiceLevel = d.voiceLevel.toFloat()
                            )
                        }
                }
        }

        // 2. Live Online Voice Audio Packets Receiver
        lobbyVoiceJob = viewModelScope.launch {
            val joinedAtMillis = System.currentTimeMillis() - 2000L
            repository.observeVoicePackets(lobby.id, lobby.visibility, currentUserId)
                .catch { err ->
                    val fsErr = generateSequence(err) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && err is CancellationException) throw err
                    Log.w(TAG, "Voice packets stream error", fsErr ?: err)
                }
                .collect { packets ->
                    packets.filter { it.senderId != currentUserId }
                        .sortedBy { it.createdAt?.toDate()?.time ?: 0L }
                        .forEach { pkt ->
                            val ts = pkt.createdAt?.toDate()?.time ?: System.currentTimeMillis()
                            if (ts >= joinedAtMillis) {
                                voiceManager.playIncomingPacket(
                                    packetId = pkt.id,
                                    senderName = pkt.senderName,
                                    audioBase64 = pkt.audioBase64,
                                    pktSampleRate = pkt.sampleRate.toInt()
                                )
                            }
                        }
                }
        }

        // 3. Live Crew Radio Text Chat
        lobbyChatJob = viewModelScope.launch {
            repository.observeLobbyMessages(lobby.id, lobby.visibility, currentUserId)
                .catch { err ->
                    val fsErr = generateSequence(err) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && err is CancellationException) throw err
                    Log.w(TAG, "Lobby chat stream error", fsErr ?: err)
                }
                .collect { msgs ->
                    _lobbyMessages.value = msgs
                }
        }

        // 4. Periodic 3D Position & Voice Status Broadcast (2Hz)
        positionSyncJob = viewModelScope.launch {
            while (isActive) {
                val snap = simulation.buildHudSnapshot()
                val vState = voiceManager.state.value
                val activeVeh = simulation.activeVehicle
                repository.syncPlayerState(
                    lobbyId = lobby.id,
                    lobbyVisibility = lobby.visibility,
                    displayName = currentDisplayName(),
                    x = snap.playerX.toDouble(),
                    y = snap.playerY.toDouble(),
                    z = snap.playerZ.toDouble(),
                    yaw = snap.playerYawDeg.toDouble(),
                    speed = snap.speedKmh.toDouble(),
                    inVehicle = snap.inVehicle,
                    vehicleType = activeVeh?.type?.key ?: "supercar",
                    vehicleColor = activeVeh?.colorKey ?: simulation.playerOutfitColorKey,
                    wantedStars = snap.wantedStars,
                    talking = vState.talking,
                    voiceLevel = vState.voiceLevel.toDouble()
                )
                delay(500L)
            }
        }
    }

    private fun detachLobbyListeners() {
        lobbyPlayersJob?.cancel()
        lobbyVoiceJob?.cancel()
        lobbyChatJob?.cancel()
        positionSyncJob?.cancel()
        lobbyPlayersJob = null
        lobbyVoiceJob = null
        lobbyChatJob = null
        positionSyncJob = null
        _lobbyPlayers.value = emptyList()
        _lobbyMessages.value = emptyList()
        simulation.remotePlayers = emptyList()
    }

    suspend fun prepareForSignOut() {
        val current = _activeLobby.value
        detachLobbyListeners()
        _activeLobby.value = null
        voiceManager.release()
        if (current != null) {
            repository.leaveLobby(current)
        }
    }

    private suspend fun handleFlowError(
        error: Throwable,
        fallbackMessage: String,
        emitError: suspend (String) -> Unit
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, fallbackMessage, rootError)
        emitError(rootError.localizedMessage ?: fallbackMessage)
    }

    override fun onCleared() {
        super.onCleared()
        detachLobbyListeners()
        voiceManager.release()
    }

    companion object {
        private const val TAG = "LosSantoshVM"
        private const val STOP_TIMEOUT_MS = 5000L
    }
}
