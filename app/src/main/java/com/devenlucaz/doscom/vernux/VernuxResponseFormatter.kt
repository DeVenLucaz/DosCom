// Required Notice: Copyright (c) 2026 Pruthvi Patole (DeVenLucaz) — DosCom-Vernux v1.0.0 (https://github.com/DeVenLucaz/DosCom)
// Licensed under the PolyForm Noncommercial License 1.0.0 (see LICENSE-AI-CORE.md).
package com.devenlucaz.doscom.vernux

/**
 * Formats DosCom-Vernux replies adapted to the user's learned [StyleTone].
 * Crisp users get short direct answers ("Torch on ✓"); playful users get creature banter.
 */
object VernuxResponseFormatter {

    fun formatReply(
        crispText: String,
        playfulText: String,
        style: UserStyleMemory,
        emoji: String? = null
    ): String {
        return when (style.getPreferredTone()) {
            StyleTone.CRISP -> crispText
            StyleTone.BALANCED -> {
                val tail = style.getFavoriteEmoji()?.let { " $it" } ?: (emoji?.let { " $it" } ?: "")
                "$crispText$tail".trim()
            }
            StyleTone.PLAYFUL -> {
                val chosenEmoji = emoji ?: style.getFavoriteEmoji()
                if (chosenEmoji != null && !playfulText.contains(chosenEmoji)) {
                    "$playfulText $chosenEmoji"
                } else {
                    playfulText
                }
            }
        }
    }

    fun formatConfirmPrompt(
        pattern: IntentPattern,
        params: Map<String, String>,
        style: UserStyleMemory
    ): String {
        val targetDetail = when (pattern.id) {
            "tool_open_app" -> params["app"]?.let { "open $it" } ?: "open app"
            "creature_switch_mode" -> params["mode"]?.let { "switch to $it mode" } ?: "switch mode"
            "screen_find" -> params["target"]?.let { "find \"$it\"" } ?: "find on screen"
            else -> pattern.label.lowercase()
        }
        return formatReply(
            crispText = "Tap to confirm: $targetDetail",
            playfulText = "Want me to $targetDetail? Tap to confirm!",
            style = style
        )
    }

    fun formatDidYouMean(candidates: List<IntentPattern>, style: UserStyleMemory): String {
        if (candidates.isEmpty()) return ""
        val header = if (style.getPreferredTone() == StyleTone.CRISP) {
            "Did you mean:"
        } else {
            "Hmm, did you mean:"
        }
        val list = candidates.take(3).mapIndexed { i, p -> "${i + 1}) ${p.label}" }.joinToString(" · ")
        val tail = if (style.getPreferredTone() == StyleTone.CRISP) {
            " (tap or reply 1–3)"
        } else {
            "\nTap for #1 or reply 1–3 so I learn!"
        }
        return "$header $list$tail"
    }

    fun formatBlocked(decision: SafetyDecision, style: UserStyleMemory): String {
        val icon = if (decision.hardStop) "🛑" else "🛡️"
        return if (style.getPreferredTone() == StyleTone.CRISP) {
            "$icon Blocked: ${decision.reason}"
        } else {
            "$icon Staying safe! ${decision.reason}"
        }
    }
}
