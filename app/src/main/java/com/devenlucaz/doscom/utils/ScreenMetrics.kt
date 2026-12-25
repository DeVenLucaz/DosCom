package com.devenlucaz.doscom.utils

import android.content.Context
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowManager
import kotlin.math.max

object ScreenMetrics {
    fun getScreenWidth(context: Context): Int {
        val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val windowMetrics = windowManager.currentWindowMetrics
            windowMetrics.bounds.width()
        } else {
            val displayMetrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.getMetrics(displayMetrics)
            displayMetrics.widthPixels
        }
    }

    fun getScreenHeight(context: Context): Int {
        val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val windowMetrics = windowManager.currentWindowMetrics
            windowMetrics.bounds.height()
        } else {
            val displayMetrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.getMetrics(displayMetrics)
            displayMetrics.heightPixels
        }
    }

    fun getStatusBarHeight(context: Context): Int {
        var result = 0
        val resourceId = context.resources.getIdentifier("status_bar_height", "dimen", "android")
        if (resourceId > 0) {
            result = context.resources.getDimensionPixelSize(resourceId)
        }
        return result
    }

    fun getNavigationBarHeight(context: Context): Int {
        var result = 0
        val resourceId = context.resources.getIdentifier("navigation_bar_height", "dimen", "android")
        if (resourceId > 0) {
            result = context.resources.getDimensionPixelSize(resourceId)
        }
        return result
    }

    /**
     * Returns actual bottom navigation / cutout inset so DosCom stays cleanly above
     * both 3-button and gesture navigation bars on Android 11+.
     */
    fun getBottomSystemInset(context: Context): Int {
        val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return runCatching {
                val insets = windowManager.currentWindowMetrics.windowInsets.getInsetsIgnoringVisibility(
                    android.view.WindowInsets.Type.navigationBars() or android.view.WindowInsets.Type.displayCutout()
                )
                insets.bottom
            }.getOrElse { getNavigationBarHeight(context) }
        }
        return getNavigationBarHeight(context)
    }

    /**
     * Returns effective bottom inset including an open IME / soft keyboard when detectable
     * via WindowInsets or AccessibilityWindowInfo so DosCom can perch on top of the keyboard.
     */
    fun getEffectiveBottomInset(context: Context, accessibilityImeOverlapPx: Int = 0): Int {
        val baseBottom = getBottomSystemInset(context)
        val windowImeInset = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
                windowManager.currentWindowMetrics.windowInsets.getInsetsIgnoringVisibility(
                    android.view.WindowInsets.Type.navigationBars() or
                        android.view.WindowInsets.Type.displayCutout() or
                        android.view.WindowInsets.Type.ime()
                ).bottom
            }.getOrDefault(0)
        } else {
            0
        }
        return max(baseBottom, max(windowImeInset, accessibilityImeOverlapPx))
    }
}
