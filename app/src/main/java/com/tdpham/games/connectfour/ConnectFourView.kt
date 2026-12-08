package com.tdpham.games.connectfour

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import com.tdpham.games.R
import com.tdpham.games.common.CelebrationManager
import com.tdpham.games.common.GamePalette
import com.tdpham.games.common.GameView
import com.tdpham.games.common.HapticManager
import com.tdpham.games.common.ScoreManager
import com.tdpham.games.common.SoundManager
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

class ConnectFourView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr), GameView {

    override var gameKey: String = "connect_four"
    override var onGameOver: ((Int) -> Unit)? = null

    companion object {
        const val COLS = 7
        const val ROWS = 6
        const val EMPTY = 0
        const val PLAYER_1 = 1
        const val PLAYER_2 = 2

        private val DIR_R = intArrayOf(0, 1, 1, 1)
        private val DIR_C = intArrayOf(1, 0, 1, -1)
        private val PREF_ORDER = intArrayOf(3, 2, 4, 1, 5, 0, 6)

        private val COLOR_BG = Color.parseColor("#070B14")
        private val COLOR_EMPTY_SLOT = Color.parseColor("#060A12")
        private val COLOR_GOLD = Color.parseColor("#FFD700")
        private val COLOR_CYAN = Color.parseColor("#00E5FF")
        private val COLOR_SCRIM = Color.parseColor("#CC000000")
        private val COLOR_CARD_BG = Color.parseColor("#152033")
        private val COLOR_PLAY_BTN = Color.parseColor("#00E676")

        private val THEME_P1 = intArrayOf(
            Color.parseColor("#FFD600"),
            Color.parseColor("#00E5FF"),
            Color.parseColor("#FFD700")
        )
        private val THEME_P2 = intArrayOf(
            Color.parseColor("#FF1744"),
            Color.parseColor("#FF007F"),
            Color.parseColor("#E0E0E0")
        )
        private val THEME_BOARD = intArrayOf(
            Color.parseColor("#0D47A1"),
            Color.parseColor("#101C38"),
            Color.parseColor("#1B263B")
        )
    }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val arrowPath = android.graphics.Path()
    private val tempRect = RectF()
    private val board = Array(ROWS) { IntArray(COLS) { EMPTY } }
    private var selectedCol = 3 // Start in center
    private var currentPlayer = PLAYER_1
    private var isPlayerTurn = true
    private var isVsAi = true
    private var aiDifficulty = 1 // 0: Easy, 1: Normal, 2: Master
    private var themeIndex = 0

    private val strVsEasy by lazy { context.getString(R.string.connect_four_vs_easy) }
    private val strVsNormal by lazy { context.getString(R.string.connect_four_vs_normal) }
    private val strVsMaster by lazy { context.getString(R.string.connect_four_vs_master) }
    private val str2p by lazy { context.getString(R.string.connect_four_2p) }
    private val strYourTurn by lazy { context.getString(R.string.connect_four_your_turn) }
    private val strP1Turn by lazy { context.getString(R.string.connect_four_p1_turn) }
    private val strCpuThinking by lazy { context.getString(R.string.connect_four_cpu_thinking) }
    private val strP2Turn by lazy { context.getString(R.string.connect_four_p2_turn) }
    private val strVictory by lazy { context.getString(R.string.connect_four_victory) }
    private val strDefeat by lazy { context.getString(R.string.connect_four_defeat) }
    private val strP2Wins by lazy { context.getString(R.string.connect_four_p2_wins) }
    private val strDraw by lazy { context.getString(R.string.connect_four_draw) }
    private val strDrawDesc by lazy { context.getString(R.string.connect_four_draw_desc) }
    private val strCpuWinDesc by lazy { context.getString(R.string.connect_four_cpu_win_desc) }
    private val strPressEnterToPlay by lazy { context.getString(R.string.press_enter_to_play) }

    private var gameOver = false
    private var winner = EMPTY // EMPTY if draw
    private val winningCells = mutableListOf<Pair<Int, Int>>()

    private var score = 0
    private var bestScore = 0
    private var winStreak = 0
    private var moveCount = 0
    private var lastPtsEarned = 0

    // Dropping animation state
    private var isDropping = false
    private var dropCol = -1
    private var targetRow = -1
    private var currentDropY = 0f
    private var dropSpeed = 0f
    private var dropPlayer = EMPTY

    // Celebration
    private val celebrationManager = CelebrationManager()
    private var isEndCelebration = false
    private var pulseFrame = 0

    private val gameHandler = Handler(Looper.getMainLooper())
    private val cpuMoveRunnable = Runnable { executeCpuMove() }

    private val loopRunnable = object : Runnable {
        override fun run() {
            updateGame()
            invalidate()
            if (shouldAnimate()) {
                gameHandler.postDelayed(this, 16)
            }
        }
    }

    private fun shouldAnimate(): Boolean =
        isDropping || winningCells.isNotEmpty() || (isEndCelebration && celebrationManager.isActive())

    private fun ensureLoopRunning() {
        if (shouldAnimate()) {
            gameHandler.removeCallbacks(loopRunnable)
            gameHandler.post(loopRunnable)
        }
    }

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        loadSettings()
        resetGame()
    }

    private fun loadSettings() {
        val prefs = context.getSharedPreferences("connect_four_settings", Context.MODE_PRIVATE)
        isVsAi = (prefs.getInt(ConnectFourOptionsDialog.KEY_MODE, 0) == 0)
        aiDifficulty = prefs.getInt(ConnectFourOptionsDialog.KEY_DIFFICULTY, 1).coerceIn(0, 2)
        themeIndex = prefs.getInt(ConnectFourOptionsDialog.KEY_THEME, 0).coerceIn(0, 2)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        gameHandler.removeCallbacksAndMessages(null)
        celebrationManager.clear()
    }

    override fun startGame() {
        requestFocus()
        ensureLoopRunning()
        invalidate()
    }

    override fun pause() {
        gameHandler.removeCallbacks(loopRunnable)
        gameHandler.removeCallbacks(cpuMoveRunnable)
    }

    override fun resume() {
        requestFocus()
        loadSettings()
        ensureLoopRunning()
        if (!gameOver && isVsAi && !isPlayerTurn && !isDropping) {
            gameHandler.removeCallbacks(cpuMoveRunnable)
            gameHandler.postDelayed(cpuMoveRunnable, 400)
        }
        invalidate()
    }

    override fun toggleSound(): Boolean = SoundManager.toggleSound()

    override fun resetGame() {
        loadSettings()
        gameHandler.removeCallbacks(cpuMoveRunnable)
        gameHandler.removeCallbacks(loopRunnable)
        celebrationManager.clear()

        for (r in 0 until ROWS) {
            for (c in 0 until COLS) {
                board[r][c] = EMPTY
            }
        }

        selectedCol = 3
        currentPlayer = PLAYER_1
        isPlayerTurn = true
        gameOver = false
        winner = EMPTY
        winningCells.clear()
        isDropping = false
        isEndCelebration = false
        moveCount = 0
        lastPtsEarned = 0
        bestScore = ScoreManager.getHighScore(context, gameKey, aiDifficulty)
        if (winStreak == 0) {
            score = 0
        }

        invalidate()
    }

    private fun updateGame() {
        pulseFrame++

        if (isDropping) {
            val boardT = height * 0.21f
            val boardH = height * 0.72f
            val innerPadY = boardH * 0.03f
            val cellH = (boardH - innerPadY * 2f) / ROWS
            val targetY = boardT + innerPadY + targetRow * cellH + cellH / 2f

            dropSpeed += 3.2f
            currentDropY += dropSpeed

            if (currentDropY >= targetY) {
                currentDropY = targetY
                board[targetRow][dropCol] = dropPlayer
                isDropping = false
                HapticManager.vibrateClick(context)
                SoundManager.playClick()

                // Check outcome
                if (checkWin(targetRow, dropCol, dropPlayer)) {
                    handleVictory(dropPlayer)
                } else if (isBoardFull()) {
                    handleDraw()
                } else {
                    // Next turn
                    currentPlayer = if (currentPlayer == PLAYER_1) PLAYER_2 else PLAYER_1
                    if (isVsAi) {
                        isPlayerTurn = (currentPlayer == PLAYER_1)
                        if (!isPlayerTurn) {
                            gameHandler.postDelayed(cpuMoveRunnable, 500)
                        }
                    } else {
                        isPlayerTurn = true
                    }
                }
            }
        }

        if (isEndCelebration) {
            if (celebrationManager.isActive()) {
                celebrationManager.update()
            } else {
                isEndCelebration = false
            }
        }
    }

    private fun handleVictory(p: Int) {
        gameOver = true
        winner = p
        isDropping = false

        if (p == PLAYER_1 || !isVsAi) {
            winStreak++
            val ptsEarned = 100 + (max(0, 42 - moveCount) * 10) + (aiDifficulty * 50)
            lastPtsEarned = ptsEarned
            score += ptsEarned
            val best = bestScore
            if (ScoreManager.updateHighScore(context, gameKey, score, aiDifficulty)) {
                bestScore = score
            }
            SoundManager.playSuccess()
            HapticManager.vibrateSuccess(context)
            isEndCelebration = true
            val w = width.toFloat()
            val h = height.toFloat()
            celebrationManager.startOutcome(w, h, isWin = true, isNewHigh = score > best, score = score, highScore = best)
            ensureLoopRunning()
            onGameOver?.invoke(score)
        } else {
            winStreak = 0
            lastPtsEarned = 0
            SoundManager.playError()
            HapticManager.vibrateExplosion(context)
            ensureLoopRunning()
            onGameOver?.invoke(score)
        }
    }

    private fun handleDraw() {
        gameOver = true
        winner = EMPTY
        isDropping = false
        SoundManager.playClick()
        onGameOver?.invoke(score)
    }

    private fun isBoardFull(): Boolean {
        for (c in 0 until COLS) {
            if (board[0][c] == EMPTY) return false
        }
        return true
    }

    private fun checkWin(r: Int, c: Int, player: Int): Boolean {
        val directions = arrayOf(
            Pair(0, 1),  // Horizontal
            Pair(1, 0),  // Vertical
            Pair(1, 1),  // Diagonal Down-Right
            Pair(1, -1)  // Diagonal Down-Left
        )

        for (dir in directions) {
            val line = mutableListOf<Pair<Int, Int>>()
            line.add(Pair(r, c))

            // Forward
            var step = 1
            while (true) {
                val nr = r + dir.first * step
                val nc = c + dir.second * step
                if (nr in 0 until ROWS && nc in 0 until COLS && board[nr][nc] == player) {
                    line.add(Pair(nr, nc))
                    step++
                } else break
            }

            // Backward
            step = 1
            while (true) {
                val nr = r - dir.first * step
                val nc = c - dir.second * step
                if (nr in 0 until ROWS && nc in 0 until COLS && board[nr][nc] == player) {
                    line.add(Pair(nr, nc))
                    step++
                } else break
            }

            if (line.size >= 4) {
                winningCells.clear()
                winningCells.addAll(line)
                return true
            }
        }
        return false
    }

    private fun dropDisc(col: Int): Boolean {
        if (isDropping || gameOver || col !in 0 until COLS) return false
        if (board[0][col] != EMPTY) return false // Column is full

        // Find lowest open row
        var targetR = ROWS - 1
        while (targetR >= 0 && board[targetR][col] != EMPTY) {
            targetR--
        }
        if (targetR < 0) return false

        moveCount++
        dropCol = col
        targetRow = targetR
        dropPlayer = currentPlayer
        val startY = height * 0.18f
        currentDropY = startY - 40f
        dropSpeed = 2f
        isDropping = true

        SoundManager.playClick()
        HapticManager.vibrateClick(context)
        ensureLoopRunning()
        return true
    }

    private fun executeCpuMove() {
        if (gameOver || isDropping || !isVsAi || isPlayerTurn) return

        val chosenCol = when (aiDifficulty) {
            0 -> getEasyAiMove()
            1 -> getMediumAiMove()
            else -> getMasterAiMove()
        }

        if (chosenCol in 0 until COLS) {
            dropDisc(chosenCol)
        }
    }

    private fun getEasyAiMove(): Int {
        val validCols = (0 until COLS).filter { board[0][it] == EMPTY }
        if (validCols.isEmpty()) return -1

        // Check if CPU can win in 1 move
        for (c in validCols) {
            val r = getLowestRow(c)
            if (r >= 0 && checkHypotheticalWin(r, c, PLAYER_2)) return c
        }
        // 50% chance to block player win
        if (Random.nextBoolean()) {
            for (c in validCols) {
                val r = getLowestRow(c)
                if (r >= 0 && checkHypotheticalWin(r, c, PLAYER_1)) return c
            }
        }
        return validCols.random()
    }

    private fun getMediumAiMove(): Int {
        val validCols = (0 until COLS).filter { board[0][it] == EMPTY }
        if (validCols.isEmpty()) return -1

        // 1. Take immediate win
        for (c in validCols) {
            val r = getLowestRow(c)
            if (r >= 0 && checkHypotheticalWin(r, c, PLAYER_2)) return c
        }
        // 2. Block immediate player win
        for (c in validCols) {
            val r = getLowestRow(c)
            if (r >= 0 && checkHypotheticalWin(r, c, PLAYER_1)) return c
        }
        // 3. Prefer center columns: 3, 2, 4, 1, 5, 0, 6
        val preferenceOrder = listOf(3, 2, 4, 1, 5, 0, 6)
        for (c in preferenceOrder) {
            if (c in validCols) {
                // Avoid placing where opponent gets an immediate win on top
                val r = getLowestRow(c)
                if (r > 0 && checkHypotheticalWin(r - 1, c, PLAYER_1)) {
                    continue
                }
                return c
            }
        }
        return validCols.random()
    }

    private fun getMasterAiMove(): Int {
        val validCols = (0 until COLS).filter { board[0][it] == EMPTY }
        if (validCols.isEmpty()) return -1

        var bestScore = Int.MIN_VALUE
        var bestCol = validCols.first()

        val order = listOf(3, 2, 4, 1, 5, 0, 6).filter { it in validCols }
        for (c in order) {
            val r = getLowestRow(c)
            if (r < 0) continue

            board[r][c] = PLAYER_2
            val moveScore = minimax(depth = 4, alpha = Int.MIN_VALUE, beta = Int.MAX_VALUE, isMaximizing = false)
            board[r][c] = EMPTY

            if (moveScore > bestScore) {
                bestScore = moveScore
                bestCol = c
            }
        }
        return bestCol
    }

    private fun minimax(depth: Int, alpha: Int, beta: Int, isMaximizing: Boolean): Int {
        if (depth == 0 || isBoardFull()) {
            return evaluateBoard()
        }

        var curAlpha = alpha
        var curBeta = beta

        if (isMaximizing) {
            var maxEval = Int.MIN_VALUE
            for (c in PREF_ORDER) {
                if (board[0][c] != EMPTY) continue
                val r = getLowestRow(c)
                if (checkHypotheticalWin(r, c, PLAYER_2)) return 10000 + depth
                board[r][c] = PLAYER_2
                val eval = minimax(depth - 1, curAlpha, curBeta, false)
                board[r][c] = EMPTY
                maxEval = max(maxEval, eval)
                curAlpha = max(curAlpha, eval)
                if (curBeta <= curAlpha) break
            }
            return maxEval
        } else {
            var minEval = Int.MAX_VALUE
            for (c in PREF_ORDER) {
                if (board[0][c] != EMPTY) continue
                val r = getLowestRow(c)
                if (checkHypotheticalWin(r, c, PLAYER_1)) return -10000 - depth
                board[r][c] = PLAYER_1
                val eval = minimax(depth - 1, curAlpha, curBeta, true)
                board[r][c] = EMPTY
                minEval = min(minEval, eval)
                curBeta = min(curBeta, eval)
                if (curBeta <= curAlpha) break
            }
            return minEval
        }
    }

    private fun evaluateBoard(): Int {
        var score = 0
        // Center column control bonus
        for (r in 0 until ROWS) {
            if (board[r][3] == PLAYER_2) score += 6
            else if (board[r][3] == PLAYER_1) score -= 6
        }
        return score
    }

    private fun getLowestRow(c: Int): Int {
        for (r in ROWS - 1 downTo 0) {
            if (board[r][c] == EMPTY) return r
        }
        return -1
    }

    private fun checkHypotheticalWin(r: Int, c: Int, player: Int): Boolean {
        board[r][c] = player
        val won = checkWinInternal(r, c, player)
        board[r][c] = EMPTY
        return won
    }

    private fun checkWinInternal(r: Int, c: Int, player: Int): Boolean {
        for (d in 0 until 4) {
            val dr = DIR_R[d]
            val dc = DIR_C[d]
            var count = 1
            var step = 1
            while (true) {
                val nr = r + dr * step
                val nc = c + dc * step
                if (nr in 0 until ROWS && nc in 0 until COLS && board[nr][nc] == player) {
                    count++
                    step++
                } else break
            }
            step = 1
            while (true) {
                val nr = r - dr * step
                val nc = c - dc * step
                if (nr in 0 until ROWS && nc in 0 until COLS && board[nr][nc] == player) {
                    count++
                    step++
                } else break
            }
            if (count >= 4) return true
        }
        return false
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val isInitialPress = event == null || event.repeatCount == 0
        if (gameOver) {
            if (isInitialPress && (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER || keyCode == KeyEvent.KEYCODE_SPACE || keyCode == KeyEvent.KEYCODE_BUTTON_A)) {
                resetGame()
                return true
            }
            return super.onKeyDown(keyCode, event)
        }

        val isGameplayKey = keyCode == KeyEvent.KEYCODE_DPAD_LEFT ||
            keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ||
            keyCode == KeyEvent.KEYCODE_DPAD_DOWN ||
            keyCode == KeyEvent.KEYCODE_A ||
            keyCode == KeyEvent.KEYCODE_D ||
            keyCode == KeyEvent.KEYCODE_S ||
            keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
            keyCode == KeyEvent.KEYCODE_ENTER ||
            keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
            keyCode == KeyEvent.KEYCODE_SPACE ||
            keyCode == KeyEvent.KEYCODE_BUTTON_A
        if (isDropping || (!isPlayerTurn && isVsAi)) {
            return if (isGameplayKey) true else super.onKeyDown(keyCode, event)
        }

        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_A -> {
                if (selectedCol > 0) {
                    selectedCol--
                    SoundManager.playClick()
                    HapticManager.vibrateClick(context)
                    invalidate()
                }
                return true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_D -> {
                if (selectedCol < COLS - 1) {
                    selectedCol++
                    SoundManager.playClick()
                    HapticManager.vibrateClick(context)
                    invalidate()
                }
                return true
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_BUTTON_A -> {
                if (isInitialPress) dropDisc(selectedCol)
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_DOWN || event.action == MotionEvent.ACTION_MOVE) {
            if (event.action == MotionEvent.ACTION_DOWN) performClick()
            if (gameOver) {
                if (event.action == MotionEvent.ACTION_DOWN) resetGame()
                return true
            }
            if (isDropping || (!isPlayerTurn && isVsAi)) {
                return true
            }
            val boardH = height * 0.72f
            val boardW = min(width * 0.74f, boardH * (COLS.toFloat() / ROWS.toFloat()) * 1.06f)
            val boardL = (width - boardW) / 2f
            val innerPadX = boardW * 0.025f
            val cellW = (boardW - innerPadX * 2f) / COLS
            val touchedCol = ((event.x - (boardL + innerPadX)) / cellW).toInt().coerceIn(0, COLS - 1)
            selectedCol = touchedCol

            if (event.action == MotionEvent.ACTION_DOWN) {
                dropDisc(touchedCol)
            }
            invalidate()
            return true
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0 || h <= 0) return

        // 1. Background
        paint.color = COLOR_BG
        paint.style = Paint.Style.FILL
        canvas.drawRect(0f, 0f, w, h, paint)

        // Theme colors
        val safeTheme = themeIndex.coerceIn(0, 2)
        val p1Color = THEME_P1[safeTheme]
        val p2Color = THEME_P2[safeTheme]
        val boardColor = THEME_BOARD[safeTheme]

        // 2. Top Status Bar (Score, Turn, Streaks)
        drawHeader(canvas, w, h, p1Color, p2Color)

        // 3. Board Calculations (square-ish classic Connect Four proportions with generous frame margin)
        val boardH = h * 0.72f
        val boardW = min(w * 0.74f, boardH * (COLS.toFloat() / ROWS.toFloat()) * 1.06f)
        val boardL = (w - boardW) / 2f
        val boardT = h * 0.21f
        val innerPadX = boardW * 0.025f
        val innerPadY = boardH * 0.03f
        val cellW = (boardW - innerPadX * 2f) / COLS
        val cellH = (boardH - innerPadY * 2f) / ROWS
        val discRadius = min(cellW, cellH) * 0.40f

        // 4. Drop Selector Indicator above top row
        if (!gameOver && (!isVsAi || isPlayerTurn)) {
            val indicatorX = boardL + innerPadX + selectedCol * cellW + cellW / 2f
            val indicatorY = boardT - 24f
            val bob = (kotlin.math.sin(pulseFrame * 0.15) * 4f).toFloat()

            // Disc Preview with subtle glow
            paint.style = Paint.Style.FILL
            paint.color = if (currentPlayer == PLAYER_1) p1Color else p2Color
            paint.alpha = 70
            canvas.drawCircle(indicatorX, indicatorY - 26f + bob, discRadius * 0.92f, paint)
            paint.alpha = 245
            canvas.drawCircle(indicatorX, indicatorY - 26f + bob, discRadius * 0.72f, paint)
            paint.color = Color.WHITE
            paint.alpha = 110
            canvas.drawCircle(indicatorX - discRadius * 0.2f, indicatorY - 26f - discRadius * 0.2f + bob, discRadius * 0.2f, paint)

            // Pointer Arrow
            paint.color = Color.WHITE
            paint.alpha = 255
            arrowPath.reset()
            arrowPath.moveTo(indicatorX, indicatorY + 14f)
            arrowPath.lineTo(indicatorX - 15f, indicatorY)
            arrowPath.lineTo(indicatorX + 15f, indicatorY)
            arrowPath.close()
            canvas.drawPath(arrowPath, paint)
        }

        // 5. Solid Classic Board Shell (filled royal-blue / themed plate + outer rim & subtle stand feet)
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(120, 0, 0, 0)
        tempRect.set(boardL + 8f, boardT + 10f, boardL + boardW + 8f, boardT + boardH + 10f)
        canvas.drawRoundRect(tempRect, 30f, 30f, paint)

        paint.color = boardColor
        tempRect.set(boardL, boardT, boardL + boardW, boardT + boardH)
        canvas.drawRoundRect(tempRect, 28f, 28f, paint)

        // Subtle vertical focus glow on selected column
        if (!gameOver && (!isVsAi || isPlayerTurn)) {
            val selL = boardL + innerPadX + selectedCol * cellW + 4f
            val selR = selL + cellW - 8f
            paint.color = Color.argb(38, 255, 255, 255)
            tempRect.set(selL, boardT + 8f, selR, boardT + boardH - 8f)
            canvas.drawRoundRect(tempRect, 16f, 16f, paint)
        }

        // Crisp highlight outer frame around board
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 5f
        paint.color = Color.argb(110, 255, 255, 255)
        tempRect.set(boardL + 2f, boardT + 2f, boardL + boardW - 2f, boardT + boardH - 2f)
        canvas.drawRoundRect(tempRect, 28f, 28f, paint)
        paint.style = Paint.Style.FILL

        // 6. Draw 42 Recessed Circular Slots & Placed Discs
        for (r in 0 until ROWS) {
            for (c in 0 until COLS) {
                val cx = boardL + innerPadX + c * cellW + cellW / 2f
                val cy = boardT + innerPadY + r * cellH + cellH / 2f
                val cellVal = board[r][c]

                // Recessed dark slot cutout
                paint.style = Paint.Style.FILL
                paint.color = COLOR_BG
                paint.alpha = 255
                canvas.drawCircle(cx, cy, discRadius * 1.04f, paint)

                // Draw disc if present
                if (cellVal != EMPTY) {
                    val color = if (cellVal == PLAYER_1) p1Color else p2Color
                    paint.color = color
                    paint.alpha = 255
                    canvas.drawCircle(cx, cy, discRadius, paint)

                    // Disc 3D Bevel Edge
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = discRadius * 0.16f
                    paint.color = Color.BLACK
                    paint.alpha = 65
                    canvas.drawCircle(cx, cy, discRadius * 0.80f, paint)
                    paint.style = Paint.Style.FILL

                    // Highlight reflection
                    paint.color = Color.WHITE
                    paint.alpha = 120
                    canvas.drawCircle(cx - discRadius * 0.28f, cy - discRadius * 0.28f, discRadius * 0.24f, paint)
                }

                // Crisp circular rim around every board hole
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 4f
                paint.color = Color.argb(115, 0, 0, 0)
                canvas.drawCircle(cx, cy, discRadius * 1.04f, paint)
                paint.style = Paint.Style.FILL
                paint.alpha = 255
            }
        }

        // 6b. Dropping Disc Animation (rendered cleanly inside column)
        if (isDropping) {
            val dropX = boardL + innerPadX + dropCol * cellW + cellW / 2f
            paint.color = if (dropPlayer == PLAYER_1) p1Color else p2Color
            paint.alpha = 255
            canvas.drawCircle(dropX, currentDropY, discRadius, paint)
            paint.color = Color.WHITE
            paint.alpha = 120
            canvas.drawCircle(dropX - discRadius * 0.28f, currentDropY - discRadius * 0.28f, discRadius * 0.24f, paint)
            paint.alpha = 255
        }

        // 7. Winning Line Animation & Halos
        if (winningCells.isNotEmpty()) {
            val pulseAlpha = (180 + (kotlin.math.sin(pulseFrame * 0.2) * 75)).toInt().coerceIn(0, 255)
            for (cell in winningCells) {
                val cx = boardL + innerPadX + cell.second * cellW + cellW / 2f
                val cy = boardT + innerPadY + cell.first * cellH + cellH / 2f

                // Outer Halo
                paint.color = Color.WHITE
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 8f
                paint.alpha = pulseAlpha
                canvas.drawCircle(cx, cy, discRadius + 6f, paint)

                // Gold Star
                paint.style = Paint.Style.FILL
                paint.color = COLOR_GOLD
                paint.alpha = pulseAlpha
                canvas.drawCircle(cx, cy, discRadius * 0.35f, paint)
            }
            paint.alpha = 255
            paint.style = Paint.Style.FILL
        }

        // 8. Celebration Confetti
        if (isEndCelebration) {
            celebrationManager.draw(canvas)
        }

        // 9. Game Over Banner Overlay
        if (gameOver) {
            drawGameOverOverlay(canvas, w, h, p1Color, p2Color)
        }
    }

    private fun drawHeader(canvas: Canvas, w: Float, h: Float, p1Color: Int, p2Color: Int) {
        val scale = (h / 720f).coerceIn(0.85f, 1.65f)
        val hudTop = max(48f, h * 0.055f)
        val hudSub = hudTop + 26f * scale
        val leftX = max(44f, w * 0.045f)
        val rightX = min(w - 44f, w * 0.955f)

        paint.textAlign = Paint.Align.LEFT
        paint.textSize = 21f * scale
        paint.color = Color.WHITE
        paint.isFakeBoldText = true

        // Mode & Streak
        val modeTitle = if (isVsAi) {
            when (aiDifficulty) {
                0 -> strVsEasy
                1 -> strVsNormal
                else -> strVsMaster
            }
        } else str2p
        canvas.drawText(modeTitle, leftX, hudTop, paint)

        paint.textSize = 15f * scale
        paint.color = COLOR_GOLD
        canvas.drawText(context.getString(R.string.hud_streak_format, winStreak), leftX, hudSub, paint)

        // Center Turn Indicator Banner
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 25f * scale
        if (!gameOver) {
            if (currentPlayer == PLAYER_1) {
                paint.color = p1Color
                val label = if (isVsAi) strYourTurn else strP1Turn
                canvas.drawText(label, w * 0.5f, hudTop + 8f * scale, paint)
            } else {
                paint.color = p2Color
                val label = if (isVsAi) strCpuThinking else strP2Turn
                canvas.drawText(label, w * 0.5f, hudTop + 8f * scale, paint)
            }
        }

        // Right Score & Best
        paint.textAlign = Paint.Align.RIGHT
        paint.textSize = 21f * scale
        paint.color = Color.WHITE
        canvas.drawText(context.getString(R.string.hud_score_format, score), rightX, hudTop, paint)

        paint.textSize = 15f * scale
        paint.color = COLOR_CYAN
        canvas.drawText(context.getString(R.string.hud_best_format, bestScore), rightX, hudSub, paint)
    }

    private fun drawGameOverOverlay(canvas: Canvas, w: Float, h: Float, p1Color: Int, p2Color: Int) {
        val scale = (h / 720f).coerceIn(0.85f, 1.65f)
        paint.color = COLOR_SCRIM
        canvas.drawRect(0f, 0f, w, h, paint)

        val cardW = w * 0.58f
        val cardH = h * 0.52f
        val cardL = (w - cardW) / 2f
        val cardT = (h - cardH) / 2f
        tempRect.set(cardL, cardT, cardL + cardW, cardT + cardH)

        paint.color = COLOR_CARD_BG
        canvas.drawRoundRect(tempRect, 28f, 28f, paint)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 4f
        paint.color = when (winner) {
            PLAYER_1 -> p1Color
            PLAYER_2 -> p2Color
            else -> Color.LTGRAY
        }
        canvas.drawRoundRect(tempRect, 28f, 28f, paint)
        paint.style = Paint.Style.FILL

        paint.textAlign = Paint.Align.CENTER
        paint.isFakeBoldText = true

        val titleText: String
        val titleColor: Int
        when {
            winner == PLAYER_1 -> { titleText = strVictory; titleColor = p1Color }
            winner == PLAYER_2 && isVsAi -> { titleText = strDefeat; titleColor = p2Color }
            winner == PLAYER_2 -> { titleText = strP2Wins; titleColor = p2Color }
            else -> { titleText = strDraw; titleColor = Color.WHITE }
        }

        paint.textSize = 38f * scale
        paint.color = titleColor
        canvas.drawText(titleText, w / 2f, cardT + 72f * scale, paint)

        paint.textSize = 21f * scale
        paint.color = Color.WHITE
        val subText = if (winner == PLAYER_1 || (!isVsAi && winner != EMPTY)) {
            context.getString(R.string.connect_four_win_moves, moveCount)
        } else if (winner == EMPTY) {
            strDrawDesc
        } else {
            strCpuWinDesc
        }
        canvas.drawText(subText, w / 2f, cardT + 125f * scale, paint)

        if (winner == PLAYER_1) {
            paint.color = COLOR_GOLD
            paint.textSize = 19f * scale
            val displayedPts = if (lastPtsEarned > 0) lastPtsEarned else 100 + (aiDifficulty * 50)
            canvas.drawText(context.getString(R.string.connect_four_victory_points, displayedPts), w / 2f, cardT + 170f * scale, paint)
        }

        val btnW = (300f * scale).coerceAtMost(cardW * 0.72f)
        val btnH = (48f * scale).coerceIn(50f, 72f)
        val btnL = (w - btnW) / 2f
        val btnT = cardT + cardH - btnH - 28f * scale
        tempRect.set(btnL, btnT, btnL + btnW, btnT + btnH)

        paint.color = COLOR_PLAY_BTN
        canvas.drawRoundRect(tempRect, 28f, 28f, paint)

        paint.color = Color.BLACK
        paint.textSize = 20f * scale
        val fm = paint.fontMetrics
        canvas.drawText(strPressEnterToPlay, w / 2f, btnT + btnH / 2f - (fm.ascent + fm.descent) / 2f, paint)
    }
}
