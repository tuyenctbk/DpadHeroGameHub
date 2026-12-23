package com.tdpham.games.hub

import android.app.Dialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.Window
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.lifecycle.Lifecycle
import com.tdpham.games.R
import com.tdpham.games.common.HapticManager
import com.tdpham.games.common.ScoreManager
import com.tdpham.games.common.SettingsManager
import com.tdpham.games.common.SoundManager
import com.tdpham.games.hub.profile.ProfileSelectionActivity

class SettingsActivity : AppCompatActivity() {

    private var resetDialog: Dialog? = null
    private lateinit var soundToggleLayout: LinearLayout
    private lateinit var soundSwitch: SwitchCompat
    private lateinit var btnSoundVolume: Button
    private lateinit var tvSoundDesc: TextView
    private lateinit var btnSoundProfile: Button
    private lateinit var tvSoundProfileDesc: TextView
    private lateinit var musicSwitch: SwitchCompat
    private lateinit var btnSensitivity: Button
    private lateinit var hapticSwitch: SwitchCompat
    private lateinit var scanlineSwitch: SwitchCompat
    private lateinit var shakeSwitch: SwitchCompat

    private fun refreshSettingsUi() {
        val isSoundEnabled = SettingsManager.isSoundEnabled(this)
        val volume = SettingsManager.getSoundVolume(this)
        soundSwitch.isChecked = isSoundEnabled
        btnSoundVolume.text = "$volume%"
        tvSoundDesc.text = getString(R.string.volume_desc_format, volume)

        val preset = SettingsManager.getSoundProfilePreset(this)
        btnSoundProfile.text = getString(preset.labelResId)
        tvSoundProfileDesc.text = getString(R.string.sound_profile_desc_format, getString(preset.descResId))

        musicSwitch.isChecked = SettingsManager.isMusicEnabled(this)
        btnSensitivity.text = SettingsManager.getSensitivityPreset(this).label
        hapticSwitch.isChecked = SettingsManager.isHapticEnabled(this)
        scanlineSwitch.isChecked = SettingsManager.isScanlineEnabled(this)
        shakeSwitch.isChecked = SettingsManager.isScreenShakeEnabled(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        // 1. Sound Effects Toggle & Volume
        soundToggleLayout = findViewById(R.id.layout_sound_toggle)
        soundSwitch = findViewById(R.id.switch_sound)
        btnSoundVolume = findViewById(R.id.btn_sound_volume)
        tvSoundDesc = findViewById(R.id.tv_sound_desc)

        soundToggleLayout.setOnClickListener {
            val newState = !SettingsManager.isSoundEnabled(this)
            SettingsManager.setSoundEnabled(this, newState)
            refreshSettingsUi()
            if (newState) SoundManager.playClick()
            HapticManager.vibrateClick(this)
        }

        btnSoundVolume.setOnClickListener {
            val current = SettingsManager.getSoundVolume(this)
            val next = when (current) {
                100 -> 75
                75 -> 50
                50 -> 25
                else -> 100
            }
            SettingsManager.setSoundVolume(this, next)
            refreshSettingsUi()
            SoundManager.playClick()
            HapticManager.vibrateClick(this)
        }
        setupFocusEffect(soundToggleLayout)
        setupFocusEffect(btnSoundVolume)

        // 2. Sound Profile Preset (Arcade, Retro, Modern)
        val soundProfileLayout = findViewById<LinearLayout>(R.id.layout_sound_profile)
        btnSoundProfile = findViewById(R.id.btn_sound_profile)
        tvSoundProfileDesc = findViewById(R.id.tv_sound_profile_desc)

        val onSoundProfileCycle = View.OnClickListener {
            val nextPreset = SettingsManager.cycleSoundProfilePreset(this)
            refreshSettingsUi()
            SoundManager.playProfileSound(
                SoundManager.SoundProfile.CLASSIC_PUZZLE,
                SoundManager.GameSoundEvent.SCORE
            )
            HapticManager.vibrateClick(this)
            Toast.makeText(this, getString(R.string.sound_profile_toast, getString(nextPreset.labelResId)), Toast.LENGTH_SHORT).show()
        }
        soundProfileLayout.setOnClickListener(onSoundProfileCycle)
        btnSoundProfile.setOnClickListener(onSoundProfileCycle)
        setupFocusEffect(soundProfileLayout)
        setupFocusEffect(btnSoundProfile)

        // 3. Retro Background Music Toggle
        val musicToggleLayout = findViewById<LinearLayout>(R.id.layout_music_toggle)
        musicSwitch = findViewById(R.id.switch_music)

        musicToggleLayout.setOnClickListener {
            val newState = !musicSwitch.isChecked
            musicSwitch.isChecked = newState
            SettingsManager.setMusicEnabled(this, newState)
            SoundManager.playClick()
            HapticManager.vibrateClick(this)
        }
        setupFocusEffect(musicToggleLayout)

        // 4. Controller & Gamepad Sensitivity
        val layoutSensitivity = findViewById<LinearLayout>(R.id.layout_sensitivity)
        btnSensitivity = findViewById(R.id.btn_sensitivity)

        val onSensitivityCycle = View.OnClickListener {
            val next = SettingsManager.cycleSensitivity(this)
            refreshSettingsUi()
            SoundManager.playClick()
            HapticManager.vibrateClick(this)
            val msg = getString(R.string.sensitivity_toast, next.label)
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        }
        layoutSensitivity.setOnClickListener(onSensitivityCycle)
        btnSensitivity.setOnClickListener(onSensitivityCycle)
        setupFocusEffect(layoutSensitivity)
        setupFocusEffect(btnSensitivity)

        // 5. Haptic Feedback Vibration & Controller Calibration
        val hapticToggleLayout = findViewById<LinearLayout>(R.id.layout_haptic_toggle)
        hapticSwitch = findViewById(R.id.switch_haptic)
        val btnCalibrate = findViewById<Button>(R.id.btn_open_controller_settings)

        hapticToggleLayout.setOnClickListener {
            val newState = !hapticSwitch.isChecked
            hapticSwitch.isChecked = newState
            SettingsManager.setHapticEnabled(this, newState)
            if (newState) {
                HapticManager.vibrateSuccess(this)
            }
            SoundManager.playClick()
        }
        btnCalibrate.setOnClickListener {
            SoundManager.playClick()
            HapticManager.vibrateClick(this)
            startActivity(Intent(this, ControllerSettingsActivity::class.java))
        }
        setupFocusEffect(hapticToggleLayout)
        setupFocusEffect(btnCalibrate)

        // 6. Scanline CRT Filter Toggle
        val scanlineToggleLayout = findViewById<LinearLayout>(R.id.layout_scanline_toggle)
        scanlineSwitch = findViewById(R.id.switch_scanline)

        scanlineToggleLayout.setOnClickListener {
            val newState = !scanlineSwitch.isChecked
            scanlineSwitch.isChecked = newState
            SettingsManager.setScanlineEnabled(this, newState)
            SoundManager.playClick()
            HapticManager.vibrateClick(this)
        }
        setupFocusEffect(scanlineToggleLayout)

        // 7. Screen Shake Toggle
        val shakeToggleLayout = findViewById<LinearLayout>(R.id.layout_shake_toggle)
        shakeSwitch = findViewById(R.id.switch_shake)

        shakeToggleLayout.setOnClickListener {
            val newState = !shakeSwitch.isChecked
            shakeSwitch.isChecked = newState
            SettingsManager.setScreenShakeEnabled(this, newState)
            SoundManager.playClick()
            HapticManager.vibrateClick(this)
        }
        setupFocusEffect(shakeToggleLayout)

        // 8. Hall of Fame / Global Leaderboards
        val layoutHallOfFame = findViewById<LinearLayout>(R.id.layout_hall_of_fame)
        layoutHallOfFame.setOnClickListener {
            SoundManager.playClick()
            HapticManager.vibrateClick(this)
            startActivity(Intent(this, LeaderboardActivity::class.java))
        }
        setupFocusEffect(layoutHallOfFame)

        // 9. Rate App
        val layoutRate = findViewById<LinearLayout>(R.id.layout_rate_app)
        layoutRate.setOnClickListener {
            SoundManager.playClick()
            HapticManager.vibrateClick(this)
            com.tdpham.games.common.AppEngagementManager.showRateDialog(this)
        }
        setupFocusEffect(layoutRate)

        // 10. Share App
        val layoutShare = findViewById<LinearLayout>(R.id.layout_share_app)
        layoutShare.setOnClickListener {
            SoundManager.playClick()
            HapticManager.vibrateClick(this)
            com.tdpham.games.common.AppEngagementManager.showShareDialog(this)
        }
        setupFocusEffect(layoutShare)

        // 11. Profile Management Button
        findViewById<Button>(R.id.btn_switch_profile).apply {
            setOnClickListener {
                SoundManager.playClick()
                HapticManager.vibrateClick(this@SettingsActivity)
                startActivity(Intent(this@SettingsActivity, ProfileSelectionActivity::class.java))
            }
            setupFocusEffect(this)
        }

        // 12. Reset High Scores Button
        findViewById<Button>(R.id.btn_reset_scores).apply {
            setOnClickListener {
                SoundManager.playClick()
                HapticManager.vibrateClick(this@SettingsActivity)
                showResetScoresDialog()
            }
            setupFocusEffect(this)
        }

        // 13. Back Button
        val btnBack = findViewById<Button>(R.id.btn_back)
        btnBack.setOnClickListener {
            SoundManager.playClick()
            HapticManager.vibrateClick(this)
            finish()
        }
        setupFocusEffect(btnBack)

        refreshSettingsUi()
        soundToggleLayout.requestFocus()
    }

    override fun onResume() {
        super.onResume()
        refreshSettingsUi()
        if (currentFocus == null) {
            soundToggleLayout.requestFocus()
        }
    }

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (com.tdpham.games.common.ControllerNavigationHelper.handleUiKeyEvent(this, event)) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun setupFocusEffect(view: View) {
        view.setOnFocusChangeListener { v, hasFocus ->
            v.animate().cancel()
            if (hasFocus) {
                SoundManager.playClick()
                HapticManager.vibrateClick(this)
                v.animate().scaleX(1.02f).scaleY(1.02f).translationZ(8f).setDuration(150).start()
            } else {
                v.animate().scaleX(1.0f).scaleY(1.0f).translationZ(0f).setDuration(150).start()
            }
        }
        view.setOnHoverListener { v, event ->
            if (event.action == MotionEvent.ACTION_HOVER_ENTER) {
                v.requestFocus()
            }
            false
        }
    }

    private fun showResetScoresDialog() {
        if (isFinishing || isDestroyed || !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        if (resetDialog?.isShowing == true) return
        val dialog = Dialog(this, android.R.style.Theme_Translucent_NoTitleBar)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(R.layout.dialog_exit_app)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.setCancelable(true)

        dialog.findViewById<TextView>(R.id.tv_exit_title)?.text = getString(R.string.reset_high_scores)
        dialog.findViewById<TextView>(R.id.tv_exit_message)?.text = getString(R.string.reset_scores_confirm)
        val btnConfirm = dialog.findViewById<Button>(R.id.btn_dialog_exit)
        val btnCancel = dialog.findViewById<Button>(R.id.btn_dialog_cancel)
        btnConfirm?.text = getString(R.string.yes)
        btnCancel?.text = getString(R.string.no)

        btnConfirm?.setOnClickListener {
            dialog.dismiss()
            ScoreManager.clearHighScoresForActiveProfile(this@SettingsActivity)
            SoundManager.playSuccess()
            HapticManager.vibrateSuccess(this@SettingsActivity)
            Toast.makeText(this@SettingsActivity, R.string.scores_cleared, Toast.LENGTH_SHORT).show()
        }
        btnCancel?.setOnClickListener {
            SoundManager.playClick()
            HapticManager.vibrateClick(this@SettingsActivity)
            dialog.dismiss()
        }
        btnConfirm?.let { setupFocusEffect(it) }
        btnCancel?.let { setupFocusEffect(it) }

        dialog.setOnKeyListener { _, _, event ->
            com.tdpham.games.common.ControllerNavigationHelper.handleDialogKeyEvent(dialog, event)
        }
        dialog.setOnDismissListener {
            resetDialog = null
        }
        resetDialog = dialog
        try {
            dialog.show()
            btnCancel?.requestFocus()
        } catch (_: Throwable) {
            resetDialog = null
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        resetDialog?.dismiss()
        resetDialog = null
    }
}
