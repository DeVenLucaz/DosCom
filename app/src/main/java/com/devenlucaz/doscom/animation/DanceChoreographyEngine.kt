package com.devenlucaz.doscom.animation

import android.content.Context
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Modular mix-and-match musical choreography builder using bespoke keyframed DosCom
 * dance clips (`r47..r51`) plus smooth strafes and live beat-rhythm modulation.
 * Excludes gym exercises (`Push_Ups`, `Sit_Ups`), zombie walks, and awkward combat clips.
 */
object DanceChoreographyEngine {

    private const val PREFS_NAME = "doscom_dance_prefs"
    private const val KEY_TAUGHT_STEPS = "taught_steps_v2"
    private const val KEY_CHILL_PREF = "chill_pref"

    data class DanceStep(
        val animName: String,
        val playOnce: Boolean,
        val durationMs: Long,
        val yawDeg: Float = 0f,
        val glow: Float = 1.45f,
        val fxPulse: Boolean = false,
        val slideHorizDp: Float = 0f,
        val bounceDepth: Float = 0.055f,
        val beatHz: Float = 2.0f
    )

    data class BeatFrame(
        val offsetX: Float,
        val offsetY: Float,
        val tiltDeg: Float,
        val scaleX: Float,
        val squashY: Float,
        val glow: Float
    )

    private val PARTY_GROOVE_POOL = listOf(
        DanceStep(
            animName = "Dance_SideSlide",
            playOnce = false,
            durationMs = 2400L,
            yawDeg = 0f,
            glow = 1.60f,
            fxPulse = true,
            slideHorizDp = 24f,
            bounceDepth = 0.06f,
            beatHz = 1.8f
        ),
        DanceStep(
            animName = "Running_Strafe_Left",
            playOnce = false,
            durationMs = 1150L,
            yawDeg = 0f,
            glow = 1.50f,
            slideHorizDp = -22f,
            bounceDepth = 0.05f,
            beatHz = 2.1f
        ),
        DanceStep(
            animName = "Running_Strafe_Right",
            playOnce = false,
            durationMs = 1150L,
            yawDeg = 0f,
            glow = 1.50f,
            slideHorizDp = 22f,
            bounceDepth = 0.05f,
            beatHz = 2.1f
        ),
        DanceStep(
            animName = "Dance_BounceGroove",
            playOnce = false,
            durationMs = 2000L,
            yawDeg = 0f,
            glow = 1.58f,
            fxPulse = true,
            bounceDepth = 0.075f,
            beatHz = 2.1f
        ),
        DanceStep(
            animName = "Dance_WaveRhythm",
            playOnce = false,
            durationMs = 2200L,
            yawDeg = 0f,
            glow = 1.55f,
            fxPulse = true,
            slideHorizDp = 10f,
            bounceDepth = 0.05f,
            beatHz = 1.7f
        ),
        DanceStep(
            animName = "Dance_SpinPop",
            playOnce = true,
            durationMs = 1550L,
            yawDeg = 0f,
            glow = 1.85f,
            fxPulse = true,
            bounceDepth = 0.06f,
            beatHz = 2.0f
        ),
        DanceStep(
            animName = "Dance_PopLock",
            playOnce = false,
            durationMs = 2000L,
            yawDeg = 0f,
            glow = 1.70f,
            fxPulse = true,
            bounceDepth = 0.065f,
            beatHz = 2.2f
        ),
        DanceStep(
            animName = "Cheering",
            playOnce = false,
            durationMs = 1600L,
            yawDeg = 0f,
            glow = 1.65f,
            fxPulse = true,
            bounceDepth = 0.06f,
            beatHz = 2.0f
        ),
        DanceStep(
            animName = "Jump_Full_Short",
            playOnce = true,
            durationMs = 1100L,
            yawDeg = 0f,
            glow = 1.78f,
            fxPulse = true,
            bounceDepth = 0.08f,
            beatHz = 2.0f
        )
    )

    private val CHILL_SWAY_POOL = listOf(
        DanceStep(
            animName = "Dance_BounceGroove",
            playOnce = false,
            durationMs = 2400L,
            yawDeg = -10f,
            glow = 1.28f,
            bounceDepth = 0.04f,
            beatHz = 1.2f
        ),
        DanceStep(
            animName = "Dance_WaveRhythm",
            playOnce = false,
            durationMs = 2400L,
            yawDeg = 10f,
            glow = 1.32f,
            fxPulse = true,
            slideHorizDp = 8f,
            bounceDepth = 0.035f,
            beatHz = 1.15f
        ),
        DanceStep(
            animName = "Dance_SideSlide",
            playOnce = false,
            durationMs = 2400L,
            yawDeg = 0f,
            glow = 1.30f,
            slideHorizDp = 16f,
            bounceDepth = 0.035f,
            beatHz = 1.15f
        ),
        DanceStep(
            animName = "Waving",
            playOnce = false,
            durationMs = 2000L,
            yawDeg = 8f,
            glow = 1.28f,
            fxPulse = true,
            bounceDepth = 0.03f,
            beatHz = 1.2f
        ),
        DanceStep(
            animName = "Idle_B",
            playOnce = false,
            durationMs = 2100L,
            yawDeg = -8f,
            glow = 1.22f,
            bounceDepth = 0.03f,
            beatHz = 1.1f
        )
    )

    private val STEP_KEYWORD_MAP: Map<String, DanceStep> = linkedMapOf(
        "slide" to PARTY_GROOVE_POOL.first { it.animName == "Dance_SideSlide" },
        "moonwalk" to PARTY_GROOVE_POOL.first { it.animName == "Dance_SideSlide" },
        "shuffle" to PARTY_GROOVE_POOL.first { it.animName == "Running_Strafe_Left" },
        "left" to PARTY_GROOVE_POOL.first { it.animName == "Running_Strafe_Left" },
        "right" to PARTY_GROOVE_POOL.first { it.animName == "Running_Strafe_Right" },
        "bounce" to PARTY_GROOVE_POOL.first { it.animName == "Dance_BounceGroove" },
        "groove" to PARTY_GROOVE_POOL.first { it.animName == "Dance_BounceGroove" },
        "bob" to PARTY_GROOVE_POOL.first { it.animName == "Dance_BounceGroove" },
        "wave" to PARTY_GROOVE_POOL.first { it.animName == "Dance_WaveRhythm" },
        "disco" to PARTY_GROOVE_POOL.first { it.animName == "Dance_WaveRhythm" },
        "spin" to PARTY_GROOVE_POOL.first { it.animName == "Dance_SpinPop" },
        "twirl" to PARTY_GROOVE_POOL.first { it.animName == "Dance_SpinPop" },
        "pop" to PARTY_GROOVE_POOL.first { it.animName == "Dance_PopLock" },
        "lock" to PARTY_GROOVE_POOL.first { it.animName == "Dance_PopLock" },
        "robot" to PARTY_GROOVE_POOL.first { it.animName == "Dance_PopLock" },
        "jump" to PARTY_GROOVE_POOL.first { it.animName == "Jump_Full_Short" },
        "hop" to PARTY_GROOVE_POOL.first { it.animName == "Jump_Full_Short" },
        "cheer" to PARTY_GROOVE_POOL.first { it.animName == "Cheering" },
        "chill" to CHILL_SWAY_POOL.first { it.animName == "Dance_BounceGroove" }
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
     * Generates a varied non-repeating sequence of 4-6 compatible musical dance moves,
     * prioritizing SideSlide / BounceGroove / WaveRhythm / SpinPop / PopLock and strafe pairs.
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
            out.add(candidate)
            if (!isChill && candidate.animName == "Running_Strafe_Left" && out.size < count) {
                out.add(STEP_KEYWORD_MAP.getValue("right"))
            }
        }
        return out
    }

    /**
     * Computes live 60 FPS beat-synced horizontal glide, knee bounce, tilt, and chest glow
     * so DosCom physically grooves smoothly rather than standing frozen at one pixel.
     */
    fun computeBeatMotion(
        step: DanceStep,
        elapsedMs: Long,
        isChill: Boolean,
        density: Float
    ): BeatFrame {
        val tSec = elapsedMs.coerceAtLeast(0L) / 1000.0
        val beatHz = if (isChill) step.beatHz * 0.65f else step.beatHz
        val phase = tSec * beatHz * 2.0 * PI
        val downBeat = (0.5 - 0.5 * cos(phase)).toFloat() // 0..1 smooth pulse

        val frac = (elapsedMs.toFloat() / step.durationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
        val slideOffsetPx = when (step.animName) {
            "Running_Strafe_Left" -> -abs(step.slideHorizDp) * density * sin(frac * PI).toFloat()
            "Running_Strafe_Right" -> abs(step.slideHorizDp) * density * sin(frac * PI).toFloat()
            else -> if (step.slideHorizDp != 0f) {
                sin(tSec * beatHz * PI).toFloat() * step.slideHorizDp * density
            } else {
                0f
            }
        }

        val squashY = 1.0f - step.bounceDepth * downBeat
        val scaleX = 1.0f + (step.bounceDepth * 0.65f) * downBeat
        val offsetY = -3.5f * density * (1f - downBeat)
        val tiltDeg = if (step.slideHorizDp != 0f) {
            sin(tSec * beatHz * PI).toFloat() * (if (isChill) 3.5f else 6.0f)
        } else {
            sin(phase * 0.5).toFloat() * (if (isChill) 2.5f else 4.5f)
        }
        val pulseGlow = (step.glow + 0.25f * downBeat).coerceIn(1.0f, 2.2f)

        return BeatFrame(
            offsetX = slideOffsetPx,
            offsetY = offsetY,
            tiltDeg = tiltDeg,
            scaleX = scaleX,
            squashY = squashY,
            glow = pulseGlow
        )
    }
}
