package com.devenlucaz.doscom.character

data class AnimationState(
    var bodyOffsetY: Float = 0f,
    var bodyOffsetX: Float = 0f,
    var bodyRotation: Float = 0f, // Z-axis roll
    var bodyRotationY: Float = 0f, // Y-axis yaw
    var scaleX: Float = 1f,
    var squashY: Float = 1f,
    var antennaGlow: Float = 1f,
    var scale: Float = 1f,
    var activeProp: PropType = PropType.NONE,
    var animationName: String = "Idle_A",
    var animationPlayOnce: Boolean = false,
    var animationSpeed: Float = 1f
)
