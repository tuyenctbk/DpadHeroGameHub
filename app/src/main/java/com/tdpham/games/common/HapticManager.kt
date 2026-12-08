package com.tdpham.games.common

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import java.util.concurrent.Executors

object HapticManager {

    private val hapticExecutor = Executors.newSingleThreadExecutor()
    private val SUCCESS_TIMINGS = longArrayOf(0, 45, 60, 80)
    private val EXPLOSION_TIMINGS = longArrayOf(0, 80, 50, 140, 60, 180)
    private const val MAX_QUEUE_AGE_MS = 200L

    fun getVibrator(context: Context): Vibrator? {
        val appContext = context.applicationContext ?: context
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vibratorManager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun getActiveIntensity(context: Context): Int {
        if (!SettingsManager.isHapticEnabled(context)) return 0
        return SettingsManager.getHapticIntensity(context)
    }

    private fun scaleAmplitude(intensity: Int, baseAmplitude: Int): Int {
        val scaled = (baseAmplitude * (intensity / 100f)).toInt()
        return scaled.coerceIn(1, 255)
    }

    /**
     * Subtle 15ms tick for button navigations, focus transitions, card selections.
     */
    fun vibrateClick(context: Context) {
        val appContext = context.applicationContext ?: context
        val intensity = getActiveIntensity(appContext)
        if (intensity <= 0) return
        val queuedAt = System.currentTimeMillis()
        hapticExecutor.execute {
            if (System.currentTimeMillis() - queuedAt > MAX_QUEUE_AGE_MS) return@execute
            try {
                val vibrator = getVibrator(appContext) ?: return@execute
                if (!vibrator.hasVibrator()) return@execute

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && vibrator.hasAmplitudeControl()) {
                    val amp = scaleAmplitude(intensity, 100)
                    vibrator.vibrate(VibrationEffect.createOneShot(15, amp))
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val amp = scaleAmplitude(intensity, 80)
                    vibrator.vibrate(VibrationEffect.createOneShot(15, amp))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(15)
                }
            } catch (_: Throwable) {}
        }
    }

    /**
     * Crisp 35ms pulse for scoring, eating dots, clearing lines, or flipping cards.
     */
    fun vibrateScore(context: Context) {
        val appContext = context.applicationContext ?: context
        val intensity = getActiveIntensity(appContext)
        if (intensity <= 0) return
        val queuedAt = System.currentTimeMillis()
        hapticExecutor.execute {
            if (System.currentTimeMillis() - queuedAt > MAX_QUEUE_AGE_MS) return@execute
            try {
                val vibrator = getVibrator(appContext) ?: return@execute
                if (!vibrator.hasVibrator()) return@execute

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val amp = scaleAmplitude(intensity, 150)
                    vibrator.vibrate(VibrationEffect.createOneShot(35, amp))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(35)
                }
            } catch (_: Throwable) {}
        }
    }

    /**
     * Distinct dual-pulse waveform for achievements, milestones, revives, level completions.
     */
    fun vibrateSuccess(context: Context) {
        val appContext = context.applicationContext ?: context
        val intensity = getActiveIntensity(appContext)
        if (intensity <= 0) return
        val queuedAt = System.currentTimeMillis()
        hapticExecutor.execute {
            if (System.currentTimeMillis() - queuedAt > MAX_QUEUE_AGE_MS) return@execute
            try {
                val vibrator = getVibrator(appContext) ?: return@execute
                if (!vibrator.hasVibrator()) return@execute

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val a1 = scaleAmplitude(intensity, 160)
                    val a2 = scaleAmplitude(intensity, 240)
                    val amplitudes = intArrayOf(0, a1, 0, a2)
                    vibrator.vibrate(VibrationEffect.createWaveform(SUCCESS_TIMINGS, amplitudes, -1))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(SUCCESS_TIMINGS, -1)
                }
            } catch (_: Throwable) {}
        }
    }

    /**
     * 70ms thud for player damage, hazard collision, wrong move, or life loss.
     */
    fun vibrateDamage(context: Context) {
        val appContext = context.applicationContext ?: context
        val intensity = getActiveIntensity(appContext)
        if (intensity <= 0) return
        val queuedAt = System.currentTimeMillis()
        hapticExecutor.execute {
            if (System.currentTimeMillis() - queuedAt > MAX_QUEUE_AGE_MS) return@execute
            try {
                val vibrator = getVibrator(appContext) ?: return@execute
                if (!vibrator.hasVibrator()) return@execute

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val amp = scaleAmplitude(intensity, 220)
                    vibrator.vibrate(VibrationEffect.createOneShot(70, amp))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(70)
                }
            } catch (_: Throwable) {}
        }
    }

    /**
     * Heavy rumble waveform for game over, bomb detonation, or boss explosions.
     */
    fun vibrateExplosion(context: Context) {
        val appContext = context.applicationContext ?: context
        val intensity = getActiveIntensity(appContext)
        if (intensity <= 0) return
        val queuedAt = System.currentTimeMillis()
        hapticExecutor.execute {
            if (System.currentTimeMillis() - queuedAt > MAX_QUEUE_AGE_MS) return@execute
            try {
                val vibrator = getVibrator(appContext) ?: return@execute
                if (!vibrator.hasVibrator()) return@execute

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val a1 = scaleAmplitude(intensity, 200)
                    val a2 = scaleAmplitude(intensity, 255)
                    val a3 = scaleAmplitude(intensity, 180)
                    val amplitudes = intArrayOf(0, a1, 0, a2, 0, a3)
                    vibrator.vibrate(VibrationEffect.createWaveform(EXPLOSION_TIMINGS, amplitudes, -1))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(EXPLOSION_TIMINGS, -1)
                }
            } catch (_: Throwable) {}
        }
    }

    /**
     * Custom Test Vibration for Hardware Calibration & Verification.
     */
    fun testVibration(context: Context, testType: String) {
        when (testType) {
            "click" -> vibrateClick(context)
            "score" -> vibrateScore(context)
            "damage" -> vibrateDamage(context)
            "explosion" -> vibrateExplosion(context)
            "success" -> vibrateSuccess(context)
            else -> vibrateClick(context)
        }
    }
}
