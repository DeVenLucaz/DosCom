package com.devenlucaz.doscom.animation

import android.content.Context
import kotlin.random.Random

/**
 * Modular mix-and-match dance choreography builder using animations available in both
 * 2D sprite sheets (`r00..r46`) and 3D `DosCom.glb`.
 */
object DanceChoreographyEngine {

    private const val PREFS_NAME = "doscom_dance_prefs"
    private const val KEY_TAUGHT_STEPS = "taught_steps"
    private const val KEY_CHILL_PREF = "chill_pref"

    data class DanceStep(
        val animName: String,
        val playOnce: Boolean,
        val durationMs: Long,
        val yawDeg: Float = 0f,
        val glow: Float = 1.45f,
        val fxPulse: Boolean = false
    )

    private val PARTY_GROOVE_POOL = listOf(
        DanceStep("Cheering", playOnce = false, durationMs = 1650L, yawDeg = 0f, glow = 1.60f, fxPulse = true),
        DanceStep("Running_Strafe_Left", playOnce = false, durationMs = 1350L, yawDeg = 0f, glow = 1.45f),
        DanceStep("Running_Strafe_Right", playOnce = false, durationMs = 1350L, yawDeg = 0f, glow = 1.45f),
        DanceStep("Melee_2H_Attack_Spin", playOnce = true, durationMs = 1450L, yawDeg = 0f, glow = 1.85f, fxPulse = true),
        DanceStep("Waving", playOnce = false, durationMs = 1500L, yawDeg = 18f, glow = 1.45f),
        DanceStep("Ranged_Magic_Raise", playOnce = true, durationMs = 1150L, yawDeg = 0f, glow = 1.80f, fxPulse = true),
        DanceStep("Dodge_Left", playOnce = true, durationMs = 950L, yawDeg = -12f, glow = 1.50f),
        DanceStep("Dodge_Right", playOnce = true, durationMs = 950L, yawDeg = 12f, glow = 1.50f),
        DanceStep("Skeletons_Taunt", playOnce = true, durationMs = 1450L, yawDeg = 0f, glow = 1.75f, fxPulse = true),
        DanceStep("Skeletons_Walking", playOnce = false, durationMs = 1550L, yawDeg = -18f, glow = 1.40f),
        DanceStep("Push_Ups", playOnce = false, durationMs = 1500L, yawDeg = -36f, glow = 1.40f),
        DanceStep("Sit_Ups", playOnce = false, durationMs = 1500L, yawDeg = -36f, glow = 1.40f),
        DanceStep("Jump_Full_Short", playOnce = true, durationMs = 1150L, yawDeg = 0f, glow = 1.75f, fxPulse = true)
    )

    private val CHILL_SWAY_POOL = listOf(
        DanceStep("Idle_B", playOnce = false, durationMs = 2000L, yawDeg = -14f, glow = 1.25f),
        DanceStep("Waving", playOnce = false, durationMs = 1800L, yawDeg = 14f, glow = 1.32f, fxPulse = true),
        DanceStep("Dodge_Left", playOnce = true, durationMs = 1100L, yawDeg = -10f, glow = 1.28f),
        DanceStep("Dodge_Right", playOnce = true, durationMs = 1100L, yawDeg = 10f, glow = 1.28f),
        DanceStep("Idle_B", playOnce = false, durationMs = 1900L, yawDeg = 14f, glow = 1.22f),
        DanceStep("Cheering", playOnce = false, durationMs = 1450L, yawDeg = 0f, glow = 1.38f, fxPulse = true)
    )

    private val STEP_KEYWORD_MAP: Map<String, DanceStep> = linkedMapOf(
        "spin" to DanceStep("Melee_2H_Attack_Spin", playOnce = true, durationMs = 1450L, yawDeg = 0f, glow = 1.85f, fxPulse = true),
        "shuffle" to DanceStep("Running_Strafe_Left", playOnce = false, durationMs = 1350L, yawDeg = 0f, glow = 1.50f),
        "left" to DanceStep("Running_Strafe_Left", playOnce = false, durationMs = 1250L, yawDeg = 0f, glow = 1.45f),
        "right" to DanceStep("Running_Strafe_Right", playOnce = false, durationMs = 1250L, yawDeg = 0f, glow = 1.45f),
        "jump" to DanceStep("Jump_Full_Short", playOnce = true, durationMs = 1150L, yawDeg = 0f, glow = 1.75f, fxPulse = true),
        "hop" to DanceStep("Jump_Full_Short", playOnce = true, durationMs = 1150L, yawDeg = 0f, glow = 1.75f, fxPulse = true),
        "wave" to DanceStep("Waving", playOnce = false, durationMs = 1500L, yawDeg = 14f, glow = 1.45f),
        "cheer" to DanceStep("Cheering", playOnce = false, durationMs = 1600L, yawDeg = 0f, glow = 1.65f, fxPulse = true),
        "hype" to DanceStep("Skeletons_Taunt", playOnce = true, durationMs = 1450L, yawDeg = 0f, glow = 1.75f, fxPulse = true),
        "taunt" to DanceStep("Skeletons_Taunt", playOnce = true, durationMs = 1450L, yawDeg = 0f, glow = 1.75f, fxPulse = true),
        "robot" to DanceStep("Skeletons_Walking", playOnce = false, durationMs = 1600L, yawDeg = -18f, glow = 1.45f),
        "magic" to DanceStep("Ranged_Magic_Raise", playOnce = true, durationMs = 1150L, yawDeg = 0f, glow = 1.80f, fxPulse = true),
        "hands" to DanceStep("Ranged_Magic_Raise", playOnce = true, durationMs = 1150L, yawDeg = 0f, glow = 1.80f, fxPulse = true),
        "kick" to DanceStep("Melee_Unarmed_Attack_Kick", playOnce = true, durationMs = 1200L, yawDeg = -15f, glow = 1.65f, fxPulse = true),
        "breakdance" to DanceStep("Push_Ups", playOnce = false, durationMs = 1500L, yawDeg = -36f, glow = 1.45f),
        "pushup" to DanceStep("Push_Ups", playOnce = false, durationMs = 1500L, yawDeg = -36f, glow = 1.45f),
        "situp" to DanceStep("Sit_Ups", playOnce = false, durationMs = 1500L, yawDeg = -36f, glow = 1.45f),
        "dodge" to DanceStep("Dodge_Left", playOnce = true, durationMs = 950L, yawDeg = -12f, glow = 1.50f),
        "chill" to DanceStep("Idle_B", playOnce = false, durationMs = 1900L, yawDeg = -14f, glow = 1.25f)
    )

    fun parseTaughtSteps(rawQuery: String): List<DanceStep> {
        val tokens = rawQuery.lowercase()
            .replace(Regex("""[^a-z\s]"""), " ")
            .split(Regex("""\s+"""))
            .filter { it.isNotBlank() }
        val result = ArrayList<DanceStep>(6)
        for (tok in tokens) {
            val matched = STEP_KEYWORD_MAP[tok] ?: continue
            result.add(matched)
            if (tok == "shuffle") {
                result.add(STEP_KEYWORD_MAP.getValue("right"))
            }
            if (result.size >= 6) break
        }
        return result
    }

    fun saveTaughtSequence(context: Context, rawNames: String, steps: List<DanceStep>) {
        if (steps.isEmpty()) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val csv = steps.joinToString(",") { it.animName }
        prefs.edit().putString(KEY_TAUGHT_STEPS, "$csv|$rawNames").apply()
    }

    fun loadTaughtSteps(context: Context): List<DanceStep> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_TAUGHT_STEPS, null)?.substringBefore('|').orEmpty()
        if (raw.isBlank()) return emptyList()
        val byAnim = (PARTY_GROOVE_POOL + CHILL_SWAY_POOL + STEP_KEYWORD_MAP.values).associateBy { it.animName }
        return raw.split(",").mapNotNull { byAnim[it.trim()] }
    }

    fun setChillPreference(context: Context, chill: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_CHILL_PREF, chill).apply()
    }

    fun isChillPreferred(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_CHILL_PREF, false)

    /**
     * Generates a varied non-repeating sequence of 4-5 compatible dance moves tuned to vibe,
     * energy, and any user-taught steps.
     */
    fun buildMixSequence(
        isChill: Boolean,
        taughtSteps: List<DanceStep> = emptyList(),
        rng: Random = Random.Default,
        stepCount: Int = 5
    ): List<DanceStep> {
        val count = stepCount.coerceIn(3, 6)
        val out = ArrayList<DanceStep>(count)

        if (!isChill && taughtSteps.isNotEmpty() && rng.nextFloat() < 0.72f) {
            for (step in taughtSteps) {
                if (out.size >= count) break
                if (out.lastOrNull()?.animName != step.animName) {
                    out.add(step)
                }
            }
        }

        val pool = if (isChill) CHILL_SWAY_POOL else PARTY_GROOVE_POOL
        var guard = 0
        while (out.size < count && guard < 40) {
            guard++
            val candidate = pool[rng.nextInt(pool.size)]
            val prev = out.lastOrNull()
            if (prev != null && prev.animName == candidate.animName) continue
            // Pair left strafe naturally with right strafe or a spin rather than jarring transitions
            out.add(candidate)
            if (!isChill && candidate.animName == "Running_Strafe_Left" && out.size < count) {
                out.add(STEP_KEYWORD_MAP.getValue("right"))
            } else if (!isChill && candidate.animName == "Dodge_Left" && out.size < count) {
                out.add(PARTY_GROOVE_POOL.first { it.animName == "Dodge_Right" })
            }
        }
        return out
    }
}
