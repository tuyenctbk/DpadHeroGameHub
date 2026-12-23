package com.tdpham.games.wordquest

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

class WordQuestView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr), GameView {
    override var gameKey: String = "word_quest"
    override var onGameOver: ((Int) -> Unit)? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    private val allWords = listOf(
        "BRAIN", "STORM", "LIGHT", "SPACE", "GAMES", "PIXEL", "CLOCK", "POWER", "BOARD", "MUSIC",
        "HEART", "DREAM", "WORLD", "PILOT", "SHINE", "LEVEL", "TRACK", "STAGE", "MATCH", "BRICK",
        "POINT", "SNAKE", "ROBOT", "SUPER", "SOUND", "GUIDE", "QUICK", "FLASH", "TIMER", "SMART",
        "COLOR", "ROUND", "QUEST", "BRAVE", "CLEAR", "EARTH", "FINAL", "GREAT", "HOUSE", "IMAGE",
        "JOINT", "KNIFE", "LARGE", "MODEL", "NORTH", "OCEAN", "PLANT", "LASER", "TOUCH", "VALVE"
    ).map { it.uppercase() }.filter { it.length == 5 }

    private val natureWords = listOf(
        "OCEAN", "PLANT", "EARTH", "WORLD", "FIELD", "WATER", "BLOOM", "RIVER", "CLOUD", "STORM",
        "GRASS", "TREES", "LEAFY", "STONE", "BEACH", "CLIFF", "SUNNY", "RAINY", "WINDY", "FROST"
    ).map { it.uppercase() }.filter { it.length == 5 }

    private val techWords = listOf(
        "ROBOT", "PIXEL", "POWER", "CLOCK", "TIMER", "FLASH", "MODEL", "VALVE", "SPACE", "TRACK",
        "MOUSE", "BOARD", "LOGIC", "STACK", "MICRO", "CYBER", "CODEX", "SOUND", "AUDIO", "VIDEO"
    ).map { it.uppercase() }.filter { it.length == 5 }

    private var targetWord = ""
    private val guesses = mutableListOf<String>()
    private var currentGuess = ""
    private var gameOver = false
    private var won = false
    private var score = 0
    private var best = 0
    private var currentVictoryWord = ""
    private val celebrationManager = CelebrationManager()
    private val PREFS_NAME = "wordquest_settings"
    private val KEY_CATEGORY = "selected_category_index"
    private var currentCategoryIndex = 0
    private var hintShowFrames = 0
    private var isInitialized = false
    private val cellRect = RectF()
    private val keyRect = RectF()
    private val animHandler = Handler(Looper.getMainLooper())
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
                animHandler.postDelayed(this, 50)
            }
        }
    }

    private fun ensureAnimRunning() {
        if ((gameOver && celebrationManager.isActive()) || hintShowFrames > 0) {
            animHandler.removeCallbacks(animRunnable)
            animHandler.post(animRunnable)
        }
    }

    private val strScore by lazy { context.getString(R.string.score_label) }
    private val strBest by lazy { context.getString(R.string.best_label) }
    private val strCategory by lazy { context.getString(R.string.category_label) }
    private val strCatAll by lazy { context.getString(R.string.word_quest_category_all) }
    private val strCatNature by lazy { context.getString(R.string.word_quest_category_nature) }
    private val strCatTech by lazy { context.getString(R.string.word_quest_category_tech) }
    private val strMenuOptions by lazy { context.getString(R.string.trex_press_menu_options) }
    private val strOutOfTries by lazy { context.getString(R.string.out_of_tries) }
    private val strGameWordQuest by lazy { context.getString(R.string.game_word_quest) }
    private val strAnswerWas by lazy { context.getString(R.string.answer_was_label) }
    private val strRestartHint by lazy { context.getString(R.string.restart_hint) }

    private var cachedLayoutW = -1
    private var cachedLayoutH = -1
    private var cachedLayout: BoardLayout? = null

    private val usedKeys = mutableMapOf<Char, Int>() // 0:gray, 1:yellow, 2:green

    private val keyboard = arrayOf(
        "QWERTYUIOP",
        "ASDFGHJKL",
        "ZXCVBNM⌫"
    )
    private var keyR = 0
    private var keyC = 0

    init {
        isFocusable = true
        isFocusableInTouchMode = true
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        cachedLayout = null
        if (w > 0 && h > 0 && !isInitialized) {
            resetGame()
            isInitialized = true
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        animHandler.removeCallbacksAndMessages(null)
    }

    override fun startGame() {
        requestFocus()
        ensureAnimRunning()
    }

    override fun pause() {
        animHandler.removeCallbacks(animRunnable)
    }

    override fun resume() {
        requestFocus()
        ensureAnimRunning()
    }
    override fun toggleSound(): Boolean = SoundManager.toggleSound()

    override fun resetGame() {
        animHandler.removeCallbacks(animRunnable)
        // Load category from settings
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        currentCategoryIndex = prefs.getInt(KEY_CATEGORY, 0).coerceIn(0, 2)

        val wordList = when(currentCategoryIndex) {
            1 -> natureWords
            2 -> techWords
            else -> allWords
        }

        targetWord = wordList[Random.nextInt(wordList.size)]
        guesses.clear()
        currentGuess = ""
        usedKeys.clear()
        score = 0
        gameOver = false
        won = false
        celebrationManager.clear()
        best = ScoreManager.getHighScore(context, gameKey, currentCategoryIndex)
        keyR = 0
        keyC = 0
        
        hintShowFrames = 100
        ensureAnimRunning()
        invalidate()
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

        // Direct letter input from physical keyboard
        if (keyCode in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z) {
            if (!isInitialPress) return true
            val char = ('A' + (keyCode - KeyEvent.KEYCODE_A))
            if (currentGuess.length < 5) {
                currentGuess += char
                SoundManager.playClick()
                if (currentGuess.length == 5) {
                    submitGuess()
                }
                invalidate()
                return true
            }
        }

        if (keyCode == KeyEvent.KEYCODE_DEL || keyCode == KeyEvent.KEYCODE_FORWARD_DEL) {
            if (currentGuess.isNotEmpty()) {
                currentGuess = currentGuess.dropLast(1)
                SoundManager.playClick()
                invalidate()
                return true
            }
        }

        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> {
                keyR = (keyR - 1).coerceAtLeast(0)
                if (keyC >= keyboard[keyR].length) keyC = keyboard[keyR].length - 1
                SoundManager.playClick()
            }
            KeyEvent.KEYCODE_DPAD_DOWN -> {
                keyR = (keyR + 1).coerceAtMost(keyboard.size - 1)
                if (keyC >= keyboard[keyR].length) keyC = keyboard[keyR].length - 1
                SoundManager.playClick()
            }
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                keyC = (keyC - 1).coerceAtLeast(0)
                SoundManager.playClick()
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                keyC = (keyC + 1).coerceAtMost(keyboard[keyR].length - 1)
                SoundManager.playClick()
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_BUTTON_A -> {
                if (isInitialPress) selectKey()
            }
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
        WordQuestOptionsDialog.show(context) {
            resetGame()
        }
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private data class BoardLayout(
        val cellS: Float,
        val margin: Float,
        val startX: Float,
        val startY: Float,
        val keyS: Float,
        val keyM: Float,
        val kStartY: Float
    )

    private fun computeLayout(): BoardLayout {
        val existing = cachedLayout
        if (existing != null && cachedLayoutW == width && cachedLayoutH == height) return existing
        val w = width.toFloat().coerceAtLeast(1f)
        val h = height.toFloat().coerceAtLeast(1f)
        val topReserve = max(86f, h * 0.11f)
        val bottomMargin = max(20f, h * 0.03f)
        val availH = (h - topReserve - bottomMargin).coerceAtLeast(200f)
        val cellFromH = availH / 9.45f
        val cellFromW = (w * 0.88f) / 10.6f
        val cellS = min(84f, min(cellFromH, cellFromW / 0.72f)).coerceAtLeast(32f)
        val margin = (cellS * 0.12f).coerceIn(4f, 10f)
        val keyS = min(cellS * 0.75f, (w * 0.90f) / 11.2f).coerceAtLeast(28f)
        val keyM = (keyS * 0.12f).coerceIn(4f, 8f)
        val gridH = 6 * cellS + 5 * margin
        val kbH = 3 * keyS + 2 * keyM
        val gapBetween = (cellS * 0.42f).coerceIn(16f, 36f)
        val totalH = gridH + gapBetween + kbH
        val startY = topReserve + ((availH - totalH).coerceAtLeast(0f)) / 2f
        val startX = (w - (5 * cellS + 4 * margin)) / 2f
        val kStartY = startY + gridH + gapBetween
        val computed = BoardLayout(cellS, margin, startX, startY, keyS, keyM, kStartY)
        cachedLayoutW = width
        cachedLayoutH = height
        cachedLayout = computed
        return computed
    }

    override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
        if (event.action == android.view.MotionEvent.ACTION_DOWN) {
            performClick()
            if (gameOver) {
                resetGame()
                return true
            }

            val layout = computeLayout()
            val keyS = layout.keyS
            val keyM = layout.keyM
            val kStartY = layout.kStartY

            val x = event.x
            val y = event.y

            for (r in keyboard.indices) {
                val kRow = keyboard[r]
                val rowW = kRow.length * (keyS + keyM) - keyM
                val rowX = (width - rowW) / 2f
                for (c in kRow.indices) {
                    val kx = rowX + c * (keyS + keyM)
                    val ky = kStartY + r * (keyS + keyM)
                    
                    if (x >= kx && x <= kx + keyS && y >= ky && y <= ky + keyS) {
                        keyR = r
                        keyC = c
                        selectKey()
                        invalidate()
                        return true
                    }
                }
            }
        }
        return super.onTouchEvent(event)
    }

    private fun selectKey() {
        val key = keyboard[keyR][keyC]
        if (key == '⌫') {
            if (currentGuess.isNotEmpty()) currentGuess = currentGuess.dropLast(1)
            SoundManager.playClick()
        } else {
            if (currentGuess.length < 5) {
                currentGuess += key
                SoundManager.playClick()
                if (currentGuess.length == 5) {
                    submitGuess()
                }
            }
        }
    }

    private fun submitGuess() {
        if (gameOver || currentGuess.length != 5) return
        guesses.add(currentGuess)
        
        // Update keyboard colors
        for (i in currentGuess.indices) {
            val char = currentGuess[i]
            // Safety check for targetWord length
            val status = if (i < targetWord.length && char == targetWord[i]) 2 
                        else if (targetWord.contains(char)) 1 
                        else 0
            val currentStatus = usedKeys[char] ?: -1
            if (status > currentStatus) {
                usedKeys[char] = status
            }
        }

        if (currentGuess == targetWord) {
            won = true
            gameOver = true
            currentVictoryWord = celebrationManager.getRandomVictoryWord(context, gameKey)
            score = (6 - guesses.size + 1) * 1000
            val oldBest = best
            val isNewHigh = ScoreManager.updateHighScore(context, gameKey, score, currentCategoryIndex)
            if (isNewHigh) best = score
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
        } else if (guesses.size == 6) {
            gameOver = true
            celebrationManager.startOutcome(
                width = width.toFloat(),
                height = height.toFloat(),
                isWin = false,
                score = score,
                highScore = best
            )
            ensureAnimRunning()
            SoundManager.playError()
            onGameOver?.invoke(score)
        } else {
            SoundManager.playScore()
        }
        currentGuess = ""
    }

    override fun onDraw(canvas: Canvas) {
        if (width <= 0 || height <= 0) return
        canvas.drawColor(GamePalette.BACKGROUND)

        val layout = computeLayout()
        val cellS = layout.cellS
        val margin = layout.margin
        val startX = layout.startX
        val startY = layout.startY

        // Draw Guesses
        for (r in 0 until 6) {
            val word = if (r < guesses.size) guesses[r] else if (r == guesses.size) currentGuess else ""
            for (c in 0 until 5) {
                val char = if (c < word.length) word[c] else ' '
                val color = if (r < guesses.size) getCharColor(char, c, guesses[r]) else COLOR_CELL_EMPTY
                
                val x = startX + c * (cellS + margin)
                val y = startY + r * (cellS + margin)
                cellRect.set(x, y, x + cellS, y + cellS)
                
                // Draw cell with bevel
                paint.color = color
                canvas.drawRoundRect(cellRect, 10f, 10f, paint)
                
                // Bevel highlight
                paint.color = Color.argb(40, 255, 255, 255)
                canvas.drawRect(x + 5, y + 5, x + cellS - 5, y + 10, paint)

                if (char != ' ') {
                    // Subtle "pop" animation by slight scaling
                    val isCurrentChar = (r == guesses.size && c == word.length - 1)
                    val charScale = if (isCurrentChar) 1.18f else 1.0f
                    
                    paint.color = Color.WHITE
                    paint.textSize = cellS * 0.55f
                    paint.textAlign = Paint.Align.CENTER
                    
                    val textX = x + cellS / 2f
                    val textY = y + cellS / 2f + paint.textSize * 0.35f
                    
                    if (charScale > 1.0f) {
                        val charSave = canvas.save()
                        try {
                            canvas.scale(charScale, charScale, textX, textY)
                            paint.color = Color.BLACK
                            canvas.drawText(char.toString(), textX + 2, textY + 2, paint)
                            paint.color = Color.WHITE
                            canvas.drawText(char.toString(), textX, textY, paint)
                        } finally {
                            canvas.restoreToCount(charSave)
                        }
                    } else {
                        paint.color = Color.BLACK
                        canvas.drawText(char.toString(), textX + 2, textY + 2, paint)
                        paint.color = Color.WHITE
                        canvas.drawText(char.toString(), textX, textY, paint)
                    }
                } else {
                    // Empty cell border
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 2f
                    paint.color = Color.GRAY
                    canvas.drawRoundRect(cellRect, 10f, 10f, paint)
                    paint.style = Paint.Style.FILL
                }
            }
        }

        // Draw On-screen Keyboard
        val keyS = layout.keyS
        val keyM = layout.keyM
        val kStartY = layout.kStartY
        
        for (r in keyboard.indices) {
            val kRow = keyboard[r]
            val rowW = kRow.length * (keyS + keyM) - keyM
            val rowX = (width - rowW) / 2f
            for (c in kRow.indices) {
                val x = rowX + c * (keyS + keyM)
                val y = kStartY + r * (keyS + keyM)
                
                val isSelected = (r == keyR && c == keyC)
                val keyChar = kRow[c]
                val keyStatus = usedKeys[keyChar]
                
                // Selection Pulse
                val pulse = if (isSelected) (Math.sin(System.currentTimeMillis() / 150.0).toFloat() * 3f) else 0f
                keyRect.set(x - pulse, y - pulse, x + keyS + pulse, y + keyS + pulse)

                paint.color = when {
                    isSelected -> Color.YELLOW
                    keyStatus == 2 -> COLOR_GREEN
                    keyStatus == 1 -> COLOR_YELLOW
                    keyStatus == 0 -> COLOR_KEY_WRONG
                    else -> Color.GRAY
                }
                
                if (isSelected) {
                    paint.setShadowLayer(15f, 0f, 0f, Color.YELLOW)
                }
                canvas.drawRoundRect(keyRect, 8f, 8f, paint)
                paint.clearShadowLayer()
                
                paint.color = if (isSelected) Color.BLACK else Color.WHITE
                paint.textSize = keyS * 0.50f
                paint.textAlign = Paint.Align.CENTER
                canvas.drawText(kRow[c].toString(), keyRect.centerX(), keyRect.centerY() + paint.textSize * 0.34f, paint)
            }
        }

        // HUD
        paint.reset()
        paint.isAntiAlias = true
        paint.color = Color.WHITE
        paint.textSize = 30f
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
        val catStr = when (currentCategoryIndex) {
            1 -> strCatNature
            2 -> strCatTech
            else -> strCatAll
        }
        val cleanCat = catStr.substringAfter(":").substringAfter("：").trim().ifEmpty { catStr }
        canvas.drawText("$strCategory: $cleanCat", width / 2f, hudY, paint)

        // Quick Hint (Top/Left)
        if (hintShowFrames > 0) {
            paint.textAlign = Paint.Align.LEFT
            paint.textSize = 24f
            paint.color = Color.WHITE
            paint.alpha = (hintShowFrames * 3).coerceAtMost(255)
            canvas.drawText(strMenuOptions, leftX, hudY + 38f, paint)
            paint.alpha = 255
        }

        if (gameOver) {
            celebrationManager.draw(canvas)

            val title = if (won) currentVictoryWord else strOutOfTries
            val sub = if (won) "$strGameWordQuest: $targetWord" else "$strAnswerWas: $targetWord"
            drawOverlay(canvas, title, "$sub\n$strRestartHint")
        }
    }

    private fun getCharColor(char: Char, pos: Int, guess: String): Int {
        if (pos < targetWord.length && char == targetWord[pos]) return COLOR_GREEN
        
        // Count how many times this char appears in target word
        val targetCount = targetWord.count { it == char }
        if (targetCount == 0) return COLOR_CELL_WRONG

        // Count how many times it was already marked Green in this guess
        var greenCount = 0
        for (i in 0 until guess.length) {
            if (i < targetWord.length && guess[i] == char && targetWord[i] == char) greenCount++
        }

        // Count how many times it appeared BEFORE this position in the guess and was not Green
        var beforeCount = 0
        for (i in 0 until pos) {
            if (i < targetWord.length && guess[i] == char && targetWord[i] != char) beforeCount++
        }

        return if (greenCount + beforeCount < targetCount) {
            COLOR_YELLOW
        } else {
            COLOR_CELL_WRONG
        }
    }

    companion object {
        private val COLOR_CELL_EMPTY = Color.parseColor("#333333")
        private val COLOR_GREEN = Color.parseColor("#4CAF50")
        private val COLOR_YELLOW = Color.parseColor("#FFC107")
        private val COLOR_KEY_WRONG = Color.parseColor("#424242")
        private val COLOR_CELL_WRONG = Color.parseColor("#757575")
    }

    private fun drawOverlay(canvas: Canvas, title: String, sub: String) {
        paint.color = GamePalette.OVERLAY
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 70f
        paint.color = Color.WHITE
        canvas.drawText(title, width / 2f, height / 2f - 30f, paint)
        paint.textSize = 30f
        val lines = sub.split("\n")
        for (i in lines.indices) {
            canvas.drawText(lines[i], width / 2f, height / 2f + 40f + i * 40f, paint)
        }
    }
}
