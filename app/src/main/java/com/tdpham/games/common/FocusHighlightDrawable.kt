package com.tdpham.games.common

import android.animation.ValueAnimator
import android.graphics.*
import android.graphics.drawable.Drawable
import android.view.MotionEvent
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator

/**
 * Custom dynamic Drawable that renders an animated multi-layered neon glow border
 * and ambient halo for focused interactive UI elements on Android TV.
 */
class FocusHighlightDrawable(
    private var glowColor: Int = DEFAULT_GLOW_COLOR,
    private var cornerRadius: Float = 24f,
    private var strokeWidth: Float = 6f
) : Drawable() {

    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = this@FocusHighlightDrawable.strokeWidth
        color = glowColor
    }

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = this@FocusHighlightDrawable.strokeWidth * 2.5f
        color = glowColor
        alpha = 90
        maskFilter = BlurMaskFilter(16f, BlurMaskFilter.Blur.NORMAL)
    }

    private val boundsRect = RectF()
    private var pulseAlpha = 1.0f

    fun setGlowColor(color: Int) {
        glowColor = color
        strokePaint.color = color
        glowPaint.color = color
        invalidateSelf()
    }

    fun setPulseAlpha(alpha: Float) {
        pulseAlpha = alpha.coerceIn(0f, 1f)
        strokePaint.alpha = (255 * pulseAlpha).toInt()
        glowPaint.alpha = (100 * pulseAlpha).toInt()
        invalidateSelf()
    }

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        val inset = strokeWidth / 2f + 4f
        boundsRect.set(
            bounds.left + inset,
            bounds.top + inset,
            bounds.right - inset,
            bounds.bottom - inset
        )
    }

    override fun draw(canvas: Canvas) {
        if (boundsRect.isEmpty) return

        // 1. Draw outer ambient blurred neon glow
        canvas.drawRoundRect(boundsRect, cornerRadius, cornerRadius, glowPaint)

        // 2. Draw crisp foreground accent border
        canvas.drawRoundRect(boundsRect, cornerRadius, cornerRadius, strokePaint)
    }

    override fun setAlpha(alpha: Int) {
        strokePaint.alpha = alpha
        glowPaint.alpha = (alpha * 0.4f).toInt()
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        strokePaint.colorFilter = colorFilter
        glowPaint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    companion object {
        private const val DEFAULT_GLOW_COLOR = 0xFF00E5FF.toInt()

        /**
         * Cancels any active infinite focus-pulse animator on [view] so it does not keep
         * scheduling VSYNC callbacks while the host window is paused, occluded, or backgrounded.
         */
        fun pausePulse(view: View?) {
            if (view == null) return
            (view.getTag(com.tdpham.games.R.id.tag_pulse_anim) as? ValueAnimator)?.cancel()
            view.setTag(com.tdpham.games.R.id.tag_pulse_anim, null)
            view.animate().cancel()
        }

        /**
         * Restarts the subtle focus pulse for [view] only if it is currently attached,
         * focused, and its host window has focus.
         */
        fun resumePulse(view: View?, scaleFactor: Float = 1.12f) {
            if (view == null || !view.isAttachedToWindow || !view.hasFocus() || !view.hasWindowFocus()) return
            val existing = view.getTag(com.tdpham.games.R.id.tag_pulse_anim) as? ValueAnimator
            if (existing?.isRunning == true) return
            startPulseAnimator(view, scaleFactor)
        }

        private fun startPulseAnimator(v: View, scaleFactor: Float) {
            (v.getTag(com.tdpham.games.R.id.tag_pulse_anim) as? ValueAnimator)?.cancel()
            val pulseAnim = ValueAnimator.ofFloat(scaleFactor, scaleFactor + 0.035f).apply {
                duration = 900L
                interpolator = AccelerateDecelerateInterpolator()
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
                addUpdateListener { animator ->
                    if (!v.isAttachedToWindow || !v.hasFocus() || !v.hasWindowFocus()) {
                        animator.cancel()
                        v.setTag(com.tdpham.games.R.id.tag_pulse_anim, null)
                        return@addUpdateListener
                    }
                    val s = animator.animatedValue as Float
                    v.scaleX = s
                    v.scaleY = s
                }
                start()
            }
            v.setTag(com.tdpham.games.R.id.tag_pulse_anim, pulseAnim)
        }

        /**
         * Attaches high-polish TV D-pad focus scaling, glowing elevation, and responsive bounce
         * using ViewPropertyAnimator to any interactive View.
         */
        fun attach(
            view: View,
            scaleFactor: Float = 1.18f,
            elevationZ: Float = 36f,
            onFocusChanged: ((Boolean) -> Unit)? = null
        ) {
            view.setOnFocusChangeListener { v, hasFocus ->
                pausePulse(v)

                if (hasFocus) {
                    SoundManager.playDpadMove()
                    HapticManager.vibrateClick(v.context)

                    // Stage 1: Fast initial pop/bounce outward using ViewPropertyAnimator
                    val peakScale = scaleFactor * 1.06f
                    v.animate()
                        .scaleX(peakScale)
                        .scaleY(peakScale)
                        .translationZ(elevationZ * 1.2f)
                        .setInterpolator(OvershootInterpolator(3.0f))
                        .setDuration(180)
                        .withEndAction {
                            if (v.hasFocus() && v.isAttachedToWindow && v.hasWindowFocus()) {
                                // Stage 2: Smooth settling bounce back to steady focused size
                                v.animate()
                                    .scaleX(scaleFactor)
                                    .scaleY(scaleFactor)
                                    .translationZ(elevationZ)
                                    .setInterpolator(DecelerateInterpolator(1.8f))
                                    .setDuration(120)
                                    .withEndAction {
                                        if (v.hasFocus() && v.isAttachedToWindow && v.hasWindowFocus()) {
                                            startPulseAnimator(v, scaleFactor)
                                        }
                                    }
                                    .start()
                            }
                        }
                        .start()
                } else {
                    v.setTag(com.tdpham.games.R.id.tag_pulse_anim, null)
                    v.animate()
                        .scaleX(1.0f)
                        .scaleY(1.0f)
                        .translationZ(0f)
                        .setInterpolator(DecelerateInterpolator(2.0f))
                        .setDuration(180)
                        .start()
                }
                onFocusChanged?.invoke(hasFocus)
            }

            view.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {}
                override fun onViewDetachedFromWindow(v: View) {
                    pausePulse(v)
                }
            })

            view.setOnHoverListener { v, event ->
                if (event.action == MotionEvent.ACTION_HOVER_ENTER) {
                    v.requestFocus()
                }
                false
            }
        }
    }
}
