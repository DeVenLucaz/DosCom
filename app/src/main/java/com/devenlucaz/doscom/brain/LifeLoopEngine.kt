// Required Notice: Copyright (c) 2026 Pruthvi Patole (DeVenLucaz) — Spark Core SNN v3.2.0 (https://github.com/DeVenLucaz/DosCom)
// Licensed under the PolyForm Noncommercial License 1.0.0 (see LICENSE-AI-CORE.md).
package com.devenlucaz.doscom.brain

import kotlin.math.roundToInt
import kotlin.random.Random

enum class LifeArc(
    val title: String,
    val emoji: String,
    val preferredCategory: Int,
    val paceScale: Float
) {
    COZY_EVENING("Cozy Evening", "🌙", DosCombrain.CAT_CHILL, 0.84f),
    CURIOUS_EXPLORER("Curious Explorer", "🔍", DosCombrain.CAT_TOY, 1.05f),
    QUIET_FOCUS("Quiet Focus", "🎯", DosCombrain.CAT_CHILL, 0.78f),
    PLAYFUL_BEZEL("Playful Bezel", "⚡", DosCombrain.CAT_MAGIC, 1.18f)
}

/**
 * Sustains cohesive 10–25 minute mood & activity arcs instead of whipping
 * between random disconnected behaviors on every wander tick.
 */
object LifeLoopEngine {

    private val lock = Any()

    @Volatile
    var currentArc: LifeArc = LifeArc.CURIOUS_EXPLORER
        private set

    private var arcExpiresAtMs: Long = 0L

    fun evaluateArc(
        hour: Int,
        isCharging: Boolean,
        isQuietApp: Boolean,
        snapshot: GroomingSnapshot,
        nowMs: Long = System.currentTimeMillis(),
        roll: Float = Random.nextFloat()
    ): LifeArc = synchronized(lock) {
        if (nowMs < arcExpiresAtMs && !(isQuietApp && currentArc == LifeArc.PLAYFUL_BEZEL)) {
            return@synchronized currentArc
        }

        val isNight = hour >= 22 || hour < 6
        val next = when {
            isQuietApp || snapshot.shyness >= 0.56f -> LifeArc.QUIET_FOCUS
            isNight || snapshot.energy < 0.30f -> LifeArc.COZY_EVENING
            snapshot.trust >= 0.68f && snapshot.energy >= 0.62f && (isCharging || roll < 0.52f) ->
                LifeArc.PLAYFUL_BEZEL
            else -> LifeArc.CURIOUS_EXPLORER
        }
        currentArc = next
        val durationMin = 10 + (roll * 15f).roundToInt().coerceIn(0, 15)
        arcExpiresAtMs = nowMs + durationMin * 60_000L
        next
    }

    /**
     * Blends the current sustained LifeArc gently with SNN brain choice (~25% arc bias
     * unless in quiet/shy safety states) so personality stays legible over 10–25 minutes.
     */
    fun nudgeCategory(
        brainCategory: Int,
        isQuietApp: Boolean,
        hasHomeCorner: Boolean,
        roll: Float = Random.nextFloat()
    ): Int = synchronized(lock) {
        if (isQuietApp) {
            return@synchronized if (hasHomeCorner && roll < 0.45f) DosCombrain.CAT_HOME_NAP else DosCombrain.CAT_CHILL
        }
        return@synchronized when {
            currentArc == LifeArc.COZY_EVENING && hasHomeCorner && roll < 0.28f -> DosCombrain.CAT_HOME_NAP
            roll < 0.26f -> currentArc.preferredCategory
            else -> brainCategory
        }
    }

    fun getArcPaceMultiplier(): Float = currentArc.paceScale

    fun currentArcSummary(): String = "${currentArc.title} ${currentArc.emoji}"

    fun resetForTest() = synchronized(lock) {
        currentArc = LifeArc.CURIOUS_EXPLORER
        arcExpiresAtMs = 0L
    }
}
