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
    private val onWalkToBottom: () -> Unit
) : BroadcastReceiver() {

    private var isLowBattery = false
    private val handler = Handler(Looper.getMainLooper())

    fun register(context: Context) {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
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
        when (intent?.action) {
            Intent.ACTION_POWER_CONNECTED -> {
                handler.removeCallbacksAndMessages(null)
                if (isLowBattery) {
                    isLowBattery = false
                    engine.targetState.animationName = "Hit_A"
                    engine.targetState.animationPlayOnce = true
                    handler.postDelayed({ doChargeSequence() }, 1200)
                } else {
                    doChargeSequence()
                }
            }
            Intent.ACTION_POWER_DISCONNECTED -> {
                handler.removeCallbacksAndMessages(null)
                engine.targetState.activeProp = PropType.NONE
                engine.targetState.animationName = "Sit_Floor_StandUp"
                engine.targetState.animationPlayOnce = true
                handler.postDelayed({
                    engine.targetState.animationName = "Idle_A"
                    engine.targetState.animationPlayOnce = false
                }, 1500)
            }
            Intent.ACTION_BATTERY_CHANGED -> {}
            Intent.ACTION_BATTERY_LOW -> {
                isLowBattery = true
                engine.targetState.animationName = "Hit_A"
                engine.targetState.animationPlayOnce = true
                handler.postDelayed({
                    engine.targetState.animationName = "Crouching"
                    engine.targetState.animationPlayOnce = false
                }, 1200)
            }
            Intent.ACTION_HEADSET_PLUG -> {
                val state = intent.getIntExtra("state", 0)
                if (state == 1) {
                    engine.targetState.activeProp = PropType.BOOMBOX
                    engine.targetState.animationName = "Cheering"
                    engine.targetState.animationPlayOnce = false
                } else {
                    engine.targetState.activeProp = PropType.NONE
                    engine.targetState.animationName = "Idle_A"
                    engine.targetState.animationPlayOnce = false
                }
            }
            Intent.ACTION_SCREEN_OFF -> {
                engine.targetState.animationName = "Lie_Idle"
                engine.targetState.animationPlayOnce = false
            }
            Intent.ACTION_SCREEN_ON -> {
                engine.targetState.animationName = "Waving"
                engine.targetState.animationPlayOnce = true
                handler.postDelayed({
                    engine.targetState.animationName = "Idle_A"
                    engine.targetState.animationPlayOnce = false
                }, 2000)
            }
        }
    }

    private fun doChargeSequence() {
        onWalkToBottom()
        engine.targetState.animationName = "Sit_Floor_Down"
        engine.targetState.animationPlayOnce = true
        handler.postDelayed({
            engine.targetState.animationName = "Sit_Floor_Idle"
            engine.targetState.animationPlayOnce = false
        }, 1800)
    }
}
