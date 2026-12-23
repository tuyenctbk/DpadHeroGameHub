package com.tdpham.games.common

import android.os.Handler
import android.os.Looper
import android.util.Log

object IdleAdManager {
    private const val TAG = "IdleAdManager"
    
    enum class IdleState {
        ACTIVE,
        IDLE_PREWARM, // Quietly prewarm native ad shortly before idle overlay appears
        IDLE_CORNER,
        IDLE_PRE_FULL, // Warning state
        IDLE_FULL,
        IDLE_LOOP,
        IDLE_YIELD // Stop showing ads after long idle (20 mins)
    }

    private val handler = Handler(Looper.getMainLooper())
    @Volatile
    private var currentState = IdleState.ACTIVE
    
    @Volatile
    var isGameMode = false
    @Volatile
    var isWaitingMode = false
    
    @Volatile
    private var lastInteractionTime = System.currentTimeMillis()
    private var adShownStartTime = 0L
    private var snoozeMultiplier = 1.0f
    
    private var listenerOwner: Any? = null
    private var onStateChangeListener: ((IdleState, Int) -> Unit)? = null

    private val idleCheckRunnable = object : Runnable {
        override fun run() {
            if (onStateChangeListener == null) return
            updateState()
            if (onStateChangeListener != null) {
                handler.postDelayed(this, 1000)
            }
        }
    }

    fun init(listener: (IdleState, Int) -> Unit) {
        listenerOwner = null
        onStateChangeListener = listener
        lastInteractionTime = System.currentTimeMillis()
        currentState = IdleState.ACTIVE
        startTracking()
    }

    fun registerListener(owner: Any, listener: (IdleState, Int) -> Unit) {
        listenerOwner = owner
        onStateChangeListener = listener
        lastInteractionTime = System.currentTimeMillis()
        currentState = IdleState.ACTIVE
        startTracking()
    }

    fun unregisterListener(owner: Any) {
        if (listenerOwner === owner) {
            listenerOwner = null
            onStateChangeListener = null
            stopTracking()
        }
    }

    fun startTracking() {
        handler.removeCallbacks(idleCheckRunnable)
        handler.post(idleCheckRunnable)
    }

    fun stopTracking() {
        handler.removeCallbacks(idleCheckRunnable)
    }

    fun notifyInteraction() {
        val now = System.currentTimeMillis()
        
        // Handle Smart Snooze logic if we were in FULL/LOOP state
        if (currentState == IdleState.IDLE_FULL || currentState == IdleState.IDLE_LOOP) {
            val adDurationSec = (now - adShownStartTime) / 1000
            val threshold = ConfigManager.getAdsSnoozeDismissThresholdSec()
            
            if (adDurationSec < threshold) {
                // User dismissed quickly -> Active Thinker -> Apply Snooze
                snoozeMultiplier = 2.0f
                Log.d(TAG, "Smart Snooze applied. Multiplier = 2x")
            } else {
                // User was likely away -> Reset to normal
                snoozeMultiplier = 1.0f
                Log.d(TAG, "User returned from away. Multiplier reset.")
            }
            // Record dismissal to apply a grace period for subsequent game-over interstitials
            AdManager.recordIdleAdDismissed()
        }

        lastInteractionTime = now
        if (currentState != IdleState.ACTIVE) {
            currentState = IdleState.ACTIVE
            if (Looper.myLooper() == Looper.getMainLooper()) {
                onStateChangeListener?.invoke(IdleState.ACTIVE, 0)
            } else {
                handler.post {
                    if (currentState == IdleState.ACTIVE) {
                        onStateChangeListener?.invoke(IdleState.ACTIVE, 0)
                    }
                }
            }
        }
    }

    private fun updateState() {
        val now = System.currentTimeMillis()
        val idleSec = ((now - lastInteractionTime) / 1000).coerceAtLeast(0L).toInt()
        
        val cornerThreshold = when {
            isWaitingMode -> ConfigManager.getAdsIdleWaitCornerSec()
            isGameMode -> ConfigManager.getAdsIdlePlayCornerSec()
            else -> ConfigManager.getAdsIdleMenuCornerSec()
        } * snoozeMultiplier

        val fullThreshold = when {
            isWaitingMode -> ConfigManager.getAdsIdleWaitFullSec()
            isGameMode -> ConfigManager.getAdsIdlePlayFullSec()
            else -> ConfigManager.getAdsIdleMenuFullSec()
        } * snoozeMultiplier
        
        val yieldThreshold = 20 * 60 // 20 minutes fixed yield
        val firstAdThreshold = when {
            cornerThreshold > 0f -> cornerThreshold
            fullThreshold > 0f -> fullThreshold
            else -> 0f
        }
        val prewarmThreshold = if (firstAdThreshold > 20f) firstAdThreshold - 15f else 0f

        val rawNewState = when {
            idleSec >= yieldThreshold -> IdleState.IDLE_YIELD
            fullThreshold > 0f && idleSec >= fullThreshold -> IdleState.IDLE_FULL
            fullThreshold > 0f && idleSec >= (fullThreshold - 3f) -> IdleState.IDLE_PRE_FULL // 3s warning
            cornerThreshold > 0f && idleSec >= cornerThreshold -> IdleState.IDLE_CORNER
            prewarmThreshold > 0f && idleSec >= prewarmThreshold -> IdleState.IDLE_PREWARM
            else -> IdleState.ACTIVE
        }

        // Preserve IDLE_LOOP while still in the full-screen screensaver window so we don't bounce back to IDLE_FULL every second
        val newState = if (currentState == IdleState.IDLE_LOOP && rawNewState == IdleState.IDLE_FULL) {
            IdleState.IDLE_LOOP
        } else {
            rawNewState
        }

        val remainingToFull = (fullThreshold - idleSec).toInt().coerceAtLeast(0)
        
        if (newState != currentState) {
            currentState = newState
            if (newState == IdleState.IDLE_FULL) {
                adShownStartTime = now
            }
            onStateChangeListener?.invoke(currentState, remainingToFull)
        } else if (currentState == IdleState.IDLE_PRE_FULL) {
            onStateChangeListener?.invoke(currentState, remainingToFull)
        } else if (currentState == IdleState.IDLE_FULL || currentState == IdleState.IDLE_LOOP) {
            // Handle Looping logic
            val timeSinceAdStart = (now - adShownStartTime) / 1000
            val refreshInterval = ConfigManager.getAdsIdleRefreshSec()
            if (refreshInterval > 0 && timeSinceAdStart >= refreshInterval) {
                currentState = IdleState.IDLE_LOOP
                adShownStartTime = now // Reset for next loop
                onStateChangeListener?.invoke(currentState, 0)
            }
        }
    }
}
