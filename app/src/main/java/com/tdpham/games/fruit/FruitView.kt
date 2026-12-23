package com.tdpham.games.fruit

import android.content.Context
import android.graphics.*
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import com.tdpham.games.common.GameView
import com.tdpham.games.common.ScoreManager
import com.tdpham.games.common.SoundManager
import com.tdpham.games.common.CelebrationManager
import com.tdpham.games.R
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

class FruitView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr), GameView {

    companion object {
        private const val COLOR_BLADE_FLAME_PARTICLE = 0xFFFF7043.toInt()
        private const val COLOR_BLADE_CYBER = 0xFF00E5FF.toInt()
        private const val COLOR_BLADE_SHADOW = 0xFF7E57C2.toInt()
        private const val COLOR_BLADE_FLAME = 0xFFFF5722.toInt()
        private const val COLOR_BLADE_CYBER_TRAIL = 0xFFE040FB.toInt()
        private const val COLOR_BLADE_SHADOW_TRAIL = 0xFF311B92.toInt()
        private const val COLOR_BLADE_STEEL_TRAIL = 0xFFE0F7FA.toInt()
        private const val COLOR_BLADE_SHADOW_BURST = 0xFF9C27B0.toInt()

        private const val COLOR_FIRE_RED = 0xFFFF3D00.toInt()
        private const val COLOR_FIRE_ORANGE = 0xFFFF9100.toInt()
        private const val COLOR_FIRE_YELLOW = 0xFFFFEA00.toInt()
        private const val COLOR_SMOKE_GRAY = 0xFF424242.toInt()
        private const val COLOR_FLASH_GOLD = 0xFFFFD54F.toInt()

        private const val COLOR_WOOD_BG = 0xFF4E342E.toInt()
        private const val COLOR_WOOD_LINE = 0xFF3E2723.toInt()
        private const val COLOR_SPIKE_BOMB = 0xFF37474F.toInt()
        private const val COLOR_SPIKE_TIP = 0xFF90A4AE.toInt()
        private const val COLOR_BOMB_CAP = 0xFF757575.toInt()
        private const val COLOR_FUSE = 0xFFD7CCC8.toInt()

        private const val COLOR_WM_STRIPE = 0xFF1B5E20.toInt()
        private const val COLOR_STEM = 0xFF5D4037.toInt()
        private const val COLOR_ORANGE_INNER = 0xFFE65100.toInt()
        private const val COLOR_CROWN = 0xFF2E7D32.toInt()

        private const val COLOR_HEART_RED = 0xFFE53935.toInt()
        private const val COLOR_DIM_BG = 0xD9000000.toInt()

        private val FRUIT_OUTER_COLORS = intArrayOf(
            0xFF2E7D32.toInt(), 0xFFB71C1C.toInt(), 0xFFFF9800.toInt(), 0xFFFBC02D.toInt(),
            0xFFC2185B.toInt(), 0xFFF57F17.toInt(), 0xFF4E342E.toInt(), 0xFF311B92.toInt()
        )
        private val FRUIT_INNER_COLORS = intArrayOf(
            0xFFFF1744.toInt(), 0xFFFFF9C4.toInt(), 0xFFFF9800.toInt(), 0xFFFFFDE7.toInt(),
            0xFFFF1744.toInt(), 0xFFFFEE58.toInt(), 0xFFFFFFFF.toInt(), 0xFF7E57C2.toInt()
        )
        private val FRUIT_JUICE_COLORS = intArrayOf(
            0xFFFF1744.toInt(), 0xFFFFEB3B.toInt(), 0xFFFF9800.toInt(), 0xFFFFFDE7.toInt(),
            0xFFF48FB1.toInt(), 0xFFFFEB3B.toInt(), 0xFFE0E0E0.toInt(), 0xFFB388FF.toInt()
        )

        private const val MAX_TRAIL_PARTICLES = 120
        private const val MAX_SPLATS = 30
        private const val MAX_SLICED_HALVES = 40
        private const val MAX_EXPLOSIONS = 10
    }

    override var gameKey: String = "fruit"
    override var onGameOver: ((Int) -> Unit)? = null

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tempPath = Path()
    private val tempRectF = RectF()
    private var frameNow = 0L
    private var isInitialized = false
    private var gameOver = false
    private var gamePaused = true

    private var score = 0
    private var best = 0
    private var lives = 3

    // Player Slash Cursor & Blades
    private var cursorX = 0f
    private var cursorY = 0f
    private val cursorSpeed = 65f
    private val slashTrail = mutableListOf<PointF>()
    private val maxTrailSize = 14

    // Blade Customization
    // 0: Steel Katana, 1: Flame Blade, 2: Cyber Glow, 3: Shadow Smoke
    private var selectedBlade = 0
    private val bladeNames by lazy {
        arrayOf(
            context.getString(R.string.fruit_blade_steel),
            context.getString(R.string.fruit_blade_flame),
            context.getString(R.string.fruit_blade_cyber),
            context.getString(R.string.fruit_blade_shadow)
        )
    }
    private val strGameOver by lazy { context.getString(R.string.game_over) }
    private val strFinalScore by lazy { context.getString(R.string.final_score_label) }
    private val strRestartHint by lazy { context.getString(R.string.restart_hint) }
    private val strGameFruit by lazy { context.getString(R.string.game_fruit) }
    private val strResumeHint by lazy { context.getString(R.string.resume_hint) }
    private val trailParticles = mutableListOf<TrailParticle>()
    private val explosions = mutableListOf<BombExplosion>()

    // Game elements
    private val items = mutableListOf<ActiveItem>()
    private val slicedHalves = mutableListOf<SlicedHalf>()
    private val splats = mutableListOf<JuiceSplat>()
    private val gravity = 0.35f
    private var lastSpawnTime = 0L
    private var spawnInterval = 1400L // ms

    // Controls & Keys
    private val pressedKeys = mutableSetOf<Int>()
    private var gameStartTime = 0L

    // Bomb scaling
    private var bombProbability = 0.12f

    // Visual feedback
    private var lastBombHitTime = 0L
    private val celebrationManager = CelebrationManager()

    private val handler = Handler(Looper.getMainLooper())
    private val gameLoop = object : Runnable {
        override fun run() {
            if (!gamePaused && !gameOver) {
                update()
                invalidate()
                handler.postDelayed(this, 16)
            }
        }
    }

    private val animHandler = Handler(Looper.getMainLooper())
    private val animRunnable = object : Runnable {
        override fun run() {
            if (gameOver && celebrationManager.isActive()) {
                celebrationManager.update()
                invalidate()
                animHandler.postDelayed(this, 33)
            }
        }
    }

    data class ActiveItem(
        var x: Float,
        var y: Float,
        var vx: Float,
        var vy: Float,
        val isBomb: Boolean,
        val speciesIndex: Int, // 0 to 40 for fruits
        val bombType: Int, // 0: Classic, 1: Cyber, 2: Spike
        val radius: Float
    )

    data class SlicedHalf(
        var x: Float,
        var y: Float,
        var vx: Float,
        var vy: Float,
        val speciesIndex: Int,
        val isLeftHalf: Boolean,
        var angle: Float,
        val spinSpeed: Float,
        val color: Int
    )

    data class JuiceSplat(
        val x: Float,
        val y: Float,
        val color: Int,
        var size: Float,
        var alpha: Int
    )

    data class TrailParticle(
        var x: Float,
        var y: Float,
        var vx: Float,
        var vy: Float,
        val color: Int,
        var size: Float,
        var alpha: Int
    )

    data class BombExplosion(
        var x: Float,
        var y: Float,
        var radius: Float,
        val maxRadius: Float,
        var alpha: Int
    )

    init {
        isFocusable = true
        isFocusableInTouchMode = true
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0 && !isInitialized) {
            val wasPaused = gamePaused
            resetGame()
            isInitialized = true
            if (!wasPaused) {
                startGame()
            }
        }
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (!hasWindowFocus) {
            pressedKeys.clear()
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        pressedKeys.clear()
        handler.removeCallbacksAndMessages(null)
        animHandler.removeCallbacksAndMessages(null)
    }

    override fun startGame() {
        requestFocus()
        gamePaused = false
        gameStartTime = System.currentTimeMillis()
        lastSpawnTime = gameStartTime
        handler.removeCallbacks(gameLoop)
        handler.post(gameLoop)
        invalidate()
    }

    override fun pause() {
        gamePaused = true
        pressedKeys.clear()
        handler.removeCallbacks(gameLoop)
        animHandler.removeCallbacks(animRunnable)
    }

    override fun resume() {
        if (gameOver) return
        gamePaused = false
        handler.removeCallbacks(gameLoop)
        handler.post(gameLoop)
        invalidate()
    }

    override val supportsRevive: Boolean get() = true
    override val canRevive: Boolean get() = gameOver

    override fun reviveGame(): Boolean {
        if (!gameOver) return false
        gameOver = false
        lives = 2
        items.removeAll { it.isBomb }
        celebrationManager.clear()
        gamePaused = false
        handler.removeCallbacks(gameLoop)
        handler.post(gameLoop)
        SoundManager.playSuccess()
        invalidate()
        return true
    }

    override fun toggleSound(): Boolean = SoundManager.toggleSound()

    override fun resetGame() {
        score = 0
        lives = 3
        cursorX = width / 2f
        cursorY = height / 2f
        items.clear()
        slicedHalves.clear()
        splats.clear()
        trailParticles.clear()
        explosions.clear()
        slashTrail.clear()
        pressedKeys.clear()
        gameStartTime = System.currentTimeMillis()
        best = ScoreManager.getHighScore(context, gameKey)
        val prefs = context.getSharedPreferences("fruit_settings", Context.MODE_PRIVATE)
        selectedBlade = prefs.getInt("selected_blade", 0).coerceIn(0, 3)
        gameOver = false
        gamePaused = true
        bombProbability = 0.12f
        lastBombHitTime = 0L
        celebrationManager.clear()
        animHandler.removeCallbacks(animRunnable)
        invalidate()
    }

    private fun spawnItem() {
        val now = System.currentTimeMillis()
        // Grace period for first 4.5s: pure fruit slicing fun, no bombs!
        val isInitialGrace = (now - gameStartTime < 4500L)
        bombProbability = if (isInitialGrace) 0f else (0.12f + score / 600f).coerceAtMost(0.40f)

        val isBomb = if (isInitialGrace) false else (Random.nextFloat() < bombProbability)
        val radius = Random.nextFloat() * 20f + 48f // Nice large fruits (48f to 68f)

        val spanX = max(1f, width - 200f)
        val x = Random.nextFloat() * spanX + 100f
        val y = height + 50f
        val vx = (Random.nextFloat() * 6f - 3f)
        val vy = -(Random.nextFloat() * 5f + 13f) // Launch upwards

        if (isBomb) {
            val bombType = Random.nextInt(0, 3) // 0: Classic, 1: Cyber, 2: Spike
            items.add(ActiveItem(x, y, vx, vy, isBomb = true, speciesIndex = 0, bombType = bombType, radius = radius))
        } else {
            val speciesIndex = Random.nextInt(0, 41) // 41 fruit kinds
            items.add(ActiveItem(x, y, vx, vy, isBomb = false, speciesIndex = speciesIndex, bombType = 0, radius = radius))
        }
    }

    private fun update() {
        val now = System.currentTimeMillis()

        // 0. Continuous D-Pad/Keyboard cursor movement
        var moveDx = 0f
        var moveDy = 0f
        val moveSpeed = 22f
        if (pressedKeys.contains(KeyEvent.KEYCODE_DPAD_LEFT)) moveDx -= moveSpeed
        if (pressedKeys.contains(KeyEvent.KEYCODE_DPAD_RIGHT)) moveDx += moveSpeed
        if (pressedKeys.contains(KeyEvent.KEYCODE_DPAD_UP)) moveDy -= moveSpeed
        if (pressedKeys.contains(KeyEvent.KEYCODE_DPAD_DOWN)) moveDy += moveSpeed

        if (moveDx != 0f || moveDy != 0f) {
            val maxX = (width - 40f).coerceAtLeast(40f)
            val maxY = (height - 40f).coerceAtLeast(40f)
            cursorX = (cursorX + moveDx).coerceIn(40f, maxX)
            cursorY = (cursorY + moveDy).coerceIn(40f, maxY)
            slashTrail.add(PointF(cursorX, cursorY))
            if (slashTrail.size > maxTrailSize) slashTrail.removeAt(0)

            // Spawn blade trail particles
            val color = when (selectedBlade) {
                1 -> COLOR_BLADE_FLAME_PARTICLE // Fire Orange
                2 -> COLOR_BLADE_CYBER // Cyber Cyan
                3 -> COLOR_BLADE_SHADOW // Shadow Violet
                else -> Color.WHITE
            }
            if (trailParticles.size < MAX_TRAIL_PARTICLES) {
                trailParticles.add(
                    TrailParticle(
                        x = cursorX + Random.nextFloat() * 10f - 5f,
                        y = cursorY + Random.nextFloat() * 10f - 5f,
                        vx = -moveDx * 0.15f + (Random.nextFloat() * 4f - 2f),
                        vy = -moveDy * 0.15f + (Random.nextFloat() * 4f - 2f),
                        color = color,
                        size = Random.nextFloat() * 8f + 4f,
                        alpha = 220
                    )
                )
            }
        }

        // 1. Spawning items
        if (now - lastSpawnTime > spawnInterval) {
            val count = if (score > 150) Random.nextInt(2, 5) else Random.nextInt(1, 3)
            repeat(count) { spawnItem() }
            lastSpawnTime = now
        }

        // 2. Trail points decay
        if (slashTrail.size > 0 && !gamePaused && moveDx == 0f && moveDy == 0f) {
            slashTrail.removeAt(0)
        }

        // Update trail particles
        val pIterator = trailParticles.iterator()
        while (pIterator.hasNext()) {
            val p = pIterator.next()
            p.x += p.vx
            p.y += p.vy
            p.alpha -= 8
            if (p.alpha <= 0) pIterator.remove()
        }

        // Update active explosions
        val expIterator = explosions.iterator()
        while (expIterator.hasNext()) {
            val exp = expIterator.next()
            exp.radius += 12f
            exp.alpha -= 10
            if (exp.alpha <= 0 || exp.radius >= exp.maxRadius) {
                expIterator.remove()
            }
        }

        // 3. Update Active Fruits / Bombs
        val itemIterator = items.iterator()
        while (itemIterator.hasNext()) {
            val item = itemIterator.next()
            item.x += item.vx
            item.y += item.vy
            item.vy += gravity // apply gravity

            // Slash collision check (Both proximity reticle AND trail sweep)
            if (checkSlashCollision(item)) {
                if (item.isBomb) {
                    // Hit bomb!
                    lives--
                    lastBombHitTime = now
                    SoundManager.playExplosion()

                    // Spawn visual explosion shockwave ring
                    if (explosions.size < MAX_EXPLOSIONS) {
                        explosions.add(BombExplosion(item.x, item.y, 10f, 150f, 255))
                    }

                    // Spawn 40 dense fire and smoke particles flying outward
                    val numParticles = 40
                    val angleStep = (2.0 * Math.PI) / numParticles
                    for (i in 0 until numParticles) {
                        if (trailParticles.size >= MAX_TRAIL_PARTICLES) break
                        val angle = i * angleStep + Random.nextDouble(-0.1, 0.1)
                        val speed = Random.nextFloat() * 8f + 5f
                        val vx = (Math.cos(angle) * speed).toFloat()
                        val vy = (Math.sin(angle) * speed).toFloat()
                        val color = when (Random.nextInt(4)) {
                            0 -> COLOR_FIRE_RED // Red-Orange fire
                            1 -> COLOR_FIRE_ORANGE // Orange fire
                            2 -> COLOR_FIRE_YELLOW // Yellow fire
                            else -> COLOR_SMOKE_GRAY // Dark Gray Smoke
                        }
                        val size = Random.nextFloat() * 14f + 8f
                        trailParticles.add(TrailParticle(item.x, item.y, vx, vy, color, size, 255))
                    }

                    if (!gameOver && lives <= 0) {
                        gameOver = true
                        val oldBest = best
                        val isNewHigh = score > oldBest
                        if (isNewHigh) {
                            ScoreManager.updateHighScore(context, gameKey, score)
                            best = score
                        }
                        celebrationManager.startOutcome(
                            width = width.toFloat(),
                            height = height.toFloat(),
                            isWin = false,
                            isNewHigh = isNewHigh,
                            score = score,
                            highScore = oldBest
                        )
                        animHandler.removeCallbacks(animRunnable)
                        if (celebrationManager.isActive()) {
                            animHandler.post(animRunnable)
                        }
                        onGameOver?.invoke(score)
                        itemIterator.remove()
                        break
                    }
                } else {
                    // Sliced fruit!
                    score += 10
                    SoundManager.playSlice()
                    
                    // Add background juice splat
                    val juiceColor = getFruitJuiceColor(item.speciesIndex)
                    if (splats.size >= MAX_SPLATS) splats.removeAt(0)
                    splats.add(JuiceSplat(item.x, item.y, juiceColor, Random.nextFloat() * 40f + 30f, 220))

                    // Spawn flying juice particles
                    repeat(12) {
                        if (trailParticles.size < MAX_TRAIL_PARTICLES) {
                            trailParticles.add(
                                TrailParticle(
                                    x = item.x,
                                    y = item.y,
                                    vx = Random.nextFloat() * 8f - 4f,
                                    vy = Random.nextFloat() * 8f - 4f,
                                    color = juiceColor,
                                    size = Random.nextFloat() * 6f + 4f,
                                    alpha = 255
                                )
                            )
                        }
                    }

                    // Create two split halves flying apart
                    if (slicedHalves.size < MAX_SLICED_HALVES) {
                        slicedHalves.add(
                            SlicedHalf(
                                x = item.x - 10f, y = item.y,
                                vx = item.vx - 3f - Random.nextFloat() * 3f, vy = item.vy - 2f,
                                speciesIndex = item.speciesIndex, isLeftHalf = true,
                                angle = 0f, spinSpeed = -15f, color = juiceColor
                            )
                        )
                        slicedHalves.add(
                            SlicedHalf(
                                x = item.x + 10f, y = item.y,
                                vx = item.vx + 3f + Random.nextFloat() * 3f, vy = item.vy - 2f,
                                speciesIndex = item.speciesIndex, isLeftHalf = false,
                                angle = 0f, spinSpeed = 15f, color = juiceColor
                            )
                        )
                    }
                }
                itemIterator.remove()
                continue
            }

            // Remove out of bounds
            if (item.y > height + 80f) {
                itemIterator.remove()
            }
        }

        // 4. Update Sliced Halves
        val halfIterator = slicedHalves.iterator()
        while (halfIterator.hasNext()) {
            val half = halfIterator.next()
            half.x += half.vx
            half.y += half.vy
            half.vy += gravity
            half.angle += half.spinSpeed

            if (half.y > height + 80f) {
                halfIterator.remove()
            }
        }

        // 5. Update Splats (slow slide down and fade)
        val sIterator = splats.iterator()
        while (sIterator.hasNext()) {
            val splat = sIterator.next()
            splat.alpha -= 1
            if (splat.alpha <= 0) sIterator.remove()
        }
    }

    private fun checkSlashCollision(item: ActiveItem): Boolean {
        val r = item.radius

        // 1. Direct blade reticle proximity check
        val distCursor = Math.hypot((cursorX - item.x).toDouble(), (cursorY - item.y).toDouble()).toFloat()
        if (distCursor < r + 35f) {
            return true
        }

        // 2. Trail intersection check
        if (slashTrail.size >= 2) {
            for (i in 0 until slashTrail.size - 1) {
                val p1 = slashTrail[i]
                val p2 = slashTrail[i+1]
                if (distToSegment(item.x, item.y, p1.x, p1.y, p2.x, p2.y) < r + 15f) {
                    return true
                }
            }
        }
        return false
    }

    private fun distToSegment(px: Float, py: Float, x1: Float, y1: Float, x2: Float, y2: Float): Float {
        val dx = x2 - x1
        val dy = y2 - y1
        if (dx == 0f && dy == 0f) {
            val sx = px - x1
            val sy = py - y1
            return Math.sqrt((sx*sx + sy*sy).toDouble()).toFloat()
        }
        
        var t = ((px - x1) * dx + (py - y1) * dy) / (dx*dx + dy*dy)
        t = t.coerceIn(0f, 1f)
        
        val closestX = x1 + t * dx
        val closestY = y1 + t * dy
        val rx = px - closestX
        val ry = py - closestY
        return Math.sqrt((rx*rx + ry*ry).toDouble()).toFloat()
    }

    // --- SPRITE RENDERING METHODS (40+ FRUITS & 3 BOMBS) ---

    override fun onDraw(canvas: Canvas) {
        if (!isInitialized || width <= 0 || height <= 0) return

        // Screen Shake when hitting a bomb
        frameNow = System.currentTimeMillis()
        val now = frameNow
        val isShaking = now - lastBombHitTime < 500L
        val shakeSave = if (isShaking) {
            canvas.save().also {
                canvas.translate(Random.nextFloat() * 16f - 8f, Random.nextFloat() * 16f - 8f)
            }
        } else {
            -1
        }
        try {

        // 1. Draw Wooden Background
        drawWoodenBackground(canvas)

        // 2. Draw Juice Splats on Background
        for (splat in splats) {
            paint.reset()
            paint.isAntiAlias = true
            paint.color = splat.color
            paint.alpha = splat.alpha
            paint.style = Paint.Style.FILL
            canvas.drawCircle(splat.x, splat.y, splat.size, paint)
            // Splat drops
            canvas.drawCircle(splat.x - splat.size * 0.5f, splat.y + splat.size * 0.4f, splat.size * 0.3f, paint)
            canvas.drawCircle(splat.x + splat.size * 0.6f, splat.y + splat.size * 0.2f, splat.size * 0.25f, paint)
        }

        // 3. Draw Sliced Halves
        for (half in slicedHalves) {
            drawFruitHalf(canvas, half)
        }

        // 4. Draw Active Fruits & Bombs
        for (item in items) {
            drawActiveItem(canvas, item)
        }

        // 5. Draw Blade Trail Particles
        for (p in trailParticles) {
            paint.reset()
            paint.isAntiAlias = true
            paint.color = p.color
            paint.alpha = p.alpha
            paint.style = Paint.Style.FILL
            canvas.drawCircle(p.x, p.y, p.size, paint)
        }

        // Draw Explosions
        for (exp in explosions) {
            paint.reset()
            paint.isAntiAlias = true
            paint.style = Paint.Style.FILL
            paint.color = COLOR_FLASH_GOLD // Yellow flash
            paint.alpha = exp.alpha
            canvas.drawCircle(exp.x, exp.y, exp.radius, paint)

            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 8f
            paint.color = COLOR_FIRE_RED // Red border
            paint.alpha = exp.alpha
            canvas.drawCircle(exp.x, exp.y, exp.radius, paint)
        }

        // 6. Draw Sword Blade Trail
        drawBladeTrail(canvas)

        // Draw Sword Cursor Indicator/Crosshair
        drawCursorIndicator(canvas)

        // 7. Draw HUD (Hearts & Score)
        drawHUD(canvas)
        } finally {
            if (shakeSave >= 0) {
                canvas.restoreToCount(shakeSave)
            }
        }

        // 8. Overlays
        if (gameOver) {
            celebrationManager.draw(canvas)
            drawOverlay(canvas, strGameOver, "$strFinalScore: $score\n$strRestartHint")
        } else if (gamePaused) {
            drawOverlay(
                canvas,
                strGameFruit,
                "${context.getString(R.string.fruit_resume_desc, bladeNames[selectedBlade])}\n\n$strResumeHint"
            )
        }
    }

    private fun drawWoodenBackground(canvas: Canvas) {
        paint.reset()
        paint.isAntiAlias = true
        paint.color = COLOR_WOOD_BG // Wood brown
        canvas.drawColor(paint.color)

        // Wooden planks lines
        paint.color = COLOR_WOOD_LINE
        paint.strokeWidth = 4f
        val step = height / 6f
        for (i in 1..5) {
            val y = i * step
            canvas.drawLine(0f, y, width.toFloat(), y, paint)
        }
    }

    private fun drawActiveItem(canvas: Canvas, item: ActiveItem) {
        val cx = item.x
        val cy = item.y
        val r = item.radius

        paint.reset()
        paint.isAntiAlias = true
        paint.style = Paint.Style.FILL

        if (item.isBomb) {
            drawBomb(canvas, cx, cy, r, item.bombType)
            return
        }

        // Draw Fruit
        drawFruitWhole(canvas, cx, cy, r, item.speciesIndex)
    }

    private fun drawBomb(canvas: Canvas, cx: Float, cy: Float, r: Float, type: Int) {
        paint.reset()
        paint.isAntiAlias = true
        paint.style = Paint.Style.FILL

        when (type) {
            1 -> { // Cyber Mine (Neon hexagon with flashing red core)
                paint.color = COLOR_BLADE_CYBER
                tempPath.reset()
                for (i in 0 until 6) {
                    val angle = Math.toRadians((i * 60).toDouble())
                    val px = (cx + r * Math.cos(angle)).toFloat()
                    val py = (cy + r * Math.sin(angle)).toFloat()
                    if (i == 0) tempPath.moveTo(px, py) else tempPath.lineTo(px, py)
                }
                tempPath.close()
                canvas.drawPath(tempPath, paint)

                // Core
                paint.color = if ((frameNow / 200) % 2 == 0L) Color.RED else Color.BLACK
                canvas.drawCircle(cx, cy, r * 0.4f, paint)
            }
            2 -> { // Spike Bomb (Steel sphere with spikes)
                paint.color = COLOR_SPIKE_BOMB
                canvas.drawCircle(cx, cy, r, paint)

                // Spikes
                paint.strokeWidth = 6f
                paint.color = COLOR_SPIKE_TIP
                paint.style = Paint.Style.STROKE
                for (i in 0 until 8) {
                    val angle = Math.toRadians((i * 45).toDouble())
                    val sx = (cx + r * Math.cos(angle)).toFloat()
                    val sy = (cy + r * Math.sin(angle)).toFloat()
                    canvas.drawLine(cx, cy, sx + (r * 0.3f * Math.cos(angle)).toFloat(), sy + (r * 0.3f * Math.sin(angle)).toFloat(), paint)
                }
                paint.style = Paint.Style.FILL
            }
            else -> { // Classic Bomb (Black sphere + fuse + spark)
                paint.color = Color.BLACK
                canvas.drawCircle(cx, cy, r, paint)

                // Metal cap
                paint.color = COLOR_BOMB_CAP
                canvas.drawRect(cx - r * 0.25f, cy - r - 3f, cx + r * 0.25f, cy - r + 3f, paint)

                // Fuse line
                paint.color = COLOR_FUSE
                paint.strokeWidth = 3f
                paint.style = Paint.Style.STROKE
                tempPath.reset()
                tempPath.moveTo(cx, cy - r)
                tempPath.quadTo(cx + r * 0.5f, cy - r - 15f, cx + r * 0.6f, cy - r - 30f)
                canvas.drawPath(tempPath, paint)

                // Spark (Yellow/Orange)
                paint.style = Paint.Style.FILL
                paint.color = COLOR_FLASH_GOLD
                canvas.drawCircle(cx + r * 0.6f, cy - r - 30f, 8f, paint)
                paint.color = COLOR_FIRE_ORANGE
                canvas.drawCircle(cx + r * 0.6f, cy - r - 30f, 4f, paint)
            }
        }
    }

    private fun drawFruitWhole(canvas: Canvas, cx: Float, cy: Float, r: Float, species: Int) {
        val color = getFruitOuterColor(species)
        paint.color = color

        when (species) {
            0 -> { // Watermelon: green stripe oval
                tempRectF.set(cx - r * 1.2f, cy - r * 0.9f, cx + r * 1.2f, cy + r * 0.9f)
                canvas.drawOval(tempRectF, paint)
                // Dark stripes
                paint.color = COLOR_WM_STRIPE
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 4f
                tempRectF.set(cx - r * 0.8f, cy - r * 0.7f, cx + r * 0.8f, cy + r * 0.7f)
                canvas.drawArc(tempRectF, 0f, 360f, false, paint)
            }
            1 -> { // Apple: Red heart-round with stem
                canvas.drawCircle(cx, cy, r, paint)
                // Stem
                paint.color = COLOR_STEM
                paint.strokeWidth = 3.5f
                paint.style = Paint.Style.STROKE
                canvas.drawLine(cx, cy - r, cx + 5f, cy - r - 15f, paint)
            }
            2 -> { // Orange: Orange circle with textured circles
                canvas.drawCircle(cx, cy, r, paint)
                paint.color = COLOR_ORANGE_INNER
                canvas.drawCircle(cx, cy, r * 0.8f, paint)
            }
            3 -> { // Banana: Yellow crescent
                tempPath.reset()
                tempPath.moveTo(cx - r * 0.9f, cy)
                tempPath.quadTo(cx, cy + r * 0.7f, cx + r * 0.9f, cy - r * 0.2f)
                tempPath.quadTo(cx, cy + r * 0.3f, cx - r * 0.9f, cy)
                tempPath.close()
                canvas.drawPath(tempPath, paint)
            }
            4 -> { // Strawberry: red heart shape with yellow spots
                tempPath.reset()
                tempPath.moveTo(cx, cy - r)
                tempPath.quadTo(cx - r * 0.8f, cy - r * 0.5f, cx - r * 0.5f, cy + r * 0.6f)
                tempPath.lineTo(cx, cy + r)
                tempPath.lineTo(cx + r * 0.5f, cy + r * 0.6f)
                tempPath.quadTo(cx + r * 0.8f, cy - r * 0.5f, cx, cy - r)
                tempPath.close()
                canvas.drawPath(tempPath, paint)
            }
            5 -> { // Pineapple: yellow textured oval + green crown
                tempRectF.set(cx - r * 0.8f, cy - r * 1.1f, cx + r * 0.8f, cy + r * 1.1f)
                canvas.drawOval(tempRectF, paint)
                // Green crown leaves
                paint.color = COLOR_CROWN
                tempPath.reset()
                tempPath.moveTo(cx - r * 0.4f, cy - r * 1.0f)
                tempPath.lineTo(cx, cy - r * 1.6f)
                tempPath.lineTo(cx + r * 0.4f, cy - r * 1.0f)
                tempPath.close()
                canvas.drawPath(tempPath, paint)
            }
            else -> { // Default round colored fruit
                canvas.drawCircle(cx, cy, r, paint)
            }
        }
    }

    private fun drawFruitHalf(canvas: Canvas, half: SlicedHalf) {
        val cx = half.x
        val cy = half.y
        val r = 50f // standard half radius

        val halfSave = canvas.save()
        try {
            canvas.translate(cx, cy)
            canvas.rotate(half.angle)

            paint.reset()
            paint.isAntiAlias = true
            paint.style = Paint.Style.FILL
            
            // Draw Outer shell
            paint.color = getFruitOuterColor(half.speciesIndex)
            tempRectF.set(-r, -r, r, r)
            val startAngle = if (half.isLeftHalf) 90f else 270f
            canvas.drawArc(tempRectF, startAngle, 180f, true, paint)

            // Draw Inner flesh
            paint.color = getFruitInnerColor(half.speciesIndex)
            tempRectF.set(-r * 0.82f, -r * 0.82f, r * 0.82f, r * 0.82f)
            canvas.drawArc(tempRectF, startAngle, 180f, true, paint)

            // Draw Seeds / details for watermelon
            if (half.speciesIndex == 0) { // Watermelon seeds
                paint.color = Color.BLACK
                val offset = if (half.isLeftHalf) -r * 0.4f else r * 0.4f
                canvas.drawCircle(offset, -10f, 3f, paint)
                canvas.drawCircle(offset, 10f, 3f, paint)
            }
        } finally {
            canvas.restoreToCount(halfSave)
        }
    }

    private fun getFruitOuterColor(species: Int): Int = FRUIT_OUTER_COLORS[(species and 7)]

    private fun getFruitInnerColor(species: Int): Int = FRUIT_INNER_COLORS[(species and 7)]

    private fun getFruitJuiceColor(species: Int): Int = FRUIT_JUICE_COLORS[(species and 7)]

    // --- SWORD BLADE TRAIL RENDERING ---

    private fun drawBladeTrail(canvas: Canvas) {
        if (slashTrail.size < 2) return

        val blinkRed = frameNow - lastBombHitTime < 500L

        paint.reset()
        paint.isAntiAlias = true
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND

        // Connect trail points
        for (i in 0 until slashTrail.size - 1) {
            val p1 = slashTrail[i]
            val p2 = slashTrail[i + 1]
            val ratio = i.toFloat() / slashTrail.size

            // Fade opacity and thickness towards the start of the trail
            paint.strokeWidth = 3f + 16f * ratio
            paint.style = Paint.Style.STROKE

            if (blinkRed) {
                paint.color = Color.RED
            } else {
                paint.color = when (selectedBlade) {
                    1 -> COLOR_BLADE_FLAME // Fire Red-Orange
                    2 -> COLOR_BLADE_CYBER_TRAIL // Neon Pink-Magenta
                    3 -> COLOR_BLADE_SHADOW_TRAIL // Shadow Deep Purple
                    else -> COLOR_BLADE_STEEL_TRAIL // Steel white-cyan
                }
            }
            paint.alpha = (255 * ratio).toInt().coerceIn(0, 255)
            canvas.drawLine(p1.x, p1.y, p2.x, p2.y, paint)
        }

        // Draw active sword cursor tip
        paint.reset()
        paint.isAntiAlias = true
        paint.style = Paint.Style.FILL
        paint.color = if (blinkRed) Color.RED else Color.WHITE
        canvas.drawCircle(cursorX, cursorY, 10f, paint)
    }

    private fun drawCursorIndicator(canvas: Canvas) {
        val cx = cursorX
        val cy = cursorY
        val blinkRed = frameNow - lastBombHitTime < 500L
        
        paint.reset()
        paint.isAntiAlias = true
        
        // Glow Color based on selected blade
        val glowColor = if (blinkRed) {
            Color.RED
        } else {
            when (selectedBlade) {
                1 -> COLOR_BLADE_FLAME // Flame Orange
                2 -> COLOR_BLADE_CYBER // Cyber Cyan
                3 -> COLOR_BLADE_SHADOW // Shadow Violet
                else -> Color.WHITE // Steel Katana Silver-White
            }
        }
        
        // 1. Draw outer glowing ring
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3f
        paint.color = glowColor
        paint.alpha = 150
        canvas.drawCircle(cx, cy, 22f, paint)
        
        // 2. Draw inner solid core
        paint.style = Paint.Style.FILL
        paint.color = glowColor
        paint.alpha = 255
        canvas.drawCircle(cx, cy, 5f, paint)
        
        // 3. Draw crosshair lines extending outward
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2.5f
        paint.color = glowColor
        paint.alpha = 200
        canvas.drawLine(cx - 15f, cy, cx - 8f, cy, paint)
        canvas.drawLine(cx + 8f, cy, cx + 15f, cy, paint)
        canvas.drawLine(cx, cy - 15f, cx, cy - 8f, paint)
        canvas.drawLine(cx, cy + 8f, cx, cy + 15f, paint)
    }

    private fun drawHUD(canvas: Canvas) {
        paint.reset()
        paint.isAntiAlias = true
        val hudY = max(55f, height * 0.065f)
        val leftX = max(45f, width * 0.04f)
        val rightX = min(width - 45f, width * 0.96f)
        
        // Lives (Hearts)
        paint.color = COLOR_HEART_RED
        paint.textSize = 34f
        paint.textAlign = Paint.Align.LEFT
        val lifeStr = "♥ ".repeat(lives.coerceAtLeast(0))
        canvas.drawText(lifeStr, leftX, hudY, paint)

        // Blade selected Tag
        paint.color = Color.WHITE
        paint.textSize = 28f
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText(bladeNames[selectedBlade], width / 2f, hudY, paint)

        // Best / Score
        paint.textAlign = Paint.Align.RIGHT
        paint.textSize = 34f
        canvas.drawText(context.getString(R.string.fruit_best_score_format, best, score), rightX, hudY, paint)
    }

    private fun drawOverlay(canvas: Canvas, title: String, subtitle: String) {
        paint.reset()
        paint.isAntiAlias = true
        paint.color = COLOR_DIM_BG
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)

        paint.color = Color.WHITE
        paint.textSize = 80f
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.DEFAULT_BOLD
        canvas.drawText(title, width / 2f, height / 2f - 70f, paint)

        paint.textSize = 32f
        paint.typeface = Typeface.DEFAULT
        val lines = subtitle.split("\n")
        var yOffset = height / 2f + 20f
        for (line in lines) {
            canvas.drawText(line, width / 2f, yOffset, paint)
            yOffset += 45f
        }
    }

    private fun performWhirlwindSlash() {
        SoundManager.playSwoosh()
        val numPoints = 16
        val slashRadius = 90f
        val baseAngle = Random.nextDouble(0.0, Math.PI * 2.0)
        for (i in 0 until numPoints) {
            val angle = baseAngle + (i.toDouble() / numPoints) * Math.PI * 1.5
            val px = cursorX + (Math.cos(angle) * slashRadius).toFloat()
            val py = cursorY + (Math.sin(angle) * slashRadius).toFloat()
            slashTrail.add(PointF(px, py))
        }
        while (slashTrail.size > maxTrailSize * 2) {
            slashTrail.removeAt(0)
        }

        // Spawn burst blade particles
        val color = when (selectedBlade) {
            1 -> COLOR_BLADE_FLAME
            2 -> COLOR_BLADE_CYBER
            3 -> COLOR_BLADE_SHADOW_BURST
            else -> Color.WHITE
        }
        repeat(20) {
            if (trailParticles.size < MAX_TRAIL_PARTICLES) {
                val angle = Random.nextDouble(0.0, Math.PI * 2.0)
                val speed = Random.nextFloat() * 9f + 4f
                trailParticles.add(
                    TrailParticle(
                        x = cursorX,
                        y = cursorY,
                        vx = (Math.cos(angle) * speed).toFloat(),
                        vy = (Math.sin(angle) * speed).toFloat(),
                        color = color,
                        size = Random.nextFloat() * 10f + 4f,
                        alpha = 255
                    )
                )
            }
        }
        invalidate()
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (gameOver) {
            if (event.action == MotionEvent.ACTION_DOWN) {
                performClick()
                resetGame()
                startGame()
            }
            return true
        }

        if (gamePaused) {
            if (event.action == MotionEvent.ACTION_DOWN) {
                performClick()
                resume()
            }
            return true
        }

        cursorX = event.x.coerceIn(20f, (width - 20f).coerceAtLeast(20f))
        cursorY = event.y.coerceIn(20f, (height - 20f).coerceAtLeast(20f))

        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                performClick()
                slashTrail.clear()
                slashTrail.add(PointF(cursorX, cursorY))
                SoundManager.playSwoosh()
            }
            MotionEvent.ACTION_MOVE -> {
                slashTrail.add(PointF(cursorX, cursorY))
                if (slashTrail.size > maxTrailSize) {
                    slashTrail.removeAt(0)
                }
                // Blade particles on swipe
                val color = when (selectedBlade) {
                    1 -> COLOR_BLADE_FLAME_PARTICLE
                    2 -> COLOR_BLADE_CYBER
                    3 -> COLOR_BLADE_SHADOW
                    else -> Color.WHITE
                }
                if (trailParticles.size < MAX_TRAIL_PARTICLES) {
                    trailParticles.add(
                        TrailParticle(
                            x = cursorX,
                            y = cursorY,
                            vx = Random.nextFloat() * 4f - 2f,
                            vy = Random.nextFloat() * 4f - 2f,
                            color = color,
                            size = Random.nextFloat() * 8f + 4f,
                            alpha = 220
                        )
                    )
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                // Let trail dissipate naturally
            }
        }
        invalidate()
        return true
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (gameOver) {
            if (event != null && event.repeatCount > 0) return true
            if (keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
                keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_BUTTON_A || keyCode == KeyEvent.KEYCODE_SPACE) {
                resetGame()
                startGame()
                return true
            }
            return super.onKeyDown(keyCode, event)
        }

        if (gamePaused) {
            when (keyCode) {
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_LEFT -> {
                    selectedBlade = (selectedBlade - 1 + 4) % 4
                    context.getSharedPreferences("fruit_settings", Context.MODE_PRIVATE)
                        .edit().putInt("selected_blade", selectedBlade).apply()
                    SoundManager.playClick()
                    invalidate()
                    return true
                }
                KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    selectedBlade = (selectedBlade + 1) % 4
                    context.getSharedPreferences("fruit_settings", Context.MODE_PRIVATE)
                        .edit().putInt("selected_blade", selectedBlade).apply()
                    SoundManager.playClick()
                    invalidate()
                    return true
                }
                KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_SPACE -> {
                    if (event != null && event.repeatCount > 0) return true
                    resume()
                    return true
                }
            }
            return super.onKeyDown(keyCode, event)
        }

        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_W -> {
                pressedKeys.add(KeyEvent.KEYCODE_DPAD_UP)
                slashTrail.add(PointF(cursorX, cursorY))
                if (slashTrail.size > maxTrailSize) slashTrail.removeAt(0)
                SoundManager.playSwoosh()
                invalidate()
                return true
            }
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_S -> {
                pressedKeys.add(KeyEvent.KEYCODE_DPAD_DOWN)
                slashTrail.add(PointF(cursorX, cursorY))
                if (slashTrail.size > maxTrailSize) slashTrail.removeAt(0)
                SoundManager.playSwoosh()
                invalidate()
                return true
            }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_A -> {
                pressedKeys.add(KeyEvent.KEYCODE_DPAD_LEFT)
                slashTrail.add(PointF(cursorX, cursorY))
                if (slashTrail.size > maxTrailSize) slashTrail.removeAt(0)
                SoundManager.playSwoosh()
                invalidate()
                return true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_D -> {
                pressedKeys.add(KeyEvent.KEYCODE_DPAD_RIGHT)
                slashTrail.add(PointF(cursorX, cursorY))
                if (slashTrail.size > maxTrailSize) slashTrail.removeAt(0)
                SoundManager.playSwoosh()
                invalidate()
                return true
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_SPACE -> {
                performWhirlwindSlash()
                return true
            }
            KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_SETTINGS, KeyEvent.KEYCODE_M, KeyEvent.KEYCODE_O -> {
                showOptions()
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_W -> pressedKeys.remove(KeyEvent.KEYCODE_DPAD_UP)
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_S -> pressedKeys.remove(KeyEvent.KEYCODE_DPAD_DOWN)
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_A -> pressedKeys.remove(KeyEvent.KEYCODE_DPAD_LEFT)
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_D -> pressedKeys.remove(KeyEvent.KEYCODE_DPAD_RIGHT)
            else -> pressedKeys.remove(keyCode)
        }
        return super.onKeyUp(keyCode, event)
    }

    private fun showOptions() {
        pause()
        FruitOptionsDialog.show(context) {
            val prefs = context.getSharedPreferences("fruit_settings", Context.MODE_PRIVATE)
            selectedBlade = prefs.getInt("selected_blade", 0).coerceIn(0, 3)
            resume()
        }
    }
}
