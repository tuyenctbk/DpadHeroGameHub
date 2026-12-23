package com.tdpham.games.common

import android.content.Context
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.firestore
import com.google.firebase.firestore.firestoreSettings
import com.tdpham.games.common.profile.ProfileManager

import com.google.firebase.firestore.persistentCacheSettings
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

object LeaderboardManager {

    private const val TAG = "LeaderboardManager"
    private const val COLLECTION_SCORES = "global_arcade_leaderboards"
    private val firestoreExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "LeaderboardFirestoreWorker").apply { isDaemon = true }
    }
    private val firestoreConfigured = AtomicBoolean(false)

    data class ScoreEntry(
        val profileName: String,
        val score: Int,
        val avatarColor: Int,
        val avatarId: Int = 0,
        val isGlobal: Boolean = false
    )

    private fun getConfiguredFirestore(): FirebaseFirestore {
        val db = Firebase.firestore
        if (firestoreConfigured.compareAndSet(false, true)) {
            try {
                val settings = firestoreSettings {
                    setLocalCacheSettings(persistentCacheSettings {})
                }
                db.firestoreSettings = settings
            } catch (e: Throwable) {
                Log.e(TAG, "Firestore initialization warning: ${e.message}")
            }
        }
        return db
    }

    /**
     * Retrieve local high scores across all on-device profiles.
     */
    fun getLocalTopScores(context: Context, gameKey: String, level: Int = -1, limit: Int = 10): List<ScoreEntry> {
        val appContext = context.applicationContext ?: context
        val allProfiles = ProfileManager.getProfiles(appContext)
        val entries = mutableListOf<ScoreEntry>()
        val prefs = appContext.getSharedPreferences("game_scores", Context.MODE_PRIVATE)

        for (profile in allProfiles) {
            val key = if (level >= 0) "${profile.id}_high_score_${gameKey}_l$level" else "${profile.id}_high_score_$gameKey"
            val score = prefs.getInt(key, 0)
            if (score > 0) {
                entries.add(ScoreEntry(profile.name, score, profile.avatarColor, profile.avatarId, isGlobal = false))
            }
        }

        return entries.sortedByDescending { it.score }.take(limit.coerceAtLeast(0))
    }

    /**
     * Submits a player's high score to the Global Worldwide Firebase Firestore leaderboard.
     */
    fun submitGlobalScore(context: Context, gameKey: String, level: Int, score: Int) {
        if (score <= 0) return

        val appContext = context.applicationContext ?: context
        firestoreExecutor.execute {
            try {
                val profile = ProfileManager.getActiveProfile(appContext)
                val profileName = profile?.name ?: "Arcade Player"
                val avatarId = profile?.avatarId ?: 0
                val avatarColor = profile?.avatarColor ?: -16728065 // Teal default
                val activeId = ProfileManager.getActiveProfileId(appContext) ?: "anon_device"

                val compositeGameKey = if (level >= 0) "${gameKey}_l$level" else gameKey
                val docId = "${activeId}_$compositeGameKey"

                val db = getConfiguredFirestore()
                val docRef = db.collection(COLLECTION_SCORES).document(docId)

                val scoreData = hashMapOf(
                    "gameKey" to gameKey,
                    "level" to level,
                    "compositeGameKey" to compositeGameKey,
                    "profileName" to profileName,
                    "avatarId" to avatarId,
                    "avatarColor" to avatarColor,
                    "score" to score,
                    "timestamp" to System.currentTimeMillis()
                )

                // Write or update if higher (keep Task callbacks off the main thread too)
                docRef.get().addOnSuccessListener(firestoreExecutor) { snapshot ->
                    val existingScore = snapshot.getLong("score") ?: 0L
                    if (score >= existingScore) {
                        docRef.set(scoreData)
                            .addOnSuccessListener(firestoreExecutor) {
                                Log.d(TAG, "Global score submitted successfully for $compositeGameKey: $score")
                            }
                            .addOnFailureListener(firestoreExecutor) { e ->
                                Log.w(TAG, "Failed to submit global score: ${e.message}")
                            }
                    }
                }.addOnFailureListener(firestoreExecutor) {
                    // If read failed, attempt direct set
                    docRef.set(scoreData).addOnFailureListener(firestoreExecutor) { e ->
                        Log.w(TAG, "Failed fallback global score submission: ${e.message}")
                    }
                }
            } catch (e: Throwable) {
                Log.e(TAG, "Exception while submitting score to Firestore: ${e.message}")
            }
        }
    }

    /**
     * Retrieves the Global Top High Scores from Firebase Firestore.
     */
    fun getGlobalTopScores(
        context: Context,
        gameKey: String,
        level: Int = -1,
        limit: Int = 10,
        onResult: (List<ScoreEntry>) -> Unit
    ) {
        val appContext = context.applicationContext ?: context
        val safeLimit = limit.coerceAtLeast(1)
        val compositeGameKey = if (level >= 0) "${gameKey}_l$level" else gameKey

        firestoreExecutor.execute {
            try {
                val db = getConfiguredFirestore()
                db.collection(COLLECTION_SCORES)
                    .whereEqualTo("compositeGameKey", compositeGameKey)
                    .orderBy("score", Query.Direction.DESCENDING)
                    .limit(safeLimit.toLong())
                    .get()
                    .addOnSuccessListener(firestoreExecutor) { snapshot ->
                        val globalEntries = snapshot.documents.mapNotNull { doc ->
                            val name = doc.getString("profileName") ?: "Player"
                            val score = doc.getLong("score")?.toInt() ?: 0
                            val color = doc.getLong("avatarColor")?.toInt() ?: -16728065
                            val avatarId = doc.getLong("avatarId")?.toInt() ?: 0
                            if (score > 0) {
                                ScoreEntry(name, score, color, avatarId, isGlobal = true)
                            } else null
                        }

                        if (globalEntries.isNotEmpty()) {
                            onResult(globalEntries)
                        } else {
                            // Fallback to local scores if global collection is empty
                            onResult(getLocalTopScores(appContext, gameKey, level, safeLimit))
                        }
                    }
                    .addOnFailureListener(firestoreExecutor) { e ->
                        Log.w(TAG, "Error fetching global scores: ${e.message}. Falling back to local.")
                        onResult(getLocalTopScores(appContext, gameKey, level, safeLimit))
                    }
            } catch (e: Throwable) {
                Log.e(TAG, "Exception fetching global scores: ${e.message}")
                onResult(getLocalTopScores(appContext, gameKey, level, safeLimit))
            }
        }
    }

    /**
     * Real-time Snapshot Listener for Global Top High Scores from Firebase Firestore.
     * Ideal for live leaderboard widgets on the main game selection screen.
     */
    fun listenGlobalTopScores(
        context: Context,
        gameKey: String,
        level: Int = -1,
        limit: Int = 3,
        onUpdate: (List<ScoreEntry>) -> Unit
    ): com.google.firebase.firestore.ListenerRegistration? {
        val appContext = context.applicationContext ?: context
        val safeLimit = limit.coerceAtLeast(1)
        val compositeGameKey = if (level >= 0) "${gameKey}_l$level" else gameKey

        return try {
            val db = getConfiguredFirestore()
            db.collection(COLLECTION_SCORES)
                .whereEqualTo("compositeGameKey", compositeGameKey)
                .orderBy("score", Query.Direction.DESCENDING)
                .limit(safeLimit.toLong())
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w(TAG, "Snapshot error for $compositeGameKey: ${error.message}")
                        onUpdate(getLocalTopScores(appContext, gameKey, level, safeLimit))
                        return@addSnapshotListener
                    }

                    if (snapshot != null && !snapshot.isEmpty) {
                        val globalEntries = snapshot.documents.mapNotNull { doc ->
                            val name = doc.getString("profileName") ?: "Player"
                            val score = doc.getLong("score")?.toInt() ?: 0
                            val color = doc.getLong("avatarColor")?.toInt() ?: -16728065
                            val avatarId = doc.getLong("avatarId")?.toInt() ?: 0
                            if (score > 0) {
                                ScoreEntry(name, score, color, avatarId, isGlobal = true)
                            } else null
                        }
                        if (globalEntries.isNotEmpty()) {
                            onUpdate(globalEntries)
                        } else {
                            onUpdate(getLocalTopScores(appContext, gameKey, level, safeLimit))
                        }
                    } else {
                        onUpdate(getLocalTopScores(appContext, gameKey, level, safeLimit))
                    }
                }
        } catch (e: Throwable) {
            Log.e(TAG, "Exception starting snapshot listener: ${e.message}")
            onUpdate(getLocalTopScores(appContext, gameKey, level, safeLimit))
            null
        }
    }
}
