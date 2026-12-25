package com.devenlucaz.doscom.animation

import com.devenlucaz.doscom.brain.AutonomyModel
import com.devenlucaz.doscom.brain.CompanionPacePreset

/**
 * Pure-JVM policy for Sleep Timer option mapping, autonomous nap gating,
 * and stuck sleep-preparation failsafe recovery.
 */
object SleepTimerPolicy {
    const val SLEEP_PREP_TIMEOUT_MS = 12_000L
    const val THRESHOLD_CACHE_TTL_MS = 3_000L

    fun positionToBaseMs(position: Int): Long = when (position) {
        0 -> 60_000L
        1 -> 5 * 60_000L
        2 -> 10 * 60_000L
        3 -> Long.MAX_VALUE
        else -> 5 * 60_000L
    }

    /**
     * When Sleep Timer is set to "Never" (Long.MAX_VALUE), spontaneous idle/Book naps
     * must not force DosCom asleep; only explicit user commands ("take a nap", "bedtime")
     * override the Never setting.
     */
    fun canTriggerBookNap(
        baseTimerMs: Long,
        explicitUserCommand: Boolean,
        isSleeping: Boolean,
        isPreparingSleep: Boolean
    ): Boolean {
        if (isSleeping || isPreparingSleep) return false
        if (!explicitUserCommand && baseTimerMs == Long.MAX_VALUE) return false
        return true
    }

    /**
     * Returns true if sleep preparation (walking to edge bezel before sleeping)
     * exceeded SLEEP_PREP_TIMEOUT_MS without completing or cancelling.
     */
    fun isPreparationTimedOut(
        isPreparingSleep: Boolean,
        prepStartedAtMs: Long,
        nowMs: Long
    ): Boolean {
        if (!isPreparingSleep || prepStartedAtMs <= 0L) return false
        return (nowMs - prepStartedAtMs) >= SLEEP_PREP_TIMEOUT_MS
    }

    /**
     * Computes effective sleep timeout for the frame loop:
     * - Preserves Long.MAX_VALUE ("Never") unconditionally.
     * - Keeps short 1-minute selections within 50s..70s so user timer expectations match.
     * - Delegates longer timers (5m / 10m) to AutonomyModel energy/time/pace scaling.
     */
    fun computeEffectiveSleepMs(
        model: AutonomyModel,
        baseTimerMs: Long,
        isCharging: Boolean,
        hour: Int,
        preset: CompanionPacePreset
    ): Long {
        if (baseTimerMs == Long.MAX_VALUE) return Long.MAX_VALUE
        val scaled = model.effectiveSleepTimerMs(baseTimerMs, isCharging, hour, preset)
        return if (baseTimerMs <= 60_000L) {
            scaled.coerceIn(50_000L, 70_000L)
        } else {
            scaled
        }
    }
}
