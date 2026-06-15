package com.devenlucaz.doscom.personality

import android.content.Context
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import com.devenlucaz.doscom.data.dataStore

object EmotionalMemory {
    private val KEY_SENTIMENT = floatPreferencesKey("sentiment_score")
    private val KEY_LAST_TICK = longPreferencesKey("last_decay_tick")

    private var currentSentiment: Float = 0.0f
    private var initialized = false

    private fun initIfNeeded(context: Context) {
        if (!initialized) {
            currentSentiment = runBlocking { context.dataStore.data.first()[KEY_SENTIMENT] ?: 0.0f }
            applyDailyDecay(context)
            initialized = true
        }
    }

    private fun applyDailyDecay(context: Context) {
        val lastTick = runBlocking { context.dataStore.data.first()[KEY_LAST_TICK] ?: 0L }
        val now = System.currentTimeMillis()
        val oneDayMs = 24 * 60 * 60 * 1000L
        
        if (now - lastTick > oneDayMs) {
            val daysElapsed = ((now - lastTick) / oneDayMs).toInt()
            for (i in 0 until daysElapsed) {
                currentSentiment *= 0.9f // Natural decay towards 0
            }
            if (Math.abs(currentSentiment) < 0.01f) {
                currentSentiment = if (currentSentiment > 0) 0.01f else -0.01f
            }
            GlobalScope.launch(Dispatchers.IO) {
                context.dataStore.edit { prefs ->
                    prefs[KEY_SENTIMENT] = currentSentiment
                    prefs[KEY_LAST_TICK] = now
                }
            }
        }
    }

    fun recordPositive(context: Context, weight: Float = 0.1f) {
        initIfNeeded(context)
        currentSentiment = (currentSentiment + weight).coerceAtMost(1.0f)
        save(context)
    }

    fun recordNegative(context: Context, weight: Float = 0.05f) {
        initIfNeeded(context)
        currentSentiment = (currentSentiment - weight).coerceAtLeast(-1.0f)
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

    private fun save(context: Context) {
        GlobalScope.launch(Dispatchers.IO) {
            context.dataStore.edit { it[KEY_SENTIMENT] = currentSentiment }
        }
    }
}
