package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "ludo_arena_prefs")

data class StoredSession(
    val token: String? = null,
    val username: String? = null,
    val email: String? = null,
    val referralCode: String? = null,
    val currentRoomCode: String? = null,
    val soundEnabled: Boolean = false,
    val vibrationEnabled: Boolean = true,
    val reducedMotion: Boolean = false
)

class SessionStore(private val context: Context) {

    private object Keys {
        val TOKEN = stringPreferencesKey("auth_token")
        val USERNAME = stringPreferencesKey("auth_username")
        val EMAIL = stringPreferencesKey("auth_email")
        val REFERRAL_CODE = stringPreferencesKey("auth_referral_code")
        val CURRENT_ROOM_CODE = stringPreferencesKey("current_room_code")
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val VIBRATION_ENABLED = booleanPreferencesKey("vibration_enabled")
        val REDUCED_MOTION = booleanPreferencesKey("reduced_motion")
    }

    val sessionFlow: Flow<StoredSession> = context.dataStore.data.map { prefs ->
        StoredSession(
            token = prefs[Keys.TOKEN],
            username = prefs[Keys.USERNAME],
            email = prefs[Keys.EMAIL],
            referralCode = prefs[Keys.REFERRAL_CODE],
            currentRoomCode = prefs[Keys.CURRENT_ROOM_CODE],
            soundEnabled = prefs[Keys.SOUND_ENABLED] ?: false,
            vibrationEnabled = prefs[Keys.VIBRATION_ENABLED] ?: true,
            reducedMotion = prefs[Keys.REDUCED_MOTION] ?: false
        )
    }

    suspend fun getSnapshot(): StoredSession = sessionFlow.first()

    suspend fun saveAuth(
        token: String,
        username: String,
        email: String? = null,
        referralCode: String? = null
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.TOKEN] = token
            prefs[Keys.USERNAME] = username
            if (!email.isNullOrBlank()) {
                prefs[Keys.EMAIL] = email
            }
            if (!referralCode.isNullOrBlank()) {
                prefs[Keys.REFERRAL_CODE] = referralCode
            }
        }
    }

    suspend fun saveRoomCode(code: String?) {
        context.dataStore.edit { prefs ->
            if (code.isNullOrBlank()) {
                prefs.remove(Keys.CURRENT_ROOM_CODE)
            } else {
                prefs[Keys.CURRENT_ROOM_CODE] = code.uppercase()
            }
        }
    }

    suspend fun setSoundEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SOUND_ENABLED] = enabled
        }
    }

    suspend fun setVibrationEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.VIBRATION_ENABLED] = enabled
        }
    }

    suspend fun setReducedMotion(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.REDUCED_MOTION] = enabled
        }
    }

    suspend fun clearSession() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.TOKEN)
            prefs.remove(Keys.USERNAME)
            prefs.remove(Keys.EMAIL)
            prefs.remove(Keys.REFERRAL_CODE)
            prefs.remove(Keys.CURRENT_ROOM_CODE)
        }
    }
}
