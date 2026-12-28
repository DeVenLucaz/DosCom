package com.devenlucaz.doscom.service

import kotlin.math.hypot
import kotlin.math.max

/**
 * Pure-Kotlin policy governing Interactive, Semi-Ghost (Smart Auto-Yield), and Full Ghost modes,
 * compact interactive hit-box sizing, fling vs. gentle-reposition classification, and brain isolation.
 */
object GhostModePolicy {

    const val MODE_INTERACTIVE = 0
    const val MODE_SEMI_GHOST = 1
    const val MODE_FULL_GHOST = 2

    const val SEMI_GHOST_WAKE_DURATION_MS = 25_000L
    const val HARD_FLING_DISMISS_SPEED_DP_PER_SEC = 900f

    private val HOME_LAUNCHER_TOKENS = listOf(
        "launcher",
        "trebuchet",
        "lawnchair",
        "teslacoilsw.launcher",
        "niagara",
        "miui.home",
        "oppo.launcher",
        "coloros.launcher",
        "oneplus.launcher",
        "quickstep",
        "sec.android.app.launcher",
        "hihonor.android.launcher",
        "huawei.android.launcher"
    )

    data class Evaluation(
        val effectiveGhostMode: Int,
        val isTouchPassThrough: Boolean,
        val freezeBrainLearning: Boolean,
        val muteAutonomousSpeechAndAudio: Boolean
    ) {
        fun targetAlpha(isQuietApp: Boolean): Float = when (effectiveGhostMode) {
            MODE_FULL_GHOST -> 0.30f
            MODE_SEMI_GHOST -> 0.65f
            else -> if (isQuietApp) 0.72f else 1.0f
        }
    }

    fun isCalmHomePackage(pkg: String): Boolean {
        val lower = pkg.trim().lowercase()
        if (lower.isEmpty()) return false
        if (lower == "com.devenlucaz.doscom") return true
        return HOME_LAUNCHER_TOKENS.any { lower.contains(it) }
    }

    fun evaluate(
        userGhostMode: Int,
        foregroundPkg: String,
        isImeOpen: Boolean,
        nowMs: Long,
        semiWakeUntilMs: Long,
        hasForegroundObserver: Boolean
    ): Evaluation {
        val mode = userGhostMode.coerceIn(MODE_INTERACTIVE, MODE_FULL_GHOST)
        val effective = when (mode) {
            MODE_FULL_GHOST -> MODE_FULL_GHOST
            MODE_SEMI_GHOST -> when {
                semiWakeUntilMs > nowMs -> MODE_INTERACTIVE
                isImeOpen -> MODE_SEMI_GHOST
                !hasForegroundObserver -> MODE_SEMI_GHOST
                isCalmHomePackage(foregroundPkg) -> MODE_INTERACTIVE
                else -> MODE_SEMI_GHOST
            }
            else -> MODE_INTERACTIVE
        }
        return Evaluation(
            effectiveGhostMode = effective,
            isTouchPassThrough = effective != MODE_INTERACTIVE,
            freezeBrainLearning = effective != MODE_INTERACTIVE,
            muteAutonomousSpeechAndAudio = effective == MODE_FULL_GHOST
        )
    }

    fun isFlingDismissDrag(vxPxPerSec: Float, vyPxPerSec: Float, density: Float): Boolean {
        val safeDensity = max(0.5f, density)
        val speedDpPerSec = hypot(vxPxPerSec.toDouble(), vyPxPerSec.toDouble()).toFloat() / safeDensity
        return speedDpPerSec >= HARD_FLING_DISMISS_SPEED_DP_PER_SEC
    }

    fun computeInteractiveHitboxPx(
        overlayWidthPx: Int,
        overlayHeightPx: Int,
        scale: Float,
        density: Float
    ): Pair<Int, Int> {
        val safeDensity = max(0.5f, density)
        val minDim = minOf(overlayWidthPx, overlayHeightPx).coerceAtLeast(1)
        val drawSize = minDim * scale.coerceIn(0.40f, 1.05f)
        val minBoxW = (72f * safeDensity).toInt().coerceAtMost(overlayWidthPx)
        val minBoxH = (82f * safeDensity).toInt().coerceAtMost(overlayHeightPx)
        val boxW = (drawSize * 0.78f).toInt().coerceIn(minBoxW, overlayWidthPx)
        val boxH = (drawSize * 0.86f).toInt().coerceIn(minBoxH, overlayHeightPx)
        return boxW to boxH
    }

    fun nextCycledMode(currentUserMode: Int): Int =
        (currentUserMode.coerceIn(MODE_INTERACTIVE, MODE_FULL_GHOST) + 1) % 3

    fun modeLabel(mode: Int): String = when (mode.coerceIn(MODE_INTERACTIVE, MODE_FULL_GHOST)) {
        MODE_SEMI_GHOST -> "Semi-Ghost"
        MODE_FULL_GHOST -> "Full Ghost"
        else -> "Interactive"
    }
}
