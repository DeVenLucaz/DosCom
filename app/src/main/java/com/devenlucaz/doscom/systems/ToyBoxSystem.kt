package com.devenlucaz.doscom.systems

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.devenlucaz.doscom.animation.IdleAnimationEngine
import com.devenlucaz.doscom.animation.WanderEngine
import com.devenlucaz.doscom.brain.AppPreferenceMemory
import com.devenlucaz.doscom.brain.BrainInput
import com.devenlucaz.doscom.brain.PersonalityEvent
import com.devenlucaz.doscom.brain.PersonalityGrowth
import com.devenlucaz.doscom.character.PropType
import kotlin.random.Random

object ToyBoxSystem {
    private val handler = Handler(Looper.getMainLooper())

    val toyOrder = listOf(
        PropType.FISHING_ROD,      // 0
        PropType.TREASURE_MAP,     // 1
        PropType.MAGNIFYING_GLASS, // 2
        PropType.CARDBOARD_SWORD,  // 3
        PropType.BINOCULARS,       // 4
        PropType.BOOK              // 5
    )

    fun indexOf(toy: PropType): Int = toyOrder.indexOf(toy)

    fun selectToy(context: Context, brainPreferredIdx: Int = -1): PropType {
        // Quiet apps strongly favor calm toys (BOOK or UMBRELLA)
        if (AppPreferenceMemory.shouldBeQuiet(BrainInput.lastAppCategory)) {
            return if (Random.nextFloat() < 0.65f) PropType.BOOK else PropType.UMBRELLA
        }
        val appBest = AppPreferenceMemory.getBestToyIndex(BrainInput.lastAppCategory)
        if (appBest in toyOrder.indices && Random.nextFloat() < 0.45f) {
            return toyOrder[appBest]
        }
        if (brainPreferredIdx in toyOrder.indices && Random.nextFloat() < 0.60f) {
            return toyOrder[brainPreferredIdx]
        }
        val r = Random.nextInt(100)
        // Earned Props rule: decorative stickers stay triggered by user commands / events,
        // while random play focuses on active interactive toys.
        return when {
            r < 20 -> PropType.FISHING_ROD
            r < 36 -> PropType.TREASURE_MAP
            r < 56 -> PropType.MAGNIFYING_GLASS
            r < 72 -> PropType.CARDBOARD_SWORD
            r < 86 -> PropType.BINOCULARS
            else -> PropType.BOOK
        }
    }

    fun cancelAll() {
        handler.removeCallbacksAndMessages(null)
        DiscoverySystem.cancelAll()
    }

    fun startToyActivity(
        toy: PropType,
        engine: IdleAnimationEngine,
        context: Context? = null,
        wanderEngine: WanderEngine? = null,
        exploreBounds: Pair<Int, Int>? = null,
        onDiscovery: ((Discovery) -> Unit)? = null,
        onSleepRequested: (() -> Unit)? = null,
        onComplete: (() -> Unit)? = null
    ) {
        cancelAll()
        context?.let { PersonalityGrowth.record(PersonalityEvent.TOY_PLAYED, it) }

        val speed = engine.animSpeedMultiplier.coerceIn(0.25f, 3f)
        fun scaledMs(ms: Long): Long = (ms / speed).toLong().coerceAtLeast(350L)

        when (toy) {
            PropType.BOOK -> {
                engine.targetState.activeProp = PropType.BOOK
                engine.targetState.bodyRotationY = -20f
                engine.targetState.animationName = "Sit_Floor_Down"
                engine.targetState.animationPlayOnce = true
                handler.postDelayed({
                    engine.targetState.animationName = "Holding_A"
                    engine.targetState.animationPlayOnce = false
                    handler.postDelayed({
                        engine.targetState.activeProp = PropType.NONE
                        engine.targetState.bodyRotationY = 0f
                        if (onSleepRequested != null && Random.nextFloat() < 0.65f) {
                            onSleepRequested.invoke()
                        } else {
                            engine.targetState.animationName = "Sit_Floor_StandUp"
                            engine.targetState.animationPlayOnce = true
                            handler.postDelayed({
                                engine.targetState.animationName = "Idle_A"
                                engine.targetState.animationPlayOnce = false
                                onComplete?.invoke()
                            }, scaledMs(1150L))
                        }
                    }, scaledMs(3800L))
                }, scaledMs(1000L))
            }
            PropType.MAGNIFYING_GLASS -> {
                engine.targetState.activeProp = PropType.MAGNIFYING_GLASS
                val holdForShowAndTell = onDiscovery != null && context != null &&
                    com.devenlucaz.doscom.mode.ModeManager.getMode(context) != com.devenlucaz.doscom.mode.CompanionMode.ALIVE
                DiscoverySystem.triggerDiscovery(
                    engine = engine,
                    context = context,
                    onDiscovery = onDiscovery,
                    holdPropForShowAndTell = holdForShowAndTell
                ) {
                    onComplete?.invoke()
                }
            }
            PropType.TREASURE_MAP -> {
                engine.targetState.activeProp = PropType.TREASURE_MAP
                val digAtSpot = {
                    engine.targetState.bodyRotationY = -20f
                    engine.targetState.animationName = "Holding_B"
                    engine.targetState.animationPlayOnce = false
                    handler.postDelayed({
                        engine.targetState.animationName = "Digging"
                        handler.postDelayed({
                            engine.targetState.activeProp = PropType.NONE
                            engine.targetState.bodyRotationY = 0f
                            engine.targetState.animationName = "Idle_A"
                            onComplete?.invoke()
                        }, scaledMs(2800L))
                    }, scaledMs(1250L))
                }

                if (wanderEngine != null && exploreBounds != null) {
                    val (minX, maxX) = exploreBounds
                    val span = (maxX - minX).coerceAtLeast(2)
                    val wp1 = minX + (span * 0.25f).toInt()
                    val wp2 = minX + (span * 0.78f).toInt()
                    wanderEngine.walkTo(wp1, animName = "Walking_B") {
                        engine.targetState.animationName = "Holding_B"
                        handler.postDelayed({
                            wanderEngine.walkTo(wp2, animName = "Walking_C") {
                                digAtSpot()
                            }
                        }, scaledMs(900L))
                    }
                } else {
                    digAtSpot()
                }
            }
            PropType.FISHING_ROD -> {
                engine.targetState.activeProp = PropType.FISHING_ROD
                engine.targetState.bodyRotationY = -30f
                engine.targetState.animationName = "Fishing_Cast" // 1.933s
                engine.targetState.animationPlayOnce = true
                handler.postDelayed({
                    engine.targetState.animationName = "Fishing_Idle"
                    engine.targetState.animationPlayOnce = false
                    handler.postDelayed({
                        engine.targetState.animationName = "Fishing_Bite"
                        engine.targetState.animationPlayOnce = true
                        handler.postDelayed({
                            engine.targetState.animationName = "Fishing_Tug"
                            engine.targetState.animationPlayOnce = false
                            handler.postDelayed({
                                engine.targetState.animationName = "Fishing_Reeling"
                                engine.targetState.animationPlayOnce = false
                                handler.postDelayed({
                                    engine.targetState.animationName = "Fishing_Catch" // 3.233s
                                    engine.targetState.animationPlayOnce = true
                                    handler.postDelayed({
                                        engine.targetState.activeProp = PropType.NONE
                                        engine.targetState.bodyRotationY = 0f
                                        engine.targetState.animationName = "Idle_A"
                                        engine.targetState.animationPlayOnce = false
                                        onComplete?.invoke()
                                    }, scaledMs(3250L))
                                }, scaledMs(1350L))
                            }, scaledMs(1100L))
                        }, scaledMs(900L))
                    }, scaledMs(2200L))
                }, scaledMs(1950L))
            }
            PropType.CARDBOARD_SWORD -> {
                engine.targetState.activeProp = toy
                engine.targetState.bodyRotationY = -15f
                engine.targetState.animationName = "Melee_1H_Attack_Chop" // 1.067s
                engine.targetState.animationPlayOnce = true
                handler.postDelayed({
                    engine.targetState.activeProp = PropType.NONE
                    engine.targetState.bodyRotationY = 0f
                    engine.targetState.animationName = "Idle_A"
                    engine.targetState.animationPlayOnce = false
                    onComplete?.invoke()
                }, scaledMs(1250L))
            }
            else -> {
                engine.targetState.activeProp = toy
                engine.targetState.bodyRotationY = 0f
                engine.targetState.animationName = "Idle_B"
                engine.targetState.animationPlayOnce = false
                handler.postDelayed({
                    engine.targetState.activeProp = PropType.NONE
                    engine.targetState.animationName = "Idle_A"
                    onComplete?.invoke()
                }, scaledMs(4000L))
            }
        }
    }
}
