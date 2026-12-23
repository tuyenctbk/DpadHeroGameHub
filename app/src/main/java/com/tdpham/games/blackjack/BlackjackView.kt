package com.tdpham.games.blackjack

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import com.tdpham.games.R
import com.tdpham.games.common.CelebrationManager
import com.tdpham.games.common.GameView
import com.tdpham.games.common.HapticManager
import com.tdpham.games.common.ScoreManager
import com.tdpham.games.common.SoundManager
import kotlin.math.max
import kotlin.math.min

class BlackjackView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr), GameView {

    override var gameKey: String = "blackjack"
    override var onGameOver: ((Int) -> Unit)? = null

    enum class Suit { SPADES, HEARTS, DIAMONDS, CLUBS }
    enum class Rank(val value: Int, val symbol: String) {
        TWO(2, "2"), THREE(3, "3"), FOUR(4, "4"), FIVE(5, "5"),
        SIX(6, "6"), SEVEN(7, "7"), EIGHT(8, "8"), NINE(9, "9"),
        TEN(10, "10"), JACK(10, "J"), QUEEN(10, "Q"), KING(10, "K"),
        ACE(11, "A")
    }

    data class Card(val suit: Suit, val rank: Rank, var isFaceUp: Boolean = true) {
        val isRed: Boolean get() = suit == Suit.HEARTS || suit == Suit.DIAMONDS
    }

    enum class GameState {
        BETTING,
        DEALING,
        PLAYER_TURN,
        DEALER_TURN,
        ROUND_OVER
    }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val reusableRect = RectF()
    private val shadowRect = RectF()
    private val deck = mutableListOf<Card>()
    private val playerHand = mutableListOf<Card>()
    private val dealerHand = mutableListOf<Card>()

    private val strTableTitle by lazy { context.getString(R.string.blackjack_table_title) }
    private val strTableRules by lazy { context.getString(R.string.blackjack_table_rules) }
    private val strDealer by lazy { context.getString(R.string.blackjack_dealer) }
    private val strNextRound by lazy { context.getString(R.string.blackjack_next_round) }
    private val strPressEnterNext by lazy { context.getString(R.string.press_enter_next_round) }

    private var currentBet = 50
    private var chipBalance = 500
    private var winStreak = 0
    private var highestBalance = 500

    private var gameState = GameState.BETTING
    private var statusMessage = "PLACE YOUR BET TO DEAL"
    private var subStatus = ""

    // Betting controls index: 0: +10, 1: +25, 2: +100, 3: +500, 4: Clear, 5: DEAL
    private var betFocusIndex = 5

    // Player action controls index: 0: HIT, 1: STAND, 2: DOUBLE DOWN
    private var actionFocusIndex = 0

    // Settings
    private var deckCount = 6
    private var lastBuiltDeckCount = -1
    private var standSoft17 = true
    private var tableTheme = 0

    private val celebrationManager = CelebrationManager()
    private var isEndCelebration = false

    private val gameHandler = Handler(Looper.getMainLooper())
    private val dealerStepRunnable = Runnable { stepDealer() }

    private val loopRunnable = object : Runnable {
        override fun run() {
            if (isEndCelebration && celebrationManager.isActive()) {
                celebrationManager.update()
                invalidate()
                gameHandler.postDelayed(this, 33)
            } else {
                isEndCelebration = false
                invalidate()
            }
        }
    }

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        loadSettings()
        syncCoins()
        resetGame()
    }

    private fun loadSettings() {
        val prefs = context.getSharedPreferences("blackjack_settings", Context.MODE_PRIVATE)
        deckCount = prefs.getInt(BlackjackOptionsDialog.KEY_DECKS, 6)
        standSoft17 = prefs.getBoolean(BlackjackOptionsDialog.KEY_STAND_SOFT_17, true)
        tableTheme = prefs.getInt(BlackjackOptionsDialog.KEY_TABLE_THEME, 0)
    }

    private fun getSavedChips(): Int {
        val prefs = context.getSharedPreferences("blackjack_settings", Context.MODE_PRIVATE)
        return prefs.getInt("chip_balance", 1000)
    }

    private fun addChips(amount: Int) {
        val prefs = context.getSharedPreferences("blackjack_settings", Context.MODE_PRIVATE)
        val current = prefs.getInt("chip_balance", 1000)
        val updated = (current + amount).coerceAtLeast(0)
        prefs.edit().putInt("chip_balance", updated).apply()
        chipBalance = updated
    }

    private fun syncCoins() {
        chipBalance = getSavedChips()
        if (chipBalance < 25) {
            addChips(100)
        }
        highestBalance = max(chipBalance, ScoreManager.getHighScore(context, gameKey))
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        gameHandler.removeCallbacksAndMessages(null)
        celebrationManager.clear()
    }

    override fun startGame() {
        requestFocus()
        if (isEndCelebration && celebrationManager.isActive()) {
            gameHandler.removeCallbacks(loopRunnable)
            gameHandler.post(loopRunnable)
        }
        invalidate()
    }

    override fun pause() {
        gameHandler.removeCallbacks(loopRunnable)
        gameHandler.removeCallbacks(dealerStepRunnable)
    }

    override fun resume() {
        requestFocus()
        loadSettings()
        syncCoins()
        if (isEndCelebration && celebrationManager.isActive()) {
            gameHandler.removeCallbacks(loopRunnable)
            gameHandler.post(loopRunnable)
        }
        if (gameState == GameState.DEALER_TURN) {
            gameHandler.removeCallbacks(dealerStepRunnable)
            gameHandler.postDelayed(dealerStepRunnable, 500)
        }
        invalidate()
    }

    override fun toggleSound(): Boolean = SoundManager.toggleSound()

    override fun resetGame() {
        gameHandler.removeCallbacks(dealerStepRunnable)
        gameHandler.removeCallbacks(loopRunnable)
        loadSettings()
        syncCoins()
        if (deck.size < 15 || lastBuiltDeckCount != deckCount) {
            buildShoe()
        }
        playerHand.clear()
        dealerHand.clear()
        gameState = GameState.BETTING
        currentBet = min(50, chipBalance)
        if (currentBet <= 0 && chipBalance > 0) currentBet = min(10, chipBalance)
        statusMessage = "PLACE YOUR BET TO DEAL"
        subStatus = "Use D-Pad to select chips, press DEAL"
        isEndCelebration = false
        celebrationManager.clear()
        invalidate()
    }

    private fun buildShoe() {
        deck.clear()
        lastBuiltDeckCount = deckCount
        val safeDecks = deckCount.coerceIn(1, 8)
        for (d in 0 until safeDecks) {
            for (s in Suit.entries) {
                for (r in Rank.entries) {
                    deck.add(Card(s, r))
                }
            }
        }
        deck.shuffle()
    }

    private fun drawCard(faceUp: Boolean = true): Card {
        if (deck.size < 15) {
            buildShoe()
        }
        val card = deck.removeAt(deck.size - 1)
        card.isFaceUp = faceUp
        return card
    }

    private fun calculateHandValue(hand: List<Card>): Int {
        var sum = 0
        var aces = 0
        for (c in hand) {
            if (!c.isFaceUp) continue
            if (c.rank == Rank.ACE) {
                aces++
                sum += 11
            } else {
                sum += c.rank.value
            }
        }
        while (sum > 21 && aces > 0) {
            sum -= 10
            aces--
        }
        return sum
    }

    private fun isSoft17(hand: List<Card>): Boolean {
        var sum = 0
        var aces = 0
        for (c in hand) {
            if (!c.isFaceUp) continue
            if (c.rank == Rank.ACE) {
                aces++
                sum += 11
            } else {
                sum += c.rank.value
            }
        }
        while (sum > 21 && aces > 0) {
            sum -= 10
            aces--
        }
        return sum == 17 && aces > 0
    }

    private fun startDeal() {
        if (currentBet <= 0 || currentBet > chipBalance) {
            SoundManager.playError()
            return
        }

        // Deduct bet from balance
        addChips(-currentBet)

        playerHand.clear()
        dealerHand.clear()
        gameState = GameState.DEALING
        isEndCelebration = false

        SoundManager.playClick()
        HapticManager.vibrateClick(context)

        // Deal 2 cards to player, 2 to dealer (1 face down)
        playerHand.add(drawCard(true))
        dealerHand.add(drawCard(true))
        playerHand.add(drawCard(true))
        dealerHand.add(drawCard(false)) // Hole card

        val playerVal = calculateHandValue(playerHand)
        val isPlayerBlackjack = (playerHand.size == 2 && playerVal == 21)

        if (isPlayerBlackjack) {
            // Reveal dealer hole card
            dealerHand[1].isFaceUp = true
            val dealerVal = calculateHandValue(dealerHand)
            val isDealerBlackjack = (dealerHand.size == 2 && dealerVal == 21)

            if (isDealerBlackjack) {
                // Push — return player's bet
                endRound("PUSH! Both have Blackjack 🤝", currentBet, isPush = true)
            } else {
                // 3:2 payout!
                val winnings = (currentBet * 2.5f).toInt()
                endRound("NATURAL BLACKJACK! 👑 (Pays 3:2)", winnings, isBlackjack = true)
            }
        } else {
            gameState = GameState.PLAYER_TURN
            actionFocusIndex = 0
            statusMessage = "YOUR TURN: HIT OR STAND?"
            subStatus = "Hand Total: $playerVal"
        }
        invalidate()
    }

    private fun hitPlayer() {
        if (gameState != GameState.PLAYER_TURN) return
        val card = drawCard(true)
        playerHand.add(card)
        SoundManager.playClick()
        HapticManager.vibrateClick(context)

        val total = calculateHandValue(playerHand)
        if (actionFocusIndex > 1) actionFocusIndex = 0
        if (total > 21) {
            // Bust
            dealerHand[1].isFaceUp = true
            endRound("BUST! Over 21 (${total}) 💥", 0, isBust = true)
        } else if (total == 21) {
            // Auto-stand on 21
            standPlayer()
        } else {
            subStatus = "Hand Total: $total"
        }
        invalidate()
    }

    private fun standPlayer() {
        if (gameState != GameState.PLAYER_TURN) return
        gameState = GameState.DEALER_TURN
        dealerHand[1].isFaceUp = true
        statusMessage = "DEALER TURN..."
        subStatus = "Dealer Hand: ${calculateHandValue(dealerHand)}"
        SoundManager.playClick()
        HapticManager.vibrateClick(context)

        gameHandler.postDelayed(dealerStepRunnable, 600)
        invalidate()
    }

    private fun doubleDownPlayer() {
        if (gameState != GameState.PLAYER_TURN || playerHand.size != 2) return
        if (chipBalance < currentBet) {
            SoundManager.playError()
            subStatus = "Not enough coins to Double Down!"
            invalidate()
            return
        }

        // Deduct extra bet
        addChips(-currentBet)
        currentBet *= 2

        // Player gets exactly 1 card then auto-stands
        val card = drawCard(true)
        playerHand.add(card)
        SoundManager.playClick()
        HapticManager.vibrateClick(context)

        val total = calculateHandValue(playerHand)
        if (actionFocusIndex > 1) actionFocusIndex = 0
        if (total > 21) {
            dealerHand[1].isFaceUp = true
            endRound("BUST ON DOUBLE! (${total}) 💥", 0, isBust = true)
        } else {
            standPlayer()
        }
    }

    private fun stepDealer() {
        if (gameState != GameState.DEALER_TURN) return
        val dealerVal = calculateHandValue(dealerHand)

        val mustHit = if (standSoft17) {
            dealerVal < 17
        } else {
            dealerVal < 17 || isSoft17(dealerHand)
        }

        if (mustHit) {
            dealerHand.add(drawCard(true))
            SoundManager.playClick()
            HapticManager.vibrateClick(context)
            subStatus = "Dealer draws... (${calculateHandValue(dealerHand)})"
            invalidate()
            gameHandler.postDelayed(dealerStepRunnable, 700)
        } else {
            // Dealer stops, resolve winner
            val finalDealer = calculateHandValue(dealerHand)
            val finalPlayer = calculateHandValue(playerHand)

            when {
                finalDealer > 21 -> {
                    val winAmount = currentBet * 2
                    endRound("DEALER BUSTS (${finalDealer})! YOU WIN! 🎉", winAmount)
                }
                finalPlayer > finalDealer -> {
                    val winAmount = currentBet * 2
                    endRound("YOU WIN! ($finalPlayer vs $finalDealer) 🏆", winAmount)
                }
                finalDealer > finalPlayer -> {
                    endRound("DEALER WINS ($finalDealer vs $finalPlayer) 💀", 0)
                }
                else -> {
                    endRound("PUSH! ($finalPlayer vs $finalDealer) 🤝", currentBet, isPush = true)
                }
            }
        }
    }

    private fun endRound(msg: String, payout: Int, isBlackjack: Boolean = false, isBust: Boolean = false, isPush: Boolean = false) {
        gameState = GameState.ROUND_OVER
        statusMessage = msg

        if (payout > 0) {
            addChips(payout)
        }

        if (isBlackjack || (payout > currentBet && !isPush)) {
            winStreak++
            SoundManager.playSuccess()
            HapticManager.vibrateSuccess(context)
            if (isBlackjack || winStreak >= 3) {
                isEndCelebration = true
                val w = width.toFloat()
                val h = height.toFloat()
                celebrationManager.startOutcome(w, h, isWin = true, isNewHigh = chipBalance > highestBalance, score = chipBalance, highScore = highestBalance)
                gameHandler.removeCallbacks(loopRunnable)
                gameHandler.post(loopRunnable)
            }
        } else if (isPush) {
            SoundManager.playClick()
        } else {
            winStreak = 0
            SoundManager.playError()
            HapticManager.vibrateExplosion(context)
        }

        // Update high score
        if (chipBalance > highestBalance) {
            highestBalance = chipBalance
            ScoreManager.updateHighScore(context, gameKey, highestBalance)
        }

        subStatus = strPressEnterNext
        onGameOver?.invoke(chipBalance)
        invalidate()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val isInitialPress = event == null || event.repeatCount == 0
        when (gameState) {
            GameState.BETTING -> {
                when (keyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_A -> {
                        if (betFocusIndex > 0) {
                            betFocusIndex--
                            SoundManager.playClick()
                            HapticManager.vibrateClick(context)
                            invalidate()
                        }
                        return true
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_D -> {
                        if (betFocusIndex < 5) {
                            betFocusIndex++
                            SoundManager.playClick()
                            HapticManager.vibrateClick(context)
                            invalidate()
                        }
                        return true
                    }
                    KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_W -> {
                        // Rapid bet increase
                        adjustBet(50)
                        return true
                    }
                    KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_S -> {
                        // Rapid bet decrease
                        adjustBet(-50)
                        return true
                    }
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_BUTTON_A -> {
                        if (isInitialPress) triggerBetAction()
                        return true
                    }
                }
            }
            GameState.PLAYER_TURN -> {
                when (keyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_A -> {
                        if (actionFocusIndex > 0) {
                            actionFocusIndex--
                            SoundManager.playClick()
                            HapticManager.vibrateClick(context)
                            invalidate()
                        }
                        return true
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_D -> {
                        val maxAction = if (playerHand.size == 2 && chipBalance >= currentBet) 2 else 1
                        if (actionFocusIndex < maxAction) {
                            actionFocusIndex++
                            SoundManager.playClick()
                            HapticManager.vibrateClick(context)
                            invalidate()
                        }
                        return true
                    }
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_BUTTON_A -> {
                        if (isInitialPress) {
                            when (actionFocusIndex) {
                                0 -> hitPlayer()
                                1 -> standPlayer()
                                2 -> doubleDownPlayer()
                            }
                        }
                        return true
                    }
                }
            }
            GameState.ROUND_OVER -> {
                if (isInitialPress && (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER || keyCode == KeyEvent.KEYCODE_SPACE || keyCode == KeyEvent.KEYCODE_BUTTON_A)) {
                    resetGame()
                    return true
                }
            }
            else -> {}
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_DOWN) {
            performClick()
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return true
            val bottomY = h * 0.855f
            val btnH = (h * 0.072f).coerceIn(52f, 76f)
            when (gameState) {
                GameState.ROUND_OVER -> {
                    resetGame()
                    return true
                }
                GameState.BETTING -> {
                    val btnW = w * 0.135f
                    val spacing = w * 0.015f
                    val totalW = 6 * btnW + 5 * spacing
                    val startX = (w - totalW) / 2f
                    if (event.y in (bottomY - 12f)..(bottomY + btnH + 12f)) {
                        for (i in 0 until 6) {
                            val bx = startX + i * (btnW + spacing)
                            if (event.x in bx..(bx + btnW)) {
                                betFocusIndex = i
                                triggerBetAction()
                                invalidate()
                                return true
                            }
                        }
                    }
                }
                GameState.PLAYER_TURN -> {
                    val canDouble = (playerHand.size == 2 && chipBalance >= currentBet)
                    val count = if (canDouble) 3 else 2
                    val btnW = w * 0.23f
                    val spacing = w * 0.035f
                    val totalW = count * btnW + (count - 1) * spacing
                    val startX = (w - totalW) / 2f
                    if (event.y in (bottomY - 12f)..(bottomY + btnH + 12f)) {
                        for (i in 0 until count) {
                            val bx = startX + i * (btnW + spacing)
                            if (event.x in bx..(bx + btnW)) {
                                actionFocusIndex = i
                                when (i) {
                                    0 -> hitPlayer()
                                    1 -> standPlayer()
                                    2 -> doubleDownPlayer()
                                }
                                return true
                            }
                        }
                    }
                }
                else -> {}
            }
            return true
        }
        return super.onTouchEvent(event)
    }

    private fun adjustBet(delta: Int) {
        val safeBalance = chipBalance.coerceAtLeast(0)
        val minBet = min(10, safeBalance)
        val newBet = (currentBet + delta).coerceIn(minBet, safeBalance)
        if (newBet != currentBet) {
            currentBet = newBet
            SoundManager.playClick()
            HapticManager.vibrateClick(context)
            invalidate()
        }
    }

    private fun triggerBetAction() {
        when (betFocusIndex) {
            0 -> adjustBet(10)
            1 -> adjustBet(25)
            2 -> adjustBet(100)
            3 -> adjustBet(500)
            4 -> {
                currentBet = min(10, chipBalance)
                SoundManager.playClick()
                invalidate()
            }
            5 -> startDeal()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0 || h <= 0) return

        // 1. Casino Felt Background
        val feltColor = when (tableTheme) {
            1 -> COLOR_FELT_SAPPHIRE
            2 -> COLOR_FELT_CRIMSON
            3 -> COLOR_FELT_GOLD
            else -> COLOR_FELT_EMERALD
        }

        paint.style = Paint.Style.FILL
        paint.color = feltColor
        canvas.drawRect(0f, 0f, w, h, paint)

        // Casino Table Felt Frame (cleanly inset below top HUD and above bottom buttons)
        paint.color = COLOR_GOLD
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 5f
        reusableRect.set(w * 0.035f, h * 0.13f, w * 0.965f, h * 0.815f)
        canvas.drawRoundRect(reusableRect, 36f, 36f, paint)
        paint.color = Color.argb(65, 255, 215, 0)
        paint.strokeWidth = 2f
        reusableRect.set(w * 0.043f, h * 0.142f, w * 0.957f, h * 0.803f)
        canvas.drawRoundRect(reusableRect, 28f, 28f, paint)

        paint.style = Paint.Style.FILL

        // 2. Top Header Bar (Balance, Streak, High Bankroll)
        drawCasinoHeader(canvas, w, h)

        // 3. Dealer Area
        drawDealerArea(canvas, w, h)

        // 4. Player Area
        drawPlayerArea(canvas, w, h)

        // 5. Center Status Banner
        drawCenterStatus(canvas, w, h)

        // 6. Action Control Bar (Betting or Hit/Stand)
        drawBottomActionControls(canvas, w, h)

        // 7. Confetti
        if (isEndCelebration) {
            celebrationManager.draw(canvas)
        }
    }

    private fun drawCasinoHeader(canvas: Canvas, w: Float, h: Float) {
        val scale = (h / 720f).coerceIn(0.85f, 1.65f)
        val hudTop = max(46f, h * 0.052f)
        val hudSub = hudTop + 26f * scale
        val leftX = max(44f, w * 0.045f)
        val rightX = min(w - 44f, w * 0.955f)

        paint.textAlign = Paint.Align.LEFT
        paint.textSize = 21f * scale
        paint.isFakeBoldText = true

        // Balance & Chips
        paint.color = COLOR_GOLD
        canvas.drawText(context.getString(R.string.blackjack_chips_format, chipBalance), leftX, hudTop, paint)

        paint.textSize = 15f * scale
        paint.color = COLOR_CYAN
        canvas.drawText(context.getString(R.string.blackjack_streak_format, winStreak), leftX, hudSub, paint)

        // Title Center
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 23f * scale
        paint.color = Color.WHITE
        canvas.drawText(strTableTitle, w * 0.5f, hudTop, paint)

        paint.textSize = 14f * scale
        paint.color = COLOR_RULE_SUB
        canvas.drawText(strTableRules, w * 0.5f, hudSub, paint)

        // High Score Right
        paint.textAlign = Paint.Align.RIGHT
        paint.textSize = 20f * scale
        paint.color = COLOR_GOLD
        canvas.drawText(context.getString(R.string.blackjack_best_format, highestBalance), rightX, hudTop, paint)

        paint.textSize = 14f * scale
        paint.color = Color.WHITE
        canvas.drawText(context.getString(R.string.blackjack_shoe_format, deck.size), rightX, hudSub, paint)
    }

    private fun drawDealerArea(canvas: Canvas, w: Float, h: Float) {
        val scale = (h / 720f).coerceIn(0.85f, 1.65f)
        val areaY = h * 0.185f
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 19f * scale
        paint.color = Color.WHITE
        paint.isFakeBoldText = true

        val dealerTotal = calculateHandValue(dealerHand)
        val dealerLabel = if (dealerHand.any { !it.isFaceUp }) {
            strDealer
        } else {
            context.getString(R.string.blackjack_dealer_total, dealerTotal)
        }
        canvas.drawText(dealerLabel, w * 0.5f, areaY, paint)

        // Draw Dealer Cards
        drawCardRow(canvas, dealerHand, w * 0.5f, areaY + 14f * scale, w, h)
    }

    private fun drawPlayerArea(canvas: Canvas, w: Float, h: Float) {
        val scale = (h / 720f).coerceIn(0.85f, 1.65f)
        val areaY = h * 0.455f
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 19f * scale
        paint.color = COLOR_CYAN
        paint.isFakeBoldText = true

        val playerTotal = calculateHandValue(playerHand)
        val playerLabel = if (playerHand.isEmpty()) "YOUR HAND" else "YOUR HAND: $playerTotal (BET: $$currentBet)"
        canvas.drawText(playerLabel, w * 0.5f, areaY, paint)

        // Draw Player Cards
        drawCardRow(canvas, playerHand, w * 0.5f, areaY + 14f * scale, w, h)
    }

    private fun drawCardRow(canvas: Canvas, hand: List<Card>, centerX: Float, topY: Float, w: Float, h: Float) {
        if (hand.isEmpty()) return
        val cardW = min(w * 0.088f, h * 0.142f).coerceIn(92f, 154f)
        val cardH = cardW * 1.40f
        val spacing = cardW * 0.46f
        val totalRowW = cardW + (hand.size - 1) * spacing
        var startX = centerX - totalRowW / 2f

        for (card in hand) {
            drawSingleCard(canvas, card, startX, topY, cardW, cardH)
            startX += spacing
        }
    }

    private fun drawSingleCard(canvas: Canvas, card: Card, x: Float, y: Float, cardW: Float, cardH: Float) {
        reusableRect.set(x, y, x + cardW, y + cardH)

        // Card Drop Shadow
        paint.color = COLOR_CARD_SHADOW
        shadowRect.set(x + 4f, y + 4f, x + cardW + 4f, y + cardH + 4f)
        canvas.drawRoundRect(shadowRect, 10f, 10f, paint)

        if (!card.isFaceUp) {
            // Face-down card back
            paint.color = COLOR_CARD_BACK
            canvas.drawRoundRect(reusableRect, 10f, 10f, paint)

            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 3f
            paint.color = Color.WHITE
            shadowRect.set(x + 5f, y + 5f, x + cardW - 5f, y + cardH - 5f)
            canvas.drawRoundRect(shadowRect, 6f, 6f, paint)
            paint.style = Paint.Style.FILL

            // Diamond pattern center
            paint.color = COLOR_CARD_BACK_ACCENT
            canvas.drawCircle(x + cardW / 2f, y + cardH / 2f, cardW * 0.22f, paint)
            return
        }

        // Face-up card
        paint.color = Color.WHITE
        canvas.drawRoundRect(reusableRect, 10f, 10f, paint)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.5f
        paint.color = COLOR_CARD_BORDER
        canvas.drawRoundRect(reusableRect, 10f, 10f, paint)
        paint.style = Paint.Style.FILL

        val suitColor = if (card.isRed) COLOR_SUIT_RED else COLOR_SUIT_BLACK
        val suitSymbol = when (card.suit) {
            Suit.SPADES -> "♠"
            Suit.HEARTS -> "♥"
            Suit.DIAMONDS -> "♦"
            Suit.CLUBS -> "♣"
        }

        // Top-left Rank & Suit
        paint.color = suitColor
        paint.textAlign = Paint.Align.LEFT
        paint.textSize = cardW * 0.28f
        paint.isFakeBoldText = true
        canvas.drawText(card.rank.symbol, x + 6f, y + cardW * 0.28f + 2f, paint)

        paint.textSize = cardW * 0.22f
        canvas.drawText(suitSymbol, x + 6f, y + cardW * 0.54f, paint)

        // Center Large Suit
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = cardW * 0.46f
        canvas.drawText(suitSymbol, x + cardW / 2f, y + cardH / 2f + cardW * 0.16f, paint)
    }

    private fun drawCenterStatus(canvas: Canvas, w: Float, h: Float) {
        val scale = (h / 720f).coerceIn(0.85f, 1.65f)
        val bannerY = h * 0.74f
        paint.textAlign = Paint.Align.CENTER
        paint.isFakeBoldText = true

        paint.textSize = 23f * scale
        paint.color = when {
            statusMessage.contains("WIN") || statusMessage.contains("BLACKJACK") -> COLOR_WIN_GREEN
            statusMessage.contains("BUST") || statusMessage.contains("DEALER WINS") -> COLOR_LOSS_RED
            statusMessage.contains("PUSH") -> COLOR_GOLD
            else -> Color.WHITE
        }
        canvas.drawText(statusMessage, w * 0.5f, bannerY, paint)

        if (subStatus.isNotEmpty()) {
            paint.textSize = 16f * scale
            paint.color = COLOR_SUB_TEXT
            canvas.drawText(subStatus, w * 0.5f, bannerY + 26f * scale, paint)
        }
    }

    private fun drawBottomActionControls(canvas: Canvas, w: Float, h: Float) {
        val scale = (h / 720f).coerceIn(0.85f, 1.65f)
        val bottomY = h * 0.855f
        val btnH = (h * 0.072f).coerceIn(52f, 76f)

        if (gameState == GameState.BETTING) {
            val btnW = w * 0.135f
            val spacing = w * 0.015f
            val totalW = 6 * btnW + 5 * spacing
            var startX = (w - totalW) / 2f

            for (i in 0 until 6) {
                val isFocused = (i == betFocusIndex)
                reusableRect.set(startX, bottomY, startX + btnW, bottomY + btnH)

                paint.color = when {
                    i == 5 -> COLOR_BTN_DEAL
                    i == 4 -> COLOR_BTN_CLEAR
                    else -> COLOR_BTN_CHIP
                }
                canvas.drawRoundRect(reusableRect, 16f, 16f, paint)

                if (isFocused) {
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 5f
                    paint.color = COLOR_GOLD
                    canvas.drawRoundRect(reusableRect, 16f, 16f, paint)
                    paint.style = Paint.Style.FILL
                }

                val label = if (i < BET_CHIP_LABELS.size) BET_CHIP_LABELS[i] else "DEAL ($$currentBet)"
                paint.textAlign = Paint.Align.CENTER
                paint.textSize = (if (i == 5) 17f else 16f) * scale
                paint.color = Color.WHITE
                paint.isFakeBoldText = true
                val fm = paint.fontMetrics
                val textY = bottomY + btnH / 2f - (fm.ascent + fm.descent) / 2f
                canvas.drawText(label, startX + btnW / 2f, textY, paint)

                startX += btnW + spacing
            }
        } else if (gameState == GameState.PLAYER_TURN) {
            val canDouble = (playerHand.size == 2 && chipBalance >= currentBet)
            val count = if (canDouble) 3 else 2

            val btnW = w * 0.23f
            val spacing = w * 0.035f
            val totalW = count * btnW + (count - 1) * spacing
            var startX = (w - totalW) / 2f

            for (i in 0 until count) {
                val isFocused = (i == actionFocusIndex)
                reusableRect.set(startX, bottomY, startX + btnW, bottomY + btnH)

                paint.color = when (i) {
                    0 -> COLOR_BTN_HIT
                    1 -> COLOR_BTN_STAND
                    else -> COLOR_BTN_DOUBLE
                }
                canvas.drawRoundRect(reusableRect, 18f, 18f, paint)

                if (isFocused) {
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 5f
                    paint.color = COLOR_GOLD
                    canvas.drawRoundRect(reusableRect, 18f, 18f, paint)
                    paint.style = Paint.Style.FILL
                }

                paint.textAlign = Paint.Align.CENTER
                paint.textSize = 19f * scale
                paint.color = Color.WHITE
                paint.isFakeBoldText = true
                val fm = paint.fontMetrics
                val textY = bottomY + btnH / 2f - (fm.ascent + fm.descent) / 2f
                canvas.drawText(ACTION_LABELS[i], startX + btnW / 2f, textY, paint)

                startX += btnW + spacing
            }
        } else if (gameState == GameState.ROUND_OVER) {
            val btnW = (320f * scale).coerceAtMost(w * 0.5f)
            val btnL = (w - btnW) / 2f
            reusableRect.set(btnL, bottomY, btnL + btnW, bottomY + btnH)

            paint.color = COLOR_WIN_GREEN
            canvas.drawRoundRect(reusableRect, 28f, 28f, paint)

            paint.color = Color.BLACK
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = 20f * scale
            paint.isFakeBoldText = true
            val fm = paint.fontMetrics
            val textY = bottomY + btnH / 2f - (fm.ascent + fm.descent) / 2f
            canvas.drawText(strNextRound, w / 2f, textY, paint)
        }
    }

    companion object {
        private val BET_CHIP_LABELS = arrayOf("+$10", "+$25", "+$100", "+$500", "CLEAR")
        private val ACTION_LABELS = arrayOf("HIT 🃏", "STAND ✋", "DOUBLE 2X 💰")

        private val COLOR_FELT_SAPPHIRE = Color.parseColor("#0D254C")
        private val COLOR_FELT_CRIMSON = Color.parseColor("#4A0E17")
        private val COLOR_FELT_GOLD = Color.parseColor("#2B210B")
        private val COLOR_FELT_EMERALD = Color.parseColor("#0E472A")
        private val COLOR_GOLD = Color.parseColor("#FFD700")
        private val COLOR_CYAN = Color.parseColor("#00E5FF")
        private val COLOR_RULE_SUB = Color.parseColor("#B0BEC5")
        private val COLOR_CARD_SHADOW = Color.parseColor("#55000000")
        private val COLOR_CARD_BACK = Color.parseColor("#B71C1C")
        private val COLOR_CARD_BACK_ACCENT = Color.parseColor("#D32F2F")
        private val COLOR_CARD_BORDER = Color.parseColor("#CFD8DC")
        private val COLOR_SUIT_RED = Color.parseColor("#D50000")
        private val COLOR_SUIT_BLACK = Color.parseColor("#212121")
        private val COLOR_WIN_GREEN = Color.parseColor("#00E676")
        private val COLOR_LOSS_RED = Color.parseColor("#FF5252")
        private val COLOR_SUB_TEXT = Color.parseColor("#E0E0E0")
        private val COLOR_BTN_DEAL = Color.parseColor("#00C853")
        private val COLOR_BTN_CLEAR = Color.parseColor("#D32F2F")
        private val COLOR_BTN_CHIP = Color.parseColor("#1E293B")
        private val COLOR_BTN_HIT = Color.parseColor("#0288D1")
        private val COLOR_BTN_STAND = Color.parseColor("#E65100")
        private val COLOR_BTN_DOUBLE = Color.parseColor("#7B1FA2")
    }
}
