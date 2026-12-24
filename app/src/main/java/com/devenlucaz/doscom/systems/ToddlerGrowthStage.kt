package com.devenlucaz.doscom.systems

/**
 * Pure-Kotlin linguistic growing-up progression for DosCom's toddler soul.
 * Ties `INSTALL_DATE` days together + Spark Core brain lessons + learned Vernux phrases.
 */
object ToddlerGrowthStage {

    enum class Stage(val displayName: String) {
        BABY("Baby Spark"),
        TODDLER("Curious Toddler"),
        BUDDY("Grown Buddy")
    }

    fun evaluateStage(daysSinceInstall: Long, brainLessons: Int, learnedPhrases: Int): Stage {
        val safeDays = daysSinceInstall.coerceAtLeast(0L)
        return when {
            safeDays >= 14L || brainLessons >= 30 || learnedPhrases >= 5 -> Stage.BUDDY
            safeDays >= 3L || brainLessons >= 8 || learnedPhrases >= 1 -> Stage.TODDLER
            else -> Stage.BABY
        }
    }

    fun headpatReaction(stage: Stage): String = when (stage) {
        Stage.BABY -> listOf("oooh warm! ♥", "hehe tickle!", "more pat pls?").random()
        Stage.TODDLER -> listOf("yay headpats! ♥", "hehe best hooman!", "antenna happy!").random()
        Stage.BUDDY -> listOf("Hehe thanks, that feels awesome! ♥", "Best buddies forever! ✨", "Needed that!").random()
    }

    fun discoveryShowAndTell(stage: Stage, emoji: String, itemName: String): String = when (stage) {
        Stage.BABY -> "oooh $emoji! look look! (tap!)"
        Stage.TODDLER -> "Look! Found $emoji $itemName! Tap to keep?"
        Stage.BUDDY -> "Look what I found: $emoji $itemName! Tap to pocket it!"
    }

    fun chargingMessage(stage: Stage): String = when (stage) {
        Stage.BABY -> "oooh juice!! ⚡"
        Stage.TODDLER -> "juice time! yum! 🔌"
        Stage.BUDDY -> "Juice time! Recharging my antenna! ⚡"
    }

    fun lowBatteryMessage(stage: Stage): String = when (stage) {
        Stage.BABY -> "sleepy... juice? 🔋"
        Stage.TODDLER -> "battery low... snack time? 🔌"
        Stage.BUDDY -> "Battery's getting low — cozy power save time! 🔋"
    }

    fun notificationPeekMessage(stage: Stage): String = when (stage) {
        Stage.BABY -> "ooh ping? 👀"
        Stage.TODDLER -> "Ooh, a ping arrived! 👀"
        Stage.BUDDY -> "Something buzzed! Want me to peek or leave it private? 👀"
    }

    fun shyPoutMessage(stage: Stage): String = when (stage) {
        Stage.BABY -> "eep! bonk... 🥺"
        Stage.TODDLER -> "Heyy gentle! ...okay I forgive you 🥺"
        Stage.BUDDY -> "Whoa, careful! Pouting for 3 seconds... okay we're cool! 😅"
    }

    fun longIdleWaveMessage(stage: Stage): String = when (stage) {
        Stage.BABY -> "hiii! missed u!"
        Stage.TODDLER -> "Oh hey! I missed you! 👋"
        Stage.BUDDY -> "Welcome back! Ready to hang out? 👋"
    }

    fun flavorGreeting(stage: Stage, defaultGreeting: String): String = when (stage) {
        Stage.BABY -> "hii! oooh light? ✨"
        Stage.TODDLER -> "Hi hi! Teach me new words? ✨"
        Stage.BUDDY -> defaultGreeting
    }
}
