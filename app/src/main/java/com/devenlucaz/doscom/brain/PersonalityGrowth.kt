// Required Notice: Copyright (c) 2026 Pruthvi Patole (DeVenLucaz) — Spark Core SNN v3.2.0 (https://github.com/DeVenLucaz/DosCom)
// Licensed under the PolyForm Noncommercial License 1.0.0 (see LICENSE-AI-CORE.md).
package com.devenlucaz.doscom.brain

import android.content.Context
import androidx.datastore.preferences.core.edit
import com.devenlucaz.doscom.data.SettingsRepository
import com.devenlucaz.doscom.data.dataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

enum class PersonalityType { EXPLORER, PLAYFUL, CURIOUS, TALKATIVE }
enum class PersonalityEvent { DISCOVERY_FOUND, TOY_PLAYED, IDLE_OBSERVED, CHAT_INITIATED }

object PersonalityGrowth {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile private var explorerWeight = 1.0f
    @Volatile private var playfulWeight = 1.0f
    @Volatile private var curiousWeight = 1.0f
    @Volatile private var talkativeWeight = 1.0f
    @Volatile private var initialized = false

    fun warmup(context: Context) {
        if (initialized) return
        val appContext = context.applicationContext
        scope.launch {
            val raw = appContext.dataStore.data.first()[SettingsRepository.PERSONALITY_WEIGHTS]
            synchronized(this@PersonalityGrowth) {
                if (initialized) return@synchronized
                if (!raw.isNullOrBlank()) {
                    val parts = raw.split(",")
                    if (parts.size == 4) {
                        explorerWeight = parts[0].toFloatOrNull() ?: 1.0f
                        playfulWeight = parts[1].toFloatOrNull() ?: 1.0f
                        curiousWeight = parts[2].toFloatOrNull() ?: 1.0f
                        talkativeWeight = parts[3].toFloatOrNull() ?: 1.0f
                    }
                }
                initialized = true
            }
        }
    }

    fun getDominantType(): PersonalityType {
        var maxWeight = explorerWeight
        var dominant = PersonalityType.EXPLORER

        if (playfulWeight > maxWeight) { maxWeight = playfulWeight; dominant = PersonalityType.PLAYFUL }
        if (curiousWeight > maxWeight) { maxWeight = curiousWeight; dominant = PersonalityType.CURIOUS }
        if (talkativeWeight > maxWeight) { dominant = PersonalityType.TALKATIVE }

        return dominant
    }

    fun getNormalizedWeights(): FloatArray = synchronized(this) {
        val peak = maxOf(explorerWeight, playfulWeight, curiousWeight, talkativeWeight, 1.0f)
        floatArrayOf(
            (explorerWeight / peak).coerceIn(0f, 1f),
            (playfulWeight / peak).coerceIn(0f, 1f),
            (curiousWeight / peak).coerceIn(0f, 1f),
            (talkativeWeight / peak).coerceIn(0f, 1f)
        )
    }

    fun getSummary(): String = synchronized(this) {
        val dom = getDominantType().name.lowercase().replaceFirstChar { it.uppercase() }
        "$dom (Exp ${"%.1f".format(explorerWeight)} · Play ${"%.1f".format(playfulWeight)} · Cur ${"%.1f".format(curiousWeight)} · Talk ${"%.1f".format(talkativeWeight)})"
    }

    fun record(event: PersonalityEvent, context: Context? = null) {
        synchronized(this) {
            when (event) {
                PersonalityEvent.DISCOVERY_FOUND -> explorerWeight = (explorerWeight + 0.1f).coerceAtMost(100f)
                PersonalityEvent.TOY_PLAYED -> playfulWeight = (playfulWeight + 0.1f).coerceAtMost(100f)
                PersonalityEvent.IDLE_OBSERVED -> curiousWeight = (curiousWeight + 0.1f).coerceAtMost(100f)
                PersonalityEvent.CHAT_INITIATED -> talkativeWeight = (talkativeWeight + 0.1f).coerceAtMost(100f)
            }
        }
        context?.let { save(it) }
    }

    fun reset(context: Context) {
        val appContext = context.applicationContext
        synchronized(this) {
            explorerWeight = 1.0f
            playfulWeight = 1.0f
            curiousWeight = 1.0f
            talkativeWeight = 1.0f
            initialized = true
        }
        scope.launch {
            appContext.dataStore.edit { it.remove(SettingsRepository.PERSONALITY_WEIGHTS) }
        }
    }

    private fun save(context: Context) {
        val appContext = context.applicationContext
        val snapshot = synchronized(this) {
            "$explorerWeight,$playfulWeight,$curiousWeight,$talkativeWeight"
        }
        scope.launch {
            appContext.dataStore.edit { it[SettingsRepository.PERSONALITY_WEIGHTS] = snapshot }
        }
    }
}
