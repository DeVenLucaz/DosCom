package com.devenlucaz.doscom.animation

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.devenlucaz.doscom.brain.BrainInput
import com.devenlucaz.doscom.brain.BrainManager
import com.devenlucaz.doscom.brain.PersonalityEvent
import com.devenlucaz.doscom.brain.PersonalityGrowth
import com.devenlucaz.doscom.brain.PersonalityType
import com.devenlucaz.doscom.character.PropType
import com.devenlucaz.doscom.systems.Discovery
import com.devenlucaz.doscom.systems.ToyBoxSystem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.random.Random

object RoutineEngine {
    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())

    @Volatile private var isActivityRunning = false
    @Volatile private var pendingRewardInputs: FloatArray? = null
    @Volatile private var pendingRewardOutputs: IntArray? = null
    @Volatile private var lastExecutedInputs: FloatArray? = null
    @Volatile private var lastExecutedOutputs: IntArray? = null

    // Animation clusters mapped to brain outputs 0-14
    private val chillAnimations = listOf(
        "Sit_Floor_Down", // 0
        "Lie_Down",       // 1
        "Push_Ups",       // 2
        "Sit_Ups",        // 3
        "Waving",         // 4
        "Cheering"        // 5
    )

    private val workAnimations = listOf(
        "Working_A",      // 6
        "Working_B",      // 7
        "Pickaxing",      // 8
        "Hammering",      // 9
        "Digging"         // 10
    )

    private val magicAnimations = listOf(
        "Ranged_Magic_Spellcasting",    // 11
        "Throw",                        // 12
        "Melee_Unarmed_Attack_Punch_A", // 13
        "Dodge_Backward"                // 14
    )

    fun reinforceLastInteraction(context: Context, reward: Float) {
        val appContext = context.applicationContext
        val cachedInputs = lastExecutedInputs?.clone()
        val cachedOutputs = lastExecutedOutputs?.clone()
        scope.launch {
            BrainManager.init(appContext)
            val inputs = cachedInputs ?: BrainInput.buildInputs(appContext)
            val targets = cachedOutputs ?: BrainManager.brain.think(inputs)
            BrainManager.brain.learn(inputs, targets, reward = reward)
            BrainManager.brain.save(appContext)
        }
    }

    /**
     * Called when the user taps/drags/reacts to the character.
     * Aborts any running routine sequence, cancels pending wander, sends negative reward if
     * interrupted within the reinforcement window, and returns true if an activity was active.
     */
    fun interruptCurrentActivity(
        context: Context,
        wanderEngine: WanderEngine,
        idleEngine: IdleAnimationEngine,
        scheduleNext: Boolean = true
    ): Boolean {
        val wasRunning = isActivityRunning
        isActivityRunning = false
        handler.removeCallbacksAndMessages(null)
        ToyBoxSystem.cancelAll()
        idleEngine.targetState.activeProp = PropType.NONE
        wanderEngine.cancelWander()

        val inputs = pendingRewardInputs
        val targets = pendingRewardOutputs
        pendingRewardInputs = null
        pendingRewardOutputs = null

        if (inputs != null && targets != null) {
            val appContext = context.applicationContext
            scope.launch {
                BrainManager.init(appContext)
                BrainManager.brain.learn(inputs, targets, reward = -0.5f)
                BrainManager.brain.save(appContext)
            }
        }

        if (!wasRunning) return false

        if (scheduleNext) {
            idleThenWander(wanderEngine, idleEngine)
        } else {
            idleEngine.targetState.bodyRotationY = 0f
            idleEngine.targetState.antennaGlow = 1f
            setAnim(idleEngine, "Idle_A", false)
        }
        return true
    }

    fun stopAll() {
        isActivityRunning = false
        pendingRewardInputs = null
        pendingRewardOutputs = null
        ToyBoxSystem.cancelAll()
        handler.removeCallbacksAndMessages(null)
    }

    fun chooseNextActivity(
        context: Context,
        wanderEngine: WanderEngine,
        idleEngine: IdleAnimationEngine,
        onDiscoveryFound: ((Discovery) -> Unit)? = null
    ) {
        handler.removeCallbacksAndMessages(null)
        if (idleEngine.isSleeping) {
            isActivityRunning = false
            handler.postDelayed({ chooseNextActivity(context, wanderEngine, idleEngine, onDiscoveryFound) }, 30000)
            return
        }

        val appContext = context.applicationContext
        PersonalityGrowth.record(PersonalityEvent.IDLE_OBSERVED, appContext)
        scope.launch {
            BrainManager.init(appContext)
            val inputs = BrainInput.buildInputs(appContext)
            val decisions = BrainManager.brain.think(inputs)
            val confidence = BrainManager.brain.lastConfidence

            withContext(Dispatchers.Main) {
                if (idleEngine.isSleeping) return@withContext

                val dominant = PersonalityGrowth.getDominantType()
                val toyChance = if (dominant == PersonalityType.PLAYFUL || dominant == PersonalityType.EXPLORER) 0.30f else 0.22f
                if (Random.nextFloat() < toyChance) {
                    isActivityRunning = true
                    val toy = ToyBoxSystem.selectToy(appContext)
                    ToyBoxSystem.startToyActivity(
                        toy = toy,
                        engine = idleEngine,
                        context = appContext,
                        onDiscovery = onDiscoveryFound,
                        onComplete = {
                            if (!idleEngine.isSleeping) {
                                idleThenWander(wanderEngine, idleEngine)
                            }
                        }
                    )
                    return@withContext
                }

                val useBrain = confidence > 15f
                val category = if (useBrain) {
                    val roll = Random.nextFloat()
                    when {
                        roll < 0.5f -> 0  // 50% chill
                        roll < 0.8f -> 1  // 30% work
                        else -> 2         // 20% magic
                    }
                } else {
                    Random.nextInt(3)
                }

                val animId: Int
                val chosenAnimation: String
                val clusterId: Int

                when (category) {
                    0 -> {
                        animId = if (useBrain) decisions[0].coerceIn(0, 5) else Random.nextInt(6)
                        chosenAnimation = chillAnimations[animId]
                        clusterId = 0
                    }
                    1 -> {
                        animId = if (useBrain) (decisions[1] - 6).coerceIn(0, 4) else Random.nextInt(5)
                        chosenAnimation = workAnimations[animId]
                        clusterId = 1
                    }
                    else -> {
                        animId = if (useBrain) (decisions[2] - 11).coerceIn(0, 3) else Random.nextInt(4)
                        chosenAnimation = magicAnimations[animId]
                        clusterId = 2
                    }
                }

                val targetOutputs = intArrayOf(
                    if (clusterId == 0) animId else -1,
                    if (clusterId == 1) animId + 6 else -1,
                    if (clusterId == 2) animId + 11 else -1
                )
                lastExecutedInputs = inputs.clone()
                lastExecutedOutputs = targetOutputs.clone()
                pendingRewardInputs = inputs.clone()
                pendingRewardOutputs = targetOutputs.clone()
                isActivityRunning = true

                handler.postDelayed({
                    val rewardIn = pendingRewardInputs
                    val rewardOut = pendingRewardOutputs
                    if (rewardIn != null && rewardOut != null) {
                        pendingRewardInputs = null
                        pendingRewardOutputs = null
                        scope.launch {
                            BrainManager.brain.learn(rewardIn, rewardOut, reward = 0.3f)
                            BrainManager.brain.save(appContext)
                        }
                    }
                }, 8000)

                executeActivity(chosenAnimation, wanderEngine, idleEngine)
            }
        }
    }

    private fun setAnim(engine: IdleAnimationEngine, name: String, once: Boolean) {
        engine.targetState.animationName = name
        engine.targetState.animationPlayOnce = once
    }

    private fun scaledMs(baseMs: Long, engine: IdleAnimationEngine): Long {
        val speed = engine.animSpeedMultiplier.coerceIn(0.25f, 3f)
        return (baseMs / speed).toLong().coerceAtLeast(300L)
    }

    private fun idleThenWander(wanderEngine: WanderEngine, idleEngine: IdleAnimationEngine) {
        isActivityRunning = false
        idleEngine.targetState.bodyRotationY = 0f
        idleEngine.targetState.antennaGlow = 1f
        setAnim(idleEngine, "Idle_A", false)
        val breatheMs = Random.nextLong(30000, 120000)
        handler.postDelayed({
            wanderEngine.scheduleWander()
        }, breatheMs)
    }

    private fun executeActivity(animName: String, wanderEngine: WanderEngine, idleEngine: IdleAnimationEngine) {
        when (animName) {
            "Sit_Floor_Down" -> {
                idleEngine.targetState.bodyRotationY = -20f
                setAnim(idleEngine, "Sit_Floor_Down", true) // 1.000s in DosCom.glb
                handler.postDelayed({
                    setAnim(idleEngine, "Sit_Floor_Idle", false)
                    val holdMs = Random.nextLong(60000, 180000)
                    handler.postDelayed({
                        setAnim(idleEngine, "Sit_Floor_StandUp", true) // 1.133s
                        handler.postDelayed({
                            idleThenWander(wanderEngine, idleEngine)
                        }, scaledMs(1200L, idleEngine))
                    }, holdMs)
                }, scaledMs(1050L, idleEngine))
            }

            "Lie_Down" -> {
                idleEngine.targetState.bodyRotationY = -35f
                idleEngine.targetState.antennaGlow = 0.65f
                setAnim(idleEngine, "Lie_Down", true) // 3.000s in DosCom.glb
                handler.postDelayed({
                    setAnim(idleEngine, "Lie_Idle", false)
                    val holdMs = Random.nextLong(90000, 300000)
                    handler.postDelayed({
                        idleEngine.targetState.antennaGlow = 1f
                        setAnim(idleEngine, "Lie_StandUp", true) // 2.333s
                        handler.postDelayed({
                            idleThenWander(wanderEngine, idleEngine)
                        }, scaledMs(2400L, idleEngine))
                    }, holdMs)
                }, scaledMs(3050L, idleEngine))
            }

            "Push_Ups", "Sit_Ups" -> {
                idleEngine.targetState.bodyRotationY = -45f
                setAnim(idleEngine, animName, false)
                val holdMs = Random.nextLong(15000, 40000)
                handler.postDelayed({
                    idleThenWander(wanderEngine, idleEngine)
                }, holdMs)
            }

            "Waving" -> {
                idleEngine.targetState.bodyRotationY = 0f
                setAnim(idleEngine, "Waving", true) // 2.133s
                handler.postDelayed({
                    idleThenWander(wanderEngine, idleEngine)
                }, scaledMs(2200L, idleEngine))
            }

            "Cheering" -> {
                idleEngine.targetState.bodyRotationY = 0f
                idleEngine.targetState.antennaGlow = 1.35f
                setAnim(idleEngine, "Cheering", true) // 1.667s
                handler.postDelayed({
                    idleThenWander(wanderEngine, idleEngine)
                }, scaledMs(1750L, idleEngine))
            }

            "Working_A", "Working_B", "Pickaxing", "Hammering", "Digging" -> {
                idleEngine.targetState.bodyRotationY = -20f
                setAnim(idleEngine, animName, false)
                val holdMs = Random.nextLong(20000, 60000)
                handler.postDelayed({
                    idleThenWander(wanderEngine, idleEngine)
                }, holdMs)
            }

            "Ranged_Magic_Spellcasting" -> {
                idleEngine.targetState.bodyRotationY = 0f
                idleEngine.targetState.antennaGlow = 1.5f
                setAnim(idleEngine, animName, true) // 0.667s
                handler.postDelayed({
                    idleThenWander(wanderEngine, idleEngine)
                }, scaledMs(950L, idleEngine))
            }

            "Throw" -> {
                idleEngine.targetState.bodyRotationY = -15f
                setAnim(idleEngine, animName, true) // 1.367s
                handler.postDelayed({
                    idleThenWander(wanderEngine, idleEngine)
                }, scaledMs(1450L, idleEngine))
            }

            "Melee_Unarmed_Attack_Punch_A" -> {
                idleEngine.targetState.bodyRotationY = -15f
                setAnim(idleEngine, animName, true) // 1.167s
                handler.postDelayed({
                    idleThenWander(wanderEngine, idleEngine)
                }, scaledMs(1250L, idleEngine))
            }

            "Dodge_Backward" -> {
                idleEngine.targetState.bodyRotationY = 0f
                setAnim(idleEngine, animName, true) // 0.400s
                handler.postDelayed({
                    idleThenWander(wanderEngine, idleEngine)
                }, scaledMs(700L, idleEngine))
            }

            else -> {
                setAnim(idleEngine, animName, false)
                handler.postDelayed({
                    idleThenWander(wanderEngine, idleEngine)
                }, Random.nextLong(10000, 30000))
            }
        }
    }
}
