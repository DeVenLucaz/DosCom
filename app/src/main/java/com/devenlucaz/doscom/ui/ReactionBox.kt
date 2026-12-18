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
import com.devenlucaz.doscom.brain.BrainInput
import com.devenlucaz.doscom.personality.EmotionalMemory
import kotlin.math.max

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
        val layout = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(16, 16, 16, 16)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#991A1A2E"))
                cornerRadius = 32f
                setStroke(2, Color.parseColor("#40FFFFFF"))
            }
        }

        val reactions = listOf("♥", "😄", "👍", "😤", "💬")

        for (r in reactions) {
            val btn = Button(context).apply {
                text = r
                textSize = 24f
                setBackgroundColor(Color.TRANSPARENT)
                minWidth = 0
                minHeight = 0
                setPadding(0, 32, 0, 32)
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f
                )
                setOnClickListener {
                    handleReaction(r)
                }
            }
            layout.addView(btn)
        }

        val density = context.resources.displayMetrics.density
        val overlayCenterOffset = (80 * density).toInt()
        val barOffset = (88 * density).toInt()
        val visualCenterY = dosComY + overlayCenterOffset
        val safeY = if (visualCenterY > barOffset * 2) max(0, visualCenterY - barOffset - overlayCenterOffset / 2) else visualCenterY + overlayCenterOffset / 2 + (12 * density).toInt()
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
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
                RoutineEngine.reinforceLastInteraction(context, reward = -0.5f)
                onReactedNegative()
            } else {
                EmotionalMemory.recordPositive(context)
                RoutineEngine.reinforceLastInteraction(context, reward = 1.0f)
                onReactedPositive()
            }

            dismiss()
        } catch (e: Exception) {
            e.printStackTrace()
            dismiss()
        }
    }

    private fun dismiss() {
        view?.let {
            try {
                windowManager.removeView(it)
            } catch (e: Exception) {}
            view = null
        }
        handler.removeCallbacks(dismissRunnable)
    }
}
