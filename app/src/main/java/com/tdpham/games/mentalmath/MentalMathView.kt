package com.tdpham.games.mentalmath

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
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

class MentalMathView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr), GameView {
    override var gameKey: String = "mental_math"
    override var onGameOver: ((Int) -> Unit)? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val optionRect = RectF()
    private val animHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val animRunnable = object : Runnable {
        override fun run() {
            var keepRunning = false
            if (hintShowFrames > 0) {
                hintShowFrames--
                keepRunning = true
            }
            if (!isReviewing && !gameOver && !isPaused) {
                val now = System.currentTimeMillis()
                timeLeft = (timerMax - (now - timerStart)).coerceAtLeast(0)
                if (timeLeft <= 0) {
                    isCorrect = false
                    isReviewing = true
                    SoundManager.playError()
                } else {
                    keepRunning = true
                }
            }
            if (celebrationManager.isActive()) {
                celebrationManager.update()
                keepRunning = true
            }
            invalidate()
            if (keepRunning) {
                animHandler.postDelayed(this, 33)
            }
        }
    }

    private fun ensureAnimRunning() {
        if ((!isReviewing && !gameOver && !isPaused) || celebrationManager.isActive() || hintShowFrames > 0) {
            animHandler.removeCallbacks(animRunnable)
            animHandler.post(animRunnable)
        }
    }

    private var stage = 1
    private var score = 0
    private var best = 0
    private var initialBest = 0
    private var achievedNewHigh = false
    private var gameOver = false
    private var isReviewing = false
    private var isCorrect = false
    private var isPaused = false
    private var currentVictoryWord = ""
    private val celebrationManager = CelebrationManager()
    private val PREFS_NAME = "mentalmath_settings"
    private val KEY_DIFFICULTY = "difficulty_index"
    private var currentMode = 1 // 0:Easy, 1:Normal, 2:Hard
    private var hintShowFrames = 0
    private var isInitialized = false

    private val strStage by lazy { context.getString(R.string.stage_label) }
    private val strMode by lazy { context.getString(R.string.mode_label) }
    private val strModeEasy by lazy { context.getString(R.string.mental_math_mode_easy) }
    private val strModeNormal by lazy { context.getString(R.string.mental_math_mode_normal) }
    private val strModeHard by lazy { context.getString(R.string.mental_math_mode_hard) }
    private val strScore by lazy { context.getString(R.string.score_label) }
    private val strBest by lazy { context.getString(R.string.best_label) }
    private val strMenuOptions by lazy { context.getString(R.string.trex_press_menu_options) }
    private val strGameOver by lazy { context.getString(R.string.game_over) }
    private val strFinalScore by lazy { context.getString(R.string.final_score_label) }
    private val strRestartHint by lazy { context.getString(R.string.restart_hint) }
    private val strWrong by lazy { context.getString(R.string.wrong_label) }
    private val strAnswerWas by lazy { context.getString(R.string.answer_was_label) }
    private val strFinishHint by lazy { context.getString(R.string.finish_hint) }

    private var question = ""
    private var correctAnswer = 0
    private val options = mutableListOf<Int>()
    private var selectedOptionIdx = 0
    
    private val timerMax = 10000L // 10 seconds per question
    private var timerStart = 0L
    private var timeLeft = timerMax

    private val nextQuestionRunnable = Runnable {
        if (!isPaused && !gameOver && isReviewing && isCorrect) {
            stage++
            generateQuestion()
            isReviewing = false
            isCorrect = false
            ensureAnimRunning()
            invalidate()
        }
    }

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
                animHandler.removeCallbacks(animRunnable)
            }
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        animHandler.removeCallbacksAndMessages(null)
    }

    override fun startGame() {
        requestFocus()
        if (isPaused) {
            timerStart = System.currentTimeMillis() - (timerMax - timeLeft)
            isPaused = false
        }
        ensureAnimRunning()
    }

    override fun pause() {
        animHandler.removeCallbacks(animRunnable)
        animHandler.removeCallbacks(nextQuestionRunnable)
        if (!isPaused && !gameOver && !isReviewing) {
            val now = System.currentTimeMillis()
            timeLeft = (timerMax - (now - timerStart)).coerceAtLeast(0)
        }
        isPaused = true
    }

    override fun resume() {
        if (isPaused) {
            timerStart = System.currentTimeMillis() - (timerMax - timeLeft)
            isPaused = false
        }
        if (isReviewing && isCorrect && !gameOver) {
            animHandler.removeCallbacks(nextQuestionRunnable)
            animHandler.postDelayed(nextQuestionRunnable, 400)
        }
        ensureAnimRunning()
        invalidate()
        requestFocus()
    }

    override fun toggleSound(): Boolean = SoundManager.toggleSound()

    override fun resetGame() {
        animHandler.removeCallbacks(nextQuestionRunnable)
        animHandler.removeCallbacks(animRunnable)
        // Load difficulty from settings
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        currentMode = prefs.getInt(KEY_DIFFICULTY, 1).coerceIn(0, 2)

        stage = 1
        score = 0
        best = ScoreManager.getHighScore(context, gameKey, currentMode)
        initialBest = best
        achievedNewHigh = false
        gameOver = false
        isReviewing = false
        isCorrect = false
        isPaused = false
        celebrationManager.clear()
        generateQuestion()
        
        hintShowFrames = 100
        ensureAnimRunning()
        invalidate()
    }

    private fun generateQuestion() {
        celebrationManager.clear()
        val op = when (currentMode) {
            0 -> if (Random.nextBoolean()) "+" else "-"
            1 -> listOf("+", "-", "*").random()
            else -> listOf("+", "-", "*", "/").random()
        }

        var a = 0
        var b = 0
        
        when (op) {
            "+" -> {
                val range = (stage * 5 + 10).coerceAtMost(200)
                a = Random.nextInt(1, range)
                b = Random.nextInt(1, range)
                correctAnswer = a + b
            }
            "-" -> {
                val range = (stage * 5 + 15).coerceAtMost(200)
                a = Random.nextInt(10, range)
                b = Random.nextInt(1, a)
                correctAnswer = a - b
            }
            "*" -> {
                val rangeA = (stage / 3 + 5).coerceAtMost(20)
                val rangeB = (stage / 5 + 5).coerceAtMost(12)
                a = Random.nextInt(2, rangeA)
                b = Random.nextInt(2, rangeB)
                correctAnswer = a * b
            }
            "/" -> {
                val rangeB = (stage / 4 + 5).coerceAtMost(12)
                val rangeRes = (stage / 5 + 5).coerceAtMost(15)
                b = Random.nextInt(2, rangeB)
                val res = Random.nextInt(2, rangeRes)
                a = b * res
                correctAnswer = res
            }
        }

        question = "$a $op $b = ?"
        generateOptions()
        
        timerStart = System.currentTimeMillis()
        timeLeft = timerMax
        selectedOptionIdx = 0
        isReviewing = false
    }

    private fun generateOptions() {
        options.clear()
        options.add(correctAnswer)
        
        var attempts = 0
        while (options.size < 4 && attempts < 50) {
            attempts++
            val decoy = when (Random.nextInt(5)) {
                0 -> correctAnswer + 10
                1 -> correctAnswer - 10
                2 -> {
                    // Same last digit decoy: e.g. 42 -> 72
                    val offset = (Random.nextInt(1, 4) * 10) * (if (Random.nextBoolean()) 1 else -1)
                    correctAnswer + offset
                }
                3 -> {
                    // Off by 1 or 2, but maybe keep same last digit logic for higher stages
                    if (stage > 10 && Random.nextBoolean()) {
                         val offset = (Random.nextInt(4, 9) * 10) * (if (Random.nextBoolean()) 1 else -1)
                         correctAnswer + offset
                    } else {
                        val smallOffset = Random.nextInt(1, 4) * (if (Random.nextBoolean()) 1 else -1)
                        correctAnswer + smallOffset
                    }
                }
                else -> {
                    // Mix digits or swap
                    if (correctAnswer > 10) {
                        val tens = correctAnswer / 10
                        val ones = correctAnswer % 10
                        tens + ones * 10
                    } else {
                        correctAnswer + Random.nextInt(5, 15)
                    }
                }
            }
            
            if (decoy != correctAnswer && decoy >= 0 && !options.contains(decoy)) {
                options.add(decoy)
            }
        }
        var fallbackOffset = 1
        while (options.size < 4) {
            val candidate = (correctAnswer + fallbackOffset).coerceAtLeast(0)
            if (!options.contains(candidate)) {
                options.add(candidate)
            }
            fallbackOffset++
        }
        options.shuffle()
    }

    override val supportsRevive: Boolean get() = true
    override val canRevive: Boolean get() = gameOver

    override fun reviveGame(): Boolean {
        if (!gameOver) return false
        animHandler.removeCallbacks(nextQuestionRunnable)
        gameOver = false
        isReviewing = false
        isCorrect = false
        isPaused = false
        celebrationManager.clear()
        generateQuestion()
        ensureAnimRunning()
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
                return true
            }
            return super.onKeyDown(keyCode, event)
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
            keyCode in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_4 ||
            keyCode in KeyEvent.KEYCODE_NUMPAD_1..KeyEvent.KEYCODE_NUMPAD_4

        if (isPaused) return if (isGameplayKey) true else super.onKeyDown(keyCode, event)

        if (isReviewing) {
            if (isCorrect) return if (isGameplayKey) true else super.onKeyDown(keyCode, event)
            if (isInitialPress && (keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                keyCode == KeyEvent.KEYCODE_ENTER ||
                keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
                keyCode == KeyEvent.KEYCODE_SPACE ||
                keyCode == KeyEvent.KEYCODE_BUTTON_A)
            ) {
                endGame()
                return true
            }
            return if (isGameplayKey) true else super.onKeyDown(keyCode, event)
        }

        // Direct option selection with number keys 1, 2, 3, 4
        if (isInitialPress) {
            when (keyCode) {
                KeyEvent.KEYCODE_1, KeyEvent.KEYCODE_NUMPAD_1 -> {
                    if (options.size > 0) {
                        selectedOptionIdx = 0
                        checkAnswer()
                        invalidate()
                        return true
                    }
                }
                KeyEvent.KEYCODE_2, KeyEvent.KEYCODE_NUMPAD_2 -> {
                    if (options.size > 1) {
                        selectedOptionIdx = 1
                        checkAnswer()
                        invalidate()
                        return true
                    }
                }
                KeyEvent.KEYCODE_3, KeyEvent.KEYCODE_NUMPAD_3 -> {
                    if (options.size > 2) {
                        selectedOptionIdx = 2
                        checkAnswer()
                        invalidate()
                        return true
                    }
                }
                KeyEvent.KEYCODE_4, KeyEvent.KEYCODE_NUMPAD_4 -> {
                    if (options.size > 3) {
                        selectedOptionIdx = 3
                        checkAnswer()
                        invalidate()
                        return true
                    }
                }
            }
        }

        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_J -> if (selectedOptionIdx % 2 != 0) selectedOptionIdx--
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_D, KeyEvent.KEYCODE_L -> if (selectedOptionIdx % 2 == 0) selectedOptionIdx++
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_I -> if (selectedOptionIdx >= 2) selectedOptionIdx -= 2
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_K -> if (selectedOptionIdx < 2) selectedOptionIdx += 2
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_BUTTON_A -> if (isInitialPress) checkAnswer()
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
        MentalMathOptionsDialog.show(context) {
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
            if (isPaused) return true

            if (isReviewing) {
                if (isCorrect) return true
                endGame()
                return true
            }

            // Options layout (must match onDraw)
            val optW = 280f
            val optH = 120f
            val centerX = width / 2f
            val centerY = height / 2f + 150f
            
            val x = event.x
            val y = event.y

            for (i in 0 until 4) {
                val r = i / 2
                val c = i % 2
                val ox = centerX + (c - 0.5f) * (optW + 40f)
                val oy = centerY + (r - 0.5f) * (optH + 40f)
                
                if (x in (ox - optW/2)..(ox + optW/2) && y in (oy - optH/2)..(oy + optH/2)) {
                    selectedOptionIdx = i
                    checkAnswer()
                    invalidate()
                    return true
                }
            }
        }
        return super.onTouchEvent(event)
    }

    private fun checkAnswer() {
        if (isReviewing || gameOver || isPaused || selectedOptionIdx !in options.indices) return
        isCorrect = options[selectedOptionIdx] == correctAnswer
        isReviewing = true
        if (isCorrect) {
            score += (100 * stage) + (timeLeft / 100).toInt()
            val isNewHigh = ScoreManager.updateHighScore(context, gameKey, score, currentMode)
            if (isNewHigh) {
                best = score
                achievedNewHigh = true
            }
            currentVictoryWord = celebrationManager.getRandomVictoryWord(context, gameKey)
            SoundManager.playSuccess()
            
            animHandler.removeCallbacks(nextQuestionRunnable)
            animHandler.postDelayed(nextQuestionRunnable, 1500L)
        } else {
            SoundManager.playError()
        }
    }

    private fun endGame() {
        if (gameOver) return
        gameOver = true
        val isNewHigh = achievedNewHigh || (score > initialBest && score > 0)
        celebrationManager.startOutcome(
            width = width.toFloat(),
            height = height.toFloat(),
            isWin = isNewHigh,
            isNewHigh = isNewHigh,
            score = score,
            highScore = initialBest
        )
        ensureAnimRunning()
        onGameOver?.invoke(score)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (width <= 0 || height <= 0) return
        canvas.drawColor(GamePalette.BACKGROUND)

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
        canvas.drawText("$strStage: $stage", leftX, hudY, paint)
        
        paint.textAlign = Paint.Align.CENTER
        paint.color = Color.LTGRAY
        val modeStr = when (currentMode) {
            0 -> strModeEasy
            2 -> strModeHard
            else -> strModeNormal
        }
        val cleanMode = modeStr.substringAfter(":").substringAfter("：").trim().ifEmpty { modeStr }
        canvas.drawText("$strMode: $cleanMode", width / 2f, hudY, paint)

        paint.textAlign = Paint.Align.RIGHT
        paint.color = Color.WHITE
        canvas.drawText("$strScore: $score  $strBest: $best", rightX, hudY, paint)

        // Timer bar (cleanly below top HUD row, never colliding with hint)
        val timerTop = hudY + 28f
        val timerBottom = timerTop + 16f
        if (!isReviewing && !gameOver && !isPaused) {
            paint.style = Paint.Style.FILL
            paint.color = Color.parseColor("#1A2639")
            canvas.drawRoundRect(leftX, timerTop, rightX, timerBottom, 8f, 8f, paint)
            paint.color = if (timeLeft > 3000) Color.GREEN else Color.RED
            val barW = (rightX - leftX) * (timeLeft / timerMax.toFloat()).coerceIn(0f, 1f)
            if (barW > 0f) {
                canvas.drawRoundRect(leftX, timerTop, leftX + barW, timerBottom, 8f, 8f, paint)
            }
        }

        // Quick Hint (cleanly below timer bar)
        if (hintShowFrames > 0) {
            paint.textAlign = Paint.Align.LEFT
            paint.textSize = 26f
            paint.color = Color.WHITE
            paint.alpha = (hintShowFrames * 3).coerceAtMost(255)
            canvas.drawText(strMenuOptions, leftX, timerBottom + 36f, paint)
            paint.alpha = 255
        }

        // Only draw question and options if we're NOT showing a full-screen overlay (GameOver or Wrong Answer)
        val showOverlay = gameOver || (isReviewing && !isCorrect)
        if (!showOverlay && options.size >= 4) {
            // Question
            paint.color = Color.WHITE
            paint.textSize = 80f
            paint.textAlign = Paint.Align.CENTER
            canvas.drawText(question, width / 2f, height / 2f - 100f, paint)

            // Options
            val optW = 280f
            val optH = 120f
            val centerX = width / 2f
            val centerY = height / 2f + 150f
            
            for (i in 0 until 4) {
                val r = i / 2
                val c = i % 2
                val x = centerX + (c - 0.5f) * (optW + 40f)
                val y = centerY + (r - 0.5f) * (optH + 40f)
                
                val isSelected = (i == selectedOptionIdx)
                
                // Subtle pulse for selection
                val pulse = if (isSelected && !isReviewing) (Math.sin(System.currentTimeMillis() / 150.0).toFloat() * 5f) else 0f
                
                paint.style = Paint.Style.FILL
                paint.color = if (isSelected) Color.YELLOW else COLOR_OPTION_BG
                
                // Draw option box with bevel
                optionRect.set(x - optW/2 - pulse, y - optH/2 - pulse, x + optW/2 + pulse, y + optH/2 + pulse)
                canvas.drawRoundRect(optionRect, 20f, 20f, paint)
                
                // Highlight/Shadow
                paint.color = Color.argb(40, 255, 255, 255)
                canvas.drawRect(optionRect.left + 5, optionRect.top + 5, optionRect.right - 5, optionRect.top + 12, paint)
                
                paint.color = if (isSelected) Color.BLACK else Color.WHITE
                paint.textSize = 48f
                paint.textAlign = Paint.Align.CENTER
                
                // Text shadow
                if (!isSelected) {
                    paint.color = Color.BLACK
                    canvas.drawText(options[i].toString(), x + 2, y + 18f, paint)
                    paint.color = Color.WHITE
                }
                canvas.drawText(options[i].toString(), x, y + 16f, paint)
                
                if (isReviewing) {
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 8f
                    if (options[i] == correctAnswer) {
                        paint.color = Color.GREEN
                        paint.setShadowLayer(15f, 0f, 0f, Color.GREEN)
                        canvas.drawRoundRect(optionRect, 20f, 20f, paint)
                        paint.clearShadowLayer()
                    } else if (isSelected && !isCorrect) {
                        paint.color = Color.RED
                        paint.setShadowLayer(15f, 0f, 0f, Color.RED)
                        canvas.drawRoundRect(optionRect, 20f, 20f, paint)
                        paint.clearShadowLayer()
                    }
                }
            }
        }

        if (gameOver) {
            celebrationManager.draw(canvas)
            drawOverlay(canvas, strGameOver, "$strFinalScore: $score\n$strRestartHint")
        } else if (isReviewing && !isCorrect) {
            val title = "$strWrong $strAnswerWas $correctAnswer"
            drawOverlay(canvas, title, strFinishHint)
        }
    }

    companion object {
        private val COLOR_OPTION_BG = Color.parseColor("#333333")
    }

    private fun drawOverlay(canvas: Canvas, title: String, sub: String) {
        paint.color = GamePalette.OVERLAY
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.textAlign = Paint.Align.CENTER
        paint.color = Color.WHITE
        paint.textSize = 70f 
        canvas.drawText(title, width / 2f, height / 2f - 80f, paint)
        paint.textSize = 40f
        val lines = sub.split("\n")
        lines.forEachIndexed { i, s ->
            canvas.drawText(s, width / 2f, height / 2f + 40f + i * 50f, paint)
        }
    }
}
