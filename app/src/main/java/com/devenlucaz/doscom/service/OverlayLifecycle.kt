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
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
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
 * and Interactive / Semi-Ghost / Full Ghost window flags.
 */
class OverlayLifecycle(
    private val service: Service,
    private val handler: Handler = Handler(Looper.getMainLooper())
) {
    private var ladderView: LadderOverlayView? = null
    private var semiGhostView: View? = null
    private var semiGhostLayoutParams: WindowManager.LayoutParams? = null
    var fxOverlayView: ScreenFxOverlayView? = null
        private set

    fun updateForegroundNotification(currentGhostMode: Int) {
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

        val builder = NotificationCompat.Builder(service, channelId)
            .setContentTitle("DosCom is running ($modeStr)")
            .setContentText("Your cosmic companion is active")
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

        if (currentGhostMode == 2) {
            val disableGhostIntent = Intent(service, CompanionOverlayService::class.java).apply {
                action = "ACTION_DISABLE_GHOST_MODE"
            }
            val disableGhostPendingIntent = PendingIntent.getService(
                service, 1, disableGhostIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(NotificationCompat.Action.Builder(0, "Disable Ghost Mode", disableGhostPendingIntent).build())
        }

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
            view.animate().alpha(1f).setDuration(180L).start()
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

    fun syncSemiGhostPosition(
        windowManager: WindowManager,
        overlayX: Int,
        overlayY: Int,
        overlayWidth: Int,
        overlayHeight: Int
    ) {
        val sgView = semiGhostView ?: return
        val sgParams = semiGhostLayoutParams ?: return
        val sizePx = (60 * service.resources.displayMetrics.density).toInt()
        val centerX = overlayX + overlayWidth / 2
        val centerY = overlayY + overlayHeight / 2
        sgParams.x = centerX - sizePx / 2
        sgParams.y = centerY - sizePx / 2
        try { windowManager.updateViewLayout(sgView, sgParams) } catch (_: Exception) {}
    }

    fun applyGhostMode(
        mode: Int,
        windowManager: WindowManager,
        overlayView: View,
        layoutParams: WindowManager.LayoutParams,
        getCurrentGhostMode: () -> Int,
        onPeekInteractive: () -> Unit,
        onUpdateLayout: () -> Unit
    ) {
        semiGhostView?.let {
            try { windowManager.removeView(it) } catch (_: Exception) {}
            semiGhostView = null
        }

        when (mode) {
            0 -> {
                layoutParams.flags = layoutParams.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
                overlayView.alpha = 1.0f
            }
            1 -> {
                layoutParams.flags = layoutParams.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                overlayView.alpha = 0.6f
                setupSemiGhostView(windowManager, overlayView, layoutParams, getCurrentGhostMode, onPeekInteractive, onUpdateLayout)
            }
            2 -> {
                layoutParams.flags = layoutParams.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                overlayView.alpha = 0.3f
            }
        }
        onUpdateLayout()
    }

    private fun setupSemiGhostView(
        windowManager: WindowManager,
        overlayView: View,
        layoutParams: WindowManager.LayoutParams,
        getCurrentGhostMode: () -> Int,
        onPeekInteractive: () -> Unit,
        onUpdateLayout: () -> Unit
    ) {
        val sizePx = (60 * service.resources.displayMetrics.density).toInt()
        val sg = View(service).apply { setBackgroundColor(Color.TRANSPARENT) }
        val centerX = layoutParams.x + overlayView.width / 2
        val centerY = layoutParams.y + overlayView.height / 2

        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = centerX - sizePx / 2
            y = centerY - sizePx / 2
        }

        var touchDownRunnable: Runnable? = null
        sg.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    touchDownRunnable = Runnable {
                        applyGhostMode(0, windowManager, overlayView, layoutParams, getCurrentGhostMode, onPeekInteractive, onUpdateLayout)
                        onPeekInteractive()
                        handler.postDelayed({
                            if (getCurrentGhostMode() == 1) {
                                applyGhostMode(1, windowManager, overlayView, layoutParams, getCurrentGhostMode, onPeekInteractive, onUpdateLayout)
                            }
                        }, 10_000L)
                    }
                    handler.postDelayed(touchDownRunnable!!, 1000L)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_MOVE -> {
                    touchDownRunnable?.let { handler.removeCallbacks(it) }
                    true
                }
                else -> false
            }
        }

        try {
            windowManager.addView(sg, params)
            semiGhostView = sg
            semiGhostLayoutParams = params
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun releaseAll(windowManager: WindowManager) {
        hideWallLadder(windowManager, immediate = true)
        fxOverlayView?.let {
            try { windowManager.removeView(it) } catch (_: Exception) {}
            fxOverlayView = null
        }
        semiGhostView?.let {
            try { windowManager.removeView(it) } catch (_: Exception) {}
            semiGhostView = null
        }
        semiGhostLayoutParams = null
    }
}
