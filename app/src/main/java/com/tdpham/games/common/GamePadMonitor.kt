package com.tdpham.games.common

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.hardware.input.InputManager
import android.os.Handler
import android.os.Looper
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.tdpham.games.R
import com.tdpham.games.hub.ControllerSettingsActivity
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Real-time GamePad & Bluetooth Controller Monitoring System.
 * Detects connected physical controllers/gamepads versus Android TV remotes,
 * and dynamically updates the header UI status indicator.
 */
class GamePadMonitor(context: Context) {
    private val appContext: Context = context.applicationContext ?: context

    enum class InputMode {
        GAMEPAD,
        REMOTE
    }

    data class ControllerInfo(
        val mode: InputMode,
        val deviceNames: List<String>,
        val primaryDeviceName: String
    )

    fun interface OnModeChangeListener {
        fun onModeChanged(mode: InputMode, primaryDeviceName: String)
    }

    private val inputManager = appContext.getSystemService(Context.INPUT_SERVICE) as? InputManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArrayList<OnModeChangeListener>()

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

    fun isGamePadConnected(): Boolean {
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

    fun getCurrentMode(): InputMode {
        return if (isGamePadConnected()) InputMode.GAMEPAD else InputMode.REMOTE
    }

    fun getControllerInfo(): ControllerInfo {
        val gamepads = getConnectedGamepads()
        return if (gamepads.isNotEmpty()) {
            val names = gamepads.map { it.name ?: "Bluetooth GamePad" }
            ControllerInfo(
                mode = InputMode.GAMEPAD,
                deviceNames = names,
                primaryDeviceName = names.firstOrNull() ?: "Bluetooth GamePad"
            )
        } else {
            ControllerInfo(
                mode = InputMode.REMOTE,
                deviceNames = emptyList(),
                primaryDeviceName = "D-Pad Remote"
            )
        }
    }

    fun addListener(listener: OnModeChangeListener) {
        if (!listeners.contains(listener)) {
            listeners.add(listener)
        }
    }

    fun removeListener(listener: OnModeChangeListener) {
        listeners.remove(listener)
    }

    /**
     * Binds real-time controller monitoring to an Activity lifecycle.
     */
    fun startMonitoring(
        lifecycleOwner: LifecycleOwner,
        onModeChanged: (mode: InputMode, deviceName: String) -> Unit
    ) {
        if (lifecycleOwner.lifecycle.currentState == Lifecycle.State.DESTROYED) return

        val listener = OnModeChangeListener { mode, name ->
            onModeChanged(mode, name)
        }
        addListener(listener)

        var isActive = true
        val notifyRunnable = Runnable {
            if (!isActive) return@Runnable
            val info = getControllerInfo()
            listener.onModeChanged(info.mode, info.primaryDeviceName)
        }

        val inputDeviceListener = object : InputManager.InputDeviceListener {
            override fun onInputDeviceAdded(deviceId: Int) {
                notifyChange()
            }

            override fun onInputDeviceRemoved(deviceId: Int) {
                notifyChange()
            }

            override fun onInputDeviceChanged(deviceId: Int) {
                notifyChange()
            }

            private fun notifyChange() {
                if (!isActive) return
                mainHandler.removeCallbacks(notifyRunnable)
                mainHandler.post(notifyRunnable)
            }
        }

        inputManager?.registerInputDeviceListener(inputDeviceListener, mainHandler)

        lifecycleOwner.lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onResume(owner: LifecycleOwner) {
                if (!isActive) return
                val info = getControllerInfo()
                onModeChanged(info.mode, info.primaryDeviceName)
            }

            override fun onDestroy(owner: LifecycleOwner) {
                isActive = false
                mainHandler.removeCallbacks(notifyRunnable)
                removeListener(listener)
                inputManager?.unregisterInputDeviceListener(inputDeviceListener)
            }
        })
    }

    companion object {
        private const val COLOR_GAMEPAD_CYAN = 0xFF00E5FF.toInt()
        private const val COLOR_GAMEPAD_BG = 0x2200E5FF
        private const val COLOR_REMOTE_SLATE = 0xFF94A3B8.toInt()
        private const val COLOR_REMOTE_DOT = 0xFF64748B.toInt()
        private const val COLOR_REMOTE_BG = 0x15FFFFFF

        private val TINT_GAMEPAD_CYAN = ColorStateList.valueOf(COLOR_GAMEPAD_CYAN)
        private val TINT_GAMEPAD_BG = ColorStateList.valueOf(COLOR_GAMEPAD_BG)
        private val TINT_REMOTE_SLATE = ColorStateList.valueOf(COLOR_REMOTE_SLATE)
        private val TINT_REMOTE_DOT = ColorStateList.valueOf(COLOR_REMOTE_DOT)
        private val TINT_REMOTE_BG = ColorStateList.valueOf(COLOR_REMOTE_BG)

        @Volatile
        private var instance: GamePadMonitor? = null

        fun getInstance(context: Context): GamePadMonitor {
            return instance ?: synchronized(this) {
                instance ?: GamePadMonitor(context.applicationContext ?: context).also { instance = it }
            }
        }

        fun isConnected(context: Context): Boolean {
            return getInstance(context).isGamePadConnected()
        }

        /**
         * Binds an indicator layout in any Activity header with real-time GamePad / Remote status updates.
         */
        fun bindHeaderIndicator(
            activity: AppCompatActivity,
            container: View,
            iconView: ImageView,
            textView: TextView,
            statusDot: View? = null,
            onCustomClick: (() -> Unit)? = null
        ) {
            if (activity.lifecycle.currentState == Lifecycle.State.DESTROYED) return
            val monitor = getInstance(activity)

            fun updateUi(mode: InputMode, primaryName: String) {
                if (activity.isFinishing || activity.isDestroyed) return
                if (mode == InputMode.GAMEPAD) {
                    iconView.setImageResource(R.drawable.ic_gamepad_connected)
                    iconView.imageTintList = TINT_GAMEPAD_CYAN
                    textView.text = activity.getString(R.string.gamepad_connected)
                    textView.setTextColor(COLOR_GAMEPAD_CYAN)
                    statusDot?.backgroundTintList = TINT_GAMEPAD_CYAN
                    container.backgroundTintList = TINT_GAMEPAD_BG
                } else {
                    iconView.setImageResource(R.drawable.ic_remote_mode)
                    iconView.imageTintList = TINT_REMOTE_SLATE
                    textView.text = activity.getString(R.string.remote_mode)
                    textView.setTextColor(COLOR_REMOTE_SLATE)
                    statusDot?.backgroundTintList = TINT_REMOTE_DOT
                    container.backgroundTintList = TINT_REMOTE_BG
                }
            }

            container.isFocusable = true
            container.isFocusableInTouchMode = true
            container.setOnClickListener {
                SoundManager.playClick()
                IdleAdManager.notifyInteraction()
                if (onCustomClick != null) {
                    onCustomClick()
                } else {
                    val intent = Intent(activity, ControllerSettingsActivity::class.java)
                    activity.startActivity(intent)
                }
            }

            container.setOnFocusChangeListener { v, hasFocus ->
                v.animate().cancel()
                if (hasFocus) {
                    SoundManager.playDpadMove()
                    v.animate().scaleX(1.06f).scaleY(1.06f).setDuration(120).start()
                } else {
                    v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(120).start()
                }
            }

            container.setOnHoverListener { v, event ->
                if (event.action == MotionEvent.ACTION_HOVER_ENTER) {
                    v.requestFocus()
                }
                false
            }

            activity.lifecycle.addObserver(object : DefaultLifecycleObserver {
                override fun onDestroy(owner: LifecycleOwner) {
                    container.animate().cancel()
                }
            })

            // Initial UI state
            val initial = monitor.getControllerInfo()
            updateUi(initial.mode, initial.primaryDeviceName)

            // Start monitoring across activity lifecycle
            monitor.startMonitoring(activity) { mode, name ->
                updateUi(mode, name)
            }
        }
    }
}
