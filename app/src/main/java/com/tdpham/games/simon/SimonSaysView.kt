package com.tdpham.games.simon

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

class SimonSaysView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr), GameView {
    override var gameKey: String = "simon_says"
    override var onGameOver: ((Int) -> Unit)? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val quadRect = RectF()
    private val handler = Handler(Looper.getMainLooper())

    private val sequence = mutableListOf<Int>() // 0:Up, 1:Right, 2:Down, 3:Left
    private var playerIdx = 0
    private var isShowingSequence = false
    private var pendingNextRound = false
    private var activeQuadrant = -1
    private var score = 0
    private var best = 0
    private var initialBest = 0
    private var achievedNewHigh = false
    private var gameOver = false
    private var gamePaused = true
    private var currentVictoryWord = ""
    private var celebrationTimer = 0
    private val celebrationManager = CelebrationManager()
    private val PREFS_NAME = "simon_settings"
    private val KEY_SPEED = "speed_index"
    private var speedIndex = 1
    private var hintShowFrames = 0
    private var isInitialized = false

    private val colors = arrayOf(
        Color.YELLOW, // Up
        Color.GREEN,  // Right
        Color.RED,    // Down
        Color.BLUE    // Left
    )

    private val strSimon by lazy { context.getString(R.string.game_simon) }
    private val strScore by lazy { context.getString(R.string.score_label) }
    private val strBest by lazy { context.getString(R.string.best_label) }
    private val strSpeed1 by lazy { context.getString(R.string.simon_says_speed_1) }
    private val strSpeed2 by lazy { context.getString(R.string.simon_says_speed_2) }
    private val strSpeed3 by lazy { context.getString(R.string.simon_says_speed_3) }
    private val strMode by lazy { context.getString(R.string.mode_label) }
    private val strMenuOptions by lazy { context.getString(R.string.trex_press_menu_options) }
    private val strWatch by lazy { context.getString(R.string.watch_hint) }
    private val strYourTurn by lazy { context.getString(R.string.your_turn_hint) }
    private val strGameOver by lazy { context.getString(R.string.game_over) }
    private val strRestartHint by lazy { context.getString(R.string.restart_hint) }
    private val strStartGame by lazy { context.getString(R.string.start_game) }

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

    override fun startGame() {
        if (gameOver) return
        requestFocus()
        gamePaused = false
        if (sequence.isEmpty() || pendingNextRound) {
            startNextRound()
        } else if (isShowingSequence) {
            showSequence()
        }
        invalidate()
    }

    override fun pause() {
        gamePaused = true
        handler.removeCallbacksAndMessages(null)
        activeQuadrant = -1
    }

    override fun resume() {
        requestFocus()
        if (gameOver) {
            invalidate()
            return
        }
        gamePaused = false
        if (pendingNextRound) {
            startNextRound()
        } else if (sequence.isNotEmpty() && isShowingSequence) {
            showSequence()
        } else if (sequence.isEmpty()) {
            startNextRound()
        }
        invalidate()
    }
    override fun toggleSound(): Boolean = SoundManager.toggleSound()

    override fun resetGame() {
        handler.removeCallbacksAndMessages(null)
        sequence.clear()
        celebrationManager.clear()

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        speedIndex = prefs.getInt(KEY_SPEED, 1).coerceIn(0, 2)

        score = 0
        best = ScoreManager.getHighScore(context, gameKey, speedIndex)
        initialBest = best
        achievedNewHigh = false
        gameOver = false
        gamePaused = true
        isShowingSequence = false
        pendingNextRound = false
        activeQuadrant = -1
        celebrationTimer = 0
        hintShowFrames = 100
        invalidate()
    }

    private fun startNextRound() {
        pendingNextRound = false
        sequence.add(Random.nextInt(4))
        playerIdx = 0
        showSequence()
    }

    private fun showSequence() {
        handler.removeCallbacksAndMessages(null)
        isShowingSequence = true
        activeQuadrant = -1
        val baseDelay = when(speedIndex) { 0 -> 800L; 2 -> 400L; else -> 600L }
        val flashDuration = (baseDelay * 0.6).toLong()
        var delay = 500L
        for (i in sequence.indices) {
            val step = sequence[i]
            handler.postDelayed({
                if (gamePaused || gameOver) return@postDelayed
                activeQuadrant = step
                SoundManager.playClick()
                invalidate()
                handler.postDelayed({
                    activeQuadrant = -1
                    invalidate()
                }, flashDuration)
            }, delay)
            delay += baseDelay
        }
        handler.postDelayed({
            if (gamePaused || gameOver) return@postDelayed
            isShowingSequence = false
            invalidate()
        }, delay)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        handler.removeCallbacksAndMessages(null)
    }

    override val supportsRevive: Boolean get() = true
    override val canRevive: Boolean get() = gameOver

    override fun reviveGame(): Boolean {
        if (!gameOver) return false
        gameOver = false
        gamePaused = false
        pendingNextRound = false
        celebrationManager.clear()
        playerIdx = 0
        showSequence()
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
        if (gamePaused && isInitialPress && (keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                keyCode == KeyEvent.KEYCODE_ENTER ||
                keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
                keyCode == KeyEvent.KEYCODE_SPACE ||
                keyCode == KeyEvent.KEYCODE_BUTTON_A
            )) {
            startGame()
            return true
        }

        if (isShowingSequence || gamePaused) {
            if (isInitialPress && (keyCode == KeyEvent.KEYCODE_MENU || keyCode == KeyEvent.KEYCODE_TAB || keyCode == KeyEvent.KEYCODE_O)) {
                showOptions()
                return true
            }
            val isGameplayKey = keyCode == KeyEvent.KEYCODE_DPAD_UP ||
                keyCode == KeyEvent.KEYCODE_DPAD_DOWN ||
                keyCode == KeyEvent.KEYCODE_DPAD_LEFT ||
                keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ||
                keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                keyCode == KeyEvent.KEYCODE_ENTER ||
                keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
                keyCode == KeyEvent.KEYCODE_SPACE ||
                keyCode == KeyEvent.KEYCODE_BUTTON_A ||
                keyCode == KeyEvent.KEYCODE_BUTTON_X ||
                keyCode == KeyEvent.KEYCODE_BUTTON_Y
            return if (isGameplayKey) true else super.onKeyDown(keyCode, event)
        }

        val input = when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_I, KeyEvent.KEYCODE_BUTTON_Y -> 0
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_D, KeyEvent.KEYCODE_L, KeyEvent.KEYCODE_BUTTON_B -> 1
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_K, KeyEvent.KEYCODE_BUTTON_A -> 2
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_J, KeyEvent.KEYCODE_BUTTON_X -> 3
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

        if (isInitialPress) {
            handleInput(input)
        }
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
                resetGame()
                startGame()
                return true
            }
            if (gamePaused) {
                startGame()
                return true
            }

            if (isShowingSequence) return true

            val size = width.coerceAtMost(height) * 0.72f
            val left = (width - size) / 2f
            val top = max(145f, (height - size) / 2f + 36f)
            val cx = width / 2f
            val cy = top + size / 2f
            val x = event.x
            val y = event.y
            
            val gap = 15f
            val quadrant = when {
                x in left..(cx - gap) && y in top..(cy - gap) -> 0
                x in (cx + gap)..(left + size) && y in top..(cy - gap) -> 1
                x in (cx + gap)..(left + size) && y in (cy + gap)..(top + size) -> 2
                x in left..(cx - gap) && y in (cy + gap)..(top + size) -> 3
                else -> -1
            }

            if (quadrant != -1) {
                handleInput(quadrant)
            }
            return true
        }
        return super.onTouchEvent(event)
    }

    private fun showOptions() {
        pause()
        SimonOptionsDialog.show(context) {
            resetGame()
        }
    }

    private fun handleInput(input: Int) {
        if (playerIdx >= sequence.size || isShowingSequence || gameOver || gamePaused) return

        if (input == sequence[playerIdx]) {
            activeQuadrant = input
            SoundManager.playClick()
            invalidate()
            handler.postDelayed({
                activeQuadrant = -1
                invalidate()
            }, 200)

            playerIdx++
            if (playerIdx == sequence.size) {
                score++
                val oldBest = best
                val isNewHigh = ScoreManager.updateHighScore(context, gameKey, score, speedIndex)
                if (isNewHigh) {
                    best = score
                    achievedNewHigh = true
                    currentVictoryWord = celebrationManager.getRandomVictoryWord(context, "win_highscore")
                    celebrationManager.startOutcome(
                        width = width.toFloat(),
                        height = height.toFloat(),
                        isWin = true,
                        isNewHigh = isNewHigh,
                        score = score,
                        highScore = oldBest
                    )
                    celebrationTimer = 180
                }
                SoundManager.playSuccess()
                pendingNextRound = true
                handler.postDelayed({
                    if (!gamePaused && !gameOver) startNextRound()
                }, 800)
            }
        } else {
            gameOver = true
            gamePaused = true
            pendingNextRound = false
            handler.removeCallbacksAndMessages(null)
            val isNewHigh = achievedNewHigh || ScoreManager.updateHighScore(context, gameKey, score, speedIndex)
            celebrationManager.startOutcome(
                width = width.toFloat(),
                height = height.toFloat(),
                isWin = false,
                isNewHigh = isNewHigh,
                score = score,
                highScore = initialBest
            )
            SoundManager.playError()
            onGameOver?.invoke(score)
            invalidate()
        }
    }

    override fun onDraw(canvas: Canvas) {
        if (width <= 0 || height <= 0) return
        if (hintShowFrames > 0) {
            hintShowFrames--
            postInvalidateOnAnimation()
        }
        canvas.drawColor(GamePalette.BACKGROUND)
        
        val size = width.coerceAtMost(height) * 0.72f
        val left = (width - size) / 2f
        val top = max(145f, (height - size) / 2f + 36f)
        val cx = width / 2f
        val cy = top + size / 2f
        val gap = 15f

        // Draw Quadrants
        drawQuadrant(canvas, 0, left, top, cx - gap, cy - gap) // Top-Left (Up)
        drawQuadrant(canvas, 1, cx + gap, top, left + size, cy - gap) // Top-Right (Right)
        drawQuadrant(canvas, 2, cx + gap, cy + gap, left + size, top + size) // Bottom-Right (Down)
        drawQuadrant(canvas, 3, left, cy + gap, cx - gap, top + size) // Bottom-Left (Left)

        // Center hub (sized cleanly so "SIMON SAYS" fits with generous margin)
        paint.reset()
        paint.isAntiAlias = true
        val hubR = size * 0.165f
        paint.color = Color.BLACK
        canvas.drawCircle(cx, cy, hubR, paint)
        paint.color = Color.WHITE
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 5f
        canvas.drawCircle(cx, cy, hubR, paint)
        
        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = size * 0.036f
        paint.isFakeBoldText = true
        paint.typeface = Typeface.MONOSPACE
        val hubFm = paint.fontMetrics
        canvas.drawText(strSimon, cx, cy - (hubFm.ascent + hubFm.descent) / 2f, paint)
        paint.isFakeBoldText = false

        // HUD
        paint.reset()
        paint.isAntiAlias = true
        paint.color = Color.WHITE
        paint.textSize = 34f
        paint.style = Paint.Style.FILL
        val hudY = max(55f, height * 0.065f)
        val leftX = max(45f, width * 0.04f)
        val rightX = min(width - 45f, width * 0.96f)

        paint.textAlign = Paint.Align.LEFT
        canvas.drawText("$strScore: $score", leftX, hudY, paint)
        paint.textAlign = Paint.Align.RIGHT
        canvas.drawText("$strBest: $best", rightX, hudY, paint)

        paint.textAlign = Paint.Align.CENTER
        paint.color = Color.LTGRAY
        val modeStr = when(speedIndex) {
            0 -> strSpeed1
            2 -> strSpeed3
            else -> strSpeed2
        }
        val cleanSpeed = modeStr.substringAfter(":").substringAfter("：").trim().ifEmpty { modeStr }
        canvas.drawText("$strMode: $cleanSpeed", width / 2f, hudY, paint)
        paint.textAlign = Paint.Align.LEFT

        // Quick Hint (Top/Left)
        if (hintShowFrames > 0) {
            paint.textAlign = Paint.Align.LEFT
            paint.textSize = 26f
            paint.color = Color.WHITE
            paint.alpha = (hintShowFrames * 3).coerceAtMost(255)
            canvas.drawText(strMenuOptions, leftX, hudY + 45f, paint)
            paint.alpha = 255
        }

        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 30f
        paint.isFakeBoldText = true
        val centerX = Math.round(width / 2f).toFloat()
        val statusY = (hudY + top) / 2f + 8f
        if (isShowingSequence) {
            paint.color = Color.YELLOW
            canvas.drawText(strWatch, centerX, statusY, paint)
        } else if (!gamePaused && !gameOver) {
            paint.color = Color.GREEN
            canvas.drawText(strYourTurn, centerX, statusY, paint)
        }
        paint.isFakeBoldText = false

        if (gameOver) {
            drawOverlay(canvas, strGameOver, "$strScore: $score\n$strRestartHint")
        } else if (gamePaused) {
            drawOverlay(canvas, strSimon, strStartGame)
        }

        if ((gameOver && celebrationManager.isActive()) || (score > 0 && celebrationTimer > 0)) {
            celebrationManager.update()
            celebrationManager.draw(canvas)
            if (celebrationTimer > 0) celebrationTimer--
            if (celebrationManager.isActive() || celebrationTimer > 0) {
                postInvalidateOnAnimation()
            }
        }
    }

    private fun drawQuadrant(canvas: Canvas, id: Int, l: Float, t: Float, r: Float, b: Float) {
        val isActive = activeQuadrant == id
        paint.color = colors[id]
        
        if (isActive) {
            paint.alpha = 255
            // Glow effect for active quadrant with pulse
            val pulse = (Math.sin(System.currentTimeMillis() / 100.0).toFloat() * 10f)
            paint.setShadowLayer(40f + pulse, 0f, 0f, colors[id])
            postInvalidateOnAnimation() // Continuous animation while active
        } else {
            paint.alpha = 80
            paint.clearShadowLayer()
        }
        
        quadRect.set(l, t, r, b)
        if (isActive) {
            // Subtle scale up for active button
            quadRect.inset(-5f, -5f)
        }
        
        canvas.drawRoundRect(quadRect, 30f, 30f, paint)
        paint.clearShadowLayer()
        
        // Simple bevel/highlight + subtle D-pad directional glyph so TV mapping is obvious
        paint.color = Color.WHITE
        paint.alpha = if (isActive) 100 else 40
        canvas.drawRoundRect(l + 10, t + 10, l + 40, t + 25, 10f, 10f, paint)

        val arrowGlyph = when (id) {
            0 -> "▲"
            1 -> "▶"
            2 -> "▼"
            else -> "◀"
        }
        paint.alpha = if (isActive) 240 else 110
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = ((r - l) * 0.16f).coerceIn(28f, 56f)
        val aFm = paint.fontMetrics
        val ax = (l + r) / 2f
        val ay = (t + b) / 2f - (aFm.ascent + aFm.descent) / 2f
        canvas.drawText(arrowGlyph, ax, ay, paint)

        paint.alpha = 255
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
        lines.forEachIndexed { i, s ->
            canvas.drawText(s, width / 2f, height / 2f + 40f + i * 40f, paint)
        }
    }
}
