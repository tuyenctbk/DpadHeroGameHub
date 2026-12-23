package com.tdpham.games.starfighter

import android.content.Context
import android.graphics.*
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.KeyEvent
import android.view.View
import com.tdpham.games.common.GameEnvironment
import com.tdpham.games.common.GamePalette
import com.tdpham.games.common.GameView
import com.tdpham.games.common.ScoreManager
import com.tdpham.games.common.SoundManager
import com.tdpham.games.common.CelebrationManager
import com.tdpham.games.R
import java.util.*
import kotlin.math.*

class StarFighterView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr), GameView {

    companion object {
        private const val COLOR_PHOENIX_FIRE = 0xFFFF9800.toInt()
        private const val COLOR_SHIELD_OUTER = 0x6600E5FF.toInt()
        private const val COLOR_SHIELD_INNER = 0xCC00E5FF.toInt()
        private const val COLOR_SHIELD_ENEMY = 0xAA00E5FF.toInt()
        private const val COLOR_BOSS_DARK = 0xFF4A148C.toInt()
        private const val COLOR_BOSS_BAR = 0xFF9C27B0.toInt()
        private const val COLOR_BIG_ARMOR = 0xFF880E4F.toInt()
        private const val COLOR_FAST_STRIPE = 0xFFF57F17.toInt()
        private const val COLOR_SWARM_CORE = 0xFF00F2FF.toInt()
        private const val COLOR_BOMBER_DARK = 0xFFE65100.toInt()
        private const val COLOR_SHIELDED_CORE = 0xFF006064.toInt()
        private const val COLOR_BULLET_GLOW_ENEMY = 0x44FF0000.toInt()
        private const val COLOR_BULLET_GLOW_PLAYER = 0x4400E5FF.toInt()
        private const val COLOR_PU_LIFE = 0xFFE91E63.toInt()
        private const val COLOR_PU_WEAPON = 0xFF4CAF50.toInt()
        private const val COLOR_PU_SHIELD = 0xFF00E5FF.toInt()
        private const val COLOR_SHIP_FAST = 0xFF78909C.toInt()
        private const val COLOR_SHIP_TANK = 0xFF37474F.toInt()
        private const val COLOR_SHIP_PHOENIX = 0xFFD84315.toInt()
        private const val COLOR_SHIP_BALANCED = 0xFF455A64.toInt()
        private const val COLOR_SHIP_PHOENIX_ACCENT = 0xFFFFD54F.toInt()
        private const val COLOR_ENGINE_OUTER = 0xFFFF5722.toInt()

        private const val COLOR_ENEMY_FAST = 0xFFFFEB3B.toInt()
        private const val COLOR_ENEMY_SWARM = 0xFFE040FB.toInt()
        private const val COLOR_ENEMY_NORMAL = 0xFFF44336.toInt()

        private const val MAX_PARTICLES = 150
        private const val MAX_BULLETS = 120
    }

    override var gameKey: String = "starfighter"
    override var onGameOver: ((Int) -> Unit)? = null

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var score = 0
    private var best = 0
    private var gameOver = false
    private var isPaused = true
    private var currentVictoryWord = ""
    private val celebrationManager = CelebrationManager()
    private val PREFS_NAME = "starfighter_settings"
    private val KEY_DIFFICULTY = "difficulty_index"
    private var currentDifficultyIndex = 1
    private var hintShowFrames = 0
    private var isInitialized = false

    private val KEY_SHIP_TYPE = "selected_ship_index"
    private var currentShipType = 0 // 0: Balanced, 1: Fast, 2: Tank
    private var playerSpeed = 16f
    private var currentTilt = 0f
    private var targetTilt = 0f

    private var playerX = 0f
    private var playerY = 0f
    private var lastPlayerX = 0f
    private val playerSize = 70f
    private var lives = 3
    private var invulnerableUntil = 0L
    private var hasPhoenixRevived = false

    private val bullets = mutableListOf<Bullet>()
    private val enemies = mutableListOf<Enemy>()
    private val powerUps = mutableListOf<PowerUp>()
    private val particles = mutableListOf<Particle>()
    private val bgParticles = mutableListOf<GameEnvironment.Particle>()
    private val random = Random()

    private var lastEnemySpawn = 0L
    private var lastBossScore = 0
    private var lastShoot = 0L
    private var gunLevel = 1
    private var powerUpEndTime = 0L
    private var bgType = GameEnvironment.BackgroundType.STARRY
    private val pressedKeys = mutableSetOf<Int>()
    private val screenShake = com.tdpham.games.common.ScreenShake()

    private val handler = Handler(Looper.getMainLooper())
    private val animHandler = Handler(Looper.getMainLooper())
    private val drawRect = RectF()
    private val animRunnable = object : Runnable {
        override fun run() {
            if (gameOver && celebrationManager.isActive()) {
                celebrationManager.update()
                invalidate()
                animHandler.postDelayed(this, 33)
            }
        }
    }
    private val strScoreLabel by lazy { context.getString(R.string.score_label) }
    private val strModeLabel by lazy { context.getString(R.string.mode_label) }
    private val strBestLabel by lazy { context.getString(R.string.best_label) }
    private val strMenuHint by lazy { context.getString(R.string.trex_press_menu_options) }
    private val strMissionFailed by lazy { context.getString(R.string.mission_failed_label) }
    private val strRestartHint by lazy { context.getString(R.string.restart_hint) }
    private val strGameStarfighter by lazy { context.getString(R.string.game_starfighter) }
    private val strPaused by lazy { context.getString(R.string.paused) }
    private val strStartGame by lazy { context.getString(R.string.start_game) }
    private val strResumeHint by lazy { context.getString(R.string.resume_hint) }
    private val strDiffLabels by lazy {
        arrayOf(
            context.getString(R.string.starfighter_difficulty_1),
            context.getString(R.string.starfighter_difficulty_2),
            context.getString(R.string.starfighter_difficulty_3)
        )
    }
    private val gameLoop = object : Runnable {
        override fun run() {
            if (!isPaused && !gameOver) {
                update()
                invalidate()
                handler.postDelayed(this, 16)
            }
        }
    }

    private val playerPath = Path()
    private val tempPath = Path()

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        resetGame()
    }

    override fun startGame() {
        requestFocus()
        isPaused = false
        handler.removeCallbacks(gameLoop)
        handler.post(gameLoop)
    }

    override fun pause() { 
        isPaused = true
        pressedKeys.clear()
        handler.removeCallbacks(gameLoop)
        animHandler.removeCallbacks(animRunnable)
    }
    
    override fun resume() { 
        requestFocus()
        if (gameOver) return
        isPaused = false
        handler.removeCallbacks(gameLoop)
        handler.post(gameLoop)
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (!hasWindowFocus) {
            pressedKeys.clear()
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0 && !isInitialized) {
            val wasPaused = isPaused
            resetGame()
            playerX = w / 2f
            playerY = (h - 250f).coerceIn(playerSize, (h - playerSize).coerceAtLeast(playerSize))
            isInitialized = true
            if (!wasPaused) {
                startGame()
            }
        }
    }

    override fun resetGame() {
        // Load difficulty and ship type from settings
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        currentDifficultyIndex = prefs.getInt(KEY_DIFFICULTY, 1).coerceIn(0, 2)
        currentShipType = prefs.getInt(KEY_SHIP_TYPE, 0).coerceIn(0, 4)

        score = 0
        lastBossScore = 0
        best = ScoreManager.getHighScore(context, gameKey, currentDifficultyIndex)
        gameOver = false
        isPaused = true
        celebrationManager.clear()
        gunLevel = 1

        // Ship Stats
        hasPhoenixRevived = false
        when(currentShipType) {
            1 -> { // Fast
                playerSpeed = 24f
                lives = 1
            }
            2 -> { // Tank
                playerSpeed = 14f
                lives = 5
            }
            3 -> { // Solar Flare (Glass Cannon)
                playerSpeed = 20f
                lives = 1
                gunLevel = 2
            }
            4 -> { // Phoenix
                playerSpeed = 18f
                lives = 2
            }
            else -> { // Balanced
                playerSpeed = 18f
                lives = 3
            }
        }
        
        // Difficulty adjustments to health (Difficulty still overrides base lives if very high/low)
        if (currentDifficultyIndex == 0) lives = (lives + 2).coerceAtMost(7)
        if (currentDifficultyIndex == 2) lives = (lives - 1).coerceAtLeast(1)

        invulnerableUntil = 0L
        powerUpEndTime = 0L
        bullets.clear()
        enemies.clear()
        powerUps.clear()
        particles.clear()
        bgParticles.clear()
        pressedKeys.clear()
        handler.removeCallbacks(gameLoop)
        bgType = listOf(GameEnvironment.BackgroundType.GRADIENT, GameEnvironment.BackgroundType.STARRY, GameEnvironment.BackgroundType.SOLID).random()
        repeat(60) {
            bgParticles.add(GameEnvironment.Particle(random.nextFloat() * 2000, random.nextFloat() * 2000, random.nextFloat() * 4 + 1))
        }
        
        hintShowFrames = 100
        invalidate()
    }

    override val supportsRevive: Boolean get() = true
    override val canRevive: Boolean get() = gameOver

    override fun reviveGame(): Boolean {
        if (!gameOver) return false
        gameOver = false
        isPaused = false
        lives = 2
        invulnerableUntil = System.currentTimeMillis() + 3500L
        bullets.removeAll { it.isEnemy }
        enemies.removeAll { it.type != EnemyType.BOSS && it.y > height * 0.45f }
        pressedKeys.clear()
        celebrationManager.clear()
        SoundManager.playSuccess()
        handler.removeCallbacks(gameLoop)
        handler.post(gameLoop)
        invalidate()
        return true
    }

    override fun toggleSound(): Boolean = SoundManager.toggleSound()

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (gameOver) {
            if (event != null && event.repeatCount > 0) return true
            if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                keyCode == KeyEvent.KEYCODE_ENTER ||
                keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
                keyCode == KeyEvent.KEYCODE_SPACE ||
                keyCode == KeyEvent.KEYCODE_BUTTON_A
            ) {
                resetGame(); startGame(); return true
            }
            return super.onKeyDown(keyCode, event)
        }
        if (isPaused) {
            if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                keyCode == KeyEvent.KEYCODE_ENTER ||
                keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
                keyCode == KeyEvent.KEYCODE_SPACE ||
                keyCode == KeyEvent.KEYCODE_BUTTON_A
            ) {
                if (event != null && event.repeatCount > 0) return true
                startGame(); return true
            }
            if (keyCode == KeyEvent.KEYCODE_MENU || keyCode == KeyEvent.KEYCODE_TAB || keyCode == KeyEvent.KEYCODE_O) {
                showOptions()
                return true
            }
            return super.onKeyDown(keyCode, event)
        }

        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_D,
            KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_S -> {
                pressedKeys.add(keyCode)
                return true
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_BUTTON_A -> {
                // Fire an instant burst shot on action press (BACK opens the pause menu)
                val now = System.currentTimeMillis()
                if (now - lastShoot > 110L && bullets.size < MAX_BULLETS) {
                    bullets.add(Bullet(playerX, playerY - 40f, -20f))
                    lastShoot = now
                    SoundManager.playClick()
                }
                return true
            }
            KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_TAB, KeyEvent.KEYCODE_O -> {
                showOptions()
                return true
            }
            KeyEvent.KEYCODE_M, KeyEvent.KEYCODE_VOLUME_MUTE -> {
                toggleSound()
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun showOptions() {
        pause()
        StarFighterOptionsDialog.show(context) {
            resetGame()
        }
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
        if (event.action == android.view.MotionEvent.ACTION_MOVE || event.action == android.view.MotionEvent.ACTION_DOWN) {
            if (gameOver || isPaused) {
                if (event.action == android.view.MotionEvent.ACTION_DOWN) {
                    performClick()
                    if (gameOver) resetGame()
                    startGame()
                }
                return true
            }
            
            // Ship follows mouse/touch
            playerX = event.x.coerceIn(playerSize, (width - playerSize).coerceAtLeast(playerSize))
            playerY = event.y.coerceIn(playerSize, (height - playerSize).coerceAtLeast(playerSize))
            return true
        }
        return super.onTouchEvent(event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        pressedKeys.remove(keyCode)
        return super.onKeyUp(keyCode, event)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        pressedKeys.clear()
        handler.removeCallbacksAndMessages(null)
        animHandler.removeCallbacksAndMessages(null)
    }

    private fun update() {
        if (isPaused || gameOver || width <= 0 || height <= 0) return
        if (hintShowFrames > 0) hintShowFrames--

        lastPlayerX = playerX
        targetTilt = 0f
        
        // DPAD / WASD Movement
        if (pressedKeys.contains(KeyEvent.KEYCODE_DPAD_LEFT) || pressedKeys.contains(KeyEvent.KEYCODE_A)) {
            playerX = (playerX - playerSpeed).coerceAtLeast(playerSize)
            targetTilt = -25f
        } else if (pressedKeys.contains(KeyEvent.KEYCODE_DPAD_RIGHT) || pressedKeys.contains(KeyEvent.KEYCODE_D)) {
            playerX = (playerX + playerSpeed).coerceAtMost(width - playerSize)
            targetTilt = 25f
        }
        
        if (pressedKeys.contains(KeyEvent.KEYCODE_DPAD_UP) || pressedKeys.contains(KeyEvent.KEYCODE_W)) playerY = (playerY - playerSpeed).coerceAtLeast(playerSize)
        if (pressedKeys.contains(KeyEvent.KEYCODE_DPAD_DOWN) || pressedKeys.contains(KeyEvent.KEYCODE_S)) playerY = (playerY + playerSpeed).coerceAtMost(height - playerSize)

        // Touch/Mouse Tilt Calculation
        if (pressedKeys.isEmpty()) {
            val dx = playerX - lastPlayerX
            targetTilt = (dx * 2f).coerceIn(-30f, 30f)
        }

        // Smooth tilt interpolation
        currentTilt += (targetTilt - currentTilt) * 0.12f

        val now = System.currentTimeMillis()
        
        val hasBoss = enemies.any { it.type == EnemyType.BOSS }
        if (!hasBoss && score >= lastBossScore + 2000) {
            lastBossScore = (score / 2000) * 2000
            enemies.add(Enemy(width / 2f, -150f, EnemyType.BOSS))
        }

        val spawnInterval = when(currentDifficultyIndex) { 0 -> 1500; 2 -> 800; else -> 1200 }
        if (!hasBoss && now - lastEnemySpawn > (spawnInterval - (score / 200) * 50).coerceAtLeast(500)) {
            val roll = random.nextFloat()
            val type = when {
                roll < 0.40 -> EnemyType.NORMAL
                roll < 0.60 -> EnemyType.FAST
                roll < 0.75 -> EnemyType.SWARMER
                roll < 0.88 -> EnemyType.SHIELDED
                else -> EnemyType.BIG
            }
            val finalType = if (type == EnemyType.BIG) {
                if (random.nextBoolean() && score > 800) EnemyType.BOMBER else EnemyType.BIG
            } else {
                type
            }
            val spawnSpan = max(1f, width - 150f)
            enemies.add(Enemy(random.nextFloat() * spawnSpan + 75f, -100f, finalType))
            lastEnemySpawn = now
        }

        val shootInterval = if (gunLevel >= 3) 250 else 350
        if (now - lastShoot > shootInterval && bullets.size < MAX_BULLETS) {
            if (now > powerUpEndTime) gunLevel = if (currentShipType == 3) 2 else 1
            
            when (gunLevel) {
                1 -> bullets.add(Bullet(playerX, playerY - 40, -18f))
                2 -> {
                    bullets.add(Bullet(playerX - 15, playerY - 30, -18f))
                    bullets.add(Bullet(playerX + 15, playerY - 30, -18f))
                }
                3 -> {
                    bullets.add(Bullet(playerX, playerY - 40, -20f))
                    bullets.add(Bullet(playerX - 25, playerY - 20, -20f, -3f))
                    bullets.add(Bullet(playerX + 25, playerY - 20, -20f, 3f))
                }
                else -> {
                    bullets.add(Bullet(playerX, playerY - 40, -22f))
                    bullets.add(Bullet(playerX - 20, playerY - 35, -22f))
                    bullets.add(Bullet(playerX + 20, playerY - 35, -22f))
                    bullets.add(Bullet(playerX - 40, playerY - 10, -22f, -4f))
                    bullets.add(Bullet(playerX + 40, playerY - 10, -22f, 4f))
                }
            }
            lastShoot = now
        }

        val bIter = bullets.iterator()
        while (bIter.hasNext()) {
            val b = bIter.next()
            b.y += b.vy
            b.x += b.vx
            if (b.y < -100 || b.y > height + 100 || b.x < -100 || b.x > width + 100) {
                bIter.remove()
                continue
            }

            if (b.isEnemy) {
                if (now > invulnerableUntil && abs(b.x - playerX) <= 25f && abs(b.y - playerY) <= 25f) {
                    playerHit()
                    bIter.remove()
                    if (gameOver) return
                    continue
                }
            }
        }

        val pUpIter = powerUps.iterator()
        while (pUpIter.hasNext()) {
            val pu = pUpIter.next()
            pu.y += 4f
            if (pu.y > height + 50) {
                pUpIter.remove()
            } else if (Math.abs(pu.x - playerX) < 50 && Math.abs(pu.y - playerY) < 50) {
                when(pu.type) {
                    PowerUpType.WEAPON -> { gunLevel = (gunLevel + 1).coerceAtMost(4); powerUpEndTime = now + 15000 }
                    PowerUpType.LIFE -> { lives = (lives + 1).coerceAtMost(max(5, lives)) }
                    PowerUpType.SHIELD -> { invulnerableUntil = now + 8000L }
                    PowerUpType.BOMB -> {
                        bullets.clear()
                        val eIterTemp = enemies.iterator()
                        while (eIterTemp.hasNext()) {
                            val enemy = eIterTemp.next()
                            if (enemy.type == EnemyType.BOSS) {
                                enemy.hp -= 15
                                enemy.blinkUntil = now + 1000L
                                if (enemy.hp <= 0) {
                                    spawnExplosion(enemy.x, enemy.y, enemy.color)
                                    score += 500
                                    SoundManager.playScore()
                                    eIterTemp.remove()
                                }
                            } else {
                                spawnExplosion(enemy.x, enemy.y, enemy.color)
                                score += when(enemy.type) {
                                    EnemyType.BOMBER -> 150
                                    EnemyType.BIG -> 100
                                    EnemyType.SHIELDED -> 80
                                    EnemyType.FAST -> 50
                                    EnemyType.SWARMER -> 30
                                    else -> 20
                                }
                                eIterTemp.remove()
                            }
                        }
                        screenShake.trigger(25, 35f)
                        SoundManager.playError()
                    }
                }
                SoundManager.playScore()
                pUpIter.remove()
            }
        }

        val eIter = enemies.iterator()
        while (eIter.hasNext()) {
            val e = eIter.next()
            if (e.type == EnemyType.BOSS) {
                if (e.y < 200f) {
                    e.y += 1.5f
                } else {
                    e.phase += 0.02f
                    e.x = width / 2f + Math.sin(e.phase.toDouble()).toFloat() * (width / 3f)
                }
            } else {
                val speedY = when(e.type) {
                    EnemyType.FAST -> 8f
                    EnemyType.BOMBER -> 1.8f
                    EnemyType.BIG -> 2.5f
                    EnemyType.SWARMER -> 5.5f
                    else -> 4.5f
                }
                e.y += speedY

                when(e.type) {
                    EnemyType.SWARMER -> {
                        e.phase += 0.1f
                        e.x = e.startX + Math.sin(e.phase.toDouble()).toFloat() * 120f
                    }
                    else -> {
                        val huntSpeed = when(e.type) {
                            EnemyType.FAST -> 4.5f
                            EnemyType.BIG -> 1.5f
                            EnemyType.BOMBER -> 0.8f
                            EnemyType.SHIELDED -> 2.2f
                            else -> 3f
                        }
                        if (e.y > 0 && e.y < height * 0.8f) {
                            if (e.x < playerX - 15) e.x += huntSpeed
                            else if (e.x > playerX + 15) e.x -= huntSpeed
                        }
                    }
                }
            }
            
            val shootChance = when(e.type) {
                EnemyType.BOSS -> 0.04f
                EnemyType.BOMBER -> 0.03f
                EnemyType.BIG -> 0.02f
                EnemyType.SHIELDED -> 0.015f
                EnemyType.FAST -> 0.005f
                EnemyType.SWARMER -> 0.002f
                else -> 0.01f
            }
            if (random.nextFloat() < shootChance && e.y > 0 && e.y < height * 0.7f) {
                when (e.type) {
                    EnemyType.BOSS -> {
                        bullets.add(Bullet(e.x, e.y + 60, 10f, 0f, true))
                        bullets.add(Bullet(e.x - 30, e.y + 50, 9f, -3f, true))
                        bullets.add(Bullet(e.x + 30, e.y + 50, 9f, 3f, true))
                    }
                    EnemyType.BOMBER -> {
                        bullets.add(Bullet(e.x, e.y + e.size * 0.6f, 8f, 0f, true))
                        bullets.add(Bullet(e.x, e.y + e.size * 0.6f, 7.5f, -2.5f, true))
                        bullets.add(Bullet(e.x, e.y + e.size * 0.6f, 7.5f, 2.5f, true))
                    }
                    EnemyType.SHIELDED -> {
                        bullets.add(Bullet(e.x, e.y + e.size * 0.6f, 15f, 0f, true))
                    }
                    else -> {
                        bullets.add(Bullet(e.x, e.y + e.size, 10f, 0f, true))
                    }
                }
            }
            
            if (now > invulnerableUntil &&
                playerX + 35f > e.x - e.size * 0.8f && playerX - 35f < e.x + e.size * 0.8f &&
                playerY + 35f > e.y - e.size * 0.8f && playerY - 35f < e.y + e.size * 0.8f
            ) {
                playerHit()
                spawnExplosion(e.x, e.y, e.color)
                eIter.remove()
                if (gameOver) break
                continue
            }

            val bIter2 = bullets.iterator()
            var destroyed = false
            while (bIter2.hasNext()) {
                val b = bIter2.next()
                if (!b.isEnemy && Math.abs(b.x - e.x) < e.size && Math.abs(b.y - e.y) < e.size) {
                    e.hp--
                    e.blinkUntil = System.currentTimeMillis() + 1000L
                    bIter2.remove()
                    if (e.hp <= 0) {
                        spawnExplosion(e.x, e.y, e.color)
                        score += when(e.type) {
                            EnemyType.BOSS -> 500
                            EnemyType.BOMBER -> 150
                            EnemyType.BIG -> 100
                            EnemyType.SHIELDED -> 80
                            EnemyType.FAST -> 50
                            EnemyType.SWARMER -> 30
                            else -> 20
                        }
                        if (random.nextFloat() < 0.16) {
                            val roll = random.nextFloat()
                            val pType = when {
                                roll < 0.45 -> PowerUpType.WEAPON
                                roll < 0.65 -> PowerUpType.SHIELD
                                roll < 0.80 -> PowerUpType.BOMB
                                else -> if (lives < 5) PowerUpType.LIFE else PowerUpType.WEAPON
                            }
                            powerUps.add(PowerUp(e.x, e.y, pType))
                        }
                        SoundManager.playScore()
                        destroyed = true
                    }
                    break
                }
            }
            if (destroyed) eIter.remove()
            else if (e.y > height + 150) eIter.remove()
        }

        val pIter = particles.iterator()
        while (pIter.hasNext()) {
            val p = pIter.next()
            p.update()
            if (p.life <= 0) pIter.remove()
        }
    }

    private fun playerHit() {
        lives--
        if (lives <= 0 && currentShipType == 4 && !hasPhoenixRevived) {
            lives = 1
            hasPhoenixRevived = true
            invulnerableUntil = System.currentTimeMillis() + 4000L // 4s shield
            screenShake.trigger(20, 30f)
            spawnExplosion(playerX, playerY, COLOR_PHOENIX_FIRE) // Orange fire explosion
            SoundManager.playScore() // Play success sound as rebirth
            return
        }
        screenShake.trigger(12, 20f)
        spawnExplosion(playerX, playerY, Color.CYAN)
        SoundManager.playError()
        if (lives <= 0) {
            endGame()
        } else {
            invulnerableUntil = System.currentTimeMillis() + 2000L
        }
    }

    private fun spawnExplosion(x: Float, y: Float, color: Int) {
        repeat(20) {
            if (particles.size < MAX_PARTICLES) {
                particles.add(Particle(x, y, color, random))
            }
        }
    }

    private fun endGame() {
        if (gameOver) return
        gameOver = true
        val oldBest = best
        val isNewHigh = ScoreManager.updateHighScore(context, gameKey, score, currentDifficultyIndex)
        if (isNewHigh) {
            best = score
            currentVictoryWord = celebrationManager.getRandomVictoryWord(context, "win_highscore")
        } else {
            currentVictoryWord = ""
        }
        celebrationManager.startOutcome(width.toFloat(), height.toFloat(), isWin = false, isNewHigh = isNewHigh, score = score, highScore = oldBest)
        animHandler.removeCallbacks(animRunnable)
        if (celebrationManager.isActive()) {
            animHandler.post(animRunnable)
        }
        onGameOver?.invoke(score)
    }

    override fun onDraw(canvas: Canvas) {
        if (width <= 0 || height <= 0) return
        val saveCount = canvas.save()
        try {
        val now = System.currentTimeMillis()
        val needsInvalidate = screenShake.apply(canvas)

        if (playerX == 0f) { playerX = width / 2f; playerY = height - 250f }
        
        GameEnvironment.draw(canvas, bgType, isNight = true, paint = paint, particles = bgParticles)

        paint.style = Paint.Style.FILL
        particles.forEach { 
            paint.color = it.color
            paint.alpha = (it.life * 255).toInt()
            canvas.drawCircle(it.x, it.y, it.size, paint)
        }
        paint.alpha = 255

        if (!gameOver) {
            val isInvulnerable = now < invulnerableUntil
            if (!isInvulnerable || (now / 100) % 2 == 0L) {
                drawPlayerShip(canvas, playerX, playerY, now)
            }
            if (isInvulnerable) {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 5f
                val shieldPulse = (sin(now / 100.0).toFloat() + 1f) * 2f
                paint.color = COLOR_SHIELD_OUTER
                canvas.drawCircle(playerX, playerY, 48f + shieldPulse, paint)
                paint.strokeWidth = 2f
                paint.color = COLOR_SHIELD_INNER
                canvas.drawCircle(playerX, playerY, 45f + shieldPulse, paint)
                paint.style = Paint.Style.FILL
            }
        }

        for (e in enemies) {
            val isBlinking = now < e.blinkUntil
            val baseColor = if (isBlinking && (now / 80) % 2 == 0L) Color.WHITE else e.color
            paint.color = baseColor
            
            when (e.type) {
                EnemyType.BOSS -> {
                    // Outer wing shapes
                    tempPath.reset()
                    tempPath.moveTo(e.x - e.size, e.y)
                    tempPath.lineTo(e.x - e.size * 0.8f, e.y - e.size * 0.5f)
                    tempPath.lineTo(e.x + e.size * 0.8f, e.y - e.size * 0.5f)
                    tempPath.lineTo(e.x + e.size, e.y)
                    tempPath.lineTo(e.x + e.size * 0.7f, e.y + e.size * 0.4f)
                    tempPath.lineTo(e.x - e.size * 0.7f, e.y + e.size * 0.4f)
                    tempPath.close()
                    canvas.drawPath(tempPath, paint)

                    // Side engines (Darker purple/accent)
                    paint.color = COLOR_BOSS_DARK
                    canvas.drawRect(e.x - e.size * 0.8f, e.y - e.size * 0.4f, e.x - e.size * 0.5f, e.y + e.size * 0.3f, paint)
                    canvas.drawRect(e.x + e.size * 0.5f, e.y - e.size * 0.4f, e.x + e.size * 0.8f, e.y + e.size * 0.3f, paint)

                    // Glowing energy core (Red/Orange pulsing)
                    paint.color = if ((now / 150) % 2 == 0L) Color.RED else Color.YELLOW
                    canvas.drawCircle(e.x, e.y, e.size * 0.25f, paint)

                    // Core center
                    paint.color = Color.WHITE
                    canvas.drawCircle(e.x, e.y, e.size * 0.12f, paint)

                    // Front turrets
                    paint.color = Color.DKGRAY
                    canvas.drawRect(e.x - 30, e.y + e.size * 0.3f, e.x - 15, e.y + e.size * 0.5f, paint)
                    canvas.drawRect(e.x + 15, e.y + e.size * 0.3f, e.x + 30, e.y + e.size * 0.5f, paint)
                }
                EnemyType.BIG -> {
                    tempPath.reset()
                    // Angular wing shape
                    tempPath.moveTo(e.x - e.size, e.y - e.size * 0.2f)
                    tempPath.lineTo(e.x - e.size * 0.4f, e.y - e.size)
                    tempPath.lineTo(e.x + e.size * 0.4f, e.y - e.size)
                    tempPath.lineTo(e.x + e.size, e.y - e.size * 0.2f)
                    tempPath.lineTo(e.x + e.size * 0.6f, e.y + e.size * 0.8f)
                    tempPath.lineTo(e.x - e.size * 0.6f, e.y + e.size * 0.8f)
                    tempPath.close()
                    canvas.drawPath(tempPath, paint)

                    // Armor plates (Darker red/pink)
                    paint.color = COLOR_BIG_ARMOR
                    canvas.drawRect(e.x - e.size * 0.3f, e.y - e.size * 0.6f, e.x + e.size * 0.3f, e.y + e.size * 0.4f, paint)

                    // Bright yellow cockpit
                    paint.color = Color.YELLOW
                    canvas.drawCircle(e.x, e.y - e.size * 0.1f, 15f, paint)
                }
                EnemyType.FAST -> {
                    tempPath.reset()
                    tempPath.moveTo(e.x, e.y + e.size * 1.2f)
                    tempPath.lineTo(e.x - e.size, e.y - e.size * 0.6f)
                    tempPath.lineTo(e.x - e.size * 0.3f, e.y - e.size)
                    tempPath.lineTo(e.x + e.size * 0.3f, e.y - e.size)
                    tempPath.lineTo(e.x + e.size, e.y - e.size * 0.6f)
                    tempPath.close()
                    canvas.drawPath(tempPath, paint)

                    // Side stripe details
                    paint.color = COLOR_FAST_STRIPE // Gold
                    canvas.drawCircle(e.x - e.size * 0.4f, e.y - e.size * 0.2f, 6f, paint)
                    canvas.drawCircle(e.x + e.size * 0.4f, e.y - e.size * 0.2f, 6f, paint)
                }
                EnemyType.SWARMER -> {
                    tempPath.reset()
                    tempPath.moveTo(e.x, e.y + e.size)
                    tempPath.lineTo(e.x - e.size, e.y - e.size * 0.5f)
                    tempPath.lineTo(e.x, e.y - e.size)
                    tempPath.lineTo(e.x + e.size, e.y - e.size * 0.5f)
                    tempPath.close()
                    canvas.drawPath(tempPath, paint)
                    paint.color = COLOR_SWARM_CORE
                    canvas.drawCircle(e.x, e.y + e.size * 0.2f, 6f, paint)
                }
                EnemyType.BOMBER -> {
                    tempPath.reset()
                    tempPath.moveTo(e.x - e.size, e.y - e.size * 0.3f)
                    tempPath.lineTo(e.x - e.size * 0.7f, e.y - e.size * 0.8f)
                    tempPath.lineTo(e.x + e.size * 0.7f, e.y - e.size * 0.8f)
                    tempPath.lineTo(e.x + e.size, e.y - e.size * 0.3f)
                    tempPath.lineTo(e.x + e.size * 0.5f, e.y + e.size * 0.6f)
                    tempPath.lineTo(e.x - e.size * 0.5f, e.y + e.size * 0.6f)
                    tempPath.close()
                    canvas.drawPath(tempPath, paint)
                    paint.color = COLOR_BOMBER_DARK
                    canvas.drawRect(e.x - e.size * 0.4f, e.y - e.size * 0.5f, e.x + e.size * 0.4f, e.y + e.size * 0.2f, paint)
                    paint.color = Color.RED
                    canvas.drawCircle(e.x - e.size * 0.3f, e.y + e.size * 0.3f, 8f, paint)
                    canvas.drawCircle(e.x + e.size * 0.3f, e.y + e.size * 0.3f, 8f, paint)
                }
                EnemyType.SHIELDED -> {
                    tempPath.reset()
                    tempPath.addCircle(e.x, e.y, e.size * 0.7f, Path.Direction.CW)
                    canvas.drawPath(tempPath, paint)
                    paint.color = COLOR_SHIELDED_CORE
                    canvas.drawCircle(e.x, e.y, e.size * 0.4f, paint)
                    paint.color = Color.WHITE
                    canvas.drawCircle(e.x, e.y, e.size * 0.2f, paint)
                    if (e.hp > 2) {
                          paint.style = Paint.Style.STROKE
                          paint.strokeWidth = 5f
                          val pulse = (sin(now / 80.0).toFloat() + 1f) * 2f
                          paint.color = COLOR_SHIELD_OUTER
                          canvas.drawCircle(e.x, e.y, e.size * 0.95f + pulse, paint)
                          paint.color = COLOR_SHIELD_ENEMY
                          canvas.drawCircle(e.x, e.y, e.size * 0.8f + pulse, paint)
                          paint.style = Paint.Style.FILL
                    }
                }
                else -> { // NORMAL (Bug/Invader style)
                    tempPath.reset()
                    tempPath.moveTo(e.x - e.size * 0.5f, e.y + e.size)
                    tempPath.lineTo(e.x - e.size, e.y)
                    tempPath.lineTo(e.x - e.size * 0.8f, e.y - e.size * 0.6f)
                    tempPath.lineTo(e.x - e.size * 0.3f, e.y - e.size)
                    tempPath.lineTo(e.x + e.size * 0.3f, e.y - e.size)
                    tempPath.lineTo(e.x + e.size * 0.8f, e.y - e.size * 0.6f)
                    tempPath.lineTo(e.x + e.size, e.y)
                    tempPath.lineTo(e.x + e.size * 0.5f, e.y + e.size)
                    tempPath.close()
                    canvas.drawPath(tempPath, paint)

                    paint.color = Color.WHITE
                    canvas.drawCircle(e.x - 12, e.y - 10, 8f, paint)
                    canvas.drawCircle(e.x + 12, e.y - 10, 8f, paint)
                    paint.color = Color.RED
                    canvas.drawCircle(e.x - 12, e.y - 10, 3f, paint)
                    canvas.drawCircle(e.x + 12, e.y - 10, 3f, paint)
                }
            }
        }

        bullets.forEach {
            // Bullet Glow
            paint.color = if (it.isEnemy) COLOR_BULLET_GLOW_ENEMY else COLOR_BULLET_GLOW_PLAYER
            canvas.drawCircle(it.x, it.y, 14f, paint)
            
            paint.color = if (it.isEnemy) Color.RED else Color.CYAN
            paint.style = Paint.Style.FILL
            drawRect.set(it.x - 3.5f, it.y - 14f, it.x + 3.5f, it.y + 14f)
            canvas.drawRoundRect(drawRect, 3f, 3f, paint)
            
            paint.color = Color.WHITE
            canvas.drawRect(it.x - 1f, it.y - 8f, it.x + 1f, it.y + 8f, paint)
        }

        powerUps.forEach { pu ->
            paint.style = Paint.Style.FILL
            paint.color = when(pu.type) {
                PowerUpType.LIFE -> COLOR_PU_LIFE
                PowerUpType.WEAPON -> COLOR_PU_WEAPON
                PowerUpType.SHIELD -> COLOR_PU_SHIELD
                PowerUpType.BOMB -> COLOR_PHOENIX_FIRE
            }
            canvas.drawCircle(pu.x, pu.y, 22f, paint)
            
            paint.color = Color.WHITE
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2f
            canvas.drawCircle(pu.x, pu.y, 26f, paint)
            
            paint.reset()
            paint.isAntiAlias = true
            paint.color = Color.WHITE
            paint.textSize = 24f
            paint.typeface = Typeface.DEFAULT_BOLD
            paint.textAlign = Paint.Align.CENTER
            val text = when(pu.type) {
                PowerUpType.LIFE -> "L"
                PowerUpType.WEAPON -> "W"
                PowerUpType.SHIELD -> "S"
                PowerUpType.BOMB -> "B"
            }
            val fontMetrics = paint.fontMetrics
            val yOffset = (fontMetrics.descent + fontMetrics.ascent) / 2f
            canvas.drawText(text, pu.x, pu.y - yOffset, paint)
        }

        // HUD
        paint.reset()
        paint.isAntiAlias = true
        paint.color = Color.WHITE
        paint.textSize = 34f
        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.LEFT
        val hudY = max(55f, height * 0.065f)
        val leftX = max(45f, width * 0.04f)
        val rightX = min(width - 45f, width * 0.96f)

        canvas.drawText("$strScoreLabel: $score", leftX, hudY, paint)
        paint.textAlign = Paint.Align.CENTER
        paint.color = Color.LTGRAY
        val modeStr = strDiffLabels[currentDifficultyIndex.coerceIn(0, 2)]
        val cleanMode = modeStr.substringAfter(":").substringAfter("：").trim().ifEmpty { modeStr }
        canvas.drawText("$strModeLabel: $cleanMode", width / 2f, hudY, paint)

        paint.textAlign = Paint.Align.RIGHT
        paint.color = Color.WHITE
        canvas.drawText("$strBestLabel: ${max(best, score)}", rightX, hudY, paint)

        paint.textAlign = Paint.Align.LEFT
        paint.color = Color.RED
        val livesStr = "❤ ".repeat(lives.coerceAtLeast(0))
        canvas.drawText(livesStr, leftX, hudY + 42f, paint)

        // Quick Hint (Top/Left)
        if (hintShowFrames > 0) {
            paint.textAlign = Paint.Align.LEFT
            paint.textSize = 26f
            paint.color = Color.WHITE
            paint.alpha = (hintShowFrames * 3).coerceAtMost(255)
            canvas.drawText(strMenuHint, leftX, hudY + 80f, paint)
            paint.alpha = 255
        }

        // Draw Boss Health Bar if Boss exists
        val boss = enemies.firstOrNull { it.type == EnemyType.BOSS }
        if (boss != null) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 4f
            paint.color = Color.WHITE
            val barW = width * 0.6f
            val barX = width * 0.2f
            val barY = hudY + 50f
            drawRect.set(barX, barY, barX + barW, barY + 24f)
            canvas.drawRoundRect(drawRect, 6f, 6f, paint)

            paint.style = Paint.Style.FILL
            paint.color = COLOR_BOSS_BAR
            val hpPct = (boss.hp.toFloat() / boss.maxHp.coerceAtLeast(1)).coerceIn(0f, 1f)
            drawRect.set(barX + 4, barY + 4, barX + 4 + (barW - 8) * hpPct, barY + 20f)
            canvas.drawRoundRect(drawRect, 4f, 4f, paint)

            paint.textSize = 24f
            paint.textAlign = Paint.Align.CENTER
            paint.color = Color.WHITE
            canvas.drawText("BOSS CLASS MOTHERSHIP", width / 2f, barY - 10f, paint)
        }

        if (gameOver) {
            celebrationManager.draw(canvas)
            val title = if (currentVictoryWord.isNotEmpty()) currentVictoryWord else strMissionFailed
            drawOverlay(canvas, title, "$strScoreLabel: $score\n$strRestartHint")
        } else if (isPaused) {
            val title = if (score == 0) strGameStarfighter else strPaused
            val hint = if (score == 0) strStartGame else strResumeHint
            drawOverlay(canvas, title, hint)
        }

        if (needsInvalidate) invalidate()
        } finally {
            canvas.restoreToCount(saveCount)
        }
    }

    private fun drawPlayerShip(canvas: Canvas, x: Float, y: Float, now: Long) {
        val shipSave = canvas.save()
        try {
            // Use smoothed tilt
            canvas.rotate(currentTilt, x, y)

        paint.style = Paint.Style.FILL
        
        // Colors based on ship type
        val primaryColor = when(currentShipType) {
            1 -> COLOR_SHIP_FAST // Light Steel (Fast)
            2 -> COLOR_SHIP_TANK // Dark Metal (Tank)
            3 -> COLOR_BOMBER_DARK // Orange (Solar Flare)
            4 -> COLOR_SHIP_PHOENIX // Flame Orange (Phoenix)
            else -> COLOR_SHIP_BALANCED // Blue Gray (Balanced)
        }
        val accentColor = when(currentShipType) {
            1 -> Color.YELLOW // Fast
            2 -> COLOR_PU_LIFE // Tank
            3 -> Color.YELLOW // Solar Flare
            4 -> COLOR_SHIP_PHOENIX_ACCENT // Phoenix
            else -> Color.CYAN // Balanced
        }

        paint.color = primaryColor
        playerPath.reset()
        
        // Shapes based on ship type
        when(currentShipType) {
            1 -> { // Fast - Sleek/Pointy
                playerPath.moveTo(x - 40, y + 20)
                playerPath.lineTo(x, y - 50)
                playerPath.lineTo(x + 40, y + 20)
                playerPath.lineTo(x, y + 5)
            }
            2 -> { // Tank - Bulky/Wide
                playerPath.moveTo(x - 70, y + 40)
                playerPath.lineTo(x - 60, y - 20)
                playerPath.lineTo(x, y - 40)
                playerPath.lineTo(x + 60, y - 20)
                playerPath.lineTo(x + 70, y + 40)
                playerPath.lineTo(x, y + 25)
            }
            3 -> { // Solar Flare - Trident shape
                playerPath.moveTo(x - 55, y + 30)
                playerPath.lineTo(x - 55, y - 30) // Side cannon left
                playerPath.lineTo(x - 35, y)
                playerPath.lineTo(x, y - 50) // Central nose
                playerPath.lineTo(x + 35, y)
                playerPath.lineTo(x + 55, y - 30) // Side cannon right
                playerPath.lineTo(x + 55, y + 30)
                playerPath.lineTo(x, y + 15)
            }
            4 -> { // Phoenix - Winged shape
                playerPath.moveTo(x - 65, y + 30)
                playerPath.lineTo(x - 50, y - 10)
                playerPath.lineTo(x - 30, y - 15)
                playerPath.lineTo(x, y - 45) // Central nose
                playerPath.lineTo(x + 30, y - 15)
                playerPath.lineTo(x + 50, y - 10)
                playerPath.lineTo(x + 65, y + 30)
                playerPath.lineTo(x, y + 20)
            }
            else -> { // Balanced
                playerPath.moveTo(x - 60, y + 30)
                playerPath.lineTo(x, y - 20)
                playerPath.lineTo(x + 60, y + 30)
                playerPath.lineTo(x, y + 10)
            }
        }
        playerPath.close()
        canvas.drawPath(playerPath, paint)

        paint.color = accentColor
        playerPath.reset()
        when(currentShipType) {
            1 -> {
                playerPath.moveTo(x, y - 60)
                playerPath.lineTo(x - 10, y + 30)
                playerPath.lineTo(x + 10, y + 30)
            }
            2 -> {
                playerPath.moveTo(x, y - 50)
                playerPath.lineTo(x - 30, y + 40)
                playerPath.lineTo(x + 30, y + 40)
            }
            3 -> {
                playerPath.moveTo(x, y - 60)
                playerPath.lineTo(x - 15, y + 35)
                playerPath.lineTo(x + 15, y + 35)
            }
            4 -> {
                playerPath.moveTo(x, y - 55)
                playerPath.lineTo(x - 25, y + 35)
                playerPath.lineTo(x + 25, y + 35)
            }
            else -> {
                playerPath.moveTo(x, y - 50)
                playerPath.lineTo(x - 20, y + 40)
                playerPath.lineTo(x + 20, y + 40)
            }
        }
        playerPath.close()
        canvas.drawPath(playerPath, paint)

        paint.color = Color.WHITE
        canvas.drawCircle(x, y - 10, 8f, paint)

        if ((now / 40) % 2 == 0L) {
            val engineY = if (currentShipType == 2) 55f else 45f
            
            // Outer flame
            paint.color = COLOR_ENGINE_OUTER // Deep Orange
            canvas.drawCircle(x, y + engineY + 12, 12f + random.nextFloat() * 5, paint)
            
            // Inner flame
            paint.color = Color.YELLOW
            canvas.drawCircle(x, y + engineY + 5, 8f + random.nextFloat() * 3, paint)
            
            // Core
            paint.color = Color.WHITE
            canvas.drawCircle(x, y + engineY, 5f, paint)
        }
        } finally {
            canvas.restoreToCount(shipSave)
        }
    }

    private fun drawOverlay(canvas: Canvas, title: String, sub: String) {
        paint.color = GamePalette.OVERLAY
        drawRect.set(0f, 0f, width.toFloat(), height.toFloat())
        canvas.drawRect(drawRect, paint)
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 80f
        paint.color = Color.WHITE
        canvas.drawText(title, width / 2f, height / 2f, paint)
        paint.textSize = 35f
        val lines = sub.split("\n")
        lines.forEachIndexed { i, s ->
            canvas.drawText(s, width / 2f, height / 2f + 60f + i * 45f, paint)
        }
    }

    data class Bullet(var x: Float, var y: Float, val vy: Float, var vx: Float = 0f, val isEnemy: Boolean = false)
    enum class EnemyType { NORMAL, FAST, BIG, BOSS, SWARMER, BOMBER, SHIELDED }
    data class Enemy(var x: Float, var y: Float, val type: EnemyType) {
        val size = when(type) {
            EnemyType.BOSS -> 120f
            EnemyType.BOMBER -> 80f
            EnemyType.BIG -> 70f
            EnemyType.SHIELDED -> 55f
            EnemyType.FAST -> 35f
            EnemyType.SWARMER -> 30f
            else -> 50f
        }
        var hp = when(type) {
            EnemyType.BOSS -> 30
            EnemyType.BOMBER -> 8
            EnemyType.BIG -> 6
            EnemyType.SHIELDED -> 4
            else -> 1
        }
        val maxHp = hp
        val color = when(type) {
            EnemyType.BOSS -> COLOR_BOSS_BAR
            EnemyType.BOMBER -> COLOR_PHOENIX_FIRE
            EnemyType.BIG -> COLOR_PU_LIFE
            EnemyType.SHIELDED -> COLOR_PU_SHIELD
            EnemyType.FAST -> COLOR_ENEMY_FAST
            EnemyType.SWARMER -> COLOR_ENEMY_SWARM
            else -> COLOR_ENEMY_NORMAL
        }
        var blinkUntil: Long = 0L
        var phase: Float = 0f
        var startX: Float = x
    }
    enum class PowerUpType { WEAPON, LIFE, SHIELD, BOMB }
    data class PowerUp(val x: Float, var y: Float, val type: PowerUpType)
    class Particle(var x: Float, var y: Float, val color: Int, random: Random) {
        var vx = random.nextFloat() * 12 - 6
        var vy = random.nextFloat() * 12 - 6
        var life = 1.0f
        val size = random.nextFloat() * 6 + 2
        fun update() { x += vx; y += vy; life -= 0.03f }
    }
}
