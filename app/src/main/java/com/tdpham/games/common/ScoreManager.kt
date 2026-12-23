package com.tdpham.games.common

import android.content.Context
import android.os.Bundle
import com.google.firebase.Firebase
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.analytics.analytics
import com.tdpham.games.common.profile.ProfileManager
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

object ScoreManager {
    private const val PREFS_NAME = "game_scores"
    private val bestAcrossLevelsCache = ConcurrentHashMap<String, Int>()
    private val telemetryExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "ScoreTelemetryWorker").apply { isDaemon = true }
    }

    private fun getPrefs(context: Context) =
        (context.applicationContext ?: context).getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun buildProfileKey(activeId: String, gameKey: String, level: Int): String {
        val baseKey = if (level >= 0) "high_score_${gameKey}_l$level" else "high_score_$gameKey"
        return "${activeId}_$baseKey"
    }

    fun getHighScore(context: Context, gameKey: String, level: Int = -1): Int {
        val prefs = getPrefs(context)
        val activeId = ProfileManager.getActiveProfileId(context) ?: "global"
        return prefs.getInt(buildProfileKey(activeId, gameKey, level), 0)
    }

    fun getBestScoreAcrossAllLevels(context: Context, gameKey: String): Int {
        val activeId = ProfileManager.getActiveProfileId(context) ?: "global"
        val cacheKey = "${activeId}_$gameKey"
        bestAcrossLevelsCache[cacheKey]?.let { return it }

        val prefs = getPrefs(context)
        val exactKey = "${activeId}_high_score_$gameKey"
        val levelPrefix = "${activeId}_high_score_${gameKey}_l"
        var best = prefs.getInt(exactKey, 0)
        for ((key, value) in prefs.all) {
            if (value is Int &&
                key.startsWith(levelPrefix) &&
                key.length > levelPrefix.length &&
                key[levelPrefix.length].isDigit() &&
                value > best
            ) {
                best = value
            }
        }
        bestAcrossLevelsCache[cacheKey] = best
        return best
    }

    fun updateHighScore(context: Context, gameKey: String, newScore: Int, level: Int = -1): Boolean {
        val appContext = context.applicationContext ?: context
        val prefs = getPrefs(appContext)
        val activeId = ProfileManager.getActiveProfileId(appContext)
        val scopedId = activeId ?: "global"
        val key = buildProfileKey(scopedId, gameKey, level)
        val currentHigh = prefs.getInt(key, 0)
        if (newScore > currentHigh) {
            val editor = prefs.edit().putInt(key, newScore)

            // Also update global if active id is not null and this beats the global best (for backward compatibility)
            if (activeId != null) {
                val globalKey = if (level >= 0) "high_score_${gameKey}_l$level" else "high_score_$gameKey"
                if (newScore > prefs.getInt(globalKey, 0)) {
                    editor.putInt(globalKey, newScore)
                }
            }
            editor.apply()

            // Update cached best immediately so hub spotlight stays in sync without rescanning prefs.all
            val cacheKey = "${scopedId}_$gameKey"
            val prevBest = bestAcrossLevelsCache[cacheKey] ?: 0
            if (newScore > prevBest) {
                bestAcrossLevelsCache[cacheKey] = newScore
            }

            // Offload Analytics & Firestore cold init/submission from the main thread during gameplay
            telemetryExecutor.execute {
                try {
                    val bundle = Bundle()
                    val firebaseKey = if (level >= 0) "${gameKey}_l$level" else gameKey
                    bundle.putString(FirebaseAnalytics.Param.LEVEL_NAME, firebaseKey)
                    bundle.putLong(FirebaseAnalytics.Param.SCORE, newScore.toLong())
                    Firebase.analytics.logEvent(FirebaseAnalytics.Event.POST_SCORE, bundle)
                } catch (e: Exception) {
                    android.util.Log.e("ScoreManager", "Failed to log high score to Firebase: ${e.message}", e)
                }

                try {
                    LeaderboardManager.submitGlobalScore(appContext, gameKey, level, newScore)
                } catch (e: Exception) {
                    android.util.Log.e("ScoreManager", "Failed to submit global score: ${e.message}", e)
                }
            }

            return true
        }
        return false
    }

    fun migrateGlobalToProfile(context: Context, profileId: String) {
        val prefs = getPrefs(context)
        val allEntries = prefs.all
        val editor = prefs.edit()
        
        for ((key, value) in allEntries) {
            if (key.startsWith("high_score_") && value is Int) {
                val profileKey = "${profileId}_$key"
                if (prefs.getInt(profileKey, 0) < value) {
                    editor.putInt(profileKey, value)
                }
            }
        }
        editor.apply()
        bestAcrossLevelsCache.clear()
    }

    fun clearHighScoresForActiveProfile(context: Context) {
        val activeId = ProfileManager.getActiveProfileId(context) ?: "global"
        val prefs = getPrefs(context)
        val allEntries = prefs.all
        val editor = prefs.edit()

        for (key in allEntries.keys) {
            if (key.startsWith("${activeId}_high_score_")) {
                editor.remove(key)
            }
        }
        editor.apply()
        bestAcrossLevelsCache.clear()
    }
}

