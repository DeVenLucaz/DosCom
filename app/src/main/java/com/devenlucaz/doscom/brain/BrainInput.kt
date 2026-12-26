// Required Notice: Copyright (c) 2026 Pruthvi Patole (DeVenLucaz) — Spark Core SNN v3.2.0 (https://github.com/DeVenLucaz/DosCom)
// Licensed under the PolyForm Noncommercial License 1.0.0 (see LICENSE-AI-CORE.md).
package com.devenlucaz.doscom.brain

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.os.BatteryManager
import com.devenlucaz.doscom.events.AppCategory
import com.devenlucaz.doscom.personality.EmotionalMemory
import com.devenlucaz.doscom.personality.MoodEngine
import com.devenlucaz.doscom.personality.UserMood
import java.util.Calendar
import java.util.concurrent.CopyOnWriteArrayList

object BrainInput {
    const val INPUT_SIZE = 24

    @Volatile var lastInteractionTimeMs: Long = System.currentTimeMillis()
    @Volatile var lastDragVelocity: Float = 0f
    @Volatile var lastVisualTextDetected: Boolean = false
    @Volatile var lastAppCategory: AppCategory = AppCategory.OTHER
    @Volatile var sessionStartTimeMs: Long = System.currentTimeMillis()

    private val recentActivityTimestamps = CopyOnWriteArrayList<Long>()

    private fun pruneAndRecordActivity() {
        val now = System.currentTimeMillis()
        recentActivityTimestamps.add(now)
        val cutoff = now - 5 * 60 * 1000L
        recentActivityTimestamps.removeAll { it < cutoff }
    }

    fun getActivityLevel(): Float {
        val cutoff = System.currentTimeMillis() - 5 * 60 * 1000L
        recentActivityTimestamps.removeAll { it < cutoff }
        return (recentActivityTimestamps.size / 15f).coerceIn(0f, 1f)
    }

    fun getSessionMinutes(): Int =
        ((System.currentTimeMillis() - sessionStartTimeMs).coerceAtLeast(0L) / 60000L).toInt()

    fun getBatteryInfo(context: Context): Pair<Int, Boolean> {
        val intent = IntentFilter(Intent.ACTION_BATTERY_CHANGED).let { context.registerReceiver(null, it) }
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val pct = if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else 50
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        return pct to charging
    }

    fun recordInteraction() {
        lastInteractionTimeMs = System.currentTimeMillis()
        pruneAndRecordActivity()
    }

    fun recordAppSwitch(category: AppCategory) {
        lastAppCategory = category
        pruneAndRecordActivity()
    }

    fun recordDragVelocity(pxPerSec: Float) {
        lastDragVelocity = pxPerSec.coerceAtLeast(0f)
    }

    fun recordVisualDetection(detected: Boolean) {
        lastVisualTextDetected = detected
    }

    fun buildInputs(context: Context): FloatArray {
        val inputs = FloatArray(INPUT_SIZE)

        // 0 & 10: real battery level & charging state
        val (batteryPctInt, isCharging) = getBatteryInfo(context)
        inputs[0] = batteryPctInt / 100f
        inputs[10] = if (isCharging) 1.0f else 0.0f

        // 1: timeOfDay (0.0 to 1.0)
        val cal = Calendar.getInstance()
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        inputs[1] = (hour * 60 + minute) / (24f * 60f)

        // 2: real user activity level (recent app switches + interactions over last 5 min)
        inputs[2] = getActivityLevel()

        // 3: real session length (normalized 0..90+ minutes)
        val sessionMins = getSessionMinutes()
        inputs[3] = (sessionMins / 90f).coerceIn(0f, 1f)

        // 4: recent interaction sentiment (-1..1)
        inputs[4] = EmotionalMemory.getSentiment(context)

        // 5..8: all 4 PersonalityGrowth traits (Explorer, Playful, Curious, Talkative)
        val traits = PersonalityGrowth.getNormalizedWeights()
        inputs[5] = traits[0]
        inputs[6] = traits[1]
        inputs[7] = traits[2]
        inputs[8] = traits[3]

        // 9: controlled environmental exploration noise
        inputs[9] = (Math.random().toFloat() * 0.6f)

        // 11 & 12: Night / Morning
        val isNight = hour >= 22 || hour < 6
        inputs[11] = if (isNight) 1.0f else 0.0f
        inputs[12] = if (hour in 6..11) 1.0f else 0.0f

        // 13: Attention Starvation (grows over 10 minutes since last interaction)
        val minutesSinceInteraction = (System.currentTimeMillis() - lastInteractionTimeMs) / 60000f
        inputs[13] = (minutesSinceInteraction / 10f).coerceIn(0f, 1f)

        // 14: High Energy
        inputs[14] = if (inputs[0] > 0.35f && !isNight) 1.0f else 0.0f

        // 15: Screen Orientation (0 = portrait, 1 = landscape)
        inputs[15] = if (context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) 1.0f else 0.0f

        // 16: Last Drag Velocity normalized
        inputs[16] = (lastDragVelocity / 2000f).coerceIn(0f, 1f)

        // 17: Local ML Vision Output (screen text found recently)
        inputs[17] = if (lastVisualTextDetected) 1.0f else 0.0f

        // 18: User Mood energy signal (-1..1)
        inputs[18] = when (MoodEngine.currentMood) {
            UserMood.HYPED -> 0.9f
            UserMood.SILLY -> 0.6f
            UserMood.SUPPORTIVE -> 0.3f
            UserMood.NORMAL -> 0.0f
            UserMood.FOCUSED -> -0.45f
            UserMood.TIRED -> -0.9f
        }

        // 19..21: App Category signals (Media, Focus/Gaming, Social)
        inputs[19] = if (lastAppCategory == AppCategory.VIDEO || lastAppCategory == AppCategory.MUSIC) 1.0f else 0.0f
        inputs[20] = if (lastAppCategory == AppCategory.GAMING || lastAppCategory == AppCategory.CALCULATOR || lastAppCategory == AppCategory.MAPS) 1.0f else 0.0f
        inputs[21] = if (lastAppCategory == AppCategory.SOCIAL || lastAppCategory == AppCategory.CAMERA) 1.0f else 0.0f

        // 22: Learned Quiet Mode bias for active app category
        inputs[22] = if (AppPreferenceMemory.shouldBeQuiet(lastAppCategory)) 1.0f else 0.0f

        // 23: Caretaker signal (extended late-night screen session or low battery)
        inputs[23] = if (((hour >= 22 || hour < 5) && sessionMins >= 30) || (batteryPctInt <= 15 && !isCharging)) 1.0f else 0.0f

        return inputs
    }
}
