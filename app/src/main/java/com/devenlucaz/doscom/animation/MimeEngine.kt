package com.devenlucaz.doscom.animation

import android.graphics.PointF
import android.os.SystemClock
import android.view.Choreographer
import com.devenlucaz.doscom.character.CompanionRenderer
import com.devenlucaz.doscom.personality.UserMood

enum class MimeType {
    SLIDE
}

object MimeEngine {

    var animSpeedMultiplier: Float = 1.0f
    private var activeCallback: Choreographer.FrameCallback? = null

    fun selectMime(
        fromX: Float, fromY: Float,
        toX: Float, toY: Float,
        currentMood: UserMood,
        currentHour: Int
    ): MimeType = MimeType.SLIDE

    fun cancel() {
        activeCallback?.let {
            Choreographer.getInstance().removeFrameCallback(it)
        }
        activeCallback = null
    }

    fun executeMime(
        mime: MimeType,
        fromPos: PointF,
        toPos: PointF,
        renderer: CompanionRenderer,
        onUpdate: (Float, Float) -> Unit,
        onComplete: () -> Unit
    ) {
        cancel()
        val durationMs = (1100f / animSpeedMultiplier.coerceIn(0.25f, 3.0f)).toLong().coerceIn(350L, 2500L)
        val startMs = SystemClock.uptimeMillis()

        val callback = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                if (activeCallback !== this) return
                val elapsed = SystemClock.uptimeMillis() - startMs
                val rawT = (elapsed.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                // Smooth cubic ease-in-out at display refresh rate
                val eased = rawT * rawT * (3f - 2f * rawT)
                val cx = fromPos.x + (toPos.x - fromPos.x) * eased
                val cy = fromPos.y + (toPos.y - fromPos.y) * eased
                onUpdate(cx, cy)

                if (rawT < 1f) {
                    Choreographer.getInstance().postFrameCallback(this)
                } else {
                    activeCallback = null
                    onComplete()
                }
            }
        }
        activeCallback = callback
        Choreographer.getInstance().postFrameCallback(callback)
    }
}
