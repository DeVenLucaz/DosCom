// Required Notice: Copyright (c) 2026 Pruthvi Patole (DeVenLucaz) — Spark Core SNN v3.2.0 (https://github.com/DeVenLucaz/DosCom)
// Licensed under the PolyForm Noncommercial License 1.0.0 (see LICENSE-AI-CORE.md).
package com.devenlucaz.doscom.brain

import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

object BrainManager {
    val brain = DosCombrain()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private const val SAVE_DEBOUNCE_MS = 30_000L

    @Volatile
    private var isInitialized = false

    @Volatile
    private var lastSavedMs = 0L

    fun init(context: Context) {
        if (isInitialized) return
        synchronized(this) {
            if (isInitialized) return
            if (!brain.load(context.applicationContext)) {
                brain.reset(context.applicationContext)
            }
            isInitialized = true
        }
    }

    fun initAsync(context: Context) {
        if (isInitialized) return
        val appContext = context.applicationContext
        scope.launch {
            init(appContext)
        }
    }

    /**
     * Debounces writing `brain.json` to flash storage so frequent Phase 10 learning
     * across wander/touch/speech never hammers the disk.
     */
    fun saveDebounced(context: Context) {
        val now = SystemClock.uptimeMillis()
        if (!brain.isDirty) return
        if (now - lastSavedMs >= SAVE_DEBOUNCE_MS) {
            lastSavedMs = now
            brain.save(context.applicationContext)
        }
    }

    fun flushNow(context: Context) {
        if (!isInitialized && !brain.isDirty) return
        if (brain.isDirty) {
            brain.save(context.applicationContext)
            lastSavedMs = SystemClock.uptimeMillis()
        }
    }
}
