package com.devenlucaz.doscom.events

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import com.devenlucaz.doscom.animation.IdleAnimationEngine
import com.devenlucaz.doscom.character.PropType

class PhoneEventReceiver(
    private val engine: IdleAnimationEngine,
    private val onWalkToBottom: (onArrived: () -> Unit) -> Unit,
    private val onComfortSignal: ((signal: String) -> Unit)? = null,
    private val onChargerBurst: (() -> Unit)? = null,
    private val onHeadsetStateChanged: ((plugged: Boolean) -> Unit)? = null
) : BroadcastReceiver() {

    private var isLowBattery = false
    private val handler = Handler(Looper.getMainLooper())

    fun register(context: Context) {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_BATTERY_LOW)
            addAction(Intent.ACTION_HEADSET_PLUG)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        ContextCompat.registerReceiver(context, this, filter, ContextCompat.RECEIVER_EXPORTED)
    }

    fun unregister(context: Context) {
        handler.removeCallbacksAndMessages(null)
        try { context.unregisterReceiver(this) } catch (_: Exception) {}
    }

    override fun onReceive(context: Context?, intent: Intent?) {
        val speed = engine.animSpeedMultiplier.coerceIn(0.25f, 3f)
        fun scaledMs(ms: Long): Long = (ms / speed).toLong().coerceAtLeast(300L)

        when (intent?.action) {
            Intent.ACTION_POWER_CONNECTED -> {
                handler.removeCallbacksAndMessages(null)
                engine.interact()
                onComfortSignal?.invoke("charging")
                onChargerBurst?.invoke()
                engine.targetState.antennaGlow = 1.65f
                if (isLowBattery) {
                    isLowBattery = false
                    engine.targetState.bodyRotationY = 0f
                    engine.targetState.animationName = "Ranged_Magic_Raise"
                    engine.targetState.animationPlayOnce = true
                    handler.postDelayed({ doChargeSequence() }, scaledMs(1100L))
                } else {
                    engine.targetState.bodyRotationY = 0f
                    engine.targetState.animationName = "Ranged_Magic_Raise"
                    engine.targetState.animationPlayOnce = true
                    handler.postDelayed({ doChargeSequence() }, scaledMs(1100L))
                }
            }
            Intent.ACTION_POWER_DISCONNECTED -> {
                handler.removeCallbacksAndMessages(null)
                engine.targetState.activeProp = PropType.NONE
                if (engine.isSleeping) return
                engine.targetState.bodyRotationY = 0f
                engine.targetState.antennaGlow = 1f
                engine.targetState.animationName = "Sit_Floor_StandUp"
                engine.targetState.animationPlayOnce = true
                handler.postDelayed({
                    if (!engine.isSleeping) {
                        engine.targetState.animationName = "Idle_A"
                        engine.targetState.animationPlayOnce = false
                    }
                }, scaledMs(1200L))
            }
            Intent.ACTION_BATTERY_LOW -> {
                isLowBattery = true
                onComfortSignal?.invoke("low_battery")
                if (engine.isSleeping) return
                engine.targetState.bodyRotationY = 0f
                engine.targetState.antennaGlow = 0.55f
                engine.targetState.animationName = "Hit_A"
                engine.targetState.animationPlayOnce = true
                handler.postDelayed({
                    if (!engine.isSleeping) {
                        engine.targetState.animationName = "Crouching"
                        engine.targetState.animationPlayOnce = false
                    }
                }, scaledMs(750L))
            }
            Intent.ACTION_HEADSET_PLUG -> {
                val state = intent.getIntExtra("state", 0)
                onHeadsetStateChanged?.invoke(state == 1)
                if (engine.isSleeping) return
                if (state == 1) {
                    engine.targetState.activeProp = PropType.BOOMBOX
                    engine.targetState.bodyRotationY = 0f
                    engine.targetState.antennaGlow = 1.3f
                    engine.targetState.animationName = "Cheering"
                    engine.targetState.animationPlayOnce = false
                } else {
                    engine.targetState.activeProp = PropType.NONE
                    engine.targetState.antennaGlow = 1f
                    engine.targetState.animationName = "Idle_A"
                    engine.targetState.animationPlayOnce = false
                }
            }
            Intent.ACTION_SCREEN_OFF -> {
                if (!engine.isSleeping) {
                    engine.targetState.bodyRotationY = 0f
                    engine.targetState.antennaGlow = 0.35f
                    engine.targetState.animationName = "Lie_Idle"
                    engine.targetState.animationPlayOnce = false
                }
            }
            Intent.ACTION_SCREEN_ON -> {
                onComfortSignal?.invoke("screen_on")
                if (engine.isSleeping) return
                engine.interact()
                engine.targetState.bodyRotationY = 0f
                engine.targetState.antennaGlow = 1f
                engine.targetState.animationName = "Waving"
                engine.targetState.animationPlayOnce = true
                handler.postDelayed({
                    if (!engine.isSleeping) {
                        engine.targetState.animationName = "Idle_A"
                        engine.targetState.animationPlayOnce = false
                    }
                }, scaledMs(2200L))
            }
        }
    }

    private fun doChargeSequence() {
        val speed = engine.animSpeedMultiplier.coerceIn(0.25f, 3f)
        onWalkToBottom {
            if (engine.isSleeping) return@onWalkToBottom
            engine.targetState.bodyRotationY = -20f
            engine.targetState.animationName = "Sit_Floor_Down"
            engine.targetState.animationPlayOnce = true
            handler.postDelayed({
                if (!engine.isSleeping) {
                    engine.targetState.animationName = "Sit_Floor_Idle"
                    engine.targetState.animationPlayOnce = false
                }
            }, (1050f / speed).toLong().coerceAtLeast(350L))
        }
    }
}
