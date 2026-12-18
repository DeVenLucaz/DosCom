package com.devenlucaz.doscom.personality

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import com.devenlucaz.doscom.data.dataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlin.math.abs

object EmotionalMemory {
    private val KEY_SENTIMENT = floatPreferencesKey("sentiment_score")
    private val KEY_LAST_TICK = longPreferencesKey("last_decay_tick")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var currentSentiment: Float = 0.0f

    @Volatile
    private var initialized = false

    fun warmup(context: Context) {
        val appContext = context.applicationContext
        if (initialized) return
        scope.launch {
            loadInternal(appContext)
        }
    }

    private suspend fun loadInternal(appContext: Context) {
        val prefs = appContext.dataStore.data.first()
        synchronized(this) {
            if (initialized) return
            currentSentiment = prefs[KEY_SENTIMENT] ?: 0.0f
            val lastTick = prefs[KEY_LAST_TICK] ?: 0L
            val now = System.currentTimeMillis()
            val oneDayMs = 24 * 60 * 60 * 1000L

            if (lastTick == 0L) {
                scope.launch {
                    appContext.dataStore.edit { it[KEY_LAST_TICK] = now }
                }
            } else if (now - lastTick > oneDayMs) {
                val daysElapsed = ((now - lastTick) / oneDayMs).toInt().coerceAtMost(365)
                repeat(daysElapsed) {
                    currentSentiment *= 0.9f
                }
                if (abs(currentSentiment) < 0.01f) {
                    currentSentiment = 0.0f
                }
                val decayed = currentSentiment
                scope.launch {
                    appContext.dataStore.edit { p ->
                        p[KEY_SENTIMENT] = decayed
                        p[KEY_LAST_TICK] = now
                    }
                }
            }
            initialized = true
        }
    }

    private fun initIfNeeded(context: Context) {
        if (initialized) return
        val appContext = context.applicationContext
        runBlocking(Dispatchers.IO) {
            loadInternal(appContext)
        }
    }

    fun recordPositive(context: Context, weight: Float = 0.1f) {
        initIfNeeded(context)
        synchronized(this) {
            currentSentiment = (currentSentiment + weight).coerceAtMost(1.0f)
        }
        save(context)
    }

    fun recordNegative(context: Context, weight: Float = 0.05f) {
        initIfNeeded(context)
        synchronized(this) {
            currentSentiment = (currentSentiment - weight).coerceAtLeast(-1.0f)
        }
        save(context)
    }

    fun getSentiment(context: Context): Float {
        initIfNeeded(context)
        return currentSentiment
    }

    fun getEffectMultiplier(context: Context): Float {
        val sentiment = getSentiment(context)
        // map -1.0..1.0 to 0.5..1.5
        return 1.0f + (sentiment * 0.5f)
    }

    fun reset(context: Context) {
        val appContext = context.applicationContext
        synchronized(this) {
            currentSentiment = 0.0f
            initialized = true
        }
        scope.launch {
            appContext.dataStore.edit {
                it[KEY_SENTIMENT] = 0.0f
                it[KEY_LAST_TICK] = System.currentTimeMillis()
            }
        }
    }

    private fun save(context: Context) {
        val appContext = context.applicationContext
        val snapshot = currentSentiment
        scope.launch {
            appContext.dataStore.edit { it[KEY_SENTIMENT] = snapshot }
        }
    }
}
