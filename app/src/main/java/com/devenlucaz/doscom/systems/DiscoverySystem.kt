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
        engine.targetState.animationName = "PickUp"
        engine.targetState.animationPlayOnce = true

        handler.postDelayed({
            engine.targetState.animationName = "Cheering"
            engine.targetState.animationPlayOnce = true
            handler.postDelayed({
                engine.targetState.animationName = "Idle_A"
                engine.targetState.animationPlayOnce = false
                onUserReaction(true)
            }, 3000)
        }, 1200)
    }

    fun showCollection() {
        // Show items one by one
    }
}
