package com.tdpham.games.common

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.remoteConfig
import com.google.firebase.remoteconfig.remoteConfigSettings

object ConfigManager {
    // Populated off the main thread in init() so main-thread getters never block on a synchronized
    // lazy lock or trigger Firebase.remoteConfig cold init on the UI thread when splash is skipped.
    @Volatile
    private var remoteConfig: FirebaseRemoteConfig? = null

    fun init() {
        val rc = remoteConfig ?: try {
            Firebase.remoteConfig.also { remoteConfig = it }
        } catch (e: Throwable) {
            Log.e("ConfigManager", "Failed to obtain Firebase RemoteConfig: ${e.message}")
            return
        }
        try {
            val configSettings = remoteConfigSettings {
                minimumFetchIntervalInSeconds = 3600
            }
            rc.setConfigSettingsAsync(configSettings)
            rc.setDefaultsAsync(mapOf(
                "is_ads_enabled" to true,
                "ads_min_days" to 0L,
                "ads_min_opens" to 1L,
                "ads_min_session_seconds" to 15L,
                "ads_min_interval_ms" to 60000L,
                "ads_max_per_session" to 6L,
                "ads_game_over_frequency" to 3L,
                "ads_first_game_over_frequency" to 2L,
                "ads_max_per_session_idle" to 3L,
                "ads_idle_menu_corner_sec" to 45L,
                "ads_idle_menu_full_sec" to 120L,
                "ads_idle_wait_corner_sec" to 45L,
                "ads_idle_wait_full_sec" to 120L,
                "ads_idle_play_corner_sec" to 0L,
                "ads_idle_play_full_sec" to 300L,
                "ads_idle_refresh_sec" to 300L,
                "ads_snooze_dismiss_threshold_sec" to 15L,
                "latest_version_code" to 1L,
                "min_version_code" to 1L
            ))
            rc.fetchAndActivate()
        } catch (e: Throwable) {
            Log.e("ConfigManager", "Failed to initialize RemoteConfig: ${e.message}")
        }
    }

    fun getLatestVersionCode(): Long {
        val rc = remoteConfig ?: return 0L
        return try {
            rc.getLong("latest_version_code")
        } catch (e: Throwable) {
            Log.e("ConfigManager", "Failed to get latest_version_code: ${e.message}")
            0L
        }
    }

    fun getMinVersionCode(): Long {
        val rc = remoteConfig ?: return 0L
        return try {
            rc.getLong("min_version_code")
        } catch (e: Throwable) {
            Log.e("ConfigManager", "Failed to get min_version_code: ${e.message}")
            0L
        }
    }

    fun isAdsEnabled(): Boolean {
        val rc = remoteConfig ?: return true
        return try {
            rc.getBoolean("is_ads_enabled")
        } catch (_: Throwable) {
            true
        }
    }

    fun getAdsMinDays(): Int {
        val rc = remoteConfig ?: return 0
        return try {
            rc.getLong("ads_min_days").toInt().coerceAtLeast(0)
        } catch (_: Throwable) {
            0
        }
    }

    fun getAdsMinOpens(): Int {
        val rc = remoteConfig ?: return 1
        return try {
            rc.getLong("ads_min_opens").toInt().coerceAtLeast(0)
        } catch (_: Throwable) {
            1
        }
    }

    fun getAdsMinSessionSeconds(): Int {
        val rc = remoteConfig ?: return 15
        return try {
            rc.getLong("ads_min_session_seconds").toInt().coerceAtLeast(0)
        } catch (_: Throwable) {
            15
        }
    }

    fun getAdsMinIntervalMs(): Long {
        val rc = remoteConfig ?: return 60000L
        return try {
            rc.getLong("ads_min_interval_ms").coerceAtLeast(0L)
        } catch (_: Throwable) {
            60000L
        }
    }

    fun getAdsMaxPerSession(): Int {
        val rc = remoteConfig ?: return 6
        return try {
            rc.getLong("ads_max_per_session").toInt().coerceAtLeast(0)
        } catch (_: Throwable) {
            6
        }
    }

    fun getAdsGameOverFrequency(): Int {
        val rc = remoteConfig ?: return 3
        return try {
            rc.getLong("ads_game_over_frequency").toInt().coerceAtLeast(1)
        } catch (_: Throwable) {
            3
        }
    }

    fun getAdsFirstGameOverFrequency(): Int {
        val rc = remoteConfig ?: return 2
        return try {
            rc.getLong("ads_first_game_over_frequency").toInt().coerceAtLeast(1)
        } catch (_: Throwable) {
            2
        }
    }

    fun getAdsMaxPerSessionIdle(): Int {
        val rc = remoteConfig ?: return 3
        return try {
            rc.getLong("ads_max_per_session_idle").toInt().coerceAtLeast(0)
        } catch (_: Throwable) {
            3
        }
    }

    fun getAdsIdleMenuCornerSec(): Int {
        val rc = remoteConfig ?: return 45
        return try {
            rc.getLong("ads_idle_menu_corner_sec").toInt().coerceAtLeast(0)
        } catch (_: Throwable) {
            45
        }
    }

    fun getAdsIdleMenuFullSec(): Int {
        val rc = remoteConfig ?: return 120
        return try {
            rc.getLong("ads_idle_menu_full_sec").toInt().coerceAtLeast(0)
        } catch (_: Throwable) {
            120
        }
    }

    fun getAdsIdleWaitCornerSec(): Int {
        val rc = remoteConfig ?: return 45
        return try {
            rc.getLong("ads_idle_wait_corner_sec").toInt().coerceAtLeast(0)
        } catch (_: Throwable) {
            45
        }
    }

    fun getAdsIdleWaitFullSec(): Int {
        val rc = remoteConfig ?: return 120
        return try {
            rc.getLong("ads_idle_wait_full_sec").toInt().coerceAtLeast(0)
        } catch (_: Throwable) {
            120
        }
    }

    fun getAdsIdlePlayCornerSec(): Int {
        val rc = remoteConfig ?: return 0
        return try {
            rc.getLong("ads_idle_play_corner_sec").toInt().coerceAtLeast(0)
        } catch (_: Throwable) {
            0
        }
    }

    fun getAdsIdlePlayFullSec(): Int {
        val rc = remoteConfig ?: return 300
        return try {
            rc.getLong("ads_idle_play_full_sec").toInt().coerceAtLeast(0)
        } catch (_: Throwable) {
            300
        }
    }

    fun getAdsIdleRefreshSec(): Int {
        val rc = remoteConfig ?: return 300
        return try {
            rc.getLong("ads_idle_refresh_sec").toInt().coerceAtLeast(0)
        } catch (_: Throwable) {
            300
        }
    }

    fun getAdsSnoozeDismissThresholdSec(): Int {
        val rc = remoteConfig ?: return 15
        return try {
            rc.getLong("ads_snooze_dismiss_threshold_sec").toInt().coerceAtLeast(0)
        } catch (_: Throwable) {
            15
        }
    }
}
