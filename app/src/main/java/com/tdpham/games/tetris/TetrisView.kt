package com.tdpham.games.tetris

import android.content.Context
import android.graphics.*
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.KeyEvent
import android.view.View
import com.tdpham.games.R
import com.tdpham.games.common.GamePalette
import com.tdpham.games.common.GameView
import com.tdpham.games.common.GameEnvironment
import com.tdpham.games.common.ScoreManager
import com.tdpham.games.common.SoundManager
import com.tdpham.games.common.CelebrationManager
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

class TetrisView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr), GameView {

    override var gameKey: String = "tetris"
    override var onGameOver: ((Int) -> Unit)? = null

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rows = 20
    private val cols = 10
    private val board = Array(rows) { IntArray(cols) }
    private var current = spawnPieceData()
    private var next = spawnPieceData()
    private var score = 0
    private var best = 0
    private var startLevel = 1
    private val PREFS_NAME = "tetris_settings"
    private val KEY_START_LEVEL = "start_level"
    private var hintShowFrames = 0
    private var paused = true
    private var gameOver = false
    private var currentVictoryWord = ""
    private var flashFrames = 0
    private val linesClearing = mutableListOf<Int>()
    private var lineClearAnimationTimer = 0
    private val particles = mutableListOf<GameEnvironment.Particle>()
    private val celebrationManager = CelebrationManager()
    private val screenShake = com.tdpham.games.common.ScreenShake()
    private val boldTypeface: Typeface = Typeface.create(Typeface.DEFAULT_BOLD, Typeface.BOLD)
    private val strLevel by lazy { context.getString(R.string.level_label) }
    private val strScore by lazy { context.getString(R.string.score_label) }
    private val strBest by lazy { context.getString(R.string.best_label) }
    private val strMenuOptions by lazy { context.getString(R.string.trex_press_menu_options) }
    private val strNext by lazy { context.getString(R.string.next_label) }
    private val strGameOver by lazy { context.getString(R.string.game_over) }
    private val strRestartHint by lazy { context.getString(R.string.restart_hint) }
    private val strGameTetris by lazy { context.getString(R.string.game_tetris) }
    private val strPaused by lazy { context.getString(R.string.paused) }
    private val strResumeHint by lazy { context.getString(R.string.resume_hint) }

    private val handler = Handler(Looper.getMainLooper())
    private val animHandler = Handler(Looper.getMainLooper())
    private val animRunnable = object : Runnable {
        override fun run() {
            var keepRunning = false
            if (celebrationManager.isActive()) {
                celebrationManager.update()
                keepRunning = true
            }
            if (!paused && !gameOver && hintShowFrames > 0) {
                hintShowFrames--
                keepRunning = true
            }
            if (particles.isNotEmpty()) {
                val iterator = particles.iterator()
                while (iterator.hasNext()) {
                    val p = iterator.next()
                    p.y += (p.speed * 0.5f)
                    p.x += p.vx
                    p.speed *= 0.92f
                    if (p.speed < 0.05f) iterator.remove()
                }
                if (particles.isNotEmpty()) keepRunning = true
            }
            if (!paused && !gameOver && linesClearing.isNotEmpty()) {
                lineClearAnimationTimer--
                if (lineClearAnimationTimer <= 0) {
                    finalizeLineClear()
                }
                if (linesClearing.isNotEmpty() || particles.isNotEmpty() || celebrationManager.isActive()) {
                    keepRunning = true
                }
            }
            invalidate()
            if (keepRunning) {
                animHandler.postDelayed(this, 33)
            }
        }
    }

    private fun ensureAnimRunning() {
        if (celebrationManager.isActive() || particles.isNotEmpty() ||
            (!paused && !gameOver && (linesClearing.isNotEmpty() || hintShowFrames > 0))
        ) {
            animHandler.removeCallbacks(animRunnable)
            animHandler.post(animRunnable)
        }
    }

    private val tick = object : Runnable {
        override fun run() {
            if (!paused && !gameOver && linesClearing.isEmpty()) {
                if (!tryMove(current.r + 1, current.c, current.rot)) {
                    lockPiece()
                }
                if (flashFrames > 0) flashFrames--
                invalidate()
                if (!paused && !gameOver && linesClearing.isEmpty()) {
                    val currentLevel = (startLevel + (score / 1000)).coerceAtMost(15)
                    val delay = (450 - (currentLevel - 1) * 30).coerceAtLeast(80).toLong()
                    handler.postDelayed(this, delay)
                }
            }
        }
    }

    private var bgType = GameEnvironment.BackgroundType.GRADIENT
    private var isNight = false

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        resetGame()
    }

    override fun startGame() {
        if (gameOver) return
        requestFocus()
        paused = false
        handler.removeCallbacks(tick)
        if (linesClearing.isEmpty()) {
            handler.post(tick)
        }
        ensureAnimRunning()
        invalidate()
    }

    override fun pause() {
        paused = true
        handler.removeCallbacks(tick)
        animHandler.removeCallbacks(animRunnable)
        invalidate()
    }

    override fun resume() {
        requestFocus()
        if (gameOver) {
            ensureAnimRunning()
            return
        }
        if (paused) {
            paused = false
            handler.removeCallbacks(tick)
            if (linesClearing.isEmpty()) {
                handler.post(tick)
            }
            ensureAnimRunning()
            invalidate()
        }
    }

    override fun toggleSound(): Boolean = SoundManager.toggleSound()

    override fun resetGame() {
        handler.removeCallbacks(tick)
        animHandler.removeCallbacks(animRunnable)
        // Load start level from settings
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        startLevel = prefs.getInt(KEY_START_LEVEL, 1).coerceIn(1, 10)

        for (r in 0 until rows) {
            for (c in 0 until cols) board[r][c] = 0
        }
        score = 0
        currentVictoryWord = ""
        celebrationManager.clear()
        best = ScoreManager.getHighScore(context, gameKey, startLevel)
        current = spawnPieceData()
        next = spawnPieceData()
        gameOver = false
        paused = true
        flashFrames = 0
        linesClearing.clear()
        lineClearAnimationTimer = 0
        particles.clear()
        
        hintShowFrames = 100
        bgType = when (Random.nextInt(3)) {
            0 -> GameEnvironment.BackgroundType.GRADIENT
            1 -> GameEnvironment.BackgroundType.GRID
            else -> GameEnvironment.BackgroundType.STRIPES
        }
        isNight = Random.nextBoolean()
        invalidate()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        handler.removeCallbacksAndMessages(null)
        animHandler.removeCallbacksAndMessages(null)
    }

    override val supportsRevive: Boolean get() = true
    override val canRevive: Boolean get() = gameOver

    override fun reviveGame(): Boolean {
        if (!gameOver) return false
        gameOver = false
        currentVictoryWord = ""
        flashFrames = 0
        // Clear top 8 rows to give plenty of room to recover
        for (r in 0 until 8) {
            for (c in 0 until cols) {
                board[r][c] = 0
            }
        }
        current = spawnPieceData()
        next = spawnPieceData()
        linesClearing.clear()
        lineClearAnimationTimer = 0
        celebrationManager.clear()
        animHandler.removeCallbacks(animRunnable)
        paused = false
        handler.removeCallbacks(tick)
        handler.post(tick)
        SoundManager.playSuccess()
        invalidate()
        return true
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
                startGame()
                return true
            }
            return super.onKeyDown(keyCode, event)
        }
        if (paused) {
            if (isInitialPress && (keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                keyCode == KeyEvent.KEYCODE_ENTER ||
                keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
                keyCode == KeyEvent.KEYCODE_SPACE ||
                keyCode == KeyEvent.KEYCODE_BUTTON_A)
            ) {
                startGame()
                return true
            }
            if (isInitialPress && (keyCode == KeyEvent.KEYCODE_MENU || keyCode == KeyEvent.KEYCODE_TAB || keyCode == KeyEvent.KEYCODE_O)) {
                showOptions()
                return true
            }
            return super.onKeyDown(keyCode, event)
        }

        if (linesClearing.isNotEmpty()) {
            return when (keyCode) {
                KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_TAB, KeyEvent.KEYCODE_O -> {
                    if (isInitialPress) showOptions(); true
                }
                KeyEvent.KEYCODE_VOLUME_MUTE -> {
                    if (isInitialPress) toggleSound(); true
                }
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_UP,
                KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER,
                KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_BUTTON_A,
                KeyEvent.KEYCODE_BUTTON_B -> true
                else -> super.onKeyDown(keyCode, event)
            }
        }

        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_J -> tryMove(current.r, current.c - 1, current.rot, playSound = true)
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_D, KeyEvent.KEYCODE_L -> tryMove(current.r, current.c + 1, current.rot, playSound = true)
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_K -> fastMoveDown()
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_I, KeyEvent.KEYCODE_BUTTON_B -> if (isInitialPress) rotate()
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_BUTTON_A -> if (isInitialPress) hardDrop()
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
        TetrisOptionsDialog.show(context) {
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
            if (gameOver || paused) {
                if (gameOver) resetGame()
                startGame()
                return true
            }
            if (linesClearing.isNotEmpty()) return true

            val x = event.x
            val y = event.y
            
            // Mouse controls:
            // Top 1/4: Rotate
            // Left 1/4: Left
            // Right 1/4: Right
            // Bottom 1/4: Hard drop
            if (y < height * 0.25f) rotate()
            else if (y > height * 0.75f) hardDrop()
            else if (x < width * 0.5f) tryMove(current.r, current.c - 1, current.rot, playSound = true)
            else tryMove(current.r, current.c + 1, current.rot, playSound = true)
            
            invalidate()
            return true
        }
        return super.onTouchEvent(event)
    }

    private fun rotate() {
        val nextRot = (current.rot + 1) % 4
        if (tryMove(current.r, current.c, nextRot, playSound = true)) {
            // Rotated successfully
        } else {
            // Simple wall kick attempt
            if (tryMove(current.r, current.c - 1, nextRot, playSound = true)) return
            if (tryMove(current.r, current.c + 1, nextRot, playSound = true)) return
        }
    }

    private fun fastMoveDown() {
        if (tryMove(current.r + 1, current.c, current.rot)) {
            score += 1
        } else {
            lockPiece()
        }
    }

    private fun hardDrop() {
        var dropLines = 0
        while (tryMove(current.r + 1, current.c, current.rot)) {
            dropLines++
        }
        score += dropLines * 2
        lockPiece()
        SoundManager.playClick()
    }

    private fun tryMove(nr: Int, nc: Int, nrot: Int, playSound: Boolean = false): Boolean {
        if (isValid(nr, nc, nrot)) {
            current = Piece(nr, nc, nrot, current.shape)
            if (playSound) SoundManager.playClick()
            return true
        }
        return false
    }

    private fun isValid(nr: Int, nc: Int, nrot: Int): Boolean {
        for (cell in shapeCells(current.shape, nrot)) {
            val r = nr + cell.first
            val c = nc + cell.second
            if (r >= rows || c !in 0 until cols || (r >= 0 && board[r][c] != 0)) return false
        }
        return true
    }

    private fun lockPiece() {
        for (cell in shapeCells(current.shape, current.rot)) {
            val r = current.r + cell.first
            val c = current.c + cell.second
            if (r >= 0) board[r][c] = current.shape + 1
        }
        clearLines()
        if (linesClearing.isEmpty()) {
            spawnNextOrGameOver()
        }
    }

    private fun spawnNextOrGameOver() {
        current = next
        next = spawnPieceData()
        if (!isValid(current.r, current.c, current.rot)) {
            gameOver = true
            handler.removeCallbacks(tick)
            val oldBest = best
            val isNewHigh = ScoreManager.updateHighScore(context, gameKey, score, startLevel)
            if (isNewHigh) {
                best = score
                currentVictoryWord = celebrationManager.getRandomVictoryWord(context, gameKey)
            } else {
                currentVictoryWord = ""
            }
            celebrationManager.startOutcome(
                width = width.toFloat(),
                height = height.toFloat(),
                isNewHigh = isNewHigh,
                score = score,
                highScore = oldBest
            )
            ensureAnimRunning()
            SoundManager.playError()
            onGameOver?.invoke(score)
        }
    }

    private fun clearLines() {
        linesClearing.clear()
        for (r in rows - 1 downTo 0) {
            var full = true
            for (c in 0 until cols) {
                if (board[r][c] == 0) {
                    full = false
                    break
                }
            }
            if (full) {
                linesClearing.add(r)
            }
        }

        if (linesClearing.isNotEmpty()) {
            handler.removeCallbacks(tick)
            lineClearAnimationTimer = 10 // ~330ms at 30fps
            screenShake.trigger(10, 8f + linesClearing.size * 4f)
            SoundManager.playScore()
            ensureAnimRunning()
            invalidate()
        }
    }

    private fun finalizeLineClear() {
        if (linesClearing.isEmpty()) return
        
        score += when (linesClearing.size) {
            1 -> 100
            2 -> 300
            3 -> 500
            4 -> 800
            else -> 1000
        }

        // Standard Tetris line clear logic: process from bottom to top
        var r = rows - 1
        while (r >= 0) {
            var full = true
            for (c in 0 until cols) {
                if (board[r][c] == 0) {
                    full = false
                    break
                }
            }
            if (full) {
                for (rr in r downTo 1) {
                    for (cc in 0 until cols) board[rr][cc] = board[rr - 1][cc]
                }
                for (cc in 0 until cols) board[0][cc] = 0
            } else {
                r--
            }
        }

        // Spawn particles at the end of animation
        for (lineY in linesClearing) {
            for (c in 0 until cols) {
                if (particles.size >= 80) break
                repeat(2) {
                    if (particles.size >= 80) return@repeat
                    val angle = Random.nextDouble() * 2.0 * Math.PI
                    val speed = Random.nextFloat() * 0.4f + 0.1f
                    particles.add(GameEnvironment.Particle(
                        c.toFloat(), lineY.toFloat(), 
                        speed,
                        kotlin.math.cos(angle).toFloat() * speed,
                        Random.nextFloat() * 4f + 2f,
                        colorFor(Random.nextInt(7) + 1)
                    ))
                }
            }
        }

        linesClearing.clear()
        lineClearAnimationTimer = 0
        spawnNextOrGameOver()
        
        // Resume tick if not paused and not game over
        if (!paused && !gameOver) {
            handler.removeCallbacks(tick)
            handler.post(tick)
        }
        invalidate()
    }

    private fun spawnPieceData(): Piece {
        val shape = Random.nextInt(7)
        // Adjust start row if some cells are negative (none are in rot 0 with new def)
        return Piece(0, cols / 2, 0, shape)
    }

    private fun shapeCells(shape: Int, rot: Int): List<Pair<Int, Int>> {
        val shapes = SHAPE_TABLES
        if (shape !in shapes.indices) return emptyList()
        val rots = shapes[shape]
        return rots[rot and 3]
    }

    private val boardPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val overlayPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val blockPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        if (width <= 0 || height <= 0) return
        val saveCount = canvas.save()
        try {
        val needsInvalidate = screenShake.apply(canvas)

        val size = (height / (rows + 2)).coerceAtMost(width / (cols + 8)).toFloat()
        val offsetX = (width - cols * size) / 2f
        val offsetY = (height - rows * size) / 2f

        if (needsInvalidate) invalidate()

        // Draw background
        GameEnvironment.draw(canvas, bgType, isNight = isNight, paint = paint)

        // Draw particles
        paint.style = Paint.Style.FILL
        for (i in particles.indices) {
            val p = particles[i]
            paint.color = p.color
            paint.alpha = (p.speed * 400).toInt().coerceIn(0, 255)
            canvas.drawCircle(offsetX + p.x * size + size / 2, offsetY + p.y * size + size / 2, p.size, paint)
        }
        paint.alpha = 255

        // Draw board area
        boardPaint.color = Color.argb(150, 0, 0, 0)
        canvas.drawRect(offsetX, offsetY, offsetX + cols * size, offsetY + rows * size, boardPaint)

        // Draw Grid lines
        boardPaint.color = GamePalette.GRID_LINE
        boardPaint.strokeWidth = 1f
        for (i in 0..cols) canvas.drawLine(offsetX + i * size, offsetY, offsetX + i * size, offsetY + rows * size, boardPaint)
        for (i in 0..rows) canvas.drawLine(offsetX, offsetY + i * size, offsetX + cols * size, offsetY + i * size, boardPaint)

        // Draw flash effect
        if (flashFrames > 0) {
            boardPaint.color = Color.WHITE
            boardPaint.alpha = 100
            canvas.drawRect(offsetX, offsetY, offsetX + cols * size, offsetY + rows * size, boardPaint)
            boardPaint.alpha = 255
        }

        // Draw ghost piece (only when not clearing lines)
        if (!paused && !gameOver && linesClearing.isEmpty()) {
            var ghostR = current.r
            while (isValid(ghostR + 1, current.c, current.rot)) {
                ghostR++
            }
            for (cell in shapeCells(current.shape, current.rot)) {
                val drawR = ghostR + cell.first
                if (drawR >= 0) {
                    drawBlock(canvas, offsetX + (current.c + cell.second) * size, offsetY + drawR * size, size, colorFor(current.shape + 1), isGhost = true)
                }
            }
        }

        // Draw settled blocks
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                if (board[r][c] != 0) {
                    if (linesClearing.contains(r)) {
                        // Special animation for clearing lines
                        val alpha = (lineClearAnimationTimer * 25).coerceIn(0, 255)
                        drawBlock(canvas, offsetX + c * size, offsetY + r * size, size, Color.WHITE, alpha = alpha)
                    } else {
                        drawBlock(canvas, offsetX + c * size, offsetY + r * size, size, colorFor(board[r][c]))
                    }
                }
            }
        }

        // Draw current piece
        if (!paused && !gameOver && linesClearing.isEmpty()) {
            for (cell in shapeCells(current.shape, current.rot)) {
                val drawR = current.r + cell.first
                if (drawR >= 0) {
                    drawBlock(canvas, offsetX + (current.c + cell.second) * size, offsetY + drawR * size, size, colorFor(current.shape + 1))
                }
            }
        }

        // HUD (kept cleanly inside TV overscan safe area with framed NEXT preview box)
        textPaint.reset()
        textPaint.isAntiAlias = true
        textPaint.typeface = boldTypeface
        textPaint.color = GamePalette.TEXT_PRIMARY
        textPaint.style = Paint.Style.FILL
        textPaint.textSize = size * 0.72f
        textPaint.textAlign = Paint.Align.LEFT
        val hudX = Math.round(offsetX + cols * size + 40).toFloat()
        val hudY0 = Math.round(offsetY + size * 1.1f).toFloat()
        val hudY1 = Math.round(offsetY + size * 2.4f).toFloat()
        val hudY2 = Math.round(offsetY + size * 3.7f).toFloat()
        val hudY3 = Math.round(offsetY + size * 5.4f).toFloat()
        val currentLevel = (startLevel + (score / 1000)).coerceAtMost(15)
        canvas.drawText("$strLevel: $currentLevel", hudX, hudY0, textPaint)
        canvas.drawText("$strScore: $score", hudX, hudY1, textPaint)
        textPaint.color = GamePalette.TEXT_SECONDARY
        canvas.drawText("$strBest: $best", hudX, hudY2, textPaint)

        // Quick Hint (Top/Left)
        if (hintShowFrames > 0) {
            textPaint.textAlign = Paint.Align.LEFT
            textPaint.textSize = size * 0.5f
            textPaint.color = Color.WHITE
            textPaint.alpha = (hintShowFrames * 3).coerceAtMost(255)
            canvas.drawText(strMenuOptions, max(45f, width * 0.04f), max(55f, height * 0.065f), textPaint)
            textPaint.alpha = 255
        }

        textPaint.color = GamePalette.TEXT_PRIMARY
        textPaint.textSize = size * 0.62f
        canvas.drawText("$strNext:", hudX, hudY3, textPaint)

        // Framed NEXT piece preview panel
        val nextBoxLeft = hudX
        val nextBoxTop = hudY3 + size * 0.4f
        val nextBoxSize = size * 4.4f
        boardPaint.style = Paint.Style.FILL
        boardPaint.color = Color.argb(140, 12, 18, 34)
        canvas.drawRoundRect(nextBoxLeft, nextBoxTop, nextBoxLeft + nextBoxSize, nextBoxTop + nextBoxSize, 14f, 14f, boardPaint)
        boardPaint.style = Paint.Style.STROKE
        boardPaint.strokeWidth = 2f
        boardPaint.color = Color.argb(120, 0, 229, 255)
        canvas.drawRoundRect(nextBoxLeft, nextBoxTop, nextBoxLeft + nextBoxSize, nextBoxTop + nextBoxSize, 14f, 14f, boardPaint)
        boardPaint.style = Paint.Style.FILL

        // Center next piece inside preview box
        val nextCells = shapeCells(next.shape, next.rot)
        if (nextCells.isNotEmpty()) {
            var minR = Int.MAX_VALUE; var maxR = Int.MIN_VALUE
            var minC = Int.MAX_VALUE; var maxC = Int.MIN_VALUE
            for (cell in nextCells) {
                if (cell.first < minR) minR = cell.first
                if (cell.first > maxR) maxR = cell.first
                if (cell.second < minC) minC = cell.second
                if (cell.second > maxC) maxC = cell.second
            }
            val pieceW = (maxC - minC + 1) * size
            val pieceH = (maxR - minR + 1) * size
            val originX = nextBoxLeft + (nextBoxSize - pieceW) / 2f - minC * size
            val originY = nextBoxTop + (nextBoxSize - pieceH) / 2f - minR * size
            for (cell in nextCells) {
                drawBlock(canvas, originX + cell.second * size, originY + cell.first * size, size, colorFor(next.shape + 1))
            }
        }

        if (gameOver) {
            celebrationManager.draw(canvas)
            val title = if (currentVictoryWord.isNotEmpty()) currentVictoryWord else strGameOver
            drawOverlay(canvas, title, "$strScore: $score\n$strRestartHint")
        }
        else if (paused) {
            val title = if (score == 0) strGameTetris else strPaused
            drawOverlay(canvas, title, strResumeHint)
        }
        } finally {
            canvas.restoreToCount(saveCount)
        }
    }

    private fun drawOverlay(canvas: Canvas, title: String, subtitle: String) {
        overlayPaint.color = GamePalette.OVERLAY
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), overlayPaint)
        overlayPaint.color = Color.WHITE
        overlayPaint.textSize = 60f
        overlayPaint.textAlign = Paint.Align.CENTER
        canvas.drawText(title, width / 2f, height / 2f - 40, overlayPaint)
        overlayPaint.textSize = 30f
        overlayPaint.color = Color.LTGRAY
        
        val lines = subtitle.split("\n")
        var y = height / 2f + 40
        for (line in lines) {
            canvas.drawText(line, width / 2f, y, overlayPaint)
            y += overlayPaint.textSize + 10
        }
    }

    private fun drawBlock(canvas: Canvas, x: Float, y: Float, size: Float, color: Int, isGhost: Boolean = false, alpha: Int = 255) {
        if (isGhost) {
            blockPaint.color = color
            blockPaint.style = Paint.Style.STROKE
            blockPaint.strokeWidth = 3f // Thicker stroke for ghost
            blockPaint.alpha = (180 * alpha / 255) // More visible ghost
            canvas.drawRect(x + 4, y + 4, x + size - 4, y + size - 4, blockPaint)
            
            blockPaint.style = Paint.Style.FILL
            blockPaint.alpha = (40 * alpha / 255)
            canvas.drawRect(x + 4, y + 4, x + size - 4, y + size - 4, blockPaint)
            blockPaint.alpha = 255
        } else {
            blockPaint.color = color
            blockPaint.alpha = alpha
            blockPaint.style = Paint.Style.FILL
            canvas.drawRect(x + 1, y + 1, x + size - 1, y + size - 1, blockPaint)
            // Bevel effect
            blockPaint.color = Color.WHITE
            blockPaint.alpha = (70 * alpha / 255)
            canvas.drawRect(x + 2, y + 2, x + size * 0.35f, y + size * 0.35f, blockPaint)
            blockPaint.alpha = 255
        }
    }

    private fun colorFor(v: Int): Int =
        if (v in 1..PIECE_COLORS.size) PIECE_COLORS[v - 1] else Color.GRAY

    data class Piece(val r: Int, val c: Int, val rot: Int, val shape: Int)

    companion object {
        private val PIECE_COLORS = intArrayOf(
            Color.parseColor("#00E5FF"), // I: Cyan
            Color.parseColor("#2979FF"), // J: Blue
            Color.parseColor("#FF9100"), // L: Orange
            Color.parseColor("#FFEA00"), // O: Yellow
            Color.parseColor("#00E676"), // S: Green
            Color.parseColor("#F44336"), // Z: Red
            Color.parseColor("#D500F9")  // T: Purple
        )

        private val SHAPE_TABLES: Array<Array<List<Pair<Int, Int>>>> = arrayOf(
            // 0: I
            arrayOf(
                listOf(0 to -1, 0 to 0, 0 to 1, 0 to 2),
                listOf(-1 to 0, 0 to 0, 1 to 0, 2 to 0),
                listOf(0 to -1, 0 to 0, 0 to 1, 0 to 2),
                listOf(-1 to 0, 0 to 0, 1 to 0, 2 to 0)
            ),
            // 1: J
            arrayOf(
                listOf(0 to -1, 0 to 0, 0 to 1, 1 to 1),
                listOf(-1 to 0, 0 to 0, 1 to 0, 1 to -1),
                listOf(0 to 1, 0 to 0, 0 to -1, -1 to -1),
                listOf(1 to 0, 0 to 0, -1 to 0, -1 to 1)
            ),
            // 2: L
            arrayOf(
                listOf(0 to -1, 0 to 0, 0 to 1, 1 to -1),
                listOf(-1 to 0, 0 to 0, 1 to 0, -1 to -1),
                listOf(0 to 1, 0 to 0, 0 to -1, -1 to 1),
                listOf(1 to 0, 0 to 0, -1 to 0, 1 to 1)
            ),
            // 3: O
            run {
                val o = listOf(0 to 0, 0 to 1, 1 to 0, 1 to 1)
                arrayOf(o, o, o, o)
            },
            // 4: S
            arrayOf(
                listOf(0 to 0, 0 to 1, 1 to -1, 1 to 0),
                listOf(-1 to 0, 0 to 0, 0 to 1, 1 to 1),
                listOf(0 to 0, 0 to 1, 1 to -1, 1 to 0),
                listOf(-1 to 0, 0 to 0, 0 to 1, 1 to 1)
            ),
            // 5: Z
            arrayOf(
                listOf(0 to -1, 0 to 0, 1 to 0, 1 to 1),
                listOf(-1 to 1, 0 to 1, 0 to 0, 1 to 0),
                listOf(0 to -1, 0 to 0, 1 to 0, 1 to 1),
                listOf(-1 to 1, 0 to 1, 0 to 0, 1 to 0)
            ),
            // 6: T
            arrayOf(
                listOf(0 to -1, 0 to 0, 0 to 1, 1 to 0),
                listOf(-1 to 0, 0 to 0, 1 to 0, 0 to -1),
                listOf(0 to 1, 0 to 0, 0 to -1, -1 to 0),
                listOf(1 to 0, 0 to 0, -1 to 0, 0 to 1)
            )
        )
    }
}
