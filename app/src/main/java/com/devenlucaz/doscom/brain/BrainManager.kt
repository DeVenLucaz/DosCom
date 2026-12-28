// Required Notice: Copyright (c) 2026 Pruthvi Patole (DeVenLucaz) — Spark Core SNN v3.2.0 (https://github.com/DeVenLucaz/DosCom)
// Licensed under the PolyForm Noncommercial License 1.0.0 (see LICENSE-AI-CORE.md).
package com.devenlucaz.doscom.brain

import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

object BrainManager {
    val brain = DosCombrain()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private const val SAVE_DEBOUNCE_MS = 30_000L

    @Volatile
    private var isInitialized = false

    @Volatile
    private var lastSavedMs = 0L

    @Volatile
    private var pendingSaveJob: Job? = null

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
     * Debounces writing `brain.json` to flash storage while guaranteeing dirty weights
     * flush after [SAVE_DEBOUNCE_MS] so updates inside the window are never lost.
     */
    fun saveDebounced(context: Context) {
        val appContext = context.applicationContext
        val now = SystemClock.uptimeMillis()
        if (!brain.isDirty) return
        val elapsed = now - lastSavedMs
        if (lastSavedMs == 0L || elapsed >= SAVE_DEBOUNCE_MS) {
            pendingSaveJob?.cancel()
            pendingSaveJob = null
            lastSavedMs = now
            brain.save(appContext)
        } else if (pendingSaveJob?.isActive != true) {
            val delayMs = (SAVE_DEBOUNCE_MS - elapsed).coerceIn(500L, SAVE_DEBOUNCE_MS)
            pendingSaveJob = scope.launch {
                delay(delayMs)
                if (brain.isDirty) {
                    lastSavedMs = SystemClock.uptimeMillis()
                    brain.save(appContext)
                }
            }
        }
    }

    fun flushNow(context: Context) {
        pendingSaveJob?.cancel()
        pendingSaveJob = null
        if (!isInitialized && !brain.isDirty) return
        if (brain.isDirty) {
            brain.save(context.applicationContext)
            lastSavedMs = SystemClock.uptimeMillis()
        }
    }
}
