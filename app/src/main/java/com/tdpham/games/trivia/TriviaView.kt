package com.tdpham.games.trivia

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
import com.tdpham.games.common.GameView
import com.tdpham.games.common.HapticManager
import com.tdpham.games.common.ScoreManager
import com.tdpham.games.common.SoundManager
import kotlin.math.max
import kotlin.math.min

class TriviaView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr), GameView, TriviaEngine.TriviaEngineListener {

    override var gameKey: String = "trivia"
    override var onGameOver: ((Int) -> Unit)? = null

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val reusableRect = RectF()
    private val engine = TriviaEngine(context)

    private val strArenaDefault by lazy { context.getString(R.string.trivia_arena_default) }
    private val strGauntletCompleted by lazy { context.getString(R.string.trivia_gauntlet_completed) }
    private val strPlayAgain by lazy { context.getString(R.string.trivia_play_again) }

    // Focus state for TV D-Pad: 0..3 for options A..D, 4: 50:50, 5: Freeze, 6: Skip
    private var focusedIndex = 0
    private var selectedIndex = -1
    private var statusMessage = ""
    private var explanationText = ""
    private var timerFraction = 1f
    private var cachedBestScore = 0

    private val celebrationManager = CelebrationManager()
    private var isEndCelebration = false

    private val loopHandler = Handler(Looper.getMainLooper())
    private val loopRunnable = object : Runnable {
        override fun run() {
            if (isEndCelebration && celebrationManager.isActive()) {
                celebrationManager.update()
                invalidate()
                loopHandler.postDelayed(this, 33)
            } else {
                isEndCelebration = false
                invalidate()
            }
        }
    }

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        engine.listener = this
        resetGame()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        loopHandler.removeCallbacksAndMessages(null)
        engine.release()
        celebrationManager.clear()
    }

    override fun startGame() {
        requestFocus()
        if (isEndCelebration && celebrationManager.isActive()) {
            loopHandler.removeCallbacks(loopRunnable)
            loopHandler.post(loopRunnable)
        }
        invalidate()
    }

    override fun pause() {
        loopHandler.removeCallbacks(loopRunnable)
        engine.pause()
    }

    override fun resume() {
        requestFocus()
        engine.resume()
        if (isEndCelebration && celebrationManager.isActive()) {
            loopHandler.removeCallbacks(loopRunnable)
            loopHandler.post(loopRunnable)
        }
        invalidate()
    }

    override fun toggleSound(): Boolean = SoundManager.toggleSound()

    override fun resetGame() {
        loopHandler.removeCallbacks(loopRunnable)
        isEndCelebration = false
        celebrationManager.clear()
        focusedIndex = 0
        selectedIndex = -1
        explanationText = ""
        statusMessage = "LOADING GAUNTLET..."
        engine.startGauntlet(fetchFromApi = true)
        cachedBestScore = ScoreManager.getHighScore(context, gameKey, engine.categoryIndex)
        invalidate()
    }

    // --- TriviaEngineListener Callbacks ---

    override fun onEngineStateChanged(state: TriviaEngine.EngineState) {
        when (state) {
            TriviaEngine.EngineState.LOADING -> {
                statusMessage = "LOADING TRIVIA QUESTIONS..."
            }
            TriviaEngine.EngineState.QUESTION_ACTIVE -> {
                selectedIndex = -1
                explanationText = ""
                statusMessage = "QUESTION ${engine.currentIndex + 1} OF ${engine.activeQuestions.size}"
            }
            TriviaEngine.EngineState.ANSWER_REVEALED -> {
                // Handled in onAnswerEvaluated
            }
            TriviaEngine.EngineState.GAUNTLET_COMPLETED -> {
                statusMessage = "GAUNTLET COMPLETE!"
            }
            else -> {}
        }
        invalidate()
    }

    override fun onQuestionReady(question: TriviaQuestion, index: Int, total: Int) {
        statusMessage = "QUESTION ${index + 1} OF $total"
        timerFraction = 1f
        focusedIndex = 0
        invalidate()
    }

    override fun onTimerTick(remainingSeconds: Float, timeFraction: Float) {
        this.timerFraction = timeFraction
        invalidate()
    }

    override fun onAnswerEvaluated(
        isCorrect: Boolean,
        selectedIndex: Int,
        correctIndex: Int,
        pointsEarned: Int,
        currentScore: Int,
        streak: Int,
        explanation: String
    ) {
        this.selectedIndex = selectedIndex
        this.explanationText = explanation

        if (isCorrect) {
            HapticManager.vibrateSuccess(context)
            statusMessage = "CORRECT! +$pointsEarned PTS 🔥"
        } else {
            HapticManager.vibrateExplosion(context)
            statusMessage = if (selectedIndex == -1) "TIME'S UP! ⏰" else "INCORRECT! ❌"
        }
        invalidate()
    }

    override fun onLifelineUsed(type: TriviaEngine.LifelineType, eliminatedIndices: Set<Int>) {
        if (focusedIndex in 0..3 && eliminatedIndices.contains(focusedIndex)) {
            for (i in 0..3) {
                if (!eliminatedIndices.contains(i)) {
                    focusedIndex = i
                    break
                }
            }
        }
        HapticManager.vibrateClick(context)
        invalidate()
    }

    override fun onGauntletCompleted(
        finalScore: Int,
        correctCount: Int,
        totalQuestions: Int,
        isNewHighScore: Boolean
    ) {
        val oldBest = cachedBestScore
        cachedBestScore = ScoreManager.getHighScore(context, gameKey, engine.categoryIndex)
        if (correctCount >= totalQuestions / 2) {
            isEndCelebration = true
            val w = width.toFloat()
            val h = height.toFloat()
            celebrationManager.startOutcome(
                width = w,
                height = h,
                isWin = true,
                isNewHigh = isNewHighScore,
                score = finalScore,
                highScore = oldBest
            )
            loopHandler.removeCallbacks(loopRunnable)
            loopHandler.post(loopRunnable)
            HapticManager.vibrateSuccess(context)
        }
        onGameOver?.invoke(finalScore)
        invalidate()
    }

    // --- D-Pad Controller & Touch Input ---

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val isInitialPress = event == null || event.repeatCount == 0
        if (engine.state == TriviaEngine.EngineState.GAUNTLET_COMPLETED) {
            if (isInitialPress && (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER || keyCode == KeyEvent.KEYCODE_SPACE || keyCode == KeyEvent.KEYCODE_BUTTON_A)) {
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
            keyCode == KeyEvent.KEYCODE_BUTTON_X ||
            keyCode == KeyEvent.KEYCODE_BUTTON_Y ||
            keyCode == KeyEvent.KEYCODE_BUTTON_R1 ||
            keyCode == KeyEvent.KEYCODE_TAB
        if (engine.state != TriviaEngine.EngineState.QUESTION_ACTIVE) {
            return if (isGameplayKey) true else super.onKeyDown(keyCode, event)
        }

        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> {
                when (focusedIndex) {
                    2 -> focusedIndex = 0
                    3 -> focusedIndex = 1
                    4, 5, 6 -> focusedIndex = 2
                }
                SoundManager.playDpadMove()
                HapticManager.vibrateClick(context)
                invalidate()
                return true
            }
            KeyEvent.KEYCODE_DPAD_DOWN -> {
                when (focusedIndex) {
                    0 -> focusedIndex = 2
                    1 -> focusedIndex = 3
                    2, 3 -> focusedIndex = 4
                }
                SoundManager.playDpadMove()
                HapticManager.vibrateClick(context)
                invalidate()
                return true
            }
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                when (focusedIndex) {
                    1 -> focusedIndex = 0
                    3 -> focusedIndex = 2
                    5 -> focusedIndex = 4
                    6 -> focusedIndex = 5
                }
                SoundManager.playDpadMove()
                HapticManager.vibrateClick(context)
                invalidate()
                return true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                when (focusedIndex) {
                    0 -> focusedIndex = 1
                    2 -> focusedIndex = 3
                    4 -> focusedIndex = 5
                    5 -> focusedIndex = 6
                }
                SoundManager.playDpadMove()
                HapticManager.vibrateClick(context)
                invalidate()
                return true
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_BUTTON_A -> {
                if (isInitialPress) {
                    when (focusedIndex) {
                        in 0..3 -> {
                            if (!engine.eliminatedIndices.contains(focusedIndex)) {
                                SoundManager.playDpadSelect()
                                engine.evaluateAnswer(focusedIndex)
                            }
                        }
                        4 -> engine.use5050Lifeline()
                        5 -> engine.useFreezeLifeline()
                        6 -> engine.useSkipLifeline()
                    }
                }
                return true
            }
            KeyEvent.KEYCODE_BUTTON_X -> {
                if (isInitialPress) engine.use5050Lifeline()
                return true
            }
            KeyEvent.KEYCODE_BUTTON_Y -> {
                if (isInitialPress) engine.useFreezeLifeline()
                return true
            }
            KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_TAB -> {
                if (isInitialPress) engine.useSkipLifeline()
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
        if (event.action == MotionEvent.ACTION_DOWN) {
            performClick()
            val w = width.toFloat()
            val h = height.toFloat()
            val x = event.x
            val y = event.y

            if (engine.state == TriviaEngine.EngineState.GAUNTLET_COMPLETED) {
                resetGame()
                return true
            }

            if (engine.state != TriviaEngine.EngineState.QUESTION_ACTIVE) return true

            // Check options A, B, C, D
            val cardL = w * 0.08f
            val cardW = w * 0.84f
            val startY = h * 0.46f
            val optW = (cardW - 20f) / 2f
            val optH = h * 0.17f

            for (i in 0..3) {
                val row = i / 2
                val col = i % 2
                val ox = cardL + col * (optW + 20f)
                val oy = startY + row * (optH + 16f)
                val rect = RectF(ox, oy, ox + optW, oy + optH)
                if (rect.contains(x, y) && !engine.eliminatedIndices.contains(i)) {
                    focusedIndex = i
                    SoundManager.playDpadSelect()
                    engine.evaluateAnswer(i)
                    return true
                }
            }

            // Check lifelines
            val scale = (h / 720f).coerceIn(0.85f, 1.65f)
            val ly = h * 0.855f
            val btnW = w * 0.24f
            val btnH = (44f * scale).coerceIn(48f, 68f)
            val spacing = w * 0.04f
            val lStartX = (w - (3 * btnW + 2 * spacing)) / 2f

            for (i in 0..2) {
                val lx = lStartX + i * (btnW + spacing)
                val lRect = RectF(lx, ly, lx + btnW, ly + btnH)
                if (lRect.contains(x, y)) {
                    when (i) {
                        0 -> engine.use5050Lifeline()
                        1 -> engine.useFreezeLifeline()
                        2 -> engine.useSkipLifeline()
                    }
                    return true
                }
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0 || h <= 0) return

        // 1. Background
        paint.style = Paint.Style.FILL
        paint.color = COLOR_BG
        canvas.drawRect(0f, 0f, w, h, paint)

        // Radial ambient glow
        paint.color = COLOR_GLOW
        canvas.drawCircle(w * 0.5f, h * 0.45f, w * 0.45f, paint)

        // 2. Header
        drawHeader(canvas, w, h)

        if (engine.state == TriviaEngine.EngineState.GAUNTLET_COMPLETED) {
            drawSummaryCard(canvas, w, h)
        } else {
            // 3. Question Card & Timer Bar
            drawQuestionCard(canvas, w, h)

            // 4. Options A, B, C, D
            drawOptionCards(canvas, w, h)

            // 5. Lifelines Bottom Bar
            drawLifelines(canvas, w, h)
        }

        // 6. Celebration
        if (isEndCelebration) {
            celebrationManager.draw(canvas)
        }
    }

    private fun drawHeader(canvas: Canvas, w: Float, h: Float) {
        val scale = (h / 720f).coerceIn(0.85f, 1.65f)
        val hudTop = max(48f, h * 0.055f)
        val hudSub = hudTop + 26f * scale
        val leftX = max(44f, w * 0.045f)
        val rightX = min(w - 44f, w * 0.955f)

        paint.textAlign = Paint.Align.LEFT
        paint.textSize = 20f * scale
        paint.isFakeBoldText = true
        paint.color = Color.WHITE

        val catLabel = engine.currentQuestion?.category ?: strArenaDefault
        canvas.drawText(catLabel.uppercase(), leftX, hudTop, paint)

        paint.textSize = 15f * scale
        paint.color = COLOR_GOLD
        canvas.drawText(context.getString(R.string.hud_streak_format, engine.streak), leftX, hudSub, paint)

        // Center Status Banner
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 23f * scale
        paint.color = COLOR_CYAN
        canvas.drawText(statusMessage, w * 0.5f, hudTop + 6f * scale, paint)

        // Score Right
        paint.textAlign = Paint.Align.RIGHT
        paint.textSize = 21f * scale
        paint.color = COLOR_GREEN
        canvas.drawText(context.getString(R.string.hud_score_format, engine.score), rightX, hudTop, paint)

        paint.textSize = 15f * scale
        paint.color = Color.WHITE
        canvas.drawText(context.getString(R.string.hud_best_format, cachedBestScore), rightX, hudSub, paint)
    }

    private fun drawQuestionCard(canvas: Canvas, w: Float, h: Float) {
        val q = engine.currentQuestion ?: return
        val scale = (h / 720f).coerceIn(0.85f, 1.65f)
        val cardL = w * 0.08f
        val cardT = max(h * 0.155f, 110f)
        val cardW = w * 0.84f
        val cardH = h * 0.285f
        reusableRect.set(cardL, cardT, cardL + cardW, cardT + cardH)

        // Question card background
        paint.color = COLOR_QUESTION_BG
        canvas.drawRoundRect(reusableRect, 22f, 22f, paint)

        // Border
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3f
        paint.color = COLOR_QUESTION_BORDER
        canvas.drawRoundRect(reusableRect, 22f, 22f, paint)
        paint.style = Paint.Style.FILL

        // Timer Bar cleanly inset inside the rounded card corners
        if (!engine.isUntimed) {
            val inset = 22f
            val barW = ((cardW - inset * 2f) * timerFraction.coerceIn(0f, 1f)).coerceAtLeast(0f)
            reusableRect.set(cardL + inset, cardT + 10f, cardL + inset + barW, cardT + 19f)

            paint.color = when {
                engine.isTimerFrozen -> COLOR_CYAN
                timerFraction < 0.25f -> COLOR_RED
                timerFraction < 0.50f -> COLOR_YELLOW
                else -> COLOR_GREEN
            }
            if (barW > 1f) {
                canvas.drawRoundRect(reusableRect, 5f, 5f, paint)
            }
        }

        // Question text (TV-scaled for 10-foot living-room clarity)
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 23f * scale
        paint.color = Color.WHITE
        paint.isFakeBoldText = true

        val lines = wrapText(q.question, cardW * 0.88f, paint)
        val lineHeight = 31f * scale
        val totalTextH = lines.size * lineHeight
        val startY = cardT + (cardH - totalTextH) / 2f + 22f * scale
        for (i in lines.indices) {
            canvas.drawText(lines[i], w * 0.5f, startY + i * lineHeight, paint)
        }

        // Explanation text on Reveal
        if (engine.state == TriviaEngine.EngineState.ANSWER_REVEALED && explanationText.isNotEmpty()) {
            paint.textSize = 16f * scale
            paint.color = COLOR_EXPLANATION
            canvas.drawText("💡 $explanationText", w * 0.5f, cardT + cardH - 18f * scale, paint)
        }
    }

    private fun drawOptionCards(canvas: Canvas, w: Float, h: Float) {
        val q = engine.currentQuestion ?: return
        val scale = (h / 720f).coerceIn(0.85f, 1.65f)
        val cardL = w * 0.08f
        val cardW = w * 0.84f
        val startY = h * 0.46f
        val optW = (cardW - 20f) / 2f
        val optH = h * 0.17f

        for (i in 0..3) {
            val row = i / 2
            val col = i % 2
            val x = cardL + col * (optW + 20f)
            val y = startY + row * (optH + 16f)
            reusableRect.set(x, y, x + optW, y + optH)

            val isEliminated = engine.eliminatedIndices.contains(i)
            val isFocused = (focusedIndex == i && engine.state == TriviaEngine.EngineState.QUESTION_ACTIVE)
            val isSelected = (selectedIndex == i)
            val isCorrect = (q.correctIndex == i)
            val isRevealed = (engine.state == TriviaEngine.EngineState.ANSWER_REVEALED)

            // Card Color
            paint.color = when {
                isEliminated -> COLOR_OPT_ELIMINATED
                isRevealed && isCorrect -> COLOR_OPT_CORRECT_BG
                isRevealed && isSelected -> COLOR_OPT_WRONG_BG
                isFocused -> COLOR_OPT_FOCUSED_BG
                else -> COLOR_OPT_DEFAULT_BG
            }
            canvas.drawRoundRect(reusableRect, 18f, 18f, paint)

            // Focus / State Border
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = if (isFocused) 5f else 2f
            paint.color = when {
                isEliminated -> COLOR_OPT_ELIM_BORDER
                isRevealed && isCorrect -> COLOR_GREEN
                isRevealed && isSelected -> COLOR_RED
                isFocused -> COLOR_GOLD
                else -> COLOR_OPT_BORDER
            }
            canvas.drawRoundRect(reusableRect, 18f, 18f, paint)
            paint.style = Paint.Style.FILL

            if (isEliminated) continue

            // Badge (A, B, C, D)
            val badgeR = 19f * scale
            val badgeX = x + 28f * scale + badgeR * 0.35f
            val badgeY = y + optH / 2f
            paint.color = if (isFocused) COLOR_GOLD else COLOR_BADGE_BG
            canvas.drawCircle(badgeX, badgeY, badgeR, paint)

            paint.textAlign = Paint.Align.CENTER
            paint.textSize = 18f * scale
            paint.color = if (isFocused) Color.BLACK else Color.WHITE
            paint.isFakeBoldText = true
            val bFm = paint.fontMetrics
            canvas.drawText(OPTION_BADGES[i], badgeX, badgeY - (bFm.ascent + bFm.descent) / 2f, paint)

            // Option text
            paint.textAlign = Paint.Align.LEFT
            paint.textSize = 19f * scale
            paint.color = Color.WHITE
            val textLeft = badgeX + badgeR + 18f * scale
            val optText = if (i < q.options.size) q.options[i] else ""
            val optLines = wrapText(optText, (x + optW - textLeft - 18f).coerceAtLeast(100f), paint)
            val optLineH = 25f * scale
            val optStartY = y + (optH - optLines.size * optLineH) / 2f + 18f * scale

            for (l in optLines.indices) {
                canvas.drawText(optLines[l], textLeft, optStartY + l * optLineH, paint)
            }
        }
    }

    private fun drawLifelines(canvas: Canvas, w: Float, h: Float) {
        val scale = (h / 720f).coerceIn(0.85f, 1.65f)
        val y = h * 0.855f
        val btnW = w * 0.24f
        val btnH = (44f * scale).coerceIn(48f, 68f)
        val spacing = w * 0.04f
        val startX = (w - (3 * btnW + 2 * spacing)) / 2f

        for (i in 0..2) {
            val label = LIFELINE_LABELS[i]
            val isUsed = when (i) {
                0 -> engine.is5050Used
                1 -> engine.isFreezeUsed || engine.isUntimed
                else -> engine.isSkipUsed
            }
            val focusIdx = 4 + i
            val x = startX + i * (btnW + spacing)
            reusableRect.set(x, y, x + btnW, y + btnH)
            val isFocused = (focusedIndex == focusIdx && engine.state == TriviaEngine.EngineState.QUESTION_ACTIVE)

            paint.color = if (isUsed) COLOR_LIFELINE_USED else COLOR_LIFELINE_ACTIVE
            canvas.drawRoundRect(reusableRect, 16f, 16f, paint)

            if (isFocused && !isUsed) {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 4f
                paint.color = COLOR_GOLD
                canvas.drawRoundRect(reusableRect, 16f, 16f, paint)
                paint.style = Paint.Style.FILL
            }

            paint.textAlign = Paint.Align.CENTER
            paint.textSize = 17f * scale
            paint.color = if (isUsed) COLOR_LIFELINE_USED_TEXT else Color.WHITE
            paint.isFakeBoldText = true
            val fm = paint.fontMetrics
            val textY = y + btnH / 2f - (fm.ascent + fm.descent) / 2f
            canvas.drawText(label, x + btnW / 2f, textY, paint)
        }
    }

    private fun drawSummaryCard(canvas: Canvas, w: Float, h: Float) {
        val scale = (h / 720f).coerceIn(0.85f, 1.65f)
        val cardW = w * 0.64f
        val cardH = h * 0.64f
        val cardL = (w - cardW) / 2f
        val cardT = (h - cardH) / 2f
        reusableRect.set(cardL, cardT, cardL + cardW, cardT + cardH)

        paint.color = COLOR_SUMMARY_BG
        canvas.drawRoundRect(reusableRect, 28f, 28f, paint)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 4f
        paint.color = COLOR_GOLD
        canvas.drawRoundRect(reusableRect, 28f, 28f, paint)
        paint.style = Paint.Style.FILL

        paint.textAlign = Paint.Align.CENTER
        paint.isFakeBoldText = true

        paint.textSize = 34f * scale
        paint.color = COLOR_GOLD
        canvas.drawText(strGauntletCompleted, w * 0.5f, cardT + 68f * scale, paint)

        paint.textSize = 23f * scale
        paint.color = Color.WHITE
        canvas.drawText(context.getString(R.string.trivia_final_score, engine.score), w * 0.5f, cardT + 128f * scale, paint)

        paint.textSize = 19f * scale
        paint.color = COLOR_CYAN
        val totalQ = max(1, engine.activeQuestions.size)
        val accuracyPct = (engine.correctCount * 100) / totalQ
        canvas.drawText(context.getString(R.string.trivia_accuracy, engine.correctCount, totalQ, accuracyPct), w * 0.5f, cardT + 172f * scale, paint)

        val rankLabel = when {
            accuracyPct >= 90 -> "RANK: TRIVIA GRANDMASTER 👑"
            accuracyPct >= 70 -> "RANK: QUIZ CHAMPION 🏆"
            accuracyPct >= 50 -> "RANK: SHARP CONTENDER ⭐"
            else -> "RANK: ROOKIE CHALLENGER 🎯"
        }
        paint.textSize = 19f * scale
        paint.color = COLOR_GOLD
        canvas.drawText(rankLabel, w * 0.5f, cardT + 216f * scale, paint)

        // Play Again Button
        val btnW = (280f * scale).coerceAtMost(cardW * 0.7f)
        val btnH = (48f * scale).coerceIn(50f, 72f)
        val btnL = (w - btnW) / 2f
        val btnT = cardT + cardH - btnH - 28f * scale
        reusableRect.set(btnL, btnT, btnL + btnW, btnT + btnH)

        paint.color = COLOR_GREEN
        canvas.drawRoundRect(reusableRect, 28f, 28f, paint)

        paint.color = Color.BLACK
        paint.textSize = 20f * scale
        val fm = paint.fontMetrics
        canvas.drawText(strPlayAgain, w * 0.5f, btnT + btnH / 2f - (fm.ascent + fm.descent) / 2f, paint)
    }

    companion object {
        private val OPTION_BADGES = arrayOf("A", "B", "C", "D")
        private val LIFELINE_LABELS = arrayOf("50:50 ✂️", "FREEZE ❄️", "SKIP ⏩")

        private val COLOR_BG = Color.parseColor("#0A061C")
        private val COLOR_GLOW = Color.parseColor("#1A1140")
        private val COLOR_GOLD = Color.parseColor("#FFD700")
        private val COLOR_CYAN = Color.parseColor("#00E5FF")
        private val COLOR_GREEN = Color.parseColor("#00E676")
        private val COLOR_RED = Color.parseColor("#FF1744")
        private val COLOR_YELLOW = Color.parseColor("#FFD600")
        private val COLOR_QUESTION_BG = Color.parseColor("#16103A")
        private val COLOR_QUESTION_BORDER = Color.parseColor("#7C4DFF")
        private val COLOR_EXPLANATION = Color.parseColor("#FFCA28")
        private val COLOR_OPT_ELIMINATED = Color.parseColor("#0F0B24")
        private val COLOR_OPT_CORRECT_BG = Color.parseColor("#1B5E20")
        private val COLOR_OPT_WRONG_BG = Color.parseColor("#B71C1C")
        private val COLOR_OPT_FOCUSED_BG = Color.parseColor("#281C5C")
        private val COLOR_OPT_DEFAULT_BG = Color.parseColor("#1A1342")
        private val COLOR_OPT_ELIM_BORDER = Color.parseColor("#2A2055")
        private val COLOR_OPT_BORDER = Color.parseColor("#4A3B8C")
        private val COLOR_BADGE_BG = Color.parseColor("#6200EA")
        private val COLOR_LIFELINE_USED = Color.parseColor("#15112B")
        private val COLOR_LIFELINE_ACTIVE = Color.parseColor("#2D1B69")
        private val COLOR_LIFELINE_USED_TEXT = Color.parseColor("#666666")
        private val COLOR_SUMMARY_BG = Color.parseColor("#19103C")
    }

    private fun wrapText(text: String, maxWidth: Float, paint: Paint): List<String> {
        val words = text.split(" ")
        val lines = mutableListOf<String>()
        var currentLine = ""

        for (word in words) {
            val testLine = if (currentLine.isEmpty()) word else "$currentLine $word"
            if (paint.measureText(testLine) <= maxWidth) {
                currentLine = testLine
            } else {
                if (currentLine.isNotEmpty()) lines.add(currentLine)
                currentLine = word
            }
        }
        if (currentLine.isNotEmpty()) lines.add(currentLine)
        return lines
    }
}
