package com.devenlucaz.doscom.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Rect
import android.content.Intent
import android.graphics.Path
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.devenlucaz.doscom.animation.ShimejiPhysics
import com.devenlucaz.doscom.vernux.ActionSafetyShield
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import com.devenlucaz.doscom.data.SettingsRepository
import com.devenlucaz.doscom.data.dataStore
import com.devenlucaz.doscom.mode.CompanionMode
import com.devenlucaz.doscom.mode.ModeManager
import com.devenlucaz.doscom.observation.RepeatDetector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class DosComAccessibilityService : AccessibilityService() {

    private var serviceScope: CoroutineScope? = null

    @Volatile
    private var passiveObservationEnabled: Boolean = true

    companion object {
        private const val TAG = "DosComAccessibility"
        var instance: DosComAccessibilityService? = null
            private set

        fun isConnected(): Boolean {
            return instance != null
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        ModeManager.warmup(this)
        serviceScope?.cancel()
        serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scope ->
            scope.launch {
                applicationContext.dataStore.data.collect { prefs ->
                    passiveObservationEnabled = prefs[SettingsRepository.PASSIVE_OBSERVATION] ?: true
                }
            }
        }
        Log.d(TAG, "DosComAccessibilityService connected successfully")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val eventType = event.eventType
        if (eventType != AccessibilityEvent.TYPE_VIEW_CLICKED &&
            eventType != AccessibilityEvent.TYPE_VIEW_LONG_CLICKED &&
            eventType != AccessibilityEvent.TYPE_VIEW_SELECTED
        ) {
            return
        }
        val currentMode = ModeManager.getMode(this)
        if (currentMode == CompanionMode.AWARE && passiveObservationEnabled) {
            val pkg = event.packageName?.toString() ?: ""
            val node = event.source
            val viewId = try {
                node?.viewIdResourceName
            } finally {
                node?.recycle()
            }
            if (pkg.isNotEmpty() && !viewId.isNullOrEmpty()) {
                RepeatDetector.onEvent(pkg, viewId) {
                    val intent = Intent("com.devenlucaz.doscom.REPEAT_TRIGGER")
                    LocalBroadcastManager.getInstance(this).sendBroadcast(intent)
                }
            }
        }
    }

    override fun onInterrupt() {
        Log.w(TAG, "DosComAccessibilityService interrupted")
    }

    fun getForegroundPackageName(): String {
        val root = rootInActiveWindow ?: return ""
        return try {
            root.packageName?.toString().orEmpty()
        } finally {
            root.recycle()
        }
    }

    fun isPasswordFieldFocused(): Boolean {
        val root = rootInActiveWindow ?: return false
        return try {
            val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            if (focused != null) {
                try {
                    if (focused.isPassword) return true
                } finally {
                    focused.recycle()
                }
            }
            containsPasswordNode(root, 0)
        } catch (_: Exception) {
            false
        } finally {
            root.recycle()
        }
    }

    private fun containsPasswordNode(node: AccessibilityNodeInfo?, depth: Int): Boolean {
        if (node == null || depth > 12) return false
        if (node.isPassword) return true
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val hit = try {
                containsPasswordNode(child, depth + 1)
            } finally {
                child.recycle()
            }
            if (hit) return true
        }
        return false
    }

    fun getImeOverlapPx(screenHeight: Int): Int {
        return try {
            val winList = windows ?: return 0
            val rect = Rect()
            var maxOverlap = 0
            for (w in winList) {
                if (w.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD) {
                    w.getBoundsInScreen(rect)
                    if (rect.height() >= 120 &&
                        rect.top > (screenHeight * 0.22f).toInt() &&
                        rect.top < screenHeight - 60
                    ) {
                        val overlap = screenHeight - rect.top
                        if (overlap > maxOverlap) maxOverlap = overlap
                    }
                }
            }
            maxOverlap
        } catch (_: Exception) {
            0
        }
    }

    /**
     * Scans the active app's UI tree for wide horizontal cards, players, toolbars, or chat bars
     * where DosCom can perch playfully in AWARE mode. Skips protected banking/UPI apps & passwords.
     */
    fun findPerchLedges(
        screenWidth: Int,
        screenHeight: Int,
        statusBarHeight: Int,
        minWidthPx: Int
    ): List<ShimejiPhysics.LedgeRect> {
        val root = rootInActiveWindow ?: return emptyList()
        val ledges = ArrayList<ShimejiPhysics.LedgeRect>()
        val rect = Rect()
        try {
            val pkg = root.packageName?.toString().orEmpty()
            if (ActionSafetyShield.isProtectedApp(pkg)) return emptyList()

            fun collect(node: AccessibilityNodeInfo?, depth: Int) {
                if (node == null || depth > 10 || ledges.size >= 18) return
                if (!node.isVisibleToUser || node.isPassword) return
                node.getBoundsInScreen(rect)
                val w = rect.width()
                val h = rect.height()
                val cls = node.className?.toString().orEmpty()
                val looksLikeSurface = node.isClickable || node.isScrollable ||
                    cls.contains("Card", ignoreCase = true) ||
                    cls.contains("Toolbar", ignoreCase = true) ||
                    cls.contains("EditText", ignoreCase = true) ||
                    cls.contains("FrameLayout", ignoreCase = true) ||
                    cls.contains("LinearLayout", ignoreCase = true) ||
                    cls.contains("Surface", ignoreCase = true)

                val topInWindow = rect.top - statusBarHeight
                val maxPerchY = (screenHeight - statusBarHeight) * 0.85f
                if (looksLikeSurface &&
                    w >= minWidthPx &&
                    w <= (screenWidth * 0.98f).toInt() &&
                    h >= (28 * resources.displayMetrics.density).toInt() &&
                    h <= (screenHeight * 0.65f).toInt() &&
                    topInWindow >= (72 * resources.displayMetrics.density).toInt() &&
                    topInWindow <= maxPerchY.toInt()
                ) {
                    ledges.add(
                        ShimejiPhysics.LedgeRect(
                            left = rect.left.coerceAtLeast(0),
                            top = topInWindow,
                            right = rect.right.coerceAtMost(screenWidth),
                            bottom = rect.bottom - statusBarHeight
                        )
                    )
                }
                for (i in 0 until node.childCount) {
                    val child = node.getChild(i) ?: continue
                    try {
                        collect(child, depth + 1)
                    } finally {
                        child.recycle()
                    }
                }
            }
            collect(root, 0)
        } catch (_: Exception) {
            return emptyList()
        } finally {
            root.recycle()
        }
        return ledges.distinctBy { "${it.left / 24}_${it.top / 20}_${it.right / 24}" }
    }

    fun performScroll(down: Boolean): Boolean {
        return try {
            val dm = resources.displayMetrics
            val cx = dm.widthPixels * 0.5f
            val startY = if (down) dm.heightPixels * 0.72f else dm.heightPixels * 0.28f
            val endY = if (down) dm.heightPixels * 0.28f else dm.heightPixels * 0.72f
            val path = Path().apply {
                moveTo(cx, startY)
                lineTo(cx, endY)
            }
            val gesture = GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0L, 260L))
                .build()
            dispatchGesture(gesture, null, null)
        } catch (_: Exception) {
            false
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope?.cancel()
        serviceScope = null
        if (instance == this) {
            instance = null
            Log.d(TAG, "DosComAccessibilityService disconnected")
        }
    }
}
