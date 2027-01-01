package com.apexcrawler.expedition3d.engine

import android.opengl.GLES30
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.IntBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Interleaved vertex layout: 16 floats per vertex (64 bytes)
 *   pos(3), norm(3), uv(2), color(4), mat(4 = rough, metal, emission, matId)
 */
const val VERTEX_STRIDE_FLOATS = 16
const val VERTEX_STRIDE_BYTES = VERTEX_STRIDE_FLOATS * 4

class Mesh(
    vertices: FloatArray,
    indices: IntArray,
    private val drawMode: Int = GLES30.GL_TRIANGLES
) {
    val vao: Int
    private val vbo: Int
    private val ibo: Int
    val indexCount: Int = indices.size

    init {
        val vaos = IntArray(1)
        val bufs = IntArray(2)
        GLES30.glGenVertexArrays(1, vaos, 0)
        GLES30.glGenBuffers(2, bufs, 0)
        vao = vaos[0]
        vbo = bufs[0]
        ibo = bufs[1]

        val vBuf: FloatBuffer = ByteBuffer.allocateDirect(vertices.size * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer().put(vertices)
        vBuf.position(0)

        val iBuf: IntBuffer = ByteBuffer.allocateDirect(indices.size * 4)
            .order(ByteOrder.nativeOrder()).asIntBuffer().put(indices)
        iBuf.position(0)

        GLES30.glBindVertexArray(vao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, vertices.size * 4, vBuf, GLES30.GL_STATIC_DRAW)

        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ibo)
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, indices.size * 4, iBuf, GLES30.GL_STATIC_DRAW)

        // pos(3)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, VERTEX_STRIDE_BYTES, 0)
        // normal(3)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, VERTEX_STRIDE_BYTES, 12)
        // uv(2)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, VERTEX_STRIDE_BYTES, 24)
        // color(4)
        GLES30.glEnableVertexAttribArray(3)
        GLES30.glVertexAttribPointer(3, 4, GLES30.GL_FLOAT, false, VERTEX_STRIDE_BYTES, 32)
        // mat(4)
        GLES30.glEnableVertexAttribArray(4)
        GLES30.glVertexAttribPointer(4, 4, GLES30.GL_FLOAT, false, VERTEX_STRIDE_BYTES, 48)

        GLES30.glBindVertexArray(0)
    }

    fun draw() {
        GLES30.glBindVertexArray(vao)
        GLES30.glDrawElements(drawMode, indexCount, GLES30.GL_UNSIGNED_INT, 0)
    }

    fun destroy() {
        GLES30.glDeleteVertexArrays(1, intArrayOf(vao), 0)
        GLES30.glDeleteBuffers(2, intArrayOf(vbo, ibo), 0)
    }
}

class MeshBuilder(initialVerts: Int = 256) {
    private var verts = FloatArray(initialVerts * VERTEX_STRIDE_FLOATS)
    private var vCount = 0
    private var indices = IntArray(initialVerts * 2)
    private var iCount = 0

    fun currentVertexCount(): Int = vCount

    private fun ensureVerts(extra: Int) {
        val needed = (vCount + extra) * VERTEX_STRIDE_FLOATS
        if (needed > verts.size) {
            verts = verts.copyOf(maxOf(verts.size * 2, needed))
        }
    }

    private fun ensureIndices(extra: Int) {
        val needed = iCount + extra
        if (needed > indices.size) {
            indices = indices.copyOf(maxOf(indices.size * 2, needed))
        }
    }

    fun vertex(
        px: Float, py: Float, pz: Float,
        nx: Float, ny: Float, nz: Float,
        u: Float, v: Float,
        r: Float, g: Float, b: Float, a: Float = 1f,
        roughness: Float = 0.7f, metallic: Float = 0.05f, emission: Float = 0f, matId: Float = 0f
    ): Int {
        ensureVerts(1)
        val o = vCount * VERTEX_STRIDE_FLOATS
        verts[o] = px; verts[o + 1] = py; verts[o + 2] = pz
        verts[o + 3] = nx; verts[o + 4] = ny; verts[o + 5] = nz
        verts[o + 6] = u; verts[o + 7] = v
        verts[o + 8] = r; verts[o + 9] = g; verts[o + 10] = b; verts[o + 11] = a
        verts[o + 12] = roughness; verts[o + 13] = metallic; verts[o + 14] = emission; verts[o + 15] = matId
        return vCount++
    }

    fun tri(a: Int, b: Int, c: Int) {
        ensureIndices(3)
        indices[iCount++] = a
        indices[iCount++] = b
        indices[iCount++] = c
    }

    fun quad(a: Int, b: Int, c: Int, d: Int) {
        ensureIndices(6)
        indices[iCount++] = a; indices[iCount++] = b; indices[iCount++] = c
        indices[iCount++] = a; indices[iCount++] = c; indices[iCount++] = d
    }

    fun build(): Mesh = Mesh(verts.copyOf(vCount * VERTEX_STRIDE_FLOATS), indices.copyOf(iCount))

    /** Adds an axis-aligned box centered at (cx, cy, cz) with flat crisp normals */
    fun addBox(
        cx: Float, cy: Float, cz: Float,
        sx: Float, sy: Float, sz: Float,
        r: Float, g: Float, b: Float, a: Float = 1f,
        rough: Float = 0.65f, metal: Float = 0.1f, emission: Float = 0f, matId: Float = 0f
    ) {
        val hx = sx * 0.5f; val hy = sy * 0.5f; val hz = sz * 0.5f
        // +Z
        var i = vertex(cx - hx, cy - hy, cz + hz, 0f, 0f, 1f, 0f, 0f, r, g, b, a, rough, metal, emission, matId)
        vertex(cx + hx, cy - hy, cz + hz, 0f, 0f, 1f, 1f, 0f, r, g, b, a, rough, metal, emission, matId)
        vertex(cx + hx, cy + hy, cz + hz, 0f, 0f, 1f, 1f, 1f, r, g, b, a, rough, metal, emission, matId)
        vertex(cx - hx, cy + hy, cz + hz, 0f, 0f, 1f, 0f, 1f, r, g, b, a, rough, metal, emission, matId)
        quad(i, i + 1, i + 2, i + 3)
        // -Z
        i = vertex(cx + hx, cy - hy, cz - hz, 0f, 0f, -1f, 0f, 0f, r, g, b, a, rough, metal, emission, matId)
        vertex(cx - hx, cy - hy, cz - hz, 0f, 0f, -1f, 1f, 0f, r, g, b, a, rough, metal, emission, matId)
        vertex(cx - hx, cy + hy, cz - hz, 0f, 0f, -1f, 1f, 1f, r, g, b, a, rough, metal, emission, matId)
        vertex(cx + hx, cy + hy, cz - hz, 0f, 0f, -1f, 0f, 1f, r, g, b, a, rough, metal, emission, matId)
        quad(i, i + 1, i + 2, i + 3)
        // +X
        i = vertex(cx + hx, cy - hy, cz + hz, 1f, 0f, 0f, 0f, 0f, r, g, b, a, rough, metal, emission, matId)
        vertex(cx + hx, cy - hy, cz - hz, 1f, 0f, 0f, 1f, 0f, r, g, b, a, rough, metal, emission, matId)
        vertex(cx + hx, cy + hy, cz - hz, 1f, 0f, 0f, 1f, 1f, r, g, b, a, rough, metal, emission, matId)
        vertex(cx + hx, cy + hy, cz + hz, 1f, 0f, 0f, 0f, 1f, r, g, b, a, rough, metal, emission, matId)
        quad(i, i + 1, i + 2, i + 3)
        // -X
        i = vertex(cx - hx, cy - hy, cz - hz, -1f, 0f, 0f, 0f, 0f, r, g, b, a, rough, metal, emission, matId)
        vertex(cx - hx, cy - hy, cz + hz, -1f, 0f, 0f, 1f, 0f, r, g, b, a, rough, metal, emission, matId)
        vertex(cx - hx, cy + hy, cz + hz, -1f, 0f, 0f, 1f, 1f, r, g, b, a, rough, metal, emission, matId)
        vertex(cx - hx, cy + hy, cz - hz, -1f, 0f, 0f, 0f, 1f, r, g, b, a, rough, metal, emission, matId)
        quad(i, i + 1, i + 2, i + 3)
        // +Y
        i = vertex(cx - hx, cy + hy, cz + hz, 0f, 1f, 0f, 0f, 0f, r, g, b, a, rough, metal, emission, matId)
        vertex(cx + hx, cy + hy, cz + hz, 0f, 1f, 0f, 1f, 0f, r, g, b, a, rough, metal, emission, matId)
        vertex(cx + hx, cy + hy, cz - hz, 0f, 1f, 0f, 1f, 1f, r, g, b, a, rough, metal, emission, matId)
        vertex(cx - hx, cy + hy, cz - hz, 0f, 1f, 0f, 0f, 1f, r, g, b, a, rough, metal, emission, matId)
        quad(i, i + 1, i + 2, i + 3)
        // -Y
        i = vertex(cx - hx, cy - hy, cz - hz, 0f, -1f, 0f, 0f, 0f, r, g, b, a, rough, metal, emission, matId)
        vertex(cx + hx, cy - hy, cz - hz, 0f, -1f, 0f, 1f, 0f, r, g, b, a, rough, metal, emission, matId)
        vertex(cx + hx, cy - hy, cz + hz, 0f, -1f, 0f, 1f, 1f, r, g, b, a, rough, metal, emission, matId)
        vertex(cx - hx, cy - hy, cz + hz, 0f, -1f, 0f, 0f, 1f, r, g, b, a, rough, metal, emission, matId)
        quad(i, i + 1, i + 2, i + 3)
    }

    /** Adds a tapered box / prism (great for sloped windshields, hoods, cabs, fenders!) */
    fun addTaperedBox(
        cx: Float, cy: Float, cz: Float,
        bx: Float, bz: Float, tx: Float, tz: Float, h: Float,
        zTopShift: Float,
        r: Float, g: Float, b: Float, a: Float = 1f,
        rough: Float = 0.32f, metal: Float = 0.45f, emission: Float = 0f, matId: Float = 2f
    ) {
        val hbx = bx * 0.5f; val hbz = bz * 0.5f
        val htx = tx * 0.5f; val htz = tz * 0.5f
        val y0 = cy - h * 0.5f; val y1 = cy + h * 0.5f
        val b0 = floatArrayOf(cx - hbx, y0, cz + hbz)
        val b1 = floatArrayOf(cx + hbx, y0, cz + hbz)
        val b2 = floatArrayOf(cx + hbx, y0, cz - hbz)
        val b3 = floatArrayOf(cx - hbx, y0, cz - hbz)
        val t0 = floatArrayOf(cx - htx, y1, cz + zTopShift + htz)
        val t1 = floatArrayOf(cx + htx, y1, cz + zTopShift + htz)
        val t2 = floatArrayOf(cx + htx, y1, cz + zTopShift - htz)
        val t3 = floatArrayOf(cx - htx, y1, cz + zTopShift - htz)

        fun face(p0: FloatArray, p1: FloatArray, p2: FloatArray, p3: FloatArray) {
            val ux = p1[0] - p0[0]; val uy = p1[1] - p0[1]; val uz = p1[2] - p0[2]
            val vx = p3[0] - p0[0]; val vy = p3[1] - p0[1]; val vz = p3[2] - p0[2]
            var nx = uy * vz - uz * vy; var ny = uz * vx - ux * vz; var nz = ux * vy - uy * vx
            val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
            nx /= len; ny /= len; nz /= len
            val i = vertex(p0[0], p0[1], p0[2], nx, ny, nz, 0f, 0f, r, g, b, a, rough, metal, emission, matId)
            vertex(p1[0], p1[1], p1[2], nx, ny, nz, 1f, 0f, r, g, b, a, rough, metal, emission, matId)
            vertex(p2[0], p2[1], p2[2], nx, ny, nz, 1f, 1f, r, g, b, a, rough, metal, emission, matId)
            vertex(p3[0], p3[1], p3[2], nx, ny, nz, 0f, 1f, r, g, b, a, rough, metal, emission, matId)
            quad(i, i + 1, i + 2, i + 3)
        }
        face(b0, b1, t1, t0) // front +Z
        face(b2, b3, t3, t2) // back -Z
        face(b1, b2, t2, t1) // right +X
        face(b3, b0, t0, t3) // left -X
        face(t0, t1, t2, t3) // top +Y
        face(b3, b2, b1, b0) // bottom -Y
    }

    /** Clean cylinder/cone with verified outward CCW winding */
    fun addTubeY(
        cx: Float, cy: Float, cz: Float,
        rBottom: Float, rTop: Float, height: Float,
        segs: Int,
        r: Float, g: Float, b: Float, a: Float = 1f,
        rough: Float = 0.6f, metal: Float = 0.2f, emission: Float = 0f, matId: Float = 0f,
        capBottom: Boolean = true, capTop: Boolean = true
    ) {
        val y0 = cy - height * 0.5f
        val y1 = cy + height * 0.5f
        val slope = (rBottom - rTop) / height.coerceAtLeast(1e-4f)
        val nLen = sqrt(1f + slope * slope)
        val ny = slope / nLen
        val nr = 1f / nLen
        for (i in 0 until segs) {
            val a0 = (i.toFloat() / segs) * (2f * PI.toFloat())
            val a1 = ((i + 1).toFloat() / segs) * (2f * PI.toFloat())
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)
            val u0 = i.toFloat() / segs; val u1 = (i + 1).toFloat() / segs
            val v0 = vertex(cx + c0 * rBottom, y0, cz + s0 * rBottom, c0 * nr, ny, s0 * nr, u0, 0f, r, g, b, a, rough, metal, emission, matId)
            val v1 = vertex(cx + c1 * rBottom, y0, cz + s1 * rBottom, c1 * nr, ny, s1 * nr, u1, 0f, r, g, b, a, rough, metal, emission, matId)
            val v2 = vertex(cx + c1 * rTop,    y1, cz + s1 * rTop,    c1 * nr, ny, s1 * nr, u1, 1f, r, g, b, a, rough, metal, emission, matId)
            val v3 = vertex(cx + c0 * rTop,    y1, cz + s0 * rTop,    c0 * nr, ny, s0 * nr, u0, 1f, r, g, b, a, rough, metal, emission, matId)
            // Looking from outside (+Z when a=pi/2), v1 is left(-X), v0 is right(+X), so CCW is v1 -> v0 -> v3 -> v2
            quad(v1, v0, v3, v2)
        }
        if (capTop && rTop > 0.001f) {
            val center = vertex(cx, y1, cz, 0f, 1f, 0f, 0.5f, 0.5f, r, g, b, a, rough, metal, emission, matId)
            for (i in 0 until segs) {
                val a0 = (i.toFloat() / segs) * (2f * PI.toFloat())
                val a1 = ((i + 1).toFloat() / segs) * (2f * PI.toFloat())
                val p0 = vertex(cx + cos(a0) * rTop, y1, cz + sin(a0) * rTop, 0f, 1f, 0f, 0.5f + cos(a0) * 0.5f, 0.5f + sin(a0) * 0.5f, r, g, b, a, rough, metal, emission, matId)
                val p1 = vertex(cx + cos(a1) * rTop, y1, cz + sin(a1) * rTop, 0f, 1f, 0f, 0.5f + cos(a1) * 0.5f, 0.5f + sin(a1) * 0.5f, r, g, b, a, rough, metal, emission, matId)
                tri(center, p1, p0)
            }
        }
        if (capBottom && rBottom > 0.001f) {
            val center = vertex(cx, y0, cz, 0f, -1f, 0f, 0.5f, 0.5f, r, g, b, a, rough, metal, emission, matId)
            for (i in 0 until segs) {
                val a0 = (i.toFloat() / segs) * (2f * PI.toFloat())
                val a1 = ((i + 1).toFloat() / segs) * (2f * PI.toFloat())
                val p0 = vertex(cx + cos(a0) * rBottom, y0, cz + sin(a0) * rBottom, 0f, -1f, 0f, 0.5f + cos(a0) * 0.5f, 0.5f + sin(a0) * 0.5f, r, g, b, a, rough, metal, emission, matId)
                val p1 = vertex(cx + cos(a1) * rBottom, y0, cz + sin(a1) * rBottom, 0f, -1f, 0f, 0.5f + cos(a1) * 0.5f, 0.5f + sin(a1) * 0.5f, r, g, b, a, rough, metal, emission, matId)
                tri(center, p0, p1)
            }
        }
    }

    /** Cylinder oriented along X axis (for wheels, axles, exhaust crossbars) */
    fun addTubeX(
        cx: Float, cy: Float, cz: Float,
        rNeg: Float, rPos: Float, width: Float,
        segs: Int,
        r: Float, g: Float, b: Float, a: Float = 1f,
        rough: Float = 0.6f, metal: Float = 0.2f, emission: Float = 0f, matId: Float = 0f,
        capSides: Boolean = true
    ) {
        val x0 = cx - width * 0.5f
        val x1 = cx + width * 0.5f
        val slope = (rNeg - rPos) / width.coerceAtLeast(1e-4f)
        val nLen = sqrt(1f + slope * slope)
        val nx = slope / nLen
        val nr = 1f / nLen
        for (i in 0 until segs) {
            val a0 = (i.toFloat() / segs) * (2f * PI.toFloat())
            val a1 = ((i + 1).toFloat() / segs) * (2f * PI.toFloat())
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)
            val u0 = i.toFloat() / segs; val u1 = (i + 1).toFloat() / segs
            val v0 = vertex(x0, cy + c0 * rNeg, cz + s0 * rNeg, nx, c0 * nr, s0 * nr, u0, 0f, r, g, b, a, rough, metal, emission, matId)
            val v1 = vertex(x0, cy + c1 * rNeg, cz + s1 * rNeg, nx, c1 * nr, s1 * nr, u1, 0f, r, g, b, a, rough, metal, emission, matId)
            val v2 = vertex(x1, cy + c1 * rPos, cz + s1 * rPos, nx, c1 * nr, s1 * nr, u1, 1f, r, g, b, a, rough, metal, emission, matId)
            val v3 = vertex(x1, cy + c0 * rPos, cz + s0 * rPos, nx, c0 * nr, s0 * nr, u0, 1f, r, g, b, a, rough, metal, emission, matId)
            quad(v0, v1, v2, v3)
        }
        if (capSides) {
            val cp = vertex(x1, cy, cz, 1f, 0f, 0f, 0.5f, 0.5f, r, g, b, a, rough, metal, emission, matId)
            val cn = vertex(x0, cy, cz, -1f, 0f, 0f, 0.5f, 0.5f, r, g, b, a, rough, metal, emission, matId)
            for (i in 0 until segs) {
                val a0 = (i.toFloat() / segs) * (2f * PI.toFloat())
                val a1 = ((i + 1).toFloat() / segs) * (2f * PI.toFloat())
                val p0 = vertex(x1, cy + cos(a0) * rPos, cz + sin(a0) * rPos, 1f, 0f, 0f, 0.5f, 0.5f, r, g, b, a, rough, metal, emission, matId)
                val p1 = vertex(x1, cy + cos(a1) * rPos, cz + sin(a1) * rPos, 1f, 0f, 0f, 0.5f, 0.5f, r, g, b, a, rough, metal, emission, matId)
                tri(cp, p0, p1)
                val n0 = vertex(x0, cy + cos(a0) * rNeg, cz + sin(a0) * rNeg, -1f, 0f, 0f, 0.5f, 0.5f, r, g, b, a, rough, metal, emission, matId)
                val n1 = vertex(x0, cy + cos(a1) * rNeg, cz + sin(a1) * rNeg, -1f, 0f, 0f, 0.5f, 0.5f, r, g, b, a, rough, metal, emission, matId)
                tri(cn, n1, n0)
            }
        }
    }

    /** Adds an oriented pipe segment between two 3D points (roll cages, axles, bumpers, coilovers!) */
    fun addPipe(
        x0: Float, y0: Float, z0: Float,
        x1: Float, y1: Float, z1: Float,
        radius: Float, segs: Int,
        r: Float, g: Float, b: Float,
        rough: Float = 0.35f, metal: Float = 0.78f, emission: Float = 0f, matId: Float = 0f
    ) {
        val dx = x1 - x0; val dy = y1 - y0; val dz = z1 - z0
        val len = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-5f)
        val ax = dx / len; val ay = dy / len; val az = dz / len
        // Build orthonormal basis (u, v) perp to a
        val refX = if (kotlin.math.abs(ay) < 0.9f) 0f else 1f
        val refY = if (kotlin.math.abs(ay) < 0.9f) 1f else 0f
        var ux = ay * 0f - az * refY
        var uy = az * refX - ax * 0f
        var uz = ax * refY - ay * refX
        val uLen = sqrt(ux * ux + uy * uy + uz * uz).coerceAtLeast(1e-5f)
        ux /= uLen; uy /= uLen; uz /= uLen
        val vx = ay * uz - az * uy
        val vy = az * ux - ax * uz
        val vz = ax * uy - ay * ux

        for (i in 0 until segs) {
            val a0 = (i.toFloat() / segs) * (2f * PI.toFloat())
            val a1 = ((i + 1).toFloat() / segs) * (2f * PI.toFloat())
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)
            val n0x = ux * c0 + vx * s0; val n0y = uy * c0 + vy * s0; val n0z = uz * c0 + vz * s0
            val n1x = ux * c1 + vx * s1; val n1y = uy * c1 + vy * s1; val n1z = uz * c1 + vz * s1
            val v0 = vertex(x0 + n0x * radius, y0 + n0y * radius, z0 + n0z * radius, n0x, n0y, n0z, 0f, 0f, r, g, b, 1f, rough, metal, emission, matId)
            val v1 = vertex(x0 + n1x * radius, y0 + n1y * radius, z0 + n1z * radius, n1x, n1y, n1z, 1f, 0f, r, g, b, 1f, rough, metal, emission, matId)
            val v2 = vertex(x1 + n1x * radius, y1 + n1y * radius, z1 + n1z * radius, n1x, n1y, n1z, 1f, 1f, r, g, b, 1f, rough, metal, emission, matId)
            val v3 = vertex(x1 + n0x * radius, y1 + n0y * radius, z1 + n0z * radius, n0x, n0y, n0z, 0f, 1f, r, g, b, 1f, rough, metal, emission, matId)
            quad(v0, v1, v2, v3)
        }
    }

    /** Adds a torus lying in XZ plane (for petrol pickup ground halo & tire rims) */
    fun addTorusY(
        cx: Float, cy: Float, cz: Float,
        majorR: Float, minorR: Float,
        majorSegs: Int, minorSegs: Int,
        r: Float, g: Float, b: Float, a: Float = 1f,
        rough: Float = 0.25f, metal: Float = 0.6f, emission: Float = 0f, matId: Float = 0f
    ) {
        for (i in 0 until majorSegs) {
            val u0 = (i.toFloat() / majorSegs) * (2f * PI.toFloat())
            val u1 = ((i + 1).toFloat() / majorSegs) * (2f * PI.toFloat())
            val cu0 = cos(u0); val su0 = sin(u0)
            val cu1 = cos(u1); val su1 = sin(u1)
            for (j in 0 until minorSegs) {
                val v0 = (j.toFloat() / minorSegs) * (2f * PI.toFloat())
                val v1 = ((j + 1).toFloat() / minorSegs) * (2f * PI.toFloat())
                fun pt(cu: Float, su: Float, cv: Float, sv: Float): Int {
                    val rr = majorR + minorR * cv
                    val nx = cu * cv; val ny = sv; val nz = su * cv
                    return vertex(cx + rr * cu, cy + minorR * sv, cz + rr * su, nx, ny, nz, 0f, 0f, r, g, b, a, rough, metal, emission, matId)
                }
                val p00 = pt(cu0, su0, cos(v0), sin(v0))
                val p10 = pt(cu1, su1, cos(v0), sin(v0))
                val p11 = pt(cu1, su1, cos(v1), sin(v1))
                val p01 = pt(cu0, su0, cos(v1), sin(v1))
                quad(p00, p01, p11, p10)
            }
        }
    }

    /** Adds a stylized faceted rock / boulder with crisp lighting */
    fun addFacetedRock(
        cx: Float, cy: Float, cz: Float,
        sx: Float, sy: Float, sz: Float,
        seed: Float,
        r: Float, g: Float, b: Float,
        rough: Float = 0.90f, metal: Float = 0.04f, emission: Float = 0f, matId: Float = 0f
    ) {
        val rings = 4
        val sectors = 7
        fun rockPt(ring: Int, sec: Int): FloatArray {
            val phi = (ring.toFloat() / rings) * PI.toFloat()
            val theta = (sec.toFloat() / sectors) * 2f * PI.toFloat()
            val j = 0.78f + 0.42f * hash(seed + ring * 13.7f + (sec % sectors) * 7.3f)
            val sp = sin(phi)
            val x = sp * cos(theta) * sx * j
            val y = cos(phi) * sy * (0.85f + 0.25f * hash(seed + ring * 3.1f))
            val z = sp * sin(theta) * sz * j
            return floatArrayOf(cx + x, cy + y, cz + z)
        }
        for (rg in 0 until rings) {
            for (sc in 0 until sectors) {
                val p00 = rockPt(rg, sc)
                val p10 = rockPt(rg + 1, sc)
                val p11 = rockPt(rg + 1, sc + 1)
                val p01 = rockPt(rg, sc + 1)
                // Flat triangle face normals give gorgeous crisp angular rock facets!
                fun emitTri(a: FloatArray, b2: FloatArray, c: FloatArray) {
                    val ux = b2[0] - a[0]; val uy = b2[1] - a[1]; val uz = b2[2] - a[2]
                    val vx = c[0] - a[0]; val vy = c[1] - a[1]; val vz = c[2] - a[2]
                    var nx = uy * vz - uz * vy; var ny = uz * vx - ux * vz; var nz = ux * vy - uy * vx
                    val l = sqrt(nx * nx + ny * ny + nz * nz)
                    if (l < 1e-5f) return
                    nx /= l; ny /= l; nz /= l
                    val shade = 0.88f + 0.24f * (hash(seed + rg * 5f + sc * 2f))
                    val cr = (r * shade).coerceIn(0f, 1f)
                    val cg = (g * shade).coerceIn(0f, 1f)
                    val cb = (b * shade).coerceIn(0f, 1f)
                    val ia = vertex(a[0], a[1], a[2], nx, ny, nz, 0f, 0f, cr, cg, cb, 1f, rough, metal, emission, matId)
                    val ib = vertex(b2[0], b2[1], b2[2], nx, ny, nz, 1f, 0f, cr, cg, cb, 1f, rough, metal, emission, matId)
                    val ic = vertex(c[0], c[1], c[2], nx, ny, nz, 0.5f, 1f, cr, cg, cb, 1f, rough, metal, emission, matId)
                    tri(ia, ib, ic)
                }
                emitTri(p00, p10, p11)
                emitTri(p00, p11, p01)
            }
        }
    }

    private fun hash(n: Float): Float {
        val x = sin(n * 127.1f + 311.7f) * 43758.5453f
        return x - kotlin.math.floor(x)
    }
}
