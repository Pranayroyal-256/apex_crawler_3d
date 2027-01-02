package com.apexcrawler.expedition3d.game

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.os.SystemClock
import com.apexcrawler.expedition3d.audio.EngineAudio
import com.apexcrawler.expedition3d.engine.Mat4
import com.apexcrawler.expedition3d.engine.MeshBuilder
import com.apexcrawler.expedition3d.engine.ParticleSystem
import com.apexcrawler.expedition3d.engine.ShaderProgram
import com.apexcrawler.expedition3d.engine.Shaders
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin
import kotlin.random.Random

interface GameCallbacks {
    fun onHudUpdate(snapshot: HudSnapshot)
    fun onBiomeTransition(biome: BiomeDef)
    fun onPopup(text: String, colorHex: Int)
    fun onFail(type: FailType, distKm: Float, timeSec: Float, biomeName: String, isNewBest: Boolean)
    fun onHaptic(strength: Int) // 1=light, 2=medium, 3=heavy
}

class GameEngine(
    private val audio: EngineAudio,
    private val callbacks: GameCallbacks
) : GLSurfaceView.Renderer {

    // ----- Thread-safe input & config state -----
    @Volatile var inputGas = false
    @Volatile var inputBrake = false
    @Volatile var inputLeft = false
    @Volatile var inputRight = false
    @Volatile var inputNos = false

    @Volatile var mode = GameMode.GARAGE
    @Volatile var camMode = 0 // 0=CHASE, 1=HOOD, 2=ORBIT
    @Volatile var paused = false
    @Volatile var graphicsQuality = 2 // 0=Balanced, 1=High, 2=Ultra
    @Volatile var userShadowsEnabled = true
    @Volatile var bestDistKm = 0f

    @Volatile private var pendingRebuildVehicle = true
    @Volatile private var pendingResetExpedition = false
    @Volatile var config = VehicleConfig()

    // Touch drag-to-orbit angle in garage (or orbit camera)
    @Volatile var garageYaw = 0.68f
    @Volatile var garagePitch = 0.34f
    @Volatile var garageUserInteractedTime = 0L

    // ----- GL Resources -----
    private lateinit var pbrShader: ShaderProgram
    private lateinit var shadowShader: ShaderProgram
    private lateinit var skyShader: ShaderProgram
    private lateinit var particleShader: ShaderProgram
    private lateinit var fxShader: ShaderProgram

    private val particles = ParticleSystem(950)
    private val chunks = ChunkManager()
    private var vehicleMeshes: VehicleMeshes? = null

    // Shadow map FBO (2048x2048 depth texture)
    private val shadowSize = 2048
    private var shadowFbo = 0
    private var shadowTex = 0
    private var shadowsAvailable = false

    // Dynamic FX geometry buffer (fuel vertical beacon beams)
    private var fxVao = 0
    private var fxVbo = 0
    private val fxMaxVerts = 256
    private val fxData = FloatArray(fxMaxVerts * 7) // pos(3) + rgba(4)
    private val fxBuf: FloatBuffer = ByteBuffer.allocateDirect(fxData.size * 4)
        .order(ByteOrder.nativeOrder()).asFloatBuffer()

    // Screen size
    private var viewW = 1280
    private var viewH = 720
    private var aspect = 16f / 9f

    // Matrices (zero allocation per frame)
    private val matProj = Mat4.identity()
    private val matView = Mat4.identity()
    private val matViewProj = Mat4.identity()
    private val matViewNoTrans = Mat4.identity()
    private val matViewProjNoTrans = Mat4.identity()
    private val matModel = Mat4.identity()
    private val matMVP = Mat4.identity()
    private val matNormal = FloatArray(9)
    private val matLightProj = Mat4.identity()
    private val matLightView = Mat4.identity()
    private val matLightVP = Mat4.identity()
    private val matLightMVP = Mat4.identity()
    private val matWheel = Mat4.identity()
    private val matTmp = Mat4.identity()

    // Camera smoothed position
    private var camX = 0f; private var camY = 5f; private var camZ = -10f
    private var camShake = 0f

    // ----- Simulation State -----
    private var vehX = 0f; private var vehY = 0f; private var vehZ = 0f
    private var vehSpeed = 0f
    private var vehVy = 0f
    private var vehHeading = 0f
    private var vehPitch = 0f
    private var vehRoll = 0f
    private var vehSteer = 0f
    private var vehWheelSpin = 0f
    private var vehFuel = 160f
    private var vehFuelMax = 160f
    private var vehNos = 100f
    private var vehTimer = 0f
    private var vehRunning = false
    private var vehFalling = false
    private var vehFallSide = 1f
    private var vehHasStarted = false
    private var currentBiomeIdx = 0
    private var edgeState = 0
    private var lastBumpSoundTime = 0L

    // Per-wheel independent suspension vertical offsets
    private val wheelSuspY = FloatArray(4)

    // Smoothly interpolated atmosphere colors (linear RGB-ish)
    private var curSkyZen = floatArrayOf(0.10f, 0.24f, 0.43f)
    private var curSkyHor = floatArrayOf(0.54f, 0.71f, 0.85f)
    private var curFog = floatArrayOf(0.48f, 0.64f, 0.78f)
    private var curSunCol = floatArrayOf(1.0f, 0.95f, 0.86f)
    private var curSunDir = floatArrayOf(0.55f, 0.62f, 0.56f)
    private var curSunInt = 2.8f
    private var curHemiSky = floatArrayOf(0.66f, 0.81f, 1.0f)
    private var curHemiGnd = floatArrayOf(0.29f, 0.31f, 0.30f)
    private var curFogDensity = 0.0052f
    private var curBiomeMat = 0f

    private var lastFrameNs = 0L
    private var elapsedSec = 0f
    private var hudAccum = 0f
    private var emitAccum = 0f
    private var ambientAccum = 0f
    private var aliveParticles = 0

    // Public control methods called from UI thread
    fun applyConfig(newCfg: VehicleConfig) {
        config = newCfg.copyCfg()
        pendingRebuildVehicle = true
        val eng = config.engineDef()
        audio.setEngineProfile(eng.pitchBase, eng.grit)
    }

    fun requestResetExpedition() {
        pendingResetExpedition = true
    }

    fun isRunActive(): Boolean = vehHasStarted && vehRunning

    fun orbitDrag(dx: Float, dy: Float) {
        garageYaw -= dx * 0.0065f
        garagePitch = clampF(garagePitch + dy * 0.0045f, 0.14f, 0.72f)
        garageUserInteractedTime = SystemClock.uptimeMillis()
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)
        GLES30.glClearColor(0.05f, 0.08f, 0.13f, 1f)

        pbrShader = ShaderProgram(Shaders.PBR_VERT, Shaders.PBR_FRAG, "PBR")
        shadowShader = ShaderProgram(Shaders.SHADOW_VERT, Shaders.SHADOW_FRAG, "Shadow")
        skyShader = ShaderProgram(Shaders.SKY_VERT, Shaders.SKY_FRAG, "Sky")
        particleShader = ShaderProgram(Shaders.PARTICLE_VERT, Shaders.PARTICLE_FRAG, "Particles")
        fxShader = ShaderProgram(Shaders.FX_VERT, Shaders.FX_FRAG, "FX")

        initShadowFbo()
        initFxBuffer()
        particles.initGL()
        chunks.initStaticMeshes()

        // Rebuild meshes on fresh GL context
        vehicleMeshes = VehicleBuilder.build(this.config)
        pendingRebuildVehicle = false

        val eng = this.config.engineDef()
        audio.setEngineProfile(eng.pitchBase, eng.grit)

        // Snap atmosphere to starting biome
        applyBiomeImmediate(BIOMES[0])
        vehX = WorldGenerator.getRoadCenterX(0f)
        vehZ = 0f
        vehY = WorldGenerator.getRoadHeight(0f, 0f)
        vehHeading = atan2(WorldGenerator.getRoadCenterX(2.5f) - vehX, 2.5f)
        chunks.update(0f)

        lastFrameNs = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewW = width.coerceAtLeast(1)
        viewH = height.coerceAtLeast(1)
        aspect = viewW.toFloat() / viewH.toFloat()
        GLES30.glViewport(0, 0, viewW, viewH)
    }

    private fun initShadowFbo() {
        try {
            val fbos = IntArray(1)
            val texs = IntArray(1)
            GLES30.glGenFramebuffers(1, fbos, 0)
            GLES30.glGenTextures(1, texs, 0)
            shadowFbo = fbos[0]
            shadowTex = texs[0]

            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadowTex)
            GLES30.glTexImage2D(
                GLES30.GL_TEXTURE_2D, 0, GLES30.GL_DEPTH_COMPONENT24,
                shadowSize, shadowSize, 0,
                GLES30.GL_DEPTH_COMPONENT, GLES30.GL_UNSIGNED_INT, null
            )
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, shadowFbo)
            GLES30.glFramebufferTexture2D(
                GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT,
                GLES30.GL_TEXTURE_2D, shadowTex, 0
            )
            GLES30.glDrawBuffers(1, intArrayOf(GLES30.GL_NONE), 0)
            GLES30.glReadBuffer(GLES30.GL_NONE)

            val complete = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) == GLES30.GL_FRAMEBUFFER_COMPLETE
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            shadowsAvailable = complete
        } catch (_: Throwable) {
            shadowsAvailable = false
        }
    }

    private fun initFxBuffer() {
        val vaos = IntArray(1)
        val vbos = IntArray(1)
        GLES30.glGenVertexArrays(1, vaos, 0)
        GLES30.glGenBuffers(1, vbos, 0)
        fxVao = vaos[0]; fxVbo = vbos[0]
        GLES30.glBindVertexArray(fxVao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, fxVbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, fxData.size * 4, null, GLES30.GL_DYNAMIC_DRAW)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 28, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 4, GLES30.GL_FLOAT, false, 28, 12)
        GLES30.glBindVertexArray(0)
    }

    private fun applyBiomeImmediate(b: BiomeDef) {
        curSkyZen[0] = intToR(b.skyZenith); curSkyZen[1] = intToG(b.skyZenith); curSkyZen[2] = intToB(b.skyZenith)
        curSkyHor[0] = intToR(b.skyHorizon); curSkyHor[1] = intToG(b.skyHorizon); curSkyHor[2] = intToB(b.skyHorizon)
        curFog[0] = intToR(b.fogColor); curFog[1] = intToG(b.fogColor); curFog[2] = intToB(b.fogColor)
        curSunCol[0] = intToR(b.sunColor); curSunCol[1] = intToG(b.sunColor); curSunCol[2] = intToB(b.sunColor)
        val nSun = Mat4.vecNormalize(b.sunDirX, b.sunDirY, b.sunDirZ)
        curSunDir[0] = nSun[0]; curSunDir[1] = nSun[1]; curSunDir[2] = nSun[2]
        curSunInt = b.sunIntensity
        curHemiSky[0] = intToR(b.hemiSky); curHemiSky[1] = intToG(b.hemiSky); curHemiSky[2] = intToB(b.hemiSky)
        curHemiGnd[0] = intToR(b.hemiGround); curHemiGnd[1] = intToG(b.hemiGround); curHemiGnd[2] = intToB(b.hemiGround)
        curFogDensity = b.fogDensity
        curBiomeMat = b.matType
    }

    private fun lerpColorTo(cur: FloatArray, targetHex: Int, t: Float) {
        cur[0] = lerpF(cur[0], intToR(targetHex), t)
        cur[1] = lerpF(cur[1], intToG(targetHex), t)
        cur[2] = lerpF(cur[2], intToB(targetHex), t)
    }

    private fun doResetExpedition() {
        chunks.clear()
        chunks.update(0f)
        particles.clear()
        vehicleMeshes?.destroy()
        vehicleMeshes = VehicleBuilder.build(config)
        pendingRebuildVehicle = false

        val tank = config.fuelTankDef()
        val eng = config.engineDef()
        audio.setEngineProfile(eng.pitchBase, eng.grit)

        vehX = WorldGenerator.getRoadCenterX(0f)
        vehZ = 0f
        vehY = WorldGenerator.getRoadHeight(0f, 0f)
        vehSpeed = 0f
        vehVy = 0f
        vehHeading = atan2(WorldGenerator.getRoadCenterX(2.5f) - vehX, 2.5f)
        vehPitch = 0f; vehRoll = 0f; vehSteer = 0f
        for (i in 0..3) wheelSuspY[i] = 0f
        vehFuelMax = tank.cap
        vehFuel = tank.cap
        vehNos = 100f
        vehTimer = 0f
        vehFalling = false
        vehRunning = true
        vehHasStarted = true
        paused = false
        currentBiomeIdx = 0
        edgeState = 0
        camShake = 0f
        applyBiomeImmediate(BIOMES[0])

        val fwdX = sin(vehHeading); val fwdZ = cos(vehHeading)
        camX = vehX - fwdX * 10.6f
        camY = vehY + 4.9f
        camZ = vehZ - fwdZ * 10.6f
        mode = GameMode.DRIVE
        pushHud()
    }

    override fun onDrawFrame(gl: GL10?) {
        val nowNs = System.nanoTime()
        val dt = ((nowNs - lastFrameNs) * 1e-9f).coerceIn(0.001f, 0.05f)
        lastFrameNs = nowNs
        elapsedSec += dt

        if (pendingResetExpedition) {
            pendingResetExpedition = false
            doResetExpedition()
        } else if (pendingRebuildVehicle) {
            pendingRebuildVehicle = false
            vehicleMeshes?.destroy()
            vehicleMeshes = VehicleBuilder.build(config)
        }

        val currentMode = mode
        val isPaused = paused && currentMode == GameMode.DRIVE
        if (currentMode == GameMode.DRIVE) {
            if (!isPaused) {
                stepPhysics(dt)
                updateCameraDrive(dt)
            } else {
                audio.updateState(false, 0f, false, false, 0f, false)
            }
        } else {
            // Garage showroom rotation + gentle auto-spin after user finishes dragging
            val idle = SystemClock.uptimeMillis() - garageUserInteractedTime > 2600L
            if (idle) garageYaw += dt * 0.38f
            val gx = WorldGenerator.getRoadCenterX(0f)
            val gy = WorldGenerator.getRoadHeight(0f, 0f)
            vehX = gx; vehY = gy; vehZ = 0f
            vehPitch = 0f; vehRoll = 0f; vehHeading = 0f; vehSteer = 0f
            for (i in 0..3) wheelSuspY[i] = 0f
            audio.updateState(active = false, rpm = 0f, gas = false, nos = false, spd = 0f, mud = false)
            updateCameraGarage()
        }

        // Ambient atmosphere particles (snow on Everest, embers on Volcano, dust in Canyon)
        if (!isPaused) {
            emitAmbientAtmosphere(dt)
            aliveParticles = particles.update(dt)
        }

        // Update sun & shadow camera around vehicle
        val focusX = vehX
        val focusY = vehY + 1.0f
        val focusZ = vehZ + (if (currentMode == GameMode.DRIVE) 6f else 0f)
        val lightDist = 52f
        val lx = focusX + curSunDir[0] * lightDist
        val ly = focusY + curSunDir[1] * lightDist
        val lz = focusZ + curSunDir[2] * lightDist
        val box = if (currentMode == GameMode.DRIVE) 34f else 12f
        Mat4.ortho(matLightProj, -box, box, -box, box, 4f, 125f)
        Mat4.lookAt(matLightView, lx, ly, lz, focusX, focusY, focusZ)
        Mat4.multiply(matLightVP, matLightProj, matLightView)

        // ---- PASS 1: DYNAMIC 2048x2048 SHADOW DEPTH MAP ----
        if (shadowsAvailable && userShadowsEnabled) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, shadowFbo)
            GLES30.glViewport(0, 0, shadowSize, shadowSize)
            GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT)
            GLES30.glCullFace(GLES30.GL_FRONT) // reduces shadow acne on terrain!
            renderShadowPass(currentMode)
            GLES30.glCullFace(GLES30.GL_BACK)
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        }

        // ---- PASS 2: MAIN HDR -> ACES TONEMAPPED SCENE ----
        GLES30.glViewport(0, 0, viewW, viewH)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        val nosFovKick = if (currentMode == GameMode.DRIVE && isNosActiveNow()) 7.5f else 0f
        val baseFov = if (currentMode == GameMode.GARAGE) 44f else if (camMode == 1) 66f else 57f + (abs(vehSpeed) / 40f) * 8f + nosFovKick
        Mat4.perspective(matProj, baseFov, aspect, 0.25f, 440f)
        Mat4.multiply(matViewProj, matProj, matView)

        // Remove translation from view for sky dome
        System.arraycopy(matView, 0, matViewNoTrans, 0, 16)
        matViewNoTrans[12] = 0f; matViewNoTrans[13] = 0f; matViewNoTrans[14] = 0f
        Mat4.multiply(matViewProjNoTrans, matProj, matViewNoTrans)

        // 2a. Procedural Sky Dome (always behind everything)
        renderSkyDome()

        // 2b. PBR World + Mountains + Terrain + Props + Pickups + Vehicle
        renderMainPbrPass(currentMode)

        // 2c. Additive FX (fuel beacon beams + volumetric headlight cones + NOS flames)
        renderAdditiveFx(currentMode)

        // 2d. GPU Billboard Particles (dust, mud, snow, exhaust, NOS plasma, sparkles)
        val pixelScale = viewH * 0.85f
        particles.render(particleShader, matViewProj, pixelScale, aliveParticles)

        // Throttled HUD updates to main UI thread (~20 Hz)
        if (currentMode == GameMode.DRIVE && !isPaused) {
            hudAccum += dt
            if (hudAccum >= 0.05f) {
                hudAccum = 0f
                pushHud()
            }
        }
    }

    private fun isNosActiveNow(): Boolean =
        vehRunning && !vehFalling && inputNos && config.nos && vehNos > 0.5f && inputGas

    private fun stepPhysics(dt: Float) {
        if (!vehRunning) {
            audio.updateState(false, 0f, false, false, 0f, false)
            return
        }
        vehTimer += dt

        // Dramatic tumbling cliff fall
        if (vehFalling) {
            vehVy -= 26f * dt
            vehY += vehVy * dt
            vehX += vehFallSide * 4.4f * dt
            vehZ += vehSpeed * 0.45f * dt
            vehRoll += vehFallSide * 3.5f * dt
            vehPitch += 1.7f * dt
            camShake = 0.2f
            audio.updateState(false, 0f, false, false, 0f, false)
            if (vehY < WorldGenerator.getRoadHeight(vehZ, 0f) - 24f) {
                triggerFail(FailType.CLIFF)
            }
            return
        }

        val eng = config.engineDef()
        val drv = config.drivetrainDef()
        val tire = config.tireDef()
        val susp = config.suspensionDef()

        val surf = WorldGenerator.getSurfaceInfo(vehX, vehZ)
        val effGrip = tire.grip * drv.gripMult * (if (surf.isMud) tire.mudGrip else surf.grip)

        // Smooth responsive steering
        val targetSteer = (if (inputLeft) 1f else 0f) - (if (inputRight) 1f else 0f)
        vehSteer += (targetSteer * 0.56f - vehSteer) * min(1f, dt * 8.5f)
        val steerFactor = min(1f, abs(vehSpeed) / 4.2f) * (if (vehSpeed >= -0.2f) 1f else -1f)
        vehHeading += vehSteer * steerFactor * 1.48f * dt

        // Throttle / Brake / NOS
        val isNos = isNosActiveNow()
        var accel = 0f
        if (inputGas) accel += eng.power * 0.46f * effGrip
        if (inputBrake) accel -= if (vehSpeed > 1.2f) 24f else 13f
        if (isNos) {
            accel += 16.5f
            vehNos = (vehNos - 24f * dt).coerceAtLeast(0f)
            camShake = max(camShake, 0.08f)
        } else {
            vehNos = (vehNos + 5.2f * dt).coerceAtMost(100f)
        }

        // Slope gravity
        val fwdX = sin(vehHeading); val fwdZ = cos(vehHeading)
        val hAhead = WorldGenerator.getRoadHeight(vehZ + fwdZ * 1.8f, (vehX + fwdX * 1.8f) - WorldGenerator.getRoadCenterX(vehZ + fwdZ * 1.8f))
        val hBehind = WorldGenerator.getRoadHeight(vehZ - fwdZ * 1.8f, (vehX - fwdX * 1.8f) - WorldGenerator.getRoadCenterX(vehZ - fwdZ * 1.8f))
        val slope = atan2(hAhead - hBehind, 3.6f)
        val gravityPull = sin(slope) * 9.5f * (1f / drv.climbBonus)

        vehSpeed += (accel - gravityPull) * dt
        val drag = 0.40f + surf.drag * 1.4f
        vehSpeed *= max(0f, 1f - drag * dt)
        val maxSpd = eng.topSpeed * (if (isNos) 1.36f else 1.0f)
        vehSpeed = clampF(vehSpeed, -9f, maxSpd)

        // Move XZ
        vehX += fwdX * vehSpeed * dt
        vehZ = (vehZ + fwdZ * vehSpeed * dt).coerceAtLeast(0f)

        // Update streaming terrain
        chunks.update(vehZ)

        // Seamless biome transition check & smooth atmosphere lerp
        val biome = WorldGenerator.getBiomeAtZ(vehZ)
        val bIdx = biome.index - 1
        if (bIdx != currentBiomeIdx) {
            currentBiomeIdx = bIdx
            audio.playBiomeTransition()
            callbacks.onHaptic(2)
            callbacks.onBiomeTransition(biome)
        }
        val atmoLerp = min(1f, dt * 1.25f)
        lerpColorTo(curSkyZen, biome.skyZenith, atmoLerp)
        lerpColorTo(curSkyHor, biome.skyHorizon, atmoLerp)
        lerpColorTo(curFog, biome.fogColor, atmoLerp)
        lerpColorTo(curSunCol, biome.sunColor, atmoLerp)
        val nSun = Mat4.vecNormalize(biome.sunDirX, biome.sunDirY, biome.sunDirZ)
        curSunDir[0] = lerpF(curSunDir[0], nSun[0], atmoLerp)
        curSunDir[1] = lerpF(curSunDir[1], nSun[1], atmoLerp)
        curSunDir[2] = lerpF(curSunDir[2], nSun[2], atmoLerp)
        curSunInt = lerpF(curSunInt, biome.sunIntensity, atmoLerp)
        lerpColorTo(curHemiSky, biome.hemiSky, atmoLerp)
        lerpColorTo(curHemiGnd, biome.hemiGround, atmoLerp)
        curFogDensity = lerpF(curFogDensity, biome.fogDensity, atmoLerp)
        curBiomeMat = biome.matType

        // Cliff edge fall check
        val roadCx = WorldGenerator.getRoadCenterX(vehZ)
        val roadHalf = WorldGenerator.getRoadWidthAtZ(vehZ) * 0.5f
        val offsetX = vehX - roadCx
        val absOff = abs(offsetX)
        if (absOff > roadHalf + 0.35f) {
            vehFalling = true
            vehFallSide = sign(offsetX).let { if (it == 0f) 1f else it }
            vehVy = -1.5f
            edgeState = 2
            audio.playCliffFall()
            callbacks.onHaptic(3)
            callbacks.onPopup("OVER THE EDGE!", 0xEF4444)
            return
        } else {
            edgeState = if (absOff > roadHalf - 1.35f) 1 else 0
        }

        // Boulder collisions & glowing petrol pickup collection
        val curChunkId = floor(vehZ / ChunkManager.CHUNK_LEN).toInt()
        for (id in (curChunkId - 1)..(curChunkId + 1)) {
            val ch = chunks.activeChunks[id] ?: continue
            for (b in ch.boulders) {
                val dx = vehX - b.x
                val dz = vehZ - b.z
                val dist = hypot(dx, dz)
                if (dist < b.r + 1.12f && dist > 0.01f) {
                    val push = b.r + 1.12f - dist
                    vehX += (dx / dist) * push * 0.65f
                    vehZ += (dz / dist) * push * 0.65f
                    if (abs(vehSpeed) > 3f) {
                        val now = SystemClock.uptimeMillis()
                        if (now - lastBumpSoundTime > 260L) {
                            lastBumpSoundTime = now
                            audio.playBump()
                            callbacks.onHaptic(2)
                            camShake = max(camShake, 0.24f)
                        }
                    }
                    vehSpeed *= 0.72f
                }
            }
            val fp = ch.fuelPickup
            if (fp != null && !fp.collected) {
                if (hypot(vehX - fp.x, vehZ - fp.z) < 2.95f) {
                    fp.collected = true
                    val gain = vehFuelMax * 0.42f
                    vehFuel = (vehFuel + gain).coerceAtMost(vehFuelMax)
                    particles.emitFuelBurst(fp.x, fp.y, fp.z)
                    audio.playFuelPickup()
                    callbacks.onHaptic(1)
                    callbacks.onPopup("+${gain.toInt()}L PETROL", 0xFBBF24)
                }
            }
        }

        // 4-corner wheel terrain sampling + independent suspension articulation!
        val rX = cos(vehHeading); val rZ = -sin(vehHeading)
        val vm = vehicleMeshes
        val wxOff = vm?.wheelOffsetX ?: 1.1f
        val wzOff = vm?.wheelOffsetZ ?: 1.4f
        val hCenter = WorldGenerator.getRoadHeight(vehZ, vehX - roadCx)
        val hFL = WorldGenerator.getRoadHeight(vehZ + fwdZ * wzOff - rZ * wxOff, (vehX + fwdX * wzOff - rX * wxOff) - WorldGenerator.getRoadCenterX(vehZ + fwdZ * wzOff - rZ * wxOff))
        val hFR = WorldGenerator.getRoadHeight(vehZ + fwdZ * wzOff + rZ * wxOff, (vehX + fwdX * wzOff + rX * wxOff) - WorldGenerator.getRoadCenterX(vehZ + fwdZ * wzOff + rZ * wxOff))
        val hRL = WorldGenerator.getRoadHeight(vehZ - fwdZ * wzOff - rZ * wxOff, (vehX - fwdX * wzOff - rX * wxOff) - WorldGenerator.getRoadCenterX(vehZ - fwdZ * wzOff - rZ * wxOff))
        val hRR = WorldGenerator.getRoadHeight(vehZ - fwdZ * wzOff + rZ * wxOff, (vehX - fwdX * wzOff + rX * wxOff) - WorldGenerator.getRoadCenterX(vehZ - fwdZ * wzOff + rZ * wxOff))

        val hLeft = (hFL + hRL) * 0.5f
        val hRight = (hFR + hRR) * 0.5f
        val dampFactor = 6.5f + config.damping * 8f
        vehY += (hCenter - vehY) * min(1f, dt * 18f)
        val tgtPitch = clampF(-slope, -0.68f, 0.68f) + (if (inputGas && vehSpeed < 18f) -0.045f else 0f) + (if (inputBrake && vehSpeed > 2f) 0.055f else 0f)
        val tgtRoll = clampF(atan2(hLeft - hRight, wxOff * 2f) / susp.stab, -0.52f, 0.52f) + vehSteer * (vehSpeed / 36f) * 0.055f
        vehPitch += (tgtPitch - vehPitch) * min(1f, dt * dampFactor)
        vehRoll += (tgtRoll - vehRoll) * min(1f, dt * dampFactor)

        val corners = floatArrayOf(hFL, hFR, hRL, hRR)
        for (i in 0..3) {
            val rel = clampF(corners[i] - hCenter, -0.28f, 0.28f)
            wheelSuspY[i] += (rel - wheelSuspY[i]) * min(1f, dt * 20f)
        }

        // Fuel consumption
        val drainRate = (0.30f + (if (inputGas) 1.55f else 0f) + (if (isNos) 1.45f else 0f) + max(0f, slope) * 1.5f) * eng.burn
        vehFuel = (vehFuel - drainRate * dt).coerceAtLeast(0f)
        if (vehFuel <= 0f) {
            triggerFail(FailType.FUEL)
            return
        }

        // Wheel spin animation
        vehWheelSpin += (vehSpeed / max(0.3f, tire.radius)) * dt

        // Update best distance
        val distKm = vehZ / KM_SCALE_Z
        if (distKm > bestDistKm) bestDistKm = distKm

        // Audio sync
        val rpmNorm = min(1f, abs(vehSpeed) / maxSpd) + if (inputGas) 0.14f else 0f
        audio.updateState(true, rpmNorm, inputGas, isNos, min(1f, abs(vehSpeed) / 30f), surf.isMud)

        // Emit tire rooster-tails, exhaust smoke & NOS plasma particles!
        emitVehicleParticles(dt, biome, surf.isMud, isNos, fwdX, fwdZ, rX, rZ, wxOff, wzOff)
    }

    private fun emitVehicleParticles(
        dt: Float, biome: BiomeDef, isMud: Boolean, isNos: Boolean,
        fwdX: Float, fwdZ: Float, rX: Float, rZ: Float, wxOff: Float, wzOff: Float
    ) {
        emitAccum += dt
        if (emitAccum < 0.025f) return
        emitAccum = 0f

        val absSpd = abs(vehSpeed)
        if (absSpd > 1.8f || inputGas) {
            // Rear wheel dust / mud splash / snow spray
            val (pr, pg, pb) = when {
                isMud -> Triple(0.26f, 0.18f, 0.11f)
                biome.id == "everest" -> Triple(0.88f, 0.94f, 1.0f)
                biome.id == "canyon" -> Triple(0.76f, 0.48f, 0.28f)
                biome.id == "volcanic" -> Triple(0.22f, 0.18f, 0.18f)
                else -> Triple(0.58f, 0.54f, 0.48f)
            }
            for (s in -1..1 step 2) {
                val tx = vehX - fwdX * wzOff + rX * (s * wxOff)
                val tz = vehZ - fwdZ * wzOff + rZ * (s * wxOff)
                particles.emit(
                    tx + (Random.nextFloat() - 0.5f) * 0.35f,
                    vehY + 0.18f,
                    tz + (Random.nextFloat() - 0.5f) * 0.35f,
                    -fwdX * (absSpd * 0.18f) + (Random.nextFloat() - 0.5f) * 1.4f,
                    1.2f + Random.nextFloat() * 1.6f * (absSpd / 20f).coerceIn(0.4f, 1.5f),
                    -fwdZ * (absSpd * 0.18f) + (Random.nextFloat() - 0.5f) * 1.4f,
                    pr, pg, pb, if (isMud) 0.85f else 0.58f,
                    0.55f + Random.nextFloat() * 0.55f,
                    0.48f + Random.nextFloat() * 0.38f,
                    if (isMud) 7.5f else 1.2f
                )
            }
        }

        // Dual exhaust stack smoke puffs
        if (config.exhaust && (inputGas || Random.nextFloat() < 0.35f)) {
            val isDiesel = config.engine == "dsl"
            val sc = if (isDiesel) 0.18f else 0.72f
            for (s in -1..1 step 2) {
                val sx = vehX - fwdX * 0.56f + rX * (s * 0.90f)
                val sz = vehZ - fwdZ * 0.56f + rZ * (s * 0.90f)
                particles.emit(
                    sx, vehY + 2.35f, sz,
                    (Random.nextFloat() - 0.5f) * 0.6f, 2.2f + Random.nextFloat() * 1.0f, (Random.nextFloat() - 0.5f) * 0.6f,
                    sc, sc, sc, if (isDiesel) 0.55f else 0.30f,
                    0.42f + Random.nextFloat() * 0.25f,
                    0.55f + Random.nextFloat() * 0.25f,
                    -0.8f
                )
            }
        }

        // NOS cyan plasma bursts + sparks!
        if (isNos) {
            val nx = vehX - fwdX * 2.4f
            val nz = vehZ - fwdZ * 2.4f
            for (k in 0..2) {
                particles.emit(
                    nx + (Random.nextFloat() - 0.5f) * 0.65f,
                    vehY + 0.88f + (Random.nextFloat() - 0.5f) * 0.22f,
                    nz + (Random.nextFloat() - 0.5f) * 0.65f,
                    -fwdX * 9f + (Random.nextFloat() - 0.5f) * 2.5f,
                    (Random.nextFloat() - 0.5f) * 1.8f,
                    -fwdZ * 9f + (Random.nextFloat() - 0.5f) * 2.5f,
                    0.22f + Random.nextFloat() * 0.3f, 0.85f, 1.0f, 0.92f,
                    0.48f + Random.nextFloat() * 0.42f,
                    0.22f + Random.nextFloat() * 0.14f,
                    0f
                )
            }
        }
    }

    private fun emitAmbientAtmosphere(dt: Float) {
        ambientAccum += dt
        if (ambientAccum < 0.055f) return
        ambientAccum = 0f

        val biome = if (mode == GameMode.GARAGE) BIOMES[0] else WorldGenerator.getBiomeAtZ(vehZ)
        when (biome.id) {
            "everest" -> {
                // Crisp falling snow flurries around the vehicle!
                for (k in 0..2) {
                    particles.emit(
                        vehX + (Random.nextFloat() - 0.5f) * 32f,
                        vehY + 10f + Random.nextFloat() * 6f,
                        vehZ + (Random.nextFloat() - 0.5f) * 34f,
                        -1.5f + Random.nextFloat() * 0.8f,
                        -2.6f - Random.nextFloat() * 1.5f,
                        -0.8f,
                        0.96f, 0.98f, 1.0f, 0.72f,
                        0.28f + Random.nextFloat() * 0.22f,
                        3.2f, 0f
                    )
                }
            }
            "volcanic" -> {
                // Rising glowing orange embers!
                for (k in 0..1) {
                    particles.emit(
                        vehX + (Random.nextFloat() - 0.5f) * 32f,
                        vehY - 1f,
                        vehZ + (Random.nextFloat() - 0.5f) * 34f,
                        (Random.nextFloat() - 0.5f) * 2.2f,
                        2.5f + Random.nextFloat() * 2.6f,
                        (Random.nextFloat() - 0.5f) * 2.2f,
                        1.0f, 0.46f + Random.nextFloat() * 0.35f, 0.12f, 0.92f,
                        0.28f + Random.nextFloat() * 0.20f,
                        2.4f, 0f
                    )
                }
            }
            "canyon" -> {
                // Warm golden desert dust motes
                particles.emit(
                    vehX + (Random.nextFloat() - 0.5f) * 28f,
                    vehY + 1.2f + Random.nextFloat() * 5f,
                    vehZ + (Random.nextFloat() - 0.5f) * 28f,
                    2.6f, 0.25f, 0.4f,
                    0.96f, 0.76f, 0.52f, 0.36f,
                    0.55f, 2.2f, 0f
                )
            }
        }
    }

    private fun triggerFail(type: FailType) {
        vehRunning = false
        val distKm = vehZ / KM_SCALE_Z
        val isNewBest = distKm >= bestDistKm && distKm > 0.01f
        if (isNewBest) bestDistKm = distKm
        if (type == FailType.FUEL) audio.playOutOfFuel()
        audio.updateState(false, 0f, false, false, 0f, false)
        callbacks.onHaptic(3)
        callbacks.onFail(type, distKm, vehTimer, WorldGenerator.getBiomeAtZ(vehZ).name, isNewBest)
    }

    private fun updateCameraDrive(dt: Float) {
        val fwdX = sin(vehHeading); val fwdZ = cos(vehHeading)
        camShake = max(0f, camShake - dt * 1.1f)
        val sx = (Random.nextFloat() - 0.5f) * camShake
        val sy = (Random.nextFloat() - 0.5f) * camShake

        when (camMode) {
            0 -> { // CHASE — cinematic slightly elevated rear chase with subtle lead
                val dist = 10.6f + (if (isNosActiveNow()) 1.2f else 0f)
                val tx = vehX - fwdX * dist
                val ty = vehY + 4.85f
                val tz = vehZ - fwdZ * dist
                val lerp = min(1f, dt * 6.5f)
                camX += (tx - camX) * lerp
                camY += (ty - camY) * lerp
                camZ += (tz - camZ) * lerp
                Mat4.lookAt(matView, camX + sx, camY + sy, camZ, vehX + fwdX * 4.5f, vehY + 1.45f, vehZ + fwdZ * 4.5f)
            }
            1 -> { // HOOD — immersive bonnet view seeing hood bulge & road!
                camX = vehX + fwdX * 0.95f
                camY = vehY + 2.45f
                camZ = vehZ + fwdZ * 0.95f
                Mat4.lookAt(
                    matView, camX + sx * 0.5f, camY + sy * 0.5f, camZ,
                    vehX + fwdX * 18f, vehY + 1.55f - vehPitch * 9f, vehZ + fwdZ * 18f
                )
            }
            else -> { // ORBIT — sweeping scenic camera
                garageYaw += dt * 0.34f
                val dist = 11.4f
                camX = vehX + sin(garageYaw) * dist
                camY = vehY + 5.2f
                camZ = vehZ + cos(garageYaw) * dist
                Mat4.lookAt(matView, camX, camY, camZ, vehX, vehY + 1.25f, vehZ)
            }
        }
    }

    private fun updateCameraGarage() {
        val gx = vehX; val gy = vehY
        val dist = 7.4f
        val horiz = cos(garagePitch) * dist
        camX = gx + sin(garageYaw) * horiz
        camY = gy + 1.0f + sin(garagePitch) * dist
        camZ = cos(garageYaw) * horiz
        // Shift target slightly right on landscape so rig sits cleanly left of garage panel!
        val rightX = cos(garageYaw) * 1.15f
        val rightZ = -sin(garageYaw) * 1.15f
        Mat4.lookAt(matView, camX, camY, camZ, gx + rightX, gy + 1.18f, rightZ)
    }

    private fun renderShadowPass(currentMode: GameMode) {
        shadowShader.use()
        // Vehicle chassis & wheels cast crisp real shadows!
        drawVehicleShadow()
        // Nearby chunks props cast shadows onto the road!
        if (currentMode == GameMode.DRIVE) {
            shadowShader.setMat4("uLightMVP", matLightVP)
            val curId = floor(vehZ / ChunkManager.CHUNK_LEN).toInt()
            for (id in (curId - 1)..(curId + 2)) {
                chunks.activeChunks[id]?.propsMesh?.draw()
            }
        }
    }

    private fun drawVehicleShadow() {
        val vm = vehicleMeshes ?: return
        Mat4.setTRS_YXZ(matModel, vehX, vehY, vehZ, vehPitch, vehHeading, vehRoll)
        // Chassis
        Mat4.setTRS_YXZ(matTmp, 0f, vm.chassisOffsetY, 0f, 0f, 0f, 0f)
        Mat4.multiply(matWheel, matModel, matTmp)
        Mat4.multiply(matLightMVP, matLightVP, matWheel)
        shadowShader.setMat4("uLightMVP", matLightMVP)
        vm.chassisMesh.draw()
        // Solid axles
        Mat4.multiply(matLightMVP, matLightVP, matModel)
        shadowShader.setMat4("uLightMVP", matLightMVP)
        vm.axleMesh.draw()
        // 4 Wheels
        val coords = arrayOf(
            floatArrayOf(-vm.wheelOffsetX, vm.wheelOffsetZ, 1f),
            floatArrayOf(vm.wheelOffsetX, vm.wheelOffsetZ, 1f),
            floatArrayOf(-vm.wheelOffsetX, -vm.wheelOffsetZ, 0f),
            floatArrayOf(vm.wheelOffsetX, -vm.wheelOffsetZ, 0f)
        )
        for (i in 0..3) {
            val c = coords[i]
            val steer = if (c[2] > 0.5f) vehSteer else 0f
            Mat4.setTRS_YXZ(matTmp, c[0], vm.wheelRadius + wheelSuspY[i], c[1], vehWheelSpin, steer, 0f)
            Mat4.multiply(matWheel, matModel, matTmp)
            Mat4.multiply(matLightMVP, matLightVP, matWheel)
            shadowShader.setMat4("uLightMVP", matLightMVP)
            vm.wheelMesh.draw()
        }
    }

    private fun renderSkyDome() {
        val sky = chunks.skyDomeMesh ?: return
        GLES30.glDepthMask(false)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        skyShader.use()
        skyShader.setMat4("uViewProjNoTrans", matViewProjNoTrans)
        skyShader.setVec3("uSkyZenith", curSkyZen[0], curSkyZen[1], curSkyZen[2])
        skyShader.setVec3("uSkyHorizon", curSkyHor[0], curSkyHor[1], curSkyHor[2])
        skyShader.setVec3("uSunDir", curSunDir[0], curSunDir[1], curSunDir[2])
        skyShader.setVec3("uSunColor", curSunCol[0], curSunCol[1], curSunCol[2])
        skyShader.setVec3("uFogColor", curFog[0], curFog[1], curFog[2])
        skyShader.setFloat("uTime", elapsedSec)
        skyShader.setFloat("uBiomeMat", curBiomeMat)
        sky.draw()
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glDepthMask(true)
    }

    private fun renderMainPbrPass(currentMode: GameMode) {
        pbrShader.use()
        pbrShader.setVec3("uCamPos", camX, camY, camZ)
        pbrShader.setVec3("uSunDir", curSunDir[0], curSunDir[1], curSunDir[2])
        pbrShader.setVec3("uSunColor", curSunCol[0], curSunCol[1], curSunCol[2])
        pbrShader.setFloat("uSunIntensity", curSunInt)
        pbrShader.setVec3("uHemiSky", curHemiSky[0], curHemiSky[1], curHemiSky[2])
        pbrShader.setVec3("uHemiGround", curHemiGnd[0], curHemiGnd[1], curHemiGnd[2])
        pbrShader.setVec3("uFogColor", curFog[0], curFog[1], curFog[2])
        pbrShader.setFloat("uFogDensity", if (currentMode == GameMode.GARAGE) 0.0040f else curFogDensity)
        pbrShader.setVec3("uSkyHorizon", curSkyHor[0], curSkyHor[1], curSkyHor[2])
        pbrShader.setVec3("uSkyZenith", curSkyZen[0], curSkyZen[1], curSkyZen[2])
        pbrShader.setFloat("uTime", elapsedSec)
        pbrShader.setFloat("uBiomeMat", curBiomeMat)
        pbrShader.setFloat("uQuality", graphicsQuality.toFloat())
        pbrShader.setFloat("uShadowsEnabled", if (shadowsAvailable && userShadowsEnabled) 1f else 0f)
        pbrShader.setMat4("uLightVP", matLightVP)

        // Headlight & brake light dynamic uniforms
        val fwdX = sin(vehHeading); val fwdZ = cos(vehHeading)
        val hlPower = if (currentMode == GameMode.DRIVE) 1.0f else 0.35f
        pbrShader.setVec3("uHeadlightPos", vehX + fwdX * 2.1f, vehY + 1.45f, vehZ + fwdZ * 2.1f)
        pbrShader.setVec3("uHeadlightDir", fwdX, -0.18f - vehPitch * 0.6f, fwdZ)
        pbrShader.setFloat("uHeadlightPower", hlPower)
        pbrShader.setFloat("uRoofBarOn", if (config.roofrack) 1f else 0f)
        pbrShader.setFloat("uBrakeFlare", if (currentMode == GameMode.DRIVE && inputBrake) 1f else 0f)
        pbrShader.setVec3("uTaillightPos", vehX - fwdX * 2.3f, vehY + 0.9f, vehZ - fwdZ * 2.3f)

        // Bind shadow map texture unit 0
        if (shadowsAvailable && userShadowsEnabled) {
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadowTex)
            pbrShader.setInt("uShadowMap", 0)
        }

        // Distant mountain silhouette ring centered on player
        chunks.mountainRingMesh?.let { ring ->
            Mat4.setTRS_YXZ(matModel, vehX, vehY - 8f, vehZ, 0f, 0f, 0f)
            Mat4.normalMatrixFrom(matNormal, matModel)
            Mat4.multiply(matMVP, matViewProj, matModel)
            pbrShader.setMat4("uModel", matModel)
            pbrShader.setMat3("uNormalMat", matNormal)
            pbrShader.setMat4("uMVP", matMVP)
            ring.draw()
        }

        // World identity matrices for terrain & props
        Mat4.identity(matModel)
        Mat4.normalMatrixFrom(matNormal, matModel)
        pbrShader.setMat4("uModel", matModel)
        pbrShader.setMat3("uNormalMat", matNormal)
        pbrShader.setMat4("uMVP", matViewProj)

        if (currentMode == GameMode.GARAGE) {
            // Sleek showroom turntable pad at garage origin
            chunks.garagePadMesh?.let { pad ->
                Mat4.setTRS_YXZ(matModel, vehX, vehY - 0.02f, vehZ, 0f, elapsedSec * 0.06f, 0f)
                Mat4.normalMatrixFrom(matNormal, matModel)
                Mat4.multiply(matMVP, matViewProj, matModel)
                pbrShader.setMat4("uModel", matModel)
                pbrShader.setMat3("uNormalMat", matNormal)
                pbrShader.setMat4("uMVP", matMVP)
                pad.draw()
            }
        }

        // Render active terrain chunks + props + lava + water + pickups
        Mat4.identity(matModel)
        Mat4.normalMatrixFrom(matNormal, matModel)
        pbrShader.setMat4("uModel", matModel)
        pbrShader.setMat3("uNormalMat", matNormal)
        pbrShader.setMat4("uMVP", matViewProj)

        for (ch in chunks.activeChunks.values) {
            ch.terrainMesh.draw()
            ch.propsMesh?.draw()
            ch.lavaMesh?.draw()
            ch.waterMesh?.draw()
        }

        // Rotating floating glowing petrol jerrycans!
        val canMesh = chunks.fuelCanMesh
        val ringMesh = chunks.fuelRingMesh
        if (canMesh != null && ringMesh != null) {
            for (ch in chunks.activeChunks.values) {
                val fp = ch.fuelPickup ?: continue
                if (fp.collected) continue
                val bob = sin(elapsedSec * 3.2f + fp.z * 0.2f) * 0.22f
                Mat4.setTRS_YXZ(matModel, fp.x, fp.y + bob, fp.z, 0f, elapsedSec * 1.9f, 0f)
                Mat4.normalMatrixFrom(matNormal, matModel)
                Mat4.multiply(matMVP, matViewProj, matModel)
                pbrShader.setMat4("uModel", matModel)
                pbrShader.setMat3("uNormalMat", matNormal)
                pbrShader.setMat4("uMVP", matMVP)
                canMesh.draw()
                // Halo ring stays level
                Mat4.setTRS_YXZ(matModel, fp.x, fp.y + 0.05f, fp.z, 0f, -elapsedSec * 1.2f, 0f)
                Mat4.normalMatrixFrom(matNormal, matModel)
                Mat4.multiply(matMVP, matViewProj, matModel)
                pbrShader.setMat4("uModel", matModel)
                pbrShader.setMat3("uNormalMat", matNormal)
                pbrShader.setMat4("uMVP", matMVP)
                ringMesh.draw()
            }
        }

        // Render soft Contact AO Shadow beneath vehicle so tires feel deeply grounded!
        chunks.contactShadowMesh?.let { ao ->
            GLES30.glEnable(GLES30.GL_BLEND)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
            GLES30.glDepthMask(false)
            Mat4.setTRS_YXZ(matModel, vehX, vehY + 0.04f, vehZ, vehPitch, vehHeading, vehRoll)
            Mat4.normalMatrixFrom(matNormal, matModel)
            Mat4.multiply(matMVP, matViewProj, matModel)
            pbrShader.setMat4("uModel", matModel)
            pbrShader.setMat3("uNormalMat", matNormal)
            pbrShader.setMat4("uMVP", matMVP)
            ao.draw()
            GLES30.glDepthMask(true)
            GLES30.glDisable(GLES30.GL_BLEND)
        }

        // Render ultra-detailed articulated 3D vehicle!
        val vm = vehicleMeshes ?: return
        Mat4.setTRS_YXZ(matModel, vehX, vehY, vehZ, vehPitch, vehHeading, vehRoll)
        // Chassis body
        Mat4.setTRS_YXZ(matTmp, 0f, vm.chassisOffsetY, 0f, 0f, 0f, 0f)
        Mat4.multiply(matWheel, matModel, matTmp)
        Mat4.normalMatrixFrom(matNormal, matWheel)
        Mat4.multiply(matMVP, matViewProj, matWheel)
        pbrShader.setMat4("uModel", matWheel)
        pbrShader.setMat3("uNormalMat", matNormal)
        pbrShader.setMat4("uMVP", matMVP)
        vm.chassisMesh.draw()

        // Solid axles + differentials
        Mat4.normalMatrixFrom(matNormal, matModel)
        Mat4.multiply(matMVP, matViewProj, matModel)
        pbrShader.setMat4("uModel", matModel)
        pbrShader.setMat3("uNormalMat", matNormal)
        pbrShader.setMat4("uMVP", matMVP)
        vm.axleMesh.draw()

        // 4 independently articulated & spinning wheels
        val wheelCoords = arrayOf(
            floatArrayOf(-vm.wheelOffsetX, vm.wheelOffsetZ, 1f),
            floatArrayOf(vm.wheelOffsetX, vm.wheelOffsetZ, 1f),
            floatArrayOf(-vm.wheelOffsetX, -vm.wheelOffsetZ, 0f),
            floatArrayOf(vm.wheelOffsetX, -vm.wheelOffsetZ, 0f)
        )
        for (i in 0..3) {
            val c = wheelCoords[i]
            val steer = if (c[2] > 0.5f) vehSteer else 0f
            Mat4.setTRS_YXZ(matTmp, c[0], vm.wheelRadius + wheelSuspY[i], c[1], vehWheelSpin, steer, 0f)
            Mat4.multiply(matWheel, matModel, matTmp)
            Mat4.normalMatrixFrom(matNormal, matWheel)
            Mat4.multiply(matMVP, matViewProj, matWheel)
            pbrShader.setMat4("uModel", matWheel)
            pbrShader.setMat3("uNormalMat", matNormal)
            pbrShader.setMat4("uMVP", matMVP)
            vm.wheelMesh.draw()
        }

        // Dual cyan NOS plasma flame cones when boosting!
        if (currentMode == GameMode.DRIVE && isNosActiveNow()) {
            val flicker = 0.85f + Random.nextFloat() * 0.45f
            val bodyLen = config.bodyDef().length
            Mat4.setTRS_YXZ(matTmp, 0f, vm.chassisOffsetY + 0.14f, -bodyLen * 0.5f - 0.65f, (-PI * 0.5).toFloat(), 0f, 0f, 1f, flicker, 1f)
            Mat4.multiply(matWheel, matModel, matTmp)
            Mat4.normalMatrixFrom(matNormal, matWheel)
            Mat4.multiply(matMVP, matViewProj, matWheel)
            pbrShader.setMat4("uModel", matWheel)
            pbrShader.setMat3("uNormalMat", matNormal)
            pbrShader.setMat4("uMVP", matMVP)
            vm.flameMesh.draw()
        }
    }

    private fun renderAdditiveFx(currentMode: GameMode) {
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        GLES30.glDepthMask(false)
        GLES30.glDisable(GLES30.GL_CULL_FACE)

        fxShader.use()

        // Vertical golden beacon beams above uncollected fuel jerrycans (spot from 200m away!)
        var v = 0
        fun putV(x: Float, y: Float, z: Float, r: Float, g: Float, b: Float, a: Float) {
            if (v >= fxMaxVerts) return
            val o = v * 7
            fxData[o] = x; fxData[o + 1] = y; fxData[o + 2] = z
            fxData[o + 3] = r; fxData[o + 4] = g; fxData[o + 5] = b; fxData[o + 6] = a
            v++
        }

        for (ch in chunks.activeChunks.values) {
            val fp = ch.fuelPickup ?: continue
            if (fp.collected) continue
            val pulse = 0.22f + 0.08f * sin(elapsedSec * 4.5f + fp.z * 0.1f)
            val w = 0.32f
            val topY = fp.y + 13.5f
            // Crossed glowing ribbon quads
            putV(fp.x - w, fp.y - 0.5f, fp.z, 1f, 0.72f, 0.14f, pulse)
            putV(fp.x + w, fp.y - 0.5f, fp.z, 1f, 0.72f, 0.14f, pulse)
            putV(fp.x + w * 0.4f, topY, fp.z, 1f, 0.38f, 0.08f, 0f)
            putV(fp.x - w, fp.y - 0.5f, fp.z, 1f, 0.72f, 0.14f, pulse)
            putV(fp.x + w * 0.4f, topY, fp.z, 1f, 0.38f, 0.08f, 0f)
            putV(fp.x - w * 0.4f, topY, fp.z, 1f, 0.38f, 0.08f, 0f)

            putV(fp.x, fp.y - 0.5f, fp.z - w, 1f, 0.72f, 0.14f, pulse)
            putV(fp.x, fp.y - 0.5f, fp.z + w, 1f, 0.72f, 0.14f, pulse)
            putV(fp.x, topY, fp.z + w * 0.4f, 1f, 0.38f, 0.08f, 0f)
            putV(fp.x, fp.y - 0.5f, fp.z - w, 1f, 0.72f, 0.14f, pulse)
            putV(fp.x, topY, fp.z + w * 0.4f, 1f, 0.38f, 0.08f, 0f)
            putV(fp.x, topY, fp.z - w * 0.4f, 1f, 0.38f, 0.08f, 0f)
        }

        if (v > 0) {
            fxBuf.position(0)
            fxBuf.put(fxData, 0, v * 7)
            fxBuf.position(0)
            fxShader.setMat4("uMVP", matViewProj)
            GLES30.glBindVertexArray(fxVao)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, fxVbo)
            GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, v * 28, fxBuf)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, v)
            GLES30.glBindVertexArray(0)
        }

        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun pushHud() {
        val eng = config.engineDef()
        val distKm = (vehZ / KM_SCALE_Z).coerceIn(0f, TOTAL_EXPEDITION_KM)
        val biome = WorldGenerator.getBiomeAtZ(vehZ)
        val surf = WorldGenerator.getSurfaceInfo(vehX, vehZ)
        val modKm = distKm % BIOME_LENGTH_KM
        val maxSpd = eng.topSpeed * (if (isNosActiveNow()) 1.36f else 1.0f)
        val rpmNorm = ((abs(vehSpeed) / maxSpd) * 0.85f + (if (inputGas) 0.14f else 0f)).coerceIn(0.11f, 1f)
        val rpm = (850f + min(1f, abs(vehSpeed) / maxSpd) * 5800f + if (inputGas) 650f else 0f).toInt()
        callbacks.onHudUpdate(
            HudSnapshot(
                speedKmh = (abs(vehSpeed) * 3.6f).toInt(),
                distKm = distKm,
                timerSec = vehTimer,
                biomeIndex = biome.index,
                biomeName = biome.name,
                surface = surf.type,
                biomeProgress = (modKm / BIOME_LENGTH_KM).coerceIn(0f, 1f),
                altitudeM = vehY.toInt(),
                nextBiomeKm = (BIOME_LENGTH_KM - modKm).coerceIn(0f, BIOME_LENGTH_KM),
                edgeState = edgeState,
                fuelPct = ((vehFuel / vehFuelMax.coerceAtLeast(1f)) * 100f).toInt().coerceIn(0, 100),
                nosPct = vehNos.toInt().coerceIn(0, 100),
                rpm = rpm,
                rpmNorm = rpmNorm,
                camMode = camMode,
                bestDistKm = bestDistKm
            )
        )
    }

    fun destroyGL() {
        chunks.destroyAll()
        vehicleMeshes?.destroy(); vehicleMeshes = null
        particles.destroy()
        if (shadowFbo != 0) GLES30.glDeleteFramebuffers(1, intArrayOf(shadowFbo), 0)
        if (shadowTex != 0) GLES30.glDeleteTextures(1, intArrayOf(shadowTex), 0)
        if (fxVao != 0) GLES30.glDeleteVertexArrays(1, intArrayOf(fxVao), 0)
        if (fxVbo != 0) GLES30.glDeleteBuffers(1, intArrayOf(fxVbo), 0)
    }
}
