package com.tdpham.games.frenzy

import android.content.Context
import android.graphics.*
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.AttributeSet
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import com.tdpham.games.R
import com.tdpham.games.common.CelebrationManager
import com.tdpham.games.common.GameView
import com.tdpham.games.common.ScoreManager
import com.tdpham.games.common.SettingsManager
import com.tdpham.games.common.SoundManager
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class FrenzyView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr), GameView {

    companion object {
        // Entity & particle caps to keep 60 FPS rock-solid on Android TV
        private const val MAX_AI_FISH = 45
        private const val MAX_BUBBLES = 120
        private const val MAX_SAND_PARTICLES = 120
        private const val MAX_MINE_PARTICLES = 180
        private const val MAX_MINE_EXPLOSIONS = 12
        private const val MAX_FLOATING_MEATS = 40

        private const val INV_SQRT2 = 0.70710678f
        private const val TOUCH_RESTART_COOLDOWN_MS = 450L

        // Species spawn tables (hoisted to avoid per-spawn array allocations)
        private val SWIMMING_TINY_INDICES = intArrayOf(0, 1, 2, 3, 4, 5)
        private val BOTTOM_INDICES = intArrayOf(6, 7, 8, 28, 29, 30, 31, 34, 35)
        private val SMALL_INDICES = intArrayOf(9, 10, 11, 12, 33)
        private val MEDIUM_INDICES = intArrayOf(13, 14, 15, 16, 17)
        private val LARGE_INDICES = intArrayOf(18, 19, 20, 21)
        private val APEX_INDICES = intArrayOf(22, 23, 24, 25, 26)

        // Hoisted color palette (zero runtime Color.parseColor allocations)
        private const val COLOR_DEEP_TEAL: Int = 0xFF004D40.toInt()
        private const val COLOR_ATLANTIS_SAND: Int = 0xFF00695C.toInt()
        private const val COLOR_ATLANTIS_PUFF: Int = 0xFF00897B.toInt()
        private const val COLOR_DOLPHIN_CYAN: Int = 0xFF00ACC1.toInt()
        private const val COLOR_MANTIS_BLUE: Int = 0xFF00B0FF.toInt()
        private const val COLOR_SQUID_TEAL: Int = 0xFF00BCD4.toInt()
        private const val COLOR_CYAN: Int = 0xFF00E5FF.toInt()
        private const val COLOR_EMERALD: Int = 0xFF00E676.toInt()
        private const val COLOR_REEF_BG: Int = 0xFF01579B.toInt()
        private const val COLOR_WHALE_BLUE: Int = 0xFF0288D1.toInt()
        private const val COLOR_EEL_NAVY: Int = 0xFF0B1B2B.toInt()
        private const val COLOR_WRECK_BG: Int = 0xFF0D47A1.toInt()
        private const val COLOR_ORCA_JET: Int = 0xFF121212.toInt()
        private const val COLOR_VOLCANIC_BG: Int = 0xFF1A237E.toInt()
        private const val COLOR_KELP_DARK: Int = 0xFF1B5E20.toInt()
        private const val COLOR_TANG_BLUE: Int = 0xFF1E88E5.toInt()
        private const val COLOR_DARK_CHARCOAL: Int = 0xFF212121.toInt()
        private const val COLOR_TIGER_DARK: Int = 0xFF263238.toInt()
        private const val COLOR_ROYAL_BLUE: Int = 0xFF2979FF.toInt()
        private const val COLOR_DAMSEL_CYAN: Int = 0xFF29B6F6.toInt()
        private const val COLOR_KELP_GREEN: Int = 0xFF2E7D32.toInt()
        private const val COLOR_SLATE_DARK: Int = 0xFF37474F.toInt()
        private const val COLOR_TURTLE_SHELL_DARK: Int = 0xFF388E3C.toInt()
        private const val COLOR_VOLCANIC_PUFF: Int = 0xFF424242.toInt()
        private const val COLOR_RAY_TAIL: Int = 0xFF455A64.toInt()
        private const val COLOR_GREEN: Int = 0xFF4CAF50.toInt()
        private const val COLOR_LIGHT_BLUE: Int = 0xFF4FC3F7.toInt()
        private const val COLOR_SHARK_GREY: Int = 0xFF546E7A.toInt()
        private const val COLOR_BROWN_DARK: Int = 0xFF5D4037.toInt()
        private const val COLOR_BARRACUDA_SILVER: Int = 0xFF607D8B.toInt()
        private const val COLOR_SMOKE_GREY: Int = 0xFF757575.toInt()
        private const val COLOR_BLUE_GREY: Int = 0xFF78909C.toInt()
        private const val COLOR_FLOUNDER_SPECK: Int = 0xFF795548.toInt()
        private const val COLOR_TURTLE_GREEN: Int = 0xFF81C784.toInt()
        private const val COLOR_BROWN: Int = 0xFF8D6E63.toInt()
        private const val COLOR_LOBSTER_JOINT: Int = 0xFF8E0000.toInt()
        private const val COLOR_ISOPOD_SLATE: Int = 0xFF90A4AE.toInt()
        private const val COLOR_DOLPHIN_LIGHT: Int = 0xFF90CAF9.toInt()
        private const val COLOR_TAN_BROWN: Int = 0xFFA1887F.toInt()
        private const val COLOR_STEEL_SILVER: Int = 0xFFB0BEC5.toInt()
        private const val COLOR_SAND_BEIGE: Int = 0xFFBCAAA4.toInt()
        private const val COLOR_PUFFER_SPIKE_LIGHT: Int = 0xFFC5E1A5.toInt()
        private const val COLOR_LOBSTER_RED: Int = 0xFFC62828.toInt()
        private const val COLOR_SARDINE_SILVER: Int = 0xFFCFD8DC.toInt()
        private const val COLOR_PUFFER_BODY: Int = 0xFFD4E157.toInt()
        private const val COLOR_NEON_PURPLE: Int = 0xFFD500F9.toInt()
        private const val COLOR_REEF_SAND: Int = 0xFFD7CCC8.toInt()
        private const val COLOR_PURPLE_GLOW: Int = 0xFFE040FB.toInt()
        private const val COLOR_RIPPLE_CYAN: Int = 0xFFE0F7FA.toInt()
        private const val COLOR_CRIMSON_RED: Int = 0xFFE53935.toInt()
        private const val COLOR_PUFFER_SPIKE: Int = 0xFFE6EE9C.toInt()
        private const val COLOR_WARNING_RED: Int = 0xFFFF1744.toInt()
        private const val COLOR_FIRE_RED: Int = 0xFFFF3D00.toInt()
        private const val COLOR_SLUG_PINK: Int = 0xFFFF4081.toInt()
        private const val COLOR_SALMON_RED: Int = 0xFFFF5252.toInt()
        private const val COLOR_LIONFISH_SPINE: Int = 0xFFFF5722.toInt()
        private const val COLOR_MANTIS_ARM: Int = 0xFFFF6D00.toInt()
        private const val COLOR_CORAL_ORANGE: Int = 0xFFFF6E40.toInt()
        private const val COLOR_CLOWN_ORANGE: Int = 0xFFFF7043.toInt()
        private const val COLOR_TENDER_PINK: Int = 0xFFFF8A80.toInt()
        private const val COLOR_SHRIMP_PINK: Int = 0xFFFFAB91.toInt()
        private const val COLOR_SEAHORSE_CORAL: Int = 0xFFFFB74D.toInt()
        private const val COLOR_AMBER_GOLD: Int = 0xFFFFC107.toInt()
        private const val COLOR_GOLD_YELLOW: Int = 0xFFFFD54F.toInt()
        private const val COLOR_BRIGHT_GOLD: Int = 0xFFFFD600.toInt()
        private const val COLOR_PURE_GOLD: Int = 0xFFFFD700.toInt()
        private const val COLOR_TENDER_FLESH: Int = 0xFFFFE0B2.toInt()
        private const val COLOR_SPARK_YELLOW: Int = 0xFFFFEA00.toInt()
        private const val COLOR_BUTTERFLY_YELLOW: Int = 0xFFFFEE58.toInt()
        private const val COLOR_EEL_AURA_YELLOW: Int = 0xFFFFF176.toInt()
        private const val COLOR_LIONFISH_CREAM: Int = 0xFFFFF3E0.toInt()
        private const val COLOR_SEAHORSE_FIN: Int = 0xFFFFF59D.toInt()
        private const val COLOR_PEARL_CREAM: Int = 0xFFFFF9C4.toInt()

        // Alpha colors
        private const val COLOR_WARNING_LINE_DIM: Int = 0x15FF1744
        private const val COLOR_SAND_CONTOUR: Int = 0x25000000
        private const val COLOR_BUBBLE_STROKE: Int = 0x33FFFFFF
        private const val COLOR_ORCA_AURA: Int = 0x35FFD700
        private const val COLOR_FIN_HIGHLIGHT: Int = 0x35FFFFFF
        private const val COLOR_EEL_CHEVRON: Int = 0x4000E5FF
        private const val COLOR_MEAT_AURA: Int = 0x40FF8A80
        private const val COLOR_HUD_BAR_BG: Int = 0x55FFFFFF
        private const val COLOR_EEL_FIN_NORMAL: Int = 0x7000B0FF
        private const val COLOR_EEL_SURGE_RING: Int = 0x8000E5FF.toInt()
        private const val COLOR_WARNING_LINE_BRIGHT: Int = 0x80FF1744.toInt()
        private const val COLOR_EEL_CHEVRON_SURGE: Int = 0x80FFFFFF.toInt()
        private const val COLOR_BANNER_BG: Int = 0x99000000.toInt()
        private const val COLOR_EEL_FIN_SURGE: Int = 0x9900E5FF.toInt()
        private const val COLOR_EEL_SURGE_INNER: Int = 0xD0FFFFFF.toInt()
        private const val COLOR_OVERLAY_BG: Int = 0xD9000000.toInt()
    }

    override var gameKey: String = "frenzy"
    override var onGameOver: ((Int) -> Unit)? = null

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var isInitialized = false
    private var gameOver = false
    private var gamePaused = true
    private var gameWon = false
    private var gameEndTime = 0L
    private var pausedAtTime = 0L

    private var score = 0
    private var best = 0
    private var lives = 3
    private var playerSize = 1 // 1: Guppy, 2: Tang, 3: Angelfish, 4: Lionfish, 5: Barracuda, 6: Dolphin, 7: Shark, 8: Orca Apex
    private var fishEatenCount = 0
    private var stageEatenCount = 0
    private var difficultyIndex = 1 // 0: Easy, 1: Normal, 2: Hard

    private fun getStageRequiredFood(stage: Int): Int = when (stage) {
        1 -> 16   // Level 1: Guppy -> Blue Tang (Doubled)
        2 -> 28   // Level 2: Blue Tang -> Angelfish (Doubled)
        3 -> 40   // Level 3: Angelfish -> Lionfish (Doubled)
        4 -> 56   // Level 4: Lionfish -> Barracuda (Doubled)
        5 -> 76   // Level 5: Barracuda -> Dolphin (Doubled)
        6 -> 100  // Level 6: Dolphin -> Great White Shark (Doubled)
        7 -> 130  // Level 7: Great White Shark -> Orca Apex (Doubled)
        else -> 160 // Level 8: Orca Apex -> Total Ocean Domination Victory! (Doubled)
    }

    private fun getMineSpawnIntervalMs(): Long = when (difficultyIndex) {
        0 -> 11500L
        2 -> 5500L
        else -> 8000L
    }

    private fun getMaxActiveMines(): Int = when (difficultyIndex) {
        0 -> 2
        2 -> 4
        else -> 3
    }

    private fun getDifficultySpeedMultiplier(): Float = when (difficultyIndex) {
        0 -> 0.80f
        2 -> 1.25f
        else -> 1.0f
    }

    private fun triggerGameOver(now: Long) {
        if (gameOver || gameWon) return
        gameOver = true
        gameEndTime = now
        clearInputState()
        val prevBest = best
        val isNewHigh = score > prevBest
        if (isNewHigh) {
            ScoreManager.updateHighScore(context, gameKey, score)
            best = score
        }
        refreshCachedOverlayText()
        celebrationManager.startOutcome(
            width.toFloat(),
            height.toFloat(),
            isWin = false,
            isNewHigh = isNewHigh,
            score = score,
            highScore = prevBest
        )
        startCelebrationLoopIfNeeded()
        onGameOver?.invoke(score)
    }

    private fun triggerGameWon(now: Long) {
        if (gameOver || gameWon) return
        gameWon = true
        gameEndTime = now
        clearInputState()
        val prevBest = best
        val isNewHigh = score > prevBest
        if (isNewHigh) {
            ScoreManager.updateHighScore(context, gameKey, score)
            best = score
        }
        refreshCachedOverlayText()
        celebrationManager.startOutcome(
            width.toFloat(),
            height.toFloat(),
            isWin = true,
            isNewHigh = isNewHigh,
            score = score,
            highScore = prevBest
        )
        startCelebrationLoopIfNeeded()
        onGameOver?.invoke(score)
    }

    private fun addFoodProgress(amount: Int = 1, now: Long = SystemClock.uptimeMillis()) {
        if (gameOver || gameWon || amount <= 0) return
        fishEatenCount += amount
        stageEatenCount += amount
        val req = getStageRequiredFood(playerSize)

        if (stageEatenCount >= req) {
            if (playerSize < 8) {
                stageEatenCount = 0
                playerSize++
                lastIndicatorTriggerTime = now
                SoundManager.playSuccess()
                playerShieldUntil = max(playerShieldUntil, now + 2500L) // Brief invulnerability flourish on growth
            } else {
                // Completed Stage 8 (Apex Orca) -> Win Game!
                triggerGameWon(now)
            }
        }
    }

    // Player position & movement
    private var playerX = 0f
    private var playerY = 0f
    private val playerSpeed = 39f // Tap/touch responsiveness step
    private val playerHoldSpeed = 13f // Smooth 60 FPS hold speed (~780 px/s, matches 20Hz * 39px)
    private var playerFacingRight = true
    private var playerIsEating = false
    private var playerEatStartTime = 0L

    // Continuous D-pad / Gamepad input state
    private val pressedKeys = HashSet<Int>()
    private var analogX = 0f
    private var analogY = 0f
    private var controllerDeadzone = 0.25f

    // Aquatic simulation
    private val otherFish = mutableListOf<AIFish>()
    private val bubbles = mutableListOf<Bubble>()
    private var lastSpawnTime = 0L
    private val spawnInterval = 1000L // ms
    private var lastIndicatorTriggerTime = 0L

    // Hazards & Power-ups
    private val mines = mutableListOf<Mine>()
    private val mineWarnings = mutableListOf<MineWarning>()
    private val mineExplosions = mutableListOf<MineExplosion>()
    private val mineParticles = mutableListOf<MineParticle>()
    private val sandParticles = mutableListOf<SandParticle>()
    private val floatingMeats = mutableListOf<FloatingMeat>()
    private var lastMineSpawnTime = 0L
    private var playerStunUntil = 0L
    private var playerShieldUntil = 0L
    private var deathReason: String? = null
    private var deathReasonDisplayUntil = 0L
    private var lastWarningTime = 0L

    // Dynamic Ocean Floor Seasons
    private var gameStartTime = 0L
    private var oceanTheme = 0 // 0: Sandy Reef, 1: Shipwreck, 2: Volcanic Vents, 3: Lost Atlantis
    private var themeProgress = 0f

    // Reusable draw & update buffers (zero per-frame allocations)
    private val drawPath = Path()
    private val drawPath2 = Path()
    private val drawPath3 = Path()
    private val drawPath4 = Path()
    private val drawPath5 = Path()
    private val drawRectF = RectF()
    private val drawRectF2 = RectF()
    private val drawRectF3 = RectF()
    private val warningDashEffect = DashPathEffect(floatArrayOf(15f, 15f), 0f)
    private val eelNodeX = FloatArray(14)
    private val eelNodeY = FloatArray(14)
    private val eelNodeR = FloatArray(14)
    private val hsvTemp = FloatArray(3)
    private val deadFishIndices = HashSet<Int>()

    private val celebrationManager = CelebrationManager()

    // Cached string resources (avoid per-frame context.getString allocations)
    private val sizeNames by lazy {
        arrayOf(
            context.getString(R.string.frenzy_guppy),
            context.getString(R.string.frenzy_tang),
            context.getString(R.string.frenzy_angelfish),
            context.getString(R.string.frenzy_lionfish),
            context.getString(R.string.frenzy_barracuda),
            context.getString(R.string.frenzy_dolphin),
            context.getString(R.string.frenzy_shark),
            context.getString(R.string.frenzy_apex)
        )
    }
    private val stageLabels by lazy {
        Array(sizeNames.size) { i -> context.getString(R.string.frenzy_stage, sizeNames[i]) }
    }
    private val bestLabel by lazy { context.getString(R.string.best_label) }
    private val scoreLabel by lazy { context.getString(R.string.score_label) }
    private val victoryTitleStr by lazy { context.getString(R.string.frenzy_victory_title) }
    private val gameOverTitleStr by lazy { context.getString(R.string.game_over) }
    private val finalScoreLabelStr by lazy { context.getString(R.string.final_score_label) }
    private val restartHintStr by lazy { context.getString(R.string.restart_hint) }
    private val gameFrenzyTitleStr by lazy { context.getString(R.string.game_frenzy) }
    private val pausedSubtitleStr by lazy {
        "${context.getString(R.string.frenzy_resume_desc)}\n${context.getString(R.string.resume_hint)}"
    }
    private val deathPufferfishStr by lazy { context.getString(R.string.frenzy_death_pufferfish) }
    private val deathEelStr by lazy { context.getString(R.string.frenzy_death_eel) }
    private val deathLionfishStr by lazy { context.getString(R.string.frenzy_death_lionfish) }
    private val deathClamStr by lazy { context.getString(R.string.frenzy_death_clam) }
    private val deathMineStr by lazy { context.getString(R.string.frenzy_death_mine) }
    private val speciesNames by lazy {
        arrayOf(
            context.getString(R.string.frenzy_guppy),     // 0
            "Neon Tetra",                                  // 1
            "Sardine",                                     // 2
            "Anchovy",                                     // 3
            "Cardinal Fish",                               // 4
            "Shrimp",                                      // 5
            "Starfish",                                    // 6
            "Hermit Crab",                                 // 7
            "Clam",                                        // 8
            "Clownfish",                                   // 9
            "Butterflyfish",                               // 10
            "Damselfish",                                  // 11
            "Seahorse",                                    // 12
            context.getString(R.string.frenzy_angelfish),  // 13
            "Blue Tang",                                   // 14
            context.getString(R.string.frenzy_lionfish),   // 15
            "Squid",                                       // 16
            "Octopus",                                     // 17
            context.getString(R.string.frenzy_dolphin),    // 18
            "Sea Turtle",                                  // 19
            "Stingray",                                    // 20
            "Swordfish",                                   // 21
            "Great White Shark",                           // 22
            "Orca",                                        // 23
            "Blue Whale",                                  // 24
            "Giant Squid",                                 // 25
            "Sea Monster",                                 // 26
            "Electric Eel",                                // 27
            "Lobster",                                     // 28
            "Sea Snail",                                   // 29
            "Sea Slug",                                    // 30
            "Giant Isopod",                                // 31
            "Golden Rainbow Fish",                         // 32
            "Pufferfish",                                  // 33
            "Sea Mantis",                                  // 34
            "Sand Flounder"                                // 35
        )
    }

    // Cached dynamic strings for HUD & game-end overlays
    private var cachedHudScore = -1
    private var cachedHudBest = -1
    private var cachedHudScoreText = ""
    private var cachedVictorySubtitle = ""
    private var cachedGameOverSubtitle = ""

    private fun refreshCachedOverlayText() {
        cachedVictorySubtitle = "${context.getString(R.string.frenzy_victory_desc, score)}\n$restartHintStr"
        cachedGameOverSubtitle = "$finalScoreLabelStr: $score\n$restartHintStr"
    }

    private fun getHudScoreText(): String {
        val displayBest = max(best, score)
        if (score != cachedHudScore || displayBest != cachedHudBest) {
            cachedHudScore = score
            cachedHudBest = displayBest
            cachedHudScoreText = "$bestLabel: $displayBest  $scoreLabel: $score"
        }
        return cachedHudScoreText
    }

    private val handler = Handler(Looper.getMainLooper())
    private val gameLoop = object : Runnable {
        override fun run() {
            if (!gamePaused && !gameOver && !gameWon && isInitialized && width > 0 && height > 0) {
                update()
                invalidate()
                if (!gamePaused && !gameOver && !gameWon) {
                    handler.postDelayed(this, 16)
                }
            }
        }
    }

    private val animRunnable = object : Runnable {
        override fun run() {
            if ((gameOver || gameWon) && celebrationManager.isActive()) {
                celebrationManager.update()
                invalidate()
                if (celebrationManager.isActive()) {
                    handler.postDelayed(this, 50)
                }
            }
        }
    }

    private fun startCelebrationLoopIfNeeded() {
        handler.removeCallbacks(animRunnable)
        if ((gameOver || gameWon) && celebrationManager.isActive()) {
            handler.post(animRunnable)
        }
    }

    private fun clearInputState() {
        pressedKeys.clear()
        analogX = 0f
        analogY = 0f
    }

    data class AIFish(
        var x: Float,
        var y: Float,
        var size: Int,       // mutable: grows as the fish eats
        var speed: Float,
        var facingRight: Boolean,
        val color: Int,
        val speciesIndex: Int,
        val behavior: Int, // 0: Straight, 1: Schooling, 2: Bobbing, 3: Floor crawl, 4: Clam static, 5: Squid pulse, 6: Stingray glide, 7: Bursty, 8: Darts shrimp, 19: Sand camouflage
        var isStartled: Boolean = false,
        var startleTime: Long = 0L,
        var swimCycle: Float = Random.nextFloat() * 10f,
        var groupOffset: Float = 0f,
        var clamsOpen: Boolean = false,
        var pearlEaten: Boolean = false,
        var isEating: Boolean = false,
        var eatStartTime: Long = 0L,
        var isBuried: Boolean = false,
        var burrowProgress: Float = 0f, // 0f: above sand, 1f: hidden under sand
        var burrowStartTime: Long = 0L,
        var unburrowTime: Long = 0L,
        // Growth tracking: fish grows larger as it eats other fish / floating meat
        var foodConsumed: Int = 0
    )

    data class SandParticle(var x: Float, var y: Float, var vx: Float, var vy: Float, var size: Float, var color: Int, var alpha: Int)
    data class MineWarning(val x: Float, var startTime: Long, val duration: Long = 2000L)
    data class Bubble(var x: Float, var y: Float, val radius: Float, val speed: Float)
    data class Mine(var x: Float, var y: Float, val targetY: Float, var radius: Float, val speedY: Float, var isDropping: Boolean, var swimCycle: Float)
    data class MineExplosion(val x: Float, val y: Float, var radius: Float, val maxRadius: Float, var alpha: Int)
    data class MineParticle(var x: Float, var y: Float, var vx: Float, var vy: Float, var size: Float, var color: Int, var alpha: Int)
    data class FloatingMeat(
        var x: Float,
        var y: Float,
        var vx: Float,
        var vy: Float,
        var radius: Float = 14f,
        var spawnTime: Long = SystemClock.uptimeMillis(),
        val duration: Long = 14000L,
        var bobPhase: Float = Random.nextFloat() * 6.28f,
        var color: Int = COLOR_SALMON_RED,
        var rotation: Float = Random.nextFloat() * 360f,
        var rotSpeed: Float = (Random.nextFloat() - 0.5f) * 3f,
        var points: Int = 50,
        // Food progress this chunk grants when eaten. Mine-killed fish chunks may have 0
        // so the total across all chunks equals ~30% of eating the fish directly.
        var foodProgress: Int = 1
    )

    init {
        isFocusable = true
        isFocusableInTouchMode = true
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0) {
            if (!isInitialized) {
                val shouldAutoStart = !gamePaused
                isInitialized = true
                resetGame()
                if (shouldAutoStart) {
                    startGame()
                }
            } else {
                val minX = 50f.coerceAtMost(w / 2f)
                val maxX = (w - 50f).coerceAtLeast(minX)
                val minY = 50f.coerceAtMost(h / 2f)
                val maxY = (h - 50f).coerceAtLeast(minY)
                playerX = playerX.coerceIn(minX, maxX)
                playerY = playerY.coerceIn(minY, maxY)
            }
        }
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (!hasWindowFocus) {
            clearInputState()
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        clearInputState()
        handler.removeCallbacks(gameLoop)
        handler.removeCallbacks(animRunnable)
        celebrationManager.clear()
    }

    override val supportsRevive: Boolean get() = true
    override val canRevive: Boolean get() = gameOver && !gameWon

    override fun reviveGame(): Boolean {
        if (!gameOver || gameWon) return false
        val now = SystemClock.uptimeMillis()
        gameOver = false
        gamePaused = false
        gameEndTime = 0L
        pausedAtTime = 0L
        lives = 2
        playerX = width / 2f
        playerY = height / 2f
        playerIsEating = false
        playerEatStartTime = 0L
        playerStunUntil = 0L
        playerShieldUntil = now + 4000L
        lastIndicatorTriggerTime = now
        lastMineSpawnTime = now
        deathReason = null
        deathReasonDisplayUntil = 0L
        clearInputState()
        mines.clear()
        mineWarnings.clear()
        mineExplosions.clear()
        // Clear predators and hazardous creatures near respawn center so revive is never immediately lethal
        val centerX = playerX
        val centerY = playerY
        val it = otherFish.iterator()
        while (it.hasNext()) {
            val f = it.next()
            val dx = f.x - centerX
            val dy = f.y - centerY
            val nearCenter = (dx * dx + dy * dy) < (240f * 240f)
            if (f.size > playerSize || (nearCenter && (f.speciesIndex == 27 || f.speciesIndex == 15 || (f.speciesIndex == 33 && f.isStartled)))) {
                it.remove()
            }
        }
        celebrationManager.clear()
        SoundManager.playSuccess()
        handler.removeCallbacks(animRunnable)
        handler.removeCallbacks(gameLoop)
        if (isInitialized && width > 0 && height > 0) {
            handler.post(gameLoop)
        }
        invalidate()
        return true
    }

    override fun startGame() {
        requestFocus()
        val now = SystemClock.uptimeMillis()
        gamePaused = false
        pausedAtTime = 0L
        controllerDeadzone = SettingsManager.getControllerDeadzone(context)
        gameStartTime = now
        lastSpawnTime = now
        lastMineSpawnTime = now
        lastIndicatorTriggerTime = now
        playerShieldUntil = now + 4000L
        handler.removeCallbacks(gameLoop)
        handler.removeCallbacks(animRunnable)
        if (isInitialized && width > 0 && height > 0 && !gameOver && !gameWon) {
            handler.post(gameLoop)
        }
        invalidate()
    }

    override fun pause() {
        if (!gamePaused && !gameOver && !gameWon && pausedAtTime == 0L) {
            pausedAtTime = SystemClock.uptimeMillis()
        }
        gamePaused = true
        clearInputState()
        handler.removeCallbacks(gameLoop)
        handler.removeCallbacks(animRunnable)
    }

    override fun resume() {
        controllerDeadzone = SettingsManager.getControllerDeadzone(context)
        if (gameOver || gameWon) {
            gamePaused = false
            pausedAtTime = 0L
            startCelebrationLoopIfNeeded()
            invalidate()
            return
        }
        val now = SystemClock.uptimeMillis()
        if (pausedAtTime > 0L) {
            val delta = (now - pausedAtTime).coerceAtLeast(0L)
            if (delta > 0L) {
                shiftTimersBy(delta, pausedAtTime)
            }
            pausedAtTime = 0L
        }
        gamePaused = false
        handler.removeCallbacks(gameLoop)
        handler.removeCallbacks(animRunnable)
        if (isInitialized && width > 0 && height > 0) {
            handler.post(gameLoop)
        }
        invalidate()
    }

    private fun shiftTimersBy(delta: Long, pauseMark: Long) {
        gameStartTime += delta
        lastSpawnTime += delta
        lastMineSpawnTime += delta
        lastIndicatorTriggerTime += delta
        if (playerShieldUntil > pauseMark) playerShieldUntil += delta
        if (playerStunUntil > pauseMark) playerStunUntil += delta
        if (deathReasonDisplayUntil > pauseMark) deathReasonDisplayUntil += delta
        if (lastWarningTime > 0L) lastWarningTime += delta
        if (playerEatStartTime > 0L) playerEatStartTime += delta
        for (i in 0 until mineWarnings.size) {
            mineWarnings[i].startTime += delta
        }
        for (i in 0 until floatingMeats.size) {
            floatingMeats[i].spawnTime += delta
        }
        for (i in 0 until otherFish.size) {
            val f = otherFish[i]
            if (f.startleTime > 0L) f.startleTime += delta
            if (f.eatStartTime > 0L) f.eatStartTime += delta
            if (f.burrowStartTime > 0L) f.burrowStartTime += delta
            if (f.unburrowTime > 0L) f.unburrowTime += delta
        }
    }

    override fun toggleSound(): Boolean = SoundManager.toggleSound()

    override fun resetGame() {
        val prefs = context.getSharedPreferences(FrenzyOptionsDialog.PREFS_NAME, Context.MODE_PRIVATE)
        val now = SystemClock.uptimeMillis()
        handler.removeCallbacks(gameLoop)
        handler.removeCallbacks(animRunnable)
        clearInputState()

        difficultyIndex = prefs.getInt(FrenzyOptionsDialog.KEY_DIFFICULTY, 1).coerceIn(0, 2)
        controllerDeadzone = SettingsManager.getControllerDeadzone(context)
        score = 0
        lives = 3
        playerSize = prefs.getInt(FrenzyOptionsDialog.KEY_STARTING_SIZE, 1).coerceIn(1, 2)
        fishEatenCount = 0
        stageEatenCount = 0
        playerX = width / 2f
        playerY = height / 2f
        playerFacingRight = true
        playerIsEating = false
        playerEatStartTime = 0L
        otherFish.clear()
        bubbles.clear()
        best = ScoreManager.getHighScore(context, gameKey)
        cachedHudScore = -1
        cachedHudBest = -1
        gameOver = false
        gameWon = false
        gamePaused = true
        gameEndTime = 0L
        pausedAtTime = 0L
        gameStartTime = now
        lastSpawnTime = now
        lastMineSpawnTime = now
        lastIndicatorTriggerTime = now
        lastWarningTime = 0L
        deathReason = null
        deathReasonDisplayUntil = 0L
        mines.clear()
        mineWarnings.clear()
        mineExplosions.clear()
        mineParticles.clear()
        sandParticles.clear()
        floatingMeats.clear()
        playerStunUntil = 0L
        playerShieldUntil = now + 4000L
        oceanTheme = 0
        themeProgress = 0f
        celebrationManager.clear()

        // Spawn initial bubbles
        if (width > 0 && height > 0) {
            repeat(20) {
                bubbles.add(Bubble(Random.nextFloat() * width, Random.nextFloat() * height, Random.nextFloat() * 8f + 4f, Random.nextFloat() * 3f + 1f))
            }

            // Spawn initial Sand Flounder (Master of sand camouflage)
            otherFish.add(AIFish(
                x = (width * 0.35f).coerceAtLeast(150f).coerceAtMost((width - 50f).coerceAtLeast(50f)),
                y = (height - 58f).coerceAtLeast(100f),
                size = 1,
                speed = 1.6f,
                facingRight = true,
                color = COLOR_SAND_BEIGE,
                speciesIndex = 35,
                behavior = 19
            ))
        }
        invalidate()
    }

    private fun isBottomBehavior(behavior: Int): Boolean {
        return behavior == 3 || behavior == 4 || behavior in 12..16 || behavior == 18 || behavior == 19
    }

    private fun isBottomSpecies(speciesIndex: Int): Boolean = when (speciesIndex) {
        6, 7, 8, 28, 29, 30, 31, 34, 35 -> true
        else -> false
    }

    private fun isBurrowableFish(fish: AIFish): Boolean {
        return when (fish.behavior) {
            3, 12, 13, 15, 18, 19 -> true
            else -> when (fish.speciesIndex) {
                7, 20, 28, 29, 31, 34, 35 -> true
                else -> false
            }
        }
    }

    private fun isSlowFloorSpecies(speciesIndex: Int): Boolean = when (speciesIndex) {
        6, 7, 8, 12, 28, 29, 30, 31, 34 -> true
        else -> false
    }

    private fun spawnGroup(speciesIndex: Int, size: Int, behavior: Int, color: Int, speed: Float) {
        val count = Random.nextInt(4, 7).coerceAtMost((MAX_AI_FISH - otherFish.size).coerceAtLeast(0))
        if (count <= 0) return
        val facingRight = Random.nextBoolean()
        val startX = if (facingRight) -150f else width + 150f
        val startY = Random.nextFloat() * (height - 280f).coerceAtLeast(1f) + 120f

        for (i in 0 until count) {
            // Spawn school in close alignment
            val offsetMultiplier = 50f
            val x = startX + (if (facingRight) -i else i) * offsetMultiplier
            val y = startY + (i % 3 - 1) * 35f
            otherFish.add(
                AIFish(
                    x = x,
                    y = y,
                    size = size,
                    speed = speed,
                    facingRight = facingRight,
                    color = color,
                    speciesIndex = speciesIndex,
                    behavior = behavior,
                    groupOffset = i * 0.5f
                )
            )
        }
    }

    private fun spawnSingleFish() {
        if (otherFish.size >= MAX_AI_FISH || width <= 0 || height <= 0) return
        val rand = Random.nextFloat()

        // Electric Eel is FORBIDDEN at Level 1 (playerSize == 1) per game design rules.
        val eelChance = when (playerSize) {
            1 -> 0.00f // No eels at Level 1
            2 -> 0.12f
            3 -> 0.16f
            else -> 0.20f
        }

        // Count active floor creatures & electric eels in a single zero-alloc pass
        var currentBottomCount = 0
        var currentEelCount = 0
        for (i in 0 until otherFish.size) {
            val f = otherFish[i]
            if (isBottomSpecies(f.speciesIndex) || isBottomBehavior(f.behavior)) {
                currentBottomCount++
            }
            if (f.speciesIndex == 27) {
                currentEelCount++
            }
        }
        val isBottomSpawn = (currentBottomCount < 2) && (Random.nextFloat() < 0.15f)

        // Limit active Electric Eels on screen simultaneously (Max 1 when player is small; Max 2 when player grows larger)
        val maxEelsAllowed = if (playerSize < 3) 1 else 2
        val canSpawnEel = (currentEelCount < maxEelsAllowed) && (Random.nextFloat() < eelChance)

        val isGoldenSpawn = Random.nextFloat() < 0.03f // 3% chance
        val speciesIndex = if (isGoldenSpawn) {
            32 // Golden Rainbow Reward Fish
        } else if (canSpawnEel) {
            27 // Electric Eel (Strictly max 2 on screen at the same time)
        } else if (isBottomSpawn) {
            // Select from bottom creatures
            BOTTOM_INDICES[Random.nextInt(BOTTOM_INDICES.size)]
        } else {
            val idx = when (playerSize) {
                1 -> { // Stage 1 (Guppy): 80% tiny, 15% small, 5% medium
                    when {
                        rand < 0.80f -> SWIMMING_TINY_INDICES
                        rand < 0.95f -> SMALL_INDICES
                        else -> MEDIUM_INDICES
                    }
                }
                2 -> { // Stage 2 (Tang): 60% tiny, 30% small, 10% medium
                    when {
                        rand < 0.60f -> SWIMMING_TINY_INDICES
                        rand < 0.90f -> SMALL_INDICES
                        else -> MEDIUM_INDICES
                    }
                }
                3 -> { // Stage 3 (Angelfish): 40% tiny, 30% small, 20% medium, 10% large
                    when {
                        rand < 0.40f -> SWIMMING_TINY_INDICES
                        rand < 0.70f -> SMALL_INDICES
                        rand < 0.90f -> MEDIUM_INDICES
                        else -> LARGE_INDICES
                    }
                }
                4 -> { // Stage 4 (Lionfish): 25% tiny, 25% small, 35% medium, 15% large
                    when {
                        rand < 0.25f -> SWIMMING_TINY_INDICES
                        rand < 0.50f -> SMALL_INDICES
                        rand < 0.85f -> MEDIUM_INDICES
                        else -> LARGE_INDICES
                    }
                }
                5 -> { // Stage 5 (Barracuda): 15% tiny, 20% small, 35% medium, 25% large, 5% apex
                    when {
                        rand < 0.15f -> SWIMMING_TINY_INDICES
                        rand < 0.35f -> SMALL_INDICES
                        rand < 0.70f -> MEDIUM_INDICES
                        rand < 0.95f -> LARGE_INDICES
                        else -> APEX_INDICES
                    }
                }
                6 -> { // Stage 6 (Dolphin): 10% tiny, 15% small, 30% medium, 30% large, 15% apex
                    when {
                        rand < 0.10f -> SWIMMING_TINY_INDICES
                        rand < 0.25f -> SMALL_INDICES
                        rand < 0.55f -> MEDIUM_INDICES
                        rand < 0.85f -> LARGE_INDICES
                        else -> APEX_INDICES
                    }
                }
                7 -> { // Stage 7 (Shark): 10% tiny, 15% small, 25% medium, 30% large, 20% apex
                    when {
                        rand < 0.10f -> SWIMMING_TINY_INDICES
                        rand < 0.25f -> SMALL_INDICES
                        rand < 0.50f -> MEDIUM_INDICES
                        rand < 0.80f -> LARGE_INDICES
                        else -> APEX_INDICES
                    }
                }
                else -> { // Stage 8 (Orca Apex): Ocean full of huge prey!
                    when {
                        rand < 0.05f -> SWIMMING_TINY_INDICES
                        rand < 0.20f -> SMALL_INDICES
                        rand < 0.55f -> MEDIUM_INDICES
                        rand < 0.80f -> LARGE_INDICES
                        else -> APEX_INDICES
                    }
                }
            }
            idx[Random.nextInt(idx.size)]
        }

        // Determine size: Lobster (28) and Sea Mantis (34) have multiple sizes!
        val size = if (speciesIndex == 28 || speciesIndex == 34) {
            when {
                playerSize == 1 -> if (Random.nextFloat() < 0.5f) 1 else 2 // Size 1 or 2 (predatory to size 1 player!)
                playerSize == 2 -> if (Random.nextFloat() < 0.35f) 1 else if (Random.nextFloat() < 0.7f) 2 else 3
                else -> Random.nextInt(1, 4) // 1 (Small), 2 (Medium), 3 (Giant)
            }
        } else {
            getSpeciesSize(speciesIndex)
        }

        val behavior = getSpeciesBehavior(speciesIndex)
        val color = getSpeciesColor(speciesIndex)
        // Apply difficulty speed scaling to predators larger than the player (Normal = 1.0x identical)
        val speedMult = if (size > playerSize) getDifficultySpeedMultiplier() else 1.0f
        val baseSpeed = getSpeciesSpeed(speciesIndex) * speedMult

        // Schooling spawn
        if (behavior == 1) {
            spawnGroup(speciesIndex, size, behavior, color, baseSpeed)
            return
        }

        val facingRight = Random.nextBoolean()
        var x = if (facingRight) -100f else width + 100f
        var y = Random.nextFloat() * (height - 260f).coerceAtLeast(1f) + 100f

        if (isBottomBehavior(behavior)) { // Floor Dwellers
            y = (height - 60f).coerceAtLeast(100f) - Random.nextFloat() * 15f
            val minSpawnX = 100f.coerceAtMost(width / 2f)
            x = Random.nextFloat() * (width - 200f).coerceAtLeast(1f) + minSpawnX // spawn directly on bottom
        }

        otherFish.add(AIFish(x, y, size, baseSpeed, facingRight, color, speciesIndex, behavior))
    }

    private fun spawnBiteBubbles(x: Float, y: Float) {
        val allowed = (MAX_BUBBLES - bubbles.size).coerceAtMost(6)
        if (allowed <= 0) return
        repeat(allowed) {
            val bx = x + Random.nextFloat() * 20f - 10f
            val by = y + Random.nextFloat() * 20f - 10f
            val radius = Random.nextFloat() * 4.5f + 2.5f
            val speed = Random.nextFloat() * 3.5f + 2.5f // fast rising bubbles
            bubbles.add(Bubble(bx, by, radius, speed))
        }
    }

    private fun addMineParticle(x: Float, y: Float, vx: Float, vy: Float, size: Float, color: Int, alpha: Int) {
        if (mineParticles.size >= MAX_MINE_PARTICLES) return
        mineParticles.add(MineParticle(x, y, vx, vy, size, color, alpha))
    }

    private fun spawnSandPuff(x: Float, y: Float, count: Int = 10) {
        val allowed = (MAX_SAND_PARTICLES - sandParticles.size).coerceAtMost(count)
        if (allowed <= 0) return
        val sandColor = when (oceanTheme) {
            0 -> COLOR_REEF_SAND
            1 -> COLOR_BROWN
            2 -> COLOR_VOLCANIC_PUFF
            else -> COLOR_ATLANTIS_PUFF
        }
        repeat(allowed) {
            val angle = Random.nextFloat() * Math.PI.toFloat() + Math.PI.toFloat()
            val speed = Random.nextFloat() * 2.5f + 0.8f
            sandParticles.add(
                SandParticle(
                    x = x + Random.nextFloat() * 24f - 12f,
                    y = y + Random.nextFloat() * 10f - 5f,
                    vx = cos(angle.toDouble()).toFloat() * speed,
                    vy = sin(angle.toDouble()).toFloat() * speed,
                    size = Random.nextFloat() * 5f + 3f,
                    color = sandColor,
                    alpha = 220
                )
            )
        }
    }

    private fun getSpeciesSize(index: Int): Int {
        return when (index) {
            in 0..5 -> 0    // Tiny: Guppy, Tetra, Sardine, Anchovy, Cardinal, Shrimp (14px)
            6, 7, 8 -> 0    // Starfish, Crab, Clam (14px)
            29, 30, 31 -> 0  // Snail, Slug, Isopod (14px)
            in 9..12 -> 1   // Small: Clownfish, Butterfly, Damselfish, Seahorse (22px)
            32, 33 -> 1     // Golden Reward Fish, Pufferfish (22px)
            35 -> 1         // Sand Flounder (22px)
            28, 34 -> 2     // Medium: Lobster, Sea Mantis (30px)
            in 13..17 -> 2  // Medium: Angelfish, Tang, Lionfish, Squid, Octopus (30px)
            18 -> 5         // Super Predator: Dolphin (65px)
            19, 20 -> 3     // Large: Sea Turtle, Stingray (40px)
            21 -> 4         // Apex: Swordfish (52px)
            27 -> 3         // Large: Electric Eel (40px)
            22 -> 6         // Mega Predator: Great White Shark (78px)
            23 -> 7         // Titan Predator: Orca (96px)
            24, 25, 26 -> 8 // Colossal Apex: Blue Whale, Giant Squid, Sea Monster (118px)
            else -> 4       // Default Apex (52px)
        }
    }

    private fun getSpeciesBehavior(index: Int): Int {
        return when (index) {
            1, 2, 3, 4 -> 1     // Schooling
            12 -> 2             // Seahorse bobbing
            6, 7 -> 3           // Bottom crawling (Starfish, Hermit Crab)
            8 -> 4              // Static clam
            16, 25 -> 5         // Squid / Giant Squid pulsing (Blue Tang 14 swims horizontally via behavior 0)
            17 -> 16            // Octopus crawling + jet flee
            20 -> 6             // Stingray gliding
            21 -> 7             // Bursty Swordfish
            5 -> 8              // Shrimp darting
            19 -> 9             // Sea Turtle (slow swimming)
            26 -> 10            // Sea Monster (giant bobbing)
            27 -> 11            // Electric Eel serpentine behavior
            28 -> 12            // Lobster crawling + tail flip flee
            29 -> 13            // Sea Snail crawling + shell retreat
            30 -> 14            // Sea Slug slow crawl
            31 -> 15            // Giant Isopod crawl + roll ball
            33 -> 17            // Pufferfish defensive inflating behavior
            34 -> 18            // Sea Mantis floor stalk + raptorial strike
            35 -> 19            // Sand Flounder bottom glide + sand camouflage
            else -> 0           // Straight swimming
        }
    }

    private fun getSpeciesColor(index: Int): Int {
        return when (index) {
            0 -> COLOR_GOLD_YELLOW       // Guppy yellow-gold
            1 -> COLOR_LIGHT_BLUE        // Neon Tetra Blue
            2, 3 -> COLOR_SARDINE_SILVER // Sardine/Anchovy Silver
            4 -> COLOR_TENDER_PINK       // Cardinal Red
            5 -> COLOR_SHRIMP_PINK       // Shrimp Pink
            6 -> COLOR_SALMON_RED        // Starfish Red
            7 -> COLOR_BROWN             // Hermit Crab Brown
            8 -> COLOR_REEF_SAND         // Clam shell
            9 -> COLOR_CLOWN_ORANGE      // Clownfish Orange
            10 -> COLOR_BUTTERFLY_YELLOW // Butterfly yellow
            11 -> COLOR_DAMSEL_CYAN      // Damselfish Cyan
            12 -> COLOR_SEAHORSE_CORAL   // Seahorse Coral
            13 -> COLOR_CYAN             // Neon Angelfish
            14 -> COLOR_ROYAL_BLUE       // Blue Tang
            15 -> COLOR_LIONFISH_CREAM   // Lionfish striped
            16 -> COLOR_SQUID_TEAL       // Squid Teal
            17 -> COLOR_PURPLE_GLOW      // Octopus Purple
            18 -> COLOR_DOLPHIN_LIGHT    // Dolphin Blue-Grey
            19 -> COLOR_TURTLE_GREEN     // Sea Turtle Green
            20 -> COLOR_BLUE_GREY        // Ray grey
            21 -> COLOR_STEEL_SILVER     // Swordfish Steel
            22 -> COLOR_SHARK_GREY       // Shark Dark Grey
            23 -> COLOR_DARK_CHARCOAL    // Orca Black
            24 -> COLOR_WHALE_BLUE       // Whale Blue
            25 -> COLOR_PURPLE_GLOW      // Giant Squid Purple
            26 -> COLOR_DEEP_TEAL        // Sea Monster Deep Green
            27 -> COLOR_GOLD_YELLOW      // Electric Eel Bright Yellow
            28 -> COLOR_LOBSTER_RED      // Lobster Red
            29 -> COLOR_REEF_SAND        // Sea Snail Beige Shell
            30 -> COLOR_SLUG_PINK        // Sea Slug Pink Nudibranch
            31 -> COLOR_ISOPOD_SLATE     // Giant Isopod Slate Grey
            32 -> COLOR_PURE_GOLD        // Golden Reward Fish Gold
            33 -> COLOR_PUFFER_BODY      // Pufferfish Coral Yellow-Green
            34 -> COLOR_EMERALD          // Sea Mantis Emerald Green
            35 -> COLOR_SAND_BEIGE       // Sand Flounder Speckled Beige
            else -> COLOR_GREEN
        }
    }

    private fun getSpeciesSpeed(index: Int): Float {
        return when (index) {
            in 0..4 -> Random.nextFloat() * 1.5f + 3f
            5 -> 8f
            6, 7 -> 1.0f
            8 -> 0f
            12 -> 1.5f
            19 -> 1.8f
            26 -> 1.2f
            21 -> 7f
            27 -> 6.0f
            28 -> 1.3f // Lobster crawling speed
            29 -> 0.3f // Snail extremely slow
            30 -> 0.4f // Slug slow
            31 -> 0.8f // Isopod crawl
            32 -> 7.5f // Golden Reward Fish fast swimming
            33 -> 2.0f // Pufferfish slow drift
            34 -> 1.8f // Sea Mantis crawling speed
            35 -> 1.6f // Sand Flounder bottom glide
            in 9..11 -> Random.nextFloat() * 2f + 4f
            in 13..17 -> Random.nextFloat() * 1.5f + 3f
            in 18..20 -> Random.nextFloat() * 2f + 4.5f
            else -> 2f
        }
    }

    private fun applyDirectionalStep(dx: Float, dy: Float, step: Float, isStunned: Boolean) {
        if (width <= 0 || height <= 0) return
        val minBoundX = 50f.coerceAtMost(width / 2f)
        val maxBoundX = (width - 50f).coerceAtLeast(minBoundX)
        val minBoundY = 50f.coerceAtMost(height / 2f)
        val maxBoundY = (height - 50f).coerceAtLeast(minBoundY)

        val effDx = if (isStunned) -dx else dx
        val effDy = if (isStunned) -dy else dy

        playerX = (playerX + effDx * step).coerceIn(minBoundX, maxBoundX)
        playerY = (playerY + effDy * step).coerceIn(minBoundY, maxBoundY)

        if (effDx > 0.1f) {
            playerFacingRight = !isStunned
        } else if (effDx < -0.1f) {
            playerFacingRight = isStunned
        }
    }

    private fun updatePlayerInput(now: Long) {
        var moveDx = 0f
        var moveDy = 0f
        if (pressedKeys.contains(KeyEvent.KEYCODE_DPAD_LEFT)) moveDx -= 1f
        if (pressedKeys.contains(KeyEvent.KEYCODE_DPAD_RIGHT)) moveDx += 1f
        if (pressedKeys.contains(KeyEvent.KEYCODE_DPAD_UP)) moveDy -= 1f
        if (pressedKeys.contains(KeyEvent.KEYCODE_DPAD_DOWN)) moveDy += 1f

        if (moveDx != 0f && moveDy != 0f) {
            moveDx *= INV_SQRT2
            moveDy *= INV_SQRT2
        } else if (moveDx == 0f && moveDy == 0f && (analogX != 0f || analogY != 0f)) {
            moveDx = analogX
            moveDy = analogY
        }

        if (moveDx != 0f || moveDy != 0f) {
            val isStunned = now < playerStunUntil
            val speedMult = if (isStunned) 0.35f else 1.0f
            applyDirectionalStep(moveDx, moveDy, playerHoldSpeed * speedMult, isStunned)
        }
    }

    private fun update() {
        if (width <= 0 || height <= 0 || gameOver || gameWon) return
        val now = SystemClock.uptimeMillis()

        // 0. Smooth continuous D-pad / Gamepad / Analog Stick movement
        updatePlayerInput(now)

        // 1. Spawning bubbles (capped for steady 60 FPS)
        if (bubbles.size < MAX_BUBBLES && Random.nextFloat() < 0.06f) {
            bubbles.add(Bubble(Random.nextFloat() * width, height + 10f, Random.nextFloat() * 8f + 4f, Random.nextFloat() * 2.5f + 1f))
        }

        // Update Bubbles
        val bIterator = bubbles.iterator()
        while (bIterator.hasNext()) {
            val b = bIterator.next()
            b.y -= b.speed
            if (b.y < -20f) bIterator.remove()
        }

        // Update Sand Dust Particles
        val sIterator = sandParticles.iterator()
        while (sIterator.hasNext()) {
            val sp = sIterator.next()
            sp.x += sp.vx
            sp.y += sp.vy
            sp.vy += 0.04f
            sp.alpha -= 5
            if (sp.alpha <= 0) {
                sIterator.remove()
            }
        }

        // 2. Ocean Floor seasons (60 seconds per theme)
        val elapsed = (now - gameStartTime).coerceAtLeast(0L)
        val themeLength = 60000L
        oceanTheme = ((elapsed / themeLength) % 4).toInt()
        val rem = elapsed % themeLength
        themeProgress = if (rem > themeLength - 4000L) {
            (rem - (themeLength - 4000L)) / 4000f
        } else {
            0f
        }

        // 3. Spawning AI fish
        if (now - lastSpawnTime > spawnInterval) {
            spawnSingleFish()
            lastSpawnTime = now
        }

        // AI-to-AI Eating Logic (Rigid Size Hierarchy: larger eats strictly smaller)
        deadFishIndices.clear()
        val fishCount = otherFish.size
        for (i in 0 until fishCount) {
            val f1 = otherFish[i]
            if (f1.behavior == 4) continue // Clams don't hunt
            if (deadFishIndices.contains(i)) continue
            val r1 = getFishRadius(f1.size)

            for (j in 0 until fishCount) {
                if (i == j) continue
                if (deadFishIndices.contains(j)) continue
                val f2 = otherFish[j]
                if (f2.isBuried && f2.burrowProgress > 0.4f) continue // Protected under bottom sand!

                if (f1.size > f2.size) {
                    val dx = f2.x - f1.x
                    val dy = f2.y - f1.y
                    val r2 = getFishRadius(f2.size)
                    val hitThresh = r1 + r2 - 12f
                    if (hitThresh > 0f && (dx * dx + dy * dy) < hitThresh * hitThresh) {
                        // Check if prey is an inflated defending pufferfish
                        if (f2.speciesIndex == 33 && f2.isStartled) {
                            // Bigger hunter gets deflected / pricked by defensive spikes!
                            f1.facingRight = !f1.facingRight
                            f1.x += if (f1.facingRight) 40f else -40f
                            continue
                        }

                        // Check mouth direction of hunter (f1)
                        val f1CanEat = if (f1.facingRight) dx > -12f else dx < 12f
                        if (f1CanEat) {
                            f1.isEating = true
                            f1.eatStartTime = now
                            spawnBiteBubbles(f2.x, f2.y)
                            if (f1.speciesIndex == 27) { // Electric Eel shocks & eats prey fish!
                                repeat(10) {
                                    val vx = Random.nextFloat() * 10f - 5f
                                    val vy = Random.nextFloat() * 10f - 5f
                                    val sparkColor = if (Random.nextBoolean()) COLOR_CYAN else COLOR_SPARK_YELLOW
                                    addMineParticle(f2.x, f2.y, vx, vy, Random.nextFloat() * 4f + 2f, sparkColor, 255)
                                }
                            }
                            // AI growth: fish grows when it eats another fish.
                            // Meals needed to grow one size tier increases with size (harder to grow bigger).
                            f1.foodConsumed += (f2.size + 1) // eating a bigger fish counts more
                            val growthThreshold = when (f1.size) {
                                0 -> 6   // tiny fish grow fast: eat 6 meals
                                1 -> 10  // small fish: eat 10 meals
                                2 -> 16  // medium fish: eat 16 meals
                                else -> Int.MAX_VALUE // size 3+ AI fish do not grow further
                            }
                            if (f1.foodConsumed >= growthThreshold && f1.size < 3) {
                                f1.size++
                                f1.foodConsumed = 0
                                f1.speed *= 0.92f // bigger = slightly slower
                            }
                            deadFishIndices.add(j)
                        }
                    }
                }
            }
        }
        if (deadFishIndices.isNotEmpty()) {
            var writeIdx = 0
            for (i in 0 until otherFish.size) {
                if (!deadFishIndices.contains(i)) {
                    if (writeIdx != i) {
                        otherFish[writeIdx] = otherFish[i]
                    }
                    writeIdx++
                }
            }
            while (otherFish.size > writeIdx) {
                otherFish.removeAt(otherFish.size - 1)
            }
        }

        // 4. Update AI Fish & Collision Logic
        val fIterator = otherFish.iterator()
        val playerRadius = getFishRadius(playerSize)
        val minBoundX = 50f.coerceAtMost(width / 2f)
        val maxBoundX = (width - 50f).coerceAtLeast(minBoundX)
        val maxSwimY = (height - 80f).coerceAtLeast(80f)

        while (fIterator.hasNext()) {
            val fish = fIterator.next()
            fish.swimCycle += 0.08f

            // Threat detection & sand burrowing state machine for bottom camouflage creatures
            val canBurrow = isBurrowableFish(fish) && fish.y > height - 150f
            if (canBurrow) {
                val dxP = playerX - fish.x
                val dyP = playerY - fish.y
                val distPSq = dxP * dxP + dyP * dyP
                val playerThreat = (playerSize > fish.size) && (distPSq < 240f * 240f) && (playerY > height - 200f)

                // Check if any larger AI predator is hunting nearby (zero-alloc loop)
                var aiThreat = false
                for (k in 0 until otherFish.size) {
                    val other = otherFish[k]
                    if (other !== fish && other.size > fish.size && other.y > height - 180f) {
                        val odx = other.x - fish.x
                        val ody = other.y - fish.y
                        if (odx * odx + ody * ody < 210f * 210f) {
                            aiThreat = true
                            break
                        }
                    }
                }

                if (playerThreat || aiThreat) {
                    if (!fish.isBuried) {
                        fish.isBuried = true
                        fish.burrowStartTime = now
                        spawnSandPuff(fish.x, fish.y, 10)
                    }
                } else {
                    // Safe! If buried for at least 2.2s and threat is far away, emerge!
                    if (fish.isBuried && (now - fish.burrowStartTime > 2200L) && (distPSq > 280f * 280f)) {
                        fish.isBuried = false
                        fish.unburrowTime = now
                        spawnSandPuff(fish.x, fish.y, 8)
                    }
                }

                // Smoothly update burrowProgress (0f: visible, 1f: hidden under sand)
                if (fish.isBuried) {
                    fish.burrowProgress = ((now - fish.burrowStartTime) / 400f).coerceIn(0f, 1f)
                } else if (fish.unburrowTime > 0L) {
                    fish.burrowProgress = (1f - (now - fish.unburrowTime) / 400f).coerceIn(0f, 1f)
                } else {
                    fish.burrowProgress = 0f
                }
            }

            // Species Custom Behaviors
            when (fish.behavior) {
                0 -> { // Straight swimming
                    val startledSpeedMult = if (fish.isStartled && now - fish.startleTime < 1500L) 2.2f else 1f
                    fish.x += (if (fish.facingRight) fish.speed else -fish.speed) * startledSpeedMult
                }
                1 -> { // Schooling group
                    val schoolYOffset = sin(fish.swimCycle.toDouble() + fish.groupOffset).toFloat() * 1.5f
                    fish.y = (fish.y + schoolYOffset).coerceIn(70f.coerceAtMost(maxSwimY), maxSwimY)
                    fish.x += if (fish.facingRight) fish.speed else -fish.speed
                }
                2 -> { // Seahorse Bobbing vertically
                    fish.y = (fish.y + sin(fish.swimCycle.toDouble()).toFloat() * 2f).coerceIn(70f.coerceAtMost(maxSwimY), maxSwimY)
                    fish.x += (if (fish.facingRight) fish.speed else -fish.speed) * 0.3f
                }
                3 -> { // Floor Crawl (Starfish, Hermit Crab)
                    if (fish.isStartled && now - fish.startleTime < 2000L) {
                        // Startled: Retracted in shell, does not move
                    } else {
                        fish.x += if (fish.facingRight) fish.speed else -fish.speed
                        if (fish.x < 50f) fish.facingRight = true
                        if (fish.x > width - 50f) fish.facingRight = false
                    }
                }
                4 -> { // Clam static (opens shell periodically)
                    val cycleIndex = (fish.swimCycle / 3f).toInt() % 3
                    fish.clamsOpen = (cycleIndex == 1) // Opens shell in middle of cycle
                }
                5 -> { // Squid / Giant Squid pulsing diagonally across the ocean
                    val pulse = sin(fish.swimCycle.toDouble()).toFloat()
                    if (pulse > 0f) {
                        fish.y = (fish.y - fish.speed * pulse).coerceAtLeast(80f)
                        if (fish.speciesIndex == 16 || fish.speciesIndex == 25) {
                            fish.x += (if (fish.facingRight) fish.speed * 1.5f else -fish.speed * 1.5f) * pulse
                        } else {
                            fish.x += (if (fish.facingRight) fish.speed else -fish.speed) * pulse
                        }
                    } else {
                        fish.y = (fish.y + fish.speed * 0.3f).coerceAtMost(maxSwimY) // slow sinking
                    }
                }
                6 -> { // Stingray gliding along sea bed
                    fish.x += if (fish.facingRight) fish.speed else -fish.speed
                    fish.y = (height - 100f + sin(fish.swimCycle.toDouble()).toFloat() * 12f).coerceAtLeast(80f)
                }
                7 -> { // Bursty Barracuda / Swordfish
                    val cycle = (fish.swimCycle % 8f)
                    val burstSpeed = if (cycle > 5f) fish.speed * 2.5f else fish.speed * 0.5f
                    fish.x += if (fish.facingRight) burstSpeed else -burstSpeed
                }
                8 -> { // Shrimp darting away from player
                    val dxP = playerX - fish.x
                    val dyP = playerY - fish.y
                    if (dxP * dxP + dyP * dyP < 220f * 220f) { // Dart backwards
                        fish.facingRight = dxP < 0f
                        fish.x += if (fish.facingRight) fish.speed * 2.5f else -fish.speed * 2.5f
                        fish.y = (fish.y + (if (dyP < 0f) fish.speed else -fish.speed) * 1.2f)
                            .coerceIn(70f.coerceAtMost(maxSwimY), maxSwimY)
                    } else {
                        fish.x += if (fish.facingRight) fish.speed * 0.3f else -fish.speed * 0.3f
                    }
                }
                9 -> { // Sea Turtle: Slow gentle straight swim
                    fish.x += if (fish.facingRight) fish.speed else -fish.speed
                    fish.y = (fish.y + sin(fish.swimCycle.toDouble() * 0.4).toFloat() * 0.8f).coerceIn(70f.coerceAtMost(maxSwimY), maxSwimY)
                }
                10 -> { // Sea Monster: Serpentine heavy bobbing
                    fish.x += if (fish.facingRight) fish.speed else -fish.speed
                    fish.y = (fish.y + sin(fish.swimCycle.toDouble() * 0.5).toFloat() * 3.5f).coerceIn(70f.coerceAtMost(maxSwimY), maxSwimY)
                }
                11 -> { // Electric Eel serpentine movement
                    fish.x += if (fish.facingRight) fish.speed else -fish.speed
                    fish.y = (fish.y + sin(fish.swimCycle.toDouble() * 0.8).toFloat() * 1.5f).coerceIn(70f.coerceAtMost(maxSwimY), maxSwimY)
                }
                12 -> { // Lobster crawling + aggression / tail flip flee
                    val dxP = playerX - fish.x
                    val dyP = playerY - fish.y
                    val distPSq = dxP * dxP + dyP * dyP

                    if (fish.size > playerSize && distPSq < 190f * 190f && playerY > height - 150f) {
                        // Large predatory lobster advances towards small player fish!
                        fish.facingRight = dxP > 0
                        fish.x += if (fish.facingRight) fish.speed * 2.2f else -fish.speed * 2.2f
                        fish.y = (height - 60f).coerceAtLeast(60f)
                    } else if (fish.isStartled && now - fish.startleTime < 1200L) {
                        // Dart backwards horizontally and rise slightly
                        fish.x += (if (fish.facingRight) -fish.speed else fish.speed) * 3.2f
                        fish.y = (fish.y - 4f).coerceAtLeast((height - 180f).coerceAtLeast(60f))
                    } else {
                        // Crawl on bottom
                        fish.y = (height - 60f).coerceAtLeast(60f)
                        fish.x += if (fish.facingRight) fish.speed else -fish.speed
                        if (fish.x < 50f) fish.facingRight = true
                        if (fish.x > width - 50f) fish.facingRight = false
                    }
                }
                13 -> { // Sea Snail slow crawl + shell retreat
                    if (fish.isStartled && now - fish.startleTime < 2500L) {
                        // Retreat inside shell, no movement
                    } else {
                        fish.y = (height - 55f).coerceAtLeast(60f)
                        fish.x += if (fish.facingRight) fish.speed else -fish.speed
                        if (fish.x < 50f) fish.facingRight = true
                        if (fish.x > width - 50f) fish.facingRight = false
                    }
                }
                14 -> { // Sea Slug slow crawl
                    if (fish.isStartled && now - fish.startleTime < 2500L) {
                        // Startled: contracts and crawls extremely slowly
                        fish.y = (height - 55f).coerceAtLeast(60f)
                        fish.x += (if (fish.facingRight) fish.speed else -fish.speed) * 0.2f
                    } else {
                        fish.y = (height - 55f + sin(fish.swimCycle.toDouble() * 0.4).toFloat() * 2f).coerceAtLeast(60f)
                        fish.x += if (fish.facingRight) fish.speed else -fish.speed
                        if (fish.x < 50f) fish.facingRight = true
                        if (fish.x > width - 50f) fish.facingRight = false
                    }
                }
                15 -> { // Giant Isopod crawling + roll ball
                    if (fish.isStartled && now - fish.startleTime < 2500L) {
                        // Rolled in a ball, stops moving
                    } else {
                        fish.y = (height - 60f).coerceAtLeast(60f)
                        fish.x += if (fish.facingRight) fish.speed else -fish.speed
                        if (fish.x < 50f) fish.facingRight = true
                        if (fish.x > width - 50f) fish.facingRight = false
                    }
                }
                16 -> { // Octopus crawling + jet flee
                    if (fish.isStartled && now - fish.startleTime < 2000L) {
                        // Jet pulsing away from threat
                        val pulse = sin(fish.swimCycle.toDouble() * 1.5).toFloat()
                        if (pulse > 0f) {
                            fish.y = (fish.y - fish.speed * 1.3f * pulse).coerceAtLeast(80f)
                            fish.x += (if (fish.facingRight) fish.speed * 1.2f else -fish.speed * 1.2f) * pulse
                        } else {
                            fish.y = (fish.y + fish.speed * 0.4f).coerceAtMost((height - 60f).coerceAtLeast(60f))
                        }
                    } else {
                        // Crawl on bottom
                        fish.y = (height - 60f).coerceAtLeast(60f)
                        fish.x += if (fish.facingRight) fish.speed else -fish.speed
                        if (fish.x < 50f) fish.facingRight = true
                        if (fish.x > width - 50f) fish.facingRight = false
                    }
                }
                17 -> { // Pufferfish / Blowfish: only defends (inflates) against BIGGER creatures
                    val dxP = playerX - fish.x
                    val dyP = playerY - fish.y
                    val dPSq = dxP * dxP + dyP * dyP
                    val isPlayerBiggerThreat = (playerSize > fish.size) && (dPSq < 220f * 220f)

                    // Check if any nearby AI fish is larger than this pufferfish
                    var isAIBiggerThreat = false
                    for (k in 0 until otherFish.size) {
                        val other = otherFish[k]
                        if (other !== fish && other.size > fish.size) {
                            val odx = other.x - fish.x
                            val ody = other.y - fish.y
                            if (odx * odx + ody * ody < 180f * 180f) {
                                isAIBiggerThreat = true
                                break
                            }
                        }
                    }

                    if (isPlayerBiggerThreat || isAIBiggerThreat) {
                        // Threat from bigger creature: Inflate defensively!
                        if (!fish.isStartled) {
                            fish.isStartled = true
                            fish.startleTime = now
                        }
                        // Don't run away: drift slowly
                        fish.y = (fish.y + sin(fish.swimCycle.toDouble() * 0.5).toFloat() * 0.2f).coerceIn(70f.coerceAtMost(maxSwimY), maxSwimY)
                    } else if (dPSq > 300f * 300f) {
                        // Safe: Deflate!
                        fish.isStartled = false
                        fish.y = (fish.y + sin(fish.swimCycle.toDouble() * 0.3).toFloat() * 0.4f).coerceIn(70f.coerceAtMost(maxSwimY), maxSwimY)
                        fish.x += if (fish.facingRight) fish.speed else -fish.speed
                    } else {
                        fish.x += if (fish.facingRight) fish.speed else -fish.speed
                    }
                }
                18 -> { // Sea Mantis (Stomatopod): Floor stalking + explosive raptorial strike
                    val dxP = playerX - fish.x
                    val dyP = playerY - fish.y
                    val distPSq = dxP * dxP + dyP * dyP

                    if (distPSq < 210f * 210f && playerY > height - 150f && !fish.isBuried) {
                        // Target is within strike range! Turn and lunge with speed
                        fish.facingRight = dxP > 0
                        val lungeSpeed = if (fish.size > playerSize) 6.8f * getDifficultySpeedMultiplier() else 4.2f
                        fish.x += if (fish.facingRight) lungeSpeed else -lungeSpeed
                        val minMantisY = (height - 120f).coerceAtLeast(40f)
                        val maxMantisY = (height - 45f).coerceAtLeast(minMantisY)
                        fish.y = (height - 60f + sin(fish.swimCycle.toDouble() * 3.0).toFloat() * 4f).coerceIn(minMantisY, maxMantisY)
                    } else if (!fish.isBuried) {
                        // Floor crawl
                        fish.y = (height - 58f).coerceAtLeast(60f)
                        fish.x += if (fish.facingRight) fish.speed else -fish.speed
                        if (fish.x < 50f) fish.facingRight = true
                        if (fish.x > width - 50f) fish.facingRight = false
                    }
                }
                19 -> { // Sand Flounder / Flatfish: Undulating floor glide + sand camouflage
                    if (!fish.isBuried) {
                        fish.y = (height - 58f + sin(fish.swimCycle.toDouble() * 0.6).toFloat() * 1.5f).coerceAtLeast(60f)
                        fish.x += if (fish.facingRight) fish.speed else -fish.speed
                        if (fish.x < 50f) fish.facingRight = true
                        if (fish.x > width - 50f) fish.facingRight = false
                    }
                }
            }

            // AI Vision & Reaction (Flee / Chase) - zero-alloc inline scan (no capturing local function)
            if (fish.behavior != 4 && fish.behavior != 5 && fish.behavior != 17 && (!fish.isBuried || fish.burrowProgress < 0.4f)) {
                val maxVisionDist = when (fish.size) {
                    0 -> 75f   // Tiny prey: nearsighted (75px)
                    1 -> 120f  // Small fish: 120px
                    2 -> 180f  // Medium predators: 180px
                    3 -> 260f  // Large hunters: 260px
                    else -> 360f // Apex giants: 360px far-reaching hawk vision
                }
                val maxVisionDepth = when (fish.size) {
                    0 -> 30f
                    1 -> 50f
                    2 -> 75f
                    3 -> 110f
                    else -> 150f
                }
                val behindVisionDist = maxVisionDist / 3.0f
                val maxVisionDistSq = maxVisionDist * maxVisionDist
                val behindVisionDistSq = behindVisionDist * behindVisionDist

                var threatOnLeft = false
                var threatOnRight = false
                var closestThreatLeftY = 0f
                var minThreatLeftDistSq = Float.MAX_VALUE
                var closestThreatRightY = 0f
                var minThreatRightDistSq = Float.MAX_VALUE
                var closestPreyX = 0f
                var closestPreyY = 0f
                var minPreyDistSq = Float.MAX_VALUE

                val startIdx = if (!gameOver && !gameWon) -1 else 0
                for (vIdx in startIdx until otherFish.size) {
                    val tx: Float
                    val ty: Float
                    val tSize: Int
                    if (vIdx == -1) {
                        tx = playerX
                        ty = playerY
                        tSize = playerSize
                    } else {
                        val other = otherFish[vIdx]
                        if (other === fish) continue
                        if (other.isBuried && other.burrowProgress > 0.4f) continue
                        tx = other.x
                        ty = other.y
                        tSize = other.size
                    }

                    val dx = tx - fish.x
                    val dy = ty - fish.y
                    val isAhead = if (fish.facingRight) dx >= -10f else dx <= 10f
                    val isInDepth = abs(dy) < maxVisionDepth
                    val effectiveMaxDistSq = if (isAhead || isInDepth) maxVisionDistSq else behindVisionDistSq
                    val distSq = dx * dx + dy * dy
                    if (distSq > effectiveMaxDistSq) continue

                    if (tSize > fish.size) {
                        if (dx < 0f) {
                            threatOnLeft = true
                            if (distSq < minThreatLeftDistSq) {
                                minThreatLeftDistSq = distSq
                                closestThreatLeftY = ty
                            }
                        } else if (dx > 0f) {
                            threatOnRight = true
                            if (distSq < minThreatRightDistSq) {
                                minThreatRightDistSq = distSq
                                closestThreatRightY = ty
                            }
                        }
                    } else if (isAhead && isInDepth && tSize < fish.size) {
                        if (distSq < minPreyDistSq) {
                            minPreyDistSq = distSq
                            closestPreyX = tx
                            closestPreyY = ty
                        }
                    }
                }

                val isFloorDweller = isBottomBehavior(fish.behavior)

                // React to Threat (Flee)
                if (threatOnLeft || threatOnRight) {
                    fish.isStartled = true
                    fish.startleTime = now

                    if (threatOnLeft && threatOnRight) {
                        if (!isFloorDweller) {
                            val avgThreatY = (closestThreatLeftY + closestThreatRightY) / 2f
                            if (avgThreatY > fish.y) {
                                fish.y = (fish.y - fish.speed * 1.5f).coerceAtLeast(80f)
                            } else {
                                fish.y = (fish.y + fish.speed * 1.5f).coerceAtMost(maxSwimY)
                            }
                        } else {
                            when (fish.behavior) {
                                12 -> { // Lobster: sudden vertical tail-flip jump to clear threats
                                    fish.y = (fish.y - fish.speed * 4.2f).coerceAtLeast((height - 220f).coerceAtLeast(60f))
                                }
                                16 -> { // Octopus: jet propulsion straight up to escape
                                    fish.y = (fish.y - fish.speed * 3.5f).coerceAtLeast((height - 260f).coerceAtLeast(60f))
                                }
                            }
                        }
                    } else if (threatOnLeft) {
                        fish.facingRight = true
                        if (fish.x < 65f) {
                            fish.facingRight = true
                        } else if (fish.x > width - 65f) {
                            fish.facingRight = false
                        }

                        if (!isFloorDweller) {
                            if (closestThreatLeftY < fish.y) {
                                fish.y = (fish.y + fish.speed * 0.6f).coerceAtMost(maxSwimY)
                            } else {
                                fish.y = (fish.y - fish.speed * 0.6f).coerceAtLeast(80f)
                            }
                        }
                        fish.x += if (fish.facingRight) fish.speed * 0.8f else -fish.speed * 0.8f
                    } else { // threatOnRight
                        fish.facingRight = false
                        if (fish.x < 65f) {
                            fish.facingRight = true
                        } else if (fish.x > width - 65f) {
                            fish.facingRight = false
                        }

                        if (!isFloorDweller) {
                            if (closestThreatRightY < fish.y) {
                                fish.y = (fish.y + fish.speed * 0.6f).coerceAtMost(maxSwimY)
                            } else {
                                fish.y = (fish.y - fish.speed * 0.6f).coerceAtLeast(80f)
                            }
                        }
                        fish.x += if (fish.facingRight) fish.speed * 0.8f else -fish.speed * 0.8f
                    }
                }
                // React to Prey (Chase) - only if not fleeing
                else if (minPreyDistSq != Float.MAX_VALUE) {
                    fish.facingRight = closestPreyX > fish.x

                    // Enforce boundary constraint to prevent edge jittering
                    if (fish.x < 65f) {
                        fish.facingRight = true
                    } else if (fish.x > width - 65f) {
                        fish.facingRight = false
                    }

                    val pursuitSpeedMult = when (fish.size) {
                        0 -> 0.2f
                        1 -> 0.35f
                        2 -> 0.5f
                        3 -> 0.65f
                        else -> 0.8f // Apex predators close in swiftly
                    }

                    if (!isFloorDweller) {
                        if (closestPreyY > fish.y) {
                            fish.y = (fish.y + fish.speed * pursuitSpeedMult).coerceAtMost(maxSwimY)
                        } else {
                            fish.y = (fish.y - fish.speed * pursuitSpeedMult).coerceAtLeast(80f)
                        }
                    }
                    fish.x += if (fish.facingRight) fish.speed * pursuitSpeedMult else -fish.speed * pursuitSpeedMult
                }
            }

            // Boundary cleanups (both horizontal and vertical so no fish ever leaks off-screen)
            if (!isBottomBehavior(fish.behavior)) {
                if ((fish.facingRight && fish.x > width + 250f) ||
                    (!fish.facingRight && fish.x < -250f) ||
                    fish.y < -250f ||
                    fish.y > height + 250f
                ) {
                    fIterator.remove()
                    continue
                }
            }

            // Collision check
            if (gameOver || gameWon) continue
            if (fish.isBuried && fish.burrowProgress > 0.4f) {
                // Creature is safely concealed under bottom sand!
                continue
            }

            val dx = fish.x - playerX
            val dy = fish.y - playerY
            var aiRadius = getFishRadius(fish.size)
            if (fish.speciesIndex == 33 && fish.isStartled) {
                aiRadius *= 1.7f
            }
            val hitThresh = playerRadius + aiRadius - 12f

            if (hitThresh > 0f && (dx * dx + dy * dy) < hitThresh * hitThresh) {
                if (fish.speciesIndex == 33) { // Pufferfish / Blowfish
                    if (playerSize > fish.size) {
                        if (fish.isStartled) {
                            // Inflated pufferfish defends against bigger player: hurts player's mouth!
                            if (now >= playerShieldUntil) {
                                lives--
                                stageEatenCount = 0 // Reset level food progress — player was hurt by puffer spikes!
                                deathReason = deathPufferfishStr
                                deathReasonDisplayUntil = now + 1800L
                                playerShieldUntil = now + 4000L // 4 seconds invulnerable shield
                                SoundManager.playError()

                                if (lives <= 0) {
                                    triggerGameOver(now)
                                    break
                                }
                            }
                            // Bounce player away (safely clamped within ocean bounds)
                            playerX = (playerX + if (playerFacingRight) -65f else 65f).coerceIn(minBoundX, maxBoundX)
                            continue
                        }
                        // If not startled, player can eat pufferfish (falls through to eating loop below)!
                    }
                }

                if (fish.speciesIndex == 27) { // Electric Eel
                    if (fish.size > playerSize) {
                        // Electric Eel is larger than player fish! Shocks & eats player!
                        if (now >= playerShieldUntil) {
                            lives--
                            stageEatenCount = 0 // Reset level food progress — player was eaten by eel!
                            playerStunUntil = now + 2500L
                            deathReason = context.getString(R.string.frenzy_death_eaten, getSpeciesName(27).uppercase())
                            deathReasonDisplayUntil = now + 1800L
                            lastIndicatorTriggerTime = now
                            playerShieldUntil = now + 4000L
                            SoundManager.playError()
                            spawnBiteBubbles(playerX, playerY)

                            // High-voltage electric shock particles
                            repeat(16) {
                                val vx = Random.nextFloat() * 14f - 7f
                                val vy = Random.nextFloat() * 14f - 7f
                                val sparkColor = if (Random.nextBoolean()) COLOR_CYAN else COLOR_SPARK_YELLOW
                                addMineParticle(playerX, playerY, vx, vy, Random.nextFloat() * 6f + 3f, sparkColor, 255)
                            }

                            if (lives <= 0) {
                                triggerGameOver(now)
                                break
                            } else {
                                playerX = width / 2f
                                playerY = height / 2f
                            }
                        }
                        continue
                    } else if (fish.size == playerSize) {
                        // Equal size: Shock & stun player, bounce eel away
                        if (now >= playerShieldUntil) {
                            playerStunUntil = now + 2500L
                            SoundManager.playError()
                            deathReason = deathEelStr
                            deathReasonDisplayUntil = now + 1800L
                        }
                        fish.facingRight = !fish.facingRight
                        fish.x += if (fish.facingRight) 70f else -70f
                        continue
                    }
                    // If playerSize > fish.size, fall through to main eating loop below so player can eat the Eel!
                }

                if (fish.speciesIndex == 15 && playerSize < 3) { // Lionfish (Poison touch)
                    if (now >= playerShieldUntil) {
                        playerStunUntil = now + 1500L // Stunned/poisoned for 1.5s
                        SoundManager.playError()
                        deathReason = deathLionfishStr
                        deathReasonDisplayUntil = now + 1500L
                    }
                    // bounce away
                    fish.facingRight = !fish.facingRight
                    fish.x += if (fish.facingRight) 50f else -50f
                    continue
                }

                // Lobster (28) and Sea Mantis (34) Predation / Attack Check
                if (fish.speciesIndex == 28 || fish.speciesIndex == 34) {
                    if (fish.size > playerSize) {
                        // Monster Lobster or Sea Mantis is larger than player fish! Attacks / eats player!
                        if (now >= playerShieldUntil) {
                            lives--
                            stageEatenCount = 0 // Reset level food progress — player was eaten!
                            deathReason = context.getString(R.string.frenzy_death_eaten, getSpeciesName(fish.speciesIndex).uppercase())
                            deathReasonDisplayUntil = now + 1800L
                            lastIndicatorTriggerTime = now
                            playerShieldUntil = now + 4000L // 4 seconds invulnerable shield
                            playerStunUntil = 0L
                            SoundManager.playError()
                            spawnBiteBubbles(playerX, playerY)

                            // Blood / impact particles
                            repeat(14) {
                                val vx = Random.nextFloat() * 10f - 5f
                                val vy = Random.nextFloat() * 10f - 5f
                                addMineParticle(playerX, playerY, vx, vy, Random.nextFloat() * 5f + 3f, COLOR_CRIMSON_RED, 255)
                            }

                            if (lives <= 0) {
                                triggerGameOver(now)
                                break
                            } else {
                                playerX = width / 2f
                                playerY = height / 2f
                            }
                        }
                        continue
                    }
                }

                // MOUTH EATING DIRECTION CONSTRAINT
                // Hunter can only eat if target is in front of its mouth direction
                val playerCanEat = if (playerFacingRight) dx > -12f else dx < 12f
                val aiCanEat = if (fish.facingRight) dx < 12f else dx > -12f

                if (playerSize > fish.size) {
                    if (playerCanEat) {
                        if (fish.speciesIndex == 27) { // Electric Eel eaten by bigger player!
                            score += 350
                            SoundManager.playScore()
                            playerIsEating = true
                            playerEatStartTime = now
                            spawnBiteBubbles(fish.x, fish.y)
                            // Electric shock sparks burst on eel consumed
                            repeat(16) {
                                val vx = Random.nextFloat() * 12f - 6f
                                val vy = Random.nextFloat() * 12f - 6f
                                val sparkColor = if (Random.nextBoolean()) COLOR_CYAN else COLOR_SPARK_YELLOW
                                addMineParticle(fish.x, fish.y, vx, vy, Random.nextFloat() * 5f + 3f, sparkColor, 255)
                            }
                            fIterator.remove()
                            addFoodProgress(1, now)
                            if (gameWon) break
                            continue
                        }

                        if (fish.speciesIndex == 32) { // Golden Rainbow Fish eaten!
                            score += 200
                            playerShieldUntil = max(playerShieldUntil, now + 5000L) // 5 seconds invulnerable shield
                            SoundManager.playSuccess()
                            repeat(15) {
                                val vx = Random.nextFloat() * 12f - 6f
                                val vy = Random.nextFloat() * 12f - 6f
                                addMineParticle(fish.x, fish.y, vx, vy, Random.nextFloat() * 6f + 4f, COLOR_PURE_GOLD, 255)
                            }
                            fIterator.remove()
                            continue
                        }

                        // Player eats AI
                        if (fish.speciesIndex == 8 && !fish.clamsOpen) { // Clam is index 8
                            // Clam is closed, cannot eat! Bounces off
                            if (now - lastWarningTime > 1500L) {
                                deathReason = deathClamStr
                                deathReasonDisplayUntil = now + 1200L
                                lastWarningTime = now
                                SoundManager.playError()
                            }
                            continue
                        }

                        playerIsEating = true
                        playerEatStartTime = now
                        spawnBiteBubbles(fish.x, fish.y)
                        score += (fish.size + 1) * 10
                        SoundManager.playScore()
                        fIterator.remove()
                        addFoodProgress(1, now)
                        if (gameWon) break
                        continue
                    }
                } else {
                    // Apex Predator Tail Biting Mechanic:
                    // When player is behind a larger apex predator's tail (dx > 15 if facingRight, dx < -15 if facingLeft)
                    val isApex = (fish.size >= 4)
                    val isPlayerBehindApex = if (fish.facingRight) dx > 15f else dx < -15f

                    if (isApex && isPlayerBehindApex && playerCanEat && playerSize < fish.size) {
                        // Player bites apex tail!
                        score += 30
                        playerIsEating = true
                        playerEatStartTime = now
                        spawnBiteBubbles(fish.x, fish.y)
                        SoundManager.playSuccess()

                        // Startle predator and dart it away from player (not into player!)
                        fish.isStartled = true
                        fish.startleTime = now
                        fish.x += if (dx >= 0f) 65f else -65f
                        addFoodProgress(1, now)
                        if (gameWon) break
                        continue
                    }
                    if (fish.size > playerSize) {
                        if (playerCanEat) {
                            if (now - lastWarningTime > 1500L) {
                                deathReason = context.getString(R.string.frenzy_death_too_large, getSpeciesName(fish.speciesIndex).uppercase())
                                deathReasonDisplayUntil = now + 1200L
                                lastWarningTime = now
                                SoundManager.playError()
                            }
                        }
                    }

                    if (fish.size > playerSize && aiCanEat) {
                        if (now < playerShieldUntil) {
                            continue // Immune while shielded!
                        }
                        // AI eats Player
                        lives--
                        stageEatenCount = 0 // Reset level food progress — player was eaten!
                        deathReason = context.getString(R.string.frenzy_death_eaten, getSpeciesName(fish.speciesIndex).uppercase())
                        deathReasonDisplayUntil = now + 1800L
                        lastIndicatorTriggerTime = now
                        playerShieldUntil = now + 4000L // 4 seconds shield after respawn
                        playerStunUntil = 0L // Clear stun
                        SoundManager.playError()
                        playerX = width / 2f
                        playerY = height / 2f
                        fIterator.remove()

                        if (lives <= 0) {
                            triggerGameOver(now)
                            break
                        }
                        continue
                    }
                }
            }
        }

        // Trigger Mine Warning (only from Stage 2/Angelfish size onwards, scaled by difficulty)
        if (!gameOver && !gameWon && !gamePaused &&
            playerSize >= 2 &&
            now - lastMineSpawnTime > getMineSpawnIntervalMs() &&
            (mines.size + mineWarnings.size) < getMaxActiveMines()
        ) {
            val minMineX = 100f.coerceAtMost(width / 2f)
            mineWarnings.add(
                MineWarning(
                    x = Random.nextFloat() * (width - 200f).coerceAtLeast(1f) + minMineX,
                    startTime = now
                )
            )
            lastMineSpawnTime = now
        }

        // Update Warnings to spawn Mines
        val wIterator = mineWarnings.iterator()
        while (wIterator.hasNext()) {
            val w = wIterator.next()
            if (now - w.startTime >= w.duration) {
                mines.add(
                    Mine(
                        x = w.x,
                        y = -50f,
                        targetY = (height - 120f - Random.nextFloat() * 100f).coerceAtLeast(80f),
                        radius = 26f,
                        speedY = Random.nextFloat() * 3f + 4f,
                        isDropping = true,
                        swimCycle = Random.nextFloat() * 10f
                    )
                )
                wIterator.remove()
            }
        }

        // Update Mines (dropping & collisions)
        val mIterator = mines.iterator()
        while (mIterator.hasNext()) {
            val m = mIterator.next()
            m.swimCycle += 0.04f

            if (m.isDropping) {
                m.y += m.speedY
                if (m.y >= m.targetY) {
                    m.y = m.targetY
                    m.isDropping = false
                }
            }

            // Collision check with player
            if (!gameOver && !gameWon) {
                val dx = m.x - playerX
                val dy = m.y - playerY
                val hitR = m.radius * 1.3f + getFishRadius(playerSize) + 5f
                if (dx * dx + dy * dy < hitR * hitR) {
                    triggerMineExplosion(m.x, m.y, now = now)
                    mIterator.remove()
                    if (gameOver || gameWon) break
                    continue
                }
            }

            // Collision check with AI fish
            var hitFish: AIFish? = null
            for (k in 0 until otherFish.size) {
                val f = otherFish[k]
                if (f.speciesIndex == 27) continue // eels are immune to mines (for clean gameplay)
                val fdx = m.x - f.x
                val fdy = m.y - f.y
                val fHitR = m.radius * 1.3f + getFishRadius(f.size) + 5f
                if (fdx * fdx + fdy * fdy < fHitR * fHitR) {
                    hitFish = f
                    break
                }
            }
            if (hitFish != null) {
                triggerMineExplosion(m.x, m.y, directHitFish = hitFish, now = now)
                mIterator.remove()
                if (gameOver || gameWon) break
                continue
            }
        }

        // Update explosions
        val expIterator = mineExplosions.iterator()
        while (expIterator.hasNext()) {
            val exp = expIterator.next()
            exp.radius += 8f
            exp.alpha -= 12
            if (exp.alpha <= 0 || exp.radius >= exp.maxRadius) {
                expIterator.remove()
            }
        }

        // Update particles
        val pIterator = mineParticles.iterator()
        while (pIterator.hasNext()) {
            val p = pIterator.next()
            p.x += p.vx
            p.y += p.vy
            p.vy += 0.15f // gravity
            p.alpha -= 10
            if (p.alpha <= 0) {
                pIterator.remove()
            }
        }

        // Update Floating Meat particles from mine explosions
        val meatIterator = floatingMeats.iterator()
        val meatMaxX = (width - 20f).coerceAtLeast(20f)
        val meatMinX = 20f.coerceAtMost(meatMaxX)
        while (meatIterator.hasNext()) {
            val meat = meatIterator.next()
            meat.vx *= 0.94f
            meat.vy *= 0.94f
            meat.bobPhase += 0.05f
            meat.x += meat.vx + sin(meat.bobPhase.toDouble()).toFloat() * 0.5f
            meat.y += meat.vy - 0.35f // gentle upward float
            meat.rotation += meat.rotSpeed

            meat.x = meat.x.coerceIn(meatMinX, meatMaxX)
            if (meat.y < 70f) {
                meat.y = 70f
                meat.vy = 0.2f
            }

            // Expire after duration (14 seconds)
            if (now - meat.spawnTime > meat.duration) {
                meatIterator.remove()
                continue
            }

            // 1. Check Player Eating Meat
            if (!gameOver && !gameWon) {
                val pdx = meat.x - playerX
                val pdy = meat.y - playerY
                val pHitR = getFishRadius(playerSize) + meat.radius
                if (pdx * pdx + pdy * pdy < pHitR * pHitR) {
                    playerIsEating = true
                    playerEatStartTime = now
                    spawnBiteBubbles(meat.x, meat.y)
                    score += meat.points
                    SoundManager.playScore()
                    meatIterator.remove()
                    addFoodProgress(meat.foodProgress, now)
                    continue
                }
            }

            // 2. Check AI Fish Eating Meat
            var eatenByAI = false
            for (k in 0 until otherFish.size) {
                val ai = otherFish[k]
                if (ai.behavior == 4 || (ai.isBuried && ai.burrowProgress > 0.4f)) continue
                val adx = meat.x - ai.x
                val ady = meat.y - ai.y
                val aHitR = getFishRadius(ai.size) + meat.radius
                if (adx * adx + ady * ady < aHitR * aHitR) {
                    eatenByAI = true
                    ai.isEating = true
                    ai.eatStartTime = now
                    spawnBiteBubbles(ai.x, ai.y)
                    // AI growth: eating floating meat contributes to growth
                    ai.foodConsumed += 1
                    val growthThreshold = when (ai.size) {
                        0 -> 6
                        1 -> 10
                        2 -> 16
                        else -> Int.MAX_VALUE
                    }
                    if (ai.foodConsumed >= growthThreshold && ai.size < 3) {
                        ai.size++
                        ai.foodConsumed = 0
                        ai.speed *= 0.92f
                    }
                    break
                }
            }
            if (eatenByAI) {
                meatIterator.remove()
                continue
            }
        }
    }

    private fun triggerMineExplosion(ex: Float, ey: Float, directHitFish: AIFish? = null, now: Long = SystemClock.uptimeMillis()) {
        SoundManager.playError()
        if (mineExplosions.size < MAX_MINE_EXPLOSIONS) {
            mineExplosions.add(MineExplosion(ex, ey, 10f, 170f, 255))
        }

        // Spawn explosion particles (capped)
        repeat(35) {
            val angle = Random.nextFloat() * 2f * Math.PI.toFloat()
            val speed = Random.nextFloat() * 9f + 4f
            addMineParticle(
                x = ex,
                y = ey,
                vx = cos(angle.toDouble()).toFloat() * speed,
                vy = sin(angle.toDouble()).toFloat() * speed,
                size = Random.nextFloat() * 8f + 4f,
                color = when (Random.nextInt(3)) {
                    0 -> COLOR_FIRE_RED   // Fire Red
                    1 -> COLOR_AMBER_GOLD // Yellow
                    else -> COLOR_SMOKE_GREY // Smoke Grey
                },
                alpha = 255
            )
        }

        // Check player damage
        val dx = playerX - ex
        val dy = playerY - ey
        if (!gameOver && !gameWon && (dx * dx + dy * dy) < (160f * 160f) && now >= playerShieldUntil) {
            lives--
            deathReason = deathMineStr
            deathReasonDisplayUntil = now + 1800L
            lastIndicatorTriggerTime = now
            playerShieldUntil = now + 4000L // 4 seconds shield
            playerStunUntil = 0L
            if (lives <= 0) {
                triggerGameOver(now)
            } else {
                playerX = width / 2f
                playerY = height / 2f
            }
        }

        // Check AI damage & spawn fresh floating meat chunks (zero intermediate set/list allocation)
        val blastRadiusSq = 170f * 170f
        val fishIter = otherFish.iterator()
        while (fishIter.hasNext()) {
            val fish = fishIter.next()
            val fdx = fish.x - ex
            val fdy = fish.y - ey
            if (fish !== directHitFish && (fdx * fdx + fdy * fdy) >= blastRadiusSq) {
                continue
            }

            val isSlowFloorCreature = isSlowFloorSpecies(fish.speciesIndex)
            val meatCount = when {
                isSlowFloorCreature -> 3 + Random.nextInt(2) // 3-4 chunks
                fish.size >= 3 -> 6 + Random.nextInt(3) // 6-8 chunks for huge apex predators
                fish.size == 2 -> 4 + Random.nextInt(2) // 4-5 chunks for big fish
                fish.size == 1 -> 3 + Random.nextInt(2) // 3-4 chunks for medium fish
                else -> 2 // 2 chunks for small fish
            }

            // Rule: Mine-killed fish produce food = 30% of eating the fish directly.
            val mineFoodTotal = ((fish.size + 1) * 0.30f).roundToInt().coerceAtLeast(0)
            var foodProgressAssigned = 0

            repeat(meatCount) {
                val angle = Random.nextFloat() * 2f * Math.PI.toFloat()
                val speed = Random.nextFloat() * 4.5f + 2f
                val meatColor = when (Random.nextInt(4)) {
                    0 -> COLOR_SALMON_RED   // Fresh Salmon Red
                    1 -> COLOR_TENDER_PINK  // Tender Pink
                    2 -> COLOR_CORAL_ORANGE // Coral Orange
                    else -> COLOR_TENDER_FLESH // Tender Flesh
                }
                val meatRad = when {
                    isSlowFloorCreature -> Random.nextFloat() * 3f + 8f // 8-11px
                    fish.size in 3..4 -> Random.nextFloat() * 5f + 14f // 14-19px
                    fish.size == 2 -> Random.nextFloat() * 4f + 11f // 11-15px
                    else -> Random.nextFloat() * 3f + 8f // 8-11px
                }
                val meatPts = (fish.size + 1) * 25
                val chunkFoodProgress = if (foodProgressAssigned < mineFoodTotal) {
                    foodProgressAssigned++
                    1
                } else 0
                if (floatingMeats.size >= MAX_FLOATING_MEATS) {
                    floatingMeats.removeAt(0)
                }
                floatingMeats.add(
                    FloatingMeat(
                        x = fish.x + (Random.nextFloat() - 0.5f) * 24f,
                        y = fish.y + (Random.nextFloat() - 0.5f) * 24f,
                        vx = cos(angle.toDouble()).toFloat() * speed,
                        vy = sin(angle.toDouble()).toFloat() * speed - 2.0f,
                        radius = meatRad,
                        spawnTime = now,
                        color = meatColor,
                        points = meatPts,
                        foodProgress = chunkFoodProgress
                    )
                )
            }
            fishIter.remove()
        }
    }

    private fun getFishRadius(size: Int): Float {
        return when(size) {
            0 -> 14f  // Tiny prey
            1 -> 22f  // Level 1: Guppy
            2 -> 30f  // Level 2: Blue Tang
            3 -> 40f  // Level 3: Royal Angelfish
            4 -> 52f  // Level 4: Lionfish
            5 -> 65f  // Level 5: Barracuda
            6 -> 78f  // Level 6: Dolphin (78px - smaller than Great White Shark)
            7 -> 96f  // Level 7: Great White Shark (96px - bigger than Dolphin)
            else -> 118f // Level 8: Apex Orca (118px - king of ocean predators)
        }
    }

    private fun drawNormalizedRect(canvas: Canvas, x1: Float, top: Float, x2: Float, bottom: Float) {
        canvas.drawRect(min(x1, x2), top, max(x1, x2), bottom, paint)
    }

    private fun setNormalizedRectF(rect: RectF, x1: Float, top: Float, x2: Float, bottom: Float) {
        rect.set(min(x1, x2), top, max(x1, x2), bottom)
    }

    override fun onDraw(canvas: Canvas) {
        if (!isInitialized || width <= 0 || height <= 0) return
        val now = SystemClock.uptimeMillis()

        // 1. Draw Ocean Background
        drawOceanBackground(canvas)

        // Draw Bubbles
        paint.reset()
        paint.isAntiAlias = true
        paint.color = COLOR_BUBBLE_STROKE
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2.5f
        for (i in 0 until bubbles.size) {
            val b = bubbles[i]
            canvas.drawCircle(b.x, b.y, b.radius, paint)
        }

        // 2. Draw Sea Bottom Background & Kelp
        drawSeaBed(canvas, now)

        // Draw Sand Dust Puff Particles
        if (sandParticles.isNotEmpty()) {
            paint.reset()
            paint.isAntiAlias = true
            paint.style = Paint.Style.FILL
            for (i in 0 until sandParticles.size) {
                val sp = sandParticles[i]
                paint.color = sp.color
                paint.alpha = sp.alpha.coerceIn(0, 255)
                canvas.drawCircle(sp.x, sp.y, sp.size, paint)
            }
        }

        // 3. Draw AI Fish
        val flashPhase = ((now / 100L) % 2L == 0L)
        val isEelSurgingGlobal = ((now / 100L) % 24L).toInt() >= 17
        val eelPulseSin = sin(now / 120.0).toFloat()
        val eelWaveSin = sin(now / 80.0).toFloat()
        val goldRingSin = sin(now / 100.0).toFloat()

        paint.reset()
        paint.isAntiAlias = true
        paint.style = Paint.Style.FILL
        for (i in 0 until otherFish.size) {
            val fish = otherFish[i]
            val isFlashing = fish.isStartled && (now - fish.startleTime < 800L) && flashPhase

            // Draw special indicator aura BEFORE drawing the species itself
            if (fish.speciesIndex == 27) { // Electric Eel (Multi-layered plasma energy field & high-voltage surge aura)
                val r = getFishRadius(fish.size)
                paint.reset()
                paint.isAntiAlias = true
                paint.style = Paint.Style.STROKE

                // Pulsing outer ionization aura
                paint.strokeWidth = if (isEelSurgingGlobal) 4.5f else 2.5f
                paint.color = if (isEelSurgingGlobal) COLOR_CYAN else COLOR_EEL_AURA_YELLOW
                paint.alpha = if (isEelSurgingGlobal) 220 else (140 + (50 * eelPulseSin).toInt()).coerceIn(60, 240)
                canvas.drawCircle(fish.x, fish.y, r + 18f + 5f * eelWaveSin, paint)

                if (isEelSurgingGlobal) {
                    paint.color = Color.WHITE
                    paint.strokeWidth = 2f
                    canvas.drawCircle(fish.x, fish.y, r + 24f, paint)
                }
            } else if (fish.speciesIndex == 15) { // Lionfish (Purple toxic bubble aura)
                paint.reset()
                paint.isAntiAlias = true
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 2.5f
                paint.color = COLOR_PURPLE_GLOW // Toxic purple glow
                val r = getFishRadius(fish.size)
                canvas.drawCircle(fish.x, fish.y, r + 12f, paint)
            } else if (fish.speciesIndex == 32) { // Golden Reward Fish (Bright golden glow ring)
                paint.reset()
                paint.isAntiAlias = true
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 4f
                paint.color = COLOR_PURE_GOLD // Gold ring
                val r = getFishRadius(fish.size)
                canvas.drawCircle(fish.x, fish.y, r + 8f + 3f * goldRingSin, paint)
            }

            drawSpecies(canvas, fish, isFlashing, now)
        }

        // 4. Draw Natural Player Locator Ripple and Bubbles (Fades away after 3 seconds)
        val indicatorElapsed = now - lastIndicatorTriggerTime
        if (indicatorElapsed in 0L until 3000L) {
            val progress = indicatorElapsed / 3000f // 0f to 1f
            // Soft glowing cyan ripple ring
            paint.reset()
            paint.isAntiAlias = true
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 4f * (1f - progress)
            paint.color = COLOR_RIPPLE_CYAN // Soft cyan water glow
            paint.alpha = (160 * (1f - progress)).toInt().coerceIn(0, 255)

            val radius = getFishRadius(playerSize) + 15f + progress * 60f
            canvas.drawCircle(playerX, playerY, radius, paint)

            // Orbiting rising bubbles
            paint.style = Paint.Style.FILL
            paint.color = Color.WHITE
            paint.alpha = (180 * (1f - progress)).toInt().coerceIn(0, 255)
            val bubbleRadius = 5f * (1f - progress)
            for (i in 0 until 8) {
                val angle = Math.toRadians((i * 45 + progress * 180f).toDouble())
                val bx = playerX + radius * cos(angle).toFloat()
                val by = playerY + radius * sin(angle).toFloat() - progress * 30f // float up
                canvas.drawCircle(bx, by, bubbleRadius, paint)
            }
        }

        // Draw Mine Warnings
        for (i in 0 until mineWarnings.size) {
            val w = mineWarnings[i]
            val warnElapsed = (now - w.startTime).coerceAtLeast(0L)
            val flash = (warnElapsed / 150L) % 2L == 0L

            // Draw vertical laser guide line
            paint.reset()
            paint.isAntiAlias = true
            paint.color = if (flash) COLOR_WARNING_LINE_BRIGHT else COLOR_WARNING_LINE_DIM
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 3f
            paint.pathEffect = warningDashEffect
            canvas.drawLine(w.x, 0f, w.x, height.toFloat(), paint)
            paint.pathEffect = null

            // Draw flashing warning sign at the top
            if (flash) {
                paint.style = Paint.Style.FILL
                paint.color = COLOR_WARNING_RED

                // Draw warning triangle
                val triSize = 25f
                val triY = 60f
                val tri = drawPath.apply {
                    reset()
                    moveTo(w.x, triY - triSize)
                    lineTo(w.x - triSize, triY + triSize)
                    lineTo(w.x + triSize, triY + triSize)
                    close()
                }
                canvas.drawPath(tri, paint)

                // Exclamation mark
                paint.color = Color.WHITE
                paint.textSize = 32f
                paint.textAlign = Paint.Align.CENTER
                paint.typeface = Typeface.DEFAULT_BOLD
                canvas.drawText("!", w.x, triY + triSize - 6f, paint)

                // Text label
                paint.color = COLOR_WARNING_RED
                paint.textSize = 18f
                canvas.drawText("WARNING", w.x, triY + triSize + 22f, paint)
            }
        }

        // Draw Undersea Mines
        val mineLightOn = (now / 250L) % 2L == 0L
        for (i in 0 until mines.size) {
            val m = mines[i]
            paint.reset()
            paint.isAntiAlias = true
            paint.color = COLOR_SLATE_DARK // Dark steel metal
            paint.style = Paint.Style.FILL
            canvas.drawCircle(m.x, m.y, m.radius, paint)

            // Spikes (cross lines)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 6f
            canvas.drawLine(m.x - m.radius * 1.3f, m.y, m.x + m.radius * 1.3f, m.y, paint)
            canvas.drawLine(m.x, m.y - m.radius * 1.3f, m.x, m.y + m.radius * 1.3f, paint)
            canvas.drawLine(m.x - m.radius * 0.9f, m.y - m.radius * 0.9f, m.x + m.radius * 0.9f, m.y + m.radius * 0.9f, paint)
            canvas.drawLine(m.x - m.radius * 0.9f, m.y + m.radius * 0.9f, m.x + m.radius * 0.9f, m.y - m.radius * 0.9f, paint)

            // Re-draw central core ball
            paint.style = Paint.Style.FILL
            paint.color = COLOR_SLATE_DARK
            canvas.drawCircle(m.x, m.y, m.radius * 0.9f, paint)

            // Flashing core red light
            if (mineLightOn) {
                paint.color = Color.RED
                canvas.drawCircle(m.x, m.y, 6f, paint)
            }
        }

        // 5. Draw Player Fish
        paint.style = Paint.Style.FILL
        val playerColor = when (playerSize) {
            1 -> COLOR_CLOWN_ORANGE   // Orange Guppy
            2 -> COLOR_LIGHT_BLUE     // Blue Tang
            3 -> COLOR_GOLD_YELLOW    // Yellow Angelfish
            4 -> COLOR_LIONFISH_CREAM // Lionfish
            5 -> COLOR_BLUE_GREY      // Barracuda
            6 -> COLOR_DOLPHIN_CYAN   // Dolphin Cyan
            7 -> COLOR_SLATE_DARK     // Great White Shark Slate
            else -> COLOR_DARK_CHARCOAL // Orca Black
        }

        // Blink player if stunned
        val isStunned = now < playerStunUntil
        val shouldDrawPlayer = !isStunned || ((now / 150L) % 2L == 0L)
        if (shouldDrawPlayer) {
            drawPlayerFishSprite(canvas, playerX, playerY, playerSize, playerColor, playerFacingRight, now)
        }

        // Draw Player bubble shield
        if (now < playerShieldUntil) {
            paint.reset()
            paint.isAntiAlias = true
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 4f + 2f * sin(now / 100.0).toFloat()
            paint.color = COLOR_CYAN // Light cyan shield glow
            paint.alpha = (130 + (40 * sin(now / 150.0).toFloat()).toInt().coerceIn(-40, 40)).coerceIn(0, 255)
            canvas.drawCircle(playerX, playerY, getFishRadius(playerSize) + 20f, paint)
        }

        // Draw player electric stun crackles
        if (isStunned && flashPhase) {
            paint.reset()
            paint.isAntiAlias = true
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 3.5f
            paint.color = COLOR_CYAN // Cyan lightning sparks
            val pr = getFishRadius(playerSize)
            // Draw cross lightning crackles around player
            canvas.drawLine(playerX - pr * 1.3f, playerY - pr * 1.3f, playerX + pr * 1.3f, playerY + pr * 1.3f, paint)
            canvas.drawLine(playerX - pr * 1.3f, playerY + pr * 1.3f, playerX + pr * 1.3f, playerY - pr * 1.3f, paint)
        }

        // Draw mine explosions
        for (i in 0 until mineExplosions.size) {
            val exp = mineExplosions[i]
            paint.reset()
            paint.isAntiAlias = true
            paint.style = Paint.Style.FILL
            paint.color = COLOR_GOLD_YELLOW // Yellow core flash
            paint.alpha = (exp.alpha / 2).coerceIn(0, 255)
            canvas.drawCircle(exp.x, exp.y, exp.radius * 0.7f, paint)

            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 12f
            paint.color = COLOR_FIRE_RED // Red border ring
            paint.alpha = exp.alpha.coerceIn(0, 255)
            canvas.drawCircle(exp.x, exp.y, exp.radius, paint)
        }

        // Draw mine explosion particles
        if (mineParticles.isNotEmpty()) {
            paint.reset()
            paint.isAntiAlias = true
            paint.style = Paint.Style.FILL
            for (i in 0 until mineParticles.size) {
                val p = mineParticles[i]
                paint.color = p.color
                paint.alpha = p.alpha.coerceIn(0, 255)
                canvas.drawCircle(p.x, p.y, p.size, paint)
            }
        }

        // Draw Floating Fresh Meat chunks from mine explosions
        for (i in 0 until floatingMeats.size) {
            val m = floatingMeats[i]
            val meatElapsed = (now - m.spawnTime).coerceAtLeast(0L)
            val remaining = (m.duration - meatElapsed).coerceAtLeast(0L)
            val alpha = if (remaining < 2500L) {
                if ((remaining / 150L) % 2L == 0L) 90 else 255
            } else 255

            val meatSave = canvas.save()
            try {
                canvas.translate(m.x, m.y)
                canvas.rotate(m.rotation)

                paint.reset()
                paint.isAntiAlias = true

                // 1. Soft glowing aura
                paint.style = Paint.Style.FILL
                paint.color = COLOR_MEAT_AURA
                paint.alpha = (alpha * 0.35f).toInt().coerceIn(0, 255)
                canvas.drawCircle(0f, 0f, m.radius * 1.35f, paint)

                // 2. Fresh Meat piece body (curved organic steak / fillet shape)
                paint.color = m.color
                paint.alpha = alpha
                drawRectF.set(-m.radius, -m.radius * 0.75f, m.radius, m.radius * 0.75f)
                canvas.drawRoundRect(drawRectF, m.radius * 0.45f, m.radius * 0.45f, paint)

                // 3. Marbled fat/meat lines for realistic texture
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 2.5f
                paint.color = Color.WHITE
                paint.alpha = (alpha * 0.55f).toInt().coerceIn(0, 255)
                canvas.drawLine(-m.radius * 0.6f, -m.radius * 0.4f, -m.radius * 0.2f, m.radius * 0.4f, paint)
                canvas.drawLine(0f, -m.radius * 0.4f, m.radius * 0.4f, m.radius * 0.4f, paint)

                // 4. Specular highlight
                paint.style = Paint.Style.FILL
                paint.color = Color.WHITE
                paint.alpha = (alpha * 0.6f).toInt().coerceIn(0, 255)
                canvas.drawCircle(-m.radius * 0.35f, -m.radius * 0.25f, m.radius * 0.22f, paint)
            } finally {
                canvas.restoreToCount(meatSave)
            }
        }

        // 6. Draw HUD Progress Bar & Details
        drawHUD(canvas)

        // Draw Death Reason Notification
        val reasonText = deathReason
        if (now < deathReasonDisplayUntil && !reasonText.isNullOrEmpty()) {
            paint.reset()
            paint.isAntiAlias = true
            paint.color = COLOR_SALMON_RED // Soft warning red
            paint.textSize = 38f
            paint.textAlign = Paint.Align.CENTER
            paint.typeface = Typeface.DEFAULT_BOLD

            // Auto-fit banner text on narrow screens or long localized messages
            var textWidth = paint.measureText(reasonText)
            val maxBannerWidth = width * 0.88f
            if (textWidth > maxBannerWidth && maxBannerWidth > 40f) {
                paint.textSize = (38f * (maxBannerWidth / textWidth)).coerceAtLeast(18f)
                textWidth = paint.measureText(reasonText)
            }

            paint.color = COLOR_BANNER_BG // 60% opacity black
            paint.style = Paint.Style.FILL
            drawRectF.set(
                width / 2f - textWidth / 2f - 24f,
                height / 2f - 40f,
                width / 2f + textWidth / 2f + 24f,
                height / 2f + 20f
            )
            canvas.drawRoundRect(drawRectF, 16f, 16f, paint)

            paint.color = COLOR_SALMON_RED
            canvas.drawText(reasonText, width / 2f, height / 2f, paint)
        }

        // 7. Overlays
        if (gameWon) {
            celebrationManager.draw(canvas)
            drawOverlay(canvas, victoryTitleStr, cachedVictorySubtitle)
        } else if (gameOver) {
            celebrationManager.draw(canvas)
            drawOverlay(canvas, gameOverTitleStr, cachedGameOverSubtitle)
        } else if (gamePaused) {
            drawOverlay(canvas, gameFrenzyTitleStr, pausedSubtitleStr)
        }
    }

    private fun drawOceanBackground(canvas: Canvas) {
        val currentBg = when (oceanTheme) {
            0 -> blendColors(COLOR_REEF_BG, COLOR_WRECK_BG, themeProgress)
            1 -> blendColors(COLOR_WRECK_BG, COLOR_VOLCANIC_BG, themeProgress)
            2 -> blendColors(COLOR_VOLCANIC_BG, COLOR_DEEP_TEAL, themeProgress)
            else -> blendColors(COLOR_DEEP_TEAL, COLOR_REEF_BG, themeProgress)
        }
        canvas.drawColor(currentBg)
    }

    private fun blendColors(color1: Int, color2: Int, ratio: Float): Int {
        val clamped = ratio.coerceIn(0f, 1f)
        val inv = 1f - clamped
        val r = (Color.red(color1) * inv + Color.red(color2) * clamped).toInt()
        val g = (Color.green(color1) * inv + Color.green(color2) * clamped).toInt()
        val b = (Color.blue(color1) * inv + Color.blue(color2) * clamped).toInt()
        return Color.rgb(r, g, b)
    }

    private fun drawSeaBed(canvas: Canvas, now: Long) {
        paint.reset()
        paint.isAntiAlias = true
        paint.style = Paint.Style.FILL

        // Sand dunes path
        val sandY = height - 80f
        val sandPath = drawPath.apply {
            reset()
            moveTo(0f, height.toFloat())
            lineTo(0f, sandY)
            quadTo(width * 0.25f, sandY - 20f, width * 0.5f, sandY + 15f)
            quadTo(width * 0.75f, sandY + 45f, width.toFloat(), sandY - 10f)
            lineTo(width.toFloat(), height.toFloat())
            close()
        }

        val sandColor = when (oceanTheme) {
            0 -> COLOR_REEF_SAND     // Soft gold reef sand
            1 -> COLOR_BROWN_DARK    // Rusty wreck debris soil
            2 -> COLOR_DARK_CHARCOAL // Dark volcanic basalt
            else -> COLOR_ATLANTIS_SAND // Atlantis green silt/stones
        }
        paint.color = sandColor
        canvas.drawPath(sandPath, paint)

        // Draw Organic S-Curved Swaying Kelp / Seaweed
        paint.strokeWidth = 13f
        paint.strokeCap = Paint.Cap.ROUND
        paint.style = Paint.Style.STROKE
        val timeSec = now / 320.0
        val stepW = width / 12f

        for (i in 0..12) {
            val kelpX = i * stepW + ((i % 3) - 1) * 14f
            val kelpH = 125f + (i % 3) * 38f
            val sway = sin(timeSec + i * 0.85).toFloat() * 28f

            val kelpPath = drawPath2.apply {
                reset()
                moveTo(kelpX, height.toFloat())
                cubicTo(
                    kelpX - sway * 0.6f, height - kelpH * 0.35f,
                    kelpX + sway * 1.1f, height - kelpH * 0.72f,
                    kelpX + sway * 0.7f, height - kelpH
                )
            }

            paint.color = if (i % 2 == 0) COLOR_KELP_DARK else COLOR_KELP_GREEN
            canvas.drawPath(kelpPath, paint)
        }
    }

    // --- HUD AND PROGRESS RENDERING ---

    private fun drawHUD(canvas: Canvas) {
        paint.reset()
        paint.isAntiAlias = true

        // Lives (Draw cute fish silhouettes within 16:9 Android TV overscan-safe margins)
        val topMargin = max(48f, height * 0.055f)
        val leftMargin = max(48f, width * 0.05f)
        val rightMargin = min(width - 48f, width * 0.95f)
        for (i in 0 until lives.coerceAtLeast(0)) {
            val fx = leftMargin + i * 48f
            val fy = topMargin
            drawLifeFishIcon(canvas, fx, fy, 14f, COLOR_CLOWN_ORANGE)
        }

        // Progress Bar (responsive width to avoid HUD overlap on narrower viewports)
        val barW = min(320f, width * 0.28f).coerceAtLeast(120f)
        val barH = 20f
        val barX = width / 2f - barW / 2f
        val barY = topMargin - 10f

        // Draw background bar
        paint.color = COLOR_HUD_BAR_BG
        paint.style = Paint.Style.FILL
        drawRectF.set(barX, barY, barX + barW, barY + barH)
        canvas.drawRoundRect(drawRectF, 8f, 8f, paint)

        // Draw progress fill for current stage
        val req = getStageRequiredFood(playerSize)
        val ratio = (stageEatenCount.toFloat() / req).coerceIn(0f, 1f)
        paint.color = COLOR_GREEN
        drawRectF.set(barX, barY, barX + (barW * ratio), barY + barH)
        canvas.drawRoundRect(drawRectF, 8f, 8f, paint)

        // Stage Tag
        paint.color = Color.WHITE
        paint.textSize = 26f
        paint.textAlign = Paint.Align.CENTER
        val stageText = stageLabels[(playerSize - 1).coerceIn(0, stageLabels.size - 1)]
        canvas.drawText(stageText, width / 2f, barY + 50f, paint)

        // Best & Score (cached formatted string, updates live as score surpasses best)
        paint.textAlign = Paint.Align.RIGHT
        paint.textSize = 32f
        canvas.drawText(getHudScoreText(), rightMargin, topMargin + 10f, paint)
    }

    // --- DETAILED SIMULATION SPRITES DRAWING ---

    private fun drawPlayerFishSprite(canvas: Canvas, cx: Float, cy: Float, size: Int, color: Int, facingRight: Boolean, now: Long) {
        val r = getFishRadius(size)
        val dir = if (facingRight) 1f else -1f
        paint.reset()
        paint.isAntiAlias = true
        paint.style = Paint.Style.FILL

        // Mouth snap open detection (lasts 200ms)
        val mouthOpen = playerIsEating && (now - playerEatStartTime < 200L)
        val cycle = (now / 100.0).toFloat()

        when (size) {
            1 -> {
                // STAGE 1: GUPPY / CLOWNFISH (Orange, white bands, fan tail, dorsal wave)
                val bodyColor = COLOR_CLOWN_ORANGE
                paint.color = bodyColor

                // 1. Fan Tail with smooth swimming wag
                val tailWag = sin(cycle.toDouble() * 0.8).toFloat() * r * 0.25f
                val tailPath = drawPath2.apply {
                    reset()
                    moveTo(cx - r * 0.8f * dir, cy)
                    quadTo(cx - r * 1.4f * dir + tailWag * dir, cy - r * 0.9f, cx - r * 1.6f * dir + tailWag * dir, cy - r * 0.5f)
                    lineTo(cx - r * 1.6f * dir + tailWag * dir, cy + r * 0.5f)
                    quadTo(cx - r * 1.4f * dir + tailWag * dir, cy + r * 0.9f, cx - r * 0.8f * dir, cy)
                    close()
                }
                canvas.drawPath(tailPath, paint)

                // 2. Animated Dorsal Fin
                val dorsalWave = sin(cycle.toDouble() * 1.2).toFloat() * (r * 0.15f)
                val dorsal = drawPath3.apply {
                    reset()
                    moveTo(cx - r * 0.45f * dir, cy - r * 0.55f)
                    quadTo(cx - r * 0.1f * dir + dorsalWave * dir, cy - r * 1.05f + dorsalWave, cx + r * 0.25f * dir, cy - r * 0.5f)
                    close()
                }
                canvas.drawPath(dorsal, paint)

                // 3. Pelvic Fin
                val ventral = drawPath4.apply {
                    reset()
                    moveTo(cx - r * 0.15f * dir, cy + r * 0.55f)
                    lineTo(cx - r * 0.4f * dir + dorsalWave * 0.6f * dir, cy + r * 0.95f)
                    lineTo(cx + r * 0.05f * dir, cy + r * 0.55f)
                    close()
                }
                canvas.drawPath(ventral, paint)

                // 4. Body Oval
                drawRectF.set(cx - r, cy - r * 0.62f, cx + r, cy + r * 0.62f)
                if (mouthOpen) {
                    drawPath.reset()
                    val sweepAngle = 295f
                    val startAngle = if (facingRight) 32f else 212f
                    drawPath.addArc(drawRectF, startAngle, sweepAngle)
                    drawPath.lineTo(cx, cy)
                    drawPath.close()
                    canvas.drawPath(drawPath, paint)
                } else {
                    canvas.drawOval(drawRectF, paint)
                }

                // 5. White Clownfish Stripes (normalized for left/right orientation)
                paint.color = Color.WHITE
                drawNormalizedRect(canvas, cx - r * 0.2f * dir, cy - r * 0.5f, cx + r * 0.05f * dir, cy + r * 0.5f)
                drawNormalizedRect(canvas, cx + r * 0.3f * dir, cy - r * 0.45f, cx + r * 0.45f * dir, cy + r * 0.45f)

                // 6. Pectoral Fin Flap
                val pecAngle = sin(cycle.toDouble() * 1.5).toFloat() * 22f
                val pecSave1 = canvas.save()
                try {
                    canvas.translate(cx + r * 0.05f * dir, cy + r * 0.1f)
                    canvas.rotate(pecAngle * dir)
                    paint.color = bodyColor
                    val pec = drawPath.apply {
                        reset()
                        moveTo(0f, 0f)
                        quadTo(-r * 0.45f * dir, r * 0.05f, -r * 0.5f * dir, r * 0.42f)
                        lineTo(-r * 0.15f * dir, r * 0.32f)
                        close()
                    }
                    canvas.drawPath(pec, paint)
                } finally {
                    canvas.restoreToCount(pecSave1)
                }

                // 7. Cartoon Eye
                val eyeX = cx + r * 0.55f * dir
                val eyeY = cy - r * 0.18f
                paint.color = Color.WHITE
                canvas.drawCircle(eyeX, eyeY, r * 0.18f, paint)
                paint.color = Color.BLACK
                canvas.drawCircle(eyeX, eyeY, r * 0.09f, paint)
                paint.color = Color.WHITE
                canvas.drawCircle(eyeX - r * 0.04f * dir, eyeY - r * 0.04f, r * 0.045f, paint)
            }

            2 -> {
                // STAGE 2: BLUE TANG / SURGEONFISH (Cobalt blue body, yellow tail, black crescent)
                val blueColor = COLOR_TANG_BLUE
                val yellowColor = COLOR_BRIGHT_GOLD
                paint.color = blueColor

                // 1. Canary Yellow Caudal Tail
                val tailWag = sin(cycle.toDouble() * 0.8).toFloat() * r * 0.25f
                paint.color = yellowColor
                val tailPath = drawPath2.apply {
                    reset()
                    moveTo(cx - r * 0.8f * dir, cy)
                    lineTo(cx - r * 1.55f * dir + tailWag * dir, cy - r * 0.65f)
                    lineTo(cx - r * 1.35f * dir + tailWag * dir, cy)
                    lineTo(cx - r * 1.55f * dir + tailWag * dir, cy + r * 0.65f)
                    close()
                }
                canvas.drawPath(tailPath, paint)

                // 2. Cobalt Dorsal Fin with yellow tip
                paint.color = blueColor
                val dorsalWave = sin(cycle.toDouble() * 1.2).toFloat() * (r * 0.15f)
                val dorsal = drawPath3.apply {
                    reset()
                    moveTo(cx - r * 0.55f * dir, cy - r * 0.55f)
                    quadTo(cx - r * 0.15f * dir + dorsalWave * dir, cy - r * 1.15f + dorsalWave, cx + r * 0.35f * dir, cy - r * 0.45f)
                    close()
                }
                canvas.drawPath(dorsal, paint)

                // 3. Pelvic Fin
                val ventral = drawPath4.apply {
                    reset()
                    moveTo(cx - r * 0.2f * dir, cy + r * 0.55f)
                    lineTo(cx - r * 0.45f * dir + dorsalWave * 0.6f * dir, cy + r * 0.9f)
                    lineTo(cx + r * 0.1f * dir, cy + r * 0.55f)
                    close()
                }
                canvas.drawPath(ventral, paint)

                // 4. Cobalt Blue Body
                drawRectF.set(cx - r * 0.95f, cy - r * 0.65f, cx + r * 0.95f, cy + r * 0.65f)
                if (mouthOpen) {
                    drawPath.reset()
                    val sweepAngle = 295f
                    val startAngle = if (facingRight) 32f else 212f
                    drawPath.addArc(drawRectF, startAngle, sweepAngle)
                    drawPath.lineTo(cx, cy)
                    drawPath.close()
                    canvas.drawPath(drawPath, paint)
                } else {
                    canvas.drawOval(drawRectF, paint)
                }

                // 5. Black Palette Crescent Mark
                paint.color = COLOR_DARK_CHARCOAL
                drawRectF2.set(cx - r * 0.45f * dir - r * 0.25f, cy - r * 0.35f, cx - r * 0.45f * dir + r * 0.25f, cy + r * 0.35f)
                canvas.drawOval(drawRectF2, paint)

                // 6. Yellow Pectoral Fin
                val pecAngle = sin(cycle.toDouble() * 1.5).toFloat() * 22f
                val pecSave2 = canvas.save()
                try {
                    canvas.translate(cx + r * 0.05f * dir, cy + r * 0.1f)
                    canvas.rotate(pecAngle * dir)
                    paint.color = yellowColor
                    val pec = drawPath.apply {
                        reset()
                        moveTo(0f, 0f)
                        quadTo(-r * 0.45f * dir, r * 0.05f, -r * 0.5f * dir, r * 0.42f)
                        lineTo(-r * 0.15f * dir, r * 0.32f)
                        close()
                    }
                    canvas.drawPath(pec, paint)
                } finally {
                    canvas.restoreToCount(pecSave2)
                }

                // 7. Eye
                val eyeX = cx + r * 0.55f * dir
                val eyeY = cy - r * 0.18f
                paint.color = Color.WHITE
                canvas.drawCircle(eyeX, eyeY, r * 0.18f, paint)
                paint.color = Color.BLACK
                canvas.drawCircle(eyeX, eyeY, r * 0.09f, paint)
                paint.color = Color.WHITE
                canvas.drawCircle(eyeX - r * 0.04f * dir, eyeY - r * 0.04f, r * 0.045f, paint)
            }

            3 -> {
                // STAGE 3: ROYAL ANGELFISH (Diamond disc, crown dorsal, neon cyan stripes, pelvic streamers)
                val angelGold = COLOR_AMBER_GOLD
                paint.color = angelGold

                // 1. Tall Crown Dorsal Fin
                val dorsalWave = sin(cycle.toDouble() * 1.2).toFloat() * (r * 0.18f)
                val dorsal = drawPath3.apply {
                    reset()
                    moveTo(cx - r * 0.4f * dir, cy - r * 0.85f)
                    quadTo(cx - r * 0.2f * dir + dorsalWave * dir, cy - r * 1.75f + dorsalWave, cx + r * 0.2f * dir, cy - r * 0.85f)
                    close()
                }
                canvas.drawPath(dorsal, paint)

                // 2. Trailing Pelvic Streamers (Long thin feelers)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 3.5f
                paint.color = COLOR_CYAN
                val streamer = drawPath4.apply {
                    reset()
                    moveTo(cx - r * 0.1f * dir, cy + r * 0.7f)
                    quadTo(cx - r * 0.6f * dir + dorsalWave * dir, cy + r * 1.5f, cx - r * 1.2f * dir, cy + r * 1.8f)
                }
                canvas.drawPath(streamer, paint)
                paint.style = Paint.Style.FILL
                paint.color = angelGold

                // 3. Tail Fin
                val tailWag = sin(cycle.toDouble() * 0.8).toFloat() * r * 0.2f
                val tailPath = drawPath2.apply {
                    reset()
                    moveTo(cx - r * 0.8f * dir, cy)
                    lineTo(cx - r * 1.45f * dir + tailWag * dir, cy - r * 0.55f)
                    lineTo(cx - r * 1.3f * dir + tailWag * dir, cy)
                    lineTo(cx - r * 1.45f * dir + tailWag * dir, cy + r * 0.55f)
                    close()
                }
                canvas.drawPath(tailPath, paint)

                // 4. Tall Diamond Body (symmetric mouth opening facing left or right)
                val diamond = drawPath5.apply {
                    reset()
                    moveTo(cx, cy - r * 1.2f)
                    if (mouthOpen) {
                        lineTo(cx + r * 0.5f * dir, cy - r * 0.3f)
                        lineTo(cx + r * 0.1f * dir, cy)
                        lineTo(cx + r * 0.5f * dir, cy + r * 0.3f)
                    } else {
                        lineTo(cx + r * 0.9f * dir, cy)
                    }
                    lineTo(cx, cy + r * 1.2f)
                    lineTo(cx - r * 0.9f * dir, cy)
                    close()
                }
                canvas.drawPath(diamond, paint)

                // 5. Electric Neon Regal Stripes (normalized for left/right orientation)
                paint.color = COLOR_CYAN
                drawNormalizedRect(canvas, cx - r * 0.3f * dir, cy - r * 0.8f, cx - r * 0.15f * dir, cy + r * 0.8f)
                paint.color = COLOR_PURPLE_GLOW
                drawNormalizedRect(canvas, cx + r * 0.1f * dir, cy - r * 0.8f, cx + r * 0.25f * dir, cy + r * 0.8f)

                // 6. Eye
                val eyeX = cx + r * 0.55f * dir
                val eyeY = cy - r * 0.2f
                paint.color = Color.WHITE
                canvas.drawCircle(eyeX, eyeY, r * 0.16f, paint)
                paint.color = Color.BLACK
                canvas.drawCircle(eyeX, eyeY, r * 0.08f, paint)
                paint.color = Color.WHITE
                canvas.drawCircle(eyeX - r * 0.04f * dir, eyeY - r * 0.04f, r * 0.04f, paint)
            }

            4 -> {
                // STAGE 4: LIONFISH (Crimson zebra stripes, radiating venomous spine rays)
                val lionColor = COLOR_FIRE_RED
                paint.color = lionColor

                // 1. Radiating Spines with undulating tips
                paint.color = COLOR_CORAL_ORANGE
                paint.strokeWidth = 3.5f
                paint.style = Paint.Style.STROKE
                for (angle in 25..335 step 28) {
                    val rad = Math.toRadians(angle.toDouble())
                    val cosR = cos(rad).toFloat()
                    val sinR = sin(rad).toFloat()
                    val sway = sin(cycle.toDouble() * 1.5 + angle * 0.1).toFloat() * 6f
                    val sx = cx + r * cosR
                    val sy = cy + r * sinR
                    canvas.drawLine(cx, cy, sx + r * 0.65f * cosR + sway, sy + r * 0.65f * sinR, paint)
                }
                paint.style = Paint.Style.FILL
                paint.color = lionColor

                // 2. Tail Fin
                val tailWag = sin(cycle.toDouble() * 0.8).toFloat() * r * 0.25f
                val tailPath = drawPath2.apply {
                    reset()
                    moveTo(cx - r * 0.8f * dir, cy)
                    lineTo(cx - r * 1.5f * dir + tailWag * dir, cy - r * 0.6f)
                    lineTo(cx - r * 1.3f * dir + tailWag * dir, cy)
                    lineTo(cx - r * 1.5f * dir + tailWag * dir, cy + r * 0.6f)
                    close()
                }
                canvas.drawPath(tailPath, paint)

                // 3. Body Oval
                drawRectF.set(cx - r, cy - r * 0.62f, cx + r, cy + r * 0.62f)
                if (mouthOpen) {
                    drawPath.reset()
                    val sweepAngle = 295f
                    val startAngle = if (facingRight) 32f else 212f
                    drawPath.addArc(drawRectF, startAngle, sweepAngle)
                    drawPath.lineTo(cx, cy)
                    drawPath.close()
                    canvas.drawPath(drawPath, paint)
                } else {
                    canvas.drawOval(drawRectF, paint)
                }

                // 4. White Zebra Banding
                paint.color = Color.WHITE
                for (i in -2..2) {
                    val bx = cx + i * (r * 0.3f) * dir
                    canvas.drawRect(bx - 3f, cy - r * 0.5f, bx + 3f, cy + r * 0.5f, paint)
                }

                // 5. Lacy Pectoral Fan
                val pecAngle = sin(cycle.toDouble() * 1.5).toFloat() * 25f
                val pecSave3 = canvas.save()
                try {
                    canvas.translate(cx + r * 0.05f * dir, cy + r * 0.1f)
                    canvas.rotate(pecAngle * dir)
                    paint.color = COLOR_TENDER_PINK
                    val pec = drawPath.apply {
                        reset()
                        moveTo(0f, 0f)
                        quadTo(-r * 0.6f * dir, r * 0.05f, -r * 0.7f * dir, r * 0.55f)
                        lineTo(-r * 0.2f * dir, r * 0.45f)
                        close()
                    }
                    canvas.drawPath(pec, paint)
                } finally {
                    canvas.restoreToCount(pecSave3)
                }

                // 6. Eye
                val eyeX = cx + r * 0.55f * dir
                val eyeY = cy - r * 0.18f
                paint.color = Color.WHITE
                canvas.drawCircle(eyeX, eyeY, r * 0.16f, paint)
                paint.color = Color.BLACK
                canvas.drawCircle(eyeX, eyeY, r * 0.08f, paint)
                paint.color = Color.WHITE
                canvas.drawCircle(eyeX - r * 0.04f * dir, eyeY - r * 0.04f, r * 0.04f, paint)
            }

            5 -> {
                // STAGE 5: BARRACUDA (Silver-teal hydrodynamic torpedo, tiger bars, underslung jaw with razor teeth)
                val silverColor = COLOR_BARRACUDA_SILVER
                paint.color = silverColor

                // 1. Forked Speed Tail
                val tailWag = sin(cycle.toDouble() * 0.9).toFloat() * r * 0.25f
                val tailPath = drawPath2.apply {
                    reset()
                    moveTo(cx - r * 1.1f * dir, cy)
                    lineTo(cx - r * 1.7f * dir + tailWag * dir, cy - r * 0.55f)
                    lineTo(cx - r * 1.35f * dir + tailWag * dir, cy)
                    lineTo(cx - r * 1.7f * dir + tailWag * dir, cy + r * 0.55f)
                    close()
                }
                canvas.drawPath(tailPath, paint)

                // 2. Streamlined Rear Dorsal & Anal Fins
                val finWave = sin(cycle.toDouble() * 1.2).toFloat() * (r * 0.1f)
                val dorsal = drawPath3.apply {
                    reset()
                    moveTo(cx - r * 0.6f * dir, cy - r * 0.35f)
                    lineTo(cx - r * 0.85f * dir + finWave * dir, cy - r * 0.7f)
                    lineTo(cx - r * 0.35f * dir, cy - r * 0.35f)
                    close()
                }
                canvas.drawPath(dorsal, paint)

                // 3. Long Torpedo Body
                drawRectF.set(cx - r * 1.1f, cy - r * 0.38f, cx + r * 1.0f, cy + r * 0.38f)
                if (mouthOpen) {
                    drawPath.reset()
                    val sweepAngle = 295f
                    val startAngle = if (facingRight) 32f else 212f
                    drawPath.addArc(drawRectF, startAngle, sweepAngle)
                    drawPath.lineTo(cx, cy)
                    drawPath.close()
                    canvas.drawPath(drawPath, paint)
                } else {
                    canvas.drawOval(drawRectF, paint)
                }

                // 4. Underslung Protruding Jaw
                val jaw = drawPath4.apply {
                    reset()
                    moveTo(cx + r * 0.7f * dir, cy - r * 0.1f)
                    lineTo(cx + r * 1.35f * dir, cy + r * 0.12f) // Lower jaw sticks out!
                    lineTo(cx + r * 0.7f * dir, cy + r * 0.28f)
                    close()
                }
                canvas.drawPath(jaw, paint)

                // Razor Teeth in Jaw
                paint.color = Color.WHITE
                for (t in 0..3) {
                    val tx = cx + (r * 0.8f + t * (r * 0.12f)) * dir
                    val ty = cy + r * 0.05f
                    canvas.drawLine(tx, ty, tx + 2f * dir, ty - r * 0.1f, paint)
                }

                // 5. Dark Tiger Camouflage Bars
                paint.color = COLOR_TIGER_DARK
                for (b in -2..2) {
                    val bx = cx + b * (r * 0.28f) * dir
                    canvas.drawRect(bx - 3f, cy - r * 0.32f, bx + 3f, cy + r * 0.15f, paint)
                }

                // 6. Fierce Amber Eye
                val eyeX = cx + r * 0.7f * dir
                val eyeY = cy - r * 0.12f
                paint.color = COLOR_BRIGHT_GOLD
                canvas.drawCircle(eyeX, eyeY, r * 0.14f, paint)
                paint.color = Color.BLACK
                canvas.drawCircle(eyeX, eyeY, r * 0.07f, paint)
                paint.color = Color.WHITE
                canvas.drawCircle(eyeX - r * 0.03f * dir, eyeY - r * 0.03f, r * 0.035f, paint)

                // 7. Waving Pectoral Fin
                val pecAngle = sin(cycle.toDouble() * 1.5).toFloat() * 20f
                val pecSave4 = canvas.save()
                try {
                    canvas.translate(cx + r * 0.1f * dir, cy + r * 0.12f)
                    canvas.rotate(pecAngle * dir)
                    paint.color = silverColor
                    val pec = drawPath.apply {
                        reset()
                        moveTo(0f, 0f)
                        quadTo(-r * 0.45f * dir, r * 0.05f, -r * 0.5f * dir, r * 0.35f)
                        lineTo(-r * 0.15f * dir, r * 0.25f)
                        close()
                    }
                    canvas.drawPath(pec, paint)
                } finally {
                    canvas.restoreToCount(pecSave4)
                }
            }

            6 -> {
                // STAGE 6: DOLPHIN (Cyan-gray hydrodynamic mammal, beak snout, curved sickle dorsal, horizontal tail fluke)
                val dolphinCyan = COLOR_DOLPHIN_CYAN
                val tailYOffset = sin(cycle.toDouble() * 0.7).toFloat() * r * 0.35f
                paint.color = dolphinCyan

                // 1. Sleek Torpedo Body
                drawRectF.set(cx - r * 1.1f, cy - r * 0.45f, cx + r * 1.1f, cy + r * 0.45f)
                if (mouthOpen) {
                    drawPath.reset()
                    val sweepAngle = 295f
                    val startAngle = if (facingRight) 32f else 212f
                    drawPath.addArc(drawRectF, startAngle, sweepAngle)
                    drawPath.lineTo(cx, cy)
                    drawPath.close()
                    canvas.drawPath(drawPath, paint)
                } else {
                    canvas.drawOval(drawRectF, paint)
                }

                // 2. Beak Snout & Melon Head
                val beak = drawPath.apply {
                    reset()
                    moveTo(cx + r * 0.6f * dir, cy - r * 0.35f)
                    quadTo(cx + r * 1.25f * dir, cy - r * 0.1f, cx + r * 1.35f * dir, cy + r * 0.08f)
                    lineTo(cx + r * 0.6f * dir, cy + r * 0.25f)
                    close()
                }
                canvas.drawPath(beak, paint)

                // 3. Pec Flippers
                val pec = drawPath4.apply {
                    reset()
                    moveTo(cx + r * 0.15f * dir, cy + r * 0.2f)
                    lineTo(cx - r * 0.25f * dir, cy + r * 0.7f)
                    lineTo(cx - r * 0.35f * dir, cy + r * 0.3f)
                    close()
                }
                canvas.drawPath(pec, paint)

                // 4. Horizontal Flukes (Tail flips UP and DOWN)
                val tx = cx - r * 1.1f * dir
                val ty = cy + tailYOffset
                val fluke = drawPath5.apply {
                    reset()
                    moveTo(tx, ty)
                    lineTo(tx - r * 0.4f * dir, ty - r * 0.5f)
                    lineTo(tx - r * 0.5f * dir, ty)
                    lineTo(tx - r * 0.4f * dir, ty + r * 0.5f)
                    close()
                }
                canvas.drawPath(fluke, paint)

                // Connect body to flukes
                val stock = drawPath2.apply {
                    reset()
                    moveTo(cx - r * 0.5f * dir, cy - r * 0.2f)
                    quadTo(cx - r * 0.9f * dir, cy + tailYOffset * 0.5f, tx, ty)
                    lineTo(tx, ty + r * 0.1f)
                    quadTo(cx - r * 0.9f * dir, cy + r * 0.2f + tailYOffset * 0.5f, cx - r * 0.5f * dir, cy + r * 0.2f)
                    close()
                }
                canvas.drawPath(stock, paint)

                // 5. Cute Smiling Eye
                val eyeX = cx + r * 0.65f * dir
                val eyeY = cy - r * 0.15f
                paint.color = Color.WHITE
                canvas.drawCircle(eyeX, eyeY, r * 0.16f, paint)
                paint.color = Color.BLACK
                canvas.drawCircle(eyeX, eyeY, r * 0.08f, paint)
                paint.color = Color.WHITE
                canvas.drawCircle(eyeX + r * 0.02f * dir, eyeY - r * 0.02f, r * 0.04f, paint)
            }

            7 -> {
                // STAGE 7: GREAT WHITE SHARK (Counter-shaded slate back, white belly, triangular dorsal, serrated teeth, 5 gill slits)
                val sharkSlate = COLOR_SLATE_DARK

                // 1. Heterocercal Shark Caudal Tail
                val tailWag = sin(cycle.toDouble() * 0.75).toFloat() * r * 0.25f
                paint.color = sharkSlate
                val tailPath = drawPath2.apply {
                    reset()
                    moveTo(cx - r * 1.0f * dir, cy)
                    lineTo(cx - r * 1.65f * dir + tailWag * dir, cy - r * 0.85f) // Tall top lobe
                    lineTo(cx - r * 1.35f * dir + tailWag * dir, cy - r * 0.1f)
                    lineTo(cx - r * 1.55f * dir + tailWag * dir, cy + r * 0.5f) // Shorter bottom lobe
                    close()
                }
                canvas.drawPath(tailPath, paint)

                // 2. Iconic Sharp Triangular Dorsal Fin
                val dorsal = drawPath3.apply {
                    reset()
                    moveTo(cx - r * 0.3f * dir, cy - r * 0.4f)
                    lineTo(cx - r * 0.5f * dir, cy - r * 1.15f) // Tall slicing fin!
                    lineTo(cx + r * 0.2f * dir, cy - r * 0.4f)
                    close()
                }
                canvas.drawPath(dorsal, paint)

                // 3. White Underbelly
                paint.color = Color.WHITE
                drawRectF.set(cx - r, cy, cx + r, cy + r * 0.5f)
                canvas.drawOval(drawRectF, paint)

                // 4. Slate Upper Body
                paint.color = sharkSlate
                drawRectF2.set(cx - r, cy - r * 0.55f, cx + r, cy + r * 0.15f)
                if (mouthOpen) {
                    drawPath.reset()
                    val sweepAngle = 295f
                    val startAngle = if (facingRight) 32f else 212f
                    drawPath.addArc(drawRectF2, startAngle, sweepAngle)
                    drawPath.lineTo(cx, cy)
                    drawPath.close()
                    canvas.drawPath(drawPath, paint)
                } else {
                    canvas.drawOval(drawRectF2, paint)
                }

                // Sharp Snout
                val snout = drawPath4.apply {
                    reset()
                    moveTo(cx + r * 0.6f * dir, cy - r * 0.45f)
                    lineTo(cx + r * 1.35f * dir, cy - r * 0.05f)
                    lineTo(cx + r * 0.6f * dir, cy + r * 0.25f)
                    close()
                }
                canvas.drawPath(snout, paint)

                // 5. Serrated White Triangular Teeth
                paint.color = Color.WHITE
                for (t in 0..4) {
                    val tx = cx + (r * 0.75f + t * (r * 0.1f)) * dir
                    val ty = cy + r * 0.08f
                    val tooth = drawPath5.apply {
                        reset()
                        moveTo(tx, ty)
                        lineTo(tx + 4f * dir, ty + r * 0.12f)
                        lineTo(tx - 4f * dir, ty + r * 0.12f)
                        close()
                    }
                    canvas.drawPath(tooth, paint)
                }

                // 6. 5 Gill Slits
                paint.color = Color.BLACK
                paint.strokeWidth = 2.5f
                paint.style = Paint.Style.STROKE
                for (g in 0..4) {
                    val gx = cx + (r * 0.1f - g * (r * 0.08f)) * dir
                    canvas.drawLine(gx, cy - r * 0.2f, gx, cy + r * 0.2f, paint)
                }
                paint.style = Paint.Style.FILL

                // 7. Dark Focused Shark Eye
                val eyeX = cx + r * 0.85f * dir
                val eyeY = cy - r * 0.15f
                paint.color = Color.BLACK
                canvas.drawCircle(eyeX, eyeY, r * 0.09f, paint)
                paint.color = Color.WHITE
                canvas.drawCircle(eyeX - r * 0.02f * dir, eyeY - r * 0.02f, r * 0.03f, paint)

                // 8. Waving Pectoral Fin
                val pecAngle = sin(cycle.toDouble() * 1.3).toFloat() * 18f
                val pecSave5 = canvas.save()
                try {
                    canvas.translate(cx + r * 0.1f * dir, cy + r * 0.12f)
                    canvas.rotate(pecAngle * dir)
                    paint.color = sharkSlate
                    val pec = drawPath.apply {
                        reset()
                        moveTo(0f, 0f)
                        quadTo(-r * 0.55f * dir, r * 0.1f, -r * 0.65f * dir, r * 0.5f)
                        lineTo(-r * 0.2f * dir, r * 0.35f)
                        close()
                    }
                    canvas.drawPath(pec, paint)
                } finally {
                    canvas.restoreToCount(pecSave5)
                }
            }

            else -> {
                // STAGE 8: ORCA APEX KING (Glossy jet-black, white belly, white eye patch, massive vertical dorsal, horizontal flukes, gold aura)
                val tailYOffset = sin(cycle.toDouble() * 0.7).toFloat() * r * 0.2f

                // 1. Shimmering Golden Monarch Aura
                paint.color = COLOR_ORCA_AURA
                canvas.drawCircle(cx, cy, r * 1.25f, paint)

                // 2. Pure White Underbelly
                paint.color = Color.WHITE
                drawRectF.set(cx - r, cy, cx + r, cy + r * 0.5f)
                canvas.drawOval(drawRectF, paint)

                // 3. Main Jet-Black Body
                paint.color = COLOR_ORCA_JET
                drawRectF.set(cx - r, cy - r * 0.55f, cx + r, cy + r * 0.15f)
                if (mouthOpen) {
                    drawPath.reset()
                    val sweepAngle = 295f
                    val startAngle = if (facingRight) 32f else 212f
                    drawPath.addArc(drawRectF, startAngle, sweepAngle)
                    drawPath.lineTo(cx, cy)
                    drawPath.close()
                    canvas.drawPath(drawPath, paint)
                } else {
                    canvas.drawOval(drawRectF, paint)
                }

                // Head/Snout (Blunt and rounded)
                val head = drawPath2.apply {
                    reset()
                    moveTo(cx + r * 0.5f * dir, cy - r * 0.45f)
                    quadTo(cx + r * 1.2f * dir, cy - r * 0.25f, cx + r * 1.1f * dir, cy + r * 0.1f)
                    lineTo(cx + r * 0.5f * dir, cy + r * 0.15f)
                    close()
                }
                canvas.drawPath(head, paint)

                // White Eye Patch (drawn AFTER jet-black body and normalized for left/right orientation)
                paint.color = Color.WHITE
                setNormalizedRectF(drawRectF2, cx + r * 0.25f * dir, cy - r * 0.35f, cx + r * 0.6f * dir, cy - r * 0.15f)
                canvas.drawOval(drawRectF2, paint)

                // 4. Massive Tall Vertical Dorsal Fin
                paint.color = COLOR_ORCA_JET
                val dorsal = drawPath3.apply {
                    reset()
                    moveTo(cx - r * 0.2f * dir, cy - r * 0.4f)
                    lineTo(cx - r * 0.5f * dir, cy - r * 1.25f) // Giant towering dorsal fin!
                    lineTo(cx + r * 0.2f * dir, cy - r * 0.4f)
                    close()
                }
                canvas.drawPath(dorsal, paint)

                // 5. Horizontal Flukes (Tail flips UP and DOWN)
                val tx = cx - r * 1.0f * dir
                val ty = cy + tailYOffset
                val fluke = drawPath4.apply {
                    reset()
                    moveTo(tx, ty)
                    lineTo(tx - r * 0.4f * dir, ty - r * 0.6f)
                    lineTo(tx - r * 0.5f * dir, ty)
                    lineTo(tx - r * 0.4f * dir, ty + r * 0.6f)
                    close()
                }
                canvas.drawPath(fluke, paint)

                // Connect body to fluke
                val stock = drawPath5.apply {
                    reset()
                    moveTo(cx - r * 0.5f * dir, cy - r * 0.2f)
                    quadTo(cx - r * 0.8f * dir, cy + tailYOffset * 0.5f, tx, ty)
                    lineTo(tx, ty + r * 0.1f)
                    quadTo(cx - r * 0.8f * dir, cy + r * 0.2f + tailYOffset * 0.5f, cx - r * 0.5f * dir, cy + r * 0.2f)
                    close()
                }
                canvas.drawPath(stock, paint)

                // 6. Waving Paddle Pectoral Flipper
                val flipperWave = sin(cycle.toDouble() * 1.4).toFloat() * 20f
                val flipperSave = canvas.save()
                try {
                    canvas.translate(cx + r * 0.15f * dir, cy + r * 0.12f)
                    canvas.rotate(flipperWave * dir)
                    paint.color = COLOR_ORCA_JET
                    val flipper = drawPath.apply {
                        reset()
                        moveTo(0f, 0f)
                        quadTo(-r * 0.5f * dir, r * 0.1f, -r * 0.55f * dir, r * 0.55f)
                        lineTo(-r * 0.15f * dir, r * 0.4f)
                        close()
                    }
                    canvas.drawPath(flipper, paint)
                } finally {
                    canvas.restoreToCount(flipperSave)
                }

                // 7. Eye (Black with glint)
                paint.color = Color.BLACK
                canvas.drawCircle(cx + r * 0.65f * dir, cy - r * 0.1f, r * 0.08f, paint)
                paint.color = Color.WHITE
                canvas.drawCircle(cx + r * 0.67f * dir, cy - r * 0.12f, r * 0.025f, paint)
            }
        }
    }

    private fun drawLifeFishIcon(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        paint.reset()
        paint.isAntiAlias = true
        paint.color = color
        paint.style = Paint.Style.FILL

        // Body oval
        drawRectF.set(cx - r, cy - r * 0.6f, cx + r, cy + r * 0.6f)
        canvas.drawOval(drawRectF, paint)

        // Tail fin
        drawPath.reset()
        drawPath.moveTo(cx - r * 0.8f, cy)
        drawPath.lineTo(cx - r * 1.4f, cy - r * 0.5f)
        drawPath.lineTo(cx - r * 1.4f, cy + r * 0.5f)
        drawPath.close()
        canvas.drawPath(drawPath, paint)

        // Tiny eye dot
        paint.color = Color.WHITE
        canvas.drawCircle(cx + r * 0.4f, cy - r * 0.2f, r * 0.15f, paint)
    }

    private fun drawSpecies(canvas: Canvas, fish: AIFish, isFlashing: Boolean, now: Long) {
        val r = getFishRadius(fish.size)
        val cx = fish.x
        val cy = fish.y + fish.burrowProgress * 15f
        val facingRight = fish.facingRight
        val dir = if (facingRight) 1f else -1f

        val mouthOpen = fish.isEating && (now - fish.eatStartTime < 200L)

        // Check if buried under the bottom sand
        if (fish.burrowProgress >= 0.65f) {
            val moundR = r * 1.35f
            val sandColor = when (oceanTheme) {
                0 -> COLOR_REEF_SAND     // Soft gold reef sand
                1 -> COLOR_BROWN_DARK    // Rusty wreck soil
                2 -> COLOR_DARK_CHARCOAL // Dark volcanic basalt
                else -> COLOR_ATLANTIS_SAND // Atlantis green silt
            }
            paint.reset()
            paint.isAntiAlias = true
            paint.style = Paint.Style.FILL
            paint.color = sandColor
            drawRectF.set(cx - moundR, cy - r * 0.4f, cx + moundR, cy + r * 0.45f)
            canvas.drawOval(drawRectF, paint)

            // Contour shading
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2.5f
            paint.color = COLOR_SAND_CONTOUR
            canvas.drawOval(drawRectF, paint)

            // Two cute camouflaged animated periscope eyes looking left/right
            val eyeSway = sin(fish.swimCycle.toDouble() * 1.2).toFloat() * 2.5f
            val eyeY = cy - r * 0.42f
            paint.style = Paint.Style.FILL
            paint.color = COLOR_BROWN
            canvas.drawCircle(cx - r * 0.22f * dir + eyeSway, eyeY, r * 0.16f, paint)
            canvas.drawCircle(cx + r * 0.22f * dir + eyeSway, eyeY, r * 0.16f, paint)

            paint.color = Color.WHITE
            canvas.drawCircle(cx - r * 0.22f * dir + eyeSway, eyeY, r * 0.12f, paint)
            canvas.drawCircle(cx + r * 0.22f * dir + eyeSway, eyeY, r * 0.12f, paint)

            paint.color = Color.BLACK
            val lookOffset = sin(fish.swimCycle.toDouble() * 0.8).toFloat() * (r * 0.04f)
            canvas.drawCircle(cx - r * 0.22f * dir + eyeSway + lookOffset, eyeY, r * 0.06f, paint)
            canvas.drawCircle(cx + r * 0.22f * dir + eyeSway + lookOffset, eyeY, r * 0.06f, paint)
            return
        }

        paint.reset()
        paint.isAntiAlias = true
        paint.style = Paint.Style.FILL

        if (isFlashing) {
            paint.color = Color.RED
        } else {
            paint.color = fish.color
        }

        when (fish.speciesIndex) {
            5 -> { // Shrimp (Tiny pink darting curved shell)
                canvas.drawCircle(cx, cy, 10f, paint)
                val tailP = drawPath.apply {
                    reset()
                    moveTo(cx, cy)
                    quadTo(cx - 15f * dir, cy - 8f, cx - 22f * dir, cy + 12f)
                    lineTo(cx - 14f * dir, cy + 4f)
                }
                canvas.drawPath(tailP, paint)
                // Feelers
                paint.color = Color.WHITE
                paint.strokeWidth = 2f
                canvas.drawLine(cx, cy, cx + 20f * dir, cy - 10f, paint)
                canvas.drawLine(cx, cy, cx + 20f * dir, cy + 5f, paint)
            }
            6 -> { // Starfish (Red 5-pointed star)
                val star = drawPath.apply {
                    reset()
                    moveTo(cx, cy - r * 1.2f)
                    lineTo(cx + r * 0.3f, cy - r * 0.3f)
                    lineTo(cx + r * 1.2f, cy - r * 0.3f)
                    lineTo(cx + r * 0.5f, cy + r * 0.3f)
                    lineTo(cx + r * 0.8f, cy + r * 1.2f)
                    lineTo(cx, cy + r * 0.6f)
                    lineTo(cx - r * 0.8f, cy + r * 1.2f)
                    lineTo(cx - r * 0.5f, cy + r * 0.3f)
                    lineTo(cx - r * 1.2f, cy - r * 0.3f)
                    lineTo(cx - r * 0.3f, cy - r * 0.3f)
                    close()
                }
                canvas.drawPath(star, paint)
            }
            7 -> { // Hermit Crab (Brown shell + red claws walking on floor)
                if (fish.isStartled && now - fish.startleTime < 2000L) {
                    // Startled: Retracted inside its shell! Only draw the shell.
                    paint.color = COLOR_TAN_BROWN
                    canvas.drawCircle(cx, cy, r * 1.1f, paint)
                } else {
                    // Normal crawling
                    // Shell
                    paint.color = COLOR_TAN_BROWN
                    canvas.drawCircle(cx - 5f * dir, cy - 5f, r * 1.1f, paint)
                    // Red legs
                    paint.color = COLOR_CRIMSON_RED
                    canvas.drawRect(cx - r * 0.8f, cy + r * 0.2f, cx - r * 0.5f, cy + r * 0.9f, paint)
                    canvas.drawRect(cx + r * 0.5f, cy + r * 0.2f, cx + r * 0.8f, cy + r * 0.9f, paint)
                    // Claws
                    canvas.drawCircle(cx + r * dir, cy, r * 0.6f, paint)
                }
            }
            8 -> { // Clam with Pearl (Static shell opening/closing)
                paint.color = COLOR_SAND_BEIGE
                drawRectF.set(cx - r * 1.2f, cy - r * 0.3f, cx + r * 1.2f, cy + r * 0.9f)
                canvas.drawOval(drawRectF, paint)

                if (fish.clamsOpen) {
                    val clamSave = canvas.save()
                    try {
                        canvas.rotate(-35f * dir, cx - r * 1.2f * dir, cy)
                        drawRectF2.set(cx - r * 1.2f, cy - r * 1.2f, cx + r * 1.2f, cy + r * 0.1f)
                        canvas.drawOval(drawRectF2, paint)
                    } finally {
                        canvas.restoreToCount(clamSave)
                    }

                    // Glowing pearl
                    paint.color = COLOR_PEARL_CREAM
                    canvas.drawCircle(cx, cy - r * 0.1f, r * 0.4f, paint)
                } else {
                    drawRectF2.set(cx - r * 1.2f, cy - r * 0.7f, cx + r * 1.2f, cy + r * 0.3f)
                    canvas.drawOval(drawRectF2, paint)
                }
            }
            12 -> { // Seahorse (Curled coral body bobbing)
                val seahorse = drawPath.apply {
                    reset()
                    // Head
                    moveTo(cx, cy - r * 1.2f)
                    quadTo(cx + r * 0.8f * dir, cy - r * 1.2f, cx + r * 0.9f * dir, cy - r * 0.7f)
                    lineTo(cx + r * 0.3f * dir, cy - r * 0.5f)
                    // Neck & curved belly
                    quadTo(cx - r * 0.4f * dir, cy, cx + r * 0.2f * dir, cy + r * 0.7f)
                    // Curled tail
                    quadTo(cx - r * 0.6f * dir, cy + r * 1.3f, cx - r * 0.2f * dir, cy + r * 0.9f)
                    close()
                }
                canvas.drawPath(seahorse, paint)

                // Back fin
                paint.color = COLOR_SEAHORSE_FIN
                val backFin = drawPath2.apply {
                    reset()
                    moveTo(cx - r * 0.2f * dir, cy - r * 0.2f)
                    lineTo(cx - r * 0.7f * dir, cy)
                    lineTo(cx - r * 0.2f * dir, cy + r * 0.4f)
                    close()
                }
                canvas.drawPath(backFin, paint)
            }
            16, 25 -> { // Squid / Giant Squid (pulsing arrow-like head + swaying tentacles)
                val wave = sin(fish.swimCycle.toDouble()).toFloat()

                // Draw arrow head (mantle/fins)
                val mantle = drawPath.apply {
                    reset()
                    moveTo(cx + r * dir, cy)
                    lineTo(cx - r * 0.4f * dir, cy - r * 0.7f)
                    lineTo(cx - r * 1.3f * dir, cy) // tip pointing backwards
                    lineTo(cx - r * 0.4f * dir, cy + r * 0.7f)
                    close()
                }
                canvas.drawPath(mantle, paint)

                // Swaying tentacles trailing behind
                paint.strokeWidth = r * 0.14f
                paint.style = Paint.Style.STROKE
                paint.color = fish.color
                val sway = wave * r * 0.25f
                for (i in -2..2) {
                    val ty = cy + i * (r * 0.25f)
                    val path = drawPath2.apply {
                        reset()
                        moveTo(cx - r * 0.3f * dir, ty)
                        quadTo(cx - r * dir + sway, ty + wave, cx - r * 1.7f * dir, ty + sway * 0.6f)
                    }
                    canvas.drawPath(path, paint)
                }
            }
            17 -> { // Octopus (Round head + crawling tentacles or jet trailing)
                val wave = sin(fish.swimCycle.toDouble()).toFloat()

                // Draw round head
                canvas.drawCircle(cx, cy - r * 0.2f, r * 0.8f, paint)

                paint.strokeWidth = r * 0.16f
                paint.style = Paint.Style.STROKE
                paint.color = fish.color

                if (fish.isStartled && now - fish.startleTime < 2000L) {
                    // Jetting: tentacles trailing behind in a tight stream
                    val jetWave = sin(fish.swimCycle.toDouble() * 1.5).toFloat() * r * 0.15f
                    for (i in -3..3) {
                        val ty = cy + i * (r * 0.12f)
                        val path = drawPath.apply {
                            reset()
                            moveTo(cx - r * 0.3f * dir, ty)
                            quadTo(cx - r * 0.9f * dir + jetWave, ty + jetWave, cx - r * 1.6f * dir, ty)
                        }
                        canvas.drawPath(path, paint)
                    }
                } else {
                    // Crawling on seabed: tentacles waving downwards onto the seabed floor
                    val crawlWave = wave * r * 0.2f
                    for (i in -3..3) {
                        val tx = cx + i * (r * 0.22f)
                        val path = drawPath.apply {
                            reset()
                            moveTo(tx, cy)
                            quadTo(tx + crawlWave, cy + r * 0.4f, tx + crawlWave * 1.6f, cy + r * 0.8f)
                        }
                        canvas.drawPath(path, paint)
                    }
                }
            }
            28 -> { // Lobster (Multi-size crimson carapace, jointed legs, animated chelae claws, whip antennae)
                val isLarge = fish.size >= 2
                val legCycle = fish.swimCycle * 3.2f
                val clawPinch = sin(fish.swimCycle.toDouble() * 1.6).toFloat() * (r * 0.12f)

                // 1. Walking legs (6 jointed pereiopods underneath)
                paint.strokeWidth = if (isLarge) 4.5f else 3f
                paint.style = Paint.Style.STROKE
                paint.color = COLOR_LOBSTER_JOINT // Deep shell joint color
                for (i in -1..2) {
                    val lx = cx + i * (r * 0.25f) * dir
                    val legWag = sin(legCycle + i * 1.1).toFloat() * (r * 0.2f)
                    val footX = lx - (r * 0.2f * dir) + legWag
                    val footY = cy + r * 0.75f
                    canvas.drawLine(lx, cy + r * 0.2f, (lx + footX) / 2f, cy + r * 0.5f, paint)
                    canvas.drawLine((lx + footX) / 2f, cy + r * 0.5f, footX, footY, paint)
                }

                // 2. Segmented fan tail
                paint.style = Paint.Style.FILL
                paint.color = fish.color
                for (i in 0..3) {
                    val tx = cx - i * (r * 0.32f) * dir
                    val tr = r * (0.95f - i * 0.14f)
                    drawRectF.set(tx - tr * 0.55f, cy - tr * 0.38f, tx + tr * 0.55f, cy + tr * 0.38f)
                    canvas.drawOval(drawRectF, paint)
                    // Shell seam line
                    paint.style = Paint.Style.STROKE
                    paint.color = COLOR_LOBSTER_JOINT
                    paint.strokeWidth = 2f
                    canvas.drawOval(drawRectF, paint)
                    paint.style = Paint.Style.FILL
                    paint.color = fish.color
                }

                // Tail fan (uropods)
                val tailEnd = cx - 3.8f * (r * 0.32f) * dir
                val fan = drawPath.apply {
                    reset()
                    moveTo(tailEnd, cy)
                    lineTo(tailEnd - r * 0.45f * dir, cy - r * 0.45f)
                    lineTo(tailEnd - r * 0.55f * dir, cy)
                    lineTo(tailEnd - r * 0.45f * dir, cy + r * 0.45f)
                    close()
                }
                canvas.drawPath(fan, paint)

                // 3. Main Cephalothorax (Body Carapace)
                drawRectF.set(cx - r * 0.45f, cy - r * 0.52f, cx + r * 0.65f, cy + r * 0.52f)
                canvas.drawOval(drawRectF, paint)
                paint.style = Paint.Style.STROKE
                paint.color = COLOR_LOBSTER_JOINT
                paint.strokeWidth = if (isLarge) 3f else 2f
                canvas.drawOval(drawRectF, paint)

                // 4. Large Crushing Chelae (Claws extending forward)
                paint.style = Paint.Style.FILL
                paint.color = fish.color
                val clawDist = r * 0.8f
                val clawW = r * 0.42f
                val clawH = r * 0.28f

                // Upper claw + pincer
                val upperClawX = cx + clawDist * dir
                val upperClawY = cy - r * 0.35f
                drawRectF.set(upperClawX - clawW * 0.5f, upperClawY - clawH * 0.5f, upperClawX + clawW * 0.5f, upperClawY + clawH * 0.5f)
                canvas.drawOval(drawRectF, paint)
                val pincer1 = drawPath2.apply {
                    reset()
                    moveTo(upperClawX + clawW * 0.3f * dir, upperClawY)
                    lineTo(upperClawX + clawW * 0.9f * dir, upperClawY - clawPinch - r * 0.15f)
                    lineTo(upperClawX + clawW * 0.5f * dir, upperClawY + r * 0.08f)
                    close()
                }
                canvas.drawPath(pincer1, paint)

                // Lower claw + pincer
                val lowerClawX = cx + clawDist * dir
                val lowerClawY = cy + r * 0.35f
                drawRectF2.set(lowerClawX - clawW * 0.5f, lowerClawY - clawH * 0.5f, lowerClawX + clawW * 0.5f, lowerClawY + clawH * 0.5f)
                canvas.drawOval(drawRectF2, paint)
                val pincer2 = drawPath3.apply {
                    reset()
                    moveTo(lowerClawX + clawW * 0.3f * dir, lowerClawY)
                    lineTo(lowerClawX + clawW * 0.9f * dir, lowerClawY + clawPinch + r * 0.15f)
                    lineTo(lowerClawX + clawW * 0.5f * dir, lowerClawY - r * 0.08f)
                    close()
                }
                canvas.drawPath(pincer2, paint)

                // 5. Long whip antennae
                paint.style = Paint.Style.STROKE
                paint.color = COLOR_TENDER_PINK
                paint.strokeWidth = if (isLarge) 3f else 2f
                val antWave = sin(fish.swimCycle.toDouble() * 0.8).toFloat() * (r * 0.25f)
                val ant1 = drawPath4.apply {
                    reset()
                    moveTo(cx + r * 0.6f * dir, cy - r * 0.2f)
                    quadTo(cx + r * 1.3f * dir, cy - r * 0.9f + antWave, cx + r * 1.8f * dir, cy - r * 0.7f + antWave)
                }
                canvas.drawPath(ant1, paint)
                val ant2 = drawPath5.apply {
                    reset()
                    moveTo(cx + r * 0.6f * dir, cy + r * 0.2f)
                    quadTo(cx + r * 1.3f * dir, cy + r * 0.9f + antWave, cx + r * 1.8f * dir, cy + r * 0.7f + antWave)
                }
                canvas.drawPath(ant2, paint)

                // 6. Stalked glowing eyes
                paint.style = Paint.Style.FILL
                paint.color = Color.BLACK
                canvas.drawCircle(cx + r * 0.45f * dir, cy - r * 0.25f, r * 0.10f, paint)
                canvas.drawCircle(cx + r * 0.45f * dir, cy + r * 0.25f, r * 0.10f, paint)
                paint.color = COLOR_BRIGHT_GOLD
                canvas.drawCircle(cx + r * 0.47f * dir, cy - r * 0.25f, r * 0.05f, paint)
                canvas.drawCircle(cx + r * 0.47f * dir, cy + r * 0.25f, r * 0.05f, paint)
            }
            29 -> { // Sea Snail (Coiled spiral shell + slow foot)
                if (fish.isStartled && now - fish.startleTime < 2500L) {
                    // Startled: Retracted. Only draw the shell!
                    paint.style = Paint.Style.FILL
                    paint.color = fish.color
                    canvas.drawCircle(cx, cy, r * 0.9f, paint)
                    paint.style = Paint.Style.STROKE
                    paint.color = COLOR_BROWN_DARK
                    paint.strokeWidth = r * 0.1f
                    canvas.drawCircle(cx, cy, r * 0.5f, paint)
                    canvas.drawCircle(cx, cy, r * 0.2f, paint)
                } else {
                    // Crawling Foot (flesh)
                    paint.style = Paint.Style.FILL
                    paint.color = COLOR_PEARL_CREAM // Light pale yellow
                    drawRectF.set(cx - r, cy, cx + r, cy + r * 0.4f)
                    canvas.drawOval(drawRectF, paint)
                    // Eye feelers
                    paint.strokeWidth = 2.5f
                    paint.style = Paint.Style.STROKE
                    canvas.drawLine(cx + r * 0.7f * dir, cy, cx + r * 0.9f * dir, cy - r * 0.3f, paint)

                    // Normal crawling shell
                    paint.style = Paint.Style.FILL
                    paint.color = fish.color
                    canvas.drawCircle(cx - r * 0.2f * dir, cy - r * 0.2f, r * 0.8f, paint)
                    // Spiral pattern lines
                    paint.style = Paint.Style.STROKE
                    paint.color = COLOR_BROWN_DARK
                    paint.strokeWidth = r * 0.1f
                    canvas.drawCircle(cx - r * 0.2f * dir, cy - r * 0.2f, r * 0.4f, paint)
                    canvas.drawCircle(cx - r * 0.2f * dir, cy - r * 0.2f, r * 0.15f, paint)
                }
            }
            30 -> { // Sea Slug / Nudibranch (Colorful foot + rhinophores + gill plume)
                paint.color = fish.color
                val bodyScaleX = if (fish.isStartled && now - fish.startleTime < 2500L) 0.7f else 1.1f
                val bodyScaleY = if (fish.isStartled && now - fish.startleTime < 2500L) 0.6f else 0.4f
                // Elongated body (contracted if startled)
                drawRectF.set(cx - r * bodyScaleX, cy - r * 0.3f, cx + r * bodyScaleX, cy + r * bodyScaleY)
                canvas.drawOval(drawRectF, paint)

                // Rhinophores (bright pink sensory horns)
                paint.color = COLOR_WARNING_RED
                drawRectF2.set(cx + r * 0.6f * bodyScaleX * dir - 2f, cy - r * 0.6f, cx + r * 0.6f * bodyScaleX * dir + 2f, cy)
                canvas.drawRect(drawRectF2, paint)
                canvas.drawCircle(cx + r * 0.6f * bodyScaleX * dir, cy - r * 0.6f, 4f, paint)

                // Gill plume (fluffy feather cluster at back)
                paint.color = COLOR_BRIGHT_GOLD // Yellow plume
                val wave = sin(fish.swimCycle.toDouble() * 0.5).toFloat() * 3f
                canvas.drawCircle(cx - r * 0.7f * bodyScaleX * dir, cy - r * 0.4f + wave, r * 0.3f, paint)
                canvas.drawCircle(cx - r * 0.5f * bodyScaleX * dir, cy - r * 0.3f + wave, r * 0.2f, paint)
            }
            31 -> { // Giant Isopod (Segmented flat shield bug)
                paint.color = fish.color
                if (fish.isStartled && now - fish.startleTime < 2500L) {
                    // Startled: Rolled up into a tight protective ball!
                    canvas.drawCircle(cx, cy, r * 0.85f, paint)
                    // Segment rings
                    paint.style = Paint.Style.STROKE
                    paint.color = COLOR_SHARK_GREY
                    paint.strokeWidth = 3f
                    drawRectF.set(cx - r * 0.7f, cy - r * 0.7f, cx + r * 0.7f, cy + r * 0.7f)
                    canvas.drawArc(drawRectF, 0f, 360f, false, paint)
                    drawRectF2.set(cx - r * 0.4f, cy - r * 0.4f, cx + r * 0.4f, cy + r * 0.4f)
                    canvas.drawArc(drawRectF2, 0f, 360f, false, paint)
                } else {
                    // Normal crawling segmented shell
                    drawRectF.set(cx - r * 1.1f, cy - r * 0.5f, cx + r * 1.1f, cy + r * 0.5f)
                    canvas.drawRoundRect(drawRectF, r * 0.2f, r * 0.2f, paint)
                    // Segments
                    paint.color = COLOR_SHARK_GREY
                    paint.strokeWidth = 3f
                    for (i in -3..3) {
                        val sx = cx + i * (r * 0.25f)
                        canvas.drawLine(sx, cy - r * 0.5f, sx, cy + r * 0.5f, paint)
                    }
                    // Tiny walking legs on bottom
                    paint.strokeWidth = 2f
                    for (i in -4..4) {
                        val lx = cx + i * (r * 0.2f)
                        canvas.drawLine(lx, cy + r * 0.4f, lx - 4f * dir, cy + r * 0.7f, paint)
                    }
                }
            }
            32 -> { // Golden Rainbow Reward Fish (flowing tail + sparkling star emissions)
                val hue = ((now / 4L) % 360L).toFloat()
                hsvTemp[0] = hue
                hsvTemp[1] = 0.9f
                hsvTemp[2] = 1f
                paint.color = Color.HSVToColor(hsvTemp)

                // Flowing body
                drawRectF.set(cx - r * 1.1f, cy - r * 0.6f, cx + r * 1.1f, cy + r * 0.6f)
                canvas.drawOval(drawRectF, paint)

                // Flowing large tail fin
                val tail = drawPath.apply {
                    reset()
                    moveTo(cx - r * dir, cy)
                    quadTo(cx - r * 1.8f * dir, cy - r * 0.9f, cx - r * 2.2f * dir, cy - r * 0.7f)
                    lineTo(cx - r * 2.2f * dir, cy + r * 0.7f)
                    quadTo(cx - r * 1.8f * dir, cy + r * 0.9f, cx - r * dir, cy)
                    close()
                }
                canvas.drawPath(tail, paint)

                // Sparkle particles
                if ((now / 150L) % 2L == 0L) {
                    paint.color = Color.WHITE
                    canvas.drawCircle(cx - r * 1.5f * dir, cy - r * 0.3f, 4f, paint)
                    canvas.drawCircle(cx - r * 1.7f * dir, cy + r * 0.4f, 3f, paint)
                }
            }
            33 -> { // Pufferfish / Blowfish (defensive spikes)
                if (fish.isStartled) {
                    // INFLATED STATE
                    val inflatedR = r * 1.5f

                    // Draw spikes first
                    paint.color = COLOR_PUFFER_SPIKE // Lighter yellow-green spikes
                    paint.strokeWidth = 3f
                    paint.style = Paint.Style.STROKE
                    for (angle in 0 until 360 step 20) {
                        val rad = Math.toRadians(angle.toDouble())
                        val cosR = cos(rad).toFloat()
                        val sinR = sin(rad).toFloat()
                        val sx = cx + inflatedR * cosR
                        val sy = cy + inflatedR * sinR
                        val ex = cx + (inflatedR + 12f) * cosR
                        val ey = cy + (inflatedR + 12f) * sinR
                        canvas.drawLine(sx, sy, ex, ey, paint)
                    }

                    // Inflated main body
                    paint.style = Paint.Style.FILL
                    paint.color = fish.color
                    canvas.drawCircle(cx, cy, inflatedR, paint)

                    // Cute big eyes
                    paint.color = Color.WHITE
                    canvas.drawCircle(cx + inflatedR * 0.4f * dir, cy - inflatedR * 0.2f, inflatedR * 0.25f, paint)
                    paint.color = Color.BLACK
                    canvas.drawCircle(cx + inflatedR * 0.4f * dir, cy - inflatedR * 0.2f, inflatedR * 0.12f, paint)

                    // Small tiny tail
                    paint.color = fish.color
                    val tailP = drawPath.apply {
                        reset()
                        moveTo(cx - inflatedR * dir, cy)
                        lineTo(cx - (inflatedR + 14f) * dir, cy - 8f)
                        lineTo(cx - (inflatedR + 14f) * dir, cy + 8f)
                        close()
                    }
                    canvas.drawPath(tailP, paint)
                } else {
                    // DEFLATED / NORMAL STATE
                    val deflatedR = r * 0.9f

                    // Draw small defensive spikes
                    paint.color = COLOR_PUFFER_SPIKE_LIGHT
                    paint.strokeWidth = 2f
                    paint.style = Paint.Style.STROKE
                    for (angle in 30..330 step 45) {
                        val rad = Math.toRadians(angle.toDouble())
                        val cosR = cos(rad).toFloat()
                        val sinR = sin(rad).toFloat()
                        val sx = cx + deflatedR * cosR
                        val sy = cy + deflatedR * sinR
                        val ex = cx + (deflatedR + 5f) * cosR
                        val ey = cy + (deflatedR + 5f) * sinR
                        canvas.drawLine(sx, sy, ex, ey, paint)
                    }

                    // Deflated body
                    paint.style = Paint.Style.FILL
                    paint.color = fish.color
                    drawRectF.set(cx - deflatedR, cy - deflatedR * 0.8f, cx + deflatedR, cy + deflatedR * 0.8f)
                    canvas.drawOval(drawRectF, paint)

                    // Tail
                    val tailP = drawPath.apply {
                        reset()
                        moveTo(cx - deflatedR * dir, cy)
                        lineTo(cx - deflatedR * 1.5f * dir, cy - deflatedR * 0.4f)
                        lineTo(cx - deflatedR * 1.5f * dir, cy + deflatedR * 0.4f)
                        close()
                    }
                    canvas.drawPath(tailP, paint)

                    // Normal eye
                    paint.color = Color.WHITE
                    canvas.drawCircle(cx + deflatedR * 0.5f * dir, cy - deflatedR * 0.2f, deflatedR * 0.22f, paint)
                    paint.color = Color.BLACK
                    canvas.drawCircle(cx + deflatedR * 0.5f * dir, cy - deflatedR * 0.2f, deflatedR * 0.1f, paint)
                }
            }
            34 -> { // Sea Mantis (Peacock Mantis Shrimp)
                val isLarge = fish.size >= 2
                val strikeCycle = fish.swimCycle * 3.5f
                val mdx = playerX - fish.x
                val mdy = playerY - fish.y
                val isLunging = (fish.behavior == 18) && (mdx * mdx + mdy * mdy < 210f * 210f)
                val clubSnap = if (isLunging) sin(strikeCycle * 2.0).toFloat() * (r * 0.45f) else 0f

                // 1. Underside Swimmerets (Fluttering pleopods)
                paint.style = Paint.Style.STROKE
                paint.color = COLOR_CYAN // Turquoise swimmerets
                paint.strokeWidth = if (isLarge) 3f else 2f
                for (i in -3..1) {
                    val sx = cx + i * (r * 0.28f) * dir
                    val flutter = sin(strikeCycle + i * 0.9).toFloat() * (r * 0.22f)
                    canvas.drawLine(sx, cy + r * 0.25f, sx - r * 0.15f * dir + flutter, cy + r * 0.65f, paint)
                }

                // 2. Abdomen Segments (Multi-layered iridescent armored plates)
                paint.style = Paint.Style.FILL
                for (i in 0..4) {
                    val segX = cx - i * (r * 0.30f) * dir
                    val segW = r * (0.90f - i * 0.10f)
                    val segH = r * 0.44f
                    paint.color = if (i % 2 == 0) COLOR_EMERALD else COLOR_MANTIS_BLUE
                    drawRectF.set(segX - segW * 0.5f, cy - segH * 0.5f, segX + segW * 0.5f, cy + segH * 0.5f)
                    canvas.drawRoundRect(drawRectF, r * 0.15f, r * 0.15f, paint)

                    // Golden segment rim
                    paint.style = Paint.Style.STROKE
                    paint.color = COLOR_BRIGHT_GOLD
                    paint.strokeWidth = 2f
                    canvas.drawRoundRect(drawRectF, r * 0.15f, r * 0.15f, paint)
                    paint.style = Paint.Style.FILL
                }

                // 3. Spiny Telson & Uropod Tail Fan
                val telsonX = cx - 4.5f * (r * 0.30f) * dir
                paint.color = COLOR_EMERALD
                val telson = drawPath.apply {
                    reset()
                    moveTo(telsonX, cy)
                    lineTo(telsonX - r * 0.55f * dir, cy - r * 0.55f)
                    lineTo(telsonX - r * 0.70f * dir, cy)
                    lineTo(telsonX - r * 0.55f * dir, cy + r * 0.55f)
                    close()
                }
                canvas.drawPath(telson, paint)
                // Glowing cyan eye spots on tail fan
                paint.color = COLOR_CYAN
                canvas.drawCircle(telsonX - r * 0.4f * dir, cy - r * 0.25f, r * 0.12f, paint)
                canvas.drawCircle(telsonX - r * 0.4f * dir, cy + r * 0.25f, r * 0.12f, paint)
                paint.color = Color.WHITE
                canvas.drawCircle(telsonX - r * 0.4f * dir, cy - r * 0.25f, r * 0.05f, paint)
                canvas.drawCircle(telsonX - r * 0.4f * dir, cy + r * 0.25f, r * 0.05f, paint)

                // 4. Cephalothorax (Front carapace & Head shield)
                paint.color = COLOR_EMERALD // Vivid green shield
                drawRectF.set(cx - r * 0.35f, cy - r * 0.48f, cx + r * 0.65f, cy + r * 0.48f)
                canvas.drawRoundRect(drawRectF, r * 0.2f, r * 0.2f, paint)
                paint.style = Paint.Style.STROKE
                paint.color = COLOR_BRIGHT_GOLD
                paint.strokeWidth = 2.5f
                canvas.drawRoundRect(drawRectF, r * 0.2f, r * 0.2f, paint)

                // 5. Massive Folded Raptorial Dactyl Clubs (Smashers)
                paint.style = Paint.Style.FILL
                val clubBaseX = cx + r * 0.35f * dir
                val clubBaseY = cy + r * 0.18f
                val clubEndX = clubBaseX + (r * 0.55f + clubSnap) * dir
                val clubEndY = clubBaseY - r * 0.12f

                // Arm segment
                paint.color = COLOR_MANTIS_ARM // Blaze Orange
                paint.strokeWidth = if (isLarge) 5.5f else 4f
                paint.style = Paint.Style.STROKE
                canvas.drawLine(clubBaseX, clubBaseY, clubBaseX + r * 0.2f * dir, clubBaseY + r * 0.2f, paint)
                canvas.drawLine(clubBaseX + r * 0.2f * dir, clubBaseY + r * 0.2f, clubEndX, clubEndY, paint)

                // Heavy Hammer Dactyl Bulb (Club head)
                paint.style = Paint.Style.FILL
                paint.color = COLOR_WARNING_RED // Ruby Red Smasher Bulb
                canvas.drawCircle(clubEndX, clubEndY, if (isLarge) r * 0.24f else r * 0.18f, paint)
                paint.color = COLOR_CYAN // Cyan impact tip
                canvas.drawCircle(clubEndX + r * 0.06f * dir, clubEndY - r * 0.04f, if (isLarge) r * 0.12f else r * 0.09f, paint)

                // Antennal scales
                val antScale = drawPath2.apply {
                    reset()
                    moveTo(cx + r * 0.5f * dir, cy - r * 0.1f)
                    quadTo(cx + r * 0.95f * dir, cy - r * 0.45f, cx + r * 1.15f * dir, cy - r * 0.25f)
                    lineTo(cx + r * 0.7f * dir, cy)
                    close()
                }
                paint.color = COLOR_CYAN
                canvas.drawPath(antScale, paint)

                // 6. Stalked 3D Mobile Eyes
                val eyeStalkX = cx + r * 0.60f * dir
                val eyeStalkY = cy - r * 0.35f
                paint.style = Paint.Style.STROKE
                paint.color = COLOR_EMERALD
                paint.strokeWidth = 3f
                canvas.drawLine(cx + r * 0.45f * dir, cy - r * 0.2f, eyeStalkX, eyeStalkY, paint)

                paint.style = Paint.Style.FILL
                paint.color = COLOR_WARNING_RED // Glowing ruby eye
                canvas.drawCircle(eyeStalkX, eyeStalkY, r * 0.18f, paint)
                paint.color = Color.BLACK
                canvas.drawRect(eyeStalkX - r * 0.18f, eyeStalkY - 2f, eyeStalkX + r * 0.18f, eyeStalkY + 2f, paint)
                canvas.drawCircle(eyeStalkX + r * 0.05f * dir, eyeStalkY, r * 0.07f, paint)
                paint.color = Color.WHITE
                canvas.drawCircle(eyeStalkX + r * 0.07f * dir, eyeStalkY - r * 0.05f, r * 0.04f, paint)
            }
            18 -> { // Dolphin
                val tailYOffset = sin(fish.swimCycle.toDouble() * 0.7).toFloat() * r * 0.35f

                // 1. Sleek Torpedo Body
                paint.color = fish.color
                drawRectF.set(cx - r * 1.1f, cy - r * 0.45f, cx + r * 1.1f, cy + r * 0.45f)
                if (mouthOpen) {
                    val sweepAngle = 295f
                    val startAngle = if (facingRight) 32f else 212f
                    val path = drawPath.apply {
                        reset()
                        addArc(drawRectF, startAngle, sweepAngle)
                        lineTo(cx, cy)
                        close()
                    }
                    canvas.drawPath(path, paint)
                } else {
                    canvas.drawOval(drawRectF, paint)
                }

                // Rostrum Snout (Beak)
                val beak = drawPath2.apply {
                    reset()
                    moveTo(cx + r * 1.0f * dir, cy - r * 0.1f)
                    lineTo(cx + r * 1.5f * dir, cy + r * 0.05f)
                    lineTo(cx + r * 0.9f * dir, cy + r * 0.2f)
                    close()
                }
                canvas.drawPath(beak, paint)

                // 2. Tall Curved Dorsal Fin
                val dorsal = drawPath3.apply {
                    reset()
                    moveTo(cx - r * 0.2f * dir, cy - r * 0.4f)
                    quadTo(cx - r * 0.6f * dir, cy - r * 0.95f, cx - r * 0.7f * dir, cy - r * 0.85f)
                    quadTo(cx - r * 0.4f * dir, cy - r * 0.5f, cx + r * 0.2f * dir, cy - r * 0.4f)
                    close()
                }
                canvas.drawPath(dorsal, paint)

                // 3. Pec Flippers
                val pec = drawPath4.apply {
                    reset()
                    moveTo(cx + r * 0.15f * dir, cy + r * 0.2f)
                    lineTo(cx - r * 0.25f * dir, cy + r * 0.7f)
                    lineTo(cx - r * 0.35f * dir, cy + r * 0.3f)
                    close()
                }
                canvas.drawPath(pec, paint)

                // 4. Horizontal Flukes (Tail flips UP and DOWN)
                val tx = cx - r * 1.1f * dir
                val ty = cy + tailYOffset
                val fluke = drawPath5.apply {
                    reset()
                    moveTo(tx, ty)
                    lineTo(tx - r * 0.4f * dir, ty - r * 0.5f)
                    lineTo(tx - r * 0.5f * dir, ty)
                    lineTo(tx - r * 0.4f * dir, ty + r * 0.5f)
                    close()
                }
                canvas.drawPath(fluke, paint)

                // Connect body to flukes
                val stock = drawPath2.apply {
                    reset()
                    moveTo(cx - r * 0.5f * dir, cy - r * 0.2f)
                    quadTo(cx - r * 0.9f * dir, cy + tailYOffset * 0.5f, tx, ty)
                    lineTo(tx, ty + r * 0.1f)
                    quadTo(cx - r * 0.9f * dir, cy + r * 0.2f + tailYOffset * 0.5f, cx - r * 0.5f * dir, cy + r * 0.2f)
                    close()
                }
                canvas.drawPath(stock, paint)

                // 5. Cute Eye with white highlight
                paint.color = Color.BLACK
                canvas.drawCircle(cx + r * 0.65f * dir, cy - r * 0.15f, r * 0.08f, paint)
                paint.color = Color.WHITE
                canvas.drawCircle(cx + r * 0.67f * dir, cy - r * 0.17f, r * 0.025f, paint)
            }
            19 -> { // Sea Turtle (Oval green shell + flippers swimming)
                paint.color = COLOR_GREEN // Darker green flippers
                val flipperAngle = sin(fish.swimCycle.toDouble() * 0.5).toFloat() * 30f

                // Front Flipper
                val frontFlipperSave = canvas.save()
                try {
                    canvas.translate(cx + r * 0.4f * dir, cy - r * 0.3f)
                    canvas.rotate(flipperAngle * dir)
                    drawRectF.set(-r * 0.7f, -r * 0.2f, r * 0.7f, r * 0.2f)
                    canvas.drawOval(drawRectF, paint)
                } finally {
                    canvas.restoreToCount(frontFlipperSave)
                }

                // Back Flipper
                val backFlipperSave = canvas.save()
                try {
                    canvas.translate(cx - r * 0.6f * dir, cy + r * 0.3f)
                    canvas.rotate(-flipperAngle * dir)
                    drawRectF.set(-r * 0.5f, -r * 0.15f, r * 0.5f, r * 0.15f)
                    canvas.drawOval(drawRectF, paint)
                } finally {
                    canvas.restoreToCount(backFlipperSave)
                }

                // Shell
                paint.color = fish.color
                paint.style = Paint.Style.FILL
                drawRectF.set(cx - r, cy - r * 0.6f, cx + r, cy + r * 0.6f)
                canvas.drawOval(drawRectF, paint)

                // Shell patterns
                paint.color = COLOR_TURTLE_SHELL_DARK
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = r * 0.1f
                drawRectF.set(cx - r * 0.7f, cy - r * 0.4f, cx + r * 0.7f, cy + r * 0.4f)
                canvas.drawOval(drawRectF, paint)

                // Head
                paint.color = COLOR_GREEN
                paint.style = Paint.Style.FILL
                if (mouthOpen) {
                    val sweepAngle = 295f
                    val startAngle = if (facingRight) 32f else 212f
                    drawRectF.set(cx + r * 1.1f * dir - r * 0.3f, cy - r * 0.1f - r * 0.3f, cx + r * 1.1f * dir + r * 0.3f, cy - r * 0.1f + r * 0.3f)
                    val path = drawPath.apply {
                        reset()
                        addArc(drawRectF, startAngle, sweepAngle)
                        lineTo(cx + r * 1.1f * dir, cy - r * 0.1f)
                        close()
                    }
                    canvas.drawPath(path, paint)
                } else {
                    canvas.drawCircle(cx + r * 1.1f * dir, cy - r * 0.1f, r * 0.3f, paint)
                }

                // Eye
                paint.color = Color.BLACK
                canvas.drawCircle(cx + r * 1.18f * dir, cy - r * 0.15f, r * 0.07f, paint)
                paint.color = Color.WHITE
                canvas.drawCircle(cx + r * 1.2f * dir, cy - r * 0.17f, r * 0.02f, paint)
            }
            20 -> { // Stingray (Grey diamond body gliding + thin tail, symmetric mouth opening)
                val rayPath = drawPath.apply {
                    reset()
                    moveTo(cx, cy - r * 0.8f)
                    if (mouthOpen) {
                        lineTo(cx + r * 0.5f * dir, cy - r * 0.2f)
                        lineTo(cx + r * 0.1f * dir, cy)
                        lineTo(cx + r * 0.5f * dir, cy + r * 0.2f)
                    } else {
                        lineTo(cx + r * dir, cy)
                    }
                    lineTo(cx, cy + r * 0.8f)
                    lineTo(cx - r * dir, cy)
                    close()
                }
                canvas.drawPath(rayPath, paint)
                // Whip tail
                paint.strokeWidth = 3f
                paint.style = Paint.Style.STROKE
                paint.color = COLOR_RAY_TAIL
                canvas.drawLine(cx - r * dir, cy, cx - r * 1.8f * dir, cy + r * 0.2f, paint)
            }
            21 -> { // Swordfish (Silver sleek + long sword beak)
                paint.color = COLOR_BLUE_GREY
                val sword = drawPath.apply {
                    reset()
                    moveTo(cx + r * 0.8f * dir, cy)
                    lineTo(cx + r * 1.9f * dir, cy)
                    lineTo(cx + r * 0.7f * dir, cy + r * 0.1f)
                    close()
                }
                canvas.drawPath(sword, paint)

                // Sleek body
                paint.color = fish.color
                drawRectF.set(cx - r, cy - r * 0.4f, cx + r, cy + r * 0.4f)
                if (mouthOpen) {
                    val sweepAngle = 295f
                    val startAngle = if (facingRight) 32f else 212f
                    val path = drawPath2.apply {
                        reset()
                        addArc(drawRectF, startAngle, sweepAngle)
                        lineTo(cx, cy)
                        close()
                    }
                    canvas.drawPath(path, paint)
                } else {
                    canvas.drawOval(drawRectF, paint)
                }

                // Tail
                val tailP = drawPath3.apply {
                    reset()
                    moveTo(cx - r * 0.8f * dir, cy)
                    lineTo(cx - r * 1.35f * dir, cy - r * 0.7f)
                    lineTo(cx - r * 1.35f * dir, cy + r * 0.7f)
                    close()
                }
                canvas.drawPath(tailP, paint)
            }
            22 -> { // Great White Shark
                paint.color = COLOR_STEEL_SILVER // White underbelly
                drawRectF.set(cx - r, cy, cx + r, cy + r * 0.45f)
                canvas.drawOval(drawRectF, paint)

                paint.color = fish.color // Dark Slate Grey top
                drawRectF2.set(cx - r, cy - r * 0.45f, cx + r, cy + r * 0.2f)
                if (mouthOpen) {
                    val sweepAngle = 295f
                    val startAngle = if (facingRight) 32f else 212f
                    val path = drawPath.apply {
                        reset()
                        addArc(drawRectF2, startAngle, sweepAngle)
                        lineTo(cx, cy)
                        close()
                    }
                    canvas.drawPath(path, paint)
                } else {
                    canvas.drawOval(drawRectF2, paint)
                }

                // Pointed predatory head snout
                val snout = drawPath2.apply {
                    reset()
                    moveTo(cx + r * 0.6f * dir, cy - r * 0.35f)
                    lineTo(cx + r * 1.3f * dir, cy - r * 0.1f)
                    lineTo(cx + r * 0.6f * dir, cy + r * 0.15f)
                    close()
                }
                canvas.drawPath(snout, paint)

                // 2. Gill Slits
                paint.color = COLOR_SLATE_DARK
                paint.strokeWidth = r * 0.04f
                paint.style = Paint.Style.STROKE
                val gx = cx + r * 0.2f * dir
                canvas.drawLine(gx, cy - r * 0.15f, gx, cy + r * 0.1f, paint)
                canvas.drawLine(gx - r * 0.12f * dir, cy - r * 0.12f, gx - r * 0.12f * dir, cy + r * 0.08f, paint)
                canvas.drawLine(gx - r * 0.24f * dir, cy - r * 0.09f, gx - r * 0.24f * dir, cy + r * 0.06f, paint)
                paint.style = Paint.Style.FILL

                // 3. Sharp Triangular Dorsal Fin
                paint.color = fish.color
                val dorsal = drawPath3.apply {
                    reset()
                    moveTo(cx - r * 0.3f * dir, cy - r * 0.35f)
                    lineTo(cx - r * 0.7f * dir, cy - r * 1.0f)
                    lineTo(cx + r * 0.1f * dir, cy - r * 0.35f)
                    close()
                }
                canvas.drawPath(dorsal, paint)

                // 4. Sharp Heterocercal Tail Fin
                val tx = cx - r * 0.9f * dir
                val tail = drawPath4.apply {
                    reset()
                    moveTo(tx, cy)
                    lineTo(cx - r * 1.5f * dir, cy - r * 0.8f)
                    lineTo(cx - r * 1.2f * dir, cy)
                    lineTo(cx - r * 1.4f * dir, cy + r * 0.5f)
                    close()
                }
                canvas.drawPath(tail, paint)

                // 5. Pectoral Fin
                val pec = drawPath5.apply {
                    reset()
                    moveTo(cx + r * 0.1f * dir, cy + r * 0.1f)
                    lineTo(cx - r * 0.4f * dir, cy + r * 0.65f)
                    lineTo(cx - r * 0.4f * dir, cy + r * 0.25f)
                    close()
                }
                canvas.drawPath(pec, paint)

                // 6. Eye
                paint.color = Color.BLACK
                canvas.drawCircle(cx + r * 0.7f * dir, cy - r * 0.18f, r * 0.07f, paint)
                paint.color = Color.WHITE
                canvas.drawCircle(cx + r * 0.72f * dir, cy - r * 0.2f, r * 0.025f, paint)

                // 7. Sharp white teeth inside open mouth
                if (mouthOpen) {
                    paint.color = Color.WHITE
                    val mx = cx + r * 0.8f * dir
                    val teeth = drawPath.apply {
                        reset()
                        moveTo(mx - 8f * dir, cy + 2f)
                        lineTo(mx - 2f * dir, cy + 8f)
                        lineTo(mx + 4f * dir, cy + 2f)
                        close()
                    }
                    canvas.drawPath(teeth, paint)
                }
            }
            23 -> { // Killer Whale / Orca
                val tailYOffset = sin(fish.swimCycle.toDouble() * 0.7).toFloat() * r * 0.2f

                // 1. White underbelly
                paint.color = Color.WHITE
                drawRectF.set(cx - r, cy, cx + r, cy + r * 0.5f)
                canvas.drawOval(drawRectF, paint)

                // 2. Main Jet-Black Body
                paint.color = fish.color // Black
                drawRectF3.set(cx - r, cy - r * 0.55f, cx + r, cy + r * 0.15f)
                if (mouthOpen) {
                    val sweepAngle = 295f
                    val startAngle = if (facingRight) 32f else 212f
                    val path = drawPath.apply {
                        reset()
                        addArc(drawRectF3, startAngle, sweepAngle)
                        lineTo(cx, cy)
                        close()
                    }
                    canvas.drawPath(path, paint)
                } else {
                    canvas.drawOval(drawRectF3, paint)
                }

                // Head/Snout (Blunt and rounded)
                val head = drawPath2.apply {
                    reset()
                    moveTo(cx + r * 0.5f * dir, cy - r * 0.45f)
                    quadTo(cx + r * 1.2f * dir, cy - r * 0.25f, cx + r * 1.1f * dir, cy + r * 0.1f)
                    lineTo(cx + r * 0.5f * dir, cy + r * 0.15f)
                    close()
                }
                canvas.drawPath(head, paint)

                // White Eye Patch (drawn AFTER black body and normalized for left/right orientation)
                paint.color = Color.WHITE
                setNormalizedRectF(drawRectF2, cx + r * 0.25f * dir, cy - r * 0.35f, cx + r * 0.6f * dir, cy - r * 0.15f)
                canvas.drawOval(drawRectF2, paint)

                // 3. Massive Tall Dorsal Fin
                paint.color = fish.color
                val dorsal = drawPath3.apply {
                    reset()
                    moveTo(cx - r * 0.2f * dir, cy - r * 0.4f)
                    lineTo(cx - r * 0.5f * dir, cy - r * 1.2f)
                    lineTo(cx + r * 0.2f * dir, cy - r * 0.4f)
                    close()
                }
                canvas.drawPath(dorsal, paint)

                // 4. Horizontal Fluke (Tail flips UP and DOWN)
                val tx = cx - r * 1.0f * dir
                val ty = cy + tailYOffset
                val fluke = drawPath4.apply {
                    reset()
                    moveTo(tx, ty)
                    lineTo(tx - r * 0.4f * dir, ty - r * 0.6f)
                    lineTo(tx - r * 0.5f * dir, ty)
                    lineTo(tx - r * 0.4f * dir, ty + r * 0.6f)
                    close()
                }
                canvas.drawPath(fluke, paint)

                // Connect body to fluke
                val stock = drawPath5.apply {
                    reset()
                    moveTo(cx - r * 0.5f * dir, cy - r * 0.2f)
                    quadTo(cx - r * 0.8f * dir, cy + tailYOffset * 0.5f, tx, ty)
                    lineTo(tx, ty + r * 0.1f)
                    quadTo(cx - r * 0.8f * dir, cy + r * 0.2f + tailYOffset * 0.5f, cx - r * 0.5f * dir, cy + r * 0.2f)
                    close()
                }
                canvas.drawPath(stock, paint)

                // 5. Eye (drawn in black)
                paint.color = Color.BLACK
                canvas.drawCircle(cx + r * 0.65f * dir, cy - r * 0.1f, r * 0.08f, paint)
                paint.color = Color.WHITE
                canvas.drawCircle(cx + r * 0.67f * dir, cy - r * 0.12f, r * 0.025f, paint)
            }
            24 -> { // Giant Blue Whale
                paint.color = fish.color
                drawRectF.set(cx - r, cy - r * 0.55f, cx + r, cy + r * 0.55f)
                if (mouthOpen) {
                    val sweepAngle = 295f
                    val startAngle = if (facingRight) 32f else 212f
                    val path = drawPath.apply {
                        reset()
                        addArc(drawRectF, startAngle, sweepAngle)
                        lineTo(cx, cy)
                        close()
                    }
                    canvas.drawPath(path, paint)
                } else {
                    canvas.drawRoundRect(drawRectF, r * 0.25f, r * 0.25f, paint)
                }

                // Giant tail fin
                val tailP = drawPath2.apply {
                    reset()
                    moveTo(cx - r * 0.8f * dir, cy)
                    lineTo(cx - r * 1.4f * dir, cy - r * 0.6f)
                    lineTo(cx - r * 1.4f * dir, cy + r * 0.6f)
                    close()
                }
                canvas.drawPath(tailP, paint)

                // Small dorsal fin (top)
                val finP = drawPath3.apply {
                    reset()
                    moveTo(cx - r * 0.2f * dir, cy - r * 0.45f)
                    lineTo(cx - r * 0.4f * dir, cy - r * 0.7f)
                    lineTo(cx + r * 0.1f * dir, cy - r * 0.45f)
                    close()
                }
                canvas.drawPath(finP, paint)

                // Eye
                val eyeX = cx + r * 0.65f * dir
                val eyeY = cy - r * 0.18f
                paint.color = Color.BLACK
                canvas.drawCircle(eyeX, eyeY, r * 0.08f, paint)
            }
            26 -> { // Sea Monster (Serpentine dragon body with spikes)
                val wave = sin(fish.swimCycle.toDouble() * 0.6).toFloat() * r * 0.3f
                paint.color = fish.color
                drawRectF.set(cx - r * 0.8f, cy - r * 0.8f, cx + r * 0.8f, cy + r * 0.8f)
                if (mouthOpen) {
                    val sweepAngle = 295f
                    val startAngle = if (facingRight) 32f else 212f
                    val path = drawPath.apply {
                        reset()
                        addArc(drawRectF, startAngle, sweepAngle)
                        lineTo(cx, cy)
                        close()
                    }
                    canvas.drawPath(path, paint)
                } else {
                    canvas.drawCircle(cx, cy, r * 0.8f, paint)
                }
                canvas.drawCircle(cx - r * 0.7f * dir, cy + wave, r * 0.7f, paint)
                canvas.drawCircle(cx - r * 1.4f * dir, cy - wave, r * 0.5f, paint)

                // Tail fin
                val tailP = drawPath2.apply {
                    reset()
                    moveTo(cx - r * 1.6f * dir, cy - wave)
                    lineTo(cx - r * 2.2f * dir, cy - wave - r * 0.4f)
                    lineTo(cx - r * 2.2f * dir, cy - wave + r * 0.4f)
                    close()
                }
                canvas.drawPath(tailP, paint)

                // Back spikes
                paint.color = COLOR_CRIMSON_RED // Red spikes
                val spike = drawPath3.apply {
                    reset()
                    moveTo(cx - r * 0.2f * dir, cy - r * 0.8f)
                    lineTo(cx - r * 0.4f * dir, cy - r * 1.2f)
                    lineTo(cx - r * 0.6f * dir, cy - r * 0.7f)
                    close()
                }
                canvas.drawPath(spike, paint)

                // Glowing red eye
                paint.color = Color.RED
                canvas.drawCircle(cx + r * 0.4f * dir, cy - r * 0.2f, r * 0.12f, paint)
            }
            27 -> { // Electric Eel (reuses hoisted eelNodeX/Y/R buffers, zero per-frame allocations)
                val numNodes = eelNodeX.size
                val nodeX = eelNodeX
                val nodeY = eelNodeY
                val nodeR = eelNodeR

                val cycle = fish.swimCycle.toDouble()

                // Supercharge surge cycle: every 2.4s, surge for 0.7s
                val surgePhase = ((now / 100L) % 24L).toInt()
                val isSurging = surgePhase >= 17

                // Compute spine node positions and radii
                for (i in 0 until numNodes) {
                    val t = i.toFloat() / (numNodes - 1)
                    nodeX[i] = cx - i * (r * 0.22f) * dir
                    val waveAmp = r * (0.08f + 0.38f * t)
                    nodeY[i] = cy + sin(cycle * 1.15 - i * 0.48).toFloat() * waveAmp

                    nodeR[i] = when (i) {
                        0 -> r * 0.38f
                        1 -> r * 0.42f
                        in 2..5 -> r * (0.40f - (i - 2) * 0.015f)
                        in 6..10 -> r * (0.35f - (i - 6) * 0.035f)
                        11 -> r * 0.18f
                        12 -> r * 0.11f
                        else -> r * 0.05f
                    }
                }

                // 1. Continuous Undulating Ventral/Anal Ribbon Fin
                paint.reset()
                paint.isAntiAlias = true
                paint.style = Paint.Style.FILL
                paint.color = if (isSurging) COLOR_EEL_FIN_SURGE else COLOR_EEL_FIN_NORMAL
                val ribbonFin = drawPath.apply {
                    reset()
                    moveTo(nodeX[1], nodeY[1] + nodeR[1] * 0.8f)
                    for (i in 2 until numNodes) {
                        val finWave = sin(cycle * 2.6 - i * 0.65).toFloat() * (r * 0.15f)
                        val finDepth = nodeR[i] * 1.35f + finWave
                        lineTo(nodeX[i], nodeY[i] + finDepth)
                    }
                    for (i in (numNodes - 1) downTo 1) {
                        lineTo(nodeX[i], nodeY[i] + nodeR[i] * 0.7f)
                    }
                    close()
                }
                canvas.drawPath(ribbonFin, paint)

                // Fin ribbon edge glow
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 2.5f
                paint.color = if (isSurging) Color.WHITE else COLOR_CYAN
                val ribbonEdge = drawPath2.apply {
                    reset()
                    moveTo(nodeX[1], nodeY[1] + nodeR[1] * 0.8f)
                    for (i in 2 until numNodes) {
                        val finWave = sin(cycle * 2.6 - i * 0.65).toFloat() * (r * 0.15f)
                        val finDepth = nodeR[i] * 1.35f + finWave
                        lineTo(nodeX[i], nodeY[i] + finDepth)
                    }
                }
                canvas.drawPath(ribbonEdge, paint)

                // 2. Smooth Continuous Serpentine Body Envelope
                paint.style = Paint.Style.FILL
                val bodyDark = COLOR_EEL_NAVY
                val bellyColor = if (isSurging) COLOR_SPARK_YELLOW else COLOR_GOLD_YELLOW

                for (i in (numNodes - 1) downTo 0) {
                    paint.color = bodyDark
                    canvas.drawCircle(nodeX[i], nodeY[i], nodeR[i], paint)

                    paint.color = bellyColor
                    canvas.drawCircle(nodeX[i], nodeY[i] + nodeR[i] * 0.35f, nodeR[i] * 0.65f, paint)
                }

                // Connect segments with smooth interpolated hull
                val bodyHull = drawPath3.apply {
                    reset()
                    moveTo(nodeX[0], nodeY[0] - nodeR[0])
                    for (i in 1 until numNodes) {
                        val prevX = nodeX[i - 1]
                        val prevY = nodeY[i - 1] - nodeR[i - 1]
                        val curX = nodeX[i]
                        val curY = nodeY[i] - nodeR[i]
                        quadTo((prevX + curX) / 2f, (prevY + curY) / 2f, curX, curY)
                    }
                    lineTo(nodeX[numNodes - 1], nodeY[numNodes - 1] + nodeR[numNodes - 1])
                    for (i in (numNodes - 2) downTo 0) {
                        val prevX = nodeX[i + 1]
                        val prevY = nodeY[i + 1] + nodeR[i + 1]
                        val curX = nodeX[i]
                        val curY = nodeY[i] + nodeR[i]
                        quadTo((prevX + curX) / 2f, (prevY + curY) / 2f, curX, curY)
                    }
                    close()
                }
                paint.color = bodyDark
                canvas.drawPath(bodyHull, paint)

                // 3. Lateral-Line Bioluminescent Electro-Receptor Organ Nodes
                paint.style = Paint.Style.FILL
                val organColor = if (isSurging) COLOR_CYAN else COLOR_SPARK_YELLOW
                val chevronColor = if (isSurging) COLOR_EEL_CHEVRON_SURGE else COLOR_EEL_CHEVRON
                for (i in 1 until (numNodes - 1)) {
                    val pulse = (sin(cycle * 3.0 - i * 0.8) * 0.5 + 0.5).toFloat()
                    val dotAlpha = if (isSurging) 255 else (140 + (115 * pulse).toInt()).coerceIn(0, 255)
                    paint.color = organColor
                    paint.alpha = dotAlpha

                    val lx = nodeX[i]
                    val ly = nodeY[i] - nodeR[i] * 0.05f
                    val dotSize = (nodeR[i] * 0.28f * (0.7f + 0.5f * pulse)).coerceAtLeast(2.5f)
                    canvas.drawCircle(lx, ly, dotSize, paint)

                    if (i % 2 == 0) {
                        paint.strokeWidth = 2f
                        paint.style = Paint.Style.STROKE
                        paint.color = chevronColor
                        canvas.drawLine(lx, ly - nodeR[i] * 0.6f, lx - r * 0.06f * dir, ly + nodeR[i] * 0.6f, paint)
                        paint.style = Paint.Style.FILL
                    }
                }

                // 4. Predatory Sinuous Eel Head
                val hx = nodeX[0]
                val hy = nodeY[0]
                val hr = nodeR[0]

                paint.color = bodyDark
                paint.style = Paint.Style.FILL
                val snout = drawPath4.apply {
                    reset()
                    moveTo(hx, hy - hr * 0.9f)
                    lineTo(hx + hr * 1.5f * dir, hy - hr * 0.2f)
                    lineTo(hx + hr * 0.9f * dir, hy + hr * 0.1f)
                    lineTo(hx + hr * 1.35f * dir, hy + hr * 0.45f)
                    lineTo(hx, hy + hr * 0.9f)
                    close()
                }
                canvas.drawPath(snout, paint)

                // Sharp white needle teeth in open jaw
                paint.color = Color.WHITE
                paint.strokeWidth = 2f
                canvas.drawLine(hx + hr * 1.2f * dir, hy - hr * 0.15f, hx + hr * 1.15f * dir, hy + hr * 0.05f, paint)
                canvas.drawLine(hx + hr * 1.35f * dir, hy - hr * 0.18f, hx + hr * 1.3f * dir, hy, paint)
                canvas.drawLine(hx + hr * 1.1f * dir, hy + hr * 0.35f, hx + hr * 1.15f * dir, hy + hr * 0.15f, paint)

                // Glowing Electric Predator Eye
                val eyeX = hx + hr * 0.55f * dir
                val eyeY = hy - hr * 0.32f
                paint.color = Color.BLACK
                paint.style = Paint.Style.FILL
                canvas.drawCircle(eyeX, eyeY, hr * 0.30f, paint)
                paint.color = if (isSurging) COLOR_CYAN else COLOR_BRIGHT_GOLD
                canvas.drawCircle(eyeX, eyeY, hr * 0.24f, paint)
                paint.color = Color.BLACK
                paint.strokeWidth = 2.2f
                canvas.drawLine(eyeX, eyeY - hr * 0.2f, eyeX, eyeY + hr * 0.2f, paint)
                paint.color = Color.WHITE
                canvas.drawCircle(eyeX - hr * 0.06f * dir, eyeY - hr * 0.08f, hr * 0.08f, paint)

                // Nasal Barbels
                paint.color = COLOR_GOLD_YELLOW
                paint.strokeWidth = 2f
                paint.style = Paint.Style.STROKE
                canvas.drawLine(hx + hr * 1.4f * dir, hy - hr * 0.22f, hx + hr * 1.75f * dir, hy - hr * 0.35f, paint)
                canvas.drawLine(hx + hr * 1.3f * dir, hy + hr * 0.42f, hx + hr * 1.65f * dir, hy + hr * 0.55f, paint)

                // 5. Dynamic Branched Lightning Arcs & Electric Plasma Discharge
                paint.isAntiAlias = true
                paint.style = Paint.Style.STROKE

                val boltCount = if (isSurging) 5 else 2
                for (b in 0 until boltCount) {
                    val startNodeIdx = ((now / 80L + b * 4L) % (numNodes - 2)).toInt()
                    val sx = nodeX[startNodeIdx]
                    val sy = nodeY[startNodeIdx]

                    val arcPath = drawPath5.apply {
                        reset()
                        moveTo(sx, sy)
                        var curX = sx
                        var curY = sy
                        val arcLength = r * (if (isSurging) 0.9f else 0.55f)
                        val segments = 4
                        val angle = ((now * 0.01 + b * 1.3) % (Math.PI * 2)).toFloat()
                        val dxArc = cos(angle) * (arcLength / segments)
                        val dyArc = sin(angle) * (arcLength / segments)

                        for (s in 1..segments) {
                            val jitterX = (sin((now + s * 37L + b * 91L) * 0.05) * r * 0.18f).toFloat()
                            val jitterY = (cos((now + s * 53L + b * 67L) * 0.05) * r * 0.18f).toFloat()
                            curX += dxArc + jitterX
                            curY += dyArc + jitterY
                            lineTo(curX, curY)
                        }
                    }

                    paint.strokeWidth = if (isSurging) 4.5f else 3f
                    paint.color = if (b % 2 == 0) COLOR_CYAN else COLOR_SPARK_YELLOW
                    canvas.drawPath(arcPath, paint)

                    paint.strokeWidth = 1.8f
                    paint.color = Color.WHITE
                    canvas.drawPath(arcPath, paint)
                }

                if (isSurging) {
                    val surgeRadius = r * 1.35f + 8f * sin(now / 50.0).toFloat()
                    paint.strokeWidth = 3f
                    paint.color = COLOR_EEL_SURGE_RING
                    canvas.drawCircle(hx - r * 1.2f * dir, hy, surgeRadius, paint)
                    paint.strokeWidth = 1.5f
                    paint.color = COLOR_EEL_SURGE_INNER
                    canvas.drawCircle(hx - r * 1.2f * dir, hy, surgeRadius * 0.85f, paint)
                }
            }
            35 -> { // Sand Flounder / Flatfish
                val flounderColor = if (isFlashing) Color.RED else COLOR_SAND_BEIGE
                val edgeWave = sin(fish.swimCycle.toDouble() * 1.5).toFloat() * (r * 0.12f)

                // 1. Undulating perimeter frill fin
                paint.color = COLOR_TAN_BROWN
                val frill = drawPath.apply {
                    reset()
                    moveTo(cx - r * 1.1f * dir, cy)
                    quadTo(cx, cy - r * 0.75f + edgeWave, cx + r * 1.0f * dir, cy)
                    quadTo(cx, cy + r * 0.75f - edgeWave, cx - r * 1.1f * dir, cy)
                    close()
                }
                canvas.drawPath(frill, paint)

                // 2. Main Flat Diamond-Oval Disc Body
                paint.color = flounderColor
                drawRectF.set(cx - r * 1.05f, cy - r * 0.55f, cx + r * 1.05f, cy + r * 0.55f)
                canvas.drawOval(drawRectF, paint)

                // 3. Sand Camouflage Speckles
                paint.color = COLOR_FLOUNDER_SPECK
                for (s in -2..2) {
                    val sx = cx + s * (r * 0.35f) * dir
                    val sy = cy + sin(s * 1.3).toFloat() * (r * 0.22f)
                    canvas.drawCircle(sx, sy, r * 0.08f, paint)
                    paint.color = COLOR_REEF_SAND
                    canvas.drawCircle(sx + 2f, sy - 2f, r * 0.04f, paint)
                    paint.color = COLOR_FLOUNDER_SPECK
                }

                // 4. Tail fin
                val tailWag = sin(fish.swimCycle.toDouble() * 0.9).toFloat() * (r * 0.2f)
                val tail = drawPath2.apply {
                    reset()
                    moveTo(cx - r * 0.9f * dir, cy)
                    lineTo(cx - r * 1.45f * dir + tailWag * dir, cy - r * 0.45f)
                    lineTo(cx - r * 1.3f * dir + tailWag * dir, cy)
                    lineTo(cx - r * 1.45f * dir + tailWag * dir, cy + r * 0.45f)
                    close()
                }
                canvas.drawPath(tail, paint)

                // 5. Dual Periscope Eyes on top of body
                val eyeY1 = cy - r * 0.24f
                val eyeY2 = cy - r * 0.08f
                val eyeX = cx + r * 0.45f * dir
                paint.color = Color.WHITE
                canvas.drawCircle(eyeX, eyeY1, r * 0.14f, paint)
                canvas.drawCircle(eyeX - r * 0.12f * dir, eyeY2, r * 0.14f, paint)
                paint.color = Color.BLACK
                canvas.drawCircle(eyeX + 1f * dir, eyeY1, r * 0.07f, paint)
                canvas.drawCircle(eyeX - r * 0.12f * dir + 1f * dir, eyeY2, r * 0.07f, paint)
                paint.color = Color.WHITE
                canvas.drawCircle(eyeX - 2f * dir, eyeY1 - 2f, r * 0.035f, paint)
                canvas.drawCircle(eyeX - r * 0.12f * dir - 2f * dir, eyeY2 - 2f, r * 0.035f, paint)
            }
            else -> { // Standard swimming fish (Guppy, Clownfish, Butterfly, Tang, Lionfish)
                val tailWag = sin(fish.swimCycle.toDouble() * 0.8).toFloat() * r * 0.22f
                val dorsalWave = sin(fish.swimCycle.toDouble() * 1.2).toFloat() * (r * 0.14f)
                val pecAngle = sin(fish.swimCycle.toDouble() * 1.6).toFloat() * 20f

                // 1. Tail fin with smooth wagging
                paint.style = Paint.Style.FILL
                paint.color = fish.color
                val tailPath = drawPath.apply {
                    reset()
                    if (fish.speciesIndex == 0) { // Guppy (flowing large fan tail)
                        moveTo(cx - r * 0.8f * dir, cy)
                        quadTo(cx - r * 1.4f * dir + tailWag * dir, cy - r * 0.9f, cx - r * 1.6f * dir + tailWag * dir, cy - r * 0.5f)
                        lineTo(cx - r * 1.6f * dir + tailWag * dir, cy + r * 0.5f)
                        quadTo(cx - r * 1.4f * dir + tailWag * dir, cy + r * 0.9f, cx - r * 0.8f * dir, cy)
                    } else { // Standard tail
                        moveTo(cx - r * 0.8f * dir, cy)
                        lineTo(cx - r * 1.35f * dir + tailWag * dir, cy - r * 0.5f)
                        lineTo(cx - r * 1.20f * dir + tailWag * dir, cy)
                        lineTo(cx - r * 1.35f * dir + tailWag * dir, cy + r * 0.5f)
                    }
                    close()
                }
                canvas.drawPath(tailPath, paint)

                // 2. Animated Dorsal Fin (Top)
                val dorsal = drawPath2.apply {
                    reset()
                    if (fish.speciesIndex == 13) { // Angelfish tall dorsal
                        moveTo(cx - r * 0.35f * dir, cy - r * 0.85f)
                        quadTo(cx - r * 0.15f * dir + dorsalWave * dir, cy - r * 1.6f + dorsalWave, cx + r * 0.15f * dir, cy - r * 0.85f)
                    } else {
                        moveTo(cx - r * 0.4f * dir, cy - r * 0.52f)
                        quadTo(cx - r * 0.1f * dir + dorsalWave * dir, cy - r * 0.95f + dorsalWave, cx + r * 0.25f * dir, cy - r * 0.48f)
                    }
                    close()
                }
                canvas.drawPath(dorsal, paint)

                // 3. Animated Ventral / Pelvic Fin (Bottom)
                val ventral = drawPath3.apply {
                    reset()
                    moveTo(cx - r * 0.15f * dir, cy + r * 0.52f)
                    lineTo(cx - r * 0.38f * dir + dorsalWave * 0.5f * dir, cy + r * 0.90f)
                    lineTo(cx + r * 0.05f * dir, cy + r * 0.52f)
                    close()
                }
                canvas.drawPath(ventral, paint)

                // 4. Main body
                if (fish.speciesIndex == 10) { // Butterfly (Very flat round disc)
                    canvas.drawCircle(cx, cy, r, paint)
                } else if (fish.speciesIndex == 13) { // Neon Angelfish (Tall vertical diamond)
                    val diamond = drawPath4.apply {
                        reset()
                        moveTo(cx, cy - r * 1.3f)
                        lineTo(cx + r * 0.9f * dir, cy)
                        lineTo(cx, cy + r * 1.3f)
                        lineTo(cx - r * 0.9f * dir, cy)
                        close()
                    }
                    canvas.drawPath(diamond, paint)
                } else { // Standard oval body
                    drawRectF.set(cx - r, cy - r * 0.58f, cx + r, cy + r * 0.58f)
                    if (mouthOpen) {
                        val sweepAngle = 295f
                        val startAngle = if (facingRight) 32f else 212f
                        val path = drawPath4.apply {
                            reset()
                            addArc(drawRectF, startAngle, sweepAngle)
                            lineTo(cx, cy)
                            close()
                        }
                        canvas.drawPath(path, paint)
                    } else {
                        canvas.drawOval(drawRectF, paint)
                    }
                }

                // 5. Clownfish / Angelfish / Lionfish Patterns (normalized for left/right orientation)
                if (fish.speciesIndex == 9) { // Clownfish Orange vertical white stripes
                    paint.color = Color.WHITE
                    drawNormalizedRect(canvas, cx - r * 0.2f * dir, cy - r * 0.5f, cx + r * 0.05f * dir, cy + r * 0.5f)
                    drawNormalizedRect(canvas, cx + r * 0.3f * dir, cy - r * 0.45f, cx + r * 0.45f * dir, cy + r * 0.45f)
                } else if (fish.speciesIndex == 13) { // Neon Angelfish stripes
                    paint.color = COLOR_CYAN
                    drawNormalizedRect(canvas, cx - r * 0.3f * dir, cy - r * 0.8f, cx - r * 0.15f * dir, cy + r * 0.8f)
                    paint.color = COLOR_NEON_PURPLE
                    drawNormalizedRect(canvas, cx + r * 0.1f * dir, cy - r * 0.8f, cx + r * 0.25f * dir, cy + r * 0.8f)
                } else if (fish.speciesIndex == 15) { // Lionfish spiky lines
                    paint.color = COLOR_LIONFISH_SPINE
                    paint.strokeWidth = 3f
                    paint.style = Paint.Style.STROKE
                    for (angle in 30..330 step 30) {
                        val rad = Math.toRadians(angle.toDouble())
                        val cosR = cos(rad).toFloat()
                        val sinR = sin(rad).toFloat()
                        val sx = cx + r * cosR
                        val sy = cy + r * sinR
                        canvas.drawLine(cx, cy, sx + r * 0.6f * cosR, sy + r * 0.6f * sinR, paint)
                    }
                    paint.style = Paint.Style.FILL
                }

                // 6. Animated Flapping Pectoral Fin (Side)
                val sidePecSave = canvas.save()
                try {
                    canvas.translate(cx + r * 0.05f * dir, cy + r * 0.08f)
                    canvas.rotate(pecAngle * dir)
                    paint.color = fish.color
                    val pec = drawPath5.apply {
                        reset()
                        moveTo(0f, 0f)
                        quadTo(-r * 0.42f * dir, r * 0.04f, -r * 0.48f * dir, r * 0.38f)
                        lineTo(-r * 0.12f * dir, r * 0.28f)
                        close()
                    }
                    canvas.drawPath(pec, paint)
                    paint.color = COLOR_FIN_HIGHLIGHT
                    canvas.drawPath(pec, paint) // highlight
                } finally {
                    canvas.restoreToCount(sidePecSave)
                }

                // 7. Eye
                paint.color = Color.WHITE
                val eyeX = cx + r * 0.6f * dir
                val eyeY = cy - r * 0.16f
                canvas.drawCircle(eyeX, eyeY, r * 0.15f, paint)
                paint.color = Color.BLACK
                canvas.drawCircle(eyeX, eyeY, r * 0.08f, paint)
                paint.color = Color.WHITE
                canvas.drawCircle(eyeX - r * 0.03f * dir, eyeY - r * 0.03f, r * 0.035f, paint)
            }
        }
    }

    private fun drawOverlay(canvas: Canvas, title: String, subtitle: String) {
        paint.reset()
        paint.isAntiAlias = true
        paint.color = COLOR_OVERLAY_BG
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)

        paint.color = Color.WHITE
        paint.textSize = 80f
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.DEFAULT_BOLD
        val maxTitleW = width * 0.9f
        val titleW = paint.measureText(title)
        if (titleW > maxTitleW && maxTitleW > 40f) {
            paint.textSize = (80f * (maxTitleW / titleW)).coerceAtLeast(32f)
        }
        canvas.drawText(title, width / 2f, height / 2f - 50f, paint)

        paint.textSize = 32f
        paint.typeface = Typeface.DEFAULT
        var yOffset = height / 2f + 40f
        var lineStart = 0
        val len = subtitle.length
        while (lineStart <= len) {
            val nl = subtitle.indexOf('\n', lineStart)
            val lineEnd = if (nl == -1) len else nl
            if (lineEnd > lineStart) {
                canvas.drawText(subtitle, lineStart, lineEnd, width / 2f, yOffset, paint)
            }
            yOffset += 45f
            if (nl == -1) break
            lineStart = nl + 1
        }
    }

    private fun getSpeciesName(index: Int): String {
        return if (index in 0 until speciesNames.size) speciesNames[index] else "Sea Creature"
    }

    private fun normalizeDirectionKey(keyCode: Int): Int = when (keyCode) {
        KeyEvent.KEYCODE_W -> KeyEvent.KEYCODE_DPAD_UP
        KeyEvent.KEYCODE_S -> KeyEvent.KEYCODE_DPAD_DOWN
        KeyEvent.KEYCODE_A -> KeyEvent.KEYCODE_DPAD_LEFT
        KeyEvent.KEYCODE_D -> KeyEvent.KEYCODE_DPAD_RIGHT
        else -> keyCode
    }

    private fun isDirectionKey(normalizedKey: Int): Boolean {
        return normalizedKey == KeyEvent.KEYCODE_DPAD_UP ||
            normalizedKey == KeyEvent.KEYCODE_DPAD_DOWN ||
            normalizedKey == KeyEvent.KEYCODE_DPAD_LEFT ||
            normalizedKey == KeyEvent.KEYCODE_DPAD_RIGHT
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val isConfirm = keyCode == KeyEvent.KEYCODE_ENTER ||
            keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
            keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
            keyCode == KeyEvent.KEYCODE_SPACE ||
            keyCode == KeyEvent.KEYCODE_BUTTON_A

        if (gameOver || gameWon) {
            if (isConfirm) {
                if ((event?.repeatCount ?: 0) == 0) {
                    resetGame()
                    startGame()
                }
                return true
            }
            return super.onKeyDown(keyCode, event)
        }

        if (gamePaused) {
            if (isConfirm) {
                if ((event?.repeatCount ?: 0) == 0) {
                    resume()
                }
                return true
            }
            return super.onKeyDown(keyCode, event)
        }

        val normalizedKey = normalizeDirectionKey(keyCode)
        if (isDirectionKey(normalizedKey)) {
            val newlyPressed = pressedKeys.add(normalizedKey)
            if (newlyPressed) {
                val now = SystemClock.uptimeMillis()
                val isStunned = now < playerStunUntil
                val speedMult = if (isStunned) 0.35f else 1.0f
                val stepDx = when (normalizedKey) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> -1f
                    KeyEvent.KEYCODE_DPAD_RIGHT -> 1f
                    else -> 0f
                }
                val stepDy = when (normalizedKey) {
                    KeyEvent.KEYCODE_DPAD_UP -> -1f
                    KeyEvent.KEYCODE_DPAD_DOWN -> 1f
                    else -> 0f
                }
                applyDirectionalStep(stepDx, stepDy, playerHoldSpeed * speedMult, isStunned)
                invalidate()
            }
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        val normalizedKey = normalizeDirectionKey(keyCode)
        if (isDirectionKey(normalizedKey)) {
            pressedKeys.remove(normalizedKey)
            return true
        }
        pressedKeys.remove(keyCode)
        return super.onKeyUp(keyCode, event)
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if ((event.source and InputDevice.SOURCE_JOYSTICK) != 0 ||
            (event.source and InputDevice.SOURCE_GAMEPAD) != 0
        ) {
            if (gamePaused || gameOver || gameWon) {
                analogX = 0f
                analogY = 0f
                return super.onGenericMotionEvent(event)
            }
            val rawX = event.getAxisValue(MotionEvent.AXIS_X).let {
                if (it != 0f) it else event.getAxisValue(MotionEvent.AXIS_HAT_X)
            }
            val rawY = event.getAxisValue(MotionEvent.AXIS_Y).let {
                if (it != 0f) it else event.getAxisValue(MotionEvent.AXIS_HAT_Y)
            }
            val mag = sqrt(rawX * rawX + rawY * rawY)
            if (mag < controllerDeadzone) {
                analogX = 0f
                analogY = 0f
            } else {
                val denom = (1.0f - controllerDeadzone).coerceAtLeast(0.01f)
                val scale = ((mag - controllerDeadzone) / denom).coerceIn(0f, 1f)
                analogX = ((rawX / mag) * scale).coerceIn(-1f, 1f)
                analogY = ((rawY / mag) * scale).coerceIn(-1f, 1f)
            }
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
                val now = SystemClock.uptimeMillis()
                if (gameOver || gameWon) {
                    if (now - gameEndTime >= TOUCH_RESTART_COOLDOWN_MS) {
                        resetGame()
                        startGame()
                    }
                    return true
                }
                if (gamePaused) {
                    resume()
                    return true
                }
                movePlayerTowardTouch(event.x, event.y, now)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (gameOver || gameWon || gamePaused) {
                    return true
                }
                movePlayerTowardTouch(event.x, event.y, SystemClock.uptimeMillis())
                return true
            }
            MotionEvent.ACTION_UP -> {
                performClick()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun movePlayerTowardTouch(touchX: Float, touchY: Float, now: Long) {
        if (width <= 0 || height <= 0) return
        val isStunned = now < playerStunUntil
        val speedMult = if (isStunned) 0.35f else 1.0f
        val currentSpeed = playerSpeed * speedMult

        val dx = touchX - playerX
        val dy = touchY - playerY
        val dist = sqrt(dx * dx + dy * dy)

        if (dist > 10f) {
            val moveX = (dx / dist) * currentSpeed
            val moveY = (dy / dist) * currentSpeed

            val minBoundX = 50f.coerceAtMost(width / 2f)
            val maxBoundX = (width - 50f).coerceAtLeast(minBoundX)
            val minBoundY = 50f.coerceAtMost(height / 2f)
            val maxBoundY = (height - 50f).coerceAtLeast(minBoundY)

            playerX = (playerX + moveX).coerceIn(minBoundX, maxBoundX)
            playerY = (playerY + moveY).coerceIn(minBoundY, maxBoundY)

            if (!isStunned) {
                if (dx > 5f) playerFacingRight = true
                else if (dx < -5f) playerFacingRight = false
            }
            invalidate()
        }
    }
}

