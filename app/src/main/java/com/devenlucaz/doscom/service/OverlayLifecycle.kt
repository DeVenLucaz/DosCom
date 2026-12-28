package com.devenlucaz.doscom.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import com.devenlucaz.doscom.R
import com.devenlucaz.doscom.mode.CompanionMode
import com.devenlucaz.doscom.mode.ModeManager
import com.devenlucaz.doscom.settings.SettingsActivity
import com.devenlucaz.doscom.ui.LadderOverlayView
import com.devenlucaz.doscom.ui.ScreenFxOverlayView
import com.devenlucaz.doscom.utils.ScreenMetrics
import com.devenlucaz.doscom.utils.ScreenshotHelper

/**
 * Manages overlay window lifecycle concerns extracted from CompanionOverlayService:
 * foreground notification (Android 14+ FGS type guard), FX layer, holographic wall ladder,
 * and tight Interactive touch proxy / Semi-Ghost / Full Ghost pass-through states.
 */
class OverlayLifecycle(
    private val service: Service
) {
    private var ladderView: LadderOverlayView? = null
    private var touchProxyView: View? = null
    private var touchProxyParams: WindowManager.LayoutParams? = null
    var fxOverlayView: ScreenFxOverlayView? = null
        private set

    fun updateForegroundNotification(userGhostMode: Int, effectiveGhostMode: Int = userGhostMode) {
        val channelId = "doscom_overlay"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "DosCom Overlay Service",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps DosCom floating in the background"
                setSound(null, null)
            }
            val manager = service.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }

        val currentMode = ModeManager.getMode(service)
        val modeStr = when (currentMode) {
            CompanionMode.ALIVE -> "ALIVE"
            CompanionMode.AWAKE -> "AWAKE"
            CompanionMode.AWARE -> "AWARE"
        }

        val contentText = when {
            userGhostMode == GhostModePolicy.MODE_FULL_GHOST ->
                "Full Ghost (30% silent pass-through)"
            userGhostMode == GhostModePolicy.MODE_SEMI_GHOST && effectiveGhostMode == GhostModePolicy.MODE_INTERACTIVE ->
                "Semi-Ghost · Interactive on this screen"
            userGhostMode == GhostModePolicy.MODE_SEMI_GHOST ->
                "Semi-Ghost (65% auto tap-through)"
            else ->
                "Interactive · Your cosmic companion is active"
        }

        val builder = NotificationCompat.Builder(service, channelId)
            .setContentTitle("DosCom is running ($modeStr)")
            .setContentText(contentText)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)

        val settingsIntent = Intent(service, SettingsActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val settingsPendingIntent = PendingIntent.getActivity(
            service, 0, settingsIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        builder.addAction(0, "Settings", settingsPendingIntent)

        val toggleLabel: String
        val toggleAction: String
        when {
            effectiveGhostMode == GhostModePolicy.MODE_SEMI_GHOST -> {
                toggleLabel = "Wake 25s"
                toggleAction = CompanionOverlayService.ACTION_PEEK_INTERACTIVE
            }
            userGhostMode != GhostModePolicy.MODE_INTERACTIVE -> {
                toggleLabel = "Disable Ghost"
                toggleAction = CompanionOverlayService.ACTION_DISABLE_GHOST_MODE
            }
            else -> {
                toggleLabel = "Ghost Mode"
                toggleAction = CompanionOverlayService.ACTION_TOGGLE_GHOST_MODE
            }
        }
        val ghostToggleIntent = Intent(service, CompanionOverlayService::class.java).apply {
            action = toggleAction
        }
        val ghostTogglePendingIntent = PendingIntent.getService(
            service, 1, ghostToggleIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        builder.addAction(0, toggleLabel, ghostTogglePendingIntent)

        val stopIntent = Intent(service, CompanionOverlayService::class.java).apply {
            action = "ACTION_STOP"
        }
        val stopPendingIntent = PendingIntent.getService(
            service, 2, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        builder.addAction(0, "Stop", stopPendingIntent)

        val notification = builder.build()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val fgType = if (ScreenshotHelper.hasPermission()) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                } else {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                }
                try {
                    service.startForeground(1, notification, fgType)
                } catch (_: SecurityException) {
                    service.startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
                }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && ScreenshotHelper.hasPermission()) {
                try {
                    service.startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
                } catch (_: SecurityException) {
                    service.startForeground(1, notification)
                }
            } else {
                service.startForeground(1, notification)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun setupFxOverlay(windowManager: WindowManager) {
        if (fxOverlayView != null) return
        val fx = ScreenFxOverlayView(service)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        try {
            windowManager.addView(fx, params)
            fxOverlayView = fx
        } catch (_: Exception) {
        }
    }

    fun showWallLadder(
        windowManager: WindowManager,
        overlayWidth: Int,
        overlayHeight: Int,
        bottomPadPx: Int,
        startY: Int,
        endY: Int,
        isLeftWall: Boolean
    ) {
        hideWallLadder(windowManager, immediate = true)
        val density = service.resources.displayMetrics.density
        val fallbackSizePx = (160 * density).toInt()
        val viewH = if (overlayHeight > 0) overlayHeight else fallbackSizePx
        val screenWidth = ScreenMetrics.getScreenWidth(service)

        val ladderTop = (startY + viewH / 2 - (20 * density).toInt()).coerceAtLeast(0)
        val ladderBottom = (endY + viewH - bottomPadPx).coerceAtLeast(ladderTop + (48 * density).toInt())
        val ladderW = (10 * density).toInt().coerceAtLeast(8)
        val ladderH = ladderBottom - ladderTop

        val view = LadderOverlayView(service, isLeftWall)
        view.alpha = 0f
        val params = WindowManager.LayoutParams(
            ladderW,
            ladderH,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = if (isLeftWall) 0 else (screenWidth - ladderW)
            y = ladderTop
        }
        try {
            windowManager.addView(view, params)
            view.animate().alpha(1f).setDuration(140L).start()
            ladderView = view
        } catch (_: Exception) {
        }
    }

    fun hideWallLadder(windowManager: WindowManager, immediate: Boolean = false) {
        val view = ladderView ?: return
        ladderView = null
        if (immediate) {
            try { windowManager.removeView(view) } catch (_: Exception) {}
        } else {
            view.animate().alpha(0f).setDuration(180L).withEndAction {
                try { windowManager.removeView(view) } catch (_: Exception) {}
            }.start()
        }
    }

    fun syncTouchProxy(
        windowManager: WindowManager,
        overlayX: Int,
        overlayY: Int,
        overlayWidth: Int,
        overlayHeight: Int,
        scale: Float
    ) {
        val proxy = touchProxyView ?: return
        val params = touchProxyParams ?: return
        val density = service.resources.displayMetrics.density
        val fallbackSize = (160 * density).toInt()
        val w = if (overlayWidth > 0) overlayWidth else fallbackSize
        val h = if (overlayHeight > 0) overlayHeight else fallbackSize
        val (boxW, boxH) = GhostModePolicy.computeInteractiveHitboxPx(w, h, scale, density)
        params.width = boxW
        params.height = boxH
        params.x = overlayX + (w - boxW) / 2
        params.y = overlayY + (h - boxH) / 2
        try { windowManager.updateViewLayout(proxy, params) } catch (_: Exception) {}
    }

    fun applyGhostEvaluation(
        eval: GhostModePolicy.Evaluation,
        isQuietApp: Boolean,
        windowManager: WindowManager,
        overlayView: View,
        layoutParams: WindowManager.LayoutParams,
        touchListener: View.OnTouchListener,
        scale: Float,
        onUpdateLayout: () -> Unit
    ) {
        // Keep the 160dp visual canvas permanently non-touchable so invisible air never swallows clicks
        layoutParams.flags = layoutParams.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        overlayView.alpha = eval.targetAlpha(isQuietApp)
        onUpdateLayout()

        if (eval.isTouchPassThrough) {
            removeTouchProxy(windowManager)
        } else {
            ensureTouchProxy(windowManager, overlayView, layoutParams, touchListener, scale)
        }
    }

    private fun ensureTouchProxy(
        windowManager: WindowManager,
        overlayView: View,
        layoutParams: WindowManager.LayoutParams,
        touchListener: View.OnTouchListener,
        scale: Float
    ) {
        val density = service.resources.displayMetrics.density
        val fallbackSize = (160 * density).toInt()
        val w = if (overlayView.width > 0) overlayView.width else fallbackSize
        val h = if (overlayView.height > 0) overlayView.height else fallbackSize
        val (boxW, boxH) = GhostModePolicy.computeInteractiveHitboxPx(w, h, scale, density)

        val existing = touchProxyView
        val existingParams = touchProxyParams
        if (existing != null && existingParams != null) {
            existing.setOnTouchListener(touchListener)
            existingParams.width = boxW
            existingParams.height = boxH
            existingParams.x = layoutParams.x + (w - boxW) / 2
            existingParams.y = layoutParams.y + (h - boxH) / 2
            try { windowManager.updateViewLayout(existing, existingParams) } catch (_: Exception) {}
            return
        }

        val proxy = View(service).apply {
            setBackgroundColor(Color.TRANSPARENT)
            setOnTouchListener(touchListener)
        }
        val params = WindowManager.LayoutParams(
            boxW,
            boxH,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = layoutParams.x + (w - boxW) / 2
            y = layoutParams.y + (h - boxH) / 2
        }

        try {
            windowManager.addView(proxy, params)
            touchProxyView = proxy
            touchProxyParams = params
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun removeTouchProxy(windowManager: WindowManager) {
        val proxy = touchProxyView ?: return
        touchProxyView = null
        touchProxyParams = null
        proxy.setOnTouchListener(null)
        try { windowManager.removeView(proxy) } catch (_: Exception) {}
    }

    fun releaseAll(windowManager: WindowManager) {
        hideWallLadder(windowManager, immediate = true)
        fxOverlayView?.let {
            try { windowManager.removeView(it) } catch (_: Exception) {}
            fxOverlayView = null
        }
        removeTouchProxy(windowManager)
    }
}
