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

object ModeManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var cachedMode: CompanionMode? = null

    @Volatile
    private var observerStarted = false

    fun warmup(context: Context) {
        val appContext = context.applicationContext
        if (observerStarted) return
        synchronized(this) {
            if (observerStarted) return
            observerStarted = true
            scope.launch {
                appContext.dataStore.data.collect { prefs ->
                    val modeString = prefs[SettingsRepository.COMPANION_MODE] ?: CompanionMode.ALIVE.name
                    cachedMode = parseMode(modeString)
                }
            }
        }
    }

    fun getMode(context: Context): CompanionMode {
        cachedMode?.let { return it }
        val appContext = context.applicationContext
        warmup(appContext)
        val modeString = runBlocking(Dispatchers.IO) {
            appContext.dataStore.data.first()[SettingsRepository.COMPANION_MODE] ?: CompanionMode.ALIVE.name
        }
        return parseMode(modeString).also { cachedMode = it }
    }

    fun setMode(context: Context, mode: CompanionMode) {
        val appContext = context.applicationContext
        cachedMode = mode
        scope.launch {
            appContext.dataStore.edit { it[SettingsRepository.COMPANION_MODE] = mode.name }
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

    private fun parseMode(modeString: String?): CompanionMode {
        return try {
            CompanionMode.valueOf(modeString ?: CompanionMode.ALIVE.name)
        } catch (_: IllegalArgumentException) {
            CompanionMode.ALIVE
        }
    }
}
