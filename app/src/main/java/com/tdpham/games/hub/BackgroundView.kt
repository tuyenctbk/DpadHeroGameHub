package com.tdpham.games.hub

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.View
import com.tdpham.games.common.GameEnvironment
import java.util.Random

class BackgroundView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    companion object {
        private const val COLOR_GRADIENT_TOP: Int = 0xFF1A237E.toInt()
        private const val COLOR_GRID_BG: Int = 0xFF06090C.toInt()
        private const val COLOR_GRID_LINE: Int = 0xFF0A1017.toInt()
        private const val GRID_SPACING = 100f
        private const val PARTICLE_COUNT = 36

        private val SAFE_BGS = arrayOf(
            GameEnvironment.BackgroundType.GRADIENT,
            GameEnvironment.BackgroundType.GRID
        )
        private val PALETTE = intArrayOf(0x2800E5FF, 0x24EC4899, 0x22A855F7, 0x1CFACC15)
    }

    private val bgGradientPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_GRID_LINE
        strokeWidth = 2f
        style = Paint.Style.STROKE
    }
    private val bokehPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val random = Random()
    private var bgType = GameEnvironment.BackgroundType.GRADIENT
    private var isLoopActive = false

    private var cachedWidth = 0f
    private var cachedHeight = 0f
    private var gridLinesPts = FloatArray(0)

    private val particles = Array(PARTICLE_COUNT) { idx ->
        GameEnvironment.Particle(
            x = random.nextFloat() * 2000f,
            y = random.nextFloat() * 2000f,
            speed = random.nextFloat() * 0.75f + 0.35f,
            vx = random.nextFloat() * 0.45f - 0.225f,
            size = random.nextFloat() * 2.2f + 1.2f,
            color = PALETTE[idx % PALETTE.size]
        )
    }

    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            if (!isLoopActive) return
            stepParticles()
            invalidate()
            handler.postDelayed(this, 33L)
        }
    }

    private val themeRotator = object : Runnable {
        override fun run() {
            if (!isLoopActive) return
            bgType = SAFE_BGS[random.nextInt(SAFE_BGS.size)]
            handler.postDelayed(this, 30000L)
        }
    }

    private fun stepParticles() {
        val w = cachedWidth
        val h = cachedHeight
        if (w <= 0f || h <= 0f) return
        for (i in particles.indices) {
            val p = particles[i]
            p.y -= p.speed
            p.x += p.vx
            if (p.y < 0f) {
                p.y = h
                p.x = random.nextFloat() * w
            }
        }
    }

    private fun canRunLoop(): Boolean {
        return isAttachedToWindow && isShown && hasWindowFocus()
    }

    private fun startLoop() {
        if (isLoopActive) return
        isLoopActive = true
        handler.removeCallbacks(ticker)
        handler.removeCallbacks(themeRotator)
        handler.post(ticker)
        handler.postDelayed(themeRotator, 15000L)
    }

    private fun stopLoop() {
        if (!isLoopActive) {
            handler.removeCallbacks(ticker)
            handler.removeCallbacks(themeRotator)
            return
        }
        isLoopActive = false
        handler.removeCallbacks(ticker)
        handler.removeCallbacks(themeRotator)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        cachedWidth = w.toFloat()
        cachedHeight = h.toFloat()
        if (w <= 0 || h <= 0) {
            gridLinesPts = FloatArray(0)
            return
        }

        bgGradientPaint.shader = LinearGradient(
            0f, 0f, 0f, cachedHeight,
            COLOR_GRADIENT_TOP, Color.BLACK,
            Shader.TileMode.CLAMP
        )

        val vCount = (cachedWidth / GRID_SPACING).toInt() + 1
        val hCount = (cachedHeight / GRID_SPACING).toInt() + 1
        val pts = FloatArray((vCount + hCount) * 4)
        var offset = 0
        for (i in 0 until vCount) {
            val x = i * GRID_SPACING
            pts[offset++] = x
            pts[offset++] = 0f
            pts[offset++] = x
            pts[offset++] = cachedHeight
        }
        for (i in 0 until hCount) {
            val y = i * GRID_SPACING
            pts[offset++] = 0f
            pts[offset++] = y
            pts[offset++] = cachedWidth
            pts[offset++] = y
        }
        gridLinesPts = pts
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (canRunLoop()) startLoop()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (canRunLoop()) startLoop() else stopLoop()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == VISIBLE && canRunLoop()) startLoop() else stopLoop()
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (hasWindowFocus && isAttachedToWindow && isShown) {
            startLoop()
        } else {
            stopLoop()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = cachedWidth
        val h = cachedHeight
        if (w <= 0f || h <= 0f) return

        if (bgType == GameEnvironment.BackgroundType.GRID) {
            canvas.drawColor(COLOR_GRID_BG)
            if (gridLinesPts.isNotEmpty()) {
                canvas.drawLines(gridLinesPts, gridPaint)
            }
        } else {
            canvas.drawRect(0f, 0f, w, h, bgGradientPaint)
        }

        // Subtle floating ambient neon synthwave bokeh particles (zero per-frame allocations)
        for (i in particles.indices) {
            val p = particles[i]
            val drawX = ((p.x % w) + w) % w
            val drawY = ((p.y % h) + h) % h
            bokehPaint.color = p.color
            canvas.drawCircle(drawX, drawY, p.size * 2.1f, bokehPaint)
            canvas.drawCircle(drawX, drawY, p.size, bokehPaint)
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        stopLoop()
    }
}
