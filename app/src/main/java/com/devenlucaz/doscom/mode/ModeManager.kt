package com.devenlucaz.doscom.mode

import android.content.Context
import androidx.datastore.preferences.core.edit
import com.devenlucaz.doscom.data.SettingsRepository
import com.devenlucaz.doscom.data.dataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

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

    /**
     * Non-blocking main-thread-safe mode lookup. Cold-boot warmup runs asynchronously
     * in Application.onCreate while CompanionOverlayService also observes `companionMode` Flow.
     */
    fun getMode(context: Context): CompanionMode {
        cachedMode?.let { return it }
        warmup(context.applicationContext)
        return cachedMode ?: CompanionMode.ALIVE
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
