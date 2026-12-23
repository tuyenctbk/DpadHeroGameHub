package com.tdpham.games.trex

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.KeyEvent
import android.view.View
import androidx.core.content.edit
import com.tdpham.games.common.GameView
import com.tdpham.games.common.GameEnvironment
import com.tdpham.games.common.ScoreManager
import com.tdpham.games.common.SoundManager
import com.tdpham.games.common.CelebrationManager
import com.tdpham.games.R
import java.util.*
import kotlin.math.max
import kotlin.math.min

class TRexView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr), GameView {

    companion object {
        private const val COLOR_METEOR = 0xFFFF5722.toInt()
        private const val COLOR_THUNDER = 0xFFFFEA00.toInt()
        private const val COLOR_CRATER = 0xFF0288D1.toInt()
        private const val COLOR_HIGHSCORE_DAY = 0xFFF57F17.toInt()
        private const val COLOR_AUTUMN_1 = 0xFFA1887F.toInt()
        private const val COLOR_AUTUMN_2 = 0xFF795548.toInt()
        private const val COLOR_PREVIEW_NAME = 0xFFFFEB3B.toInt()
        private const val COLOR_STRONG = 0xFF81C784.toInt()
        private const val COLOR_WEAK = 0xFFE57373.toInt()
        private const val COLOR_GAMEOVER_NIGHT = 0xFFFF5252.toInt()

        private const val COLOR_NIGHT_BG = 0xFF0F0F12.toInt()
        private const val COLOR_NIGHT_CLOUD_RAIN = 0xFF252528.toInt()
        private const val COLOR_NIGHT_CLOUD = 0xFF2A2A2E.toInt()
        private const val COLOR_NIGHT_CAC = 0xFF1B3A1D.toInt()
        private const val COLOR_NIGHT_TREE = 0xFF122A14.toInt()
        private const val COLOR_NIGHT_BIRD = 0xFF9C27B0.toInt()
        private const val COLOR_NIGHT_WINTER_DINO = 0xFF607D8B.toInt()
        private const val COLOR_NIGHT_WINTER_GROUND = 0xFF0A0E12.toInt()
        private const val COLOR_NIGHT_WINTER_SEC = 0xFF1A237E.toInt()
        private const val COLOR_NIGHT_AUTUMN_DINO = 0xFF8D6E63.toInt()
        private const val COLOR_NIGHT_AUTUMN_GROUND = 0xFF0D0A08.toInt()
        private const val COLOR_NIGHT_AUTUMN_SEC = 0xFF212121.toInt()
        private const val COLOR_NIGHT_DEF_DINO = 0xFF66BB6A.toInt()
        private const val COLOR_NIGHT_DEF_GROUND = 0xFF080D08.toInt()
        private const val COLOR_NIGHT_DEF_SEC = 0xFF263238.toInt()

        private const val COLOR_DAY_CAC = 0xFF2E7D32.toInt()
        private const val COLOR_DAY_TREE = 0xFF1B5E20.toInt()
        private const val COLOR_DAY_SEC = 0xFFCCAB00.toInt()
        private const val COLOR_SPRING_BG_RAIN = 0xFF607D8B.toInt()
        private const val COLOR_SPRING_BG = 0xFF6CA4BC.toInt()
        private const val COLOR_SPRING_CLOUD_RAIN = 0xFF78909C.toInt()
        private const val COLOR_SPRING_CLOUD = 0xFFBDBDBD.toInt()
        private const val COLOR_SPRING_GROUND = 0xFF3D8C40.toInt()
        private const val COLOR_SPRING_BIRD = 0xFFAD1457.toInt()
        private const val COLOR_SPRING_WEATHER = 0xFF0277BD.toInt()
        private const val COLOR_SUMMER_BG_RAIN = 0xFF546E7A.toInt()
        private const val COLOR_SUMMER_BG = 0xFF0099CC.toInt()
        private const val COLOR_SUMMER_CLOUD = 0xFFCFD8DC.toInt()
        private const val COLOR_SUMMER_DINO = 0xFFFBC02D.toInt()
        private const val COLOR_SUMMER_GROUND = 0xFF6F9C3B.toInt()
        private const val COLOR_SUMMER_BIRD = 0xFFC2185B.toInt()
        private const val COLOR_AUTUMN_BG_RAIN = 0xFF795548.toInt()
        private const val COLOR_AUTUMN_BG = 0xFFCCA366.toInt()
        private const val COLOR_AUTUMN_CLOUD_RAIN = 0xFF5D4037.toInt()
        private const val COLOR_AUTUMN_CLOUD = 0xFFBCAAA4.toInt()
        private const val COLOR_AUTUMN_DINO = 0xFFD84315.toInt()
        private const val COLOR_AUTUMN_GROUND = 0xFF816D65.toInt()
        private const val COLOR_AUTUMN_BIRD = 0xFFA52714.toInt()
        private const val COLOR_AUTUMN_WEATHER = 0xFFE65100.toInt()
        private const val COLOR_WINTER_BG_SNOW = 0xFF455A64.toInt()
        private const val COLOR_WINTER_BG = 0xFF78909C.toInt()
        private const val COLOR_WINTER_CLOUD_SNOW = 0xFFECEFF1.toInt()
        private const val COLOR_WINTER_GROUND = 0xFFBDBFC0.toInt()
        private const val COLOR_WINTER_BIRD = 0xFF880E4F.toInt()

        private const val MAX_RUN_PARTICLES = 60
        private const val MAX_EXPLOSIONS = 12
        private const val MAX_CRATERS = 8
        private val PTERO_HEIGHTS = floatArrayOf(100f, 150f, 220f, 280f, 350f)
    }

    override var gameKey: String = "trex"
    override var onGameOver: ((Int) -> Unit)? = null
    
    // Game State
    private var score = 0
    private var highScore = 0
    private var isGameOver = false
    private var isPaused = false
    private var causeOfDeath: ObstacleType? = null
    private var currentVictoryWord = ""
    private val celebrationManager = CelebrationManager()
    private var gameSpeed = 9.6f
    private var distanceTravelled = 0f

    // Dino Properties
    private var dinoScale = 6f
    private var dinoY = 0f
    private var dinoVelocityY = 0f
    private val gravity = 1.3f
    private var jumpStrength = -28f
    private val groundY = 0.8f 
    private var isJumping = false
    private var animationFrame = 0
    private var walkFrame = 0

    enum class DinoMember(
        val scale: Float,
        val jump: Float,
        val gravityMult: Float = 1.0f,
        val scoreMult: Float = 1.0f,
        val canDoubleJump: Boolean = false,
        val strongPointRes: Int,
        val weakPointRes: Int
    ) {
        DADDY(6.5f, -30f, scoreMult = 1.2f, strongPointRes = R.string.trex_point_bonus_score, weakPointRes = R.string.trex_point_large_hitbox),
        NINJA(5.2f, -29f, gravityMult = 1.2f, scoreMult = 0.9f, canDoubleJump = true, strongPointRes = R.string.trex_point_double_jump, weakPointRes = R.string.trex_point_fast_fall),
        ASTRONAUT(6.0f, -28f, gravityMult = 0.6f, strongPointRes = R.string.trex_point_low_gravity, weakPointRes = R.string.trex_point_slow_landing),
        BABY(3.5f, -25f, scoreMult = 0.7f, strongPointRes = R.string.trex_point_tiny_hitbox, weakPointRes = R.string.trex_point_short_jump),
        GRANDPA(5.8f, -24f, gravityMult = 1.1f, scoreMult = 1.6f, strongPointRes = R.string.trex_point_elite_score, weakPointRes = R.string.trex_point_slow_movement),
        SCIENTIST(5.8f, -28f, scoreMult = 1.3f, strongPointRes = R.string.trex_point_steady_score, weakPointRes = R.string.trex_point_average_agility),
        PIRATE(6.5f, -34f, gravityMult = 1.3f, scoreMult = 1.1f, strongPointRes = R.string.trex_point_power_jump, weakPointRes = R.string.trex_point_heavy_body),
        MUMMY(6.0f, -29f, gravityMult = 1.05f, scoreMult = 1.2f, strongPointRes = R.string.trex_point_stable_run, weakPointRes = R.string.trex_point_rigid_physics),
        TEENAGER(5.5f, -30f, gravityMult = 0.95f, scoreMult = 1.0f, strongPointRes = R.string.trex_point_fast_reflexes, weakPointRes = R.string.trex_point_low_weight),
        CHEF(6.0f, -28f, scoreMult = 1.25f, strongPointRes = R.string.trex_point_balanced, weakPointRes = R.string.trex_point_standard),
        ATHLETE(6.0f, -32f, gravityMult = 1.15f, scoreMult = 1.1f, strongPointRes = R.string.trex_point_high_jump, weakPointRes = R.string.trex_point_fast_fall),
        DRAGON(7.5f, -31f, scoreMult = 1.5f, strongPointRes = R.string.trex_point_giant_stature, weakPointRes = R.string.trex_point_huge_hitbox),
        ZOMBIE(6.0f, -24f, gravityMult = 1.4f, scoreMult = 2.2f, strongPointRes = R.string.trex_point_max_score, weakPointRes = R.string.trex_point_very_slow),
        ROBOT(6.0f, -29f, gravityMult = 0.85f, scoreMult = 1.0f, strongPointRes = R.string.trex_point_steady_physics, weakPointRes = R.string.trex_point_no_momentum),
        KING(7.0f, -30f, scoreMult = 1.9f, strongPointRes = R.string.trex_point_royal_bonus, weakPointRes = R.string.trex_point_visible_target)
    }

    private var currentMember = DinoMember.DADDY
    private var selectedMemberIndex = 0
    private val PREFS_NAME = "trex_settings"
    private val KEY_SELECTED_CHAR = "selected_char_index"
    private var memberName = ""
    private var nameShowFrames = 0
    private var hasDoubleJumped = false
    private var isNewGame = true
    private var gameRunStartTime = 0L
    
    private var highScoreFlash = 0
    private var hasPassedHighScore = false
    private var cachedScoreHud = ""
    private var cachedHudScore = -1
    private var cachedHudHigh = -1
    private val strHighScorePrefix by lazy { context.getString(R.string.high_score_prefix) }
    private val strPressMenuOptions by lazy { context.getString(R.string.trex_press_menu_options) }
    private val strEarthquake by lazy { context.getString(R.string.trex_earthquake) }
    private val strGameOver by lazy { context.getString(R.string.game_over) }
    private val strGameTrex by lazy { context.getString(R.string.game_trex) }
    private val strSelectChar by lazy { context.getString(R.string.trex_select_character) }
    private val strStrongPrefix by lazy { context.getString(R.string.trex_strong_prefix) }
    private val strWeakPrefix by lazy { context.getString(R.string.trex_weak_prefix) }
    private val strStartGame by lazy { context.getString(R.string.start_game) }
    private val strScoreLabel by lazy { context.getString(R.string.score_label) }
    private val strRestartHint by lazy { context.getString(R.string.restart_hint) }
    private val monoBoldTypeface: Typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    private var cachedPreviewIndex = -1
    private var cachedPreviewName = ""
    private var cachedPreviewStrong = ""
    private var cachedPreviewWeak = ""
    
    // Environment State
    private var isNightMode = Random().nextBoolean()
    private var currentSeason = Season.SPRING
    private var currentWeather = Weather.SUNNY
    private var lastEnvironmentChangeTime = 0L
    private val ENVIRONMENT_CHANGE_INTERVAL = 90000L // 90 seconds
    
    // Particles/Decorations
    private val clouds = mutableListOf<PointF>()
    private val stars = mutableListOf<Star>()
    private val groundDots = mutableListOf<PointF>()
    private val runParticles = mutableListOf<RunParticle>()
    private val particles = mutableListOf<GameEnvironment.Particle>()
    private val pathBuffer = Path()
    
    // Obstacles
    private val obstacles = mutableListOf<Obstacle>()
    private val pendingObstacles = mutableListOf<Obstacle>()
    private val explosions = mutableListOf<Explosion>()
    private val craters = mutableListOf<Crater>()
    private val random = Random()
    private var nextObstacleDistance = 0f
    
    // Cached objects for optimization
    private var currentTheme: Theme? = null
    private val dinoRect = RectF()
    private val obsRect = RectF()

    // Earthquake state
    private var earthquakeShake = 0f
    private var earthquakeTimer = 0

    private val frameCallback = object : android.view.Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (windowVisibility != View.VISIBLE || !isAttachedToWindow) return
            if (!isGameOver && !isPaused) {
                update()
                invalidate()
                android.view.Choreographer.getInstance().postFrameCallback(this)
            } else if (isGameOver && celebrationManager.isActive()) {
                celebrationManager.update()
                invalidate()
                android.view.Choreographer.getInstance().postFrameCallback(this)
            }
        }
    }

    private val paint = Paint().apply {
        isAntiAlias = true
        typeface = monoBoldTypeface
    }

    enum class Season { SPRING, SUMMER, AUTUMN, WINTER }
    enum class Weather { SUNNY, RAINY, SNOWY }
    data class Star(val x: Float, val y: Float, val size: Float, var alpha: Int)
    data class RunParticle(var x: Float, var y: Float, var size: Float, var alpha: Int, val vx: Float, val vy: Float)
    data class Explosion(val x: Float, val y: Float, val color: Int, var radius: Float, var alpha: Int)
    data class Crater(var x: Float, val width: Float, var alpha: Int)

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        loadSettings()
        resetGame()
    }

    private fun loadSettings() {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        
        val charMode = prefs.getString("trex_char_mode", "specific") ?: "specific"
        val timeMode = prefs.getString("trex_time_mode", "random") ?: "random"
        val seasonMode = prefs.getString("trex_season_mode", "random") ?: "random"
        val weatherMode = prefs.getString("trex_weather_mode", "random") ?: "random"

        if (charMode == "random") {
            selectedMemberIndex = random.nextInt(DinoMember.entries.size)
        } else {
            selectedMemberIndex = prefs.getInt(KEY_SELECTED_CHAR, 0).coerceIn(0, DinoMember.entries.size - 1)
        }
        currentMember = DinoMember.entries[selectedMemberIndex]

        isNightMode = when (timeMode) {
            "day" -> false
            "night" -> true
            else -> random.nextBoolean()
        }

        currentSeason = when (seasonMode) {
            "spring" -> Season.SPRING
            "summer" -> Season.SUMMER
            "autumn" -> Season.AUTUMN
            "winter" -> Season.WINTER
            else -> Season.entries.random()
        }

        currentWeather = when (weatherMode) {
            "sunny" -> Weather.SUNNY
            "rainy" -> Weather.RAINY
            "snowy" -> Weather.SNOWY
            else -> Weather.entries.random()
        }
        
        currentTheme = getEnvironmentTheme()
    }

    private fun saveSettings() {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit { putInt(KEY_SELECTED_CHAR, selectedMemberIndex) }
    }

    override fun startGame() {
        if (isPaused) resume()
        requestFocus()
    }

    override fun pause() {
        isPaused = true
        android.view.Choreographer.getInstance().removeFrameCallback(frameCallback)
    }

    override fun resume() {
        isPaused = false
        if (isNewGame) {
            gameRunStartTime = System.currentTimeMillis()
            isNewGame = false
        }
        android.view.Choreographer.getInstance().removeFrameCallback(frameCallback)
        android.view.Choreographer.getInstance().postFrameCallback(frameCallback)
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == View.VISIBLE) {
            if (!isPaused || (isGameOver && celebrationManager.isActive())) {
                android.view.Choreographer.getInstance().removeFrameCallback(frameCallback)
                android.view.Choreographer.getInstance().postFrameCallback(frameCallback)
            }
        } else {
            android.view.Choreographer.getInstance().removeFrameCallback(frameCallback)
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        android.view.Choreographer.getInstance().removeFrameCallback(frameCallback)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (h > 0) {
            if (!isJumping) {
                dinoY = (h * groundY - 23 * dinoScale).coerceAtLeast(0f)
            }
            // Re-seed ground decorations once view height is known so grass tufts never float in the sky
            groundDots.clear()
            val spanW = w.coerceAtLeast(1000).toFloat()
            repeat(18) { spawnGroundDot(random.nextFloat() * spanW) }
        }
    }

    private fun memberDisplayName(member: DinoMember): String = context.getString(when (member) {
        DinoMember.DADDY -> R.string.trex_daddy
        DinoMember.NINJA -> R.string.trex_ninja
        DinoMember.ASTRONAUT -> R.string.trex_astronaut
        DinoMember.BABY -> R.string.trex_baby
        DinoMember.GRANDPA -> R.string.trex_grandpa
        DinoMember.SCIENTIST -> R.string.trex_scientist
        DinoMember.PIRATE -> R.string.trex_pirate
        DinoMember.MUMMY -> R.string.trex_mummy
        DinoMember.TEENAGER -> R.string.trex_teenager
        DinoMember.CHEF -> R.string.trex_chef
        DinoMember.ATHLETE -> R.string.trex_athlete
        DinoMember.DRAGON -> R.string.trex_dragon
        DinoMember.ZOMBIE -> R.string.trex_zombie
        DinoMember.ROBOT -> R.string.trex_robot
        DinoMember.KING -> R.string.trex_king
    })

    override fun resetGame() {
        score = 0
        highScoreFlash = 0
        hasPassedHighScore = false
        cachedHudScore = -1
        cachedHudHigh = -1

        loadSettings()
        highScore = ScoreManager.getHighScore(context, gameKey, currentMember.ordinal)
        isGameOver = false
        isPaused = true
        causeOfDeath = null
        celebrationManager.clear()

        applyMemberProperties()
        memberName = memberDisplayName(currentMember)
        nameShowFrames = 120
        hasDoubleJumped = false
        isNewGame = true
        gameRunStartTime = 0L

        earthquakeShake = 0f
        earthquakeTimer = 0

        lastEnvironmentChangeTime = System.currentTimeMillis()
        updateEnvironment(force = true)

        gameSpeed = 9.6f
        distanceTravelled = 0f
        dinoY = if (height > 0) (height * groundY - 23 * dinoScale).coerceAtLeast(0f) else 0f
        dinoVelocityY = 0f
        isJumping = false
        obstacles.clear()
        pendingObstacles.clear()
        explosions.clear()
        craters.clear()
        clouds.clear()
        groundDots.clear()
        stars.clear()
        runParticles.clear()
        particles.clear()
        repeat(40) {
            stars.add(Star(random.nextFloat() * 2000, random.nextFloat() * 400, random.nextFloat() * 3 + 1, random.nextInt(255)))
        }
        repeat(30) {
            particles.add(GameEnvironment.Particle(random.nextFloat() * 2000, random.nextFloat() * 1000, random.nextFloat() * 10 + 5))
        }
        repeat(6) { spawnCloud(random.nextFloat() * 2000) }
        repeat(16) { spawnGroundDot(random.nextFloat() * 2000) }
        nextObstacleDistance = 600f
        invalidate()
    }

    override val supportsRevive: Boolean get() = true
    override val canRevive: Boolean get() = isGameOver

    override fun reviveGame(): Boolean {
        if (!isGameOver) return false
        isGameOver = false
        causeOfDeath = null
        dinoY = if (height > 0) (height * groundY - 23 * dinoScale).coerceAtLeast(0f) else 0f
        dinoVelocityY = 0f
        isJumping = false
        hasDoubleJumped = false
        obstacles.clear()
        pendingObstacles.clear()
        craters.clear()
        nextObstacleDistance = 650f
        celebrationManager.clear()
        SoundManager.playSuccess()
        resume()
        invalidate()
        return true
    }

    override fun toggleSound(): Boolean = SoundManager.toggleSound()

    private fun cycleMember(delta: Int) {
        selectedMemberIndex = (selectedMemberIndex + delta + DinoMember.entries.size) % DinoMember.entries.size
        currentMember = DinoMember.entries[selectedMemberIndex]
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString("trex_char_mode", "specific").apply()
        saveSettings()
        applyMemberProperties()
        memberName = memberDisplayName(currentMember)
        highScore = ScoreManager.getHighScore(context, gameKey, currentMember.ordinal)
        cachedHudHigh = -1
        if (height > 0) {
            dinoY = (height * groundY - 23 * dinoScale).coerceAtLeast(0f)
        }
        invalidate()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (isGameOver) {
            if (event != null && event.repeatCount > 0) return true
            if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                keyCode == KeyEvent.KEYCODE_ENTER ||
                keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
                keyCode == KeyEvent.KEYCODE_SPACE ||
                keyCode == KeyEvent.KEYCODE_BUTTON_A
            ) {
                resetGame()
                startGame()
                return true
            }
            return super.onKeyDown(keyCode, event)
        }

        return when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_W -> {
                if (isPaused) {
                    resume()
                } else {
                    jump()
                }
                true
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_BUTTON_A -> {
                if (isPaused) resume() else jump()
                true
            }
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                if (isPaused) cycleMember(-1)
                true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                if (isPaused) cycleMember(1)
                true
            }
            KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_SETTINGS, KeyEvent.KEYCODE_M, KeyEvent.KEYCODE_O -> {
                if (isPaused && !isGameOver) {
                    TRexOptionsDialog.show(context) {
                        resetGame()
                    }
                }
                true
            }
            else -> super.onKeyDown(keyCode, event)
        }
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
        if (event.action == android.view.MotionEvent.ACTION_DOWN) {
            performClick()
            if (isGameOver) {
                resetGame()
                startGame()
                return true
            }
            if (isPaused) {
                resume()
                return true
            }

            if (event.y < height * 0.5f) {
                jump()
            }
            return true
        }
        return super.onTouchEvent(event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        return super.onKeyUp(keyCode, event)
    }

    private fun jump() {
        if (System.currentTimeMillis() - gameRunStartTime < 250L) {
            return
        }
        if (!isJumping) {
            dinoVelocityY = currentMember.jump
            isJumping = true
            hasDoubleJumped = false
            SoundManager.playClick()
        } else if (currentMember.canDoubleJump && !hasDoubleJumped) {
            dinoVelocityY = currentMember.jump * 0.8f
            hasDoubleJumped = true
            SoundManager.playClick()
        }
    }

    private fun applyMemberProperties() {
        dinoScale = currentMember.scale
        jumpStrength = currentMember.jump
    }

    private fun update() {
        if (isGameOver || isPaused) return

        if (nameShowFrames > 0) nameShowFrames--
        if (highScoreFlash > 0) highScoreFlash--
        animationFrame++
        if (animationFrame % 6 == 0) {
            walkFrame = (walkFrame + 1) % 2
        }

        if (isNightMode && animationFrame % 10 == 0) {
            stars.forEach {
                if (random.nextFloat() > 0.95f) it.alpha = random.nextInt(255)
            }
        }

        updateEnvironment()

        gameSpeed += 0.0015f
        val effectiveSpeed = gameSpeed
        dinoVelocityY += gravity * currentMember.gravityMult
        dinoY += dinoVelocityY
        
        val dinoHeight = 23 * dinoScale
        val actualGroundY = height * groundY - dinoHeight
        if (dinoY >= actualGroundY) {
            dinoY = actualGroundY
            dinoVelocityY = 0f
            isJumping = false
        }

        distanceTravelled += effectiveSpeed * currentMember.scoreMult
        score = (distanceTravelled / 50).toInt()
        if (!hasPassedHighScore && highScore > 0 && score > highScore) {
            hasPassedHighScore = true
            highScoreFlash = 60
            SoundManager.playScore()
        }

        updateDecorations(effectiveSpeed)
        updateParticles(effectiveSpeed)
        updateEvents(effectiveSpeed)

        if (score > 1500 && currentWeather == Weather.RAINY && random.nextInt(400) == 0) {
            pendingObstacles.add(Obstacle(random.nextFloat() * width + 200f, -100f, 30f, 100f, ObstacleType.THUNDERBOLT, random.nextInt(4)))
        }
        if (score > 3000 && isNightMode && random.nextInt(800) == 0) {
            pendingObstacles.add(Obstacle(random.nextFloat() * width + 400f, -200f, 80f, 80f, ObstacleType.METEOR, random.nextInt(4)))
        }

        nextObstacleDistance -= effectiveSpeed
        if (nextObstacleDistance <= 0) spawnObstacle()

        val iterator = obstacles.iterator()
        while (iterator.hasNext()) {
            val obs = iterator.next()
            updateObstaclePosition(obs, effectiveSpeed)
            
            if (obs.type != ObstacleType.METEOR && obs.type != ObstacleType.THUNDERBOLT) {
                if (checkCollision(obs)) {
                    gameOver(obs.type)
                    break
                }
            }
            
            if (obs.x + obs.width < -200) iterator.remove()
        }

        if (pendingObstacles.isNotEmpty()) {
            obstacles.addAll(pendingObstacles)
            pendingObstacles.clear()
        }
    }

    private fun updateParticles(effectiveSpeed: Float) {
        if (!isJumping && animationFrame % 4 == 0 && runParticles.size < MAX_RUN_PARTICLES) {
            runParticles.add(RunParticle(120f + random.nextInt(40), height * groundY - 5, random.nextFloat() * 4 + 2, 200, -effectiveSpeed * 0.5f, -random.nextFloat() * 2))
        }
        
        val pIter = runParticles.iterator()
        while (pIter.hasNext()) {
            val p = pIter.next()
            p.x += p.vx
            p.y += p.vy
            p.alpha -= 8
            p.size *= 0.95f
            if (p.alpha <= 0) pIter.remove()
        }

        val eIter = explosions.iterator()
        while (eIter.hasNext()) {
            val e = eIter.next()
            e.radius += 5f
            e.alpha -= 10
            if (e.alpha <= 0) eIter.remove()
        }
    }

    private fun updateObstaclePosition(obs: Obstacle, effectiveSpeed: Float) {
        when (obs.type) {
            ObstacleType.METEOR, ObstacleType.THUNDERBOLT -> {
                val fallSpeed = if (obs.type == ObstacleType.THUNDERBOLT) 22f else 14f
                val horizontalFactor = 1.3f + (obs.variant * 0.1f)
                obs.x -= effectiveSpeed * horizontalFactor
                obs.y += fallSpeed
                
                if (obs.y >= height * groundY - obs.height / 2) {
                    handleObstacleImpact(obs)
                    obs.x = -1000f 
                }
            }
            ObstacleType.PTEROSAUR -> {
                obs.x -= effectiveSpeed * 1.2f
                val seed = obs.variant + (score / 500)
                val freqFactor = (0.1 + (score / 3000.0) + (Math.sin(seed.toDouble()) * 0.08)).coerceIn(0.08, 0.4)
                val ampFactor = (5f + (score / 600f) + (Math.cos(seed.toDouble()).toFloat() * 15f)).coerceIn(5f, 30f)
                
                // Occasional sudden vertical adjustment, shifting the baseline oscillation center (clamped)
                if (random.nextInt(120) == 0) {
                    obs.initialY = (obs.initialY + (random.nextFloat() - 0.5f) * 30f).coerceAtMost(height * groundY - obs.height - 120f)
                }

                if (score > 1000 && obs.x < width * 0.7f && obs.x > width * 0.05f && obs.variant % 2 == 0) {
                    obs.initialY = (obs.initialY + 5f).coerceAtMost(height * groundY - obs.height - 120f)
                }

                // Oscillation relative to initialY that prevents underground drift
                val dy = (Math.sin(animationFrame * freqFactor + obs.variant) + Math.sin(animationFrame * freqFactor * 0.6 + seed)).toFloat() * (ampFactor * 0.5f)
                obs.y = (obs.initialY + dy).coerceAtMost(height * groundY - obs.height - 120f)
            }
            ObstacleType.BIG_DINO -> {
                val sway = Math.sin(animationFrame * 0.05 + obs.variant).toFloat() * 1.5f
                obs.x -= (effectiveSpeed + sway)
            }
            else -> {
                obs.x -= effectiveSpeed
            }
        }
    }

    private fun handleObstacleImpact(obs: Obstacle) {
        val color = if (obs.type == ObstacleType.METEOR) COLOR_METEOR else COLOR_THUNDER
        if (explosions.size < MAX_EXPLOSIONS) {
            explosions.add(Explosion(obs.x + obs.width / 2, height * groundY, color, 20f, 255))
        }

        if (obs.type == ObstacleType.METEOR && craters.size < MAX_CRATERS) {
            craters.add(Crater(obs.x + obs.width / 4, obs.width * 1.8f, 255))
        }

        val strikeX = obs.x + obs.width / 2f
        val impactRange = if (obs.type == ObstacleType.METEOR) 200f else 150f
        var targetsFound = 0
        
        for (other in obstacles) {
            if (other != obs && (other.type == ObstacleType.CACTUS || other.type == ObstacleType.TREE || other.type == ObstacleType.ROCK)) {
                if (Math.abs(strikeX - (other.x + other.width / 2f)) < impactRange) {
                    targetsFound++
                    if (other.type == ObstacleType.ROCK) {
                        other.variant = 3
                        other.width *= 1.5f
                    } else {
                        other.type = ObstacleType.FIRE
                        other.width = 240f; other.height = 240f
                        other.y = height * groundY - 240f
                    }
                }
            }
        }
        
        if (targetsFound == 0 && obs.type == ObstacleType.THUNDERBOLT) {
            pendingObstacles.add(Obstacle(obs.x - 100f, height * groundY - 200f, 200f, 200f, ObstacleType.FIRE, 0))
        }
        SoundManager.playClick()
    }

    private fun updateEvents(effectiveSpeed: Float) {
        val cIter = craters.iterator()
        while (cIter.hasNext()) {
            val c = cIter.next()
            c.x -= effectiveSpeed
            c.alpha -= 1
            
            if (!isJumping && !isGameOver) {
                val dinoCenter = 100f + 12 * dinoScale
                if (dinoCenter > c.x && dinoCenter < c.x + c.width && c.alpha > 50) {
                    gameOver(ObstacleType.CANYON)
                    break
                }
            }
            
            if (c.x + c.width < -100 || c.alpha <= 0) cIter.remove()
        }

        if (score > 6000 && random.nextInt(4000) == 0 && earthquakeTimer <= 0) {
            earthquakeTimer = 240 
            SoundManager.playError()
        }

        if (earthquakeTimer > 0) {
            earthquakeTimer--
            earthquakeShake = (random.nextFloat() - 0.5f) * 20f
            
            if (earthquakeTimer % 20 == 0) {
                for (other in obstacles) {
                    if (other.x > 0 && other.x < width && random.nextInt(10) == 0) {
                        when(other.type) {
                            ObstacleType.TREE -> {
                                other.type = ObstacleType.FALLEN_TREE
                                other.width = 180f
                                other.height = 40f
                                other.y = height * groundY - 40f
                            }
                            ObstacleType.ROCK -> {
                                other.variant = 3
                                other.width *= 1.4f
                            }
                            else -> {}
                        }
                    }
                }
            }

            if (earthquakeTimer % 40 == 0) {
                val etype = if (random.nextInt(3) == 0) ObstacleType.CANYON else ObstacleType.RAISED_EDGE
                val ew = if (etype == ObstacleType.CANYON) 250f + random.nextInt(200) else 150f + random.nextInt(100)
                val eh = if (etype == ObstacleType.RAISED_EDGE) 40f + random.nextInt(40) else 30f
                pendingObstacles.add(Obstacle(width.toFloat() + 200f, height * groundY - eh, ew, eh, etype, random.nextInt(4)))
            }
            if (earthquakeTimer % 80 == 0) {
                pendingObstacles.add(Obstacle(width.toFloat() + 300f, height * groundY - 40f, 220f, 40f, ObstacleType.FALLEN_TREE, random.nextInt(2)))
            }
        } else {
            earthquakeShake = 0f
        }
    }

    private fun updateEnvironment(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastEnvironmentChangeTime < ENVIRONMENT_CHANGE_INTERVAL) return
        
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val tMode = prefs.getString("trex_time_mode", "random")
        val sMode = prefs.getString("trex_season_mode", "random")
        val wMode = prefs.getString("trex_weather_mode", "random")

        if (!force) {
            when(random.nextInt(3)) {
                0 -> if (tMode == "random") isNightMode = !isNightMode
                1 -> if (sMode == "random") currentSeason = Season.entries[(currentSeason.ordinal + 1) % Season.entries.size]
                2 -> if (wMode == "random") currentWeather = Weather.entries[(currentWeather.ordinal + 1) % Weather.entries.size]
            }
            lastEnvironmentChangeTime = now
            currentTheme = getEnvironmentTheme()
        } else {
            isNightMode = when (tMode) {
                "day" -> false
                "night" -> true
                else -> random.nextBoolean()
            }
            currentSeason = when (sMode) {
                "spring" -> Season.SPRING
                "summer" -> Season.SUMMER
                "autumn" -> Season.AUTUMN
                "winter" -> Season.WINTER
                else -> Season.entries.random()
            }
            currentWeather = when (wMode) {
                "sunny" -> Weather.SUNNY
                "rainy" -> Weather.RAINY
                "snowy" -> Weather.SNOWY
                else -> Weather.entries.random()
            }
            lastEnvironmentChangeTime = now
            currentTheme = getEnvironmentTheme()
        }
    }

    private fun updateDecorations(effectiveSpeed: Float) {
        clouds.forEach { it.x -= effectiveSpeed * 0.2f }
        clouds.removeAll { it.x < -200 }
        if (clouds.size < 3) spawnCloud(width.toFloat() + random.nextInt(500))

        groundDots.forEach { it.x -= effectiveSpeed }
        groundDots.removeAll { it.x < -50 }
        if (groundDots.size < 15) spawnGroundDot(width.toFloat())
    }

    private fun spawnCloud(x: Float) = clouds.add(PointF(x, 80f + random.nextInt(150)))
    private fun spawnGroundDot(x: Float) {
        if (height <= 0) return
        groundDots.add(PointF(x, height * groundY + 12f + random.nextInt(45)))
    }

    private fun spawnObstacle() {
        val baseType = when (random.nextInt(30)) {
            in 0..1 -> if (score > 400) ObstacleType.PTEROSAUR else ObstacleType.CACTUS
            in 2..5 -> ObstacleType.TREE
            in 6..7 -> ObstacleType.ROCK
            in 8..10 -> ObstacleType.CANYON
            in 11..12 -> ObstacleType.STUMP
            in 13..14 -> if (score > 1000) ObstacleType.BIG_DINO else ObstacleType.ROCK
            else -> ObstacleType.CACTUS
        }
        
        val isGroupable = baseType == ObstacleType.CACTUS || baseType == ObstacleType.TREE || 
                         baseType == ObstacleType.ROCK || baseType == ObstacleType.BIG_DINO || 
                         baseType == ObstacleType.PTEROSAUR || baseType == ObstacleType.STUMP
        val groupChance = when {
            score > 2500 -> 70
            score > 1500 -> 60
            score > 800 -> 40
            score > 300 -> 27
            else -> 15
        }
        
        val airTime = 2.0f * Math.abs(jumpStrength) / gravity
        val maxJumpDistance = gameSpeed * airTime
        val safeJumpWidth = maxJumpDistance * 0.75f 

        val count = if (isGroupable) {
            val roll = random.nextInt(100)
            // Stump always groups up
            if (baseType == ObstacleType.STUMP || roll < groupChance) {
                when {
                    baseType == ObstacleType.BIG_DINO -> 2 
                    baseType == ObstacleType.PTEROSAUR -> random.nextInt(2) + 2 
                    baseType == ObstacleType.STUMP -> random.nextInt(2) + 2
                    score > 3000 -> random.nextInt(3) + 2 
                    score > 2000 -> random.nextInt(2) + 2 
                    else -> 2
                }
            } else 1
        } else 1
        
        var currentGroupWidth = 0f
        var groupBaseY = -1f

        for (i in 0 until count) {
            val type = if (i > 0 && isGroupable && random.nextBoolean()) {
                val mixed = mutableListOf(ObstacleType.CACTUS, ObstacleType.TREE, ObstacleType.ROCK, ObstacleType.STUMP)
                if (baseType == ObstacleType.CACTUS) mixed.remove(ObstacleType.TREE)
                if (baseType == ObstacleType.TREE) mixed.remove(ObstacleType.CACTUS)
                mixed.random()
            } else baseType

            val variant = random.nextInt(4)
            var width: Float
            var height: Float
            val sizeBoost = (score / 1500f).coerceAtMost(1f) * 30f

            when(type) {
                ObstacleType.PTEROSAUR -> { 
                    val s = 1.0f + (random.nextFloat() * 0.5f) 
                    width = 90f * s; height = 60f * s 
                }
                ObstacleType.TREE -> {
                    height = 140f + random.nextInt(60) + sizeBoost
                    width = 60f + random.nextInt(40) + sizeBoost * 0.5f
                }
                ObstacleType.CANYON -> { 
                    width = 200f + random.nextInt(250) + sizeBoost * 2f
                    height = 35f 
                }
                ObstacleType.ROCK -> { 
                    width = 100f + random.nextInt(60) + sizeBoost
                    height = 60f + random.nextInt(60) + sizeBoost * 0.5f
                }
                ObstacleType.CACTUS -> { 
                    width = 40f + random.nextInt(40)
                    height = 80f + random.nextInt(80) + sizeBoost
                }
                ObstacleType.STUMP -> { width = 50f + sizeBoost * 0.5f; height = 40f }
                ObstacleType.METEOR -> { 
                    width = 70f + random.nextInt(40)
                    height = width
                }
                ObstacleType.THUNDERBOLT -> { width = 30f; height = 100f }
                ObstacleType.FIRE -> { width = 120f; height = 120f }
                ObstacleType.FALLEN_TREE -> { width = 180f; height = 40f }
                ObstacleType.RAISED_EDGE -> { width = 150f; height = 60f }
                ObstacleType.BIG_DINO -> {
                    val s = 1.0f + (random.nextFloat() * 0.8f) 
                    width = 160f * s
                    height = 130f * s 
                }
            }
            
            val groupSpacing = if (i > 0) 5f + random.nextInt(15) else 0f
            if (i > 0 && currentGroupWidth + groupSpacing + width > safeJumpWidth) {
                break 
            }

            val ox = this.width.toFloat() + currentGroupWidth + groupSpacing
            val y = if (type == ObstacleType.PTEROSAUR) {
                if (groupBaseY < 0) {
                    // More variety in starting heights
                    val h = PTERO_HEIGHTS[random.nextInt(PTERO_HEIGHTS.size)]
                    groupBaseY = (this.height * groundY) - h - random.nextInt(100)
                }
                // Keep birds in the same flock at similar heights
                groupBaseY + (random.nextFloat() - 0.5f) * 40f
            } else if (type == ObstacleType.METEOR || type == ObstacleType.THUNDERBOLT) {
                val meteorOx = this.width.toFloat() * 0.8f + random.nextInt(400)
                pendingObstacles.add(Obstacle(meteorOx, -200f, width, height, type, variant))
                continue 
            } else if (type == ObstacleType.CANYON) {
                this.height * groundY - 10f 
            } else {
                (this.height * groundY) - height
            }
            
            pendingObstacles.add(Obstacle(ox, y, width, height, type, variant))
            currentGroupWidth += groupSpacing + width
        }
        
        nextObstacleDistance = calculateRandomGap(maxJumpDistance, currentGroupWidth)
    }

    private fun calculateRandomGap(maxJumpDistance: Float, currentGroupWidth: Float): Float {
        val reactionDistance = gameSpeed * 25f 
        val minGap = (maxJumpDistance + reactionDistance) * 0.81f
        val maxExtraGap = 567f 
        return (minGap + random.nextFloat() * maxExtraGap + currentGroupWidth).coerceAtLeast(486f)
    }

    private fun checkCollision(obs: Obstacle): Boolean {
        val currentDinoHeight = 23 * dinoScale
        if (obs.type == ObstacleType.CANYON) {
            val actualGroundY = height * groundY - currentDinoHeight
            val isOnGround = dinoY >= actualGroundY - 5f
            
            if (isOnGround) {
                val dinoCenter = 100f + 12 * dinoScale
                if (dinoCenter > obs.x + 10f && dinoCenter < obs.x + obs.width - 10f) {
                    return true
                }
            }
            return false
        }
        
        dinoRect.set(100f, dinoY, 100f + 25 * dinoScale, dinoY + currentDinoHeight)
        obsRect.set(obs.x, obs.y, obs.x + obs.width, obs.y + obs.height)
        dinoRect.inset(15f, 10f)
        obsRect.inset(10f, 10f)
        return RectF.intersects(dinoRect, obsRect)
    }

    private fun gameOver(type: ObstacleType? = null) {
        if (isGameOver) return
        causeOfDeath = type
        isGameOver = true
        SoundManager.playError()
        // Ensure animation continues for celebration
        android.view.Choreographer.getInstance().removeFrameCallback(frameCallback)
        android.view.Choreographer.getInstance().postFrameCallback(frameCallback)
        
        val oldBest = highScore
        val isNewHigh = ScoreManager.updateHighScore(context, gameKey, score, currentMember.ordinal)
        if (isNewHigh) {
            highScore = score
            currentVictoryWord = celebrationManager.getRandomVictoryWord(context, gameKey)
        } else {
            currentVictoryWord = ""
        }
        celebrationManager.startOutcome(
            width = width.toFloat(),
            height = height.toFloat(),
            isWin = false,
            isNewHigh = isNewHigh,
            score = score,
            highScore = oldBest
        )
        onGameOver?.invoke(score)
    }

    override fun onDraw(canvas: Canvas) {
        if (width <= 0 || height <= 0) return
        super.onDraw(canvas)

        val shakeSave = canvas.save()
        try {
        if (earthquakeShake != 0f) {
            canvas.translate(earthquakeShake, earthquakeShake * 0.5f)
        }

        val theme = currentTheme ?: getEnvironmentTheme().also { currentTheme = it }
        val envWeather = when(currentWeather) {
            Weather.RAINY -> GameEnvironment.WeatherType.RAIN
            Weather.SNOWY -> GameEnvironment.WeatherType.SNOW
            else -> GameEnvironment.WeatherType.NONE
        }

        canvas.drawColor(theme.bgColor)

        GameEnvironment.draw(
            canvas, 
            GameEnvironment.BackgroundType.NONE,
            isNight = isNightMode, 
            weather = envWeather, 
            paint = paint, 
            particles = particles
        )

        paint.style = Paint.Style.FILL
        if (isNightMode) {
            for (star in stars) {
                paint.color = Color.WHITE
                paint.alpha = star.alpha
                canvas.drawCircle(star.x % width, star.y, star.size, paint)
            }
            paint.alpha = 255
            
            paint.color = theme.secondaryColor
            canvas.drawCircle(width - 150f, 150f, 45f, paint) 
            paint.color = theme.bgColor
            canvas.drawCircle(width - 125f, 140f, 40f, paint) 
        } else if (currentWeather == Weather.SUNNY) {
            val sunY = max(195f, height * 0.21f)
            paint.color = Color.argb(40, 255, 235, 59)
            canvas.drawCircle(width - 150f, sunY, 80f, paint)
            paint.color = theme.secondaryColor
            canvas.drawCircle(width - 150f, sunY, 55f, paint)
        }

        paint.color = theme.cloudColor
        for (cloud in clouds) {
            val cx = cloud.x
            val cy = cloud.y
            canvas.drawOval(cx, cy, cx + 100, cy + 40, paint)
            canvas.drawOval(cx + 20, cy - 20, cx + 80, cy + 20, paint)
            canvas.drawOval(cx + 40, cy, cx + 120, cy + 40, paint)
        }

        paint.color = theme.groundColor
        val lineY = height * groundY
        canvas.drawRect(0f, lineY, width.toFloat(), height.toFloat(), paint)
        
        drawGroundDecorations(canvas, theme)

        paint.color = theme.groundColor
        paint.strokeWidth = 3f
        canvas.drawLine(0f, lineY, width.toFloat(), lineY, paint)
        for (dot in groundDots) canvas.drawRect(dot.x, dot.y, dot.x + 4, dot.y + 4, paint)

        for (c in craters) {
            paint.color = COLOR_CRATER
            paint.alpha = (c.alpha * 0.8f).toInt()
            pathBuffer.reset()
            pathBuffer.moveTo(c.x, lineY)
            pathBuffer.lineTo(c.x + c.width * 0.2f, lineY + 30f)
            pathBuffer.lineTo(c.x + c.width * 0.5f, lineY + 50f)
            pathBuffer.lineTo(c.x + c.width * 0.8f, lineY + 30f)
            pathBuffer.lineTo(c.x + c.width, lineY)
            pathBuffer.close()
            canvas.drawPath(pathBuffer, paint)

            paint.color = Color.WHITE
            paint.alpha = (c.alpha * 0.3f).toInt()
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2f
            canvas.drawOval(c.x + 20f, lineY + 10f, c.x + c.width - 20f, lineY + 20f, paint)
            paint.style = Paint.Style.FILL
        }
        paint.alpha = 255

        for (p in runParticles) {
            paint.color = theme.groundColor
            paint.alpha = p.alpha
            canvas.drawCircle(p.x, p.y, p.size, paint)
        }
        paint.alpha = 255

        for (e in explosions) {
            paint.color = e.color
            paint.alpha = e.alpha
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 10f
            canvas.drawCircle(e.x, e.y, e.radius, paint)
            paint.style = Paint.Style.FILL
            canvas.drawCircle(e.x, e.y, e.radius * 0.6f, paint)
        }
        paint.alpha = 255

        for (obs in obstacles) {
            drawObstacle(canvas, obs, theme)
        }

        drawDino(canvas, 100f, dinoY, theme.dinoColor, theme.bgColor)

        if (nameShowFrames > 0 && !isPaused) {
            paint.style = Paint.Style.FILL
            paint.shader = null
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = 50f
            paint.typeface = monoBoldTypeface
            paint.color = theme.textColor
            paint.alpha = (nameShowFrames * 4).coerceAtMost(255)
            paint.setShadowLayer(3f, 0f, 0f, if (isNightMode) Color.BLACK else Color.WHITE)
            canvas.drawText(memberName, width / 2f, height * 0.4f, paint)
            paint.clearShadowLayer()
            paint.alpha = 255
        }

        paint.style = Paint.Style.FILL
        paint.shader = null
        paint.alpha = 255
        paint.typeface = monoBoldTypeface
        paint.textAlign = Paint.Align.RIGHT
        paint.textSize = 45f

        if (highScoreFlash > 0 && (highScoreFlash / 5) % 2 == 0) {
            paint.color = if (isNightMode) Color.YELLOW else COLOR_HIGHSCORE_DAY
        } else {
            paint.color = theme.textColor
        }

        val scoreX = width - max(50f, width * 0.04f)
        val scoreY = max(60f, height * 0.07f)
        if (cachedHudScore != score || cachedHudHigh != highScore) {
            cachedHudScore = score
            cachedHudHigh = highScore
            val highScoreStr = String.format(Locale.US, "%05d", highScore)
            val scoreStr = String.format(Locale.US, "%05d", score)
            cachedScoreHud = "$strHighScorePrefix $highScoreStr  $scoreStr"
        }
        canvas.drawText(cachedScoreHud, scoreX, scoreY, paint)
        paint.clearShadowLayer()

        // Quick Hint (Top/Left)
        if (nameShowFrames > 0 && !isPaused) {
            paint.textAlign = Paint.Align.LEFT
            paint.textSize = 28f
            paint.color = theme.textColor
            paint.alpha = (nameShowFrames * 4).coerceAtMost(255)
            canvas.drawText(strPressMenuOptions, max(50f, width * 0.04f), scoreY, paint)
            paint.alpha = 255
        }

        if (earthquakeTimer > 150) {
            paint.color = Color.RED
            paint.textSize = 60f
            paint.textAlign = Paint.Align.CENTER
            paint.typeface = monoBoldTypeface
            canvas.drawText(strEarthquake, width / 2f, height * 0.3f, paint)
        }

        if (isGameOver) {
            celebrationManager.draw(canvas)
            val title = currentVictoryWord.ifEmpty { strGameOver }
            drawOverlay(canvas, title, theme.textColor)
        } else if (isPaused) {
            drawOverlay(canvas, strGameTrex, theme.textColor)
        }
        } finally {
            canvas.restoreToCount(shakeSave)
        }
    }

    private fun drawObstacle(canvas: Canvas, obs: Obstacle, theme: Theme) {
        TRexDrawer.drawObstacle(canvas, obs, theme, paint, pathBuffer, isNightMode, animationFrame, walkFrame)
    }

    private fun drawDino(canvas: Canvas, x: Float, y: Float, color: Int, eyeColor: Int) {
        TRexDrawer.drawDino(canvas, x, y, color, eyeColor, dinoScale, isGameOver, causeOfDeath, walkFrame, isNightMode, animationFrame, obstacles, paint, pathBuffer, currentMember)
    }

    private fun drawGroundDecorations(canvas: Canvas, theme: Theme) {
        paint.style = Paint.Style.FILL
        for (dot in groundDots) {
            val dx = dot.x
            val dy = dot.y
            
            when (currentSeason) {
                Season.SPRING, Season.SUMMER -> {
                    paint.color = theme.cactusColor
                    paint.alpha = if (isNightMode) 60 else 100
                    canvas.drawRect(dx, dy, dx + 3, dy - 8, paint)
                    canvas.drawRect(dx - 3, dy, dx - 1, dy - 5, paint)
                    canvas.drawRect(dx + 4, dy, dx + 6, dy - 5, paint)
                }
                Season.AUTUMN -> {
                    paint.color = if (((dx.toInt() + dy.toInt()) and 1) == 0) COLOR_AUTUMN_1 else COLOR_AUTUMN_2
                    paint.alpha = if (isNightMode) 80 else 140
                    canvas.drawCircle(dx, dy, 4f, paint)
                }
                Season.WINTER -> {
                    paint.color = Color.WHITE
                    paint.alpha = if (isNightMode) 100 else 180
                    pathBuffer.reset()
                    pathBuffer.moveTo(dx, dy)
                    pathBuffer.lineTo(dx + 15, dy)
                    pathBuffer.lineTo(dx + 10, dy - 4)
                    pathBuffer.lineTo(dx + 5, dy - 4)
                    pathBuffer.close()
                    canvas.drawPath(pathBuffer, paint)
                }
            }
        }
        paint.alpha = 255
    }

    private fun drawOverlay(canvas: Canvas, title: String, textColor: Int) {
        paint.color = if (isNightMode) Color.argb(160, 0, 0, 0) else Color.argb(160, 255, 255, 255)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.textAlign = Paint.Align.CENTER
        
        if (isPaused && !isGameOver) {
            paint.textSize = 80f
            paint.color = textColor
            paint.setShadowLayer(5f, 2f, 2f, if (isNightMode) Color.BLACK else Color.WHITE)
            canvas.drawText(strSelectChar, width / 2f, height / 2f - 350f, paint)
            
            val member = DinoMember.entries[selectedMemberIndex]
            val previewScale = 10f 
            val previewX = width / 2f - (25 * previewScale / 2f)
            val previewY = height / 2f - 120f
            
            drawDinoPreview(canvas, previewX, previewY, previewScale, member)
            
            if (cachedPreviewIndex != selectedMemberIndex) {
                cachedPreviewIndex = selectedMemberIndex
                cachedPreviewName = memberDisplayName(member)
                cachedPreviewStrong = "$strStrongPrefix${context.getString(member.strongPointRes)}"
                cachedPreviewWeak = "$strWeakPrefix${context.getString(member.weakPointRes)}"
            }
            paint.textSize = 55f
            paint.color = COLOR_PREVIEW_NAME
            paint.setShadowLayer(10f, 0f, 0f, Color.argb(150, 255, 235, 59))
            canvas.drawText(cachedPreviewName, width / 2f, height / 2f + 140f, paint)
            paint.clearShadowLayer()
            
            paint.textSize = 34f
            paint.color = COLOR_STRONG
            canvas.drawText(cachedPreviewStrong, width / 2f, height / 2f + 195f, paint)
            
            paint.color = COLOR_WEAK
            canvas.drawText(cachedPreviewWeak, width / 2f, height / 2f + 245f, paint)
            
            paint.textSize = 38f
            paint.color = textColor
            canvas.drawText(strStartGame, width / 2f, height / 2f + 320f, paint)
        } else {
            paint.textSize = 90f
            paint.color = if (isGameOver) {
                if (isNightMode) COLOR_GAMEOVER_NIGHT else Color.RED
            } else textColor
            
            paint.setShadowLayer(5f, 2f, 2f, if (isNightMode) Color.BLACK else Color.WHITE)
            canvas.drawText(title, width / 2f, height / 2f - 30f, paint)
            
            paint.textSize = 35f
            paint.color = textColor
            if (isGameOver) {
                canvas.drawText("$strScoreLabel: $score", width / 2f, height / 2f + 50f, paint)
                canvas.drawText(strRestartHint, width / 2f, height / 2f + 100f, paint)
            }
        }
        paint.clearShadowLayer()
    }

    private fun drawDinoPreview(canvas: Canvas, x: Float, y: Float, scale: Float, member: DinoMember) {
        val theme = currentTheme ?: getEnvironmentTheme().also { currentTheme = it }
        TRexDrawer.drawDino(canvas, x, y, theme.dinoColor, theme.bgColor, scale, false, null, 0, isNightMode, animationFrame, emptyList(), paint, pathBuffer, member)
    }

    private fun getEnvironmentTheme(): Theme {
        val isRainy = currentWeather == Weather.RAINY
        val isSnowy = currentWeather == Weather.SNOWY
        
        return if (isNightMode) {
            val bgColor = COLOR_NIGHT_BG
            val textColor = Color.WHITE
            val cloudColor = if (isRainy) COLOR_NIGHT_CLOUD_RAIN else COLOR_NIGHT_CLOUD
            
            when (currentSeason) {
                Season.WINTER -> {
                    Theme(bgColor, textColor, COLOR_NIGHT_WINTER_DINO, cloudColor, COLOR_NIGHT_WINTER_GROUND, COLOR_NIGHT_WINTER_SEC, COLOR_NIGHT_CAC, COLOR_NIGHT_TREE, COLOR_NIGHT_BIRD, Color.WHITE)
                }
                Season.AUTUMN -> {
                    Theme(bgColor, textColor, COLOR_NIGHT_AUTUMN_DINO, cloudColor, COLOR_NIGHT_AUTUMN_GROUND, COLOR_NIGHT_AUTUMN_SEC, COLOR_NIGHT_CAC, COLOR_NIGHT_TREE, COLOR_NIGHT_BIRD, Color.WHITE)
                }
                else -> {
                    Theme(bgColor, textColor, COLOR_NIGHT_DEF_DINO, cloudColor, COLOR_NIGHT_DEF_GROUND, COLOR_NIGHT_DEF_SEC, COLOR_NIGHT_CAC, COLOR_NIGHT_TREE, COLOR_NIGHT_BIRD, Color.WHITE)
                }
            }
        } else {
            when (currentSeason) {
                Season.SPRING -> {
                    val bg = if (isRainy) COLOR_SPRING_BG_RAIN else COLOR_SPRING_BG
                    val cloud = if (isRainy) COLOR_SPRING_CLOUD_RAIN else COLOR_SPRING_CLOUD
                    Theme(bg, Color.BLACK, COLOR_DAY_CAC, cloud, COLOR_SPRING_GROUND, COLOR_DAY_SEC, COLOR_DAY_CAC, COLOR_DAY_TREE, COLOR_SPRING_BIRD, COLOR_SPRING_WEATHER)
                }
                Season.SUMMER -> {
                    val bg = if (isRainy) COLOR_SUMMER_BG_RAIN else COLOR_SUMMER_BG
                    val cloud = if (isRainy) COLOR_SPRING_CLOUD_RAIN else COLOR_SUMMER_CLOUD
                    Theme(bg, Color.BLACK, COLOR_SUMMER_DINO, cloud, COLOR_SUMMER_GROUND, COLOR_DAY_SEC, COLOR_DAY_CAC, COLOR_DAY_TREE, COLOR_SUMMER_BIRD, COLOR_SUMMER_DINO)
                }
                Season.AUTUMN -> {
                    val bg = if (isRainy) COLOR_AUTUMN_BG_RAIN else COLOR_AUTUMN_BG
                    val cloud = if (isRainy) COLOR_AUTUMN_CLOUD_RAIN else COLOR_AUTUMN_CLOUD
                    Theme(bg, Color.BLACK, COLOR_AUTUMN_DINO, cloud, COLOR_AUTUMN_GROUND, COLOR_DAY_SEC, COLOR_DAY_CAC, COLOR_DAY_TREE, COLOR_AUTUMN_BIRD, COLOR_AUTUMN_WEATHER)
                }
                Season.WINTER -> {
                    val bg = if (isSnowy) COLOR_WINTER_BG_SNOW else COLOR_WINTER_BG
                    val cloud = if (isSnowy) COLOR_WINTER_CLOUD_SNOW else COLOR_SUMMER_CLOUD
                    Theme(bg, Color.BLACK, COLOR_SPRING_WEATHER, cloud, COLOR_WINTER_GROUND, COLOR_DAY_SEC, COLOR_DAY_CAC, COLOR_DAY_TREE, COLOR_WINTER_BIRD, Color.WHITE)
                }
            }
        }
    }

    data class Theme(val bgColor: Int, val textColor: Int, val dinoColor: Int, val cloudColor: Int, val groundColor: Int, val secondaryColor: Int, val cactusColor: Int, val treeColor: Int, val birdColor: Int, val weatherColor: Int)
    enum class ObstacleType { CACTUS, PTEROSAUR, TREE, ROCK, CANYON, METEOR, THUNDERBOLT, STUMP, FIRE, FALLEN_TREE, RAISED_EDGE, BIG_DINO }
    data class Obstacle(var x: Float, var y: Float, var width: Float, var height: Float, var type: ObstacleType, var variant: Int = 0, var initialY: Float = y)
}
