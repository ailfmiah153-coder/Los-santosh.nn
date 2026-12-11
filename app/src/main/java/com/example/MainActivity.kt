package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.opengl.GLSurfaceView
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.GoogleAuthHelper
import com.example.data.LosSantoshRepository
import com.example.game.LosSantoshRenderer
import com.example.ui.ActiveModal
import com.example.ui.AuthScreen
import com.example.ui.GameHudOverlay
import com.example.ui.GarageAndSettingsModal
import com.example.ui.LosSantoshViewModel
import com.example.ui.MissionsModal
import com.example.ui.MultiplayerModal
import com.example.ui.UiState
import com.example.ui.WorldMapModal
import com.example.ui.theme.LosSantoshTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LosSantoshTheme {
                LosSantoshRootApp()
            }
        }
    }
}

@Composable
private fun LosSantoshRootApp() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            LosSantoshGameScreen(
                currentUserId = user.uid,
                initialDisplayName = user.displayName ?: "Rousan Crew"
            )
        }
    }
}

@Composable
private fun LosSantoshGameScreen(
    currentUserId: String,
    initialDisplayName: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: LosSantoshViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                LosSantoshViewModel(
                    repository = LosSantoshRepository(db),
                    currentUserId = currentUserId,
                    initialDisplayName = initialDisplayName
                )
            }
        }
    )

    val hud by viewModel.hudState.collectAsStateWithLifecycle()
    val profileState by viewModel.userProfile.collectAsStateWithLifecycle()
    val activeLobby by viewModel.activeLobby.collectAsStateWithLifecycle()
    val publicLobbies by viewModel.publicLobbies.collectAsStateWithLifecycle()
    val lobbyPlayers by viewModel.lobbyPlayers.collectAsStateWithLifecycle()
    val lobbyMessages by viewModel.lobbyMessages.collectAsStateWithLifecycle()
    val communityMissions by viewModel.communityMissions.collectAsStateWithLifecycle()
    val myMissions by viewModel.myMissions.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()

    var activeModal by remember { mutableStateOf(ActiveModal.NONE) }

    // Runtime RECORD_AUDIO Permission Flow for Online Voice Chat
    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.voiceManager.setPermissionGranted(granted)
        if (granted) {
            viewModel.voiceManager.toggleMic()
            viewModel.showStatus("Voice Chat Microphone Ready!")
        } else {
            viewModel.showStatus("Microphone permission denied — voice chat muted.")
        }
    }

    LaunchedEffect(Unit) {
        val hasAudio = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        viewModel.voiceManager.setPermissionGranted(hasAudio)
    }

    fun requestOrToggleMic() {
        val hasAudio = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasAudio) {
            viewModel.voiceManager.setPermissionGranted(true)
            val enabled = viewModel.voiceManager.toggleMic()
            viewModel.showStatus(if (enabled) "Voice Mic Active" else "Voice Mic Muted")
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val userProfile = (profileState as? UiState.Success)?.data
    val cash = userProfile?.cash ?: 25000L

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. Live 60FPS OpenGL ES 2.0 3D Open World Viewport + Touch Camera Orbit
        LosSantoshGlViewport(
            viewModel = viewModel,
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        viewModel.simulation.input.cameraYawDelta += dragAmount.x * 0.28f
                        viewModel.simulation.input.cameraPitchDelta += dragAmount.y * 0.16f
                    }
                }
        )

        // 2. GTA-Style Mobile HUD Overlay
        GameHudOverlay(
            hud = hud,
            cash = cash,
            activeLobby = activeLobby,
            onlinePlayerCount = lobbyPlayers.size.coerceAtLeast(1),
            voiceState = voiceState,
            statusBanner = statusBanner,
            controlInput = viewModel.simulation.input,
            onOpenMap = { activeModal = ActiveModal.WORLD_MAP },
            onOpenMissions = { activeModal = ActiveModal.MISSIONS },
            onOpenMultiplayer = { activeModal = ActiveModal.MULTIPLAYER },
            onOpenGarageSettings = { activeModal = ActiveModal.GARAGE_SETTINGS },
            onCycleCamera = { viewModel.onCycleCamera() },
            onToggleVehicle = { viewModel.onToggleVehicle() },
            onJump = { viewModel.onJump() },
            onHonk = { viewModel.onHonk() },
            onCancelMission = { viewModel.simulation.cancelMission() },
            onVoiceButtonPressed = { held -> viewModel.voiceManager.setPushToTalkHeld(held) },
            onRequestMicToggle = { requestOrToggleMic() }
        )

        // 3. Modals (Map, Missions, Multiplayer/Voice, Garage/Credits)
        when (activeModal) {
            ActiveModal.NONE -> Unit
            ActiveModal.WORLD_MAP -> WorldMapModal(
                hud = hud,
                onSetWaypoint = { x, z -> viewModel.onSetWaypoint(x, z) },
                onFastTravel = { x, z -> viewModel.onFastTravel(x, z) },
                onDismiss = { activeModal = ActiveModal.NONE }
            )
            ActiveModal.MISSIONS -> MissionsModal(
                hud = hud,
                currentUserId = currentUserId,
                communityMissions = communityMissions,
                myMissions = myMissions,
                onStartStory = { viewModel.onStartStoryMission(it) },
                onStartCustom = { viewModel.onStartCustomMission(it) },
                onCreateCustom = { title, desc, type, district, reward, timeSec, tx, tz, pub, launch ->
                    viewModel.onCreateCustomMission(title, desc, type, district, reward, timeSec, tx, tz, pub, launch)
                },
                onDeleteCustom = { viewModel.onDeleteCustomMission(it) },
                onDismiss = { activeModal = ActiveModal.NONE }
            )
            ActiveModal.MULTIPLAYER -> MultiplayerModal(
                activeLobby = activeLobby,
                publicLobbies = publicLobbies,
                lobbyPlayers = lobbyPlayers,
                lobbyMessages = lobbyMessages,
                voiceState = voiceState,
                onCreateLobby = { viewModel.onCreateLobby(it) },
                onJoinLobby = { viewModel.onJoinLobby(it) },
                onLeaveLobby = { viewModel.onLeaveLobby() },
                onSendChat = { viewModel.onSendLobbyChat(it) },
                onRequestMicPermissionAndToggle = { requestOrToggleMic() },
                onTogglePttMode = { viewModel.voiceManager.setPushToTalkMode(it) },
                onToggleDeafen = { viewModel.voiceManager.toggleDeafen() },
                onDismiss = { activeModal = ActiveModal.NONE }
            )
            ActiveModal.GARAGE_SETTINGS -> GarageAndSettingsModal(
                hud = hud,
                profile = userProfile,
                onSpawnVehicle = { type, color -> viewModel.onSpawnVehicle(type, color) },
                onSelectWeather = { viewModel.onSelectWeather(it) },
                onSaveProfile = { name, outfit, fav -> viewModel.onSaveCustomization(name, outfit, fav) },
                onTriggerChase = { viewModel.onTriggerChase() },
                onClearWanted = { viewModel.onClearWanted() },
                onSignOut = {
                    activeModal = ActiveModal.NONE
                    GoogleAuthHelper.signOut(
                        credentialManager = credentialManager,
                        scope = scope,
                        onBeforeSignOut = { viewModel.prepareForSignOut() }
                    )
                },
                onDismiss = { activeModal = ActiveModal.NONE }
            )
        }
    }
}

@Composable
private fun LosSantoshGlViewport(
    viewModel: LosSantoshViewModel,
    modifier: Modifier = Modifier
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var glViewRef by remember { mutableStateOf<GLSurfaceView?>(null) }

    DisposableEffect(lifecycleOwner, glViewRef) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> glViewRef?.onResume()
                Lifecycle.Event.ON_PAUSE -> glViewRef?.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            glViewRef?.onPause()
        }
    }

    AndroidView(
        factory = { ctx ->
            GLSurfaceView(ctx).apply {
                setEGLContextClientVersion(2)
                preserveEGLContextOnPause = true
                setRenderer(LosSantoshRenderer(viewModel.simulation))
                renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
                glViewRef = this
            }
        },
        modifier = modifier
    )
}
