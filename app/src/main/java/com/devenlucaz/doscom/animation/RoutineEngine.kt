package com.devenlucaz.doscom.animation

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.devenlucaz.doscom.brain.AppPreferenceMemory
import com.devenlucaz.doscom.brain.BrainAutonomy
import com.devenlucaz.doscom.brain.BrainInput
import com.devenlucaz.doscom.brain.BrainManager
import com.devenlucaz.doscom.brain.DosCombrain
import com.devenlucaz.doscom.brain.GroomingEvent
import com.devenlucaz.doscom.brain.LifeLoopEngine
import com.devenlucaz.doscom.brain.PersonalityEvent
import com.devenlucaz.doscom.brain.PersonalityGrowth
import com.devenlucaz.doscom.brain.PersonalityType
import com.devenlucaz.doscom.character.PropType
import com.devenlucaz.doscom.systems.Discovery
import com.devenlucaz.doscom.systems.HomeCornerSystem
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
    @Volatile var isBrainFrozenForGhost = false
    @Volatile private var pendingRewardInputs: FloatArray? = null
    @Volatile private var pendingRewardOutputs: IntArray? = null
    @Volatile private var pendingToyIdx: Int = -1
    @Volatile private var lastExecutedInputs: FloatArray? = null
    @Volatile private var lastExecutedOutputs: IntArray? = null
    @Volatile private var lastExecutedToyIdx: Int = -1
    @Volatile var lastActivityStartedMs: Long = 0L
        private set

    // Animation clusters mapped to brain outputs 0-14 (+ 15..20 toys, 21 HomeNap)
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

    fun hasRecentExecutedRoutine(withinMs: Long = 30_000L): Boolean {
        val elapsed = System.currentTimeMillis() - lastActivityStartedMs
        return lastExecutedInputs != null && lastExecutedOutputs != null && elapsed in 0..withinMs
    }

    fun reinforceLastInteraction(context: Context, reward: Float) {
        val appContext = context.applicationContext
        val cachedInputs = lastExecutedInputs?.clone()
        val cachedOutputs = lastExecutedOutputs?.clone()
        val toyIdx = lastExecutedToyIdx
        val category = BrainInput.lastAppCategory
        scope.launch {
            BrainManager.init(appContext)
            val inputs = cachedInputs ?: BrainInput.buildInputs(appContext)
            val targets = cachedOutputs ?: run {
                val d = BrainManager.brain.think(inputs)
                val cat = d[4].coerceIn(0, 4)
                val chosenOut = when (cat) {
                    DosCombrain.CAT_HOME_NAP -> 21
                    else -> d[cat]
                }
                intArrayOf(chosenOut)
            }
            BrainManager.brain.learn(inputs, targets, reward = reward)
            BrainManager.saveDebounced(appContext)
            AppPreferenceMemory.recordOutcome(appContext, category, toyIdx, reward)
        }
    }

    /**
     * Called when an active routine is interrupted (drag, app switch, explicit command, or negative reaction).
     * App switches and gentle repositions cancel silently ([penalizeIfPending] = false);
     * only explicit negative reactions/dismissals or fast flings penalize the brain when not frozen in Ghost Mode.
     */
    fun interruptCurrentActivity(
        context: Context,
        wanderEngine: WanderEngine,
        idleEngine: IdleAnimationEngine,
        scheduleNext: Boolean = true,
        penalizeIfPending: Boolean = false
    ): Boolean {
        val wasRunning = isActivityRunning
        isActivityRunning = false
        handler.removeCallbacksAndMessages(null)
        ToyBoxSystem.cancelAll()
        idleEngine.targetState.activeProp = PropType.NONE
        idleEngine.cancelSleepPreparation()
        wanderEngine.cancelWander()

        val inputs = pendingRewardInputs
        val targets = pendingRewardOutputs
        val toyIdx = pendingToyIdx
        pendingRewardInputs = null
        pendingRewardOutputs = null
        pendingToyIdx = -1

        if (penalizeIfPending && !isBrainFrozenForGhost && inputs != null && targets != null) {
            val appContext = context.applicationContext
            val activeCategory = BrainInput.lastAppCategory
            scope.launch {
                BrainManager.init(appContext)
                BrainManager.brain.learn(inputs, targets, reward = -0.45f)
                BrainManager.saveDebounced(appContext)
                AppPreferenceMemory.recordOutcome(appContext, activeCategory, toyIdx, -0.45f)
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
        pendingToyIdx = -1
        ToyBoxSystem.cancelAll()
        handler.removeCallbacksAndMessages(null)
    }

    fun chooseNextActivity(
        context: Context,
        wanderEngine: WanderEngine,
        idleEngine: IdleAnimationEngine,
        exploreBounds: Pair<Int, Int>? = null,
        onDiscoveryFound: ((Discovery) -> Unit)? = null
    ) {
        handler.removeCallbacksAndMessages(null)
        if (idleEngine.isSleeping) {
            isActivityRunning = false
            handler.postDelayed({ chooseNextActivity(context, wanderEngine, idleEngine, exploreBounds, onDiscoveryFound) }, 30000)
            return
        }

        val appContext = context.applicationContext
        if (!isBrainFrozenForGhost) {
            PersonalityGrowth.record(PersonalityEvent.IDLE_OBSERVED, appContext)
        }
        scope.launch {
            BrainManager.init(appContext)
            val inputs = BrainInput.buildInputs(appContext)
            val decisions = BrainManager.brain.think(inputs)
            val confidence = BrainManager.brain.lastConfidence
            val learnedSteps = BrainManager.brain.totalLearnSteps

            withContext(Dispatchers.Main) {
                if (idleEngine.isSleeping) return@withContext

                val isQuietApp = AppPreferenceMemory.shouldBeQuiet(BrainInput.lastAppCategory)
                val dominant = PersonalityGrowth.getDominantType()
                val useBrain = confidence > 4.0f || learnedSteps >= 5
                val brainCategory = decisions[4]
                val snap = BrainAutonomy.model.snapshot()
                val nowCal = java.util.Calendar.getInstance()
                val isChargingNow = BrainInput.getBatteryInfo(appContext).second
                LifeLoopEngine.evaluateArc(
                    hour = nowCal.get(java.util.Calendar.HOUR_OF_DAY),
                    isCharging = isChargingNow,
                    isQuietApp = isQuietApp,
                    snapshot = snap
                )

                // Decide cluster using learned Brain (80% exploit, 20% explore), LifeLoop arc continuity,
                // Grooming & Quiet-App protection
                val baseCategory: Int = when {
                    isQuietApp -> {
                        if (HomeCornerSystem.hasHomeCorner() && Random.nextFloat() < 0.45f) {
                            DosCombrain.CAT_HOME_NAP
                        } else if (Random.nextFloat() < 0.25f) {
                            DosCombrain.CAT_TOY
                        } else {
                            DosCombrain.CAT_CHILL
                        }
                    }
                    snap.shyness >= 0.58f && Random.nextFloat() < 0.55f -> DosCombrain.CAT_CHILL
                    snap.energy < 0.26f && Random.nextFloat() < 0.45f -> {
                        if (HomeCornerSystem.hasHomeCorner()) DosCombrain.CAT_HOME_NAP else DosCombrain.CAT_CHILL
                    }
                    useBrain && Random.nextFloat() < 0.80f -> brainCategory
                    else -> {
                        val toyBias = if (dominant == PersonalityType.PLAYFUL || dominant == PersonalityType.EXPLORER) 0.22f else 0.16f
                        val roll = Random.nextFloat()
                        when {
                            HomeCornerSystem.hasHomeCorner() && roll < 0.12f -> DosCombrain.CAT_HOME_NAP
                            roll < 0.12f + toyBias -> DosCombrain.CAT_TOY
                            roll < 0.56f -> DosCombrain.CAT_CHILL
                            roll < 0.82f -> DosCombrain.CAT_WORK
                            else -> DosCombrain.CAT_MAGIC
                        }
                    }
                }
                val category: Int = LifeLoopEngine.nudgeCategory(
                    brainCategory = baseCategory,
                    isQuietApp = isQuietApp,
                    hasHomeCorner = HomeCornerSystem.hasHomeCorner()
                )

                lastActivityStartedMs = System.currentTimeMillis()
                val activeCatAtStart = BrainInput.lastAppCategory

                if (category == DosCombrain.CAT_HOME_NAP) {
                    val home = HomeCornerSystem.getHomeCorner(appContext)
                    val targetOut = intArrayOf(21)
                    BrainAutonomy.recordChoice(appContext, "Resting at Home Corner")
                    registerPendingReward(appContext, inputs, targetOut, -1, activeCatAtStart)
                    isActivityRunning = true
                    if (home != null) {
                        wanderEngine.walkTo(home.x.toInt(), home.y.toInt(), animName = "Walking_A") {
                            executeActivity("Sit_Floor_Down", wanderEngine, idleEngine)
                        }
                    } else {
                        executeActivity("Sit_Floor_Down", wanderEngine, idleEngine)
                    }
                    return@withContext
                }

                if (category == DosCombrain.CAT_TOY) {
                    val brainToyIdx = (decisions[3] - 15).coerceIn(0, 5)
                    val toy = ToyBoxSystem.selectToy(appContext, brainToyIdx)
                    val toyIdx = ToyBoxSystem.indexOf(toy)
                    val outIdx = if (toyIdx in 0..5) 15 + toyIdx else 15
                    BrainAutonomy.recordGrooming(appContext, GroomingEvent.TOY_ENJOYED)
                    BrainAutonomy.recordChoice(appContext, "Grabbed ${toy.name.lowercase().replace('_', ' ')}")
                    registerPendingReward(appContext, inputs, intArrayOf(outIdx), toyIdx, activeCatAtStart)
                    isActivityRunning = true
                    ToyBoxSystem.startToyActivity(
                        toy = toy,
                        engine = idleEngine,
                        context = appContext,
                        wanderEngine = wanderEngine,
                        exploreBounds = exploreBounds,
                        onDiscovery = onDiscoveryFound,
                        onSleepRequested = {
                            isActivityRunning = false
                            idleEngine.triggerBookNap()
                        },
                        onComplete = {
                            if (!idleEngine.isSleeping) {
                                idleThenWander(wanderEngine, idleEngine)
                            }
                        }
                    )
                    return@withContext
                }

                val outIdx: Int
                val chosenAnimation: String
                when (category) {
                    DosCombrain.CAT_CHILL -> {
                        val safeChill = if (isQuietApp) Random.nextInt(2) else if (useBrain) decisions[0].coerceIn(0, 5) else Random.nextInt(6)
                        outIdx = safeChill
                        chosenAnimation = chillAnimations[safeChill]
                    }
                    DosCombrain.CAT_WORK -> {
                        val idx = if (useBrain) (decisions[1] - 6).coerceIn(0, 4) else Random.nextInt(5)
                        outIdx = 6 + idx
                        chosenAnimation = workAnimations[idx]
                    }
                    else -> {
                        val idx = if (useBrain) (decisions[2] - 11).coerceIn(0, 3) else Random.nextInt(4)
                        outIdx = 11 + idx
                        chosenAnimation = magicAnimations[idx]
                    }
                }

                BrainAutonomy.recordChoice(appContext, "Chose ${BrainManager.brain.getCategoryLabel(category)}: $chosenAnimation")
                registerPendingReward(appContext, inputs, intArrayOf(outIdx), -1, activeCatAtStart)
                isActivityRunning = true
                executeActivity(chosenAnimation, wanderEngine, idleEngine)
            }
        }
    }

    private fun registerPendingReward(
        appContext: Context,
        inputs: FloatArray,
        targetOutputs: IntArray,
        toyIdx: Int,
        category: com.devenlucaz.doscom.events.AppCategory
    ) {
        lastExecutedInputs = inputs.clone()
        lastExecutedOutputs = targetOutputs.clone()
        lastExecutedToyIdx = toyIdx
        pendingRewardInputs = inputs.clone()
        pendingRewardOutputs = targetOutputs.clone()
        pendingToyIdx = toyIdx

        if (!isBrainFrozenForGhost) {
            handler.postDelayed({
                val rewardIn = pendingRewardInputs
                val rewardOut = pendingRewardOutputs
                val tIdx = pendingToyIdx
                if (rewardIn != null && rewardOut != null) {
                    pendingRewardInputs = null
                    pendingRewardOutputs = null
                    pendingToyIdx = -1
                    if (!isBrainFrozenForGhost) {
                        val quietNow = AppPreferenceMemory.shouldBeQuiet(category)
                        val isQuietFriendlyOut = rewardOut.any { it <= 5 || it == 21 }
                        if (!quietNow || isQuietFriendlyOut) {
                            scope.launch {
                                val rewardAmt = if (quietNow) 0.04f else 0.08f
                                BrainManager.brain.learn(rewardIn, rewardOut, reward = rewardAmt)
                                BrainManager.saveDebounced(appContext)
                                if (!quietNow) {
                                    AppPreferenceMemory.recordOutcome(appContext, category, tIdx, 0.10f)
                                }
                            }
                        }
                    }
                }
            }, 14_000L)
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
                val playfulFloorAnim = if (animName == "Push_Ups" && Random.nextFloat() < 0.30f) "Crawling" else animName
                setAnim(idleEngine, playfulFloorAnim, false)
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
                val resolvedWork = when {
                    animName == "Working_A" && Random.nextFloat() < 0.45f -> listOf("Working_C", "Sawing", "Work_A").random()
                    animName == "Working_B" && Random.nextFloat() < 0.45f -> listOf("Lockpicking", "Chopping", "Work_B").random()
                    else -> animName
                }
                setAnim(idleEngine, resolvedWork, false)
                val holdMs = Random.nextLong(20000, 55000)
                handler.postDelayed({
                    idleThenWander(wanderEngine, idleEngine)
                }, holdMs)
            }

            "Ranged_Magic_Spellcasting" -> {
                idleEngine.targetState.bodyRotationY = 0f
                idleEngine.targetState.antennaGlow = 1.5f
                val magicClip = listOf(
                    "Ranged_Magic_Spellcasting",
                    "Ranged_Magic_Raise",
                    "Ranged_Magic_Summon",
                    "Ranged_Magic_Spellcasting_Long",
                    "Ranged_Magic_Shoot"
                ).random()
                setAnim(idleEngine, magicClip, true)
                handler.postDelayed({
                    idleThenWander(wanderEngine, idleEngine)
                }, scaledMs(1150L, idleEngine))
            }

            "Throw" -> {
                idleEngine.targetState.bodyRotationY = -15f
                val throwVariant = when {
                    Random.nextFloat() < 0.30f -> "Use_Item"
                    Random.nextFloat() < 0.30f -> "Jump_Full_Short"
                    else -> "Throw"
                }
                setAnim(idleEngine, throwVariant, true)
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
                val dodgeClip = listOf("Dodge_Backward", "Dodge_Left", "Dodge_Right", "Dodge_Forward").random()
                setAnim(idleEngine, dodgeClip, true)
                handler.postDelayed({
                    idleThenWander(wanderEngine, idleEngine)
                }, scaledMs(750L, idleEngine))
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
