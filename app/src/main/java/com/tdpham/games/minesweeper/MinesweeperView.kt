package com.tdpham.games.minesweeper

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
import java.util.*

class MinesweeperView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr), GameView {
    override var gameKey: String = "minesweeper"
    override var onGameOver: ((Int) -> Unit)? = null

    enum class Difficulty(val rows: Int, val cols: Int, val mines: Int) {
        LEVEL_1(10, 10, 12),
        LEVEL_2(16, 16, 40),
        LEVEL_3(16, 30, 99)
    }

    private var currentDifficulty = Difficulty.LEVEL_1
    private val PREFS_NAME = "minesweeper_settings"
    private val KEY_DIFFICULTY = "difficulty_index"
    private var hintShowFrames = 0
    private var rows = currentDifficulty.rows
    private var cols = currentDifficulty.cols
    private var minesCount = currentDifficulty.mines
    private var cellSize = 0f

    private var grid = Array(rows) { Array(cols) { Cell() } }
    private var cursorX = 0
    private var cursorY = 0
    private var isGameOver = false
    private var isWin = false
    private var isFirstClick = true
    private var totalWins = 0
    private var lastBoardConfig = ""

    private val celebrationManager = CelebrationManager()
    private var currentVictoryWord = ""
    private val random = Random()
    
    private val pressedKeys = mutableSetOf<Int>()
    private val moveHandler = Handler(Looper.getMainLooper())
    private val moveRunnable = object : Runnable {
        override fun run() {
            if (pressedKeys.isNotEmpty() && !isGameOver && !isWin) {
                var moved = false
                if (pressedKeys.contains(KeyEvent.KEYCODE_DPAD_UP) && cursorY > 0) { cursorY--; moved = true }
                if (pressedKeys.contains(KeyEvent.KEYCODE_DPAD_DOWN) && cursorY < rows - 1) { cursorY++; moved = true }
                if (pressedKeys.contains(KeyEvent.KEYCODE_DPAD_LEFT) && cursorX > 0) { cursorX--; moved = true }
                if (pressedKeys.contains(KeyEvent.KEYCODE_DPAD_RIGHT) && cursorX < cols - 1) { cursorX++; moved = true }
                
                if (moved) {
                    invalidate()
                    moveHandler.postDelayed(this, 150)
                }
            }
        }
    }

    private val revealQueue: Queue<Pair<Int, Int>> = LinkedList()
    private val revealHandler = Handler(Looper.getMainLooper())
    private var isProcessingQueue = false
    
    private var animationFrame = 0
    private val animationHandler = Handler(Looper.getMainLooper())
    private val animationRunnable = object : Runnable {
        override fun run() {
            animationFrame++
            if (hintShowFrames > 0) hintShowFrames--
            if (isWin || isGameOver) {
                if (celebrationManager.isActive()) {
                    celebrationManager.update()
                    invalidate()
                    animationHandler.postDelayed(this, 50)
                } else {
                    invalidate()
                }
            } else {
                invalidate()
                animationHandler.postDelayed(this, 50)
            }
        }
    }

    private val processQueueRunnable = object : Runnable {
        override fun run() {
            if (revealQueue.isEmpty() || isGameOver || isWin) {
                isProcessingQueue = false
                revealQueue.clear()
                return
            }
            
            val item = revealQueue.poll() ?: return
            val (r, c) = item
            if (!grid[r][c].isRevealed && !grid[r][c].isFlagged) {
                grid[r][c].isRevealed = true
                SoundManager.playClick()
                invalidate()
                
                if (grid[r][c].neighborMines == 0) {
                    enqueueNeighbors(r, c)
                }
                checkWin()
            }
            
            revealHandler.postDelayed(this, 30)
        }
    }

    private val monoBoldTypeface: Typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    private val paint = Paint().apply {
        isAntiAlias = true
        typeface = monoBoldTypeface
    }

    private val strMines by lazy { context.getString(R.string.mines_label) }
    private val strWins by lazy { context.getString(R.string.wins_label) }
    private val strLevel by lazy { context.getString(R.string.level_label) }
    private val strFlags by lazy { context.getString(R.string.flags_label) }
    private val strMenuOptions by lazy { context.getString(R.string.trex_press_menu_options) }
    private val strBoomGameOver by lazy { context.getString(R.string.boom_game_over_label) }
    private val strTotalWins by lazy { context.getString(R.string.total_wins_label) }
    private val strPlayAgain by lazy { context.getString(R.string.play_again_hint) }
    private val strExitHint by lazy { context.getString(R.string.exit_hint) }

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        setupGame()
    }

    override fun startGame() {
        requestFocus()
        animationHandler.removeCallbacks(animationRunnable)
        animationHandler.post(animationRunnable)
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (!hasWindowFocus) {
            pressedKeys.clear()
            moveHandler.removeCallbacks(moveRunnable)
        }
    }

    override fun pause() {
        pressedKeys.clear()
        moveHandler.removeCallbacks(moveRunnable)
        revealHandler.removeCallbacks(processQueueRunnable)
        animationHandler.removeCallbacks(animationRunnable)
    }

    override fun resume() {
        requestFocus()
        if (!isGameOver && !isWin || celebrationManager.isActive()) {
            animationHandler.removeCallbacks(animationRunnable)
            animationHandler.post(animationRunnable)
        }
        if (isProcessingQueue && !isGameOver && !isWin) {
            revealHandler.removeCallbacks(processQueueRunnable)
            revealHandler.post(processQueueRunnable)
        }
    }

    override fun resetGame() {
        // Load difficulty from settings
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val diffIndex = prefs.getInt(KEY_DIFFICULTY, 0)
        currentDifficulty = Difficulty.entries[diffIndex.coerceIn(0, 2)]
        
        setupGame()
        hintShowFrames = 100 // Show hint for ~5 seconds
    }

    override fun toggleSound(): Boolean {
        return SoundManager.toggleSound()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        pressedKeys.clear()
        revealHandler.removeCallbacksAndMessages(null)
        animationHandler.removeCallbacksAndMessages(null)
        moveHandler.removeCallbacksAndMessages(null)
    }

    private fun setupGame() {
        val newRows = currentDifficulty.rows
        val newCols = currentDifficulty.cols
        val newMinesCount = currentDifficulty.mines
        val newGrid = Array(newRows) { Array(newCols) { Cell() } }

        revealHandler.removeCallbacks(processQueueRunnable)
        revealQueue.clear()
        isProcessingQueue = false
        totalWins = ScoreManager.getHighScore(context, gameKey, currentDifficulty.ordinal)
        
        var attempts = 0
        var currentConfig = ""
        
        do {
            for (r in 0 until newRows) {
                for (c in 0 until newCols) {
                    newGrid[r][c] = Cell()
                }
            }
            
            var placedMines = 0
            while (placedMines < newMinesCount) {
                val r = random.nextInt(newRows)
                val c = random.nextInt(newCols)
                if (!newGrid[r][c].isMine) {
                    newGrid[r][c].isMine = true
                    placedMines++
                }
            }
            
            val configList = mutableListOf<String>()
            for (r in 0 until newRows) {
                for (c in 0 until newCols) {
                    if (newGrid[r][c].isMine) {
                        configList.add("$r,$c")
                    }
                }
            }
            currentConfig = configList.sorted().joinToString(";")
            attempts++
        } while (currentConfig == lastBoardConfig && attempts < 10)
        
        lastBoardConfig = currentConfig
        
        for (r in 0 until newRows) {
            for (c in 0 until newCols) {
                if (!newGrid[r][c].isMine) {
                    newGrid[r][c].neighborMines = countMinesAroundInGrid(newGrid, newRows, newCols, r, c)
                }
            }
        }
        
        // Atomic-like update
        rows = newRows
        cols = newCols
        minesCount = newMinesCount
        grid = newGrid

        isGameOver = false
        isWin = false
        isFirstClick = true
        cursorX = 0
        cursorY = 0
        celebrationManager.clear()
        animationHandler.removeCallbacks(animationRunnable)
        animationHandler.post(animationRunnable)
        invalidate()
    }

    private fun countMinesAroundInGrid(g: Array<Array<Cell>>, rs: Int, cs: Int, r: Int, c: Int): Int {
        var count = 0
        for (dr in -1..1) {
            for (dc in -1..1) {
                val nr = r + dr
                val nc = c + dc
                if (nr in 0 until rs && nc in 0 until cs && g[nr][nc].isMine) {
                    count++
                }
            }
        }
        return count
    }

    private fun countMinesAround(r: Int, c: Int): Int {
        var count = 0
        for (dr in -1..1) {
            for (dc in -1..1) {
                val nr = r + dr
                val nc = c + dc
                if (nr in 0 until rows && nc in 0 until cols && grid[nr][nc].isMine) {
                    count++
                }
            }
        }
        return count
    }

    private fun revealAllMines(hitR: Int, hitC: Int) {
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                if (grid[r][c].isMine) {
                    grid[r][c].isRevealed = true
                    if (r == hitR && c == hitC) grid[r][c].isExploded = true
                } else if (grid[r][c].isFlagged) {
                    grid[r][c].isBadFlag = true
                }
            }
        }
    }

    private fun revealCell(r: Int, c: Int) {
        if (isGameOver || isWin) return
        if (r !in 0 until rows || c !in 0 until cols) return
        val cell = grid[r][c]
        
        if (cell.isRevealed) {
            if (cell.neighborMines > 0) {
                chordCell(r, c)
            }
            return
        }

        if (cell.isFlagged) return
        
        if (isFirstClick) {
            isFirstClick = false
            if (grid[r][c].isMine) moveMine(r, c)
        }

        if (grid[r][c].isMine) {
            lastExplodedR = r
            lastExplodedC = c
            isGameOver = true
            SoundManager.playExplosion()
            revealAllMines(r, c)
            celebrationManager.startOutcome(
                width = width.toFloat(),
                height = height.toFloat(),
                isWin = false,
                isNewHigh = false,
                score = 0,
                highScore = 100
            )
            onGameOver?.invoke(totalWins)
            invalidate()
            return
        }

        revealQueue.add(Pair(r, c))
        if (!isProcessingQueue) {
            isProcessingQueue = true
            revealHandler.post(processQueueRunnable)
        }
    }

    private fun enqueueNeighbors(r: Int, c: Int) {
        for (dr in -1..1) {
            for (dc in -1..1) {
                val nr = r + dr
                val nc = c + dc
                if (nr in 0 until rows && nc in 0 until cols && !grid[nr][nc].isRevealed && !grid[nr][nc].isFlagged) {
                    if (!revealQueue.any { it.first == nr && it.second == nc }) {
                        revealQueue.add(Pair(nr, nc))
                    }
                }
            }
        }
    }

    private fun moveMine(r: Int, c: Int) {
        grid[r][c].isMine = false
        var moved = false
        while (!moved) {
            val nr = random.nextInt(rows)
            val nc = random.nextInt(cols)
            if (!grid[nr][nc].isMine && (nr != r || nc != c)) {
                grid[nr][nc].isMine = true
                moved = true
            }
        }
        for (row in 0 until rows) {
            for (col in 0 until cols) {
                if (!grid[row][col].isMine) {
                    grid[row][col].neighborMines = countMinesAround(row, col)
                }
            }
        }
    }

    private fun countFlagsAround(r: Int, c: Int): Int {
        var count = 0
        for (dr in -1..1) {
            for (dc in -1..1) {
                val nr = r + dr
                val nc = c + dc
                if (nr in 0 until rows && nc in 0 until cols && grid[nr][nc].isFlagged) {
                    count++
                }
            }
        }
        return count
    }

    private fun chordCell(r: Int, c: Int) {
        if (countFlagsAround(r, c) == grid[r][c].neighborMines) {
            var anyRevealed = false
            for (dr in -1..1) {
                for (dc in -1..1) {
                    if (dr == 0 && dc == 0) continue
                    val nr = r + dr
                    val nc = c + dc
                    if (nr in 0 until rows && nc in 0 until cols && !grid[nr][nc].isRevealed && !grid[nr][nc].isFlagged) {
                        revealCell(nr, nc)
                        anyRevealed = true
                    }
                }
            }
            if (anyRevealed) SoundManager.playClick()
        } else {
            // Visual feedback that chord is not ready? Maybe shake or sound?
            // Standard minesweeper usually does nothing or a minor click.
        }
    }

    private fun checkWin() {
        if (isWin || isGameOver) return
        var revealedCount = 0
        var correctFlags = 0
        var totalFlags = 0
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                if (grid[r][c].isRevealed && !grid[r][c].isMine) revealedCount++
                if (grid[r][c].isFlagged) {
                    totalFlags++
                    if (grid[r][c].isMine) correctFlags++
                }
            }
        }

        val allNonMinesRevealed = revealedCount == (rows * cols - minesCount)
        val allMinesCorrectlyFlagged = correctFlags == minesCount && totalFlags == minesCount

        if (allNonMinesRevealed || allMinesCorrectlyFlagged) {
            isWin = true
            currentVictoryWord = celebrationManager.getRandomVictoryWord(context, gameKey)
            val oldWins = totalWins
            totalWins++
            val isNewHigh = ScoreManager.updateHighScore(context, gameKey, totalWins, currentDifficulty.ordinal)
            celebrationManager.startOutcome(
                width = width.toFloat(),
                height = height.toFloat(),
                isWin = true,
                isNewHigh = isNewHigh,
                score = totalWins,
                highScore = oldWins
            )
            SoundManager.playSuccess()
            onGameOver?.invoke(totalWins)
            invalidate()
        }
    }

    private fun toggleFlag(r: Int, c: Int) {
        if (!grid[r][c].isRevealed && !isGameOver && !isWin) {
            grid[r][c].isFlagged = !grid[r][c].isFlagged
            SoundManager.playFlag()
            checkWin()
            invalidate()
        }
    }

    private var lastExplodedR = -1
    private var lastExplodedC = -1

    override val supportsRevive: Boolean get() = true
    override val canRevive: Boolean get() = isGameOver && !isWin

    override fun reviveGame(): Boolean {
        if (!isGameOver || isWin) return false
        isGameOver = false

        val disarmR = if (lastExplodedR in 0 until rows) lastExplodedR else cursorY
        val disarmC = if (lastExplodedC in 0 until cols) lastExplodedC else cursorX

        // Disarm the exploded mine and re-hide all other mines revealed on game over
        if (disarmR in 0 until rows && disarmC in 0 until cols && grid[disarmR][disarmC].isMine) {
            grid[disarmR][disarmC].isMine = false
            grid[disarmR][disarmC].isExploded = false
            grid[disarmR][disarmC].isRevealed = true
            grid[disarmR][disarmC].isFlagged = false
            minesCount = (minesCount - 1).coerceAtLeast(0)
        }
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                grid[r][c].isExploded = false
                grid[r][c].isBadFlag = false
                if (grid[r][c].isMine) {
                    grid[r][c].isRevealed = false
                }
            }
        }
        revealHandler.removeCallbacks(processQueueRunnable)
        revealQueue.clear()
        isProcessingQueue = false
        // Recompute neighbor counts across the board
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                if (!grid[r][c].isMine) {
                    grid[r][c].neighborMines = countMinesAround(r, c)
                }
            }
        }
        lastExplodedR = -1
        lastExplodedC = -1
        celebrationManager.clear()
        animationHandler.removeCallbacks(animationRunnable)
        animationHandler.post(animationRunnable)
        SoundManager.playSuccess()
        checkWin()
        invalidate()
        return true
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val isInitialPress = event == null || event.repeatCount == 0
        if (isGameOver || isWin) {
            if (isInitialPress && (keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                keyCode == KeyEvent.KEYCODE_ENTER ||
                keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
                keyCode == KeyEvent.KEYCODE_SPACE ||
                keyCode == KeyEvent.KEYCODE_BUTTON_A)
            ) {
                setupGame()
                return true
            }
            return super.onKeyDown(keyCode, event)
        }

        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_I -> {
                if (cursorY > 0) cursorY--
                invalidate()
                return true
            }
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_K -> {
                if (cursorY < rows - 1) cursorY++
                invalidate()
                return true
            }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_J -> {
                if (cursorX > 0) cursorX--
                invalidate()
                return true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_D, KeyEvent.KEYCODE_L -> {
                if (cursorX < cols - 1) cursorX++
                invalidate()
                return true
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_BUTTON_A -> {
                if (isInitialPress) revealCell(cursorY, cursorX)
                return true
            }
            KeyEvent.KEYCODE_F, KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_Y -> {
                if (isInitialPress) toggleFlag(cursorY, cursorX)
                return true
            }
            KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_TAB, KeyEvent.KEYCODE_O -> {
                if (isInitialPress) showOptions()
                return true
            }
            KeyEvent.KEYCODE_M, KeyEvent.KEYCODE_VOLUME_MUTE -> {
                if (isInitialPress) toggleSound()
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun showOptions() {
        pause()
        MinesweeperOptionsDialog.show(context) {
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
            if (isGameOver || isWin) {
                setupGame()
                return true
            }

            cellSize = minOf((width * 0.94f) / cols, height.toFloat() / (rows + 5))
            val offsetX = (width - cellSize * cols) / 2
            val offsetY = (height - cellSize * rows) / 2 + cellSize * 1.0f
            
            val x = event.x
            val y = event.y
            
            if (x >= offsetX && x < offsetX + cols * cellSize && y >= offsetY && y < offsetY + rows * cellSize) {
                val c = ((x - offsetX) / cellSize).toInt().coerceIn(0, cols - 1)
                val r = ((y - offsetY) / cellSize).toInt().coerceIn(0, rows - 1)
                
                // If clicking same cell that was focused, reveal it. Otherwise focus it.
                if (r == cursorY && c == cursorX) {
                    // For mouse, we can differentiate with buttons if we want, 
                    // but for simplicity: Reveal on click.
                    revealCell(r, c)
                } else {
                    cursorX = c
                    cursorY = r
                    SoundManager.playClick()
                    invalidate()
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        pressedKeys.remove(keyCode)
        if (pressedKeys.isEmpty()) {
            moveHandler.removeCallbacks(moveRunnable)
        }
        return super.onKeyUp(keyCode, event)
    }

    private fun getFlaggedCount(): Int {
        var count = 0
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                if (grid[r][c].isFlagged) count++
            }
        }
        return count
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        if (width <= 0 || height <= 0) return
        cellSize = minOf((width * 0.94f) / cols, height.toFloat() / (rows + 5))
        val offsetX = (width - cellSize * cols) / 2
        val offsetY = (height - cellSize * rows) / 2 + cellSize * 1.0f

        GameEnvironment.draw(canvas, GameEnvironment.BackgroundType.GRID, paint = paint)

        paint.reset()
        paint.isAntiAlias = true
        paint.typeface = monoBoldTypeface
        val headerY = Math.round(offsetY - cellSize * 1.25f).toFloat()
        paint.textSize = cellSize * 0.55f
        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.LEFT
        paint.color = GamePalette.TEXT_PRIMARY
        canvas.drawText("$strMines: $minesCount", Math.round(offsetX).toFloat(), headerY, paint)
        
        paint.textAlign = Paint.Align.RIGHT
        paint.color = GamePalette.TEXT_SECONDARY
        canvas.drawText("$strWins: $totalWins", Math.round(offsetX + cols * cellSize).toFloat(), headerY, paint)
        
        paint.textAlign = Paint.Align.LEFT
        canvas.drawText("$strLevel ${currentDifficulty.ordinal + 1}", Math.round(offsetX).toFloat(), headerY + cellSize * 0.68f, paint)

        paint.textAlign = Paint.Align.CENTER
        paint.color = GamePalette.SCORE
        canvas.drawText("$strFlags: ${getFlaggedCount()}", Math.round(width / 2f).toFloat(), headerY, paint)

        val currentRows = rows
        val currentCols = cols
        val currentGrid = grid

        for (r in 0 until currentRows) {
            if (r >= currentGrid.size) continue
            val currentRow = currentGrid[r]
            
            for (c in 0 until currentCols) {
                if (c >= currentRow.size) continue
                val cell = currentRow[c]
                val rectLeft = offsetX + c * cellSize
                val rectTop = offsetY + r * cellSize
                val rectRight = rectLeft + cellSize
                val rectBottom = rectTop + cellSize

                if (cell.isRevealed) {
                    paint.color = Color.LTGRAY
                } else {
                    paint.color = COLOR_CELL_HIDDEN
                }
                paint.style = Paint.Style.FILL
                
                val margin = if (cell.isRevealed) 1f else 2f
                canvas.drawRect(rectLeft + margin, rectTop + margin, rectRight - margin, rectBottom - margin, paint)
                
                if (!cell.isRevealed) {
                    // Constant stroke for uniform 3D bevel look
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 3f 
                    
                    paint.color = COLOR_BEVEL_LIGHT
                    canvas.drawLine(rectLeft + 2, rectTop + 2, rectRight - 2, rectTop + 2, paint)
                    canvas.drawLine(rectLeft + 2, rectTop + 2, rectLeft + 2, rectBottom - 2, paint)
                    
                    paint.color = COLOR_BEVEL_DARK
                    canvas.drawLine(rectRight - 2, rectTop + 2, rectRight - 2, rectBottom - 2, paint)
                    canvas.drawLine(rectLeft + 2, rectBottom - 2, rectRight - 2, rectBottom - 2, paint)
                }

                if (cell.isRevealed) {
                    if (cell.isMine) {
                        paint.color = if (cell.isExploded) Color.RED else Color.BLACK
                        paint.style = Paint.Style.FILL
                        canvas.drawRect(rectLeft + 2, rectTop + 2, rectRight - 2, rectBottom - 2, paint)
                        
                        paint.color = if (cell.isExploded) Color.WHITE else Color.RED
                        canvas.drawCircle(rectLeft + cellSize / 2, rectTop + cellSize / 2, cellSize / 3, paint)
                    } else if (cell.neighborMines > 0) {
                        paint.color = getNumberColor(cell.neighborMines)
                        paint.textSize = cellSize * 0.7f
                        paint.textAlign = Paint.Align.CENTER
                        canvas.drawText(cell.neighborMines.toString(), rectLeft + cellSize / 2, rectTop + cellSize * 0.75f, paint)
                    }
                } else if (cell.isFlagged) {
                    if (isGameOver && !cell.isMine) {
                        paint.color = Color.LTGRAY
                        paint.style = Paint.Style.FILL
                        canvas.drawRect(rectLeft + 2, rectTop + 2, rectRight - 2, rectBottom - 2, paint)
                        paint.color = Color.BLACK
                        canvas.drawCircle(rectLeft + cellSize / 2, rectTop + cellSize / 2, cellSize / 3, paint)
                        paint.color = Color.RED
                        paint.strokeWidth = 3f
                        canvas.drawLine(rectLeft + 5, rectTop + 5, rectRight - 5, rectBottom - 5, paint)
                        canvas.drawLine(rectRight - 5, rectTop + 5, rectLeft + 5, rectBottom - 5, paint)
                    } else {
                        paint.color = Color.RED
                        paint.textSize = cellSize * 0.6f
                        paint.textAlign = Paint.Align.CENTER
                        canvas.drawText("🚩", rectLeft + cellSize / 2, rectTop + cellSize * 0.72f, paint)
                    }
                }

                if (r == cursorY && c == cursorX && !isGameOver && !isWin) {
                    val pulse = (Math.sin(animationFrame * 0.3).toFloat() * 2f)
                    paint.color = Color.YELLOW
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 6f + pulse
                    canvas.drawRect(rectLeft - pulse/2, rectTop - pulse/2, rectRight + pulse/2, rectBottom + pulse/2, paint)
                    
                    // Crucial: Reset both style AND width to prevent state leaking to next cells
                    paint.style = Paint.Style.FILL 
                    paint.strokeWidth = 1f
                }
            }
        }

        // Quick Hint cleanly centered below grid
        if (hintShowFrames > 0) {
            paint.reset()
            paint.isAntiAlias = true
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = (cellSize * 0.42f).coerceIn(20f, 30f)
            paint.color = Color.WHITE
            paint.alpha = (hintShowFrames * 3).coerceAtMost(215)
            val footerY = (offsetY + currentRows * cellSize + cellSize * 0.85f).coerceAtMost(height - 18f)
            canvas.drawText(strMenuOptions, width / 2f, footerY, paint)
            paint.alpha = 255
        }

        if (isWin || isGameOver) celebrationManager.draw(canvas)

        if (isGameOver || isWin) {
            paint.reset()
            paint.isAntiAlias = true
            paint.typeface = monoBoldTypeface

            paint.color = GamePalette.OVERLAY
            paint.style = Paint.Style.FILL
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
            
            paint.color = if (isWin) Color.GREEN else GamePalette.WARNING
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = width / 18f
            canvas.drawText(if (isWin) currentVictoryWord else strBoomGameOver, width / 2f, height / 2f - 20f, paint)
            
            paint.color = GamePalette.TEXT_PRIMARY
            paint.textSize = width / 45f
            canvas.drawText("$strTotalWins: $totalWins", width / 2f, height / 2f + 70f, paint)
            canvas.drawText(strPlayAgain, width / 2f, height / 2f + 130f, paint)
            canvas.drawText(strExitHint, width / 2f, height / 2f + 190f, paint)
        }
    }

    private fun getNumberColor(num: Int): Int {
        return when (num) {
            1 -> Color.BLUE
            2 -> Color.GREEN
            3 -> Color.RED
            4 -> COLOR_NUM_4
            5 -> COLOR_NUM_5
            else -> Color.BLACK
        }
    }

    class Cell {
        var isMine = false
        var isRevealed = false
        var isFlagged = false
        var isExploded = false
        var isBadFlag = false
        var neighborMines = 0
    }

    companion object {
        private val COLOR_CELL_HIDDEN = Color.parseColor("#424242")
        private val COLOR_BEVEL_LIGHT = Color.parseColor("#616161")
        private val COLOR_BEVEL_DARK = Color.parseColor("#212121")
        private val COLOR_NUM_4 = Color.parseColor("#000080")
        private val COLOR_NUM_5 = Color.parseColor("#800000")
    }
}
