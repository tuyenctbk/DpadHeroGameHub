package com.tdpham.games.common

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.hardware.input.InputManager
import android.os.Handler
import android.os.Looper
import android.view.InputDevice
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.tdpham.games.R
import com.tdpham.games.hub.ControllerSettingsActivity

/**
 * Unified Controller & GamePad Detection & Visual Indicator System.
 * Detects whether a physical/Bluetooth GamePad or TV Remote is active,
 * listens in real-time to connect/disconnect events, and updates the header badge.
 */
object ControllerIndicatorManager {

    private const val COLOR_GAMEPAD_CYAN = 0xFF00E5FF.toInt()
    private const val COLOR_GAMEPAD_BG = 0x1F00E5FF
    private const val COLOR_REMOTE_ICON = 0xFF90A4AE.toInt()
    private const val COLOR_REMOTE_TEXT = 0xFFB0BEC5.toInt()
    private const val COLOR_REMOTE_DOT = 0xFF78909C.toInt()
    private const val COLOR_REMOTE_BG = 0x1AFFFFFF
    private const val COLOR_FOCUSED_BG = 0x3300E5FF

    private val TINT_GAMEPAD_CYAN = ColorStateList.valueOf(COLOR_GAMEPAD_CYAN)
    private val TINT_GAMEPAD_BG = ColorStateList.valueOf(COLOR_GAMEPAD_BG)
    private val TINT_REMOTE_ICON = ColorStateList.valueOf(COLOR_REMOTE_ICON)
    private val TINT_REMOTE_DOT = ColorStateList.valueOf(COLOR_REMOTE_DOT)
    private val TINT_REMOTE_BG = ColorStateList.valueOf(COLOR_REMOTE_BG)
    private val TINT_FOCUSED_BG = ColorStateList.valueOf(COLOR_FOCUSED_BG)

    enum class ControllerMode {
        GAMEPAD,
        REMOTE
    }

    data class ControllerStatus(
        val mode: ControllerMode,
        val deviceNames: List<String>,
        val primaryDeviceName: String
    )

    fun getControllerStatus(context: Context): ControllerStatus {
        val gamepads = getConnectedGamepads()
        return if (gamepads.isNotEmpty()) {
            val names = gamepads.map { it.name ?: "Bluetooth GamePad" }
            ControllerStatus(
                mode = ControllerMode.GAMEPAD,
                deviceNames = names,
                primaryDeviceName = names.firstOrNull() ?: "Bluetooth GamePad"
            )
        } else {
            ControllerStatus(
                mode = ControllerMode.REMOTE,
                deviceNames = emptyList(),
                primaryDeviceName = "D-Pad Remote"
            )
        }
    }

    fun isGamepadConnected(): Boolean {
        val deviceIds = InputDevice.getDeviceIds()
        for (id in deviceIds) {
            val device = InputDevice.getDevice(id) ?: continue
            if (device.isVirtual) continue
            val sources = device.sources
            val isGamepad = (sources and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
            val isJoystick = (sources and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
            if (isGamepad || isJoystick) {
                return true
            }
        }
        return false
    }

    fun getConnectedGamepads(): List<InputDevice> {
        val list = mutableListOf<InputDevice>()
        val deviceIds = InputDevice.getDeviceIds()
        for (id in deviceIds) {
            val device = InputDevice.getDevice(id) ?: continue
            if (device.isVirtual) continue
            val sources = device.sources
            val isGamepad = (sources and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
            val isJoystick = (sources and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
            if (isGamepad || isJoystick) {
                list.add(device)
            }
        }
        return list
    }

    /**
     * Binds an indicator layout in any Activity header with lifecycle-aware real-time updates.
     */
    fun setupHeaderIndicator(
        activity: AppCompatActivity,
        container: View,
        iconView: ImageView,
        textView: TextView,
        statusDot: View? = null,
        onCustomClick: (() -> Unit)? = null
    ) {
        if (activity.lifecycle.currentState == Lifecycle.State.DESTROYED) return
        val inputManager = activity.applicationContext.getSystemService(Context.INPUT_SERVICE) as? InputManager
        val mainHandler = Handler(Looper.getMainLooper())

        fun updateUI() {
            if (activity.isFinishing || activity.isDestroyed) return
            if (isGamepadConnected()) {
                iconView.setImageResource(R.drawable.ic_gamepad_connected)
                iconView.imageTintList = TINT_GAMEPAD_CYAN
                textView.text = activity.getString(R.string.gamepad_connected)
                textView.setTextColor(COLOR_GAMEPAD_CYAN)
                statusDot?.backgroundTintList = TINT_GAMEPAD_CYAN
                container.backgroundTintList = if (container.hasFocus()) TINT_FOCUSED_BG else TINT_GAMEPAD_BG
            } else {
                iconView.setImageResource(R.drawable.ic_remote_mode)
                iconView.imageTintList = TINT_REMOTE_ICON
                textView.text = activity.getString(R.string.remote_mode)
                textView.setTextColor(COLOR_REMOTE_TEXT)
                statusDot?.backgroundTintList = TINT_REMOTE_DOT
                container.backgroundTintList = if (container.hasFocus()) TINT_FOCUSED_BG else TINT_REMOTE_BG
            }
        }

        // Initial update
        updateUI()

        // Focus & Click effects for Android TV D-pad / GamePad navigation
        container.isFocusable = true
        container.isClickable = true
        container.setOnClickListener {
            SoundManager.playClick()
            HapticManager.vibrateClick(activity)
            if (onCustomClick != null) {
                onCustomClick()
            } else {
                activity.startActivity(Intent(activity, ControllerSettingsActivity::class.java))
            }
        }

        container.setOnFocusChangeListener { view, hasFocus ->
            view.animate().cancel()
            if (hasFocus) {
                SoundManager.playClick()
                HapticManager.vibrateClick(activity)
                view.animate().scaleX(1.08f).scaleY(1.08f).translationZ(8f).setDuration(200).start()
                view.backgroundTintList = TINT_FOCUSED_BG
            } else {
                view.animate().scaleX(1.0f).scaleY(1.0f).translationZ(0f).setDuration(200).start()
                view.backgroundTintList = if (isGamepadConnected()) TINT_GAMEPAD_BG else TINT_REMOTE_BG
            }
        }

        val updateRunnable = Runnable { updateUI() }

        // Real-time InputDeviceListener
        val deviceListener = object : InputManager.InputDeviceListener {
            override fun onInputDeviceAdded(deviceId: Int) {
                mainHandler.removeCallbacks(updateRunnable)
                mainHandler.post(updateRunnable)
            }

            override fun onInputDeviceRemoved(deviceId: Int) {
                mainHandler.removeCallbacks(updateRunnable)
                mainHandler.post(updateRunnable)
            }

            override fun onInputDeviceChanged(deviceId: Int) {
                mainHandler.removeCallbacks(updateRunnable)
                mainHandler.post(updateRunnable)
            }
        }

        activity.lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onResume(owner: LifecycleOwner) {
                inputManager?.registerInputDeviceListener(deviceListener, mainHandler)
                updateUI()
            }

            override fun onPause(owner: LifecycleOwner) {
                inputManager?.unregisterInputDeviceListener(deviceListener)
                mainHandler.removeCallbacks(updateRunnable)
            }

            override fun onDestroy(owner: LifecycleOwner) {
                inputManager?.unregisterInputDeviceListener(deviceListener)
                mainHandler.removeCallbacksAndMessages(null)
                container.animate().cancel()
            }
        })
    }
}
