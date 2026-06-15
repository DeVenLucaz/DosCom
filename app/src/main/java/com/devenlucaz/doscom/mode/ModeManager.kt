package com.devenlucaz.doscom.mode

import android.content.Context

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import androidx.datastore.preferences.core.edit
import com.devenlucaz.doscom.data.dataStore
import com.devenlucaz.doscom.data.SettingsRepository

object ModeManager {

    fun getMode(context: Context): CompanionMode {
        val modeString = runBlocking { context.dataStore.data.first()[SettingsRepository.COMPANION_MODE] ?: CompanionMode.ALIVE.name }
        return try {
            CompanionMode.valueOf(modeString ?: CompanionMode.ALIVE.name)
        } catch (e: IllegalArgumentException) {
            CompanionMode.ALIVE
        }
    }

    fun setMode(context: Context, mode: CompanionMode) {
        GlobalScope.launch(Dispatchers.IO) {
            context.dataStore.edit { it[SettingsRepository.COMPANION_MODE] = mode.name }
        }
    }

    fun cycleMode(context: Context): CompanionMode {
        val currentMode = getMode(context)
        val newMode = when (currentMode) {
            CompanionMode.ALIVE -> CompanionMode.AWAKE
            CompanionMode.AWAKE -> CompanionMode.AWARE
            CompanionMode.AWARE -> CompanionMode.ALIVE
        }
        setMode(context, newMode)
        return newMode
    }
}
