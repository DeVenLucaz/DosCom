package com.devenlucaz.doscom.data

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

val Context.dataStore by preferencesDataStore(name = "doscom_settings")

@Singleton
class SettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val dataStore = context.dataStore

    companion object {
        val MASCOT_SCALE = intPreferencesKey("mascot_scale")
        val GHOST_MODE = intPreferencesKey("ghost_mode")
        val ANIM_SPEED = intPreferencesKey("anim_speed")
        val SLEEP_TIMER = intPreferencesKey("sleep_timer")
        val LAST_CRASH = booleanPreferencesKey("last_crash")
        val PASSIVE_OBSERVATION = booleanPreferencesKey("passive_observation")
        val ONBOARDING_COMPLETE = booleanPreferencesKey("onboarding_complete")
        val COMPANION_MODE = stringPreferencesKey("companion_mode")
        val BIRTHDAY_MONTH = intPreferencesKey("birthday_month")
        val BIRTHDAY_DAY = intPreferencesKey("birthday_day")
        val INSTALL_DATE = stringPreferencesKey("install_date")
        val HOME_CORNER_X = intPreferencesKey("home_corner_x")
        val HOME_CORNER_Y = intPreferencesKey("home_corner_y")
        val EMOTION_MEMORY = stringPreferencesKey("emotion_memory")
        val DISCOVERIES = stringPreferencesKey("discoveries")
        val PERSONALITY_WEIGHTS = stringPreferencesKey("personality_weights")
    }

    val mascotScale: Flow<Int> = dataStore.data.map { it[MASCOT_SCALE] ?: 7 }
    val ghostMode: Flow<Int> = dataStore.data.map { it[GHOST_MODE] ?: 0 }
    val animSpeed: Flow<Int> = dataStore.data.map { it[ANIM_SPEED] ?: 2 }
    val sleepTimer: Flow<Int> = dataStore.data.map { it[SLEEP_TIMER] ?: 1 }
    val lastCrash: Flow<Boolean> = dataStore.data.map { it[LAST_CRASH] ?: false }
    val passiveObservation: Flow<Boolean> = dataStore.data.map { it[PASSIVE_OBSERVATION] ?: true }
    val onboardingComplete: Flow<Boolean> = dataStore.data.map { it[ONBOARDING_COMPLETE] ?: false }
    val companionMode: Flow<String> = dataStore.data.map { it[COMPANION_MODE] ?: "ALIVE" }
    val birthdayMonth: Flow<Int> = dataStore.data.map { it[BIRTHDAY_MONTH] ?: 0 }
    val birthdayDay: Flow<Int> = dataStore.data.map { it[BIRTHDAY_DAY] ?: 0 }
    val installDate: Flow<String?> = dataStore.data.map { it[INSTALL_DATE] }

    suspend fun setMascotScale(scale: Int) {
        dataStore.edit { it[MASCOT_SCALE] = scale }
    }

    suspend fun setGhostMode(mode: Int) {
        dataStore.edit { it[GHOST_MODE] = mode }
    }

    suspend fun setAnimSpeed(speed: Int) {
        dataStore.edit { it[ANIM_SPEED] = speed }
    }

    suspend fun setSleepTimer(timer: Int) {
        dataStore.edit { it[SLEEP_TIMER] = timer }
    }

    suspend fun setLastCrash(crashed: Boolean) {
        dataStore.edit { it[LAST_CRASH] = crashed }
    }
    
    suspend fun setPassiveObservation(enabled: Boolean) {
        dataStore.edit { it[PASSIVE_OBSERVATION] = enabled }
    }

    suspend fun setOnboardingComplete(complete: Boolean) {
        dataStore.edit { it[ONBOARDING_COMPLETE] = complete }
    }

    suspend fun setCompanionMode(mode: String) {
        dataStore.edit { it[COMPANION_MODE] = mode }
    }

    suspend fun setBirthday(month: Int, day: Int) {
        dataStore.edit {
            it[BIRTHDAY_MONTH] = month
            it[BIRTHDAY_DAY] = day
        }
    }

    suspend fun ensureInstallDate(dateStr: String) {
        dataStore.edit {
            if (it[INSTALL_DATE] == null) {
                it[INSTALL_DATE] = dateStr
            }
        }
    }

    suspend fun resetAllSettings() {
        dataStore.edit { prefs ->
            val wasOnboarded = prefs[ONBOARDING_COMPLETE] ?: true
            val existingInstallDate = prefs[INSTALL_DATE]
            prefs.clear()
            prefs[ONBOARDING_COMPLETE] = wasOnboarded
            if (existingInstallDate != null) {
                prefs[INSTALL_DATE] = existingInstallDate
            }
        }
    }
}
