package com.devenlucaz.doscom.animation

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.Choreographer
import com.devenlucaz.doscom.brain.BrainInput
import com.devenlucaz.doscom.character.AnimationQueue
import com.devenlucaz.doscom.character.AnimationState
import kotlin.random.Random

class IdleAnimationEngine(
    private val context: Context,
    private val queue: AnimationQueue,
    private val onUpdateState: (AnimationState) -> Unit,
    private val onDrawZzz: (List<ZzzParticle>) -> Unit
) : Choreographer.FrameCallback {

    var isModel3DMode: Boolean = false

    @Volatile var moodAnimSpeedMultiplier: Float = 1f
    var animSpeedMultiplier: Float = 1f
        set(value) {
            field = value
            targetState.animationSpeed = value
        }
    var sleepTimerMs: Long = 5 * 60 * 1000L

    private val density = context.resources.displayMetrics.density
    private var frameCount = 0L
    private var lastInteractionTime = System.currentTimeMillis()
    private var isRunning = false
    var isSleeping = false
    @Volatile private var isPreparingSleep = false
    @Volatile private var prepareSleepStartedAtMs = 0L

    val currentState = AnimationState()
    val targetState = AnimationState()

    var onBeforeSleep: ((onReadyToSleep: () -> Unit) -> Unit)? = null
    var sleepThresholdProvider: (() -> Long)? = null
    var onWakeUpCallback: (() -> Unit)? = null

    private val handler = Handler(Looper.getMainLooper())
    private var sleepIdleRunnable: Runnable? = null
    private var wakeIdleRunnable: Runnable? = null

    fun start() {
        if (isRunning) return
        isRunning = true
        lastInteractionTime = System.currentTimeMillis()
        BrainInput.lastInteractionTimeMs = lastInteractionTime
        Choreographer.getInstance().postFrameCallback(this)
        scheduleNextSubAnimation(Random.nextLong(15000, 30000))
    }

    fun stop() {
        isRunning = false
        cancelSleepPreparation()
        Choreographer.getInstance().removeFrameCallback(this)
        handler.removeCallbacksAndMessages(null)
        sleepIdleRunnable = null
        wakeIdleRunnable = null
    }

    fun cancelSleepPreparation() {
        isPreparingSleep = false
        prepareSleepStartedAtMs = 0L
    }

    fun onSleepTimerSettingChanged(newTimerMs: Long) {
        sleepTimerMs = newTimerMs
        cancelSleepPreparation()
        lastInteractionTime = System.currentTimeMillis()
        BrainInput.lastInteractionTimeMs = lastInteractionTime
        if (newTimerMs == Long.MAX_VALUE && isSleeping) {
            wakeUp()
        }
    }

    fun interact() {
        lastInteractionTime = System.currentTimeMillis()
        BrainInput.lastInteractionTimeMs = lastInteractionTime
        cancelSleepPreparation()
        if (isSleeping) {
            wakeUp()
        }
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!isRunning) return
        frameCount++

        var glowOffset = 0f
        if (!isSleeping && targetState.animationName == "Idle_A") {
            glowOffset = (Math.sin(frameCount * 0.04) * 0.14).toFloat()
        }

        val nowMs = System.currentTimeMillis()
        if (SleepTimerPolicy.isPreparationTimedOut(isPreparingSleep, prepareSleepStartedAtMs, nowMs)) {
            cancelSleepPreparation()
        }
        val elapsed = nowMs - lastInteractionTime
        val effectiveSleepMs = sleepThresholdProvider?.invoke() ?: sleepTimerMs
        if (effectiveSleepMs != Long.MAX_VALUE && elapsed > effectiveSleepMs && !isSleeping && !isPreparingSleep) {
            fallAsleep()
        }

        targetState.animationSpeed = animSpeedMultiplier
        val rate = (0.06f * animSpeedMultiplier).coerceIn(0.02f, 0.30f)
        val springRate = (rate * 2.2f).coerceIn(0.08f, 0.45f)
        targetState.scaleX += (1f - targetState.scaleX) * springRate
        targetState.squashY += (1f - targetState.squashY) * springRate
        lerpState(currentState, targetState, rate)

        // Avoid waking WebGL JS bridge on every vsync when resting in 3D Idle_A (Idle_A already breathes natively)
        val shouldEmit = if (isModel3DMode && targetState.animationName == "Idle_A") {
            frameCount % 6L == 0L || kotlin.math.abs(targetState.bodyOffsetY - currentState.bodyOffsetY) > 0.5f ||
                kotlin.math.abs(targetState.bodyRotation - currentState.bodyRotation) > 0.25f ||
                kotlin.math.abs(1f - currentState.squashY) > 0.01f
        } else {
            !isSleeping || frameCount % 4L == 0L
        }

        if (shouldEmit) {
            val floatOffset = if (!isModel3DMode && !isSleeping && targetState.animationName == "Idle_A") {
                (Math.sin(frameCount * 0.05) * 1.2 * density).toFloat()
            } else {
                0f
            }
            val drawState = currentState.copy(
                bodyOffsetY = currentState.bodyOffsetY + floatOffset,
                antennaGlow = (currentState.antennaGlow + glowOffset).coerceIn(0.15f, 2.5f)
            )
            onUpdateState(drawState)
        }

        if (isSleeping && frameCount % 3L == 0L) {
            updateZzzParticles()
        }

        Choreographer.getInstance().postFrameCallback(this)
    }

    private fun lerpState(current: AnimationState, target: AnimationState, rate: Float) {
        current.bodyOffsetY += (target.bodyOffsetY - current.bodyOffsetY) * rate
        current.bodyOffsetX += (target.bodyOffsetX - current.bodyOffsetX) * rate
        current.bodyRotation += (target.bodyRotation - current.bodyRotation) * rate
        current.bodyRotationY = target.bodyRotationY
        current.antennaGlow += (target.antennaGlow - current.antennaGlow) * rate
        current.scale = target.scale
        current.scaleX += (target.scaleX - current.scaleX) * (rate * 2.5f).coerceIn(0.12f, 0.65f)
        current.squashY += (target.squashY - current.squashY) * (rate * 2.5f).coerceIn(0.12f, 0.65f)
        current.activeProp = target.activeProp
        current.animationName = target.animationName
        current.animationPlayOnce = target.animationPlayOnce
        current.animationSpeed = target.animationSpeed
    }

    private val subAnimRunnable = Runnable {
        // Safety fallback: if we've been idle too long, the RoutineEngine callback
        // chain may have broken. Trigger a gentle nudge.
        if (!isSleeping && targetState.animationName == "Idle_A") {
            android.util.Log.w("IdleAnimationEngine", "Safety fallback: forcing wander")
            targetState.animationName = "Idle_B" // Brief variety
            handler.postDelayed({
                if (!isSleeping && targetState.animationName == "Idle_B") {
                    targetState.animationName = "Idle_A"
                }
            }, 3000)
        }
        scheduleNextSubAnimation(60000L) // Check again in 60s
    }

    private fun scheduleNextSubAnimation(delayMs: Long) {
        handler.removeCallbacks(subAnimRunnable)
        handler.postDelayed(subAnimRunnable, delayMs)
    }

    private fun playRandomSubAnimation() {
        // Disabled
    }
    
    fun playStretch() {
        if (isSleeping) return
        queue.enqueue("STRETCH", AnimationQueue.PRIORITY_LOW, 2100)
        targetState.animationName = "Idle_B"
        targetState.animationPlayOnce = true
        handler.postDelayed({
            if (!isSleeping && targetState.animationName == "Idle_B") {
                targetState.animationName = "Idle_A"
                targetState.animationPlayOnce = false
            }
        }, (2150f / animSpeedMultiplier.coerceIn(0.25f, 3f)).toLong())
    }

    fun triggerBookNap(explicitUserCommand: Boolean = false) {
        if (!SleepTimerPolicy.canTriggerBookNap(sleepTimerMs, explicitUserCommand, isSleeping, isPreparingSleep)) {
            return
        }
        fallAsleep()
    }

    private fun fallAsleep() {
        if (isSleeping || isPreparingSleep) return
        isPreparingSleep = true
        prepareSleepStartedAtMs = System.currentTimeMillis()
        wakeIdleRunnable?.let { handler.removeCallbacks(it) }
        sleepIdleRunnable?.let { handler.removeCallbacks(it) }

        val enterSleepPose = {
            if (isPreparingSleep) {
                cancelSleepPreparation()
                isSleeping = true
                targetState.activeProp = com.devenlucaz.doscom.character.PropType.NONE
                targetState.bodyRotationY = 0f
                targetState.bodyRotation = 0f
                targetState.bodyOffsetY = 0f
                targetState.antennaGlow = 0.30f
                targetState.animationName = "Lie_Down"
                targetState.animationPlayOnce = true
                sleepIdleRunnable = Runnable {
                    if (isSleeping) {
                        targetState.animationName = "Lie_Idle"
                        targetState.animationPlayOnce = false
                    }
                }
                val lieDownMs = if (isModel3DMode) {
                    (3050f / animSpeedMultiplier.coerceIn(0.25f, 3f)).toLong()
                } else {
                    150L
                }
                handler.postDelayed(sleepIdleRunnable!!, lieDownMs)
            }
        }

        val prepare = onBeforeSleep
        if (prepare != null) {
            prepare.invoke(enterSleepPose)
        } else {
            enterSleepPose()
        }
    }

    fun wakeUp() {
        cancelSleepPreparation()
        if (!isSleeping) return
        isSleeping = false
        onWakeUpCallback?.invoke()
        sleepIdleRunnable?.let { handler.removeCallbacks(it) }
        wakeIdleRunnable?.let { handler.removeCallbacks(it) }
        particles.clear()
        onDrawZzz(emptyList())
        lastInteractionTime = System.currentTimeMillis()
        BrainInput.lastInteractionTimeMs = lastInteractionTime
        targetState.activeProp = com.devenlucaz.doscom.character.PropType.NONE
        targetState.bodyRotation = 0f
        targetState.bodyRotationY = 0f
        targetState.bodyOffsetX = 0f
        targetState.bodyOffsetY = 0f
        currentState.bodyRotation = 0f
        currentState.bodyRotationY = 0f
        targetState.antennaGlow = 1f

        if (isModel3DMode) {
            targetState.scaleX = 1f
            targetState.squashY = 1f
            targetState.animationName = "Lie_StandUp"
            targetState.animationPlayOnce = true
            wakeIdleRunnable = Runnable {
                if (!isSleeping && targetState.animationName == "Lie_StandUp") {
                    targetState.animationName = "Idle_A"
                    targetState.animationPlayOnce = false
                }
            }
            // Lie_StandUp in DosCom.glb is 2.333s
            val standUpMs = (2400f / animSpeedMultiplier.coerceIn(0.25f, 3f)).toLong()
            handler.postDelayed(wakeIdleRunnable!!, standUpMs)
        } else {
            // In 2D sprite mode stand straight up immediately (avoid holding sideways-angled Sit row 8)
            targetState.scaleX = 0.93f
            targetState.squashY = 1.09f
            targetState.animationName = "Idle_A"
            targetState.animationPlayOnce = false
        }
    }

    val particles = mutableListOf<ZzzParticle>()

    private fun updateZzzParticles() {
        if (particles.size < 3 && Random.nextFloat() < 0.04f) {
            particles.add(ZzzParticle(0f, 0f, 255))
        }
        val dy = 0.55f * density
        val it = particles.iterator()
        while (it.hasNext()) {
            val p = it.next()
            p.y -= dy
            p.alpha -= 2
            if (p.alpha <= 0) {
                it.remove()
            }
        }
        onDrawZzz(particles)
    }
}

data class ZzzParticle(var x: Float, var y: Float, var alpha: Int)
