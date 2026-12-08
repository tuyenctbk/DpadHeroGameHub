package com.tdpham.games.tictactoe

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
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
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

class TicTacToeView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr), GameView {
    override var gameKey: String = "tic_tac_toe"
    override var onGameOver: ((Int) -> Unit)? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    
    private var gridSize = 3
    private val PREFS_NAME = "tictactoe_settings"
    private val KEY_BOARD_SIZE = "board_size"
    private var hintShowFrames = 0
    private var board = Array(gridSize) { IntArray(gridSize) { 0 } }
    private var cursorR = 0
    private var cursorC = 0
    private var gameOver = false
    private var status = ""
    private var wins = 0
    private val winningCells = mutableListOf<Pair<Int, Int>>()
    
    private val celebrationManager = CelebrationManager()
    private var isEndCelebration = false
    private var currentVictoryWord = ""
    private var turnStarter = 1 // 1 for Player, 2 for CPU
    private var isPlayerTurn = true
    private val strYourTurn by lazy { context.getString(R.string.your_turn_label) }
    private val strCpuStarting by lazy { context.getString(R.string.cpu_starting_label) }
    private val strVictory by lazy { context.getString(R.string.victory_label) }
    private val strCpuThinking by lazy { context.getString(R.string.cpu_thinking_label) }
    private val strCpuWins by lazy { context.getString(R.string.cpu_wins_label) }
    private val strDraw by lazy { context.getString(R.string.draw_label) }
    private val strWins by lazy { context.getString(R.string.wins_label) }
    private val strMode by lazy { context.getString(R.string.mode_label) }
    private val strMenuOptions by lazy { context.getString(R.string.trex_press_menu_options) }
    private val strRestartHint by lazy { context.getString(R.string.restart_hint) }

    private var animationFrame = 0
    private val animationHandler = Handler(Looper.getMainLooper())
    private val animationRunnable = object : Runnable {
        override fun run() {
            animationFrame++
            if (hintShowFrames > 0) hintShowFrames--
            var keepRunning = !gameOver
            if (isEndCelebration) {
                if (celebrationManager.isActive()) {
                    celebrationManager.update()
                    keepRunning = true
                } else {
                    isEndCelebration = false
                }
            }
            invalidate()
            if (keepRunning) {
                animationHandler.postDelayed(this, 50)
            }
        }
    }
    private val handler = Handler(Looper.getMainLooper())
    private val cpuMoveRunnable = Runnable { cpuMove() }

    private fun ensureAnimRunning() {
        if (!gameOver || (isEndCelebration && celebrationManager.isActive())) {
            animationHandler.removeCallbacks(animationRunnable)
            animationHandler.post(animationRunnable)
        }
    }

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        resetGame()
    }

    override fun startGame() {
        requestFocus()
        ensureAnimRunning()
    }
    
    override fun pause() {
        handler.removeCallbacks(cpuMoveRunnable)
        animationHandler.removeCallbacks(animationRunnable)
    }

    override fun resume() {
        requestFocus()
        ensureAnimRunning()
        if (!gameOver && !isPlayerTurn) {
            handler.removeCallbacks(cpuMoveRunnable)
            handler.postDelayed(cpuMoveRunnable, 400)
        }
    }
    override fun toggleSound(): Boolean = SoundManager.toggleSound()

    override fun resetGame() {
        handler.removeCallbacks(cpuMoveRunnable)
        animationHandler.removeCallbacks(animationRunnable)
        celebrationManager.clear()
        
        // Load size from settings
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        gridSize = prefs.getInt(KEY_BOARD_SIZE, 3).coerceIn(3, 5)

        board = Array(gridSize) { IntArray(gridSize) { 0 } }
        cursorR = gridSize / 2
        cursorC = gridSize / 2
        gameOver = false
        isEndCelebration = false
        winningCells.clear()
        
        val level = when(gridSize) {
            4 -> 1
            5 -> 2
            else -> 0
        }
        wins = ScoreManager.getHighScore(context, gameKey, level)
        
        isPlayerTurn = (turnStarter == 1)
        status = if (isPlayerTurn) strYourTurn else strCpuStarting
        
        hintShowFrames = 100
        ensureAnimRunning()
        invalidate()
        
        if (!isPlayerTurn) {
            handler.postDelayed(cpuMoveRunnable, 800)
        }
    }

    private fun showOptions() {
        pause()
        TicTacToeOptionsDialog.show(context) {
            resetGame()
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val isInitialPress = event == null || event.repeatCount == 0
        if (gameOver) {
            if (isInitialPress && (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER || keyCode == KeyEvent.KEYCODE_SPACE || keyCode == KeyEvent.KEYCODE_BUTTON_A)) {
                // Switch who starts for next match
                turnStarter = if (turnStarter == 1) 2 else 1
                resetGame()
                return true
            }
            return super.onKeyDown(keyCode, event)
        }
        
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> { cursorR = (cursorR - 1).coerceAtLeast(0); SoundManager.playClick() }
            KeyEvent.KEYCODE_DPAD_DOWN -> { cursorR = (cursorR + 1).coerceAtMost(gridSize - 1); SoundManager.playClick() }
            KeyEvent.KEYCODE_DPAD_LEFT -> { cursorC = (cursorC - 1).coerceAtLeast(0); SoundManager.playClick() }
            KeyEvent.KEYCODE_DPAD_RIGHT -> { cursorC = (cursorC + 1).coerceAtMost(gridSize - 1); SoundManager.playClick() }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_BUTTON_A -> if (isInitialPress && isPlayerTurn) playerMove()
            KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_TAB, KeyEvent.KEYCODE_O -> {
                if (isInitialPress) showOptions()
                return true
            }
            KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_VOLUME_MUTE -> if (isInitialPress) toggleSound()
            else -> return super.onKeyDown(keyCode, event)
        }
        invalidate()
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
        if (event.action == android.view.MotionEvent.ACTION_DOWN) {
            performClick()
            if (gameOver) {
                turnStarter = if (turnStarter == 1) 2 else 1
                resetGame()
                return true
            }

            // Calculate grid bounds (must match onDraw)
            val size = width.coerceAtMost(height) * 0.65f
            val left = (width - size) / 2f
            val top = (height - size) / 2f + 60f
            val cell = size / gridSize

            if (event.x in left..(left + size) && event.y in top..(top + size)) {
                val c = ((event.x - left) / cell).toInt().coerceIn(0, gridSize - 1)
                val r = ((event.y - top) / cell).toInt().coerceIn(0, gridSize - 1)
                
                cursorR = r
                cursorC = c
                if (isPlayerTurn) playerMove()
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun playerMove() {
        if (gameOver || !isPlayerTurn || board[cursorR][cursorC] != 0) return
        handler.removeCallbacks(cpuMoveRunnable)
        board[cursorR][cursorC] = 1
        SoundManager.playClick()
        if (resolveEnd(strVictory, notifyCallback = false)) {
            if (winner() == 1) {
                val oldBest = wins
                val newScore = wins + 1
                isEndCelebration = true
                currentVictoryWord = celebrationManager.getRandomVictoryWord(context, gameKey)

                val level = when (gridSize) {
                    4 -> 1
                    5 -> 2
                    else -> 0
                }
                val isNewHigh = ScoreManager.updateHighScore(context, gameKey, newScore, level)
                if (isNewHigh) wins = newScore
                celebrationManager.startOutcome(
                    width = width.toFloat(),
                    height = height.toFloat(),
                    isWin = true,
                    isNewHigh = isNewHigh,
                    score = newScore,
                    highScore = oldBest
                )
                ensureAnimRunning()
            }
            onGameOver?.invoke(wins)
            invalidate()
            return
        }
        isPlayerTurn = false
        status = strCpuThinking
        invalidate()
        handler.postDelayed(cpuMoveRunnable, 600)
    }

    private fun cpuMove() {
        if (gameOver || isPlayerTurn) return
        val empty = mutableListOf<Pair<Int, Int>>()
        for (r in 0 until gridSize) for (c in 0 until gridSize) if (board[r][c] == 0) empty.add(r to c)
        
        if (empty.isEmpty()) return
        
        // Basic AI: Try to win or block, else random
        val move = findBestMove() ?: empty[Random.nextInt(empty.size)]
        
        board[move.first][move.second] = 2
        SoundManager.playClick()
        if (!resolveEnd(strCpuWins)) {
            isPlayerTurn = true
            status = strYourTurn
        } else if (winner() == 2) {
            isEndCelebration = true
            celebrationManager.startOutcome(
                width = width.toFloat(),
                height = height.toFloat(),
                isWin = false,
                score = 0,
                highScore = 100
            )
            ensureAnimRunning()
        }
        invalidate()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        handler.removeCallbacksAndMessages(null)
        animationHandler.removeCallbacksAndMessages(null)
    }

    private fun findBestMove(): Pair<Int, Int>? {
        // Simple Win/Block logic
        val originalWinningCells = winningCells.toList()
        // Try to win
        for (r in 0 until gridSize) for (c in 0 until gridSize) {
            if (board[r][c] == 0) {
                board[r][c] = 2
                if (winner() == 2) { 
                    board[r][c] = 0
                    winningCells.clear()
                    winningCells.addAll(originalWinningCells)
                    return r to c 
                }
                board[r][c] = 0
            }
        }
        // Try to block player
        for (r in 0 until gridSize) for (c in 0 until gridSize) {
            if (board[r][c] == 0) {
                board[r][c] = 1
                if (winner() == 1) { 
                    board[r][c] = 0
                    winningCells.clear()
                    winningCells.addAll(originalWinningCells)
                    return r to c 
                }
                board[r][c] = 0
            }
        }
        winningCells.clear()
        winningCells.addAll(originalWinningCells)
        return null
    }

    private fun resolveEnd(winLabel: String, notifyCallback: Boolean = true): Boolean {
        val win = winner()
        return if (win != 0) {
            gameOver = true
            status = winLabel
            if (win == 1) SoundManager.playSuccess() else SoundManager.playError()
            if (notifyCallback) onGameOver?.invoke(wins)
            true
        } else if (isDraw()) {
            gameOver = true
            status = strDraw
            isEndCelebration = true
            celebrationManager.startOutcome(
                width = width.toFloat(),
                height = height.toFloat(),
                isWin = false,
                score = wins,
                highScore = wins
            )
            ensureAnimRunning()
            SoundManager.playError()
            if (notifyCallback) onGameOver?.invoke(wins)
            true
        } else {
            false
        }
    }

    private fun winner(): Int {
        winningCells.clear()
        // Rows
        for (r in 0 until gridSize) {
            if (board[r][0] != 0) {
                var win = true
                for (c in 1 until gridSize) if (board[r][c] != board[r][0]) { win = false; break }
                if (win) {
                    repeat(gridSize) { winningCells.add(r to it) }
                    return board[r][0]
                }
            }
        }
        // Cols
        for (c in 0 until gridSize) {
            if (board[0][c] != 0) {
                var win = true
                for (r in 1 until gridSize) if (board[r][c] != board[0][c]) { win = false; break }
                if (win) {
                    repeat(gridSize) { winningCells.add(it to c) }
                    return board[0][c]
                }
            }
        }
        // Diagonals
        if (board[0][0] != 0) {
            var win = true
            for (i in 1 until gridSize) if (board[i][i] != board[0][0]) { win = false; break }
            if (win) {
                repeat(gridSize) { winningCells.add(it to it) }
                return board[0][0]
            }
        }
        if (board[0][gridSize - 1] != 0) {
            var win = true
            for (i in 1 until gridSize) if (board[i][gridSize - 1 - i] != board[0][gridSize - 1]) { win = false; break }
            if (win) {
                repeat(gridSize) { winningCells.add(it to gridSize - 1 - it) }
                return board[0][gridSize - 1]
            }
        }
        return 0
    }

    private fun isDraw(): Boolean = board.all { row -> row.none { it == 0 } }

    override fun onDraw(canvas: Canvas) {
        if (width <= 0 || height <= 0) return
        // Draw Wooden Background
        GameEnvironment.draw(canvas, GameEnvironment.BackgroundType.WOOD, paint = paint)

        val size = width.coerceAtMost(height) * 0.65f
        val left = (width - size) / 2f
        val top = (height - size) / 2f + 60f
        val cell = size / gridSize

        // Draw Grid Lines
        paint.color = Color.GRAY
        paint.strokeWidth = 4f
        for (i in 1 until gridSize) {
            canvas.drawLine(left + i * cell, top, left + i * cell, top + size, paint)
            canvas.drawLine(left, top + i * cell, left + size, top + i * cell, paint)
        }

        // Draw symbols
        for (r in 0 until gridSize) for (c in 0 until gridSize) {
            val cx = left + c * cell + cell / 2
            val cy = top + r * cell + cell / 2
            
            val scale = if (board[r][c] != 0) {
                1.0f + (Math.sin(animationFrame * 0.4).toFloat() * 0.02f)
            } else 1.0f

            if (board[r][c] == 1) {
                paint.color = if (winningCells.contains(r to c)) Color.WHITE else COLOR_X
                paint.textAlign = Paint.Align.CENTER
                paint.textSize = cell * 0.6f * scale
                canvas.drawText("X", cx, cy + (cell * 0.2f) * scale, paint)
            } else if (board[r][c] == 2) {
                paint.color = if (winningCells.contains(r to c)) Color.WHITE else COLOR_O
                paint.textAlign = Paint.Align.CENTER
                paint.textSize = cell * 0.6f * scale
                canvas.drawText("O", cx, cy + (cell * 0.2f) * scale, paint)
            }
        }

        // Draw Cursor
        if (!gameOver && isPlayerTurn) {
            val pulse = (Math.sin(animationFrame * 0.3).toFloat() * 3f)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 6f + pulse
            paint.color = Color.YELLOW
            val l = left + cursorC * cell
            val t = top + cursorR * cell
            canvas.drawRect(l + 10 - pulse/2, t + 10 - pulse/2, l + cell - 10 + pulse/2, t + cell - 10 + pulse/2, paint)
            paint.style = Paint.Style.FILL
        }

        // HUD
        paint.reset()
        paint.isAntiAlias = true
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        paint.textAlign = Paint.Align.LEFT
        paint.textSize = 34f
        val hudY1 = max(55f, height * 0.065f)
        val leftX = max(45f, width * 0.04f)
        val rightX = min(width - 45f, width * 0.96f)

        canvas.drawText("$strWins: $wins", leftX, hudY1, paint)
        
        paint.textAlign = Paint.Align.RIGHT
        canvas.drawText("$strMode: ${gridSize}x$gridSize", rightX, hudY1, paint)

        // Quick Hint (Top/Left)
        if (hintShowFrames > 0) {
            paint.textAlign = Paint.Align.LEFT
            paint.textSize = 26f
            paint.color = Color.WHITE
            paint.alpha = (hintShowFrames * 3).coerceAtMost(255)
            canvas.drawText(strMenuOptions, leftX, hudY1 + 40f, paint)
            paint.alpha = 255
        }

        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 42f
        val centerX = Math.round(width / 2f).toFloat()
        val hudY2 = Math.round(top - 30f).toFloat()
        val winDisplay = if (status == strVictory && currentVictoryWord.isNotEmpty()) currentVictoryWord else status
        canvas.drawText(winDisplay, centerX, hudY2, paint)
        
        if (isEndCelebration) celebrationManager.draw(canvas)

        if (gameOver) {
            drawOverlay(canvas, winDisplay, strRestartHint)
        }
    }

    companion object {
        private val COLOR_X = Color.parseColor("#81C784")
        private val COLOR_O = Color.parseColor("#E57373")
    }

    private fun drawOverlay(canvas: Canvas, title: String, sub: String) {
        paint.color = GamePalette.OVERLAY
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.textAlign = Paint.Align.CENTER
        paint.color = Color.WHITE
        paint.textSize = 80f
        canvas.drawText(title, width / 2f, height / 2f - 30f, paint)
        paint.textSize = 35f
        val lines = sub.split("\n")
        lines.forEachIndexed { i, s ->
            canvas.drawText(s, width / 2f, height / 2f + 50f + i * 45f, paint)
        }
    }
}
