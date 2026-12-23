package com.tdpham.games.hub

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.util.Log
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.Window
import android.widget.Button
import android.widget.CheckBox
import android.widget.TextView
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.tdpham.games.R
import com.tdpham.games.common.IdleAdManager

object GuideManager {
    private const val PREFS_NAME = "game_guides"

    fun incrementLaunchCount(context: Context, gameKey: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val current = prefs.getInt("launch_count_$gameKey", 0)
        prefs.edit().putInt("launch_count_$gameKey", current + 1).apply()
    }

    fun shouldShowGuide(context: Context, gameKey: String): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean("show_$gameKey", true)
    }

    fun shouldShowMasteryHint(context: Context, gameKey: String): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.getBoolean("show_$gameKey", true)) {
            val launchCount = prefs.getInt("launch_count_$gameKey", 0)
            if (launchCount <= 10) return true

            // Reduced rate after 10 sessions: 10/launchCount probability
            val chance = 10.0 / launchCount
            return Math.random() < chance
        }
        return false
    }

    fun showGuide(
        context: Context,
        gameKey: String,
        title: String,
        content: String,
        buttonText: String? = null,
        showCheckbox: Boolean = true,
        onOptionsClick: (() -> Unit)? = null,
        onBackPress: (() -> Unit)? = null,
        onDismiss: () -> Unit
    ) {
        val activity = context as? Activity
        if (activity != null && (activity.isFinishing || activity.isDestroyed)) {
            onDismiss()
            return
        }
        val owner = context as? LifecycleOwner
        if (owner != null && !owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            onDismiss()
            return
        }
        val dialog = Dialog(context)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(R.layout.dialog_guide)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.setCancelable(true)

        dialog.findViewById<TextView>(R.id.guide_title).text = title
        dialog.findViewById<TextView>(R.id.guide_content).text = content
        val checkBox = dialog.findViewById<CheckBox>(R.id.cb_dont_show_again)
        val btnClose = dialog.findViewById<Button>(R.id.btn_close_guide)
        val btnOptions = dialog.findViewById<Button>(R.id.btn_guide_options)

        checkBox.visibility = if (showCheckbox) View.VISIBLE else View.GONE
        buttonText?.let { btnClose.text = it }

        var callbackInvoked = false
        fun invokeOnce(action: () -> Unit) {
            if (callbackInvoked) return
            callbackInvoked = true
            action()
        }

        if (onOptionsClick != null) {
            btnOptions.visibility = View.VISIBLE
            btnOptions.setOnClickListener {
                IdleAdManager.notifyInteraction()
                dialog.dismiss()
                invokeOnce(onOptionsClick)
            }
            setupFocusEffect(btnOptions)
        } else {
            btnOptions.visibility = View.GONE
        }

        if (showCheckbox) {
            // Auto-check the box after 3rd session (starting from 4th launch) to guide user towards dismissal
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val launchCount = prefs.getInt("launch_count_$gameKey", 0)
            if (launchCount >= 3) {
                checkBox.isChecked = true
            }
        }

        btnClose.setOnClickListener {
            IdleAdManager.notifyInteraction()
            if (showCheckbox && checkBox.isChecked) {
                val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                prefs.edit().putBoolean("show_$gameKey", false).apply()
            }
            dialog.dismiss()
            invokeOnce(onDismiss)
        }

        setupFocusEffect(btnClose)
        setupFocusEffect(checkBox)

        val lifecycleOwner = context as? LifecycleOwner
        val destroyObserver = object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) {
                if (dialog.isShowing) {
                    dialog.dismiss()
                }
            }
        }
        lifecycleOwner?.lifecycle?.addObserver(destroyObserver)

        dialog.setOnCancelListener {
            invokeOnce { onBackPress?.invoke() ?: onDismiss() }
        }
        dialog.setOnDismissListener {
            lifecycleOwner?.lifecycle?.removeObserver(destroyObserver)
        }

        dialog.setOnKeyListener { _, keyCode, event ->
            if (event.action == KeyEvent.ACTION_DOWN) {
                IdleAdManager.notifyInteraction()
                if (com.tdpham.games.common.ControllerNavigationHelper.isBackKey(keyCode)) {
                    dialog.dismiss()
                    invokeOnce { onBackPress?.invoke() ?: onDismiss() }
                    return@setOnKeyListener true
                }
                if (keyCode == KeyEvent.KEYCODE_BUTTON_A) {
                    val focused = dialog.currentFocus
                    if (focused != null && focused.isClickable) {
                        focused.performClick()
                        return@setOnKeyListener true
                    }
                }
                if (keyCode == KeyEvent.KEYCODE_M || keyCode == KeyEvent.KEYCODE_O ||
                    keyCode == KeyEvent.KEYCODE_MENU || keyCode == KeyEvent.KEYCODE_SETTINGS ||
                    keyCode == KeyEvent.KEYCODE_BUTTON_START) {
                    if (onOptionsClick != null) {
                        dialog.dismiss()
                        invokeOnce(onOptionsClick)
                        return@setOnKeyListener true
                    }
                }
            } else if (event.action == KeyEvent.ACTION_UP) {
                if (com.tdpham.games.common.ControllerNavigationHelper.isBackKey(keyCode)) {
                    return@setOnKeyListener true
                }
                if (keyCode == KeyEvent.KEYCODE_BUTTON_A) {
                    val focused = dialog.currentFocus
                    if (focused != null && focused.isClickable) {
                        return@setOnKeyListener true
                    }
                }
            }
            false
        }

        try {
            dialog.show()
            btnClose.requestFocus()
        } catch (t: Throwable) {
            lifecycleOwner?.lifecycle?.removeObserver(destroyObserver)
            Log.e("GuideManager", "Failed to show guide dialog: ${t.message}")
            invokeOnce(onDismiss)
        }
    }

    private fun setupFocusEffect(view: View) {
        view.setOnFocusChangeListener { v, hasFocus ->
            v.animate().cancel()
            if (hasFocus) {
                IdleAdManager.notifyInteraction()
                com.tdpham.games.common.SoundManager.playClick()
                v.animate().scaleX(1.08f).scaleY(1.08f).setDuration(150).start()
            } else {
                v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(150).start()
            }
        }
        view.setOnHoverListener { v, event ->
            if (event.action == MotionEvent.ACTION_HOVER_ENTER) {
                IdleAdManager.notifyInteraction()
                v.requestFocus()
            }
            false
        }
    }
}
