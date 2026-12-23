package com.tdpham.games.hub.profile

import android.app.Dialog
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.Window
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import com.tdpham.games.R
import com.tdpham.games.common.SoundManager
import com.tdpham.games.common.profile.ProfileManager
import com.tdpham.games.common.profile.UserProfile
import com.tdpham.games.hub.MainActivity

class ProfileSelectionActivity : AppCompatActivity() {

    companion object {
        private const val COLOR_AVATAR_BG: Int = 0xFF333333.toInt()
        private const val COLOR_SUBTEXT: Int = 0xFFB0BEC5.toInt()

        private val TINT_AVATAR_BG: ColorStateList = ColorStateList.valueOf(COLOR_AVATAR_BG)
        private val TINT_GRAY: ColorStateList = ColorStateList.valueOf(Color.GRAY)

        private val HERO_AVATARS = intArrayOf(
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
    }

    private lateinit var profileScrollView: HorizontalScrollView
    private lateinit var profileContainer: LinearLayout
    private var activeDialog: Dialog? = null

    private fun dpToPx(dp: Int): Int = (dp * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_profile_selection)

        profileScrollView = findViewById(R.id.profile_scroll_view)
        profileContainer = findViewById(R.id.profile_container)
    }

    override fun onResume() {
        super.onResume()
        loadProfiles()
    }

    private fun loadProfiles() {
        profileContainer.removeAllViews()
        val profiles = ProfileManager.getProfiles(this)
        val inflater = LayoutInflater.from(this)

        profiles.forEach { profile ->
            addProfileCard(inflater, profile)
        }

        addCreateProfileCard(inflater)

        val activeId = ProfileManager.getActiveProfileId(this)
        var targetView: View? = null
        if (activeId != null) {
            for (i in 0 until profileContainer.childCount) {
                val view = profileContainer.getChildAt(i)
                if (view.tag == activeId) {
                    targetView = view
                    break
                }
            }
        }
        if (targetView == null && profileContainer.childCount > 0) {
            targetView = profileContainer.getChildAt(0)
        }
        targetView?.let { v ->
            v.requestFocus()
            profileScrollView.post {
                val targetX = v.left - (profileScrollView.width - v.width) / 2
                profileScrollView.scrollTo(targetX.coerceAtLeast(0), 0)
            }
        }
    }

    private fun addProfileCard(inflater: LayoutInflater, profile: UserProfile) {
        val card = inflater.inflate(R.layout.item_profile_card, profileContainer, false)
        card.tag = profile.id

        card.findViewById<TextView>(R.id.profile_name).text = profile.name

        val initialView = card.findViewById<TextView>(R.id.avatar_initial)
        val iconView = card.findViewById<ImageView>(R.id.avatar_icon)

        if (profile.avatarId in HERO_AVATARS.indices) {
            initialView.visibility = View.GONE
            iconView.visibility = View.VISIBLE
            iconView.setImageResource(HERO_AVATARS[profile.avatarId])
            // Color applies to the icon
            iconView.imageTintList = ColorStateList.valueOf(profile.avatarColor)
        } else {
            initialView.visibility = View.VISIBLE
            iconView.visibility = View.GONE
            initialView.text = profile.name.take(1).uppercase()
            // Color applies to initial text
            initialView.setTextColor(profile.avatarColor)
        }

        // Background is always neutral
        card.findViewById<View>(R.id.avatar_bg).backgroundTintList = TINT_AVATAR_BG

        val lockIcon = card.findViewById<ImageView>(R.id.icon_lock)
        lockIcon.visibility = if (profile.pin != null) View.VISIBLE else View.GONE

        card.setOnClickListener {
            handleProfileSelection(profile)
        }

        card.setOnLongClickListener {
            showProfileOptions(profile)
            true
        }

        setupFocusAnimation(card)
        profileContainer.addView(card)
    }

    private fun handleProfileSelection(profile: UserProfile) {
        if (profile.pin != null) {
            showPinDialog(profile, titleRes = null) {
                selectProfile(profile)
            }
        } else {
            selectProfile(profile)
        }
    }

    private fun showPinDialog(profile: UserProfile, titleRes: Int?, onSuccess: () -> Unit) {
        if (isFinishing || isDestroyed || !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        activeDialog?.dismiss()

        val dialog = Dialog(this, android.R.style.Theme_Translucent_NoTitleBar)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(R.layout.dialog_pin_entry)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.setCancelable(true)
        dialog.setOnKeyListener { _, _, event ->
            com.tdpham.games.common.ControllerNavigationHelper.handleDialogKeyEvent(dialog, event)
        }
        dialog.setOnDismissListener {
            if (activeDialog === dialog) activeDialog = null
        }

        val editPin = dialog.findViewById<EditText>(R.id.edit_pin)
        val errorView = dialog.findViewById<TextView>(R.id.pin_error)
        if (titleRes != null) {
            dialog.findViewById<TextView>(R.id.pin_title).text = getString(titleRes)
        }

        var isClearingError = false
        editPin.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                if (isClearingError) return
                if (s?.length == 4) {
                    if (s.toString() == profile.pin) {
                        dialog.dismiss()
                        onSuccess()
                    } else {
                        errorView.visibility = View.VISIBLE
                        isClearingError = true
                        s.clear()
                        isClearingError = false
                        SoundManager.playError()
                    }
                } else if (!s.isNullOrEmpty()) {
                    errorView.visibility = View.INVISIBLE
                }
            }
        })

        activeDialog = dialog
        try {
            dialog.show()
            editPin.requestFocus()
        } catch (_: Throwable) {
            if (activeDialog === dialog) activeDialog = null
        }
    }

    private fun showProfileOptions(profile: UserProfile) {
        if (profile.pin != null) {
            showPinDialog(profile, titleRes = R.string.edit_profile) {
                showOptionsList(profile)
            }
        } else {
            showOptionsList(profile)
        }
    }

    private fun showOptionsList(profile: UserProfile) {
        if (isFinishing || isDestroyed || !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        activeDialog?.dismiss()

        val dialog = Dialog(this, android.R.style.Theme_Translucent_NoTitleBar)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val pad = dpToPx(24)
        val view = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.dialog_background)
            setPadding(pad, pad, pad, pad)
            gravity = android.view.Gravity.CENTER_HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(dpToPx(360), LinearLayout.LayoutParams.WRAP_CONTENT)
        }

        val title = TextView(this).apply {
            text = profile.name
            setTextColor(Color.WHITE)
            textSize = 22f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            gravity = android.view.Gravity.CENTER
            setPadding(0, 0, 0, dpToPx(16))
        }

        val btnEdit = Button(this).apply {
            text = getString(R.string.edit_profile)
            setBackgroundResource(R.drawable.bg_btn_green_selector)
            setTextColor(Color.BLACK)
            textSize = 16f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            isFocusable = true
            isFocusableInTouchMode = true
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dpToPx(50)).apply {
                setMargins(0, 0, 0, dpToPx(10))
            }
            setOnClickListener {
                SoundManager.playClick()
                dialog.dismiss()
                val intent = Intent(this@ProfileSelectionActivity, ProfileCreationActivity::class.java)
                intent.putExtra("EDIT_PROFILE_ID", profile.id)
                startActivity(intent)
            }
        }

        val btnDelete = Button(this).apply {
            text = getString(R.string.delete_profile)
            setBackgroundResource(R.drawable.bg_btn_danger_selector)
            setTextColor(Color.WHITE)
            textSize = 15f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            isFocusable = true
            isFocusableInTouchMode = true
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dpToPx(48)).apply {
                setMargins(0, 0, 0, dpToPx(10))
            }
            setOnClickListener {
                SoundManager.playClick()
                dialog.dismiss()
                confirmDelete(profile)
            }
        }

        val btnCancel = Button(this).apply {
            text = getString(R.string.back)
            setBackgroundResource(R.drawable.bg_btn_neutral_selector)
            setTextColor(COLOR_SUBTEXT)
            textSize = 14f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            isFocusable = true
            isFocusableInTouchMode = true
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dpToPx(48))
            setOnClickListener {
                SoundManager.playClick()
                dialog.dismiss()
            }
        }

        setupDialogButtonFocus(btnEdit)
        setupDialogButtonFocus(btnDelete)
        setupDialogButtonFocus(btnCancel)

        btnEdit.id = View.generateViewId()
        btnDelete.id = View.generateViewId()
        btnCancel.id = View.generateViewId()

        btnEdit.nextFocusDownId = btnDelete.id
        btnDelete.nextFocusUpId = btnEdit.id
        btnDelete.nextFocusDownId = btnCancel.id
        btnCancel.nextFocusUpId = btnDelete.id

        view.addView(title)
        view.addView(btnEdit)
        view.addView(btnDelete)
        view.addView(btnCancel)

        dialog.setContentView(view)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.setCancelable(true)
        dialog.setOnKeyListener { _, _, event ->
            com.tdpham.games.common.ControllerNavigationHelper.handleDialogKeyEvent(dialog, event)
        }
        dialog.setOnDismissListener {
            if (activeDialog === dialog) activeDialog = null
        }
        activeDialog = dialog
        try {
            dialog.show()
            btnEdit.requestFocus()
        } catch (_: Throwable) {
            if (activeDialog === dialog) activeDialog = null
        }
    }

    private fun confirmDelete(profile: UserProfile) {
        if (isFinishing || isDestroyed || !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        activeDialog?.dismiss()

        val dialog = Dialog(this, android.R.style.Theme_Translucent_NoTitleBar)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val pad = dpToPx(24)
        val view = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.dialog_background)
            setPadding(pad, pad, pad, pad)
            gravity = android.view.Gravity.CENTER_HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(dpToPx(360), LinearLayout.LayoutParams.WRAP_CONTENT)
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
                ProfileManager.deleteProfile(this@ProfileSelectionActivity, profile.id)
                val remaining = ProfileManager.getProfiles(this@ProfileSelectionActivity)
                if (remaining.isEmpty()) {
                    startActivity(Intent(this@ProfileSelectionActivity, ProfileCreationActivity::class.java))
                    finish()
                } else {
                    if (ProfileManager.getActiveProfileId(this@ProfileSelectionActivity) == null) {
                        ProfileManager.setActiveProfileId(this@ProfileSelectionActivity, remaining.first().id)
                    }
                    loadProfiles()
                }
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
        setupDialogButtonFocus(btnYes)
        setupDialogButtonFocus(btnNo)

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
            if (activeDialog === dialog) activeDialog = null
        }
        activeDialog = dialog
        try {
            dialog.show()
            btnNo.requestFocus()
        } catch (_: Throwable) {
            if (activeDialog === dialog) activeDialog = null
        }
    }

    private fun addCreateProfileCard(inflater: LayoutInflater) {
        val card = inflater.inflate(R.layout.item_profile_card, profileContainer, false)
        card.findViewById<TextView>(R.id.profile_name).text = getString(R.string.add_profile)
        card.findViewById<TextView>(R.id.avatar_initial).text = "+"
        card.findViewById<View>(R.id.avatar_bg).backgroundTintList = TINT_GRAY
        card.findViewById<ImageView>(R.id.icon_lock).visibility = View.GONE

        card.setOnClickListener {
            startActivity(Intent(this, ProfileCreationActivity::class.java))
        }

        setupFocusAnimation(card)
        profileContainer.addView(card)
    }

    private fun selectProfile(profile: UserProfile) {
        ProfileManager.setActiveProfileId(this, profile.id)
        SoundManager.playClick()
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

    private fun setupDialogButtonFocus(button: Button) {
        button.setOnFocusChangeListener { v, hasFocus ->
            v.animate().cancel()
            if (hasFocus) {
                SoundManager.playClick()
                v.animate().scaleX(1.04f).scaleY(1.04f).setDuration(140).start()
            } else {
                v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(140).start()
            }
        }
        button.setOnHoverListener { v, event ->
            if (event.action == MotionEvent.ACTION_HOVER_ENTER) {
                v.requestFocus()
            }
            false
        }
    }

    private fun setupFocusAnimation(view: View) {
        view.setOnFocusChangeListener { v, hasFocus ->
            v.animate().cancel()
            if (hasFocus) {
                SoundManager.playClick()
                v.animate().scaleX(1.1f).scaleY(1.1f).setDuration(160).start()
                v.elevation = 20f
                profileScrollView.post {
                    val targetX = v.left - (profileScrollView.width - v.width) / 2
                    profileScrollView.smoothScrollTo(targetX.coerceAtLeast(0), 0)
                }
            } else {
                v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(160).start()
                v.elevation = 4f
            }
        }
        view.setOnHoverListener { v, event ->
            if (event.action == MotionEvent.ACTION_HOVER_ENTER) {
                v.requestFocus()
            }
            false
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        activeDialog?.dismiss()
        activeDialog = null
    }
}
