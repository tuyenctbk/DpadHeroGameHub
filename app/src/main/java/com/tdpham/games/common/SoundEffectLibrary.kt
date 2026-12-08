package com.tdpham.games.common

import android.media.ToneGenerator
import java.util.concurrent.Executors

/**
 * Dedicated Sound Effect Library mapped to high-action game events for
 * Rank 2-5 arcade games (4096/2048, Retro Driver, Tetris, Brick Break, StarFighter).
 */
object SoundEffectLibrary {

    private val audioExecutor = Executors.newSingleThreadExecutor()

    private val LINE_CLEAR_TONES = intArrayOf(
        ToneGenerator.TONE_DTMF_1,
        ToneGenerator.TONE_DTMF_4,
        ToneGenerator.TONE_DTMF_7,
        ToneGenerator.TONE_DTMF_A
    )
    private val COMBO_TONES = intArrayOf(
        ToneGenerator.TONE_DTMF_3,
        ToneGenerator.TONE_DTMF_5,
        ToneGenerator.TONE_DTMF_7,
        ToneGenerator.TONE_DTMF_9,
        ToneGenerator.TONE_DTMF_B,
        ToneGenerator.TONE_DTMF_D
    )
    private val LEVEL_UP_MELODY = intArrayOf(
        ToneGenerator.TONE_DTMF_1,
        ToneGenerator.TONE_DTMF_3,
        ToneGenerator.TONE_DTMF_5,
        ToneGenerator.TONE_DTMF_7,
        ToneGenerator.TONE_DTMF_9,
        ToneGenerator.TONE_DTMF_D
    )
    private val VICTORY_NOTES = intArrayOf(
        ToneGenerator.TONE_DTMF_1,
        ToneGenerator.TONE_DTMF_5,
        ToneGenerator.TONE_DTMF_1,
        ToneGenerator.TONE_DTMF_5,
        ToneGenerator.TONE_DTMF_9,
        ToneGenerator.TONE_DTMF_D
    )
    private val VICTORY_DURATIONS = intArrayOf(80, 80, 80, 80, 140, 260)

    private fun isAudioActive(): Boolean =
        SoundManager.isSoundEnabled() && SoundManager.getSoundEffectsVolume() > 0

    enum class SoundEffectEvent {
        MOVE,
        JUMP,
        FALL,
        SCORE_INCREMENT,
        COMBO,
        TILE_MERGE,
        LINE_CLEAR,
        HAZARD_IMPACT,
        ENGINE_BOOST,
        TIRE_SCREECH,
        PADDLE_HIT,
        BRICK_DESTROY,
        LASER_FIRE,
        EXPLOSION,
        POWERUP_PICKUP,
        LEVEL_UP,
        GAME_OVER,
        VICTORY_FANFARE
    }

    /**
     * Universal dispatcher for game events with optional combo multiplier level.
     */
    fun play(event: SoundEffectEvent, comboLevel: Int = 1) {
        if (!isAudioActive()) return
        when (event) {
            SoundEffectEvent.MOVE -> SoundManager.playDpadMove()
            SoundEffectEvent.JUMP -> playJump()
            SoundEffectEvent.FALL -> SoundManager.playTone(ToneGenerator.TONE_DTMF_0, 40)
            SoundEffectEvent.SCORE_INCREMENT -> SoundManager.playScore()
            SoundEffectEvent.COMBO -> playComboArpeggio(comboLevel)
            SoundEffectEvent.TILE_MERGE -> playTileMerge(comboLevel)
            SoundEffectEvent.LINE_CLEAR -> playLineClear(comboLevel)
            SoundEffectEvent.HAZARD_IMPACT -> playHazardImpact()
            SoundEffectEvent.ENGINE_BOOST -> playEngineBoost()
            SoundEffectEvent.TIRE_SCREECH -> playTireScreech()
            SoundEffectEvent.PADDLE_HIT -> playPaddleHit()
            SoundEffectEvent.BRICK_DESTROY -> playBrickDestroy()
            SoundEffectEvent.LASER_FIRE -> playLaserFire()
            SoundEffectEvent.EXPLOSION -> SoundManager.playExplosion()
            SoundEffectEvent.POWERUP_PICKUP -> SoundManager.playPowerUp()
            SoundEffectEvent.LEVEL_UP -> playLevelUp()
            SoundEffectEvent.GAME_OVER -> SoundManager.playGameOver()
            SoundEffectEvent.VICTORY_FANFARE -> playVictoryFanfare()
        }
    }

    // --- RANK 2: 4096 / 2048 TILE MERGE PITCH SCALING ---
    fun playTileMerge(tileValue: Int) {
        if (!isAudioActive()) return
        val queuedAt = System.currentTimeMillis()
        audioExecutor.execute {
            if (!isAudioActive() || System.currentTimeMillis() - queuedAt > 200L) return@execute
            val tone = when (tileValue) {
                4 -> ToneGenerator.TONE_DTMF_1
                8 -> ToneGenerator.TONE_DTMF_2
                16 -> ToneGenerator.TONE_DTMF_3
                32 -> ToneGenerator.TONE_DTMF_4
                64 -> ToneGenerator.TONE_DTMF_5
                128 -> ToneGenerator.TONE_DTMF_6
                256 -> ToneGenerator.TONE_DTMF_7
                512 -> ToneGenerator.TONE_DTMF_8
                1024 -> ToneGenerator.TONE_DTMF_9
                2048 -> ToneGenerator.TONE_DTMF_A
                4096 -> ToneGenerator.TONE_DTMF_B
                else -> ToneGenerator.TONE_DTMF_C
            }
            SoundManager.playTone(tone, 65)
            if (tileValue >= 256) {
                try {
                    Thread.sleep(45)
                    if (isAudioActive()) {
                        SoundManager.playTone(ToneGenerator.TONE_DTMF_D, 90)
                    }
                } catch (_: InterruptedException) {}
            }
        }
    }

    // --- RANK 4: RETRO DRIVER / ROAD RACER ---
    fun playEngineBoost() {
        if (!isAudioActive()) return
        val queuedAt = System.currentTimeMillis()
        audioExecutor.execute {
            if (!isAudioActive() || System.currentTimeMillis() - queuedAt > 250L) return@execute
            SoundManager.playTone(ToneGenerator.TONE_DTMF_3, 40)
            try {
                Thread.sleep(30)
                if (!isAudioActive()) return@execute
                SoundManager.playTone(ToneGenerator.TONE_DTMF_6, 60)
                Thread.sleep(40)
                if (!isAudioActive()) return@execute
                SoundManager.playTone(ToneGenerator.TONE_DTMF_9, 80)
            } catch (_: InterruptedException) {}
        }
    }

    fun playTireScreech() {
        SoundManager.playTone(ToneGenerator.TONE_CDMA_NETWORK_USA_RINGBACK, 120)
    }

    // --- RANK 5: TETRIS / BRICK BREAK / STARFIGHTER ---
    fun playLineClear(lineCount: Int) {
        if (!isAudioActive()) return
        val queuedAt = System.currentTimeMillis()
        audioExecutor.execute {
            if (!isAudioActive() || System.currentTimeMillis() - queuedAt > 300L) return@execute
            val steps = lineCount.coerceIn(1, LINE_CLEAR_TONES.size)
            for (i in 0 until steps) {
                if (!isAudioActive()) break
                SoundManager.playTone(LINE_CLEAR_TONES[i], 50)
                if (i < steps - 1) {
                    try {
                        Thread.sleep(45)
                    } catch (_: InterruptedException) {
                        break
                    }
                }
            }
        }
    }

    fun playJump() {
        if (!isAudioActive()) return
        val queuedAt = System.currentTimeMillis()
        audioExecutor.execute {
            if (!isAudioActive() || System.currentTimeMillis() - queuedAt > 200L) return@execute
            SoundManager.playTone(ToneGenerator.TONE_DTMF_1, 35)
            try {
                Thread.sleep(25)
                if (isAudioActive()) {
                    SoundManager.playTone(ToneGenerator.TONE_DTMF_5, 55)
                }
            } catch (_: InterruptedException) {}
        }
    }

    fun playPaddleHit() {
        SoundManager.playTone(ToneGenerator.TONE_PROP_ACK, 40)
    }

    fun playBrickDestroy() {
        SoundManager.playTone(ToneGenerator.TONE_DTMF_8, 45)
    }

    fun playLaserFire() {
        if (!isAudioActive()) return
        val queuedAt = System.currentTimeMillis()
        audioExecutor.execute {
            if (!isAudioActive() || System.currentTimeMillis() - queuedAt > 150L) return@execute
            SoundManager.playTone(ToneGenerator.TONE_DTMF_D, 30)
            try {
                Thread.sleep(20)
                if (isAudioActive()) {
                    SoundManager.playTone(ToneGenerator.TONE_DTMF_9, 40)
                }
            } catch (_: InterruptedException) {}
        }
    }

    fun playHazardImpact() {
        SoundManager.playTone(ToneGenerator.TONE_SUP_ERROR, 160)
    }

    fun playComboArpeggio(combo: Int) {
        if (!isAudioActive()) return
        val queuedAt = System.currentTimeMillis()
        audioExecutor.execute {
            if (!isAudioActive() || System.currentTimeMillis() - queuedAt > 300L) return@execute
            val count = (combo + 1).coerceIn(2, COMBO_TONES.size)
            for (i in 0 until count) {
                if (!isAudioActive()) break
                SoundManager.playTone(COMBO_TONES[i], 45)
                if (i < count - 1) {
                    try {
                        Thread.sleep(40)
                    } catch (_: InterruptedException) {
                        break
                    }
                }
            }
        }
    }

    fun playLevelUp() {
        if (!isAudioActive()) return
        val queuedAt = System.currentTimeMillis()
        audioExecutor.execute {
            if (!isAudioActive() || System.currentTimeMillis() - queuedAt > 500L) return@execute
            for (i in LEVEL_UP_MELODY.indices) {
                if (!isAudioActive()) break
                SoundManager.playTone(LEVEL_UP_MELODY[i], 65)
                if (i < LEVEL_UP_MELODY.lastIndex) {
                    try {
                        Thread.sleep(55)
                    } catch (_: InterruptedException) {
                        break
                    }
                }
            }
        }
    }

    fun playVictoryFanfare() {
        if (!isAudioActive()) return
        val queuedAt = System.currentTimeMillis()
        audioExecutor.execute {
            if (!isAudioActive() || System.currentTimeMillis() - queuedAt > 600L) return@execute
            for (i in VICTORY_NOTES.indices) {
                if (!isAudioActive()) break
                SoundManager.playTone(VICTORY_NOTES[i], VICTORY_DURATIONS[i])
                if (i < VICTORY_NOTES.lastIndex) {
                    try {
                        Thread.sleep(VICTORY_DURATIONS[i] + 30L)
                    } catch (_: InterruptedException) {
                        break
                    }
                }
            }
        }
    }
}
