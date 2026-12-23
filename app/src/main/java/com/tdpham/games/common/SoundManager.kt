package com.tdpham.games.common

import android.content.Context
import android.content.SharedPreferences
import android.media.AudioManager
import android.media.ToneGenerator
import android.view.InputDevice
import com.tdpham.games.R
import java.util.concurrent.Executors

object SoundManager {
    private var toneGenerator: ToneGenerator? = null
    @Volatile
    private var isSoundEnabled = true
    @Volatile
    private var isMusicEnabled = true
    @Volatile
    private var soundEffectsVolume = 100
    @Volatile
    private var musicVolume = 80
    @Volatile
    private var prefs: SharedPreferences? = null
    private const val PREFS_NAME = "game_settings"
    private const val KEY_SOUND_ENABLED = "sound_enabled"
    private const val KEY_SOUND_VOLUME = "sound_volume"
    private const val KEY_MUSIC_ENABLED = "music_enabled"
    private const val KEY_MUSIC_VOLUME = "music_volume"

    private val soundExecutor = Executors.newSingleThreadExecutor()

    private val musicLock = Any()
    @Volatile
    private var isMusicPlaying = false
    private var musicThread: Thread? = null

    private val INTRO_TONES = intArrayOf(
        ToneGenerator.TONE_DTMF_0,
        ToneGenerator.TONE_DTMF_3,
        ToneGenerator.TONE_DTMF_7,
        ToneGenerator.TONE_DTMF_A,
        ToneGenerator.TONE_PROP_PROMPT
    )
    private val TRIVIA_WIN_TONES = intArrayOf(
        ToneGenerator.TONE_DTMF_1,
        ToneGenerator.TONE_DTMF_4,
        ToneGenerator.TONE_DTMF_7,
        ToneGenerator.TONE_DTMF_C,
        ToneGenerator.TONE_PROP_PROMPT
    )
    private val CONNECT4_WIN_TONES = intArrayOf(
        ToneGenerator.TONE_DTMF_3,
        ToneGenerator.TONE_DTMF_5,
        ToneGenerator.TONE_DTMF_7,
        ToneGenerator.TONE_DTMF_9
    )
    private val POWERUP_TONES = intArrayOf(
        ToneGenerator.TONE_DTMF_1,
        ToneGenerator.TONE_DTMF_4,
        ToneGenerator.TONE_DTMF_7,
        ToneGenerator.TONE_DTMF_A
    )
    private val LEVELUP_TONES = intArrayOf(
        ToneGenerator.TONE_DTMF_4,
        ToneGenerator.TONE_DTMF_6,
        ToneGenerator.TONE_DTMF_8,
        ToneGenerator.TONE_PROP_PROMPT
    )
    private val AMBIENT_MELODY = intArrayOf(
        ToneGenerator.TONE_DTMF_1, ToneGenerator.TONE_DTMF_3,
        ToneGenerator.TONE_DTMF_5, ToneGenerator.TONE_DTMF_7,
        ToneGenerator.TONE_DTMF_8, ToneGenerator.TONE_DTMF_5
    )

    @Volatile
    private var isInitialized = false

    fun init(context: Context) {
        if (isInitialized) return
        isInitialized = true
        val applicationContext = context.applicationContext ?: context
        soundExecutor.execute {
            try {
                val sp = applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                prefs = sp
                isSoundEnabled = sp.getBoolean(KEY_SOUND_ENABLED, true)
                isMusicEnabled = sp.getBoolean(KEY_MUSIC_ENABLED, true)
                soundEffectsVolume = sp.getInt(KEY_SOUND_VOLUME, 100).coerceIn(0, 100)
                musicVolume = sp.getInt(KEY_MUSIC_VOLUME, 80).coerceIn(0, 100)
                activePreset = SettingsManager.getSoundProfilePreset(applicationContext)
                ensureToneGenerator()
            } catch (e: Throwable) {
                isInitialized = false
                android.util.Log.e("SoundManager", "Failed to initialize SoundManager: ${e.message}", e)
            }
        }
    }

    // --- GAMEPAD & CONTROLLER DETECTION ---
    fun isGamepadConnected(context: Context? = null): Boolean {
        val deviceIds = InputDevice.getDeviceIds()
        for (id in deviceIds) {
            val device = InputDevice.getDevice(id) ?: continue
            val sources = device.sources
            val isGamepad = (sources and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
            val isJoystick = (sources and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
            val isDpad = (sources and InputDevice.SOURCE_DPAD) == InputDevice.SOURCE_DPAD
            if (!device.isVirtual && (isGamepad || isJoystick || isDpad)) {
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
            val sources = device.sources
            val isGamepad = (sources and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
            val isJoystick = (sources and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
            val isDpad = (sources and InputDevice.SOURCE_DPAD) == InputDevice.SOURCE_DPAD
            if (!device.isVirtual && (isGamepad || isJoystick || isDpad)) {
                list.add(device)
            }
        }
        return list
    }

    fun getGamepadStatusSummary(context: Context): String {
        val gamepads = getConnectedGamepads()
        return if (gamepads.isEmpty()) {
            context.getString(R.string.no_external_gamepad)
        } else {
            val names = gamepads.joinToString(", ") { it.name ?: "Gamepad" }
            context.getString(R.string.gamepad_connected_format, names)
        }
    }

    // --- SOUND EFFECTS (SFX) MANAGEMENT ---
    fun setSoundEnabled(enabled: Boolean) {
        isSoundEnabled = enabled
        prefs?.edit()?.putBoolean(KEY_SOUND_ENABLED, enabled)?.apply()
    }

    fun isSoundEnabled(): Boolean = isSoundEnabled

    fun setSoundEffectsVolume(volume: Int) {
        soundEffectsVolume = volume.coerceIn(0, 100)
        prefs?.edit()?.putInt(KEY_SOUND_VOLUME, soundEffectsVolume)?.apply()
        recreateToneGenerator()
    }

    fun getSoundEffectsVolume(): Int = soundEffectsVolume

    // Alias for backward compatibility
    fun setVolume(volume: Int) = setSoundEffectsVolume(volume)
    fun getVolume(): Int = soundEffectsVolume

    // --- BACKGROUND MUSIC MANAGEMENT ---
    fun setMusicEnabled(enabled: Boolean) {
        isMusicEnabled = enabled
        prefs?.edit()?.putBoolean(KEY_MUSIC_ENABLED, enabled)?.apply()
        if (!enabled) {
            stopAmbientMusic()
        }
    }

    fun isMusicEnabled(): Boolean = isMusicEnabled

    fun setMusicVolume(volume: Int) {
        musicVolume = volume.coerceIn(0, 100)
        prefs?.edit()?.putInt(KEY_MUSIC_VOLUME, musicVolume)?.apply()
    }

    fun getMusicVolume(): Int = musicVolume

    fun toggleSound(): Boolean {
        isSoundEnabled = !isSoundEnabled
        prefs?.edit()?.putBoolean(KEY_SOUND_ENABLED, isSoundEnabled)?.apply()
        if (isSoundEnabled) {
            playTone(ToneGenerator.TONE_PROP_BEEP)
        }
        return isSoundEnabled
    }

    fun toggleMusic(): Boolean {
        isMusicEnabled = !isMusicEnabled
        prefs?.edit()?.putBoolean(KEY_MUSIC_ENABLED, isMusicEnabled)?.apply()
        if (!isMusicEnabled) {
            stopAmbientMusic()
        }
        return isMusicEnabled
    }

    // --- AUDIO GENERATION ---
    private fun ensureToneGenerator(): ToneGenerator? {
        if (toneGenerator == null && soundEffectsVolume > 0) {
            try {
                toneGenerator = ToneGenerator(AudioManager.STREAM_MUSIC, soundEffectsVolume)
            } catch (e: Throwable) {
                android.util.Log.e("SoundManager", "Failed to initialize ToneGenerator: ${e.message}", e)
            }
        }
        return toneGenerator
    }

    private fun recreateToneGenerator() {
        soundExecutor.execute {
            try {
                toneGenerator?.release()
                toneGenerator = null
                if (soundEffectsVolume > 0) {
                    toneGenerator = ToneGenerator(AudioManager.STREAM_MUSIC, soundEffectsVolume)
                }
            } catch (e: Throwable) {
                android.util.Log.e("SoundManager", "Failed to recreate ToneGenerator: ${e.message}", e)
            }
        }
    }

    private fun playToneDirect(toneType: Int, durationMs: Int) {
        try {
            ensureToneGenerator()?.startTone(toneType, durationMs)
        } catch (_: Throwable) {}
    }

    fun playTone(toneType: Int, durationMs: Int = 100) {
        if (!isSoundEnabled || soundEffectsVolume <= 0) return
        val queuedAt = System.currentTimeMillis()
        soundExecutor.execute {
            // Drop stale short SFX if rapid D-pad navigation backed up the queue
            if (!isSoundEnabled || soundEffectsVolume <= 0 || System.currentTimeMillis() - queuedAt > 250L) return@execute
            playToneDirect(toneType, durationMs)
        }
    }

    private fun playTwoTone(
        tone1: Int,
        dur1: Int,
        delayMs: Long,
        tone2: Int,
        dur2: Int,
        maxAgeMs: Long = 250L
    ) {
        if (!isSoundEnabled || soundEffectsVolume <= 0) return
        val queuedAt = System.currentTimeMillis()
        soundExecutor.execute {
            if (!isSoundEnabled || soundEffectsVolume <= 0 || System.currentTimeMillis() - queuedAt > maxAgeMs) return@execute
            try {
                playToneDirect(tone1, dur1)
                Thread.sleep(delayMs)
                if (!isSoundEnabled || soundEffectsVolume <= 0) return@execute
                playToneDirect(tone2, dur2)
            } catch (_: Throwable) {}
        }
    }

    private fun playThreeTone(
        tone1: Int,
        dur1: Int,
        delay1Ms: Long,
        tone2: Int,
        dur2: Int,
        delay2Ms: Long,
        tone3: Int,
        dur3: Int,
        maxAgeMs: Long = 350L
    ) {
        if (!isSoundEnabled || soundEffectsVolume <= 0) return
        val queuedAt = System.currentTimeMillis()
        soundExecutor.execute {
            if (!isSoundEnabled || soundEffectsVolume <= 0 || System.currentTimeMillis() - queuedAt > maxAgeMs) return@execute
            try {
                playToneDirect(tone1, dur1)
                Thread.sleep(delay1Ms)
                if (!isSoundEnabled || soundEffectsVolume <= 0) return@execute
                playToneDirect(tone2, dur2)
                Thread.sleep(delay2Ms)
                if (!isSoundEnabled || soundEffectsVolume <= 0) return@execute
                playToneDirect(tone3, dur3)
            } catch (_: Throwable) {}
        }
    }

    private fun playMelody(tones: IntArray, durationMs: Int, stepDelayMs: Long, maxAgeMs: Long = 450L) {
        if (!isSoundEnabled || soundEffectsVolume <= 0) return
        val queuedAt = System.currentTimeMillis()
        soundExecutor.execute {
            if (!isSoundEnabled || soundEffectsVolume <= 0 || System.currentTimeMillis() - queuedAt > maxAgeMs) return@execute
            try {
                for (i in tones.indices) {
                    if (!isSoundEnabled || soundEffectsVolume <= 0) break
                    playToneDirect(tones[i], durationMs)
                    if (i < tones.lastIndex) {
                        Thread.sleep(stepDelayMs)
                    }
                }
            } catch (_: InterruptedException) {
            } catch (_: Throwable) {}
        }
    }

    fun playScore() = playTone(ToneGenerator.TONE_DTMF_0, 80)
    fun playError() = playTone(ToneGenerator.TONE_SUP_ERROR, 150)
    fun playClick() = playTone(ToneGenerator.TONE_PROP_BEEP, 50)
    fun playSuccess() = playTone(ToneGenerator.TONE_PROP_PROMPT, 150)
    fun playFlag() = playTone(ToneGenerator.TONE_PROP_ACK, 80)
    fun playGameOver() = playTone(ToneGenerator.TONE_SUP_ERROR, 350)

    fun playArcadeIntroSequence() {
        playMelody(INTRO_TONES, 70, 90L, maxAgeMs = 600L)
    }

    fun playRetroSplashChime() {
        if (!isSoundEnabled || soundEffectsVolume <= 0) return
        val queuedAt = System.currentTimeMillis()
        soundExecutor.execute {
            if (!isSoundEnabled || soundEffectsVolume <= 0 || System.currentTimeMillis() - queuedAt > 600L) return@execute
            try {
                playToneDirect(ToneGenerator.TONE_DTMF_1, 60)
                Thread.sleep(80)
                if (!isSoundEnabled) return@execute
                playToneDirect(ToneGenerator.TONE_DTMF_5, 60)
                Thread.sleep(80)
                if (!isSoundEnabled) return@execute
                playToneDirect(ToneGenerator.TONE_DTMF_9, 80)
                Thread.sleep(100)
                if (!isSoundEnabled) return@execute
                playToneDirect(ToneGenerator.TONE_PROP_PROMPT, 180)
            } catch (_: InterruptedException) {}
        }
    }

    // --- SOUND PROFILES & PRESETS (Arcade, Retro, Modern) ---
    @Volatile
    private var activePreset: SettingsManager.SoundProfilePreset = SettingsManager.SoundProfilePreset.ARCADE

    fun setSoundProfilePreset(preset: SettingsManager.SoundProfilePreset) {
        activePreset = preset
    }

    fun getSoundProfilePreset(): SettingsManager.SoundProfilePreset = activePreset

    enum class SoundProfile {
        RETRO_ARCADE,     // Snake, RetroDriver, Tanks, StarFighter, Froggy, Monkey
        CLASSIC_PUZZLE,   // Tetris, 2048, Minesweeper, Sudoku, Slide Puzzle, Lines98, Sokoban
        CASINO_TABLE,     // Blackjack, Solitaire, Checkers
        TRIVIA_QUIZ,      // Trivia, Mental Math, Word Quest, Hangman
        ACTION_FRENZY,    // Feeding Frenzy, Fruit Slice, Flappy Hero, Brick Break, Spinball, TRex
        STRATEGY_TACTICS  // Connect Four, Tic Tac Toe, Simon Says, Dungeon Escape
    }

    enum class GameSoundEvent {
        START,
        MOVE,
        SELECT,
        SCORE,
        COMBO,
        ERROR,
        WIN,
        GAME_OVER,
        POWER_UP,
        LIFELINE,
        TICK
    }

    fun playProfileSound(profile: SoundProfile, event: GameSoundEvent, combo: Int = 1) {
        if (!isSoundEnabled || soundEffectsVolume <= 0) return

        // Adapt sound characteristics according to activePreset (ARCADE, RETRO, MODERN)
        when (activePreset) {
            SettingsManager.SoundProfilePreset.ARCADE -> {
                when (event) {
                    GameSoundEvent.START -> playTone(ToneGenerator.TONE_DTMF_D, 90)
                    GameSoundEvent.MOVE -> playTone(ToneGenerator.TONE_PROP_BEEP, 30)
                    GameSoundEvent.SELECT -> playTone(ToneGenerator.TONE_DTMF_4, 50)
                    GameSoundEvent.SCORE -> playTone(ToneGenerator.TONE_DTMF_9, 60)
                    GameSoundEvent.COMBO -> playCombo(combo)
                    GameSoundEvent.ERROR -> playTone(ToneGenerator.TONE_SUP_ERROR, 120)
                    GameSoundEvent.WIN -> playTone(ToneGenerator.TONE_PROP_PROMPT, 140)
                    GameSoundEvent.GAME_OVER -> playTone(ToneGenerator.TONE_SUP_ERROR, 300)
                    GameSoundEvent.POWER_UP -> playTone(ToneGenerator.TONE_DTMF_A, 100)
                    GameSoundEvent.LIFELINE -> playTone(ToneGenerator.TONE_DTMF_B, 100)
                    GameSoundEvent.TICK -> playTone(ToneGenerator.TONE_DTMF_0, 30)
                }
            }
            SettingsManager.SoundProfilePreset.RETRO -> {
                when (profile) {
                    SoundProfile.RETRO_ARCADE -> when (event) {
                        GameSoundEvent.START -> playTone(ToneGenerator.TONE_DTMF_D, 120)
                        GameSoundEvent.MOVE -> playTone(ToneGenerator.TONE_PROP_BEEP, 30)
                        GameSoundEvent.SELECT -> playTone(ToneGenerator.TONE_DTMF_4, 60)
                        GameSoundEvent.SCORE -> playSnakeEat()
                        GameSoundEvent.COMBO -> playCombo(combo)
                        GameSoundEvent.ERROR -> playError()
                        GameSoundEvent.WIN -> playSuccess()
                        GameSoundEvent.GAME_OVER -> playExplosion()
                        GameSoundEvent.POWER_UP -> playPowerUp()
                        GameSoundEvent.LIFELINE -> playPowerUp()
                        GameSoundEvent.TICK -> playTone(ToneGenerator.TONE_DTMF_0, 40)
                    }
                    SoundProfile.CLASSIC_PUZZLE -> when (event) {
                        GameSoundEvent.START -> playTone(ToneGenerator.TONE_PROP_PROMPT, 100)
                        GameSoundEvent.MOVE -> playTone(ToneGenerator.TONE_PROP_BEEP, 40)
                        GameSoundEvent.SELECT -> playTone(ToneGenerator.TONE_DTMF_1, 50)
                        GameSoundEvent.SCORE -> playTone(ToneGenerator.TONE_DTMF_8, 70)
                        GameSoundEvent.COMBO -> playCombo(combo)
                        GameSoundEvent.ERROR -> playError()
                        GameSoundEvent.WIN -> playSuccess()
                        GameSoundEvent.GAME_OVER -> playTone(ToneGenerator.TONE_SUP_ERROR, 200)
                        GameSoundEvent.POWER_UP -> playPowerUp()
                        GameSoundEvent.LIFELINE -> playTone(ToneGenerator.TONE_DTMF_A, 80)
                        GameSoundEvent.TICK -> playTone(ToneGenerator.TONE_DTMF_0, 30)
                    }
                    SoundProfile.CASINO_TABLE -> when (event) {
                        GameSoundEvent.START -> playCardDeal()
                        GameSoundEvent.MOVE -> playTone(ToneGenerator.TONE_PROP_BEEP, 35)
                        GameSoundEvent.SELECT -> playChipBet()
                        GameSoundEvent.SCORE -> playCardDeal()
                        GameSoundEvent.COMBO -> playBlackjackWin()
                        GameSoundEvent.ERROR -> playBust()
                        GameSoundEvent.WIN -> playBlackjackWin()
                        GameSoundEvent.GAME_OVER -> playBust()
                        GameSoundEvent.POWER_UP -> playChipBet()
                        GameSoundEvent.LIFELINE -> playCardDeal()
                        GameSoundEvent.TICK -> playTone(ToneGenerator.TONE_PROP_BEEP, 25)
                    }
                    SoundProfile.TRIVIA_QUIZ -> when (event) {
                        GameSoundEvent.START -> playTone(ToneGenerator.TONE_PROP_PROMPT, 120)
                        GameSoundEvent.MOVE -> playDpadMove()
                        GameSoundEvent.SELECT -> playDpadSelect()
                        GameSoundEvent.SCORE -> playTriviaCorrect()
                        GameSoundEvent.COMBO -> playCombo(combo)
                        GameSoundEvent.ERROR -> playTriviaWrong()
                        GameSoundEvent.WIN -> playTriviaGauntletWin()
                        GameSoundEvent.GAME_OVER -> playTone(ToneGenerator.TONE_SUP_ERROR, 220)
                        GameSoundEvent.POWER_UP -> playTriviaLifeline()
                        GameSoundEvent.LIFELINE -> playTriviaLifeline()
                        GameSoundEvent.TICK -> playTriviaTick()
                    }
                    SoundProfile.ACTION_FRENZY -> when (event) {
                        GameSoundEvent.START -> playTone(ToneGenerator.TONE_DTMF_C, 100)
                        GameSoundEvent.MOVE -> playSwoosh()
                        GameSoundEvent.SELECT -> playClick()
                        GameSoundEvent.SCORE -> playSlice()
                        GameSoundEvent.COMBO -> playCombo(combo)
                        GameSoundEvent.ERROR -> playError()
                        GameSoundEvent.WIN -> playSuccess()
                        GameSoundEvent.GAME_OVER -> playExplosion()
                        GameSoundEvent.POWER_UP -> playPowerUp()
                        GameSoundEvent.LIFELINE -> playPowerUp()
                        GameSoundEvent.TICK -> playTone(ToneGenerator.TONE_DTMF_0, 40)
                    }
                    SoundProfile.STRATEGY_TACTICS -> when (event) {
                        GameSoundEvent.START -> playTone(ToneGenerator.TONE_DTMF_1, 100)
                        GameSoundEvent.MOVE -> playTone(ToneGenerator.TONE_PROP_BEEP, 40)
                        GameSoundEvent.SELECT -> playConnectFourDrop()
                        GameSoundEvent.SCORE -> playTone(ToneGenerator.TONE_DTMF_6, 80)
                        GameSoundEvent.COMBO -> playCombo(combo)
                        GameSoundEvent.ERROR -> playError()
                        GameSoundEvent.WIN -> playConnectFourWin()
                        GameSoundEvent.GAME_OVER -> playTone(ToneGenerator.TONE_SUP_ERROR, 200)
                        GameSoundEvent.POWER_UP -> playPowerUp()
                        GameSoundEvent.LIFELINE -> playTone(ToneGenerator.TONE_DTMF_D, 80)
                        GameSoundEvent.TICK -> playTone(ToneGenerator.TONE_DTMF_0, 30)
                    }
                }
            }
            SettingsManager.SoundProfilePreset.MODERN -> {
                when (event) {
                    GameSoundEvent.START -> playTone(ToneGenerator.TONE_PROP_PROMPT, 130)
                    GameSoundEvent.MOVE -> playTone(ToneGenerator.TONE_PROP_ACK, 35)
                    GameSoundEvent.SELECT -> playTone(ToneGenerator.TONE_PROP_BEEP, 40)
                    GameSoundEvent.SCORE -> playTone(ToneGenerator.TONE_DTMF_A, 80)
                    GameSoundEvent.COMBO -> playCombo(combo)
                    GameSoundEvent.ERROR -> playTone(ToneGenerator.TONE_SUP_ERROR, 160)
                    GameSoundEvent.WIN -> playTone(ToneGenerator.TONE_PROP_PROMPT, 220)
                    GameSoundEvent.GAME_OVER -> playTone(ToneGenerator.TONE_SUP_ERROR, 280)
                    GameSoundEvent.POWER_UP -> playTone(ToneGenerator.TONE_DTMF_D, 120)
                    GameSoundEvent.LIFELINE -> playTone(ToneGenerator.TONE_DTMF_C, 110)
                    GameSoundEvent.TICK -> playTone(ToneGenerator.TONE_PROP_ACK, 25)
                }
            }
        }
    }

    // --- NAVIGATION & INTERACTION SFX ---
    fun playDpadMove() {
        if (isSoundEnabled && soundEffectsVolume > 0) {
            playTone(ToneGenerator.TONE_PROP_BEEP, 35)
        }
    }

    fun playDpadSelect() {
        playTwoTone(ToneGenerator.TONE_DTMF_4, 50, 40L, ToneGenerator.TONE_DTMF_8, 60)
    }

    // --- SNAKE SFX ---
    fun playSnakeEat() {
        playTwoTone(ToneGenerator.TONE_DTMF_5, 50, 35L, ToneGenerator.TONE_DTMF_9, 65)
    }

    fun playSnakeTurn() {
        if (isSoundEnabled && soundEffectsVolume > 0) {
            playTone(ToneGenerator.TONE_PROP_BEEP, 25)
        }
    }

    fun playSnakeDie() {
        playTwoTone(ToneGenerator.TONE_SUP_ERROR, 160, 120L, ToneGenerator.TONE_DTMF_1, 180, maxAgeMs = 400L)
    }

    // --- TRIVIA SFX ---
    fun playTriviaTick() {
        if (isSoundEnabled && soundEffectsVolume > 0) {
            playTone(ToneGenerator.TONE_DTMF_0, 30)
        }
    }

    fun playTriviaCorrect() {
        playThreeTone(ToneGenerator.TONE_DTMF_6, 60, 50L, ToneGenerator.TONE_DTMF_9, 70, 60L, ToneGenerator.TONE_DTMF_C, 100)
    }

    fun playTriviaWrong() {
        playTwoTone(ToneGenerator.TONE_SUP_ERROR, 120, 90L, ToneGenerator.TONE_DTMF_1, 140, maxAgeMs = 350L)
    }

    fun playTriviaLifeline() {
        playThreeTone(ToneGenerator.TONE_DTMF_3, 50, 40L, ToneGenerator.TONE_DTMF_7, 60, 50L, ToneGenerator.TONE_DTMF_B, 80)
    }

    fun playTriviaGauntletWin() {
        playMelody(TRIVIA_WIN_TONES, 90, 85L, maxAgeMs = 600L)
    }

    // --- CASINO SFX ---
    fun playCardDeal() {
        playTwoTone(ToneGenerator.TONE_DTMF_D, 40, 30L, ToneGenerator.TONE_PROP_BEEP, 35)
    }

    fun playChipBet() {
        playTwoTone(ToneGenerator.TONE_DTMF_8, 35, 25L, ToneGenerator.TONE_DTMF_A, 45)
    }

    fun playBlackjackWin() {
        playThreeTone(ToneGenerator.TONE_DTMF_5, 70, 60L, ToneGenerator.TONE_DTMF_9, 80, 70L, ToneGenerator.TONE_PROP_PROMPT, 130, maxAgeMs = 500L)
    }

    fun playBust() {
        playTone(ToneGenerator.TONE_SUP_ERROR, 160)
    }

    // --- CONNECT FOUR SFX ---
    fun playConnectFourDrop() {
        playTwoTone(ToneGenerator.TONE_DTMF_7, 45, 35L, ToneGenerator.TONE_DTMF_3, 55)
    }

    fun playConnectFourWin() {
        playMelody(CONNECT4_WIN_TONES, 80, 70L, maxAgeMs = 500L)
    }

    // --- GENERAL RETRO SFX ---
    fun playLaser() {
        playTwoTone(ToneGenerator.TONE_DTMF_C, 35, 25L, ToneGenerator.TONE_DTMF_7, 45, maxAgeMs = 150L)
    }

    fun playPowerUp() {
        playMelody(POWERUP_TONES, 60, 50L, maxAgeMs = 400L)
    }

    fun playCombo(combo: Int) {
        if (isSoundEnabled && soundEffectsVolume > 0) {
            val clamped = combo.coerceIn(1, 8)
            val tone = when (clamped) {
                1 -> ToneGenerator.TONE_DTMF_1
                2 -> ToneGenerator.TONE_DTMF_3
                3 -> ToneGenerator.TONE_DTMF_5
                4 -> ToneGenerator.TONE_DTMF_7
                5 -> ToneGenerator.TONE_DTMF_9
                6 -> ToneGenerator.TONE_DTMF_A
                7 -> ToneGenerator.TONE_DTMF_B
                else -> ToneGenerator.TONE_DTMF_C
            }
            playTone(tone, 60 + clamped * 10)
        }
    }

    fun playLevelUp() {
        playMelody(LEVELUP_TONES, 90, 80L, maxAgeMs = 500L)
    }

    fun playExplosion() {
        playTwoTone(ToneGenerator.TONE_SUP_ERROR, 250, 150L, ToneGenerator.TONE_DTMF_0, 200, maxAgeMs = 400L)
    }

    fun playJump() {
        playTwoTone(ToneGenerator.TONE_DTMF_4, 70, 50L, ToneGenerator.TONE_DTMF_8, 70, maxAgeMs = 200L)
    }

    fun playSwoosh() {
        playTwoTone(ToneGenerator.TONE_DTMF_D, 50, 40L, ToneGenerator.TONE_DTMF_B, 50, maxAgeMs = 180L)
    }

    fun playSlice() {
        playTwoTone(ToneGenerator.TONE_DTMF_2, 80, 40L, ToneGenerator.TONE_DTMF_6, 80, maxAgeMs = 180L)
    }

    fun playMonkeyEat() {
        playTwoTone(ToneGenerator.TONE_DTMF_8, 70, 50L, ToneGenerator.TONE_DTMF_A, 90, maxAgeMs = 200L)
    }

    fun startAmbientMusic() {
        synchronized(musicLock) {
            if (!isMusicEnabled || musicVolume <= 0 || isMusicPlaying) return
            isMusicPlaying = true
            musicThread = Thread({
                var index = 0
                while (isMusicPlaying && isMusicEnabled && !Thread.currentThread().isInterrupted) {
                    try {
                        if (musicVolume > 0) {
                            playTone(AMBIENT_MELODY[index % AMBIENT_MELODY.size], 90)
                        }
                        index++
                        Thread.sleep(800)
                    } catch (_: InterruptedException) {
                        break
                    } catch (_: Throwable) {}
                }
            }, "SoundManagerAmbientMusic").apply {
                isDaemon = true
                start()
            }
        }
    }

    fun stopAmbientMusic() {
        synchronized(musicLock) {
            isMusicPlaying = false
            musicThread?.interrupt()
            musicThread = null
        }
    }

    fun release() {
        stopAmbientMusic()
        soundExecutor.execute {
            try {
                toneGenerator?.release()
            } catch (_: Throwable) {}
            toneGenerator = null
        }
    }
}
