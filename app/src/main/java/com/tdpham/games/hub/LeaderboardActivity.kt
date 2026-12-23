package com.tdpham.games.hub

import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.tdpham.games.R
import com.tdpham.games.common.HapticManager
import com.tdpham.games.common.LeaderboardManager
import com.tdpham.games.common.SoundManager
import java.text.NumberFormat
import java.util.Locale

class LeaderboardActivity : AppCompatActivity() {

    companion object {
        private const val COLOR_CYAN: Int = 0xFF00E5FF.toInt()
        private const val COLOR_DARK_TEXT: Int = 0xFF0A0E17.toInt()
        private const val COLOR_AVATAR_BG: Int = 0xFF2A3348.toInt()

        private val TINT_AVATAR_BG: ColorStateList = ColorStateList.valueOf(COLOR_AVATAR_BG)

        private val HERO_AVATARS = intArrayOf(
            R.drawable.ic_hero_knight, R.drawable.ic_hero_wizard,
            R.drawable.ic_hero_archer, R.drawable.ic_hero_ninja,
            R.drawable.ic_hero_viking, R.drawable.ic_hero_dragon,
            R.drawable.ic_hero_phoenix, R.drawable.ic_hero_shield,
            R.drawable.ic_hero_sword, R.drawable.ic_hero_crown
        )
    }

    private lateinit var gameTabScroll: HorizontalScrollView
    private lateinit var tabsContainer: LinearLayout
    private lateinit var levelTabScroll: HorizontalScrollView
    private lateinit var levelTabsContainer: LinearLayout
    private lateinit var scoresContainer: LinearLayout
    private lateinit var btnModeLocal: Button
    private lateinit var btnModeGlobal: Button
    private var isGlobalMode = false
    private var currentSelectedGame = "snake"
    private var currentSelectedLevel = -1
    private var currentSelectedLevelTabIdx = 0

    private val rowInterpolator = DecelerateInterpolator()
    private val numberFormat: NumberFormat = NumberFormat.getIntegerInstance(Locale.US)

    data class GameTab(
        val key: String,
        val title: String,
        val levels: List<Pair<String, Int>>? = null
    )

    private fun extractPrefixLabel(resId: Int): String {
        val raw = getString(resId)
        return raw.split(":", "：").first().trim().ifEmpty { raw }
    }

    private fun extractSuffixLabel(resId: Int): String {
        val raw = getString(resId)
        val step1 = raw.substringAfter(":", raw)
        val step2 = step1.substringAfter("：", step1).trim()
        return step2.ifEmpty { raw }
    }

    private val games by lazy {
        val lvlLabel = getString(R.string.level_label)
        listOf(
            GameTab("snake", getString(R.string.snake), listOf("EASY" to 0, "NORMAL" to 1, "HARD" to 2)),
            GameTab("tetris", getString(R.string.game_tetris), (1..10).map { "LVL $it" to it }),
            GameTab("minesweeper", getString(R.string.minesweeper), listOf("$lvlLabel 1" to 0, "$lvlLabel 2" to 1, "$lvlLabel 3" to 2)),
            GameTab("sudoku", getString(R.string.game_sudoku), listOf(
                extractPrefixLabel(R.string.sudoku_level_1) to 0,
                extractPrefixLabel(R.string.sudoku_level_2) to 1,
                extractPrefixLabel(R.string.sudoku_level_3) to 2
            )),
            GameTab("trex", getString(R.string.game_trex), listOf(
                getString(R.string.trex_daddy).uppercase(Locale.getDefault()) to 0,
                getString(R.string.trex_ninja).uppercase(Locale.getDefault()) to 1,
                getString(R.string.trex_astronaut).uppercase(Locale.getDefault()) to 2,
                getString(R.string.trex_baby).uppercase(Locale.getDefault()) to 3,
                getString(R.string.trex_grandpa).uppercase(Locale.getDefault()) to 4,
                getString(R.string.trex_scientist).uppercase(Locale.getDefault()) to 5,
                getString(R.string.trex_pirate).uppercase(Locale.getDefault()) to 6,
                getString(R.string.trex_mummy).uppercase(Locale.getDefault()) to 7,
                getString(R.string.trex_teenager).uppercase(Locale.getDefault()) to 8,
                getString(R.string.trex_chef).uppercase(Locale.getDefault()) to 9,
                getString(R.string.trex_athlete).uppercase(Locale.getDefault()) to 10,
                getString(R.string.trex_dragon).uppercase(Locale.getDefault()) to 11,
                getString(R.string.trex_zombie).uppercase(Locale.getDefault()) to 12,
                getString(R.string.trex_robot).uppercase(Locale.getDefault()) to 13,
                getString(R.string.trex_king).uppercase(Locale.getDefault()) to 14
            )),
            GameTab("4096", getString(R.string.game_4096), listOf("4x4" to 4, "5x5" to 5)),
            GameTab("flappy_hero", getString(R.string.game_flappy), listOf("LVL 1" to 0, "LVL 2" to 1, "LVL 3" to 2, "LVL 4" to 3, "LVL 5" to 4)),
            GameTab("starfighter", getString(R.string.game_starfighter), listOf("EASY" to 0, "NORMAL" to 1, "HARD" to 2)),
            GameTab("syobon_action", getString(R.string.game_syobon), listOf("CLASSIC" to 0)),
            GameTab("road_racer", getString(R.string.game_road_racer), listOf("LOW" to 0, "NORMAL" to 1, "HIGH" to 2)),
            GameTab("brick_break", getString(R.string.game_brick_break), listOf("LARGE" to 0, "MEDIUM" to 1, "SMALL" to 2)),
            GameTab("froggy_cross", getString(R.string.game_froggy), listOf("EASY" to 0, "NORMAL" to 1, "HARD" to 2)),
            GameTab("battle_tanks", getString(R.string.game_tanks), (1..3).map { "$lvlLabel $it" to it }),
            GameTab("solitaire", getString(R.string.game_solitaire), listOf("DRAW 1" to 1, "DRAW 3" to 3)),
            GameTab("retrodriver", getString(R.string.game_retrodriver)),
            GameTab("lines98", getString(R.string.game_lines98), listOf("5 COLORS" to 5, "7 COLORS" to 7, "9 COLORS" to 9)),
            GameTab("spinball", getString(R.string.game_spinball), listOf("EASY" to 0, "NORMAL" to 1, "HARD" to 2)),
            GameTab("simon_says", getString(R.string.game_simon), listOf("EASY" to 0, "NORMAL" to 1, "HARD" to 2)),
            GameTab("checkers", getString(R.string.game_checkers), listOf("EASY" to 0, "HARD" to 1)),
            GameTab("memory", getString(R.string.game_memory), listOf("3x4" to 0, "4x4" to 1, "5x6" to 2, "6x6" to 3)),
            GameTab("fruit", getString(R.string.game_fruit)),
            GameTab("sokoban", getString(R.string.game_sokoban), (1..5).map { "$lvlLabel $it" to (it - 1) }),
            GameTab("slide_puzzle", getString(R.string.game_slide_puzzle), listOf("3x3" to 0, "4x4" to 1, "5x5" to 2)),
            GameTab("mental_math", getString(R.string.game_mental_math), listOf("EASY" to 0, "NORMAL" to 1, "HARD" to 2)),
            GameTab("tic_tac_toe", getString(R.string.game_tictactoe), listOf("3x3" to 0, "4x4" to 1, "5x5" to 2)),
            GameTab("word_quest", getString(R.string.game_word_quest), listOf(
                extractSuffixLabel(R.string.word_quest_category_all) to 0,
                extractSuffixLabel(R.string.word_quest_category_nature) to 1,
                extractSuffixLabel(R.string.word_quest_category_tech) to 2
            )),
            GameTab("dungeon_escape", getString(R.string.game_dungeon), (1..10).map { "LVL $it" to it }),
            GameTab("hangman", getString(R.string.game_hangman), listOf(
                getString(R.string.cat_animals) to 0,
                getString(R.string.cat_fruits) to 1,
                getString(R.string.cat_countries) to 2,
                getString(R.string.cat_sports) to 3
            )),
            GameTab("monkey", getString(R.string.game_monkey)),
            GameTab("frenzy", getString(R.string.game_frenzy)),
            GameTab("connect_four", getString(R.string.game_connect_four), listOf("EASY" to 0, "NORMAL" to 1, "MASTER" to 2)),
            GameTab("blackjack", getString(R.string.game_blackjack)),
            GameTab("trivia", getString(R.string.game_trivia), listOf("ALL" to 0, "GAMING" to 1, "SCIENCE" to 2, "POP" to 3, "HISTORY" to 4))
        )
    }

    private fun dpToPx(dp: Int): Int = (dp * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_leaderboard)

        gameTabScroll = findViewById(R.id.game_tab_scroll)
        tabsContainer = findViewById(R.id.game_tabs_container)
        levelTabScroll = findViewById(R.id.level_tab_scroll)
        levelTabsContainer = findViewById(R.id.level_tabs_container)
        scoresContainer = findViewById(R.id.scores_container)
        btnModeLocal = findViewById(R.id.btn_mode_local)
        btnModeGlobal = findViewById(R.id.btn_mode_global)

        setupModeSwitcher()

        val btnBack = findViewById<Button>(R.id.btn_back)
        btnBack.setOnClickListener {
            SoundManager.playClick()
            HapticManager.vibrateClick(this)
            finish()
        }
        setupFocusEffect(btnBack)
        setupFocusEffect(btnModeLocal)
        setupFocusEffect(btnModeGlobal)

        setupGameTabs()

        val lastGame = getSharedPreferences("game_settings", MODE_PRIVATE).getString("last_played", "snake")
        val startIndex = games.indexOfFirst { it.key == lastGame }.coerceAtLeast(0)

        selectGame(games[startIndex])
        if (tabsContainer.childCount > startIndex) {
            val initialTab = tabsContainer.getChildAt(startIndex)
            initialTab.requestFocus()
            gameTabScroll.post {
                val targetX = initialTab.left - (gameTabScroll.width - initialTab.width) / 2
                gameTabScroll.scrollTo(targetX.coerceAtLeast(0), 0)
            }
        }
    }

    private fun setupModeSwitcher() {
        btnModeLocal.setOnClickListener {
            if (isGlobalMode) {
                isGlobalMode = false
                SoundManager.playClick()
                HapticManager.vibrateClick(this)
                updateModeButtons()
                refreshCurrentScores()
            }
        }

        btnModeGlobal.setOnClickListener {
            if (!isGlobalMode) {
                isGlobalMode = true
                SoundManager.playClick()
                HapticManager.vibrateClick(this)
                updateModeButtons()
                refreshCurrentScores()
            }
        }

        updateModeButtons()
    }

    private fun updateModeButtons() {
        if (isGlobalMode) {
            btnModeGlobal.background = ContextCompat.getDrawable(this, R.drawable.bg_pill_gold)
            btnModeGlobal.backgroundTintList = null
            btnModeGlobal.setTextColor(COLOR_DARK_TEXT)
            btnModeLocal.background = ContextCompat.getDrawable(this, R.drawable.bg_pill_dark)
            btnModeLocal.backgroundTintList = null
            btnModeLocal.setTextColor(Color.WHITE)
        } else {
            btnModeLocal.background = ContextCompat.getDrawable(this, R.drawable.bg_pill_cyan)
            btnModeLocal.backgroundTintList = null
            btnModeLocal.setTextColor(COLOR_DARK_TEXT)
            btnModeGlobal.background = ContextCompat.getDrawable(this, R.drawable.bg_pill_dark)
            btnModeGlobal.backgroundTintList = null
            btnModeGlobal.setTextColor(Color.WHITE)
        }
    }

    private fun setupGameTabs() {
        val marginH = dpToPx(8)
        val padH = dpToPx(18)
        val padV = dpToPx(10)
        games.forEach { game ->
            val btn = Button(this).apply {
                text = game.title
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(marginH, 0, marginH, 0) }

                background = ContextCompat.getDrawable(this@LeaderboardActivity, R.drawable.bg_pill_dark)
                backgroundTintList = null
                setTextColor(Color.WHITE)
                setPadding(padH, padV, padH, padV)
                isFocusable = true
                isFocusableInTouchMode = true

                setOnClickListener {
                    SoundManager.playClick()
                    HapticManager.vibrateClick(this@LeaderboardActivity)
                    selectGame(game)
                }

                setOnFocusChangeListener { view, hasFocus ->
                    view.animate().cancel()
                    if (hasFocus) {
                        SoundManager.playClick()
                        HapticManager.vibrateClick(this@LeaderboardActivity)
                        if (currentSelectedGame != game.key) {
                            selectGame(game)
                        }
                        view.animate().scaleX(1.12f).scaleY(1.12f).setDuration(150).setInterpolator(rowInterpolator).start()
                        gameTabScroll.post {
                            val targetX = view.left - (gameTabScroll.width - view.width) / 2
                            gameTabScroll.smoothScrollTo(targetX.coerceAtLeast(0), 0)
                        }
                    } else {
                        view.animate().scaleX(1.0f).scaleY(1.0f).setDuration(150).setInterpolator(rowInterpolator).start()
                    }
                }

                setOnHoverListener { v, event ->
                    if (event.action == MotionEvent.ACTION_HOVER_ENTER) {
                        v.requestFocus()
                    }
                    false
                }
            }
            tabsContainer.addView(btn)
        }
    }

    private fun selectGame(game: GameTab) {
        currentSelectedGame = game.key

        for (i in 0 until tabsContainer.childCount) {
            val child = tabsContainer.getChildAt(i) as Button
            val isSelected = games[i].key == game.key
            child.background = ContextCompat.getDrawable(
                this,
                if (isSelected) R.drawable.bg_pill_green else R.drawable.bg_pill_dark
            )
            child.backgroundTintList = null
            child.setTextColor(if (isSelected) COLOR_DARK_TEXT else Color.WHITE)
            child.alpha = if (isSelected) 1.0f else 0.85f
        }

        setupLevelTabs(game)
        if (!game.levels.isNullOrEmpty()) {
            selectLevelTab(0, game.levels[0].second)
        } else {
            currentSelectedLevel = -1
            currentSelectedLevelTabIdx = 0
            refreshCurrentScores()
        }
    }

    private fun setupLevelTabs(game: GameTab) {
        levelTabsContainer.removeAllViews()
        val levels = game.levels
        if (levels.isNullOrEmpty()) {
            levelTabScroll.visibility = View.GONE
            return
        }
        levelTabScroll.visibility = View.VISIBLE
        levelTabScroll.scrollTo(0, 0)
        val m = dpToPx(4)
        val padH = dpToPx(14)
        val padV = dpToPx(8)
        val useEqualWeight = levels.size <= 5

        levels.forEachIndexed { index, (levelName, scoreLevelValue) ->
            val btn = Button(this).apply {
                text = levelName
                maxLines = 1
                layoutParams = if (useEqualWeight) {
                    LinearLayout.LayoutParams(
                        0,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        1f
                    ).apply { setMargins(m, 0, m, 0) }
                } else {
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { setMargins(m, 0, m, 0) }
                }
                if (!useEqualWeight) {
                    minWidth = dpToPx(84)
                    setPadding(padH, padV, padH, padV)
                }

                background = ContextCompat.getDrawable(this@LeaderboardActivity, R.drawable.bg_pill_dark)
                backgroundTintList = null
                setTextColor(Color.LTGRAY)
                isFocusable = true
                isFocusableInTouchMode = true

                setOnClickListener {
                    SoundManager.playClick()
                    HapticManager.vibrateClick(this@LeaderboardActivity)
                    selectLevelTab(index, scoreLevelValue)
                }

                setOnFocusChangeListener { view, hasFocus ->
                    view.animate().cancel()
                    if (hasFocus) {
                        if (currentSelectedLevelTabIdx != index) {
                            SoundManager.playClick()
                            HapticManager.vibrateClick(this@LeaderboardActivity)
                            selectLevelTab(index, scoreLevelValue)
                        }
                        view.animate().scaleX(1.06f).scaleY(1.06f).setDuration(140).setInterpolator(rowInterpolator).start()
                        levelTabScroll.post {
                            val targetX = view.left - (levelTabScroll.width - view.width) / 2
                            levelTabScroll.smoothScrollTo(targetX.coerceAtLeast(0), 0)
                        }
                    } else {
                        view.animate().scaleX(1.0f).scaleY(1.0f).setDuration(140).setInterpolator(rowInterpolator).start()
                    }
                }

                setOnHoverListener { v, event ->
                    if (event.action == MotionEvent.ACTION_HOVER_ENTER) {
                        v.requestFocus()
                    }
                    false
                }
            }
            levelTabsContainer.addView(btn)
        }
    }

    private fun selectLevelTab(tabIndex: Int, scoreLevelValue: Int) {
        currentSelectedLevelTabIdx = tabIndex
        currentSelectedLevel = scoreLevelValue
        for (i in 0 until levelTabsContainer.childCount) {
            val child = levelTabsContainer.getChildAt(i) as Button
            val isSelected = i == tabIndex
            child.background = ContextCompat.getDrawable(
                this,
                if (isSelected) R.drawable.bg_pill_cyan else R.drawable.bg_pill_dark
            )
            child.backgroundTintList = null
            child.setTextColor(if (isSelected) COLOR_DARK_TEXT else Color.WHITE)
        }
        refreshCurrentScores()
    }

    private fun refreshCurrentScores() {
        scoresContainer.removeAllViews()
        val reqGame = currentSelectedGame
        val reqLevel = currentSelectedLevel
        val reqGlobal = isGlobalMode

        if (reqGlobal) {
            val loadingView = TextView(this).apply {
                text = "⚡ Fetching Worldwide Scores..."
                setTextColor(COLOR_CYAN)
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 16f)
                gravity = android.view.Gravity.CENTER
                setPadding(0, dpToPx(36), 0, 0)
            }
            scoresContainer.addView(loadingView)

            LeaderboardManager.getGlobalTopScores(this, reqGame, reqLevel) { globalScores ->
                runOnUiThread {
                    if (!isFinishing && !isDestroyed &&
                        currentSelectedGame == reqGame &&
                        currentSelectedLevel == reqLevel &&
                        isGlobalMode == reqGlobal
                    ) {
                        renderScores(globalScores)
                    }
                }
            }
        } else {
            val topScores = LeaderboardManager.getLocalTopScores(this, reqGame, reqLevel)
            renderScores(topScores)
        }
    }

    private fun renderScores(scores: List<LeaderboardManager.ScoreEntry>) {
        scoresContainer.removeAllViews()
        updatePodium(scores)

        if (scores.isEmpty()) {
            val emptyCard = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = android.view.Gravity.CENTER
                background = ContextCompat.getDrawable(this@LeaderboardActivity, R.drawable.bg_settings_card)
                setPadding(dpToPx(32), dpToPx(36), dpToPx(32), dpToPx(36))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(dpToPx(24), dpToPx(28), dpToPx(24), 0) }
            }
            val icon = ImageView(this).apply {
                setImageResource(R.drawable.ic_trophy)
                alpha = 0.45f
                layoutParams = LinearLayout.LayoutParams(dpToPx(56), dpToPx(56)).apply {
                    bottomMargin = dpToPx(14)
                }
            }
            val emptyView = TextView(this).apply {
                text = if (isGlobalMode) "🌐 No online records found yet. Set a high score!" else getString(R.string.no_records)
                setTextColor(0xFFB0BEC5.toInt())
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 20f)
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                gravity = android.view.Gravity.CENTER
            }
            emptyCard.addView(icon)
            emptyCard.addView(emptyView)
            scoresContainer.addView(emptyCard)
            return
        }

        val inflater = LayoutInflater.from(this)
        scores.forEachIndexed { index, entry ->
            val row = inflater.inflate(R.layout.item_leaderboard_row, scoresContainer, false)
            val medalView = row.findViewById<ImageView>(R.id.score_medal)
            val rankView = row.findViewById<TextView>(R.id.score_rank)

            when (index) {
                0 -> medalView.setImageResource(R.drawable.ic_medal_gold)
                1 -> medalView.setImageResource(R.drawable.ic_medal_silver)
                2 -> medalView.setImageResource(R.drawable.ic_medal_bronze)
                else -> {
                    medalView.visibility = View.GONE
                    rankView.visibility = View.VISIBLE
                    rankView.text = (index + 1).toString()
                    rankView.setTextColor(Color.LTGRAY)
                }
            }

            val prefix = if (entry.isGlobal) "🌐 " else ""
            row.findViewById<TextView>(R.id.score_name).text = "$prefix${entry.profileName}"
            row.findViewById<TextView>(R.id.score_value).text = numberFormat.format(entry.score)
            row.findViewById<View>(R.id.score_avatar).backgroundTintList = TINT_AVATAR_BG

            val iconView = row.findViewById<ImageView>(R.id.score_icon)
            if (entry.avatarId in HERO_AVATARS.indices) {
                iconView.visibility = View.VISIBLE
                iconView.setImageResource(HERO_AVATARS[entry.avatarId])
                iconView.imageTintList = ColorStateList.valueOf(entry.avatarColor)
            } else {
                iconView.visibility = View.GONE
            }

            if (index == 0) {
                row.findViewById<ImageView>(R.id.score_trophy).visibility = View.VISIBLE
            }

            row.alpha = 0f
            row.translationY = 14f
            row.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay((index * 35L).coerceAtMost(240L))
                .setDuration(220)
                .setInterpolator(rowInterpolator)
                .start()

            scoresContainer.addView(row)
        }
    }

    private fun updatePodium(scores: List<LeaderboardManager.ScoreEntry>) {
        val podiumContainer = findViewById<View?>(R.id.podium_container)
        val p1 = findViewById<View>(R.id.podium_1)
        val p2 = findViewById<View>(R.id.podium_2)
        val p3 = findViewById<View>(R.id.podium_3)

        if (scores.isEmpty()) {
            podiumContainer?.visibility = View.GONE
            p1.visibility = View.INVISIBLE
            p2.visibility = View.INVISIBLE
            p3.visibility = View.INVISIBLE
            return
        }
        podiumContainer?.visibility = View.VISIBLE

        p1.visibility = View.INVISIBLE
        p2.visibility = View.INVISIBLE
        p3.visibility = View.INVISIBLE

        if (scores.isNotEmpty()) {
            p1.visibility = View.VISIBLE
            bindPodium(scores[0], R.id.name_1, R.id.avatar_1, R.id.icon_1, R.id.score_1)
            animatePodiumSlot(p1, 0L)
        }
        if (scores.size >= 2) {
            p2.visibility = View.VISIBLE
            bindPodium(scores[1], R.id.name_2, R.id.avatar_2, R.id.icon_2, R.id.score_2)
            animatePodiumSlot(p2, 60L)
        }
        if (scores.size >= 3) {
            p3.visibility = View.VISIBLE
            bindPodium(scores[2], R.id.name_3, R.id.avatar_3, R.id.icon_3, R.id.score_3)
            animatePodiumSlot(p3, 120L)
        }
    }

    private fun animatePodiumSlot(view: View, delayMs: Long) {
        view.animate().cancel()
        view.alpha = 0f
        view.scaleX = 0.9f
        view.scaleY = 0.9f
        view.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setStartDelay(delayMs)
            .setDuration(260)
            .setInterpolator(rowInterpolator)
            .start()
    }

    private fun bindPodium(entry: LeaderboardManager.ScoreEntry, nameId: Int, bgId: Int, iconId: Int, scoreId: Int) {
        val prefix = if (entry.isGlobal) "🌐 " else ""
        findViewById<TextView>(nameId).text = "$prefix${entry.profileName}"
        findViewById<TextView>(scoreId).text = numberFormat.format(entry.score)
        findViewById<View>(bgId).backgroundTintList = TINT_AVATAR_BG
        val iconView = findViewById<ImageView>(iconId)
        if (entry.avatarId in HERO_AVATARS.indices) {
            iconView.visibility = View.VISIBLE
            iconView.setImageResource(HERO_AVATARS[entry.avatarId])
            iconView.imageTintList = ColorStateList.valueOf(entry.avatarColor)
        } else {
            iconView.visibility = View.GONE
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
                v.animate().scaleX(1.06f).scaleY(1.06f).translationZ(6f).setDuration(150).setInterpolator(rowInterpolator).start()
            } else {
                v.animate().scaleX(1.0f).scaleY(1.0f).translationZ(0f).setDuration(150).setInterpolator(rowInterpolator).start()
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
