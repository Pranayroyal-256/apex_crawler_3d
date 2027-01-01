package com.apexcrawler.expedition3d.engine

import android.opengl.GLES30
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Zero-GC fixed-capacity GPU point-sprite particle system.
 * Handles dust plumes, mud splashes, snow spray, exhaust smoke, NOS plasma bursts,
 * fuel pickup gold sparkles, and ambient biome atmosphere particles.
 */
class ParticleSystem(private val maxParticles: Int = 900) {
    private val px = FloatArray(maxParticles)
    private val py = FloatArray(maxParticles)
    private val pz = FloatArray(maxParticles)
    private val vx = FloatArray(maxParticles)
    private val vy = FloatArray(maxParticles)
    private val vz = FloatArray(maxParticles)
    private val life = FloatArray(maxParticles)
    private val maxLife = FloatArray(maxParticles)
    private val cr = FloatArray(maxParticles)
    private val cg = FloatArray(maxParticles)
    private val cb = FloatArray(maxParticles)
    private val ca = FloatArray(maxParticles)
    private val size = FloatArray(maxParticles)
    private val gravity = FloatArray(maxParticles)

    private var writeCursor = 0

    // Packed buffer: pos(3) + color(4) + size(1) = 8 floats
    private val packed = FloatArray(maxParticles * 8)
    private val buffer: FloatBuffer = ByteBuffer.allocateDirect(packed.size * 4)
        .order(ByteOrder.nativeOrder()).asFloatBuffer()

    private var vao = 0
    private var vbo = 0

    fun initGL() {
        val vaos = IntArray(1)
        val vbos = IntArray(1)
        GLES30.glGenVertexArrays(1, vaos, 0)
        GLES30.glGenBuffers(1, vbos, 0)
        vao = vaos[0]
        vbo = vbos[0]
        GLES30.glBindVertexArray(vao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, packed.size * 4, null, GLES30.GL_DYNAMIC_DRAW)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 32, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 4, GLES30.GL_FLOAT, false, 32, 12)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 1, GLES30.GL_FLOAT, false, 32, 28)
        GLES30.glBindVertexArray(0)
    }

    fun emit(
        x: Float, y: Float, z: Float,
        velX: Float, velY: Float, velZ: Float,
        r: Float, g: Float, b: Float, a: Float,
        partSize: Float, lifeSec: Float, grav: Float = 0f
    ) {
        val i = writeCursor
        writeCursor = (writeCursor + 1) % maxParticles
        px[i] = x; py[i] = y; pz[i] = z
        vx[i] = velX; vy[i] = velY; vz[i] = velZ
        cr[i] = r; cg[i] = g; cb[i] = b; ca[i] = a
        size[i] = partSize
        life[i] = lifeSec
        maxLife[i] = lifeSec.coerceAtLeast(0.05f)
        gravity[i] = grav
    }

    fun emitFuelBurst(x: Float, y: Float, z: Float) {
        for (k in 0 until 26) {
            val ang = (k / 26f) * (2f * PI.toFloat())
            val spd = 2.0f + Random.nextFloat() * 3.8f
            emit(
                x, y + 0.4f, z,
                cos(ang) * spd, 2.2f + Random.nextFloat() * 4.2f, sin(ang) * spd,
                1.0f, 0.78f + Random.nextFloat() * 0.2f, 0.16f, 0.95f,
                0.65f + Random.nextFloat() * 0.45f,
                0.55f + Random.nextFloat() * 0.4f,
                5.5f
            )
        }
    }

    fun update(dt: Float): Int {
        var alive = 0
        for (i in 0 until maxParticles) {
            val l = life[i]
            if (l <= 0f) continue
            val nl = l - dt
            life[i] = nl
            if (nl <= 0f) continue

            vy[i] -= gravity[i] * dt
            px[i] += vx[i] * dt
            py[i] += vy[i] * dt
            pz[i] += vz[i] * dt

            // Subtle air drag
            val drag = (1f - dt * 0.85f).coerceAtLeast(0.5f)
            vx[i] *= drag
            vz[i] *= drag

            val t = nl / maxLife[i]
            val o = alive * 8
            packed[o] = px[i]; packed[o + 1] = py[i]; packed[o + 2] = pz[i]
            packed[o + 3] = cr[i]; packed[o + 4] = cg[i]; packed[o + 5] = cb[i]
            packed[o + 6] = ca[i] * t
            packed[o + 7] = size[i] * (1.25f - 0.35f * t)
            alive++
        }
        return alive
    }

    fun render(shader: ShaderProgram, viewProj: FloatArray, pixelScale: Float, aliveCount: Int) {
        if (aliveCount <= 0 || vao == 0) return
        buffer.position(0)
        buffer.put(packed, 0, aliveCount * 8)
        buffer.position(0)

        shader.use()
        shader.setMat4("uViewProj", viewProj)
        shader.setFloat("uPixelScale", pixelScale)

        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDepthMask(false)

        GLES30.glBindVertexArray(vao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, aliveCount * 32, buffer)
        GLES30.glDrawArrays(GLES30.GL_POINTS, 0, aliveCount)
        GLES30.glBindVertexArray(0)

        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    fun clear() {
        for (i in 0 until maxParticles) life[i] = 0f
    }

    fun destroy() {
        if (vao != 0) GLES30.glDeleteVertexArrays(1, intArrayOf(vao), 0)
        if (vbo != 0) GLES30.glDeleteBuffers(1, intArrayOf(vbo), 0)
        vao = 0; vbo = 0
    }
}
