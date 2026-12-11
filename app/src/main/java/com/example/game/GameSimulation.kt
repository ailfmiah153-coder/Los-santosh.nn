package com.example.game

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Real-time 3D physics simulation for Los Santosh:
 * - Articulated GTA-style on-foot character physics (sprint, jump, wall sliding, ramp walking)
 * - Realistic vehicle dynamics (Ackermann steering, drift lateral slip, suspension pitch/roll, stunt ramp air physics, nitro)
 * - Living NPC pedestrians with sidewalk patrol & panic flee reactions
 * - AI traffic cars + active LSPD police chase & 1-5 star wanted system
 * - Story & custom mission runner with cash rewards
 */
class GameSimulation(
    private val onCashEarned: (Int, Boolean) -> Unit
) {
    val input = PlayerControlInput()

    // Player on-foot state
    @Volatile var playerX: Float = 0f
    @Volatile var playerY: Float = 0f
    @Volatile var playerZ: Float = 32f
    @Volatile var playerVy: Float = 0f
    @Volatile var playerYawDeg: Float = 0f
    @Volatile var playerWalkPhase: Float = 0f
    @Volatile var playerOnGround: Boolean = true
    @Volatile var playerOutfitColorKey: String = "gold"

    // Player stats
    @Volatile var health: Int = 100
    @Volatile var armor: Int = 100
    @Volatile var nitroCharge: Float = 1.0f
    @Volatile var wantedStars: Int = 0
    private var wantedDecayTimer: Float = 0f
    private var cameraShakeTimer: Float = 0f

    // Camera orbit angles
    @Volatile var cameraYawDeg: Float = 0f
    @Volatile var cameraPitchDeg: Float = 16f
    @Volatile var cameraMode: CameraMode = CameraMode.THIRD_PERSON
    @Volatile var weather: WeatherPreset = WeatherPreset.SUNSET

    // World entities
    val vehicles = mutableListOf<VehicleEntity>()
    val pedestrians = mutableListOf<NpcPedestrian>()

    @Volatile var activeVehicle: VehicleEntity? = null
    @Volatile var remotePlayers: List<RemotePlayerAvatar> = emptyList()

    // Mission & Waypoint state
    @Volatile var activeMission: ActiveMissionState? = null
    @Volatile var waypointX: Float? = null
    @Volatile var waypointZ: Float? = null
    @Volatile var stuntBannerText: String? = null
    private var stuntBannerTimer: Float = 0f
    @Volatile var missionBannerText: String? = null
    private var missionBannerTimer: Float = 0f

    // Continuous world clock for animations (Ferris wheel, water, sirens, beacon)
    @Volatile var worldTimeSec: Float = 0f
    private var fpsAccum = 0f
    private var fpsFrames = 0
    @Volatile var currentFps = 60

    private val lock = Any()

    init {
        spawnInitialWorldEntities()
    }

    private fun spawnInitialWorldEntities() {
        vehicles.clear()
        pedestrians.clear()

        // Hero Starter Supercar parked right beside player in Downtown!
        vehicles.add(
            VehicleEntity(
                id = "hero_supercar",
                type = VehicleType.SUPERCAR,
                x = 6f, y = 0f, z = 20f,
                yawDeg = 0f,
                r = 0.95f, g = 0.72f, b = 0.14f,
                colorKey = "gold"
            )
        )
        // Parked Muscle Car near Maze Tower
        vehicles.add(
            VehicleEntity(
                id = "parked_muscle",
                type = VehicleType.MUSCLE,
                x = -12f, y = 0f, z = -15f,
                yawDeg = 90f,
                r = 0.88f, g = 0.16f, b = 0.22f,
                colorKey = "crimson"
            )
        )
        // Parked Street Bike at Vespucci Beach
        vehicles.add(
            VehicleEntity(
                id = "beach_bike",
                type = VehicleType.BIKE,
                x = -168f, y = 0f, z = 18f,
                yawDeg = 180f,
                r = 0.14f, g = 0.78f, b = 0.95f,
                colorKey = "cobalt"
            )
        )
        // Parked SUV at Grove Street Safehouse
        vehicles.add(
            VehicleEntity(
                id = "grove_suv",
                type = VehicleType.SUV,
                x = 176f, y = 0f, z = 178f,
                yawDeg = 270f,
                r = 0.12f, g = 0.76f, b = 0.48f,
                colorKey = "emerald"
            )
        )
        // Parked Supercar at LSIA Airport Stunt Runway
        vehicles.add(
            VehicleEntity(
                id = "lsia_supercar",
                type = VehicleType.SUPERCAR,
                x = -148f, y = 0f, z = 258f,
                yawDeg = 90f,
                r = 0.98f, g = 0.36f, b = 0.28f,
                colorKey = "sunset"
            )
        )

        // AI Traffic Vehicles cruising Los Santosh boulevards
        val trafficColors = listOf("pearl", "cobalt", "crimson", "obsidian", "emerald", "sunset", "gold")
        val trafficTypes = listOf(VehicleType.MUSCLE, VehicleType.SUV, VehicleType.SUPERCAR, VehicleType.MUSCLE)
        for (i in 0 until 12) {
            val wp = LosSantoshMap.aiTrafficWaypoints[i % LosSantoshMap.aiTrafficWaypoints.size]
            val cKey = trafficColors[i % trafficColors.size]
            val (cr, cg, cb) = VehiclePalette.rgbForKey(cKey)
            vehicles.add(
                VehicleEntity(
                    id = "ai_traffic_$i",
                    type = trafficTypes[i % trafficTypes.size],
                    x = wp.first + (i % 3) * 4f,
                    y = 0f,
                    z = wp.second,
                    yawDeg = (i * 90f) % 360f,
                    r = cr, g = cg, b = cb,
                    colorKey = cKey,
                    isAiDriven = true,
                    aiTargetIndex = (i + 1) % LosSantoshMap.aiTrafficWaypoints.size
                )
            )
        }

        // 3 LSPD Police Cruisers patrolling (actively chase when wantedStars > 0)
        val policeSpawns = listOf(Triple(95f, 0f, -60f), Triple(-95f, 0f, 80f), Triple(0f, 0f, -150f))
        policeSpawns.forEachIndexed { idx, (px, py, pz) ->
            vehicles.add(
                VehicleEntity(
                    id = "lspd_$idx",
                    type = VehicleType.POLICE,
                    x = px, y = py, z = pz,
                    yawDeg = idx * 90f,
                    r = 0.12f, g = 0.14f, b = 0.18f,
                    colorKey = "obsidian",
                    isPolice = true,
                    isAiDriven = true,
                    aiTargetIndex = (idx * 3) % LosSantoshMap.aiTrafficWaypoints.size
                )
            )
        }

        // 28 GTA-style Sidewalk Pedestrian NPCs
        val rng = Random(2026)
        val sidewalkAnchors = listOf(
            Pair(12f, 20f), Pair(-12f, 10f), Pair(12f, -45f), Pair(-12f, -60f),
            Pair(82f, 15f), Pair(82f, -40f), Pair(-82f, 35f), Pair(-82f, -35f),
            Pair(-176f, 20f), Pair(-176f, -20f), Pair(-176f, 60f), Pair(-176f, -60f),
            Pair(175f, 165f), Pair(192f, 180f)
        )
        for (i in 0 until 28) {
            val anchor = sidewalkAnchors[i % sidewalkAnchors.size]
            val sx = anchor.first + rng.nextFloat() * 12f - 6f
            val sz = anchor.second + rng.nextFloat() * 34f - 17f
            val skinPalette = listOf(
                Triple(0.86f, 0.70f, 0.56f),
                Triple(0.68f, 0.48f, 0.34f),
                Triple(0.46f, 0.30f, 0.20f),
                Triple(0.92f, 0.78f, 0.68f)
            )[i % 4]
            val shirtPalette = listOf(
                Triple(0.18f, 0.72f, 0.42f), // Grove green
                Triple(0.92f, 0.36f, 0.28f), // Sunset coral
                Triple(0.20f, 0.52f, 0.90f), // Coastal blue
                Triple(0.95f, 0.76f, 0.18f), // Gold
                Triple(0.86f, 0.86f, 0.90f), // White tee
                Triple(0.24f, 0.24f, 0.30f)  // Charcoal jacket
            )[i % 6]

            pedestrians.add(
                NpcPedestrian(
                    id = i,
                    x = sx,
                    z = sz,
                    yawDeg = rng.nextFloat() * 360f,
                    walkPhase = rng.nextFloat() * 6.28f,
                    baseSpeed = 1.6f + rng.nextFloat() * 0.9f,
                    targetX = sx + rng.nextFloat() * 36f - 18f,
                    targetZ = sz + rng.nextFloat() * 36f - 18f,
                    shirtR = shirtPalette.first,
                    shirtG = shirtPalette.second,
                    shirtB = shirtPalette.third,
                    pantsR = 0.16f + (i % 3) * 0.06f,
                    pantsG = 0.18f + (i % 2) * 0.08f,
                    pantsB = 0.28f + (i % 3) * 0.08f,
                    skinR = skinPalette.first,
                    skinG = skinPalette.second,
                    skinB = skinPalette.third
                )
            )
        }
    }

    fun step(rawDt: Float) {
        val dt = rawDt.coerceIn(0.004f, 0.05f)
        worldTimeSec += dt

        fpsAccum += dt
        fpsFrames++
        if (fpsAccum >= 0.5f) {
            currentFps = (fpsFrames / fpsAccum).toInt().coerceIn(1, 120)
            fpsAccum = 0f
            fpsFrames = 0
        }

        synchronized(lock) {
            // Apply camera orbit deltas from touch drag
            val yawDelta = input.cameraYawDelta
            val pitchDelta = input.cameraPitchDelta
            if (yawDelta != 0f || pitchDelta != 0f) {
                cameraYawDeg = (cameraYawDeg + yawDelta) % 360f
                cameraPitchDeg = (cameraPitchDeg + pitchDelta).coerceIn(5f, 52f)
                input.cameraYawDelta = 0f
                input.cameraPitchDelta = 0f
            }

            if (cameraShakeTimer > 0f) cameraShakeTimer = max(0f, cameraShakeTimer - dt)
            if (stuntBannerTimer > 0f) {
                stuntBannerTimer -= dt
                if (stuntBannerTimer <= 0f) stuntBannerText = null
            }
            if (missionBannerTimer > 0f) {
                missionBannerTimer -= dt
                if (missionBannerTimer <= 0f) missionBannerText = null
            }

            val driven = activeVehicle
            if (driven != null) {
                stepPlayerVehicle(driven, dt)
                playerX = driven.x
                playerY = driven.y
                playerZ = driven.z
                playerYawDeg = driven.yawDeg
            } else {
                stepPlayerOnFoot(dt)
            }

            stepAiVehicles(dt)
            stepPedestrians(dt)
            stepWantedSystem(dt)
            stepActiveMission(dt)
        }
    }

    private fun stepPlayerOnFoot(dt: Float) {
        val mx = input.moveX
        val my = input.moveY
        val mag = sqrt(mx * mx + my * my).coerceAtMost(1f)

        if (mag > 0.08f) {
            val moveSpeed = if (input.sprintPressed) 11.5f else 5.8f
            val camRad = (cameraYawDeg * PI / 180.0).toFloat()
            val forwardX = sin(camRad)
            val forwardZ = -cos(camRad)
            val rightX = cos(camRad)
            val rightZ = sin(camRad)

            val dirX = forwardX * my + rightX * mx
            val dirZ = forwardZ * my + rightZ * mx
            val dirLen = sqrt(dirX * dirX + dirZ * dirZ).coerceAtLeast(0.001f)
            val nx = dirX / dirLen
            val nz = dirZ / dirLen

            val targetX = playerX + nx * moveSpeed * mag * dt
            val targetZ = playerZ + nz * moveSpeed * mag * dt
            val (rx, rz, _) = LosSantoshMap.resolveCollision(targetX, targetZ, 0.7f)
            playerX = rx
            playerZ = rz

            val targetYaw = (atan2(nx.toDouble(), (-nz).toDouble()) * 180.0 / PI).toFloat()
            playerYawDeg = lerpAngle(playerYawDeg, targetYaw, min(1f, dt * 12f))
            playerWalkPhase += dt * (if (input.sprintPressed) 13.5f else 8.5f) * mag
        } else {
            playerWalkPhase = lerp(playerWalkPhase, 0f, min(1f, dt * 6f))
        }

        // Gravity & ground sampling
        val groundH = LosSantoshMap.sampleGroundHeight(playerX, playerZ)
        if (!playerOnGround || playerY > groundH + 0.05f) {
            playerVy -= 21.0f * dt
            playerY += playerVy * dt
            if (playerY <= groundH) {
                playerY = groundH
                playerVy = 0f
                playerOnGround = true
            }
        } else {
            playerY = groundH
        }
    }

    private fun stepPlayerVehicle(v: VehicleEntity, dt: Float) {
        val throttle = when {
            input.gasPressed -> 1f
            input.moveY > 0.15f -> input.moveY
            else -> 0f
        }
        val brake = when {
            input.brakePressed -> 1f
            input.moveY < -0.15f -> -input.moveY
            else -> 0f
        }
        val steerInput = input.moveX.coerceIn(-1f, 1f)
        val drifting = input.driftPressed && abs(v.speed) > 9f
        val usingNitro = input.nitroPressed && nitroCharge > 0.05f && throttle > 0.1f

        v.nitroActive = usingNitro
        if (usingNitro) {
            nitroCharge = max(0f, nitroCharge - dt * 0.35f)
        } else {
            val recharge = if (drifting) 0.28f else 0.08f
            nitroCharge = min(1f, nitroCharge + dt * recharge)
        }

        val maxSpeedMs = (v.type.maxSpeedKmh / 3.6f) * (if (usingNitro) 1.25f else 1f)
        val accelRate = v.type.accel * (if (usingNitro) 1.65f else 1f)

        val yawRad = (v.yawDeg * PI / 180.0).toFloat()
        val fwdX = sin(yawRad)
        val fwdZ = -cos(yawRad)
        val rightX = cos(yawRad)
        val rightZ = sin(yawRad)

        // Decompose current velocity into forward & lateral components
        var forwardVel = v.vx * fwdX + v.vz * fwdZ
        var lateralVel = v.vx * rightX + v.vz * rightZ

        if (v.onGround) {
            if (throttle > 0f) {
                forwardVel += throttle * accelRate * dt
            }
            if (brake > 0f) {
                if (forwardVel > 1.5f) {
                    forwardVel -= brake * 42f * dt
                } else {
                    forwardVel -= brake * 18f * dt
                }
            }

            // Rolling & aerodynamic drag
            val drag = if (drifting) 0.985f else 0.992f
            forwardVel *= drag
            if (throttle == 0f && brake == 0f && abs(forwardVel) < 0.4f) {
                forwardVel = 0f
            }
            forwardVel = forwardVel.coerceIn(-18f, maxSpeedMs)

            // Ackermann speed-dependent steering
            val speedFactor = (abs(forwardVel) / 14f).coerceIn(0f, 1f)
            val reverseDir = if (forwardVel >= -0.1f) 1f else -1f
            val turnRate = (if (drifting) 142f else 108f) * speedFactor * (1f - (abs(forwardVel) / 110f).coerceAtMost(0.42f))
            v.yawDeg = (v.yawDeg + steerInput * turnRate * reverseDir * dt) % 360f
            v.steerAngle = lerp(v.steerAngle, steerInput * 28f, min(1f, dt * 10f))

            // Lateral tire grip vs handbrake drift slip
            val lateralDamping = if (drifting) 0.94f else (1f - v.type.grip * 0.42f)
            lateralVel *= lateralDamping
            v.driftIntensity = if (drifting && abs(steerInput) > 0.15f) {
                min(1f, abs(lateralVel) / 8f + 0.45f)
            } else {
                max(0f, v.driftIntensity - dt * 3f)
            }

            // Recombine world velocity
            val newYawRad = (v.yawDeg * PI / 180.0).toFloat()
            val nFwdX = sin(newYawRad)
            val nFwdZ = -cos(newYawRad)
            val nRightX = cos(newYawRad)
            val nRightZ = sin(newYawRad)
            v.vx = nFwdX * forwardVel + nRightX * lateralVel
            v.vz = nFwdZ * forwardVel + nRightZ * lateralVel
        }

        v.speed = forwardVel
        v.wheelSpin += forwardVel * dt * 140f

        // Integrate horizontal position & resolve building collision
        val prevGround = LosSantoshMap.sampleGroundHeight(v.x, v.z)
        val nextX = v.x + v.vx * dt
        val nextZ = v.z + v.vz * dt
        val (rx, rz, hitWall) = LosSantoshMap.resolveCollision(nextX, nextZ, v.type.width * 0.65f)
        if (hitWall) {
            val impactSpeed = sqrt(v.vx * v.vx + v.vz * v.vz)
            if (impactSpeed > 14f) {
                cameraShakeTimer = 0.25f
                onRecklessIncident(impactSpeed)
            }
            v.vx *= -0.32f
            v.vz *= -0.32f
            v.speed *= -0.32f
        }
        v.x = rx
        v.z = rz

        // Vertical terrain + stunt ramp ballistic jump physics
        val newGround = LosSantoshMap.sampleGroundHeight(v.x, v.z)
        val slopeDelta = newGround - prevGround
        if (v.onGround) {
            // Check if launching off a ramp lip (sudden drop while moving fast upward!)
            if (slopeDelta < -0.45f && abs(forwardVel) > 14f && prevGround > 1.5f) {
                v.onGround = false
                v.vy = (abs(forwardVel) * 0.38f).coerceIn(7f, 22f)
                v.airTimeSec = 0f
            } else {
                v.y = newGround
                v.vy = 0f
                val targetPitch = ((atan2(slopeDelta.toDouble(), max(0.25f, abs(forwardVel) * dt).toDouble())) * 180.0 / PI).toFloat()
                    .coerceIn(-24f, 28f)
                val accelSquat = (throttle * 2.5f - brake * 3.5f)
                v.pitchDeg = lerp(v.pitchDeg, targetPitch + accelSquat, min(1f, dt * 10f))
            }
        } else {
            v.airTimeSec += dt
            v.vy -= 22.5f * dt
            v.y += v.vy * dt
            v.pitchDeg = lerp(v.pitchDeg, (v.vy * 1.4f).coerceIn(-25f, 30f), min(1f, dt * 5f))
            if (v.y <= newGround) {
                v.y = newGround
                v.vy = 0f
                v.onGround = true
                if (v.airTimeSec >= 0.75f) {
                    val bonus = (v.airTimeSec * 450).toInt().coerceIn(350, 3500)
                    stuntBannerText = "INSANE STUNT BONUS +$$bonus (${String.format("%.1f", v.airTimeSec)}s AIR)"
                    stuntBannerTimer = 3.2f
                    onCashEarned(bonus, false)
                }
                v.airTimeSec = 0f
            }
        }

        // Body roll while turning
        val targetRoll = (-steerInput * (abs(forwardVel) / 22f).coerceAtMost(1f) * (if (drifting) 10f else 6.5f))
        v.rollDeg = lerp(v.rollDeg, targetRoll, min(1f, dt * 9f))

        // Vehicle-to-vehicle collision impulse
        for (other in vehicles) {
            if (other === v) continue
            val dist = LosSantoshMap.distance2D(v.x, v.z, other.x, other.z)
            val minDist = (v.type.width + other.type.width) * 0.65f
            if (dist < minDist && dist > 0.01f) {
                val pushX = (v.x - other.x) / dist
                val pushZ = (v.z - other.z) / dist
                val overlap = minDist - dist
                v.x += pushX * overlap * 0.5f
                v.z += pushZ * overlap * 0.5f
                other.x -= pushX * overlap * 0.5f
                other.z -= pushZ * overlap * 0.5f
                val impact = abs(v.speed)
                if (impact > 10f) {
                    cameraShakeTimer = 0.2f
                    v.vx *= 0.65f
                    v.vz *= 0.65f
                    onRecklessIncident(impact)
                }
            }
        }

        // Smooth camera follow behind car when driving
        if (abs(forwardVel) > 2f && input.cameraYawDelta == 0f) {
            cameraYawDeg = lerpAngle(cameraYawDeg, v.yawDeg, min(1f, dt * 3.8f))
        }
    }

    private fun stepAiVehicles(dt: Float) {
        val waypoints = LosSantoshMap.aiTrafficWaypoints
        for (v in vehicles) {
            if (v === activeVehicle || !v.isAiDriven) continue

            if (v.isPolice) {
                v.sirenPhase = (v.sirenPhase + dt * 8f) % 6.283f
            }

            val chasingPlayer = v.isPolice && wantedStars > 0
            val targetX: Float
            val targetZ: Float
            val cruiseSpeed: Float

            if (chasingPlayer) {
                targetX = playerX
                targetZ = playerZ
                cruiseSpeed = (20f + wantedStars * 4.5f).coerceAtMost(40f)
            } else {
                val wp = waypoints[v.aiTargetIndex % waypoints.size]
                targetX = wp.first
                targetZ = wp.second
                cruiseSpeed = 13.5f
                if (LosSantoshMap.distance2D(v.x, v.z, targetX, targetZ) < 14f) {
                    v.aiTargetIndex = (v.aiTargetIndex + 1) % waypoints.size
                }
            }

            val dx = targetX - v.x
            val dz = targetZ - v.z
            val distToTarget = sqrt(dx * dx + dz * dz).coerceAtLeast(0.01f)
            val desiredYaw = (atan2(dx.toDouble(), (-dz).toDouble()) * 180.0 / PI).toFloat()
            v.yawDeg = lerpAngle(v.yawDeg, desiredYaw, min(1f, dt * (if (chasingPlayer) 4.2f else 2.6f)))

            // Slow down if very close to player while patrolling
            val distToPlayer = LosSantoshMap.distance2D(v.x, v.z, playerX, playerZ)
            val actualSpeed = when {
                chasingPlayer && distToPlayer < 7.5f -> 2f
                !chasingPlayer && distToPlayer < 10f -> 0f
                else -> cruiseSpeed
            }
            v.speed = lerp(v.speed, actualSpeed, min(1f, dt * 4f))
            v.wheelSpin += v.speed * dt * 120f

            val rad = (v.yawDeg * PI / 180.0).toFloat()
            val nx = v.x + sin(rad) * v.speed * dt
            val nz = v.z - cos(rad) * v.speed * dt
            val (rx, rz, hit) = LosSantoshMap.resolveCollision(nx, nz, v.type.width * 0.6f)
            v.x = rx
            v.z = rz
            v.y = LosSantoshMap.sampleGroundHeight(rx, rz)
            if (hit && !chasingPlayer) {
                v.aiTargetIndex = (v.aiTargetIndex + 1) % waypoints.size
            }
        }
    }

    private fun stepPedestrians(dt: Float) {
        val playerFast = activeVehicle != null && abs(activeVehicle!!.speed) > 10f
        for (p in pedestrians) {
            val distToPlayer = LosSantoshMap.distance2D(p.x, p.z, playerX, playerZ)
            if (distToPlayer < 9.5f && (playerFast || input.sprintPressed)) {
                // GTA-style pedestrian panic flee away from speeding car!
                p.panicTimer = 3.5f
                val awayX = p.x - playerX
                val awayZ = p.z - playerZ
                val len = sqrt(awayX * awayX + awayZ * awayZ).coerceAtLeast(0.01f)
                p.targetX = p.x + (awayX / len) * 24f
                p.targetZ = p.z + (awayZ / len) * 24f
            }

            if (p.panicTimer > 0f) p.panicTimer = max(0f, p.panicTimer - dt)
            val speed = if (p.panicTimer > 0f) p.baseSpeed * 2.6f else p.baseSpeed

            val dx = p.targetX - p.x
            val dz = p.targetZ - p.z
            val dist = sqrt(dx * dx + dz * dz)
            if (dist < 2.2f) {
                // Pick a new nearby sidewalk stroll point
                val angle = (p.id * 73.1f + worldTimeSec * 19f) % 360f
                val rad = (angle * PI / 180.0).toFloat()
                p.targetX = (p.x + cos(rad) * 28f).coerceIn(-188f, 220f)
                p.targetZ = (p.z + sin(rad) * 28f).coerceIn(-210f, 220f)
            } else {
                val nx = dx / dist
                val nz = dz / dist
                val (rx, rz, hit) = LosSantoshMap.resolveCollision(p.x + nx * speed * dt, p.z + nz * speed * dt, 0.5f)
                p.x = rx
                p.z = rz
                if (hit) {
                    p.targetX = p.x - nx * 16f
                    p.targetZ = p.z - nz * 16f
                }
                val yaw = (atan2(nx.toDouble(), (-nz).toDouble()) * 180.0 / PI).toFloat()
                p.yawDeg = lerpAngle(p.yawDeg, yaw, min(1f, dt * 8f))
                p.walkPhase += dt * speed * 4.5f
            }
        }
    }

    private fun onRecklessIncident(impactSpeed: Float) {
        if (impactSpeed > 15f && wantedStars < 5) {
            wantedStars = (wantedStars + 1).coerceAtMost(5)
            wantedDecayTimer = 22f
            if (armor > 0) {
                armor = (armor - 8).coerceAtLeast(0)
            } else {
                health = (health - 6).coerceAtLeast(20)
            }
        }
    }

    private fun stepWantedSystem(dt: Float) {
        if (wantedStars <= 0) return

        // Visiting Grove Street Safehouse clears wanted level immediately
        if (LosSantoshMap.distance2D(playerX, playerZ, 180f, 175f) < 20f) {
            wantedStars = 0
            health = 100
            armor = 100
            stuntBannerText = "WANTED CLEARED AT GROVE SAFEHOUSE"
            stuntBannerTimer = 2.8f
            return
        }

        // Check if any LSPD cruiser has line of sight nearby
        val policeNear = vehicles.any { it.isPolice && LosSantoshMap.distance2D(it.x, it.z, playerX, playerZ) < 42f }
        if (policeNear) {
            wantedDecayTimer = 18f
        } else {
            wantedDecayTimer -= dt
            if (wantedDecayTimer <= 0f) {
                wantedStars = (wantedStars - 1).coerceAtLeast(0)
                wantedDecayTimer = 14f
            }
        }
    }

    private fun stepActiveMission(dt: Float) {
        val m = activeMission ?: return
        val dist = LosSantoshMap.distance2D(playerX, playerZ, m.targetX, m.targetZ)
        val remaining = m.remainingSec - dt

        if (dist <= 16f) {
            activeMission = null
            waypointX = null
            waypointZ = null
            missionBannerText = "MISSION PASSED! +$${m.rewardCash} — ${m.title.uppercase()}"
            missionBannerTimer = 4.2f
            onCashEarned(m.rewardCash, true)
        } else if (remaining <= 0f) {
            activeMission = null
            missionBannerText = "MISSION FAILED — TIME EXPIRED"
            missionBannerTimer = 3.5f
        } else {
            activeMission = m.copy(remainingSec = remaining, distanceMeters = dist)
        }
    }

    fun jump() {
        synchronized(lock) {
            if (activeVehicle == null && playerOnGround) {
                playerVy = 8.4f
                playerOnGround = false
            }
        }
    }

    fun toggleEnterExitVehicle(): Boolean {
        synchronized(lock) {
            val current = activeVehicle
            if (current != null) {
                // Exit car to the left side
                val rad = (current.yawDeg * PI / 180.0).toFloat()
                val exitX = current.x - cos(rad) * 2.6f
                val exitZ = current.z - sin(rad) * 2.6f
                val (rx, rz, _) = LosSantoshMap.resolveCollision(exitX, exitZ, 0.7f)
                playerX = rx
                playerZ = rz
                playerY = LosSantoshMap.sampleGroundHeight(rx, rz)
                current.vx *= 0.25f
                current.vz *= 0.25f
                current.speed = 0f
                current.nitroActive = false
                activeVehicle = null
                return false
            } else {
                val nearest = findNearestVehicle(10.5f) ?: return false
                nearest.isAiDriven = false
                activeVehicle = nearest
                cameraYawDeg = nearest.yawDeg
                return true
            }
        }
    }

    fun spawnAndEnterVehicle(type: VehicleType, colorKey: String) {
        synchronized(lock) {
            val (r, g, b) = VehiclePalette.rgbForKey(colorKey)
            val rad = (playerYawDeg * PI / 180.0).toFloat()
            val sx = playerX + sin(rad) * 4.5f
            val sz = playerZ - cos(rad) * 4.5f
            val (rx, rz, _) = LosSantoshMap.resolveCollision(sx, sz, 2.2f)
            val spawned = VehicleEntity(
                id = "custom_spawn_${System.currentTimeMillis()}",
                type = type,
                x = rx,
                y = LosSantoshMap.sampleGroundHeight(rx, rz),
                z = rz,
                yawDeg = playerYawDeg,
                r = r, g = g, b = b,
                colorKey = colorKey,
                isPolice = type == VehicleType.POLICE,
                isAiDriven = false
            )
            vehicles.add(spawned)
            if (vehicles.size > 24) {
                val removable = vehicles.firstOrNull { !it.isAiDriven && it !== activeVehicle && it !== spawned }
                if (removable != null) vehicles.remove(removable)
            }
            activeVehicle = spawned
            stuntBannerText = "DELIVERED: ${type.displayName.uppercase()}"
            stuntBannerTimer = 2.4f
        }
    }

    fun startMission(
        id: String,
        title: String,
        description: String,
        missionType: String,
        district: String,
        rewardCash: Int,
        timeLimitSec: Int,
        targetX: Float,
        targetZ: Float,
        isCustom: Boolean
    ) {
        synchronized(lock) {
            val dist = LosSantoshMap.distance2D(playerX, playerZ, targetX, targetZ)
            activeMission = ActiveMissionState(
                id = id,
                title = title,
                description = description,
                missionType = missionType,
                district = district,
                rewardCash = rewardCash,
                targetX = targetX,
                targetZ = targetZ,
                remainingSec = timeLimitSec.toFloat(),
                totalSec = timeLimitSec.toFloat(),
                distanceMeters = dist,
                isCustom = isCustom
            )
            waypointX = targetX
            waypointZ = targetZ
            if (missionType == "escape" || missionType == "heist") {
                wantedStars = max(wantedStars, 2)
                wantedDecayTimer = 24f
            }
            missionBannerText = "MISSION STARTED: ${title.uppercase()}"
            missionBannerTimer = 3.0f
        }
    }

    fun cancelMission() {
        synchronized(lock) {
            activeMission = null
        }
    }

    fun setWaypoint(x: Float, z: Float) {
        synchronized(lock) {
            waypointX = x
            waypointZ = z
        }
    }

    fun fastTravelTo(x: Float, z: Float) {
        synchronized(lock) {
            val (rx, rz, _) = LosSantoshMap.resolveCollision(x, z, 2.2f)
            val gy = LosSantoshMap.sampleGroundHeight(rx, rz)
            val v = activeVehicle
            if (v != null) {
                v.x = rx
                v.z = rz
                v.y = gy
                v.vx = 0f
                v.vy = 0f
                v.vz = 0f
                v.speed = 0f
            }
            playerX = rx
            playerZ = rz
            playerY = gy
            stuntBannerText = "FAST TRAVELED TO ${LosSantoshMap.getDistrictAt(rx, rz).name.uppercase()}"
            stuntBannerTimer = 2.5f
        }
    }

    fun cycleCameraMode(): CameraMode {
        cameraMode = when (cameraMode) {
            CameraMode.THIRD_PERSON -> CameraMode.HOOD_CINEMATIC
            CameraMode.HOOD_CINEMATIC -> CameraMode.AERIAL_DRONE
            CameraMode.AERIAL_DRONE -> CameraMode.THIRD_PERSON
        }
        return cameraMode
    }

    fun clearWantedLevel() {
        synchronized(lock) {
            wantedStars = 0
            health = 100
            armor = 100
        }
    }

    fun triggerWantedChase() {
        synchronized(lock) {
            wantedStars = (wantedStars + 1).coerceAtMost(5)
            wantedDecayTimer = 25f
        }
    }

    fun honkHorn() {
        synchronized(lock) {
            for (p in pedestrians) {
                if (LosSantoshMap.distance2D(p.x, p.z, playerX, playerZ) < 18f) {
                    p.panicTimer = 2.5f
                }
            }
            stuntBannerText = "HORN! NEARBY NPCS REACTING"
            stuntBannerTimer = 1.4f
        }
    }

    fun getCameraShakeOffset(): Float {
        return if (cameraShakeTimer > 0f) {
            sin(worldTimeSec * 65f) * cameraShakeTimer * 0.8f
        } else 0f
    }

    private fun findNearestVehicle(maxRadius: Float): VehicleEntity? {
        var best: VehicleEntity? = null
        var bestDist = maxRadius
        for (v in vehicles) {
            val d = LosSantoshMap.distance2D(playerX, playerZ, v.x, v.z)
            if (d < bestDist) {
                bestDist = d
                best = v
            }
        }
        return best
    }

    fun buildHudSnapshot(): HudSnapshot = synchronized(lock) {
        val v = activeVehicle
        val speedKmh = if (v != null) abs(v.speed * 3.6f).toInt() else {
            val mag = sqrt(input.moveX * input.moveX + input.moveY * input.moveY)
            if (mag > 0.1f) (if (input.sprintPressed) 22 else 9) else 0
        }
        val gear = when {
            v == null -> "FT"
            v.speed < -0.5f -> "R"
            speedKmh < 2 -> "N"
            speedKmh < 40 -> "1"
            speedKmh < 85 -> "2"
            speedKmh < 135 -> "3"
            speedKmh < 185 -> "4"
            else -> "5"
        }

        val nearVeh = if (v == null) findNearestVehicle(10.5f)?.type?.displayName else null
        val district = LosSantoshMap.getDistrictAt(playerX, playerZ)

        val blips = mutableListOf<BlipPoint>()
        for (veh in vehicles) {
            if (veh === v) continue
            val bType = when {
                veh.isPolice -> BlipType.POLICE
                !veh.isAiDriven -> BlipType.PARKED_SUPERCAR
                else -> BlipType.NPC_CAR
            }
            blips.add(BlipPoint(veh.x, veh.z, bType))
        }
        for (rp in remotePlayers) {
            blips.add(
                BlipPoint(
                    rp.x, rp.z,
                    if (rp.talking) BlipType.REMOTE_TALKING else BlipType.REMOTE_PLAYER,
                    rp.displayName
                )
            )
        }
        activeMission?.let { m ->
            blips.add(BlipPoint(m.targetX, m.targetZ, BlipType.MISSION_TARGET, m.title))
        }
        if (activeMission == null && waypointX != null && waypointZ != null) {
            blips.add(BlipPoint(waypointX!!, waypointZ!!, BlipType.WAYPOINT, "GPS"))
        }

        HudSnapshot(
            playerX = playerX,
            playerY = playerY,
            playerZ = playerZ,
            playerYawDeg = playerYawDeg,
            speedKmh = speedKmh,
            gear = gear,
            inVehicle = v != null,
            activeVehicleName = v?.type?.displayName ?: "",
            activeVehicleType = v?.type ?: VehicleType.SUPERCAR,
            nearVehicleName = nearVeh,
            health = health,
            armor = armor,
            nitroCharge = nitroCharge,
            wantedStars = wantedStars,
            districtName = district.name,
            districtSubtitle = district.subtitle,
            weather = weather,
            cameraMode = cameraMode,
            isDrifting = (v?.driftIntensity ?: 0f) > 0.35f,
            stuntBanner = stuntBannerText,
            activeMission = activeMission,
            missionBanner = missionBannerText,
            waypointX = waypointX,
            waypointZ = waypointZ,
            blips = blips,
            fps = currentFps
        )
    }

    fun snapshotVehiclesForRender(): List<VehicleEntity> = synchronized(lock) { vehicles.toList() }
    fun snapshotPedestriansForRender(): List<NpcPedestrian> = synchronized(lock) { pedestrians.toList() }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    private fun lerpAngle(fromDeg: Float, toDeg: Float, t: Float): Float {
        var diff = (toDeg - fromDeg) % 360f
        if (diff > 180f) diff -= 360f
        if (diff < -180f) diff += 360f
        return fromDeg + diff * t
    }
}
