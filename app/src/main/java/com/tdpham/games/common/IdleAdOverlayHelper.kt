package com.tdpham.games.common

import android.app.Activity
import android.app.Dialog
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import com.tdpham.games.R
import com.google.android.gms.ads.nativead.NativeAd
import com.google.android.gms.ads.nativead.NativeAdView

class IdleAdOverlayHelper(private val activity: Activity) {

    private var adOverlay: View? = null
    private var fullScreenAdDialog: Dialog? = null
    private var cornerAdDialog: Dialog? = null
    private var isAdShowing = false
    private var isWarningShowing = false
    private var isHostPaused = false
    private var currentAdState: IdleAdManager.IdleState = IdleAdManager.IdleState.ACTIVE
    private val mainHandler = Handler(Looper.getMainLooper())
    private var adLoadTimeoutRunnable: Runnable? = null

    fun init() {
        // Dialog-based overlays are created lazily when idle states trigger.
    }

    fun onHostResume() {
        isHostPaused = false
    }

    fun onHostPause() {
        isHostPaused = true
        hideAd()
    }

    private fun isHostActive(): Boolean {
        if (isHostPaused || activity.isFinishing || activity.isDestroyed) return false
        val appCompat = activity as? AppCompatActivity
        if (appCompat != null && !appCompat.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            return false
        }
        return true
    }

    private fun getInflationParent(): ViewGroup {
        return activity.findViewById<ViewGroup>(android.R.id.content) ?: FrameLayout(activity)
    }

    fun showState(state: IdleAdManager.IdleState, remainingToFull: Int) {
        currentAdState = state
        if (!isHostActive()) {
            hideAd()
            return
        }
        if (state == IdleAdManager.IdleState.ACTIVE || state == IdleAdManager.IdleState.IDLE_YIELD) {
            hideAd()
            return
        }
        // Never pop an idle ad dialog on top of another modal dialog or during a window focus transition
        val alreadyOwnsFocusDialog = fullScreenAdDialog?.isShowing == true
        if (!alreadyOwnsFocusDialog && !activity.hasWindowFocus()) {
            return
        }
        if (!AdManager.canShowIdleAd(activity)) {
            hideAd()
            return
        }

        when (state) {
            IdleAdManager.IdleState.ACTIVE, IdleAdManager.IdleState.IDLE_YIELD -> hideAd()
            IdleAdManager.IdleState.IDLE_PREWARM -> AdManager.loadNativeAd(activity)
            IdleAdManager.IdleState.IDLE_CORNER -> showCornerAd()
            IdleAdManager.IdleState.IDLE_PRE_FULL -> showWarning(remainingToFull)
            IdleAdManager.IdleState.IDLE_FULL, IdleAdManager.IdleState.IDLE_LOOP -> showFullScreenAd()
        }
    }

    private fun showCornerAd() {
        if (fullScreenAdDialog?.isShowing == true) {
            try {
                fullScreenAdDialog?.dismiss()
            } catch (_: Throwable) {}
            fullScreenAdDialog = null
        }
        isWarningShowing = false
        if (isAdShowing && cornerAdDialog?.isShowing == true) return
        
        val inflater = LayoutInflater.from(activity)
        val inflated = inflater.inflate(R.layout.layout_native_ad_corner, getInflationParent(), false)
        val adView = inflated as? NativeAdView ?: return
        adOverlay = inflated
        
        val nativeAd = AdManager.getNextNativeAd(activity)
        if (nativeAd != null) {
            AdManager.populateNativeAdView(nativeAd, adView)
        } else {
            AdManager.populateFallbackAdView(adView)
        }
        isAdShowing = true
        
        ensureCornerDialog(inflated)
        
        // Soft slide-in animation
        inflated.translationX = 400f
        inflated.animate().translationX(0f).setDuration(500).start()
    }

    private fun ensureCornerDialog(view: View) {
        if (!isHostActive() || !activity.hasWindowFocus()) return

        if (cornerAdDialog == null) {
            cornerAdDialog = Dialog(activity, android.R.style.Theme_Translucent_NoTitleBar).apply {
                requestWindowFeature(Window.FEATURE_NO_TITLE)
                setCancelable(false)
                window?.setFlags(
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                )
                window?.setLayout(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                window?.setGravity(Gravity.BOTTOM or Gravity.END)
            }
        }
        cornerAdDialog?.setContentView(view)
        if (cornerAdDialog?.isShowing != true) {
            try {
                cornerAdDialog?.show()
            } catch (e: Throwable) {
                Log.e("IdleAdOverlayHelper", "Failed to show cornerAdDialog: ${e.message}", e)
            }
        }
    }

    private fun showWarning(seconds: Int) {
        if (cornerAdDialog?.isShowing == true) {
            try {
                cornerAdDialog?.dismiss()
            } catch (_: Throwable) {}
            cornerAdDialog = null
        }

        // Reuse existing warning layout across the 3-second countdown instead of re-inflating every second
        if (isWarningShowing && fullScreenAdDialog?.isShowing == true) {
            val existingWarningText = adOverlay?.findViewById<TextView>(R.id.warning_text)
            if (existingWarningText != null) {
                existingWarningText.text = activity.getString(R.string.ad_warning_prefix, seconds)
                return
            }
        }

        val inflater = LayoutInflater.from(activity)
        val inflated = inflater.inflate(R.layout.layout_native_ad_screensaver, getInflationParent(), false)
        adOverlay = inflated
        
        val warningContainer = inflated.findViewById<View>(R.id.warning_container)
        val warningText = inflated.findViewById<TextView>(R.id.warning_text)
        warningContainer?.visibility = View.VISIBLE
        warningText?.text = activity.getString(R.string.ad_warning_prefix, seconds)
        
        // Hide the ad parts during warning
        inflated.findViewById<View>(R.id.native_ad_view)?.visibility = View.GONE
        isAdShowing = true
        isWarningShowing = true

        ensureFullScreenDialog(inflated)

        // Proactively request native ad if not already cached/loading
        AdManager.loadNativeAd(activity)
    }

    private fun clearNativeAdListeners() {
        AdManager.setOnNativeAdLoadedListener(null)
        AdManager.setOnNativeAdFailedListener(null)
    }

    private fun showFullScreenAd() {
        if (cornerAdDialog?.isShowing == true) {
            try {
                cornerAdDialog?.dismiss()
            } catch (_: Throwable) {}
            cornerAdDialog = null
        }
        isWarningShowing = false

        val nativeAd = AdManager.getNextNativeAd(activity)
        if (nativeAd == null) {
            cancelAdTimeout()
            val runnable = Runnable {
                adLoadTimeoutRunnable = null
                clearNativeAdListeners()
                if (isHostActive() && (currentAdState == IdleAdManager.IdleState.IDLE_FULL || currentAdState == IdleAdManager.IdleState.IDLE_LOOP)) {
                    Log.w("IdleAdOverlayHelper", "Ad load timed out at countdown end - displaying fallback test ad")
                    displayFullScreenAdView(null)
                }
            }
            adLoadTimeoutRunnable = runnable
            mainHandler.postDelayed(runnable, 1500)

            AdManager.setOnNativeAdLoadedListener { loadedAd ->
                cancelAdTimeout()
                clearNativeAdListeners()
                if (isHostActive() && (currentAdState == IdleAdManager.IdleState.IDLE_FULL || currentAdState == IdleAdManager.IdleState.IDLE_LOOP)) {
                    val consumedAd = AdManager.getNextNativeAd(activity) ?: loadedAd
                    displayFullScreenAdView(consumedAd)
                }
            }
            AdManager.setOnNativeAdFailedListener {
                cancelAdTimeout()
                clearNativeAdListeners()
                if (isHostActive() && (currentAdState == IdleAdManager.IdleState.IDLE_FULL || currentAdState == IdleAdManager.IdleState.IDLE_LOOP)) {
                    displayFullScreenAdView(null)
                }
            }
            AdManager.loadNativeAd(activity)
            return
        }
        
        displayFullScreenAdView(nativeAd)
    }

    private fun cancelAdTimeout() {
        adLoadTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        adLoadTimeoutRunnable = null
    }

    private fun displayFullScreenAdView(nativeAd: NativeAd?) {
        cancelAdTimeout()
        clearNativeAdListeners()
        if (!isHostActive()) return
        adOverlay?.findViewById<View>(R.id.drift_container)?.animate()?.setListener(null)?.cancel()

        // Reuse the already-attached screensaver layout when transitioning from the 3s warning
        // so we don't call setContentView() on a showing Dialog window (which can drop window focus on TV).
        val existingOverlay = adOverlay
        val reusingAttachedOverlay = fullScreenAdDialog?.isShowing == true &&
            existingOverlay?.findViewById<NativeAdView>(R.id.native_ad_view) != null
        val targetView = if (reusingAttachedOverlay && existingOverlay != null) {
            existingOverlay
        } else {
            LayoutInflater.from(activity)
                .inflate(R.layout.layout_native_ad_screensaver, getInflationParent(), false)
                .also { adOverlay = it }
        }

        val adView = targetView.findViewById<NativeAdView>(R.id.native_ad_view)
        if (adView != null) {
            if (nativeAd != null) {
                AdManager.populateNativeAdView(nativeAd, adView)
            } else {
                AdManager.populateFallbackAdView(adView)
            }
            adView.visibility = View.VISIBLE
        }

        targetView.findViewById<View>(R.id.warning_container)?.visibility = View.GONE
        isAdShowing = true
        isWarningShowing = false

        if (!reusingAttachedOverlay) {
            ensureFullScreenDialog(targetView)
        }

        // OLED Drift Animation
        startDriftAnimation()
    }

    private fun ensureFullScreenDialog(view: View) {
        if (!isHostActive()) return
        if (fullScreenAdDialog?.isShowing != true && !activity.hasWindowFocus()) return

        view.setOnClickListener {
            IdleAdManager.notifyInteraction()
            hideAd()
        }

        if (fullScreenAdDialog == null) {
            fullScreenAdDialog = Dialog(activity, android.R.style.Theme_Black_NoTitleBar_Fullscreen).apply {
                requestWindowFeature(Window.FEATURE_NO_TITLE)
                setCancelable(true)
                setCanceledOnTouchOutside(true)
                setOnCancelListener {
                    IdleAdManager.notifyInteraction()
                    hideAd()
                }
                setOnKeyListener { _, _, event ->
                    if (event.action == KeyEvent.ACTION_DOWN) {
                        IdleAdManager.notifyInteraction()
                        hideAd()
                    }
                    true
                }
            }
        }
        fullScreenAdDialog?.setContentView(view)
        if (fullScreenAdDialog?.isShowing != true) {
            try {
                fullScreenAdDialog?.show()
            } catch (e: Throwable) {
                Log.e("IdleAdOverlayHelper", "Failed to show fullScreenAdDialog: ${e.message}", e)
            }
        }
    }

    private fun startDriftAnimation() {
        val driftView = adOverlay?.findViewById<View>(R.id.drift_container) ?: return
        driftView.animate().setListener(null).cancel()
        animateDrift(driftView, forward = true)
    }

    private fun animateDrift(driftView: View, forward: Boolean) {
        if (activity.isFinishing || activity.isDestroyed || !isAdShowing) return
        val targetX = if (forward) 20f else -20f
        val targetY = if (forward) 15f else -15f
        driftView.animate()
            .translationX(targetX)
            .translationY(targetY)
            .setDuration(15000)
            .withEndAction {
                if (!activity.isFinishing && !activity.isDestroyed && isAdShowing && driftView.isAttachedToWindow) {
                    animateDrift(driftView, forward = !forward)
                }
            }
            .start()
    }

    fun hideAd() {
        cancelAdTimeout()
        clearNativeAdListeners()
        adOverlay?.animate()?.setListener(null)?.cancel()
        adOverlay?.findViewById<View>(R.id.drift_container)?.animate()?.setListener(null)?.cancel()
        
        if (fullScreenAdDialog?.isShowing == true) {
            try {
                fullScreenAdDialog?.dismiss()
            } catch (e: Throwable) {
                Log.e("IdleAdOverlayHelper", "Failed to dismiss fullScreenAdDialog: ${e.message}", e)
            }
        }
        fullScreenAdDialog = null

        if (cornerAdDialog?.isShowing == true) {
            try {
                cornerAdDialog?.dismiss()
            } catch (e: Throwable) {
                Log.e("IdleAdOverlayHelper", "Failed to dismiss cornerAdDialog: ${e.message}", e)
            }
        }
        cornerAdDialog = null

        adOverlay = null
        isAdShowing = false
        isWarningShowing = false
    }

    fun destroy() {
        hideAd()
        mainHandler.removeCallbacksAndMessages(null)
    }
}
