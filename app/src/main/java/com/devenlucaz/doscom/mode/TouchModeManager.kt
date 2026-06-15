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

enum class TouchMode { INTERACTIVE, SEMI_GHOST, FULL_GHOST }

object TouchModeManager {
    fun getMode(context: Context): TouchMode {
        val modeInt = runBlocking { context.dataStore.data.first()[SettingsRepository.GHOST_MODE] ?: 0 }
        return TouchMode.values().getOrElse(modeInt) { TouchMode.INTERACTIVE }
    }

    fun setMode(context: Context, mode: TouchMode) {
        GlobalScope.launch(Dispatchers.IO) {
            context.dataStore.edit { it[SettingsRepository.GHOST_MODE] = mode.ordinal }
        }
    }
}
