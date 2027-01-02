package com.apexcrawler.expedition3d.game

import com.apexcrawler.expedition3d.engine.Mesh
import com.apexcrawler.expedition3d.engine.MeshBuilder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

data class BoulderCollider(val x: Float, val z: Float, val r: Float)

data class FuelPickup(
    val x: Float,
    val y: Float,
    val z: Float,
    var collected: Boolean = false
)

class TerrainChunk(
    val id: Int,
    val terrainMesh: Mesh,
    val propsMesh: Mesh?,
    val lavaMesh: Mesh?,
    val waterMesh: Mesh?,
    val boulders: List<BoulderCollider>,
    val fuelPickup: FuelPickup?
) {
    fun destroy() {
        terrainMesh.destroy()
        propsMesh?.destroy()
        lavaMesh?.destroy()
        waterMesh?.destroy()
    }
}

/**
 * Streams high-detail terrain chunks with smooth biome blending, cliff drop-offs,
 * reflective guideposts, angular boulders, biome-specific landmarks (pine trees,
 * cacti/mesas, mud pools, volcanic basalt spires + molten lava fissures,
 * Everest glacier horns + expedition flag poles), and glowing 3D jerrycans!
 */
class ChunkManager {
    companion object {
        const val CHUNK_LEN = 42f
        const val CHUNKS_BEHIND = 2
        const val CHUNKS_AHEAD = 7
    }

    val activeChunks = LinkedHashMap<Int, TerrainChunk>()

    // Reusable static pickup & pedestal meshes created on GL thread
    var fuelCanMesh: Mesh? = null
    var fuelRingMesh: Mesh? = null
    var garagePadMesh: Mesh? = null
    var mountainRingMesh: Mesh? = null
    var skyDomeMesh: Mesh? = null
    var contactShadowMesh: Mesh? = null

    fun initStaticMeshes() {
        // High-detail beveled red jerrycan with handle + brass spout + emissive fuel stripe
        run {
            val mb = MeshBuilder(256)
            // Main body
            mb.addBox(0f, 0f, 0f, 0.96f, 1.18f, 0.50f, 0.90f, 0.14f, 0.11f, 1f, 0.28f, 0.45f, 0.35f, 2f)
            // Ribbed embossed sides
            mb.addBox(0f, -0.04f, 0.26f, 0.68f, 0.72f, 0.04f, 0.72f, 0.08f, 0.07f, 1f, 0.35f, 0.5f, 0.15f, 2f)
            mb.addBox(0f, -0.04f, -0.26f, 0.68f, 0.72f, 0.04f, 0.72f, 0.08f, 0.07f, 1f, 0.35f, 0.5f, 0.15f, 2f)
            // Glowing X cross emblem on both sides for instant visibility
            mb.addBox(0f, -0.04f, 0.285f, 0.42f, 0.10f, 0.02f, 1.0f, 0.85f, 0.25f, 1f, 0.2f, 0.1f, 2.2f, 0f)
            mb.addBox(0f, -0.04f, 0.285f, 0.10f, 0.42f, 0.02f, 1.0f, 0.85f, 0.25f, 1f, 0.2f, 0.1f, 2.2f, 0f)
            mb.addBox(0f, -0.04f, -0.285f, 0.42f, 0.10f, 0.02f, 1.0f, 0.85f, 0.25f, 1f, 0.2f, 0.1f, 2.2f, 0f)
            mb.addBox(0f, -0.04f, -0.285f, 0.10f, 0.42f, 0.02f, 1.0f, 0.85f, 0.25f, 1f, 0.2f, 0.1f, 2.2f, 0f)
            // Top carry handle
            mb.addPipe(-0.24f, 0.70f, 0f, 0.08f, 0.70f, 0f, 0.055f, 8, 0.92f, 0.18f, 0.12f, 0.3f, 0.4f, 0.3f)
            mb.addPipe(-0.24f, 0.59f, 0f, -0.24f, 0.70f, 0f, 0.055f, 8, 0.92f, 0.18f, 0.12f, 0.3f, 0.4f, 0.3f)
            mb.addPipe(0.08f, 0.59f, 0f, 0.08f, 0.70f, 0f, 0.055f, 8, 0.92f, 0.18f, 0.12f, 0.3f, 0.4f, 0.3f)
            // Brass filler neck & spout cap
            mb.addTubeY(0.28f, 0.72f, 0f, 0.13f, 0.11f, 0.28f, 12, 0.96f, 0.74f, 0.18f, 1f, 0.22f, 0.85f, 0.6f)
            fuelCanMesh = mb.build()
        }

        // Glowing golden halo ring underneath floating jerrycan
        run {
            val mb = MeshBuilder(256)
            mb.addTorusY(0f, -0.68f, 0f, 1.24f, 0.075f, 28, 10, 1.0f, 0.78f, 0.18f, 1f, 0.2f, 0.2f, 2.8f)
            mb.addTorusY(0f, -0.78f, 0f, 1.56f, 0.032f, 28, 8, 1.0f, 0.46f, 0.12f, 1f, 0.2f, 0.2f, 1.9f)
            fuelRingMesh = mb.build()
        }

        // Sleek illuminated Garage Showroom Turntable
        run {
            val mb = MeshBuilder(256)
            // Outer reflective showroom deck (grid shader matId=7)
            mb.addTubeY(0f, -0.26f, 0f, 16f, 16f, 0.16f, 40, 0.09f, 0.11f, 0.15f, 1f, 0.2f, 0.45f, 0f, 7f)
            // Raised brushed steel turntable pedestal
            mb.addTubeY(0f, -0.10f, 0f, 4.75f, 4.55f, 0.22f, 40, 0.16f, 0.19f, 0.25f, 1f, 0.28f, 0.70f, 0f, 0f)
            // Glowing orange perimeter ring
            mb.addTorusY(0f, 0.02f, 0f, 4.62f, 0.065f, 48, 8, 1.0f, 0.45f, 0.10f, 1f, 0.2f, 0.3f, 2.6f)
            // Subtle inner recessed ring
            mb.addTorusY(0f, 0.02f, 0f, 3.65f, 0.028f, 48, 6, 0.25f, 0.72f, 0.98f, 1f, 0.2f, 0.3f, 1.2f)
            garagePadMesh = mb.build()
        }

        // Distant dramatic mountain range silhouette ring (follows camera XZ!)
        run {
            val mb = MeshBuilder(512)
            val segs = 72
            val innerR = 250f
            val baseY = -48f
            for (i in 0 until segs) {
                val a0 = (i.toFloat() / segs) * (2f * PI.toFloat())
                val a1 = ((i + 1).toFloat() / segs) * (2f * PI.toFloat())
                val am = (a0 + a1) * 0.5f
                val hPeak = 44f +
                    abs(sin(am * 3f + 0.4f)) * 46f +
                    abs(sin(am * 7f + 1.8f)) * 28f +
                    WorldGenerator.hash1(i * 11.7f) * 26f
                val rMid = innerR + (WorldGenerator.hash1(i * 5.3f) - 0.5f) * 22f
                val x0 = cos(a0) * innerR; val z0 = sin(a0) * innerR
                val x1 = cos(a1) * innerR; val z1 = sin(a1) * innerR
                val xm = cos(am) * rMid;   val zm = sin(am) * rMid
                val shade = 0.78f + 0.22f * WorldGenerator.hash1(i * 3.1f)
                val v0 = mb.vertex(x0, baseY, z0, 0f, 0.4f, 0f, 0f, 0f, 0.22f * shade, 0.26f * shade, 0.33f * shade, 1f, 0.96f, 0.0f, 0f, 8f)
                val v1 = mb.vertex(x1, baseY, z1, 0f, 0.4f, 0f, 1f, 0f, 0.22f * shade, 0.26f * shade, 0.33f * shade, 1f, 0.96f, 0.0f, 0f, 8f)
                val vm = mb.vertex(xm, hPeak, zm, 0f, 0.9f, 0f, 0.5f, 1f, 0.38f * shade, 0.43f * shade, 0.52f * shade, 1f, 0.96f, 0.0f, 0f, 8f)
                mb.tri(v0, vm, v1)
            }
            mountainRingMesh = mb.build()
        }

        // Sky dome sphere
        run {
            val mb = MeshBuilder(512)
            val rings = 16; val sectors = 24
            val r = 10f
            for (rg in 0 until rings) {
                for (sc in 0 until sectors) {
                    val p0 = (rg.toFloat() / rings) * PI.toFloat()
                    val p1 = ((rg + 1).toFloat() / rings) * PI.toFloat()
                    val t0 = (sc.toFloat() / sectors) * 2f * PI.toFloat()
                    val t1 = ((sc + 1).toFloat() / sectors) * 2f * PI.toFloat()
                    fun sv(p: Float, t: Float) = mb.vertex(
                        sin(p) * cos(t) * r, cos(p) * r, sin(p) * sin(t) * r,
                        0f, 1f, 0f, 0f, 0f, 1f, 1f, 1f
                    )
                    val a = sv(p0, t0); val b = sv(p1, t0); val c = sv(p1, t1); val d = sv(p0, t1)
                    mb.quad(a, d, c, b)
                }
            }
            skyDomeMesh = mb.build()
        }

        // Soft Contact Ambient Occlusion shadow quad underneath vehicle
        run {
            val mb = MeshBuilder(16)
            val hw = 1.65f; val hl = 2.65f
            val a = mb.vertex(-hw, 0f, -hl, 0f, 1f, 0f, 0f, 0f, 0.0f, 0.0f, 0.0f, 0.56f)
            val b = mb.vertex( hw, 0f, -hl, 0f, 1f, 0f, 1f, 0f, 0.0f, 0.0f, 0.0f, 0.56f)
            val c = mb.vertex( hw, 0f,  hl, 0f, 1f, 0f, 1f, 1f, 0.0f, 0.0f, 0.0f, 0.56f)
            val d = mb.vertex(-hw, 0f,  hl, 0f, 1f, 0f, 0f, 1f, 0.0f, 0.0f, 0.0f, 0.56f)
            mb.quad(a, d, c, b)
            contactShadowMesh = mb.build()
        }
    }

    fun update(centerZ: Float) {
        val curId = floor(centerZ / CHUNK_LEN).toInt()
        val minId = (curId - CHUNKS_BEHIND).coerceAtLeast(0)
        val maxId = curId + CHUNKS_AHEAD
        for (id in minId..maxId) {
            if (!activeChunks.containsKey(id)) {
                activeChunks[id] = buildChunk(id)
            }
        }
        val toRemove = activeChunks.keys.filter { it < minId || it > maxId }
        for (id in toRemove) {
            activeChunks.remove(id)?.destroy()
        }
    }

    fun clear() {
        for (c in activeChunks.values) c.destroy()
        activeChunks.clear()
    }

    fun destroyAll() {
        clear()
        fuelCanMesh?.destroy(); fuelCanMesh = null
        fuelRingMesh?.destroy(); fuelRingMesh = null
        garagePadMesh?.destroy(); garagePadMesh = null
        mountainRingMesh?.destroy(); mountainRingMesh = null
        skyDomeMesh?.destroy(); skyDomeMesh = null
        contactShadowMesh?.destroy(); contactShadowMesh = null
    }

    private fun buildChunk(chunkId: Int): TerrainChunk {
        val z0 = chunkId * CHUNK_LEN
        val segZ = 22
        val segX = 18
        val stride = segX + 1

        val posX = FloatArray((segZ + 1) * stride)
        val posY = FloatArray((segZ + 1) * stride)
        val posZ = FloatArray((segZ + 1) * stride)
        val colR = FloatArray((segZ + 1) * stride)
        val colG = FloatArray((segZ + 1) * stride)
        val colB = FloatArray((segZ + 1) * stride)
        val rough = FloatArray((segZ + 1) * stride)

        val mudR = 0.25f; val mudG = 0.17f; val mudB = 0.10f

        for (iz in 0..segZ) {
            val z = z0 + (iz.toFloat() / segZ) * CHUNK_LEN
            val (b, nextB, blend) = WorldGenerator.getBiomeBlendAtZ(z)
            val roadHalf = lerpF(b.roadWidth, nextB.roadWidth, blend) * 0.5f
            val fullHalf = roadHalf * 2.85f
            val cx = WorldGenerator.getRoadCenterX(z)
            val isMud = WorldGenerator.isMudPatchAtZ(z)

            val gR = lerpF(intToR(b.groundColor), intToR(nextB.groundColor), blend)
            val gG = lerpF(intToG(b.groundColor), intToG(nextB.groundColor), blend)
            val gB = lerpF(intToB(b.groundColor), intToB(nextB.groundColor), blend)

            val trR = lerpF(intToR(b.roadTrackColor), intToR(nextB.roadTrackColor), blend)
            val trG = lerpF(intToG(b.roadTrackColor), intToG(nextB.roadTrackColor), blend)
            val trB = lerpF(intToB(b.roadTrackColor), intToB(nextB.roadTrackColor), blend)

            val eR = lerpF(intToR(b.edgeColor), intToR(nextB.edgeColor), blend)
            val eG = lerpF(intToG(b.edgeColor), intToG(nextB.edgeColor), blend)
            val eB = lerpF(intToB(b.edgeColor), intToB(nextB.edgeColor), blend)

            for (ix in 0..segX) {
                val u = (ix.toFloat() / segX) * 2f - 1f
                val xOff = u * fullHalf
                var y = WorldGenerator.getRoadHeight(z, xOff)

                // Slight twin tire-track depression on road center
                val absOff = abs(xOff)
                if (absOff < roadHalf) {
                    val rut = kotlin.math.exp(-((absOff - 1.15f) * (absOff - 1.15f)) * 1.4f)
                    y -= rut * 0.08f
                } else {
                    // Dramatic jagged cliff drop-off past road edge
                    val excess = absOff - roadHalf
                    y -= excess * excess * 0.14f + sin(z * 0.18f + ix * 1.3f) * 0.65f
                }

                val k = iz * stride + ix
                posX[k] = cx + xOff
                posY[k] = y
                posZ[k] = z

                // Rich color blend: worn tire tracks, verge gravel, deep mud, dramatic rocky cliffs
                if (absOff <= roadHalf) {
                    val edgeFactor = ((absOff - roadHalf * 0.72f) / (roadHalf * 0.28f)).coerceIn(0f, 1f)
                    val trackWear = (1f - abs(absOff - 1.15f) / 1.4f).coerceIn(0f, 1f) * 0.55f
                    var rr = lerpF(gR, trR, trackWear)
                    var gg = lerpF(gG, trG, trackWear)
                    var bb = lerpF(gB, trB, trackWear)
                    // Darken verge shoulder
                    rr = lerpF(rr, eR, edgeFactor * 0.45f)
                    gg = lerpF(gg, eG, edgeFactor * 0.45f)
                    bb = lerpF(bb, eB, edgeFactor * 0.45f)
                    var rgh = if (b.id == "everest") 0.72f else 0.88f

                    if (isMud && absOff < roadHalf * 0.88f) {
                        val mAmt = (1f - absOff / (roadHalf * 0.88f)).coerceIn(0.35f, 0.92f)
                        rr = lerpF(rr, mudR, mAmt)
                        gg = lerpF(gg, mudG, mAmt)
                        bb = lerpF(bb, mudB, mAmt)
                        rgh = 0.24f
                    }
                    colR[k] = rr; colG[k] = gg; colB[k] = bb; rough[k] = rgh
                } else {
                    val slopeShade = (0.76f + 0.28f * WorldGenerator.hash1(z * 0.7f + ix * 3.1f))
                    colR[k] = (eR * slopeShade).coerceIn(0f, 1f)
                    colG[k] = (eG * slopeShade).coerceIn(0f, 1f)
                    colB[k] = (eB * slopeShade).coerceIn(0f, 1f)
                    rough[k] = 0.94f
                }
            }
        }

        // Smooth averaged vertex normals for lush lighting
        val normX = FloatArray(posX.size)
        val normY = FloatArray(posX.size)
        val normZ = FloatArray(posX.size)
        for (iz in 0 until segZ) {
            for (ix in 0 until segX) {
                val a = iz * stride + ix
                val b = a + 1
                val c = a + stride
                val d = c + 1
                fun accum(i0: Int, i1: Int, i2: Int) {
                    val ux = posX[i1] - posX[i0]; val uy = posY[i1] - posY[i0]; val uz = posZ[i1] - posZ[i0]
                    val vx = posX[i2] - posX[i0]; val vy = posY[i2] - posY[i0]; val vz = posZ[i2] - posZ[i0]
                    val nx = uy * vz - uz * vy
                    val ny = uz * vx - ux * vz
                    val nz = ux * vy - uy * vx
                    normX[i0] += nx; normY[i0] += ny; normZ[i0] += nz
                    normX[i1] += nx; normY[i1] += ny; normZ[i1] += nz
                    normX[i2] += nx; normY[i2] += ny; normZ[i2] += nz
                }
                accum(a, c, b)
                accum(b, c, d)
            }
        }

        val tb = MeshBuilder((segZ + 1) * stride)
        for (k in posX.indices) {
            val l = sqrt(normX[k] * normX[k] + normY[k] * normY[k] + normZ[k] * normZ[k]).coerceAtLeast(1e-5f)
            val ix = k % stride; val iz = k / stride
            tb.vertex(
                posX[k], posY[k], posZ[k],
                normX[k] / l, normY[k] / l, normZ[k] / l,
                ix.toFloat() / segX, iz.toFloat() / segZ,
                colR[k], colG[k], colB[k], 1f,
                rough[k], 0.04f, 0f, 1f // matId=1 terrain!
            )
        }
        for (iz in 0 until segZ) {
            for (ix in 0 until segX) {
                val a = iz * stride + ix
                val b = a + 1
                val c = a + stride
                val d = c + 1
                tb.tri(a, c, b)
                tb.tri(b, c, d)
            }
        }
        val terrainMesh = tb.build()

        // ----- Build Props Mesh (markers, boulders, trees, cacti, spires, glacier horns) -----
        val pb = MeshBuilder(512)
        val lavaBuilder = MeshBuilder(64)
        val waterBuilder = MeshBuilder(64)
        val boulders = ArrayList<BoulderCollider>()

        val bMid = WorldGenerator.getBiomeAtZ(z0 + CHUNK_LEN * 0.5f)
        val mkR = intToR(bMid.markerColor)
        val mkG = intToG(bMid.markerColor)
        val mkB = intToB(bMid.markerColor)

        // Overhead steel Biome Welcome Gantry Arch right at each biome entrance!
        val zEnd = z0 + CHUNK_LEN
        val archBiomeIdx = floor(zEnd / BIOME_LENGTH_Z).toInt()
        val archZ = archBiomeIdx * BIOME_LENGTH_Z
        if (archBiomeIdx >= 1 && archZ >= z0 && archZ < zEnd) {
            val acx = WorldGenerator.getRoadCenterX(archZ)
            val ahw = WorldGenerator.getRoadWidthAtZ(archZ) * 0.5f + 0.35f
            val ayL = WorldGenerator.getRoadHeight(archZ, -ahw)
            val ayR = WorldGenerator.getRoadHeight(archZ, ahw)
            val topY = maxOf(ayL, ayR) + 6.8f
            val ab = BIOMES[archBiomeIdx % BIOMES.size]
            val ar = intToR(ab.markerColor); val ag = intToG(ab.markerColor); val abC = intToB(ab.markerColor)
            // Twin steel lattice columns
            pb.addBox(acx - ahw, (ayL + topY) * 0.5f, archZ, 0.45f, topY - ayL, 0.45f, 0.16f, 0.19f, 0.23f, 1f, 0.35f, 0.80f)
            pb.addBox(acx + ahw, (ayR + topY) * 0.5f, archZ, 0.45f, topY - ayR, 0.45f, 0.16f, 0.19f, 0.23f, 1f, 0.35f, 0.80f)
            // Overhead gantry truss beam + glowing LED accent stripe!
            pb.addBox(acx, topY, archZ, ahw * 2f + 0.9f, 0.92f, 0.72f, 0.13f, 0.16f, 0.21f, 1f, 0.32f, 0.82f)
            pb.addBox(acx, topY - 0.14f, archZ - 0.39f, ahw * 1.85f, 0.24f, 0.08f, ar, ag, abC, 1f, 0.15f, 0.1f, 3.8f)
            pb.addBox(acx, topY + 0.38f, archZ - 0.39f, ahw * 1.85f, 0.14f, 0.08f, ar, ag, abC, 1f, 0.15f, 0.1f, 2.8f)
            // Twin vertical glowing strip beacons on columns
            pb.addBox(acx - ahw, (ayL + topY) * 0.5f, archZ - 0.26f, 0.14f, topY - ayL - 1.2f, 0.08f, ar, ag, abC, 1f, 0.15f, 0.1f, 2.6f)
            pb.addBox(acx + ahw, (ayR + topY) * 0.5f, archZ - 0.26f, 0.14f, topY - ayR - 1.2f, 0.08f, ar, ag, abC, 1f, 0.15f, 0.1f, 2.6f)
        }

        // Glowing roadside cliff guideposts + connected steel guardrail cables every 8.4m
        var mz = z0 + 4.2f
        val railStep = 8.4f
        while (mz < z0 + CHUNK_LEN) {
            val cx = WorldGenerator.getRoadCenterX(mz)
            val hw = WorldGenerator.getRoadWidthAtZ(mz) * 0.5f
            val nextMz = mz + railStep
            val nextCx = WorldGenerator.getRoadCenterX(nextMz)
            val nextHw = WorldGenerator.getRoadWidthAtZ(nextMz) * 0.5f
            for (side in -1..1 step 2) {
                val xOff = side * (hw - 0.14f)
                val py = WorldGenerator.getRoadHeight(mz, xOff)
                // Dark steel post
                pb.addBox(cx + xOff, py + 0.52f, mz, 0.17f, 1.05f, 0.17f, 0.18f, 0.21f, 0.26f, 1f, 0.42f, 0.74f)
                // Bright glowing reflective beacon top
                pb.addBox(cx + xOff, py + 1.08f, mz, 0.25f, 0.36f, 0.25f, mkR, mkG, mkB, 1f, 0.18f, 0.1f, 2.8f)
                // Thin steel guardrail pipe connecting posts along outer edge
                val nxOff = side * (nextHw - 0.14f)
                val npy = WorldGenerator.getRoadHeight(nextMz, nxOff)
                pb.addPipe(cx + xOff, py + 0.56f, mz, nextCx + nxOff, npy + 0.56f, nextMz, 0.045f, 5, 0.54f, 0.58f, 0.64f, 0.35f, 0.80f)
                // Expedition prayer flags on Everest!
                if (bMid.id == "everest" && side == 1) {
                    val fCol = ((mz.toInt() / 8) % 3)
                    val (fr, fg, fb) = when (fCol) {
                        0 -> Triple(0.95f, 0.25f, 0.22f)
                        1 -> Triple(0.98f, 0.80f, 0.16f)
                        else -> Triple(0.18f, 0.62f, 0.98f)
                    }
                    pb.addBox(cx + xOff - 0.35f, py + 1.32f, mz, 0.46f, 0.24f, 0.04f, fr, fg, fb, 1f, 0.85f, 0.0f, 0.18f)
                }
            }
            mz += railStep
        }

        // Boulders on the road & verges
        val eR = intToR(bMid.edgeColor)
        val eG = intToG(bMid.edgeColor)
        val eB = intToB(bMid.edgeColor)
        val rockCount = (2 + bMid.rockDensity * 4.5f).toInt()
        for (i in 0 until rockCount) {
            val seed = chunkId * 23f + i * 7.3f
            val rz = z0 + 4f + WorldGenerator.hash1(seed) * (CHUNK_LEN - 8f)
            if (rz < 22f) continue
            val hw = WorldGenerator.getRoadWidthAtZ(rz) * 0.5f
            val onEdge = WorldGenerator.hash1(seed + 1.1f) > 0.34f
            val side = if (WorldGenerator.hash1(seed + 2.2f) > 0.5f) 1f else -1f
            val xOff = if (onEdge) {
                side * hw * (0.64f + WorldGenerator.hash1(seed + 3.3f) * 0.28f)
            } else {
                (WorldGenerator.hash1(seed + 4.4f) - 0.5f) * hw * 1.12f
            }
            val rx = WorldGenerator.getRoadCenterX(rz) + xOff
            val rad = 0.52f + WorldGenerator.hash1(seed + 5.5f) * 0.78f
            val ry = WorldGenerator.getRoadHeight(rz, xOff) + rad * 0.22f
            val rr = (eR * 1.18f + 0.06f).coerceIn(0f, 1f)
            val rg = (eG * 1.15f + 0.05f).coerceIn(0f, 1f)
            val rb = (eB * 1.15f + 0.05f).coerceIn(0f, 1f)
            pb.addFacetedRock(rx, ry, rz, rad * 1.18f, rad * 0.72f, rad * 1.05f, seed, rr, rg, rb, 0.90f, 0.04f)
            boulders.add(BoulderCollider(rx, rz, rad * 0.74f))
        }

        // Lush biome-specific scenic roadside props outside the cliff edge!
        val propCount = 10
        for (i in 0 until propCount) {
            val seed = chunkId * 41f + i * 13.9f
            val pz = z0 + 3f + WorldGenerator.hash1(seed) * (CHUNK_LEN - 6f)
            val hw = WorldGenerator.getRoadWidthAtZ(pz) * 0.5f
            val side = if (i % 2 == 0) 1f else -1f
            val xOff = side * (hw + 2.8f + WorldGenerator.hash1(seed + 2.4f) * 8.5f)
            val px = WorldGenerator.getRoadCenterX(pz) + xOff
            val excess = abs(xOff) - hw
            val py = WorldGenerator.getRoadHeight(pz, xOff) - excess * excess * 0.14f + 0.35f
            val scale = 0.85f + WorldGenerator.hash1(seed + 4.7f) * 1.1f

            when (bMid.id) {
                "alpine", "mud" -> {
                    // Multi-tier conifer pine tree!
                    val trunkH = 1.6f * scale
                    pb.addTubeY(px, py + trunkH * 0.5f, pz, 0.24f * scale, 0.14f * scale, trunkH, 7, 0.28f, 0.18f, 0.11f, 1f, 0.92f, 0.0f)
                    val g1 = 0.28f + WorldGenerator.hash1(seed + 6f) * 0.10f
                    pb.addTubeY(px, py + trunkH + 0.8f * scale, pz, 1.55f * scale, 0.15f * scale, 2.2f * scale, 7, 0.09f, g1, 0.14f, 1f, 0.86f, 0.0f)
                    pb.addTubeY(px, py + trunkH + 2.1f * scale, pz, 1.18f * scale, 0.10f * scale, 2.0f * scale, 7, 0.11f, g1 + 0.06f, 0.16f, 1f, 0.84f, 0.0f)
                    pb.addTubeY(px, py + trunkH + 3.2f * scale, pz, 0.78f * scale, 0.0f, 1.65f * scale, 7, 0.13f, g1 + 0.11f, 0.19f, 1f, 0.82f, 0.0f)
                }
                "boulders" -> {
                    // Stacked granite rock pillar formation
                    pb.addFacetedRock(px, py + 1.2f * scale, pz, 1.8f * scale, 2.2f * scale, 1.7f * scale, seed, 0.42f, 0.37f, 0.31f, 0.92f, 0.04f)
                    pb.addFacetedRock(px, py + 3.1f * scale, pz, 1.2f * scale, 1.4f * scale, 1.1f * scale, seed + 5f, 0.49f, 0.44f, 0.36f, 0.90f, 0.04f)
                }
                "canyon" -> {
                    // Alternating sandstone mesa pillar & saguaro cactus!
                    if (i % 3 == 0) {
                        pb.addTubeY(px, py + 2.4f * scale, pz, 2.2f * scale, 1.6f * scale, 5.2f * scale, 6, 0.68f, 0.36f, 0.21f, 1f, 0.92f, 0.03f)
                        pb.addTubeY(px, py + 5.1f * scale, pz, 1.9f * scale, 1.55f * scale, 0.7f * scale, 6, 0.76f, 0.44f, 0.26f, 1f, 0.90f, 0.03f)
                    } else {
                        pb.addTubeY(px, py + 1.6f * scale, pz, 0.26f * scale, 0.22f * scale, 3.2f * scale, 8, 0.24f, 0.48f, 0.21f, 1f, 0.82f, 0.0f)
                        pb.addPipe(px, py + 1.6f * scale, pz, px + 0.65f * scale, py + 1.75f * scale, pz, 0.16f * scale, 7, 0.24f, 0.48f, 0.21f, 0.82f, 0f)
                        pb.addPipe(px + 0.65f * scale, py + 1.75f * scale, pz, px + 0.65f * scale, py + 2.55f * scale, pz, 0.15f * scale, 7, 0.24f, 0.48f, 0.21f, 0.82f, 0f)
                    }
                }
                "volcanic" -> {
                    // Jagged obsidian basalt spire + glowing lava pool at base!
                    pb.addTubeY(px, py + 2.4f * scale, pz, 1.35f * scale, 0.14f * scale, 5.4f * scale, 6, 0.13f, 0.10f, 0.11f, 1f, 0.42f, 0.25f)
                    if (i % 2 == 0) {
                        lavaBuilder.addTubeY(px - side * 1.4f, py - 0.1f, pz, 2.2f * scale, 2.2f * scale, 0.12f, 10, 1.0f, 0.35f, 0.06f, 1f, 0.2f, 0f, 2.5f, 6f)
                    }
                }
                "everest" -> {
                    // Translucent-looking sharp glacier ice spire!
                    pb.addTubeY(px, py + 2.3f * scale, pz, 1.55f * scale, 0.08f * scale, 5.1f * scale, 5, 0.64f, 0.84f, 0.98f, 1f, 0.16f, 0.12f, 0.08f)
                    pb.addFacetedRock(px + side * 0.9f, py + 0.5f, pz, 1.2f * scale, 0.9f * scale, 1.1f * scale, seed, 0.86f, 0.92f, 0.98f, 0.72f, 0.05f)
                }
            }
        }

        // Shallow reflective mud/water pools in Mud & River Gorge
        if (bMid.id == "mud" && WorldGenerator.isMudPatchAtZ(z0 + CHUNK_LEN * 0.5f)) {
            val wz = z0 + CHUNK_LEN * 0.5f
            val wcx = WorldGenerator.getRoadCenterX(wz)
            val wy = WorldGenerator.getRoadHeight(wz, 0f) + 0.03f
            waterBuilder.addBox(wcx, wy, wz, bMid.roadWidth * 0.72f, 0.06f, 11.5f, 0.18f, 0.26f, 0.22f, 0.85f, 0.08f, 0.15f, 0f, 5f)
        }

        // Glowing 3D Petrol Jerrycan every 2 chunks
        var pickup: FuelPickup? = null
        if (chunkId >= 1 && chunkId % 2 == 1) {
            val fz = z0 + 10f + WorldGenerator.hash1(chunkId * 31.7f) * (CHUNK_LEN - 20f)
            val hw = WorldGenerator.getRoadWidthAtZ(fz) * 0.5f
            val xOff = (WorldGenerator.hash1(chunkId * 13.3f) - 0.5f) * hw * 0.90f
            val fx = WorldGenerator.getRoadCenterX(fz) + xOff
            val fy = WorldGenerator.getRoadHeight(fz, xOff) + 1.08f
            pickup = FuelPickup(fx, fy, fz)
        }

        val propsMesh = if (pb.currentVertexCount() > 0) pb.build() else null
        val lavaMesh = if (lavaBuilder.currentVertexCount() > 0) lavaBuilder.build() else null
        val waterMesh = if (waterBuilder.currentVertexCount() > 0) waterBuilder.build() else null

        return TerrainChunk(chunkId, terrainMesh, propsMesh, lavaMesh, waterMesh, boulders, pickup)
    }
}
