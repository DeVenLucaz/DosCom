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
import android.view.VelocityTracker
import android.view.View
import android.view.WindowManager
import android.view.Choreographer
import androidx.core.app.NotificationCompat
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import com.devenlucaz.doscom.R
import com.devenlucaz.doscom.animation.ClimbEngine
import com.devenlucaz.doscom.animation.IdleAnimationEngine
import com.devenlucaz.doscom.animation.MimeEngine
import com.devenlucaz.doscom.animation.RoutineEngine
import com.devenlucaz.doscom.animation.ShimejiPhysics
import com.devenlucaz.doscom.animation.WanderBounds
import com.devenlucaz.doscom.animation.WanderEngine
import com.devenlucaz.doscom.audio.SoundChirpEngine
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
import com.devenlucaz.doscom.systems.Discovery
import com.devenlucaz.doscom.systems.HomeCornerSystem
import com.devenlucaz.doscom.systems.ToddlerGrowthStage
import com.devenlucaz.doscom.systems.ToyBoxSystem
import com.devenlucaz.doscom.ui.PeekABooOverlayView
import com.devenlucaz.doscom.ui.ScreenFxOverlayView
import com.devenlucaz.doscom.utils.HapticFeedbackHelper
import com.devenlucaz.doscom.utils.ScreenMetrics
import com.devenlucaz.doscom.utils.ScreenshotHelper
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.random.Random
import com.devenlucaz.doscom.vernux.ActionContext
import com.devenlucaz.doscom.vernux.ActionSafetyShield
import com.devenlucaz.doscom.vernux.DosComIntentCatalog
import com.devenlucaz.doscom.vernux.IntentDomain
import com.devenlucaz.doscom.vernux.IntentPattern
import com.devenlucaz.doscom.vernux.OfflineMathEvaluator
import com.devenlucaz.doscom.vernux.VernuxActionExecutor
import com.devenlucaz.doscom.vernux.VernuxDecision
import com.devenlucaz.doscom.vernux.VernuxResponseFormatter
import com.devenlucaz.doscom.vernux.VernuxStore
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
    private var fxOverlayView: ScreenFxOverlayView? = null
    private var peekOverlayView: PeekABooOverlayView? = null
    private var twinView: CompanionRenderer? = null
    private var chaseStripView: View? = null
    private var velocityTracker: VelocityTracker? = null
    private var activePhysicsState: ShimejiPhysics.PhysicsState? = null
    private var physicsLastFrameNanos: Long = 0L
    private var isPhysicsActive: Boolean = false
    private var isPerchingOnLedge: Boolean = false
    private var isClingingToWallOrCeiling: Boolean = false
    private var lastHeadpatMs: Long = 0L
    private var lastChirpAppNotifMs: Long = 0L
    private var lastTwinSpawnMs: Long = 0L
    private var peekTimeoutRunnable: Runnable? = null
    private var twinDismissRunnable: Runnable? = null
    private var chaseDismissRunnable: Runnable? = null
    private var clingReleaseRunnable: Runnable? = null
    private var pendingDiscoveryPocketRunnable: Runnable? = null
    private var pendingShowDiscovery: Discovery? = null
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

    private data class PendingVernuxAction(
        val pattern: IntentPattern,
        val params: Map<String, String>,
        val originalQuery: String,
        val screenshot: Bitmap?,
        val createdAtMs: Long = System.currentTimeMillis()
    )

    private data class PendingVernuxSuggestion(
        val originalQuery: String,
        val candidates: List<IntentPattern>,
        val screenshot: Bitmap?,
        val createdAtMs: Long = System.currentTimeMillis()
    )

    @Volatile private var pendingAction: PendingVernuxAction? = null
    @Volatile private var pendingSuggestion: PendingVernuxSuggestion? = null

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
        SoundChirpEngine.isSilentContext = silent
        HapticFeedbackHelper.isSilentContext = silent
        if (::wanderEngine.isInitialized) {
            wanderEngine.isSilentMode = silent
        }
        applyEffectiveAnimSpeed()
    }

    private fun currentGrowthStage(): ToddlerGrowthStage.Stage {
        val days = runCatching {
            ChronoUnit.DAYS.between(BirthdaySystem.getInstallDate(this), LocalDate.now()).coerceAtLeast(0L)
        }.getOrDefault(0L)
        return ToddlerGrowthStage.evaluateStage(
            daysSinceInstall = days,
            brainLessons = BrainManager.brain.totalLearnSteps,
            learnedPhrases = VernuxStore.phraseMemory.size()
        )
    }

    private fun isQuietNow(): Boolean =
        isSilentMode || AppPreferenceMemory.shouldBeQuiet(BrainInput.lastAppCategory)

    private fun syncAudioQuietFlag() {
        val q = isQuietNow()
        SoundChirpEngine.isSilentContext = q
        HapticFeedbackHelper.isSilentContext = q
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
            VernuxStore.warmup(this)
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
            serviceScope.launch {
                settingsRepo.chirpsEnabled.collect { enabled ->
                    SoundChirpEngine.chirpsEnabled = enabled
                }
            }
            serviceScope.launch {
                settingsRepo.hapticsEnabled.collect { enabled ->
                    HapticFeedbackHelper.hapticsEnabled = enabled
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
            },
            onFootstep = { stepX, stepY ->
                if (!isQuietNow()) {
                    val viewW = if (::overlayView.isInitialized && overlayView.width > 0) overlayView.width else (160 * density).toInt()
                    val viewH = if (::overlayView.isInitialized && overlayView.height > 0) overlayView.height else viewW
                    val footY = stepY + viewH - getBottomVisualPadPx(viewH) - (4 * density)
                    fxOverlayView?.addFootprint(stepX + viewW * 0.5f, footY, modeToAntennaColor(ModeManager.getMode(this@CompanionOverlayService)))
                }
            },
            onLadderRung = {
                syncAudioQuietFlag()
                HapticFeedbackHelper.ladderRung(this@CompanionOverlayService)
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
                        showDiscoveryShowAndTell(discovery)
                    }
                }
                // Rare playful easter eggs when energetic & unmuted
                maybeTriggerPlayfulEasterEgg()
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
        var headpatAccumPx = 0f
        var headpatTriggeredThisTouch = false
        var lastPatX = 0f
        var lastPatY = 0f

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
                    cancelPhysicsThrow()
                    dismissPeekABoo(popBack = false)
                    initialX = layoutParams.x
                    initialY = layoutParams.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    lastDragX = event.rawX
                    lastDragY = event.rawY
                    lastPatX = event.rawX
                    lastPatY = event.rawY
                    headpatAccumPx = 0f
                    headpatTriggeredThisTouch = false
                    lastDragTimeMs = System.currentTimeMillis()
                    velocityTracker?.recycle()
                    velocityTracker = VelocityTracker.obtain().apply { addMovement(event) }
                    isDragging = false
                    wasMultiTouch = false
                    longPressTriggered = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    velocityTracker?.addMovement(event)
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

                    // Tactile Headpat detection: gentle rubs in the top 45% of DosCom without dragging away
                    if (!isDragging && !longPressTriggered && view.height > 0 && event.y < view.height * 0.45f) {
                        val stepPat = hypot((event.rawX - lastPatX).toDouble(), (event.rawY - lastPatY).toDouble()).toFloat()
                        lastPatX = event.rawX
                        lastPatY = event.rawY
                        if (abs(deltaX) <= (38 * density) && abs(deltaY) <= (38 * density)) {
                            headpatAccumPx += stepPat
                            if (headpatAccumPx >= 36f * density && !headpatTriggeredThisTouch) {
                                headpatTriggeredThisTouch = true
                                tapActionRunnable?.let { handler.removeCallbacks(it) }
                                tapCount = 0
                                triggerHeadpatReaction()
                            }
                            if (headpatTriggeredThisTouch) return@setOnTouchListener true
                        }
                    }

                    if (!headpatTriggeredThisTouch && (abs(deltaX) > 10 || abs(deltaY) > 10)) {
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
                    var releaseVx = 0f
                    var releaseVy = 0f
                    velocityTracker?.let { vt ->
                        vt.addMovement(event)
                        val maxSpeed = 2800f * density
                        vt.computeCurrentVelocity(1000, maxSpeed)
                        releaseVx = ShimejiPhysics.clampVelocity(vt.xVelocity, maxSpeed)
                        releaseVy = ShimejiPhysics.clampVelocity(vt.yVelocity, maxSpeed)
                        vt.recycle()
                    }
                    velocityTracker = null
                    if (isDragging) {
                        handleDragRelease(releaseVx, releaseVy)
                    } else if (!wasMultiTouch && !longPressTriggered && !headpatTriggeredThisTouch) {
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
                    headpatTriggeredThisTouch = false
                    headpatAccumPx = 0f
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    isPinching = false
                    velocityTracker?.recycle()
                    velocityTracker = null
                    if (isDragging) {
                        handleDragRelease(0f, 0f)
                    }
                    isDragging = false
                    wasMultiTouch = false
                    longPressTriggered = false
                    headpatTriggeredThisTouch = false
                    headpatAccumPx = 0f
                    tapCount = 0
                    tapActionRunnable?.let { handler.removeCallbacks(it) }
                    true
                }
                else -> false
            }
        }

        windowManager.addView(overlayView, layoutParams)
        setupFxOverlay()
        startIdleBehaviors()

        phoneEventReceiver = com.devenlucaz.doscom.events.PhoneEventReceiver(
            engine = idleEngine,
            onWalkToBottom = { onArrived ->
                val bounds = getWanderBounds()
                val floorY = bounds.floorY
                if ((floorY - layoutParams.y) > 20f * resources.displayMetrics.density) {
                    wanderEngine.walkTo(destX = layoutParams.x, destY = floorY) {
                        onArrived()
                    }
                } else {
                    onArrived()
                }
            },
            onComfortSignal = { signal ->
                if (ModeManager.getMode(this@CompanionOverlayService) != CompanionMode.ALIVE && !isQuietNow()) {
                    val stage = currentGrowthStage()
                    when (signal) {
                        "charging" -> {
                            syncAudioQuietFlag()
                            SoundChirpEngine.play(this@CompanionOverlayService, SoundChirpEngine.Chirp.HAPPY)
                            showSpeechBubble(ToddlerGrowthStage.chargingMessage(stage), layoutParams.x, layoutParams.y)
                        }
                        "low_battery" -> {
                            showSpeechBubble(ToddlerGrowthStage.lowBatteryMessage(stage), layoutParams.x, layoutParams.y)
                        }
                        "screen_on" -> {
                            val idleGapMs = System.currentTimeMillis() - BrainInput.lastInteractionTimeMs
                            if (idleGapMs > 20 * 60 * 1000L && !idleEngine.isSleeping) {
                                BrainInput.recordInteraction()
                                showSpeechBubble(ToddlerGrowthStage.longIdleWaveMessage(stage), layoutParams.x, layoutParams.y)
                            } else if (BirthdaySystem.isUserBirthday(this@CompanionOverlayService) || BirthdaySystem.isDosComBirthday(this@CompanionOverlayService)) {
                                spawnBuddyTwin(20_000L)
                            }
                        }
                    }
                }
            }
        )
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
        try { cancelPhysicsThrow() } catch (_: Exception) {}
        try { dismissPeekABoo(popBack = false) } catch (_: Exception) {}
        try { dismissBuddyTwin(withBurst = false) } catch (_: Exception) {}
        try { stopChaseMyFinger() } catch (_: Exception) {}
        try { velocityTracker?.recycle(); velocityTracker = null } catch (_: Exception) {}
        try { hideWallLadder(immediate = true) } catch (_: Exception) {}
        try { serviceScope.cancel() } catch (e: Exception) { e.printStackTrace() }
        try {
            fxOverlayView?.let { windowManager.removeView(it) }
            fxOverlayView = null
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

    private fun setupFxOverlay() {
        if (fxOverlayView != null || !::windowManager.isInitialized) return
        val fx = ScreenFxOverlayView(this)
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

    private fun triggerHeadpatReaction() {
        val now = System.currentTimeMillis()
        if (now - lastHeadpatMs < 1400L) return
        lastHeadpatMs = now
        syncAudioQuietFlag()
        BrainInput.recordInteraction()
        idleEngine.interact()
        PersonalityGrowth.record(PersonalityEvent.TOY_PLAYED, this)
        EmotionalMemory.recordPositive(this, 0.18f)
        HapticFeedbackHelper.headpat(this)
        SoundChirpEngine.play(this, SoundChirpEngine.Chirp.HEADPAT)

        val viewW = if (::overlayView.isInitialized && overlayView.width > 0) overlayView.width else (160 * resources.displayMetrics.density).toInt()
        val viewH = if (::overlayView.isInitialized && overlayView.height > 0) overlayView.height else viewW
        fxOverlayView?.burstHeartsAndSparkles(
            layoutParams.x + viewW * 0.5f,
            layoutParams.y + viewH * 0.35f,
            includeHearts = true
        )

        idleEngine.targetState.bodyRotationY = 0f
        idleEngine.targetState.antennaGlow = 1.65f
        idleEngine.targetState.animationName = "Cheering"
        idleEngine.targetState.animationPlayOnce = true
        if (ModeManager.getMode(this) != CompanionMode.ALIVE && !isQuietNow()) {
            showSpeechBubble(ToddlerGrowthStage.headpatReaction(currentGrowthStage()), layoutParams.x, layoutParams.y)
        }
        scheduleResetToIdle(1700L, scheduleNextWander = true)
    }

    private fun showDiscoveryShowAndTell(discovery: Discovery) {
        pendingDiscoveryPocketRunnable?.let { handler.removeCallbacks(it) }
        pendingShowDiscovery = discovery
        syncAudioQuietFlag()
        SoundChirpEngine.play(this, SoundChirpEngine.Chirp.HAPPY)
        idleEngine.targetState.activeProp = discovery.prop
        idleEngine.targetState.bodyRotationY = 0f
        idleEngine.targetState.antennaGlow = 1.5f
        idleEngine.targetState.animationName = "Cheering"
        idleEngine.targetState.animationPlayOnce = true

        val msg = ToddlerGrowthStage.discoveryShowAndTell(currentGrowthStage(), discovery.emoji, discovery.name)
        showSpeechBubble(msg, layoutParams.x, layoutParams.y, autoDismissMs = 10_000L) {
            if (pendingShowDiscovery === discovery) {
                pendingShowDiscovery = null
                pendingDiscoveryPocketRunnable?.let { handler.removeCallbacks(it) }
                EmotionalMemory.recordPositive(this, 0.2f)
                HapticFeedbackHelper.headpat(this)
                SoundChirpEngine.play(this, SoundChirpEngine.Chirp.HEADPAT)
                val viewW = if (overlayView.width > 0) overlayView.width else (160 * resources.displayMetrics.density).toInt()
                fxOverlayView?.burstHeartsAndSparkles(layoutParams.x + viewW * 0.5f, layoutParams.y + viewW * 0.4f, includeHearts = true)
                idleEngine.targetState.activeProp = PropType.NONE
                showSpeechBubble("Yay! Kept in ToyBox! ${discovery.emoji}", layoutParams.x, layoutParams.y)
                scheduleResetToIdle(1400L, scheduleNextWander = true)
            }
        }
        val pocket = Runnable {
            if (pendingShowDiscovery === discovery) {
                pendingShowDiscovery = null
                if (!idleEngine.isSleeping) idleEngine.targetState.activeProp = PropType.NONE
            }
        }
        pendingDiscoveryPocketRunnable = pocket
        handler.postDelayed(pocket, 18_000L)
    }

    private fun maybeTriggerPlayfulEasterEgg() {
        if (idleEngine.isSleeping || isQuietNow() || isPhysicsActive || peekOverlayView != null || twinView != null) return
        val isPlayfulMood = MoodEngine.currentMood == com.devenlucaz.doscom.personality.UserMood.HYPED ||
            MoodEngine.currentMood == com.devenlucaz.doscom.personality.UserMood.SILLY
        val roll = Random.nextFloat()
        if ((BirthdaySystem.isUserBirthday(this) || BirthdaySystem.isDosComBirthday(this) || isPlayfulMood) &&
            roll < 0.06f && (System.currentTimeMillis() - lastTwinSpawnMs) > 20 * 60 * 1000L
        ) {
            spawnBuddyTwin(20_000L)
        } else if (roll > 0.94f && ModeManager.getMode(this) != CompanionMode.ALIVE) {
            startPeekABoo()
        }
    }

    private fun startPeekABoo() {
        if (peekOverlayView != null || !::overlayView.isInitialized || !::windowManager.isInitialized) return
        val density = resources.displayMetrics.density
        val screenW = ScreenMetrics.getScreenWidth(this)
        val viewW = if (overlayView.width > 0) overlayView.width else (160 * density).toInt()
        val isLeft = (layoutParams.x + viewW / 2) < screenW / 2
        val peekW = (34 * density).toInt()
        val peekH = (64 * density).toInt()
        val peekY = (layoutParams.y + viewW / 2 - peekH / 2).coerceIn((60 * density).toInt(), (ScreenMetrics.getScreenHeight(this) - peekH - (80 * density).toInt()))

        val peek = PeekABooOverlayView(this, isLeft, modeToAntennaColor(ModeManager.getMode(this)))
        val params = WindowManager.LayoutParams(
            peekW,
            peekH,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = if (isLeft) 0 else screenW - peekW
            y = peekY
        }

        peek.setOnClickListener {
            syncAudioQuietFlag()
            HapticFeedbackHelper.peek(this)
            SoundChirpEngine.play(this, SoundChirpEngine.Chirp.HAPPY)
            dismissPeekABoo(popBack = true)
            fxOverlayView?.burstHeartsAndSparkles(
                layoutParams.x + viewW * 0.5f,
                layoutParams.y + viewW * 0.45f,
                includeHearts = false
            )
            showSpeechBubble("Peek-a-boo! You found me! 😄", layoutParams.x, layoutParams.y)
            idleEngine.targetState.animationName = "Cheering"
            idleEngine.targetState.animationPlayOnce = true
            scheduleResetToIdle(1700L, scheduleNextWander = true)
        }

        try {
            overlayView.visibility = View.INVISIBLE
            windowManager.addView(peek, params)
            peekOverlayView = peek
            syncAudioQuietFlag()
            SoundChirpEngine.play(this, SoundChirpEngine.Chirp.PEEK)
            peekTimeoutRunnable?.let { handler.removeCallbacks(it) }
            val timeout = Runnable { dismissPeekABoo(popBack = true) }
            peekTimeoutRunnable = timeout
            handler.postDelayed(timeout, 14_000L)
        } catch (_: Exception) {
            overlayView.visibility = View.VISIBLE
        }
    }

    private fun dismissPeekABoo(popBack: Boolean) {
        peekTimeoutRunnable?.let { handler.removeCallbacks(it) }
        peekTimeoutRunnable = null
        val peek = peekOverlayView
        peekOverlayView = null
        if (peek != null) {
            try { windowManager.removeView(peek) } catch (_: Exception) {}
        }
        if (popBack && ::overlayView.isInitialized) {
            overlayView.visibility = View.VISIBLE
        }
    }

    private fun spawnBuddyTwin(durationMs: Long = 20_000L) {
        if (twinView != null || !::windowManager.isInitialized || !::overlayView.isInitialized) return
        lastTwinSpawnMs = System.currentTimeMillis()
        val density = resources.displayMetrics.density
        val sizePx = (96 * density).toInt()
        val screenW = ScreenMetrics.getScreenWidth(this)
        val viewW = if (overlayView.width > 0) overlayView.width else (160 * density).toInt()
        val spawnRight = (layoutParams.x + viewW / 2) < screenW / 2
        val twinX = if (spawnRight) {
            (layoutParams.x + viewW - (24 * density).toInt()).coerceAtMost(screenW - sizePx)
        } else {
            (layoutParams.x - sizePx + (24 * density).toInt()).coerceAtLeast(0)
        }
        val twinY = (layoutParams.y + viewW - sizePx - (12 * density).toInt()).coerceAtLeast(0)

        val twin = CompanionRenderer(this).apply {
            renderMode = CompanionRenderer.RenderMode.SPRITE_2D
            antennaColor = Color.parseColor("#00F0FF")
            alpha = 0.85f
            state = com.devenlucaz.doscom.character.AnimationState(
                scale = 0.78f,
                animationName = "Cheering",
                antennaGlow = 1.45f
            )
        }
        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = twinX
            y = twinY
        }

        try {
            windowManager.addView(twin, params)
            twinView = twin
            fxOverlayView?.burstHeartsAndSparkles(twinX + sizePx * 0.5f, twinY + sizePx * 0.45f, includeHearts = false)
            syncAudioQuietFlag()
            SoundChirpEngine.play(this, SoundChirpEngine.Chirp.HAPPY)
            idleEngine.targetState.animationName = "Waving"
            idleEngine.targetState.animationPlayOnce = true
            twinDismissRunnable?.let { handler.removeCallbacks(it) }
            val dismiss = Runnable { dismissBuddyTwin(withBurst = true) }
            twinDismissRunnable = dismiss
            handler.postDelayed(dismiss, durationMs)
        } catch (_: Exception) {
            twin.release()
        }
    }

    private fun dismissBuddyTwin(withBurst: Boolean) {
        twinDismissRunnable?.let { handler.removeCallbacks(it) }
        twinDismissRunnable = null
        val twin = twinView ?: return
        twinView = null
        val loc = IntArray(2)
        if (withBurst) {
            twin.getLocationOnScreen(loc)
            fxOverlayView?.burstHeartsAndSparkles(loc[0] + twin.width * 0.5f, loc[1] + twin.height * 0.5f, includeHearts = false)
        }
        try {
            windowManager.removeView(twin)
            twin.release()
        } catch (_: Exception) {
        }
    }

    private fun startChaseMyFinger(durationMs: Long = 15_000L) {
        stopChaseMyFinger()
        val density = resources.displayMetrics.density
        val stripH = (170 * density).toInt()
        val strip = View(this).apply { setBackgroundColor(Color.TRANSPARENT) }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            stripH,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.START
        }
        strip.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_DOWN || event.actionMasked == MotionEvent.ACTION_MOVE) {
                val viewW = if (::overlayView.isInitialized && overlayView.width > 0) overlayView.width else (160 * density).toInt()
                val bounds = getWanderBounds()
                val targetX = (event.rawX - viewW / 2f).roundToInt().coerceIn(bounds.minX, bounds.maxX)
                fxOverlayView?.addFootprint(event.rawX, ScreenMetrics.getScreenHeight(this) - stripH + event.y, Color.parseColor("#FF6B9E"))
                wanderEngine.walkTo(targetX, bounds.floorY, animName = "Running_A", speedDp = 155f)
            }
            true
        }
        try {
            windowManager.addView(strip, params)
            chaseStripView = strip
            val done = Runnable {
                stopChaseMyFinger()
                if (!idleEngine.isSleeping) {
                    showSpeechBubble("Whew! Fun chase! 😄", layoutParams.x, layoutParams.y)
                }
            }
            chaseDismissRunnable = done
            handler.postDelayed(done, durationMs)
        } catch (_: Exception) {
        }
    }

    private fun stopChaseMyFinger() {
        chaseDismissRunnable?.let { handler.removeCallbacks(it) }
        chaseDismissRunnable = null
        val strip = chaseStripView ?: return
        chaseStripView = null
        try { windowManager.removeView(strip) } catch (_: Exception) {}
    }

    private val physicsFrameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!isPhysicsActive || !::overlayView.isInitialized || !::layoutParams.isInitialized) return
            val state = activePhysicsState ?: return
            val density = resources.displayMetrics.density
            val dtSec = if (physicsLastFrameNanos == 0L) 1f / 60f else ((frameTimeNanos - physicsLastFrameNanos) / 1_000_000_000f)
            physicsLastFrameNanos = frameTimeNanos

            val wanderBounds = getWanderBounds()
            val fallbackSize = (160 * density).toInt()
            val viewW = if (overlayView.width > 0) overlayView.width else fallbackSize
            val viewH = if (overlayView.height > 0) overlayView.height else fallbackSize
            val bottomPad = getBottomVisualPadPx(viewH)
            val bounds = ShimejiPhysics.Bounds(
                minX = wanderBounds.minX,
                maxX = wanderBounds.maxX,
                minY = -bottomPad,
                floorY = wanderBounds.floorY
            )
            val ledges = if (ModeManager.getMode(this@CompanionOverlayService) == CompanionMode.AWARE) {
                cachedPhysicsLedges
            } else emptyList()

            val evt = ShimejiPhysics.step(
                state = state,
                bounds = bounds,
                dtSec = dtSec,
                gravityPxPerSec2 = 1950f * density,
                wallClingSpeedPx = 620f * density,
                ceilingClingSpeedPx = 760f * density,
                ledges = ledges,
                footAnchorOffsetPx = viewH - bottomPad,
                centerAnchorOffsetX = viewW / 2
            )

            layoutParams.x = state.x.roundToInt()
            layoutParams.y = state.y.roundToInt()
            idleEngine.targetState.bodyRotation = state.rotationDeg
            updateRobotLayout()

            syncAudioQuietFlag()
            if (evt.bonkedEdge) {
                HapticFeedbackHelper.bonk(this@CompanionOverlayService)
                SoundChirpEngine.play(this@CompanionOverlayService, SoundChirpEngine.Chirp.BONK)
            } else if (evt.bouncedFloor && !evt.finished) {
                HapticFeedbackHelper.bounce(this@CompanionOverlayService)
                SoundChirpEngine.play(this@CompanionOverlayService, SoundChirpEngine.Chirp.BOUNCE)
            }

            if (evt.finished) {
                isPhysicsActive = false
                activePhysicsState = null
                onPhysicsLanding(evt.landing, wasHardBonk = evt.bonkedEdge)
            } else {
                Choreographer.getInstance().postFrameCallback(this)
            }
        }
    }

    private var cachedPhysicsLedges: List<ShimejiPhysics.LedgeRect> = emptyList()

    private fun startPhysicsThrow(vx: Float, vy: Float) {
        cancelPhysicsThrow()
        isPerchingOnLedge = false
        isClingingToWallOrCeiling = false
        val density = resources.displayMetrics.density
        val fallbackSize = (160 * density).toInt()
        val viewW = if (::overlayView.isInitialized && overlayView.width > 0) overlayView.width else fallbackSize
        cachedPhysicsLedges = if (ModeManager.getMode(this) == CompanionMode.AWARE) {
            DosComAccessibilityService.instance?.findPerchLedges(
                screenWidth = ScreenMetrics.getScreenWidth(this),
                screenHeight = ScreenMetrics.getScreenHeight(this),
                statusBarHeight = ScreenMetrics.getStatusBarHeight(this),
                minWidthPx = (viewW * 0.65f).toInt()
            ).orEmpty()
        } else emptyList()

        activePhysicsState = ShimejiPhysics.createState(layoutParams.x.toFloat(), layoutParams.y.toFloat(), vx, vy)
        physicsLastFrameNanos = 0L
        isPhysicsActive = true
        idleEngine.targetState.animationName = "Jump_Idle"
        idleEngine.targetState.animationPlayOnce = false
        Choreographer.getInstance().postFrameCallback(physicsFrameCallback)
    }

    private fun cancelPhysicsThrow() {
        isPhysicsActive = false
        activePhysicsState = null
        clingReleaseRunnable?.let { handler.removeCallbacks(it) }
        clingReleaseRunnable = null
        Choreographer.getInstance().removeFrameCallback(physicsFrameCallback)
    }

    private fun onPhysicsLanding(landing: ShimejiPhysics.LandingType, wasHardBonk: Boolean) {
        when (landing) {
            ShimejiPhysics.LandingType.LEFT_WALL, ShimejiPhysics.LandingType.RIGHT_WALL -> {
                isClingingToWallOrCeiling = true
                idleEngine.targetState.bodyRotationY = if (landing == ShimejiPhysics.LandingType.LEFT_WALL) -70f else 70f
                idleEngine.targetState.bodyRotation = 0f
                idleEngine.targetState.animationName = "Climb_Ladder"
                idleEngine.targetState.animationPlayOnce = false
                if (wasHardBonk && ModeManager.getMode(this) != CompanionMode.ALIVE && !isQuietNow()) {
                    showSpeechBubble(ToddlerGrowthStage.shyPoutMessage(currentGrowthStage()), layoutParams.x, layoutParams.y)
                }
                val drop = Runnable {
                    isClingingToWallOrCeiling = false
                    if (!idleEngine.isSleeping) wanderEngine.scheduleWander()
                }
                clingReleaseRunnable = drop
                handler.postDelayed(drop, 4200L)
            }
            ShimejiPhysics.LandingType.CEILING -> {
                isClingingToWallOrCeiling = true
                idleEngine.targetState.bodyRotation = 180f
                idleEngine.targetState.animationName = "Idle_B"
                idleEngine.targetState.animationPlayOnce = false
                val drop = Runnable {
                    isClingingToWallOrCeiling = false
                    idleEngine.targetState.bodyRotation = 0f
                    startPhysicsThrow(0f, 120f * resources.displayMetrics.density)
                }
                clingReleaseRunnable = drop
                handler.postDelayed(drop, 3800L)
            }
            ShimejiPhysics.LandingType.LEDGE -> {
                isPerchingOnLedge = true
                idleEngine.targetState.bodyRotation = 0f
                idleEngine.targetState.animationName = "Sit_Floor_Idle"
                idleEngine.targetState.animationPlayOnce = false
                if (ModeManager.getMode(this) != CompanionMode.ALIVE && !isQuietNow()) {
                    showSpeechBubble("Ooh, comfy ledge! 😊", layoutParams.x, layoutParams.y)
                }
            }
            else -> {
                idleEngine.targetState.bodyRotation = 0f
                idleEngine.targetState.bodyRotationY = 0f
                idleEngine.targetState.animationName = "Jump_Land"
                idleEngine.targetState.animationPlayOnce = true
                scheduleResetToIdle(750, scheduleNextWander = true)
                snapToNearestEdge()
                HomeCornerSystem.recordIdlePosition(this, layoutParams.x, layoutParams.y)
            }
        }
    }

    private fun handleDragRelease(releaseVx: Float = 0f, releaseVy: Float = 0f) {
        val density = resources.displayMetrics.density
        val bounds = getWanderBounds()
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

        if (ShimejiPhysics.shouldLaunchPhysics(layoutParams.y, bounds.floorY, releaseVx, releaseVy, 340f * density)) {
            startPhysicsThrow(releaseVx, releaseVy)
            return
        }

        idleEngine.targetState.bodyRotation = 0f
        idleEngine.targetState.bodyRotationY = 0f
        idleEngine.targetState.animationName = "Jump_Land"
        idleEngine.targetState.animationPlayOnce = true
        scheduleResetToIdle(750, scheduleNextWander = true)
        snapToNearestEdge()
        HomeCornerSystem.recordIdlePosition(this, layoutParams.x, layoutParams.y)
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



    fun showSpeechBubble(
        text: String,
        dosComX: Int,
        dosComY: Int,
        autoDismissMs: Long = 4000L,
        onClick: (() -> Unit)? = null
    ) {
        val speechBubble = com.devenlucaz.doscom.ui.SpeechBubble(this)
        speechBubble.setText(text)
        speechBubble.autoDismissMs = autoDismissMs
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

    private fun buildActionContext(requestedTarget: String = ""): ActionContext {
        val a11y = DosComAccessibilityService.instance
        val pkg = a11y?.getForegroundPackageName()?.ifBlank {
            if (::appContextWatcher.isInitialized) appContextWatcher.lastPackage else ""
        } ?: if (::appContextWatcher.isInitialized) appContextWatcher.lastPackage else ""
        val label = if (::appContextWatcher.isInitialized) appContextWatcher.lastAppLabel else ""
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? android.app.KeyguardManager
        val isLocked = km?.isKeyguardLocked == true
        val hasPwd = a11y?.isPasswordFieldFocused() == true
        val visible = if (a11y != null) ScreenReader.buildScreenContext(a11y) else ""
        return ActionContext(
            foregroundPackage = pkg,
            foregroundLabel = label,
            visibleTextSnippet = visible,
            isPasswordFieldFocused = hasPwd,
            isLockScreenActive = isLocked,
            requestedTargetText = requestedTarget
        )
    }

    private fun modeRank(mode: CompanionMode): Int = when (mode) {
        CompanionMode.ALIVE -> 0
        CompanionMode.AWAKE -> 1
        CompanionMode.AWARE -> 2
    }

    private fun handleQuery(query: String, screenshot: Bitmap?) {
        val currentMode = ModeManager.getMode(this)
        BrainInput.recordInteraction()
        PersonalityGrowth.record(PersonalityEvent.CHAT_INITIATED, this)
        VernuxStore.init(this)
        idleEngine.interact()
        layoutParams.flags = layoutParams.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        updateRobotLayout()

        val trimmed = query.trim()
        val qLower = trimmed.lowercase()
        val now = System.currentTimeMillis()

        // Clear stale pending prompts (>30s)
        pendingAction?.let { if (now - it.createdAtMs > 30_000L) pendingAction = null }
        pendingSuggestion?.let { if (now - it.createdAtMs > 30_000L) pendingSuggestion = null }

        // Handle quick confirmation replies ("yes", "ok", "y", "confirm", "no", "cancel")
        pendingAction?.let { action ->
            if (qLower in setOf("yes", "y", "ok", "okay", "confirm", "haan", "ha", "do it", "yep")) {
                pendingAction = null
                executeVernuxPattern(action.pattern, action.params, action.originalQuery, action.screenshot, learned = false)
                return
            }
            if (qLower in setOf("no", "n", "cancel", "nah", "stop", "skip")) {
                pendingAction = null
                val msg = VernuxResponseFormatter.formatReply("Cancelled.", "Okay, skipping that!", VernuxStore.styleMemory)
                showSpeechBubble(msg, layoutParams.x, layoutParams.y)
                return
            }
        }

        // Handle "Did you mean...?" selection replies ("1", "2", "3", "yes")
        pendingSuggestion?.let { sugg ->
            val pickedIdx = when (qLower) {
                "1", "yes", "y", "haan", "yep", "ok" -> 0
                "2" -> 1
                "3" -> 2
                else -> -1
            }
            if (pickedIdx in sugg.candidates.indices) {
                pendingSuggestion = null
                val chosen = sugg.candidates[pickedIdx]
                VernuxStore.learnAliasAndSave(this, sugg.originalQuery, chosen)
                val params = VernuxStore.engine.matcher.extractParams(sugg.originalQuery, chosen)
                val safety = ActionSafetyShield.evaluate(chosen, buildActionContext(params["target"].orEmpty()))
                if (!safety.allowed) {
                    showSpeechBubble(VernuxResponseFormatter.formatBlocked(safety, VernuxStore.styleMemory), layoutParams.x, layoutParams.y, autoDismissMs = 6000L)
                } else {
                    executeVernuxPattern(chosen, params, sugg.originalQuery, sugg.screenshot, learned = true)
                }
                return
            }
            if (qLower in setOf("no", "n", "cancel", "nevermind")) {
                pendingSuggestion = null
                return
            }
        }

        MoodEngine.detectFromChat(query)?.let { mood ->
            MoodEngine.currentMood = mood
            MoodEngine.applyMoodToAnimation(idleEngine)
        }

        // Run DosCom-Vernux deterministic offline intent matcher first
        val actionCtx = if (currentMode == CompanionMode.AWARE) {
            buildActionContext()
        } else {
            val km = getSystemService(Context.KEYGUARD_SERVICE) as? android.app.KeyguardManager
            ActionContext(
                foregroundPackage = if (::appContextWatcher.isInitialized) appContextWatcher.lastPackage else "",
                foregroundLabel = if (::appContextWatcher.isInitialized) appContextWatcher.lastAppLabel else "",
                isLockScreenActive = km?.isKeyguardLocked == true
            )
        }
        val decision = VernuxStore.engine.process(trimmed, actionCtx)

        when (decision) {
            is VernuxDecision.Blocked -> {
                VernuxStore.recordOutcomeAndSyncBrain(this, trimmed, wasCommand = true, reward = 0.0f)
                showSpeechBubble(decision.message, layoutParams.x, layoutParams.y, autoDismissMs = 6500L)
                return
            }
            is VernuxDecision.ExecuteAuto -> {
                if (canRunInMode(decision.pattern, currentMode)) {
                    executeVernuxPattern(decision.pattern, decision.params, trimmed, screenshot, learned = decision.matchedLearnedPhrase)
                    return
                }
                val need = decision.pattern.minModeName
                val msg = VernuxResponseFormatter.formatReply(
                    crispText = "Switch to $need mode for ${decision.pattern.label.lowercase()}.",
                    playfulText = "Double-tap me to enter $need mode first for ${decision.pattern.label.lowercase()}! ✨",
                    style = VernuxStore.styleMemory
                )
                showSpeechBubble(msg, layoutParams.x, layoutParams.y, autoDismissMs = 5500L)
                return
            }
            is VernuxDecision.NeedsConfirm -> {
                if (!canRunInMode(decision.pattern, currentMode)) {
                    val need = decision.pattern.minModeName
                    val msg = VernuxResponseFormatter.formatReply(
                        crispText = "Switch to $need mode for ${decision.pattern.label.lowercase()}.",
                        playfulText = "Switch me to $need mode first for ${decision.pattern.label.lowercase()}! ✨",
                        style = VernuxStore.styleMemory
                    )
                    showSpeechBubble(msg, layoutParams.x, layoutParams.y, autoDismissMs = 5500L)
                    return
                }
                val action = PendingVernuxAction(decision.pattern, decision.params, decision.originalQuery, screenshot)
                pendingAction = action
                val viewW = if (::overlayView.isInitialized && overlayView.width > 0) overlayView.width else (160 * resources.displayMetrics.density).toInt()
                showConfirmRing(layoutParams.x + viewW / 2, layoutParams.y + viewW / 2)
                showSpeechBubble(decision.prompt, layoutParams.x, layoutParams.y, autoDismissMs = 7500L) {
                    if (pendingAction === action) {
                        pendingAction = null
                        executeVernuxPattern(action.pattern, action.params, action.originalQuery, action.screenshot, learned = false)
                    }
                }
                return
            }
            is VernuxDecision.DidYouMean -> {
                if (currentMode == CompanionMode.ALIVE) {
                    showSpeechBubble("...", layoutParams.x, layoutParams.y)
                    return
                }
                val sugg = PendingVernuxSuggestion(decision.originalQuery, decision.candidates, screenshot)
                pendingSuggestion = sugg
                showSpeechBubble(decision.message, layoutParams.x, layoutParams.y, autoDismissMs = 7500L) {
                    if (pendingSuggestion === sugg) {
                        pendingSuggestion = null
                        val first = sugg.candidates.first()
                        VernuxStore.learnAliasAndSave(this, sugg.originalQuery, first)
                        val params = VernuxStore.engine.matcher.extractParams(sugg.originalQuery, first)
                        val safety = ActionSafetyShield.evaluate(first, buildActionContext(params["target"].orEmpty()))
                        if (!safety.allowed) {
                            showSpeechBubble(VernuxResponseFormatter.formatBlocked(safety, VernuxStore.styleMemory), layoutParams.x, layoutParams.y, autoDismissMs = 6000L)
                        } else {
                            executeVernuxPattern(first, params, sugg.originalQuery, sugg.screenshot, learned = true)
                        }
                    }
                }
                return
            }
            VernuxDecision.NoMatch -> {
                // Fall through to conversational Spark Core / Smart Reply / locate handling
            }
        }

        if (currentMode == CompanionMode.ALIVE) {
            showSpeechBubble("...", layoutParams.x, layoutParams.y)
            return
        }

        val isLocateRequest = qLower.startsWith("find") || qLower.startsWith("where is") || qLower.startsWith("show me") || qLower.startsWith("locate")

        if (isLocateRequest) {
            handleLocateRequest(query, screenshot)
            return
        }

        EmotionalMemory.recordPositive(this, 0.05f)
        VernuxStore.recordOutcomeAndSyncBrain(this, trimmed, wasCommand = false)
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
    }

    private fun canRunInMode(pattern: IntentPattern, mode: CompanionMode): Boolean {
        val required = runCatching { CompanionMode.valueOf(pattern.minModeName) }.getOrDefault(CompanionMode.AWAKE)
        return modeRank(mode) >= modeRank(required)
    }

    private fun executeVernuxPattern(
        pattern: IntentPattern,
        params: Map<String, String>,
        originalQuery: String,
        screenshot: Bitmap?,
        learned: Boolean
    ) {
        val style = VernuxStore.styleMemory
        // Re-check live safety context right before executing sensitive/automated actions (prevents TOCTOU switches)
        if (pattern.isAutomatedScreenAction || pattern.isSensitiveDataCopy) {
            val liveSafety = ActionSafetyShield.evaluate(pattern, buildActionContext(params["target"].orEmpty()))
            if (!liveSafety.allowed) {
                showSpeechBubble(VernuxResponseFormatter.formatBlocked(liveSafety, style), layoutParams.x, layoutParams.y, autoDismissMs = 6500L)
                return
            }
        }
        VernuxStore.recordOutcomeAndSyncBrain(
            context = this,
            rawQuery = originalQuery,
            wasCommand = true,
            brainOutputIndex = pattern.brainOutputIndex,
            reward = if (learned) 0.65f else 0.45f
        )
        val appLabel = if (::appContextWatcher.isInitialized) appContextWatcher.lastAppLabel else "this app"
        val learnedBadge = if (learned) " (learned!)" else ""

        when (pattern.id) {
            "creature_nap" -> {
                RoutineEngine.interruptCurrentActivity(this, wanderEngine, idleEngine, scheduleNext = false)
                idleEngine.triggerBookNap()
                val msg = VernuxResponseFormatter.formatReply("Nap mode ✓$learnedBadge", "Curly nap time... zzz$learnedBadge", style, "😴")
                showSpeechBubble(msg, layoutParams.x, layoutParams.y)
            }
            "creature_wake" -> {
                if (idleEngine.isSleeping) idleEngine.wakeUp()
                idleEngine.targetState.animationName = "Waving"
                idleEngine.targetState.animationPlayOnce = true
                scheduleResetToIdle(2000, scheduleNextWander = true)
                val msg = VernuxResponseFormatter.formatReply("Awake ✓$learnedBadge", "I'm up! Ready to play!$learnedBadge", style, "✨")
                showSpeechBubble(msg, layoutParams.x, layoutParams.y)
            }
            "creature_sword", "creature_fish", "creature_book", "creature_explore" -> {
                if (idleEngine.isSleeping) idleEngine.wakeUp()
                RoutineEngine.interruptCurrentActivity(this, wanderEngine, idleEngine, scheduleNext = false)
                val prop = when (pattern.id) {
                    "creature_sword" -> PropType.CARDBOARD_SWORD
                    "creature_fish" -> PropType.FISHING_ROD
                    "creature_book" -> PropType.BOOK
                    else -> PropType.MAGNIFYING_GLASS
                }
                val bounds = getWanderBounds()
                ToyBoxSystem.startToyActivity(
                    toy = prop,
                    engine = idleEngine,
                    context = this,
                    wanderEngine = wanderEngine,
                    exploreBounds = bounds.minX to bounds.maxX,
                    onDiscovery = { d ->
                        if (ModeManager.getMode(this) != CompanionMode.ALIVE) {
                            showSpeechBubble("Found ${d.emoji} ${d.name}!", layoutParams.x, layoutParams.y)
                        }
                    },
                    onSleepRequested = { idleEngine.triggerBookNap() },
                    onComplete = { wanderEngine.scheduleWander() }
                )
                val (crisp, playful, emoji) = when (pattern.id) {
                    "creature_sword" -> Triple("Sword ready ✓$learnedBadge", "En garde! Cardboard blade out!$learnedBadge", "⚔️")
                    "creature_fish" -> Triple("Fishing ✓$learnedBadge", "Casting my line... wish me luck!$learnedBadge", "🎣")
                    "creature_book" -> Triple("Reading ✓$learnedBadge", "Cozy book time!$learnedBadge", "📖")
                    else -> Triple("Exploring ✓$learnedBadge", "Treasure hunt started!$learnedBadge", "🔍")
                }
                showSpeechBubble(VernuxResponseFormatter.formatReply(crisp, playful, style, emoji), layoutParams.x, layoutParams.y)
            }
            "creature_wave" -> {
                if (idleEngine.isSleeping) idleEngine.wakeUp()
                idleEngine.targetState.bodyRotationY = 0f
                idleEngine.targetState.antennaGlow = 1.45f
                idleEngine.targetState.animationName = "Cheering"
                idleEngine.targetState.animationPlayOnce = true
                scheduleResetToIdle(1800, scheduleNextWander = true)
                showSpeechBubble(VernuxResponseFormatter.formatReply("Hi! ✓$learnedBadge", "Yay! Hey there!$learnedBadge", style, "👋"), layoutParams.x, layoutParams.y)
            }
            "creature_peekaboo" -> {
                if (idleEngine.isSleeping) idleEngine.wakeUp()
                startPeekABoo()
            }
            "creature_chase" -> {
                if (idleEngine.isSleeping) idleEngine.wakeUp()
                startChaseMyFinger(15_000L)
                showSpeechBubble(
                    VernuxResponseFormatter.formatReply("Chase started (15s) ✓", "Tap along the bottom — I'll chase your finger!", style, "🐾"),
                    layoutParams.x, layoutParams.y
                )
            }
            "creature_twin" -> {
                if (idleEngine.isSleeping) idleEngine.wakeUp()
                spawnBuddyTwin(20_000L)
                showSpeechBubble(
                    VernuxResponseFormatter.formatReply("Buddy twin spawned (20s) ✓", "Surprise! Mini buddy twin says hi for 20s!", style, "✨"),
                    layoutParams.x, layoutParams.y
                )
            }
            "creature_switch_mode" -> {
                val targetName = params["mode"]
                val newMode = if (targetName != null) {
                    val m = runCatching { CompanionMode.valueOf(targetName) }.getOrNull()
                    if (m != null) {
                        ModeManager.setMode(this, m)
                        m
                    } else ModeManager.cycleMode(this)
                } else {
                    ModeManager.cycleMode(this)
                }
                applyCompanionModeVisuals(newMode)
                updateForegroundNotification()
                showSpeechBubble(
                    VernuxResponseFormatter.formatReply("Mode: ${newMode.name} ✓", "Switched to ${newMode.name} mode!", style, "✨"),
                    layoutParams.x, layoutParams.y
                )
            }
            "creature_quiet_on" -> {
                AppPreferenceMemory.setExplicitQuiet(this, BrainInput.lastAppCategory, true)
                if (currentGhostMode == 0 && ::overlayView.isInitialized) overlayView.alpha = 0.72f
                showSpeechBubble(
                    VernuxResponseFormatter.formatReply("Quiet in $appLabel ✓", "Got it! Staying quiet in $appLabel!", style, "🤫"),
                    layoutParams.x, layoutParams.y
                )
            }
            "creature_quiet_off" -> {
                AppPreferenceMemory.setExplicitQuiet(this, BrainInput.lastAppCategory, false)
                if (currentGhostMode == 0 && ::overlayView.isInitialized) overlayView.alpha = 1.0f
                showSpeechBubble(
                    VernuxResponseFormatter.formatReply("Active in $appLabel ✓", "Yay! Back to playful mode in $appLabel!", style, "✨"),
                    layoutParams.x, layoutParams.y
                )
            }
            "creature_help" -> {
                showSpeechBubble(
                    DosComIntentCatalog.formatCheatSheet(style.getPreferredTone() == com.devenlucaz.doscom.vernux.StyleTone.CRISP),
                    layoutParams.x, layoutParams.y,
                    autoDismissMs = 7500L
                )
            }
            "creature_learned" -> {
                val lessons = BrainManager.brain.totalLearnSteps
                val summary = "${VernuxStore.getStatusSummary()}\nSpark Core: $lessons lessons"
                showSpeechBubble(summary, layoutParams.x, layoutParams.y, autoDismissMs = 7000L)
            }
            "tool_torch_on" -> {
                val ok = VernuxActionExecutor.setFlashlight(this, true).isSuccess
                val msg = if (ok) {
                    VernuxResponseFormatter.formatReply("Torch on ✓", "Light beam ready!", style, "🔦")
                } else {
                    VernuxResponseFormatter.formatReply("Torch unavailable.", "Couldn't reach the flashlight!", style)
                }
                showSpeechBubble(msg, layoutParams.x, layoutParams.y)
            }
            "tool_torch_off" -> {
                val ok = VernuxActionExecutor.setFlashlight(this, false).isSuccess
                val msg = if (ok) {
                    VernuxResponseFormatter.formatReply("Torch off ✓", "Lights out!", style, "🌙")
                } else {
                    VernuxResponseFormatter.formatReply("Torch unavailable.", "Couldn't turn off the flashlight!", style)
                }
                showSpeechBubble(msg, layoutParams.x, layoutParams.y)
            }
            "tool_battery" -> {
                showSpeechBubble(VernuxActionExecutor.getBatterySummary(this, style), layoutParams.x, layoutParams.y)
            }
            "tool_timer" -> {
                val secs = params["seconds"]?.toIntOrNull() ?: 300
                val lbl = params["label"] ?: "${secs / 60}m"
                val ok = VernuxActionExecutor.startTimer(this, secs, "DosCom $lbl timer")
                val msg = if (ok) {
                    VernuxResponseFormatter.formatReply("Timer set: $lbl ✓", "Counting down $lbl for you!", style, "⏱️")
                } else {
                    VernuxResponseFormatter.formatReply("No clock app found.", "Couldn't find a timer app!", style)
                }
                showSpeechBubble(msg, layoutParams.x, layoutParams.y)
            }
            "tool_alarm" -> {
                val hour = params["hour"]?.toIntOrNull()
                val minute = params["minute"]?.toIntOrNull() ?: 0
                val timeStr = params["time"] ?: ""
                if (hour == null) {
                    showSpeechBubble("Say a time like \"alarm 7:30 am\"!", layoutParams.x, layoutParams.y)
                } else {
                    val ok = VernuxActionExecutor.setAlarm(this, hour, minute)
                    val msg = if (ok) {
                        VernuxResponseFormatter.formatReply("Alarm: $timeStr ✓", "Opening alarm for $timeStr!", style, "⏰")
                    } else {
                        VernuxResponseFormatter.formatReply("No clock app found.", "Couldn't open your alarm app!", style)
                    }
                    showSpeechBubble(msg, layoutParams.x, layoutParams.y)
                }
            }
            "tool_open_app" -> {
                val appName = params["app"].orEmpty()
                val launched = VernuxActionExecutor.launchAppByName(this, appName)
                val msg = if (launched != null) {
                    VernuxResponseFormatter.formatReply("Opened $launched ✓", "Zooming into $launched!", style, "🚀")
                } else {
                    VernuxResponseFormatter.formatReply("App \"$appName\" not found.", "Couldn't spot \"$appName\" on your phone!", style)
                }
                showSpeechBubble(msg, layoutParams.x, layoutParams.y)
            }
            "tool_math" -> {
                val res = OfflineMathEvaluator.extractAndEvaluate(originalQuery)
                val msg = if (res != null) {
                    VernuxResponseFormatter.formatReply("${res.first} = ${res.second}", "Easy peasy! ${res.first} = ${res.second}", style, "🧮")
                } else {
                    VernuxResponseFormatter.formatReply("Couldn't parse math.", "Try something like \"25% of 480\"!", style)
                }
                showSpeechBubble(msg, layoutParams.x, layoutParams.y)
            }
            "tool_read_screen" -> {
                serviceScope.launch {
                    val snippet = VernuxActionExecutor.extractVisibleText(screenshot, DosComAccessibilityService.instance)
                    val msg = if (snippet.isNotBlank()) {
                        "On $appLabel I see: \"${snippet.take(110)}\""
                    } else {
                        "Enable Screen Vision or Accessibility so I can read $appLabel 👀"
                    }
                    withContext(Dispatchers.Main) {
                        showSpeechBubble(msg, layoutParams.x, layoutParams.y, autoDismissMs = 5500L)
                    }
                }
            }
            "tool_copy_otp", "tool_copy_screen" -> {
                serviceScope.launch {
                    val text = VernuxActionExecutor.extractVisibleText(screenshot, DosComAccessibilityService.instance)
                    val toCopy = if (pattern.id == "tool_copy_otp") VernuxActionExecutor.extractOtpFromText(text) else text
                    val ok = !toCopy.isNullOrBlank() && VernuxActionExecutor.copyToClipboard(this@CompanionOverlayService, "DosCom", toCopy)
                    val msg = when {
                        ok && pattern.id == "tool_copy_otp" -> VernuxResponseFormatter.formatReply("OTP copied: $toCopy ✓", "Snagged OTP $toCopy to clipboard!", style, "📋")
                        ok -> VernuxResponseFormatter.formatReply("Screen text copied ✓", "Copied visible text to clipboard!", style, "📋")
                        pattern.id == "tool_copy_otp" -> "No OTP code spotted on screen."
                        else -> "No readable text found. Enable Screen Vision or Accessibility!"
                    }
                    withContext(Dispatchers.Main) {
                        showSpeechBubble(msg, layoutParams.x, layoutParams.y)
                    }
                }
            }
            "screen_scroll_down", "screen_scroll_up", "screen_back", "screen_home" -> {
                val ok = VernuxActionExecutor.performGlobalNavigation(DosComAccessibilityService.instance, pattern.id)
                val msg = if (ok) {
                    VernuxResponseFormatter.formatReply("${pattern.label} ✓", "Done — ${pattern.label.lowercase()}!", style)
                } else {
                    "Enable Accessibility pointing in Settings for screen actions."
                }
                showSpeechBubble(msg, layoutParams.x, layoutParams.y)
            }
            "screen_find" -> {
                handleLocateRequest(originalQuery, screenshot)
            }
            "recipe_focus" -> {
                AppPreferenceMemory.setExplicitQuiet(this, BrainInput.lastAppCategory, true)
                ModeManager.setMode(this, CompanionMode.AWAKE)
                applyCompanionModeVisuals(CompanionMode.AWAKE)
                updateForegroundNotification()
                if (idleEngine.isSleeping) idleEngine.wakeUp()
                idleEngine.targetState.activeProp = PropType.BOOK
                idleEngine.targetState.animationName = "Sit_Floor_Idle"
                VernuxActionExecutor.startTimer(this, 25 * 60, "DosCom Focus 25m")
                showSpeechBubble(
                    VernuxResponseFormatter.formatReply("Focus mode on: quiet + AWAKE + 25m ✓", "Focus mode! Quiet corner + 25m timer — let's do this!", style, "🎯"),
                    layoutParams.x, layoutParams.y, autoDismissMs = 5500L
                )
            }
            "recipe_bedtime" -> {
                VernuxActionExecutor.setFlashlight(this, false)
                AppPreferenceMemory.setExplicitQuiet(this, BrainInput.lastAppCategory, true)
                RoutineEngine.interruptCurrentActivity(this, wanderEngine, idleEngine, scheduleNext = false)
                idleEngine.triggerBookNap()
                showSpeechBubble(
                    VernuxResponseFormatter.formatReply("Bedtime: torch off + quiet + nap ✓", "Night night! Torch off, staying quiet, cozy nap time!", style, "🌙"),
                    layoutParams.x, layoutParams.y, autoDismissMs = 5500L
                )
            }
            "recipe_dev_ai" -> {
                AppPreferenceMemory.setExplicitQuiet(this, BrainInput.lastAppCategory, false)
                ModeManager.setMode(this, CompanionMode.AWARE)
                applyCompanionModeVisuals(CompanionMode.AWARE)
                updateForegroundNotification()
                if (currentGhostMode == 0 && ::overlayView.isInitialized) overlayView.alpha = 1.0f
                val (pct, charging) = BrainInput.getBatteryInfo(this)
                val battWord = if (charging) "charging" else "battery"
                showSpeechBubble(
                    VernuxResponseFormatter.formatReply("Dev mode: AWARE 3D + $pct% ($battWord) ✓", "Dev/AI mode active! 3D AWARE online · $pct% ($battWord)!", style, "⚡"),
                    layoutParams.x, layoutParams.y, autoDismissMs = 5500L
                )
            }
        }
    }

    private fun handleLocateRequest(query: String, screenshot: Bitmap?) {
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
                idleEngine.targetState.bodyRotation = 12f
                idleEngine.targetState.bodyRotationY = 0f
                idleEngine.targetState.antennaGlow = 1.35f
                idleEngine.targetState.animationName = "Waving"
                idleEngine.targetState.animationPlayOnce = true
                val now = System.currentTimeMillis()
                if (ModeManager.getMode(this) != CompanionMode.ALIVE && !isQuietNow() && now - lastChirpAppNotifMs > 18_000L) {
                    lastChirpAppNotifMs = now
                    syncAudioQuietFlag()
                    SoundChirpEngine.play(this, SoundChirpEngine.Chirp.CURIOUS)
                    showSpeechBubble(ToddlerGrowthStage.notificationPeekMessage(currentGrowthStage()), layoutParams.x, layoutParams.y)
                }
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

        if (isPerchingOnLedge) {
            isPerchingOnLedge = false
            startPhysicsThrow(0f, 90f * resources.displayMetrics.density)
        }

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
