package com.devenlucaz.doscom.ui

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import com.devenlucaz.doscom.animation.RoutineEngine
import com.devenlucaz.doscom.brain.BrainAutonomy
import com.devenlucaz.doscom.brain.BrainInput
import com.devenlucaz.doscom.brain.GroomingEvent
import com.devenlucaz.doscom.personality.EmotionalMemory
import com.devenlucaz.doscom.utils.ScreenMetrics
import kotlin.math.max
import kotlin.math.min

class ReactionBox(
    private val context: Context,
    private val windowManager: WindowManager,
    private val dosComX: Int,
    private val dosComY: Int,
    private val onChatClicked: () -> Unit,
    private val onReactedPositive: () -> Unit,
    private val onReactedNegative: () -> Unit
) {
    private var view: View? = null
    private val handler = Handler(Looper.getMainLooper())
    private val dismissRunnable = Runnable { dismiss() }

    fun show() {
        val density = context.resources.displayMetrics.density
        val pad = (8 * density).toInt()
        val layout = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#B81A1A2E"))
                cornerRadius = 24f * density
                setStroke(2, Color.parseColor("#40FFFFFF"))
            }
            addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {}
                override fun onViewDetachedFromWindow(v: View) {
                    handler.removeCallbacks(dismissRunnable)
                }
            })
        }

        val reactions = listOf("♥", "😄", "👍", "😤", "💬")
        val btnW = (50 * density).toInt()
        val btnH = (48 * density).toInt()

        for (r in reactions) {
            val btn = Button(context).apply {
                text = r
                textSize = 22f
                setBackgroundColor(Color.TRANSPARENT)
                minWidth = 0
                minHeight = 0
                setPadding(0, 0, 0, 0)
                layoutParams = LinearLayout.LayoutParams(btnW, btnH)
                setOnClickListener {
                    handleReaction(r)
                }
            }
            layout.addView(btn)
        }

        val screenW = ScreenMetrics.getScreenWidth(context)
        val screenH = ScreenMetrics.getScreenHeight(context)
        val statusBarH = ScreenMetrics.getStatusBarHeight(context)
        val bottomInset = ScreenMetrics.getBottomSystemInset(context)
        val pillW = reactions.size * btnW + pad * 2
        val pillH = btnH + pad * 2
        val overlayCenterOffset = (80 * density).toInt()
        val visualCenterX = dosComX + overlayCenterOffset
        val visualCenterY = dosComY + overlayCenterOffset

        val minX = (8 * density).toInt()
        val maxX = max(minX, screenW - pillW - minX)
        val safeX = (visualCenterX - pillW / 2).coerceIn(minX, maxX)

        val minY = statusBarH + (4 * density).toInt()
        val maxY = max(minY, screenH - bottomInset - pillH - (8 * density).toInt())
        val rawY = if (visualCenterY > (screenH - bottomInset) / 2) {
            visualCenterY - (60 * density).toInt() - pillH
        } else {
            visualCenterY + (60 * density).toInt()
        }
        val safeY = min(maxY, max(minY, rawY))

        val params = WindowManager.LayoutParams(
            pillW,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = safeX
            y = safeY
        }

        layout.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_OUTSIDE) {
                dismiss()
                true
            } else {
                false
            }
        }

        try {
            windowManager.addView(layout, params)
            view = layout
            handler.postDelayed(dismissRunnable, 5000)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun handleReaction(reaction: String) {
        try {
            BrainInput.recordInteraction()

            if (reaction == "💬") {
                dismiss()
                onChatClicked()
                return
            }

            if (reaction == "😤") {
                EmotionalMemory.recordNegative(context)
                BrainAutonomy.recordGrooming(context, GroomingEvent.NEGATIVE_REACTION)
                if (RoutineEngine.hasRecentExecutedRoutine()) {
                    RoutineEngine.reinforceLastInteraction(context, reward = -0.5f)
                }
                onReactedNegative()
            } else {
                EmotionalMemory.recordPositive(context)
                BrainAutonomy.recordGrooming(context, GroomingEvent.WARM_CHAT)
                if (RoutineEngine.hasRecentExecutedRoutine()) {
                    RoutineEngine.reinforceLastInteraction(context, reward = 0.85f)
                }
                onReactedPositive()
            }

            dismiss()
        } catch (e: Exception) {
            e.printStackTrace()
            dismiss()
        }
    }

    private fun dismiss() {
        handler.removeCallbacks(dismissRunnable)
        view?.let {
            try {
                windowManager.removeView(it)
            } catch (_: Exception) {}
            view = null
        }
    }
}
