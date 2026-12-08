package com.tdpham.games.hub

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import com.tdpham.games.R
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Zero-allocation Canvas-based Retro Synthwave Splash View.
 * Features scrolling neon perspective horizon grid, twinkling starfield,
 * glowing hexagonal D-Pad Arcade emblem, neon title bloom, and progress bar.
 */
class RetroSplashCanvasView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    companion object {
        private const val COLOR_BG_TOP: Int = 0xFF040712.toInt()
        private const val COLOR_BG_MID: Int = 0xFF0B1024.toInt()
        private const val COLOR_BG_BOT: Int = 0xFF1A0B2E.toInt()
        private const val COLOR_AURA_INNER: Int = 0x5500E5FF
        private const val COLOR_AURA_MID: Int = 0x28EC4899
        private const val COLOR_BADGE_1: Int = 0xFF131C3A.toInt()
        private const val COLOR_BADGE_2: Int = 0xFF1E1245.toInt()
        private const val COLOR_BADGE_3: Int = 0xFF28104E.toInt()
        private const val COLOR_CYAN: Int = 0xFF00E5FF.toInt()
        private const val COLOR_SKY: Int = 0xFF38BDF8.toInt()
        private const val COLOR_PURPLE: Int = 0xFFA855F7.toInt()
        private const val COLOR_VIOLET: Int = 0xFF8B5CF6.toInt()
        private const val COLOR_PINK: Int = 0xFFEC4899.toInt()
        private const val COLOR_YELLOW: Int = 0xFFFACC15.toInt()
        private const val COLOR_BAR_BG: Int = 0xFF1E293B.toInt()
        private const val COLOR_SCANLINE: Int = 0x12FFFFFF

        private const val H_LINES = 9
        private const val V_LINES = 14
        private const val SCANLINE_STEP = 5f

        private val BG_COLORS = intArrayOf(COLOR_BG_TOP, COLOR_BG_MID, COLOR_BG_BOT)
        private val BG_STOPS = floatArrayOf(0f, 0.58f, 1f)
        private val AURA_COLORS = intArrayOf(COLOR_AURA_INNER, COLOR_AURA_MID, Color.TRANSPARENT)
        private val AURA_STOPS = floatArrayOf(0f, 0.5f, 1f)
        private val BADGE_FILL_COLORS = intArrayOf(COLOR_BADGE_1, COLOR_BADGE_2, COLOR_BADGE_3)
        private val BADGE_BORDER_COLORS = intArrayOf(COLOR_CYAN, COLOR_PURPLE, COLOR_PINK)
        private val BAR_COLORS = intArrayOf(COLOR_CYAN, COLOR_VIOLET, COLOR_PINK)

        private val HEX_COS = FloatArray(6) { i -> cos(Math.toRadians(60.0 * i - 30.0)).toFloat() }
        private val HEX_SIN = FloatArray(6) { i -> sin(Math.toRadians(60.0 * i - 30.0)).toFloat() }
    }

    var onSplashFinished: (() -> Unit)? = null

    // Cached strings to avoid AssetManager/JNI lookups inside onDraw()
    private val splashTitle: String = context.getString(R.string.splash_title)
    private val splashSubtitle: String = context.getString(R.string.splash_subtitle)

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val auraPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val horizonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_PINK
        strokeWidth = 3f
        style = Paint.Style.STROKE
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_SKY
        strokeWidth = 2f
        style = Paint.Style.STROKE
    }
    private val glowRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val badgeFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val badgeBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
    }
    private val dpadFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }
    private val dpadAccentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        letterSpacing = 0.14f
    }
    private val subTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_SKY
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        letterSpacing = 0.24f
    }
    private val particlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val starPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }
    private val barBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_BAR_BG
        style = Paint.Style.FILL
    }
    private val barFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val scanlinePaint = Paint().apply {
        color = COLOR_SCANLINE
        strokeWidth = 1.5f
    }

    // Pre-allocated geometry to guarantee zero allocations in onDraw()
    private val hexPath = Path()
    private val tempRect = RectF()
    private val barBgRect = RectF()
    private val barFillRect = RectF()
    private val hGridPts = FloatArray(H_LINES * 4)
    private val vGridPts = FloatArray((V_LINES + 1) * 4)
    private var scanlinePts = FloatArray(0)

    private var cachedWidth = 0f
    private var cachedHeight = 0f
    private var cachedBarWidth = 220f
    private var cachedBarHeight = 8f
    private var cachedBarY = 0f
    private var cachedBarLeft = 0f
    private var cachedBarRight = 0f
    private var cachedBarRadius = 4f
    private var badgeGradient: LinearGradient? = null
    private var barGradient: LinearGradient? = null

    private var progress: Float = 0f
    private var animator: ValueAnimator? = null
    private var hasCompletedOrStopped = false

    private data class Particle(
        val cosAngle: Float,
        val sinAngle: Float,
        val speedFactor: Float,
        val size: Float,
        val color: Int
    )

    private data class Star(
        val xNorm: Float,
        val yNorm: Float,
        val radius: Float,
        val phase: Float
    )

    private val particles = Array(40) { idx ->
        val angle = Random.nextFloat() * (2f * Math.PI.toFloat())
        val speedFactor = 0.16f + Random.nextFloat() * 0.34f
        val size = 2.5f + Random.nextFloat() * 4.5f
        val color = when (idx % 3) {
            0 -> COLOR_CYAN
            1 -> COLOR_PINK
            else -> COLOR_YELLOW
        }
        Particle(cos(angle), sin(angle), speedFactor, size, color)
    }

    private val stars = Array(48) {
        Star(
            xNorm = Random.nextFloat(),
            yNorm = Random.nextFloat() * 0.56f,
            radius = 1.2f + Random.nextFloat() * 2.2f,
            phase = Random.nextFloat() * 6.28f
        )
    }

    init {
        isFocusable = false
    }

    fun startAnimation(durationMs: Long = 1400L) {
        stopAnimation()
        hasCompletedOrStopped = false
        progress = 0f
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = durationMs
            interpolator = DecelerateInterpolator(1.2f)
            addUpdateListener {
                progress = it.animatedValue as Float
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                private var cancelled = false
                override fun onAnimationCancel(animation: Animator) {
                    cancelled = true
                }

                override fun onAnimationEnd(animation: Animator) {
                    if (cancelled) return
                    hasCompletedOrStopped = true
                    progress = 1f
                    invalidate()
                    onSplashFinished?.invoke()
                }
            })
            start()
        }
    }

    fun stopAnimation() {
        hasCompletedOrStopped = true
        animator?.let { anim ->
            anim.removeAllUpdateListeners()
            anim.removeAllListeners()
            anim.cancel()
        }
        animator = null
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        cachedWidth = w.toFloat()
        cachedHeight = h.toFloat()
        if (w <= 0 || h <= 0) return

        val cx = cachedWidth / 2f
        val cy = cachedHeight / 2f
        val unit = min(cachedWidth, cachedHeight)

        bgPaint.shader = LinearGradient(
            0f, 0f, 0f, cachedHeight,
            BG_COLORS,
            BG_STOPS,
            Shader.TileMode.CLAMP
        )

        auraPaint.shader = RadialGradient(
            cx, cy - unit * 0.145f, (unit * 0.42f).coerceAtLeast(1f),
            AURA_COLORS,
            AURA_STOPS,
            Shader.TileMode.CLAMP
        )

        val emblemR = unit * 0.145f
        val emblemY = cy - unit * 0.145f
        badgeGradient = LinearGradient(
            cx - emblemR, emblemY - emblemR,
            cx + emblemR, emblemY + emblemR,
            BADGE_FILL_COLORS,
            null,
            Shader.TileMode.CLAMP
        )
        badgeFillPaint.shader = badgeGradient

        badgeBorderPaint.shader = LinearGradient(
            cx - emblemR, emblemY - emblemR,
            cx + emblemR, emblemY + emblemR,
            BADGE_BORDER_COLORS,
            null,
            Shader.TileMode.CLAMP
        )

        cachedBarWidth = (unit * 0.46f).coerceIn(220f, 440f)
        cachedBarHeight = (unit * 0.013f).coerceIn(7f, 12f)
        cachedBarLeft = cx - cachedBarWidth / 2f
        cachedBarRight = cx + cachedBarWidth / 2f
        cachedBarY = cy + unit * 0.255f
        cachedBarRadius = cachedBarHeight / 2f
        barBgRect.set(cachedBarLeft, cachedBarY, cachedBarRight, cachedBarY + cachedBarHeight)

        barGradient = LinearGradient(
            cachedBarLeft, cachedBarY, cachedBarRight, cachedBarY,
            BAR_COLORS,
            null,
            Shader.TileMode.CLAMP
        )
        barFillPaint.shader = barGradient

        gridPaint.strokeWidth = (unit * 0.0025f).coerceAtLeast(1.5f)
        glowRingPaint.strokeWidth = (unit * 0.0045f).coerceAtLeast(2.5f)
        badgeBorderPaint.strokeWidth = (unit * 0.007f).coerceAtLeast(4f)
        titlePaint.textSize = (unit * 0.068f).coerceIn(28f, 68f)
        subTextPaint.textSize = (unit * 0.024f).coerceIn(13f, 24f)

        // Precompute static perspective vertical grid lines
        val horizonY = cy + unit * 0.08f
        for (i in 0..V_LINES) {
            val startX = (cachedWidth / V_LINES) * i
            val bottomX = cx + (startX - cx) * 2.9f
            val base = i * 4
            vGridPts[base] = startX
            vGridPts[base + 1] = horizonY
            vGridPts[base + 2] = bottomX
            vGridPts[base + 3] = cachedHeight
        }

        // Precompute static CRT scanline segments for a single drawLines call
        val scanCount = ((cachedHeight / SCANLINE_STEP).toInt() + 1).coerceAtLeast(0)
        scanlinePts = FloatArray(scanCount * 4)
        for (i in 0 until scanCount) {
            val sy = i * SCANLINE_STEP
            val base = i * 4
            scanlinePts[base] = 0f
            scanlinePts[base + 1] = sy
            scanlinePts[base + 2] = cachedWidth
            scanlinePts[base + 3] = sy
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (animator == null && !hasCompletedOrStopped) {
            startAnimation(1400L)
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        stopAnimation()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = cachedWidth
        val h = cachedHeight
        if (w <= 0f || h <= 0f) return

        val cx = w / 2f
        val cy = h / 2f
        val unit = min(w, h)

        // 1. Deep Synthwave Gradient & Radial Aurora
        canvas.drawRect(0f, 0f, w, h, bgPaint)
        auraPaint.alpha = (180 + (75 * progress)).toInt().coerceIn(0, 255)
        canvas.drawRect(0f, 0f, w, h, auraPaint)

        // 2. Twinkling Starfield
        val minStarProgress = progress.coerceAtLeast(0.25f)
        for (i in stars.indices) {
            val star = stars[i]
            val twinkle = 0.45f + 0.55f * sin(star.phase + progress * 9f)
            starPaint.alpha = (twinkle * 210 * minStarProgress).toInt().coerceIn(0, 255)
            canvas.drawCircle(star.xNorm * w, star.yNorm * h, star.radius, starPaint)
        }

        // 3. Scrolling Perspective Neon Grid
        val horizonY = cy + unit * 0.08f
        gridPaint.alpha = (35 + (115 * progress)).toInt().coerceIn(0, 255)
        val scrollFrac = (progress * 1.6f) % 1f
        val gridSpanH = h - horizonY
        for (i in 0 until H_LINES) {
            val ratio = (i + scrollFrac) / H_LINES.toFloat()
            val y = horizonY + gridSpanH * (ratio * ratio)
            val base = i * 4
            hGridPts[base] = 0f
            hGridPts[base + 1] = y
            hGridPts[base + 2] = w
            hGridPts[base + 3] = y
        }
        canvas.drawLines(hGridPts, gridPaint)
        canvas.drawLines(vGridPts, gridPaint)

        horizonPaint.alpha = (110 + (120 * progress)).toInt().coerceIn(0, 255)
        canvas.drawLine(0f, horizonY, w, horizonY, horizonPaint)

        // 4. Radial Particle Burst
        val burstProgress = (progress * 1.15f).coerceIn(0f, 1f)
        val emblemY = cy - unit * 0.145f
        val burstAlpha = ((1f - burstProgress) * 240).toInt().coerceIn(0, 255)
        if (burstAlpha > 0) {
            for (i in particles.indices) {
                val p = particles[i]
                val dist = unit * p.speedFactor * burstProgress
                val px = cx + p.cosAngle * dist
                val py = emblemY + p.sinAngle * dist * 0.72f
                particlePaint.color = p.color
                particlePaint.alpha = burstAlpha
                canvas.drawCircle(px, py, p.size, particlePaint)
            }
        }

        // 5. Center Hexagonal D-Pad Arcade Emblem
        val inv = 1f - progress
        val easeOutBack = 1f - inv * inv * inv
        val emblemScale = (0.45f + 0.55f * easeOutBack).coerceIn(0.45f, 1.05f)
        val emblemR = unit * 0.145f * emblemScale

        // Outer Neon Pulse Rings
        glowRingPaint.color = COLOR_CYAN
        glowRingPaint.alpha = ((1f - progress * 0.35f) * 190).toInt().coerceIn(0, 255)
        canvas.drawCircle(cx, emblemY, emblemR * (1.22f + progress * 0.14f), glowRingPaint)

        glowRingPaint.color = COLOR_PINK
        glowRingPaint.alpha = (210 * progress).toInt().coerceIn(0, 255)
        canvas.drawCircle(cx, emblemY, emblemR * 1.08f, glowRingPaint)

        // Hexagon Badge
        hexPath.reset()
        for (i in 0 until 6) {
            val vx = cx + emblemR * HEX_COS[i]
            val vy = emblemY + emblemR * HEX_SIN[i]
            if (i == 0) hexPath.moveTo(vx, vy) else hexPath.lineTo(vx, vy)
        }
        hexPath.close()

        val badgeAlpha = (255 * (progress * 1.5f).coerceIn(0f, 1f)).toInt()
        badgeFillPaint.alpha = badgeAlpha
        canvas.drawPath(hexPath, badgeFillPaint)

        badgeBorderPaint.alpha = badgeAlpha
        canvas.drawPath(hexPath, badgeBorderPaint)

        // Crisp Stylized D-Pad + A/B Arcade Buttons inside Hexagon
        dpadFillPaint.alpha = badgeAlpha
        val dpadCx = cx - emblemR * 0.18f
        val armLen = emblemR * 0.42f
        val armThick = emblemR * 0.155f
        val cornerR = armThick * 0.32f
        // Horizontal D-pad bar
        tempRect.set(dpadCx - armLen, emblemY - armThick, dpadCx + armLen, emblemY + armThick)
        canvas.drawRoundRect(tempRect, cornerR, cornerR, dpadFillPaint)
        // Vertical D-pad bar
        tempRect.set(dpadCx - armThick, emblemY - armLen, dpadCx + armThick, emblemY + armLen)
        canvas.drawRoundRect(tempRect, cornerR, cornerR, dpadFillPaint)
        // Center pivot dot
        dpadAccentPaint.color = COLOR_CYAN
        dpadAccentPaint.alpha = badgeAlpha
        canvas.drawCircle(dpadCx, emblemY, armThick * 0.45f, dpadAccentPaint)

        // Dual Neon Arcade Action Buttons (Right side of emblem)
        val btnR = emblemR * 0.135f
        dpadAccentPaint.color = COLOR_PINK
        dpadAccentPaint.alpha = badgeAlpha
        canvas.drawCircle(cx + emblemR * 0.42f, emblemY - emblemR * 0.16f, btnR, dpadAccentPaint)
        dpadAccentPaint.color = COLOR_YELLOW
        dpadAccentPaint.alpha = badgeAlpha
        canvas.drawCircle(cx + emblemR * 0.28f, emblemY + emblemR * 0.20f, btnR, dpadAccentPaint)

        // 6. Brand Typography ("D-PAD ARCADE")
        val textAlpha = (255 * (progress * 1.45f).coerceIn(0f, 1f)).toInt()
        val slideOffset = (1f - easeOutBack) * (unit * 0.03f)
        val titleY = cy + unit * 0.14f + slideOffset

        titlePaint.alpha = textAlpha
        if (progress > 0.01f) {
            titlePaint.setShadowLayer(16f * progress, 0f, 0f, COLOR_CYAN)
        }
        canvas.drawText(splashTitle, cx, titleY, titlePaint)
        if (progress > 0.01f) {
            titlePaint.clearShadowLayer()
        }

        subTextPaint.alpha = (textAlpha * 0.9f).toInt()
        canvas.drawText(splashSubtitle, cx, titleY + unit * 0.055f, subTextPaint)

        // 7. Sleek Neon Loading Progress Bar
        canvas.drawRoundRect(barBgRect, cachedBarRadius, cachedBarRadius, barBgPaint)

        val fillWidth = (cachedBarWidth * progress).coerceAtLeast(cachedBarHeight)
        barFillRect.set(
            cachedBarLeft,
            cachedBarY,
            (cachedBarLeft + fillWidth).coerceAtMost(cachedBarRight),
            cachedBarY + cachedBarHeight
        )
        canvas.drawRoundRect(barFillRect, cachedBarRadius, cachedBarRadius, barFillPaint)

        // 8. Subtle CRT Scanlines
        if (scanlinePts.isNotEmpty()) {
            canvas.drawLines(scanlinePts, scanlinePaint)
        }
    }
}
