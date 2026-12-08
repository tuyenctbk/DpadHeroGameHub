package com.tdpham.games.hangman

import android.content.Context
import android.graphics.*
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.KeyEvent
import android.view.View
import com.tdpham.games.common.GameEnvironment
import com.tdpham.games.common.GameView
import com.tdpham.games.common.ScoreManager
import com.tdpham.games.common.SoundManager
import com.tdpham.games.common.CelebrationManager
import com.tdpham.games.R
import java.util.*
import kotlin.math.max
import kotlin.math.min

class HangmanView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr), GameView {

    override var gameKey: String = "hangman"
    override var onGameOver: ((Int) -> Unit)? = null

    private val words = mapOf(
        "ANIMALS" to listOf("ELEPHANT", "GIRAFFE", "KANGAROO", "PENGUIN", "HAMSTER", "LEOPARD", "DOLPHIN"),
        "FRUITS" to listOf("PINEAPPLE", "BANANA", "WATERMELON", "STRAWBERRY", "ORANGE", "BLUEBERRY"),
        "COUNTRIES" to listOf("VIETNAM", "CANADA", "BRAZIL", "GERMANY", "JAPAN", "AUSTRALIA", "FRANCE"),
        "SPORTS" to listOf("FOOTBALL", "BASKETBALL", "TENNIS", "VOLLEYBALL", "CRICKET", "SWIMMING")
    )

    private var currentCategory = ""
    private var currentCategoryIndex = -1
    private var targetWord = ""
    private val PREFS_NAME = "hangman_settings"
    private val KEY_CATEGORY = "selected_category_index"
    private var hintShowFrames = 0
    private val usedWords = mutableSetOf<String>()
    private var guessedLetters = mutableSetOf<Char>()
    private var remainingAttempts = 6
    private var score = 0
    private var highScore = 0
    private var isGameOver = false
    private var isWin = false
    private var isPaused = true
    private var isInitialized = false

    private val celebrationManager = CelebrationManager()
    private val animHandler = Handler(Looper.getMainLooper())
    private val animRunnable = object : Runnable {
        override fun run() {
            var keepRunning = false
            if ((isGameOver || isWin) && celebrationManager.isActive()) {
                celebrationManager.update()
                keepRunning = true
            }
            if (hintShowFrames > 0) {
                hintShowFrames--
                if (hintShowFrames > 0) keepRunning = true
            }
            invalidate()
            if (keepRunning) {
                animHandler.postDelayed(this, 50)
            }
        }
    }

    private fun ensureAnimRunning() {
        if (((isGameOver || isWin) && celebrationManager.isActive()) || hintShowFrames > 0) {
            animHandler.removeCallbacks(animRunnable)
            animHandler.post(animRunnable)
        }
    }

    private val strCategory by lazy { context.getString(R.string.category_label) }
    private val strScore by lazy { context.getString(R.string.score_label) }
    private val strBest by lazy { context.getString(R.string.best_label) }
    private val strMenuOptions by lazy { context.getString(R.string.trex_press_menu_options) }
    private val strGameOver by lazy { context.getString(R.string.game_over) }
    private val strAnswerWas by lazy { context.getString(R.string.answer_was_label) }
    private val strRestartHint by lazy { context.getString(R.string.restart_hint) }
    private val strNextWordHint by lazy { context.getString(R.string.next_word_hint) }
    private val strGameHangman by lazy { context.getString(R.string.game_hangman) }
    private val strStartGame by lazy { context.getString(R.string.start_game) }

    private var currentVictoryWord = ""
    private var cursorRow = 0
    private var cursorCol = 0
    private val alphabet = ('A'..'Z').toList()
    private val random = Random()

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.MONOSPACE
    }

    private var bgType = GameEnvironment.BackgroundType.entries.random()
    private var isNight = random.nextBoolean()

    init {
        isFocusable = true
        isFocusableInTouchMode = true
    }

    override fun startGame() {
        if (isGameOver || isWin) return
        requestFocus()
        isPaused = false
        ensureAnimRunning()
        invalidate()
    }

    override fun pause() {
        isPaused = true
        animHandler.removeCallbacks(animRunnable)
        invalidate()
    }

    override fun resume() {
        requestFocus()
        if (isGameOver || isWin) {
            ensureAnimRunning()
            return
        }
        isPaused = false
        ensureAnimRunning()
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0 && !isInitialized) {
            val wasRunning = !isPaused && !isGameOver && !isWin
            resetGame()
            isInitialized = true
            if (wasRunning) {
                startGame()
            }
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        animHandler.removeCallbacksAndMessages(null)
    }

    override fun resetGame() {
        score = 0
        setupRound(startPaused = true)
    }

    private fun setupRound(startPaused: Boolean) {
        animHandler.removeCallbacks(animRunnable)
        // Load category from settings
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val selectedCat = prefs.getInt(KEY_CATEGORY, -1).coerceIn(-1, words.size - 1)

        // Collect all available words that haven't been used yet
        celebrationManager.clear()
        
        var availableWords = if (selectedCat == -1) {
            words.flatMap { (cat, wList) -> wList.map { cat to it } }
        } else {
            val catName = words.keys.toList()[selectedCat]
            words[catName]?.map { catName to it } ?: emptyList()
        }.filter { (_, word) -> word !in usedWords }

        // If all words are used, reset the history
        if (availableWords.isEmpty()) {
            usedWords.clear()
            availableWords = if (selectedCat == -1) {
                words.flatMap { (cat, wList) -> wList.map { cat to it } }
            } else {
                val catName = words.keys.toList()[selectedCat]
                words[catName]?.map { catName to it } ?: emptyList()
            }
        }

        // Randomly pick one
        val chosen = availableWords.random()
        val actualCatName = chosen.first
        currentCategoryIndex = words.keys.toList().indexOf(actualCatName).coerceAtLeast(0)
        
        val catKey = when(actualCatName) {
            "ANIMALS" -> R.string.cat_animals
            "FRUITS" -> R.string.cat_fruits
            "COUNTRIES" -> R.string.cat_countries
            "SPORTS" -> R.string.cat_sports
            else -> R.string.help
        }
        currentCategory = context.getString(catKey)
        targetWord = chosen.second
        usedWords.add(targetWord)

        guessedLetters.clear()
        remainingAttempts = 6
        isGameOver = false
        isWin = false
        isPaused = startPaused
        cursorRow = 0
        cursorCol = 0
        highScore = ScoreManager.getHighScore(context, gameKey, currentCategoryIndex)
        bgType = GameEnvironment.BackgroundType.entries.random()
        isNight = random.nextBoolean()
        
        hintShowFrames = 100
        ensureAnimRunning()
        invalidate()
    }

    override fun toggleSound(): Boolean = SoundManager.toggleSound()

    override val supportsRevive: Boolean get() = true
    override val canRevive: Boolean get() = isGameOver && !isWin

    override fun reviveGame(): Boolean {
        if (!isGameOver || isWin) return false
        isGameOver = false
        isPaused = false
        remainingAttempts = 3 // Give 3 extra attempts
        celebrationManager.clear()
        animHandler.removeCallbacks(animRunnable)
        SoundManager.playSuccess()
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
                if (isWin) {
                    setupRound(startPaused = false)
                } else {
                    resetGame()
                    startGame()
                }
                return true
            }
            return super.onKeyDown(keyCode, event)
        }
        if (isPaused) {
            if (isInitialPress && (keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                keyCode == KeyEvent.KEYCODE_ENTER ||
                keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
                keyCode == KeyEvent.KEYCODE_SPACE ||
                keyCode == KeyEvent.KEYCODE_BUTTON_A)
            ) {
                startGame(); return true
            }
            if (isInitialPress && (keyCode == KeyEvent.KEYCODE_MENU || keyCode == KeyEvent.KEYCODE_TAB)) {
                showOptions(); return true
            }
            return super.onKeyDown(keyCode, event)
        }

        // Direct letter typing A-Z
        if (keyCode in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z) {
            if (!isInitialPress) return true
            val typedChar = ('A' + (keyCode - KeyEvent.KEYCODE_A))
            if (typedChar !in guessedLetters) {
                val idx = alphabet.indexOf(typedChar)
                if (idx != -1) {
                    cursorRow = idx / 9
                    cursorCol = idx % 9
                    makeGuess()
                    invalidate()
                }
            }
            return true
        }

        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> {
                cursorRow = (cursorRow - 1 + 3) % 3
                val maxCol = if (cursorRow == 2) 7 else 8
                if (cursorCol > maxCol) cursorCol = maxCol
                SoundManager.playClick()
            }
            KeyEvent.KEYCODE_DPAD_DOWN -> {
                cursorRow = (cursorRow + 1) % 3
                val maxCol = if (cursorRow == 2) 7 else 8
                if (cursorCol > maxCol) cursorCol = maxCol
                SoundManager.playClick()
            }
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                val rowLen = if (cursorRow == 2) 8 else 9
                cursorCol = (cursorCol - 1 + rowLen) % rowLen
                SoundManager.playClick()
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                val rowLen = if (cursorRow == 2) 8 else 9
                cursorCol = (cursorCol + 1) % rowLen
                SoundManager.playClick()
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_BUTTON_A -> {
                if (isInitialPress) makeGuess()
            }
            KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_TAB -> {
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
        HangmanOptionsDialog.show(context) {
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
                if (isWin) setupRound(startPaused = false) else { resetGame(); startGame() }
                return true
            }
            if (isPaused) {
                startGame(); return true
            }

            // Keyboard layout (must match drawKeyboard)
            val topH = height * 0.45f
            val startY = topH + 30f
            val scale = min(1f, (width * 0.92f) / (9 * 90f + 8 * 15f))
            val kW = 90f * scale; val kH = 75f * scale; val s = 15f * scale
            val totalW = 9 * kW + 8 * s
            val sX = (width - totalW) / 2f
            
            val x = event.x
            val y = event.y

            if (x >= sX && x <= sX + totalW && y >= startY && y <= startY + 3 * (kH + s)) {
                val c = ((x - sX) / (kW + s)).toInt().coerceIn(0, 8)
                val r = ((y - startY) / (kH + s)).toInt().coerceIn(0, 2)
                
                cursorRow = r
                cursorCol = c
                makeGuess()
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun makeGuess() {
        val index = cursorRow * 9 + cursorCol
        if (index < alphabet.size) {
            val letter = alphabet[index]
            if (letter !in guessedLetters) {
                guessedLetters.add(letter)
                if (letter !in targetWord) {
                    remainingAttempts--
                    SoundManager.playError()
                    if (remainingAttempts == 0) {
                        isGameOver = true
                        celebrationManager.startOutcome(
                            width = width.toFloat(),
                            height = height.toFloat(),
                            isWin = false,
                            score = score,
                            highScore = highScore
                        )
                        ensureAnimRunning()
                        onGameOver?.invoke(score)
                    }
                } else {
                    SoundManager.playClick()
                    if (targetWord.all { it in guessedLetters }) {
                        isWin = true
                        currentVictoryWord = celebrationManager.getRandomVictoryWord(context, gameKey)
                        score += 10 + remainingAttempts
                        val oldBest = highScore
                        val isNewHigh = ScoreManager.updateHighScore(context, gameKey, score, currentCategoryIndex)
                        if (isNewHigh) highScore = score
                        celebrationManager.startOutcome(
                            width = width.toFloat(),
                            height = height.toFloat(),
                            isWin = true,
                            isNewHigh = isNewHigh,
                            score = score,
                            highScore = oldBest
                        )
                        ensureAnimRunning()
                        SoundManager.playSuccess()
                        onGameOver?.invoke(score)
                    }
                }
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        if (width <= 0 || height <= 0) return
        super.onDraw(canvas)
        
        GameEnvironment.draw(canvas, bgType, isNight = isNight, paint = paint)

        val padding = 100f
        val topH = height * 0.45f

        // Hangman gallows shifted cleanly below top HUD & Options hint
        drawHangman(canvas, padding, 152f, (topH - 185f).coerceAtLeast(160f))

        // Text
        paint.color = Color.WHITE
        paint.textSize = 40f
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText("$strCategory: $currentCategory", width / 2f + 150f, 100f, paint)

        paint.textSize = 70f
        val displayWord = targetWord.map { if (it in guessedLetters) it else '_' }.joinToString(" ")
        canvas.drawText(displayWord, width / 2f + 150f, topH / 2f + 50f, paint)

        drawKeyboard(canvas, topH + 30f)

        // HUD (explicit white/gold fill color after paint.reset()!)
        paint.reset()
        paint.isAntiAlias = true
        paint.typeface = Typeface.MONOSPACE
        paint.textSize = 34f
        paint.color = Color.WHITE
        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.LEFT
        val hudY = max(55f, height * 0.065f)
        val leftX = max(45f, width * 0.04f)
        val rightX = min(width - 45f, width * 0.96f)

        canvas.drawText("$strScore: $score", leftX, hudY, paint)
        paint.textAlign = Paint.Align.RIGHT
        paint.color = Color.parseColor("#FFD700")
        canvas.drawText("$strBest: $highScore", rightX, hudY, paint)

        // Quick Hint (Top/Left)
        if (hintShowFrames > 0) {
            paint.textAlign = Paint.Align.LEFT
            paint.textSize = 26f
            paint.color = Color.WHITE
            paint.alpha = (hintShowFrames * 3).coerceAtMost(255)
            canvas.drawText(strMenuOptions, leftX, hudY + 38f, paint)
            paint.alpha = 255
        }

        if (isGameOver || isWin) {
            celebrationManager.draw(canvas)
            
            if (isGameOver) drawOverlay(canvas, strGameOver, "$strAnswerWas: $targetWord\n$strScore: $score\n$strRestartHint")
            else drawOverlay(canvas, currentVictoryWord, "$strScore: $score\n$strNextWordHint")
        }
        else if (isPaused) drawOverlay(canvas, strGameHangman, strStartGame)
    }

    private fun drawHangman(canvas: Canvas, x: Float, y: Float, h: Float) {
        paint.color = Color.WHITE
        paint.strokeWidth = 8f
        paint.style = Paint.Style.STROKE
        canvas.drawLine(x, y + h, x + 200f, y + h, paint)
        canvas.drawLine(x + 50f, y + h, x + 50f, y, paint)
        canvas.drawLine(x + 50f, y, x + 150f, y, paint)
        canvas.drawLine(x + 150f, y, x + 150f, y + 40f, paint)

        val hX = x + 150f; val hY = y + 70f; val r = 30f
        if (remainingAttempts <= 5) canvas.drawCircle(hX, hY, r, paint)
        if (remainingAttempts <= 4) canvas.drawLine(hX, hY + r, hX, hY + r + 90f, paint)
        if (remainingAttempts <= 3) canvas.drawLine(hX, hY + r + 20f, hX - 40f, hY + r + 60f, paint)
        if (remainingAttempts <= 2) canvas.drawLine(hX, hY + r + 20f, hX + 40f, hY + r + 60f, paint)
        if (remainingAttempts <= 1) canvas.drawLine(hX, hY + r + 90f, hX - 40f, hY + r + 140f, paint)
        if (remainingAttempts == 0) canvas.drawLine(hX, hY + r + 90f, hX + 40f, hY + r + 140f, paint)
        paint.style = Paint.Style.FILL
    }

    private fun drawKeyboard(canvas: Canvas, startY: Float) {
        val scale = min(1f, (width * 0.92f) / (9 * 90f + 8 * 15f))
        val kW = 90f * scale; val kH = 75f * scale; val s = 15f * scale
        val totalW = 9 * kW + 8 * s
        val sX = (width - totalW) / 2f
        for (i in alphabet.indices) {
            val r = i / 9; val c = i % 9
            val x = sX + c * (kW + s); val y = startY + r * (kH + s)
            val letter = alphabet[i]
            val isSelected = (r == cursorRow && c == cursorCol)
            val isGuessed = (letter in guessedLetters)
            paint.color = if (isSelected) Color.YELLOW else if (isGuessed) Color.DKGRAY else Color.argb(180, 255, 255, 255)
            canvas.drawRoundRect(x, y, x + kW, y + kH, 10f * scale, 10f * scale, paint)
            paint.color = if (isSelected) Color.BLACK else if (isGuessed) Color.LTGRAY else Color.BLACK
            paint.textSize = 36f * scale; paint.textAlign = Paint.Align.CENTER
            paint.isFakeBoldText = isSelected
            canvas.drawText(letter.toString(), x + kW / 2f, y + kH / 2f + 12f * scale, paint)
            paint.isFakeBoldText = false
        }
    }

    private fun drawOverlay(canvas: Canvas, title: String, sub: String) {
        paint.color = Color.argb(200, 0, 0, 0)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.textAlign = Paint.Align.CENTER
        paint.color = Color.WHITE
        paint.textSize = 90f
        canvas.drawText(title, width / 2f, height / 2f - 30f, paint)
        
        paint.textSize = 35f
        val lines = sub.split("\n")
        lines.forEachIndexed { i, s ->
            canvas.drawText(s, width / 2f, height / 2f + 50f + i * 45f, paint)
        }
    }
}
