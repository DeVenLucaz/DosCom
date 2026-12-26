// Required Notice: Copyright (c) 2026 Pruthvi Patole (DeVenLucaz) — DosCom-Vernux v1.0.0 (https://github.com/DeVenLucaz/DosCom)
// Licensed under the PolyForm Noncommercial License 1.0.0 (see LICENSE-AI-CORE.md).
package com.devenlucaz.doscom.vernux

/**
 * Domains handled by the DosCom-Vernux offline intent core.
 */
enum class IntentDomain {
    /** Creature animations, props, quiet/mode switches (works in ALIVE+). */
    CREATURE,
    /** Safe phone mini-tools: torch, battery, timer/alarm, app launch, math, OCR copy (AWAKE+). */
    TOOL,
    /** Plain-English screen navigation & locating (AWARE). */
    SCREEN,
    /** Multi-step bundled routines triggered by one phrase (AWAKE+, mode-safe steps in ALIVE). */
    RECIPE
}

/**
 * 4-tier context-aware safety shield inspired by Vernux's green/yellow/red/skull classifier.
 */
enum class SafetyTier {
    /** Safe read-only checks, creature animations, torch toggle, math, timers. */
    GREEN_AUTO,
    /** Tap-to-confirm before launching apps, changing modes, copying screen data, or screen clicks. */
    YELLOW_CONFIRM,
    /** Sensitive context (banking/UPI/payments, permission dialogs, uninstall screens) — auto-actions blocked. */
    RED_PROTECTED,
    /** Absolute hard stop (password/PIN/CVV fields, lock screen, payment submission) — never overridden. */
    HARD_BLOCKED
}

/**
 * Learned user talking-style bucket for tone adaptation.
 */
enum class StyleTone {
    CRISP,
    BALANCED,
    PLAYFUL
}

/**
 * Pure-data definition of one DosCom-Vernux intent pattern.
 */
data class IntentPattern(
    val id: String,
    val domain: IntentDomain,
    val triggers: List<String>,
    val label: String,
    val baseSafety: SafetyTier,
    val minModeName: String = "AWAKE",
    val hasSlots: Boolean = false,
    val isCore: Boolean = true,
    val isAutomatedScreenAction: Boolean = false,
    val isSensitiveDataCopy: Boolean = false,
    val description: String = "",
    val example: String = "",
    val recipeSteps: List<String> = emptyList(),
    val brainOutputIndex: Int = -1
)

/**
 * Context passed into [ActionSafetyShield.evaluate] before any action executes.
 */
data class ActionContext(
    val foregroundPackage: String = "",
    val foregroundLabel: String = "",
    val visibleTextSnippet: String = "",
    val isPasswordFieldFocused: Boolean = false,
    val isLockScreenActive: Boolean = false,
    val requestedTargetText: String = "",
    val isExplicitUserCommand: Boolean = true
)

/**
 * Structured output of [ActionSafetyShield.evaluate].
 */
data class SafetyDecision(
    val tier: SafetyTier,
    val allowed: Boolean,
    val requiresConfirmation: Boolean,
    val hardStop: Boolean,
    val reason: String
)

/**
 * Result of matching natural-language input against [DosComIntentCatalog] and learned aliases.
 */
data class MatchResult(
    val found: Boolean,
    val pattern: IntentPattern?,
    val confidence: Float,
    val params: Map<String, String>,
    val candidates: List<IntentPattern>,
    val matchedLearnedPhrase: Boolean = false
)

/**
 * Signal exported by [UserStyleMemory] for two-way sync with Spark Core.
 */
data class BrainStyleSignal(
    val talkativeDelta: Float,
    val playfulDelta: Float,
    val curiousDelta: Float,
    val commandBias: Float,
    val preferredTone: StyleTone
)

/**
 * High-level routing decision returned by [VernuxEngine.process].
 */
sealed class VernuxDecision {
    data class ExecuteAuto(
        val pattern: IntentPattern,
        val params: Map<String, String>,
        val confidence: Float,
        val safety: SafetyDecision,
        val matchedLearnedPhrase: Boolean
    ) : VernuxDecision()

    data class NeedsConfirm(
        val pattern: IntentPattern,
        val params: Map<String, String>,
        val confidence: Float,
        val safety: SafetyDecision,
        val prompt: String,
        val originalQuery: String
    ) : VernuxDecision()

    data class Blocked(
        val pattern: IntentPattern,
        val safety: SafetyDecision,
        val message: String
    ) : VernuxDecision()

    data class DidYouMean(
        val originalQuery: String,
        val confidence: Float,
        val candidates: List<IntentPattern>,
        val message: String
    ) : VernuxDecision()

    object NoMatch : VernuxDecision()
}
