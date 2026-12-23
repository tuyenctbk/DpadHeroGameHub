package com.tdpham.games.hub.profile

import android.app.Dialog
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.Window
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import com.tdpham.games.R
import com.tdpham.games.common.ScoreManager
import com.tdpham.games.common.SoundManager
import com.tdpham.games.common.profile.ProfileManager
import com.tdpham.games.common.profile.UserProfile
import com.tdpham.games.hub.MainActivity

class ProfileCreationActivity : AppCompatActivity() {

    companion object {
        private const val COLOR_SUBTEXT: Int = 0xFFB0BEC5.toInt()
        private val TINT_LTGRAY: ColorStateList = ColorStateList.valueOf(Color.LTGRAY)

        private val AVATAR_RES_IDS = intArrayOf(
            R.drawable.ic_hero_knight,
            R.drawable.ic_hero_wizard,
            R.drawable.ic_hero_archer,
            R.drawable.ic_hero_ninja,
            R.drawable.ic_hero_viking,
            R.drawable.ic_hero_dragon,
            R.drawable.ic_hero_phoenix,
            R.drawable.ic_hero_shield,
            R.drawable.ic_hero_sword,
            R.drawable.ic_hero_crown
        )

        private val AVATAR_COLORS = intArrayOf(
            0xFFF44336.toInt(), 0xFFE91E63.toInt(), 0xFF9C27B0.toInt(), 0xFF673AB7.toInt(), 0xFF3F51B5.toInt(),
            0xFF2196F3.toInt(), 0xFF00E5FF.toInt(), 0xFF009688.toInt(), 0xFF4CAF50.toInt(), 0xFF8BC34A.toInt(),
            0xFFCDDC39.toInt(), 0xFFFFEB3B.toInt(), 0xFFFFD700.toInt(), 0xFFFF9800.toInt(), 0xFFFF5722.toInt(),
            0xFFFF4081.toInt(), 0xFF76FF03.toInt(), 0xFFFFFFFF.toInt()
        )
    }

    private var editingProfileId: String? = null
    private var selectedAvatarId = 0
    private var selectedColor = Color.WHITE
    private var deleteDialog: Dialog? = null

    private fun dpToPx(dp: Int): Int = (dp * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_profile_creation)

        editingProfileId = intent.getStringExtra("EDIT_PROFILE_ID")

        val editName = findViewById<EditText>(R.id.edit_profile_name)
        val editPin = findViewById<EditText>(R.id.edit_profile_pin)
        val pinContainer = findViewById<LinearLayout>(R.id.pin_container)
        val checkProtected = findViewById<CheckBox>(R.id.check_protected_hero)
        val btnCreate = findViewById<Button>(R.id.btn_create_profile)
        val btnCancel = findViewById<Button>(R.id.btn_cancel)
        val btnDelete = findViewById<Button>(R.id.btn_delete_profile)
        val titleView = findViewById<TextView>(R.id.create_hero_title)

        val existingProfile = editingProfileId?.let { id ->
            ProfileManager.getProfiles(this).find { it.id == id }
        }
        if (existingProfile != null) {
            editName.setText(existingProfile.name)
            editPin.setText(existingProfile.pin ?: "")
            checkProtected.isChecked = existingProfile.pin != null
            pinContainer.visibility = if (existingProfile.pin != null) View.VISIBLE else View.GONE
            selectedAvatarId = existingProfile.avatarId.coerceIn(0, AVATAR_RES_IDS.lastIndex)
            selectedColor = existingProfile.avatarColor
            btnCreate.text = getString(R.string.save)
            titleView.text = getString(R.string.edit_profile)

            btnDelete.visibility = View.VISIBLE
            btnDelete.setOnClickListener {
                confirmDelete(existingProfile)
            }
        } else {
            editingProfileId = null
            selectedColor = AVATAR_COLORS.random()
        }

        checkProtected.setOnCheckedChangeListener { _, isChecked ->
            pinContainer.visibility = if (isChecked) View.VISIBLE else View.GONE
            if (!isChecked) editPin.setText("")
        }

        setupAvatarSelection()
        setupColorSelection()

        btnCreate.setOnClickListener {
            val name = editName.text.toString().trim()
            val pin = editPin.text.toString().trim()
            if (name.isNotEmpty()) {
                if (checkProtected.isChecked && pin.length < 4) {
                    Toast.makeText(this, getString(R.string.pin_digits_hint), Toast.LENGTH_SHORT).show()
                } else {
                    saveProfile(name, if (!checkProtected.isChecked || pin.isEmpty()) null else pin)
                }
            } else {
                Toast.makeText(this, getString(R.string.please_enter_name), Toast.LENGTH_SHORT).show()
            }
        }

        btnCancel.setOnClickListener { finish() }

        setupFocusEffects(listOf(btnCreate, btnCancel, btnDelete))
        window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN)
        editName.post { editName.requestFocus() }
    }

    private fun confirmDelete(profile: UserProfile) {
        if (isFinishing || isDestroyed || !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        deleteDialog?.dismiss()

        val dialog = Dialog(this, android.R.style.Theme_Translucent_NoTitleBar)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val pad = dpToPx(24)
        val view = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(dpToPx(360), LinearLayout.LayoutParams.WRAP_CONTENT)
            setBackgroundResource(R.drawable.dialog_background)
            setPadding(pad, pad, pad, pad)
            gravity = android.view.Gravity.CENTER_HORIZONTAL
        }

        val title = TextView(this).apply {
            text = getString(R.string.delete_profile)
            setTextColor(Color.WHITE)
            textSize = 22f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            gravity = android.view.Gravity.CENTER
            setPadding(0, 0, 0, dpToPx(12))
        }
        val msg = TextView(this).apply {
            text = getString(R.string.confirm_delete_profile)
            setTextColor(COLOR_SUBTEXT)
            textSize = 15f
            gravity = android.view.Gravity.CENTER
            setPadding(0, 0, 0, dpToPx(20))
        }
        val btnYes = Button(this).apply {
            text = getString(R.string.yes)
            setBackgroundResource(R.drawable.bg_btn_danger_selector)
            setTextColor(Color.WHITE)
            textSize = 16f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            isFocusable = true
            isFocusableInTouchMode = true
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dpToPx(48)).apply {
                setMargins(0, 0, 0, dpToPx(10))
            }
            setOnClickListener {
                SoundManager.playClick()
                dialog.dismiss()
                ProfileManager.deleteProfile(this@ProfileCreationActivity, profile.id)
                val remaining = ProfileManager.getProfiles(this@ProfileCreationActivity)
                if (remaining.isNotEmpty() && ProfileManager.getActiveProfileId(this@ProfileCreationActivity) == null) {
                    ProfileManager.setActiveProfileId(this@ProfileCreationActivity, remaining.first().id)
                }
                val intent = Intent(this@ProfileCreationActivity, ProfileSelectionActivity::class.java)
                intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                startActivity(intent)
                finish()
            }
        }
        val btnNo = Button(this).apply {
            text = getString(R.string.no)
            setBackgroundResource(R.drawable.bg_btn_neutral_selector)
            setTextColor(Color.WHITE)
            textSize = 15f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            isFocusable = true
            isFocusableInTouchMode = true
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dpToPx(48))
            setOnClickListener {
                SoundManager.playClick()
                dialog.dismiss()
            }
        }
        setupFocusEffects(listOf(btnYes, btnNo))
        btnYes.id = View.generateViewId()
        btnNo.id = View.generateViewId()
        btnYes.nextFocusDownId = btnNo.id
        btnNo.nextFocusUpId = btnYes.id

        view.addView(title)
        view.addView(msg)
        view.addView(btnYes)
        view.addView(btnNo)

        dialog.setContentView(view)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.setCancelable(true)
        dialog.setOnKeyListener { _, _, event ->
            com.tdpham.games.common.ControllerNavigationHelper.handleDialogKeyEvent(dialog, event)
        }
        dialog.setOnDismissListener {
            if (deleteDialog === dialog) deleteDialog = null
        }
        deleteDialog = dialog
        try {
            dialog.show()
            btnNo.requestFocus()
        } catch (_: Throwable) {
            deleteDialog = null
        }
    }

    private fun setupAvatarSelection() {
        val container = findViewById<LinearLayout>(R.id.avatar_selection_container)
        val scrollView = findViewById<android.widget.HorizontalScrollView?>(R.id.avatar_scroll_view)
        val iconSize = dpToPx(64)
        val iconMargin = dpToPx(8)
        val iconPad = dpToPx(10)
        AVATAR_RES_IDS.forEachIndexed { id, resId ->
            val iconView = ImageView(this).apply {
                layoutParams = LinearLayout.LayoutParams(iconSize, iconSize).apply { setMargins(iconMargin, 0, iconMargin, 0) }
                setImageResource(resId)
                contentDescription = null
                scaleType = ImageView.ScaleType.FIT_CENTER
                setPadding(iconPad, iconPad, iconPad, iconPad)
                background = ContextCompat.getDrawable(this@ProfileCreationActivity, R.drawable.bg_settings_card)
                imageTintList = if (selectedAvatarId == id) ColorStateList.valueOf(selectedColor) else TINT_LTGRAY
                isFocusable = true
                isFocusableInTouchMode = true

                setOnClickListener {
                    selectedAvatarId = id
                    updateAvatarSelection()
                    SoundManager.playClick()
                }

                setOnFocusChangeListener { view, hasFocus ->
                    view.animate().cancel()
                    if (hasFocus) {
                        SoundManager.playClick()
                        view.animate().scaleX(1.15f).scaleY(1.15f).setDuration(150).start()
                        scrollView?.post {
                            val targetX = view.left - (scrollView.width - view.width) / 2
                            scrollView.smoothScrollTo(targetX.coerceAtLeast(0), 0)
                        }
                    } else {
                        val isSelected = selectedAvatarId == id
                        view.animate().scaleX(if (isSelected) 1.08f else 1.0f).scaleY(if (isSelected) 1.08f else 1.0f).setDuration(150).start()
                    }
                }
            }
            container.addView(iconView)
        }
    }

    private fun setupColorSelection() {
        val container = findViewById<LinearLayout>(R.id.color_selection_container)
        val scrollView = findViewById<android.widget.HorizontalScrollView?>(R.id.color_scroll_view)
        val swatchSize = dpToPx(34)
        val swatchMargin = dpToPx(6)
        AVATAR_COLORS.forEach { color ->
            val colorView = View(this).apply {
                layoutParams = LinearLayout.LayoutParams(swatchSize, swatchSize).apply { setMargins(swatchMargin, 0, swatchMargin, 0) }
                background = ContextCompat.getDrawable(this@ProfileCreationActivity, R.drawable.avatar_circle_placeholder)
                backgroundTintList = ColorStateList.valueOf(color)
                isFocusable = true
                isFocusableInTouchMode = true

                setOnClickListener {
                    selectedColor = color
                    updateAvatarSelection()
                    updateColorSelection()
                    SoundManager.playClick()
                }

                setOnFocusChangeListener { view, hasFocus ->
                    view.animate().cancel()
                    if (hasFocus) {
                        SoundManager.playClick()
                        view.animate().scaleX(1.32f).scaleY(1.32f).setDuration(150).start()
                        scrollView?.post {
                            val targetX = view.left - (scrollView.width - view.width) / 2
                            scrollView.smoothScrollTo(targetX.coerceAtLeast(0), 0)
                        }
                    } else {
                        val isSelected = color == selectedColor
                        view.animate().scaleX(if (isSelected) 1.18f else 1.0f).scaleY(if (isSelected) 1.18f else 1.0f).setDuration(150).start()
                    }
                }
            }
            container.addView(colorView)
        }
        updateColorSelection()
    }

    private fun updateAvatarSelection() {
        val container = findViewById<LinearLayout>(R.id.avatar_selection_container)
        val selectedTint = ColorStateList.valueOf(selectedColor)
        for (i in 0 until container.childCount) {
            val view = container.getChildAt(i) as ImageView
            val isSelected = selectedAvatarId == i
            view.imageTintList = if (isSelected) selectedTint else TINT_LTGRAY
            if (!view.hasFocus()) {
                view.scaleX = if (isSelected) 1.08f else 1.0f
                view.scaleY = if (isSelected) 1.08f else 1.0f
            }
        }
    }

    private fun updateColorSelection() {
        val container = findViewById<LinearLayout>(R.id.color_selection_container)
        for (i in 0 until container.childCount) {
            val view = container.getChildAt(i)
            val color = AVATAR_COLORS[i]
            val isSelected = color == selectedColor
            view.alpha = if (isSelected) 1.0f else 0.65f
            if (!view.hasFocus()) {
                view.scaleX = if (isSelected) 1.2f else 1.0f
                view.scaleY = if (isSelected) 1.2f else 1.0f
            }
        }
    }

    private fun saveProfile(name: String, pin: String?) {
        if (editingProfileId != null) {
            val profile = ProfileManager.getProfiles(this).find { it.id == editingProfileId }
            if (profile != null) {
                profile.name = name
                profile.pin = pin
                profile.avatarId = selectedAvatarId
                profile.avatarColor = selectedColor
                ProfileManager.saveProfile(this, profile)
            }
        } else {
            val newProfile = UserProfile(
                name = name,
                avatarColor = selectedColor,
                avatarId = selectedAvatarId,
                pin = pin
            )
            ProfileManager.saveProfile(this, newProfile)
            ProfileManager.setActiveProfileId(this, newProfile.id)
            if (ProfileManager.getProfiles(this).size == 1) {
                ScoreManager.migrateGlobalToProfile(this, newProfile.id)
            }
        }

        SoundManager.playSuccess()
        val intent = Intent(this, MainActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        finish()
    }

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (com.tdpham.games.common.ControllerNavigationHelper.handleUiKeyEvent(this, event)) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun setupFocusEffects(views: List<View>) {
        views.forEach { view ->
            view.setOnFocusChangeListener { v, hasFocus ->
                v.animate().cancel()
                if (hasFocus) {
                    SoundManager.playClick()
                    v.animate().scaleX(1.06f).scaleY(1.06f).setDuration(150).start()
                } else {
                    v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(150).start()
                }
            }
            view.setOnHoverListener { v, event ->
                if (event.action == MotionEvent.ACTION_HOVER_ENTER) {
                    v.requestFocus()
                }
                false
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        deleteDialog?.dismiss()
        deleteDialog = null
    }
}
