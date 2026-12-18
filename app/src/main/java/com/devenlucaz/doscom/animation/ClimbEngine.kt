package com.devenlucaz.doscom.animation

import android.os.Handler

enum class ClimbState {
    IDLE, PREP, CLIMBING, MID_REST, PULLING_OVER, SLIDING_DOWN, FALLING, LANDING
}

object ClimbEngine {
    
    var animSpeedMultiplier: Float = 1.0f
    var currentState = ClimbState.IDLE

    fun updateState(newState: ClimbState) {
        currentState = newState
    }

    fun startClimb(engine: IdleAnimationEngine, handler: Handler) {
        if (currentState != ClimbState.IDLE) return

        val mult = (1.0f / animSpeedMultiplier.coerceIn(0.25f, 3.0f))

        // 1. PREP
        updateState(ClimbState.PREP)
        engine.targetState.bodyRotationY = -90f
        engine.targetState.animationName = "Jump_Start"
        engine.targetState.animationPlayOnce = true

        handler.postDelayed({
            // 2. CLIMBING
            updateState(ClimbState.CLIMBING)
            engine.targetState.animationName = "Jump_Idle"
            engine.targetState.animationPlayOnce = false

            handler.postDelayed({
                // 3. PULLING_OVER
                updateState(ClimbState.PULLING_OVER)
                engine.targetState.animationName = "Interact"
                engine.targetState.animationPlayOnce = true

                handler.postDelayed({
                    // 4. LANDING
                    updateState(ClimbState.LANDING)
                    engine.targetState.bodyRotationY = 0f
                    engine.targetState.animationName = "Jump_Land"
                    engine.targetState.animationPlayOnce = true

                    handler.postDelayed({
                        engine.targetState.animationName = "Idle_A"
                        engine.targetState.animationPlayOnce = false
                        updateState(ClimbState.IDLE)
                    }, (700 * mult).toLong())
                }, (900 * mult).toLong())
            }, (1000 * mult).toLong())
        }, (450 * mult).toLong())
    }
}
