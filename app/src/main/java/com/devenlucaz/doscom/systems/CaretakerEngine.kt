package com.devenlucaz.doscom.systems

import android.content.Context
import com.devenlucaz.doscom.brain.AppPreferenceMemory
import com.devenlucaz.doscom.brain.BrainInput
import java.util.Calendar

data class CareNudge(
    val message: String,
    val isSleepy: Boolean = false
)

object CaretakerEngine {
    private const val COOLDOWN_MS = 45 * 60 * 1000L

    @Volatile private var lastNightCareMs = 0L
    @Volatile private var lastSessionBreakMs = 0L
    @Volatile private var lastBatteryCareMs = 0L

    fun evaluate(context: Context, appLabel: String): CareNudge? {
        if (AppPreferenceMemory.shouldBeQuiet(BrainInput.lastAppCategory)) return null

        val now = System.currentTimeMillis()
        val sessionMins = BrainInput.getSessionMinutes()
        val (batteryPct, isCharging) = BrainInput.getBatteryInfo(context)
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)

        if (batteryPct <= 15 && !isCharging && now - lastBatteryCareMs > COOLDOWN_MS) {
            lastBatteryCareMs = now
            return CareNudge("Only $batteryPct% battery left — snack break soon? 🔌", isSleepy = false)
        }

        if ((hour >= 23 || hour < 5) && sessionMins >= 40 && now - lastNightCareMs > COOLDOWN_MS) {
            lastNightCareMs = now
            return CareNudge("${sessionMins}m late at night... sleepy time soon? 🌙", isSleepy = true)
        }

        if (sessionMins >= 75 && now - lastSessionBreakMs > COOLDOWN_MS) {
            lastSessionBreakMs = now
            val cleanApp = if (appLabel.isBlank()) "your phone" else appLabel
            return CareNudge("${sessionMins}m on $cleanApp! Blink & water break? 💧", isSleepy = false)
        }

        return null
    }
}
