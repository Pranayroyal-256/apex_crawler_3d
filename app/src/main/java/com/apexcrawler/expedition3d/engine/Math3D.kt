package com.apexcrawler.expedition3d.engine

import android.opengl.Matrix
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object Mat4 {
    fun identity(out: FloatArray = FloatArray(16)): FloatArray {
        Matrix.setIdentityM(out, 0)
        return out
    }

    fun multiply(out: FloatArray, a: FloatArray, b: FloatArray) {
        Matrix.multiplyMM(out, 0, a, 0, b, 0)
    }

    fun perspective(out: FloatArray, fovDeg: Float, aspect: Float, near: Float, far: Float) {
        Matrix.perspectiveM(out, 0, fovDeg, aspect, near, far)
    }

    fun ortho(out: FloatArray, left: Float, right: Float, bottom: Float, top: Float, near: Float, far: Float) {
        Matrix.orthoM(out, 0, left, right, bottom, top, near, far)
    }

    fun lookAt(
        out: FloatArray,
        eyeX: Float, eyeY: Float, eyeZ: Float,
        cx: Float, cy: Float, cz: Float,
        upX: Float = 0f, upY: Float = 1f, upZ: Float = 0f
    ) {
        Matrix.setLookAtM(out, 0, eyeX, eyeY, eyeZ, cx, cy, cz, upX, upY, upZ)
    }

    /** Right-handed YXZ Euler transform (matching Three.js order 'YXZ') */
    fun setTRS_YXZ(
        out: FloatArray,
        tx: Float, ty: Float, tz: Float,
        pitchX: Float, yawY: Float, rollZ: Float,
        sx: Float = 1f, sy: Float = 1f, sz: Float = 1f
    ) {
        val cx = cos(pitchX); val sxr = sin(pitchX)
        val cy = cos(yawY);   val syr = sin(yawY)
        val cz = cos(rollZ);  val szr = sin(rollZ)

        // R = Ry * Rx * Rz
        val r00 = cy * cz + syr * sxr * szr
        val r01 = cz * syr * sxr - cy * szr
        val r02 = cx * syr

        val r10 = cx * szr
        val r11 = cx * cz
        val r12 = -sxr

        val r20 = cy * sxr * szr - cz * syr
        val r21 = syr * szr + cy * cz * sxr
        val r22 = cy * cx

        out[0] = r00 * sx; out[4] = r01 * sy; out[8]  = r02 * sz; out[12] = tx
        out[1] = r10 * sx; out[5] = r11 * sy; out[9]  = r12 * sz; out[13] = ty
        out[2] = r20 * sx; out[6] = r21 * sy; out[10] = r22 * sz; out[14] = tz
        out[3] = 0f;       out[7] = 0f;       out[11] = 0f;       out[15] = 1f
    }

    fun normalMatrixFrom(outMat3: FloatArray, m: FloatArray) {
        // Compute inverse-transpose of upper-left 3x3 of column-major 4x4 matrix
        val a00 = m[0]; val a01 = m[4]; val a02 = m[8]
        val a10 = m[1]; val a11 = m[5]; val a12 = m[9]
        val a20 = m[2]; val a21 = m[6]; val a22 = m[10]

        val c00 = a11 * a22 - a12 * a21
        val c01 = a12 * a20 - a10 * a22
        val c02 = a10 * a21 - a11 * a20
        val det = a00 * c00 + a01 * c01 + a02 * c02
        if (kotlin.math.abs(det) < 1e-8f) {
            outMat3[0] = 1f; outMat3[3] = 0f; outMat3[6] = 0f
            outMat3[1] = 0f; outMat3[4] = 1f; outMat3[7] = 0f
            outMat3[2] = 0f; outMat3[5] = 0f; outMat3[8] = 1f
            return
        }
        val inv = 1f / det
        // Stored column-major transpose of adjugate * inv
        outMat3[0] = c00 * inv
        outMat3[1] = (a02 * a21 - a01 * a22) * inv
        outMat3[2] = (a01 * a12 - a02 * a11) * inv

        outMat3[3] = c01 * inv
        outMat3[4] = (a00 * a22 - a02 * a20) * inv
        outMat3[5] = (a02 * a10 - a00 * a12) * inv

        outMat3[6] = c02 * inv
        outMat3[7] = (a01 * a20 - a00 * a21) * inv
        outMat3[8] = (a00 * a11 - a01 * a10) * inv
    }

    fun vecNormalize(x: Float, y: Float, z: Float): FloatArray {
        val len = sqrt(x * x + y * y + z * z).coerceAtLeast(1e-6f)
        return floatArrayOf(x / len, y / len, z / len)
    }
}
