package com.tdpham.games.common.profile

import android.content.Context
import com.tdpham.games.R
import org.json.JSONArray
import org.json.JSONObject

object ProfileManager {
    private const val PREFS_NAME = "profile_settings"
    private const val KEY_PROFILES = "profiles_list"
    private const val KEY_ACTIVE_PROFILE_ID = "active_profile_id"
    private const val KEY_LAST_PLAYER_ID = "last_player_id"
    private const val DEFAULT_AVATAR_COLOR = 0xFF4CAF50.toInt() // Green

    private fun getPrefs(context: Context) =
        (context.applicationContext ?: context).getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getProfiles(context: Context): List<UserProfile> {
        val prefs = getPrefs(context)
        val jsonString = prefs.getString(KEY_PROFILES, null) ?: return emptyList()
        
        val profiles = mutableListOf<UserProfile>()
        try {
            val jsonArray = JSONArray(jsonString)
            for (i in 0 until jsonArray.length()) {
                try {
                    val obj = jsonArray.getJSONObject(i)
                    val id = obj.optString("id", "").takeIf { it.isNotEmpty() } ?: continue
                    val name = obj.optString("name", "").takeIf { it.isNotEmpty() } ?: continue
                    profiles.add(UserProfile(
                        id = id,
                        name = name,
                        avatarColor = obj.optInt("avatarColor", DEFAULT_AVATAR_COLOR),
                        avatarId = obj.optInt("avatarId", 0),
                        createdAt = obj.optLong("createdAt", 0L),
                        pin = if (obj.has("pin") && !obj.isNull("pin")) obj.optString("pin", "").takeIf { it.isNotEmpty() && it != "null" } else null
                    ))
                } catch (_: Exception) {
                    // Skip malformed entry without discarding valid profiles
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("ProfileManager", "Failed to parse profiles: ${e.message}", e)
        }
        return profiles
    }

    fun ensureDefaultProfileExists(context: Context) {
        val profiles = getProfiles(context)
        if (profiles.isEmpty()) {
            val guestName = context.getString(R.string.guest_hero_name)
            val defaultProfile = UserProfile(
                id = "guest_hero_id",
                name = guestName,
                avatarColor = DEFAULT_AVATAR_COLOR,
                avatarId = 0, // Knight
                pin = null
            )
            saveProfile(context, defaultProfile)
            setActiveProfileId(context, defaultProfile.id)
        } else {
            val activeId = getActiveProfileId(context)
            if (activeId == null || profiles.none { it.id == activeId }) {
                val lastId = getLastPlayerId(context)
                val fallback = when {
                    lastId != null && profiles.any { it.id == lastId } -> lastId
                    else -> (profiles.firstOrNull { it.pin == null } ?: profiles.first()).id
                }
                setActiveProfileId(context, fallback)
            }
        }
    }

    fun isDefaultProfile(profile: UserProfile): Boolean {
        return profile.id == "guest_hero_id"
    }

    fun saveProfile(context: Context, profile: UserProfile) {
        val profiles = getProfiles(context).toMutableList()
        val index = profiles.indexOfFirst { it.id == profile.id }
        if (index != -1) {
            profiles[index] = profile
        } else {
            profiles.add(profile)
        }
        saveAllProfiles(context, profiles)
    }

    private fun saveAllProfiles(context: Context, profiles: List<UserProfile>) {
        val jsonArray = JSONArray()
        for (p in profiles) {
            val obj = JSONObject()
            obj.put("id", p.id)
            obj.put("name", p.name)
            obj.put("avatarColor", p.avatarColor)
            obj.put("avatarId", p.avatarId)
            obj.put("createdAt", p.createdAt)
            obj.put("pin", p.pin)
            jsonArray.put(obj)
        }
        
        val prefs = getPrefs(context)
        prefs.edit().putString(KEY_PROFILES, jsonArray.toString()).apply()
    }

    fun deleteProfile(context: Context, profileId: String) {
        val profiles = getProfiles(context).filter { it.id != profileId }
        saveAllProfiles(context, profiles)
        
        if (getActiveProfileId(context) == profileId) {
            setActiveProfileId(context, null)
        }
        if (getLastPlayerId(context) == profileId) {
            setLastPlayerId(context, null)
        }
    }

    fun getActiveProfileId(context: Context): String? {
        val prefs = getPrefs(context)
        return prefs.getString(KEY_ACTIVE_PROFILE_ID, null)
    }

    fun setActiveProfileId(context: Context, profileId: String?) {
        val prefs = getPrefs(context)
        val editor = prefs.edit().putString(KEY_ACTIVE_PROFILE_ID, profileId)
        if (profileId != null) {
            editor.putString(KEY_LAST_PLAYER_ID, profileId)
        }
        editor.apply()
    }

    fun getLastPlayerId(context: Context): String? {
        val prefs = getPrefs(context)
        return prefs.getString(KEY_LAST_PLAYER_ID, null)
    }

    fun setLastPlayerId(context: Context, profileId: String?) {
        val prefs = getPrefs(context)
        prefs.edit().putString(KEY_LAST_PLAYER_ID, profileId).apply()
    }

    fun getActiveProfile(context: Context): UserProfile? {
        val activeId = getActiveProfileId(context) ?: return null
        return getProfiles(context).find { it.id == activeId }
    }
    
    fun verifyPin(profile: UserProfile, pin: String): Boolean {
        return profile.pin == null || profile.pin == pin
    }
}
