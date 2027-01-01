package com.apexcrawler.expedition3d.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.opengl.GLSurfaceView
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.apexcrawler.expedition3d.R
import com.apexcrawler.expedition3d.audio.EngineAudio
import com.apexcrawler.expedition3d.game.BODY_STYLES
import com.apexcrawler.expedition3d.game.BiomeDef
import com.apexcrawler.expedition3d.game.DRIVETRAINS
import com.apexcrawler.expedition3d.game.ENGINES
import com.apexcrawler.expedition3d.game.FUEL_TANKS
import com.apexcrawler.expedition3d.game.FailType
import com.apexcrawler.expedition3d.game.GameCallbacks
import com.apexcrawler.expedition3d.game.GameEngine
import com.apexcrawler.expedition3d.game.GameMode
import com.apexcrawler.expedition3d.game.HudSnapshot
import com.apexcrawler.expedition3d.game.PAINT_COLORS
import com.apexcrawler.expedition3d.game.SUSPENSIONS
import com.apexcrawler.expedition3d.game.TIRES
import com.apexcrawler.expedition3d.game.VehicleConfig
import java.util.Locale

class MainActivity : AppCompatActivity(), GameCallbacks {

    private lateinit var glView: GLSurfaceView
    private lateinit var engine: GameEngine
    private val audio = EngineAudio()
    private lateinit var prefs: SharedPreferences
    private val mainHandler = Handler(Looper.getMainLooper())

    private var cfg = VehicleConfig()
    private var garageTab = "build"
    private val camNames = arrayOf("CHASE", "HOOD", "ORBIT")

    // Cached UI refs
    private lateinit var btnModeGarage: TextView
    private lateinit var btnModeDrive: TextView
    private lateinit var btnCamera: View
    private lateinit var tvCamLabel: TextView
    private lateinit var btnReset: View
    private lateinit var ivSoundIcon: ImageView
    private lateinit var driveHud: View
    private lateinit var garagePanel: View
    private lateinit var garageBestBadge: View
    private lateinit var tvGarageBest: TextView
    private lateinit var garageControls: LinearLayout
    private lateinit var failModal: View
    private lateinit var biomeBanner: View
    private lateinit var bannerSub: TextView
    private lateinit var bannerTitle: TextView
    private lateinit var tvFloatPopup: TextView

    private lateinit var tabBuild: TextView
    private lateinit var tabPower: TextView
    private lateinit var tabAddons: TextView
    private lateinit var statTorque: TextView
    private lateinit var statGrip: TextView
    private lateinit var statFuel: TextView
    private lateinit var statStab: TextView

    private lateinit var hudSpeed: TextView
    private lateinit var hudDistKm: TextView
    private lateinit var hudTimer: TextView
    private lateinit var hudBiomeName: TextView
    private lateinit var hudSurface: TextView
    private lateinit var hudProgressBar: ProgressBar
    private lateinit var hudAlt: TextView
    private lateinit var hudNextBiomeDist: TextView
    private lateinit var hudEdgeWarn: TextView
    private lateinit var hudFuelText: TextView
    private lateinit var hudFuelBar: ProgressBar
    private lateinit var hudNosText: TextView
    private lateinit var hudNosBar: ProgressBar
    private lateinit var hudRpmText: TextView
    private lateinit var hudRpmBar: ProgressBar

    private lateinit var failBadge: TextView
    private lateinit var failTitle: TextView
    private lateinit var failSub: TextView
    private lateinit var failDist: TextView
    private lateinit var failTime: TextView
    private lateinit var failBiome: TextView

    private var lastTouchX = 0f
    private var lastTouchY = 0f

    private val hideBannerTask = Runnable {
        biomeBanner.animate().alpha(0f).translationY(-24f).setDuration(300).withEndAction {
            biomeBanner.visibility = View.GONE
        }.start()
    }

    private val hidePopupTask = Runnable {
        tvFloatPopup.visibility = View.GONE
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_main)
        enableImmersiveMode()

        prefs = getSharedPreferences("apex_crawler_prefs", Context.MODE_PRIVATE)
        cfg = VehicleConfig.loadFrom(prefs)

        bindViews()

        engine = GameEngine(audio, this)
        engine.bestDistKm = prefs.getFloat("best_dist_km", 0f)
        engine.applyConfig(cfg)

        glView.setEGLContextClientVersion(3)
        glView.setEGLConfigChooser(8, 8, 8, 8, 24, 0)
        glView.preserveEGLContextOnPause = true
        glView.setRenderer(engine)
        glView.renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY

        // Drag-to-orbit camera in Garage / Orbit mode!
        glView.setOnTouchListener { _, ev ->
            if (engine.mode == GameMode.GARAGE || engine.camMode == 2) {
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        lastTouchX = ev.x
                        lastTouchY = ev.y
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = ev.x - lastTouchX
                        val dy = ev.y - lastTouchY
                        lastTouchX = ev.x
                        lastTouchY = ev.y
                        engine.orbitDrag(dx, dy)
                    }
                }
                true
            } else false
        }

        wireTopBarAndGarage()
        wireDriveControls()
        renderGarageControls()
        updateGarageStats()
        setMode(GameMode.GARAGE)
    }

    private fun bindViews() {
        glView = findViewById(R.id.glView)
        btnModeGarage = findViewById(R.id.btnModeGarage)
        btnModeDrive = findViewById(R.id.btnModeDrive)
        btnCamera = findViewById(R.id.btnCamera)
        tvCamLabel = findViewById(R.id.tvCamLabel)
        btnReset = findViewById(R.id.btnReset)
        ivSoundIcon = findViewById(R.id.ivSoundIcon)
        driveHud = findViewById(R.id.driveHud)
        garagePanel = findViewById(R.id.garagePanel)
        garageBestBadge = findViewById(R.id.garageBestBadge)
        tvGarageBest = findViewById(R.id.tvGarageBest)
        garageControls = findViewById(R.id.garageControls)
        failModal = findViewById(R.id.failModal)
        biomeBanner = findViewById(R.id.biomeBanner)
        bannerSub = findViewById(R.id.bannerSub)
        bannerTitle = findViewById(R.id.bannerTitle)
        tvFloatPopup = findViewById(R.id.tvFloatPopup)

        tabBuild = findViewById(R.id.tabBuild)
        tabPower = findViewById(R.id.tabPower)
        tabAddons = findViewById(R.id.tabAddons)
        statTorque = findViewById(R.id.statTorque)
        statGrip = findViewById(R.id.statGrip)
        statFuel = findViewById(R.id.statFuel)
        statStab = findViewById(R.id.statStab)

        hudSpeed = findViewById(R.id.hudSpeed)
        hudDistKm = findViewById(R.id.hudDistKm)
        hudTimer = findViewById(R.id.hudTimer)
        hudBiomeName = findViewById(R.id.hudBiomeName)
        hudSurface = findViewById(R.id.hudSurface)
        hudProgressBar = findViewById(R.id.hudProgressBar)
        hudAlt = findViewById(R.id.hudAlt)
        hudNextBiomeDist = findViewById(R.id.hudNextBiomeDist)
        hudEdgeWarn = findViewById(R.id.hudEdgeWarn)
        hudFuelText = findViewById(R.id.hudFuelText)
        hudFuelBar = findViewById(R.id.hudFuelBar)
        hudNosText = findViewById(R.id.hudNosText)
        hudNosBar = findViewById(R.id.hudNosBar)
        hudRpmText = findViewById(R.id.hudRpmText)
        hudRpmBar = findViewById(R.id.hudRpmBar)

        failBadge = findViewById(R.id.failBadge)
        failTitle = findViewById(R.id.failTitle)
        failSub = findViewById(R.id.failSub)
        failDist = findViewById(R.id.failDist)
        failTime = findViewById(R.id.failTime)
        failBiome = findViewById(R.id.failBiome)
    }

    private fun wireTopBarAndGarage() {
        btnModeGarage.setOnClickListener {
            audio.playClick()
            setMode(GameMode.GARAGE)
        }
        btnModeDrive.setOnClickListener {
            audio.playClick()
            if (!engine.isRunActive()) {
                startNewExpedition()
            } else {
                setMode(GameMode.DRIVE)
            }
        }
        btnCamera.setOnClickListener {
            audio.playClick()
            cycleCamera()
        }
        btnReset.setOnClickListener {
            audio.playClick()
            startNewExpedition()
        }
        findViewById<View>(R.id.btnSound).setOnClickListener {
            val nextMuted = !audio.isMuted()
            audio.setMuted(nextMuted)
            ivSoundIcon.setImageResource(if (nextMuted) R.drawable.ic_sound_off else R.drawable.ic_sound_on)
            onHaptic(1)
        }

        findViewById<View>(R.id.btnResetTuned).setOnClickListener {
            audio.playClick()
            cfg = VehicleConfig()
            applyAndSaveConfig()
            renderGarageControls()
            onPopup("TUNED DEFAULTS RESTORED", 0x38BDF8)
        }

        findViewById<View>(R.id.btnStartExpedition).setOnClickListener {
            audio.playClick()
            onHaptic(1)
            startNewExpedition()
        }

        findViewById<View>(R.id.btnFailRestart).setOnClickListener {
            audio.playClick()
            startNewExpedition()
        }
        findViewById<View>(R.id.btnFailGarage).setOnClickListener {
            audio.playClick()
            setMode(GameMode.GARAGE)
        }

        tabBuild.setOnClickListener { setGarageTab("build") }
        tabPower.setOnClickListener { setGarageTab("power") }
        tabAddons.setOnClickListener { setGarageTab("addons") }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun wireDriveControls() {
        fun bindHold(viewId: Int, onChange: (Boolean) -> Unit) {
            val v = findViewById<View>(viewId)
            v.setOnTouchListener { view, ev ->
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                        onChange(true)
                        view.scaleX = 0.93f
                        view.scaleY = 0.93f
                        view.alpha = 0.88f
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_CANCEL -> {
                        onChange(false)
                        view.scaleX = 1f
                        view.scaleY = 1f
                        view.alpha = 1f
                    }
                }
                true
            }
        }
        bindHold(R.id.btnLeft) { engine.inputLeft = it }
        bindHold(R.id.btnRight) { engine.inputRight = it }
        bindHold(R.id.btnGas) { engine.inputGas = it }
        bindHold(R.id.btnBrake) { engine.inputBrake = it }
        bindHold(R.id.btnNos) { engine.inputNos = it }
    }

    private fun startNewExpedition() {
        failModal.visibility = View.GONE
        engine.inputGas = false
        engine.inputBrake = false
        engine.inputLeft = false
        engine.inputRight = false
        engine.inputNos = false
        engine.requestResetExpedition()
        setMode(GameMode.DRIVE)
    }

    private fun setMode(m: GameMode) {
        engine.mode = m
        val inGarage = (m == GameMode.GARAGE)
        garagePanel.visibility = if (inGarage) View.VISIBLE else View.GONE
        garageBestBadge.visibility = if (inGarage) View.VISIBLE else View.GONE
        driveHud.visibility = if (inGarage) View.GONE else View.VISIBLE
        btnCamera.visibility = if (inGarage) View.GONE else View.VISIBLE
        btnReset.visibility = if (inGarage) View.GONE else View.VISIBLE

        if (inGarage) {
            failModal.visibility = View.GONE
            tvGarageBest.text = String.format(Locale.US, "%.2f KM", engine.bestDistKm)
        }

        if (inGarage) {
            btnModeGarage.setBackgroundResource(R.drawable.bg_btn_orange)
            btnModeGarage.setTextColor(Color.WHITE)
            btnModeDrive.background = null
            btnModeDrive.setTextColor(0xFFCBD5E1.toInt())
        } else {
            btnModeDrive.setBackgroundResource(R.drawable.bg_btn_orange)
            btnModeDrive.setTextColor(Color.WHITE)
            btnModeGarage.background = null
            btnModeGarage.setTextColor(0xFFCBD5E1.toInt())
        }
    }

    private fun cycleCamera() {
        engine.camMode = (engine.camMode + 1) % 3
        tvCamLabel.text = camNames[engine.camMode]
    }

    private fun setGarageTab(tab: String) {
        audio.playClick()
        garageTab = tab
        val tabs = listOf("build" to tabBuild, "power" to tabPower, "addons" to tabAddons)
        for ((id, view) in tabs) {
            if (id == tab) {
                view.setBackgroundResource(R.drawable.bg_btn_orange)
                view.setTextColor(Color.WHITE)
            } else {
                view.background = null
                view.setTextColor(0xFF94A3B8.toInt())
            }
        }
        renderGarageControls()
    }

    private fun applyAndSaveConfig() {
        cfg.saveTo(prefs)
        engine.applyConfig(cfg)
        updateGarageStats()
    }

    private fun updateGarageStats() {
        val eng = cfg.engineDef()
        val drv = cfg.drivetrainDef()
        val tire = cfg.tireDef()
        val susp = cfg.suspensionDef()
        val tank = cfg.fuelTankDef()
        statTorque.text = eng.power.toInt().toString()
        statGrip.text = "${(tire.grip * drv.gripMult * 100f).toInt()}%"
        statFuel.text = "${tank.cap.toInt()}L"
        statStab.text = "${(susp.stab * 100f).toInt()}%"
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun addSectionLabel(title: String) {
        val tv = TextView(this).apply {
            text = title.uppercase(Locale.US)
            setTextColor(0xFF94A3B8.toInt())
            textSize = 9f
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.12f
            setPadding(0, dp(8), 0, dp(4))
        }
        garageControls.addView(tv)
    }

    private fun addOptionGrid(items: List<Pair<String, String>>, selectedId: String, onSelect: (String) -> Unit) {
        var row: LinearLayout? = null
        items.forEachIndexed { idx, (id, label) ->
            if (idx % 2 == 0) {
                row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(5) }
                }
                garageControls.addView(row)
            }
            val active = (id == selectedId)
            val btn = TextView(this).apply {
                text = label
                gravity = Gravity.CENTER
                textSize = 11f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(if (active) 0xFFFDBA74.toInt() else 0xFFE2E8F0.toInt())
                setBackgroundResource(if (active) R.drawable.bg_part_btn_active else R.drawable.bg_part_btn)
                setPadding(dp(8), dp(8), dp(8), dp(8))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx % 2 == 0) marginEnd = dp(5)
                }
                setOnClickListener {
                    audio.playClick()
                    onSelect(id)
                }
            }
            row?.addView(btn)
        }
        if (items.size % 2 == 1) {
            row?.addView(View(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
            })
        }
    }

    private fun renderGarageControls() {
        garageControls.removeAllViews()
        when (garageTab) {
            "build" -> {
                addSectionLabel("Body Style")
                addOptionGrid(BODY_STYLES.map { it.id to it.label }, cfg.body) {
                    cfg.body = it; applyAndSaveConfig(); renderGarageControls()
                }
                addSectionLabel("Paint Color")
                val colorRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, dp(2), 0, dp(6))
                }
                for (hex in PAINT_COLORS) {
                    val active = (hex == cfg.color)
                    val swatch = View(this).apply {
                        val size = if (active) dp(30) else dp(26)
                        layoutParams = LinearLayout.LayoutParams(size, size).apply { marginEnd = dp(7) }
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.OVAL
                            setColor((0xFF000000L or hex.toLong()).toInt())
                            if (active) setStroke(dp(2), Color.WHITE)
                        }
                        setOnClickListener {
                            audio.playClick()
                            cfg.color = hex; applyAndSaveConfig(); renderGarageControls()
                        }
                    }
                    colorRow.addView(swatch)
                }
                garageControls.addView(colorRow)

                addSectionLabel("Tires")
                addOptionGrid(TIRES.map { it.id to it.label }, cfg.tires) {
                    cfg.tires = it; applyAndSaveConfig(); renderGarageControls()
                }
                addSectionLabel("Suspension Lift")
                addOptionGrid(SUSPENSIONS.map { it.id to it.label }, cfg.suspension) {
                    cfg.suspension = it; applyAndSaveConfig(); renderGarageControls()
                }
            }
            "power" -> {
                addSectionLabel("Engine")
                addOptionGrid(ENGINES.map { it.id to it.label }, cfg.engine) {
                    cfg.engine = it; applyAndSaveConfig(); renderGarageControls()
                }
                addSectionLabel("Drivetrain")
                addOptionGrid(DRIVETRAINS.map { it.id to it.label }, cfg.drivetrain) {
                    cfg.drivetrain = it; applyAndSaveConfig(); renderGarageControls()
                }
                addSectionLabel("Fuel Tank Capacity")
                addOptionGrid(FUEL_TANKS.map { it.id to it.label }, cfg.fuelTank) {
                    cfg.fuelTank = it; applyAndSaveConfig(); renderGarageControls()
                }
                val dampLabel = TextView(this).apply {
                    text = "SHOCK DAMPING: ${(cfg.damping * 100f).toInt()}%"
                    setTextColor(0xFF94A3B8.toInt())
                    textSize = 9f
                    typeface = Typeface.DEFAULT_BOLD
                    letterSpacing = 0.12f
                    setPadding(0, dp(10), 0, dp(4))
                }
                garageControls.addView(dampLabel)
                val slider = SeekBar(this).apply {
                    max = 12
                    progress = ((cfg.damping - 0.4f) / 0.05f).toInt().coerceIn(0, 12)
                    setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                        override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                            cfg.damping = 0.4f + p * 0.05f
                            dampLabel.text = "SHOCK DAMPING: ${(cfg.damping * 100f).toInt()}%"
                            if (fromUser) applyAndSaveConfig()
                        }
                        override fun onStartTrackingTouch(sb: SeekBar?) {}
                        override fun onStopTrackingTouch(sb: SeekBar?) {}
                    })
                }
                garageControls.addView(slider)
            }
            else -> {
                val toggles = listOf(
                    Triple("bullbar", "Bullbar & Winch Bumper", cfg.bullbar),
                    Triple("rollcage", "Rear Roll Cage", cfg.rollcage),
                    Triple("roofrack", "Roof Rack & LED Bar", cfg.roofrack),
                    Triple("exhaust", "Dual Exhaust Stacks", cfg.exhaust),
                    Triple("nos", "NOS Boost Bottle", cfg.nos)
                )
                for ((key, label, isOn) in toggles) {
                    val row = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setBackgroundResource(if (isOn) R.drawable.bg_part_btn_active else R.drawable.bg_part_btn)
                        setPadding(dp(12), dp(10), dp(12), dp(10))
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply { bottomMargin = dp(6) }
                        addView(TextView(context).apply {
                            text = label
                            textSize = 11f
                            typeface = Typeface.DEFAULT_BOLD
                            setTextColor(if (isOn) Color.WHITE else 0xFF94A3B8.toInt())
                            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                        })
                        addView(TextView(context).apply {
                            text = if (isOn) "ON" else "OFF"
                            textSize = 10f
                            typeface = Typeface.DEFAULT_BOLD
                            setTextColor(if (isOn) 0xFF34D399.toInt() else 0xFF64748B.toInt())
                        })
                        setOnClickListener {
                            audio.playClick()
                            when (key) {
                                "bullbar" -> cfg.bullbar = !cfg.bullbar
                                "rollcage" -> cfg.rollcage = !cfg.rollcage
                                "roofrack" -> cfg.roofrack = !cfg.roofrack
                                "exhaust" -> cfg.exhaust = !cfg.exhaust
                                "nos" -> cfg.nos = !cfg.nos
                            }
                            applyAndSaveConfig()
                            renderGarageControls()
                        }
                    }
                    garageControls.addView(row)
                }
            }
        }
    }

    // ---- Callbacks from OpenGL Engine Thread ----
    override fun onHudUpdate(snapshot: HudSnapshot) {
        mainHandler.post {
            hudSpeed.text = snapshot.speedKmh.toString()
            hudDistKm.text = String.format(Locale.US, "%.2f", snapshot.distKm)
            hudTimer.text = formatTime(snapshot.timerSec)
            hudBiomeName.text = "Track ${snapshot.biomeIndex}: ${snapshot.biomeName}"
            hudSurface.text = snapshot.surface
            hudProgressBar.progress = (snapshot.biomeProgress * 1000f).toInt().coerceIn(0, 1000)
            hudAlt.text = "Alt: ${snapshot.altitudeM}m"
            hudNextBiomeDist.text = String.format(Locale.US, "Next: %.2f km", snapshot.nextBiomeKm)
            when (snapshot.edgeState) {
                0 -> { hudEdgeWarn.text = "ON ROAD"; hudEdgeWarn.setTextColor(0xFF34D399.toInt()) }
                1 -> { hudEdgeWarn.text = "⚠ EDGE!"; hudEdgeWarn.setTextColor(0xFFFB7185.toInt()) }
                else -> { hudEdgeWarn.text = "FALLING!"; hudEdgeWarn.setTextColor(0xFFEF4444.toInt()) }
            }
            hudFuelText.text = "${snapshot.fuelPct}%"
            hudFuelBar.progress = snapshot.fuelPct
            hudNosText.text = "${snapshot.nosPct}%"
            hudNosBar.progress = snapshot.nosPct
            hudRpmText.text = snapshot.rpm.toString()
            hudRpmBar.progress = (snapshot.rpmNorm * 100f).toInt().coerceIn(0, 100)
        }
    }

    override fun onBiomeTransition(biome: BiomeDef) {
        mainHandler.post {
            mainHandler.removeCallbacks(hideBannerTask)
            bannerSub.text = "SEAMLESS TRANSITION • TRACK ${biome.index}"
            bannerTitle.text = "ENTERING: ${biome.name.uppercase(Locale.US)}"
            biomeBanner.visibility = View.VISIBLE
            biomeBanner.alpha = 0f
            biomeBanner.translationY = -28f
            biomeBanner.animate().alpha(1f).translationY(0f).setDuration(350).start()
            mainHandler.postDelayed(hideBannerTask, 3000L)
        }
    }

    override fun onPopup(text: String, colorHex: Int) {
        mainHandler.post {
            mainHandler.removeCallbacks(hidePopupTask)
            tvFloatPopup.text = text
            tvFloatPopup.setTextColor((0xFF000000L or colorHex.toLong()).toInt())
            tvFloatPopup.visibility = View.VISIBLE
            tvFloatPopup.alpha = 1f
            tvFloatPopup.translationY = 0f
            tvFloatPopup.animate().alpha(0f).translationY(-70f).setDuration(1050).start()
            mainHandler.postDelayed(hidePopupTask, 1080L)
        }
    }

    override fun onFail(type: FailType, distKm: Float, timeSec: Float, biomeName: String, isNewBest: Boolean) {
        mainHandler.post {
            if (isNewBest) {
                prefs.edit().putFloat("best_dist_km", distKm).apply()
            }
            if (type == FailType.CLIFF) {
                failBadge.text = "CLIFF DROP"
                failTitle.text = "FELL OFF THE CLIFF"
                failSub.text = "Stay inside the glowing roadside markers."
            } else {
                failBadge.text = "EMPTY TANK"
                failTitle.text = "OUT OF FUEL"
                failSub.text = "Collect the glowing red petrol cans along the route."
            }
            failDist.text = String.format(Locale.US, "%.2f km", distKm) + if (isNewBest) " ★" else ""
            failTime.text = formatTime(timeSec)
            failBiome.text = biomeName.substringBefore(' ')
            failModal.visibility = View.VISIBLE
        }
    }

    override fun onHaptic(strength: Int) {
        try {
            val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            val ms = when (strength) {
                1 -> 18L
                2 -> 42L
                else -> 95L
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val amp = when (strength) { 1 -> 80; 2 -> 160; else -> 255 }
                vib.vibrate(VibrationEffect.createOneShot(ms, amp))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(ms)
            }
        } catch (_: Throwable) {}
    }

    // Hardware keyboard / gamepad support too!
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_DPAD_UP -> engine.inputGas = true
            KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_DPAD_DOWN -> engine.inputBrake = true
            KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_DPAD_LEFT -> engine.inputLeft = true
            KeyEvent.KEYCODE_D, KeyEvent.KEYCODE_DPAD_RIGHT -> engine.inputRight = true
            KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_SHIFT_LEFT -> engine.inputNos = true
            KeyEvent.KEYCODE_C -> cycleCamera()
            KeyEvent.KEYCODE_R -> startNewExpedition()
            KeyEvent.KEYCODE_G -> setMode(if (engine.mode == GameMode.GARAGE) GameMode.DRIVE else GameMode.GARAGE)
            else -> return super.onKeyDown(keyCode, event)
        }
        return true
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_DPAD_UP -> engine.inputGas = false
            KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_DPAD_DOWN -> engine.inputBrake = false
            KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_DPAD_LEFT -> engine.inputLeft = false
            KeyEvent.KEYCODE_D, KeyEvent.KEYCODE_DPAD_RIGHT -> engine.inputRight = false
            KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_SHIFT_LEFT -> engine.inputNos = false
            else -> return super.onKeyUp(keyCode, event)
        }
        return true
    }

    private fun formatTime(sec: Float): String {
        val m = (sec / 60f).toInt()
        val s = (sec % 60f).toInt()
        return String.format(Locale.US, "%02d:%02d", m, s)
    }

    private fun enableImmersiveMode() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
            window.insetsController?.let {
                it.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
                it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                    View.SYSTEM_UI_FLAG_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                )
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) enableImmersiveMode()
    }

    override fun onResume() {
        super.onResume()
        glView.onResume()
        audio.start()
    }

    override fun onPause() {
        super.onPause()
        engine.inputGas = false
        engine.inputBrake = false
        engine.inputLeft = false
        engine.inputRight = false
        engine.inputNos = false
        audio.stop()
        glView.onPause()
    }
}
