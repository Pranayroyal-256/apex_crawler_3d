package com.apexcrawler.expedition3d.game

import android.content.SharedPreferences

const val TOTAL_EXPEDITION_KM = 10000f
const val KM_SCALE_Z = 240f
const val BIOME_LENGTH_KM = 2.0f
const val BIOME_LENGTH_Z = BIOME_LENGTH_KM * KM_SCALE_Z

data class BiomeDef(
    val id: String,
    val index: Int,
    val name: String,
    val surface: String,
    val skyZenith: Int,
    val skyHorizon: Int,
    val fogColor: Int,
    val sunColor: Int,
    val sunIntensity: Float,
    val sunDirX: Float,
    val sunDirY: Float,
    val sunDirZ: Float,
    val hemiSky: Int,
    val hemiGround: Int,
    val groundColor: Int,
    val roadTrackColor: Int,
    val edgeColor: Int,
    val accentPropColor: Int,
    val markerColor: Int,
    val roadWidth: Float,
    val mudChance: Float,
    val rockDensity: Float,
    val fogDensity: Float,
    val matType: Float // 0=alpine, 1=boulder, 2=mud, 3=canyon, 4=volcanic, 5=snow
)

val BIOMES = listOf(
    BiomeDef(
        id = "alpine",
        index = 1,
        name = "Alpine Hairpins",
        surface = "ALPINE ROCK",
        skyZenith = 0x1A3D6E,
        skyHorizon = 0x89B4D8,
        fogColor = 0x7BA4C7,
        sunColor = 0xFFF3DC,
        sunIntensity = 2.8f,
        sunDirX = 0.55f, sunDirY = 0.62f, sunDirZ = 0.56f,
        hemiSky = 0xA8CEFF,
        hemiGround = 0x4A4E4D,
        groundColor = 0x5B656E,
        roadTrackColor = 0x3E454D,
        edgeColor = 0x323D37,
        accentPropColor = 0x244B32,
        markerColor = 0xFF6B1A,
        roadWidth = 11.8f,
        mudChance = 0.08f,
        rockDensity = 0.55f,
        fogDensity = 0.0052f,
        matType = 0f
    ),
    BiomeDef(
        id = "boulders",
        index = 2,
        name = "Boulder Crawl",
        surface = "BOULDERS",
        skyZenith = 0x2A3548,
        skyHorizon = 0xC9A882,
        fogColor = 0x9C8368,
        sunColor = 0xFFE6BE,
        sunIntensity = 2.9f,
        sunDirX = 0.65f, sunDirY = 0.54f, sunDirZ = 0.52f,
        hemiSky = 0xFFE4C4,
        hemiGround = 0x4A3F32,
        groundColor = 0x756654,
        roadTrackColor = 0x4F4437,
        edgeColor = 0x463D33,
        accentPropColor = 0x6A5F52,
        markerColor = 0xF59E0B,
        roadWidth = 12.2f,
        mudChance = 0.04f,
        rockDensity = 0.95f,
        fogDensity = 0.0055f,
        matType = 1f
    ),
    BiomeDef(
        id = "mud",
        index = 3,
        name = "Mud & River Gorge",
        surface = "DEEP MUD",
        skyZenith = 0x1D4039,
        skyHorizon = 0x7FA896,
        fogColor = 0x63877A,
        sunColor = 0xF4F7DE,
        sunIntensity = 2.35f,
        sunDirX = -0.42f, sunDirY = 0.72f, sunDirZ = 0.55f,
        hemiSky = 0xB8DFCC,
        hemiGround = 0x2E3826,
        groundColor = 0x445938,
        roadTrackColor = 0x3D2B1B,
        edgeColor = 0x293B22,
        accentPropColor = 0x1D5E38,
        markerColor = 0x84CC16,
        roadWidth = 12.0f,
        mudChance = 0.44f,
        rockDensity = 0.35f,
        fogDensity = 0.0068f,
        matType = 2f
    ),
    BiomeDef(
        id = "canyon",
        index = 4,
        name = "Desert Canyon",
        surface = "CANYON SAND",
        skyZenith = 0x1F4985,
        skyHorizon = 0xE89B5A,
        fogColor = 0xC97D49,
        sunColor = 0xFFD49E,
        sunIntensity = 3.2f,
        sunDirX = 0.72f, sunDirY = 0.40f, sunDirZ = 0.57f,
        hemiSky = 0xFFCFA0,
        hemiGround = 0x6B3A1E,
        groundColor = 0xBA7240,
        roadTrackColor = 0x8F522B,
        edgeColor = 0x6B381B,
        accentPropColor = 0x4D7A36,
        markerColor = 0xFB923C,
        roadWidth = 10.8f,
        mudChance = 0.0f,
        rockDensity = 0.55f,
        fogDensity = 0.0050f,
        matType = 3f
    ),
    BiomeDef(
        id = "volcanic",
        index = 5,
        name = "Volcanic Ridge",
        surface = "BASALT ASH",
        skyZenith = 0x1B0C14,
        skyHorizon = 0x8E3119,
        fogColor = 0x4A1D16,
        sunColor = 0xFF7B47,
        sunIntensity = 2.6f,
        sunDirX = -0.58f, sunDirY = 0.36f, sunDirZ = 0.73f,
        hemiSky = 0xFF6B42,
        hemiGround = 0x261210,
        groundColor = 0x3D3232,
        roadTrackColor = 0x281F1F,
        edgeColor = 0x1F1616,
        accentPropColor = 0xFF4500,
        markerColor = 0xFF3B30,
        roadWidth = 10.2f,
        mudChance = 0.0f,
        rockDensity = 0.78f,
        fogDensity = 0.0066f,
        matType = 4f
    ),
    BiomeDef(
        id = "everest",
        index = 6,
        name = "Everest Summit Run",
        surface = "SNOW & ICE",
        skyZenith = 0x0C2C59,
        skyHorizon = 0xC8E1F5,
        fogColor = 0x99BCD9,
        sunColor = 0xFFFFFF,
        sunIntensity = 3.1f,
        sunDirX = 0.48f, sunDirY = 0.68f, sunDirZ = 0.55f,
        hemiSky = 0xDCF0FF,
        hemiGround = 0x5B738F,
        groundColor = 0xDFE8F2,
        roadTrackColor = 0x9DB3C9,
        edgeColor = 0x5B718A,
        accentPropColor = 0x7FC8F8,
        markerColor = 0x38BDF8,
        roadWidth = 9.8f,
        mudChance = 0.0f,
        rockDensity = 0.65f,
        fogDensity = 0.0048f,
        matType = 5f
    )
)

data class BodyStyleDef(
    val id: String,
    val label: String,
    val height: Float,
    val width: Float,
    val length: Float,
    val cabLen: Float
)

val BODY_STYLES = listOf(
    BodyStyleDef("crawler", "Crawler", 1.05f, 2.08f, 4.15f, 1.85f),
    BodyStyleDef("pickup",  "Pickup",  1.12f, 2.16f, 4.60f, 1.88f),
    BodyStyleDef("buggy",   "Buggy",   0.82f, 2.02f, 3.78f, 1.48f)
)

val PAINT_COLORS = listOf(
    0xF97316, 0xEF4444, 0xEAB308, 0x22C55E,
    0x06B6D4, 0x3B82F6, 0xE2E8F0, 0x1E293B
)

data class EngineDef(
    val id: String,
    val label: String,
    val power: Float,
    val topSpeed: Float,
    val burn: Float,
    val pitchBase: Float,
    val grit: Float
)

val ENGINES = listOf(
    EngineDef("i4",  "Stock I4",    30f, 26f, 0.82f, 64f, 0.35f),
    EngineDef("v6",  "Turbo V6",    38f, 32f, 1.00f, 54f, 0.55f),
    EngineDef("v8",  "Super V8",    46f, 38f, 1.25f, 42f, 0.80f),
    EngineDef("dsl", "Diesel Torq", 42f, 29f, 0.88f, 36f, 0.90f)
)

data class DrivetrainDef(
    val id: String,
    val label: String,
    val gripMult: Float,
    val climbBonus: Float
)

val DRIVETRAINS = listOf(
    DrivetrainDef("rwd", "RWD",      0.86f, 0.92f),
    DrivetrainDef("4wd", "4WD",      1.08f, 1.10f),
    DrivetrainDef("awd", "AWD Lock", 1.24f, 1.25f)
)

data class TireDef(
    val id: String,
    val label: String,
    val radius: Float,
    val width: Float,
    val grip: Float,
    val mudGrip: Float,
    val lugCount: Int,
    val lugDepth: Float
)

val TIRES = listOf(
    TireDef("at",  "All-Terrain", 0.52f, 0.38f, 1.00f, 0.72f, 18, 0.028f),
    TireDef("mt",  "Mud Bogger",  0.60f, 0.46f, 1.08f, 1.08f, 14, 0.056f),
    TireDef("rc",  "Rock Crawl",  0.64f, 0.44f, 1.24f, 0.84f, 16, 0.048f),
    TireDef("mon", "Monster",     0.74f, 0.56f, 1.16f, 0.96f, 14, 0.064f)
)

data class SuspensionDef(
    val id: String,
    val label: String,
    val lift: Float,
    val stab: Float
)

val SUSPENSIONS = listOf(
    SuspensionDef("low",  "Low",     0.02f, 1.22f),
    SuspensionDef("med",  "Medium",  0.18f, 1.10f),
    SuspensionDef("high", "High",    0.34f, 0.96f),
    SuspensionDef("ext",  "Extreme", 0.50f, 0.82f)
)

data class FuelTankDef(
    val id: String,
    val label: String,
    val cap: Float
)

val FUEL_TANKS = listOf(
    FuelTankDef("std", "Standard (110L)", 110f),
    FuelTankDef("ext", "Extended (160L)", 160f),
    FuelTankDef("duo", "Dual Aux (220L)", 220f)
)

data class VehicleConfig(
    var body: String = "crawler",
    var color: Int = 0xF97316,
    var engine: String = "v6",
    var drivetrain: String = "awd",
    var tires: String = "rc",
    var suspension: String = "med",
    var damping: Float = 0.86f,
    var fuelTank: String = "ext",
    var bullbar: Boolean = true,
    var rollcage: Boolean = true,
    var roofrack: Boolean = true,
    var exhaust: Boolean = true,
    var nos: Boolean = true
) {
    fun copyCfg(): VehicleConfig = copy()
    fun bodyDef() = BODY_STYLES.firstOrNull { it.id == body } ?: BODY_STYLES[0]
    fun engineDef() = ENGINES.firstOrNull { it.id == engine } ?: ENGINES[1]
    fun drivetrainDef() = DRIVETRAINS.firstOrNull { it.id == drivetrain } ?: DRIVETRAINS[2]
    fun tireDef() = TIRES.firstOrNull { it.id == tires } ?: TIRES[2]
    fun suspensionDef() = SUSPENSIONS.firstOrNull { it.id == suspension } ?: SUSPENSIONS[1]
    fun fuelTankDef() = FUEL_TANKS.firstOrNull { it.id == fuelTank } ?: FUEL_TANKS[1]

    fun saveTo(prefs: SharedPreferences) {
        prefs.edit()
            .putString("cfg_body", body)
            .putInt("cfg_color", color)
            .putString("cfg_engine", engine)
            .putString("cfg_drivetrain", drivetrain)
            .putString("cfg_tires", tires)
            .putString("cfg_suspension", suspension)
            .putFloat("cfg_damping", damping)
            .putString("cfg_fuelTank", fuelTank)
            .putBoolean("cfg_bullbar", bullbar)
            .putBoolean("cfg_rollcage", rollcage)
            .putBoolean("cfg_roofrack", roofrack)
            .putBoolean("cfg_exhaust", exhaust)
            .putBoolean("cfg_nos", nos)
            .apply()
    }

    companion object {
        fun loadFrom(prefs: SharedPreferences): VehicleConfig = VehicleConfig(
            body = prefs.getString("cfg_body", "crawler") ?: "crawler",
            color = prefs.getInt("cfg_color", 0xF97316),
            engine = prefs.getString("cfg_engine", "v6") ?: "v6",
            drivetrain = prefs.getString("cfg_drivetrain", "awd") ?: "awd",
            tires = prefs.getString("cfg_tires", "rc") ?: "rc",
            suspension = prefs.getString("cfg_suspension", "med") ?: "med",
            damping = prefs.getFloat("cfg_damping", 0.86f),
            fuelTank = prefs.getString("cfg_fuelTank", "ext") ?: "ext",
            bullbar = prefs.getBoolean("cfg_bullbar", true),
            rollcage = prefs.getBoolean("cfg_rollcage", true),
            roofrack = prefs.getBoolean("cfg_roofrack", true),
            exhaust = prefs.getBoolean("cfg_exhaust", true),
            nos = prefs.getBoolean("cfg_nos", true)
        )
    }
}

data class HudSnapshot(
    val speedKmh: Int = 0,
    val distKm: Float = 0f,
    val timerSec: Float = 0f,
    val biomeIndex: Int = 1,
    val biomeName: String = "Alpine Hairpins",
    val surface: String = "ALPINE ROCK",
    val biomeProgress: Float = 0f,
    val altitudeM: Int = 0,
    val nextBiomeKm: Float = 2f,
    val edgeState: Int = 0, // 0=ok, 1=warn, 2=danger
    val fuelPct: Int = 100,
    val nosPct: Int = 100,
    val rpm: Int = 850,
    val rpmNorm: Float = 0.12f,
    val camMode: Int = 0,
    val bestDistKm: Float = 0f
)

enum class GameMode { GARAGE, DRIVE }
enum class FailType { CLIFF, FUEL }

/** User-customizable game settings persisted across sessions (v2.0) */
data class GameSettings(
    var graphicsQuality: Int = 2, // 0=Balanced, 1=High, 2=Ultra
    var shadowsEnabled: Boolean = true,
    var hapticsEnabled: Boolean = true,
    var soundMuted: Boolean = false,
    var buttonScale: Float = 1.22f, // Larger crisp default buttons (0.85..1.50)
    var buttonOpacity: Float = 0.94f, // 0.45..1.00
    var leftHanded: Boolean = false,
    // Custom drag offsets (px converted relative to default anchor)
    var steerOffX: Float = 0f,
    var steerOffY: Float = 0f,
    var gasOffX: Float = 0f,
    var gasOffY: Float = 0f,
    var brakeOffX: Float = 0f,
    var brakeOffY: Float = 0f,
    var nosOffX: Float = 0f,
    var nosOffY: Float = 0f
) {
    fun qualityLabel(): String = when (graphicsQuality) {
        0 -> "BALANCED"
        1 -> "HIGH"
        else -> "ULTRA"
    }

    fun resetButtonLayout() {
        buttonScale = 1.22f
        buttonOpacity = 0.94f
        leftHanded = false
        steerOffX = 0f; steerOffY = 0f
        gasOffX = 0f; gasOffY = 0f
        brakeOffX = 0f; brakeOffY = 0f
        nosOffX = 0f; nosOffY = 0f
    }

    fun saveTo(prefs: SharedPreferences) {
        prefs.edit()
            .putInt("set_gfx", graphicsQuality)
            .putBoolean("set_shadows", shadowsEnabled)
            .putBoolean("set_haptics", hapticsEnabled)
            .putBoolean("set_muted", soundMuted)
            .putFloat("set_btn_scale", buttonScale)
            .putFloat("set_btn_alpha", buttonOpacity)
            .putBoolean("set_left_hand", leftHanded)
            .putFloat("set_off_steer_x", steerOffX)
            .putFloat("set_off_steer_y", steerOffY)
            .putFloat("set_off_gas_x", gasOffX)
            .putFloat("set_off_gas_y", gasOffY)
            .putFloat("set_off_brake_x", brakeOffX)
            .putFloat("set_off_brake_y", brakeOffY)
            .putFloat("set_off_nos_x", nosOffX)
            .putFloat("set_off_nos_y", nosOffY)
            .apply()
    }

    companion object {
        fun loadFrom(prefs: SharedPreferences): GameSettings = GameSettings(
            graphicsQuality = prefs.getInt("set_gfx", 2).coerceIn(0, 2),
            shadowsEnabled = prefs.getBoolean("set_shadows", true),
            hapticsEnabled = prefs.getBoolean("set_haptics", true),
            soundMuted = prefs.getBoolean("set_muted", false),
            buttonScale = prefs.getFloat("set_btn_scale", 1.22f).coerceIn(0.85f, 1.50f),
            buttonOpacity = prefs.getFloat("set_btn_alpha", 0.94f).coerceIn(0.45f, 1.0f),
            leftHanded = prefs.getBoolean("set_left_hand", false),
            steerOffX = prefs.getFloat("set_off_steer_x", 0f),
            steerOffY = prefs.getFloat("set_off_steer_y", 0f),
            gasOffX = prefs.getFloat("set_off_gas_x", 0f),
            gasOffY = prefs.getFloat("set_off_gas_y", 0f),
            brakeOffX = prefs.getFloat("set_off_brake_x", 0f),
            brakeOffY = prefs.getFloat("set_off_brake_y", 0f),
            nosOffX = prefs.getFloat("set_off_nos_x", 0f),
            nosOffY = prefs.getFloat("set_off_nos_y", 0f)
        )
    }
}

fun intToR(c: Int): Float = ((c shr 16) and 0xFF) / 255f
fun intToG(c: Int): Float = ((c shr 8) and 0xFF) / 255f
fun intToB(c: Int): Float = (c and 0xFF) / 255f
fun lerpF(a: Float, b: Float, t: Float): Float = a + (b - a) * t
fun clampF(v: Float, lo: Float, hi: Float): Float = if (v < lo) lo else if (v > hi) hi else v
