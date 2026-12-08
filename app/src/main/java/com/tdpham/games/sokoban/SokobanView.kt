package com.tdpham.games.sokoban

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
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

class SokobanView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr), GameView {
    override var gameKey: String = "sokoban"
    override var onGameOver: ((Int) -> Unit)? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    private val levels = listOf(
        // Level 1: Starter Warehouse (2 boxes)
        arrayOf(
            "########",
            "#      #",
            "# .$$  #",
            "#  @.  #",
            "#      #",
            "########"
        ),
        // Level 2: Cross Vault (4 boxes)
        arrayOf(
            "########",
            "#   .  #",
            "#  $   #",
            "# .$@$.#",
            "#  $   #",
            "#   .  #",
            "########"
        ),
        // Level 3: Center Stage (3 boxes)
        arrayOf(
            "#########",
            "#       #",
            "# . $ . #",
            "#  $@$  #",
            "#   .   #",
            "#       #",
            "#########"
        ),
        // Level 4: Master Warehouse (4 boxes)
        arrayOf(
            "  ##### ",
            "###   # ",
            "# .$. # ",
            "#  #  # ",
            "# $#$ # ",
            "#  @  # ",
            "# .$. # ",
            "###   # ",
            "  ##### "
        ),
        // Level 5: Grand Chamber (4 boxes)
        arrayOf(
            "#########",
            "#       #",
            "# . $ . #",
            "#  $#$  #",
            "# . @ . #",
            "#   $   #",
            "#       #",
            "#########"
        )
    )

    private var levelIndex = 0
    private var rows = 0
    private var cols = 0
    private lateinit var board: Array<CharArray>
    private var playerR = 0
    private var playerC = 0
    private var solved = false
    private var allLevelsDone = false
    private var best = 0
    private var pushes = 0
    private var totalPushesAllLevels = 0
    private var currentVictoryWord = ""
    private val celebrationManager = CelebrationManager()
    private val PREFS_NAME = "sokoban_settings"
    private val KEY_START_LEVEL = "start_level"
    private var hintShowFrames = 0

    // Cached string resources to avoid JNI AssetManager locks during onDraw
    private val strLevel by lazy { context.getString(R.string.level_label) }
    private val strPushes by lazy { context.getString(R.string.pushes_label) }
    private val strBest by lazy { context.getString(R.string.best_label) }
    private val strMenuOptions by lazy { context.getString(R.string.trex_press_menu_options) }
    private val strGridMastered by lazy { context.getString(R.string.grid_mastered_label) }
    private val strRestartHint by lazy { context.getString(R.string.sokoban_restart_hint) }
    private val strRestartHintShort by lazy { context.getString(R.string.restart_hint) }
    private val strPlayAgainHint by lazy { context.getString(R.string.play_again_hint) }

    private val handler = Handler(Looper.getMainLooper())
    private val animRunnable = object : Runnable {
        override fun run() {
            var keepRunning = false
            if ((solved || allLevelsDone) && celebrationManager.isActive()) {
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

    private fun ensureAnimRunning() {
        if (((solved || allLevelsDone) && celebrationManager.isActive()) || hintShowFrames > 0) {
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
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        levelIndex = (prefs.getInt(KEY_START_LEVEL, 1) - 1).coerceIn(0, levels.lastIndex)
        totalPushesAllLevels = 0
        allLevelsDone = false
        loadLevel(levelIndex)
        hintShowFrames = 100
        ensureAnimRunning()
    }

    private fun loadLevel(index: Int) {
        levelIndex = index.coerceIn(0, levels.lastIndex)
        celebrationManager.clear()
        val map = levels[levelIndex]
        rows = map.size
        cols = map[0].length
        board = Array(rows) { r -> map[r].toCharArray() }
        solved = false
        pushes = 0
        best = ScoreManager.getHighScore(context, gameKey, levelIndex)
        for (r in 0 until rows) for (c in 0 until cols) {
            if (board[r][c] == '@') {
                playerR = r
                playerC = c
            }
        }
        invalidate()
    }

    private fun restartCurrentLevel() {
        totalPushesAllLevels = (totalPushesAllLevels - pushes).coerceAtLeast(0)
        loadLevel(levelIndex)
    }

    private fun advanceOrRestart() {
        if (allLevelsDone) {
            resetGame()
            return
        }
        loadLevel(levelIndex + 1)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        handler.removeCallbacksAndMessages(null)
    }

    override val canRevive: Boolean get() = false

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val isInitialPress = event == null || event.repeatCount == 0
        if (solved || allLevelsDone) {
            if (isInitialPress && (keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                keyCode == KeyEvent.KEYCODE_ENTER ||
                keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
                keyCode == KeyEvent.KEYCODE_SPACE ||
                keyCode == KeyEvent.KEYCODE_BUTTON_A)
            ) {
                if (allLevelsDone) resetGame() else advanceOrRestart()
                return true
            }
            return super.onKeyDown(keyCode, event)
        }
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_I -> move(-1, 0)
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_K -> move(1, 0)
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_J -> move(0, -1)
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_D, KeyEvent.KEYCODE_L -> move(0, 1)
            KeyEvent.KEYCODE_R, KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_Y -> if (isInitialPress) restartCurrentLevel()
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
        SokobanOptionsDialog.show(context) {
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
            if (solved || allLevelsDone) {
                if (allLevelsDone) resetGame() else advanceOrRestart()
                return true
            }

            // Quadrant based moves
            val centerX = width / 2f
            val centerY = height / 2f
            val x = event.x
            val y = event.y

            if (Math.abs(x - centerX) > Math.abs(y - centerY)) {
                if (x > centerX) move(0, 1) else move(0, -1)
            } else {
                if (y > centerY) move(1, 0) else move(-1, 0)
            }
            invalidate()
            return true
        }
        return super.onTouchEvent(event)
    }

    private fun move(dr: Int, dc: Int) {
        if (solved || allLevelsDone) return
        val nr = playerR + dr
        val nc = playerC + dc
        if (nr !in 0 until rows || nc !in 0 until cols) return
        val next = board[nr][nc]
        if (next == '#') return
        if (next == '$' || next == '*') {
            val br = nr + dr
            val bc = nc + dc
            if (br !in 0 until rows || bc !in 0 until cols) return
            val beyond = board[br][bc]
            if (beyond == '#' || beyond == '$' || beyond == '*') return
            board[br][bc] = if (beyond == '.') '*' else '$'
            board[nr][nc] = if (next == '*') '.' else ' '
            pushes++
            totalPushesAllLevels++
            SoundManager.playScore()
        } else {
            SoundManager.playClick()
        }
        board[playerR][playerC] = if (board[playerR][playerC] == '+') '.' else ' '
        playerR = nr
        playerC = nc
        board[playerR][playerC] = if (board[playerR][playerC] == '.') '+' else '@'
        if (isSolved()) {
            solved = true
            currentVictoryWord = celebrationManager.getRandomVictoryWord(context, gameKey)
            val score = (5000 - totalPushesAllLevels * 5).coerceAtLeast(50)
            val oldBest = best
            if (levelIndex >= levels.lastIndex) {
                allLevelsDone = true
                val isNewHigh = ScoreManager.updateHighScore(context, gameKey, score, levelIndex)
                if (isNewHigh) best = score
                celebrationManager.startOutcome(
                    width = width.toFloat(),
                    height = height.toFloat(),
                    isWin = true,
                    isNewHigh = isNewHigh,
                    score = score,
                    highScore = oldBest
                )
                onGameOver?.invoke(score)
            } else {
                val isNewHigh = ScoreManager.updateHighScore(context, gameKey, score, levelIndex)
                if (isNewHigh) best = score
                celebrationManager.startOutcome(
                    width = width.toFloat(),
                    height = height.toFloat(),
                    isWin = true,
                    isNewHigh = isNewHigh,
                    score = score,
                    highScore = oldBest
                )
            }
            ensureAnimRunning()
            SoundManager.playSuccess()
        }
    }

    private fun isSolved(): Boolean {
        for (r in 0 until rows) for (c in 0 until cols) if (board[r][c] == '$') return false
        return true
    }

    override fun onDraw(canvas: Canvas) {
        if (width <= 0 || height <= 0) return
        canvas.drawColor(GamePalette.BACKGROUND)

        val cell = (width.coerceAtMost(height) / (maxOf(cols, rows) + 2)).toFloat()
        val left = (width - cols * cell) / 2f
        val top = (height - rows * cell) / 2f + 40f
        for (r in 0 until rows) for (c in 0 until cols) {
            val ch = board[r][c]
            val x = left + c * cell
            val y = top + r * cell
            paint.style = Paint.Style.FILL
            paint.color = when (ch) {
                '#' -> Color.DKGRAY
                '.', '+', '*' -> COLOR_GOAL_FLOOR
                else -> COLOR_FLOOR
            }
            canvas.drawRect(x + 2, y + 2, x + cell - 2, y + cell - 2, paint)
            when (ch) {
                '#' -> {
                    paint.color = Color.DKGRAY
                    canvas.drawRect(x + 2, y + 2, x + cell - 2, y + cell - 2, paint)
                    // Bevel for walls
                    paint.color = Color.WHITE
                    paint.alpha = 50
                    canvas.drawRect(x + 2, y + 2, x + cell * 0.4f, y + cell * 0.4f, paint)
                    paint.alpha = 255
                }
                '$', '*' -> {
                    paint.color = COLOR_CRATE
                    canvas.drawRect(x + cell * 0.2f, y + cell * 0.2f, x + cell * 0.8f, y + cell * 0.8f, paint)
                    // Bevel for crates
                    paint.color = Color.WHITE
                    paint.alpha = 100
                    canvas.drawRect(x + cell * 0.2f, y + cell * 0.2f, x + cell * 0.45f, y + cell * 0.45f, paint)
                    paint.alpha = 255
                }
                '@', '+' -> {
                    paint.color = COLOR_PLAYER
                    canvas.drawCircle(x + cell / 2, y + cell / 2, cell * 0.28f, paint)
                    // Simple face for player
                    paint.color = Color.WHITE
                    canvas.drawCircle(x + cell * 0.42f, y + cell * 0.45f, cell * 0.05f, paint)
                    canvas.drawCircle(x + cell * 0.58f, y + cell * 0.45f, cell * 0.05f, paint)
                }
            }
            if (ch == '.' || ch == '+' || ch == '*') {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 4f
                paint.color = Color.CYAN
                canvas.drawCircle(x + cell / 2, y + cell / 2, cell * 0.35f, paint)
            }
        }
        paint.reset()
        paint.isAntiAlias = true
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        paint.textSize = 34f
        paint.textAlign = Paint.Align.LEFT
        val hudY = max(55f, height * 0.065f)
        val leftX = max(45f, width * 0.04f)
        val rightX = min(width - 45f, width * 0.96f)

        canvas.drawText("$strLevel ${levelIndex + 1}/${levels.size}  $strPushes: $pushes", leftX, hudY, paint)
        paint.textAlign = Paint.Align.RIGHT
        canvas.drawText("$strBest: $best", rightX, hudY, paint)
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 30f
        val centerX = Math.round(width / 2f).toFloat()
        val textY = Math.round(top - 16f).toFloat()

        // Quick Hint (Top/Left)
        if (hintShowFrames > 0) {
            paint.textAlign = Paint.Align.LEFT
            paint.textSize = 26f
            paint.color = Color.WHITE
            paint.alpha = (hintShowFrames * 3).coerceAtMost(255)
            canvas.drawText(strMenuOptions, leftX, hudY + 40f, paint)
            paint.alpha = 255
            paint.textAlign = Paint.Align.CENTER
        }

        when {
            allLevelsDone -> {
                canvas.drawText(currentVictoryWord, centerX, textY, paint)
            }
            solved -> {
                canvas.drawText(
                    if (levelIndex >= levels.lastIndex) currentVictoryWord else strGridMastered,
                    centerX,
                    textY,
                    paint
                )
            }
            else -> {
                canvas.drawText(strRestartHint, centerX, textY, paint)
            }
        }

        if (solved || allLevelsDone) {
            celebrationManager.draw(canvas)
            
            if (allLevelsDone) {
                drawOverlay(canvas, currentVictoryWord, "$strPushes: $totalPushesAllLevels\n$strRestartHintShort")
            } else if (solved) {
                drawOverlay(canvas, strGridMastered, strPlayAgainHint)
            }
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

    companion object {
        private val COLOR_GOAL_FLOOR = Color.parseColor("#455A64")
        private val COLOR_FLOOR = Color.parseColor("#263238")
        private val COLOR_CRATE = Color.parseColor("#FFB300")
        private val COLOR_PLAYER = Color.parseColor("#66BB6A")
    }
}
