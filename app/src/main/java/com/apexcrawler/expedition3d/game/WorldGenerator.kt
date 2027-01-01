package com.apexcrawler.expedition3d.game

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

data class SurfaceInfo(
    val type: String,
    val grip: Float,
    val drag: Float,
    val onEdge: Boolean,
    val isMud: Boolean
)

object WorldGenerator {
    fun hash1(n: Float): Float {
        val x = sin(n * 127.1f + 311.7f) * 43758.5453123f
        return x - floor(x)
    }

    fun getBiomeAtZ(z: Float): BiomeDef {
        val zz = z.coerceAtLeast(0f)
        val idx = (floor(zz / BIOME_LENGTH_Z).toInt()) % BIOMES.size
        return BIOMES[idx]
    }

    /** Returns pair of (currentBiome, nextBiome, blend 0..1 across final 56m of biome) */
    fun getBiomeBlendAtZ(z: Float): Triple<BiomeDef, BiomeDef, Float> {
        val zz = z.coerceAtLeast(0f)
        val curIdx = (floor(zz / BIOME_LENGTH_Z).toInt()) % BIOMES.size
        val nextIdx = (curIdx + 1) % BIOMES.size
        val mod = zz - floor(zz / BIOME_LENGTH_Z) * BIOME_LENGTH_Z
        val transitionLen = 56f
        val t = if (mod > BIOME_LENGTH_Z - transitionLen) {
            ((mod - (BIOME_LENGTH_Z - transitionLen)) / transitionLen).coerceIn(0f, 1f)
        } else 0f
        return Triple(BIOMES[curIdx], BIOMES[nextIdx], t)
    }

    fun getRoadCenterX(z: Float): Float {
        return sin(z * 0.022f) * 13.5f +
            sin(z * 0.047f + 1.2f) * 3.8f +
            cos(z * 0.008f) * 6.0f
    }

    fun getRoadWidthAtZ(z: Float): Float {
        val (b, nextB, t) = getBiomeBlendAtZ(z)
        return lerpF(b.roadWidth, nextB.roadWidth, t)
    }

    fun isMudPatchAtZ(z: Float): Boolean {
        val b = getBiomeAtZ(z)
        if (b.mudChance <= 0f) return false
        return sin(z * 0.065f) > 1.0f - b.mudChance * 2.1f
    }

    fun getRoadHeight(z: Float, xOff: Float = 0f): Float {
        val zz = z.coerceAtLeast(0f)
        var h = zz * 0.088f
        h += sin(zz * 0.045f) * 3.2f + sin(zz * 0.11f) * 1.1f
        h += sin(zz * 0.34f + xOff * 0.8f) * 0.30f
        h += cos(zz * 0.19f - xOff * 0.6f) * 0.19f
        // Flat smooth starting pad area at garage (Z=0..18)
        if (zz < 18f) {
            val t = zz / 18f
            h *= t * t * (3f - 2f * t)
        }
        return h
    }

    fun getSurfaceInfo(x: Float, z: Float): SurfaceInfo {
        val b = getBiomeAtZ(z)
        val cx = getRoadCenterX(z)
        val w = getRoadWidthAtZ(z)
        val dx = abs(x - cx)
        if (dx > w * 0.52f) {
            return SurfaceInfo("CLIFF EDGE", 0.60f, 0.15f, onEdge = true, isMud = false)
        }
        if (isMudPatchAtZ(z)) {
            return SurfaceInfo("DEEP MUD", 0.54f, 0.42f, onEdge = false, isMud = true)
        }
        return SurfaceInfo(b.surface, 1.0f, 0.0f, onEdge = false, isMud = false)
    }
}
