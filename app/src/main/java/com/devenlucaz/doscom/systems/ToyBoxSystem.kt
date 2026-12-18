package com.devenlucaz.doscom.systems

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.devenlucaz.doscom.animation.IdleAnimationEngine
import com.devenlucaz.doscom.character.PropType
import kotlin.random.Random

object ToyBoxSystem {
    private val handler = Handler(Looper.getMainLooper())

    fun selectToy(context: Context): PropType {
        val r = Random.nextInt(100)
        return when {
            r < 20 -> PropType.FISHING_ROD
            r < 35 -> PropType.TREASURE_MAP
            r < 55 -> PropType.MAGNIFYING_GLASS
            r < 65 -> PropType.CARDBOARD_SWORD
            r < 80 -> PropType.BINOCULARS
            else -> PropType.BOOK
        }
    }

    fun cancelAll() {
        handler.removeCallbacksAndMessages(null)
        DiscoverySystem.cancelAll()
    }

    fun startToyActivity(toy: PropType, engine: IdleAnimationEngine) {
        handler.removeCallbacksAndMessages(null)
        when (toy) {
            PropType.BOOK -> {
                engine.targetState.activeProp = PropType.BOOK
                engine.targetState.animationName = "Sit_Floor_Idle"
                engine.targetState.animationPlayOnce = false
                handler.postDelayed({
                    engine.targetState.activeProp = PropType.NONE
                    engine.targetState.animationName = "Idle_A"
                }, 4000)
            }
            PropType.MAGNIFYING_GLASS -> {
                engine.targetState.activeProp = PropType.MAGNIFYING_GLASS
                DiscoverySystem.triggerDiscovery(engine) { }
            }
            PropType.TREASURE_MAP -> {
                engine.targetState.activeProp = PropType.TREASURE_MAP
                engine.targetState.animationName = "Holding_A"
                engine.targetState.animationPlayOnce = false
                handler.postDelayed({
                    engine.targetState.animationName = "Digging"
                    handler.postDelayed({
                        engine.targetState.activeProp = PropType.NONE
                        engine.targetState.animationName = "Idle_A"
                    }, 3000)
                }, 2000)
            }
            PropType.FISHING_ROD -> {
                engine.targetState.activeProp = PropType.FISHING_ROD
                engine.targetState.animationName = "Fishing_Cast"
                engine.targetState.animationPlayOnce = true
                handler.postDelayed({
                    engine.targetState.animationName = "Fishing_Idle"
                    engine.targetState.animationPlayOnce = false
                    handler.postDelayed({
                        engine.targetState.animationName = "Fishing_Catch"
                        engine.targetState.animationPlayOnce = true
                        handler.postDelayed({
                            engine.targetState.activeProp = PropType.NONE
                            engine.targetState.animationName = "Idle_A"
                            engine.targetState.animationPlayOnce = false
                        }, 2000)
                    }, 4000)
                }, 1500)
            }
            PropType.CARDBOARD_SWORD -> {
                engine.targetState.activeProp = toy
                engine.targetState.animationName = "Melee_1H_Attack_Chop"
                engine.targetState.animationPlayOnce = true
                handler.postDelayed({
                    engine.targetState.activeProp = PropType.NONE
                    engine.targetState.animationName = "Idle_A"
                    engine.targetState.animationPlayOnce = false
                }, 2500)
            }
            else -> {
                engine.targetState.activeProp = toy
                engine.targetState.animationName = "Idle_B"
                engine.targetState.animationPlayOnce = false
                handler.postDelayed({
                    engine.targetState.activeProp = PropType.NONE
                    engine.targetState.animationName = "Idle_A"
                }, 4000)
            }
        }
    }
}
