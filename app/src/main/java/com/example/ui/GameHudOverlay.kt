package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Garage
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.MultiplayerLobby
import com.example.game.BlipType
import com.example.game.HudSnapshot
import com.example.game.PlayerControlInput
import com.example.ui.theme.CarbonPanel
import com.example.ui.theme.MoneyGreen
import com.example.ui.theme.MutedSilver
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.ObsidianNight
import com.example.ui.theme.PalmEmerald
import com.example.ui.theme.PoliceBlue
import com.example.ui.theme.PoliceRed
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RadioCyan
import com.example.ui.theme.SunsetCoral
import com.example.ui.theme.SunsetGold
import com.example.voice.VoiceUiState
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

@Composable
fun GameHudOverlay(
    hud: HudSnapshot,
    cash: Long,
    activeLobby: MultiplayerLobby?,
    onlinePlayerCount: Int,
    voiceState: VoiceUiState,
    statusBanner: String?,
    controlInput: PlayerControlInput,
    onOpenMap: () -> Unit,
    onOpenMissions: () -> Unit,
    onOpenMultiplayer: () -> Unit,
    onOpenGarageSettings: () -> Unit,
    onCycleCamera: () -> Unit,
    onToggleVehicle: () -> Unit,
    onJump: () -> Unit,
    onHonk: () -> Unit,
    onCancelMission: () -> Unit,
    onVoiceButtonPressed: (Boolean) -> Unit,
    onRequestMicToggle: () -> Unit
) {
    val currencyText = remember(cash) {
        "$" + NumberFormat.getNumberInstance(Locale.US).format(cash)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(12.dp)
    ) {
        // =====================================================================
        // TOP BAR: Left = Creator + Multiplayer/Voice Pill | Right = GTA Cash, Stars, Dock
        // =====================================================================
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            // Top-Left: Los Santosh Creator Watermark + Active Online Session & Voice Meter
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f, fill = false)
            ) {
                Surface(
                    color = ObsidianNight.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, SunsetGold.copy(alpha = 0.55f))
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)) {
                        Text(
                            text = "LOS SANTOSH • BY ROUSAN HABIB",
                            style = MaterialTheme.typography.labelSmall,
                            color = NeonAmber,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${hud.districtName} • ${hud.fps} FPS",
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.sp),
                            color = PureWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Online Crew & Voice Activity Badge (clickable to open Multiplayer/Voice Hub)
                Surface(
                    color = CarbonPanel.copy(alpha = 0.80f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(
                        1.dp,
                        if (voiceState.talking) MoneyGreen else RadioCyan.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier
                        .clickable { onOpenMultiplayer() }
                        .testTag("hud_multiplayer_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (voiceState.talking) Icons.Filled.Mic else Icons.Filled.Groups,
                            contentDescription = "Multiplayer Status",
                            tint = if (voiceState.talking) MoneyGreen else RadioCyan,
                            modifier = Modifier.size(15.dp)
                        )
                        val label = when {
                            voiceState.talking -> "VOICE LIVE"
                            voiceState.activeSpeakerName != null -> "SPEAKING: ${voiceState.activeSpeakerName}"
                            activeLobby != null -> "${activeLobby.name} ($onlinePlayerCount)"
                            else -> "SOLO • JOIN ONLINE"
                        }
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = PureWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Top-Right: Classic GTA Cash, Wanted Stars, Health/Armor & Quick Menu Buttons
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Cash + Wanted Stars
                Surface(
                    color = ObsidianNight.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MoneyGreen.copy(alpha = 0.45f))
                ) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = currencyText,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MoneyGreen,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            for (i in 1..5) {
                                val lit = i <= hud.wantedStars
                                Icon(
                                    imageVector = Icons.Filled.Star,
                                    contentDescription = "Wanted Star $i",
                                    tint = if (lit) {
                                        if (i % 2 == 0) PoliceBlue else PoliceRed
                                    } else MutedSilver.copy(alpha = 0.30f),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                // Quick Action Icon Bar (Map, Missions, Online, Garage/Settings, Cam)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    HudIconChip(Icons.Filled.Map, "World Map", SunsetGold, "hud_map_button", onOpenMap)
                    HudIconChip(Icons.Filled.Flag, "Missions", SunsetCoral, "hud_missions_button", onOpenMissions)
                    HudIconChip(Icons.Filled.Groups, "Online", RadioCyan, "hud_online_button", onOpenMultiplayer)
                    HudIconChip(Icons.Filled.Videocam, "Camera", PureWhite, "hud_camera_button", onCycleCamera)
                    HudIconChip(Icons.Filled.Garage, "Garage & Credits", PalmEmerald, "hud_garage_button", onOpenGarageSettings)
                }
            }
        }

        // =====================================================================
        // CENTER-TOP: Active Mission HUD + Stunt/Mission Banners
        // =====================================================================
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 86.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            hud.activeMission?.let { mission ->
                Surface(
                    color = ObsidianNight.copy(alpha = 0.84f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.5.dp, SunsetGold)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column {
                            Text(
                                text = mission.title.uppercase(),
                                style = MaterialTheme.typography.titleLarge,
                                color = SunsetGold
                            )
                            Text(
                                text = "${mission.distanceMeters.toInt()}m to ${mission.district} • ${mission.remainingSec.toInt()}s • +$${mission.rewardCash}",
                                style = MaterialTheme.typography.labelSmall,
                                color = PureWhite
                            )
                        }
                        IconButton(
                            onClick = onCancelMission,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Abort Mission",
                                tint = SunsetCoral,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            val bannerText = hud.missionBanner ?: hud.stuntBanner ?: statusBanner
            AnimatedVisibility(visible = bannerText != null, enter = fadeIn(), exit = fadeOut()) {
                Surface(
                    color = SunsetGold.copy(alpha = 0.94f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = bannerText.orEmpty(),
                        style = MaterialTheme.typography.titleLarge,
                        color = ObsidianNight,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // =====================================================================
        // BOTTOM-LEFT: GTA Minimap Radar + Health/Armor Bars + Virtual Joystick
        // =====================================================================
        Row(
            modifier = Modifier.align(Alignment.BottomStart),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                // Interactive GTA Minimap Radar (Tap to open Full World Map)
                GtaMiniMapRadar(
                    hud = hud,
                    modifier = Modifier
                        .size(126.dp)
                        .clickable { onOpenMap() }
                        .testTag("hud_minimap_radar")
                )

                // Health (Green) & Armor (Blue) GTA Bars under Radar
                Row(
                    modifier = Modifier.width(126.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    LinearProgressIndicator(
                        progress = { hud.health / 100f },
                        color = MoneyGreen,
                        trackColor = ObsidianNight.copy(alpha = 0.7f),
                        modifier = Modifier
                            .weight(1f)
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                    LinearProgressIndicator(
                        progress = { hud.armor / 100f },
                        color = RadioCyan,
                        trackColor = ObsidianNight.copy(alpha = 0.7f),
                        modifier = Modifier
                            .weight(1f)
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                }
            }

            // Analog Virtual Thumbstick (Walk on foot / Steer in vehicle)
            VirtualJoystick(
                onMove = { x, y ->
                    controlInput.moveX = x
                    controlInput.moveY = y
                },
                modifier = Modifier
                    .size(116.dp)
                    .testTag("virtual_joystick")
            )
        }

        // =====================================================================
        // BOTTOM-RIGHT: Speedometer, Voice Mic PTT, Enter/Exit Car, Gas/Brake/Drift/Jump
        // =====================================================================
        Column(
            modifier = Modifier.align(Alignment.BottomEnd),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Vehicle Speedometer + Nitro Gauge when Driving
            if (hud.inVehicle) {
                Surface(
                    color = ObsidianNight.copy(alpha = 0.78f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        1.dp,
                        if (hud.isDrifting) SunsetCoral else SunsetGold.copy(alpha = 0.6f)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "${hud.speedKmh} KM/H",
                                style = MaterialTheme.typography.headlineMedium,
                                color = if (hud.isDrifting) SunsetCoral else PureWhite
                            )
                            Text(
                                text = if (hud.isDrifting) "DRIFTING!" else hud.activeVehicleName,
                                style = MaterialTheme.typography.labelSmall,
                                color = SunsetGold
                            )
                        }
                        Surface(
                            color = SunsetGold,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = hud.gear,
                                style = MaterialTheme.typography.titleLarge,
                                color = ObsidianNight,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            // Secondary Action Row: Enter/Exit Car + Push-To-Talk Voice Button + Horn/Jump
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Voice Chat PTT / Mic Button
                HoldableActionButton(
                    icon = if (voiceState.micEnabled || voiceState.talking) Icons.Filled.Mic else Icons.Filled.MicOff,
                    label = if (voiceState.pushToTalkMode) "PTT" else "MIC",
                    accentColor = if (voiceState.talking) MoneyGreen else RadioCyan,
                    sizeDp = 52,
                    tag = "hud_voice_ptt_button",
                    onHoldChanged = { held ->
                        if (voiceState.permissionGranted) {
                            if (voiceState.pushToTalkMode) {
                                onVoiceButtonPressed(held)
                            } else if (held) {
                                onRequestMicToggle()
                            }
                        } else if (held) {
                            onRequestMicToggle()
                        }
                    }
                )

                // Enter / Exit Vehicle Button
                if (hud.inVehicle || hud.nearVehicleName != null) {
                    Surface(
                        color = SunsetGold,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .height(52.dp)
                            .clickable { onToggleVehicle() }
                            .testTag("enter_exit_vehicle_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (hud.inVehicle) Icons.Filled.ExitToApp else Icons.Filled.DirectionsCar,
                                contentDescription = if (hud.inVehicle) "Exit Vehicle" else "Enter Vehicle",
                                tint = ObsidianNight,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = if (hud.inVehicle) "EXIT" else "DRIVE",
                                style = MaterialTheme.typography.labelLarge,
                                color = ObsidianNight
                            )
                        }
                    }
                }
            }

            // Primary Tactile Driving / On-Foot Controls
            if (hud.inVehicle) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    HoldableActionButton(
                        icon = Icons.Filled.Campaign,
                        label = "HORN",
                        accentColor = NeonAmber,
                        sizeDp = 50,
                        tag = "horn_button",
                        onHoldChanged = { held -> if (held) onHonk() }
                    )
                    HoldableActionButton(
                        icon = Icons.Filled.Bolt,
                        label = "NOS",
                        accentColor = RadioCyan,
                        sizeDp = 56,
                        tag = "nitro_button",
                        onHoldChanged = { held -> controlInput.nitroPressed = held }
                    )
                    HoldableActionButton(
                        icon = Icons.Filled.DirectionsCar,
                        label = "DRIFT",
                        accentColor = SunsetCoral,
                        sizeDp = 58,
                        tag = "drift_button",
                        onHoldChanged = { held -> controlInput.driftPressed = held }
                    )
                    HoldableActionButton(
                        icon = Icons.Filled.KeyboardArrowUp,
                        label = "BRAKE",
                        accentColor = PoliceRed,
                        sizeDp = 58,
                        tag = "brake_button",
                        onHoldChanged = { held -> controlInput.brakePressed = held }
                    )
                    HoldableActionButton(
                        icon = Icons.Filled.KeyboardArrowUp,
                        label = "GAS",
                        accentColor = MoneyGreen,
                        sizeDp = 68,
                        tag = "gas_button",
                        onHoldChanged = { held -> controlInput.gasPressed = held }
                    )
                }
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    HoldableActionButton(
                        icon = Icons.Filled.DirectionsRun,
                        label = "SPRINT",
                        accentColor = SunsetGold,
                        sizeDp = 60,
                        tag = "sprint_button",
                        onHoldChanged = { held -> controlInput.sprintPressed = held }
                    )
                    HoldableActionButton(
                        icon = Icons.Filled.KeyboardArrowUp,
                        label = "JUMP",
                        accentColor = PalmEmerald,
                        sizeDp = 64,
                        tag = "jump_button",
                        onHoldChanged = { held -> if (held) onJump() }
                    )
                }
            }
        }
    }
}

@Composable
private fun HudIconChip(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        color = ObsidianNight.copy(alpha = 0.76f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.55f)),
        modifier = Modifier
            .size(48.dp)
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun HoldableActionButton(
    icon: ImageVector,
    label: String,
    accentColor: Color,
    sizeDp: Int,
    tag: String,
    onHoldChanged: (Boolean) -> Unit
) {
    var pressed by remember { mutableStateOf(false) }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(
                if (pressed) accentColor.copy(alpha = 0.92f) else ObsidianNight.copy(alpha = 0.78f)
            )
            .border(
                width = 2.dp,
                color = if (pressed) PureWhite else accentColor,
                shape = CircleShape
            )
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        onHoldChanged(true)
                        tryAwaitRelease()
                        pressed = false
                        onHoldChanged(false)
                    }
                )
            }
            .testTag(tag)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (pressed) ObsidianNight else accentColor,
                modifier = Modifier.size((sizeDp * 0.36f).dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = if (pressed) ObsidianNight else PureWhite
            )
        }
    }
}

@Composable
private fun VirtualJoystick(
    onMove: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var knobOffset by remember { mutableStateOf(Offset.Zero) }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .pointerInput(Unit) {
                val maxRadius = min(size.width, size.height) * 0.36f
                detectDragGestures(
                    onDragStart = { start ->
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val delta = start - center
                        val dist = sqrt(delta.x * delta.x + delta.y * delta.y)
                        val clamped = if (dist > maxRadius && dist > 0f) {
                            Offset(delta.x / dist * maxRadius, delta.y / dist * maxRadius)
                        } else delta
                        knobOffset = clamped
                        onMove((clamped.x / maxRadius).coerceIn(-1f, 1f), (-clamped.y / maxRadius).coerceIn(-1f, 1f))
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val raw = knobOffset + dragAmount
                        val dist = sqrt(raw.x * raw.x + raw.y * raw.y)
                        val clamped = if (dist > maxRadius && dist > 0f) {
                            Offset(raw.x / dist * maxRadius, raw.y / dist * maxRadius)
                        } else raw
                        knobOffset = clamped
                        onMove((clamped.x / maxRadius).coerceIn(-1f, 1f), (-clamped.y / maxRadius).coerceIn(-1f, 1f))
                    },
                    onDragEnd = {
                        knobOffset = Offset.Zero
                        onMove(0f, 0f)
                    },
                    onDragCancel = {
                        knobOffset = Offset.Zero
                        onMove(0f, 0f)
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val outerR = size.minDimension * 0.46f
            val innerR = size.minDimension * 0.21f
            drawCircle(
                color = ObsidianNight.copy(alpha = 0.55f),
                radius = outerR,
                center = center
            )
            drawCircle(
                color = SunsetGold.copy(alpha = 0.55f),
                radius = outerR,
                center = center,
                style = Stroke(width = 3f)
            )
            drawCircle(
                color = SunsetGold.copy(alpha = 0.90f),
                radius = innerR,
                center = center + knobOffset
            )
        }
    }
}

@Composable
private fun GtaMiniMapRadar(
    hud: HudSnapshot,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color(0xFF101521).copy(alpha = 0.88f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(2.dp, SunsetGold.copy(alpha = 0.72f)),
        modifier = modifier
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w / 2f
            val cy = h / 2f
            val radarRange = 210f // meters visible from center to edge
            val scale = (w * 0.5f) / radarRange

            fun toRadar(wx: Float, wz: Float): Offset {
                val dx = (wx - hud.playerX) * scale
                val dz = (wz - hud.playerZ) * scale
                return Offset(cx + dx, cy + dz)
            }

            // Ocean on West
            val oceanRight = toRadar(-245f, hud.playerZ).x.coerceIn(0f, w)
            if (oceanRight > 0f) {
                drawRect(Color(0xFF1A4B7C), topLeft = Offset(0f, 0f), size = Size(oceanRight, h))
            }
            // Beach Sand
            val beachRight = toRadar(-175f, hud.playerZ).x.coerceIn(0f, w)
            if (beachRight > oceanRight) {
                drawRect(Color(0xFFB39359), topLeft = Offset(oceanRight, 0f), size = Size(beachRight - oceanRight, h))
            }

            // Major City Roads
            val roadGrid = listOf(-165f, -95f, 0f, 95f, 185f)
            for (rx in roadGrid) {
                val sx = toRadar(rx, hud.playerZ).x
                if (sx in 0f..w) {
                    drawLine(Color(0xFF475569), Offset(sx, 0f), Offset(sx, h), strokeWidth = 5f)
                }
            }
            val aveGrid = listOf(-185f, -95f, 0f, 95f, 185f)
            for (rz in aveGrid) {
                val sy = toRadar(hud.playerX, rz).y
                if (sy in 0f..h) {
                    drawLine(Color(0xFF475569), Offset(0f, sy), Offset(w, sy), strokeWidth = 5f)
                }
            }

            // Blips (NPCs, Police, Remote Multiplayer Players, Mission Waypoint)
            for (blip in hud.blips) {
                val p = toRadar(blip.x, blip.z)
                val clamped = Offset(p.x.coerceIn(6f, w - 6f), p.y.coerceIn(6f, h - 6f))
                when (blip.type) {
                    BlipType.NPC_CAR -> if (p.x in 4f..(w - 4f) && p.y in 4f..(h - 4f)) {
                        drawCircle(Color(0xFF94A3B8), radius = 2.6f, center = p)
                    }
                    BlipType.PARKED_SUPERCAR -> if (p.x in 4f..(w - 4f) && p.y in 4f..(h - 4f)) {
                        drawCircle(NeonAmber, radius = 3.5f, center = p)
                    }
                    BlipType.POLICE -> drawCircle(PoliceRed, radius = 4.2f, center = clamped)
                    BlipType.REMOTE_PLAYER -> drawCircle(RadioCyan, radius = 4.8f, center = clamped)
                    BlipType.REMOTE_TALKING -> {
                        drawCircle(MoneyGreen.copy(alpha = 0.4f), radius = 9f, center = clamped)
                        drawCircle(MoneyGreen, radius = 5f, center = clamped)
                    }
                    BlipType.MISSION_TARGET -> {
                        drawLine(SunsetGold.copy(alpha = 0.65f), Offset(cx, cy), clamped, strokeWidth = 2.5f)
                        drawCircle(SunsetGold, radius = 6.2f, center = clamped)
                    }
                    BlipType.WAYPOINT -> {
                        drawLine(RadioCyan.copy(alpha = 0.6f), Offset(cx, cy), clamped, strokeWidth = 2f)
                        drawCircle(RadioCyan, radius = 5.5f, center = clamped)
                    }
                }
            }

            // Player Directional Triangle at Center
            val rad = (hud.playerYawDeg * PI / 180.0).toFloat()
            val tip = Offset(cx + sin(rad) * 10f, cy - cos(rad) * 10f)
            val left = Offset(cx + sin(rad - 2.4f) * 7.5f, cy - cos(rad - 2.4f) * 7.5f)
            val right = Offset(cx + sin(rad + 2.4f) * 7.5f, cy - cos(rad + 2.4f) * 7.5f)
            val arrow = Path().apply {
                moveTo(tip.x, tip.y)
                lineTo(left.x, left.y)
                lineTo(right.x, right.y)
                close()
            }
            drawPath(arrow, color = PureWhite)
        }
    }
}
