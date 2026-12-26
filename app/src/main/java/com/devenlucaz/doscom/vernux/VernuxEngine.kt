// Required Notice: Copyright (c) 2026 Pruthvi Patole (DeVenLucaz) — DosCom-Vernux v1.0.0 (https://github.com/DeVenLucaz/DosCom)
// Licensed under the PolyForm Noncommercial License 1.0.0 (see LICENSE-AI-CORE.md).
package com.devenlucaz.doscom.vernux

/**
 * Unified pure-Kotlin facade for DosCom-Vernux:
 * combines [IntentMatcher], [PersonalPhraseMemory], [UserStyleMemory], and [ActionSafetyShield].
 */
class VernuxEngine(
    val phraseMemory: PersonalPhraseMemory = PersonalPhraseMemory(),
    val styleMemory: UserStyleMemory = UserStyleMemory(),
    val matcher: IntentMatcher = IntentMatcher(DosComIntentCatalog.PATTERNS, phraseMemory)
) {

    fun process(rawQuery: String, context: ActionContext = ActionContext()): VernuxDecision {
        val query = rawQuery.trim()
        if (query.isEmpty()) return VernuxDecision.NoMatch

        val result = matcher.match(query)
        if (!result.found || result.pattern == null) {
            if (result.candidates.isNotEmpty() && result.confidence >= 0.25f) {
                return VernuxDecision.DidYouMean(
                    originalQuery = query,
                    confidence = result.confidence,
                    candidates = result.candidates,
                    message = VernuxResponseFormatter.formatDidYouMean(result.candidates, styleMemory)
                )
            }
            return VernuxDecision.NoMatch
        }

        val pattern = result.pattern
        val enrichedContext = if (pattern.id == "screen_find" && context.requestedTargetText.isBlank()) {
            context.copy(requestedTargetText = result.params["target"].orEmpty())
        } else {
            context
        }

        val safety = ActionSafetyShield.evaluate(pattern, enrichedContext)
        if (!safety.allowed) {
            return VernuxDecision.Blocked(
                pattern = pattern,
                safety = safety,
                message = VernuxResponseFormatter.formatBlocked(safety, styleMemory)
            )
        }

        if (safety.requiresConfirmation) {
            return VernuxDecision.NeedsConfirm(
                pattern = pattern,
                params = result.params,
                confidence = result.confidence,
                safety = safety,
                prompt = VernuxResponseFormatter.formatConfirmPrompt(pattern, result.params, styleMemory),
                originalQuery = query
            )
        }

        if (result.matchedLearnedPhrase) {
            phraseMemory.markUsed(query)
        }
        return VernuxDecision.ExecuteAuto(
            pattern = pattern,
            params = result.params,
            confidence = result.confidence,
            safety = safety,
            matchedLearnedPhrase = result.matchedLearnedPhrase
        )
    }

    /**
     * Records a user-confirmed "Did you mean...?" alias locally so future phrasing works directly.
     */
    fun confirmSuggestion(originalQuery: String, chosenPattern: IntentPattern): PersonalPhraseMemory.PhraseEntry? {
        val params = matcher.extractParams(originalQuery, chosenPattern)
        return phraseMemory.recordConfirmedAlias(originalQuery, chosenPattern.id, params)
    }

    fun observeStyle(rawQuery: String, wasCommand: Boolean): BrainStyleSignal =
        styleMemory.observeMessage(rawQuery, wasCommand)

    fun reset() {
        phraseMemory.clear()
        styleMemory.reset()
    }
}
