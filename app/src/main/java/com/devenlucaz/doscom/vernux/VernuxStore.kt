// Required Notice: Copyright (c) 2026 Pruthvi Patole (DeVenLucaz) — DosCom-Vernux v1.0.0 (https://github.com/DeVenLucaz/DosCom)
// Licensed under the PolyForm Noncommercial License 1.0.0 (see LICENSE-AI-CORE.md).
package com.devenlucaz.doscom.vernux

import android.content.Context
import com.devenlucaz.doscom.brain.BrainInput
import com.devenlucaz.doscom.brain.BrainManager
import com.devenlucaz.doscom.brain.PersonalityEvent
import com.devenlucaz.doscom.brain.PersonalityGrowth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

/**
 * Android singleton hosting the live [VernuxEngine], persisting learned slang and
 * user talking-style strictly inside private `context.filesDir`, and linking outcomes
 * two-ways with Spark Core ([BrainManager] & [PersonalityGrowth]).
 */
object VernuxStore {
    private const val PHRASES_FILE = "vernux_phrases.json"
    private const val STYLE_FILE = "vernux_style.json"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val phraseMemory = PersonalPhraseMemory()
    val styleMemory = UserStyleMemory()
    val engine = VernuxEngine(phraseMemory, styleMemory)

    @Volatile
    private var initialized = false

    fun warmup(context: Context) {
        if (initialized) return
        val appContext = context.applicationContext
        scope.launch { init(appContext) }
    }

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val dir = context.applicationContext.filesDir
            phraseMemory.loadFromFile(File(dir, PHRASES_FILE))
            styleMemory.loadFromFile(File(dir, STYLE_FILE))
            initialized = true
        }
    }

    fun saveAsync(context: Context) {
        val dir = context.applicationContext.filesDir
        scope.launch {
            phraseMemory.saveToFile(File(dir, PHRASES_FILE))
            styleMemory.saveToFile(File(dir, STYLE_FILE))
        }
    }

    /**
     * Records a user interaction into [UserStyleMemory] and feeds a gentle
     * reward/growth signal back into Spark Core ([DosCombrain] + [PersonalityGrowth]).
     */
    fun recordOutcomeAndSyncBrain(
        context: Context,
        rawQuery: String,
        wasCommand: Boolean,
        brainOutputIndex: Int = -1,
        reward: Float = 0.45f
    ) {
        val appContext = context.applicationContext
        init(appContext)
        val signal = engine.observeStyle(rawQuery, wasCommand)
        if (signal.playfulDelta >= 0.08f) {
            PersonalityGrowth.record(PersonalityEvent.TOY_PLAYED, appContext)
        } else if (signal.curiousDelta >= 0.05f) {
            PersonalityGrowth.record(PersonalityEvent.IDLE_OBSERVED, appContext)
        }
        saveAsync(appContext)

        if (wasCommand && brainOutputIndex in 0..21) {
            scope.launch {
                BrainManager.init(appContext)
                val inputs = BrainInput.buildInputs(appContext)
                BrainManager.brain.learn(inputs, intArrayOf(brainOutputIndex), reward = reward, epochs = 8)
                BrainManager.saveDebounced(appContext)
            }
        }
    }

    fun learnAliasAndSave(context: Context, originalQuery: String, pattern: IntentPattern): Boolean {
        val appContext = context.applicationContext
        init(appContext)
        val entry = engine.confirmSuggestion(originalQuery, pattern)
        if (entry != null) {
            saveAsync(appContext)
            return true
        }
        return false
    }

    fun getStatusSummary(): String {
        return "${styleMemory.getSummary()} · ${phraseMemory.getSummary()}"
    }

    fun reset(context: Context) {
        val appContext = context.applicationContext
        synchronized(this) {
            engine.reset()
            File(appContext.filesDir, PHRASES_FILE).delete()
            File(appContext.filesDir, STYLE_FILE).delete()
            initialized = true
        }
    }
}
