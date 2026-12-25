package com.devenlucaz.doscom.animation

enum class ClimbState {
    IDLE, SLIDING_DOWN, CLIMBING_UP
}

object ClimbEngine {
    var animSpeedMultiplier: Float = 1.0f
    var currentState = ClimbState.IDLE

    fun updateState(newState: ClimbState) {
        currentState = newState
    }
}
