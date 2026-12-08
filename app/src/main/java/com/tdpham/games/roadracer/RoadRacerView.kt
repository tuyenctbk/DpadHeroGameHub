package com.tdpham.games.roadracer

import android.content.Context
import android.graphics.*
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

class RoadRacerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr), GameView {

    override var gameKey: String = "road_racer"
    override var onGameOver: ((Int) -> Unit)? = null

    private var score = 0
    private var highScore = 0
    private var isGameOver = false
    private var isPaused = true
    private var currentVictoryWord = ""
    private val celebrationManager = CelebrationManager()
    private val PREFS_NAME = "roadracer_settings"
    private val KEY_DENSITY = "traffic_density_index"
    private var trafficDensity = 1 // 0: Low, 1: Normal, 2: High
    private var hintShowFrames = 0
    private var isInitialized = false
    private var gameSpeed = 10f
    
    private val playerWidth = 80f
    private val playerHeight = 140f
    private var playerLane = 1 // 0, 1, 2

    private val obstacles = mutableListOf<Obstacle>()
    private val random = Random()
    private var nextObstacleTimer = 0f
    
    private var roadOffset = 0f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val playerRect = RectF()
    private val obsRect = RectF()
    private var cachedThemeScene: Scene? = null
    private var cachedThemeNight = false
    private var cachedTheme: RoadTheme? = null

    private val strScore by lazy { context.getString(R.string.score_label) }
    private val strLevel by lazy { context.getString(R.string.level_label) }
    private val strBest by lazy { context.getString(R.string.best_label) }
    private val strMenuOptions by lazy { context.getString(R.string.trex_press_menu_options) }
    private val strCrashed by lazy { context.getString(R.string.crashed_label) }
    private val strFinalScore by lazy { context.getString(R.string.final_score_label) }
    private val strRestartHint by lazy { context.getString(R.string.restart_hint) }
    private val strGameRoadRacer by lazy { context.getString(R.string.game_road_racer) }
    private val strPaused by lazy { context.getString(R.string.paused) }
    private val strStartGame by lazy { context.getString(R.string.start_game) }
    private val strResumeHint by lazy { context.getString(R.string.resume_hint) }

    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private val animRunnable = object : Runnable {
        override fun run() {
            if (isGameOver && celebrationManager.isActive()) {
                celebrationManager.update()
                invalidate()
                handler.postDelayed(this, 50)
            }
        }
    }
    private val gameLoop = object : Runnable {
        override fun run() {
            if (!isGameOver && !isPaused) {
                update()
                invalidate()
                if (!isGameOver && !isPaused) {
                    handler.postDelayed(this, 16)
                }
            }
        }
    }

    // Environment
    private var isNightMode = false
    private var currentScene = Scene.FIELD
    private var currentWeather = GameEnvironment.WeatherType.NONE
    private var lastThemeToggle = 0
    private val particles = mutableListOf<GameEnvironment.Particle>()

    enum class Scene { FIELD, CITY, DESERT, SNOWY_MTN }
    enum class ObstacleType { CAR, TRUCK, CONE, OIL_SPILL, POTHOLE, BARRIER, AMBULANCE, COW, DEER, SHEEP }
    data class Obstacle(
        val lane: Int,
        var y: Float,
        val type: ObstacleType,
        val variant: Int = 0,
        var animalX: Float = -999f,
        var animalDir: Float = 1f
    )
    data class RoadTheme(val roadColor: Int, val sideColor: Int, val dashColor: Int, val carColors: List<Int>)

    private val drawPath = Path()

    init {
        isFocusable = true
        isFocusableInTouchMode = true
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0 && !isInitialized) {
            val wasRunning = !isPaused && !isGameOver
            resetGame()
            isInitialized = true
            if (wasRunning) {
                startGame()
            }
        }
    }

    override fun startGame() {
        if (isGameOver) return
        requestFocus()
        isPaused = false
        handler.removeCallbacks(gameLoop)
        handler.post(gameLoop)
        invalidate()
    }

    override fun pause() {
        isPaused = true
        handler.removeCallbacks(gameLoop)
        handler.removeCallbacks(animRunnable)
    }
    override fun resume() {
        requestFocus()
        if (isGameOver) {
            if (celebrationManager.isActive()) {
                handler.removeCallbacks(animRunnable)
                handler.post(animRunnable)
            }
            return
        }
        isPaused = false
        handler.removeCallbacks(gameLoop)
        handler.post(gameLoop)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        handler.removeCallbacksAndMessages(null)
    }

    override fun resetGame() {
        handler.removeCallbacks(gameLoop)
        handler.removeCallbacks(animRunnable)
        // Load density from settings
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        trafficDensity = prefs.getInt(KEY_DENSITY, 1).coerceIn(0, 2)

        score = 0
        lastThemeToggle = 0
        highScore = ScoreManager.getHighScore(context, gameKey, trafficDensity)
        isGameOver = false
        isPaused = true
        celebrationManager.clear()
        gameSpeed = 10f
        playerLane = 1
        obstacles.clear()
        roadOffset = 0f
        nextObstacleTimer = 0f
        isNightMode = false
        currentScene = Scene.FIELD
        currentWeather = GameEnvironment.WeatherType.NONE
        particles.clear()
        repeat(30) {
            particles.add(GameEnvironment.Particle(random.nextFloat() * 2000, random.nextFloat() * 1000, random.nextFloat() * 10 + 5))
        }
        
        hintShowFrames = 100
        invalidate()
    }

    override val supportsRevive: Boolean get() = true
    override val canRevive: Boolean get() = isGameOver

    override fun reviveGame(): Boolean {
        if (!isGameOver) return false
        isGameOver = false
        isPaused = false
        obstacles.clear()
        nextObstacleTimer = 0f
        gameSpeed = (gameSpeed * 0.8f).coerceAtLeast(10f)
        celebrationManager.clear()
        handler.removeCallbacks(animRunnable)
        SoundManager.playSuccess()
        handler.removeCallbacks(gameLoop)
        handler.post(gameLoop)
        invalidate()
        return true
    }

    override fun toggleSound(): Boolean = SoundManager.toggleSound()

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val isInitialPress = event == null || event.repeatCount == 0
        if (isGameOver) {
            if (isInitialPress && (keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                keyCode == KeyEvent.KEYCODE_ENTER ||
                keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
                keyCode == KeyEvent.KEYCODE_SPACE ||
                keyCode == KeyEvent.KEYCODE_BUTTON_A)
            ) {
                resetGame(); startGame(); return true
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
            if (isInitialPress && (keyCode == KeyEvent.KEYCODE_MENU || keyCode == KeyEvent.KEYCODE_TAB || keyCode == KeyEvent.KEYCODE_O)) {
                showOptions()
                return true
            }
            return super.onKeyDown(keyCode, event)
        }

        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_A -> {
                if (playerLane > 0) { playerLane--; SoundManager.playClick() }
            }
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_D -> {
                if (playerLane < 2) { playerLane++; SoundManager.playClick() }
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_BUTTON_A -> {
                if (isInitialPress) {
                    // Brief turbo surge & bonus points on action key (BACK opens the pause menu)
                    gameSpeed = (gameSpeed + 1.5f).coerceAtMost(28f)
                    score += 5
                    SoundManager.playClick()
                }
            }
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
        invalidate()
        return true
    }

    private fun showOptions() {
        pause()
        RoadRacerOptionsDialog.show(context) {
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
            if (isGameOver) {
                resetGame(); startGame(); return true
            }
            if (isPaused) {
                startGame(); return true
            }

            if (event.x < width / 3f) {
                if (playerLane > 0) { playerLane--; SoundManager.playClick() }
            } else if (event.x > width * 2/3f) {
                if (playerLane < 2) { playerLane++; SoundManager.playClick() }
            } else {
                pause()
            }
            invalidate()
            return true
        }
        return super.onTouchEvent(event)
    }

    private fun update() {
        if (isPaused || isGameOver) return

        if (hintShowFrames > 0) hintShowFrames--
        roadOffset = (roadOffset + gameSpeed) % 80f
        gameSpeed += 0.0015f
        score++

        updateEnvironment()

        nextObstacleTimer -= 1f
        if (nextObstacleTimer <= 0) {
            spawnObstacle()
            val baseInterval = when(trafficDensity) {
                0 -> 70f
                2 -> 35f
                else -> 50f
            }
            nextObstacleTimer = (baseInterval - (gameSpeed - 10) * 2.5f).coerceAtLeast(12f) + random.nextInt(25)
        }

        // Sort obstacles from bottom (largest y) to top (smallest y) to update them in order
        obstacles.sortByDescending { it.y }

        var i = 0
        while (i < obstacles.size) {
            val obs = obstacles[i]
            
            // Speed factor relative to road
            val speedFactor = when(obs.type) {
                ObstacleType.AMBULANCE -> 0.6f
                ObstacleType.CAR, ObstacleType.TRUCK -> 0.8f
                else -> 1.0f
            }
            var dy = gameSpeed * speedFactor
            
            // Check for speed capping if there is another obstacle in front in the same lane
            // (Only apply if neither of them is a crossing animal, as animals cross lanes)
            if (obs.animalX == -999f) {
                var front: Obstacle? = null
                for (j in 0 until i) {
                    val candidate = obstacles[j]
                    if (candidate.lane == obs.lane && candidate.animalX == -999f) {
                        front = candidate
                        break
                    }
                }
                if (front != null) {
                    val frontSpeedFactor = when(front.type) {
                        ObstacleType.AMBULANCE -> 0.6f
                        ObstacleType.CAR, ObstacleType.TRUCK -> 0.8f
                        else -> 1.0f
                    }
                    val frontDy = gameSpeed * frontSpeedFactor
                    if (dy > frontDy && obs.y + dy > front.y - 250f) {
                        dy = (front.y - 250f - obs.y).coerceAtLeast(frontDy)
                    }
                }
            }

            obs.y += dy

            // Move animal horizontally
            if (obs.type == ObstacleType.COW || obs.type == ObstacleType.DEER || obs.type == ObstacleType.SHEEP) {
                val horizSpeed = when(obs.type) {
                    ObstacleType.DEER -> 6f
                    ObstacleType.COW -> 2f
                    else -> 4f
                }
                obs.animalX += obs.animalDir * horizSpeed
            }

            if (checkCollision(obs)) {
                gameOver()
                return
            }
            if (obs.y > height) {
                obstacles.removeAt(i)
            } else {
                i++
            }
        }
    }

    private fun updateEnvironment() {
        if (score > 0 && score % 1200 == 0 && score != lastThemeToggle) {
            lastThemeToggle = score
            isNightMode = !isNightMode
            currentScene = Scene.entries[(score / 1200 % Scene.entries.size)]
            currentWeather = when(currentScene) {
                Scene.SNOWY_MTN -> GameEnvironment.WeatherType.SNOW
                Scene.DESERT -> if (random.nextBoolean()) GameEnvironment.WeatherType.SANDSTORM else GameEnvironment.WeatherType.NONE
                else -> if (random.nextBoolean()) GameEnvironment.WeatherType.RAIN else GameEnvironment.WeatherType.NONE
            }
            SoundManager.playSuccess()
        }
    }

    private fun spawnObstacle() {
        val lane = random.nextInt(3)
        val type = ObstacleType.entries.random()
        val obs = Obstacle(lane, -300f, type, random.nextInt(3))
        if (type == ObstacleType.COW || type == ObstacleType.DEER || type == ObstacleType.SHEEP) {
            val fromLeft = random.nextBoolean()
            obs.animalDir = if (fromLeft) 1f else -1f
            obs.animalX = if (fromLeft) 0f else width.toFloat()
        }
        obstacles.add(obs)
    }

    private fun checkCollision(obs: Obstacle): Boolean {
        val laneWidth = width / 3f
        val px = playerLane * laneWidth + (laneWidth - playerWidth) / 2f
        val py = height - 300f
        val ox = if (obs.animalX != -999f) obs.animalX else obs.lane * laneWidth + (laneWidth - playerWidth) / 2f
        val oy = obs.y
        
        playerRect.set(px + 15, py + 15, px + playerWidth - 15, py + playerHeight - 15)
        val ow = if (obs.type == ObstacleType.COW || obs.type == ObstacleType.DEER || obs.type == ObstacleType.SHEEP) 70f else if (obs.type == ObstacleType.CONE || obs.type == ObstacleType.POTHOLE) 40f else playerWidth
        val oh = if (obs.type == ObstacleType.COW || obs.type == ObstacleType.DEER || obs.type == ObstacleType.SHEEP) 60f else if (obs.type == ObstacleType.CONE || obs.type == ObstacleType.POTHOLE) 40f else if (obs.type == ObstacleType.TRUCK) 220f else playerHeight
        obsRect.set(ox + 10, oy + 10, ox + ow - 10, oy + oh - 10)
        
        return RectF.intersects(playerRect, obsRect)
    }

    private fun gameOver() {
        if (isGameOver) return
        isGameOver = true
        isPaused = true
        handler.removeCallbacks(gameLoop)
        SoundManager.playError()
        val oldBest = highScore
        val isNewHigh = ScoreManager.updateHighScore(context, gameKey, score, trafficDensity)
        if (isNewHigh) {
            highScore = score
            currentVictoryWord = celebrationManager.getRandomVictoryWord(context, "win_highscore")
        } else {
            currentVictoryWord = ""
        }
        celebrationManager.startOutcome(
            width = width.toFloat(),
            height = height.toFloat(),
            isWin = false,
            isNewHigh = isNewHigh,
            score = score,
            highScore = oldBest
        )
        handler.removeCallbacks(animRunnable)
        handler.post(animRunnable)
        onGameOver?.invoke(score)
    }

    override fun onDraw(canvas: Canvas) {
        if (width <= 0 || height <= 0) return
        super.onDraw(canvas)

        val theme = getTheme()
        GameEnvironment.draw(canvas, GameEnvironment.BackgroundType.SOLID, isNight = isNightMode, weather = currentWeather, paint = paint, particles = particles)

        // Draw Side areas
        paint.style = Paint.Style.FILL
        paint.color = theme.sideColor
        val laneWidth = width / 3f
        canvas.drawRect(0f, 0f, laneWidth * 0.3f, height.toFloat(), paint)
        canvas.drawRect(width - laneWidth * 0.3f, 0f, width.toFloat(), height.toFloat(), paint)

        // Draw Road
        paint.color = theme.roadColor
        canvas.drawRect(laneWidth * 0.3f, 0f, width - laneWidth * 0.3f, height.toFloat(), paint)
        
        // Lane markers (zero-allocation dashed lines)
        paint.color = theme.dashColor
        paint.strokeWidth = 8f
        paint.style = Paint.Style.STROKE
        var dashY = (roadOffset % 80f) - 80f
        val hFloat = height.toFloat()
        while (dashY < hFloat) {
            val endY = (dashY + 40f).coerceAtMost(hFloat)
            val startY = dashY.coerceAtLeast(0f)
            if (endY > startY) {
                canvas.drawLine(laneWidth, startY, laneWidth, endY, paint)
                canvas.drawLine(laneWidth * 2, startY, laneWidth * 2, endY, paint)
            }
            dashY += 80f
        }
        paint.style = Paint.Style.FILL

        // Draw Obstacles (sync crossing animals' X position with checkCollision)
        for (obs in obstacles) {
            val ox = if (obs.animalX != -999f) obs.animalX else obs.lane * laneWidth + (laneWidth - playerWidth) / 2f
            drawObstacle(canvas, ox, obs.y, obs, theme)
        }

        // Draw Player
        val px = playerLane * laneWidth + (laneWidth - playerWidth) / 2f
        val py = height - 300f
        drawCar(canvas, px, py, COLOR_PLAYER_CAR, false)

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
        
        paint.textAlign = Paint.Align.CENTER
        paint.color = Color.LTGRAY
        canvas.drawText("$strLevel: ${trafficDensity + 1}", width / 2f, hudY, paint)

        paint.textAlign = Paint.Align.RIGHT
        paint.color = Color.WHITE
        canvas.drawText("$strBest: $highScore", rightX, hudY, paint)

        // Quick Hint (Top/Left)
        if (hintShowFrames > 0) {
            paint.textAlign = Paint.Align.LEFT
            paint.textSize = 26f
            paint.color = Color.WHITE
            paint.alpha = (hintShowFrames * 3).coerceAtMost(255)
            canvas.drawText(strMenuOptions, leftX, hudY + 45f, paint)
            paint.alpha = 255
        }

        if (isGameOver) {
            celebrationManager.draw(canvas)
            val title = if (currentVictoryWord.isNotEmpty()) currentVictoryWord else strCrashed
            drawOverlay(canvas, title, "$strFinalScore: $score\n$strRestartHint")
        }
        else if (isPaused) {
            val title = if (score == 0) strGameRoadRacer else strPaused
            val hint = if (score == 0) strStartGame else strResumeHint
            drawOverlay(canvas, title, hint)
        }
    }

    private fun drawObstacle(canvas: Canvas, x: Float, y: Float, obs: Obstacle, theme: RoadTheme) {
        when (obs.type) {
            ObstacleType.CAR -> drawCar(canvas, x, y, theme.carColors[obs.variant % theme.carColors.size], true)
            ObstacleType.TRUCK -> {
                paint.color = Color.DKGRAY
                canvas.drawRoundRect(x - 10, y, x + playerWidth + 10, y + 220, 10f, 10f, paint)
                paint.color = theme.carColors[obs.variant % theme.carColors.size]
                canvas.drawRect(x, y + 20, x + playerWidth, y + 200, paint)
            }
            ObstacleType.CONE -> {
                paint.color = COLOR_CONE
                drawPath.reset()
                drawPath.moveTo(x + 20, y)
                drawPath.lineTo(x, y + 40)
                drawPath.lineTo(x + 40, y + 40)
                drawPath.close()
                canvas.drawPath(drawPath, paint)
                paint.color = Color.WHITE
                canvas.drawRect(x + 10, y + 20, x + 30, y + 25, paint)
            }
            ObstacleType.OIL_SPILL -> {
                paint.color = Color.argb(180, 33, 33, 33)
                canvas.drawOval(x, y, x + 100, y + 60, paint)
            }
            ObstacleType.POTHOLE -> {
                paint.color = Color.BLACK
                canvas.drawOval(x, y, x + 80, y + 50, paint)
            }
            ObstacleType.BARRIER -> {
                paint.color = COLOR_BARRIER
                canvas.drawRect(x - 20, y, x + playerWidth + 20, y + 30, paint)
                paint.color = Color.WHITE
                for (i in 0..3) canvas.drawRect(x - 20 + i * 30, y, x - 5 + i * 30, y + 30, paint)
            }
            ObstacleType.AMBULANCE -> {
                drawCar(canvas, x, y, Color.WHITE, true)
                paint.color = if (score % 20 < 10) Color.RED else Color.BLUE
                canvas.drawCircle(x + 20, y + 10, 10f, paint)
                canvas.drawCircle(x + 60, y + 10, 10f, paint)
            }
            ObstacleType.COW -> drawCow(canvas, x, y)
            ObstacleType.DEER -> drawDeer(canvas, x, y)
            ObstacleType.SHEEP -> drawSheep(canvas, x, y)
        }
    }

    private fun drawCar(canvas: Canvas, x: Float, y: Float, color: Int, isObstacle: Boolean) {
        paint.color = color
        canvas.drawRoundRect(x, y, x + playerWidth, y + playerHeight, 15f, 15f, paint)
        paint.color = Color.BLACK
        canvas.drawRect(x + 10, y + 40, x + playerWidth - 10, y + 100, paint)
        if (!isObstacle) { // Windshield
            paint.color = COLOR_WINDSHIELD
            canvas.drawRect(x + 15, y + 45, x + playerWidth - 15, y + 65, paint)
        }
    }

    private fun getTheme(): RoadTheme {
        val existing = cachedTheme
        if (existing != null && cachedThemeScene == currentScene && cachedThemeNight == isNightMode) {
            return existing
        }
        val factor = if (isNightMode) 0.5f else 1.0f
        val base = when (currentScene) {
            Scene.CITY -> THEME_CITY
            Scene.DESERT -> THEME_DESERT
            Scene.SNOWY_MTN -> THEME_SNOWY_MTN
            else -> THEME_FIELD
        }
        val resolved = if (isNightMode) {
            RoadTheme(
                GameEnvironment.dimColor(base.roadColor, factor),
                GameEnvironment.dimColor(base.sideColor, factor),
                base.dashColor,
                base.carColors
            )
        } else {
            base
        }
        cachedThemeScene = currentScene
        cachedThemeNight = isNightMode
        cachedTheme = resolved
        return resolved
    }

    private fun drawOverlay(canvas: Canvas, title: String, sub: String) {
        paint.color = Color.argb(200, 0, 0, 0)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.textAlign = Paint.Align.CENTER
        paint.color = Color.WHITE
        paint.textSize = 80f
        canvas.drawText(title, width / 2f, height / 2f - 30f, paint)
        
        paint.textSize = 30f
        val lines = sub.split("\n")
        lines.forEachIndexed { i, s ->
            canvas.drawText(s, width / 2f, height / 2f + 40f + i * 40f, paint)
        }
    }

    private fun drawCow(canvas: Canvas, x: Float, y: Float) {
        paint.reset()
        paint.isAntiAlias = true
        // Body (White with black spots)
        paint.color = Color.WHITE
        canvas.drawRoundRect(x, y + 10, x + 70, y + 50, 10f, 10f, paint)
        
        paint.color = Color.BLACK
        canvas.drawCircle(x + 15, y + 25, 8f, paint)
        canvas.drawCircle(x + 35, y + 35, 10f, paint)
        canvas.drawCircle(x + 50, y + 20, 7f, paint)
        
        // Head
        paint.color = Color.WHITE
        canvas.drawRoundRect(x + 50, y, x + 75, y + 25, 5f, 5f, paint)
        // Snout (Pink)
        paint.color = COLOR_COW_SNOUT
        canvas.drawRect(x + 65, y + 10, x + 75, y + 25, paint)
        
        // Legs
        paint.color = Color.BLACK
        canvas.drawRect(x + 10, y + 50, x + 18, y + 60, paint)
        canvas.drawRect(x + 25, y + 50, x + 33, y + 60, paint)
        canvas.drawRect(x + 45, y + 50, x + 53, y + 60, paint)
        canvas.drawRect(x + 58, y + 50, x + 66, y + 60, paint)
    }

    private fun drawDeer(canvas: Canvas, x: Float, y: Float) {
        paint.reset()
        paint.isAntiAlias = true
        // Legs
        paint.color = COLOR_DEER_DARK
        canvas.drawRect(x + 15, y + 45, x + 20, y + 60, paint)
        canvas.drawRect(x + 25, y + 45, x + 30, y + 60, paint)
        canvas.drawRect(x + 45, y + 45, x + 50, y + 60, paint)
        canvas.drawRect(x + 55, y + 45, x + 60, y + 60, paint)

        // Body
        paint.color = COLOR_DEER_BODY
        canvas.drawRoundRect(x + 5, y + 15, x + 65, y + 45, 8f, 8f, paint)
        // Spots (White)
        paint.color = Color.WHITE
        canvas.drawCircle(x + 25, y + 25, 3f, paint)
        canvas.drawCircle(x + 40, y + 30, 3f, paint)
        canvas.drawCircle(x + 50, y + 25, 3f, paint)

        // Neck & Head
        paint.color = COLOR_DEER_BODY
        canvas.drawRoundRect(x + 45, y, x + 65, y + 25, 6f, 6f, paint)
        
        // Antlers
        paint.color = COLOR_DEER_DARK
        canvas.drawLine(x + 52, y, x + 47, y - 10, paint)
        canvas.drawLine(x + 58, y, x + 63, y - 10, paint)
        canvas.drawLine(x + 47, y - 10, x + 43, y - 12, paint)
        canvas.drawLine(x + 63, y - 10, x + 67, y - 12, paint)
    }

    private fun drawSheep(canvas: Canvas, x: Float, y: Float) {
        paint.reset()
        paint.isAntiAlias = true
        // Legs
        paint.color = COLOR_SHEEP_DARK
        canvas.drawRect(x + 15, y + 40, x + 22, y + 55, paint)
        canvas.drawRect(x + 28, y + 40, x + 35, y + 55, paint)
        canvas.drawRect(x + 45, y + 40, x + 52, y + 55, paint)
        canvas.drawRect(x + 55, y + 40, x + 62, y + 55, paint)

        // Body (fluffy white cloud)
        paint.color = Color.WHITE
        canvas.drawCircle(x + 25, y + 25, 20f, paint)
        canvas.drawCircle(x + 45, y + 25, 20f, paint)
        canvas.drawCircle(x + 35, y + 15, 18f, paint)
        canvas.drawCircle(x + 35, y + 30, 18f, paint)

        // Head (Black)
        paint.color = COLOR_SHEEP_DARK
        canvas.drawOval(x + 10, y + 12, x + 28, y + 32, paint)
    }

    companion object {
        private val COLOR_PLAYER_CAR = Color.parseColor("#4CAF50")
        private val COLOR_CONE = Color.parseColor("#FF6D00")
        private val COLOR_BARRIER = Color.parseColor("#D32F2F")
        private val COLOR_WINDSHIELD = Color.parseColor("#80FFFFFF")
        private val COLOR_COW_SNOUT = Color.parseColor("#FFCDD2")
        private val COLOR_DEER_DARK = Color.parseColor("#5D4037")
        private val COLOR_DEER_BODY = Color.parseColor("#8D6E63")
        private val COLOR_SHEEP_DARK = Color.parseColor("#212121")

        private val THEME_CITY = RoadTheme(
            Color.parseColor("#37474F"),
            Color.parseColor("#263238"),
            Color.YELLOW,
            listOf(Color.RED, Color.BLUE, Color.MAGENTA)
        )
        private val THEME_DESERT = RoadTheme(
            Color.parseColor("#BCAAA4"),
            Color.parseColor("#FFE082"),
            Color.WHITE,
            listOf(Color.parseColor("#8D6E63"), Color.parseColor("#5D4037"), Color.BLACK)
        )
        private val THEME_SNOWY_MTN = RoadTheme(
            Color.parseColor("#455A64"),
            Color.WHITE,
            Color.parseColor("#BBDEFB"),
            listOf(Color.BLUE, Color.parseColor("#0D47A1"), Color.CYAN)
        )
        private val THEME_FIELD = RoadTheme(
            Color.parseColor("#546E7A"),
            Color.parseColor("#2E7D32"),
            Color.WHITE,
            listOf(Color.RED, Color.YELLOW, Color.BLUE)
        )
    }
}
