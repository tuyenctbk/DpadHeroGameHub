package com.tdpham.games.common

import android.content.Context
import android.os.Bundle
import com.google.firebase.Firebase
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.analytics.analytics
import com.tdpham.games.common.profile.ProfileManager

object ScoreManager {
    private const val PREFS_NAME = "game_scores"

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
        return best
    }

    fun updateHighScore(context: Context, gameKey: String, newScore: Int, level: Int = -1): Boolean {
        val prefs = getPrefs(context)
        val activeId = ProfileManager.getActiveProfileId(context)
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

            // Log high score to Firebase Analytics
            try {
                val bundle = Bundle()
                val firebaseKey = if (level >= 0) "${gameKey}_l$level" else gameKey
                bundle.putString(FirebaseAnalytics.Param.LEVEL_NAME, firebaseKey)
                bundle.putLong(FirebaseAnalytics.Param.SCORE, newScore.toLong())
                Firebase.analytics.logEvent(FirebaseAnalytics.Event.POST_SCORE, bundle)
            } catch (e: Exception) {
                android.util.Log.e("ScoreManager", "Failed to log high score to Firebase: ${e.message}", e)
            }

            // Submit to Global Worldwide Leaderboard (Firestore)
            try {
                LeaderboardManager.submitGlobalScore(context, gameKey, level, newScore)
            } catch (e: Exception) {
                android.util.Log.e("ScoreManager", "Failed to submit global score: ${e.message}", e)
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
    }
}

