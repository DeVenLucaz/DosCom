package com.devenlucaz.doscom.systems

import android.os.Handler
import android.os.Looper
import com.devenlucaz.doscom.animation.IdleAnimationEngine
import kotlin.random.Random

data class Discovery(val name: String, val emoji: String)

object DiscoverySystem {
    val possibleDiscoveries = listOf(
        Discovery("Ancient Fossil", "🦴"),
        Discovery("Pirate Coin", "🪙"),
        Discovery("Strange Rock", "🪨"),
        Discovery("Mystery Artifact", "🏺"),
        Discovery("Tiny Bug", "🐛"),
        Discovery("Shiny Gem", "💎")
    )
    
    val collection = mutableListOf<Discovery>()
    private val handler = Handler(Looper.getMainLooper())

    fun cancelAll() {
        handler.removeCallbacksAndMessages(null)
    }

    fun triggerDiscovery(engine: IdleAnimationEngine, onUserReaction: (Boolean) -> Unit) {
        handler.removeCallbacksAndMessages(null)
        val discovery = possibleDiscoveries.random()
        collection.add(discovery)

        engine.targetState.activeProp = com.devenlucaz.doscom.character.PropType.NONE
        engine.targetState.bodyRotationY = -20f
        engine.targetState.animationName = "PickUp"
        engine.targetState.animationPlayOnce = true // 1.300s in DosCom.glb

        handler.postDelayed({
            engine.targetState.bodyRotationY = 0f
            engine.targetState.antennaGlow = 1.4f
            engine.targetState.animationName = "Cheering"
            engine.targetState.animationPlayOnce = true // 1.667s
            handler.postDelayed({
                engine.targetState.antennaGlow = 1f
                engine.targetState.animationName = "Idle_A"
                engine.targetState.animationPlayOnce = false
                onUserReaction(true)
            }, 1800)
        }, 1350)
    }

    fun showCollection() {
        // Show items one by one
    }
}
