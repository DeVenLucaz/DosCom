package com.devenlucaz.doscom.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.animation.ValueAnimator
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import com.devenlucaz.doscom.R
import com.devenlucaz.doscom.animation.ClimbEngine
import com.devenlucaz.doscom.animation.IdleAnimationEngine
import com.devenlucaz.doscom.animation.MimeEngine
import com.devenlucaz.doscom.animation.RoutineEngine
import com.devenlucaz.doscom.animation.WanderBounds
import com.devenlucaz.doscom.animation.WanderEngine
import com.devenlucaz.doscom.brain.AppPreferenceMemory
import com.devenlucaz.doscom.brain.BrainInput
import com.devenlucaz.doscom.brain.BrainManager
import com.devenlucaz.doscom.brain.PersonalityEvent
import com.devenlucaz.doscom.brain.PersonalityGrowth
import com.devenlucaz.doscom.character.AnimationQueue
import com.devenlucaz.doscom.character.CompanionRenderer
import com.devenlucaz.doscom.character.PropType
import com.devenlucaz.doscom.events.AppCategory
import com.devenlucaz.doscom.mode.CompanionMode
import com.devenlucaz.doscom.mode.ModeManager
import com.devenlucaz.doscom.personality.ConversationHistory
import com.devenlucaz.doscom.personality.EmotionalMemory
import com.devenlucaz.doscom.personality.MoodEngine
import com.devenlucaz.doscom.screen.ScreenReader
import com.devenlucaz.doscom.systems.BirthdaySystem
import com.devenlucaz.doscom.systems.CaretakerEngine
import com.devenlucaz.doscom.systems.HomeCornerSystem
import com.devenlucaz.doscom.systems.ToyBoxSystem
import com.devenlucaz.doscom.utils.ScreenMetrics
import com.devenlucaz.doscom.utils.ScreenshotHelper
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@AndroidEntryPoint
class CompanionOverlayService : Service() {

    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private lateinit var windowManager: WindowManager
    private lateinit var overlayView: CompanionRenderer
    private lateinit var layoutParams: WindowManager.LayoutParams
    private var lastScreenshot: Bitmap? = null

    private var semiGhostView: View? = null
    private var semiGhostLayoutParams: WindowManager.LayoutParams? = null
    private var ladderView: com.devenlucaz.doscom.ui.LadderOverlayView? = null
    private var initialPinchDist = 0f
    private var isPinching = false
    private var initialScaleForPinch = 1f

    @Volatile private var currentGhostMode: Int = 0
    @Volatile private var userAnimSpeedMultiplier: Float = 1.0f
    @Volatile private var isSilentMode: Boolean = false
    @Volatile private var caretakerEnabled: Boolean = true
    @Volatile private var lastAppReactionMs: Long = 0L

    private val handler = Handler(Looper.getMainLooper())
    private var transientAnimResetRunnable: Runnable? = null
    private var appReactionResetRunnable: Runnable? = null
    private val caretakerRunnable = object : Runnable {
        override fun run() {
            if (caretakerEnabled && ::idleEngine.isInitialized && ::layoutParams.isInitialized && !idleEngine.isSleeping) {
                val mode = ModeManager.getMode(this@CompanionOverlayService)
                if (mode != CompanionMode.ALIVE) {
                    val appLabel = if (::appContextWatcher.isInitialized) appContextWatcher.lastAppLabel else "your phone"
                    CaretakerEngine.evaluate(this@CompanionOverlayService, appLabel)?.let { nudge ->
                        if (nudge.isSleepy) {
                            idleEngine.targetState.activeProp = PropType.BOOK
                        }
                        showSpeechBubble(nudge.message, layoutParams.x, layoutParams.y) {
                            RoutineEngine.reinforceLastInteraction(this@CompanionOverlayService, 0.4f)
                        }
                    }
                }
            }
            handler.postDelayed(this, 5 * 60 * 1000L)
        }
    }

    @Inject lateinit var settingsRepo: com.devenlucaz.doscom.data.SettingsRepository

    private val conversationHistory = ConversationHistory()
    private val serviceStartTime = System.currentTimeMillis()
    private fun getSessionMinutes(): Int = ((System.currentTimeMillis() - serviceStartTime) / 60000).toInt()

    private val animationQueue = AnimationQueue()
    private lateinit var idleEngine: IdleAnimationEngine
    private lateinit var wanderEngine: WanderEngine

    private lateinit var phoneEventReceiver: com.devenlucaz.doscom.events.PhoneEventReceiver
    private lateinit var appContextWatcher: com.devenlucaz.doscom.events.AppContextWatcher
    private lateinit var timeReactionEngine: com.devenlucaz.doscom.events.TimeReactionEngine

    fun getOverlayX(): Int = if (::layoutParams.isInitialized) layoutParams.x else 0
    fun getOverlayY(): Int = if (::layoutParams.isInitialized) layoutParams.y else 0

    // Scale curve calibrated to DosCom.glb's 70% frame occupancy inside the 160dp WebView (no clipping at max size)
    private fun mascotProgressToScale(progress: Int): Float = 0.45f + (progress.coerceIn(0, 14) / 14f) * 0.55f
    private fun scaleToMascotProgress(scale: Float): Int = (((scale - 0.45f) / 0.55f) * 14f).roundToInt().coerceIn(0, 14)
    private fun getCurrentScale(): Float = if (::idleEngine.isInitialized) idleEngine.targetState.scale else 0.725f
    private fun getVisualHeightPx(viewH: Int): Float = viewH * 0.70f * getCurrentScale()
    private fun getBottomVisualPadPx(viewH: Int): Int = ((viewH - getVisualHeightPx(viewH)) * 0.5f).toInt()
    private fun getHorizontalEdgeOffsetPx(viewW: Int): Int {
        // DosCom Idle_A half-width is ~0.242x height; keep face & cheeks flush against the screen bezel
        val visualHalfWidthPx = getVisualHeightPx(viewW) * 0.24f * 0.95f
        return (viewW * 0.5f - visualHalfWidthPx).toInt().coerceAtLeast(0)
    }
    private fun getWanderBounds(): WanderBounds {
        val screenWidth = ScreenMetrics.getScreenWidth(this)
        val screenHeight = ScreenMetrics.getScreenHeight(this)
        val statusBarHeight = ScreenMetrics.getStatusBarHeight(this)
        val fallbackSizePx = (160 * resources.displayMetrics.density).toInt()
        val viewW = if (::overlayView.isInitialized && overlayView.width > 0) overlayView.width else fallbackSizePx
        val viewH = if (::overlayView.isInitialized && overlayView.height > 0) overlayView.height else fallbackSizePx
        val edgeOffset = getHorizontalEdgeOffsetPx(viewW)
        val floorY = screenHeight - viewH - statusBarHeight + getBottomVisualPadPx(viewH)
        return WanderBounds(
            minX = -edgeOffset,
            maxX = max(-edgeOffset + 1, screenWidth - viewW + edgeOffset),
            floorY = floorY
        )
    }

    private fun clampOverlayToBounds() {
        if (!::overlayView.isInitialized || !::layoutParams.isInitialized) return
        val bounds = getWanderBounds()
        val fallbackSizePx = (160 * resources.displayMetrics.density).toInt()
        val viewH = if (overlayView.height > 0) overlayView.height else fallbackSizePx
        val topMinY = -getBottomVisualPadPx(viewH)
        val nextX = max(bounds.minX, min(layoutParams.x, bounds.maxX))
        val nextY = max(topMinY, min(layoutParams.y, bounds.floorY))
        if (nextX != layoutParams.x || nextY != layoutParams.y) {
            layoutParams.x = nextX
            layoutParams.y = nextY
            updateRobotLayout()
        }
    }

    fun setSilentMode(silent: Boolean) {
        isSilentMode = silent
        if (::wanderEngine.isInitialized) {
            wanderEngine.isSilentMode = silent
        }
        applyEffectiveAnimSpeed()
    }

    private fun applyEffectiveAnimSpeed() {
        val effective = (userAnimSpeedMultiplier * (if (isSilentMode) 0.5f else 1.0f)).coerceIn(0.25f, 3.0f)
        if (::idleEngine.isInitialized) {
            idleEngine.animSpeedMultiplier = effective
        }
        if (::wanderEngine.isInitialized) {
            wanderEngine.animSpeedMultiplier = effective
        }
        MimeEngine.animSpeedMultiplier = effective
        ClimbEngine.animSpeedMultiplier = effective
    }

    private fun modeToAntennaColor(mode: CompanionMode): Int = when (mode) {
        CompanionMode.ALIVE -> Color.parseColor("#00FFFF")
        CompanionMode.AWAKE -> Color.parseColor("#00B4FF")
        CompanionMode.AWARE -> Color.parseColor("#00FF88")
    }

    private fun applyCompanionModeVisuals(mode: CompanionMode) {
        val is3D = (mode == CompanionMode.AWARE)
        if (::overlayView.isInitialized) {
            overlayView.antennaColor = modeToAntennaColor(mode)
            overlayView.renderMode = if (is3D) {
                CompanionRenderer.RenderMode.MODEL_3D
            } else {
                CompanionRenderer.RenderMode.SPRITE_2D
            }
        }
        if (::idleEngine.isInitialized) {
            idleEngine.isModel3DMode = is3D
        }
        if (::appContextWatcher.isInitialized) {
            appContextWatcher.setPaused(mode == CompanionMode.ALIVE)
        }
    }

    private fun scheduleResetToIdle(delayMs: Long, scheduleNextWander: Boolean = false) {
        transientAnimResetRunnable?.let { handler.removeCallbacks(it) }
        val speed = if (::idleEngine.isInitialized) idleEngine.animSpeedMultiplier.coerceIn(0.25f, 3f) else 1f
        val scaledDelay = (delayMs / speed).toLong().coerceAtLeast(300L)
        val r = Runnable {
            if (!::idleEngine.isInitialized || idleEngine.isSleeping) return@Runnable
            idleEngine.targetState.activeProp = PropType.NONE
            idleEngine.targetState.bodyRotationY = 0f
            idleEngine.targetState.bodyRotation = 0f
            idleEngine.targetState.antennaGlow = 1f
            idleEngine.targetState.animationName = "Idle_A"
            idleEngine.targetState.animationPlayOnce = false
            if (scheduleNextWander && ::wanderEngine.isInitialized) {
                wanderEngine.scheduleWander()
            }
        }
        transientAnimResetRunnable = r
        handler.postDelayed(r, scaledDelay)
    }

    private val notificationReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val reactionType = intent?.getStringExtra(DosComNotificationListener.EXTRA_REACTION_TYPE) ?: return
            handleNotificationReaction(reactionType)
        }
    }

    private val appCategoryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val categoryName = intent?.getStringExtra("category") ?: return
            handleAppCategoryReaction(categoryName)
        }
    }

    private val reactionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val reactionType = intent?.getStringExtra("reactionType") ?: return
            if (!::idleEngine.isInitialized || idleEngine.isSleeping) return
            if (reactionType == "positive") {
                idleEngine.targetState.bodyRotationY = 0f
                idleEngine.targetState.antennaGlow = 1.45f
                idleEngine.targetState.animationName = "Cheering"
                idleEngine.targetState.animationPlayOnce = true
                scheduleResetToIdle(1800)
            } else if (reactionType == "negative") {
                idleEngine.targetState.bodyRotationY = 0f
                idleEngine.targetState.antennaGlow = 0.55f
                idleEngine.targetState.animationName = "Hit_A"
                idleEngine.targetState.animationPlayOnce = true
                scheduleResetToIdle(900)
            }
        }
    }

    private val repeatReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (!::idleEngine.isInitialized || !::layoutParams.isInitialized || idleEngine.isSleeping) return
            idleEngine.targetState.animationName = "Waving"
            idleEngine.targetState.animationPlayOnce = true
            showSpeechBubble("psst... you good? 👀", layoutParams.x, layoutParams.y) {
                serviceScope.launch(Dispatchers.Main) {
                    try {
                        lastScreenshot = ScreenshotHelper.captureScreen(this@CompanionOverlayService)
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                    delay(300)
                    layoutParams.flags = layoutParams.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
                    updateRobotLayout()
                    showChatInput()
                }
            }
            scheduleResetToIdle(2200)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            "ACTION_DISABLE_GHOST_MODE" -> {
                currentGhostMode = 0
                serviceScope.launch { settingsRepo.setGhostMode(0) }
                updateGhostMode(0)
                updateForegroundNotification()
            }
            "ACTION_TOGGLE_GHOST_MODE" -> {
                val newMode = if (currentGhostMode == 2) 0 else 2
                currentGhostMode = newMode
                serviceScope.launch { settingsRepo.setGhostMode(newMode) }
                updateGhostMode(newMode)
                updateForegroundNotification()
            }
            "ACTION_REFRESH_NOTIFICATION" -> {
                updateForegroundNotification()
            }
            "ACTION_STOP" -> stopSelf()
        }
        return START_STICKY
    }

    override fun onCreate() {
        super.onCreate()
        updateForegroundNotification()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        try {
            BrainInput.sessionStartTimeMs = serviceStartTime
            AppPreferenceMemory.warmup(this)
            HomeCornerSystem.warmup(this)
            BrainManager.initAsync(this)

            // Crash Recovery check
            serviceScope.launch {
                if (settingsRepo.lastCrash.first()) {
                    settingsRepo.setLastCrash(false)
                    withContext(Dispatchers.Main) {
                        handler.postDelayed({
                            if (!::idleEngine.isInitialized || !::layoutParams.isInitialized) return@postDelayed
                            idleEngine.targetState.antennaGlow = 0.6f
                            idleEngine.targetState.animationName = "Hit_A"
                            idleEngine.targetState.animationPlayOnce = true
                            showSpeechBubble("oops \uD83D\uDE05", layoutParams.x, layoutParams.y)
                            scheduleResetToIdle(950)
                        }, 1000)
                    }
                }
            }

            setupOverlayView()
            LocalBroadcastManager.getInstance(this).registerReceiver(
                notificationReceiver,
                IntentFilter(DosComNotificationListener.ACTION_NOTIFICATION_REACTION)
            )
            LocalBroadcastManager.getInstance(this).registerReceiver(
                appCategoryReceiver,
                IntentFilter("APP_CONTEXT_CHANGED")
            )
            LocalBroadcastManager.getInstance(this).registerReceiver(
                reactionReceiver,
                IntentFilter("com.devenlucaz.doscom.REACTION")
            )
            LocalBroadcastManager.getInstance(this).registerReceiver(
                repeatReceiver,
                IntentFilter("com.devenlucaz.doscom.REPEAT_TRIGGER")
            )

            // Collect Settings Streams
            serviceScope.launch {
                settingsRepo.mascotScale.collect { scale ->
                    val scaleFloat = mascotProgressToScale(scale)
                    withContext(Dispatchers.Main) {
                        if (::idleEngine.isInitialized) {
                            idleEngine.targetState.scale = scaleFloat
                            idleEngine.targetState.scaleX = 1f
                            clampOverlayToBounds()
                        }
                    }
                }
            }
            serviceScope.launch {
                settingsRepo.ghostMode.collect { mode ->
                    if (currentGhostMode != mode) {
                        currentGhostMode = mode
                        withContext(Dispatchers.Main) {
                            updateGhostMode(mode)
                            updateForegroundNotification()
                        }
                    }
                }
            }
            serviceScope.launch {
                settingsRepo.companionMode.collect { modeName ->
                    val mode = runCatching { CompanionMode.valueOf(modeName) }.getOrDefault(CompanionMode.ALIVE)
                    withContext(Dispatchers.Main) {
                        applyCompanionModeVisuals(mode)
                        updateForegroundNotification()
                    }
                }
            }
            serviceScope.launch {
                settingsRepo.animSpeed.collect { speed ->
                    userAnimSpeedMultiplier = 0.5f + (speed * 0.25f)
                    withContext(Dispatchers.Main) { applyEffectiveAnimSpeed() }
                }
            }
            serviceScope.launch {
                settingsRepo.sleepTimer.collect { sleepPos ->
                    val timerMs = when (sleepPos) {
                        0 -> 60 * 1000L
                        1 -> 5 * 60 * 1000L
                        2 -> 10 * 60 * 1000L
                        else -> Long.MAX_VALUE
                    }
                    withContext(Dispatchers.Main) {
                        if (::idleEngine.isInitialized) {
                            idleEngine.sleepTimerMs = timerMs
                        }
                    }
                }
            }
            serviceScope.launch {
                settingsRepo.caretakerEnabled.collect { enabled ->
                    caretakerEnabled = enabled
                }
            }
            handler.postDelayed(caretakerRunnable, 5 * 60 * 1000L)
        } catch (e: Exception) {
            e.printStackTrace()
            stopSelf()
        }
    }

    private fun setupOverlayView() {
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager

        val density = resources.displayMetrics.density
        val paddedSizePx = (160 * density).toInt()

        val initialMode = ModeManager.getMode(this)
        overlayView = CompanionRenderer(this)

        idleEngine = IdleAnimationEngine(
            context = this,
            queue = animationQueue,
            onUpdateState = { state ->
                overlayView.state = state
            },
            onDrawZzz = { particles ->
                overlayView.zzzParticles = particles
            }
        ).apply {
            val defaultScale = mascotProgressToScale(7)
            targetState.scale = defaultScale
            targetState.scaleX = 1f
            currentState.scale = defaultScale
            currentState.scaleX = 1f
            isModel3DMode = (initialMode == CompanionMode.AWARE)
            onBeforeSleep = { onReadyToSleep ->
                RoutineEngine.stopAll()
                transientAnimResetRunnable?.let { handler.removeCallbacks(it) }
                appReactionResetRunnable?.let { handler.removeCallbacks(it) }
                val bounds = getWanderBounds()
                val dropPx = bounds.floorY - layoutParams.y
                if (dropPx > 20f * density && ::wanderEngine.isInitialized) {
                    val midX = (bounds.minX + bounds.maxX) / 2
                    val wallX = if (layoutParams.x <= midX) bounds.minX else bounds.maxX
                    wanderEngine.walkTo(
                        destX = wallX,
                        destY = bounds.floorY,
                        allowWhileSleeping = true
                    ) {
                        onReadyToSleep()
                    }
                } else {
                    if (::wanderEngine.isInitialized) wanderEngine.cancelWander()
                    onReadyToSleep()
                }
            }
        }
        idleEngine.sleepTimerMs = 5 * 60 * 1000L
        applyCompanionModeVisuals(initialMode)

        val screenWidth = ScreenMetrics.getScreenWidth(this)
        val screenHeight = ScreenMetrics.getScreenHeight(this)

        wanderEngine = WanderEngine(
            density = density,
            getX = { layoutParams.x },
            getY = { layoutParams.y },
            setPos = { newX, newY ->
                layoutParams.x = newX
                layoutParams.y = newY
                updateRobotLayout()
            },
            getBounds = { getWanderBounds() },
            setAnimation = { animName ->
                idleEngine.targetState.animationName = animName
                idleEngine.targetState.animationPlayOnce = false
            },
            setRotationY = { rot ->
                idleEngine.targetState.bodyRotationY = rot
            },
            getScale = { getCurrentScale() },
            isSleepingCheck = { ::idleEngine.isInitialized && idleEngine.isSleeping },
            onStartLadderClimb = { wallX, startY, endY, isLeftWall ->
                showWallLadder(wallX, startY, endY, isLeftWall)
            },
            onStopLadderClimb = {
                hideWallLadder()
            }
        ).apply {
            onWanderFinished = {
                val bounds = getWanderBounds()
                RoutineEngine.chooseNextActivity(
                    this@CompanionOverlayService,
                    this,
                    idleEngine,
                    exploreBounds = bounds.minX to bounds.maxX
                ) { discovery ->
                    val mode = ModeManager.getMode(this@CompanionOverlayService)
                    if (mode != CompanionMode.ALIVE) {
                        showSpeechBubble("Found ${discovery.emoji} ${discovery.name}!", layoutParams.x, layoutParams.y)
                    }
                }
            }
        }

        val edgeOffsetPx = getHorizontalEdgeOffsetPx(paddedSizePx)
        layoutParams = WindowManager.LayoutParams(
            paddedSizePx,
            paddedSizePx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = screenWidth - paddedSizePx + edgeOffsetPx
            y = screenHeight / 2 - paddedSizePx / 2
        }

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var isDragging = false
        var wasMultiTouch = false
        var longPressTriggered = false
        var lastDragX = 0f
        var lastDragY = 0f
        var lastDragTimeMs = 0L

        var tapCount = 0
        var tapActionRunnable: Runnable? = null

        fun handleSingleTap() {
            BrainInput.recordInteraction()
            idleEngine.interact()
            PersonalityGrowth.record(PersonalityEvent.TOY_PLAYED, this@CompanionOverlayService)

            if (BirthdaySystem.isDosComBirthday(this@CompanionOverlayService)) {
                idleEngine.targetState.bodyRotationY = 0f
                idleEngine.targetState.antennaGlow = 1.45f
                idleEngine.targetState.animationName = "Cheering"
                idleEngine.targetState.animationPlayOnce = true
                EmotionalMemory.recordPositive(this@CompanionOverlayService, 0.3f)
                RoutineEngine.reinforceLastInteraction(this@CompanionOverlayService, 1.0f)
                scheduleResetToIdle(1800, scheduleNextWander = true)
            } else if (BirthdaySystem.isUserBirthday(this@CompanionOverlayService)) {
                if (idleEngine.targetState.activeProp == PropType.GIFT_BOX) {
                    idleEngine.targetState.activeProp = PropType.NONE
                    val toy = ToyBoxSystem.selectToy(this@CompanionOverlayService)
                    val bounds = getWanderBounds()
                    ToyBoxSystem.startToyActivity(
                        toy = toy,
                        engine = idleEngine,
                        context = this@CompanionOverlayService,
                        wanderEngine = wanderEngine,
                        exploreBounds = bounds.minX to bounds.maxX,
                        onDiscovery = { discovery ->
                            if (ModeManager.getMode(this@CompanionOverlayService) != CompanionMode.ALIVE) {
                                showSpeechBubble("Found ${discovery.emoji} ${discovery.name}!", layoutParams.x, layoutParams.y)
                            }
                        },
                        onSleepRequested = { idleEngine.triggerBookNap() },
                        onComplete = { wanderEngine.scheduleWander() }
                    )
                } else if (idleEngine.targetState.activeProp == PropType.TINY_CAKE) {
                    idleEngine.targetState.bodyRotationY = 0f
                    idleEngine.targetState.antennaGlow = 1.45f
                    idleEngine.targetState.animationName = "Cheering"
                    idleEngine.targetState.animationPlayOnce = true
                    scheduleResetToIdle(1800, scheduleNextWander = true)
                } else {
                    idleEngine.targetState.bodyRotationY = 0f
                    idleEngine.targetState.animationName = "Waving"
                    idleEngine.targetState.animationPlayOnce = true
                    scheduleResetToIdle(2200, scheduleNextWander = true)
                }
            } else {
                val wasSleeping = idleEngine.isSleeping
                val wasBusy = RoutineEngine.interruptCurrentActivity(
                    this@CompanionOverlayService,
                    wanderEngine,
                    idleEngine,
                    scheduleNext = false
                )

                if (wasSleeping) {
                    idleEngine.wakeUp()
                    wanderEngine.scheduleWander()
                    return
                }

                idleEngine.targetState.bodyRotationY = 0f
                if (wasBusy ||
                    idleEngine.targetState.animationName.contains("Sit_") ||
                    idleEngine.targetState.animationName.contains("Lie_")
                ) {
                    idleEngine.targetState.animationName = "Dodge_Backward"
                    idleEngine.targetState.animationPlayOnce = true
                    scheduleResetToIdle(700, scheduleNextWander = true)
                } else {
                    idleEngine.targetState.animationName = "Waving"
                    idleEngine.targetState.animationPlayOnce = true
                    scheduleResetToIdle(2200, scheduleNextWander = true)
                }
            }
        }

        fun handleDoubleTap() {
            BrainInput.recordInteraction()
            idleEngine.interact()
            val newMode = ModeManager.cycleMode(this@CompanionOverlayService)
            applyCompanionModeVisuals(newMode)
            idleEngine.targetState.bodyRotationY = 0f
            idleEngine.targetState.bodyOffsetY = -14f * density
            idleEngine.targetState.antennaGlow = 1.75f
            idleEngine.targetState.animationName = "Jump_Idle"
            idleEngine.targetState.animationPlayOnce = true
            handler.postDelayed({ idleEngine.targetState.bodyOffsetY = 0f }, 280)
            scheduleResetToIdle(750)
            updateForegroundNotification()
        }

        fun handleTripleTap() {
            BrainInput.recordInteraction()
            idleEngine.interact()
            val intent = Intent(this@CompanionOverlayService, com.devenlucaz.doscom.settings.SettingsActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            startActivity(intent)
            idleEngine.targetState.bodyRotationY = 0f
            idleEngine.targetState.antennaGlow = 1.85f
            idleEngine.targetState.animationName = "Cheering"
            idleEngine.targetState.animationPlayOnce = true
            scheduleResetToIdle(1800)
        }

        val gestureDetector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onLongPress(e: MotionEvent) {
                if (isDragging || isPinching || wasMultiTouch) return
                longPressTriggered = true
                tapActionRunnable?.let { handler.removeCallbacks(it) }
                tapCount = 0
                BrainInput.recordInteraction()

                val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createOneShot(50, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(50)
                }

                idleEngine.interact()
                val reactionBox = com.devenlucaz.doscom.ui.ReactionBox(
                    context = this@CompanionOverlayService,
                    windowManager = windowManager,
                    dosComX = layoutParams.x,
                    dosComY = layoutParams.y,
                    onChatClicked = {
                        serviceScope.launch(Dispatchers.Main) {
                            try {
                                lastScreenshot = ScreenshotHelper.captureScreen(this@CompanionOverlayService)
                            } catch (e: Exception) {
                                e.printStackTrace()
                            }
                            delay(200)
                            layoutParams.flags = layoutParams.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
                            updateRobotLayout()
                            showChatInput()
                        }
                    },
                    onReactedPositive = {
                        RoutineEngine.interruptCurrentActivity(
                            this@CompanionOverlayService,
                            wanderEngine,
                            idleEngine,
                            scheduleNext = false
                        )
                        idleEngine.targetState.bodyRotationY = 0f
                        idleEngine.targetState.antennaGlow = 1.45f
                        idleEngine.targetState.animationName = "Cheering"
                        idleEngine.targetState.animationPlayOnce = true
                        scheduleResetToIdle(1800, scheduleNextWander = true)
                    },
                    onReactedNegative = {
                        RoutineEngine.interruptCurrentActivity(
                            this@CompanionOverlayService,
                            wanderEngine,
                            idleEngine,
                            scheduleNext = false
                        )
                        idleEngine.targetState.bodyRotationY = 0f
                        idleEngine.targetState.antennaGlow = 0.55f
                        idleEngine.targetState.animationName = "Hit_A"
                        idleEngine.targetState.animationPlayOnce = true
                        scheduleResetToIdle(900, scheduleNextWander = true)
                    }
                )
                reactionBox.show()
            }
        })

        overlayView.setOnTouchListener { view, event ->
            if (event == null) return@setOnTouchListener false

            gestureDetector.onTouchEvent(event)

            when (event.actionMasked) {
                MotionEvent.ACTION_POINTER_DOWN -> {
                    wasMultiTouch = true
                    tapActionRunnable?.let { handler.removeCallbacks(it) }
                    tapCount = 0
                    if (event.pointerCount == 2) {
                        isPinching = true
                        isDragging = false
                        val x0 = event.getX(0)
                        val y0 = event.getY(0)
                        val x1 = event.getX(1)
                        val y1 = event.getY(1)
                        initialPinchDist = hypot((x1 - x0).toDouble(), (y1 - y0).toDouble()).toFloat()
                        initialScaleForPinch = idleEngine.targetState.scale
                    }
                    true
                }
                MotionEvent.ACTION_POINTER_UP -> {
                    if (event.pointerCount <= 2 && isPinching) {
                        isPinching = false
                        clampOverlayToBounds()
                        val scaleInt = scaleToMascotProgress(idleEngine.targetState.scale)
                        serviceScope.launch {
                            settingsRepo.setMascotScale(scaleInt)
                        }
                    }
                    true
                }
                MotionEvent.ACTION_DOWN -> {
                    initialX = layoutParams.x
                    initialY = layoutParams.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    lastDragX = event.rawX
                    lastDragY = event.rawY
                    lastDragTimeMs = System.currentTimeMillis()
                    isDragging = false
                    wasMultiTouch = false
                    longPressTriggered = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (isPinching && event.pointerCount >= 2) {
                        val x0 = event.getX(0)
                        val y0 = event.getY(0)
                        val x1 = event.getX(1)
                        val y1 = event.getY(1)
                        val currentDist = hypot((x1 - x0).toDouble(), (y1 - y0).toDouble()).toFloat()
                        if (initialPinchDist > 10f) {
                            var newScale = initialScaleForPinch * (currentDist / initialPinchDist)
                            newScale = max(0.45f, min(newScale, 1.00f))
                            idleEngine.targetState.scale = newScale
                            idleEngine.targetState.scaleX = 1f
                        }
                        return@setOnTouchListener true
                    }
                    if (isPinching || wasMultiTouch) return@setOnTouchListener true

                    val deltaX = (event.rawX - initialTouchX).toInt()
                    val deltaY = (event.rawY - initialTouchY).toInt()

                    if (abs(deltaX) > 10 || abs(deltaY) > 10) {
                        if (!isDragging) {
                            isDragging = true
                            tapActionRunnable?.let { handler.removeCallbacks(it) }
                            tapCount = 0
                            transientAnimResetRunnable?.let { handler.removeCallbacks(it) }
                            MimeEngine.cancel()
                            BrainInput.recordInteraction()

                            if (idleEngine.isSleeping) {
                                idleEngine.wakeUp()
                            } else {
                                idleEngine.interact()
                            }

                            RoutineEngine.interruptCurrentActivity(
                                this@CompanionOverlayService,
                                wanderEngine,
                                idleEngine,
                                scheduleNext = false
                            )

                            idleEngine.targetState.animationName = "Jump_Idle"
                            idleEngine.targetState.animationPlayOnce = false
                        }
                    }

                    if (isDragging) {
                        val now = System.currentTimeMillis()
                        val dtSec = ((now - lastDragTimeMs).coerceAtLeast(1L)) / 1000f
                        val stepDist = hypot((event.rawX - lastDragX).toDouble(), (event.rawY - lastDragY).toDouble()).toFloat()
                        BrainInput.recordDragVelocity(stepDist / dtSec)
                        lastDragX = event.rawX
                        lastDragY = event.rawY
                        lastDragTimeMs = now

                        val curScreenWidth = ScreenMetrics.getScreenWidth(this)
                        val curScreenHeight = ScreenMetrics.getScreenHeight(this)
                        val statusBarHeight = ScreenMetrics.getStatusBarHeight(this)
                        val edgeOffset = getHorizontalEdgeOffsetPx(view.width)
                        val bottomPad = getBottomVisualPadPx(view.height)

                        layoutParams.x = max(-edgeOffset, min(initialX + deltaX, curScreenWidth - view.width + edgeOffset))
                        layoutParams.y = max(-bottomPad, min(initialY + deltaY, curScreenHeight - view.height - statusBarHeight + bottomPad))

                        updateRobotLayout()
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    isPinching = false
                    if (isDragging) {
                        handleDragRelease()
                    } else if (!wasMultiTouch && !longPressTriggered) {
                        tapCount++
                        tapActionRunnable?.let { handler.removeCallbacks(it) }
                        if (tapCount >= 3) {
                            tapCount = 0
                            handleTripleTap()
                        } else {
                            val scheduled = Runnable {
                                val count = tapCount
                                tapCount = 0
                                if (count == 2) {
                                    handleDoubleTap()
                                } else if (count == 1) {
                                    handleSingleTap()
                                }
                            }
                            tapActionRunnable = scheduled
                            handler.postDelayed(scheduled, 280L)
                        }
                    }
                    isDragging = false
                    wasMultiTouch = false
                    longPressTriggered = false
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    isPinching = false
                    if (isDragging) {
                        handleDragRelease()
                    }
                    isDragging = false
                    wasMultiTouch = false
                    longPressTriggered = false
                    tapCount = 0
                    tapActionRunnable?.let { handler.removeCallbacks(it) }
                    true
                }
                else -> false
            }
        }

        windowManager.addView(overlayView, layoutParams)
        startIdleBehaviors()

        phoneEventReceiver = com.devenlucaz.doscom.events.PhoneEventReceiver(idleEngine) { onArrived ->
            val bounds = getWanderBounds()
            val floorY = bounds.floorY
            if ((floorY - layoutParams.y) > 20f * resources.displayMetrics.density) {
                wanderEngine.walkTo(destX = layoutParams.x, destY = floorY) {
                    onArrived()
                }
            } else {
                onArrived()
            }
        }
        phoneEventReceiver.register(this)

        appContextWatcher = com.devenlucaz.doscom.events.AppContextWatcher(this)
        appContextWatcher.setPaused(initialMode == CompanionMode.ALIVE)
        appContextWatcher.start()

        timeReactionEngine = com.devenlucaz.doscom.events.TimeReactionEngine(this, idleEngine, windowManager)
        timeReactionEngine.start()
    }

    private fun updateForegroundNotification() {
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
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }

        val currentMode = ModeManager.getMode(this)
        val modeStr = when (currentMode) {
            CompanionMode.ALIVE -> "ALIVE"
            CompanionMode.AWAKE -> "AWAKE"
            CompanionMode.AWARE -> "AWARE"
        }

        val builder = NotificationCompat.Builder(this, channelId)
            .setContentTitle("DosCom is running ($modeStr)")
            .setContentText("Your cosmic companion is active")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)

        val settingsIntent = Intent(this, com.devenlucaz.doscom.settings.SettingsActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val settingsPendingIntent = PendingIntent.getActivity(
            this, 0, settingsIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        builder.addAction(0, "Settings", settingsPendingIntent)

        if (currentGhostMode == 2) {
            val disableGhostIntent = Intent(this, CompanionOverlayService::class.java).apply {
                action = "ACTION_DISABLE_GHOST_MODE"
            }
            val disableGhostPendingIntent = PendingIntent.getService(
                this, 1, disableGhostIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val disableGhostAction = NotificationCompat.Action.Builder(
                0, "Disable Ghost Mode", disableGhostPendingIntent
            ).build()
            builder.addAction(disableGhostAction)
        }

        val stopIntent = Intent(this, CompanionOverlayService::class.java).apply {
            action = "ACTION_STOP"
        }
        val stopPendingIntent = PendingIntent.getService(
            this, 2, stopIntent,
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
                    startForeground(1, notification, fgType)
                } catch (_: SecurityException) {
                    startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
                }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && ScreenshotHelper.hasPermission()) {
                try {
                    startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
                } catch (_: SecurityException) {
                    startForeground(1, notification)
                }
            } else {
                startForeground(1, notification)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
        MimeEngine.cancel()
        RoutineEngine.stopAll()
        ToyBoxSystem.cancelAll()
        try { LocalBroadcastManager.getInstance(this).unregisterReceiver(notificationReceiver) } catch (e: Exception) { e.printStackTrace() }
        try { LocalBroadcastManager.getInstance(this).unregisterReceiver(appCategoryReceiver) } catch (e: Exception) { e.printStackTrace() }
        try { LocalBroadcastManager.getInstance(this).unregisterReceiver(reactionReceiver) } catch (e: Exception) { e.printStackTrace() }
        try { LocalBroadcastManager.getInstance(this).unregisterReceiver(repeatReceiver) } catch (e: Exception) { e.printStackTrace() }
        try { if (::phoneEventReceiver.isInitialized) phoneEventReceiver.unregister(this) } catch (e: Exception) { e.printStackTrace() }
        try { if (::appContextWatcher.isInitialized) appContextWatcher.stop() } catch (e: Exception) { e.printStackTrace() }
        try { if (::timeReactionEngine.isInitialized) timeReactionEngine.stop() } catch (e: Exception) { e.printStackTrace() }
        try { stopIdleBehaviors() } catch (e: Exception) { e.printStackTrace() }
        try { hideWallLadder(immediate = true) } catch (_: Exception) {}
        try { serviceScope.cancel() } catch (e: Exception) { e.printStackTrace() }
        try {
            if (::overlayView.isInitialized) {
                windowManager.removeView(overlayView)
                overlayView.release()
            }
            semiGhostView?.let { windowManager.removeView(it) }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun onBind(intent: Intent?): IBinder? {
        return null
    }

    private fun showWallLadder(wallX: Int, startY: Int, endY: Int, isLeftWall: Boolean) {
        hideWallLadder(immediate = true)
        if (!::windowManager.isInitialized || !::overlayView.isInitialized) return
        val density = resources.displayMetrics.density
        val fallbackSizePx = (160 * density).toInt()
        val viewW = if (overlayView.width > 0) overlayView.width else fallbackSizePx
        val viewH = if (overlayView.height > 0) overlayView.height else fallbackSizePx
        val bottomPad = getBottomVisualPadPx(viewH)
        val screenWidth = ScreenMetrics.getScreenWidth(this)

        val ladderTop = (startY + viewH / 2 - (36 * density).toInt()).coerceAtLeast(0)
        val ladderBottom = (endY + viewH - bottomPad).coerceAtLeast(ladderTop + (80 * density).toInt())
        val ladderW = (38 * density).toInt()
        val ladderH = ladderBottom - ladderTop

        val view = com.devenlucaz.doscom.ui.LadderOverlayView(this, isLeftWall)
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
            ladderView = view
            view.animate().alpha(1f).setDuration(180L).start()
        } catch (_: Exception) {
        }
    }

    private fun hideWallLadder(immediate: Boolean = false) {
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

    private fun snapToNearestEdge() {
        val screenWidth = ScreenMetrics.getScreenWidth(this)
        val fallbackSizePx = (160 * resources.displayMetrics.density).toInt()
        val viewW = if (::overlayView.isInitialized && overlayView.width > 0) overlayView.width else fallbackSizePx
        val edgeOffset = getHorizontalEdgeOffsetPx(viewW)
        val centerX = layoutParams.x + viewW / 2
        val targetX = if (centerX < screenWidth / 2) -edgeOffset else screenWidth - viewW + edgeOffset

        val animator = ValueAnimator.ofInt(layoutParams.x, targetX)
        animator.duration = 200
        animator.addUpdateListener { animation ->
            layoutParams.x = animation.animatedValue as Int
            try {
                updateRobotLayout()
            } catch (e: Exception) {
                // Ignore if view was removed
            }
        }
        animator.start()
    }

    fun triggerShakeReaction() {
        if (!::overlayView.isInitialized || !::layoutParams.isInitialized) return
        val screenWidth = ScreenMetrics.getScreenWidth(this)
        val viewW = if (overlayView.width > 0) overlayView.width else (160 * resources.displayMetrics.density).toInt()
        val edgeOffset = getHorizontalEdgeOffsetPx(viewW)
        val centerX = layoutParams.x + viewW / 2
        val isLeftEdge = centerX < screenWidth / 2
        val targetX = if (isLeftEdge) -edgeOffset else screenWidth - viewW + edgeOffset

        val animator = ValueAnimator.ofInt(layoutParams.x, targetX)
        animator.duration = 200
        animator.addUpdateListener { animation ->
            layoutParams.x = animation.animatedValue as Int
            try { updateRobotLayout() } catch (_: Exception) {}
        }
        animator.start()

        RoutineEngine.interruptCurrentActivity(this, wanderEngine, idleEngine, scheduleNext = false)
        idleEngine.targetState.bodyRotationY = 0f
        idleEngine.targetState.antennaGlow = 1.45f
        idleEngine.targetState.animationName = "Dodge_Backward"
        idleEngine.targetState.animationPlayOnce = true
        scheduleResetToIdle(700, scheduleNextWander = true)
    }

    private fun handleDragRelease() {
        idleEngine.targetState.bodyRotationY = 0f
        idleEngine.targetState.animationName = "Jump_Land"
        idleEngine.targetState.animationPlayOnce = true
        scheduleResetToIdle(750, scheduleNextWander = true)
        snapToNearestEdge()

        HomeCornerSystem.recordIdlePosition(this, layoutParams.x, layoutParams.y)
        val now = System.currentTimeMillis()
        val wasQuickDismiss = (now - RoutineEngine.lastActivityStartedMs) < 15_000L || (now - lastAppReactionMs) < 15_000L
        if (wasQuickDismiss) {
            val cat = BrainInput.lastAppCategory
            val wasQuietAlready = AppPreferenceMemory.shouldBeQuiet(cat)
            AppPreferenceMemory.recordShooDismiss(this, cat)
            if (!wasQuietAlready && AppPreferenceMemory.shouldBeQuiet(cat)) {
                if (currentGhostMode == 0 && ::overlayView.isInitialized) {
                    overlayView.alpha = 0.72f
                }
                if (ModeManager.getMode(this) != CompanionMode.ALIVE) {
                    val label = if (::appContextWatcher.isInitialized) appContextWatcher.lastAppLabel else "this app"
                    showSpeechBubble("Okay, I'll stay quiet in $label 🤫", layoutParams.x, layoutParams.y)
                }
            }
        }
    }

    private fun updateRobotLayout() {
        try {
            windowManager.updateViewLayout(overlayView, layoutParams)
            if (semiGhostView != null && semiGhostLayoutParams != null) {
                val sizePx = (60 * resources.displayMetrics.density).toInt()
                val centerX = layoutParams.x + overlayView.width / 2
                val centerY = layoutParams.y + overlayView.height / 2
                semiGhostLayoutParams!!.x = centerX - sizePx / 2
                semiGhostLayoutParams!!.y = centerY - sizePx / 2
                windowManager.updateViewLayout(semiGhostView, semiGhostLayoutParams)
            }
        } catch (e: Exception) {}
    }

    private fun setupSemiGhostView() {
        val sizePx = (60 * resources.displayMetrics.density).toInt()
        semiGhostView = View(this).apply {
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
        }
        
        val centerX = layoutParams.x + overlayView.width / 2
        val centerY = layoutParams.y + overlayView.height / 2

        semiGhostLayoutParams = WindowManager.LayoutParams(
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

        semiGhostView?.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    touchDownRunnable = Runnable {
                        updateGhostMode(0) // Interactive
                        idleEngine.targetState.animationName = "Waving"
                        idleEngine.targetState.animationPlayOnce = true
                        scheduleResetToIdle(2000)

                        handler.postDelayed({
                            if (currentGhostMode == 1) {
                                updateGhostMode(1)
                            }
                        }, 10000)
                    }
                    handler.postDelayed(touchDownRunnable!!, 1000)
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
            windowManager.addView(semiGhostView, semiGhostLayoutParams)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun updateGhostMode(mode: Int) {
        if (!::windowManager.isInitialized || !::overlayView.isInitialized || !::layoutParams.isInitialized) return
        
        semiGhostView?.let {
            try { windowManager.removeView(it) } catch (e: Exception) {}
            semiGhostView = null
        }

        when (mode) {
            0 -> { // Interactive
                layoutParams.flags = layoutParams.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
                overlayView.alpha = 1.0f
            }
            1 -> { // Semi-Ghost
                layoutParams.flags = layoutParams.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                overlayView.alpha = 0.6f
                setupSemiGhostView()
            }
            2 -> { // Full Ghost
                layoutParams.flags = layoutParams.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                overlayView.alpha = 0.3f
            }
        }
        updateRobotLayout()
    }

    private fun startIdleBehaviors() {
        idleEngine.start()
        wanderEngine.start()
    }

    private fun stopIdleBehaviors() {
        idleEngine.stop()
        wanderEngine.stop()
    }



    fun showSpeechBubble(text: String, dosComX: Int, dosComY: Int, onClick: (() -> Unit)? = null) {
        val speechBubble = com.devenlucaz.doscom.ui.SpeechBubble(this)
        speechBubble.setText(text)
        speechBubble.onBubbleClick = onClick

        val bubbleFlags = if (onClick != null) {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        } else {
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            bubbleFlags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }

        val density = resources.displayMetrics.density
        val screenHeight = ScreenMetrics.getScreenHeight(this)
        val screenWidth = ScreenMetrics.getScreenWidth(this)
        val fallbackSizePx = (160 * density).toInt()
        val viewW = if (::overlayView.isInitialized && overlayView.width > 0) overlayView.width else fallbackSizePx
        val visualCenterX = dosComX + viewW / 2
        val visualCenterY = dosComY + viewW / 2
        val visualHalfH = (getVisualHeightPx(viewW) * 0.5f).toInt()
        val estBubbleWidthPx = (228 * density).toInt()
        val estBubbleHeightPx = (72 * density).toInt()

        params.x = max((8 * density).toInt(), min(visualCenterX - estBubbleWidthPx / 2, screenWidth - estBubbleWidthPx - (8 * density).toInt()))
        val isAbove = visualCenterY > screenHeight / 2
        speechBubble.setDirection(isAbove)

        if (isAbove) {
            params.y = max(0, visualCenterY - visualHalfH - estBubbleHeightPx)
        } else {
            params.y = max(0, visualCenterY + visualHalfH + (6 * density).toInt())
        }

        try {
            windowManager.addView(speechBubble, params)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun showConfirmRing(x: Int, y: Int, onComplete: () -> Unit = {}) {
        val sizePx = (100 * resources.displayMetrics.density).toInt()
        val ringView = com.devenlucaz.doscom.ui.ConfirmRing(this, windowManager, onComplete)

        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            this.x = x - sizePx / 2
            this.y = y - sizePx / 2
        }

        try {
            windowManager.addView(ringView, params)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun showChatInput() {
        val chatOverlay = com.devenlucaz.doscom.ui.ChatInputOverlay(
            this,
            windowManager,
            lastScreenshot,
            onQuerySubmitted = { query, screenshot ->
                handleQuery(query, screenshot)
            },
            onClose = {
                // Restore flags when dismissed
                layoutParams.flags = layoutParams.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                updateRobotLayout()
                idleEngine.interact()
                
                handler.postDelayed({
                    idleEngine.targetState.mouthExpression = 0
                    idleEngine.targetState.leftArmAngle = 0f
                    idleEngine.targetState.bodyOffsetY = 0f
                }, 2000)
            },
            onVoiceStart = {
                idleEngine.interact()
                idleEngine.targetState.mouthExpression = 1 // LISTEN
            },
            onVoiceError = {
                showSpeechBubble("Couldn't hear that, try typing?", layoutParams.x, layoutParams.y)
                idleEngine.interact()
                idleEngine.targetState.mouthExpression = 0
                idleEngine.targetState.leftArmAngle = 0f
                idleEngine.targetState.bodyOffsetY = 0f
            }
        )

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        )

        try {
            windowManager.addView(chatOverlay, params)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun handleQuery(query: String, screenshot: Bitmap?) {
        val currentMode = ModeManager.getMode(this)
        BrainInput.recordInteraction()
        PersonalityGrowth.record(PersonalityEvent.CHAT_INITIATED, this)
        idleEngine.interact()
        layoutParams.flags = layoutParams.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        updateRobotLayout()

        MoodEngine.detectFromChat(query)?.let { mood ->
            MoodEngine.currentMood = mood
            MoodEngine.applyMoodToAnimation(idleEngine)
        }

        if (currentMode == CompanionMode.ALIVE) {
            showSpeechBubble("...", layoutParams.x, layoutParams.y)
            return
        }

        val qLower = query.lowercase().trim()
        val isLocateRequest = qLower.startsWith("find") || qLower.startsWith("where is") || qLower.startsWith("show me") || qLower.startsWith("locate")

        if (isLocateRequest) {
            // Locate request continues below
        } else {
            EmotionalMemory.recordPositive(this, 0.05f)
            showSpeechBubble("Hmm...", layoutParams.x, layoutParams.y)

            var screenCtx = ""
            var passScreenshot: Bitmap? = null
            if (currentMode == CompanionMode.AWARE) {
                screenCtx = ScreenReader.buildScreenContext(DosComAccessibilityService.instance)
                if (qLower.contains("can you see") || qLower.contains("look at this") || qLower.contains("show you") || qLower.contains("see this")) {
                    passScreenshot = screenshot
                }
            }

            val currentAppName = if (::appContextWatcher.isInitialized) appContextWatcher.lastAppLabel else "your phone"
            serviceScope.launch {
                val response = com.devenlucaz.doscom.ai.LocalSpeechEngine.speak(
                    trigger = query,
                    screenContext = screenCtx,
                    history = conversationHistory,
                    mood = MoodEngine.currentMood,
                    appName = currentAppName,
                    sessionMinutes = getSessionMinutes(),
                    screenshot = passScreenshot,
                    context = this@CompanionOverlayService
                )

                withContext(Dispatchers.Main) {
                    showSpeechBubble(response, layoutParams.x, layoutParams.y)
                    conversationHistory.addMessage("user", query)
                    conversationHistory.addMessage("model", response)
                }
            }
            return
        }

        showSpeechBubble("Let me look...", layoutParams.x, layoutParams.y)

        serviceScope.launch {
            val accessibilityService = DosComAccessibilityService.instance
            val charSizePx = (80 * resources.displayMetrics.density).toInt()
            
            val target = ScreenReader.findTarget(
                this@CompanionOverlayService,
                query,
                accessibilityService,
                screenshot,
                charSizePx
            )

            withContext(Dispatchers.Main) {
                if (target == null) {
                    showSpeechBubble("👀 not there...", layoutParams.x, layoutParams.y)
                    idleEngine.targetState.bodyRotation = 15f
                    handler.postDelayed({
                        idleEngine.targetState.bodyRotation = -15f
                        handler.postDelayed({
                            idleEngine.targetState.bodyRotation = 0f
                        }, 150)
                    }, 150)
                } else {
                    val targetCenterX = target.x
                    val targetCenterY = target.y
                    
                    val density = resources.displayMetrics.density
                    val screenWidth = ScreenMetrics.getScreenWidth(this@CompanionOverlayService)
                    val screenHeight = ScreenMetrics.getScreenHeight(this@CompanionOverlayService)
                    val statusBarHeight = ScreenMetrics.getStatusBarHeight(this@CompanionOverlayService)

                    val targetWMY = target.y - statusBarHeight

                    val leftSpace = target.x - target.width / 2
                    val rightSpace = screenWidth - (target.x + target.width / 2)
                    val topSpace = targetWMY - target.height / 2
                    val bottomSpace = screenHeight - (targetWMY + target.height / 2)

                    var bestSide = "RIGHT"
                    var maxSpace = rightSpace
                    if (leftSpace > maxSpace) { maxSpace = leftSpace; bestSide = "LEFT" }
                    if (topSpace > maxSpace) { maxSpace = topSpace; bestSide = "TOP" }
                    if (bottomSpace > maxSpace) { maxSpace = bottomSpace; bestSide = "BOTTOM" }

                    val charSize = if (overlayView.width > 0) overlayView.width else (160 * density).toInt()
                    val visualH = getVisualHeightPx(charSize)
                    val visualHalfH = visualH * 0.5f
                    val visualHalfW = visualH * 0.28f
                    val gapPx = (8 * density).toInt()

                    var centerX = target.x.toFloat()
                    var centerY = targetWMY.toFloat()
                    var facingYaw = 0f

                    val targetLeft = target.x - target.width / 2
                    val targetRight = target.x + target.width / 2
                    val targetTop = targetWMY - target.height / 2
                    val targetBottom = targetWMY + target.height / 2

                    when (bestSide) {
                        "RIGHT" -> {
                            centerX = targetRight + gapPx + visualHalfW
                            centerY = targetWMY.toFloat()
                            facingYaw = -90f // Turn left toward the target element
                        }
                        "LEFT" -> {
                            centerX = targetLeft - gapPx - visualHalfW
                            centerY = targetWMY.toFloat()
                            facingYaw = 90f // Turn right toward the target element
                        }
                        "TOP" -> {
                            centerX = target.x.toFloat()
                            centerY = targetTop - gapPx - visualHalfH
                            facingYaw = 0f
                        }
                        "BOTTOM" -> {
                            centerX = target.x.toFloat()
                            centerY = targetBottom + gapPx + visualHalfH
                            facingYaw = 0f
                        }
                    }

                    val edgeOffset = getHorizontalEdgeOffsetPx(charSize)
                    val bottomPad = getBottomVisualPadPx(charSize)
                    var finalX = (centerX - charSize / 2f).roundToInt()
                    var finalY = (centerY - charSize / 2f).roundToInt()
                    finalX = max(-edgeOffset, min(finalX, screenWidth - charSize + edgeOffset))
                    finalY = max(-bottomPad, min(finalY, screenHeight - charSize - statusBarHeight + bottomPad))

                    showConfirmRing(targetCenterX, targetCenterY) {
                        val currentMood = com.devenlucaz.doscom.personality.MoodEngine.currentMood
                        val currentHour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)

                        val mimeType = com.devenlucaz.doscom.animation.MimeEngine.selectMime(
                            layoutParams.x.toFloat(), layoutParams.y.toFloat(),
                            finalX.toFloat(), finalY.toFloat(),
                            currentMood, currentHour
                        )

                        val fromPos = android.graphics.PointF(layoutParams.x.toFloat(), layoutParams.y.toFloat())
                        val toPos = android.graphics.PointF(finalX.toFloat(), finalY.toFloat())

                        idleEngine.targetState.bodyRotationY = if (toPos.x < fromPos.x) -90f else if (toPos.x > fromPos.x) 90f else 0f
                        idleEngine.targetState.animationName = "Running_A"
                        idleEngine.targetState.animationPlayOnce = false

                        com.devenlucaz.doscom.animation.MimeEngine.executeMime(
                            mimeType, fromPos, toPos, overlayView,
                            onUpdate = { cx, cy ->
                                layoutParams.x = cx.toInt()
                                layoutParams.y = cy.toInt()
                                updateRobotLayout()
                            },
                            onComplete = {
                                showSpeechBubble(target.explanation, finalX, finalY)
                                idleEngine.targetState.bodyRotationY = facingYaw
                                idleEngine.targetState.antennaGlow = 1.45f
                                idleEngine.targetState.animationName = "Interact"
                                idleEngine.targetState.animationPlayOnce = true
                                serviceScope.launch(Dispatchers.Main) {
                                    delay(1400)
                                    idleEngine.targetState.animationName = "Idle_A"
                                    idleEngine.targetState.animationPlayOnce = false
                                    delay(2600)
                                    idleEngine.targetState.bodyRotationY = 0f
                                    idleEngine.targetState.antennaGlow = 1f
                                    snapToNearestEdge()
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    private fun handleNotificationReaction(reactionType: String) {
        if (!::idleEngine.isInitialized || !::layoutParams.isInitialized) return
        if (idleEngine.isSleeping) return
        when (reactionType) {
            DosComNotificationListener.REACTION_WAVE -> {
                idleEngine.interact()
                idleEngine.targetState.bodyRotationY = 0f
                idleEngine.targetState.animationName = "Waving"
                idleEngine.targetState.animationPlayOnce = true
                scheduleResetToIdle(2200)
            }
            DosComNotificationListener.REACTION_WORRY -> {
                idleEngine.targetState.bodyRotationY = 0f
                idleEngine.targetState.antennaGlow = 0.55f
                idleEngine.targetState.animationName = "Hit_A"
                idleEngine.targetState.animationPlayOnce = true
                showSpeechBubble("Low battery!", layoutParams.x, layoutParams.y)
                scheduleResetToIdle(2500)
            }
            DosComNotificationListener.REACTION_HAPPY -> {
                idleEngine.interact()
                idleEngine.targetState.bodyRotationY = 0f
                idleEngine.targetState.antennaGlow = 1.45f
                idleEngine.targetState.animationName = "Cheering"
                idleEngine.targetState.animationPlayOnce = true
                scheduleResetToIdle(1800)
            }
        }
    }

    private fun handleAppCategoryReaction(categoryName: String) {
        if (!::idleEngine.isInitialized || !::layoutParams.isInitialized) return
        if (idleEngine.isSleeping) return
        val category = runCatching { AppCategory.valueOf(categoryName) }.getOrDefault(AppCategory.OTHER)
        BrainInput.recordAppSwitch(category)

        val mode = ModeManager.getMode(this)
        if (mode == CompanionMode.ALIVE) return

        RoutineEngine.interruptCurrentActivity(this, wanderEngine, idleEngine, scheduleNext = false)
        appReactionResetRunnable?.let { handler.removeCallbacks(it) }
        lastAppReactionMs = System.currentTimeMillis()

        // Learned Quiet Mode: stay subtle, semi-translucent & out of the way in shooed apps
        if (AppPreferenceMemory.shouldBeQuiet(category)) {
            if (currentGhostMode == 0 && ::overlayView.isInitialized) {
                overlayView.alpha = 0.72f
            }
            idleEngine.targetState.activeProp = PropType.NONE
            idleEngine.targetState.bodyRotationY = -15f
            idleEngine.targetState.antennaGlow = 0.65f
            idleEngine.targetState.animationName = "Sit_Floor_Idle"
            idleEngine.targetState.animationPlayOnce = false
            return
        } else if (currentGhostMode == 0 && ::overlayView.isInitialized && overlayView.alpha < 0.99f) {
            overlayView.alpha = 1.0f
        }

        var bubbleText: String? = null
        val animDuration = 5000L

        when (categoryName) {
            "MUSIC" -> {
                idleEngine.targetState.activeProp = PropType.BOOMBOX
                idleEngine.targetState.bodyRotationY = 0f
                idleEngine.targetState.antennaGlow = 1.35f
                idleEngine.targetState.animationName = "Cheering"
                idleEngine.targetState.animationPlayOnce = false
                bubbleText = "Ooh, what are we listening to? 🎵"
            }
            "CAMERA" -> {
                idleEngine.targetState.activeProp = PropType.NONE
                idleEngine.targetState.bodyRotationY = 0f
                idleEngine.targetState.animationName = "Waving"
                idleEngine.targetState.animationPlayOnce = true
                bubbleText = "Say cheese! 📸"
            }
            "MAPS" -> {
                idleEngine.targetState.activeProp = PropType.TREASURE_MAP
                idleEngine.targetState.bodyRotationY = -20f
                idleEngine.targetState.animationName = "Idle_B"
                idleEngine.targetState.animationPlayOnce = false
                bubbleText = "Where are we going? 🗺️"
            }
            "CALCULATOR" -> {
                idleEngine.targetState.activeProp = PropType.ABACUS
                idleEngine.targetState.bodyRotationY = -20f
                idleEngine.targetState.animationName = "Working_B"
                idleEngine.targetState.animationPlayOnce = false
                bubbleText = "Let me double check the math... 🧮"
            }
            "GAMING" -> {
                idleEngine.targetState.activeProp = PropType.NONE
                idleEngine.targetState.bodyRotationY = 0f
                idleEngine.targetState.antennaGlow = 1.5f
                idleEngine.targetState.animationName = "Ranged_Magic_Spellcasting"
                idleEngine.targetState.animationPlayOnce = true
                bubbleText = "Are we winning? 🎮"
            }
            "SOCIAL" -> {
                idleEngine.targetState.activeProp = PropType.TINY_CAKE
                idleEngine.targetState.bodyRotationY = -20f
                idleEngine.targetState.animationName = "Sit_Floor_Idle"
                idleEngine.targetState.animationPlayOnce = false
                bubbleText = "Whatcha watching? 👀"
            }
            else -> {
                idleEngine.targetState.activeProp = PropType.NONE
                idleEngine.targetState.bodyRotationY = 0f
                idleEngine.targetState.antennaGlow = 1f
                idleEngine.targetState.animationName = "Idle_A"
                idleEngine.targetState.animationPlayOnce = false
            }
        }

        if (mode == CompanionMode.AWARE && bubbleText != null) {
            showSpeechBubble(bubbleText, layoutParams.x, layoutParams.y)
        }

        if (idleEngine.targetState.animationName != "Idle_A") {
            val resetDelay = if (categoryName == "GAMING") 1200L else animDuration
            val resetRunnable = Runnable {
                if (idleEngine.isSleeping) return@Runnable
                idleEngine.targetState.activeProp = PropType.NONE
                idleEngine.targetState.bodyRotationY = 0f
                idleEngine.targetState.antennaGlow = 1f
                idleEngine.targetState.animationName = "Idle_A"
                idleEngine.targetState.animationPlayOnce = false
                wanderEngine.scheduleWander()
            }
            appReactionResetRunnable = resetRunnable
            handler.postDelayed(resetRunnable, resetDelay)
        }
    }
}
