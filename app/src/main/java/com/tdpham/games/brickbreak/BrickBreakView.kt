package com.tdpham.games.brickbreak

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.Choreographer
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

class BrickBreakView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr), GameView, Choreographer.FrameCallback {
    override var gameKey: String = "brick_break"
    override var onGameOver: ((Int) -> Unit)? = null

    private val paint = Paint().apply {
        isAntiAlias = true
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }

    private var lastFrameTimeNanos: Long = 0L

    override fun doFrame(frameTimeNanos: Long) {
        if (!isAttachedToWindow) return
        if (!isGameOver && !isWin) {
            if (isPaused) {
                lastFrameTimeNanos = 0L
                return
            }
            val dtSec = if (lastFrameTimeNanos == 0L) {
                0f
            } else {
                ((frameTimeNanos - lastFrameTimeNanos) / 1_000_000_000f).coerceIn(0f, MAX_FRAME_DELTA_SEC)
            }
            lastFrameTimeNanos = frameTimeNanos
            update(dtSec)
            invalidate()
            Choreographer.getInstance().postFrameCallback(this)
        } else if (celebrationManager.isActive()) {
            celebrationManager.update()
            invalidate()
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    private data class Brick(val rect: RectF, val row: Int)

    private val ball = RectF()
    private val paddle = RectF()
    private val bricks = mutableListOf<Brick>()
    private val brickFlashes = mutableMapOf<RectF, Long>()
    private var frameCount = 0

    private var ballDx = 0f
    private var ballDy = 0f
    private var ballRadius = 0f
    private var ballSpeedMultiplier = 1.0f
    private val pressedKeys = mutableSetOf<Int>()

    private var isBallLaunched = false
    private var isPaused = true
    private var isGameOver = false
    private var isWin = false
    private var currentVictoryWord = ""
    private val celebrationManager = CelebrationManager()
    private val PREFS_NAME = "brick_break_settings"
    private val KEY_PADDLE_SIZE = "paddle_size_index"
    private var cachedPaddleSizeIndex = 1
    private var cachedPaddleSizeLabel = ""
    private var hintShowFrames = 0

    private var score = 0
    private var highScore = 0
    private var lives = INITIAL_LIVES

    private val strMenuHint by lazy { context.getString(R.string.trex_press_menu_options) }
    private val strGameBrickBreak by lazy { context.getString(R.string.game_brick_break) }
    private val strPaused by lazy { context.getString(R.string.paused) }
    private val strLaunchHint by lazy { context.getString(R.string.launch_hint) }
    private val strResumeHint by lazy { context.getString(R.string.resume_hint) }
    private val strGameOver by lazy { context.getString(R.string.game_over) }
    private val strScoreLabel by lazy { context.getString(R.string.score_label) }
    private val strLivesLabel by lazy { context.getString(R.string.lives_label) }
    private val strBestLabel by lazy { context.getString(R.string.best_label) }
    private val strRestartHint by lazy { context.getString(R.string.restart_hint) }
    private val strPlayAgainHint by lazy { context.getString(R.string.play_again_hint) }

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        isClickable = true
        setOnClickListener {
            if (!isFocused) {
                requestFocus()
            }
        }
    }

    override fun startGame() {
        if (isGameOver || isWin) {
            resetGame()
            return
        }
        resume()
        requestFocus()
    }

    override fun pause() {
        isPaused = true
        pressedKeys.clear()
        lastFrameTimeNanos = 0L
        Choreographer.getInstance().removeFrameCallback(this)
        invalidate()
    }

    override fun resume() {
        if (!isGameOver && !isWin) {
            isPaused = false
            lastFrameTimeNanos = 0L
            Choreographer.getInstance().removeFrameCallback(this)
            Choreographer.getInstance().postFrameCallback(this)
            invalidate()
        }
    }

    override fun resetGame() {
        // Load paddle size from settings
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val sizeIndex = prefs.getInt(KEY_PADDLE_SIZE, 1).coerceIn(0, 2)

        score = 0
        lives = INITIAL_LIVES
        isGameOver = false
        isWin = false
        isPaused = true
        isBallLaunched = false
        ballSpeedMultiplier = 1.0f
        pressedKeys.clear()
        celebrationManager.clear()
        highScore = ScoreManager.getHighScore(context, gameKey, sizeIndex)
        brickFlashes.clear()
        initializeBoard(sizeIndex)
        lastFrameTimeNanos = 0L
        Choreographer.getInstance().removeFrameCallback(this)

        hintShowFrames = 100
        invalidate()
    }

    override val supportsRevive: Boolean get() = true
    override val canRevive: Boolean get() = isGameOver && !isWin

    override fun reviveGame(): Boolean {
        if (!isGameOver || isWin) return false
        isGameOver = false
        isPaused = false
        lives = 2
        resetBall()
        celebrationManager.clear()
        SoundManager.playSuccess()
        lastFrameTimeNanos = 0L
        Choreographer.getInstance().removeFrameCallback(this)
        Choreographer.getInstance().postFrameCallback(this)
        invalidate()
        return true
    }

    override fun toggleSound(): Boolean = SoundManager.toggleSound()

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        requestFocus()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        Choreographer.getInstance().removeFrameCallback(this)
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (hasWindowFocus) {
            requestFocus()
        } else {
            pressedKeys.clear()
            pause()
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0 && (bricks.isEmpty() || oldw == 0 || oldh == 0)) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val sizeIndex = prefs.getInt(KEY_PADDLE_SIZE, 1).coerceIn(0, 2)
            initializeBoard(sizeIndex)
            highScore = ScoreManager.getHighScore(context, gameKey, sizeIndex)
        }
    }

    private fun initializeBoard(sizeIndex: Int = 1) {
        cachedPaddleSizeIndex = sizeIndex.coerceIn(0, 2)
        cachedPaddleSizeLabel = context.getString(when (cachedPaddleSizeIndex) {
            0 -> R.string.brick_break_paddle_large
            2 -> R.string.brick_break_paddle_small
            else -> R.string.brick_break_paddle_medium
        })
        if (width == 0 || height == 0) return

        val paddleWidthMult = when(cachedPaddleSizeIndex) {
            0 -> 0.32f // Large
            2 -> 0.14f // Small
            else -> 0.22f // Medium
        }
        val paddleWidth = width * paddleWidthMult
        val paddleHeight = height * 0.025f
        val paddleTop = height * 0.88f
        paddle.set(
            width / 2f - paddleWidth / 2f,
            paddleTop,
            width / 2f + paddleWidth / 2f,
            paddleTop + paddleHeight
        )

        ballRadius = width * 0.012f
        resetBall()
        createBricks()
    }

    private fun createBricks() {
        bricks.clear()
        val areaTop = height * 0.12f
        val areaHeight = height * 0.33f
        val rowHeight = areaHeight / BRICK_ROWS
        val columnWidth = width / BRICK_COLUMNS.toFloat()

        for (row in 0 until BRICK_ROWS) {
            for (col in 0 until BRICK_COLUMNS) {
                val left = col * columnWidth + BRICK_PADDING
                val top = areaTop + row * rowHeight + BRICK_PADDING
                val right = (col + 1) * columnWidth - BRICK_PADDING
                val bottom = areaTop + (row + 1) * rowHeight - BRICK_PADDING
                bricks.add(Brick(RectF(left, top, right, bottom), row))
            }
        }
    }

    private fun resetBall() {
        val centerX = (paddle.left + paddle.right) / 2f
        val centerY = paddle.top - ballRadius * 1.8f
        ball.set(
            centerX - ballRadius,
            centerY - ballRadius,
            centerX + ballRadius,
            centerY + ballRadius
        )
        ballDx = 0f
        ballDy = 0f
        isBallLaunched = false
    }

    private fun launchBall() {
        if (!isBallLaunched) {
            isBallLaunched = true
            ballDx = width * 0.5f // Screen widths per second
            ballDy = -height * 0.6f // Screen heights per second
            SoundManager.playClick()
        }
    }

    private fun clampPaddleHorizontal() {
        if (paddle.left < 0f) paddle.offset(-paddle.left, 0f)
        if (paddle.right > width) paddle.offset(width - paddle.right, 0f)
    }

    private fun update(dtSec: Float) {
        if (hintShowFrames > 0) hintShowFrames--
        frameCount++
        // Paddle: speed in fractions of screen width per second (smooth, frame-rate independent).
        var dir = 0f
        if (pressedKeys.contains(KeyEvent.KEYCODE_DPAD_LEFT)) dir -= 1f
        if (pressedKeys.contains(KeyEvent.KEYCODE_DPAD_RIGHT)) dir += 1f
        if (dir != 0f) {
            val effectiveDt = when {
                dtSec > 0f -> dtSec
                else -> FIRST_FRAME_DT_SEC
            }
            val distance = dir * width * PADDLE_SPEED_PER_SCREEN_WIDTH_PER_SEC * effectiveDt
            paddle.offset(distance, 0f)
            clampPaddleHorizontal()
        }

        if (isPaused && isBallLaunched) return

        if (!isBallLaunched) {
            val centerX = (paddle.left + paddle.right) / 2f
            ball.offsetTo(centerX - ballRadius, paddle.top - ballRadius * 2f)
            return
        }

        // Move ball based on time
        ball.offset(ballDx * dtSec * ballSpeedMultiplier, ballDy * dtSec * ballSpeedMultiplier)

        if (ball.left <= 0f) {
            ball.offset(-ball.left, 0f)
            ballDx = kotlin.math.abs(ballDx)
            SoundManager.playClick()
        } else if (ball.right >= width) {
            ball.offset(width - ball.right, 0f)
            ballDx = -kotlin.math.abs(ballDx)
            SoundManager.playClick()
        }

        if (ball.top <= 0f) {
            ball.offset(0f, -ball.top)
            ballDy = kotlin.math.abs(ballDy)
            SoundManager.playClick()
        }

        if (RectF.intersects(ball, paddle) && ballDy > 0f) {
            val impact = ((ball.centerX() - paddle.centerX()) / (paddle.width() / 2f)).coerceIn(-1f, 1f)
            ballDy = -kotlin.math.abs(ballDy)
            
            // Influence horizontal speed based on impact point
            val maxHorizontalSpeed = width * 0.8f
            ballDx = impact * maxHorizontalSpeed
            
            // Ensure a minimum vertical speed to avoid too shallow angles
            val minVerticalSpeed = -height * 0.4f
            if (ballDy > minVerticalSpeed) ballDy = minVerticalSpeed
            
            SoundManager.playClick()
        }

        var hitBrick: Brick? = null
        for (brick in bricks) {
            if (RectF.intersects(ball, brick.rect)) {
                hitBrick = brick
                break
            }
        }

        if (hitBrick != null) {
            val hitRect = hitBrick.rect
            // Determine which side of the brick was hit
            val overlapLeft = ball.right - hitRect.left
            val overlapRight = hitRect.right - ball.left
            val overlapTop = ball.bottom - hitRect.top
            val overlapBottom = hitRect.bottom - ball.top

            val minOverlap = minOf(overlapLeft, overlapRight, overlapTop, overlapBottom)

            if (minOverlap == overlapLeft || minOverlap == overlapRight) {
                ballDx = -ballDx
            } else {
                ballDy = -ballDy
            }

            bricks.remove(hitBrick)
            brickFlashes[hitRect] = System.currentTimeMillis()
            score += 10
            ballSpeedMultiplier = (ballSpeedMultiplier + 0.012f).coerceAtMost(2.2f)
            SoundManager.playScore()
            if (bricks.isEmpty()) {
                isWin = true
                isPaused = true
                currentVictoryWord = celebrationManager.getRandomVictoryWord(context, gameKey)
                val sizeIndex = cachedPaddleSizeIndex
                val oldHighScore = highScore
                val isNewHigh = ScoreManager.updateHighScore(context, gameKey, score, sizeIndex)
                if (isNewHigh) highScore = score
                celebrationManager.startOutcome(
                    width = width.toFloat(),
                    height = height.toFloat(),
                    isWin = true,
                    isNewHigh = isNewHigh,
                    score = score,
                    highScore = oldHighScore
                )
                SoundManager.playSuccess()
                onGameOver?.invoke(score)
                // Choreographer callback continues for celebration
            }
        }

        if (ball.top > height) {
            lives -= 1
            SoundManager.playError()
            if (lives <= 0) {
                isGameOver = true
                isPaused = true
                val sizeIndex = cachedPaddleSizeIndex
                val oldHighScore = highScore
                val isNewHigh = ScoreManager.updateHighScore(context, gameKey, score, sizeIndex)
                if (isNewHigh) highScore = score
                celebrationManager.startOutcome(
                    width = width.toFloat(),
                    height = height.toFloat(),
                    isWin = false,
                    isNewHigh = isNewHigh,
                    score = score,
                    highScore = oldHighScore
                )
                onGameOver?.invoke(score)
                // Choreographer callback continues for celebration
            } else {
                resetBall()
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        // Always consume D-Pad and Enter keys to keep focus on the game
        val isDpadKey = keyCode == KeyEvent.KEYCODE_DPAD_LEFT || 
                        keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ||
                        keyCode == KeyEvent.KEYCODE_DPAD_UP || 
                        keyCode == KeyEvent.KEYCODE_DPAD_DOWN ||
                        keyCode == KeyEvent.KEYCODE_DPAD_CENTER || 
                        keyCode == KeyEvent.KEYCODE_ENTER ||
                        keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
                        keyCode == KeyEvent.KEYCODE_SPACE ||
                        keyCode == KeyEvent.KEYCODE_BUTTON_A

        if (isGameOver || isWin) {
            if (event != null && event.repeatCount > 0) return true
            if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER || keyCode == KeyEvent.KEYCODE_SPACE || keyCode == KeyEvent.KEYCODE_BUTTON_A) {
                resetGame()
                resume()
                requestFocus()
            }
            return isDpadKey || super.onKeyDown(keyCode, event)
        }

        return when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                pressedKeys.add(keyCode)
                true
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_BUTTON_A -> {
                if (event != null && event.repeatCount > 0) return true
                if (isPaused) {
                    resume()
                    launchBall()
                } else if (!isBallLaunched) {
                    launchBall()
                } else {
                    pause()
                }
                true
            }
            KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_TAB, KeyEvent.KEYCODE_O -> {
                showOptions()
                true
            }
            KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_VOLUME_MUTE -> {
                toggleSound()
                true
            }
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> {
                // Consume to prevent focus navigation
                true
            }
            else -> super.onKeyDown(keyCode, event)
        }
    }

    private fun showOptions() {
        pause()
        BrickBreakOptionsDialog.show(context) {
            resetGame()
        }
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        return when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                pressedKeys.remove(keyCode)
                true
            }
            else -> super.onKeyUp(keyCode, event)
        }
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
        if (event.action == android.view.MotionEvent.ACTION_MOVE || event.action == android.view.MotionEvent.ACTION_DOWN) {
            if (isGameOver || isWin) {
                if (event.action == android.view.MotionEvent.ACTION_DOWN) {
                    performClick()
                    resetGame()
                    resume()
                    requestFocus()
                }
                return true
            }

            if (isPaused) {
                if (event.action == android.view.MotionEvent.ACTION_DOWN) {
                    performClick()
                    resume()
                    launchBall()
                }
                return true
            }

            // Ignore taps in the HUD area to prevent accidental paddle jumps
            if (event.y < height * 0.1f) {
                return false
            }

            if (!isBallLaunched) {
                if (event.action == android.view.MotionEvent.ACTION_DOWN) {
                    performClick()
                    launchBall()
                }
            }

            // Paddle follows mouse/touch
            val targetX = event.x
            paddle.offsetTo(targetX - paddle.width() / 2f, paddle.top)
            clampPaddleHorizontal()
            invalidate()
            return true
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        if (width <= 0 || height <= 0) return
        super.onDraw(canvas)

        GameEnvironment.draw(canvas, GameEnvironment.BackgroundType.STRIPES, paint = paint)

        paint.style = Paint.Style.FILL
        paint.color = COLOR_PLAYFIELD_BG
        canvas.drawRect(0f, height * 0.1f, width.toFloat(), height.toFloat(), paint)

        // Draw Ball
        drawBricks(canvas)

        // Draw brick flashes
        val currentTime = System.currentTimeMillis()
        val iterator = brickFlashes.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            val brick = entry.key
            val startTime = entry.value
            val elapsed = currentTime - startTime
            if (elapsed > 200) {
                iterator.remove()
            } else {
                val alpha = (255 * (1f - elapsed / 200f)).toInt()
                paint.color = Color.WHITE
                paint.alpha = alpha
                canvas.drawRoundRect(brick, 8f, 8f, paint)
            }
        }
        paint.alpha = 255

        paint.color = Color.WHITE
        canvas.drawRoundRect(paddle, 12f, 12f, paint)

        paint.color = COLOR_BALL_YELLOW
        canvas.drawOval(ball, paint)

        // Add a small shine to the ball
        paint.color = Color.WHITE
        canvas.drawCircle(ball.centerX() - ballRadius * 0.3f, ball.centerY() - ballRadius * 0.3f, ballRadius * 0.2f, paint)

        drawHud(canvas)

        // Quick Hint (Top/Left)
        val hudY = max(55f, height * 0.065f)
        val leftX = max(45f, width * 0.04f)

        if (hintShowFrames > 0) {
            paint.textAlign = Paint.Align.LEFT
            paint.textSize = 26f
            paint.color = Color.WHITE
            paint.alpha = (hintShowFrames * 3).coerceAtMost(255)
            canvas.drawText(strMenuHint, leftX, hudY + 40f, paint)
            paint.alpha = 255
        }

        paint.color = Color.LTGRAY
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 28f
        if (cachedPaddleSizeLabel.isNotEmpty()) {
            canvas.drawText(cachedPaddleSizeLabel, width / 2f, hudY, paint)
        }

        if (isPaused && !isGameOver && !isWin) {
            val title = if (!isBallLaunched) strGameBrickBreak else strPaused
            val hint = if (!isBallLaunched) strLaunchHint else strResumeHint
            drawOverlay(canvas, title, hint)
        } else if (isGameOver || isWin) {
            celebrationManager.draw(canvas)
            
            if (isGameOver) {
                drawOverlay(canvas, strGameOver, "$strScoreLabel: $score\n$strRestartHint")
            } else {
                drawOverlay(canvas, currentVictoryWord, "$strScoreLabel: $score\n$strPlayAgainHint")
            }
        }
    }

    private fun drawBricks(canvas: Canvas) {
        paint.style = Paint.Style.FILL
        for (brickItem in bricks) {
            val brick = brickItem.rect
            val row = brickItem.row
            paint.color = BRICK_ROW_COLORS[row % 5]
            canvas.drawRoundRect(brick, 8f, 8f, paint)

            // Add a highlight and shadow to the brick
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2f
            paint.color = Color.WHITE
            paint.alpha = 100
            canvas.drawLine(brick.left + 2, brick.top + 2, brick.right - 2, brick.top + 2, paint)
            canvas.drawLine(brick.left + 2, brick.top + 2, brick.left + 2, brick.bottom - 2, paint)

            paint.color = Color.BLACK
            paint.alpha = 50
            canvas.drawLine(brick.right - 2, brick.top + 2, brick.right - 2, brick.bottom - 2, paint)
            canvas.drawLine(brick.left + 2, brick.bottom - 2, brick.right - 2, brick.bottom - 2, paint)
            paint.style = Paint.Style.FILL
            paint.alpha = 255
        }
    }

    private fun drawHud(canvas: Canvas) {
        val hudY = max(55f, height * 0.065f)
        val leftX = max(45f, width * 0.04f)
        val rightX = min(width - 45f, width * 0.96f)
        paint.textSize = 34f
        paint.textAlign = Paint.Align.LEFT
        paint.color = GamePalette.TEXT_PRIMARY
        canvas.drawText("$strScoreLabel: $score  $strLivesLabel: $lives", leftX, hudY, paint)

        paint.textAlign = Paint.Align.RIGHT
        paint.color = GamePalette.SCORE
        canvas.drawText("$strBestLabel: $highScore", rightX, hudY, paint)
    }

    private fun drawOverlay(canvas: Canvas, title: String, subtitle: String) {
        paint.style = Paint.Style.FILL
        paint.color = GamePalette.OVERLAY
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)

        paint.textAlign = Paint.Align.CENTER
        paint.color = Color.WHITE
        paint.textSize = width / 14f
        canvas.drawText(title, width / 2f, height / 2f - 20f, paint)

        paint.color = Color.LTGRAY
        paint.textSize = width / 36f
        val lines = subtitle.split("\n")
        var yOffset = 60f
        for (line in lines) {
            canvas.drawText(line, width / 2f, height / 2f + yOffset, paint)
            yOffset += paint.textSize + 10f
        }
    }

    companion object {
        private const val COLOR_PLAYFIELD_BG = 0xFF2C2C2C.toInt()
        private const val COLOR_BALL_YELLOW = 0xFFFFEB3B.toInt()
        private val BRICK_ROW_COLORS = intArrayOf(
            0xFFEF5350.toInt(),
            0xFFAB47BC.toInt(),
            0xFF42A5F5.toInt(),
            0xFF66BB6A.toInt(),
            0xFFFFA726.toInt()
        )
        private const val BRICK_ROWS = 6
        private const val BRICK_COLUMNS = 10
        private const val BRICK_PADDING = 6f
        private const val INITIAL_LIVES = 3
        /** Screen widths per second; movement is scaled by frame delta for smooth, consistent speed. */
        private const val PADDLE_SPEED_PER_SCREEN_WIDTH_PER_SEC = 2.0f
        private const val MAX_FRAME_DELTA_SEC = 0.05f
        private const val FIRST_FRAME_DT_SEC = 1f / 60f
    }
}
