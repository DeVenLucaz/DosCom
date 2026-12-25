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
        val bobScale: Float,
        val gripPivotX: Float = 0.5f,
        val gripPivotY: Float = 0.5f
    )

    private data class Spec(
        val anchorX: Float,
        val anchorY: Float,
        val scaleMult: Float,
        val rotationDeg: Float = 0f,
        val flipWithFacing: Boolean = false,
        val centerLocked: Boolean = false,
        val drawBehindBody2D: Boolean = false,
        val bobScale: Float = 1f,
        val gripPivotX: Float = 0.5f,
        val gripPivotY: Float = 0.5f
    )

    private val specs: Map<PropType, Spec> = mapOf(
        PropType.FISHING_ROD to Spec(anchorX = 0.205f, anchorY = 0.045f, scaleMult = 0.42f, flipWithFacing = true, bobScale = 0.6f, gripPivotX = 0.24f, gripPivotY = 0.78f),
        PropType.TREASURE_MAP to Spec(anchorX = 0.195f, anchorY = 0.065f, scaleMult = 0.28f, bobScale = 0.9f),
        PropType.MAGNIFYING_GLASS to Spec(anchorX = 0.195f, anchorY = 0.050f, scaleMult = 0.30f, flipWithFacing = true, bobScale = 0.8f, gripPivotX = 0.28f, gripPivotY = 0.74f),
        PropType.CARDBOARD_SWORD to Spec(anchorX = 0.195f, anchorY = 0.055f, scaleMult = 0.36f, flipWithFacing = true, bobScale = 0.5f, gripPivotX = 0.24f, gripPivotY = 0.78f),
        PropType.BINOCULARS to Spec(anchorX = 0.0f, anchorY = -0.142f, scaleMult = 0.36f, centerLocked = true, bobScale = 0.25f),
        PropType.BOOK to Spec(anchorX = 0.175f, anchorY = 0.080f, scaleMult = 0.28f, bobScale = 0.35f),
        PropType.BOOMBOX to Spec(anchorX = 0.275f, anchorY = 0.230f, scaleMult = 0.30f, bobScale = 0f),
        PropType.ABACUS to Spec(anchorX = 0.185f, anchorY = 0.065f, scaleMult = 0.28f, bobScale = 0.4f),
        PropType.TINY_CAKE to Spec(anchorX = 0.240f, anchorY = 0.230f, scaleMult = 0.27f, bobScale = 0f),
        PropType.GIFT_BOX to Spec(anchorX = 0.250f, anchorY = 0.230f, scaleMult = 0.27f, bobScale = 0f),
        PropType.PARTY_HAT to Spec(anchorX = 0f, anchorY = -0.332f, scaleMult = 0.31f, centerLocked = true, bobScale = 0f),
        PropType.PILOT_HAT to Spec(anchorX = 0f, anchorY = -0.255f, scaleMult = 0.40f, centerLocked = true, bobScale = 0f),
        PropType.SUNGLASSES to Spec(anchorX = 0f, anchorY = -0.140f, scaleMult = 0.39f, centerLocked = true, bobScale = 0f),
        PropType.DETECTIVE_HAT to Spec(anchorX = 0f, anchorY = -0.278f, scaleMult = 0.41f, centerLocked = true, flipWithFacing = true, bobScale = 0f),
        PropType.PIRATE_HAT to Spec(anchorX = 0f, anchorY = -0.285f, scaleMult = 0.45f, centerLocked = true, bobScale = 0f),
        PropType.OVERSIZED_GLASSES to Spec(anchorX = 0f, anchorY = -0.138f, scaleMult = 0.45f, centerLocked = true, bobScale = 0f),
        PropType.PARTY_HORN to Spec(anchorX = 0.185f, anchorY = -0.060f, scaleMult = 0.24f, flipWithFacing = true, bobScale = 0.9f, gripPivotX = 0.22f, gripPivotY = 0.55f),
        PropType.TINY_PHONE to Spec(anchorX = 0.175f, anchorY = 0.060f, scaleMult = 0.22f, flipWithFacing = true, bobScale = 0.7f),
        PropType.UMBRELLA to Spec(anchorX = 0.200f, anchorY = -0.085f, scaleMult = 0.46f, flipWithFacing = true, bobScale = 0.3f, gripPivotX = 0.32f, gripPivotY = 0.80f),
        PropType.FLASHLIGHT to Spec(anchorX = 0.195f, anchorY = 0.055f, scaleMult = 0.28f, flipWithFacing = true, bobScale = 0.6f, gripPivotX = 0.26f, gripPivotY = 0.68f),
        PropType.DISCOVERY_FOSSIL to Spec(anchorX = 0.185f, anchorY = 0.065f, scaleMult = 0.25f, bobScale = 0.9f),
        PropType.DISCOVERY_COIN to Spec(anchorX = 0.185f, anchorY = 0.065f, scaleMult = 0.24f, bobScale = 0.9f),
        PropType.DISCOVERY_ROCK to Spec(anchorX = 0.185f, anchorY = 0.065f, scaleMult = 0.25f, bobScale = 0.9f),
        PropType.DISCOVERY_ARTIFACT to Spec(anchorX = 0.185f, anchorY = 0.065f, scaleMult = 0.26f, bobScale = 0.9f),
        PropType.DISCOVERY_BUG to Spec(anchorX = 0.185f, anchorY = 0.065f, scaleMult = 0.25f, flipWithFacing = true, bobScale = 0.9f),
        PropType.DISCOVERY_GEM to Spec(anchorX = 0.185f, anchorY = 0.065f, scaleMult = 0.25f, bobScale = 0.9f)
    )

    fun resolve(prop: PropType, animName: String, yawDeg: Float): PropPlacement? {
        if (prop == PropType.NONE || prop.atlasIndex < 0) return null
        var spec = specs[prop] ?: return null

        // Pose-specific adjustments so props meet DosCom's real face & hands while sitting or picking up
        val isSitting = animName.startsWith("Sit_") || animName == "Crouching"
        val isPickUp = animName == "PickUp"
        if (isSitting) {
            spec = when (prop) {
                PropType.BOOK -> spec.copy(anchorX = 0.13f, anchorY = 0.12f, scaleMult = 0.25f)
                PropType.TREASURE_MAP, PropType.TINY_PHONE -> spec.copy(anchorX = 0.14f, anchorY = 0.11f)
                PropType.PILOT_HAT, PropType.PARTY_HAT, PropType.DETECTIVE_HAT, PropType.PIRATE_HAT,
                PropType.SUNGLASSES, PropType.OVERSIZED_GLASSES, PropType.BINOCULARS -> spec.copy(anchorY = spec.anchorY + 0.115f)
                else -> spec
            }
        } else if (isPickUp && prop == PropType.MAGNIFYING_GLASS) {
            spec = spec.copy(anchorX = 0.17f, anchorY = 0.12f, scaleMult = 0.28f)
        }

        val side = if (yawDeg < -5f) -1f else 1f
        val isEyewear = prop == PropType.SUNGLASSES || prop == PropType.OVERSIZED_GLASSES || prop == PropType.BINOCULARS
        val yawNudge = when {
            isEyewear && yawDeg < -12f -> -0.088f
            isEyewear && yawDeg > 12f -> 0.088f
            yawDeg < -8f -> -0.030f
            yawDeg > 8f -> 0.030f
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
            bobScale = spec.bobScale,
            gripPivotX = if (flipHoriz) 1f - spec.gripPivotX else spec.gripPivotX,
            gripPivotY = spec.gripPivotY
        )
    }
}
