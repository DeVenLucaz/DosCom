package com.devenlucaz.doscom.animation

/**
 * Pure-Kotlin 3D transition grammar tailored for DosCom.glb (Shared Mind, Medium-Native Bodies).
 * Expands abrupt clip switches into smooth skeletal Down -> Idle -> StandUp or
 * Cast -> Bite -> Tug -> Reeling -> Catch sequences when MODEL_3D is active.
 */
object ClipChainGrammar {

    data class ClipStep(
        val animName: String,
        val playOnce: Boolean,
        val durationMs: Long,
        val yawDeg: Float? = null,
        val glow: Float? = null
    )

    fun ledgePerchChain(): List<ClipStep> = listOf(
        ClipStep("Sit_Chair_Down", playOnce = true, durationMs = 760L),
        ClipStep("Sit_Chair_Idle", playOnce = false, durationMs = 0L)
    )

    fun floorSitChain(): List<ClipStep> = listOf(
        ClipStep("Sit_Floor_Down", playOnce = true, durationMs = 980L),
        ClipStep("Sit_Floor_Idle", playOnce = false, durationMs = 0L)
    )

    fun jumpLaunchChain(): List<ClipStep> = listOf(
        ClipStep("Jump_Start", playOnce = true, durationMs = 460L),
        ClipStep("Jump_Idle", playOnce = false, durationMs = 0L)
    )

    fun fishingDramaChain(): List<ClipStep> = listOf(
        ClipStep("Fishing_Cast", playOnce = true, durationMs = 1933L, yawDeg = -30f),
        ClipStep("Fishing_Idle", playOnce = false, durationMs = 2200L, yawDeg = -30f),
        ClipStep("Fishing_Bite", playOnce = true, durationMs = 900L, yawDeg = -28f),
        ClipStep("Fishing_Tug", playOnce = false, durationMs = 1100L, yawDeg = -28f),
        ClipStep("Fishing_Reeling", playOnce = false, durationMs = 1350L, yawDeg = -25f),
        ClipStep("Fishing_Catch", playOnce = true, durationMs = 3233L, yawDeg = -18f)
    )

    fun magicRitualChain(): List<ClipStep> = listOf(
        ClipStep("Ranged_Magic_Raise", playOnce = true, durationMs = 580L, glow = 1.35f),
        ClipStep("Ranged_Magic_Spellcasting", playOnce = true, durationMs = 680L, glow = 1.50f),
        ClipStep("Ranged_Magic_Shoot", playOnce = true, durationMs = 640L, glow = 1.25f)
    )

    /**
     * Inserts natural rising bridge clips when transitioning out of a seated or lying pose in 3D mode.
     */
    fun resolveExitBridge(fromClip: String, targetClip: String): List<ClipStep> {
        if (fromClip == targetClip) return emptyList()
        return when {
            (fromClip == "Sit_Chair_Idle" || fromClip == "Sit_Chair_Down") &&
                !targetClip.startsWith("Sit_Chair") -> listOf(
                ClipStep("Sit_Chair_StandUp", playOnce = true, durationMs = 760L)
            )
            (fromClip == "Sit_Floor_Idle" || fromClip == "Sit_Floor_Down") &&
                !targetClip.startsWith("Sit_Floor") && !targetClip.startsWith("Lie_") -> listOf(
                ClipStep("Sit_Floor_StandUp", playOnce = true, durationMs = 1050L)
            )
            (fromClip == "Lie_Idle" || fromClip == "Lie_Down") &&
                !targetClip.startsWith("Lie_") -> listOf(
                ClipStep("Lie_StandUp", playOnce = true, durationMs = 2100L)
            )
            else -> emptyList()
        }
    }

    fun isLoopingClip(animName: String): Boolean = when {
        animName == "Idle_A" || animName == "Idle_B" -> true
        animName.startsWith("Walking") || animName.startsWith("Running") -> true
        animName == "Sneaking" || animName == "Crawling" || animName == "Interact" -> true
        animName == "Sit_Chair_Idle" || animName == "Sit_Floor_Idle" || animName == "Lie_Idle" -> true
        animName == "Jump_Idle" || animName == "Fishing_Idle" || animName == "Fishing_Reeling" -> true
        animName.startsWith("Working") || animName.startsWith("Work_") -> true
        animName == "Push_Ups" || animName == "Sit_Ups" || animName == "Sawing" ||
            animName == "Lockpicking" || animName == "Digging" || animName == "Hammering" ||
            animName == "Pickaxing" -> true
        else -> false
    }
}
