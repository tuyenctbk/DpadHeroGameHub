package com.tdpham.games.slidepuzzle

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
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

class SlidePuzzleView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr), GameView {
    override var gameKey: String = "slide_puzzle"
    override var onGameOver: ((Int) -> Unit)? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val srcRect = Rect()
    private val destRect = RectF()

    private val strMoves by lazy { context.getString(R.string.moves_label) }
    private val strBest by lazy { context.getString(R.string.best_label) }
    private val strLevel by lazy { context.getString(R.string.level_label) }
    private val strMenuOptions by lazy { context.getString(R.string.trex_press_menu_options) }
    private val strRestartHint by lazy { context.getString(R.string.restart_hint) }
    
    enum class Difficulty(val size: Int) {
        LEVEL_1(3),
        LEVEL_2(4),
        LEVEL_3(5)
    }

    private var currentDifficulty = Difficulty.LEVEL_1
    private val PREFS_NAME = "slide_puzzle_settings"
    private val KEY_DIFFICULTY = "difficulty_index"
    private var hintShowFrames = 0
    private var gridSize = currentDifficulty.size
    private var tiles = mutableListOf<Int>()
    private var emptyIdx = 8
    private var cursorIdx = 0
    private var moves = 0
    private var bestMoves = Int.MAX_VALUE
    private var gameOver = false
    private var currentVictoryWord = ""
    private val celebrationManager = CelebrationManager()
    private val handler = Handler(Looper.getMainLooper())
    private val animRunnable = object : Runnable {
        override fun run() {
            var keepRunning = false
            if (gameOver && celebrationManager.isActive()) {
                celebrationManager.update()
                keepRunning = true
            }
            if (hintShowFrames > 0) {
                hintShowFrames--
                if (hintShowFrames > 0) keepRunning = true
            }
            invalidate()
            if (keepRunning) {
                handler.postDelayed(this, 50)
            }
        }
    }
    private var puzzleBitmap: Bitmap? = null

    private fun ensureAnimRunning() {
        if ((gameOver && celebrationManager.isActive()) || hintShowFrames > 0) {
            handler.removeCallbacks(animRunnable)
            handler.post(animRunnable)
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
        handler.removeCallbacks(animRunnable)
    }

    override fun resume() {
        requestFocus()
        ensureAnimRunning()
    }

    override fun toggleSound(): Boolean = SoundManager.toggleSound()

    override fun resetGame() {
        handler.removeCallbacks(animRunnable)
        // Load difficulty from settings
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val diffIndex = prefs.getInt(KEY_DIFFICULTY, 0)
        currentDifficulty = Difficulty.entries[diffIndex.coerceIn(0, 2)]

        gridSize = currentDifficulty.size
        tiles = (0 until gridSize * gridSize).toMutableList()
        emptyIdx = gridSize * gridSize - 1
        shuffleTiles()
        
        celebrationManager.clear()
        moves = 0
        gameOver = false
        val highScore = ScoreManager.getHighScore(context, gameKey, currentDifficulty.ordinal)
        bestMoves = if (highScore == 0) Int.MAX_VALUE else (10000 - highScore)
        
        hintShowFrames = 100
        if (puzzleBitmap == null || puzzleBitmap?.isRecycled == true) createPuzzleBitmap()
        ensureAnimRunning()
        invalidate()
    }

    private fun createPuzzleBitmap() {
        val size = 900
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        
        // Sky
        p.color = Color.parseColor("#81D4FA")
        canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), p)
        
        // Sun
        p.color = Color.parseColor("#FFF176")
        canvas.drawCircle(size * 0.75f, size * 0.2f, size * 0.12f, p)
        
        // Mountains
        p.color = Color.parseColor("#90A4AE")
        val path = Path()
        path.moveTo(0f, size.toFloat())
        path.lineTo(size * 0.3f, size * 0.4f)
        path.lineTo(size * 0.6f, size.toFloat())
        canvas.drawPath(path, p)
        
        p.color = Color.parseColor("#78909C")
        path.reset()
        path.moveTo(size * 0.4f, size.toFloat())
        path.lineTo(size * 0.75f, size * 0.5f)
        path.lineTo(size.toFloat(), size.toFloat())
        canvas.drawPath(path, p)

        // Grass
        p.color = Color.parseColor("#66BB6A")
        canvas.drawRect(0f, size * 0.8f, size.toFloat(), size.toFloat(), p)
        
        // A simple house
        p.color = Color.parseColor("#A1887F")
        canvas.drawRect(size * 0.15f, size * 0.7f, size * 0.35f, size * 0.85f, p)
        p.color = Color.parseColor("#D84315")
        path.reset()
        path.moveTo(size * 0.12f, size * 0.7f)
        path.lineTo(size * 0.25f, size * 0.58f)
        path.lineTo(size * 0.38f, size * 0.7f)
        canvas.drawPath(path, p)
        
        puzzleBitmap = bitmap
    }

    private fun shuffleTiles() {
        var lastMove = -1
        do {
            repeat(200) {
                val neighbors = getNeighbors(emptyIdx).filter { it != lastMove }
                val moveIdx = if (neighbors.isNotEmpty()) neighbors[Random.nextInt(neighbors.size)] else getNeighbors(emptyIdx)[0]
                swap(emptyIdx, moveIdx)
                lastMove = emptyIdx
                emptyIdx = moveIdx
            }
        } while (tiles.withIndex().all { it.value == it.index })
        cursorIdx = if (emptyIdx == 0) 1 else 0
    }

    private fun getNeighbors(idx: Int): List<Int> {
        val r = idx / gridSize
        val c = idx % gridSize
        val neighbors = mutableListOf<Int>()
        if (r > 0) neighbors.add(idx - gridSize)
        if (r < gridSize - 1) neighbors.add(idx + gridSize)
        if (c > 0) neighbors.add(idx - 1)
        if (c < gridSize - 1) neighbors.add(idx + 1)
        return neighbors
    }

    private fun swap(i: Int, j: Int) {
        val temp = tiles[i]
        tiles[i] = tiles[j]
        tiles[j] = temp
    }

    override val canRevive: Boolean get() = false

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
                return true
            }
            return super.onKeyDown(keyCode, event)
        }

        val r = cursorIdx / gridSize
        val c = cursorIdx % gridSize

        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_I -> {
                if (r > 0) {
                    cursorIdx -= gridSize
                    SoundManager.playClick()
                }
            }
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_K -> {
                if (r < gridSize - 1) {
                    cursorIdx += gridSize
                    SoundManager.playClick()
                }
            }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_J -> {
                if (c > 0) {
                    cursorIdx -= 1
                    SoundManager.playClick()
                }
            }
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_D, KeyEvent.KEYCODE_L -> {
                if (c < gridSize - 1) {
                    cursorIdx += 1
                    SoundManager.playClick()
                }
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_BUTTON_A -> if (isInitialPress) tryMove(cursorIdx)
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
        SlidePuzzleOptionsDialog.show(context) {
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
                return true
            }

            // Calculate grid bounds (must match onDraw)
            val margin = 60f
            val topArea = 140f
            val boardSize = (width - margin * 2).coerceAtMost(height - topArea - margin)
            val left = (width - boardSize) / 2f
            val top = topArea + (height - topArea - margin - boardSize) / 2f
            val tileSize = boardSize / gridSize

            if (event.x in left..(left + boardSize) && event.y in top..(top + boardSize)) {
                val c = ((event.x - left) / tileSize).toInt().coerceIn(0, gridSize - 1)
                val r = ((event.y - top) / tileSize).toInt().coerceIn(0, gridSize - 1)
                
                cursorIdx = r * gridSize + c
                tryMove(cursorIdx)
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun tryMove(idx: Int) {
        if (isAdjacent(idx, emptyIdx)) {
            swap(idx, emptyIdx)
            emptyIdx = idx
            moves++
            SoundManager.playScore() // Swap event
            checkWin()
        }
    }

    private fun isAdjacent(i1: Int, i2: Int): Boolean {
        val r1 = i1 / gridSize; val c1 = i1 % gridSize
        val r2 = i2 / gridSize; val c2 = i2 % gridSize
        return (Math.abs(r1 - r2) == 1 && c1 == c2) || (Math.abs(c1 - c2) == 1 && r1 == r2)
    }

    private fun checkWin() {
        if (gameOver) return
        if (tiles.withIndex().all { it.value == it.index }) {
            gameOver = true
            currentVictoryWord = celebrationManager.getRandomVictoryWord(context, gameKey)
            val score = (10000 - moves).coerceAtLeast(0)
            val oldHighScore = ScoreManager.getHighScore(context, gameKey, currentDifficulty.ordinal)
            val isNewHigh = ScoreManager.updateHighScore(context, gameKey, score, currentDifficulty.ordinal)
            if (isNewHigh) bestMoves = moves
            celebrationManager.startOutcome(
                width = width.toFloat(),
                height = height.toFloat(),
                isWin = true,
                isNewHigh = isNewHigh,
                score = score,
                highScore = oldHighScore
            )
            ensureAnimRunning()
            SoundManager.playSuccess()
            onGameOver?.invoke(score)
        }
    }

    override fun onDraw(canvas: Canvas) {
        if (width <= 0 || height <= 0) return
        GameEnvironment.draw(canvas, GameEnvironment.BackgroundType.WOOD, paint = paint)

        val margin = 60f
        val topArea = 140f
        val boardSize = (width - margin * 2).coerceAtMost(height - topArea - margin)
        val left = (width - boardSize) / 2f
        val top = topArea + (height - topArea - margin - boardSize) / 2f
        val tileSize = boardSize / gridSize

        // HUD
        val hudY = max(55f, height * 0.065f)
        val leftX = max(45f, width * 0.04f)
        val rightX = min(width - 45f, width * 0.96f)

        paint.color = Color.WHITE
        paint.textSize = 34f
        paint.textAlign = Paint.Align.LEFT
        canvas.drawText("$strMoves: $moves", leftX, hudY, paint)
        paint.textAlign = Paint.Align.RIGHT
        canvas.drawText("$strBest: ${if (bestMoves == Int.MAX_VALUE) "-" else bestMoves}", rightX, hudY, paint)

        paint.textAlign = Paint.Align.CENTER
        canvas.drawText("$strLevel ${currentDifficulty.ordinal + 1}", width / 2f, hudY, paint)

        // Quick Hint (Top/Left)
        if (hintShowFrames > 0) {
            paint.textAlign = Paint.Align.LEFT
            paint.textSize = 26f
            paint.color = Color.WHITE
            paint.alpha = (hintShowFrames * 3).coerceAtMost(255)
            canvas.drawText(strMenuOptions, leftX, hudY + 38f, paint)
            paint.alpha = 255
            paint.textAlign = Paint.Align.CENTER
        }

        // Draw Tiles
        if (puzzleBitmap == null || puzzleBitmap?.isRecycled == true) {
            createPuzzleBitmap()
        }
        for (i in 0 until tiles.size) {
            val tileVal = tiles[i]
            val x = left + (i % gridSize) * tileSize
            val y = top + (i / gridSize) * tileSize
            
            if (tileVal == gridSize * gridSize - 1 && !gameOver) {
                paint.color = COLOR_EMPTY_TILE
                canvas.drawRect(x + 2, y + 2, x + tileSize - 2, y + tileSize - 2, paint)
            } else {
                drawTile(canvas, x, y, tileSize, tileVal)
            }
            
            if (i == cursorIdx && !gameOver) {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 8f
                paint.color = Color.YELLOW
                canvas.drawRect(x + 4, y + 4, x + tileSize - 4, y + tileSize - 4, paint)
                paint.style = Paint.Style.FILL
            }
        }

        if (gameOver) {
            celebrationManager.draw(canvas)
            drawOverlay(canvas, currentVictoryWord, "$strMoves: $moves\n$strRestartHint")
        }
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

    private fun drawTile(canvas: Canvas, x: Float, y: Float, size: Float, tileVal: Int) {
        val bitmap = puzzleBitmap ?: return
        if (bitmap.isRecycled) return
        val srcSize = bitmap.width / gridSize
        val sc = tileVal % gridSize
        val sr = tileVal / gridSize
        srcRect.set(sc * srcSize, sr * srcSize, (sc + 1) * srcSize, (sr + 1) * srcSize)
        destRect.set(x + 2, y + 2, x + size - 2, y + size - 2)
        // Always reset alpha/color to full opacity before drawing each tile bitmap!
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        paint.alpha = 255
        canvas.drawBitmap(bitmap, srcRect, destRect, paint)
        
        // Subtle bevel/border for each tile
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        paint.color = Color.argb(120, 255, 255, 255) // Top-left highlight
        canvas.drawLine(destRect.left, destRect.top, destRect.right, destRect.top, paint)
        canvas.drawLine(destRect.left, destRect.top, destRect.left, destRect.bottom, paint)
        
        paint.color = Color.argb(120, 0, 0, 0) // Bottom-right shadow
        canvas.drawLine(destRect.right, destRect.top, destRect.right, destRect.bottom, paint)
        canvas.drawLine(destRect.left, destRect.bottom, destRect.right, destRect.bottom, paint)

        // Crisp subtle corner tile number badge so picture pieces are easy to solve on TV
        val badgeSize = (size * 0.16f).coerceIn(24f, 40f)
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(150, 12, 16, 28)
        canvas.drawRoundRect(
            destRect.left + 8f,
            destRect.top + 8f,
            destRect.left + 8f + badgeSize,
            destRect.top + 8f + badgeSize,
            8f, 8f,
            paint
        )
        paint.color = Color.WHITE
        paint.alpha = 235
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = badgeSize * 0.62f
        val fm = paint.fontMetrics
        val badgeTextY = destRect.top + 8f + badgeSize / 2f - (fm.ascent + fm.descent) / 2f
        canvas.drawText((tileVal + 1).toString(), destRect.left + 8f + badgeSize / 2f, badgeTextY, paint)
        paint.alpha = 255
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        puzzleBitmap?.recycle()
        puzzleBitmap = null
        handler.removeCallbacksAndMessages(null)
    }

    companion object {
        private val COLOR_EMPTY_TILE = Color.parseColor("#121212")
    }
}
