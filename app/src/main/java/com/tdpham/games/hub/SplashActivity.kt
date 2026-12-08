package com.tdpham.games.hub

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.tdpham.games.R
import com.tdpham.games.common.AdManager
import com.tdpham.games.common.ConfigManager
import com.tdpham.games.common.SoundManager
import com.tdpham.games.common.profile.ProfileManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SplashActivity : AppCompatActivity() {

    companion object {
        // App-lifetime scope so skipping splash early never cancels singleton SDK initialization
        private val appInitScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }

    private val handler = Handler(Looper.getMainLooper())
    private var canvasView: RetroSplashCanvasView? = null
    private var hasNavigated = false

    private val startMainRunnable = Runnable {
        navigateToMain()
    }

    private fun navigateToMain() {
        if (hasNavigated || isFinishing || isDestroyed) return
        hasNavigated = true
        handler.removeCallbacks(startMainRunnable)
        canvasView?.onSplashFinished = null
        canvasView?.stopAnimation()

        ProfileManager.ensureDefaultProfileExists(this)
        val lastPlayerId = ProfileManager.getLastPlayerId(this)
        val profiles = ProfileManager.getProfiles(this)

        val intent = if (lastPlayerId != null && profiles.any { it.id == lastPlayerId }) {
            ProfileManager.setActiveProfileId(this, lastPlayerId)
            Intent(this, MainActivity::class.java).apply {
                putExtra("AUTO_LOGGED_IN", true)
            }
        } else {
            val storedActiveId = ProfileManager.getActiveProfileId(this)
                ?.takeIf { id -> profiles.any { it.id == id } }
            val activeId = storedActiveId ?: profiles.firstOrNull()?.id
            if (activeId != null) {
                ProfileManager.setActiveProfileId(this, activeId)
            }
            Intent(this, MainActivity::class.java)
        }
        startActivity(intent)
        @Suppress("DEPRECATION")
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)

        val appContext = applicationContext
        appInitScope.launch {
            SoundManager.init(appContext)
            launch { ConfigManager.init() }
            launch {
                delay(150L)
                AdManager.init(appContext)
            }
        }

        lifecycleScope.launch(Dispatchers.IO) {
            SoundManager.init(appContext)
            withContext(Dispatchers.Main) {
                if (!hasNavigated && !isFinishing && !isDestroyed) {
                    SoundManager.playRetroSplashChime()
                }
            }
        }

        val splashDurationMs = 1400L
        canvasView = findViewById<RetroSplashCanvasView>(R.id.retro_splash_canvas)?.also { view ->
            view.onSplashFinished = {
                navigateToMain()
            }
            view.startAnimation(splashDurationMs)
        }

        findViewById<View>(android.R.id.content)?.setOnClickListener {
            navigateToMain()
        }

        hideSystemUI()

        // Fallback safety timer slightly after animation duration
        handler.postDelayed(startMainRunnable, splashDurationMs + 150L)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP ||
            keyCode == KeyEvent.KEYCODE_VOLUME_DOWN ||
            keyCode == KeyEvent.KEYCODE_VOLUME_MUTE
        ) {
            return super.onKeyDown(keyCode, event)
        }
        if ((event?.repeatCount ?: 0) > 0) return true
        navigateToMain()
        return true
    }

    override fun onTouchEvent(event: MotionEvent?): Boolean {
        if (event?.action == MotionEvent.ACTION_DOWN) {
            navigateToMain()
            return true
        }
        return super.onTouchEvent(event)
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(startMainRunnable)
        canvasView?.onSplashFinished = null
        canvasView?.stopAnimation()
        canvasView = null
    }

    private fun hideSystemUI() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowCompat.setDecorFitsSystemWindows(window, false)
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.hide(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.navigationBars())
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_LOW_PROFILE
                    or View.SYSTEM_UI_FLAG_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION)
        }
    }
}
