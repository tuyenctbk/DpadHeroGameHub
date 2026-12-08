package com.tdpham.games.sudoku

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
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

class SudokuView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr), GameView {
    override var gameKey: String = "sudoku"
    override var onGameOver: ((Int) -> Unit)? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    enum class Difficulty(val clues: Int) {
        LEVEL_1(42),
        LEVEL_2(32),
        LEVEL_3(24)
    }

    private var currentDifficulty = Difficulty.LEVEL_2
    private val PREFS_NAME = "sudoku_settings"
    private val KEY_DIFFICULTY = "difficulty_index"
    private var hintShowFrames = 0

    private val puzzleBaseA: Array<IntArray> = arrayOf(
        intArrayOf(5, 3, 0, 0, 7, 0, 0, 0, 0),
        intArrayOf(6, 0, 0, 1, 9, 5, 0, 0, 0),
        intArrayOf(0, 9, 8, 0, 0, 0, 0, 6, 0),
        intArrayOf(8, 0, 0, 0, 6, 0, 0, 0, 3),
        intArrayOf(4, 0, 0, 8, 0, 3, 0, 0, 1),
        intArrayOf(7, 0, 0, 0, 2, 0, 0, 0, 6),
        intArrayOf(0, 6, 0, 0, 0, 0, 2, 8, 0),
        intArrayOf(0, 0, 0, 4, 1, 9, 0, 0, 5),
        intArrayOf(0, 0, 0, 0, 8, 0, 0, 7, 9)
    )

    /** Second classic grid; rotations keep givens consistent and solvable. */
    private val puzzleBaseB: Array<IntArray> = arrayOf(
        intArrayOf(0, 0, 0, 6, 0, 0, 4, 0, 0),
        intArrayOf(7, 0, 0, 0, 0, 3, 6, 0, 0),
        intArrayOf(0, 0, 0, 0, 9, 1, 0, 8, 0),
        intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 5, 0, 1, 8, 0, 0, 0, 3),
        intArrayOf(0, 0, 0, 3, 0, 6, 0, 4, 5),
        intArrayOf(0, 4, 0, 2, 0, 0, 0, 6, 0),
        intArrayOf(9, 0, 3, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 2, 0, 0, 0, 0, 1, 0, 0)
    )

    private val puzzles: List<Array<IntArray>> = buildList {
        fun rotate90(p: Array<IntArray>): Array<IntArray> =
            Array(9) { r -> IntArray(9) { c -> p[8 - c][r] } }
        fun addFourRotations(p: Array<IntArray>) {
            var cur = p
            repeat(4) {
                add(Array(9) { r -> cur[r].clone() })
                cur = rotate90(cur)
            }
        }
        addFourRotations(puzzleBaseA)
        addFourRotations(puzzleBaseB)
    }

    private var puzzleIndex = 0
    private lateinit var given: Array<BooleanArray>
    private lateinit var board: Array<IntArray>
    private var cursorR = 0
    private var cursorC = 0
    private var solved = false
    private var best = 0
    private var currentVictoryWord = ""

    private val celebrationManager = CelebrationManager()
    private val animationHandler = Handler(Looper.getMainLooper())
    private val animationRunnable = object : Runnable {
        override fun run() {
            var keepRunning = false
            if (solved && celebrationManager.isActive()) {
                celebrationManager.update()
                keepRunning = true
            }
            if (hintShowFrames > 0) {
                hintShowFrames--
                if (hintShowFrames > 0) keepRunning = true
            }
            invalidate()
            if (keepRunning) {
                animationHandler.postDelayed(this, 50)
            }
        }
    }

    private fun ensureAnimRunning() {
        if ((solved && celebrationManager.isActive()) || hintShowFrames > 0) {
            animationHandler.removeCallbacks(animationRunnable)
            animationHandler.post(animationRunnable)
        }
    }

    private val strPuzzle by lazy { context.getString(R.string.puzzle_label) }
    private val strBest by lazy { context.getString(R.string.best_label) }
    private val strLevel by lazy { context.getString(R.string.level_label) }
    private val strMenuOptions by lazy { context.getString(R.string.trex_press_menu_options) }
    private val strControlsHint by lazy { context.getString(R.string.sudoku_controls_hint) }

    private val handler = Handler(Looper.getMainLooper())
    private val pressedKeys = mutableSetOf<Int>()
    private val moveRunnable = object : Runnable {
        override fun run() {
            if (pressedKeys.isNotEmpty() && !solved) {
                var moved = false
                if (pressedKeys.contains(KeyEvent.KEYCODE_DPAD_UP)) { cursorR = (cursorR + 8) % 9; moved = true }
                if (pressedKeys.contains(KeyEvent.KEYCODE_DPAD_DOWN)) { cursorR = (cursorR + 1) % 9; moved = true }
                if (pressedKeys.contains(KeyEvent.KEYCODE_DPAD_LEFT)) { cursorC = (cursorC + 8) % 9; moved = true }
                if (pressedKeys.contains(KeyEvent.KEYCODE_DPAD_RIGHT)) { cursorC = (cursorC + 1) % 9; moved = true }
                
                if (moved) {
                    invalidate()
                    handler.postDelayed(this, 150) // Repeat speed
                }
            }
        }
    }

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        resetGame()
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (!hasWindowFocus) {
            pressedKeys.clear()
            handler.removeCallbacks(moveRunnable)
        }
    }

    override fun startGame() {
        requestFocus()
        ensureAnimRunning()
    }

    override fun pause() {
        pressedKeys.clear()
        handler.removeCallbacks(moveRunnable)
        animationHandler.removeCallbacks(animationRunnable)
    }

    override fun resume() {
        requestFocus()
        ensureAnimRunning()
    }
    override fun toggleSound(): Boolean = SoundManager.toggleSound()

    override fun resetGame() {
        puzzleIndex = 0
        
        // Load difficulty from settings
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val diffIndex = prefs.getInt(KEY_DIFFICULTY, 1)
        currentDifficulty = Difficulty.entries[diffIndex.coerceIn(0, 2)]
        
        loadPuzzle(0)
        hintShowFrames = 100
        ensureAnimRunning()
    }

    private fun loadPuzzle(index: Int) {
        animationHandler.removeCallbacks(animationRunnable)
        puzzleIndex = index % puzzles.size
        val p = puzzles[puzzleIndex]
        
        // Find all non-zero positions in the full puzzle
        val fullPositions = mutableListOf<Pair<Int, Int>>()
        for (r in 0 until 9) for (c in 0 until 9) {
            if (p[r][c] != 0) fullPositions.add(r to c)
        }
        
        // Shuffle and take only the required number of clues for the difficulty
        fullPositions.shuffle()
        val cluesToShow = fullPositions.take(currentDifficulty.clues)
        
        board = Array(9) { IntArray(9) { 0 } }
        given = Array(9) { BooleanArray(9) { false } }
        
        for ((r, c) in cluesToShow) {
            board[r][c] = p[r][c]
            given[r][c] = true
        }
        
        cursorR = 0
        cursorC = 0
        solved = false
        best = ScoreManager.getHighScore(context, gameKey, currentDifficulty.ordinal)
        invalidate()
    }

    override val canRevive: Boolean get() = false

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val isInitialPress = event == null || event.repeatCount == 0
        if (solved) {
            if (isInitialPress && (keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                keyCode == KeyEvent.KEYCODE_ENTER ||
                keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
                keyCode == KeyEvent.KEYCODE_SPACE ||
                keyCode == KeyEvent.KEYCODE_BUTTON_A)
            ) {
                loadPuzzle(puzzleIndex + 1)
                return true
            }
            return super.onKeyDown(keyCode, event)
        }

        // Direct digit inputs 1-9
        if (keyCode in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_9) {
            val num = keyCode - KeyEvent.KEYCODE_0
            if (!given[cursorR][cursorC]) {
                board[cursorR][cursorC] = num
                SoundManager.playClick()
                checkSolution()
                invalidate()
                return true
            }
        }
        if (keyCode in KeyEvent.KEYCODE_NUMPAD_1..KeyEvent.KEYCODE_NUMPAD_9) {
            val num = keyCode - KeyEvent.KEYCODE_NUMPAD_0
            if (!given[cursorR][cursorC]) {
                board[cursorR][cursorC] = num
                SoundManager.playClick()
                checkSolution()
                invalidate()
                return true
            }
        }

        // Clear cell with 0, DEL, BACKSPACE, Button X, Button Y
        if (keyCode == KeyEvent.KEYCODE_0 || keyCode == KeyEvent.KEYCODE_NUMPAD_0 ||
            keyCode == KeyEvent.KEYCODE_DEL || keyCode == KeyEvent.KEYCODE_FORWARD_DEL ||
            keyCode == KeyEvent.KEYCODE_BUTTON_X || keyCode == KeyEvent.KEYCODE_BUTTON_Y
        ) {
            if (!given[cursorR][cursorC]) {
                board[cursorR][cursorC] = 0
                SoundManager.playClick()
                invalidate()
                return true
            }
        }

        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_I -> {
                cursorR = (cursorR + 8) % 9
                invalidate()
                return true
            }
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_K -> {
                cursorR = (cursorR + 1) % 9
                invalidate()
                return true
            }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_J -> {
                cursorC = (cursorC + 8) % 9
                invalidate()
                return true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_D, KeyEvent.KEYCODE_L -> {
                cursorC = (cursorC + 1) % 9
                invalidate()
                return true
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_BUTTON_A -> {
                if (isInitialPress) {
                    cycleCell()
                    invalidate()
                }
                return true
            }
            KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_TAB, KeyEvent.KEYCODE_O -> {
                if (isInitialPress) showOptions()
                return true
            }
            KeyEvent.KEYCODE_VOLUME_MUTE -> {
                if (isInitialPress) toggleSound()
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun showOptions() {
        pause()
        SudokuOptionsDialog.show(context) {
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
            if (solved) {
                loadPuzzle(puzzleIndex + 1)
                return true
            }

            // Calculate grid bounds (must match onDraw)
            val grid = width.coerceAtMost(height) * 0.78f
            val left = (width - grid) / 2f
            val top = (height - grid) / 2f + 32f
            val cell = grid / 9f

            if (event.x in left..(left + grid) && event.y in top..(top + grid)) {
                val c = ((event.x - left) / cell).toInt().coerceIn(0, 8)
                val r = ((event.y - top) / cell).toInt().coerceIn(0, 8)
                
                if (r == cursorR && c == cursorC) {
                    cycleCell()
                } else {
                    cursorR = r
                    cursorC = c
                    SoundManager.playClick()
                }
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        pressedKeys.remove(keyCode)
        if (pressedKeys.isEmpty()) {
            handler.removeCallbacks(moveRunnable)
        }
        return super.onKeyUp(keyCode, event)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        pressedKeys.clear()
        handler.removeCallbacksAndMessages(null)
        animationHandler.removeCallbacksAndMessages(null)
    }

    /** Cycle 0 (empty) → 1 → … → 9 → 0 on editable cells. */
    private fun cycleCell() {
        if (given[cursorR][cursorC] || solved) return
        board[cursorR][cursorC] = (board[cursorR][cursorC] + 1) % 10
        SoundManager.playClick()
        checkSolution()
    }

    private fun checkSolution() {
        if (solved) return
        if (isCompleteAndValid()) {
            solved = true
            currentVictoryWord = celebrationManager.getRandomVictoryWord(context, gameKey)
            val score = (600 + (puzzles.size - puzzleIndex) * 25).coerceAtLeast(100)
            val oldBest = best
            val isNewHigh = ScoreManager.updateHighScore(context, gameKey, score, currentDifficulty.ordinal)
            if (isNewHigh) best = score
            celebrationManager.startOutcome(width.toFloat(), height.toFloat(), isWin = true, isNewHigh = isNewHigh, score = score, highScore = oldBest)
            animationHandler.post(animationRunnable)
            SoundManager.playSuccess()
            onGameOver?.invoke(score)
        }
    }

    private fun isCompleteAndValid(): Boolean {
        for (r in 0 until 9) for (c in 0 until 9) {
            if (board[r][c] == 0) return false
            if (hasConflict(r, c)) return false
        }
        return true
    }

    private fun hasConflict(r: Int, c: Int): Boolean {
        val v = board[r][c]
        if (v == 0) return false
        for (cc in 0 until 9) {
            if (cc != c && board[r][cc] == v) return true
        }
        for (rr in 0 until 9) {
            if (rr != r && board[rr][c] == v) return true
        }
        val br = r / 3 * 3
        val bc = c / 3 * 3
        for (rr in br until br + 3) {
            for (cc in bc until bc + 3) {
                if ((rr != r || cc != c) && board[rr][cc] == v) return true
            }
        }
        return false
    }

    override fun onDraw(canvas: Canvas) {
        if (width <= 0 || height <= 0) return
        GameEnvironment.draw(canvas, GameEnvironment.BackgroundType.GRID, paint = paint)

        val grid = width.coerceAtMost(height) * 0.76f
        val left = (width - grid) / 2f
        val top = (height - grid) / 2f + 44f
        val cell = grid / 9f
        val selectedVal = board[cursorR][cursorC]

        for (r in 0 until 9) for (c in 0 until 9) {
            val x = left + c * cell
            val y = top + r * cell

            // Background shading for 3x3 blocks
            paint.style = Paint.Style.FILL
            paint.color = if ((r / 3 + c / 3) % 2 == 0) COLOR_BLOCK_A else COLOR_BLOCK_B
            canvas.drawRect(x, y, x + cell, y + cell, paint)

            // Highlight selected row, column, 3x3 box, and matching digits
            if (!solved) {
                if (r == cursorR || c == cursorC || (r / 3 == cursorR / 3 && c / 3 == cursorC / 3)) {
                    paint.color = Color.argb(35, 255, 255, 255)
                    canvas.drawRect(x, y, x + cell, y + cell, paint)
                }
                if (selectedVal != 0 && board[r][c] == selectedVal && (r != cursorR || c != cursorC)) {
                    paint.color = Color.argb(58, 0, 229, 255)
                    canvas.drawRect(x, y, x + cell, y + cell, paint)
                }
            }

            // Conflict warning
            val conflict = board[r][c] != 0 && hasConflict(r, c)
            if (conflict) {
                paint.color = Color.argb(100, 183, 28, 28)
                canvas.drawRect(x, y, x + cell, y + cell, paint)
            }

            // Selection cursor with subtle bevel
            if (r == cursorR && c == cursorC && !solved) {
                // Bevel-like highlight
                paint.color = Color.argb(60, 255, 255, 0)
                canvas.drawRect(x, y, x + cell, y + cell, paint)

                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 4f
                paint.color = Color.YELLOW
                canvas.drawRect(x + 2, y + 2, x + cell - 2, y + cell - 2, paint)
            }

            val v = board[r][c]
            if (v != 0) {
                paint.style = Paint.Style.FILL
                paint.textAlign = Paint.Align.CENTER
                paint.textSize = cell * 0.55f
                
                // Add tiny shadow for depth
                paint.color = Color.BLACK
                canvas.drawText(v.toString(), x + cell / 2 + 2, y + cell * 0.68f + 2, paint)

                paint.color = when {
                    conflict -> COLOR_CONFLICT_TEXT
                    given[r][c] -> Color.WHITE
                    else -> Color.CYAN
                }
                canvas.drawText(v.toString(), x + cell / 2, y + cell * 0.68f, paint)
            }
        }

        paint.style = Paint.Style.STROKE
        for (i in 0..9) {
            paint.color = if (i % 3 == 0) Color.WHITE else Color.GRAY
            paint.strokeWidth = if (i % 3 == 0) 4f else 1.5f
            canvas.drawLine(left, top + i * cell, left + grid, top + i * cell, paint)
            canvas.drawLine(left + i * cell, top, left + i * cell, top + grid, paint)
        }

        if (solved) celebrationManager.draw(canvas)

        paint.reset()
        paint.isAntiAlias = true
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        paint.textAlign = Paint.Align.LEFT
        paint.textSize = 34f
        val hudY1 = max(55f, height * 0.065f)
        val leftX = max(45f, width * 0.04f)
        val rightX = min(width - 45f, width * 0.96f)

        canvas.drawText("$strPuzzle ${puzzleIndex + 1}/${puzzles.size}  $strBest: $best", leftX, hudY1, paint)
        
        paint.textAlign = Paint.Align.RIGHT
        canvas.drawText("$strLevel ${currentDifficulty.ordinal + 1}", rightX, hudY1, paint)

        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 28f
        val centerX = Math.round(width / 2f).toFloat()
        val hudY2 = Math.round(top - 22f).toFloat()

        // Quick Hint (Top/Left)
        if (hintShowFrames > 0) {
            paint.textAlign = Paint.Align.LEFT
            paint.textSize = 24f
            paint.color = Color.WHITE
            paint.alpha = (hintShowFrames * 3).coerceAtMost(255)
            canvas.drawText(strMenuOptions, leftX, hudY1 + 35f, paint)
            paint.alpha = 255
            paint.textAlign = Paint.Align.CENTER
        }

        canvas.drawText(
            when {
                solved -> currentVictoryWord
                else -> strControlsHint
            },
            centerX,
            hudY2,
            paint
        )
    }

    companion object {
        private val COLOR_BLOCK_A = Color.parseColor("#1E1E1E")
        private val COLOR_BLOCK_B = Color.parseColor("#252525")
        private val COLOR_CONFLICT_TEXT = Color.parseColor("#FF8A80")
    }
}
