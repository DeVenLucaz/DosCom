package com.devenlucaz.doscom.personality

import com.devenlucaz.doscom.animation.IdleAnimationEngine

enum class UserMood { NORMAL, FOCUSED, TIRED, HYPED, SILLY, SUPPORTIVE }

object MoodEngine {
    var currentMood: UserMood = UserMood.NORMAL
    @Volatile var onSpeedFactorUpdated: (() -> Unit)? = null

    fun applyMoodToAnimation(engine: IdleAnimationEngine) {
        val moodMult = when (currentMood) {
            UserMood.TIRED -> {
                engine.targetState.antennaGlow = 0.65f
                0.55f
            }
            UserMood.HYPED -> {
                engine.targetState.antennaGlow = 1.45f
                1.45f
            }
            UserMood.SILLY -> {
                engine.targetState.antennaGlow = 1.25f
                1.20f
            }
            UserMood.FOCUSED -> {
                engine.targetState.bodyOffsetY = 0f
                engine.targetState.antennaGlow = 0.85f
                0.60f
            }
            UserMood.SUPPORTIVE -> {
                engine.targetState.antennaGlow = 1.2f
                0.90f
            }
            UserMood.NORMAL -> {
                engine.targetState.antennaGlow = 1.0f
                1.00f
            }
        }
        engine.moodAnimSpeedMultiplier = moodMult
        val syncCallback = onSpeedFactorUpdated
        if (syncCallback != null) {
            syncCallback.invoke()
        } else {
            engine.animSpeedMultiplier = moodMult
        }
    }

    fun detectFromChat(input: String): UserMood? {
        val lower = input.lowercase()
        return when {
            lower.contains("focus") || lower.contains("work") || lower.contains("busy") -> UserMood.FOCUSED
            lower.contains("tired") || lower.contains("sleep") || lower.contains("exhausted") -> UserMood.TIRED
            lower.contains("hype") || lower.contains("excited") || lower.contains("let's go") -> UserMood.HYPED
            lower.contains("joke") || lower.contains("silly") || lower.contains("haha") -> UserMood.SILLY
            lower.contains("love") || lower.contains("thank") || lower.contains("support") -> UserMood.SUPPORTIVE
            else -> null
        }
    }
}
