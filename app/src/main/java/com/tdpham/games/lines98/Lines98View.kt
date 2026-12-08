package com.tdpham.games.lines98

import android.content.Context
import android.graphics.*
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.KeyEvent
import android.view.View
import com.tdpham.games.common.GamePalette
import com.tdpham.games.common.GameView
import com.tdpham.games.common.GameEnvironment
import com.tdpham.games.common.ScoreManager
import com.tdpham.games.common.SoundManager
import com.tdpham.games.common.CelebrationManager
import com.tdpham.games.R
import java.util.*
import kotlin.math.max
import kotlin.math.min

class Lines98View @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr), GameView {

    override var gameKey: String = "lines98"
    override var onGameOver: ((Int) -> Unit)? = null
    private var colorCount = 7 // Default
    private val PREFS_NAME = "lines98_settings"
    private val KEY_COLOR_COUNT = "color_count"
    private var hintShowFrames = 0
    private val gridSize = 9
    private var board = Array(gridSize) { IntArray(gridSize) { 0 } }
    private var selectedX = -1
    private var selectedY = -1
    private var cursorX = 4
    private var cursorY = 4
    private var isInitialized = false

    private var pulseFactor = 1.0f
    private var pulseDirection = 1
    
    private var score = 0
    private var initialBestScore = 0
    private var achievedNewHighInRun = false
    private var isGameOver = false
    private var isPaused = false
    private var currentVictoryWord = ""
    private val celebrationManager = CelebrationManager()
    private val handler = Handler(Looper.getMainLooper())
    private val animRunnable = object : Runnable {
        override fun run() {
            var keepRunning = false
            if (isGameOver && celebrationManager.isActive()) {
                celebrationManager.update()
                keepRunning = true
            } else if (!isGameOver && !isPaused) {
                if (hintShowFrames > 0) hintShowFrames--
                pulseFactor += 0.025f * pulseDirection
                if (pulseFactor > 1.15f) {
                    pulseFactor = 1.15f
                    pulseDirection = -1
                } else if (pulseFactor < 0.85f) {
                    pulseFactor = 0.85f
                    pulseDirection = 1
                }
                keepRunning = true
            }
            invalidate()
            if (keepRunning) {
                handler.postDelayed(this, 33)
            }
        }
    }

    private val strScore by lazy { context.getString(R.string.score_label) }
    private val strLevel by lazy { context.getString(R.string.level_label) }
    private val strBest by lazy { context.getString(R.string.best_label) }
    private val strMenuOptions by lazy { context.getString(R.string.trex_press_menu_options) }
    private val strNext by lazy { context.getString(R.string.next_label) }
    private val strGameOver by lazy { context.getString(R.string.game_over) }
    private val strRestartHint by lazy { context.getString(R.string.restart_hint) }
    private val strPaused by lazy { context.getString(R.string.paused) }
    private val strResumeHint by lazy { context.getString(R.string.resume_hint) }
    
    private val ballColors = intArrayOf(
        Color.parseColor("#F44336"), // Red
        Color.parseColor("#2196F3"), // Blue
        Color.parseColor("#4CAF50"), // Green
        Color.parseColor("#FFEB3B"), // Yellow
        Color.parseColor("#9C27B0"), // Purple
        Color.parseColor("#FF9800"), // Orange
        Color.parseColor("#00BCD4"), // Cyan
        Color.parseColor("#E91E63"), // Pink
        Color.parseColor("#795548")  // Brown
    )

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val random = Random()
    private var nextBalls = mutableListOf<Int>()
    private var nextPositions = mutableListOf<Pair<Int, Int>>()
    private var cachedHighScore = 0

    init {
        isFocusable = true
        isFocusableInTouchMode = true
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0 && !isInitialized) {
            val wasPaused = isPaused
            resetGame()
            isInitialized = true
            if (wasPaused) {
                isPaused = true
                handler.removeCallbacks(animRunnable)
            }
        }
    }

    override fun startGame() {
        requestFocus()
        if (isGameOver) return
        isPaused = false
        handler.removeCallbacks(animRunnable)
        handler.post(animRunnable)
        invalidate()
    }

    override fun pause() {
        isPaused = true
        handler.removeCallbacks(animRunnable)
        invalidate()
    }

    override fun resume() {
        requestFocus()
        if (isGameOver) {
            if (celebrationManager.isActive()) {
                handler.removeCallbacks(animRunnable)
                handler.post(animRunnable)
            }
            return
        }
        isPaused = false
        handler.removeCallbacks(animRunnable)
        handler.post(animRunnable)
        invalidate()
    }

    override fun resetGame() {
        handler.removeCallbacks(animRunnable)
        // Load color count from settings
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        colorCount = prefs.getInt(KEY_COLOR_COUNT, 7).coerceIn(5, 9)
        cachedHighScore = ScoreManager.getHighScore(context, gameKey, colorCount)
        initialBestScore = cachedHighScore
        achievedNewHighInRun = false

        board = Array(gridSize) { IntArray(gridSize) { 0 } }
        score = 0
        isGameOver = false
        isPaused = false
        currentVictoryWord = ""
        celebrationManager.clear()
        selectedX = -1
        selectedY = -1
        nextBalls.clear()
        nextPositions.clear()
        generateNextBalls()
        spawnBalls()
        generateNextBalls()
        
        hintShowFrames = 100
        handler.post(animRunnable)
        invalidate()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        handler.removeCallbacksAndMessages(null)
    }

    override fun toggleSound(): Boolean {
        return SoundManager.toggleSound()
    }

    private fun generateNextBalls() {
        nextBalls.clear()
        nextPositions.clear()
        val emptyCells = mutableListOf<Pair<Int, Int>>()
        for (r in 0 until gridSize) {
            for (c in 0 until gridSize) {
                if (board[r][c] == 0) emptyCells.add(r to c)
            }
        }

        val count = Math.min(emptyCells.size, 3)
        repeat(count) {
            nextBalls.add(random.nextInt(colorCount) + 1)
            val idx = random.nextInt(emptyCells.size)
            nextPositions.add(emptyCells.removeAt(idx))
        }
    }

    private fun spawnBalls() {
        if (nextPositions.isEmpty()) return

        for (i in nextPositions.indices) {
            if (i >= nextBalls.size) break
            var (r, c) = nextPositions[i]
            if (board[r][c] != 0) {
                val empty = mutableListOf<Pair<Int, Int>>()
                for (rr in 0 until gridSize) {
                    for (cc in 0 until gridSize) {
                        if (board[rr][cc] == 0) empty.add(rr to cc)
                    }
                }
                if (empty.isEmpty()) break
                val pick = empty[random.nextInt(empty.size)]
                r = pick.first
                c = pick.second
            }
            board[r][c] = nextBalls[i]
            checkLines(r, c)
        }
        
        nextBalls.clear()
        nextPositions.clear()

        // Check if game over after spawning
        var hasEmpty = false
        for (r in 0 until gridSize) {
            for (c in 0 until gridSize) {
                if (board[r][c] == 0) {
                    hasEmpty = true
                    break
                }
            }
            if (hasEmpty) break
        }
        if (!hasEmpty) {
            isGameOver = true
            val isNewHigh = achievedNewHighInRun || ScoreManager.updateHighScore(context, gameKey, score, colorCount)
            if (isNewHigh) {
                cachedHighScore = max(cachedHighScore, score)
                currentVictoryWord = celebrationManager.getRandomVictoryWord(context, "win_highscore")
            } else {
                currentVictoryWord = ""
            }
            celebrationManager.startOutcome(width.toFloat(), height.toFloat(), isWin = false, isNewHigh = isNewHigh, score = score, highScore = initialBestScore)
            handler.removeCallbacks(animRunnable)
            handler.post(animRunnable)
            onGameOver?.invoke(score)
        }
    }

    private fun checkLines(r: Int, c: Int): Boolean {
        val color = board[r][c]
        if (color == 0) return false

        val directions = arrayOf(
            1 to 0,  // Vertical
            0 to 1,  // Horizontal
            1 to 1,  // Diagonal \
            1 to -1  // Diagonal /
        )

        val toRemove = mutableSetOf<Pair<Int, Int>>()

        for ((dr, dc) in directions) {
            val line = mutableSetOf<Pair<Int, Int>>()
            line.add(r to c)
            
            // Check in positive direction
            var nr = r + dr
            var nc = c + dc
            while (nr in 0 until gridSize && nc in 0 until gridSize && board[nr][nc] == color) {
                line.add(nr to nc)
                nr += dr
                nc += dc
            }
            
            // Check in negative direction
            nr = r - dr
            nc = c - dc
            while (nr in 0 until gridSize && nc in 0 until gridSize && board[nr][nc] == color) {
                line.add(nr to nc)
                nr -= dr
                nc -= dc
            }

            if (line.size >= 5) {
                toRemove.addAll(line)
            }
        }

        if (toRemove.isNotEmpty()) {
            for ((rr, cc) in toRemove) {
                board[rr][cc] = 0
            }
            score += toRemove.size * 2
            if (ScoreManager.updateHighScore(context, gameKey, score, colorCount)) {
                achievedNewHighInRun = true
                cachedHighScore = max(cachedHighScore, score)
            } else if (score > cachedHighScore) {
                cachedHighScore = score
            }
            SoundManager.playScore()
            return true
        }
        return false
    }

    private fun canMove(fromX: Int, fromY: Int, toX: Int, toY: Int): Boolean {
        if (board[toY][toX] != 0) return false
        
        val queue: Queue<Pair<Int, Int>> = LinkedList()
        val visited = Array(gridSize) { BooleanArray(gridSize) }
        
        queue.add(fromY to fromX)
        visited[fromY][fromX] = true
        
        val dr = intArrayOf(0, 0, 1, -1)
        val dc = intArrayOf(1, -1, 0, 0)
        
        while (queue.isNotEmpty()) {
            val item = queue.poll() ?: break
            val (r, c) = item
            if (r == toY && c == toX) return true
            
            for (i in 0 until 4) {
                val nr = r + dr[i]
                val nc = c + dc[i]
                if (nr in 0 until gridSize && nc in 0 until gridSize && !visited[nr][nc] && board[nr][nc] == 0) {
                    visited[nr][nc] = true
                    queue.add(nr to nc)
                }
            }
        }
        return false
    }

    override val supportsRevive: Boolean get() = true
    override val canRevive: Boolean get() = isGameOver

    override fun reviveGame(): Boolean {
        if (!isGameOver) return false
        isGameOver = false
        // Clear non-selected random balls to free up space (clear ~15 balls)
        var cleared = 0
        val filledCells = mutableListOf<Pair<Int, Int>>()
        for (r in 0 until gridSize) {
            for (c in 0 until gridSize) {
                if (board[r][c] != 0) filledCells.add(r to c)
            }
        }
        filledCells.shuffle()
        for (cell in filledCells) {
            board[cell.first][cell.second] = 0
            cleared++
            if (cleared >= 15) break
        }
        selectedX = -1
        selectedY = -1
        isPaused = false
        celebrationManager.clear()
        generateNextBalls()
        handler.removeCallbacks(animRunnable)
        handler.post(animRunnable)
        SoundManager.playSuccess()
        invalidate()
        return true
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val isInitialPress = event == null || event.repeatCount == 0
        if (isGameOver) {
            if (isInitialPress && (keyCode == KeyEvent.KEYCODE_ENTER ||
                keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
                keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                keyCode == KeyEvent.KEYCODE_SPACE ||
                keyCode == KeyEvent.KEYCODE_BUTTON_A)
            ) {
                resetGame()
                return true
            }
            return super.onKeyDown(keyCode, event)
        }

        if (isPaused) {
            if (isInitialPress && (keyCode == KeyEvent.KEYCODE_ENTER ||
                keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
                keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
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
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_I -> {
                cursorY = (cursorY - 1 + gridSize) % gridSize
                SoundManager.playClick()
            }
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_K -> {
                cursorY = (cursorY + 1) % gridSize
                SoundManager.playClick()
            }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_J -> {
                cursorX = (cursorX - 1 + gridSize) % gridSize
                SoundManager.playClick()
            }
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_D, KeyEvent.KEYCODE_L -> {
                cursorX = (cursorX + 1) % gridSize
                SoundManager.playClick()
            }
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_BUTTON_A -> {
                if (isInitialPress) handleSelection()
            }
            KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_ESCAPE -> {
                if (selectedX != -1 || selectedY != -1) {
                    selectedX = -1
                    selectedY = -1
                    SoundManager.playClick()
                } else {
                    return super.onKeyDown(keyCode, event)
                }
            }
            KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_TAB, KeyEvent.KEYCODE_O -> {
                if (isInitialPress) showOptions()
                return true
            }
            KeyEvent.KEYCODE_VOLUME_MUTE -> {
                if (isInitialPress) toggleSound()
                return true
            }
            else -> return super.onKeyDown(keyCode, event)
        }
        invalidate()
        return true
    }

    private fun showOptions() {
        pause()
        Lines98OptionsDialog.show(context) {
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
            if (isGameOver) {
                resetGame()
                return true
            }
            if (isPaused) {
                resume()
                return true
            }

            // Calculate grid bounds (must match onDraw)
            val topReserve = max(86f, height * 0.095f)
            val availH = (height - topReserve - 24f).coerceAtLeast(100f)
            val cellSize = min(width.toFloat(), availH) / gridSize.toFloat()
            val offsetX = (width - cellSize * gridSize) / 2f
            val offsetY = topReserve + (availH - cellSize * gridSize) / 2f
            
            val x = event.x
            val y = event.y

            if (x >= offsetX && x < offsetX + gridSize * cellSize && y >= offsetY && y < offsetY + gridSize * cellSize) {
                val cx = ((x - offsetX) / cellSize).toInt().coerceIn(0, gridSize - 1)
                val ry = ((y - offsetY) / cellSize).toInt().coerceIn(0, gridSize - 1)
                
                cursorX = cx
                cursorY = ry
                handleSelection()
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun handleSelection() {
        if (selectedX == -1) {
            if (board[cursorY][cursorX] != 0) {
                selectedX = cursorX
                selectedY = cursorY
                SoundManager.playClick()
            }
        } else {
            if (selectedX == cursorX && selectedY == cursorY) {
                selectedX = -1
                selectedY = -1
            } else if (board[cursorY][cursorX] != 0) {
                selectedX = cursorX
                selectedY = cursorY
                SoundManager.playClick()
            } else {
                if (canMove(selectedX, selectedY, cursorX, cursorY)) {
                    board[cursorY][cursorX] = board[selectedY][selectedX]
                    board[selectedY][selectedX] = 0
                    if (!checkLines(cursorY, cursorX)) {
                        spawnBalls()
                        if (!isGameOver) generateNextBalls()
                    }
                    selectedX = -1
                    selectedY = -1
                } else {
                    SoundManager.playError()
                }
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        if (width <= 0 || height <= 0) return
        super.onDraw(canvas)

        GameEnvironment.draw(canvas, GameEnvironment.BackgroundType.SOLID, paint = paint)

        val topReserve = max(86f, height * 0.095f)
        val availH = (height - topReserve - 24f).coerceAtLeast(100f)
        val cellSize = min(width.toFloat(), availH) / gridSize.toFloat()
        val offsetX = (width - cellSize * gridSize) / 2f
        val offsetY = topReserve + (availH - cellSize * gridSize) / 2f

        // Draw Board Background
        paint.style = Paint.Style.FILL
        paint.color = COLOR_BOARD_BG
        canvas.drawRect(offsetX, offsetY, offsetX + gridSize * cellSize, offsetY + gridSize * cellSize, paint)

        // Draw Grid
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1f
        paint.color = COLOR_GRID
        for (i in 0..gridSize) {
            canvas.drawLine(offsetX, offsetY + i * cellSize, offsetX + gridSize * cellSize, offsetY + i * cellSize, paint)
            canvas.drawLine(offsetX + i * cellSize, offsetY, offsetX + i * cellSize, offsetY + gridSize * cellSize, paint)
        }

        // Draw Future Balls (Dots)
        paint.style = Paint.Style.FILL
        for (i in nextPositions.indices) {
            val (r, c) = nextPositions[i]
            if (board[r][c] == 0 && i < nextBalls.size) {
                paint.color = ballColors[(nextBalls[i] - 1) % ballColors.size]
                paint.alpha = 180
                val cx = offsetX + c * cellSize + cellSize / 2
                val cy = offsetY + r * cellSize + cellSize / 2
                canvas.drawCircle(cx, cy, cellSize * 0.15f, paint)
                paint.alpha = 255
            }
        }

        // Draw Balls
        paint.style = Paint.Style.FILL
        for (r in 0 until gridSize) {
            for (c in 0 until gridSize) {
                val ballColorIdx = board[r][c]
                if (ballColorIdx > 0) {
                    val cx = offsetX + c * cellSize + cellSize / 2
                    val cy = offsetY + r * cellSize + cellSize / 2
                    
                    val isSelected = (c == selectedX && r == selectedY)
                    val isFocused = (c == cursorX && r == cursorY)
                    
                    // Pulse logic: selected ball pulses strongly, focused ball pulses subtly
                    val drawRadius = when {
                        isSelected -> cellSize * 0.4f * pulseFactor
                        isFocused -> cellSize * 0.4f * (1f + (pulseFactor - 1f) * 0.4f)
                        else -> cellSize * 0.4f
                    }

                    val bounceOffset = if (isSelected) {
                        val t = (pulseFactor - 0.85f) / 0.30f
                        val maxBounce = cellSize * 0.25f
                        (maxBounce * Math.sin(t * Math.PI).toFloat()).coerceAtLeast(0f)
                    } else {
                        0f
                    }

                    // Shadow
                    paint.color = Color.BLACK
                    paint.alpha = if (isSelected) (50 * (1f - (bounceOffset / (cellSize * 0.25f)) * 0.4f)).toInt() else 50
                    val shadowRadius = if (isSelected) drawRadius * (1f - (bounceOffset / (cellSize * 0.25f)) * 0.15f) else drawRadius
                    canvas.drawCircle(cx + 4, cy + 4, shadowRadius, paint)
                    paint.alpha = 255

                    // Ball
                    paint.color = ballColors[(ballColorIdx - 1) % ballColors.size]
                    canvas.drawCircle(cx, cy - bounceOffset, drawRadius, paint)

                    // Specular 3D Highlight (zero per-frame shader allocations)
                    paint.color = Color.WHITE
                    paint.alpha = 115
                    canvas.drawCircle(
                        cx - drawRadius * 0.32f,
                        cy - bounceOffset - drawRadius * 0.32f,
                        drawRadius * 0.30f,
                        paint
                    )
                    paint.alpha = 200
                    canvas.drawCircle(
                        cx - drawRadius * 0.36f,
                        cy - bounceOffset - drawRadius * 0.36f,
                        drawRadius * 0.14f,
                        paint
                    )
                    paint.alpha = 255

                    if (isSelected) {
                        paint.style = Paint.Style.STROKE
                        paint.strokeWidth = 4f
                        paint.color = Color.WHITE
                        canvas.drawCircle(cx, cy, drawRadius + 4f, paint)
                        paint.style = Paint.Style.FILL
                    }
                }
            }
        }

        // Draw Cursor
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 6f * pulseFactor
        paint.color = COLOR_CURSOR
        val pad = 4f * (1f - pulseFactor)
        canvas.drawRect(
            offsetX + cursorX * cellSize + pad,
            offsetY + cursorY * cellSize + pad,
            offsetX + (cursorX + 1) * cellSize - pad,
            offsetY + (cursorY + 1) * cellSize - pad,
            paint
        )

        // Draw Info
        paint.reset()
        paint.isAntiAlias = true
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        paint.textSize = 34f
        val hudY1 = max(55f, height * 0.065f)
        val leftX = max(45f, width * 0.04f)
        val rightX = min(width - 45f, width * 0.96f)
        
        paint.textAlign = Paint.Align.LEFT
        canvas.drawText("$strScore: $score", leftX, hudY1, paint)
        
        paint.textAlign = Paint.Align.CENTER
        paint.color = Color.LTGRAY
        canvas.drawText("$strLevel: $colorCount", width / 2f, hudY1, paint)
        
        paint.textAlign = Paint.Align.RIGHT
        paint.color = Color.WHITE
        canvas.drawText("$strBest: $cachedHighScore", rightX, hudY1, paint)
        
        // Quick Hint (Top/Left)
        if (hintShowFrames > 0) {
            paint.textAlign = Paint.Align.LEFT
            paint.textSize = 26f
            paint.color = Color.WHITE
            paint.alpha = (hintShowFrames * 3).coerceAtMost(255)
            canvas.drawText(strMenuOptions, leftX, hudY1 + 45f, paint)
            paint.alpha = 255
        }

        // Next Balls
        paint.textAlign = Paint.Align.RIGHT
        paint.textSize = 26f
        canvas.drawText("$strNext:", rightX - 160f, hudY1 + 45f, paint)
        for (i in nextBalls.indices) {
            paint.color = ballColors[(nextBalls[i] - 1) % ballColors.size]
            canvas.drawCircle(rightX - 120f + i * 45f, hudY1 + 38f, 14f, paint)
        }

        if (isGameOver) {
            celebrationManager.draw(canvas)
            val title = if (currentVictoryWord.isNotEmpty()) currentVictoryWord else strGameOver
            drawOverlay(canvas, title, "$strScore: $score\n$strRestartHint")
        } else if (isPaused) {
            drawOverlay(canvas, strPaused, strResumeHint)
        }
    }

    companion object {
        private val COLOR_BOARD_BG = Color.parseColor("#1A1A1A")
        private val COLOR_GRID = Color.parseColor("#333333")
        private val COLOR_CURSOR = Color.parseColor("#FF4081")
    }

    private fun drawOverlay(canvas: Canvas, title: String, subtitle: String) {
        paint.color = GamePalette.OVERLAY
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)

        paint.color = Color.WHITE
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 80f
        paint.isFakeBoldText = true
        canvas.drawText(title, width / 2f, height / 2f - 40, paint)

        paint.textSize = 40f
        paint.isFakeBoldText = false
        val lines = subtitle.split("\n")
        var yOffset = height / 2f + 40
        for (line in lines) {
            canvas.drawText(line, width / 2f, yOffset, paint)
            yOffset += 50
        }
        paint.textAlign = Paint.Align.LEFT
    }
}
