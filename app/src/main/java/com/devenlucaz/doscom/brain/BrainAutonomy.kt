// Required Notice: Copyright (c) 2026 Pruthvi Patole (DeVenLucaz) — Spark Core SNN v3.2.0 (https://github.com/DeVenLucaz/DosCom)
// Licensed under the PolyForm Noncommercial License 1.0.0 (see LICENSE-AI-CORE.md).
package com.devenlucaz.doscom.brain

import android.content.Context
import androidx.datastore.preferences.core.edit
import com.devenlucaz.doscom.animation.WanderBounds
import com.devenlucaz.doscom.animation.WanderPlan
import com.devenlucaz.doscom.data.SettingsRepository
import com.devenlucaz.doscom.data.dataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.random.Random

enum class GroomingEvent {
    HEADPAT,
    WARM_CHAT,
    DISCOVERY_PRAISED,
    TOY_ENJOYED,
    VERNUX_COMMAND,
    SHOO_DISMISS,
    HARD_BONK,
    NEGATIVE_REACTION,
    SLEEP_RESTED,
    CHARGING_BOOST,
    LONG_NEGLECT_TICK
}

enum class TapDisposition {
    WARM_CHEER,
    FRIENDLY_WAVE,
    SHY_TILT
}

enum class PlayfulChoice {
    NONE,
    PEEK_A_BOO,
    BUDDY_TWIN
}

enum class CompanionPacePreset(
    val displayLabel: String,
    val delayScale: Float,
    val sleepTimerScale: Float
) {
    PLAYFUL("Shimeji Playful", 0.70f, 1.20f),
    BALANCED("Balanced", 1.00f, 1.00f),
    CALM("Calm Desk Pet", 1.45f, 0.80f)
}

data class GroomingSnapshot(
    val trust: Float,
    val energy: Float,
    val curiosity: Float,
    val shyness: Float,
    val recentChoices: List<String>
)

/**
 * Pure-Kotlin Brain Autonomy & Grooming Policy engine.
 * Keeps DosCom's body skills built-in while handing behavior choices & temperament
 * to explicit grooming state + DosCombrain's learned leanings.
 * Hard safety rules & direct Vernux commands always override autonomy.
 */
class AutonomyModel {
    private val lock = Any()

    var trust: Float = 0.55f
        private set
    var energy: Float = 0.78f
        private set
    var curiosity: Float = 0.60f
        private set
    var shyness: Float = 0.18f
        private set

    private val recentChoices = ArrayList<String>(4)

    fun snapshot(): GroomingSnapshot = synchronized(lock) {
        GroomingSnapshot(trust, energy, curiosity, shyness, recentChoices.toList())
    }

    fun recordChoice(summary: String) = synchronized(lock) {
        if (recentChoices.lastOrNull() == summary) return@synchronized
        recentChoices.add(summary)
        while (recentChoices.size > 3) {
            recentChoices.removeAt(0)
        }
    }

    fun recordEvent(event: GroomingEvent) = synchronized(lock) {
        when (event) {
            GroomingEvent.HEADPAT -> {
                trust += 0.07f
                shyness -= 0.08f
                curiosity += 0.02f
            }
            GroomingEvent.WARM_CHAT -> {
                trust += 0.03f
                shyness -= 0.04f
                curiosity += 0.04f
            }
            GroomingEvent.DISCOVERY_PRAISED -> {
                trust += 0.06f
                curiosity += 0.07f
                shyness -= 0.05f
            }
            GroomingEvent.TOY_ENJOYED -> {
                trust += 0.02f
                curiosity += 0.04f
                energy -= 0.03f
            }
            GroomingEvent.VERNUX_COMMAND -> {
                trust += 0.02f
                curiosity += 0.03f
            }
            GroomingEvent.SHOO_DISMISS -> {
                trust -= 0.06f
                shyness += 0.10f
            }
            GroomingEvent.HARD_BONK -> {
                trust -= 0.05f
                shyness += 0.12f
                energy -= 0.04f
            }
            GroomingEvent.NEGATIVE_REACTION -> {
                trust -= 0.07f
                shyness += 0.11f
            }
            GroomingEvent.SLEEP_RESTED -> {
                energy += 0.18f
                shyness -= 0.05f
                trust += 0.015f
            }
            GroomingEvent.CHARGING_BOOST -> {
                energy += 0.14f
            }
            GroomingEvent.LONG_NEGLECT_TICK -> {
                trust -= 0.015f
                shyness += 0.03f
                energy += 0.04f
            }
        }
        clampTraits()
    }

    private fun clampTraits() {
        trust = trust.coerceIn(0.10f, 1.0f)
        energy = energy.coerceIn(0.10f, 1.0f)
        curiosity = curiosity.coerceIn(0.15f, 1.0f)
        shyness = shyness.coerceIn(0.0f, 0.85f)
    }

    fun chooseTapReaction(): TapDisposition = synchronized(lock) {
        when {
            shyness >= 0.52f -> TapDisposition.SHY_TILT
            trust >= 0.72f && shyness < 0.30f -> TapDisposition.WARM_CHEER
            else -> TapDisposition.FRIENDLY_WAVE
        }
    }

    fun planWander(
        bounds: WanderBounds,
        currentX: Int,
        brainCategory: Int,
        isSilentMode: Boolean,
        hour: Int,
        isCharging: Boolean,
        unitRoll1: Float = Random.nextFloat(),
        unitRoll2: Float = Random.nextFloat(),
        preset: CompanionPacePreset = CompanionPacePreset.BALANCED
    ): WanderPlan = synchronized(lock) {
        val safeMin = bounds.safeMinX
        val safeMax = max(safeMin + 2, bounds.safeMaxX)
        val span = (safeMax - safeMin).coerceAtLeast(2)
        val isNight = hour >= 22 || hour < 6
        val effectiveEnergy = (energy - if (isNight && !isCharging) 0.12f else 0f).coerceIn(0.05f, 1f)

        if (isSilentMode) {
            val edgeTarget = if (currentX < (safeMin + safeMax) / 2) safeMin else safeMax
            val jitter = (span * 0.14f * unitRoll1).roundToInt()
            val dest = if (edgeTarget == safeMin) safeMin + jitter else safeMax - jitter
            recordChoice("Tiptoeing near edge (Silent mode)")
            return@synchronized WanderPlan(dest.coerceIn(safeMin, safeMax), "Sneaking", 32f)
        }

        // High shyness: hugs outer left/right edge zone, avoids spotlight center
        if (shyness >= 0.52f) {
            val stayLeft = if (currentX != 0) currentX < (safeMin + safeMax) / 2 else unitRoll2 < 0.5f
            val cornerOffset = (span * 0.22f * unitRoll1).roundToInt()
            val dest = if (stayLeft) safeMin + cornerOffset else safeMax - cornerOffset
            val useSneak = shyness >= 0.68f
            recordChoice("Keeping shy near edge (shyness ${(shyness * 100).toInt()}%)")
            return@synchronized WanderPlan(
                dest.coerceIn(safeMin, safeMax),
                if (useSneak) "Sneaking" else "Walking_A",
                if (useSneak) 34f else 44f
            )
        }

        // Tired or Calm Desk Pet gentle mode: takes short, calm strolls nearby
        if (effectiveEnergy < 0.28f || brainCategory == DosCombrain.CAT_HOME_NAP ||
            (preset == CompanionPacePreset.CALM && unitRoll2 > 0.35f)
        ) {
            val delta = ((unitRoll1 - 0.5f) * span * 0.36f).roundToInt()
            val dest = (currentX + delta).coerceIn(safeMin, safeMax)
            recordChoice(if (preset == CompanionPacePreset.CALM) "Calm desk stroll" else "Strolling gently (energy ${(energy * 100).toInt()}%)")
            return@synchronized WanderPlan(dest, "Walking_A", 46f)
        }

        // High energetic + curious + trusting mood: occasional autonomous bezel climb & ceiling crawl
        val climbChanceBoost = if (preset == CompanionPacePreset.PLAYFUL) 0.48f else 0.35f
        if (preset != CompanionPacePreset.CALM && shyness < 0.45f && effectiveEnergy >= 0.72f &&
            curiosity >= 0.65f && trust >= 0.55f && unitRoll1 >= 0.78f && unitRoll2 < climbChanceBoost
        ) {
            val mid = (safeMin + safeMax) / 2
            val dest = if (currentX < mid) safeMax else safeMin
            recordChoice("Climbing bezel & ceiling! (${(effectiveEnergy * 100).toInt()}% energy)")
            return@synchronized WanderPlan(dest.coerceIn(safeMin, safeMax), "Crawling", 44f, destY = bounds.topY)
        }

        // Warm & playful + strong energy/magic/toy lean: dashes briskly across center stage
        val playfulBoost = (if (brainCategory == DosCombrain.CAT_MAGIC || brainCategory == DosCombrain.CAT_TOY) 0.25f else 0f) +
            (if (preset == CompanionPacePreset.PLAYFUL) 0.22f else 0f)
        if (preset != CompanionPacePreset.CALM && trust >= 0.66f && effectiveEnergy >= 0.48f && (unitRoll2 < 0.45f + playfulBoost)) {
            val dest = (safeMin + (span * 0.12f) + unitRoll1 * (span * 0.76f)).roundToInt()
            val runAnim = if (unitRoll1 < 0.55f) "Running_A" else "Running_B"
            recordChoice("Zooming playfully (trust ${(trust * 100).toInt()}%)")
            return@synchronized WanderPlan(dest.coerceIn(safeMin, safeMax), runAnim, if (runAnim == "Running_B") 118f else 112f)
        }

        // Curious exploration across varied natural walk gaits
        val dest = (safeMin + unitRoll1 * span).roundToInt()
        val walkAnim = when {
            unitRoll2 < 0.45f -> "Walking_A"
            unitRoll2 < 0.75f -> "Walking_B"
            else -> "Walking_C"
        }
        recordChoice("Exploring screen (curiosity ${(curiosity * 100).toInt()}%)")
        return@synchronized WanderPlan(dest.coerceIn(safeMin, safeMax), walkAnim, if (walkAnim == "Walking_C") 62f else 56f)
    }

    fun nextWanderDelayMs(
        isQuiet: Boolean,
        roll: Float = Random.nextFloat(),
        preset: CompanionPacePreset = CompanionPacePreset.BALANCED
    ): Long = synchronized(lock) {
        val baseMin: Long
        val baseMax: Long
        when {
            isQuiet || shyness >= 0.55f || energy < 0.28f -> {
                baseMin = 50_000L
                baseMax = 105_000L
            }
            curiosity >= 0.70f && energy >= 0.55f -> {
                baseMin = 24_000L
                baseMax = 58_000L
            }
            else -> {
                baseMin = 32_000L
                baseMax = 80_000L
            }
        }
        val raw = baseMin + ((baseMax - baseMin) * roll.coerceIn(0f, 1f)).toLong()
        (raw * preset.delayScale).toLong().coerceIn(15_000L, 160_000L)
    }

    fun effectiveSleepTimerMs(
        baseTimerMs: Long,
        isCharging: Boolean,
        hour: Int,
        preset: CompanionPacePreset = CompanionPacePreset.BALANCED
    ): Long = synchronized(lock) {
        if (baseTimerMs == Long.MAX_VALUE) return@synchronized Long.MAX_VALUE
        val isNight = hour >= 22 || hour < 6
        val mult = when {
            energy < 0.28f && !isCharging -> 0.65f
            isNight && !isCharging -> 0.75f
            shyness >= 0.60f -> 0.80f
            energy >= 0.78f && (curiosity >= 0.65f || isCharging) -> 1.28f
            else -> 1.0f
        }
        (baseTimerMs * mult * preset.sleepTimerScale).toLong().coerceAtLeast(45_000L)
    }

    fun evaluatePlayfulEvent(
        isBirthday: Boolean,
        isPlayfulMood: Boolean,
        brainCategory: Int,
        roll: Float
    ): PlayfulChoice = synchronized(lock) {
        val magicOrToyBoost = if (brainCategory == DosCombrain.CAT_MAGIC || brainCategory == DosCombrain.CAT_TOY) 0.025f else 0f
        val twinThreshold = when {
            isBirthday || isPlayfulMood -> 0.06f + magicOrToyBoost
            trust >= 0.72f && energy >= 0.55f && shyness < 0.35f -> 0.05f + magicOrToyBoost
            else -> 0.0f
        }
        if (roll < twinThreshold) {
            recordChoice("Playful twin spark (trust ${(trust * 100).toInt()}%)")
            return@synchronized PlayfulChoice.BUDDY_TWIN
        }
        val peekChance = if (shyness >= 0.48f) 0.09f else (0.05f + magicOrToyBoost)
        if (roll > (1f - peekChance)) {
            recordChoice(if (shyness >= 0.48f) "Shy bezel peek (cautious)" else "Playful edge peek-a-boo")
            return@synchronized PlayfulChoice.PEEK_A_BOO
        }
        PlayfulChoice.NONE
    }

    fun getSpeechMoodFlavor(): String = synchronized(lock) {
        when {
            energy < 0.28f -> "sleepy"
            shyness >= 0.52f -> "shy"
            trust >= 0.74f -> "warm"
            curiosity >= 0.72f -> "curious"
            else -> "balanced"
        }
    }

    fun reset() = synchronized(lock) {
        trust = 0.55f
        energy = 0.78f
        curiosity = 0.60f
        shyness = 0.18f
        recentChoices.clear()
    }

    fun toJson(): String = synchronized(lock) {
        JSONObject().apply {
            put("version", 1)
            put("trust", trust.toDouble())
            put("energy", energy.toDouble())
            put("curiosity", curiosity.toDouble())
            put("shyness", shyness.toDouble())
            val arr = JSONArray()
            for (c in recentChoices) arr.put(c)
            put("choices", arr)
        }.toString()
    }

    fun loadFromJson(raw: String): Boolean = synchronized(lock) {
        return try {
            val root = JSONObject(raw)
            trust = root.optDouble("trust", 0.55).toFloat()
            energy = root.optDouble("energy", 0.78).toFloat()
            curiosity = root.optDouble("curiosity", 0.60).toFloat()
            shyness = root.optDouble("shyness", 0.18).toFloat()
            clampTraits()
            recentChoices.clear()
            val arr = root.optJSONArray("choices")
            if (arr != null) {
                for (i in max(0, arr.length() - 3) until arr.length()) {
                    val s = arr.optString(i, "").trim()
                    if (s.isNotEmpty()) recentChoices.add(s)
                }
            }
            true
        } catch (_: Exception) {
            false
        }
    }
}

object BrainAutonomy {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val model = AutonomyModel()

    @Volatile
    var pacePreset: CompanionPacePreset = CompanionPacePreset.BALANCED

    @Volatile
    private var initialized = false

    @Volatile
    private var lastSaveMs = 0L

    fun warmup(context: Context) {
        if (initialized) return
        val appContext = context.applicationContext
        scope.launch { ensureLoaded(appContext) }
    }

    suspend fun ensureLoaded(context: Context) {
        if (initialized) return
        val raw = context.applicationContext.dataStore.data.first()[SettingsRepository.AUTONOMY_STATE]
        synchronized(this) {
            if (initialized) return
            if (!raw.isNullOrBlank()) {
                model.loadFromJson(raw)
            }
            initialized = true
        }
    }

    fun recordGrooming(context: Context, event: GroomingEvent) {
        model.recordEvent(event)
        saveDebounced(context)
    }

    fun recordChoice(context: Context, summary: String) {
        model.recordChoice(summary)
        saveDebounced(context)
    }

    fun planWander(
        context: Context,
        bounds: WanderBounds,
        currentX: Int,
        brainCategory: Int,
        isSilentMode: Boolean
    ): WanderPlan {
        val cal = Calendar.getInstance()
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val (_, isCharging) = BrainInput.getBatteryInfo(context)
        val plan = model.planWander(bounds, currentX, brainCategory, isSilentMode, hour, isCharging, preset = pacePreset)
        saveDebounced(context)
        return plan
    }

    fun nextWanderDelayMs(isQuiet: Boolean): Long = model.nextWanderDelayMs(isQuiet, preset = pacePreset)

    fun effectiveSleepTimerMs(context: Context, baseTimerMs: Long): Long {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val (_, isCharging) = BrainInput.getBatteryInfo(context)
        return model.effectiveSleepTimerMs(baseTimerMs, isCharging, hour, preset = pacePreset)
    }

    fun chooseTapReaction(): TapDisposition = model.chooseTapReaction()

    fun evaluatePlayfulEvent(
        context: Context,
        isBirthday: Boolean,
        isPlayfulMood: Boolean,
        brainCategory: Int
    ): PlayfulChoice {
        val pick = model.evaluatePlayfulEvent(isBirthday, isPlayfulMood, brainCategory, Random.nextFloat())
        if (pick != PlayfulChoice.NONE) saveDebounced(context)
        return pick
    }

    fun getSpeechMoodFlavor(): String = model.getSpeechMoodFlavor()

    fun getInspectorSummary(): String {
        val snap = model.snapshot()
        val header = "Autonomy: Trust ${(snap.trust * 100).toInt()}% · Energy ${(snap.energy * 100).toInt()}% · Curiosity ${(snap.curiosity * 100).toInt()}% · Shyness ${(snap.shyness * 100).toInt()}%"
        return if (snap.recentChoices.isEmpty()) {
            "$header\nLast choices: Exploring calmly"
        } else {
            "$header\nLast choices: ${snap.recentChoices.joinToString(" → ")}"
        }
    }

    fun reset(context: Context) {
        val appContext = context.applicationContext
        model.reset()
        initialized = true
        scope.launch {
            appContext.dataStore.edit { it.remove(SettingsRepository.AUTONOMY_STATE) }
        }
    }

    fun saveDebounced(context: Context) {
        val now = System.currentTimeMillis()
        if (now - lastSaveMs < 15_000L) return
        lastSaveMs = now
        flushNow(context)
    }

    fun flushNow(context: Context) {
        val appContext = context.applicationContext
        val json = model.toJson()
        scope.launch {
            appContext.dataStore.edit { it[SettingsRepository.AUTONOMY_STATE] = json }
        }
    }
}
