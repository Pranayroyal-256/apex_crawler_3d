package com.apexcrawler.expedition3d.game

import com.apexcrawler.expedition3d.engine.Mesh
import com.apexcrawler.expedition3d.engine.MeshBuilder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class VehicleMeshes(
    val chassisMesh: Mesh,
    val wheelMesh: Mesh,
    val axleMesh: Mesh,
    val flameMesh: Mesh,
    val headlightConeMesh: Mesh,
    val wheelOffsetX: Float,
    val wheelOffsetZ: Float,
    val wheelRadius: Float,
    val chassisOffsetY: Float
) {
    fun destroy() {
        chassisMesh.destroy()
        wheelMesh.destroy()
        axleMesh.destroy()
        flameMesh.destroy()
        headlightConeMesh.destroy()
    }
}

/**
 * Builds ultra-detailed procedural 3D off-road vehicle rigs:
 *   - 3 distinct sculpted chassis (Crawler SUV, Pickup Overland, Open-frame Rock Buggy)
 *   - Sloped windshields, flared fenders, radiator grille, tow hooks, spare tire,
 *     side mirrors, headlights, brake lights, dual coilover shocks & solid axles
 *   - True knobby treaded tires with 6-spoke beadlock alloy rims + brake discs + red calipers
 *   - All 5 toggleable add-ons (Bullbar/Winch, Roll Cage, Roof Rack + LED Light Bar, Dual Stacks, NOS)
 */
object VehicleBuilder {

    fun build(cfg: VehicleConfig): VehicleMeshes {
        val body = cfg.bodyDef()
        val tire = cfg.tireDef()
        val susp = cfg.suspensionDef()

        val pR = intToR(cfg.color)
        val pG = intToG(cfg.color)
        val pB = intToB(cfg.color)

        val mb = MeshBuilder(1024)
        val w = body.width
        val l = body.length
        val h = body.height

        // Helper constants for chassis materials
        val darkR = 0.08f; val darkG = 0.10f; val darkB = 0.13f
        val chromeR = 0.80f; val chromeG = 0.83f; val chromeB = 0.88f
        val glassR = 0.05f; val glassG = 0.09f; val glassB = 0.14f

        // Heavy-duty ladder frame + front & rear aluminum skid plates
        mb.addBox(0f, -0.06f, 0f, w * 0.72f, 0.24f, l * 0.94f, darkR, darkG, darkB, 1f, 0.62f, 0.55f)
        mb.addTaperedBox(0f, -0.14f, l * 0.44f, w * 0.52f, 0.55f, w * 0.56f, 0.30f, 0.16f, 0.22f, chromeR * 0.78f, chromeG * 0.78f, chromeB * 0.78f, 1f, 0.32f, 0.85f, 0f, 0f)
        // Side rock sliders
        for (s in -1..1 step 2) {
            mb.addPipe(s * (w * 0.50f), 0.02f, -l * 0.28f, s * (w * 0.50f), 0.02f, l * 0.28f, 0.055f, 8, darkR, darkG, darkB, 0.45f, 0.72f)
        }

        // Main sculpted metallic body shell (clearcoat matId=2!)
        if (body.id == "buggy") {
            // Low-slung rock-bouncer buggy tub + raked hood + exposed tubular rear cage
            mb.addTaperedBox(0f, 0.28f, 0.1f, w * 0.88f, l * 0.86f, w * 0.78f, l * 0.74f, 0.48f, -0.08f, pR, pG, pB, 1f, 0.26f, 0.42f, 0f, 2f)
            // Power bulge hood
            mb.addTaperedBox(0f, 0.56f, l * 0.26f, w * 0.52f, l * 0.38f, w * 0.38f, l * 0.28f, 0.18f, -0.08f, pR * 0.92f, pG * 0.92f, pB * 0.92f, 1f, 0.25f, 0.45f, 0f, 2f)
            // Open tubular buggy frame A/B/C pillars
            for (s in -1..1 step 2) {
                val sx = s * (w * 0.38f)
                mb.addPipe(sx, 0.50f, l * 0.16f, sx * 0.88f, 1.18f, -0.10f, 0.052f, 8, pR * 0.9f, pG * 0.9f, pB * 0.9f, 0.28f, 0.6f)
                mb.addPipe(sx * 0.88f, 1.18f, -0.10f, sx * 0.88f, 1.16f, -0.95f, 0.052f, 8, pR * 0.9f, pG * 0.9f, pB * 0.9f, 0.28f, 0.6f)
                mb.addPipe(sx * 0.88f, 1.16f, -0.95f, sx, 0.52f, -l * 0.40f, 0.052f, 8, pR * 0.9f, pG * 0.9f, pB * 0.9f, 0.28f, 0.6f)
            }
            // Roof crossbars
            mb.addPipe(-w * 0.33f, 1.18f, -0.10f, w * 0.33f, 1.18f, -0.10f, 0.048f, 8, darkR, darkG, darkB, 0.4f, 0.7f)
            mb.addPipe(-w * 0.33f, 1.16f, -0.95f, w * 0.33f, 1.16f, -0.95f, 0.048f, 8, darkR, darkG, darkB, 0.4f, 0.7f)
            // Exposed rear V-engine block
            mb.addBox(0f, 0.62f, -l * 0.24f, 0.82f, 0.38f, 0.78f, 0.36f, 0.39f, 0.43f, 1f, 0.35f, 0.85f)
            // Bucket seats interior hints
            for (s in -1..1 step 2) {
                mb.addBox(s * 0.38f, 0.62f, -0.25f, 0.42f, 0.56f, 0.30f, 0.14f, 0.14f, 0.16f, 1f, 0.85f, 0.05f)
            }
            // Angled windshield
            mb.addTaperedBox(0f, 0.84f, 0.28f, w * 0.66f, 0.14f, w * 0.60f, 0.12f, 0.54f, -0.22f, glassR, glassG, glassB, 1f, 0.06f, 0.3f, 0f, 3f)
        } else {
            // Crawler SUV or Overland Pickup sculpted lower body
            mb.addTaperedBox(0f, 0.30f, 0f, w, l, w * 0.94f, l * 0.97f, 0.56f, -0.02f, pR, pG, pB, 1f, 0.26f, 0.42f, 0f, 2f)
            // Hood power bulge + intake vent
            mb.addTaperedBox(0f, 0.62f, l * 0.28f, w * 0.62f, l * 0.34f, w * 0.50f, l * 0.28f, 0.11f, -0.06f, pR * 0.96f, pG * 0.96f, pB * 0.96f, 1f, 0.24f, 0.45f, 0f, 2f)
            mb.addBox(0f, 0.68f, l * 0.26f, 0.52f, 0.05f, 0.38f, darkR, darkG, darkB, 1f, 0.65f, 0.45f)

            // Cab greenhouse with realistic sloped windshield & rear pillar!
            val cabZ = if (body.id == "pickup") 0.36f else -0.26f
            val cabH = h * 0.62f
            mb.addTaperedBox(
                0f, 0.58f + cabH * 0.5f, cabZ,
                w * 0.90f, body.cabLen,
                w * 0.78f, body.cabLen * 0.76f,
                cabH, -0.14f,
                pR, pG, pB, 1f, 0.25f, 0.42f, 0f, 2f
            )
            // Recessed tinted glass band wrapping cab (slightly narrower in Z/X so pillars stay painted!)
            mb.addTaperedBox(
                0f, 0.58f + cabH * 0.47f, cabZ + 0.01f,
                w * 0.92f, body.cabLen * 0.86f,
                w * 0.80f, body.cabLen * 0.68f,
                cabH * 0.68f, -0.12f,
                glassR, glassG, glassB, 1f, 0.06f, 0.30f, 0f, 3f
            )
            // Side mirrors
            for (s in -1..1 step 2) {
                mb.addBox(s * (w * 0.56f), 0.76f, cabZ + body.cabLen * 0.28f, 0.22f, 0.14f, 0.12f, darkR, darkG, darkB, 1f, 0.45f, 0.4f)
            }

            if (body.id == "pickup") {
                // Sculpted pickup truck bed rails & dark bed liner
                mb.addBox(0f, 0.58f, -l * 0.27f, w * 0.82f, 0.08f, l * 0.38f, 0.09f, 0.09f, 0.11f, 1f, 0.82f, 0.15f)
                for (s in -1..1 step 2) {
                    mb.addBox(s * (w * 0.43f), 0.68f, -l * 0.27f, 0.14f, 0.22f, l * 0.40f, pR, pG, pB, 1f, 0.26f, 0.42f, 0f, 2f)
                }
                mb.addBox(0f, 0.68f, -l * 0.46f, w * 0.88f, 0.22f, 0.14f, pR, pG, pB, 1f, 0.26f, 0.42f, 0f, 2f)
            } else {
                // Rear mounted full-size spare wheel on Crawler SUV!
                mb.addTubeX(0f, 0.76f, -l * 0.52f, 0.38f, 0.38f, 0.28f, 14, 0.09f, 0.09f, 0.10f, 1f, 0.88f, 0.05f, 0f, 4f)
            }
        }

        // Flared matte-black wheel arch fenders (all 4 corners!)
        val wx = w * 0.57f
        val wz = l * 0.35f
        for (s in -1..1 step 2) {
            for (zf in listOf(-1f, 1f)) {
                mb.addBox(s * (w * 0.50f), 0.36f, zf * wz, 0.22f, 0.14f, tire.radius * 1.95f, darkR, darkG, darkB, 1f, 0.72f, 0.18f)
            }
        }

        // Front recessed radiator grille with chrome vertical slats
        mb.addBox(0f, 0.36f, l * 0.505f, w * 0.54f, 0.30f, 0.06f, 0.05f, 0.05f, 0.06f, 1f, 0.7f, 0.2f)
        for (i in -2..2) {
            mb.addBox(i * (w * 0.09f), 0.36f, l * 0.535f, 0.032f, 0.24f, 0.03f, chromeR, chromeG, chromeB, 1f, 0.22f, 0.90f)
        }

        // Glowing projector headlights (front +Z)
        for (s in -1..1 step 2) {
            val hx = s * (w * 0.34f)
            mb.addBox(hx, 0.38f, l * 0.51f, 0.36f, 0.20f, 0.09f, 0.16f, 0.18f, 0.22f, 1f, 0.3f, 0.7f)
            mb.addBox(hx, 0.38f, l * 0.54f, 0.28f, 0.14f, 0.05f, 1.0f, 0.96f, 0.84f, 1f, 0.1f, 0.0f, 4.2f)
        }

        // Glowing LED brake taillights (rear -Z)
        for (s in -1..1 step 2) {
            mb.addBox(s * (w * 0.35f), 0.40f, -l * 0.505f, 0.34f, 0.18f, 0.07f, 1.0f, 0.10f, 0.08f, 1f, 0.18f, 0.1f, 2.8f)
        }

        // Rear heavy bumper + dual red tow hooks
        mb.addBox(0f, 0.14f, -l * 0.515f, w * 0.94f, 0.22f, 0.20f, darkR, darkG, darkB, 1f, 0.58f, 0.65f)
        for (s in -1..1 step 2) {
            mb.addBox(s * 0.52f, 0.12f, -l * 0.62f, 0.12f, 0.10f, 0.12f, 0.95f, 0.16f, 0.12f, 1f, 0.32f, 0.55f)
        }

        // ----- Optional Add-ons (Exact parity with reference game + extra craft!) -----
        if (cfg.bullbar) {
            val fz = l * 0.54f
            mb.addBox(0f, 0.18f, fz, w * 0.95f, 0.22f, 0.28f, darkR, darkG, darkB, 1f, 0.48f, 0.72f)
            // Winch drum + steel hook
            mb.addTubeX(0f, 0.30f, fz + 0.06f, 0.10f, 0.10f, 0.38f, 10, 0.46f, 0.50f, 0.56f, 1f, 0.3f, 0.85f)
            // Chrome bullbar hoop
            mb.addPipe(-w * 0.32f, 0.28f, fz + 0.08f, -w * 0.26f, 0.68f, fz + 0.14f, 0.045f, 8, chromeR, chromeG, chromeB, 0.18f, 0.92f)
            mb.addPipe(w * 0.32f, 0.28f, fz + 0.08f, w * 0.26f, 0.68f, fz + 0.14f, 0.045f, 8, chromeR, chromeG, chromeB, 0.18f, 0.92f)
            mb.addPipe(-w * 0.26f, 0.68f, fz + 0.14f, w * 0.26f, 0.68f, fz + 0.14f, 0.045f, 8, chromeR, chromeG, chromeB, 0.18f, 0.92f)
            // Twin amber rally fog lights
            for (s in -1..1 step 2) {
                mb.addTubeY(s * 0.34f, 0.36f, fz + 0.15f, 0.10f, 0.10f, 0.08f, 10, 1.0f, 0.76f, 0.18f, 1f, 0.15f, 0.2f, 2.8f)
            }
        }

        if (cfg.rollcage && body.id != "buggy") {
            val topZ = if (body.id == "pickup") -0.42f else -0.82f
            val topY = 0.58f + h * 0.58f
            for (s in -1..1 step 2) {
                val sx = s * (w * 0.36f)
                mb.addPipe(sx, topY, topZ, sx, 0.66f, -l * 0.43f, 0.048f, 8, darkR, darkG, darkB, 0.4f, 0.78f)
                mb.addPipe(sx, 0.66f, topZ, sx, topY, topZ, 0.048f, 8, darkR, darkG, darkB, 0.4f, 0.78f)
            }
            mb.addPipe(-w * 0.36f, topY, topZ, w * 0.36f, topY, topZ, 0.048f, 8, darkR, darkG, darkB, 0.4f, 0.78f)
        }

        if (cfg.roofrack) {
            val cabZ = if (body.id == "pickup") 0.36f else if (body.id == "buggy") -0.52f else -0.26f
            val roofY = if (body.id == "buggy") 1.24f else 0.58f + h * 0.62f + 0.08f
            val rackW = w * 0.72f
            val rackL = if (body.id == "buggy") 0.78f else body.cabLen * 0.68f
            mb.addBox(0f, roofY, cabZ - 0.10f, rackW, 0.07f, rackL, darkR, darkG, darkB, 1f, 0.55f, 0.65f)
            // Side rails
            for (s in -1..1 step 2) {
                mb.addPipe(s * rackW * 0.5f, roofY + 0.08f, cabZ - 0.10f - rackL * 0.5f, s * rackW * 0.5f, roofY + 0.08f, cabZ - 0.10f + rackL * 0.5f, 0.028f, 6, darkR, darkG, darkB, 0.5f, 0.7f)
            }
            // High-intensity LED roof light bar!
            val barZ = cabZ - 0.10f + rackL * 0.5f + 0.05f
            mb.addBox(0f, roofY + 0.09f, barZ, rackW * 0.90f, 0.11f, 0.10f, 0.12f, 0.14f, 0.18f, 1f, 0.4f, 0.6f)
            mb.addBox(0f, roofY + 0.09f, barZ + 0.055f, rackW * 0.84f, 0.065f, 0.02f, 0.92f, 0.97f, 1.0f, 1f, 0.1f, 0.0f, 4.6f)
        }

        if (cfg.exhaust) {
            for (s in -1..1 step 2) {
                val ex = s * (w * 0.43f)
                mb.addTubeY(ex, 0.96f, -0.56f, 0.062f, 0.072f, 1.15f, 10, chromeR, chromeG, chromeB, 1f, 0.18f, 0.94f)
                // Dark hollow tip cap
                mb.addTubeY(ex, 1.54f, -0.56f, 0.058f, 0.052f, 0.06f, 10, 0.08f, 0.08f, 0.09f, 1f, 0.7f, 0.5f)
            }
        }

        if (cfg.nos) {
            // Visible bright cyan NOS cylinder mounted in rear bed / rack!
            val nz = -l * 0.30f
            val ny = if (body.id == "pickup") 0.74f else 0.78f
            mb.addTubeY(0.28f, ny, nz, 0.11f, 0.11f, 0.56f, 10, 0.08f, 0.76f, 0.98f, 1f, 0.22f, 0.55f, 0.85f)
            mb.addTubeY(-0.28f, ny, nz, 0.11f, 0.11f, 0.56f, 10, 0.08f, 0.76f, 0.98f, 1f, 0.22f, 0.55f, 0.85f)
        }

        // Animated coilover shock mounts descending from frame down to axle level
        val chassisOffY = tire.radius + 0.44f + susp.lift
        val shockLen = 0.46f + susp.lift * 0.85f
        for (s in -1..1 step 2) {
            for (zf in listOf(-1f, 1f)) {
                val sx = s * (w * 0.42f)
                val sz = zf * wz
                // Orange/yellow heavy-duty coil spring!
                mb.addTubeY(sx, -shockLen * 0.42f, sz, 0.085f, 0.085f, shockLen, 8, 0.98f, 0.45f, 0.08f, 1f, 0.30f, 0.40f)
                mb.addTubeY(sx, -shockLen * 0.45f, sz, 0.042f, 0.042f, shockLen * 1.15f, 8, chromeR, chromeG, chromeB, 1f, 0.18f, 0.92f)
            }
        }

        val chassisMesh = mb.build()

        // ----- Detailed Solid Axles + Differential Pumpkins -----
        val ab = MeshBuilder(192)
        for (zf in listOf(-1f, 1f)) {
            ab.addTubeX(0f, tire.radius, zf * wz, 0.068f, 0.068f, wx * 1.92f, 10, 0.14f, 0.16f, 0.20f, 1f, 0.55f, 0.65f)
            // Differential pumpkin
            ab.addFacetedRock(0.14f, tire.radius, zf * wz, 0.18f, 0.17f, 0.18f, 1.5f, 0.19f, 0.21f, 0.25f, 0.5f, 0.72f)
        }
        val axleMesh = ab.build()

        // ----- Ultra-Detailed Tire + Knobby Treads + Beadlock Rim + Brake Caliper -----
        val wb = MeshBuilder(512)
        val r = tire.radius
        val tw = tire.width
        // Main rubber carcass (matId=4 tire micro-grit!)
        wb.addTubeX(0f, 0f, 0f, r * 0.96f, r * 0.96f, tw, 24, 0.09f, 0.095f, 0.105f, 1f, 0.88f, 0.04f, 0f, 4f)
        // Knobby tread lugs around circumference (distinct per tire class!)
        val lugs = tire.lugCount
        for (i in 0 until lugs) {
            val ang = (i.toFloat() / lugs) * (2f * PI.toFloat())
            val ly = cos(ang) * (r * 0.96f)
            val lz = sin(ang) * (r * 0.96f)
            // Staggered left/right off-road blocks via small pipe/box
            val lugW = tw * 0.44f
            val xOff = if (i % 2 == 0) tw * 0.24f else -tw * 0.24f
            wb.addBox(xOff, ly, lz, lugW, tire.lugDepth * 1.45f, tire.lugDepth * 1.45f, 0.075f, 0.08f, 0.09f, 1f, 0.92f, 0.02f, 0f, 4f)
            wb.addBox(-xOff, ly, lz, lugW * 0.78f, tire.lugDepth * 1.15f, tire.lugDepth * 1.15f, 0.075f, 0.08f, 0.09f, 1f, 0.92f, 0.02f, 0f, 4f)
        }
        // Machined alloy wheel rim
        val rimR = r * 0.56f
        wb.addTubeX(0f, 0f, 0f, rimR, rimR, tw + 0.028f, 16, 0.22f, 0.25f, 0.30f, 1f, 0.26f, 0.88f)
        // Beadlock ring on outer faces
        for (s in -1..1 step 2) {
            val fx = s * (tw * 0.5f + 0.018f)
            for (k in 0 until 6) {
                val ang = (k.toFloat() / 6f) * (2f * PI.toFloat())
                wb.addPipe(fx, 0f, 0f, fx, cos(ang) * rimR * 0.88f, sin(ang) * rimR * 0.88f, 0.036f, 6, 0.76f, 0.80f, 0.86f, 0.22f, 0.92f)
            }
            // Hub nut accented with paint color!
            wb.addTubeX(fx, 0f, 0f, rimR * 0.22f, rimR * 0.20f, 0.06f, 8, pR, pG, pB, 1f, 0.25f, 0.72f)
        }
        // Brake disc rotor hint inside rim
        wb.addTubeX(0f, 0f, 0f, rimR * 0.70f, rimR * 0.70f, tw * 0.3f, 12, 0.62f, 0.64f, 0.68f, 1f, 0.3f, 0.9f)
        val wheelMesh = wb.build()

        // ----- Dual Cyan NOS Plasma Flame Cones -----
        val fb = MeshBuilder(64)
        for (s in -1..1 step 2) {
            fb.addTubeY(s * 0.30f, 0f, 0f, 0.19f, 0.0f, 1.35f, 10, 0.22f, 0.88f, 1.0f, 1f, 0.1f, 0f, 5.5f)
            fb.addTubeY(s * 0.30f, -0.2f, 0f, 0.10f, 0.0f, 0.78f, 8, 1.0f, 1.0f, 1.0f, 1f, 0.1f, 0f, 6.5f)
        }
        val flameMesh = fb.build()

        // ----- Volumetric Translucent Headlight Cone Mesh (drawn additively) -----
        val hb = MeshBuilder(64)
        for (s in -1..1 step 2) {
            val hx = s * (w * 0.34f)
            hb.addTubeY(hx, 0f, 0f, 0.22f, 2.8f, 15.5f, 10, 1.0f, 0.95f, 0.78f, 0.08f, 1f, 0f, 1f)
        }
        val headlightConeMesh = hb.build()

        return VehicleMeshes(
            chassisMesh = chassisMesh,
            wheelMesh = wheelMesh,
            axleMesh = axleMesh,
            flameMesh = flameMesh,
            headlightConeMesh = headlightConeMesh,
            wheelOffsetX = wx,
            wheelOffsetZ = wz,
            wheelRadius = r,
            chassisOffsetY = chassisOffY
        )
    }
}
