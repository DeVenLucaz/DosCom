// Required Notice: Copyright (c) 2026 Pruthvi Patole (DeVenLucaz) — DosCom-Vernux v1.0.0 (https://github.com/DeVenLucaz/DosCom)
// Licensed under the PolyForm Noncommercial License 1.0.0 (see LICENSE-AI-CORE.md).
package com.devenlucaz.doscom.vernux

import android.accessibilityservice.AccessibilityService
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.provider.AlarmClock
import com.devenlucaz.doscom.ai.LocalVisionEngine
import com.devenlucaz.doscom.brain.BrainInput
import com.devenlucaz.doscom.screen.ScreenReader
import com.devenlucaz.doscom.service.DosComAccessibilityService

/**
 * Safe Android execution helpers for DosCom-Vernux Phone Mini-Tools and Screen Navigation.
 * Creature animations & overlay state updates stay inside CompanionOverlayService.
 */
object VernuxActionExecutor {

    private val OTP_REGEX = Regex("""\b(\d{4,8})\b""")

    fun setFlashlight(context: Context, enabled: Boolean): Result<Boolean> {
        return runCatching {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cm.cameraIdList.firstOrNull { id ->
                val chars = cm.getCameraCharacteristics(id)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val isBack = chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
                hasFlash && isBack
            } ?: cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: throw IllegalStateException("No flashlight available")
            cm.setTorchMode(cameraId, enabled)
            enabled
        }
    }

    fun getBatterySummary(context: Context, style: UserStyleMemory): String {
        val (pct, charging) = BrainInput.getBatteryInfo(context)
        val stateWord = if (charging) "charging" else "on battery"
        return VernuxResponseFormatter.formatReply(
            crispText = "Battery: $pct% ($stateWord)",
            playfulText = "We're at $pct% ($stateWord)!" + if (pct <= 20 && !charging) " Need juice soon!" else "",
            style = style,
            emoji = if (charging) "⚡" else "🔋"
        )
    }

    fun startTimer(context: Context, seconds: Int, label: String = "DosCom timer"): Boolean {
        if (seconds <= 0) return false
        return try {
            val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                putExtra(AlarmClock.EXTRA_LENGTH, seconds)
                putExtra(AlarmClock.EXTRA_MESSAGE, label)
                putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
                true
            } else {
                // Retry without SKIP_UI for clocks that require foreground confirmation
                intent.putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                context.startActivity(intent)
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    fun setAlarm(context: Context, hour: Int, minute: Int, label: String = "DosCom alarm"): Boolean {
        if (hour !in 0..23 || minute !in 0..59) return false
        return try {
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, hour)
                putExtra(AlarmClock.EXTRA_MINUTES, minute)
                putExtra(AlarmClock.EXTRA_MESSAGE, label)
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun launchAppByName(context: Context, queryName: String): String? {
        val target = queryName.trim().lowercase()
        if (target.isEmpty()) return null
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val apps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(mainIntent, 0)
        }

        // Exact label match first, then prefix/substring match
        val exact = apps.firstOrNull { it.loadLabel(pm).toString().lowercase() == target }
        val partial = exact ?: apps.firstOrNull {
            val lbl = it.loadLabel(pm).toString().lowercase()
            lbl.startsWith(target) || lbl.contains(target) ||
                it.activityInfo.packageName.lowercase().contains(target)
        } ?: return null

        val pkg = partial.activityInfo.packageName
        val label = partial.loadLabel(pm).toString()
        val launchIntent = pm.getLaunchIntentForPackage(pkg) ?: return null
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(launchIntent)
            label
        } catch (_: Exception) {
            null
        }
    }

    fun copyToClipboard(context: Context, label: String, text: String): Boolean {
        if (text.isBlank()) return false
        return try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun extractVisibleText(screenshot: Bitmap?, a11yService: DosComAccessibilityService?): String {
        val ocr = screenshot?.let { LocalVisionEngine.extractReadableSnippet(it, 240) }.orEmpty()
        if (ocr.isNotBlank()) return ocr
        val ctx = ScreenReader.buildScreenContext(a11yService)
        val idx = ctx.indexOf("Visible:")
        return if (idx >= 0) ctx.substring(idx + "Visible:".length).trim() else ""
    }

    fun extractOtpFromText(text: String): String? {
        if (text.isBlank()) return null
        val lower = text.lowercase()
        val nearOtp = Regex("""(?:otp|code|verification|passcode|pin)[^0-9]{0,20}(\d{4,8})\b""")
            .find(lower)
            ?.groupValues
            ?.get(1)
        if (nearOtp != null) return nearOtp
        return OTP_REGEX.find(text)?.groupValues?.get(1)
    }

    fun performGlobalNavigation(service: DosComAccessibilityService?, actionId: String): Boolean {
        if (service == null) return false
        return when (actionId) {
            "screen_back" -> service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
            "screen_home" -> service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
            "screen_scroll_down" -> service.performScroll(down = true)
            "screen_scroll_up" -> service.performScroll(down = false)
            else -> false
        }
    }
}
