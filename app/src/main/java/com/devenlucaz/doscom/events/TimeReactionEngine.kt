package com.devenlucaz.doscom.events

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.devenlucaz.doscom.animation.IdleAnimationEngine
import android.database.ContentObserver
import android.provider.MediaStore
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.view.View
import android.graphics.PixelFormat
import java.util.Calendar

class TimeReactionEngine(
    private val context: Context,
    private val engine: IdleAnimationEngine,
    private val windowManager: WindowManager,
    private val onMusicStateChanged: ((isMusicActive: Boolean) -> Unit)? = null,
    private val onDarknessChanged: ((isDark: Boolean) -> Unit)? = null,
    private val onGravityTilt: ((tiltX: Float, isStrongTilt: Boolean) -> Unit)? = null
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
    private val handler = Handler(Looper.getMainLooper())
    
    private var lastShakeTime = 0L
    private var lastStepTime = 0L
    private var stepCadenceStreak = 0
    private var hasHardwareStepSensor = false
    private var wasMusicPlaying = false
    private var wasDarkRoom = false
    private var darkSinceMs = 0L
    private var gravityX = 0f
    private var wasTilted = false
    private var lastTiltEmitMs = 0L
    private var keyboardView: View? = null
    private var keyboardLayoutListener: ViewTreeObserver.OnGlobalLayoutListener? = null
    private var wasKeyboardOpen = false
    private val periodicTimeRunnable = object : Runnable {
        override fun run() {
            checkTime()
            handler.postDelayed(this, 15 * 60 * 1000L)
        }
    }
    private val musicPollRunnable = object : Runnable {
        override fun run() {
            val interactive = powerManager?.isInteractive != false
            if (interactive) {
                val active = runCatching { audioManager.isMusicActive }.getOrDefault(false)
                if (active != wasMusicPlaying) {
                    wasMusicPlaying = active
                    onMusicStateChanged?.invoke(active)
                }
            }
            handler.postDelayed(this, if (interactive) 1500L else 5000L)
        }
    }

    private val ringerObserver = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean) {
            checkRingerMode()
        }
    }

    private val screenshotObserver = object : ContentObserver(handler) {
        private var lastScreenshotTime = 0L
        override fun onChange(selfChange: Boolean) {
            val now = System.currentTimeMillis()
            if (now - lastScreenshotTime > 2000) {
                lastScreenshotTime = now
                triggerPhotobomb()
            }
        }
    }

    private val unlockReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: android.content.Intent?) {
            if (intent?.action == android.content.Intent.ACTION_USER_PRESENT) {
                checkBirthdays()
            }
        }
    }

    fun start() {
        val accel = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        sensorManager.registerListener(this, accel, SensorManager.SENSOR_DELAY_NORMAL)

        val light = sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT)
        if (light != null) {
            sensorManager.registerListener(this, light, SensorManager.SENSOR_DELAY_NORMAL)
        }

        try {
            val stepSensor = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)
            if (stepSensor != null) {
                hasHardwareStepSensor = sensorManager.registerListener(this, stepSensor, SensorManager.SENSOR_DELAY_NORMAL)
            }
        } catch (_: SecurityException) {
            hasHardwareStepSensor = false
        }
        
        context.contentResolver.registerContentObserver(
            Settings.System.CONTENT_URI, true, ringerObserver
        )
        context.contentResolver.registerContentObserver(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, screenshotObserver
        )

        val unlockFilter = android.content.IntentFilter(android.content.Intent.ACTION_USER_PRESENT)
        ContextCompat.registerReceiver(context, unlockReceiver, unlockFilter, ContextCompat.RECEIVER_EXPORTED)
        
        checkTime()
        handler.postDelayed(periodicTimeRunnable, 15 * 60 * 1000L)
        handler.postDelayed(musicPollRunnable, 1200L)
        checkRingerMode()
        checkAirplaneMode()
        setupKeyboardDetector()
    }

    fun stop() {
        handler.removeCallbacksAndMessages(null)
        sensorManager.unregisterListener(this)
        try { context.contentResolver.unregisterContentObserver(ringerObserver) } catch (_: Exception) {}
        try { context.contentResolver.unregisterContentObserver(screenshotObserver) } catch (_: Exception) {}
        try { context.unregisterReceiver(unlockReceiver) } catch (_: Exception) {}
        keyboardView?.let { kv ->
            keyboardLayoutListener?.let { listener ->
                try { kv.viewTreeObserver.removeOnGlobalLayoutListener(listener) } catch (_: Exception) {}
            }
            try { windowManager.removeView(kv) } catch (_: Exception) {}
        }
        keyboardView = null
        keyboardLayoutListener = null
    }

    private fun checkTime() {
        if (engine.isSleeping) return
        val cal = Calendar.getInstance()
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        if (hour in 5..6) {
            engine.targetState.antennaGlow = 0.7f
        } else if (hour < 5) {
            engine.targetState.antennaGlow = 0.55f
        } else {
            engine.targetState.antennaGlow = 1.0f
        }
    }

    private fun checkRingerMode() {
        val isSilent = audioManager.ringerMode == AudioManager.RINGER_MODE_SILENT
        if (context is com.devenlucaz.doscom.service.CompanionOverlayService) {
            context.setSilentMode(isSilent)
        } else {
            engine.animSpeedMultiplier = if (isSilent) 0.5f else 1.0f
            engine.targetState.animationSpeed = engine.animSpeedMultiplier
        }
    }

    private fun checkAirplaneMode() {
        val isAirplaneMode = Settings.Global.getInt(
            context.contentResolver,
            Settings.Global.AIRPLANE_MODE_ON, 0
        ) != 0
        if (isAirplaneMode) {
            if (engine.isSleeping) return
            engine.targetState.activeProp = com.devenlucaz.doscom.character.PropType.PILOT_HAT
            engine.targetState.animationName = "Idle_B"
            engine.targetState.animationPlayOnce = true
            handler.postDelayed({
                if (!engine.isSleeping && engine.targetState.animationName == "Idle_B") {
                    engine.targetState.animationName = "Idle_A"
                    engine.targetState.animationPlayOnce = false
                }
            }, 2200)
        }
    }

    private fun checkBirthdays() {
        if (engine.isSleeping) return
        val service = context as? com.devenlucaz.doscom.service.CompanionOverlayService
        val bubbleX = service?.getOverlayX() ?: 0
        val bubbleY = service?.getOverlayY() ?: 0

        if (com.devenlucaz.doscom.systems.BirthdaySystem.isUserBirthday(context)) {
            engine.targetState.activeProp = com.devenlucaz.doscom.character.PropType.PARTY_HAT
            engine.targetState.antennaGlow = 1.45f
            engine.targetState.animationName = "Cheering"
            engine.targetState.animationPlayOnce = true
            handler.postDelayed({
                if (engine.isSleeping) return@postDelayed
                engine.targetState.antennaGlow = 1f
                engine.targetState.animationName = "Idle_A"
                engine.targetState.animationPlayOnce = false
            }, 1800)

            when (com.devenlucaz.doscom.systems.BirthdaySystem.getBirthdayDayPhase()) {
                com.devenlucaz.doscom.systems.BirthdayPhase.MIDNIGHT_UNLOCK -> {
                    service?.showSpeechBubble("🎂", bubbleX, bubbleY)
                }
                com.devenlucaz.doscom.systems.BirthdayPhase.MORNING -> {
                    engine.targetState.activeProp = com.devenlucaz.doscom.character.PropType.GIFT_BOX
                    service?.showSpeechBubble("Happy Birthday! 🎁", bubbleX, bubbleY)
                    handler.postDelayed({
                        if (engine.targetState.activeProp == com.devenlucaz.doscom.character.PropType.GIFT_BOX) {
                            engine.targetState.activeProp = com.devenlucaz.doscom.character.PropType.PARTY_HAT
                        }
                    }, 3000)
                }
                com.devenlucaz.doscom.systems.BirthdayPhase.AFTERNOON -> {
                    engine.targetState.activeProp = com.devenlucaz.doscom.character.PropType.TINY_CAKE
                    service?.showSpeechBubble("Cake time! 🎂", bubbleX, bubbleY)
                    handler.postDelayed({
                        if (engine.targetState.activeProp == com.devenlucaz.doscom.character.PropType.TINY_CAKE) {
                            engine.targetState.activeProp = com.devenlucaz.doscom.character.PropType.PARTY_HAT
                        }
                    }, 5000)
                }
                com.devenlucaz.doscom.systems.BirthdayPhase.EVENING -> {
                    engine.targetState.bodyRotation = 8f
                    service?.showSpeechBubble("♥", bubbleX, bubbleY)
                }
            }
        } else if (com.devenlucaz.doscom.systems.BirthdaySystem.isDosComBirthday(context)) {
            engine.targetState.activeProp = com.devenlucaz.doscom.character.PropType.TINY_CAKE
            engine.targetState.antennaGlow = 1.45f
            engine.targetState.animationName = "Cheering"
            engine.targetState.animationPlayOnce = true
            service?.showSpeechBubble("It's my birthday! 🎂", bubbleX, bubbleY)
            handler.postDelayed({
                if (engine.isSleeping) return@postDelayed
                engine.targetState.antennaGlow = 1f
                engine.targetState.animationName = "Idle_A"
                engine.targetState.animationPlayOnce = false
            }, 1800)
        }
    }

    private fun triggerPhotobomb() {
        if (engine.isSleeping) return
        val mode = com.devenlucaz.doscom.mode.ModeManager.getMode(context)
        if (mode == com.devenlucaz.doscom.mode.CompanionMode.ALIVE) return

        engine.targetState.bodyRotationY = 0f
        engine.targetState.animationName = "Waving"
        engine.targetState.animationPlayOnce = true

        if (mode == com.devenlucaz.doscom.mode.CompanionMode.AWARE &&
            context is com.devenlucaz.doscom.service.CompanionOverlayService
        ) {
            context.showSpeechBubble("Caught in 4K! 📸", context.getOverlayX(), context.getOverlayY())
        }

        handler.postDelayed({
            if (engine.targetState.animationName == "Waving") {
                engine.targetState.animationName = "Idle_A"
                engine.targetState.animationPlayOnce = false
            }
        }, 2200)
    }

    private fun setupKeyboardDetector() {
        val detectorView = View(context)
        keyboardView = detectorView
        val params = WindowManager.LayoutParams(
            0,
            WindowManager.LayoutParams.MATCH_PARENT,
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = android.view.Gravity.END or android.view.Gravity.TOP
        }
        try {
            windowManager.addView(detectorView, params)
            val rect = android.graphics.Rect()
            val density = context.resources.displayMetrics.density
            val listener = ViewTreeObserver.OnGlobalLayoutListener {
                val kv = keyboardView ?: return@OnGlobalLayoutListener
                kv.getWindowVisibleDisplayFrame(rect)
                val screenH = com.devenlucaz.doscom.utils.ScreenMetrics.getScreenHeight(context)
                val heightDiff = screenH - rect.bottom
                val isOpen = heightDiff > 150 * density
                if (isOpen == wasKeyboardOpen) return@OnGlobalLayoutListener
                wasKeyboardOpen = isOpen

                val mode = com.devenlucaz.doscom.mode.ModeManager.getMode(context)
                if (mode == com.devenlucaz.doscom.mode.CompanionMode.ALIVE || engine.isSleeping) return@OnGlobalLayoutListener

                if (isOpen) {
                    engine.targetState.bodyOffsetY = -12f * density
                    engine.targetState.bodyRotationY = -20f
                    engine.targetState.animationName = "Sit_Floor_Idle"
                    engine.targetState.animationPlayOnce = false
                } else {
                    engine.targetState.bodyOffsetY = 0f
                    engine.targetState.bodyRotationY = 0f
                    if (engine.targetState.animationName == "Sit_Floor_Idle") {
                        engine.targetState.animationName = "Idle_A"
                        engine.targetState.animationPlayOnce = false
                    }
                }
            }
            keyboardLayoutListener = listener
            detectorView.viewTreeObserver.addOnGlobalLayoutListener(listener)
        } catch (_: Exception) {
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        val type = event?.sensor?.type ?: return
        if (type == Sensor.TYPE_STEP_DETECTOR) {
            triggerStepBounce()
            return
        }
        if (type == Sensor.TYPE_LIGHT) {
            val lux = event.values[0]
            val now = System.currentTimeMillis()
            if (lux <= 7f) {
                if (darkSinceMs == 0L) darkSinceMs = now
                if (!wasDarkRoom && now - darkSinceMs >= 2200L) {
                    wasDarkRoom = true
                    onDarknessChanged?.invoke(true)
                }
            } else if (lux >= 22f) {
                darkSinceMs = 0L
                if (wasDarkRoom) {
                    wasDarkRoom = false
                    onDarknessChanged?.invoke(false)
                }
            }
            return
        }
        if (type == Sensor.TYPE_ACCELEROMETER) {
            val x = event.values[0]
            val y = event.values[1]
            val z = event.values[2]
            gravityX = gravityX * 0.80f + x * 0.20f
            val accel = Math.sqrt((x * x + y * y + z * z).toDouble()).toFloat() - SensorManager.GRAVITY_EARTH
            val now = System.currentTimeMillis()

            if (accel > 8f) {
                if (now - lastShakeTime > 5000) {
                    lastShakeTime = now
                    if (context is com.devenlucaz.doscom.service.CompanionOverlayService) {
                        context.triggerShakeReaction()
                    }
                }
            } else {
                val strongTilt = kotlin.math.abs(gravityX) >= 4.9f && !engine.isSleeping
                val levelAgain = kotlin.math.abs(gravityX) < 2.2f
                if (strongTilt && (now - lastTiltEmitMs >= 70L)) {
                    lastTiltEmitMs = now
                    wasTilted = true
                    onGravityTilt?.invoke(gravityX, true)
                } else if (wasTilted && levelAgain) {
                    wasTilted = false
                    onGravityTilt?.invoke(0f, false)
                }
                if (!hasHardwareStepSensor && accel in 1.6f..4.6f) {
                    val gap = now - lastStepTime
                    if (gap in 320L..900L) {
                        stepCadenceStreak++
                        lastStepTime = now
                        if (stepCadenceStreak >= 2) {
                            triggerStepBounce()
                        }
                    } else if (gap > 900L) {
                        stepCadenceStreak = 1
                        lastStepTime = now
                    }
                }
            }
        }
    }

    private fun triggerStepBounce() {
        if (engine.isSleeping || engine.targetState.animationName != "Idle_A") return
        val density = context.resources.displayMetrics.density
        engine.targetState.bodyOffsetY = -7f * density
        handler.postDelayed({
            if (engine.targetState.bodyOffsetY < 0f) {
                engine.targetState.bodyOffsetY = 0f
            }
        }, 160L)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
