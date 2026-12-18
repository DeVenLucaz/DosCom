package com.devenlucaz.doscom.mode

import android.content.Context
import androidx.datastore.preferences.core.edit
import com.devenlucaz.doscom.data.SettingsRepository
import com.devenlucaz.doscom.data.dataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

enum class TouchMode { INTERACTIVE, SEMI_GHOST, FULL_GHOST }

object TouchModeManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var cachedMode: TouchMode? = null

    fun warmup(context: Context) {
        val appContext = context.applicationContext
        scope.launch {
            val modeInt = appContext.dataStore.data.first()[SettingsRepository.GHOST_MODE] ?: 0
            if (cachedMode == null) {
                cachedMode = TouchMode.values().getOrElse(modeInt) { TouchMode.INTERACTIVE }
            }
        }
    }

    fun getMode(context: Context): TouchMode {
        cachedMode?.let { return it }
        val appContext = context.applicationContext
        val modeInt = runBlocking(Dispatchers.IO) {
            appContext.dataStore.data.first()[SettingsRepository.GHOST_MODE] ?: 0
        }
        return TouchMode.values().getOrElse(modeInt) { TouchMode.INTERACTIVE }.also { cachedMode = it }
    }

    fun setMode(context: Context, mode: TouchMode) {
        val appContext = context.applicationContext
        cachedMode = mode
        scope.launch {
            appContext.dataStore.edit { it[SettingsRepository.GHOST_MODE] = mode.ordinal }
        }
    }
}
