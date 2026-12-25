package com.devenlucaz.doscom.character

/**
 * Pure-Kotlin per-prop attachment calibration for the sculpted Astro-ink-drop model.
 * Offsets are fractions of the character's drawSize around its squashed visual center.
 */
object PropGripTable {

    data class PropPlacement(
        val offsetX: Float,
        val offsetY: Float,
        val scaleMult: Float,
        val rotationDeg: Float,
        val flipHoriz: Boolean,
        val drawBehindBody2D: Boolean,
        val bobScale: Float
    )

    private data class Spec(
        val anchorX: Float,
        val anchorY: Float,
        val scaleMult: Float,
        val rotationDeg: Float = 0f,
        val flipWithFacing: Boolean = false,
        val centerLocked: Boolean = false,
        val drawBehindBody2D: Boolean = false,
        val bobScale: Float = 1f
    )

    private val specs: Map<PropType, Spec> = mapOf(
        PropType.FISHING_ROD to Spec(anchorX = 0.17f, anchorY = -0.05f, scaleMult = 0.36f, flipWithFacing = true, bobScale = 0.6f),
        PropType.TREASURE_MAP to Spec(anchorX = 0.15f, anchorY = 0.04f, scaleMult = 0.25f, bobScale = 0.9f),
        PropType.MAGNIFYING_GLASS to Spec(anchorX = 0.17f, anchorY = -0.01f, scaleMult = 0.26f, flipWithFacing = true, bobScale = 0.8f),
        PropType.CARDBOARD_SWORD to Spec(anchorX = 0.19f, anchorY = -0.05f, scaleMult = 0.30f, flipWithFacing = true, bobScale = 0.5f),
        PropType.BINOCULARS to Spec(anchorX = 0.0f, anchorY = -0.15f, scaleMult = 0.27f, centerLocked = true, bobScale = 0.25f),
        PropType.BOOK to Spec(anchorX = 0.15f, anchorY = 0.04f, scaleMult = 0.24f, bobScale = 0.35f),
        PropType.BOOMBOX to Spec(anchorX = 0.25f, anchorY = 0.22f, scaleMult = 0.28f, bobScale = 0f),
        PropType.ABACUS to Spec(anchorX = 0.16f, anchorY = 0.02f, scaleMult = 0.26f, bobScale = 0.4f),
        PropType.TINY_CAKE to Spec(anchorX = 0.21f, anchorY = 0.18f, scaleMult = 0.25f, bobScale = 0f),
        PropType.GIFT_BOX to Spec(anchorX = 0.22f, anchorY = 0.20f, scaleMult = 0.26f, bobScale = 0f),
        PropType.PARTY_HAT to Spec(anchorX = 0f, anchorY = -0.39f, scaleMult = 0.22f, centerLocked = true, bobScale = 0f),
        PropType.PILOT_HAT to Spec(anchorX = 0f, anchorY = -0.27f, scaleMult = 0.33f, centerLocked = true, bobScale = 0f),
        PropType.SUNGLASSES to Spec(anchorX = 0f, anchorY = -0.17f, scaleMult = 0.25f, centerLocked = true, bobScale = 0f),
        PropType.DETECTIVE_HAT to Spec(anchorX = 0f, anchorY = -0.31f, scaleMult = 0.34f, centerLocked = true, flipWithFacing = true, bobScale = 0f),
        PropType.PIRATE_HAT to Spec(anchorX = 0f, anchorY = -0.33f, scaleMult = 0.35f, centerLocked = true, bobScale = 0f),
        PropType.OVERSIZED_GLASSES to Spec(anchorX = 0f, anchorY = -0.165f, scaleMult = 0.27f, centerLocked = true, bobScale = 0f),
        PropType.PARTY_HORN to Spec(anchorX = 0.15f, anchorY = -0.07f, scaleMult = 0.22f, flipWithFacing = true, bobScale = 0.9f),
        PropType.TINY_PHONE to Spec(anchorX = 0.15f, anchorY = 0.03f, scaleMult = 0.20f, flipWithFacing = true, bobScale = 0.7f),
        PropType.UMBRELLA to Spec(anchorX = 0.19f, anchorY = -0.14f, scaleMult = 0.42f, flipWithFacing = true, bobScale = 0.3f),
        PropType.FLASHLIGHT to Spec(anchorX = 0.17f, anchorY = 0.00f, scaleMult = 0.23f, flipWithFacing = true, bobScale = 0.6f),
        PropType.DISCOVERY_FOSSIL to Spec(anchorX = 0.15f, anchorY = 0.04f, scaleMult = 0.23f, bobScale = 0.9f),
        PropType.DISCOVERY_COIN to Spec(anchorX = 0.15f, anchorY = 0.04f, scaleMult = 0.22f, bobScale = 0.9f),
        PropType.DISCOVERY_ROCK to Spec(anchorX = 0.15f, anchorY = 0.04f, scaleMult = 0.23f, bobScale = 0.9f),
        PropType.DISCOVERY_ARTIFACT to Spec(anchorX = 0.15f, anchorY = 0.04f, scaleMult = 0.23f, bobScale = 0.9f),
        PropType.DISCOVERY_BUG to Spec(anchorX = 0.15f, anchorY = 0.04f, scaleMult = 0.23f, flipWithFacing = true, bobScale = 0.9f),
        PropType.DISCOVERY_GEM to Spec(anchorX = 0.15f, anchorY = 0.04f, scaleMult = 0.23f, bobScale = 0.9f)
    )

    fun resolve(prop: PropType, animName: String, yawDeg: Float): PropPlacement? {
        if (prop == PropType.NONE || prop.atlasIndex < 0) return null
        var spec = specs[prop] ?: return null

        // Pose-specific adjustments so props meet DosCom's real limbs while sitting, digging, or picking up
        val isSitting = animName.startsWith("Sit_") || animName == "Crouching"
        val isPickUp = animName == "PickUp"
        if (isSitting) {
            spec = when (prop) {
                PropType.BOOK -> spec.copy(anchorX = 0.10f, anchorY = 0.09f, scaleMult = 0.23f)
                PropType.TREASURE_MAP, PropType.TINY_PHONE -> spec.copy(anchorX = 0.11f, anchorY = 0.09f)
                PropType.PILOT_HAT, PropType.PARTY_HAT, PropType.DETECTIVE_HAT, PropType.PIRATE_HAT,
                PropType.SUNGLASSES, PropType.OVERSIZED_GLASSES -> spec.copy(anchorY = spec.anchorY + 0.05f)
                else -> spec
            }
        } else if (isPickUp && prop == PropType.MAGNIFYING_GLASS) {
            spec = spec.copy(anchorX = 0.14f, anchorY = 0.11f, scaleMult = 0.25f)
        }

        val side = if (yawDeg < -5f) -1f else 1f
        val yawNudge = when {
            yawDeg < -8f -> -0.035f
            yawDeg > 8f -> 0.035f
            else -> 0f
        }

        val offsetX = if (spec.centerLocked) yawNudge else side * spec.anchorX
        val flipHoriz = if (spec.centerLocked) (spec.flipWithFacing && yawDeg > 10f) else (spec.flipWithFacing && side < 0f)

        return PropPlacement(
            offsetX = offsetX,
            offsetY = spec.anchorY,
            scaleMult = spec.scaleMult,
            rotationDeg = if (flipHoriz) -spec.rotationDeg else spec.rotationDeg,
            flipHoriz = flipHoriz,
            drawBehindBody2D = spec.drawBehindBody2D,
            bobScale = spec.bobScale
        )
    }
}
