package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.HearingDisabled
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.CustomMissionDoc
import com.example.data.LobbyChatMessage
import com.example.data.LobbyPlayerDoc
import com.example.data.MultiplayerLobby
import com.example.data.UserProfile
import com.example.game.BlipType
import com.example.game.HudSnapshot
import com.example.game.LosSantoshMap
import com.example.game.StoryMissionPreset
import com.example.game.VehicleType
import com.example.game.WeatherPreset
import com.example.ui.theme.CarbonPanel
import com.example.ui.theme.MidnightAsphalt
import com.example.ui.theme.MoneyGreen
import com.example.ui.theme.MutedSilver
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.ObsidianNight
import com.example.ui.theme.PalmEmerald
import com.example.ui.theme.PoliceRed
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RadioCyan
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SunsetCoral
import com.example.ui.theme.SunsetGold
import com.example.voice.VoiceUiState

enum class ActiveModal {
    NONE,
    WORLD_MAP,
    MISSIONS,
    MULTIPLAYER,
    GARAGE_SETTINGS
}

@Composable
private fun ModalShell(
    title: String,
    subtitle: String,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit
) {
    BackHandler(onBack = onDismiss)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianNight.copy(alpha = 0.88f))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(14.dp)
    ) {
        Surface(
            color = MidnightAsphalt,
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.2.dp, SunsetGold.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxSize()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CarbonPanel)
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = title, style = MaterialTheme.typography.headlineLarge, color = SunsetGold)
                        Text(text = subtitle, style = MaterialTheme.typography.bodyMedium, color = MutedSilver)
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("modal_close_button")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Close", tint = PureWhite)
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                ) {
                    content()
                }
            }
        }
    }
}

// =============================================================================
// 1. FULL-SCREEN INTERACTIVE LOS SANTOSH WORLD MAP
// =============================================================================

@Composable
fun WorldMapModal(
    hud: HudSnapshot,
    onSetWaypoint: (Float, Float) -> Unit,
    onFastTravel: (Float, Float) -> Unit,
    onDismiss: () -> Unit
) {
    ModalShell(
        title = "LOS SANTOSH WORLD MAP",
        subtitle = "Tap anywhere on the map to set GPS • Tap any district to Fast Travel",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Interactive Tap-to-GPS Satellite Canvas
            Surface(
                color = Color(0xFF141B29),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.5.dp, SunsetGold.copy(alpha = 0.6f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(270.dp)
                    .pointerInput(Unit) {
                        detectTapGestures { tap ->
                            val worldX = ((tap.x / size.width) * 760f) - 380f
                            val worldZ = ((tap.y / size.height) * 760f) - 380f
                            onSetWaypoint(worldX, worldZ)
                        }
                    }
                    .testTag("world_map_canvas")
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    fun wx(x: Float) = ((x + 380f) / 760f) * size.width
                    fun wz(z: Float) = ((z + 380f) / 760f) * size.height

                    // Ocean & Beach
                    drawRect(Color(0xFF1A4B7C), Offset.Zero, Size(wx(-245f), size.height))
                    drawRect(Color(0xFFC2A063), Offset(wx(-245f), 0f), Size(wx(-175f) - wx(-245f), size.height))
                    // Vinewood Green Hills
                    drawRect(Color(0xFF1E4427), Offset(wx(-175f), 0f), Size(size.width - wx(-175f), wz(-190f)))
                    // Grove Park
                    drawRect(Color(0xFF214A2B), Offset(wx(130f), wz(125f)), Size(wx(235f) - wx(130f), wz(235f) - wz(125f)))

                    // Roads
                    for (r in LosSantoshMap.roads) {
                        drawRect(
                            color = Color(0xFF475569),
                            topLeft = Offset(wx(r.x - r.width / 2f), wz(r.z - r.length / 2f)),
                            size = Size((r.width / 760f) * size.width, (r.length / 760f) * size.height)
                        )
                    }

                    // District Pins
                    for (d in LosSantoshMap.districts) {
                        drawCircle(d.accentColor.copy(alpha = 0.25f), 14f, Offset(wx(d.centerX), wz(d.centerZ)))
                        drawCircle(d.accentColor, 6f, Offset(wx(d.centerX), wz(d.centerZ)))
                    }

                    // Blips
                    for (b in hud.blips) {
                        val c = when (b.type) {
                            BlipType.POLICE -> PoliceRed
                            BlipType.REMOTE_PLAYER -> RadioCyan
                            BlipType.REMOTE_TALKING -> MoneyGreen
                            BlipType.MISSION_TARGET -> SunsetGold
                            BlipType.WAYPOINT -> RadioCyan
                            else -> Color.Transparent
                        }
                        if (c != Color.Transparent) {
                            drawCircle(c, 7f, Offset(wx(b.x), wz(b.z)))
                        }
                    }

                    // Player Position
                    val px = wx(hud.playerX)
                    val pz = wz(hud.playerZ)
                    drawCircle(PureWhite.copy(alpha = 0.35f), 14f, Offset(px, pz))
                    drawCircle(PureWhite, 6.5f, Offset(px, pz))
                }
            }

            Text("ICONIC DISTRICTS — FAST TRAVEL", style = MaterialTheme.typography.titleLarge, color = NeonAmber)

            LosSantoshMap.districts.forEach { d ->
                Surface(
                    color = CarbonPanel,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, d.accentColor.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.LocationOn, contentDescription = d.name, tint = d.accentColor)
                            Column {
                                Text(d.name, style = MaterialTheme.typography.titleMedium, color = PureWhite)
                                Text(d.subtitle, style = MaterialTheme.typography.bodyMedium, color = MutedSilver)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(onClick = { onSetWaypoint(d.centerX, d.centerZ); onDismiss() }) {
                                Text("GPS")
                            }
                            Button(
                                onClick = { onFastTravel(d.centerX, d.centerZ); onDismiss() },
                                colors = ButtonDefaults.buttonColors(containerColor = SunsetGold, contentColor = ObsidianNight)
                            ) {
                                Text("GO")
                            }
                        }
                    }
                }
            }
        }
    }
}

// =============================================================================
// 2. MISSIONS & CLOUD CUSTOM MISSION CREATOR
// =============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MissionsModal(
    hud: HudSnapshot,
    currentUserId: String,
    communityMissions: UiState<List<CustomMissionDoc>>,
    myMissions: UiState<List<CustomMissionDoc>>,
    onStartStory: (StoryMissionPreset) -> Unit,
    onStartCustom: (CustomMissionDoc) -> Unit,
    onCreateCustom: (
        title: String, description: String, missionType: String, district: String,
        rewardCash: Int, timeLimitSec: Int, targetX: Float, targetZ: Float,
        published: Boolean, launchNow: Boolean
    ) -> Unit,
    onDeleteCustom: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }

    ModalShell(
        title = "MISSIONS & CREATOR STUDIO",
        subtitle = "Play Los Santosh contracts or design & publish your own custom missions",
        onDismiss = onDismiss
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            TabRow(selectedTabIndex = selectedTab, containerColor = CarbonPanel, contentColor = SunsetGold) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("STORY") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("CUSTOM") })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("CREATE") })
            }
            Spacer(modifier = Modifier.height(12.dp))

            when (selectedTab) {
                0 -> LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(LosSantoshMap.storyMissions) { m ->
                        Surface(
                            color = CarbonPanel,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, SunsetGold.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(m.title, style = MaterialTheme.typography.titleLarge, color = SunsetGold)
                                    Text(m.description, style = MaterialTheme.typography.bodyMedium, color = MutedSilver)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        "${m.district} • ${m.timeLimitSec}s • Reward $${m.rewardCash}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MoneyGreen
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Button(
                                    onClick = { onStartStory(m); onDismiss() },
                                    colors = ButtonDefaults.buttonColors(containerColor = SunsetGold, contentColor = ObsidianNight),
                                    modifier = Modifier.testTag("start_story_${m.id}")
                                ) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = "Play")
                                    Text("PLAY")
                                }
                            }
                        }
                    }
                }

                1 -> {
                    val merged = buildList {
                        if (myMissions is UiState.Success) addAll(myMissions.data)
                        if (communityMissions is UiState.Success) {
                            addAll(communityMissions.data.filter { cm -> none { it.id == cm.id } })
                        }
                    }
                    if (merged.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Filled.Flag, contentDescription = null, tint = SunsetGold, modifier = Modifier.size(44.dp))
                                Spacer(modifier = Modifier.height(8.dp))
                                Text("No custom missions yet.", style = MaterialTheme.typography.titleLarge, color = PureWhite)
                                Text("Switch to CREATE to build and publish your first Los Santosh mission!", style = MaterialTheme.typography.bodyMedium, color = MutedSilver)
                            }
                        }
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(merged, key = { it.id }) { doc ->
                                Surface(
                                    color = CarbonPanel,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, PalmEmerald.copy(alpha = 0.4f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(doc.title, style = MaterialTheme.typography.titleLarge, color = PureWhite)
                                            Text(doc.description, style = MaterialTheme.typography.bodyMedium, color = MutedSilver)
                                            Text(
                                                "By ${doc.creatorName} • ${doc.missionType.uppercase()} • +$${doc.rewardCash} • ${doc.playsCount} plays",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = PalmEmerald
                                            )
                                        }
                                        if (doc.creatorId == currentUserId) {
                                            IconButton(onClick = { onDeleteCustom(doc.id) }) {
                                                Icon(Icons.Filled.Delete, contentDescription = "Delete Mission", tint = SunsetCoral)
                                            }
                                        }
                                        Button(
                                            onClick = { onStartCustom(doc); onDismiss() },
                                            colors = ButtonDefaults.buttonColors(containerColor = PalmEmerald, contentColor = ObsidianNight)
                                        ) {
                                            Text("PLAY")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    var title by remember { mutableStateOf("") }
                    var desc by remember { mutableStateOf("") }
                    var type by remember { mutableStateOf("race") }
                    var districtIdx by remember { mutableIntStateOf(1) }
                    var useCurrentPos by remember { mutableStateOf(false) }
                    var reward by remember { mutableFloatStateOf(15000f) }
                    var timeSec by remember { mutableFloatStateOf(90f) }
                    var published by remember { mutableStateOf(true) }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it.take(50) },
                            label = { Text("Mission Title (min 3 chars)") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("custom_mission_title_input")
                        )
                        OutlinedTextField(
                            value = desc,
                            onValueChange = { desc = it.take(200) },
                            label = { Text("Mission Briefing") },
                            modifier = Modifier.fillMaxWidth()
                        )

                        Text("MISSION TYPE", style = MaterialTheme.typography.labelLarge, color = NeonAmber)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("race", "heist", "stunt", "escape").forEach { mType ->
                                FilterChip(
                                    selected = type == mType,
                                    onClick = { type = mType },
                                    label = { Text(mType.uppercase()) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = SunsetGold, selectedLabelColor = ObsidianNight)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Drop target at my current 3D location", style = MaterialTheme.typography.bodyMedium, color = PureWhite)
                            Switch(checked = useCurrentPos, onCheckedChange = { useCurrentPos = it })
                        }

                        if (!useCurrentPos) {
                            Text("TARGET DISTRICT", style = MaterialTheme.typography.labelLarge, color = NeonAmber)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                LosSantoshMap.districts.forEachIndexed { idx, d ->
                                    FilterChip(
                                        selected = districtIdx == idx,
                                        onClick = { districtIdx = idx },
                                        label = { Text(d.name) }
                                    )
                                }
                            }
                        }

                        Text("Cash Reward: $${reward.toInt()}", style = MaterialTheme.typography.labelLarge, color = MoneyGreen)
                        Slider(value = reward, onValueChange = { reward = it }, valueRange = 1000f..50000f)

                        Text("Time Limit: ${timeSec.toInt()} seconds", style = MaterialTheme.typography.labelLarge, color = RadioCyan)
                        Slider(value = timeSec, onValueChange = { timeSec = it }, valueRange = 30f..300f)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Publish for all online players", style = MaterialTheme.typography.bodyMedium, color = PureWhite)
                            Switch(checked = published, onCheckedChange = { published = it })
                        }

                        Button(
                            onClick = {
                                val distInfo = LosSantoshMap.districts[districtIdx]
                                val tx = if (useCurrentPos) hud.playerX else distInfo.centerX
                                val tz = if (useCurrentPos) hud.playerZ else distInfo.centerZ
                                val dName = if (useCurrentPos) hud.districtName else distInfo.name
                                onCreateCustom(
                                    title,
                                    desc.ifBlank { "Custom ${type.uppercase()} contract in $dName" },
                                    type,
                                    dName,
                                    reward.toInt(),
                                    timeSec.toInt(),
                                    tx,
                                    tz,
                                    published,
                                    true
                                )
                                onDismiss()
                            },
                            enabled = title.trim().length >= 3,
                            colors = ButtonDefaults.buttonColors(containerColor = SunsetGold, contentColor = ObsidianNight),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("save_launch_custom_mission_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("SAVE TO CLOUD & LAUNCH", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

// =============================================================================
// 3. ONLINE MULTIPLAYER & REAL-TIME VOICE CHAT HUB
// =============================================================================

@Composable
fun MultiplayerModal(
    activeLobby: MultiplayerLobby?,
    publicLobbies: UiState<List<MultiplayerLobby>>,
    lobbyPlayers: List<LobbyPlayerDoc>,
    lobbyMessages: List<LobbyChatMessage>,
    voiceState: VoiceUiState,
    onCreateLobby: (String) -> Unit,
    onJoinLobby: (MultiplayerLobby) -> Unit,
    onLeaveLobby: () -> Unit,
    onSendChat: (String) -> Unit,
    onRequestMicPermissionAndToggle: () -> Unit,
    onTogglePttMode: (Boolean) -> Unit,
    onToggleDeafen: () -> Unit,
    onDismiss: () -> Unit
) {
    var newLobbyName by remember { mutableStateOf("Los Santosh Crew #1") }
    var chatInput by remember { mutableStateOf("") }

    ModalShell(
        title = "LOS SANTOSH ONLINE & VOICE",
        subtitle = "Live 3D multiplayer sync + online hardware microphone voice chat",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Online Voice Chat Control Panel
            Surface(
                color = CarbonPanel,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.2.dp, if (voiceState.talking) MoneyGreen else RadioCyan.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(
                                imageVector = if (voiceState.micEnabled) Icons.Filled.Mic else Icons.Filled.MicOff,
                                contentDescription = "Microphone",
                                tint = if (voiceState.talking) MoneyGreen else RadioCyan
                            )
                            Column {
                                Text("ONLINE VOICE CHANNEL", style = MaterialTheme.typography.titleLarge, color = PureWhite)
                                Text(
                                    when {
                                        !voiceState.permissionGranted -> "Tap Enable Mic to grant RECORD_AUDIO"
                                        voiceState.talking -> "Transmitting live audio to crew..."
                                        voiceState.micEnabled -> "Mic armed (${if (voiceState.pushToTalkMode) "Hold PTT on HUD" else "Open Mic"})"
                                        else -> "Mic muted"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MutedSilver
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            IconButton(onClick = onToggleDeafen) {
                                Icon(
                                    imageVector = if (voiceState.deafened) Icons.Filled.HearingDisabled else Icons.Filled.Hearing,
                                    contentDescription = "Toggle Deafen",
                                    tint = if (voiceState.deafened) SunsetCoral else PalmEmerald
                                )
                            }
                            Button(
                                onClick = onRequestMicPermissionAndToggle,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (voiceState.micEnabled) MoneyGreen else SunsetGold,
                                    contentColor = ObsidianNight
                                ),
                                modifier = Modifier.testTag("toggle_voice_mic_button")
                            ) {
                                Text(if (voiceState.micEnabled) "MIC ON" else "ENABLE MIC")
                            }
                        }
                    }

                    // Real-time Microphone Audio Level Meter
                    LinearProgressIndicator(
                        progress = { voiceState.voiceLevel },
                        color = if (voiceState.talking) MoneyGreen else RadioCyan,
                        trackColor = ObsidianNight,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Push-To-Talk Mode (Hold HUD PTT)", style = MaterialTheme.typography.bodyMedium, color = PureWhite)
                        Switch(checked = voiceState.pushToTalkMode, onCheckedChange = onTogglePttMode)
                    }
                }
            }

            // Active Session vs Lobby Browser
            if (activeLobby != null) {
                Surface(
                    color = SlateSurface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, PalmEmerald),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("CONNECTED SESSION", style = MaterialTheme.typography.labelSmall, color = PalmEmerald)
                                Text(activeLobby.name, style = MaterialTheme.typography.headlineMedium, color = PureWhite)
                            }
                            OutlinedButton(onClick = onLeaveLobby) {
                                Text("LEAVE", color = SunsetCoral)
                            }
                        }

                        Text("PLAYERS IN 3D WORLD (${lobbyPlayers.size})", style = MaterialTheme.typography.labelLarge, color = NeonAmber)
                        lobbyPlayers.forEach { p ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(if (p.talking) MoneyGreen else RadioCyan)
                                    )
                                    Text(p.displayName, style = MaterialTheme.typography.titleMedium, color = PureWhite)
                                }
                                Text(
                                    "${if (p.inVehicle) p.vehicleType.uppercase() else "ON FOOT"} • ${p.speed.toInt()} km/h",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MutedSilver
                                )
                            }
                        }

                        // Crew Radio Text Chat
                        Text("CREW RADIO FEED", style = MaterialTheme.typography.labelLarge, color = RadioCyan)
                        lobbyMessages.take(5).reversed().forEach { msg ->
                            Text(
                                "${msg.senderName}: ${msg.text}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = PureWhite
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = chatInput,
                                onValueChange = { chatInput = it.take(200) },
                                placeholder = { Text("Send radio message...") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    if (chatInput.isNotBlank()) {
                                        onSendChat(chatInput)
                                        chatInput = ""
                                    }
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Filled.Send, contentDescription = "Send", tint = SunsetGold)
                            }
                        }
                    }
                }
            } else {
                // Create New Public Lobby
                Surface(
                    color = CarbonPanel,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("HOST NEW ONLINE SESSION", style = MaterialTheme.typography.titleLarge, color = SunsetGold)
                        OutlinedTextField(
                            value = newLobbyName,
                            onValueChange = { newLobbyName = it.take(40) },
                            label = { Text("Session Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = { onCreateLobby(newLobbyName) },
                            enabled = newLobbyName.trim().length >= 2,
                            colors = ButtonDefaults.buttonColors(containerColor = SunsetGold, contentColor = ObsidianNight),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("create_online_lobby_button")
                        ) {
                            Icon(Icons.Filled.Groups, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("CREATE & ENTER SESSION", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Text("ACTIVE PUBLIC SESSIONS", style = MaterialTheme.typography.titleLarge, color = RadioCyan)
                when (publicLobbies) {
                    is UiState.Loading -> Text("Scanning Los Santosh servers...", color = MutedSilver)
                    is UiState.Error -> Text(publicLobbies.message, color = SunsetCoral)
                    is UiState.Success -> {
                        if (publicLobbies.data.isEmpty()) {
                            Text("No public sessions online yet. Create one above to start free-roaming with friends!", color = MutedSilver)
                        } else {
                            publicLobbies.data.forEach { lobby ->
                                Surface(
                                    color = CarbonPanel,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, RadioCyan.copy(alpha = 0.4f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(lobby.name, style = MaterialTheme.typography.titleMedium, color = PureWhite)
                                            Text(
                                                "${lobby.activePlayersCount}/${lobby.maxPlayers} players • ${lobby.weather.uppercase()}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = RadioCyan
                                            )
                                        }
                                        Button(
                                            onClick = { onJoinLobby(lobby) },
                                            colors = ButtonDefaults.buttonColors(containerColor = RadioCyan, contentColor = ObsidianNight)
                                        ) {
                                            Text("JOIN")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// =============================================================================
// 4. GARAGE, WEATHER, PROFILE & CREATOR ROUSAN HABIB SPOTLIGHT
// =============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GarageAndSettingsModal(
    hud: HudSnapshot,
    profile: UserProfile?,
    onSpawnVehicle: (VehicleType, String) -> Unit,
    onSelectWeather: (WeatherPreset) -> Unit,
    onSaveProfile: (String, String, String) -> Unit,
    onTriggerChase: () -> Unit,
    onClearWanted: () -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit
) {
    var selectedColor by remember { mutableStateOf(profile?.outfitColor ?: "gold") }
    var handleInput by remember { mutableStateOf(profile?.displayName ?: "Santosh Driver") }

    ModalShell(
        title = "GARAGE, WORLD & CREDITS",
        subtitle = "Instant vehicle delivery, weather controls, player style & creator credits",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Prominent Creator Credit Card for Rousan Habib
            Surface(
                color = CarbonPanel,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.5.dp, SunsetGold),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        color = SunsetGold.copy(alpha = 0.2f),
                        shape = CircleShape,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Star, contentDescription = "Creator", tint = SunsetGold)
                        }
                    }
                    Column {
                        Text("LOS SANTOSH", style = MaterialTheme.typography.headlineMedium, color = SunsetGold)
                        Text("Creator & Developer: Rousan Habib", style = MaterialTheme.typography.titleMedium, color = PureWhite)
                        Text(
                            "3D Open-World Action Engine • Realistic Physics • Multiplayer & Voice Chat",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MutedSilver
                        )
                    }
                }
            }

            // Paint & Jacket Color Picker
            Text("PAINT & CHARACTER STYLE", style = MaterialTheme.typography.titleLarge, color = NeonAmber)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("gold", "crimson", "cobalt", "emerald", "obsidian", "pearl", "sunset").forEach { cKey ->
                    FilterChip(
                        selected = selectedColor == cKey,
                        onClick = { selectedColor = cKey },
                        label = { Text(cKey.uppercase()) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = SunsetGold, selectedLabelColor = ObsidianNight)
                    )
                }
            }

            // Instant Vehicle Spawner
            Text("INSTANT VEHICLE DELIVERY", style = MaterialTheme.typography.titleLarge, color = PalmEmerald)
            VehicleType.entries.forEach { vType ->
                Surface(
                    color = CarbonPanel,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Filled.DirectionsCar, contentDescription = vType.displayName, tint = SunsetGold)
                            Column {
                                Text(vType.displayName, style = MaterialTheme.typography.titleMedium, color = PureWhite)
                                Text("Top Speed ${vType.maxSpeedKmh.toInt()} km/h", style = MaterialTheme.typography.labelSmall, color = MutedSilver)
                            }
                        }
                        Button(
                            onClick = { onSpawnVehicle(vType, selectedColor); onDismiss() },
                            colors = ButtonDefaults.buttonColors(containerColor = PalmEmerald, contentColor = ObsidianNight)
                        ) {
                            Text("DRIVE")
                        }
                    }
                }
            }

            // Weather & Time of Day
            Text("TIME OF DAY & WEATHER", style = MaterialTheme.typography.titleLarge, color = RadioCyan)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                WeatherPreset.entries.forEach { wp ->
                    FilterChip(
                        selected = hud.weather == wp,
                        onClick = { onSelectWeather(wp) },
                        label = { Text(wp.label) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RadioCyan, selectedLabelColor = ObsidianNight)
                    )
                }
            }

            // LSPD Wanted Level Controls
            Text("LSPD CHASE CONTROLS", style = MaterialTheme.typography.titleLarge, color = SunsetCoral)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { onTriggerChase(); onDismiss() },
                    colors = ButtonDefaults.buttonColors(containerColor = PoliceRed, contentColor = PureWhite),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("+1 WANTED STAR")
                }
                OutlinedButton(
                    onClick = { onClearWanted(); onDismiss() },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("CLEAR WANTED")
                }
            }

            // Driver Handle Save + Sign Out
            OutlinedTextField(
                value = handleInput,
                onValueChange = { handleInput = it.take(40) },
                label = { Text("Online Driver Handle") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { onSaveProfile(handleInput, selectedColor, hud.activeVehicleType.key) },
                    colors = ButtonDefaults.buttonColors(containerColor = SunsetGold, contentColor = ObsidianNight),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("SAVE PROFILE")
                }
                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier.testTag("sign_out_button")
                ) {
                    Icon(Icons.Filled.Logout, contentDescription = "Sign Out", tint = SunsetCoral)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("SIGN OUT", color = SunsetCoral)
                }
            }
        }
    }
}
