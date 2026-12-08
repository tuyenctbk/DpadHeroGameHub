package com.tdpham.games.dungeon

import android.content.Context
import android.graphics.*
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.KeyEvent
import android.view.View
import com.tdpham.games.common.GamePalette
import com.tdpham.games.common.GameView
import com.tdpham.games.common.ScoreManager
import com.tdpham.games.common.SoundManager
import com.tdpham.games.common.CelebrationManager
import com.tdpham.games.R
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

class DungeonEscapeView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr), GameView {
    override var gameKey: String = "dungeon_escape"
    override var onGameOver: ((Int) -> Unit)? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    private val rows = 12
    private val cols = 16
    private var cellS = 0f
    
    private val grid = Array(rows) { IntArray(cols) } // 0:Floor, 1:Wall, 2:Spike, 3:Key, 4:Door
    private val sentinels = mutableListOf<Sentinel>()
    private var playerX = 1
    private var playerY = 1
    private var doorRow = rows - 2
    private var doorCol = cols - 2
    private var hasKey = false
    private var level = 1
    private var startingLevel = 1
    private var score = 0
    private var best = 0
    private val PREFS_NAME = "dungeon_settings"
    private val KEY_START_LEVEL = "start_level"
    private var hintShowFrames = 0
    private var isInitialized = false
    private var gameOver = false
    private var gamePaused = true
    private var currentVictoryWord = ""
    private val celebrationManager = CelebrationManager()
    private val animHandler = Handler(Looper.getMainLooper())
    private val animRunnable = object : Runnable {
        override fun run() {
            if (gameOver && celebrationManager.isActive()) {
                celebrationManager.update()
                invalidate()
                animHandler.postDelayed(this, 50)
            }
        }
    }
    private val spikePath = Path()
    private var lastUpdate = 0L

    private val strLevel by lazy { context.getString(R.string.level_label) }
    private val strScore by lazy { context.getString(R.string.score_label) }
    private val strBest by lazy { context.getString(R.string.best_label) }
    private val strMenuOptions by lazy { context.getString(R.string.trex_press_menu_options) }
    private val strTrapped by lazy { context.getString(R.string.trapped_label) }
    private val strFinalScore by lazy { context.getString(R.string.final_score_label) }
    private val strRestartHint by lazy { context.getString(R.string.restart_hint) }
    private val strGameDungeon by lazy { context.getString(R.string.game_dungeon) }
    private val strStartGame by lazy { context.getString(R.string.start_game) }
    
    private val handler = Handler(Looper.getMainLooper())
    private val gameLoop = object : Runnable {
        override fun run() {
            if (!gamePaused && !gameOver) {
                update()
                invalidate()
                handler.postDelayed(this, 20)
            }
        }
    }

    private var offsetX = 0f
    private var offsetY = 0f
    private val gridRect = RectF()

    data class Sentinel(var x: Float, var y: Float, val dx: Float, val dy: Float, val isVertical: Boolean)

    init {
        isFocusable = true
        isFocusableInTouchMode = true
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0 && !isInitialized) {
            val wasRunning = !gamePaused && !gameOver
            resetGame()
            isInitialized = true
            if (wasRunning) {
                startGame()
            }
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        handler.removeCallbacksAndMessages(null)
        animHandler.removeCallbacksAndMessages(null)
    }

    override fun startGame() {
        if (gameOver) return
        requestFocus()
        gamePaused = false
        handler.removeCallbacks(gameLoop)
        handler.post(gameLoop)
        invalidate()
    }

    private val visorRect = RectF()
    private val shieldPath = Path()

    override fun pause() {
        gamePaused = true
        handler.removeCallbacks(gameLoop)
        animHandler.removeCallbacks(animRunnable)
    }
    override fun resume() {
        requestFocus()
        if (gameOver) {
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

    private var spawnPlayerX = 1
    private var spawnPlayerY = 1

    override val supportsRevive: Boolean get() = true
    override val canRevive: Boolean get() = gameOver

    override fun reviveGame(): Boolean {
        if (!gameOver) return false
        gameOver = false
        playerX = spawnPlayerX
        playerY = spawnPlayerY
        for (s in sentinels) {
            val dx = playerX - s.x
            val dy = playerY - s.y
            if (dx * dx + dy * dy < 9f) {
                if (s.isVertical) {
                    s.y = if (playerY < rows / 2) rows - 2f else 1f
                } else {
                    s.x = if (playerX < cols / 2) cols - 2f else 1f
                }
            }
        }
        celebrationManager.clear()
        animHandler.removeCallbacks(animRunnable)
        gamePaused = false
        handler.removeCallbacks(gameLoop)
        handler.post(gameLoop)
        SoundManager.playSuccess()
        invalidate()
        return true
    }

    override fun resetGame() {
        handler.removeCallbacks(gameLoop)
        animHandler.removeCallbacks(animRunnable)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        startingLevel = prefs.getInt(KEY_START_LEVEL, 1).coerceIn(1, 10)
        level = startingLevel
        score = 0
        best = ScoreManager.getHighScore(context, gameKey, startingLevel)
        celebrationManager.clear()
        setupLevel()
        gamePaused = true
        gameOver = false
        hintShowFrames = 100
        invalidate()
    }

    private fun setupLevel() {
        var attempts = 0
        do {
            generateMap(attempts)
            attempts++
        } while (!isSolvable() && attempts < 100)
    }

    private fun generateMap(attempt: Int = 0) {
        sentinels.clear()
        for (r in 0 until rows) for (c in 0 until cols) {
            grid[r][c] = if (r == 0 || r == rows - 1 || c == 0 || c == cols - 1) 1 else 0
        }
        
        // Enforce distant start and door placement (opposite corners)
        val startCorner = Random.nextInt(4)
        val (startR, startC) = when (startCorner) {
            0 -> 1 to 1                         // Top-Left
            1 -> 1 to cols - 2                  // Top-Right
            2 -> rows - 2 to 1                  // Bottom-Left
            else -> rows - 2 to cols - 2        // Bottom-Right
        }
        playerX = startC
        playerY = startR
        spawnPlayerX = startC
        spawnPlayerY = startR
        
        val (endR, endC) = when (startCorner) {
            0 -> rows - 2 to cols - 2        // Bottom-Right
            1 -> rows - 2 to 1               // Bottom-Left
            2 -> 1 to cols - 2               // Top-Right
            else -> 1 to 1                   // Top-Left
        }
        doorRow = endR
        doorCol = endC

        grid[doorRow][doorCol] = 4 // Door
        hasKey = false
        
        // Random obstacles (relaxed dynamically as attempts increase)
        val baseObstacleCount = (level * 3 + 10).coerceAtMost(50)
        val obstacleCount = (baseObstacleCount - attempt).coerceAtLeast(0)
        repeat(obstacleCount) {
            val r = Random.nextInt(1, rows - 1)
            val c = Random.nextInt(1, cols - 1)
            if ((r != playerY || c != playerX) && (r != doorRow || c != doorCol)) {
                grid[r][c] = if (Random.nextBoolean()) 1 else 2
            }
        }

        // Add Moving Sentinels (Red Arrows)
        val sentinelCount = (level / 2).coerceAtMost(8)
        repeat(sentinelCount) {
            val isVert = Random.nextBoolean()
            if (isVert) {
                val c = Random.nextInt(2, cols - 2)
                sentinels.add(Sentinel(c.toFloat(), 1f, 0f, 0.1f + (level * 0.02f), true))
            } else {
                val r = Random.nextInt(2, rows - 2)
                sentinels.add(Sentinel(1f, r.toFloat(), 0.1f + (level * 0.02f), 0f, false))
            }
        }

        // Place key (must be on empty floor and not at start or door)
        var kr = Random.nextInt(1, rows - 1)
        var kc = Random.nextInt(1, cols - 1)
        var keyAttempts = 0
        while ((grid[kr][kc] != 0 || (kr == playerY && kc == playerX) || (kr == doorRow && kc == doorCol)) && keyAttempts < 100) {
            kr = Random.nextInt(1, rows - 1)
            kc = Random.nextInt(1, cols - 1)
            keyAttempts++
        }
        grid[kr][kc] = 3
    }

    private fun isSolvable(): Boolean {
        // Find key position
        var kr = -1
        var kc = -1
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                if (grid[r][c] == 3) { kr = r; kc = c; break }
            }
        }
        if (kr == -1) return false

        // Path from player start position to Key
        val toKey = hasPath(playerX, playerY, kc, kr)
        if (!toKey) return false

        // Path from Key to Door
        return hasPath(kc, kr, doorCol, doorRow)
    }

    private fun hasPath(sx: Int, sy: Int, ex: Int, ey: Int): Boolean {
        val q: java.util.Queue<Pair<Int, Int>> = java.util.LinkedList()
        val visited = Array(rows) { BooleanArray(cols) }
        
        q.add(sy to sx)
        visited[sy][sx] = true
        
        val dr = intArrayOf(0, 0, 1, -1)
        val dc = intArrayOf(1, -1, 0, 0)
        
        while (q.isNotEmpty()) {
            val item = q.poll() ?: break
            val (r, c) = item
            if (r == ey && c == ex) return true
            
            for (i in 0 until 4) {
                val nr = r + dr[i]
                val nc = c + dc[i]
                // Wall (1) is impassable, Spikes (2) are impassable for pathfinding check to ensure safety
                if (nr in 0 until rows && nc in 0 until cols && !visited[nr][nc] && grid[nr][nc] != 1 && grid[nr][nc] != 2) {
                    visited[nr][nc] = true
                    q.add(nr to nc)
                }
            }
        }
        return false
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
                resetGame()
                resume()
                return true
            }
            return super.onKeyDown(keyCode, event)
        }
        if (gamePaused) {
            if (isInitialPress && (keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                keyCode == KeyEvent.KEYCODE_ENTER ||
                keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
                keyCode == KeyEvent.KEYCODE_SPACE ||
                keyCode == KeyEvent.KEYCODE_BUTTON_A)
            ) {
                resume()
                return true
            }
            if (isInitialPress && (keyCode == KeyEvent.KEYCODE_MENU || keyCode == KeyEvent.KEYCODE_TAB || keyCode == KeyEvent.KEYCODE_O)) {
                showOptions()
                return true
            }
            return super.onKeyDown(keyCode, event)
        }

        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_I -> movePlayer(0, -1)
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_K -> movePlayer(0, 1)
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_J -> movePlayer(-1, 0)
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_D, KeyEvent.KEYCODE_L -> movePlayer(1, 0)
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

    private fun showOptions() {
        pause()
        DungeonOptionsDialog.show(context) {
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
                resetGame()
                resume()
                return true
            }
            if (gamePaused) {
                resume()
                return true
            }

            // Quadrant based moves
            val centerX = width / 2f
            val centerY = height / 2f
            val x = event.x
            val y = event.y

            if (Math.abs(x - centerX) > Math.abs(y - centerY)) {
                if (x > centerX) movePlayer(1, 0) else movePlayer(-1, 0)
            } else {
                if (y > centerY) movePlayer(0, 1) else movePlayer(0, -1)
            }
            invalidate()
            return true
        }
        return super.onTouchEvent(event)
    }

    private fun movePlayer(dx: Int, dy: Int) {
        if (gamePaused || gameOver) return
        val nx = playerX + dx
        val ny = playerY + dy
        
        if (nx in 0 until cols && ny in 0 until rows) {
            val cell = grid[ny][nx]
            if (cell == 1) return // Wall
            
            playerX = nx
            playerY = ny
            
            if (cell == 2) { // Spike
                die()
            } else if (cell == 3) { // Key
                hasKey = true
                grid[ny][nx] = 0
                SoundManager.playScore()
            } else if (cell == 4) { // Door
                if (hasKey) {
                    level++
                    score += 100 * level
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
                    SoundManager.playSuccess()
                    setupLevel()
                }
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        if (width <= 0 || height <= 0) return

        cellS = (width / cols).coerceAtMost(height / rows).toFloat()
        offsetX = (width - cols * cellS) / 2f
        offsetY = (height - rows * cellS) / 2f

        canvas.drawColor(COLOR_BG_STONE) // Dark stone background

        for (r in 0 until rows) for (c in 0 until cols) {
            val x = offsetX + c * cellS
            val y = offsetY + r * cellS
            val type = grid[r][c]
            
            if (type == 1) { // Wall: bricks
                paint.style = Paint.Style.FILL
                paint.color = COLOR_WALL_BRICK // Dark brick
                gridRect.set(x + 1, y + 1, x + cellS - 1, y + cellS - 1)
                canvas.drawRect(gridRect, paint)

                // Horizontal brick lines
                paint.color = COLOR_WALL_JOINT
                paint.strokeWidth = 3f
                canvas.drawLine(x, y + cellS * 0.33f, x + cellS, y + cellS * 0.33f, paint)
                canvas.drawLine(x, y + cellS * 0.66f, x + cellS, y + cellS * 0.66f, paint)

                // Vertical brick joints
                canvas.drawLine(x + cellS * 0.5f, y, x + cellS * 0.5f, y + cellS * 0.33f, paint)
                canvas.drawLine(x + cellS * 0.25f, y + cellS * 0.33f, x + cellS * 0.25f, y + cellS * 0.66f, paint)
                canvas.drawLine(x + cellS * 0.75f, y + cellS * 0.33f, x + cellS * 0.75f, y + cellS * 0.66f, paint)
                canvas.drawLine(x + cellS * 0.5f, y + cellS * 0.66f, x + cellS * 0.5f, y + cellS, paint)

                // Bevel glow
                paint.color = COLOR_WALL_BEVEL
                canvas.drawLine(x, y, x + cellS, y, paint)
                canvas.drawLine(x, y, x, y + cellS, paint)
            } else if (type == 0) { // Floor
                paint.style = Paint.Style.FILL
                paint.color = COLOR_FLOOR
                gridRect.set(x + 1, y + 1, x + cellS - 1, y + cellS - 1)
                canvas.drawRect(gridRect, paint)

                // Stone joints
                paint.color = COLOR_BG_STONE
                paint.strokeWidth = 2f
                paint.style = Paint.Style.STROKE
                canvas.drawRect(gridRect, paint)

                // Floor cracks
                if ((r * 7 + c * 13) % 11 == 0) {
                    paint.color = COLOR_FLOOR_CRACK
                    canvas.drawLine(x + cellS * 0.2f, y + cellS * 0.2f, x + cellS * 0.5f, y + cellS * 0.6f, paint)
                    canvas.drawLine(x + cellS * 0.5f, y + cellS * 0.6f, x + cellS * 0.8f, y + cellS * 0.5f, paint)
                }
            } else if (type == 3) { // Key
                // Draw floor background first
                paint.style = Paint.Style.FILL
                paint.color = COLOR_FLOOR
                gridRect.set(x + 1, y + 1, x + cellS - 1, y + cellS - 1)
                canvas.drawRect(gridRect, paint)

                // Draw Golden Key
                paint.color = COLOR_KEY_GOLD
                paint.style = Paint.Style.FILL
                // Handle ring
                canvas.drawCircle(x + cellS * 0.4f, y + cellS * 0.5f, cellS * 0.15f, paint)
                paint.color = COLOR_FLOOR
                canvas.drawCircle(x + cellS * 0.4f, y + cellS * 0.5f, cellS * 0.08f, paint)
                // Stem
                paint.color = COLOR_KEY_GOLD
                paint.strokeWidth = 4f
                canvas.drawLine(x + cellS * 0.55f, y + cellS * 0.5f, x + cellS * 0.85f, y + cellS * 0.5f, paint)
                // Teeth
                canvas.drawLine(x + cellS * 0.75f, y + cellS * 0.5f, x + cellS * 0.75f, y + cellS * 0.65f, paint)
                canvas.drawLine(x + cellS * 0.82f, y + cellS * 0.5f, x + cellS * 0.82f, y + cellS * 0.65f, paint)

                // Key glow
                paint.setShadowLayer(15f, 0f, 0f, Color.YELLOW)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 2f
                canvas.drawCircle(x + cellS * 0.4f, y + cellS * 0.5f, cellS * 0.15f, paint)
                paint.clearShadowLayer()
            } else if (type == 4) { // Door
                paint.style = Paint.Style.FILL
                // Wooden planks
                paint.color = if (hasKey) COLOR_DOOR_OPEN else COLOR_WALL_BEVEL
                gridRect.set(x + 1, y + 1, x + cellS - 1, y + cellS - 1)
                canvas.drawRect(gridRect, paint)

                // Vertical planks lines
                paint.color = COLOR_WALL_JOINT
                paint.strokeWidth = 3f
                canvas.drawLine(x + cellS * 0.33f, y, x + cellS * 0.33f, y + cellS, paint)
                canvas.drawLine(x + cellS * 0.66f, y, x + cellS * 0.66f, y + cellS, paint)

                // Iron bands
                paint.color = COLOR_IRON_BAND
                canvas.drawRect(x + 4f, y + cellS * 0.2f, x + cellS - 4f, y + cellS * 0.32f, paint)
                canvas.drawRect(x + 4f, y + cellS * 0.7f, x + cellS - 4f, y + cellS * 0.82f, paint)

                // Golden handle
                paint.color = COLOR_KEY_GOLD
                canvas.drawCircle(x + cellS * 0.8f, y + cellS * 0.5f, 6f, paint)
            } else if (type == 2) { // Spikes
                // Floor background first
                paint.style = Paint.Style.FILL
                paint.color = COLOR_FLOOR
                gridRect.set(x + 1, y + 1, x + cellS - 1, y + cellS - 1)
                canvas.drawRect(gridRect, paint)

                // Draw spikes
                paint.color = COLOR_SPIKE
                spikePath.reset()
                // Left spike
                spikePath.moveTo(x + cellS * 0.15f, y + cellS * 0.85f)
                spikePath.lineTo(x + cellS * 0.35f, y + cellS * 0.15f)
                spikePath.lineTo(x + cellS * 0.55f, y + cellS * 0.85f)
                // Right spike
                spikePath.moveTo(x + cellS * 0.45f, y + cellS * 0.85f)
                spikePath.lineTo(x + cellS * 0.65f, y + cellS * 0.15f)
                spikePath.lineTo(x + cellS * 0.85f, y + cellS * 0.85f)
                spikePath.close()
                canvas.drawPath(spikePath, paint)
            }
        }

        // Draw Sentinels (Moving Spikes)
        paint.style = Paint.Style.FILL
        paint.color = COLOR_SENTINEL
        for (s in sentinels) {
            val sx = offsetX + s.x * cellS
            val sy = offsetY + s.y * cellS
            drawSpike(canvas, sx, sy)
            // Add glow
            paint.alpha = 50
            canvas.drawCircle(sx + cellS/2, sy + cellS/2, cellS * 0.6f, paint)
            paint.alpha = 255
        }

        // Draw Player with simple animation
        val jumpScale = if (gamePaused || gameOver) 1.0f else (1.0f + 0.05f * Math.sin(System.currentTimeMillis() / 150.0).toFloat())
        val px = offsetX + playerX * cellS + cellS/2
        val py = offsetY + playerY * cellS + cellS/2
        
        val radius = cellS * 0.35f * jumpScale

        // Draw Plume (Red)
        paint.color = COLOR_PLUME
        canvas.drawCircle(px, py - radius * 0.9f, radius * 0.3f, paint)

        // Draw Armor/Body (Iron gray)
        paint.color = COLOR_ARMOR
        canvas.drawCircle(px, py, radius, paint)

        // Draw Helmet Visor (Black)
        paint.color = COLOR_VISOR
        visorRect.set(px - radius * 0.7f, py - radius * 0.4f, px + radius * 0.7f, py)
        canvas.drawRoundRect(visorRect, 4f, 4f, paint)

        // Glowing Eyes
        paint.color = COLOR_EYES // Glowing green eyes
        canvas.drawCircle(px - radius * 0.3f, py - radius * 0.2f, radius * 0.1f, paint)
        canvas.drawCircle(px + radius * 0.3f, py - radius * 0.2f, radius * 0.1f, paint)

        // Shield (Silver)
        paint.color = COLOR_SPIKE
        shieldPath.reset()
        shieldPath.moveTo(px - radius * 0.8f, py + radius * 0.1f)
        shieldPath.lineTo(px - radius * 0.3f, py + radius * 0.1f)
        shieldPath.lineTo(px - radius * 0.55f, py + radius * 0.7f)
        shieldPath.close()
        canvas.drawPath(shieldPath, paint)
        
        // Torch flicker effect (simulated on floor near player)
        if (!gamePaused && !gameOver) {
            paint.color = Color.argb(30, 255, 160, 0)
            val torchSize = cellS * (1.5f + 0.2f * Random.nextFloat())
            canvas.drawCircle(px, py, torchSize, paint)
        }

        // HUD with translucent dark pills so text never blends into top dungeon brick walls
        paint.reset()
        paint.isAntiAlias = true
        paint.textSize = 32f
        paint.style = Paint.Style.FILL
        val hudY = max(55f, height * 0.065f)
        val leftX = max(45f, width * 0.04f)
        val rightX = min(width - 45f, width * 0.96f)

        val leftText = "$strLevel: $level  $strScore: $score"
        val leftW = paint.measureText(leftText)
        paint.color = Color.argb(175, 10, 8, 8)
        canvas.drawRoundRect(leftX - 18f, hudY - 34f, leftX + leftW + 18f, hudY + 12f, 16f, 16f, paint)

        val rightText = "$strBest: $best"
        val rightW = paint.measureText(rightText)
        canvas.drawRoundRect(rightX - rightW - 18f, hudY - 34f, rightX + 18f, hudY + 12f, 16f, 16f, paint)

        paint.color = Color.WHITE
        paint.textAlign = Paint.Align.LEFT
        canvas.drawText(leftText, leftX, hudY, paint)
        
        paint.textAlign = Paint.Align.RIGHT
        canvas.drawText(rightText, rightX, hudY, paint)

        // Quick Hint (Top/Left) with dark pill
        if (hintShowFrames > 0) {
            paint.textAlign = Paint.Align.LEFT
            paint.textSize = 24f
            val alpha = (hintShowFrames * 3).coerceAtMost(230)
            val hintW = paint.measureText(strMenuOptions)
            paint.color = Color.argb((alpha * 0.72f).toInt(), 10, 8, 8)
            canvas.drawRoundRect(leftX - 14f, hudY + 16f, leftX + hintW + 14f, hudY + 52f, 12f, 12f, paint)
            paint.color = Color.WHITE
            paint.alpha = alpha
            canvas.drawText(strMenuOptions, leftX, hudY + 42f, paint)
            paint.alpha = 255
        }

        if (gameOver) {
            drawOverlay(canvas, strTrapped, "$strFinalScore: $score\n$strRestartHint")
        } else if (gamePaused) {
            drawOverlay(canvas, strGameDungeon, strStartGame)
        }

        celebrationManager.draw(canvas)
    }

    private fun update() {
        if (gamePaused || gameOver) return
        val now = System.currentTimeMillis()
        if (lastUpdate == 0L) lastUpdate = now
        lastUpdate = now
        if (hintShowFrames > 0) hintShowFrames--
        if (celebrationManager.isActive()) celebrationManager.update()

        for (s in sentinels) {
            s.x += s.dx
            s.y += s.dy
            
            // Continuous loop movement
            if (s.x < 1) s.x = cols - 2f
            if (s.x > cols - 2) s.x = 1f
            if (s.y < 1) s.y = rows - 2f
            if (s.y > rows - 2) s.y = 1f

            // Collision with Player
            val dx = (playerX - s.x)
            val dy = (playerY - s.y)
            if (dx * dx + dy * dy < 0.49f) {
                die()
                return
            }
        }
    }

    private fun die() {
        if (gameOver) return
        SoundManager.playError()
        gameOver = true
        gamePaused = true
        handler.removeCallbacks(gameLoop)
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
        animHandler.removeCallbacks(animRunnable)
        animHandler.post(animRunnable)
        onGameOver?.invoke(score)
    }

    companion object {
        private val COLOR_BG_STONE = Color.parseColor("#150E0C")
        private val COLOR_WALL_BRICK = Color.parseColor("#3E2723")
        private val COLOR_WALL_JOINT = Color.parseColor("#271510")
        private val COLOR_WALL_BEVEL = Color.parseColor("#5D4037")
        private val COLOR_FLOOR = Color.parseColor("#211512")
        private val COLOR_FLOOR_CRACK = Color.parseColor("#1B110E")
        private val COLOR_KEY_GOLD = Color.parseColor("#FFD600")
        private val COLOR_DOOR_OPEN = Color.parseColor("#388E3C")
        private val COLOR_IRON_BAND = Color.parseColor("#78909C")
        private val COLOR_SPIKE = Color.parseColor("#B0BEC5")
        private val COLOR_SENTINEL = Color.parseColor("#FF1744")
        private val COLOR_PLUME = Color.parseColor("#D32F2F")
        private val COLOR_ARMOR = Color.parseColor("#455A64")
        private val COLOR_VISOR = Color.parseColor("#212121")
        private val COLOR_EYES = Color.parseColor("#00E676")
    }

    private fun drawSpike(canvas: Canvas, x: Float, y: Float) {
        spikePath.reset()
        spikePath.moveTo(x + cellS * 0.2f, y + cellS * 0.8f)
        spikePath.lineTo(x + cellS * 0.5f, y + cellS * 0.2f)
        spikePath.lineTo(x + cellS * 0.8f, y + cellS * 0.8f)
        spikePath.close()
        canvas.drawPath(spikePath, paint)
    }

    private fun drawOverlay(canvas: Canvas, title: String, sub: String) {
        paint.color = GamePalette.OVERLAY
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 80f
        paint.color = Color.WHITE
        canvas.drawText(title, width / 2f, height / 2f - 30f, paint)
        paint.textSize = 30f
        val lines = sub.split("\n")
        for (i in lines.indices) {
            canvas.drawText(lines[i], width / 2f, height / 2f + 40f + i * 40f, paint)
        }
    }
}
