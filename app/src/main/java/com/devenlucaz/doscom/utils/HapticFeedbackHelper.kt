package com.devenlucaz.doscom.utils

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * Subtle micro-haptics synced to bezel bonks, floor bounces, ladder rungs, and tactile headpats.
 */
object HapticFeedbackHelper {

    @Volatile var hapticsEnabled: Boolean = true
    @Volatile var isSilentContext: Boolean = false

    private fun getVibrator(context: Context): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val mgr = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            mgr?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    private fun pulse(context: Context, ms: Long, amplitude: Int) {
        if (!hapticsEnabled || isSilentContext) return
        val v = getVibrator(context) ?: return
        if (!v.hasVibrator()) return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(VibrationEffect.createOneShot(ms, amplitude.coerceIn(1, 255)))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(ms)
            }
        }
    }

    fun bonk(context: Context) = pulse(context, 22L, 120)
    fun bounce(context: Context) = pulse(context, 14L, 70)
    fun ladderRung(context: Context) = pulse(context, 8L, 38)
    fun headpat(context: Context) = pulse(context, 12L, 55)
    fun longPress(context: Context) = pulse(context, 42L, 140)
    fun peek(context: Context) = pulse(context, 16L, 80)
}
