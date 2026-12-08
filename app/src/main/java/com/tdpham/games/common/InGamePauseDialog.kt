package com.tdpham.games.common

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Color
import android.view.MotionEvent
import android.view.View
import android.view.Window
import android.widget.Button
import android.widget.TextView
import androidx.core.graphics.drawable.toDrawable
import com.tdpham.games.R

class InGamePauseDialog(
    context: Context,
    private val title: String? = null,
    private val hasOptions: Boolean = true,
    private val onResumeAction: () -> Unit,
    private val onOptionsAction: () -> Unit,
    private val onGuideAction: () -> Unit,
    private val onRestartAction: () -> Unit,
    private val onExitAction: () -> Unit
) : Dialog(context) {

    private val hostContext: Context = context
    private val btnResume: Button
    private val btnOptions: Button
    private val btnGuide: Button
    private val btnRestart: Button
    private val btnExit: Button
    private val titleView: TextView
    private var actionInvoked = false

    init {
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        setContentView(R.layout.dialog_in_game_pause)
        window?.setBackgroundDrawable(Color.TRANSPARENT.toDrawable())
        setCancelable(false)

        titleView = findViewById(R.id.pause_title)
        btnResume = findViewById(R.id.btn_pause_resume)
        btnOptions = findViewById(R.id.btn_pause_options)
        btnGuide = findViewById(R.id.btn_pause_guide)
        btnRestart = findViewById(R.id.btn_pause_restart)
        btnExit = findViewById(R.id.btn_pause_exit)

        title?.let { titleView.text = it }

        if (!hasOptions) {
            btnOptions.visibility = View.GONE
        } else {
            btnOptions.visibility = View.VISIBLE
            btnOptions.setOnClickListener {
                invokeOnce(onOptionsAction)
            }
            setupFocusEffect(btnOptions)
        }

        btnResume.setOnClickListener { invokeOnce(onResumeAction) }
        btnGuide.setOnClickListener { invokeOnce(onGuideAction) }
        btnRestart.setOnClickListener { invokeOnce(onRestartAction) }
        btnExit.setOnClickListener { invokeOnce(onExitAction) }

        setupFocusEffect(btnResume)
        setupFocusEffect(btnGuide)
        setupFocusEffect(btnRestart)
        setupFocusEffect(btnExit)

        // Ensure continuous D-pad focus loop regardless of whether Options is visible
        val visibleButtons = listOf(btnResume, btnOptions, btnGuide, btnRestart, btnExit)
            .filter { it.visibility == View.VISIBLE }
        for (i in visibleButtons.indices) {
            val current = visibleButtons[i]
            val prev = if (i > 0) visibleButtons[i - 1] else visibleButtons.last()
            val next = if (i < visibleButtons.size - 1) visibleButtons[i + 1] else visibleButtons.first()
            current.nextFocusUpId = prev.id
            current.nextFocusDownId = next.id
        }

        setOnKeyListener { _, _, event ->
            ControllerNavigationHelper.handleDialogKeyEvent(this, event) {
                invokeOnce(onResumeAction)
                true
            }
        }
    }

    private fun invokeOnce(action: () -> Unit) {
        if (actionInvoked) return
        actionInvoked = true
        SoundManager.playClick()
        IdleAdManager.notifyInteraction()
        dismiss()
        action()
    }

    private fun findActivity(ctx: Context): Activity? {
        var current: Context? = ctx
        while (current is ContextWrapper) {
            if (current is Activity) return current
            current = current.baseContext
        }
        return current as? Activity
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        IdleAdManager.notifyInteraction()
        return super.dispatchTouchEvent(ev)
    }

    override fun show() {
        val act = findActivity(hostContext)
        if (act != null && (act.isFinishing || act.isDestroyed)) return
        actionInvoked = false
        try {
            super.show()
        } catch (_: Throwable) {
            return
        }
        window?.decorView?.let { decor ->
            decor.alpha = 0f
            decor.scaleX = 0.92f
            decor.scaleY = 0.92f
            decor.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(180)
                .start()
        }
        btnResume.requestFocus()
    }

    private fun setupFocusEffect(view: View) {
        view.setOnFocusChangeListener { v, hasFocus ->
            v.animate().cancel()
            if (hasFocus) {
                IdleAdManager.notifyInteraction()
                SoundManager.playClick()
                v.animate().scaleX(1.06f).scaleY(1.06f).setDuration(150).start()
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

    companion object {
        fun show(
            context: Context,
            title: String? = null,
            hasOptions: Boolean = true,
            onResume: () -> Unit,
            onOptions: () -> Unit,
            onGuide: () -> Unit,
            onRestart: () -> Unit,
            onExit: () -> Unit
        ): InGamePauseDialog {
            val dialog = InGamePauseDialog(
                context = context,
                title = title,
                hasOptions = hasOptions,
                onResumeAction = onResume,
                onOptionsAction = onOptions,
                onGuideAction = onGuide,
                onRestartAction = onRestart,
                onExitAction = onExit
            )
            dialog.show()
            return dialog
        }
    }
}
