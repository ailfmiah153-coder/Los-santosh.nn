package com.example.game

import androidx.compose.ui.graphics.Color
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Los Santosh 3D Open-World Map Geometry & Spatial Physics Queries
 * Inspired by iconic Los Santos districts: Downtown Maze Tower, Vinewood Hills + SANTOSH Sign,
 * Vespucci Beach & Del Perro Pier (Ferris Wheel), LSIA Airport + Stunt Ramps, Grove Street, Sandy Highway.
 */
object LosSantoshMap {

    const val WORLD_HALF_SIZE = 420f
    const val OCEAN_EDGE_X = -245f
    const val BEACH_EDGE_X = -175f

    val districts = listOf(
        DistrictInfo("Downtown Los Santosh", "Maze Tower Financial Core", 0f, 0f, Color(0xFFFFB703)),
        DistrictInfo("Vinewood Hills", "SANTOSH Sign Overlook", 10f, -240f, Color(0xFF4ADE80)),
        DistrictInfo("Vespucci Beach", "Del Perro Pier & Boardwalk", -210f, 20f, Color(0xFF38BDF8)),
        DistrictInfo("LSIA Airport", "Stunt Runways & Hangars", -95f, 255f, Color(0xFFFF5E5B)),
        DistrictInfo("Grove Street", "South Santosh Safehouse", 180f, 175f, Color(0xFF2EC4B6)),
        DistrictInfo("Sandy Highway", "Chiliad Canyon Loop", 240f, -130f, Color(0xFFF59E0B))
    )

    val storyMissions = listOf(
        StoryMissionPreset(
            id = "story_vinewood_heist",
            title = "Vinewood Sunset Getaway",
            description = "Blast north up the boulevard to the SANTOSH hillside sign before the clock hits zero.",
            missionType = "race",
            district = "Vinewood Hills",
            rewardCash = 12500,
            timeLimitSec = 75,
            targetX = 0f,
            targetZ = -245f
        ),
        StoryMissionPreset(
            id = "story_pier_run",
            title = "Del Perro Pier Sprint",
            description = "Tear down to Vespucci Beach and reach the illuminated Del Perro Ferris Wheel pier.",
            missionType = "heist",
            district = "Vespucci Beach",
            rewardCash = 9500,
            timeLimitSec = 65,
            targetX = -240f,
            targetZ = 20f
        ),
        StoryMissionPreset(
            id = "story_lsia_stunt",
            title = "LSIA Tarmac Airborne",
            description = "Reach LSIA Airport main runway and launch off the stunt ramp at top speed!",
            missionType = "stunt",
            district = "LSIA Airport",
            rewardCash = 15000,
            timeLimitSec = 80,
            targetX = -95f,
            targetZ = 250f
        ),
        StoryMissionPreset(
            id = "story_grove_drop",
            title = "Grove Street Safehouse Drop",
            description = "Deliver the briefcase to the Grove Street cul-de-sac and shake any LSPD tail.",
            missionType = "escape",
            district = "Grove Street",
            rewardCash = 11000,
            timeLimitSec = 70,
            targetX = 180f,
            targetZ = 175f
        ),
        StoryMissionPreset(
            id = "story_chiliad_overlook",
            title = "Sandy Canyon Express",
            description = "Push your engine across the east freeway all the way to Sandy Highway Overlook.",
            missionType = "race",
            district = "Sandy Highway",
            rewardCash = 14000,
            timeLimitSec = 85,
            targetX = 240f,
            targetZ = -130f
        )
    )

    val roads: List<RoadSegment> = buildList {
        // Major North-South Boulevards
        add(RoadSegment(0f, 0f, 18f, 520f, isHorizontal = false))
        add(RoadSegment(-95f, 30f, 16f, 540f, isHorizontal = false))
        add(RoadSegment(95f, 10f, 16f, 480f, isHorizontal = false))
        add(RoadSegment(185f, 20f, 14f, 440f, isHorizontal = false))
        add(RoadSegment(-165f, 10f, 14f, 440f, isHorizontal = false)) // Coastal Ocean Highway

        // Major East-West Avenues
        add(RoadSegment(20f, 0f, 500f, 18f, isHorizontal = true))
        add(RoadSegment(20f, -95f, 480f, 16f, isHorizontal = true))
        add(RoadSegment(20f, 95f, 480f, 16f, isHorizontal = true))
        add(RoadSegment(10f, -185f, 440f, 14f, isHorizontal = true)) // Vinewood Blvd
        add(RoadSegment(40f, 185f, 420f, 16f, isHorizontal = true))  // Airport & Grove Connector

        // LSIA Airport Tarmac Runway
        add(RoadSegment(-95f, 265f, 175f, 34f, isHorizontal = true))
    }

    val stuntRamps: List<StuntRamp> = listOf(
        // LSIA Main Runway Stunt Jump
        StuntRamp(x = -95f, z = 258f, width = 12f, length = 22f, height = 5.5f, headingDeg = 90f),
        // Downtown Highway Launch Ramp
        StuntRamp(x = 0f, z = 48f, width = 9f, length = 18f, height = 4.2f, headingDeg = 0f),
        // Vespucci Beach Boardwalk Jump
        StuntRamp(x = -165f, z = -42f, width = 10f, length = 18f, height = 4.4f, headingDeg = 180f),
        // Sandy Canyon Megaramp
        StuntRamp(x = 215f, z = -115f, width = 12f, length = 24f, height = 6.2f, headingDeg = 0f)
    )

    val buildings: List<Building> = buildList {
        // ICONIC MAZE TOWER (Downtown Centerpiece)
        add(Building(x = -36f, z = -36f, width = 28f, depth = 28f, height = 108f, r = 0.24f, g = 0.28f, b = 0.36f, isTower = true, hasNeonRoof = true, neonR = 1.0f, neonG = 0.72f, neonB = 0.10f))
        add(Building(x = -36f, z = -36f, width = 20f, depth = 20f, height = 126f, r = 0.28f, g = 0.33f, b = 0.42f, isTower = true, hasNeonRoof = true, neonR = 1.0f, neonG = 0.85f, neonB = 0.35f))

        // Downtown Skyscrapers Cluster
        val downtownSpecs = listOf(
            // (x, z, w, d, h, r, g, b, neon)
            arrayOf(38f, -38f, 26f, 24f, 78f, 0.20f, 0.25f, 0.34f, 1f),
            arrayOf(44f, 40f, 28f, 26f, 64f, 0.26f, 0.24f, 0.30f, 1f),
            arrayOf(-44f, 42f, 24f, 26f, 72f, 0.18f, 0.26f, 0.35f, 1f),
            arrayOf(-52f, -135f, 26f, 22f, 52f, 0.30f, 0.26f, 0.28f, 0f),
            arrayOf(46f, -136f, 28f, 24f, 68f, 0.22f, 0.28f, 0.38f, 1f),
            arrayOf(138f, -44f, 24f, 26f, 58f, 0.25f, 0.27f, 0.34f, 1f),
            arrayOf(140f, 44f, 26f, 24f, 46f, 0.32f, 0.28f, 0.26f, 0f),
            arrayOf(-130f, -44f, 22f, 24f, 42f, 0.36f, 0.30f, 0.28f, 1f),
            arrayOf(-130f, 44f, 22f, 26f, 38f, 0.38f, 0.32f, 0.28f, 0f),
            arrayOf(-46f, 138f, 26f, 22f, 36f, 0.28f, 0.30f, 0.35f, 0f),
            arrayOf(46f, 138f, 28f, 24f, 44f, 0.24f, 0.29f, 0.36f, 1f),
            arrayOf(136f, -136f, 24f, 24f, 48f, 0.28f, 0.25f, 0.32f, 0f),
            arrayOf(-132f, -136f, 20f, 22f, 32f, 0.42f, 0.34f, 0.28f, 0f),
            arrayOf(-132f, 138f, 22f, 22f, 28f, 0.34f, 0.34f, 0.36f, 0f)
        )
        downtownSpecs.forEachIndexed { idx, s ->
            val hasNeon = s[8] > 0.5f
            add(
                Building(
                    x = s[0], z = s[1], width = s[2], depth = s[3], height = s[4],
                    r = s[5], g = s[6], b = s[7],
                    hasWindows = true,
                    isTower = s[4] > 60f,
                    hasNeonRoof = hasNeon,
                    neonR = if (idx % 2 == 0) 0.18f else 1.0f,
                    neonG = if (idx % 2 == 0) 0.85f else 0.36f,
                    neonB = if (idx % 2 == 0) 0.95f else 0.42f
                )
            )
        }

        // Grove Street Bungalows & Safehouse (South-East)
        val groveHomes = listOf(
            Triple(152f, 145f, true),
            Triple(215f, 148f, false),
            Triple(222f, 198f, false),
            Triple(152f, 218f, false),
            Triple(186f, 228f, true)
        )
        groveHomes.forEach { (gx, gz, isSafe) ->
            add(
                Building(
                    x = gx, z = gz, width = 16f, depth = 14f, height = if (isSafe) 11f else 8.5f,
                    r = if (isSafe) 0.20f else 0.54f,
                    g = if (isSafe) 0.52f else 0.48f,
                    b = if (isSafe) 0.34f else 0.40f,
                    hasWindows = true,
                    hasNeonRoof = isSafe,
                    neonR = 0.20f, neonG = 0.95f, neonB = 0.50f
                )
            )
        }

        // LSIA Airport Hangars & Control Tower (South-West)
        add(Building(x = -160f, z = 222f, width = 36f, depth = 22f, height = 16f, r = 0.45f, g = 0.48f, b = 0.54f, hasWindows = false))
        add(Building(x = -38f, z = 222f, width = 32f, depth = 20f, height = 15f, r = 0.42f, g = 0.46f, b = 0.52f, hasWindows = false))
        add(Building(x = -95f, z = 216f, width = 12f, depth = 12f, height = 46f, r = 0.60f, g = 0.62f, b = 0.66f, isTower = true, hasNeonRoof = true, neonR = 1f, neonG = 0.22f, neonB = 0.22f))

        // Vinewood Mansions (North Hills)
        add(Building(x = -62f, z = -225f, width = 22f, depth = 16f, height = 12f, r = 0.85f, g = 0.80f, b = 0.72f, hasWindows = true))
        add(Building(x = 68f, z = -222f, width = 24f, depth = 16f, height = 13f, r = 0.82f, g = 0.78f, b = 0.74f, hasWindows = true))

        // Sandy Highway Fuel Station & Diner (North-East)
        add(Building(x = 245f, z = -75f, width = 22f, depth = 14f, height = 9f, r = 0.70f, g = 0.42f, b = 0.28f, hasWindows = true, hasNeonRoof = true, neonR = 1f, neonG = 0.62f, neonB = 0.14f))
    }

    val palmTrees: List<PalmTree> = buildList {
        // Vespucci Beach Palm Line
        for (i in -10..10) {
            add(PalmTree(x = -182f + (i % 2) * 5f, z = i * 24f, height = 11f + abs(i % 3) * 2f, leanAngle = (i * 17f) % 25f))
        }
        // Central Boulevard Palms
        for (i in -8..8) {
            if (abs(i) > 0 && abs(i * 26f) % 95f > 18f) {
                add(PalmTree(x = 13f, z = i * 26f, height = 10.5f, leanAngle = 8f))
                add(PalmTree(x = -13f, z = i * 26f + 12f, height = 11.5f, leanAngle = -8f))
            }
        }
        // Grove Street Palms
        add(PalmTree(166f, 162f, 10f, 10f))
        add(PalmTree(202f, 164f, 11f, -9f))
        add(PalmTree(170f, 198f, 10.5f, 7f))
        add(PalmTree(200f, 200f, 12f, -11f))
    }

    // Road waypoint loops for AI Traffic
    val aiTrafficWaypoints: List<Pair<Float, Float>> = listOf(
        Pair(4f, -185f), Pair(4f, 185f),
        Pair(-91f, 185f), Pair(-91f, -185f),
        Pair(99f, -185f), Pair(99f, 185f),
        Pair(185f, 99f), Pair(-165f, 99f),
        Pair(-165f, -91f), Pair(185f, -91f),
        Pair(185f, 4f), Pair(-165f, 4f)
    )

    fun getDistrictAt(x: Float, z: Float): DistrictInfo {
        return when {
            x < -170f -> districts[2] // Vespucci Beach
            z < -175f -> districts[1] // Vinewood Hills
            z > 190f && x < 40f -> districts[3] // LSIA Airport
            x > 120f && z > 105f -> districts[4] // Grove Street
            x > 155f && z < -40f -> districts[5] // Sandy Highway
            else -> districts[0] // Downtown Los Santosh
        }
    }

    /**
     * Samples continuous terrain + stunt ramp + Del Perro Pier deck elevation at (x, z).
     */
    fun sampleGroundHeight(x: Float, z: Float): Float {
        var h = 0f

        // Vinewood Northern Hills smooth elevation rise
        if (z < -195f) {
            val hillFactor = min(1f, (-195f - z) / 140f)
            h = max(h, hillFactor * hillFactor * 26f)
        }

        // Sandy Canyon East Hills
        if (x > 250f) {
            val ridge = min(1f, (x - 250f) / 130f)
            h = max(h, ridge * ridge * 18f)
        }

        // Del Perro Pier wooden deck extending out over ocean at z in [4, 36], x in [-305, -185]
        if (x in -305f..-185f && z in 4f..36f) {
            h = max(h, 2.2f)
        } else if (x < OCEAN_EDGE_X) {
            // Shallow shoreline drop
            h = -1.2f
        }

        // Stunt Ramps elevation sampling
        for (ramp in stuntRamps) {
            val rad = (ramp.headingDeg * PI / 180.0).toFloat()
            // Forward vector of ramp: (sin(rad), -cos(rad))
            val fx = sin(rad)
            val fz = -cos(rad)
            val rx = cos(rad)
            val rz = sin(rad)

            val dx = x - ramp.x
            val dz = z - ramp.z
            val along = dx * fx + dz * fz
            val across = dx * rx + dz * rz

            val halfL = ramp.length * 0.5f
            val halfW = ramp.width * 0.5f
            if (abs(across) <= halfW && along in -halfL..halfL) {
                val t = (along + halfL) / ramp.length // 0 at base .. 1 at launch lip
                val rampH = t * ramp.height
                if (rampH > h) h = rampH
            }
        }

        return h
    }

    /**
     * Resolves circle-vs-AABB collision against all buildings and world boundaries.
     * Returns (resolvedX, resolvedZ, didCollide).
     */
    fun resolveCollision(x: Float, z: Float, radius: Float): Triple<Float, Float, Boolean> {
        var nx = x.coerceIn(-300f, WORLD_HALF_SIZE - 15f)
        var nz = z.coerceIn(-WORLD_HALF_SIZE + 25f, WORLD_HALF_SIZE - 25f)
        var hit = (nx != x || nz != z)

        // Keep out of deep ocean except on Del Perro Pier
        val onPier = (nx in -305f..-180f && nz in 5f..35f)
        if (!onPier && nx < OCEAN_EDGE_X + 6f) {
            nx = OCEAN_EDGE_X + 6f
            hit = true
        }

        for (b in buildings) {
            val halfW = b.width * 0.5f + radius
            val halfD = b.depth * 0.5f + radius
            val dx = nx - b.x
            val dz = nz - b.z
            if (abs(dx) < halfW && abs(dz) < halfD) {
                val overlapX = halfW - abs(dx)
                val overlapZ = halfD - abs(dz)
                if (overlapX < overlapZ) {
                    nx += if (dx >= 0f) overlapX else -overlapX
                } else {
                    nz += if (dz >= 0f) overlapZ else -overlapZ
                }
                hit = true
            }
        }

        return Triple(nx, nz, hit)
    }

    fun distance2D(x1: Float, z1: Float, x2: Float, z2: Float): Float {
        val dx = x2 - x1
        val dz = z2 - z1
        return sqrt(dx * dx + dz * dz)
    }
}
