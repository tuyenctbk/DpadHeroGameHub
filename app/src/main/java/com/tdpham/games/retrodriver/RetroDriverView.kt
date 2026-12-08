package com.tdpham.games.retrodriver

import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.util.AttributeSet
import android.view.Choreographer
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import androidx.core.content.edit
import androidx.core.graphics.withSave
import com.tdpham.games.R
import com.tdpham.games.common.CelebrationManager
import com.tdpham.games.common.GameView
import com.tdpham.games.common.HapticManager
import com.tdpham.games.common.ScoreManager
import com.tdpham.games.common.ScreenShake
import com.tdpham.games.common.SettingsManager
import com.tdpham.games.common.SoundManager
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * High-Performance Canvas-based 60 FPS 3D Arcade Superbike Racing Game.
 * Features:
 * - 60 FPS Choreographer render loop with deterministic physics delta-time.
 * - Continuous D-Pad, Gamepad Analog Stick, and Keyboard input with smooth acceleration/steering curves.
 * - Manual Nitro Boost system with plasma exhaust and peripheral speed lines.
 * - Slipstream / Drafting mechanic to slingshot past rivals.
 * - Near-Miss grazing bonuses and real-time overtakes counter.
 * - 3D Rotating collectible arcade gold coins.
 * - Layered synthwave parallax horizons (Neon Grid Mountains, Cyber City Skyline, Desert Mesas, Aurora Borealis).
 * - Real-time Track Radar minimap, Lap Stopwatch, and digital LED speedometer HUD.
 * - Screen shake, metallic sparks, tire skid marks, and rich sound/haptic feedback.
 */
class RetroDriverView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr), GameView {

    override var gameKey: String = "retrodriver"
    override var onGameOver: ((Int) -> Unit)? = null

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val screenShake = ScreenShake()
    private val celebrationManager = CelebrationManager()

    private var isInitialized = false
    private var isRunning = false
    private var gameOver = false
    private var gamePaused = true
    private var gameWon = false

    // Shaders for dynamic skies & horizons (cached by view dimensions)
    private var skyGradSunset: LinearGradient? = null
    private var skyGradMidnight: LinearGradient? = null
    private var skyGradDawn: LinearGradient? = null
    private var skyGradDaylight: LinearGradient? = null
    private var sunGrad: RadialGradient? = null
    private val sunGradMatrix = Matrix()
    private var cachedGradWidth = 0
    private var cachedGradHeight = 0

    private val drawPath = Path()
    private val drawRectF = RectF()
    private val clipBoundsRect = Rect()

    // Projection scratch outputs for zero-allocation object projection
    private var projectedX = 0f
    private var projectedY = 0f
    private var projectedW = 0f

    private var coinsCollectedSession = 0

    // Pre-allocated HUD & Competitor helpers to avoid per-frame GC churn
    private val hudStringBuilder = StringBuilder(128)
    private var cachedLeftHeaderText: String = ""
    private var cachedLeftHeaderKey: Long = Long.MIN_VALUE
    private var cachedRightHeaderText: String = ""
    private var cachedRightHeaderBestMs: Long = Long.MIN_VALUE
    private var cachedRightHeaderCoins: Int = -1
    private var cachedSpeedText: String = ""
    private var cachedSpeedMph: Int = -1
    private var cachedRankText: String = ""
    private var cachedRankValue: Int = -1
    private var cachedFinishSubtitle: String = ""
    private var cachedGameOverSubtitle: String = ""
    private var cachedGameOverScore: Int = Int.MIN_VALUE
    private var cachedPausedSubtitle: String = ""
    private var cachedPausedKey: Int = Int.MIN_VALUE

    // Cached localized HUD & overlay labels (loaded once to avoid per-frame resource lookups)
    private val labelDefaultCircuit: String by lazy { context.getString(R.string.retro_hud_default_circuit) }
    private val labelLap: String by lazy { context.getString(R.string.retro_hud_lap) }
    private val labelTime: String by lazy { context.getString(R.string.retro_hud_time) }
    private val labelBest: String by lazy { context.getString(R.string.retro_hud_best) }
    private val labelCoins: String by lazy { context.getString(R.string.retro_hud_coins) }
    private val labelMph: String by lazy { context.getString(R.string.retro_hud_mph) }
    private val labelPos: String by lazy { context.getString(R.string.retro_hud_pos) }
    private val labelSlipstream: String by lazy { context.getString(R.string.retro_hud_slipstream) }
    private val labelNitroBoost: String by lazy { context.getString(R.string.retro_hud_nitro_boost) }
    private val labelGo: String by lazy { context.getString(R.string.retro_driver_go) }
    private val labelFinish: String by lazy { context.getString(R.string.retro_driver_finish) }
    private val labelFinalLap: String by lazy { context.getString(R.string.retro_driver_final_lap) }
    private val labelGameOver: String by lazy { context.getString(R.string.game_over) }
    private val labelFinalScore: String by lazy { context.getString(R.string.final_score_label) }
    private val labelRestartHint: String by lazy { context.getString(R.string.restart_hint) }
    private val labelGameTitle: String by lazy { context.getString(R.string.game_retrodriver) }
    private val labelResumeHint: String by lazy { context.getString(R.string.resume_hint) }

    private val visibleCarIndices = IntArray(24)
    private val visibleCarRelZ = FloatArray(24)
    private val rankLabels = arrayOf(
        "1st", "2nd", "3rd", "4th", "5th", "6th", "7th", "8th", "9th", "10th",
        "11th", "12th", "13th", "14th", "15th", "16th", "17th", "18th", "19th", "20th", "21st"
    )
    private val cachedVehicleColors = intArrayOf(
        COLOR_VEHICLE_RED,
        COLOR_VEHICLE_YELLOW,
        COLOR_VEHICLE_CYAN,
        COLOR_VEHICLE_GREEN
    )
    private val competitorColors = intArrayOf(
        COLOR_COMPETITOR_AMBER,
        COLOR_NEON_CYAN,
        COLOR_COMPETITOR_PURPLE,
        COLOR_BUSH
    )

    // Core Racing Physics
    private var score = 0
    private var bonusScore = 0
    private var best = 0
    private var savedBest = 0
    private var gameOverReported = false
    private var speed = 0f
    private var baseMaxSpeed = 150f
    private var distance = 0f
    private var playerX = 0f // -1.0 is left road edge, 1.0 is right edge
    private var playerVx = 0f
    private var position = 0f // camera distance along track Z
    private var steerAngle = 0f // tilt roll angle for player motorcycle

    // Key & Controller State Tracking for Continuous Input
    private var keyUpPressed = false
    private var keyDownPressed = false
    private var keyLeftPressed = false
    private var keyRightPressed = false
    private var analogGasActive = false
    private var analogBrakeActive = false
    private var touchGasActive = false
    private var analogStickX = 0f
    private var analogStickY = 0f

    // Road parameters
    private val segmentLength = 200f
    private val roadWidth = 2000f
    private val cameraHeight = 1000f
    private val drawDistance = 85 // visible segments
    private val segments = mutableListOf<RoadSegment>()

    // Track Items & Competitors
    private val traffic = mutableListOf<TrafficCar>()
    private val boostPads = mutableListOf<BoostPad>()
    private val oilSlicks = mutableListOf<OilSlick>()
    private val barriers = mutableListOf<RoadBarrier>()
    private val trackCoins = mutableListOf<TrackCoin>()
    private val exhaustParticles = mutableListOf<ExhaustParticle>()
    private val sparkParticles = mutableListOf<SparkParticle>()
    private val coinParticles = mutableListOf<CoinParticle>()
    private val skidMarks = mutableListOf<SkidMark>()
    private val floatingPopups = mutableListOf<FloatingPopup>()

    // Object pools to avoid per-frame particle allocations
    private val exhaustPool = ArrayList<ExhaustParticle>(MAX_EXHAUST_PARTICLES)
    private val sparkPool = ArrayList<SparkParticle>(MAX_SPARK_PARTICLES)
    private val coinParticlePool = ArrayList<CoinParticle>(MAX_COIN_PARTICLES)
    private val skidPool = ArrayList<SkidMark>(MAX_SKID_MARKS)

    // Nitro System
    private var nitroCharge = 1.0f // 0.0 to 1.0
    private var turboUntil = 0L

    // Slipstream / Drafting System
    private var isDrafting = false

    // Loss of Control & Invincibility
    private var invincibleUntil = 0L
    private var oilSpinUntil = 0L
    private var lossOfControlUntil = 0L
    private var nearMissCooldownUntil = 0L
    private var pausedAtMs = 0L

    // Vehicle Specifications (4 Distinct Superbikes)
    private var selectedCarIndex = 0
    data class VehicleSpec(val name: String, val colorHex: String, val topSpeed: Float, val accelRate: Float, val handlingRate: Float, val nitroRate: Float)
    private val vehicleSpecs = arrayOf(
        VehicleSpec("Suzuki Red", "#FF1744", 150f, 18f, 0.09f, 1.0f),
        VehicleSpec("Yamaha Yellow", "#FFEA00", 145f, 24f, 0.08f, 1.2f),
        VehicleSpec("Cyber Cyan", "#00E5FF", 155f, 16f, 0.12f, 1.1f),
        VehicleSpec("Kawasaki Neon", "#39FF14", 165f, 20f, 0.07f, 1.4f)
    )

    // Map & Championship Configuration
    private var selectedMapIndex = 0
    private var totalLaps = 3
    private var currentLap = 1
    private val trackLengthSegments = 240
    private var lapStartTime = 0L
    private var currentLapTimeMs = 0L
    private var bestLapTimeMs = 0L
    private var lapMessageUntil = 0L
    private var lapMessage = ""

    // Starting Countdown
    private var countdown = 3
    private var countdownStartTime = 0L
    private var goBannerUntil = 0L

    // Themes
    data class RoadThemeColors(val grass1: Int, val grass2: Int, val rumble1: Int, val rumble2: Int, val road1: Int, val road2: Int)
    private val themes = arrayOf(
        RoadThemeColors(COLOR_NEON_GRASS_1, COLOR_NEON_GRASS_2, Color.WHITE, COLOR_TAILLIGHT, COLOR_NEON_ROAD_1, COLOR_NEON_ROAD_2), // Neon Sunset
        RoadThemeColors(COLOR_DESERT_GRASS_1, COLOR_DESERT_GRASS_2, Color.WHITE, COLOR_DESERT_RUMBLE_2, COLOR_DESERT_ROAD_1, COLOR_DESERT_ROAD_2), // Desert Sunset
        RoadThemeColors(COLOR_CYBER_GRASS_1, COLOR_CYBER_GRASS_2, COLOR_NEON_CYAN, COLOR_NEON_MAGENTA, Color.BLACK, COLOR_CYBER_ROAD_2), // Cyber Night
        RoadThemeColors(COLOR_SNOW_GRASS_1, COLOR_SNOW_GRASS_2, Color.WHITE, COLOR_SNOW_RUMBLE_2, COLOR_SNOW_ROAD_1, COLOR_SNOW_ROAD_2)  // Snowy Peak
    )
    private var selectedThemeIndex = 0
    private var cameraCurvatureOffset = 0f
    private var animationTick = 0

    // Vsync 60 FPS Choreographer Loop
    private var lastFrameTimeNanos = 0L
    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!isRunning || windowVisibility != View.VISIBLE || !isAttachedToWindow) {
                isRunning = false
                return
            }

            if (gamePaused && !gameOver && !gameWon) {
                isRunning = false
                return
            }

            if (lastFrameTimeNanos == 0L) {
                lastFrameTimeNanos = frameTimeNanos
            }
            val deltaSec = ((frameTimeNanos - lastFrameTimeNanos) / 1_000_000_000f).coerceIn(0.005f, 0.04f)
            lastFrameTimeNanos = frameTimeNanos

            if (!gamePaused && !gameOver && !gameWon) {
                updatePhysics(deltaSec)
            } else if (gameOver || gameWon) {
                if (celebrationManager.isActive()) {
                    celebrationManager.update()
                } else {
                    isRunning = false
                    invalidate()
                    return
                }
            }

            animationTick++
            invalidate()
            if (isRunning) {
                Choreographer.getInstance().postFrameCallback(this)
            }
        }
    }

    private fun startFrameLoop() {
        if (!isAttachedToWindow || windowVisibility != View.VISIBLE) return
        if (gamePaused && !gameOver && !gameWon) return
        if ((gameOver || gameWon) && !celebrationManager.isActive()) return
        if (!isRunning) {
            isRunning = true
            lastFrameTimeNanos = 0L
            Choreographer.getInstance().removeFrameCallback(frameCallback)
            Choreographer.getInstance().postFrameCallback(frameCallback)
        }
    }

    private fun stopFrameLoop() {
        isRunning = false
        Choreographer.getInstance().removeFrameCallback(frameCallback)
    }

    // Data Structures
    data class RoadSegment(
        val index: Int,
        var curve: Float,
        var hill: Float,
        var color: RoadColors,
        val decorationType: Int = 0, // 0: None, 1: Palm Tree, 2: Bush/Cactus, 3: Warning Sign, 4: Cyber Streetlamp
        val decorationSide: Float = 0f
    ) {
        var screenX: Float = 0f
        var screenY: Float = 0f
        var screenW: Float = 0f
        var scale: Float = 0f
    }

    data class RoadColors(val grass: Int, val rumble: Int, val road: Int)
    data class TrafficCar(var offset: Float, var z: Float, val speed: Float, val color: Int, var targetOffset: Float = offset, var lastLaneChangeTime: Long = 0L, val type: Int = Random.nextInt(0, 2))
    data class BoostPad(var offset: Float, var z: Float)
    data class OilSlick(var offset: Float, var z: Float)
    data class RoadBarrier(var offset: Float, var z: Float)
    data class TrackCoin(var offset: Float, var z: Float, var collected: Boolean = false)
    data class ExhaustParticle(var x: Float, var y: Float, var vx: Float, var vy: Float, var size: Float, var color: Int, var alpha: Int)
    data class SparkParticle(var x: Float, var y: Float, var vx: Float, var vy: Float, var size: Float, var color: Int, var alpha: Int)
    data class CoinParticle(var x: Float, var y: Float, var vx: Float, var vy: Float, var size: Float, var alpha: Int)
    data class SkidMark(var x: Float, var y: Float, var w: Float, var alpha: Int)
    data class FloatingPopup(val text: String, var x: Float, var y: Float, val color: Int, var alpha: Int = 255)

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        textPaint.typeface = Typeface.DEFAULT_BOLD
        RetroDriverMapCatalog.validateAllMaps()
        resetGame()
        isInitialized = true
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        startFrameLoop()
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (!hasWindowFocus) {
            resetKeyStates()
        }
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == View.VISIBLE) {
            startFrameLoop()
        } else {
            stopFrameLoop()
            resetKeyStates()
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        stopFrameLoop()
        resetKeyStates()
        celebrationManager.clear()
    }

    private fun buildRoad() {
        segments.clear()
        boostPads.clear()
        oilSlicks.clear()
        barriers.clear()
        trackCoins.clear()

        val currentMap = RetroDriverMapCatalog.getMap(selectedMapIndex)
        selectedThemeIndex = currentMap.themeIndex.coerceIn(themes.indices)
        val numSegments = trackLengthSegments

        val theme = themes[selectedThemeIndex]
        val colors1 = RoadColors(theme.grass1, theme.rumble1, theme.road1)
        val colors2 = RoadColors(theme.grass2, theme.rumble2, theme.road2)

        val curvePoints = FloatArray(numSegments)
        val hillPoints = FloatArray(numSegments)
        var segIdx = 0
        for (chunk in currentMap.chunks) {
            for (j in 0 until chunk.length) {
                if (segIdx + j < numSegments) {
                    curvePoints[segIdx + j] = chunk.curve
                    hillPoints[segIdx + j] = chunk.hill
                }
            }
            segIdx += chunk.length
        }
        while (segIdx < numSegments) {
            curvePoints[segIdx] = 0f
            hillPoints[segIdx] = 0f
            segIdx++
        }

        val checkColors1 = RoadColors(theme.grass1, Color.BLACK, Color.WHITE)
        val checkColors2 = RoadColors(theme.grass2, Color.WHITE, Color.BLACK)
        val finishStart = numSegments - 5

        for (i in 0 until numSegments) {
            val curveVal = curvePoints[i]
            val hillVal = hillPoints[i]
            val isCheckered = i in finishStart until numSegments
            val color = if (isCheckered) {
                if (i % 2 == 0) checkColors1 else checkColors2
            } else {
                if ((i / 3) % 2 == 0) colors1 else colors2
            }

            var decType = 0
            var decSide = 0f
            if (i % 3 == 0 && !isCheckered) {
                decType = when {
                    abs(curveVal) > 5f && i % 6 == 0 -> 3 // Warning Chevron Sign on sharp curves
                    selectedThemeIndex == 2 && i % 4 == 0 -> 4 // Cyber Streetlamp
                    selectedThemeIndex == 3 -> 2 // Snowy Pine
                    selectedThemeIndex == 1 -> 2 // Desert Cactus
                    else -> if (Random.nextBoolean()) 1 else 2 // Palm tree / bush
                }
                decSide = if (curveVal > 0) -1.8f else 1.8f
            }

            segments.add(RoadSegment(i, curveVal, hillVal, color, decType, decSide))
        }

        // Spawn Handcrafted Map Obstacles
        for (obs in currentMap.obstacles) {
            val clampedSeg = obs.segIndex.coerceIn(0, numSegments - 1)
            val z = clampedSeg * segmentLength
            when (obs.type) {
                0 -> boostPads.add(BoostPad(obs.offset, z))
                1 -> oilSlicks.add(OilSlick(obs.offset, z))
                2 -> barriers.add(RoadBarrier(obs.offset, z))
            }
        }

        // Procedurally spawn collectible arcade gold coins in clusters along curves and apexes
        val coinLimit = min(230, numSegments - 5)
        for (i in 20 until coinLimit step 16) {
            val curveAtI = curvePoints[i]
            val coinOffset = when {
                curveAtI > 3f -> 0.45f
                curveAtI < -3f -> -0.45f
                else -> if (i % 32 == 0) -0.3f else 0.3f
            }
            repeat(3) { cIdx ->
                trackCoins.add(TrackCoin(coinOffset, (i + cIdx * 1.5f) * segmentLength))
            }
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0 && (w != cachedGradWidth || h != cachedGradHeight)) {
            cachedGradWidth = w
            cachedGradHeight = h
            val horizonH = (h * 0.5f).coerceAtLeast(1f)
            skyGradSunset = LinearGradient(0f, 0f, 0f, horizonH, COLOR_SKY_SUNSET_TOP, COLOR_SKY_SUNSET_BOTTOM, Shader.TileMode.CLAMP)
            skyGradMidnight = LinearGradient(0f, 0f, 0f, horizonH, Color.BLACK, COLOR_SKY_MIDNIGHT_BOTTOM, Shader.TileMode.CLAMP)
            skyGradDawn = LinearGradient(0f, 0f, 0f, horizonH, COLOR_SKY_DAWN_TOP, COLOR_SKY_DAWN_BOTTOM, Shader.TileMode.CLAMP)
            skyGradDaylight = LinearGradient(0f, 0f, 0f, horizonH, COLOR_SKY_DAYLIGHT_TOP, COLOR_SKY_DAYLIGHT_BOTTOM, Shader.TileMode.CLAMP)

            val sunR = (w * 0.13f).coerceAtLeast(1f)
            val sunX = w / 2f
            val sunY = horizonH - 15f
            sunGrad = RadialGradient(sunX, sunY, sunR, COLOR_SUN_INNER, COLOR_SUN_OUTER, Shader.TileMode.CLAMP)
        }
    }

    private fun persistHighScoreIfNeeded() {
        if (!isInEditMode && score > savedBest) {
            ScoreManager.updateHighScore(context, gameKey, score)
            savedBest = score
            if (score > best) best = score
        }
    }

    private fun shiftTimersForResume() {
        val pausedAt = pausedAtMs
        pausedAtMs = 0L
        if (pausedAt <= 0L) return
        val pauseDelta = (now() - pausedAt).coerceAtLeast(0L)
        if (pauseDelta == 0L) return
        if (countdownStartTime > 0L) countdownStartTime += pauseDelta
        if (goBannerUntil > 0L) goBannerUntil += pauseDelta
        if (lapStartTime > 0L) lapStartTime += pauseDelta
        if (lapMessageUntil > 0L) lapMessageUntil += pauseDelta
        if (turboUntil > 0L) turboUntil += pauseDelta
        if (invincibleUntil > 0L) invincibleUntil += pauseDelta
        if (oilSpinUntil > 0L) oilSpinUntil += pauseDelta
        if (lossOfControlUntil > 0L) lossOfControlUntil += pauseDelta
        if (nearMissCooldownUntil > 0L) nearMissCooldownUntil += pauseDelta
        for (i in 0 until traffic.size) {
            val car = traffic[i]
            if (car.lastLaneChangeTime > 0L) {
                car.lastLaneChangeTime += pauseDelta
            }
        }
    }

    override fun startGame() {
        requestFocus()
        if (gameWon || gameOver) {
            invalidate()
            return
        }
        if (gamePaused) {
            shiftTimersForResume()
            gamePaused = false
        }
        lastFrameTimeNanos = 0L
        startFrameLoop()
        invalidate()
    }

    override fun pause() {
        if (!gamePaused) {
            pausedAtMs = now()
        }
        gamePaused = true
        stopFrameLoop()
        resetKeyStates()
        if (isInitialized) {
            persistHighScoreIfNeeded()
        }
        invalidate()
    }

    override fun resume() {
        if (gameWon || gameOver) {
            if (celebrationManager.isActive()) {
                startFrameLoop()
            }
            invalidate()
            return
        }
        if (gamePaused) {
            shiftTimersForResume()
            gamePaused = false
        }
        lastFrameTimeNanos = 0L
        startFrameLoop()
        invalidate()
    }

    override fun toggleSound(): Boolean = SoundManager.toggleSound()

    override fun resetGame() {
        score = 0
        bonusScore = 0
        savedBest = if (!isInEditMode) ScoreManager.getHighScore(context, gameKey) else 0
        best = savedBest
        gameOverReported = false
        coinsCollectedSession = 0
        speed = 0f
        distance = 0f
        position = 0f
        playerX = 0f
        playerVx = 0f
        steerAngle = 0f
        currentLap = 1
        lapStartTime = 0L
        currentLapTimeMs = 0L
        bestLapTimeMs = 0L
        lapMessageUntil = 0L
        lapMessage = ""
        cameraCurvatureOffset = 0f
        animationTick = 0
        lastFrameTimeNanos = 0L

        turboUntil = 0L
        invincibleUntil = 0L
        oilSpinUntil = 0L
        lossOfControlUntil = 0L
        nearMissCooldownUntil = 0L
        goBannerUntil = 0L

        traffic.clear()
        recycleAllParticles()
        floatingPopups.clear()

        cachedLeftHeaderKey = Long.MIN_VALUE
        cachedLeftHeaderText = ""
        cachedRightHeaderBestMs = Long.MIN_VALUE
        cachedRightHeaderCoins = -1
        cachedRightHeaderText = ""
        cachedSpeedMph = -1
        cachedSpeedText = ""
        cachedRankValue = -1
        cachedRankText = ""
        cachedFinishSubtitle = ""
        cachedGameOverScore = Int.MIN_VALUE
        cachedGameOverSubtitle = ""
        cachedPausedKey = Int.MIN_VALUE
        cachedPausedSubtitle = ""

        gameOver = false
        gameWon = false
        gamePaused = true
        nitroCharge = 1.0f
        isDrafting = false
        screenShake.trigger(0, 0f)

        resetKeyStates()

        // Load settings
        val prefs = context.getSharedPreferences(RetroDriverOptionsDialog.PREFS_NAME, Context.MODE_PRIVATE)
        val prefVehicle = prefs.getInt(RetroDriverOptionsDialog.KEY_CAR_INDEX, 0)
        selectedCarIndex = prefVehicle.coerceIn(0, vehicleSpecs.size - 1)
        baseMaxSpeed = vehicleSpecs[selectedCarIndex].topSpeed

        val prefMap = prefs.getInt(RetroDriverOptionsDialog.KEY_MAP_INDEX, 0)
        selectedMapIndex = prefMap.coerceIn(0, RetroDriverMapCatalog.maps.size - 1)

        totalLaps = prefs.getInt(RetroDriverOptionsDialog.KEY_LAPS, 3).coerceIn(1, 5)

        buildRoad()

        val nowMs = now()
        // Populate 20 competitor vehicles
        for (i in 0 until 20) {
            val segIdx = 16 + i * 11
            val z = segIdx * segmentLength
            val offset = if (i % 2 == 0) -0.55f else 0.55f
            val competitorSpeed = 38f + Random.nextFloat() * 14f
            val color = competitorColors[i % competitorColors.size]
            val type = if (i % 2 == 0) 1 else 0 // Bike (1) or Sports Car (0)
            traffic.add(
                TrafficCar(
                    offset = offset,
                    z = z,
                    speed = competitorSpeed,
                    color = color,
                    lastLaneChangeTime = nowMs + Random.nextLong(0L, 2500L),
                    type = type
                )
            )
        }

        countdown = 3
        countdownStartTime = nowMs
        pausedAtMs = nowMs
        celebrationManager.clear()
        invalidate()
    }

    private fun resetKeyStates() {
        keyUpPressed = false
        keyDownPressed = false
        keyLeftPressed = false
        keyRightPressed = false
        analogGasActive = false
        analogBrakeActive = false
        touchGasActive = false
        analogStickX = 0f
        analogStickY = 0f
    }

    private fun recycleAllParticles() {
        for (i in exhaustParticles.size - 1 downTo 0) {
            if (exhaustPool.size < MAX_EXHAUST_PARTICLES) exhaustPool.add(exhaustParticles[i])
        }
        exhaustParticles.clear()
        for (i in sparkParticles.size - 1 downTo 0) {
            if (sparkPool.size < MAX_SPARK_PARTICLES) sparkPool.add(sparkParticles[i])
        }
        sparkParticles.clear()
        for (i in coinParticles.size - 1 downTo 0) {
            if (coinParticlePool.size < MAX_COIN_PARTICLES) coinParticlePool.add(coinParticles[i])
        }
        coinParticles.clear()
        for (i in skidMarks.size - 1 downTo 0) {
            if (skidPool.size < MAX_SKID_MARKS) skidPool.add(skidMarks[i])
        }
        skidMarks.clear()
    }

    private fun spawnExhaust(x: Float, y: Float, vx: Float, vy: Float, size: Float, color: Int, alpha: Int) {
        if (exhaustParticles.size >= MAX_EXHAUST_PARTICLES) return
        val p = if (exhaustPool.isNotEmpty()) {
            exhaustPool.removeAt(exhaustPool.size - 1).also {
                it.x = x; it.y = y; it.vx = vx; it.vy = vy
                it.size = size; it.color = color; it.alpha = alpha
            }
        } else {
            ExhaustParticle(x, y, vx, vy, size, color, alpha)
        }
        exhaustParticles.add(p)
    }

    private fun spawnSpark(x: Float, y: Float, vx: Float, vy: Float, size: Float, color: Int, alpha: Int) {
        if (sparkParticles.size >= MAX_SPARK_PARTICLES) return
        val p = if (sparkPool.isNotEmpty()) {
            sparkPool.removeAt(sparkPool.size - 1).also {
                it.x = x; it.y = y; it.vx = vx; it.vy = vy
                it.size = size; it.color = color; it.alpha = alpha
            }
        } else {
            SparkParticle(x, y, vx, vy, size, color, alpha)
        }
        sparkParticles.add(p)
    }

    private fun spawnCoinParticle(x: Float, y: Float, vx: Float, vy: Float, size: Float, alpha: Int) {
        if (coinParticles.size >= MAX_COIN_PARTICLES) return
        val p = if (coinParticlePool.isNotEmpty()) {
            coinParticlePool.removeAt(coinParticlePool.size - 1).also {
                it.x = x; it.y = y; it.vx = vx; it.vy = vy
                it.size = size; it.alpha = alpha
            }
        } else {
            CoinParticle(x, y, vx, vy, size, alpha)
        }
        coinParticles.add(p)
    }

    private fun spawnSkidMark(x: Float, y: Float, w: Float, alpha: Int) {
        if (skidMarks.size >= MAX_SKID_MARKS) return
        val s = if (skidPool.isNotEmpty()) {
            skidPool.removeAt(skidPool.size - 1).also {
                it.x = x; it.y = y; it.w = w; it.alpha = alpha
            }
        } else {
            SkidMark(x, y, w, alpha)
        }
        skidMarks.add(s)
    }

    private fun addFloatingPopup(text: String, x: Float, y: Float, color: Int) {
        if (floatingPopups.size >= MAX_FLOATING_POPUPS) {
            floatingPopups.removeAt(0)
        }
        floatingPopups.add(FloatingPopup(text, x, y, color))
    }

    private fun positiveMod(value: Float, mod: Float): Float {
        if (mod <= 0f || !value.isFinite()) return 0f
        val r = value % mod
        val res = if (r < 0f) r + mod else r
        return if (res >= mod) 0f else res
    }

    private fun wrappedSignedDeltaZ(targetZ: Float, refZ: Float, loopLen: Float): Float {
        var d = positiveMod(targetZ - refZ, loopLen)
        if (d > loopLen * 0.5f) {
            d -= loopLen
        }
        return d
    }

    private fun computePlayerRank(safePos: Float): Int {
        val totalRacers = traffic.size + 1
        var passedCount = 0
        for (i in 0 until traffic.size) {
            val carZ = traffic[i].z
            if (carZ.isFinite() && safePos > carZ) {
                passedCount++
            }
        }
        return (totalRacers - passedCount).coerceIn(1, totalRacers)
    }

    private fun cacheFinishSummary() {
        val safePos = if (position.isFinite()) position else 0f
        val currentRank = computePlayerRank(safePos)
        val rankStr = rankLabels[(currentRank - 1).coerceIn(0, rankLabels.lastIndex)]
        val currentMap = RetroDriverMapCatalog.getMap(selectedMapIndex)
        val bestSec = String.format(Locale.US, "%.2fs", bestLapTimeMs.coerceAtLeast(0L) / 1000f)
        cachedFinishSubtitle = "You completed ${currentMap.name} in $rankStr place!\nFinal Score: $score  |  Best Lap: $bestSec\n\nPress [ENTER] to Race Again"
    }

    // --- PHYSICS & GAMEPLAY SIMULATION (60 FPS FIXED TIMESTEP) ---
    private fun updatePhysics(dt: Float) {
        val now = now()

        // 1. Fast, Punchy Starting Countdown (650ms intervals with bounce; driving starts immediately on GO!)
        if (countdown > 0) {
            val elapsed = now - countdownStartTime
            if (elapsed >= COUNTDOWN_STEP_MS) {
                countdown--
                countdownStartTime = now
                if (countdown > 0) {
                    SoundManager.playClick()
                    HapticManager.vibrateClick(context)
                } else {
                    goBannerUntil = now + GO_BANNER_DURATION_MS
                    lapStartTime = now
                    SoundManager.playSuccess()
                    HapticManager.vibrateSuccess(context)
                }
            }
            if (countdown > 0) {
                // Engine rev idling vibration during 3-2-1 countdown
                steerAngle = (sin(now / 40.0).toFloat() * 1.5f)
                speed = 0f
                return
            }
        }

        if (lapStartTime == 0L) {
            lapStartTime = now
        }
        currentLapTimeMs = (now - lapStartTime).coerceAtLeast(0L)

        // 2. Lap & Race Completion
        val trackTotalDistance = (segments.size.coerceAtLeast(1) * segmentLength)
        if (position >= trackTotalDistance && !gameWon && !gameOver) {
            if (bestLapTimeMs == 0L || currentLapTimeMs < bestLapTimeMs) {
                bestLapTimeMs = currentLapTimeMs
            }

            if (currentLap < totalLaps) {
                currentLap++
                lapStartTime = now
                lapMessage = if (currentLap == totalLaps) labelFinalLap else context.getString(R.string.retro_driver_lap_count, currentLap, totalLaps)
                lapMessageUntil = now + 2500L
                addFloatingPopup(lapMessage, width / 2f, height * 0.4f, COLOR_NEON_GOLD)
                SoundManager.playSuccess()
                HapticManager.vibrateSuccess(context)

                // Loop track coordinates while preserving relative race standings
                position -= trackTotalDistance
                for (i in 0 until traffic.size) {
                    traffic[i].z -= trackTotalDistance
                }
                for (i in 0 until trackCoins.size) {
                    trackCoins[i].collected = false
                }
            } else {
                gameWon = true
                gamePaused = true
                pausedAtMs = now
                resetKeyStates()
                SoundManager.playSuccess()
                HapticManager.vibrateSuccess(context)
                persistHighScoreIfNeeded()
                cacheFinishSummary()
                if (width > 0 && height > 0) {
                    celebrationManager.start(width.toFloat(), height.toFloat())
                }
                if (!gameOverReported) {
                    gameOverReported = true
                    onGameOver?.invoke(score)
                }
                return
            }
        }

        val inTurbo = now < turboUntil
        val inLostControl = now < lossOfControlUntil || now < oilSpinUntil
        val spec = vehicleSpecs[selectedCarIndex.coerceIn(0, vehicleSpecs.lastIndex)]

        // 3. Acceleration & Speed Physics
        val currentMaxSpeed = when {
            inTurbo -> 225f
            isDrafting -> baseMaxSpeed + 30f
            else -> baseMaxSpeed
        }

        // Off-road penalty
        val isOffRoad = abs(playerX) > 1.05f
        val effectiveMax = if (isOffRoad) 45f else currentMaxSpeed

        // Continuous Gas / Brake handling
        val isAccelerating = (keyUpPressed || analogGasActive || touchGasActive || analogStickY < -0.3f) && !inLostControl
        val isBraking = (keyDownPressed || analogBrakeActive || analogStickY > 0.3f) && !inLostControl

        if (isAccelerating) {
            if (speed < effectiveMax) {
                val accelPower = spec.accelRate * (if (inTurbo) 1.6f else 1.0f)
                speed = (speed + accelPower * dt * 4.5f).coerceAtMost(effectiveMax)
            }
        } else if (isBraking) {
            speed = (speed - 50f * dt * 4.5f).coerceAtLeast(0f)
        } else {
            // Natural drag / coasting deceleration
            if (speed > 35f && !inTurbo) {
                speed -= 8f * dt * 4.5f
            } else if (speed < 30f && !inLostControl && !isOffRoad) {
                speed += 6f * dt * 4.5f
            }
        }

        // Smooth deceleration when exceeding off-road max or after turbo expires
        if (speed > effectiveMax) {
            speed = (speed - 28f * dt * 4.5f).coerceAtLeast(effectiveMax)
        }
        speed = speed.coerceAtLeast(0f)

        // 4. Steering & Leaning Physics
        val digitalSteer = (if (keyRightPressed) 1f else 0f) - (if (keyLeftPressed) 1f else 0f)
        val steerInput = if (abs(analogStickX) > 0.15f) analogStickX else digitalSteer

        if (inLostControl) {
            steerAngle = (sin(now / 35.0).toFloat() * 22f)
            playerX += (sin(now / 45.0).toFloat() * 0.035f) * (60f * dt)
            playerX = playerX.coerceIn(-2.2f, 2.2f)
        } else {
            val targetSteerAngle = steerInput * 24f
            steerAngle += (targetSteerAngle - steerAngle) * (14f * dt).coerceAtMost(1f)

            val turnStrength = spec.handlingRate * (speed / baseMaxSpeed).coerceIn(0.25f, 1.3f)
            playerVx = steerInput * turnStrength * 60f * dt
            playerX = (playerX + playerVx).coerceIn(-2.2f, 2.2f)

            // Spawn tire skid marks and knee sparks when turning hard at high velocity
            if (abs(steerAngle) > 12f && speed > 90f && !isOffRoad && width > 0 && height > 0) {
                val carX = width / 2f
                val carY = height * 0.84f
                spawnSkidMark(carX - 25f, carY, 12f, 160)
                spawnSkidMark(carX + 25f, carY, 12f, 160)

                if (Random.nextFloat() < 0.35f) {
                    val kneeSide = if (steerAngle > 0) 1f else -1f
                    spawnSpark(
                        x = carX + kneeSide * 35f,
                        y = carY + 8f,
                        vx = -kneeSide * (Random.nextFloat() * 4f + 2f),
                        vy = -(Random.nextFloat() * 3f + 1f),
                        size = Random.nextFloat() * 4f + 2f,
                        color = COLOR_NEON_GOLD,
                        alpha = 240
                    )
                }
            }
        }

        // 5. Centrifugal Curve Force (Pushes rider towards outside of bend at high speed)
        val segCount = segments.size
        if (segCount > 0) {
            val currentSegIndex = ((position / segmentLength).toInt() % segCount + segCount) % segCount
            val currentSeg = segments[currentSegIndex]
            val curveCentrifugal = (currentSeg.curve / 10f) * (speed / baseMaxSpeed) * 0.035f * (60f * dt)
            playerX -= curveCentrifugal
            playerX = playerX.coerceIn(-2.2f, 2.2f)
            cameraCurvatureOffset += ((currentSeg.curve / 10f) * (speed / baseMaxSpeed) * 1.5f - cameraCurvatureOffset) * (9f * dt).coerceAtMost(1f)
        }

        // Advance Camera Position along Track (Exhilarating 60 FPS velocity)
        position += speed * (60f * dt * 0.16f)
        distance += speed * (60f * dt * 0.05f)
        score = distance.toInt() + bonusScore
        if (score > best) {
            best = score
        }

        // 6. Passive & Active Nitro Regeneration
        if (!inTurbo) {
            nitroCharge = (nitroCharge + 0.035f * dt * spec.nitroRate).coerceIn(0f, 1f)
        } else {
            nitroCharge = (nitroCharge - 0.38f * dt).coerceIn(0f, 1f)
        }

        // 7. Check Boost Pads
        for (i in 0 until boostPads.size) {
            val pad = boostPads[i]
            val distZ = abs(pad.z - position)
            if (distZ < 110f && abs(pad.offset - playerX) < 0.38f) {
                if (now >= turboUntil) {
                    turboUntil = now + 2400L
                    speed = 225f
                    nitroCharge = 1.0f
                    screenShake.trigger(14, 18f)
                    SoundManager.playPowerUp()
                    HapticManager.vibrateSuccess(context)
                    addFloatingPopup("MEGA TURBO!", width / 2f, height * 0.45f, COLOR_NEON_CYAN)
                }
            }
        }

        // 8. Check Oil Slicks
        for (i in 0 until oilSlicks.size) {
            val oil = oilSlicks[i]
            val distZ = abs(oil.z - position)
            if (distZ < 90f && abs(oil.offset - playerX) < 0.32f) {
                if (now >= oilSpinUntil && now >= invincibleUntil) {
                    oilSpinUntil = now + 1200L
                    lossOfControlUntil = now + 1200L
                    speed = (speed * 0.5f).coerceAtLeast(20f)
                    screenShake.trigger(10, 14f)
                    SoundManager.playError()
                    HapticManager.vibrateClick(context)
                    addFloatingPopup("OIL SLIP!", width / 2f, height * 0.5f, COLOR_OIL_SLIP)
                }
            }
        }

        // 9. Check Road Barriers
        for (i in 0 until barriers.size) {
            val bar = barriers[i]
            val distZ = abs(bar.z - position)
            if (distZ < 100f && abs(bar.offset - playerX) < 0.30f) {
                if (now >= invincibleUntil) {
                    invincibleUntil = now + 1200L
                    lossOfControlUntil = now + 900L
                    speed = (speed * 0.38f).coerceAtLeast(15f)
                    screenShake.trigger(16, 22f)
                    SoundManager.playError()
                    HapticManager.vibrateExplosion(context)
                    if (width > 0 && height > 0) {
                        val impactX = width / 2f + (bar.offset - playerX) * width * 0.25f
                        val impactY = height * 0.84f
                        repeat(20) {
                            val angle = Random.nextFloat() * 2f * Math.PI.toFloat()
                            val pSpeed = Random.nextFloat() * 12f + 3f
                            spawnSpark(
                                x = impactX,
                                y = impactY,
                                vx = cos(angle.toDouble()).toFloat() * pSpeed,
                                vy = sin(angle.toDouble()).toFloat() * pSpeed - 4f,
                                size = Random.nextFloat() * 6f + 3f,
                                color = COLOR_SPARK_ORANGE,
                                alpha = 255
                            )
                        }
                    }
                }
            }
        }

        // 10. Check Collectible Arcade Gold Coins
        for (i in 0 until trackCoins.size) {
            val coin = trackCoins[i]
            if (!coin.collected) {
                val distZ = abs(coin.z - position)
                if (distZ < 110f && abs(coin.offset - playerX) < 0.32f) {
                    coin.collected = true
                    coinsCollectedSession++
                    bonusScore += 100
                    score = distance.toInt() + bonusScore
                    if (score > best) best = score
                    nitroCharge = (nitroCharge + 0.10f).coerceAtMost(1.0f)
                    SoundManager.playScore()
                    HapticManager.vibrateClick(context)
                    if (width > 0 && height > 0) {
                        val coinScreenX = width / 2f + (coin.offset - playerX) * width * 0.25f
                        addFloatingPopup("+1 COIN", coinScreenX, height * 0.7f, COLOR_COIN_GOLD)

                        // Burst coin sparkle particles
                        repeat(12) {
                            val angle = Random.nextFloat() * 2f * Math.PI.toFloat()
                            val pSpeed = Random.nextFloat() * 8f + 2f
                            spawnCoinParticle(
                                x = coinScreenX,
                                y = height * 0.82f,
                                vx = cos(angle.toDouble()).toFloat() * pSpeed,
                                vy = sin(angle.toDouble()).toFloat() * pSpeed - 3f,
                                size = Random.nextFloat() * 5f + 3f,
                                alpha = 255
                            )
                        }
                    }
                }
            }
        }

        // 11. Competitors AI, Slipstream Drafting & Near-Miss Detection
        var currentlyDrafting = false
        val laneStep = 1.2f * dt
        val visibleRange = (drawDistance - 1) * segmentLength
        for (i in 0 until traffic.size) {
            val car = traffic[i]
            car.z += car.speed * (60f * dt * 0.14f)

            // AI Lane Change
            if (car.offset < car.targetOffset) {
                car.offset = (car.offset + laneStep).coerceAtMost(car.targetOffset)
            } else if (car.offset > car.targetOffset) {
                car.offset = (car.offset - laneStep).coerceAtLeast(car.targetOffset)
            }

            val relZ = positiveMod(car.z - position, trackTotalDistance)
            if (now - car.lastLaneChangeTime > 3500L && relZ > 300f && relZ < visibleRange) {
                if (Random.nextFloat() < 0.2f) {
                    car.targetOffset = Random.nextFloat() * 1.5f - 0.75f
                    car.lastLaneChangeTime = now
                }
            }

            val physDeltaZ = wrappedSignedDeltaZ(car.z, position, trackTotalDistance)
            val deltaX = abs(car.offset - playerX)

            // Slipstream Drafting: Directly behind car (within 80 to 350m, deltaX < 0.28)
            if (physDeltaZ in 80f..350f && deltaX < 0.28f && speed > 80f) {
                currentlyDrafting = true
                nitroCharge = (nitroCharge + 0.08f * dt).coerceAtMost(1.0f)
            }

            // Near-Miss Grazing Bonus: Close pass outside collision hitbox at high speed
            if (abs(physDeltaZ) < 80f && deltaX >= 0.28f && deltaX <= 0.44f && speed > 85f && now >= nearMissCooldownUntil) {
                nearMissCooldownUntil = now + 1200L
                bonusScore += 150
                score = distance.toInt() + bonusScore
                if (score > best) best = score
                nitroCharge = (nitroCharge + 0.15f).coerceAtMost(1.0f)
                addFloatingPopup("NEAR MISS! +150", width / 2f, height * 0.48f, COLOR_NEON_GREEN)
                SoundManager.playSwoosh()
                HapticManager.vibrateClick(context)
            }

            // Collision with Competitor (Slows down & pushes competitor, NEVER kills player!)
            if (abs(physDeltaZ) < 120f && deltaX < 0.28f) {
                if (now >= invincibleUntil) {
                    invincibleUntil = now + 1200L
                    lossOfControlUntil = now + 800L
                    speed = (speed * 0.45f).coerceAtLeast(20f)
                    car.z += 90f // push competitor forward
                    screenShake.trigger(14, 18f)
                    SoundManager.playError()
                    HapticManager.vibrateExplosion(context)

                    if (width > 0 && height > 0) {
                        val impactX = width / 2f + (car.offset - playerX) * width * 0.25f
                        val impactY = height * 0.84f
                        repeat(20) {
                            val angle = Random.nextFloat() * 2f * Math.PI.toFloat()
                            val pSpeed = Random.nextFloat() * 12f + 3f
                            spawnSpark(
                                x = impactX,
                                y = impactY,
                                vx = cos(angle.toDouble()).toFloat() * pSpeed,
                                vy = sin(angle.toDouble()).toFloat() * pSpeed - 4f,
                                size = Random.nextFloat() * 6f + 3f,
                                color = COLOR_NEON_GOLD,
                                alpha = 255
                            )
                        }
                    }
                }
            }
        }
        isDrafting = currentlyDrafting

        // 12. Particles Update (Exhaust, Sparks, Coins, Skidmarks, Popups)
        if (speed > 10f && width > 0 && height > 0) {
            val spawnRate = if (inTurbo) 4 else 1
            val carW = width * 0.22f
            val carH = carW * 0.55f
            val carX = width / 2f
            val carY = height * 0.82f
            val pColor = if (inTurbo) COLOR_PLASMA_CORE else COLOR_FLAME_OUTER
            repeat(spawnRate) {
                val offsetSide = if (Random.nextBoolean()) -carW * 0.26f else carW * 0.26f
                spawnExhaust(
                    x = carX + offsetSide,
                    y = carY + carH + 2f,
                    vx = Random.nextFloat() * 2f - 1f - (steerAngle * 0.12f),
                    vy = Random.nextFloat() * 4f + 2f,
                    size = Random.nextFloat() * 6f + 4f,
                    color = pColor,
                    alpha = 200
                )
            }
        }

        var idx = exhaustParticles.size - 1
        while (idx >= 0) {
            val p = exhaustParticles[idx]
            p.x += p.vx
            p.y += p.vy
            p.size += 0.35f
            p.alpha -= 7
            if (p.alpha <= 0) {
                if (exhaustPool.size < MAX_EXHAUST_PARTICLES) exhaustPool.add(p)
                val lastIdx = exhaustParticles.size - 1
                if (idx != lastIdx) exhaustParticles[idx] = exhaustParticles[lastIdx]
                exhaustParticles.removeAt(lastIdx)
            }
            idx--
        }

        idx = sparkParticles.size - 1
        while (idx >= 0) {
            val p = sparkParticles[idx]
            p.x += p.vx
            p.y += p.vy
            p.vy += 0.25f // gravity
            p.alpha -= 9
            if (p.alpha <= 0) {
                if (sparkPool.size < MAX_SPARK_PARTICLES) sparkPool.add(p)
                val lastIdx = sparkParticles.size - 1
                if (idx != lastIdx) sparkParticles[idx] = sparkParticles[lastIdx]
                sparkParticles.removeAt(lastIdx)
            }
            idx--
        }

        idx = coinParticles.size - 1
        while (idx >= 0) {
            val p = coinParticles[idx]
            p.x += p.vx
            p.y += p.vy
            p.vy += 0.15f
            p.alpha -= 8
            if (p.alpha <= 0) {
                if (coinParticlePool.size < MAX_COIN_PARTICLES) coinParticlePool.add(p)
                val lastIdx = coinParticles.size - 1
                if (idx != lastIdx) coinParticles[idx] = coinParticles[lastIdx]
                coinParticles.removeAt(lastIdx)
            }
            idx--
        }

        idx = skidMarks.size - 1
        while (idx >= 0) {
            val s = skidMarks[idx]
            s.alpha -= 3
            if (s.alpha <= 0) {
                if (skidPool.size < MAX_SKID_MARKS) skidPool.add(s)
                val lastIdx = skidMarks.size - 1
                if (idx != lastIdx) skidMarks[idx] = skidMarks[lastIdx]
                skidMarks.removeAt(lastIdx)
            }
            idx--
        }

        idx = floatingPopups.size - 1
        while (idx >= 0) {
            val pop = floatingPopups[idx]
            pop.y -= 1.2f
            pop.alpha -= 5
            if (pop.alpha <= 0) {
                floatingPopups.removeAt(idx)
            }
            idx--
        }
    }

    // --- RENDERING PIPELINE (SYNTHWAVE 3D CANVAS) ---
    override fun onDraw(canvas: Canvas) {
        if (!isInitialized || !isCanvasRenderable(canvas, width, height) || segments.isEmpty()) return

        val saveCount = canvas.save()
        try {
            screenShake.apply(canvas)
            val width = width
            val height = height
            val halfW = width * 0.5f
            val halfH = height * 0.5f
            val cameraDepth = segmentLength / cameraHeight

            paint.shader = null
            paint.style = Paint.Style.FILL
            paint.alpha = 255

            // 1. Synthwave Horizon & Layered Parallax Background
            drawSynthwaveParallaxHorizon(canvas, width, height)

            // Base ground fill below horizon to avoid any sub-pixel horizon crack
            paint.shader = null
            paint.style = Paint.Style.FILL
            paint.alpha = 255
            paint.color = themes[selectedThemeIndex].grass1
            canvas.drawRect(0f, halfH, width.toFloat(), height.toFloat(), paint)

            // 2. Project Visible Segments with Dynamic Cumulative Curves & Topography
            val segCount = segments.size
            val visibleSegs = min(drawDistance, segCount)
            val safePos = if (position.isFinite()) position else 0f
            val posMod = positiveMod(safePos, segmentLength)
            val startSegIndex = ((safePos / segmentLength).toInt() % segCount + segCount) % segCount
            val baseSeg = segments[startSegIndex]
            val segmentPercent = posMod / segmentLength
            val cameraX = playerX * roadWidth

            var dx = -(baseSeg.curve * segmentPercent)
            var dy = -(baseSeg.hill * segmentPercent)
            var accumulatedX = 0f
            var accumulatedY = 0f

            for (n in 0 until visibleSegs) {
                val seg = segments[(startSegIndex + n) % segCount]
                val zDiff = (n * segmentLength - posMod).coerceAtLeast(40f)
                val scale = cameraDepth / zDiff

                accumulatedX += dx
                accumulatedY += dy
                dx += seg.curve * 1.8f
                dy += seg.hill * 0.8f

                seg.scale = scale
                seg.screenX = halfW + (accumulatedX - cameraX) * scale * halfW
                seg.screenY = halfH + (cameraHeight - accumulatedY) * scale * halfH
                seg.screenW = scale * roadWidth * halfW
            }

            // 3. Draw Road Segments (Farthest to Closest)
            for (n in visibleSegs - 1 downTo 1) {
                val seg1 = segments[(startSegIndex + n - 1) % segCount]
                val seg2 = segments[(startSegIndex + n) % segCount]
                if (seg2.screenY >= seg1.screenY || seg2.screenY >= height) continue

                drawSegment(canvas, width, seg1.screenX, seg1.screenY, seg1.screenW, seg2.screenX, seg2.screenY, seg2.screenW, seg2.color)

                // Dashed Centerline (reuses pre-allocated drawPath)
                if (seg2.index % 2 == 0) {
                    paint.color = Color.WHITE
                    paint.style = Paint.Style.FILL
                    drawPath.reset()
                    val w1 = seg1.screenW * 0.04f
                    val w2 = seg2.screenW * 0.04f
                    drawPath.moveTo(seg1.screenX - w1 / 2f, seg1.screenY)
                    drawPath.lineTo(seg2.screenX - w2 / 2f, seg2.screenY)
                    drawPath.lineTo(seg2.screenX + w2 / 2f, seg2.screenY)
                    drawPath.lineTo(seg1.screenX + w1 / 2f, seg1.screenY)
                    drawPath.close()
                    canvas.drawPath(drawPath, paint)
                }

                // Roadside Assets
                if (seg2.decorationType > 0) {
                    val decX = seg2.screenX + seg2.decorationSide * seg2.screenW
                    val decSize = seg2.screenW * 0.75f
                    drawDecoration(canvas, decX, seg2.screenY, decSize, seg2.decorationType)
                }
            }

            // 4. Draw Skid Marks
            paint.style = Paint.Style.FILL
            for (i in 0 until skidMarks.size) {
                val skid = skidMarks[i]
                paint.color = Color.BLACK
                paint.alpha = skid.alpha.coerceIn(0, 255)
                canvas.drawRect(skid.x - skid.w / 2f, skid.y - 4f, skid.x + skid.w / 2f, skid.y + 4f, paint)
            }
            paint.alpha = 255

            // 5. Draw Boost Pads, Oil Slicks, Barriers & Gold Coins
            drawTrackObjects(canvas, width, height, startSegIndex, posMod, visibleSegs)

            // 6. Draw Traffic & Competitor Vehicles
            drawCompetitorVehicles(canvas, width, height, startSegIndex, posMod, visibleSegs)

            // 7. Draw Headlight Projection Beam (On Cyber Night or Dark themes)
            if (selectedThemeIndex == 2 || selectedThemeIndex == 0) {
                drawHeadlightBeam(canvas, width, height)
            }

            // 8. Draw Player Motorcycle & Leaning Rider
            drawPlayerMotorcycle(canvas, width, height)

            // 9. High-Speed Radial Motion Speed Lines
            if (!gamePaused && !gameWon && !gameOver && (speed > 125f || now() < turboUntil)) {
                drawSpeedLines(canvas, width, height)
            }

            // 10. Draw Floating Notifications & Popups (zero-blur crisp shadow)
            textPaint.textAlign = Paint.Align.CENTER
            textPaint.textSize = 38f
            for (i in 0 until floatingPopups.size) {
                val pop = floatingPopups[i]
                val popText = pop.text
                if (popText.isNotEmpty() && pop.x.isFinite() && pop.y.isFinite()) {
                    textPaint.color = Color.BLACK
                    textPaint.alpha = (pop.alpha * 0.65f).toInt().coerceIn(0, 255)
                    safeDrawText(canvas, popText, pop.x + 2f, pop.y + 2f, textPaint)
                    textPaint.color = pop.color
                    textPaint.alpha = pop.alpha.coerceIn(0, 255)
                    safeDrawText(canvas, popText, pop.x, pop.y, textPaint)
                }
            }
            textPaint.alpha = 255

            // 11. Synthwave HUD (Speedometer, Tachometer, Radar, Lap Stopwatch)
            drawSynthwaveHUD(canvas, width, height)

            // 12. State Overlays
            drawStateOverlays(canvas, width, height)
        } finally {
            canvas.restoreToCount(saveCount)
        }
    }

    private fun now(): Long = SystemClock.elapsedRealtime()

    private fun projectAtRelZ(
        relZ: Float,
        startSegIndex: Int,
        posMod: Float,
        visibleSegs: Int,
        width: Int,
        height: Int
    ): Boolean {
        if (relZ < 100f || relZ >= (visibleSegs - 1) * segmentLength) return false
        val segCount = segments.size
        if (segCount == 0 || visibleSegs < 3) return false
        val segFloat = (relZ + posMod) / segmentLength
        if (segFloat >= visibleSegs - 1) return false
        if (segFloat >= 1f) {
            val idxLow = segFloat.toInt().coerceIn(1, visibleSegs - 2)
            val frac = segFloat - idxLow
            val s1 = segments[(startSegIndex + idxLow) % segCount]
            val s2 = segments[(startSegIndex + idxLow + 1) % segCount]
            projectedX = s1.screenX + (s2.screenX - s1.screenX) * frac
            projectedY = s1.screenY + (s2.screenY - s1.screenY) * frac
            projectedW = s1.screenW + (s2.screenW - s1.screenW) * frac
        } else {
            val s1 = segments[(startSegIndex + 1) % segCount]
            val cameraDepth = segmentLength / cameraHeight
            val scale = cameraDepth / relZ
            val ratio = if (s1.scale > 0f) scale / s1.scale else 1f
            val halfW = width * 0.5f
            val halfH = height * 0.5f
            projectedX = halfW + (s1.screenX - halfW) * ratio
            projectedY = halfH + cameraHeight * scale * halfH
            projectedW = scale * roadWidth * halfW
        }
        return projectedW > 1f && projectedY <= height * 1.45f
    }

    // --- PARALLAX HORIZON RENDERING ---
    private fun drawSynthwaveParallaxHorizon(canvas: Canvas, width: Int, height: Int) {
        val skyGrad = when (selectedThemeIndex) {
            0 -> skyGradSunset
            1 -> skyGradMidnight
            2 -> skyGradDawn
            else -> skyGradDaylight
        }
        paint.shader = skyGrad
        paint.color = Color.BLACK
        canvas.drawRect(0f, 0f, width.toFloat(), height * 0.5f, paint)
        paint.shader = null

        // Stars (precomputed normalized positions, zero trig per frame)
        if (selectedThemeIndex != 3) {
            paint.color = COLOR_STAR
            val starMaxY = height * 0.28f
            val wF = width.toFloat()
            for (i in 0 until STAR_NORM_X.size) {
                canvas.drawCircle(wF * STAR_NORM_X[i], starMaxY * STAR_NORM_Y[i], 2f, paint)
            }
            paint.alpha = 255
        }

        val horizonY = height * 0.5f
        val parallaxX = cameraCurvatureOffset * 30f

        // Draw Theme-Specific Horizons
        when (selectedThemeIndex) {
            0 -> { // Neon Sunset: Pulsing retro sun with laser scanlines + glowing neon mountain ridges
                val sunR = width * 0.12f
                val sunOffsetX = parallaxX * 0.5f
                val sunX = width / 2f + sunOffsetX
                val sunY = horizonY - 15f
                sunGrad?.let { grad ->
                    sunGradMatrix.setTranslate(sunOffsetX, 0f)
                    grad.setLocalMatrix(sunGradMatrix)
                    paint.shader = grad
                }
                canvas.drawCircle(sunX, sunY, sunR, paint)
                paint.shader = null

                // Laser scanline cuts
                if (sunR > 0f) {
                    paint.shader = skyGradSunset
                    paint.style = Paint.Style.STROKE
                    val startY = (sunY - sunR).toInt()
                    val endY = (sunY + sunR).toInt()
                    val sunDiam = sunR * 2f
                    var lineY = startY
                    while (lineY <= endY) {
                        val progress = (lineY - (sunY - sunR)) / sunDiam
                        paint.strokeWidth = 2f + progress * 6f
                        canvas.drawLine(sunX - sunR, lineY.toFloat(), sunX + sunR, lineY.toFloat(), paint)
                        lineY += 12
                    }
                    paint.shader = null
                    paint.style = Paint.Style.FILL
                }

                // Neon Mountain Ridge Silhouettes
                drawMountainRidge(canvas, width, horizonY, COLOR_MOUNTAIN_FAR, 70f, parallaxX * 1.2f)
                drawMountainRidge(canvas, width, horizonY, COLOR_MOUNTAIN_NEAR, 40f, parallaxX * 2.0f)
            }
            1 -> { // Desert Sunset: Sandstone canyon mesas
                val sunR = width * 0.11f
                val sunX = width / 2f + parallaxX * 0.4f
                val sunY = horizonY - 10f
                paint.color = COLOR_DESERT_SUN
                canvas.drawCircle(sunX, sunY, sunR, paint)

                drawMesaRidge(canvas, width, horizonY, COLOR_MESA_FAR, 60f, parallaxX * 1.2f)
                drawMesaRidge(canvas, width, horizonY, COLOR_MESA_NEAR, 35f, parallaxX * 2.0f)
            }
            2 -> { // Cyber Night: Cyberpunk skyscraper skyline & Cyber Moon
                val moonX = width * 0.75f + parallaxX * 0.3f
                val moonY = height * 0.2f
                paint.color = COLOR_NEON_CYAN
                canvas.drawCircle(moonX, moonY, 35f, paint)

                drawCyberSkyline(canvas, width, horizonY, COLOR_CYBER_BLDG_FAR, 110f, parallaxX * 1.2f)
                drawCyberSkyline(canvas, width, horizonY, COLOR_CYBER_BLDG_NEAR, 65f, parallaxX * 2.2f)
            }
            3 -> { // Snowy Peak: Northern lights & snowy alpine peaks
                drawAuroraBorealis(canvas, width, height * 0.35f)
                drawAlpineRidge(canvas, width, horizonY, COLOR_ALPINE_FAR, 90f, parallaxX * 1.2f)
                drawAlpineRidge(canvas, width, horizonY, COLOR_ALPINE_NEAR, 50f, parallaxX * 2.0f)
            }
        }
    }

    private fun drawMountainRidge(canvas: Canvas, width: Int, horizonY: Float, color: Int, peakHeight: Float, offset: Float) {
        paint.color = color
        paint.style = Paint.Style.FILL
        val step = width / 10f
        val wrappedOffset = positiveMod(offset, step * 2f)
        drawPath.reset()
        drawPath.moveTo(-step * 2f + wrappedOffset, horizonY)
        for (i in -2..12) {
            val px = i * step + wrappedOffset
            val py = if ((i and 1) != 0) horizonY - peakHeight else horizonY - (peakHeight * 0.3f)
            drawPath.lineTo(px, py)
        }
        drawPath.lineTo(12 * step + wrappedOffset, horizonY)
        drawPath.close()
        canvas.drawPath(drawPath, paint)
    }

    private fun drawMesaRidge(canvas: Canvas, width: Int, horizonY: Float, color: Int, mesaHeight: Float, offset: Float) {
        paint.color = color
        paint.style = Paint.Style.FILL
        val step = width / 6f
        val wrappedOffset = positiveMod(offset, step)
        drawPath.reset()
        drawPath.moveTo(-step + wrappedOffset, horizonY)
        for (i in -1..7) {
            val px = i * step + wrappedOffset
            drawPath.lineTo(px, horizonY - mesaHeight)
            drawPath.lineTo(px + step * 0.6f, horizonY - mesaHeight)
            drawPath.lineTo(px + step * 0.8f, horizonY)
        }
        drawPath.lineTo(8 * step + wrappedOffset, horizonY)
        drawPath.close()
        canvas.drawPath(drawPath, paint)
    }

    private fun drawCyberSkyline(canvas: Canvas, width: Int, horizonY: Float, color: Int, maxBldgH: Float, offset: Float) {
        paint.color = color
        paint.style = Paint.Style.FILL
        val step = 45f
        val startOffset = positiveMod(offset, step)
        var cx = -step + startOffset
        while (cx < width + step) {
            val worldIdx = floor(((cx - offset) / step + 0.5f).toDouble()).toInt()
            val bldgH = (abs(sin(worldIdx * 2.25)) * maxBldgH).toFloat() + 20f
            canvas.drawRect(cx, horizonY - bldgH, cx + step * 0.85f, horizonY, paint)

            // Neon glowing windows on foreground buildings
            if (maxBldgH < 80f) {
                paint.color = COLOR_NEON_CYAN
                paint.alpha = 140
                canvas.drawRect(cx + 6f, horizonY - bldgH + 8f, cx + step * 0.85f - 6f, horizonY - bldgH + 14f, paint)
                paint.color = color
                paint.alpha = 255
            }
            cx += step
        }
    }

    private fun drawAlpineRidge(canvas: Canvas, width: Int, horizonY: Float, color: Int, peakHeight: Float, offset: Float) {
        paint.color = color
        paint.style = Paint.Style.FILL
        val step = width / 8f
        val wrappedOffset = positiveMod(offset, step * 2f)
        drawPath.reset()
        drawPath.moveTo(-step * 2f + wrappedOffset, horizonY)
        for (i in -2..10) {
            val px = i * step + wrappedOffset
            val py = if ((i and 1) != 0) horizonY - peakHeight else horizonY - (peakHeight * 0.2f)
            drawPath.lineTo(px, py)
        }
        drawPath.lineTo(10 * step + wrappedOffset, horizonY)
        drawPath.close()
        canvas.drawPath(drawPath, paint)
    }

    private fun drawAuroraBorealis(canvas: Canvas, width: Int, maxY: Float) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 35f
        paint.color = COLOR_AURORA
        paint.alpha = 60
        drawPath.reset()
        drawPath.moveTo(0f, maxY * 0.5f)
        var x = 0
        while (x <= width) {
            val y = maxY * 0.5f + (sin((x + animationTick * 4) * 0.015f) * 35f)
            drawPath.lineTo(x.toFloat(), y)
            x += 40
        }
        canvas.drawPath(drawPath, paint)
        paint.style = Paint.Style.FILL
        paint.alpha = 255
    }

    // --- ROAD & DECORATION RENDERING ---
    private fun drawSegment(
        canvas: Canvas,
        width: Int,
        x1: Float,
        y1: Float,
        w1: Float,
        x2: Float,
        y2: Float,
        w2: Float,
        color: RoadColors
    ) {
        paint.color = color.grass
        paint.style = Paint.Style.FILL
        canvas.drawRect(0f, y2, width.toFloat(), y1, paint)

        paint.color = color.rumble
        val r1w = w1 * 1.14f
        val r2w = w2 * 1.14f
        drawPath.reset()
        drawPath.moveTo(x1 - r1w, y1)
        drawPath.lineTo(x2 - r2w, y2)
        drawPath.lineTo(x2 + r2w, y2)
        drawPath.lineTo(x1 + r1w, y1)
        drawPath.close()
        canvas.drawPath(drawPath, paint)

        paint.color = color.road
        drawPath.reset()
        drawPath.moveTo(x1 - w1, y1)
        drawPath.lineTo(x2 - w2, y2)
        drawPath.lineTo(x2 + w2, y2)
        drawPath.lineTo(x1 + w1, y1)
        drawPath.close()
        canvas.drawPath(drawPath, paint)
    }

    private fun drawDecoration(canvas: Canvas, x: Float, y: Float, size: Float, type: Int) {
        if (size <= 0f) return
        paint.style = Paint.Style.FILL
        paint.alpha = 255
        when (type) {
            1 -> { // Palm Tree
                paint.color = COLOR_TRUNK
                val trunkW = size * 0.1f
                val trunkH = size * 0.9f
                canvas.drawRect(x - trunkW / 2f, y - trunkH, x + trunkW / 2f, y, paint)
                paint.color = COLOR_FRONDS
                val leafR = size * 0.28f
                canvas.drawCircle(x, y - trunkH, leafR, paint)
                canvas.drawCircle(x - leafR * 0.6f, y - trunkH + leafR * 0.2f, leafR * 0.8f, paint)
                canvas.drawCircle(x + leafR * 0.6f, y - trunkH + leafR * 0.2f, leafR * 0.8f, paint)
                canvas.drawCircle(x, y - trunkH - leafR * 0.5f, leafR * 0.7f, paint)
            }
            2 -> { // Bush / Pine
                paint.color = COLOR_BUSH
                val bushR = size * 0.35f
                canvas.drawCircle(x, y - bushR * 0.6f, bushR, paint)
                canvas.drawCircle(x - bushR * 0.5f, y - bushR * 0.4f, bushR * 0.8f, paint)
                canvas.drawCircle(x + bushR * 0.5f, y - bushR * 0.4f, bushR * 0.8f, paint)
            }
            3 -> { // Chevron Warning Sign
                paint.color = COLOR_POST
                val postW = size * 0.05f
                val postH = size * 0.7f
                canvas.drawRect(x - postW / 2f, y - postH, x + postW / 2f, y, paint)
                paint.color = COLOR_SIGN
                val signW = size * 0.4f
                val signH = size * 0.3f
                drawRectF.set(x - signW / 2f, y - postH - signH * 0.7f, x + signW / 2f, y - postH + signH * 0.3f)
                canvas.drawRoundRect(drawRectF, 4f, 4f, paint)
            }
            4 -> { // Cyber Streetlamp
                paint.color = COLOR_DARK_JACKET
                val postW = size * 0.06f
                val postH = size * 1.1f
                canvas.drawRect(x - postW / 2f, y - postH, x + postW / 2f, y, paint)
                paint.color = COLOR_NEON_CYAN
                canvas.drawCircle(x, y - postH, size * 0.12f, paint)
            }
        }
    }

    private fun drawTrackObjects(
        canvas: Canvas,
        width: Int,
        height: Int,
        startSegIndex: Int,
        posMod: Float,
        visibleSegs: Int
    ) {
        val roadLength = segments.size * segmentLength
        if (roadLength <= 0f) return

        // Boost Pads
        for (i in 0 until boostPads.size) {
            val pad = boostPads[i]
            val relZ = positiveMod(pad.z - position, roadLength)
            if (projectAtRelZ(relZ, startSegIndex, posMod, visibleSegs, width, height) && projectedY <= height * 1.15f) {
                val padX = projectedX + pad.offset * projectedW
                val padY = projectedY
                val padW = projectedW * 0.35f
                val padH = padW * 0.4f

                paint.style = Paint.Style.FILL
                paint.color = COLOR_NEON_CYAN
                paint.alpha = 190
                drawRectF.set(padX - padW / 2f, padY - padH / 2f, padX + padW / 2f, padY + padH / 2f)
                canvas.drawRoundRect(drawRectF, 6f, 6f, paint)

                paint.style = Paint.Style.STROKE
                paint.strokeWidth = (padW * 0.12f).coerceAtLeast(3f)
                paint.color = Color.WHITE
                paint.alpha = 255
                drawPath.reset()
                drawPath.moveTo(padX - padW * 0.35f, padY + padH * 0.25f)
                drawPath.lineTo(padX, padY - padH * 0.25f)
                drawPath.lineTo(padX + padW * 0.35f, padY + padH * 0.25f)
                canvas.drawPath(drawPath, paint)
                paint.style = Paint.Style.FILL
            }
        }

        // Oil Slicks
        paint.style = Paint.Style.FILL
        for (i in 0 until oilSlicks.size) {
            val oil = oilSlicks[i]
            val relZ = positiveMod(oil.z - position, roadLength)
            if (projectAtRelZ(relZ, startSegIndex, posMod, visibleSegs, width, height) && projectedY <= height * 1.15f) {
                val oilX = projectedX + oil.offset * projectedW
                val oilY = projectedY
                val oilW = projectedW * 0.32f
                val oilH = oilW * 0.35f
                paint.color = COLOR_DARK_HELMET
                paint.alpha = 210
                drawRectF.set(oilX - oilW / 2f, oilY - oilH / 2f, oilX + oilW / 2f, oilY + oilH / 2f)
                canvas.drawOval(drawRectF, paint)
            }
        }
        paint.alpha = 255

        // Barriers
        for (i in 0 until barriers.size) {
            val bar = barriers[i]
            val relZ = positiveMod(bar.z - position, roadLength)
            if (projectAtRelZ(relZ, startSegIndex, posMod, visibleSegs, width, height)) {
                val barX = projectedX + bar.offset * projectedW
                val barY = projectedY
                val barW = projectedW * 0.28f
                val barH = barW * 0.6f
                paint.color = COLOR_BARRIER_YELLOW
                drawRectF.set(barX - barW / 2f, barY - barH, barX + barW / 2f, barY)
                canvas.drawRoundRect(drawRectF, 4f, 4f, paint)
                paint.color = Color.BLACK
                canvas.drawRect(barX - barW * 0.3f, barY - barH, barX - barW * 0.1f, barY, paint)
                canvas.drawRect(barX + barW * 0.1f, barY - barH, barX + barW * 0.3f, barY, paint)
            }
        }

        // Collectible 3D Rotating Gold Coins
        for (i in 0 until trackCoins.size) {
            val coin = trackCoins[i]
            if (!coin.collected) {
                val relZ = positiveMod(coin.z - position, roadLength)
                if (projectAtRelZ(relZ, startSegIndex, posMod, visibleSegs, width, height)) {
                    val coinX = projectedX + coin.offset * projectedW
                    val coinY = projectedY
                    val coinRadius = projectedW * 0.11f

                    val spinScale = abs(cos((animationTick + coin.z) * 0.08f))
                    // Lightweight outer glow ring (zero Skia blur)
                    paint.color = COLOR_COIN_GOLD
                    paint.alpha = 70
                    drawRectF.set(
                        coinX - coinRadius * spinScale * 1.25f,
                        coinY - coinRadius * 2.15f,
                        coinX + coinRadius * spinScale * 1.25f,
                        coinY + coinRadius * 0.15f
                    )
                    canvas.drawOval(drawRectF, paint)
                    paint.alpha = 255
                    drawRectF.set(coinX - coinRadius * spinScale, coinY - coinRadius * 2f, coinX + coinRadius * spinScale, coinY)
                    canvas.drawOval(drawRectF, paint)
                }
            }
        }
        paint.alpha = 255
    }

    private fun drawCompetitorVehicles(
        canvas: Canvas,
        width: Int,
        height: Int,
        startSegIndex: Int,
        posMod: Float,
        visibleSegs: Int
    ) {
        val roadLength = segments.size * segmentLength
        if (roadLength <= 0f) return
        val maxRelZ = (visibleSegs - 1) * segmentLength

        var visibleCount = 0
        val trafficCount = traffic.size
        for (i in 0 until trafficCount) {
            val relZ = positiveMod(traffic[i].z - position, roadLength)
            if (relZ >= 100f && relZ < maxRelZ) {
                if (i < visibleCarRelZ.size && visibleCount < visibleCarIndices.size) {
                    visibleCarRelZ[i] = relZ
                    visibleCarIndices[visibleCount++] = i
                }
            }
        }
        // Insertion sort visible cars by relZ descending (farthest first, zero allocation)
        for (i in 1 until visibleCount) {
            val keyIdx = visibleCarIndices[i]
            val keyZ = visibleCarRelZ[keyIdx]
            var j = i - 1
            while (j >= 0 && visibleCarRelZ[visibleCarIndices[j]] < keyZ) {
                visibleCarIndices[j + 1] = visibleCarIndices[j]
                j--
            }
            visibleCarIndices[j + 1] = keyIdx
        }

        textPaint.textAlign = Paint.Align.CENTER
        textPaint.color = Color.YELLOW
        textPaint.alpha = 255
        for (idxPos in 0 until visibleCount) {
            val carIndex = visibleCarIndices[idxPos]
            val car = traffic[carIndex]
            val relZ = visibleCarRelZ[carIndex]
            if (!projectAtRelZ(relZ, startSegIndex, posMod, visibleSegs, width, height)) continue

            val carX = projectedX + car.offset * projectedW
            val carY = projectedY
            val carW = projectedW * 0.44f
            val carH = carW * 0.65f

            if (car.type == 1) {
                drawDetailedTrafficBike(canvas, carX, carY, carW, carH, car.color)
            } else {
                drawDetailedTrafficCar(canvas, carX, carY, carW, carH, car.color)
            }

            // Only show rival rank labels when close enough to read cleanly (prevents horizon pileup)
            if (projectedW > 64f) {
                var ahead = if (position > car.z) 1 else 0
                for (k in 0 until trafficCount) {
                    if (k != carIndex && traffic[k].z > car.z) ahead++
                }
                val rankStr = rankLabels[ahead.coerceIn(0, rankLabels.lastIndex)]
                textPaint.textSize = (projectedW * 0.09f).coerceIn(15f, 26f)
                safeDrawText(canvas, rankStr, carX, carY - carH * 0.7f - 8f, textPaint)
            }
        }
        paint.alpha = 255
    }

    private fun drawDetailedTrafficCar(canvas: Canvas, x: Float, y: Float, w: Float, h: Float, color: Int) {
        paint.color = color
        paint.style = Paint.Style.FILL
        drawRectF.set(x - w / 2f, y - h, x + w / 2f, y)
        canvas.drawRoundRect(drawRectF, w * 0.12f, w * 0.12f, paint)

        paint.color = COLOR_TRAFFIC_CABIN
        drawRectF.set(x - w * 0.35f, y - h * 0.85f, x + w * 0.35f, y - h * 0.45f)
        canvas.drawRoundRect(drawRectF, w * 0.08f, w * 0.08f, paint)

        paint.color = COLOR_TRAFFIC_SPOILER
        canvas.drawRect(x - w * 0.52f, y - h * 0.92f, x + w * 0.52f, y - h * 0.82f, paint)

        paint.color = Color.BLACK
        canvas.drawRect(x - w * 0.52f - 4f, y - h * 0.32f, x - w * 0.52f, y, paint)
        canvas.drawRect(x + w * 0.52f, y - h * 0.32f, x + w * 0.52f + 4f, y, paint)

        paint.color = COLOR_TRAFFIC_BRAKE
        canvas.drawRect(x - w * 0.44f, y - h * 0.52f, x - w * 0.28f, y - h * 0.38f, paint)
        canvas.drawRect(x + w * 0.28f, y - h * 0.52f, x + w * 0.44f, y - h * 0.38f, paint)
    }

    private fun drawDetailedTrafficBike(canvas: Canvas, x: Float, y: Float, w: Float, h: Float, color: Int) {
        paint.color = COLOR_DARK_TIRE
        paint.style = Paint.Style.FILL
        drawRectF.set(x - w * 0.12f, y - h * 0.6f, x + w * 0.12f, y)
        canvas.drawRoundRect(drawRectF, w * 0.05f, w * 0.05f, paint)

        paint.color = color
        drawRectF.set(x - w * 0.28f, y - h * 0.8f, x + w * 0.28f, y - h * 0.3f)
        canvas.drawRoundRect(drawRectF, w * 0.1f, w * 0.1f, paint)

        paint.color = Color.RED
        canvas.drawRect(x - w * 0.1f, y - h * 0.85f, x + w * 0.1f, y - h * 0.8f, paint)

        paint.color = COLOR_DARK_JACKET
        drawRectF.set(x - w * 0.22f, y - h * 1.2f, x + w * 0.22f, y - h * 0.7f)
        canvas.drawRoundRect(drawRectF, w * 0.08f, w * 0.08f, paint)

        paint.color = COLOR_DARK_HELMET
        canvas.drawCircle(x, y - h * 1.45f, w * 0.16f, paint)

        paint.color = COLOR_NEON_GOLD
        drawRectF.set(x - w * 0.1f, y - h * 1.5f, x + w * 0.1f, y - h * 1.42f)
        canvas.drawRoundRect(drawRectF, 2f, 2f, paint)
    }

    private fun drawHeadlightBeam(canvas: Canvas, width: Int, height: Int) {
        val carX = width / 2f
        val carY = height * 0.84f
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        paint.alpha = 30
        drawPath.reset()
        drawPath.moveTo(carX - 15f, carY)
        drawPath.lineTo(carX + 15f, carY)
        drawPath.lineTo(carX + width * 0.32f, height * 0.52f)
        drawPath.lineTo(carX - width * 0.32f, height * 0.52f)
        drawPath.close()
        canvas.drawPath(drawPath, paint)
        paint.alpha = 255
    }

    // --- PLAYER MOTORCYCLE & RIDER ---
    private fun drawPlayerMotorcycle(canvas: Canvas, width: Int, height: Int) {
        val carW = width * 0.22f
        val carH = carW * 0.55f
        val carX = width / 2f
        val carY = height * 0.82f
        val nowTime = if (gamePaused && pausedAtMs > 0L) pausedAtMs else now()
        val inTurbo = nowTime < turboUntil

        // Draw Exhaust Particles
        paint.style = Paint.Style.FILL
        for (i in 0 until exhaustParticles.size) {
            val p = exhaustParticles[i]
            paint.color = p.color
            paint.alpha = p.alpha.coerceIn(0, 255)
            canvas.drawCircle(p.x, p.y, p.size, paint)
        }

        // Draw Sparks
        for (i in 0 until sparkParticles.size) {
            val p = sparkParticles[i]
            paint.color = p.color
            paint.alpha = p.alpha.coerceIn(0, 255)
            canvas.drawCircle(p.x, p.y, p.size, paint)
        }

        // Draw Coin Burst Particles
        paint.color = COLOR_COIN_GOLD
        for (i in 0 until coinParticles.size) {
            val p = coinParticles[i]
            paint.alpha = p.alpha.coerceIn(0, 255)
            canvas.drawCircle(p.x, p.y, p.size, paint)
        }

        // Slipstream Aerodynamic Wind Streaks
        if (isDrafting) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 3f
            paint.color = COLOR_NEON_CYAN
            paint.alpha = (sin(animationTick * 0.3) * 60 + 180).toInt().coerceIn(0, 255)
            canvas.drawLine(carX - carW * 0.45f, carY - carH * 0.8f, carX - carW * 0.35f, carY + carH * 0.8f, paint)
            canvas.drawLine(carX + carW * 0.45f, carY - carH * 0.8f, carX + carW * 0.35f, carY + carH * 0.8f, paint)
            paint.style = Paint.Style.FILL
        }

        val specColor = cachedVehicleColors[selectedCarIndex.coerceIn(0, cachedVehicleColors.lastIndex)]
        canvas.withSave {
            // Roll / Lean tilt
            canvas.rotate(steerAngle, carX, carY + carH / 2f)

            // Rear Tire with spinning rim spokes
            paint.color = COLOR_DARK_TIRE
            paint.alpha = 255
            paint.style = Paint.Style.FILL
            drawRectF.set(carX - carW * 0.12f, carY + carH * 0.35f, carX + carW * 0.12f, carY + carH * 0.98f)
            canvas.drawRoundRect(drawRectF, 8f, 8f, paint)

            // Neon Wheel Rim Glow
            paint.color = specColor
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2.5f
            canvas.drawRoundRect(drawRectF, 8f, 8f, paint)
            paint.style = Paint.Style.FILL

            // License Tag
            paint.color = Color.YELLOW
            canvas.drawRect(carX - 18f, carY + carH * 0.32f, carX + 18f, carY + carH * 0.44f, paint)
            textPaint.color = Color.BLACK
            textPaint.alpha = 255
            textPaint.textSize = 9f
            textPaint.textAlign = Paint.Align.CENTER
            safeDrawText(canvas, "MOTO", carX, carY + carH * 0.41f, textPaint)

            // Fairing Chassis Body
            paint.color = specColor
            drawRectF.set(carX - carW * 0.28f, carY + carH * 0.15f, carX + carW * 0.28f, carY + carH * 0.65f)
            canvas.drawRoundRect(drawRectF, 12f, 12f, paint)

            // Exhaust Tubes
            paint.color = COLOR_POST
            canvas.drawCircle(carX - carW * 0.22f, carY + carH * 0.72f, 7f, paint)
            canvas.drawCircle(carX + carW * 0.22f, carY + carH * 0.72f, 7f, paint)

            // Exhaust Flames / Nitro Plasma
            if (!gamePaused && !gameOver && !gameWon && speed > 20f) {
                paint.color = if (inTurbo) COLOR_PLASMA_OUTER else COLOR_FLAME_OUTER
                val flameSize = (Random.nextFloat() * 14f + 5f) * (speed / baseMaxSpeed) * (if (inTurbo) 1.6f else 1.0f)
                canvas.drawCircle(carX - carW * 0.22f, carY + carH * 0.72f + 4f + flameSize / 2f, flameSize / 2f, paint)
                canvas.drawCircle(carX + carW * 0.22f, carY + carH * 0.72f + 4f + flameSize / 2f, flameSize / 2f, paint)

                paint.color = if (inTurbo) COLOR_PLASMA_CORE else COLOR_FLAME_CORE
                canvas.drawCircle(carX - carW * 0.22f, carY + carH * 0.72f + 3f + flameSize / 4f, flameSize / 4f, paint)
                canvas.drawCircle(carX + carW * 0.22f, carY + carH * 0.72f + 3f + flameSize / 4f, flameSize / 4f, paint)
            }

            // Rider Torso (Black Leather Jacket)
            paint.color = COLOR_DARK_JACKET
            drawRectF.set(carX - carW * 0.24f, carY - carH * 0.15f, carX + carW * 0.24f, carY + carH * 0.3f)
            canvas.drawRoundRect(drawRectF, 14f, 14f, paint)

            // Neon Racing Stripes on Jacket
            paint.color = specColor
            canvas.drawRect(carX - carW * 0.20f, carY + carH * 0.05f, carX - carW * 0.14f, carY + carH * 0.25f, paint)
            canvas.drawRect(carX + carW * 0.14f, carY + carH * 0.05f, carX + carW * 0.20f, carY + carH * 0.25f, paint)

            // Helmet
            paint.color = COLOR_DARK_HELMET
            canvas.drawCircle(carX, carY - carH * 0.38f, carW * 0.18f, paint)

            // Glowing Neon Visor (soft halo without Skia blur)
            paint.color = COLOR_NEON_CYAN
            paint.alpha = 80
            drawRectF.set(carX - carW * 0.15f, carY - carH * 0.47f, carX + carW * 0.15f, carY - carH * 0.31f)
            canvas.drawRoundRect(drawRectF, 6f, 6f, paint)
            paint.alpha = 255
            drawRectF.set(carX - carW * 0.12f, carY - carH * 0.44f, carX + carW * 0.12f, carY - carH * 0.34f)
            canvas.drawRoundRect(drawRectF, 4f, 4f, paint)
        }
        paint.alpha = 255
    }

    private fun drawSpeedLines(canvas: Canvas, width: Int, height: Int) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2.5f
        paint.color = Color.WHITE
        paint.alpha = 110
        val cx = width / 2f
        val cy = height * 0.5f
        repeat(12) {
            val angle = Random.nextDouble(0.0, Math.PI * 2)
            val distInner = Random.nextFloat() * width * 0.25f + width * 0.15f
            val distOuter = distInner + Random.nextFloat() * width * 0.25f
            canvas.drawLine(
                cx + (cos(angle) * distInner).toFloat(),
                cy + (sin(angle) * distInner).toFloat(),
                cx + (cos(angle) * distOuter).toFloat(),
                cy + (sin(angle) * distOuter).toFloat(),
                paint
            )
        }
        paint.style = Paint.Style.FILL
        paint.alpha = 255
    }

    private fun appendLapTime(sb: StringBuilder, ms: Long) {
        val totalCs = (ms / 10L).coerceAtLeast(0L)
        val minutes = (totalCs / 6000L).toInt()
        val seconds = ((totalCs / 100L) % 60L).toInt()
        val cs = (totalCs % 100L).toInt()
        if (minutes < 10) sb.append('0')
        sb.append(minutes).append(':')
        if (seconds < 10) sb.append('0')
        sb.append(seconds).append('.')
        if (cs < 10) sb.append('0')
        sb.append(cs)
    }

    private fun isCanvasRenderable(canvas: Canvas?, viewWidth: Int, viewHeight: Int): Boolean {
        if (canvas == null) return false
        if (!isAttachedToWindow || windowVisibility != View.VISIBLE || visibility != View.VISIBLE) return false
        if (viewWidth <= 0 || viewHeight <= 0) return false
        if (canvas.width <= 0 || canvas.height <= 0) return false
        if (!canvas.getClipBounds(clipBoundsRect) || clipBoundsRect.isEmpty) return false
        return true
    }

    private fun safeDrawText(
        canvas: Canvas?,
        text: CharSequence?,
        start: Int,
        end: Int,
        x: Float,
        y: Float,
        textDrawPaint: Paint?
    ) {
        if (canvas == null || text == null || textDrawPaint == null) return
        val safeStart = start.coerceAtLeast(0)
        val safeEnd = end.coerceAtMost(text.length)
        if (safeStart >= safeEnd) return
        if (!x.isFinite() || !y.isFinite()) return
        if (!textDrawPaint.textSize.isFinite() || textDrawPaint.textSize <= 0f) return
        if (canvas.width <= 0 || canvas.height <= 0) return
        try {
            canvas.drawText(text, safeStart, safeEnd, x, y, textDrawPaint)
        } catch (_: IllegalStateException) {
            // Ignore transient recording canvas invalidation during rapid background transitions
        }
    }

    private fun safeDrawText(
        canvas: Canvas?,
        text: String?,
        x: Float,
        y: Float,
        textDrawPaint: Paint?
    ) {
        if (canvas == null || text.isNullOrBlank() || textDrawPaint == null) return
        if (!x.isFinite() || !y.isFinite()) return
        if (!textDrawPaint.textSize.isFinite() || textDrawPaint.textSize <= 0f) return
        if (canvas.width <= 0 || canvas.height <= 0) return
        try {
            canvas.drawText(text, x, y, textDrawPaint)
        } catch (_: IllegalStateException) {
            // Ignore transient recording canvas invalidation during rapid background transitions
        }
    }

    private fun drawShadowedText(canvas: Canvas?, text: String?, x: Float, y: Float, color: Int) {
        if (canvas == null || text.isNullOrBlank() || !x.isFinite() || !y.isFinite()) return
        textPaint.color = COLOR_SHADOW_DARK
        safeDrawText(canvas, text, x + 2f, y + 2f, textPaint)
        textPaint.color = color
        safeDrawText(canvas, text, x, y, textPaint)
    }

    // --- SYNTHWAVE HUD & DASHBOARD (Modular, Cached Strings, Strict Null-Safety & Canvas Validation) ---
    private fun drawSynthwaveHUD(canvas: Canvas?, width: Int, height: Int) {
        if (!isCanvasRenderable(canvas, width, height)) return
        val safeCanvas = canvas ?: return

        val safePosition = if (position.isFinite()) position else 0f
        val currentRank = computePlayerRank(safePosition)

        val topBarH = max(72f, height * 0.11f)
        val hudY = topBarH * 0.64f
        val leftX = max(48f, width * 0.04f)
        val rightX = min(width - 48f, width * 0.96f)

        drawHudTopBar(safeCanvas, width, topBarH, leftX, rightX, hudY)
        drawHudRadar(safeCanvas, width, height, leftX, safePosition)
        drawHudSpeedAndNitro(safeCanvas, width, height)
        drawHudPositionAndDrafting(safeCanvas, width, height, currentRank)
    }

    private fun drawHudTopBar(canvas: Canvas, width: Int, topBarH: Float, leftX: Float, rightX: Float, hudY: Float) {
        paint.style = Paint.Style.FILL
        paint.shader = null
        paint.color = COLOR_HUD_BG
        canvas.drawRect(0f, 0f, width.toFloat(), topBarH, paint)

        textPaint.alpha = 255
        textPaint.color = Color.WHITE
        textPaint.textSize = (width * 0.022f).coerceIn(16f, 26f)
        textPaint.textAlign = Paint.Align.LEFT

        val safeTotalLaps = totalLaps.coerceAtLeast(1)
        val safeCurrentLap = currentLap.coerceIn(1, safeTotalLaps)
        val safeLapTimeMs = currentLapTimeMs.coerceAtLeast(0L)
        // Throttle header stopwatch rebuild to 10Hz to minimize nDrawText shaping churn on Android TV
        val deciseconds = safeLapTimeMs / 100L
        val leftKey = (selectedMapIndex.toLong() shl 44) xor (safeTotalLaps.toLong() shl 38) xor (safeCurrentLap.toLong() shl 32) xor deciseconds
        if (leftKey != cachedLeftHeaderKey || cachedLeftHeaderText.isEmpty()) {
            val currentMap = if (RetroDriverMapCatalog.maps.isNotEmpty()) {
                RetroDriverMapCatalog.getMap(selectedMapIndex)
            } else {
                null
            }
            val safeMapName = currentMap?.name?.takeIf { it.isNotBlank() } ?: labelDefaultCircuit
            hudStringBuilder.setLength(0)
            hudStringBuilder.append(safeMapName)
                .append("  |  ").append(labelLap).append(' ').append(safeCurrentLap).append('/').append(safeTotalLaps)
                .append("  |  ").append(labelTime).append(": ")
            appendLapTime(hudStringBuilder, deciseconds * 100L)
            cachedLeftHeaderText = hudStringBuilder.toString()
            cachedLeftHeaderKey = leftKey
        }
        safeDrawText(canvas, cachedLeftHeaderText, leftX, hudY, textPaint)

        textPaint.textAlign = Paint.Align.RIGHT
        val safeBestMs = bestLapTimeMs.coerceAtLeast(0L)
        val safeCoins = coinsCollectedSession.coerceAtLeast(0)
        if (safeBestMs != cachedRightHeaderBestMs || safeCoins != cachedRightHeaderCoins || cachedRightHeaderText.isEmpty()) {
            hudStringBuilder.setLength(0)
            hudStringBuilder.append(labelBest).append(": ")
            if (safeBestMs > 0L) {
                appendLapTime(hudStringBuilder, safeBestMs)
            } else {
                hudStringBuilder.append("--:--")
            }
            hudStringBuilder.append("   ").append(labelCoins).append(": ").append(safeCoins)
            cachedRightHeaderText = hudStringBuilder.toString()
            cachedRightHeaderBestMs = safeBestMs
            cachedRightHeaderCoins = safeCoins
        }
        safeDrawText(canvas, cachedRightHeaderText, rightX, hudY, textPaint)
    }

    private fun drawHudRadar(canvas: Canvas, width: Int, height: Int, leftX: Float, safePosition: Float) {
        val radarW = width * 0.28f
        val radarH = 14f
        val radarX = leftX
        val radarY = min(height - 50f, height * 0.92f)
        paint.color = COLOR_HUD_BAR_BG
        drawRectF.set(radarX, radarY, radarX + radarW, radarY + radarH)
        canvas.drawRoundRect(drawRectF, 6f, 6f, paint)

        val trackTotalDistance = (segments.size.coerceAtLeast(1) * segmentLength).coerceAtLeast(1f)
        val dotCenterY = radarY + radarH * 0.5f

        paint.color = COLOR_TAILLIGHT
        for (i in 0 until traffic.size) {
            val carZ = traffic[i].z
            if (carZ.isFinite()) {
                val carProg = (positiveMod(carZ, trackTotalDistance) / trackTotalDistance).coerceIn(0f, 1f)
                canvas.drawCircle(radarX + radarW * carProg, dotCenterY, 4f, paint)
            }
        }

        // Draw player dot on top of rivals for clear visibility
        val playerProg = (positiveMod(safePosition, trackTotalDistance) / trackTotalDistance).coerceIn(0f, 1f)
        paint.color = COLOR_COIN_GOLD
        canvas.drawCircle(radarX + radarW * playerProg, dotCenterY, 7f, paint)
    }

    private fun drawHudSpeedAndNitro(canvas: Canvas, width: Int, height: Int) {
        val nitroBarW = width * 0.22f
        val nitroBarH = 12f
        val speedX = min(width - nitroBarW - 48f, width * 0.74f)
        val speedY = min(height - 60f, height * 0.88f)
        val safeNitro = if (nitroCharge.isFinite()) nitroCharge.coerceIn(0f, 1f) else 0f

        paint.color = COLOR_NITRO_BAR_BG
        drawRectF.set(speedX, speedY + 12f, speedX + nitroBarW, speedY + 12f + nitroBarH)
        canvas.drawRoundRect(drawRectF, 6f, 6f, paint)

        if (safeNitro > 0.001f) {
            paint.color = if (safeNitro >= 0.99f) COLOR_NEON_CYAN else COLOR_NEON_MAGENTA
            drawRectF.set(speedX, speedY + 12f, speedX + (nitroBarW * safeNitro), speedY + 12f + nitroBarH)
            canvas.drawRoundRect(drawRectF, 6f, 6f, paint)
        }

        val safeSpeedMph = if (speed.isFinite()) speed.coerceAtLeast(0f).toInt() else 0
        if (safeSpeedMph != cachedSpeedMph || cachedSpeedText.isEmpty()) {
            hudStringBuilder.setLength(0)
            hudStringBuilder.append(safeSpeedMph).append(' ').append(labelMph)
            cachedSpeedText = hudStringBuilder.toString()
            cachedSpeedMph = safeSpeedMph
        }
        textPaint.textAlign = Paint.Align.LEFT
        textPaint.textSize = 38f
        drawShadowedText(canvas, cachedSpeedText, speedX, speedY, COLOR_NEON_CYAN)
    }

    private fun drawHudPositionAndDrafting(canvas: Canvas, width: Int, height: Int, currentRank: Int) {
        // High-contrast dark pill in bottom-left above progress bar (avoids clashing with neon red bike fender)
        val rankX = max(48f, width * 0.04f)
        val rankY = min(height - 76f, height * 0.885f)
        val totalRacers = traffic.size + 1
        val rankBadgeColor = when (currentRank) {
            1 -> COLOR_COIN_GOLD
            2 -> COLOR_SILVER
            3 -> COLOR_BRONZE
            else -> COLOR_NEON_CYAN
        }
        val rankKey = (currentRank shl 8) xor totalRacers
        if (rankKey != cachedRankValue || cachedRankText.isEmpty()) {
            hudStringBuilder.setLength(0)
            hudStringBuilder.append(labelPos).append(": ").append(currentRank).append(" / ").append(totalRacers)
            cachedRankText = hudStringBuilder.toString()
            cachedRankValue = rankKey
        }
        textPaint.textAlign = Paint.Align.LEFT
        textPaint.textSize = 30f
        val pillW = textPaint.measureText(cachedRankText) + 34f
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(185, 10, 14, 28)
        drawRectF.set(rankX - 14f, rankY - 32f, rankX - 14f + pillW, rankY + 12f)
        canvas.drawRoundRect(drawRectF, 14f, 14f, paint)
        drawShadowedText(canvas, cachedRankText, rankX + 3f, rankY, rankBadgeColor)
        textPaint.textAlign = Paint.Align.CENTER

        if (isDrafting) {
            textPaint.textSize = 28f
            drawShadowedText(canvas, labelSlipstream, width / 2f, height * 0.72f, COLOR_NEON_GREEN)
        }
    }

    // --- STATE OVERLAYS ---
    private fun drawStateOverlays(canvas: Canvas?, width: Int, height: Int) {
        if (!isCanvasRenderable(canvas, width, height)) return
        val safeCanvas = canvas ?: return
        val nowTime = if (gamePaused && pausedAtMs > 0L) pausedAtMs else now()

        // Starting Countdown Display (3, 2, 1, then GO! while driving)
        if (countdown > 0) {
            textPaint.textAlign = Paint.Align.CENTER
            val elapsed = (nowTime - countdownStartTime).coerceAtLeast(0L)
            val progress = (elapsed.toFloat() / COUNTDOWN_STEP_MS).coerceIn(0f, 1f)
            val scale = 1.35f - 0.35f * progress
            textPaint.textSize = 120f * scale
            val countStr = when (countdown) {
                3 -> "3"
                2 -> "2"
                else -> "1"
            }
            drawShadowedText(safeCanvas, countStr, width / 2f, height / 2f - 30f, COLOR_NEON_CYAN)
        } else if (nowTime < goBannerUntil) {
            textPaint.textAlign = Paint.Align.CENTER
            val elapsed = (nowTime - countdownStartTime).coerceAtLeast(0L)
            val progress = (elapsed.toFloat() / GO_BANNER_DURATION_MS).coerceIn(0f, 1f)
            val scale = 1.35f - 0.35f * progress
            textPaint.textSize = 120f * scale
            drawShadowedText(safeCanvas, labelGo, width / 2f, height / 2f - 30f, COLOR_NEON_GREEN)
        }

        // Lap Banner
        if (nowTime < lapMessageUntil && lapMessage.isNotBlank()) {
            textPaint.textAlign = Paint.Align.CENTER
            textPaint.textSize = 72f
            drawShadowedText(safeCanvas, lapMessage, width / 2f, height / 2f - 40f, COLOR_NEON_GOLD)
        }

        // Finished Victory Banner
        if (gameWon) {
            celebrationManager.draw(safeCanvas)
            if (cachedFinishSubtitle.isEmpty()) {
                cacheFinishSummary()
            }
            drawOverlay(safeCanvas, labelFinish, cachedFinishSubtitle)
        } else if (gameOver) {
            celebrationManager.draw(safeCanvas)
            if (score != cachedGameOverScore || cachedGameOverSubtitle.isEmpty()) {
                cachedGameOverScore = score
                cachedGameOverSubtitle = "$labelFinalScore: $score\n$labelRestartHint"
            }
            drawOverlay(safeCanvas, labelGameOver, cachedGameOverSubtitle)
        } else if (gamePaused && countdown <= 0) {
            val pausedKey = (selectedMapIndex shl 16) xor (selectedCarIndex shl 8) xor totalLaps
            if (pausedKey != cachedPausedKey || cachedPausedSubtitle.isEmpty()) {
                val currentMap = RetroDriverMapCatalog.getMap(selectedMapIndex)
                val spec = vehicleSpecs[selectedCarIndex.coerceIn(0, vehicleSpecs.lastIndex)]
                val lapLabel = if (totalLaps == 1) "1 Lap" else "$totalLaps Laps"
                cachedPausedSubtitle = "$labelResumeHint\n\nCircuit: < ${currentMap.name} >\n(${currentMap.description})\nVehicle: < ${spec.name} > (Top Speed: ${spec.topSpeed.toInt()} MPH)\nLaps: $lapLabel\n\n[DPAD ↑ / ↓] Change Map   [DPAD ← / →] Change Vehicle\n[SPACE / ENTER] Start Race / Nitro"
                cachedPausedKey = pausedKey
            }
            drawOverlay(safeCanvas, labelGameTitle, cachedPausedSubtitle)
        }
    }

    private fun drawOverlay(canvas: Canvas?, title: String?, subtitle: String?) {
        if (!isCanvasRenderable(canvas, width, height)) return
        val safeCanvas = canvas ?: return

        paint.style = Paint.Style.FILL
        paint.shader = null
        paint.color = COLOR_OVERLAY_BG
        safeCanvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)

        val uiScale = if (height < 640) (height / 640f).coerceIn(0.6f, 1f) else 1f
        val centerX = width / 2f
        val centerY = height / 2f

        textPaint.alpha = 255
        textPaint.textSize = 68f * uiScale
        textPaint.textAlign = Paint.Align.CENTER
        drawShadowedText(safeCanvas, title, centerX, centerY - 70f * uiScale, Color.WHITE)

        val sub = subtitle ?: return
        if (sub.isEmpty()) return

        textPaint.textSize = 28f * uiScale
        textPaint.color = Color.WHITE
        val lineStep = 38f * uiScale
        var yOffset = centerY + 10f * uiScale
        var lineStart = 0
        val len = sub.length
        while (lineStart <= len) {
            val nlIdx = sub.indexOf('\n', lineStart)
            val lineEnd = if (nlIdx >= 0) nlIdx else len
            if (lineEnd > lineStart) {
                safeDrawText(safeCanvas, sub, lineStart, lineEnd, centerX, yOffset, textPaint)
            }
            yOffset += lineStep
            if (nlIdx < 0) break
            lineStart = nlIdx + 1
        }
    }

    private fun isConfirmOrActionKey(keyCode: Int): Boolean {
        return keyCode == KeyEvent.KEYCODE_ENTER ||
            keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
            keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
            keyCode == KeyEvent.KEYCODE_SPACE ||
            keyCode == KeyEvent.KEYCODE_BUTTON_A
    }

    private fun tryActivateNitro() {
        val nowMs = now()
        if (nitroCharge >= 0.25f && nowMs >= turboUntil) {
            turboUntil = nowMs + (2500L * nitroCharge).toLong()
            nitroCharge = 0f
            screenShake.trigger(14, 18f)
            SoundManager.playPowerUp()
            HapticManager.vibrateSuccess(context)
            addFloatingPopup(labelNitroBoost, width / 2f, height * 0.45f, COLOR_NEON_CYAN)
        }
    }

    // --- CONTROLS: D-PAD, KEYBOARD & GAMEPAD ANALOG INPUT ---
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val isInitialPress = event == null || event.repeatCount == 0

        // 1. Victory / Game-Over must take precedence over gamePaused (gameWon also sets gamePaused = true)
        if (gameWon || gameOver) {
            if (isConfirmOrActionKey(keyCode)) {
                if (isInitialPress) {
                    resetGame()
                    startGame()
                }
                return true
            }
            if (keyCode == KeyEvent.KEYCODE_DPAD_UP ||
                keyCode == KeyEvent.KEYCODE_DPAD_DOWN ||
                keyCode == KeyEvent.KEYCODE_DPAD_LEFT ||
                keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
            ) {
                return true
            }
            return false
        }

        // 2. Paused state (pre-start or inline pause selector)
        if (gamePaused) {
            if (isConfirmOrActionKey(keyCode)) {
                if (isInitialPress) {
                    resume()
                }
                return true
            }
            if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                selectedCarIndex = (selectedCarIndex - 1 + vehicleSpecs.size) % vehicleSpecs.size
                baseMaxSpeed = vehicleSpecs[selectedCarIndex].topSpeed
                context.getSharedPreferences(RetroDriverOptionsDialog.PREFS_NAME, Context.MODE_PRIVATE).edit {
                    putInt(RetroDriverOptionsDialog.KEY_CAR_INDEX, selectedCarIndex)
                }
                SoundManager.playClick()
                HapticManager.vibrateClick(context)
                invalidate()
                return true
            }
            if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
                selectedCarIndex = (selectedCarIndex + 1) % vehicleSpecs.size
                baseMaxSpeed = vehicleSpecs[selectedCarIndex].topSpeed
                context.getSharedPreferences(RetroDriverOptionsDialog.PREFS_NAME, Context.MODE_PRIVATE).edit {
                    putInt(RetroDriverOptionsDialog.KEY_CAR_INDEX, selectedCarIndex)
                }
                SoundManager.playClick()
                HapticManager.vibrateClick(context)
                invalidate()
                return true
            }
            if (keyCode == KeyEvent.KEYCODE_DPAD_UP) {
                selectedMapIndex = (selectedMapIndex - 1 + RetroDriverMapCatalog.maps.size) % RetroDriverMapCatalog.maps.size
                context.getSharedPreferences(RetroDriverOptionsDialog.PREFS_NAME, Context.MODE_PRIVATE).edit {
                    putInt(RetroDriverOptionsDialog.KEY_MAP_INDEX, selectedMapIndex)
                }
                buildRoad()
                SoundManager.playClick()
                HapticManager.vibrateClick(context)
                invalidate()
                return true
            }
            if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                selectedMapIndex = (selectedMapIndex + 1) % RetroDriverMapCatalog.maps.size
                context.getSharedPreferences(RetroDriverOptionsDialog.PREFS_NAME, Context.MODE_PRIVATE).edit {
                    putInt(RetroDriverOptionsDialog.KEY_MAP_INDEX, selectedMapIndex)
                }
                buildRoad()
                SoundManager.playClick()
                HapticManager.vibrateClick(context)
                invalidate()
                return true
            }
            return false
        }

        // 3. During 3-2-1 countdown: record held gas/steer inputs for immediate launch on GO!, suppress Nitro
        if (countdown > 0) {
            return when (keyCode) {
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_R1 -> {
                    keyUpPressed = true
                    true
                }
                KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_BUTTON_L1 -> {
                    keyDownPressed = true
                    true
                }
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_A -> {
                    keyLeftPressed = true
                    true
                }
                KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_D -> {
                    keyRightPressed = true
                    true
                }
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER,
                KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_BUTTON_X -> true
                else -> super.onKeyDown(keyCode, event)
            }
        }

        // 4. Active racing controls
        // Dedicated Nitro Boost keys (Center, Enter, Space, Button X)
        if (keyCode == KeyEvent.KEYCODE_SPACE ||
            keyCode == KeyEvent.KEYCODE_BUTTON_X ||
            keyCode == KeyEvent.KEYCODE_ENTER ||
            keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
            keyCode == KeyEvent.KEYCODE_DPAD_CENTER
        ) {
            if (isInitialPress) {
                tryActivateNitro()
            }
            return true
        }

        // Button A acts as both Nitro trigger (on initial press) and sustained Gas while held
        if (keyCode == KeyEvent.KEYCODE_BUTTON_A) {
            if (isInitialPress) {
                tryActivateNitro()
            }
            keyUpPressed = true
            return true
        }

        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_BUTTON_R1 -> {
                keyUpPressed = true
                return true
            }
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_L1 -> {
                keyDownPressed = true
                return true
            }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_A -> {
                keyLeftPressed = true
                return true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_D -> {
                keyRightPressed = true
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_R1 -> {
                keyUpPressed = false
                return true
            }
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_L1 -> {
                keyDownPressed = false
                return true
            }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_A -> {
                keyLeftPressed = false
                return true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_D -> {
                keyRightPressed = false
                return true
            }
        }
        return super.onKeyUp(keyCode, event)
    }

    override val supportsRevive: Boolean get() = false
    override val canRevive: Boolean get() = gameOver && !gameWon

    override fun reviveGame(): Boolean {
        if (!gameOver || gameWon) return false
        val nowMs = now()
        gameOver = false
        gameWon = false
        gamePaused = false
        gameOverReported = false
        pausedAtMs = 0L
        invincibleUntil = nowMs + 3500L
        lossOfControlUntil = 0L
        oilSpinUntil = 0L
        playerX = 0f
        playerVx = 0f
        steerAngle = 0f
        speed = 80f
        resetKeyStates()
        celebrationManager.clear()
        SoundManager.playSuccess()
        startFrameLoop()
        invalidate()
        return true
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if ((event.source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK ||
            (event.source and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD) {

            val rawX = event.getAxisValue(MotionEvent.AXIS_X).let { if (it != 0f) it else event.getAxisValue(MotionEvent.AXIS_HAT_X) }
            val rawY = event.getAxisValue(MotionEvent.AXIS_Y).let { if (it != 0f) it else event.getAxisValue(MotionEvent.AXIS_HAT_Y) }

            if (rawX == 0f && rawY == 0f) {
                analogStickX = 0f
                analogStickY = 0f
            } else {
                val (filteredX, filteredY) = SettingsManager.applyDeadzone(context, rawX, rawY)
                analogStickX = filteredX
                analogStickY = filteredY
            }

            // Trigger Gas / Brake analog axes (independent of digital D-pad / keyboard state)
            val gas = event.getAxisValue(MotionEvent.AXIS_GAS).let { if (it != 0f) it else event.getAxisValue(MotionEvent.AXIS_RTRIGGER) }
            val brake = event.getAxisValue(MotionEvent.AXIS_BRAKE).let { if (it != 0f) it else event.getAxisValue(MotionEvent.AXIS_LTRIGGER) }
            analogGasActive = gas > 0.2f
            analogBrakeActive = brake > 0.2f

            return true
        }
        return super.onGenericMotionEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (gameWon || gameOver) {
                    resetGame()
                    startGame()
                    return true
                }
                if (gamePaused) {
                    resume()
                    return true
                }
                if (countdown <= 0 && width > 0) {
                    val normalizedX = (event.x / width) * 2.4f - 1.2f
                    playerX = normalizedX.coerceIn(-1.8f, 1.8f)
                    touchGasActive = true
                }
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!gamePaused && !gameWon && !gameOver && countdown <= 0 && width > 0) {
                    val normalizedX = (event.x / width) * 2.4f - 1.2f
                    playerX = normalizedX.coerceIn(-1.8f, 1.8f)
                    touchGasActive = true
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                touchGasActive = false
                performClick()
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                touchGasActive = false
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    companion object {
        private const val MAX_EXHAUST_PARTICLES = 120
        private const val MAX_SPARK_PARTICLES = 100
        private const val MAX_COIN_PARTICLES = 60
        private const val MAX_SKID_MARKS = 80
        private const val MAX_FLOATING_POPUPS = 12
        private const val COUNTDOWN_STEP_MS = 650L
        private const val GO_BANNER_DURATION_MS = 650L

        private val STAR_NORM_X = FloatArray(40) { i -> ((sin(i.toDouble()) + 1.0) * 0.5).toFloat() }
        private val STAR_NORM_Y = FloatArray(40) { i -> ((sin(i * 1.6) + 1.0) * 0.5).toFloat() }

        // Compile-time ARGB color constants (zero Color.parseColor runtime overhead)
        private const val COLOR_STAR: Int = 0x60FFFFFF
        private const val COLOR_FLAME_CORE: Int = 0xFFFFEA00.toInt()
        private const val COLOR_FLAME_OUTER: Int = 0xFFFF3D00.toInt()
        private const val COLOR_PLASMA_CORE: Int = 0xFF00E5FF.toInt()
        private const val COLOR_PLASMA_OUTER: Int = 0xFFD500F9.toInt()
        private const val COLOR_TAILLIGHT: Int = 0xFFFF1744.toInt()
        private const val COLOR_TRAFFIC_CABIN: Int = 0xFF4FC3F7.toInt()
        private const val COLOR_TRAFFIC_SPOILER: Int = 0xFF212121.toInt()
        private const val COLOR_TRAFFIC_BRAKE: Int = 0xFFFF1744.toInt()
        private const val COLOR_TRUNK: Int = 0xFF795548.toInt()
        private const val COLOR_FRONDS: Int = 0xFF2E7D32.toInt()
        private const val COLOR_BUSH: Int = 0xFF4CAF50.toInt()
        private const val COLOR_POST: Int = 0xFF757575.toInt()
        private const val COLOR_SIGN: Int = 0xFFFFD54F.toInt()
        private const val COLOR_COIN_GOLD: Int = 0xFFFFD700.toInt()
        private const val COLOR_NEON_CYAN: Int = 0xFF00E5FF.toInt()
        private const val COLOR_NEON_MAGENTA: Int = 0xFFD500F9.toInt()
        private const val COLOR_NEON_GREEN: Int = 0xFF39FF14.toInt()
        private const val COLOR_NEON_GOLD: Int = 0xFFFFD54F.toInt()
        private const val COLOR_HUD_BG: Int = 0xAA000000.toInt()
        private const val COLOR_HUD_BAR_BG: Int = 0x44FFFFFF
        private const val COLOR_NITRO_BAR_BG: Int = 0x22FFFFFF
        private const val COLOR_OVERLAY_BG: Int = 0xD9000000.toInt()
        private const val COLOR_DARK_TIRE: Int = 0xFF151515.toInt()
        private const val COLOR_DARK_JACKET: Int = 0xFF37474F.toInt()
        private const val COLOR_DARK_HELMET: Int = 0xFF212121.toInt()
        private const val COLOR_SILVER: Int = 0xFFE0E0E0.toInt()
        private const val COLOR_BRONZE: Int = 0xFFCD7F32.toInt()
        private const val COLOR_SHADOW_DARK: Int = 0xB4000000.toInt()

        private const val COLOR_VEHICLE_RED: Int = 0xFFFF1744.toInt()
        private const val COLOR_VEHICLE_YELLOW: Int = 0xFFFFEA00.toInt()
        private const val COLOR_VEHICLE_CYAN: Int = 0xFF00E5FF.toInt()
        private const val COLOR_VEHICLE_GREEN: Int = 0xFF39FF14.toInt()
        private const val COLOR_COMPETITOR_AMBER: Int = 0xFFFFC107.toInt()
        private const val COLOR_COMPETITOR_PURPLE: Int = 0xFF9C27B0.toInt()

        private const val COLOR_NEON_GRASS_1: Int = 0xFF1B5E20.toInt()
        private const val COLOR_NEON_GRASS_2: Int = 0xFF2E7D32.toInt()
        private const val COLOR_NEON_ROAD_1: Int = 0xFF424242.toInt()
        private const val COLOR_NEON_ROAD_2: Int = 0xFF373737.toInt()

        private const val COLOR_DESERT_GRASS_1: Int = 0xFFE59866.toInt()
        private const val COLOR_DESERT_GRASS_2: Int = 0xFFF5B041.toInt()
        private const val COLOR_DESERT_RUMBLE_2: Int = 0xFFE65100.toInt()
        private const val COLOR_DESERT_ROAD_1: Int = 0xFF3E2723.toInt()
        private const val COLOR_DESERT_ROAD_2: Int = 0xFF4E342E.toInt()

        private const val COLOR_CYBER_GRASS_1: Int = 0xFF1B0A2E.toInt()
        private const val COLOR_CYBER_GRASS_2: Int = 0xFF100520.toInt()
        private const val COLOR_CYBER_ROAD_2: Int = 0xFF121212.toInt()

        private const val COLOR_SNOW_GRASS_1: Int = 0xFFE0F7FA.toInt()
        private const val COLOR_SNOW_GRASS_2: Int = 0xFFECEFF1.toInt()
        private const val COLOR_SNOW_RUMBLE_2: Int = 0xFFD32F2F.toInt()
        private const val COLOR_SNOW_ROAD_1: Int = 0xFF37474F.toInt()
        private const val COLOR_SNOW_ROAD_2: Int = 0xFF455A64.toInt()

        private const val COLOR_SKY_SUNSET_TOP: Int = 0xFF1B0A2E.toInt()
        private const val COLOR_SKY_SUNSET_BOTTOM: Int = 0xFF5F0F3F.toInt()
        private const val COLOR_SKY_MIDNIGHT_BOTTOM: Int = 0xFF1E1A3C.toInt()
        private const val COLOR_SKY_DAWN_TOP: Int = 0xFF1A237E.toInt()
        private const val COLOR_SKY_DAWN_BOTTOM: Int = 0xFFFF5252.toInt()
        private const val COLOR_SKY_DAYLIGHT_TOP: Int = 0xFF01579B.toInt()
        private const val COLOR_SKY_DAYLIGHT_BOTTOM: Int = 0xFF4FC3F7.toInt()
        private const val COLOR_SUN_INNER: Int = 0xFFFFFF00.toInt()
        private const val COLOR_SUN_OUTER: Int = 0xFFFF007F.toInt()

        private const val COLOR_MOUNTAIN_FAR: Int = 0xFF4A148C.toInt()
        private const val COLOR_MOUNTAIN_NEAR: Int = 0xFF311B92.toInt()
        private const val COLOR_DESERT_SUN: Int = 0xFFFF6D00.toInt()
        private const val COLOR_MESA_FAR: Int = 0xFF4E342E.toInt()
        private const val COLOR_MESA_NEAR: Int = 0xFF3E2723.toInt()
        private const val COLOR_CYBER_BLDG_FAR: Int = 0xFF0D0814.toInt()
        private const val COLOR_CYBER_BLDG_NEAR: Int = 0xFF150B24.toInt()
        private const val COLOR_ALPINE_FAR: Int = 0xFF263238.toInt()
        private const val COLOR_ALPINE_NEAR: Int = 0xFF37474F.toInt()
        private const val COLOR_AURORA: Int = 0xFF1DE9B6.toInt()

        private const val COLOR_BARRIER_YELLOW: Int = 0xFFFFD600.toInt()
        private const val COLOR_OIL_SLIP: Int = 0xFFFF5252.toInt()
        private const val COLOR_SPARK_ORANGE: Int = 0xFFFF9800.toInt()
    }
}

