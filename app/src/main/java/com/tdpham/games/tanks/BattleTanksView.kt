package com.tdpham.games.tanks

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
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

class BattleTanksView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr), GameView {
    override var gameKey: String = "battle_tanks"
    override var onGameOver: ((Int) -> Unit)? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    private val rows = 13
    private val cols = 13
    private var cellW = 0f
    private var cellH = 0f

    private val grid = Array(rows) { IntArray(cols) } // 0:Empty, 1:Brick, 2:Steel, 3:Base, 4:Trees
    private var player = Tank(6, 12, 0, true)
    private val enemies = mutableListOf<Tank>()
    private val bullets = mutableListOf<Bullet>()
    private val particles = mutableListOf<GameEnvironment.Particle>()
    
    private var score = 0
    private var best = 0
    private var gameOver = false
    private var gamePaused = true
    private var level = 1
    private var startingLevel = 1
    private var isLevelLoading = false
    private var isLevelCleared = false
    private var currentVictoryWord = ""
    private val celebrationManager = CelebrationManager()
    private val PREFS_NAME = "battle_tanks_settings"
    private val KEY_START_LEVEL = "start_level"
    private val KEY_TANK_TYPE = "selected_tank_type"
    private var selectedTankType = 0
    private var playerLives = 3
    private val hints = listOf(
        "Press MENU for Options",
        "Press BACK for Help / Pause",
        "Use D-PAD to Move & Aim",
        "Tanks shoot automatically"
    )
    private var currentHintIndex = 0
    private var hintFrameCounter = 0
    private var isInitialized = false

    private val strScore by lazy { context.getString(R.string.score_label) }
    private val strLevel by lazy { context.getString(R.string.level_label) }
    private val strBest by lazy { context.getString(R.string.best_label) }
    private val strMissionFailed by lazy { context.getString(R.string.mission_failed_label) }
    private val strRestartHint by lazy { context.getString(R.string.restart_hint) }
    private val strVictory by lazy { context.getString(R.string.victory_label) }
    private val strContinueHint by lazy { context.getString(R.string.continue_hint) }
    private val strGameTanks by lazy { context.getString(R.string.game_tanks) }
    private val strStartGame by lazy { context.getString(R.string.start_game) }
    
    private var bgType = GameEnvironment.BackgroundType.SOLID
    private var isNight = false

    private val handler = Handler(Looper.getMainLooper())
    private val animHandler = Handler(Looper.getMainLooper())
    private val gridRect = RectF()
    private val tempPath = Path()
    private val animRunnable = object : Runnable {
        override fun run() {
            if ((gameOver || isLevelCleared) && celebrationManager.isActive()) {
                celebrationManager.update()
                invalidate()
                animHandler.postDelayed(this, 50)
            }
        }
    }
    private val gameLoop = object : Runnable {
        override fun run() {
            if (!gamePaused && !gameOver && !isLevelCleared) {
                update()
                invalidate()
                if (!gamePaused && !gameOver && !isLevelCleared) {
                    handler.postDelayed(this, 30) // Tanks update a bit slower for retro feel
                }
            }
        }
    }

    data class Tank(var x: Int, var y: Int, var dir: Int, val isPlayer: Boolean, var lastFire: Long = 0, var hp: Int = 1) {
        var blinkUntil: Long = 0L
    }
    data class Bullet(var fx: Float, var fy: Float, var dir: Int, val isPlayer: Boolean)

    init {
        isFocusable = true
        isFocusableInTouchMode = true
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0 && !isInitialized) {
            val wasRunning = !gamePaused && !gameOver && !isLevelCleared
            resetGame()
            isInitialized = true
            if (wasRunning) {
                startGame()
            }
        }
    }

    override fun startGame() {
        if (gameOver || isLevelCleared) return
        requestFocus()
        gamePaused = false
        SoundManager.playSuccess()
        handler.removeCallbacks(gameLoop)
        handler.post(gameLoop)
        invalidate()
    }

    override fun pause() {
        gamePaused = true
        handler.removeCallbacks(gameLoop)
        animHandler.removeCallbacks(animRunnable)
    }
    override fun resume() {
        requestFocus()
        if (gameOver || isLevelCleared) {
            if (celebrationManager.isActive()) {
                animHandler.removeCallbacks(animRunnable)
                animHandler.post(animRunnable)
            }
            return
        }
        gamePaused = false
        handler.removeCallbacks(gameLoop)
        handler.post(gameLoop)
    }
    override fun toggleSound(): Boolean = SoundManager.toggleSound()

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        handler.removeCallbacksAndMessages(null)
        animHandler.removeCallbacksAndMessages(null)
    }

    override fun resetGame() {
        // Load start level from settings
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        startingLevel = prefs.getInt(KEY_START_LEVEL, 1).coerceIn(1, 3)
        selectedTankType = prefs.getInt(KEY_TANK_TYPE, 0).coerceIn(0, 2)
        level = startingLevel

        score = 0
        best = ScoreManager.getHighScore(context, gameKey, startingLevel)
        gameOver = false
        gamePaused = true
        isLevelCleared = false

        playerLives = when(selectedTankType) {
            1 -> 1
            2 -> 5
            else -> 3
        }
        animHandler.removeCallbacks(animRunnable)
        setupLevel()
        hintFrameCounter = 0
        invalidate()
    }

    private fun setupLevel() {
        isLevelLoading = true
        for (r in 0 until rows) for (c in 0 until cols) grid[r][c] = 0
        
        bgType = GameEnvironment.BackgroundType.SOLID
        isNight = false
        
        // Random map generation
        for (r in 1 until rows - 1) {
            for (c in 0 until cols) {
                if (Random.nextFloat() < 0.25) grid[r][c] = 1 // Brick
                else if (Random.nextFloat() < 0.08) grid[r][c] = 2 // Steel
                else if (Random.nextFloat() < 0.05) grid[r][c] = 4 // Trees
            }
        }
        
        grid[rows - 1][cols / 2] = 3 // Base
        // Ensure base fortress walls
        grid[rows - 1][cols / 2 - 1] = 1
        grid[rows - 1][cols / 2 + 1] = 1
        grid[rows - 2][cols / 2] = 1
        
        // Ensure player spawn point and immediate egress are completely open
        val playerCol = cols / 2 - 2
        grid[rows - 1][playerCol] = 0
        grid[rows - 2][playerCol] = 0
        
        // Ensure enemy top spawn lanes are open
        grid[0][0] = 0
        grid[0][cols / 2] = 0
        grid[0][cols - 1] = 0
        
        player = Tank(playerCol, rows - 1, 0, true)
        enemies.clear()
        bullets.clear()
        particles.clear()
        spawnEnemy()
        isLevelLoading = false
    }

    private fun onGameOverTriggered() {
        if (gameOver) return
        gameOver = true
        gamePaused = true
        handler.removeCallbacks(gameLoop)
        SoundManager.playError()
        val oldBest = best
        val isNewHigh = ScoreManager.updateHighScore(context, gameKey, score, startingLevel)
        if (isNewHigh) best = score
        celebrationManager.startOutcome(
            width = width.toFloat(),
            height = height.toFloat(),
            isWin = false,
            isNewHigh = isNewHigh,
            score = score,
            highScore = oldBest
        )
        onGameOver?.invoke(score)
        animHandler.removeCallbacks(animRunnable)
        animHandler.post(animRunnable)
    }

    private fun spawnEnemy() {
        if (enemies.size < (level + 2).coerceAtMost(6)) {
            val ex = when (Random.nextInt(3)) {
                0 -> 0
                1 -> cols / 2
                else -> cols - 1
            }
            enemies.add(Tank(ex, 0, 2, false, hp = if (Random.nextFloat() < 0.2) 2 else 1))
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val isInitialPress = event == null || event.repeatCount == 0
        if (gameOver) {
            if (isInitialPress && (keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                keyCode == KeyEvent.KEYCODE_ENTER ||
                keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
                keyCode == KeyEvent.KEYCODE_SPACE ||
                keyCode == KeyEvent.KEYCODE_BUTTON_A)
            ) {
                resetGame(); resume(); return true
            }
            return super.onKeyDown(keyCode, event)
        }
        if (isLevelCleared) {
            if (isInitialPress && (keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                keyCode == KeyEvent.KEYCODE_ENTER ||
                keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
                keyCode == KeyEvent.KEYCODE_SPACE ||
                keyCode == KeyEvent.KEYCODE_BUTTON_A)
            ) {
                level++
                isLevelCleared = false
                animHandler.removeCallbacks(animRunnable)
                celebrationManager.clear()
                setupLevel()
                resume()
                return true
            }
            val isGameplayKey = keyCode == KeyEvent.KEYCODE_DPAD_UP ||
                keyCode == KeyEvent.KEYCODE_DPAD_DOWN ||
                keyCode == KeyEvent.KEYCODE_DPAD_LEFT ||
                keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
            return if (isGameplayKey) true else super.onKeyDown(keyCode, event)
        }
        if (gamePaused) {
            if (isInitialPress && (keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                keyCode == KeyEvent.KEYCODE_ENTER ||
                keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
                keyCode == KeyEvent.KEYCODE_SPACE ||
                keyCode == KeyEvent.KEYCODE_BUTTON_A)
            ) {
                resume(); return true
            }
            if (isInitialPress && (keyCode == KeyEvent.KEYCODE_MENU || keyCode == KeyEvent.KEYCODE_TAB || keyCode == KeyEvent.KEYCODE_O)) {
                showOptions(); return true
            }
            return super.onKeyDown(keyCode, event)
        }

        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_I -> moveTank(player, 0)
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_D, KeyEvent.KEYCODE_L -> moveTank(player, 1)
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_K -> moveTank(player, 2)
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_J -> moveTank(player, 3)
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_X -> {
                fire(player)
                return true
            }
            KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_TAB, KeyEvent.KEYCODE_O -> {
                if (isInitialPress) showOptions()
                return true
            }
            KeyEvent.KEYCODE_VOLUME_MUTE -> if (isInitialPress) toggleSound()
            else -> return super.onKeyDown(keyCode, event)
        }
        invalidate()
        return true
    }

    override val supportsRevive: Boolean get() = true
    override val canRevive: Boolean get() = gameOver

    override fun reviveGame(): Boolean {
        if (!gameOver) return false
        gameOver = false
        playerLives = 2
        val spawnCol = cols / 2 - 2
        val spawnRow = rows - 1
        grid[spawnRow][spawnCol] = 0
        grid[rows - 1][cols / 2] = 3
        player.x = spawnCol
        player.y = spawnRow
        player.dir = 0
        player.blinkUntil = System.currentTimeMillis() + 3500L
        bullets.clear()
        celebrationManager.clear()
        animHandler.removeCallbacks(animRunnable)
        gamePaused = false
        handler.removeCallbacks(gameLoop)
        handler.post(gameLoop)
        SoundManager.playSuccess()
        invalidate()
        return true
    }

    private fun showOptions() {
        pause()
        BattleTanksOptionsDialog.show(context) {
            resetGame()
        }
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
        if (event.action == android.view.MotionEvent.ACTION_DOWN) {
            performClick()
            if (gameOver) {
                resetGame(); resume(); return true
            }
            if (isLevelCleared) {
                level++
                isLevelCleared = false
                animHandler.removeCallbacks(animRunnable)
                celebrationManager.clear()
                setupLevel()
                resume()
                return true
            }
            if (gamePaused) {
                resume(); return true
            }

            // Quadrant based moves
            val centerX = width / 2f
            val centerY = height / 2f
            val x = event.x
            val y = event.y

            val dir = if (Math.abs(x - centerX) > Math.abs(y - centerY)) {
                if (x > centerX) 1 else 3
            } else {
                if (y > centerY) 2 else 0
            }
            
            // Move if changed, or shoot if same
            if (player.dir == dir) {
                fire(player)
            } else {
                moveTank(player, dir)
            }
            invalidate()
            return true
        }
        return super.onTouchEvent(event)
    }

    private fun moveTank(tank: Tank, dir: Int) {
        tank.dir = dir
        var nx = tank.x
        var ny = tank.y
        when (dir) {
            0 -> ny--
            1 -> nx++
            2 -> ny++
            3 -> nx--
        }
        if (nx in 0 until cols && ny in 0 until rows && (grid[ny][nx] == 0 || grid[ny][nx] == 4)) {
            tank.x = nx
            tank.y = ny
        }
    }

    private fun fire(tank: Tank) {
        val now = System.currentTimeMillis()
        val fireDelay = if (tank.isPlayer) {
            when(selectedTankType) {
                1 -> 300L // Firestorm (Fast reload)
                2 -> 950L // Mammoth (Slow reload)
                else -> 600L // Titan
            }
        } else {
            600L
        }
        if (now - tank.lastFire > fireDelay) {
            bullets.add(Bullet(tank.x.toFloat(), tank.y.toFloat(), tank.dir, tank.isPlayer))
            tank.lastFire = now
            if (tank.isPlayer) SoundManager.playClick()
        }
    }

    override fun onDraw(canvas: Canvas) {
        if (width <= 0 || height <= 0) return
        val hudBarH = max(86f, height * 0.088f)
        cellW = width.toFloat() / cols
        cellH = (height - hudBarH) / rows

        GameEnvironment.draw(canvas, bgType, isNight = isNight, paint = paint, particles = particles)

        // Translate arena cleanly below the dedicated top HUD bar so enemy tanks & top bricks never collide with HUD
        val arenaSave = canvas.save()
        try {
            canvas.translate(0f, hudBarH)

        // Draw Map
        for (r in 0 until rows) for (c in 0 until cols) {
            val type = grid[r][c]
            if (type == 0) continue
            paint.style = Paint.Style.FILL
            when (type) {
                1 -> { // Brick
                    paint.color = COLOR_BRICK
                    gridRect.set(c * cellW + 2, r * cellH + 2, (c + 1) * cellW - 2, (r + 1) * cellH - 2)
                    canvas.drawRect(gridRect, paint)
                    // Brick mortar lines (dark brown)
                    paint.color = COLOR_BRICK_MORTAR
                    paint.strokeWidth = 3f
                    paint.style = Paint.Style.STROKE
                    // Horizontal mortar line
                    canvas.drawLine(c * cellW + 2, r * cellH + cellH / 2, (c + 1) * cellW - 2, r * cellH + cellH / 2, paint)
                    // Vertical mortar lines
                    canvas.drawLine(c * cellW + cellW / 2, r * cellH + 2, c * cellW + cellW / 2, r * cellH + cellH / 2, paint)
                    canvas.drawLine(c * cellW + cellW / 4, r * cellH + cellH / 2, c * cellW + cellW / 4, (r + 1) * cellH - 2, paint)
                    canvas.drawLine(c * cellW + 3 * cellW / 4, r * cellH + cellH / 2, c * cellW + 3 * cellW / 4, (r + 1) * cellH - 2, paint)
                    paint.style = Paint.Style.FILL
                }
                2 -> { // Steel
                    paint.color = COLOR_STEEL
                    gridRect.set(c * cellW + 2, r * cellH + 2, (c + 1) * cellW - 2, (r + 1) * cellH - 2)
                    canvas.drawRect(gridRect, paint)
                    // Inner plate
                    paint.color = COLOR_STEEL_INNER
                    gridRect.set(c * cellW + 6, r * cellH + 6, (c + 1) * cellW - 6, (r + 1) * cellH - 6)
                    canvas.drawRect(gridRect, paint)
                    // Bolts in 4 corners
                    paint.color = COLOR_STEEL_BOLT
                    canvas.drawCircle(c * cellW + 9, r * cellH + 9, 3f, paint)
                    canvas.drawCircle((c + 1) * cellW - 9, r * cellH + 9, 3f, paint)
                    canvas.drawCircle(c * cellW + 9, (r + 1) * cellH - 9, 3f, paint)
                    canvas.drawCircle((c + 1) * cellW - 9, (r + 1) * cellH - 9, 3f, paint)
                }
                3 -> {
                    // Draw outer border (golden shield/brick frame)
                    paint.color = COLOR_BASE_BORDER
                    gridRect.set(c * cellW + 2, r * cellH + 2, (c + 1) * cellW - 2, (r + 1) * cellH - 2)
                    canvas.drawRoundRect(gridRect, 6f, 6f, paint)

                    // Inner shield background (dark blue)
                    paint.color = COLOR_BASE_INNER
                    gridRect.set(c * cellW + 6, r * cellH + 6, (c + 1) * cellW - 6, (r + 1) * cellH - 6)
                    canvas.drawRoundRect(gridRect, 4f, 4f, paint)

                    // Draw golden wings or shield stripes
                    paint.color = COLOR_BASE_WINGS
                    tempPath.reset()
                    tempPath.moveTo(c * cellW + 8, r * cellH + cellH * 0.3f)
                    tempPath.lineTo(c * cellW + cellW * 0.3f, r * cellH + cellH * 0.7f)
                    tempPath.lineTo(c * cellW + cellW * 0.5f, r * cellH + cellH * 0.5f)
                    tempPath.lineTo(c * cellW + cellW * 0.7f, r * cellH + cellH * 0.7f)
                    tempPath.lineTo((c + 1) * cellW - 8, r * cellH + cellH * 0.3f)
                    tempPath.lineTo(c * cellW + cellW * 0.5f, (r + 1) * cellH - 8)
                    tempPath.close()
                    canvas.drawPath(tempPath, paint)

                    // Red star in the center
                    paint.color = Color.RED
                    paint.textSize = cellW * 0.5f
                    paint.textAlign = Paint.Align.CENTER
                    canvas.drawText("⭐", c * cellW + cellW/2, r * cellH + cellH/2 + cellH/6, paint)
                }
                4 -> { // Grass / Trees
                    paint.color = COLOR_TREE
                    val cx = c * cellW + cellW / 2
                    val cy = r * cellH + cellH / 2
                    canvas.drawCircle(cx - cellW * 0.15f, cy - cellH * 0.15f, cellW * 0.25f, paint)
                    canvas.drawCircle(cx + cellW * 0.15f, cy - cellH * 0.15f, cellW * 0.25f, paint)
                    canvas.drawCircle(cx - cellW * 0.15f, cy + cellH * 0.15f, cellW * 0.25f, paint)
                    canvas.drawCircle(cx + cellW * 0.15f, cy + cellH * 0.15f, cellW * 0.25f, paint)
                    paint.color = COLOR_TREE_DARK // Darker green detail
                    canvas.drawCircle(cx, cy, cellW * 0.2f, paint)
                }
            }
        }

        // Draw Player
        drawTank(canvas, player, COLOR_TANK_TITAN)

        // Draw Enemies
        for (e in enemies) drawTank(canvas, e, if (e.hp > 1) COLOR_ENEMY_HEAVY else COLOR_ENEMY_STD)

        // Draw Bullets
        paint.color = Color.YELLOW
        for (b in bullets) {
            canvas.drawCircle(b.fx * cellW + cellW / 2, b.fy * cellH + cellH / 2, 6f, paint)
        }
        } finally {
            canvas.restoreToCount(arenaSave)
        }

        // Dedicated Top HUD Bar (zero overlap with battlefield)
        paint.reset()
        paint.isAntiAlias = true
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(235, 10, 14, 24)
        canvas.drawRect(0f, 0f, width.toFloat(), hudBarH, paint)
        paint.color = Color.argb(120, 0, 229, 255)
        canvas.drawRect(0f, hudBarH - 2f, width.toFloat(), hudBarH, paint)

        paint.color = Color.WHITE
        paint.textSize = 32f
        val hudY = hudBarH * 0.44f
        val leftX = max(45f, width * 0.04f)
        val rightX = min(width - 45f, width * 0.96f)
        
        paint.textAlign = Paint.Align.LEFT
        canvas.drawText("$strScore: $score", leftX, hudY, paint)
        
        paint.textAlign = Paint.Align.CENTER
        paint.color = Color.LTGRAY
        canvas.drawText("$strLevel: $level", width / 2f, hudY, paint)
        
        paint.textAlign = Paint.Align.RIGHT
        paint.color = Color.WHITE
        canvas.drawText("$strBest: $best", rightX, hudY, paint)

        // Quick Hint tucked neatly inside the HUD bar subtitle row
        if (!gameOver) {
            paint.textAlign = Paint.Align.LEFT
            paint.textSize = 22f
            paint.color = Color.LTGRAY
            val alpha = if (gamePaused) {
                235
            } else {
                when {
                    hintFrameCounter < 40 -> ((hintFrameCounter / 40f) * 235).toInt().coerceIn(0, 235)
                    hintFrameCounter > 210 -> (((250 - hintFrameCounter) / 40f) * 235).toInt().coerceIn(0, 235)
                    else -> 235
                }
            }
            paint.alpha = alpha
            canvas.drawText(hints[currentHintIndex], leftX, hudBarH * 0.84f, paint)
            paint.alpha = 255
        }

        if (gameOver) {
            drawOverlay(canvas, strMissionFailed, "$strScore: $score\n$strRestartHint")
        } else if (isLevelCleared) {
            val title = if (currentVictoryWord.isNotEmpty()) currentVictoryWord else strVictory
            drawOverlay(canvas, title, "$strLevel $level\n$strContinueHint")
        } else if (gamePaused) {
            drawOverlay(canvas, strGameTanks, "$strLevel $level\n$strStartGame")
        }

        if (gameOver || isLevelCleared) {
            celebrationManager.draw(canvas)
        }
    }

    private fun drawTank(canvas: Canvas, tank: Tank, color: Int) {
        val now = System.currentTimeMillis()
        val isBlinking = now < tank.blinkUntil
        val drawColor = if (isBlinking && (now / 80) % 2 == 0L) Color.WHITE else color

        paint.style = Paint.Style.FILL
        val x = tank.x * cellW
        val y = tank.y * cellH
        val centerX = x + cellW / 2
        val centerY = y + cellH / 2

        // Tracks aligned with direction of movement
        paint.color = Color.DKGRAY
        if (tank.dir == 0 || tank.dir == 2) { // Up or Down
            // Left track
            gridRect.set(x + 2, y + 2, x + 10, y + cellH - 2)
            canvas.drawRect(gridRect, paint)
            // Right track
            gridRect.set(x + cellW - 10, y + 2, x + cellW - 2, y + cellH - 2)
            canvas.drawRect(gridRect, paint)
        } else { // Left or Right
            // Top track
            gridRect.set(x + 2, y + 2, x + cellW - 2, y + 10)
            canvas.drawRect(gridRect, paint)
            // Bottom track
            gridRect.set(x + 2, y + cellH - 10, x + cellW - 2, y + cellH - 2)
            canvas.drawRect(gridRect, paint)
        }
        
        if (tank.isPlayer) {
            val bodyColor = when(selectedTankType) {
                1 -> COLOR_TANK_FIRESTORM // Yellow (Firestorm)
                2 -> COLOR_TANK_MAMMOTH // Blue (Mammoth)
                else -> COLOR_TANK_TITAN // Green (Titan)
            }
            val turretColor = when(selectedTankType) {
                1 -> COLOR_TURRET_FIRESTORM
                2 -> COLOR_TURRET_MAMMOTH
                else -> COLOR_TURRET_TITAN
            }
            val starColor = when(selectedTankType) {
                1 -> Color.RED
                2 -> Color.WHITE
                else -> Color.YELLOW
            }
            
            paint.color = if (isBlinking && (now / 80) % 2 == 0L) Color.WHITE else bodyColor
            gridRect.set(x + 10, y + 10, x + cellW - 10, y + cellH - 10)
            canvas.drawRoundRect(gridRect, 6f, 6f, paint)
            
            paint.color = if (isBlinking && (now / 80) % 2 == 0L) Color.WHITE else turretColor
            canvas.drawCircle(centerX, centerY, cellW * 0.24f, paint)
            
            paint.color = if (isBlinking && (now / 80) % 2 == 0L) Color.WHITE else starColor
            canvas.drawCircle(centerX, centerY, cellW * 0.10f, paint)
        } else {
            // Enemy tank body: Blockier (Rect instead of RoundRect)
            gridRect.set(x + 10, y + 10, x + cellW - 10, y + cellH - 10)
            paint.color = drawColor
            canvas.drawRect(gridRect, paint)
            
            // Turret (Square)
            paint.color = if (isBlinking && (now / 80) % 2 == 0L) Color.WHITE else COLOR_ENEMY_TURRET
            gridRect.set(centerX - cellW * 0.22f, centerY - cellH * 0.22f, centerX + cellW * 0.22f, centerY + cellH * 0.22f)
            canvas.drawRect(gridRect, paint)
        }

        // Barrel
        paint.color = Color.WHITE
        val bw = 5f
        when (tank.dir) {
            0 -> { gridRect.set(centerX-bw, y + 4, centerX+bw, centerY); canvas.drawRect(gridRect, paint) }
            1 -> { gridRect.set(centerX, centerY-bw, x+cellW-4, centerY+bw); canvas.drawRect(gridRect, paint) }
            2 -> { gridRect.set(centerX-bw, centerY, centerX+bw, y+cellH-4); canvas.drawRect(gridRect, paint) }
            3 -> { gridRect.set(x+4, centerY-bw, centerX, centerY+bw); canvas.drawRect(gridRect, paint) }
        }
    }

    private fun update() {
        if (isLevelLoading || gamePaused || gameOver || isLevelCleared) return
        hintFrameCounter++
        if (hintFrameCounter >= 250) {
            hintFrameCounter = 0
            currentHintIndex = (currentHintIndex + 1) % hints.size
        }
        val now = System.currentTimeMillis()
        fire(player)

        val bIter = bullets.iterator()
        while (bIter.hasNext()) {
            val b = bIter.next()
            val speed = 0.25f
            when (b.dir) {
                0 -> b.fy -= speed
                1 -> b.fx += speed
                2 -> b.fy += speed
                3 -> b.fx -= speed
            }

            val bx = b.fx.toInt()
            val by = b.fy.toInt()

            if (bx !in 0 until cols || by !in 0 until rows) {
                bIter.remove()
                continue
            }

            val tile = grid[by][bx]
            if (tile != 0 && tile != 4) { // Hits something solid
                if (tile == 1) grid[by][bx] = 0 // Break brick
                if (tile == 3) {
                    bIter.remove()
                    onGameOverTriggered()
                    return
                }
                bIter.remove()
                continue
            }

            if (b.isPlayer) {
                val eIter = enemies.iterator()
                var hit = false
                while (eIter.hasNext()) {
                    val e = eIter.next()
                    if (e.x == bx && e.y == by) {
                        e.hp--
                        e.blinkUntil = System.currentTimeMillis() + 800L
                        if (e.hp <= 0) {
                            eIter.remove()
                            score += 100
                            SoundManager.playScore()
                            if (score % 1000 == 0) {
                                isLevelCleared = true
                                gamePaused = true
                                handler.removeCallbacks(gameLoop)
                                val oldBest = best
                                val isNewHigh = ScoreManager.updateHighScore(context, gameKey, score, startingLevel)
                                if (isNewHigh) best = score
                                currentVictoryWord = celebrationManager.getRandomVictoryWord(context, gameKey)
                                celebrationManager.startOutcome(
                                    width = width.toFloat(),
                                    height = height.toFloat(),
                                    isWin = true,
                                    isNewHigh = isNewHigh,
                                    score = score,
                                    highScore = oldBest
                                )
                                animHandler.removeCallbacks(animRunnable)
                                animHandler.post(animRunnable)
                                return
                            }
                        }
                        hit = true; break
                    }
                }
                if (hit) {
                    bIter.remove()
                    continue
                }
            } else {
                if (player.x == bx && player.y == by) {
                    bIter.remove()
                    if (now > player.blinkUntil) {
                        playerLives--
                        SoundManager.playError()
                        if (playerLives <= 0) {
                            onGameOverTriggered()
                            return
                        } else {
                            player.blinkUntil = now + 2000L
                        }
                    }
                    continue
                }
            }
        }

        if (Random.nextFloat() < 0.02) spawnEnemy()
        for (e in enemies) {
            if (Random.nextFloat() < 0.08) moveTank(e, Random.nextInt(4))
            if (Random.nextFloat() < 0.03) fire(e)
        }
    }

    companion object {
        private val COLOR_BRICK = Color.parseColor("#A1887F")
        private val COLOR_BRICK_MORTAR = Color.parseColor("#795548")
        private val COLOR_STEEL = Color.parseColor("#78909C")
        private val COLOR_STEEL_INNER = Color.parseColor("#B0BEC5")
        private val COLOR_STEEL_BOLT = Color.parseColor("#37474F")
        private val COLOR_BASE_BORDER = Color.parseColor("#FFC107")
        private val COLOR_BASE_INNER = Color.parseColor("#1A237E")
        private val COLOR_BASE_WINGS = Color.parseColor("#FFD54F")
        private val COLOR_TREE = Color.parseColor("#2E7D32")
        private val COLOR_TREE_DARK = Color.parseColor("#1B5E20")
        private val COLOR_TANK_TITAN = Color.parseColor("#4CAF50")
        private val COLOR_TANK_FIRESTORM = Color.parseColor("#FBC02D")
        private val COLOR_TANK_MAMMOTH = Color.parseColor("#0288D1")
        private val COLOR_TURRET_TITAN = Color.parseColor("#81C784")
        private val COLOR_TURRET_FIRESTORM = Color.parseColor("#FFB300")
        private val COLOR_TURRET_MAMMOTH = Color.parseColor("#90A4AE")
        private val COLOR_ENEMY_HEAVY = Color.parseColor("#673AB7")
        private val COLOR_ENEMY_STD = Color.parseColor("#FF5722")
        private val COLOR_ENEMY_TURRET = Color.parseColor("#E57373")
    }

    private fun drawOverlay(canvas: Canvas, title: String, sub: String) {
        paint.color = GamePalette.OVERLAY
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.textAlign = Paint.Align.CENTER
        paint.color = Color.WHITE
        paint.textSize = 80f
        canvas.drawText(title, width / 2f, height / 2f - 30f, paint)
        
        paint.textSize = 30f
        val lines = sub.split("\n")
        lines.forEachIndexed { i, s ->
            canvas.drawText(s, width / 2f, height / 2f + 40f + i * 40f, paint)
        }
    }
}
