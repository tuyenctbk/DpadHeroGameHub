package com.tdpham.games.spinball

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import com.tdpham.games.common.GamePalette
import com.tdpham.games.common.GameView
import com.tdpham.games.common.HapticManager
import com.tdpham.games.common.ScoreManager
import com.tdpham.games.common.SoundManager
import com.tdpham.games.common.CelebrationManager
import com.tdpham.games.R
import java.util.*
import kotlin.math.*

class SpinballView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr), GameView {

    companion object {
        private const val COLOR_FIRE_TRAIL = 0xFFFF5722.toInt()
        private const val COLOR_SAW_TEETH = 0xFFE64A19.toInt()
        private const val COLOR_RING_GLOW = 0x4400E5FF.toInt()
        private const val COLOR_LASER_BASE = 0xFF78909C.toInt()
        private const val COLOR_LASER_GLOW = 0xAAFF0000.toInt()
        private const val COLOR_FIRE_OUTER = 0xFFFF3D00.toInt()
        private const val COLOR_FIRE_INNER = 0xFFFFEA00.toInt()
        private const val COLOR_PLASMA_OUTER = 0xFFE040FB.toInt()
        private const val COLOR_PLASMA_INNER = 0xFF00E676.toInt()
        private const val COLOR_CYAN = 0xFF00E5FF.toInt()
        private const val COLOR_STAR_GOLD = 0xFFFFD600.toInt()
        private const val COLOR_STAR_RUBY = 0xFFE91E63.toInt()
        private const val MAX_TRAIL_PARTICLES = 60
    }

    override var gameKey: String = "spinball"
    override var onGameOver: ((Int) -> Unit)? = null
    private var isPaused = true
    private var isGameOver = false
    private var score = 0
    private var highScore = 0
    private var currentVictoryWord = ""
    private val celebrationManager = CelebrationManager()
    private val PREFS_NAME = "spinball_settings"
    private val KEY_DIFFICULTY = "difficulty_index"
    private var currentDifficultyIndex = 1
    private var hintShowFrames = 0

    // Physics constants
    private var radius = 300f
    private val ballRadius = 22f
    private val rotationSpeed = 5f
    private var currentRotation = 0f
    private val pressedKeys = mutableSetOf<Int>()

    // Ball properties
    private var ballX = 0f
    private var ballY = 0f
    private var ballVX = 5f
    private var ballVY = 5f

    enum class StarType { GOLD, RUBY, DIAMOND }
    data class StarItem(var x: Float, var y: Float, val type: StarType)
    enum class SpikeStyle { TRIANGLE, SAWBLADE, LASER }
    data class SpikeItem(val angle: Float, val style: SpikeStyle)
    data class TrailParticle(var x: Float, var y: Float, var vx: Float, var vy: Float, var alpha: Int, var color: Int, var size: Float)

    private val stars = mutableListOf<StarItem>()
    private val spikes = mutableListOf<SpikeItem>()
    private val trailParticles = mutableListOf<TrailParticle>()
    private var selectedBallType = 0
    private val KEY_BALL_TYPE = "selected_ball_type"
    private val random = Random()
    private val spikePath = Path()
    private val tempPath = Path()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strScore by lazy { context.getString(R.string.score_label) }
    private val strBest by lazy { context.getString(R.string.best_label) }
    private val strMenuOptions by lazy { context.getString(R.string.trex_press_menu_options) }
    private val strDiff1 by lazy { context.getString(R.string.spinball_difficulty_1) }
    private val strDiff2 by lazy { context.getString(R.string.spinball_difficulty_2) }
    private val strDiff3 by lazy { context.getString(R.string.spinball_difficulty_3) }
    private val strGameOver by lazy { context.getString(R.string.game_over) }
    private val strPaused by lazy { context.getString(R.string.paused) }
    private val strRestartHint by lazy { context.getString(R.string.restart_hint) }
    private val strResumeHint by lazy { context.getString(R.string.resume_hint) }

    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val animRunnable = object : Runnable {
        override fun run() {
            if (isGameOver && celebrationManager.isActive()) {
                celebrationManager.update()
                invalidate()
                mainHandler.postDelayed(this, 33)
            }
        }
    }
    private val updateRunnable = object : Runnable {
        override fun run() {
            if (!isPaused && !isGameOver) {
                update()
                invalidate()
                mainHandler.postDelayed(this, 16)
            }
        }
    }

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        resetGame()
        updateSpikePath()
    }

    private fun updateSpikePath() {
        spikePath.reset()
        val spikeLength = (radius * 0.12f).coerceIn(30f, 45f)
        val spikeWidth = (radius * 0.12f).coerceIn(30f, 45f) * 0.5f
        spikePath.moveTo(radius - spikeLength, -spikeWidth)
        spikePath.lineTo(radius, 0f)
        spikePath.lineTo(radius - spikeLength, spikeWidth)
        spikePath.close()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        radius = (min(w, h) / 2f - 110f).coerceAtLeast(180f)
        updateSpikePath()
    }

    private fun resetBall() {
        ballX = 0f
        ballY = 0f
        val angle = random.nextFloat() * 2 * PI.toFloat()
        val speed = when(currentDifficultyIndex) {
            0 -> 5.5f
            2 -> 10.0f
            else -> 7.8f
        }
        ballVX = cos(angle) * speed
        ballVY = sin(angle) * speed
    }

    private fun spawnItems() {
        stars.clear()
        spikes.clear()
        for (i in 0 until 5) {
            val angle = random.nextFloat() * 2 * PI.toFloat()
            val dist = random.nextFloat() * (radius - 50f)
            val type = when(random.nextInt(10)) {
                in 0..6 -> StarType.GOLD
                in 7..8 -> StarType.RUBY
                else -> StarType.DIAMOND
            }
            stars.add(StarItem(cos(angle) * dist, sin(angle) * dist, type))
        }
        for (i in 0 until 3) {
            val style = when(random.nextInt(3)) {
                0 -> SpikeStyle.TRIANGLE
                1 -> SpikeStyle.SAWBLADE
                else -> SpikeStyle.LASER
            }
            spikes.add(SpikeItem(random.nextFloat() * 360f, style))
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        pressedKeys.clear()
        mainHandler.removeCallbacksAndMessages(null)
    }

    override fun startGame() {
        requestFocus()
        isPaused = false
        isGameOver = false
        score = 0
        trailParticles.clear()
        resetBall()
        spawnItems()
        mainHandler.removeCallbacks(updateRunnable)
        mainHandler.post(updateRunnable)
    }

    override fun pause() {
        isPaused = true
        pressedKeys.clear()
        mainHandler.removeCallbacks(updateRunnable)
        mainHandler.removeCallbacks(animRunnable)
    }

    override fun resume() {
        requestFocus()
        if (isPaused && !isGameOver) {
            isPaused = false
            mainHandler.removeCallbacks(updateRunnable)
            mainHandler.post(updateRunnable)
        }
    }

    override fun resetGame() {
        // Load difficulty from settings
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        currentDifficultyIndex = prefs.getInt(KEY_DIFFICULTY, 1).coerceIn(0, 2)
        selectedBallType = prefs.getInt(KEY_BALL_TYPE, 0).coerceIn(0, 2)

        highScore = ScoreManager.getHighScore(context, gameKey, currentDifficultyIndex)
        hintShowFrames = 100
        isGameOver = false
        isPaused = true
        score = 0
        trailParticles.clear()
        celebrationManager.clear()
        mainHandler.removeCallbacks(updateRunnable)
        mainHandler.removeCallbacks(animRunnable)
        resetBall()
        spawnItems()
        invalidate()
    }

    override fun toggleSound(): Boolean {
        return SoundManager.toggleSound()
    }

    private fun update() {
        if (hintShowFrames > 0) hintShowFrames--
        if (pressedKeys.contains(KeyEvent.KEYCODE_DPAD_LEFT)) {
            currentRotation = (currentRotation - rotationSpeed) % 360f
        }
        if (pressedKeys.contains(KeyEvent.KEYCODE_DPAD_RIGHT)) {
            currentRotation = (currentRotation + rotationSpeed) % 360f
        }

        ballX += ballVX
        ballY += ballVY

        val distSq = ballX * ballX + ballY * ballY
        if (distSq > (radius - ballRadius).pow(2)) {
            // Collision with boundary
            val angleToBall = Math.toDegrees(atan2(ballY.toDouble(), ballX.toDouble())).toFloat()
            var normalizedAngle = (angleToBall - currentRotation) % 360
            if (normalizedAngle < 0) normalizedAngle += 360

            // Check spikes
            for (spike in spikes) {
                val diff = abs(normalizedAngle - spike.angle)
                if (diff < 15 || diff > 345) {
                    gameOver()
                    return
                }
            }

            // Simple bounce physics
            val normalX = ballX / sqrt(distSq)
            val normalY = ballY / sqrt(distSq)
            val dot = ballVX * normalX + ballVY * normalY
            ballVX -= 2 * dot * normalX
            ballVY -= 2 * dot * normalY

            // Add tiny random bounce perturbation to break repeating paths
            val bounceAngle = atan2(ballVY, ballVX) + (random.nextFloat() - 0.5f) * 0.15f
            val currentSpeed = sqrt(ballVX * ballVX + ballVY * ballVY)
            ballVX = cos(bounceAngle) * currentSpeed
            ballVY = sin(bounceAngle) * currentSpeed

            // Keep inside
            val scale = (radius - ballRadius) / sqrt(distSq)
            ballX *= scale
            ballY *= scale
            
            SoundManager.playClick()
            HapticManager.vibrateClick(context)
        }

        // Spawn fireball trail particles
        if (selectedBallType == 1 && random.nextFloat() < 0.4f && trailParticles.size < MAX_TRAIL_PARTICLES) {
            val vx = (random.nextFloat() - 0.5f) * 2f - ballVX * 0.2f
            val vy = (random.nextFloat() - 0.5f) * 2f - ballVY * 0.2f
            trailParticles.add(TrailParticle(ballX, ballY, vx, vy, 255, COLOR_FIRE_TRAIL, 8f + random.nextFloat() * 8f))
        }

        // Update trail particles
        val pIter = trailParticles.iterator()
        while (pIter.hasNext()) {
            val p = pIter.next()
            p.x += p.vx
            p.y += p.vy
            p.alpha -= 10
            if (p.alpha <= 0) {
                pIter.remove()
            }
        }

        // Star collection in rotated space
        val iterator = stars.iterator()
        var needsSpawn = false
        val rad = Math.toRadians(currentRotation.toDouble())
        val cosRot = cos(rad).toFloat()
        val sinRot = sin(rad).toFloat()
        while (iterator.hasNext()) {
            val star = iterator.next()
            val starScreenX = star.x * cosRot - star.y * sinRot
            val starScreenY = star.x * sinRot + star.y * cosRot
            
            val dx = ballX - starScreenX
            val dy = ballY - starScreenY
            if (dx * dx + dy * dy < (ballRadius + 28f).pow(2)) {
                iterator.remove()
                score += when(star.type) {
                    StarType.GOLD -> 10
                    StarType.RUBY -> 25
                    StarType.DIAMOND -> 50
                }
                SoundManager.playScore()
                HapticManager.vibrateScore(context)
                if (stars.isEmpty()) needsSpawn = true
            }
        }
        if (needsSpawn) spawnItems()
    }

    private fun gameOver() {
        if (isGameOver) return
        isPaused = true
        isGameOver = true
        SoundManager.playError()
        HapticManager.vibrateExplosion(context)
        val finalScore = score
        val oldBest = highScore
        val isNewHigh = ScoreManager.updateHighScore(context, gameKey, finalScore, currentDifficultyIndex)
        if (isNewHigh) {
            highScore = finalScore
            currentVictoryWord = celebrationManager.getRandomVictoryWord(context, "win_highscore")
        } else {
            currentVictoryWord = ""
        }
        celebrationManager.startOutcome(
            width = width.toFloat(),
            height = height.toFloat(),
            isNewHigh = isNewHigh,
            score = finalScore,
            highScore = oldBest
        )
        mainHandler.removeCallbacks(animRunnable)
        if (celebrationManager.isActive()) {
            mainHandler.post(animRunnable)
        }
        onGameOver?.invoke(finalScore)
    }

    override fun onDraw(canvas: Canvas) {
        if (width <= 0 || height <= 0) return

        super.onDraw(canvas)
        val now = System.currentTimeMillis()
        
        val centerY = height / 2f + 25f
        val baseSaveCount = canvas.save()
        try {
            canvas.translate(width / 2f, centerY)

        // Draw Boundary with subtle breathing neon glow effect
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 16f
        paint.color = COLOR_RING_GLOW
        paint.alpha = (56 + (28f * sin(now / 360.0)).toInt()).coerceIn(28, 96)
        canvas.drawCircle(0f, 0f, radius, paint)
        paint.alpha = 255
        paint.strokeWidth = 6f
        paint.color = Color.WHITE
        canvas.drawCircle(0f, 0f, radius, paint)

        // Draw Spikes (Rotating with currentRotation)
        val spikesSave = canvas.save()
        try {
            canvas.rotate(currentRotation)
            for (i in 0 until spikes.size) {
                val spike = spikes[i]
                val spikeSave = canvas.save()
                try {
                    canvas.rotate(spike.angle)
                    when (spike.style) {
                        SpikeStyle.SAWBLADE -> {
                            paint.style = Paint.Style.FILL
                            paint.color = COLOR_FIRE_TRAIL
                            canvas.drawCircle(radius - 12f, 0f, 22f, paint)
                            paint.color = COLOR_SAW_TEETH
                            val teethCount = 8
                            val timeAngle = (now / 4L) % 360f
                            val bladeSave = canvas.save()
                            try {
                                canvas.translate(radius - 12f, 0f)
                                canvas.rotate(timeAngle)
                                for (t in 0 until teethCount) {
                                    val toothSave = canvas.save()
                                    try {
                                        canvas.rotate(t * (360f / teethCount))
                                        tempPath.reset()
                                        tempPath.moveTo(0f, -22f)
                                        tempPath.lineTo(10f, -30f)
                                        tempPath.lineTo(0f, -26f)
                                        tempPath.close()
                                        canvas.drawPath(tempPath, paint)
                                    } finally {
                                        canvas.restoreToCount(toothSave)
                                    }
                                }
                            } finally {
                                canvas.restoreToCount(bladeSave)
                            }
                        }
                        SpikeStyle.LASER -> {
                            paint.style = Paint.Style.FILL
                            paint.color = COLOR_LASER_BASE
                            tempPath.reset()
                            tempPath.moveTo(radius - 22f, -14f)
                            tempPath.lineTo(radius, -14f)
                            tempPath.lineTo(radius, 14f)
                            tempPath.lineTo(radius - 22f, 14f)
                            tempPath.close()
                            canvas.drawPath(tempPath, paint)
                            paint.color = Color.RED
                            canvas.drawCircle(radius - 16f, 0f, 6f, paint)
                            paint.strokeCap = Paint.Cap.ROUND
                            paint.color = COLOR_LASER_GLOW
                            paint.strokeWidth = 14f
                            canvas.drawLine(radius - 16f, 0f, radius - 65f, 0f, paint)
                            paint.color = Color.WHITE
                            paint.strokeWidth = 6f
                            canvas.drawLine(radius - 16f, 0f, radius - 65f, 0f, paint)
                            paint.strokeCap = Paint.Cap.BUTT
                        }
                        else -> {
                            paint.style = Paint.Style.FILL
                            paint.color = Color.RED
                            canvas.drawPath(spikePath, paint)
                        }
                    }
                } finally {
                    canvas.restoreToCount(spikeSave)
                }
            }
        } finally {
            canvas.restoreToCount(spikesSave)
        }

        // Draw Stars (Rotating with currentRotation so they move along when player rotates circle!)
        val starsSave = canvas.save()
        try {
            canvas.rotate(currentRotation)
            for (i in 0 until stars.size) {
                drawStarItem(canvas, stars[i])
            }
        } finally {
            canvas.restoreToCount(starsSave)
        }

        // Draw Ball
        when (selectedBallType) {
            1 -> { // Fireball with spark trail
                for (p in trailParticles) {
                    paint.style = Paint.Style.FILL
                    paint.color = p.color
                    paint.alpha = p.alpha.coerceIn(0, 255)
                    canvas.drawCircle(p.x, p.y, p.size, paint)
                }
                paint.alpha = 255
                paint.color = COLOR_FIRE_OUTER
                canvas.drawCircle(ballX, ballY, ballRadius + 2f, paint)
                paint.color = COLOR_FIRE_INNER
                canvas.drawCircle(ballX, ballY, ballRadius * 0.7f, paint)
                paint.color = Color.WHITE
                canvas.drawCircle(ballX, ballY, ballRadius * 0.3f, paint)
            }
            2 -> { // Plasma pulse
                val pulse = (1.0f + 0.15f * sin(now / 80.0).toFloat())
                val size = ballRadius * pulse
                paint.style = Paint.Style.FILL
                paint.color = COLOR_PLASMA_OUTER
                canvas.drawCircle(ballX, ballY, size, paint)
                paint.color = COLOR_PLASMA_INNER
                canvas.drawCircle(ballX, ballY, size * 0.6f, paint)
                paint.color = Color.WHITE
                canvas.drawCircle(ballX, ballY, size * 0.25f, paint)
            }
            else -> { // Neon Classic
                paint.style = Paint.Style.FILL
                paint.color = COLOR_CYAN
                canvas.drawCircle(ballX, ballY, ballRadius, paint)
                paint.color = Color.WHITE
                canvas.drawCircle(ballX, ballY, ballRadius * 0.4f, paint)
            }
        }

        // Score & Mode HUD
        paint.reset()
        paint.isAntiAlias = true
        paint.color = Color.WHITE
        paint.textSize = 34f
        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.CENTER
        
        val topScreenY = -centerY
        val hudScoreY = (topScreenY + 54f).coerceAtMost(-radius - 50f)
        canvas.drawText("$strScore: $score  $strBest: $highScore", 0f, hudScoreY, paint)
        
        paint.textSize = 24f
        paint.color = Color.LTGRAY
        val modeStr = when(currentDifficultyIndex) {
            0 -> strDiff1
            2 -> strDiff3
            else -> strDiff2
        }
        canvas.drawText(modeStr, 0f, hudScoreY + 34f, paint)

        // Quick Hint (Top/Left)
        if (hintShowFrames > 0) {
            paint.textAlign = Paint.Align.LEFT
            paint.textSize = 24f
            paint.color = Color.WHITE
            paint.alpha = (hintShowFrames * 3).coerceAtMost(255)
            canvas.drawText(strMenuOptions, -width/2f + 40f, topScreenY + 54f, paint)
            paint.alpha = 255
        }
    } finally {
        canvas.restoreToCount(baseSaveCount)
    }

        if (isGameOver || isPaused) {
            val title = if (isGameOver) (if (currentVictoryWord.isNotEmpty()) currentVictoryWord else strGameOver) else strPaused
            val sub = if (isGameOver) "$strScore: $score\n$strRestartHint" else strResumeHint
            
            if (isGameOver) {
                celebrationManager.draw(canvas)
            }
            
            drawOverlay(canvas, title, sub)
        }
    }

    private fun drawStarItem(canvas: Canvas, star: StarItem) {
        val color = when(star.type) {
            StarType.GOLD -> COLOR_STAR_GOLD
            StarType.RUBY -> COLOR_STAR_RUBY
            StarType.DIAMOND -> COLOR_CYAN
        }
        paint.color = color
        paint.style = Paint.Style.FILL
        
        val cx = star.x
        val cy = star.y
        val outerRadius = 20f
        val innerRadius = 9f
        tempPath.reset()
        for (i in 0 until 10) {
            val r = if (i % 2 == 0) outerRadius else innerRadius
            val angle = i * PI.toFloat() / 5f - PI.toFloat() / 2f
            val x = cx + cos(angle) * r
            val y = cy + sin(angle) * r
            if (i == 0) tempPath.moveTo(x, y) else tempPath.lineTo(x, y)
        }
        tempPath.close()
        canvas.drawPath(tempPath, paint)
        
        paint.color = Color.WHITE
        canvas.drawCircle(cx, cy, 4.5f, paint)
    }

    private fun drawOverlay(canvas: Canvas, title: String, sub: String) {
        paint.style = Paint.Style.FILL
        paint.alpha = 255
        paint.color = GamePalette.OVERLAY
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.textAlign = Paint.Align.CENTER
        paint.color = Color.WHITE
        paint.textSize = 80f
        canvas.drawText(title, width / 2f, height / 2f - 30f, paint)
        paint.textSize = 35f
        var yOffset = height / 2f + 50f
        var lineStart = 0
        val len = sub.length
        while (lineStart <= len) {
            val nl = sub.indexOf('\n', lineStart)
            val lineEnd = if (nl == -1) len else nl
            if (lineEnd > lineStart) {
                canvas.drawText(sub, lineStart, lineEnd, width / 2f, yOffset, paint)
            }
            yOffset += 45f
            if (nl == -1) break
            lineStart = nl + 1
        }
    }

    override val supportsRevive: Boolean get() = true
    override val canRevive: Boolean get() = isGameOver

    override fun reviveGame(): Boolean {
        if (!isGameOver) return false
        isGameOver = false
        isPaused = false
        resetBall()
        spikes.clear()
        celebrationManager.clear()
        mainHandler.removeCallbacks(updateRunnable)
        mainHandler.post(updateRunnable)
        SoundManager.playSuccess()
        invalidate()
        return true
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (isGameOver) {
            if (event != null && event.repeatCount > 0) return true
            if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                keyCode == KeyEvent.KEYCODE_ENTER ||
                keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
                keyCode == KeyEvent.KEYCODE_SPACE ||
                keyCode == KeyEvent.KEYCODE_BUTTON_A
            ) {
                resetGame()
                startGame()
                return true
            }
            return super.onKeyDown(keyCode, event)
        }
        if (isPaused) {
            if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                keyCode == KeyEvent.KEYCODE_ENTER ||
                keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
                keyCode == KeyEvent.KEYCODE_SPACE ||
                keyCode == KeyEvent.KEYCODE_BUTTON_A
            ) {
                if (event != null && event.repeatCount > 0) return true
                resume()
                return true
            }
            return super.onKeyDown(keyCode, event)
        }

        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_BUTTON_L1 -> {
                pressedKeys.add(KeyEvent.KEYCODE_DPAD_LEFT)
                return true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_D, KeyEvent.KEYCODE_BUTTON_R1 -> {
                pressedKeys.add(KeyEvent.KEYCODE_DPAD_RIGHT)
                return true
            }
            KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_TAB, KeyEvent.KEYCODE_O -> {
                showOptions()
                return true
            }
            KeyEvent.KEYCODE_VOLUME_MUTE -> {
                toggleSound()
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_BUTTON_L1 -> pressedKeys.remove(KeyEvent.KEYCODE_DPAD_LEFT)
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_D, KeyEvent.KEYCODE_BUTTON_R1 -> pressedKeys.remove(KeyEvent.KEYCODE_DPAD_RIGHT)
            else -> pressedKeys.remove(keyCode)
        }
        return super.onKeyUp(keyCode, event)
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

    private fun showOptions() {
        pause()
        SpinballOptionsDialog.show(context) {
            resetGame()
        }
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_MOVE || event.action == MotionEvent.ACTION_DOWN) {
            if (event.action == MotionEvent.ACTION_DOWN) {
                performClick()
                if (isGameOver) {
                    resetGame()
                    startGame()
                    return true
                }
                if (isPaused) {
                    resume()
                    return true
                }
            }
            
            // Mouse/Touch controls: Rotate shield towards touch angle
            val dx = event.x - width / 2f
            val dy = event.y - height / 2f
            val angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
            currentRotation = angle
            invalidate()
            return true
        }
        return super.onTouchEvent(event)
    }
}
