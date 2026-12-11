package com.example.game

import androidx.compose.ui.graphics.Color

enum class WeatherPreset(val key: String, val label: String) {
    SUNSET("sunset", "Golden Sunset"),
    NOON("noon", "Sunny Noon"),
    MIDNIGHT("midnight", "Neon Midnight"),
    RAIN("rain", "Coastal Storm");

    companion object {
        fun fromKey(raw: String): WeatherPreset =
            entries.firstOrNull { it.key == raw } ?: SUNSET
    }
}

enum class CameraMode(val label: String) {
    THIRD_PERSON("Chase Cam"),
    HOOD_CINEMATIC("Hood Cam"),
    AERIAL_DRONE("Drone Cam")
}

enum class VehicleType(
    val key: String,
    val displayName: String,
    val maxSpeedKmh: Float,
    val accel: Float,
    val grip: Float,
    val length: Float,
    val width: Float,
    val height: Float
) {
    SUPERCAR("supercar", "Zentorno GT", 245f, 34f, 0.92f, 4.6f, 2.05f, 1.18f),
    MUSCLE("muscle", "Dominator V8", 215f, 30f, 0.80f, 4.8f, 2.0f, 1.32f),
    POLICE("police", "LSPD Interceptor", 230f, 32f, 0.88f, 4.9f, 2.02f, 1.42f),
    SUV("suv", "Baller LE 4x4", 185f, 24f, 0.86f, 5.1f, 2.2f, 1.85f),
    BIKE("bike", "Bati 801RR", 255f, 39f, 0.90f, 2.4f, 0.85f, 1.10f);

    companion object {
        fun fromKey(raw: String): VehicleType =
            entries.firstOrNull { it.key == raw } ?: SUPERCAR
    }
}

data class DistrictInfo(
    val name: String,
    val subtitle: String,
    val centerX: Float,
    val centerZ: Float,
    val accentColor: Color
)

data class Building(
    val x: Float,
    val z: Float,
    val width: Float,
    val depth: Float,
    val height: Float,
    val r: Float,
    val g: Float,
    val b: Float,
    val hasWindows: Boolean = true,
    val isTower: Boolean = false,
    val hasNeonRoof: Boolean = false,
    val neonR: Float = 1f,
    val neonG: Float = 0.72f,
    val neonB: Float = 0.12f
)

data class StuntRamp(
    val x: Float,
    val z: Float,
    val width: Float,
    val length: Float,
    val height: Float,
    val headingDeg: Float // Direction vehicle travels UP the ramp (0 = -Z, 90 = +X, etc.)
)

data class PalmTree(
    val x: Float,
    val z: Float,
    val height: Float,
    val leanAngle: Float
)

data class RoadSegment(
    val x: Float,
    val z: Float,
    val width: Float,
    val length: Float,
    val isHorizontal: Boolean
)

class VehicleEntity(
    val id: String,
    val type: VehicleType,
    var x: Float,
    var y: Float,
    var z: Float,
    var yawDeg: Float,
    var pitchDeg: Float = 0f,
    var rollDeg: Float = 0f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var vz: Float = 0f,
    var speed: Float = 0f, // m/s signed along forward
    var steerAngle: Float = 0f,
    var wheelSpin: Float = 0f,
    var driftIntensity: Float = 0f,
    var r: Float,
    var g: Float,
    var b: Float,
    val colorKey: String = "gold",
    var isPolice: Boolean = false,
    var isAiDriven: Boolean = false,
    var aiTargetIndex: Int = 0,
    var sirenPhase: Float = 0f,
    var nitroActive: Boolean = false,
    var onGround: Boolean = true,
    var airTimeSec: Float = 0f
)

class NpcPedestrian(
    val id: Int,
    var x: Float,
    var z: Float,
    var yawDeg: Float,
    var walkPhase: Float,
    var baseSpeed: Float,
    var targetX: Float,
    var targetZ: Float,
    val shirtR: Float,
    val shirtG: Float,
    val shirtB: Float,
    val pantsR: Float,
    val pantsG: Float,
    val pantsB: Float,
    val skinR: Float,
    val skinG: Float,
    val skinB: Float,
    var panicTimer: Float = 0f
)

data class RemotePlayerAvatar(
    val userId: String,
    val displayName: String,
    val x: Float,
    val y: Float,
    val z: Float,
    val yawDeg: Float,
    val speedKmh: Float,
    val inVehicle: Boolean,
    val vehicleType: VehicleType,
    val vehicleColorKey: String,
    val wantedStars: Int,
    val talking: Boolean,
    val voiceLevel: Float
)

data class ActiveMissionState(
    val id: String,
    val title: String,
    val description: String,
    val missionType: String,
    val district: String,
    val rewardCash: Int,
    val targetX: Float,
    val targetZ: Float,
    val remainingSec: Float,
    val totalSec: Float,
    val distanceMeters: Float,
    val isCustom: Boolean = false
)

data class BlipPoint(
    val x: Float,
    val z: Float,
    val type: BlipType,
    val label: String = ""
)

enum class BlipType {
    NPC_CAR,
    POLICE,
    REMOTE_PLAYER,
    REMOTE_TALKING,
    MISSION_TARGET,
    PARKED_SUPERCAR,
    WAYPOINT
}

data class HudSnapshot(
    val playerX: Float = 0f,
    val playerY: Float = 0f,
    val playerZ: Float = 45f,
    val playerYawDeg: Float = 0f,
    val speedKmh: Int = 0,
    val gear: String = "N",
    val inVehicle: Boolean = false,
    val activeVehicleName: String = "",
    val activeVehicleType: VehicleType = VehicleType.SUPERCAR,
    val nearVehicleName: String? = null,
    val health: Int = 100,
    val armor: Int = 100,
    val nitroCharge: Float = 1f,
    val wantedStars: Int = 0,
    val districtName: String = "Downtown Los Santosh",
    val districtSubtitle: String = "Maze Tower Financial District",
    val weather: WeatherPreset = WeatherPreset.SUNSET,
    val cameraMode: CameraMode = CameraMode.THIRD_PERSON,
    val isDrifting: Boolean = false,
    val stuntBanner: String? = null,
    val activeMission: ActiveMissionState? = null,
    val missionBanner: String? = null,
    val waypointX: Float? = null,
    val waypointZ: Float? = null,
    val blips: List<BlipPoint> = emptyList(),
    val fps: Int = 60
)

data class PlayerControlInput(
    @Volatile var moveX: Float = 0f, // -1 left .. +1 right
    @Volatile var moveY: Float = 0f, // -1 back .. +1 forward
    @Volatile var gasPressed: Boolean = false,
    @Volatile var brakePressed: Boolean = false,
    @Volatile var driftPressed: Boolean = false,
    @Volatile var sprintPressed: Boolean = false,
    @Volatile var nitroPressed: Boolean = false,
    @Volatile var cameraYawDelta: Float = 0f,
    @Volatile var cameraPitchDelta: Float = 0f
)

data class StoryMissionPreset(
    val id: String,
    val title: String,
    val description: String,
    val missionType: String,
    val district: String,
    val rewardCash: Int,
    val timeLimitSec: Int,
    val targetX: Float,
    val targetZ: Float
)

object VehiclePalette {
    fun rgbForKey(key: String): Triple<Float, Float, Float> = when (key) {
        "gold" -> Triple(0.95f, 0.72f, 0.14f)
        "crimson" -> Triple(0.88f, 0.16f, 0.22f)
        "cobalt" -> Triple(0.14f, 0.48f, 0.95f)
        "emerald" -> Triple(0.12f, 0.78f, 0.56f)
        "obsidian" -> Triple(0.14f, 0.16f, 0.21f)
        "pearl" -> Triple(0.92f, 0.94f, 0.97f)
        "sunset" -> Triple(0.98f, 0.36f, 0.28f)
        else -> Triple(0.95f, 0.72f, 0.14f)
    }
}
