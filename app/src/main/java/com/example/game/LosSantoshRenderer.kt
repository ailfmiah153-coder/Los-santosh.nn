package com.example.game

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * High-end OpenGL ES 2.0 3D Renderer for Los Santosh:
 * - Custom Phong directional + hemisphere ambient + Blinn-Phong specular + atmospheric horizon fog shader
 * - Dynamic sky & lighting for Golden Sunset, Sunny Noon, Neon Midnight, and Coastal Rain
 * - Renders full Los Santosh open world: Maze Tower, Skyline, Vinewood SANTOSH sign, Vespucci Beach,
 *   Del Perro Pier + animated Ferris Wheel, LSIA runways & stunt ramps, Grove Street, swaying palms,
 *   articulated 3D GTA protagonist, living NPCs, detailed multi-part vehicles, LSPD sirens, and multiplayer avatars.
 */
class LosSantoshRenderer(
    private val simulation: GameSimulation
) : GLSurfaceView.Renderer {

    private data class SkyConfig(
        val r: Float,
        val g: Float,
        val b: Float,
        val lx: Float,
        val ly: Float,
        val lz: Float
    )

    private var shaderProgram = 0
    private var posHandle = 0
    private var normHandle = 0
    private var mvpHandle = 0
    private var modelHandle = 0
    private var colorHandle = 0
    private var lightDirHandle = 0
    private var fogColorHandle = 0
    private var cameraPosHandle = 0
    private var emissiveHandle = 0
    private var specularHandle = 0

    private lateinit var cubeBuffer: FloatBuffer
    private var cubeVertexCount = 0
    private lateinit var rampBuffer: FloatBuffer
    private var rampVertexCount = 0

    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    private var lastFrameNanos = 0L

    // Camera smoothed position
    private var camX = 0f
    private var camY = 6f
    private var camZ = 44f

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthFunc(GLES20.GL_LEQUAL)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)

        shaderProgram = buildShaderProgram(VERTEX_SHADER, FRAGMENT_SHADER)
        posHandle = GLES20.glGetAttribLocation(shaderProgram, "aPos")
        normHandle = GLES20.glGetAttribLocation(shaderProgram, "aNormal")
        mvpHandle = GLES20.glGetUniformLocation(shaderProgram, "uMVP")
        modelHandle = GLES20.glGetUniformLocation(shaderProgram, "uModel")
        colorHandle = GLES20.glGetUniformLocation(shaderProgram, "uColor")
        lightDirHandle = GLES20.glGetUniformLocation(shaderProgram, "uLightDir")
        fogColorHandle = GLES20.glGetUniformLocation(shaderProgram, "uFogColor")
        cameraPosHandle = GLES20.glGetUniformLocation(shaderProgram, "uCamPos")
        emissiveHandle = GLES20.glGetUniformLocation(shaderProgram, "uEmissive")
        specularHandle = GLES20.glGetUniformLocation(shaderProgram, "uSpecular")

        val cubeData = createUnitCubeWithNormals()
        cubeVertexCount = cubeData.size / 6
        cubeBuffer = toFloatBuffer(cubeData)

        val rampData = createUnitRampWithNormals()
        rampVertexCount = rampData.size / 6
        rampBuffer = toFloatBuffer(rampData)

        lastFrameNanos = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        val aspect = width.toFloat() / height.coerceAtLeast(1).toFloat()
        Matrix.perspectiveM(projMatrix, 0, 62f, aspect, 0.5f, 620f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = ((now - lastFrameNanos) / 1_000_000_000.0f).coerceIn(0.004f, 0.05f)
        lastFrameNanos = now

        simulation.step(dt)

        val weather = simulation.weather
        val sky = when (weather) {
            WeatherPreset.SUNSET -> SkyConfig(0.92f, 0.48f, 0.28f, -0.55f, 0.52f, -0.65f)
            WeatherPreset.NOON -> SkyConfig(0.42f, 0.72f, 0.96f, 0.35f, 0.88f, -0.32f)
            WeatherPreset.MIDNIGHT -> SkyConfig(0.05f, 0.07f, 0.14f, -0.25f, 0.75f, 0.60f)
            WeatherPreset.RAIN -> SkyConfig(0.20f, 0.25f, 0.33f, -0.20f, 0.80f, -0.50f)
        }

        GLES20.glClearColor(sky.r, sky.g, sky.b, 1.0f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        updateCamera(dt)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        GLES20.glUseProgram(shaderProgram)
        GLES20.glUniform3f(lightDirHandle, sky.lx, sky.ly, sky.lz)
        GLES20.glUniform3f(fogColorHandle, sky.r, sky.g, sky.b)
        GLES20.glUniform3f(cameraPosHandle, camX, camY, camZ)

        bindGeometry(cubeBuffer)

        val isNight = weather == WeatherPreset.MIDNIGHT || weather == WeatherPreset.SUNSET
        val t = simulation.worldTimeSec

        // 1. World Terrain, Ocean, Beach & Hills
        drawWorldTerrain(t, weather)

        // 2. Boulevard Network, Lane Stripes & LSIA Runway
        drawRoads()

        // 3. Skyscrapers, Maze Tower, Grove Houses, Airport Hangars
        drawBuildings(isNight, t)

        // 4. Iconic Vinewood "SANTOSH" Hillside Sign
        drawVinewoodSign(isNight)

        // 5. Del Perro Pier & Animated 3D Ferris Wheel
        drawDelPerroPier(t, isNight)

        // 6. Swaying Palm Trees
        drawPalms(t)

        // 7. 3D Stunt Ramps
        drawStuntRamps()

        // 8. Living GTA Pedestrian NPCs
        bindGeometry(cubeBuffer)
        for (ped in simulation.snapshotPedestriansForRender()) {
            val gy = LosSantoshMap.sampleGroundHeight(ped.x, ped.z)
            drawHumanoid(
                x = ped.x, y = gy, z = ped.z,
                yawDeg = ped.yawDeg,
                walkPhase = ped.walkPhase,
                shirtR = ped.shirtR, shirtG = ped.shirtG, shirtB = ped.shirtB,
                pantsR = ped.pantsR, pantsG = ped.pantsG, pantsB = ped.pantsB,
                skinR = ped.skinR, skinG = ped.skinG, skinB = ped.skinB,
                scale = 1.0f
            )
        }

        // 9. Vehicles (Hero Supercar, AI Traffic, LSPD Cruisers)
        for (v in simulation.snapshotVehiclesForRender()) {
            drawVehicle(v, isNight)
        }

        // 10. Protagonist (when on foot)
        if (simulation.activeVehicle == null) {
            val (jr, jg, jb) = VehiclePalette.rgbForKey(simulation.playerOutfitColorKey)
            drawHumanoid(
                x = simulation.playerX,
                y = simulation.playerY,
                z = simulation.playerZ,
                yawDeg = simulation.playerYawDeg,
                walkPhase = simulation.playerWalkPhase,
                shirtR = jr, shirtG = jg, shirtB = jb,
                pantsR = 0.14f, pantsG = 0.17f, pantsB = 0.24f,
                skinR = 0.85f, skinG = 0.68f, skinB = 0.54f,
                scale = 1.06f
            )
        }

        // 11. Online Multiplayer Remote Players + Live Voice Pulse Ring
        for (rp in simulation.remotePlayers) {
            drawRemotePlayer(rp, isNight, t)
        }

        // 12. Mission Objective 3D Light Pillar / Waypoint Beacon
        val m = simulation.activeMission
        if (m != null) {
            drawBeacon(m.targetX, m.targetZ, 1.0f, 0.78f, 0.12f, t)
        } else if (simulation.waypointX != null && simulation.waypointZ != null) {
            drawBeacon(simulation.waypointX!!, simulation.waypointZ!!, 0.22f, 0.86f, 0.98f, t)
        }

        // 13. Weather Rain Streaks
        if (weather == WeatherPreset.RAIN) {
            drawRainParticles(t)
        }
    }

    private fun updateCamera(dt: Float) {
        val inCar = simulation.activeVehicle != null
        val speedBoostDist = if (inCar) (abs(simulation.activeVehicle!!.speed) * 0.08f).coerceAtMost(4.5f) else 0f
        val shake = simulation.getCameraShakeOffset()

        val targetX = simulation.playerX
        val targetY = simulation.playerY + (if (inCar) 1.8f else 1.75f)
        val targetZ = simulation.playerZ

        val yawRad = (simulation.cameraYawDeg * PI / 180.0).toFloat()
        val pitchRad = (simulation.cameraPitchDeg * PI / 180.0).toFloat()

        val desiredX: Float
        val desiredY: Float
        val desiredZ: Float
        var lookX = targetX
        var lookY = targetY + 0.4f
        var lookZ = targetZ

        when (simulation.cameraMode) {
            CameraMode.THIRD_PERSON -> {
                val dist = (if (inCar) 11.2f else 6.8f) + speedBoostDist
                val horiz = dist * cos(pitchRad)
                desiredX = targetX - sin(yawRad) * horiz + shake
                desiredZ = targetZ + cos(yawRad) * horiz
                desiredY = (targetY + dist * sin(pitchRad) + 1.4f).coerceAtLeast(LosSantoshMap.sampleGroundHeight(desiredX, desiredZ) + 1.5f)
            }
            CameraMode.HOOD_CINEMATIC -> {
                val vYaw = (simulation.playerYawDeg * PI / 180.0).toFloat()
                desiredX = targetX + sin(vYaw) * 0.5f + shake * 0.3f
                desiredY = targetY + 0.55f
                desiredZ = targetZ - cos(vYaw) * 0.5f
                lookX = targetX + sin(vYaw) * 28f
                lookY = targetY + 0.35f
                lookZ = targetZ - cos(vYaw) * 28f
            }
            CameraMode.AERIAL_DRONE -> {
                desiredX = targetX - sin(yawRad) * 22f
                desiredZ = targetZ + cos(yawRad) * 22f
                desiredY = targetY + 26f
            }
        }

        val smooth = (dt * 11f).coerceAtMost(1f)
        camX += (desiredX - camX) * smooth
        camY += (desiredY - camY) * smooth
        camZ += (desiredZ - camZ) * smooth

        Matrix.setLookAtM(viewMatrix, 0, camX, camY, camZ, lookX, lookY, lookZ, 0f, 1f, 0f)
    }

    private fun drawWorldTerrain(t: Float, weather: WeatherPreset) {
        // Main City Ground Asphalt/Concrete Base
        drawBox(45f, -0.55f, 0f, 520f, 1f, 840f, 0.24f, 0.26f, 0.28f, emissive = 0f, specular = 0.08f)

        // Golden Vespucci Sand Beach
        drawBox(-208f, -0.50f, 0f, 74f, 1f, 840f, 0.84f, 0.72f, 0.48f, emissive = 0f, specular = 0.05f)

        // Shimmering Pacific Ocean
        val waveGlow = 0.04f * sin(t * 2.2f)
        val oceanR = if (weather == WeatherPreset.SUNSET) 0.16f + waveGlow else 0.06f
        val oceanG = if (weather == WeatherPreset.MIDNIGHT) 0.12f else 0.38f + waveGlow
        val oceanB = if (weather == WeatherPreset.MIDNIGHT) 0.26f else 0.64f
        drawBox(-390f, -0.90f, 0f, 300f, 0.8f, 920f, oceanR, oceanG, oceanB, emissive = 0.12f, specular = 0.75f)

        // Vinewood Green Terraced Hills (North)
        drawBox(10f, 4.5f, -250f, 420f, 10f, 90f, 0.22f, 0.44f, 0.24f, emissive = 0f, specular = 0.04f)
        drawBox(10f, 14f, -310f, 460f, 22f, 95f, 0.19f, 0.38f, 0.21f, emissive = 0f, specular = 0.04f)

        // Sandy Desert Canyon Cliffs (East)
        drawBox(300f, 5f, -120f, 120f, 12f, 320f, 0.64f, 0.48f, 0.32f, emissive = 0f, specular = 0.04f)

        // Grove Street Green Park Lawn
        drawBox(182f, -0.45f, 180f, 100f, 1f, 110f, 0.22f, 0.42f, 0.24f, emissive = 0f, specular = 0.05f)
    }

    private fun drawRoads() {
        for (road in LosSantoshMap.roads) {
            // Dark road asphalt
            drawBox(road.x, 0.02f, road.z, road.width, 0.06f, road.length, 0.12f, 0.13f, 0.16f, emissive = 0f, specular = 0.15f)
            // Center yellow/gold dashed line
            if (road.isHorizontal) {
                var sx = road.x - road.width * 0.46f
                val endX = road.x + road.width * 0.46f
                while (sx < endX) {
                    drawBox(sx, 0.06f, road.z, 5.5f, 0.03f, 0.55f, 0.95f, 0.78f, 0.22f, emissive = 0.2f, specular = 0f)
                    sx += 14f
                }
            } else {
                var sz = road.z - road.length * 0.46f
                val endZ = road.z + road.length * 0.46f
                while (sz < endZ) {
                    drawBox(road.x, 0.06f, sz, 0.55f, 0.03f, 5.5f, 0.95f, 0.78f, 0.22f, emissive = 0.2f, specular = 0f)
                    sz += 14f
                }
            }
        }
    }

    private fun drawBuildings(isNight: Boolean, t: Float) {
        val windowGlow = if (isNight) 0.85f else 0.18f
        for (b in LosSantoshMap.buildings) {
            val baseY = LosSantoshMap.sampleGroundHeight(b.x, b.z)
            // Main structural body
            drawBox(
                b.x, baseY + b.height * 0.5f, b.z,
                b.width, b.height, b.depth,
                b.r, b.g, b.b,
                emissive = 0f,
                specular = if (b.isTower) 0.55f else 0.15f
            )

            // Illuminated architectural window bands
            if (b.hasWindows && b.height >= 24f) {
                val floors = ((b.height - 6f) / 11f).toInt().coerceIn(2, 9)
                for (f in 1..floors) {
                    val fy = baseY + f * 10.5f
                    drawBox(
                        b.x, fy, b.z,
                        b.width + 0.35f, 2.2f, b.depth + 0.35f,
                        1.0f, 0.84f, 0.52f,
                        emissive = windowGlow,
                        specular = 0.6f
                    )
                }
            }

            // Neon rooftop trim & spire beacon
            if (b.hasNeonRoof) {
                val pulse = 0.75f + 0.25f * sin(t * 3.5f + b.x)
                drawBox(
                    b.x, baseY + b.height + 0.55f, b.z,
                    b.width + 0.6f, 1.0f, b.depth + 0.6f,
                    b.neonR, b.neonG, b.neonB,
                    emissive = pulse,
                    specular = 0.3f
                )
            }
        }
    }

    private fun drawVinewoodSign(isNight: Boolean) {
        // Giant 3D "S A N T O S H" landmark letters perched on Vinewood Hills!
        val emissive = if (isNight) 0.92f else 0.25f
        val baseZ = -286f
        val baseY = 23f
        val spacing = 14f
        val startX = -42f
        for (i in 0 until 7) {
            val lx = startX + i * spacing
            // Support struts
            drawBox(lx - 3f, baseY - 3f, baseZ - 1.5f, 0.8f, 8f, 0.8f, 0.45f, 0.45f, 0.48f, 0f, 0.1f)
            drawBox(lx + 3f, baseY - 3f, baseZ - 1.5f, 0.8f, 8f, 0.8f, 0.45f, 0.45f, 0.48f, 0f, 0.1f)
            // Stylized bold white illuminated billboard letter slab + golden accent bar
            drawBox(lx, baseY + 4.5f, baseZ, 9.2f, 12.5f, 1.6f, 0.96f, 0.95f, 0.92f, emissive = emissive, specular = 0.2f)
            drawBox(lx, baseY + 11.2f, baseZ + 0.2f, 9.5f, 1.1f, 1.8f, 1.0f, 0.74f, 0.15f, emissive = 0.95f, specular = 0.3f)
        }
    }

    private fun drawDelPerroPier(t: Float, isNight: Boolean) {
        // Wooden Pier Deck extending over the Pacific Ocean
        drawBox(-245f, 1.8f, 20f, 122f, 0.8f, 30f, 0.48f, 0.34f, 0.22f, 0f, 0.08f)
        // Support pilings
        var px = -195f
        while (px >= -295f) {
            drawBox(px, -0.5f, 8f, 1.4f, 5f, 1.4f, 0.30f, 0.22f, 0.16f, 0f, 0f)
            drawBox(px, -0.5f, 32f, 1.4f, 5f, 1.4f, 0.30f, 0.22f, 0.16f, 0f, 0f)
            px -= 20f
        }

        // Animated Illuminated Ferris Wheel at the end of Del Perro Pier!
        val wheelX = -275f
        val wheelY = 19f
        val wheelZ = 20f
        val wheelRadius = 13.5f
        val glow = if (isNight) 0.95f else 0.45f
        // A-frame support legs
        drawBox(wheelX, 9.5f, wheelZ - 3.5f, 1.4f, 17f, 1.4f, 0.85f, 0.85f, 0.90f, 0.1f, 0.3f)
        drawBox(wheelX, 9.5f, wheelZ + 3.5f, 1.4f, 17f, 1.4f, 0.85f, 0.85f, 0.90f, 0.1f, 0.3f)
        // Spinning neon gondolas & spokes
        val spokes = 10
        for (i in 0 until spokes) {
            val angle = t * 0.55f + (i * 2.0 * PI / spokes).toFloat()
            val gx = wheelX + cos(angle) * wheelRadius
            val gy = wheelY + sin(angle) * wheelRadius
            val neonR = if (i % 2 == 0) 1.0f else 0.18f
            val neonG = if (i % 2 == 0) 0.35f else 0.85f
            val neonB = if (i % 2 == 0) 0.58f else 0.98f
            drawBox(gx, gy, wheelZ, 2.4f, 2.4f, 2.6f, neonR, neonG, neonB, emissive = glow, specular = 0.4f)
            // Spoke bar
            val mx = wheelX + cos(angle) * (wheelRadius * 0.5f)
            val my = wheelY + sin(angle) * (wheelRadius * 0.5f)
            drawRotatedBox(mx, my, wheelZ, wheelRadius, 0.4f, 0.4f, 0f, 0f, (angle * 180.0 / PI).toFloat(), 1f, 0.85f, 0.3f, glow * 0.8f, 0.2f)
        }
    }

    private fun drawPalms(t: Float) {
        for (palm in LosSantoshMap.palmTrees) {
            val baseY = LosSantoshMap.sampleGroundHeight(palm.x, palm.z)
            val sway = sin(t * 1.8f + palm.x * 0.1f) * 2.5f
            // Trunk
            drawRotatedBox(
                palm.x, baseY + palm.height * 0.5f, palm.z,
                0.75f, palm.height, 0.75f,
                0f, 0f, palm.leanAngle * 0.25f + sway * 0.3f,
                0.46f, 0.32f, 0.20f, 0f, 0.05f
            )
            // Crown palm fronds (4 crossing leaves)
            val topY = baseY + palm.height
            for (k in 0 until 4) {
                drawRotatedBox(
                    palm.x, topY, palm.z,
                    6.8f, 0.45f, 1.35f,
                    0f, k * 45f + sway, 14f,
                    0.18f, 0.56f, 0.24f, 0.05f, 0.1f
                )
            }
        }
    }

    private fun drawStuntRamps() {
        bindGeometry(rampBuffer)
        for (ramp in LosSantoshMap.stuntRamps) {
            val baseY = 0f
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, ramp.x, baseY, ramp.z)
            Matrix.rotateM(modelMatrix, 0, -ramp.headingDeg, 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, ramp.width, ramp.height, ramp.length)
            drawCurrentMesh(rampVertexCount, 0.96f, 0.58f, 0.12f, 1f, emissive = 0.25f, specular = 0.35f)
        }
        bindGeometry(cubeBuffer)
    }

    private fun drawVehicle(v: VehicleEntity, isNight: Boolean) {
        val len = v.type.length
        val wid = v.type.width
        val hgt = v.type.height

        // Ground shadow
        drawRotatedBox(v.x, v.y + 0.08f, v.z, wid * 1.05f, 0.04f, len * 1.04f, 0.04f, 0.05f, 0.07f, 0f, -v.yawDeg, 0f, 0f, 0f, 0.55f)

        // Lower sleek chassis body
        drawVehiclePart(v, 0f, hgt * 0.38f, 0f, wid, hgt * 0.46f, len, v.r, v.g, v.b, 0.02f, 0.85f)

        // Upper cabin / tinted glass cockpit
        if (v.type != VehicleType.BIKE) {
            drawVehiclePart(v, 0f, hgt * 0.78f, len * 0.04f, wid * 0.84f, hgt * 0.38f, len * 0.52f, 0.10f, 0.14f, 0.20f, 0.05f, 0.95f)
            // Roof panel
            val roofR = if (v.isPolice) 0.94f else v.r * 0.9f
            val roofG = if (v.isPolice) 0.95f else v.g * 0.9f
            val roofB = if (v.isPolice) 0.98f else v.b * 0.9f
            drawVehiclePart(v, 0f, hgt * 0.98f, len * 0.05f, wid * 0.78f, hgt * 0.08f, len * 0.44f, roofR, roofG, roofB, 0.02f, 0.85f)
        }

        // Rear spoiler for Supercars
        if (v.type == VehicleType.SUPERCAR) {
            drawVehiclePart(v, 0f, hgt * 0.76f, len * 0.44f, wid * 0.98f, 0.12f, 0.38f, 0.08f, 0.09f, 0.12f, 0f, 0.5f)
        }

        // 4 Wheels
        val wheelOffX = wid * 0.48f
        val wheelOffZ = len * 0.33f
        val wSize = if (v.type == VehicleType.SUV) 0.44f else 0.36f
        val wheelPositions = if (v.type == VehicleType.BIKE) {
            listOf(Pair(0f, -wheelOffZ), Pair(0f, wheelOffZ))
        } else {
            listOf(Pair(-wheelOffX, -wheelOffZ), Pair(wheelOffX, -wheelOffZ), Pair(-wheelOffX, wheelOffZ), Pair(wheelOffX, wheelOffZ))
        }
        for ((wx, wz) in wheelPositions) {
            drawVehiclePart(v, wx, wSize, wz, 0.28f, wSize * 1.8f, wSize * 1.8f, 0.08f, 0.09f, 0.10f, 0f, 0.2f)
        }

        // Glowing Headlights (front = -Z in local frame)
        val hlEmissive = if (isNight) 1.0f else 0.45f
        drawVehiclePart(v, -wid * 0.32f, hgt * 0.40f, -len * 0.50f, 0.38f, 0.20f, 0.12f, 1.0f, 0.96f, 0.82f, hlEmissive, 0.5f)
        drawVehiclePart(v, wid * 0.32f, hgt * 0.40f, -len * 0.50f, 0.38f, 0.20f, 0.12f, 1.0f, 0.96f, 0.82f, hlEmissive, 0.5f)

        // Glowing Red Taillights (rear = +Z)
        drawVehiclePart(v, -wid * 0.34f, hgt * 0.44f, len * 0.50f, 0.46f, 0.18f, 0.12f, 1.0f, 0.12f, 0.14f, 0.95f, 0.4f)
        drawVehiclePart(v, wid * 0.34f, hgt * 0.44f, len * 0.50f, 0.46f, 0.18f, 0.12f, 1.0f, 0.12f, 0.14f, 0.95f, 0.4f)

        // LSPD Police Flashing Red & Blue Roof Lightbar
        if (v.isPolice) {
            val flash = sin(v.sirenPhase) > 0f
            val redGlow = if (simulation.wantedStars > 0 && flash) 1.0f else 0.35f
            val blueGlow = if (simulation.wantedStars > 0 && !flash) 1.0f else 0.35f
            drawVehiclePart(v, -0.35f, hgt * 1.08f, 0f, 0.55f, 0.20f, 0.28f, 1.0f, 0.10f, 0.15f, redGlow, 0.3f)
            drawVehiclePart(v, 0.35f, hgt * 1.08f, 0f, 0.55f, 0.20f, 0.28f, 0.12f, 0.45f, 1.0f, blueGlow, 0.3f)
        }

        // Nitro Boost Twin Exhaust Flame!
        if (v.nitroActive) {
            val flicker = 0.7f + 0.45f * sin(simulation.worldTimeSec * 45f)
            drawVehiclePart(v, -0.35f, 0.35f, len * 0.58f + flicker * 0.4f, 0.26f, 0.26f, 1.1f * flicker, 0.18f, 0.78f, 1.0f, 1.0f, 0f)
            drawVehiclePart(v, 0.35f, 0.35f, len * 0.58f + flicker * 0.4f, 0.26f, 0.26f, 1.1f * flicker, 0.18f, 0.78f, 1.0f, 1.0f, 0f)
        }
    }

    private fun drawVehiclePart(
        v: VehicleEntity,
        lx: Float, ly: Float, lz: Float,
        sx: Float, sy: Float, sz: Float,
        r: Float, g: Float, b: Float,
        emissive: Float,
        specular: Float
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, v.x, v.y, v.z)
        Matrix.rotateM(modelMatrix, 0, -v.yawDeg, 0f, 1f, 0f)
        Matrix.rotateM(modelMatrix, 0, v.pitchDeg, 1f, 0f, 0f)
        Matrix.rotateM(modelMatrix, 0, v.rollDeg, 0f, 0f, 1f)
        Matrix.translateM(modelMatrix, 0, lx, ly, lz)
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
        drawCurrentMesh(cubeVertexCount, r, g, b, 1f, emissive, specular)
    }

    private fun drawHumanoid(
        x: Float, y: Float, z: Float,
        yawDeg: Float, walkPhase: Float,
        shirtR: Float, shirtG: Float, shirtB: Float,
        pantsR: Float, pantsG: Float, pantsB: Float,
        skinR: Float, skinG: Float, skinB: Float,
        scale: Float
    ) {
        val swing = sin(walkPhase) * 28f

        // Ground shadow
        drawBox(x, y + 0.05f, z, 0.9f * scale, 0.03f, 0.9f * scale, 0.04f, 0.05f, 0.07f, 0f, 0f, 0.45f)

        // Left & Right Legs
        drawHumanPart(x, y, z, yawDeg, -0.17f * scale, 0.42f * scale, 0f, swing, 0.22f * scale, 0.82f * scale, 0.24f * scale, pantsR, pantsG, pantsB)
        drawHumanPart(x, y, z, yawDeg, 0.17f * scale, 0.42f * scale, 0f, -swing, 0.22f * scale, 0.82f * scale, 0.24f * scale, pantsR, pantsG, pantsB)

        // Torso / Jacket
        drawHumanPart(x, y, z, yawDeg, 0f, 1.12f * scale, 0f, 0f, 0.56f * scale, 0.68f * scale, 0.30f * scale, shirtR, shirtG, shirtB)

        // Left & Right Arms
        drawHumanPart(x, y, z, yawDeg, -0.40f * scale, 1.10f * scale, 0f, -swing * 0.85f, 0.18f * scale, 0.62f * scale, 0.20f * scale, shirtR * 0.92f, shirtG * 0.92f, shirtB * 0.92f)
        drawHumanPart(x, y, z, yawDeg, 0.40f * scale, 1.10f * scale, 0f, swing * 0.85f, 0.18f * scale, 0.62f * scale, 0.20f * scale, shirtR * 0.92f, shirtG * 0.92f, shirtB * 0.92f)

        // Head + Dark Hair/Sunglasses Visor
        drawHumanPart(x, y, z, yawDeg, 0f, 1.66f * scale, 0f, 0f, 0.34f * scale, 0.36f * scale, 0.34f * scale, skinR, skinG, skinB)
        drawHumanPart(x, y, z, yawDeg, 0f, 1.78f * scale, 0.02f, 0f, 0.36f * scale, 0.14f * scale, 0.36f * scale, 0.12f, 0.10f, 0.10f)
    }

    private fun drawHumanPart(
        px: Float, py: Float, pz: Float, yawDeg: Float,
        lx: Float, ly: Float, lz: Float, limbPitch: Float,
        sx: Float, sy: Float, sz: Float,
        r: Float, g: Float, b: Float
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, px, py, pz)
        Matrix.rotateM(modelMatrix, 0, -yawDeg, 0f, 1f, 0f)
        Matrix.translateM(modelMatrix, 0, lx, ly, lz)
        if (limbPitch != 0f) {
            Matrix.rotateM(modelMatrix, 0, limbPitch, 1f, 0f, 0f)
        }
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
        drawCurrentMesh(cubeVertexCount, r, g, b, 1f, 0f, 0.12f)
    }

    private fun drawRemotePlayer(rp: RemotePlayerAvatar, isNight: Boolean, t: Float) {
        val (r, g, b) = VehiclePalette.rgbForKey(rp.vehicleColorKey)
        if (rp.inVehicle) {
            val proxy = VehicleEntity(
                id = rp.userId,
                type = rp.vehicleType,
                x = rp.x, y = rp.y, z = rp.z,
                yawDeg = rp.yawDeg,
                r = r, g = g, b = b,
                colorKey = rp.vehicleColorKey
            )
            drawVehicle(proxy, isNight)
        } else {
            drawHumanoid(
                x = rp.x, y = rp.y, z = rp.z,
                yawDeg = rp.yawDeg, walkPhase = t * 4f,
                shirtR = 0.22f, shirtG = 0.85f, shirtB = 0.98f,
                pantsR = 0.14f, pantsG = 0.16f, pantsB = 0.22f,
                skinR = 0.85f, skinG = 0.68f, skinB = 0.54f,
                scale = 1.08f
            )
        }
        // Floating Multiplayer Crew Marker + Voice Pulse Ring when Talking!
        val markerY = rp.y + (if (rp.inVehicle) 2.8f else 2.6f) + sin(t * 4f) * 0.18f
        val pulseScale = if (rp.talking) 1.0f + rp.voiceLevel * 1.4f else 0.7f
        val mr = if (rp.talking) 0.28f else 0.22f
        val mg = if (rp.talking) 0.98f else 0.82f
        val mb = if (rp.talking) 0.56f else 1.0f
        drawRotatedBox(rp.x, markerY, rp.z, 0.8f * pulseScale, 0.8f * pulseScale, 0.8f * pulseScale, 45f, t * 90f, 45f, mr, mg, mb, 1.0f, 0.2f)
    }

    private fun drawBeacon(x: Float, z: Float, r: Float, g: Float, b: Float, t: Float) {
        val gy = LosSantoshMap.sampleGroundHeight(x, z)
        val pulse = 1.0f + 0.2f * sin(t * 5f)
        // Tall translucent glowing mission pillar visible across Los Santosh
        drawBox(x, gy + 45f, z, 2.2f * pulse, 90f, 2.2f * pulse, r, g, b, emissive = 1.0f, specular = 0f, alpha = 0.32f)
        // Rotating checkpoint ring at ground level
        drawRotatedBox(x, gy + 1.5f, z, 7.5f * pulse, 0.8f, 7.5f * pulse, 0f, t * 70f, 0f, r, g, b, emissive = 1.0f, specular = 0f, alpha = 0.65f)
    }

    private fun drawRainParticles(t: Float) {
        for (i in 0 until 24) {
            val angle = i * 2.4f
            val radius = 5f + (i % 6) * 4.5f
            val rx = simulation.playerX + cos(angle) * radius
            val rz = simulation.playerZ + sin(angle) * radius
            val ry = ((18f - ((t * 28f + i * 3.1f) % 18f)) + simulation.playerY)
            drawBox(rx, ry, rz, 0.06f, 1.6f, 0.06f, 0.72f, 0.84f, 0.98f, emissive = 0.6f, specular = 0f, alpha = 0.48f)
        }
    }

    private fun drawBox(
        x: Float, y: Float, z: Float,
        sx: Float, sy: Float, sz: Float,
        r: Float, g: Float, b: Float,
        emissive: Float, specular: Float,
        alpha: Float = 1f
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
        drawCurrentMesh(cubeVertexCount, r, g, b, alpha, emissive, specular)
    }

    private fun drawRotatedBox(
        x: Float, y: Float, z: Float,
        sx: Float, sy: Float, sz: Float,
        rx: Float, ry: Float, rz: Float,
        r: Float, g: Float, b: Float,
        emissive: Float, specular: Float,
        alpha: Float = 1f
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        if (ry != 0f) Matrix.rotateM(modelMatrix, 0, ry, 0f, 1f, 0f)
        if (rx != 0f) Matrix.rotateM(modelMatrix, 0, rx, 1f, 0f, 0f)
        if (rz != 0f) Matrix.rotateM(modelMatrix, 0, rz, 0f, 0f, 1f)
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
        drawCurrentMesh(cubeVertexCount, r, g, b, alpha, emissive, specular)
    }

    private fun drawCurrentMesh(
        vertexCount: Int,
        r: Float, g: Float, b: Float, a: Float,
        emissive: Float, specular: Float
    ) {
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        GLES20.glUniformMatrix4fv(mvpHandle, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(modelHandle, 1, false, modelMatrix, 0)
        GLES20.glUniform4f(colorHandle, r, g, b, a)
        GLES20.glUniform1f(emissiveHandle, emissive)
        GLES20.glUniform1f(specularHandle, specular)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, vertexCount)
    }

    private fun bindGeometry(buffer: FloatBuffer) {
        val stride = 6 * 4
        buffer.position(0)
        GLES20.glEnableVertexAttribArray(posHandle)
        GLES20.glVertexAttribPointer(posHandle, 3, GLES20.GL_FLOAT, false, stride, buffer)

        buffer.position(3)
        GLES20.glEnableVertexAttribArray(normHandle)
        GLES20.glVertexAttribPointer(normHandle, 3, GLES20.GL_FLOAT, false, stride, buffer)
    }

    private fun toFloatBuffer(array: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(array.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(array)
                position(0)
            }

    private fun buildShaderProgram(vertexSrc: String, fragmentSrc: String): Int {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, vertexSrc)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentSrc)
        val prog = GLES20.glCreateProgram()
        GLES20.glAttachShader(prog, vs)
        GLES20.glAttachShader(prog, fs)
        GLES20.glLinkProgram(prog)
        return prog
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, src)
        GLES20.glCompileShader(shader)
        return shader
    }

    private fun createUnitCubeWithNormals(): FloatArray {
        val h = 0.5f
        return floatArrayOf(
            // Front (+Z)
            -h, -h,  h, 0f, 0f, 1f,   h, -h,  h, 0f, 0f, 1f,   h,  h,  h, 0f, 0f, 1f,
            -h, -h,  h, 0f, 0f, 1f,   h,  h,  h, 0f, 0f, 1f,  -h,  h,  h, 0f, 0f, 1f,
            // Back (-Z)
             h, -h, -h, 0f, 0f,-1f,  -h, -h, -h, 0f, 0f,-1f,  -h,  h, -h, 0f, 0f,-1f,
             h, -h, -h, 0f, 0f,-1f,  -h,  h, -h, 0f, 0f,-1f,   h,  h, -h, 0f, 0f,-1f,
            // Top (+Y)
            -h,  h,  h, 0f, 1f, 0f,   h,  h,  h, 0f, 1f, 0f,   h,  h, -h, 0f, 1f, 0f,
            -h,  h,  h, 0f, 1f, 0f,   h,  h, -h, 0f, 1f, 0f,  -h,  h, -h, 0f, 1f, 0f,
            // Bottom (-Y)
            -h, -h, -h, 0f,-1f, 0f,   h, -h, -h, 0f,-1f, 0f,   h, -h,  h, 0f,-1f, 0f,
            -h, -h, -h, 0f,-1f, 0f,   h, -h,  h, 0f,-1f, 0f,  -h, -h,  h, 0f,-1f, 0f,
            // Right (+X)
             h, -h,  h, 1f, 0f, 0f,   h, -h, -h, 1f, 0f, 0f,   h,  h, -h, 1f, 0f, 0f,
             h, -h,  h, 1f, 0f, 0f,   h,  h, -h, 1f, 0f, 0f,   h,  h,  h, 1f, 0f, 0f,
            // Left (-X)
            -h, -h, -h,-1f, 0f, 0f,  -h, -h,  h,-1f, 0f, 0f,  -h,  h,  h,-1f, 0f, 0f,
            -h, -h, -h,-1f, 0f, 0f,  -h,  h,  h,-1f, 0f, 0f,  -h,  h, -h,-1f, 0f, 0f
        )
    }

    private fun createUnitRampWithNormals(): FloatArray {
        // Wedge rising from z=+0.5 (y=0) up to z=-0.5 (y=1)
        val hw = 0.5f
        val hl = 0.5f
        return floatArrayOf(
            // Sloped top face
            -hw, 0f,  hl, 0f, 0.707f, 0.707f,   hw, 0f,  hl, 0f, 0.707f, 0.707f,   hw, 1f, -hl, 0f, 0.707f, 0.707f,
            -hw, 0f,  hl, 0f, 0.707f, 0.707f,   hw, 1f, -hl, 0f, 0.707f, 0.707f,  -hw, 1f, -hl, 0f, 0.707f, 0.707f,
            // Back vertical face (-Z)
            -hw, 0f, -hl, 0f, 0f, -1f,          hw, 0f, -hl, 0f, 0f, -1f,          hw, 1f, -hl, 0f, 0f, -1f,
            -hw, 0f, -hl, 0f, 0f, -1f,          hw, 1f, -hl, 0f, 0f, -1f,         -hw, 1f, -hl, 0f, 0f, -1f,
            // Left triangle
            -hw, 0f, -hl,-1f, 0f,  0f,         -hw, 0f,  hl,-1f, 0f,  0f,         -hw, 1f, -hl,-1f, 0f,  0f,
            // Right triangle
             hw, 0f,  hl, 1f, 0f,  0f,          hw, 0f, -hl, 1f, 0f,  0f,          hw, 1f, -hl, 1f, 0f,  0f
        )
    }

    companion object {
        private const val VERTEX_SHADER = """
            uniform mat4 uMVP;
            uniform mat4 uModel;
            attribute vec3 aPos;
            attribute vec3 aNormal;
            varying vec3 vNormal;
            varying vec3 vWorldPos;
            void main() {
                vec4 worldPos = uModel * vec4(aPos, 1.0);
                vWorldPos = worldPos.xyz;
                vNormal = normalize(mat3(uModel) * aNormal);
                gl_Position = uMVP * vec4(aPos, 1.0);
            }
        """

        private const val FRAGMENT_SHADER = """
            precision mediump float;
            uniform vec4 uColor;
            uniform vec3 uLightDir;
            uniform vec3 uFogColor;
            uniform vec3 uCamPos;
            uniform float uEmissive;
            uniform float uSpecular;
            varying vec3 vNormal;
            varying vec3 vWorldPos;
            void main() {
                vec3 N = normalize(vNormal);
                vec3 L = normalize(uLightDir);
                vec3 V = normalize(uCamPos - vWorldPos);
                vec3 H = normalize(L + V);

                float diff = max(dot(N, L), 0.0);
                float hemi = 0.5 + 0.5 * N.y;
                vec3 ambient = mix(vec3(0.22, 0.22, 0.28), vec3(0.55, 0.52, 0.62), hemi);
                float spec = pow(max(dot(N, H), 0.0), 28.0) * uSpecular;

                vec3 lit = uColor.rgb * (ambient + diff * 0.85) + vec3(1.0, 0.95, 0.85) * spec;
                vec3 finalRgb = mix(lit, uColor.rgb * 1.15, clamp(uEmissive, 0.0, 1.0));

                float dist = length(uCamPos - vWorldPos);
                float fogFactor = clamp((dist - 140.0) / 360.0, 0.0, 0.88);
                vec3 fogged = mix(finalRgb, uFogColor, fogFactor);
                gl_FragColor = vec4(fogged, uColor.a);
            }
        """
    }
}
