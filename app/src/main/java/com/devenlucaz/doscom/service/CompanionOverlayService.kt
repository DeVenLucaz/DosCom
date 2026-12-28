package com.devenlucaz.doscom.service

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.animation.ValueAnimator
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.Choreographer
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import com.devenlucaz.doscom.ai.SmartMeaningEngine
import com.devenlucaz.doscom.animation.ClimbEngine
import com.devenlucaz.doscom.animation.ClipChainGrammar
import com.devenlucaz.doscom.animation.DanceChoreographyEngine
import com.devenlucaz.doscom.animation.IdleAnimationEngine
import com.devenlucaz.doscom.animation.MimeEngine
import com.devenlucaz.doscom.animation.RoutineEngine
import com.devenlucaz.doscom.animation.ShimejiPhysics
import com.devenlucaz.doscom.animation.WanderBounds
import com.devenlucaz.doscom.animation.WanderEngine
import com.devenlucaz.doscom.audio.SoundChirpEngine
import com.devenlucaz.doscom.brain.AppPreferenceMemory
import com.devenlucaz.doscom.brain.BrainAutonomy
import com.devenlucaz.doscom.brain.BrainInput
import com.devenlucaz.doscom.brain.BrainManager
import com.devenlucaz.doscom.brain.CompanionPacePreset
import com.devenlucaz.doscom.brain.GroomingEvent
import com.devenlucaz.doscom.brain.PersonalityEvent
import com.devenlucaz.doscom.brain.PersonalityGrowth
import com.devenlucaz.doscom.brain.PlayfulChoice
import com.devenlucaz.doscom.brain.TapDisposition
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
import com.devenlucaz.doscom.utils.HapticFeedbackHelper
import com.devenlucaz.doscom.utils.PermissionHelper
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

    companion object {
        const val ACTION_DISABLE_GHOST_MODE = "ACTION_DISABLE_GHOST_MODE"
        const val ACTION_TOGGLE_GHOST_MODE = "ACTION_TOGGLE_GHOST_MODE"
        const val ACTION_PEEK_INTERACTIVE = "ACTION_PEEK_INTERACTIVE"
        const val ACTION_REFRESH_GHOST_STATE = "ACTION_REFRESH_GHOST_STATE"
    }

    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private lateinit var windowManager: WindowManager
    private lateinit var overlayView: CompanionRenderer
    private lateinit var layoutParams: WindowManager.LayoutParams
    private var lastScreenshot: Bitmap? = null

    private val overlayLifecycle by lazy { OverlayLifecycle(this) }
    private var touchCoordinator: TouchCoordinator? = null
    private var queryRouter: QueryRouter? = null
    private var peekOverlayView: PeekABooOverlayView? = null
    private var twinView: CompanionRenderer? = null
    private var chaseStripView: View? = null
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
    @Volatile private var awareUse3D: Boolean = true
    private var activeSpeechBubble: com.devenlucaz.doscom.ui.SpeechBubble? = null

    @Volatile private var currentGhostMode: Int = 0
    @Volatile private var effectiveGhostMode: Int = 0
    @Volatile private var semiGhostWakeUntilMs: Long = 0L
    @Volatile private var isImeOpenNow: Boolean = false
    private var semiGhostWakeTimeoutRunnable: Runnable? = null
    @Volatile private var userAnimSpeedMultiplier: Float = 1.0f
    @Volatile private var userSleepTimerMs: Long = 5 * 60 * 1000L
    @Volatile private var hasAppliedInitialSleepTimer: Boolean = false
    @Volatile private var cachedEffectiveSleepMs: Long = 5 * 60 * 1000L
    @Volatile private var cachedSleepThresholdAtMs: Long = 0L
    @Volatile private var isSilentMode: Boolean = false
    @Volatile private var caretakerEnabled: Boolean = true
    @Volatile private var lastAppReactionMs: Long = 0L
    @Volatile private var isDancingNow: Boolean = false
    @Volatile private var isMusicDanceAuto: Boolean = false
    @Volatile private var isDarkFlashlightActive: Boolean = false
    @Volatile private var lastTiltSurfMs: Long = 0L
    private var danceStepRunnable: Runnable? = null
    private var danceStopRunnable: Runnable? = null
    private var danceBeatRunnable: Runnable? = null

    private val handler = Handler(Looper.getMainLooper())
    private var transientAnimResetRunnable: Runnable? = null
    private var appReactionResetRunnable: Runnable? = null
    private val caretakerRunnable = object : Runnable {
        override fun run() {
            if (caretakerEnabled && !isMutedByFullGhost() && ::idleEngine.isInitialized && ::layoutParams.isInitialized && !idleEngine.isSleeping) {
                val mode = ModeManager.getMode(this@CompanionOverlayService)
                if (mode != CompanionMode.ALIVE) {
                    val appLabel = if (::appContextWatcher.isInitialized) appContextWatcher.lastAppLabel else "your phone"
                    CaretakerEngine.evaluate(this@CompanionOverlayService, appLabel)?.let { nudge ->
                        if (nudge.isSleepy) {
                            idleEngine.targetState.activeProp = PropType.BOOK
                        }
                        showSpeechBubble(nudge.message, layoutParams.x, layoutParams.y) {
                            EmotionalMemory.recordPositive(this@CompanionOverlayService, 0.1f)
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
        // Reserve full standing/waving half-width (~0.25 * drawSize) + 6dp bezel cushion so hands never clip off-screen
        val drawSizePx = viewW * getCurrentScale()
        val visualHalfWidthPx = drawSizePx * 0.25f + 6f * resources.displayMetrics.density
        return (viewW * 0.5f - visualHalfWidthPx).toInt().coerceAtLeast(0)
    }
    private fun getWanderBounds(): WanderBounds {
        val screenWidth = ScreenMetrics.getScreenWidth(this)
        val screenHeight = ScreenMetrics.getScreenHeight(this)
        val statusBarHeight = ScreenMetrics.getStatusBarHeight(this)
        val imeOverlap = if (ModeManager.getMode(this) == CompanionMode.AWARE) {
            DosComAccessibilityService.instance?.getImeOverlapPx(screenHeight) ?: 0
        } else {
            0
        }
        val bottomInset = ScreenMetrics.getEffectiveBottomInset(this, imeOverlap)
        val density = resources.displayMetrics.density
        val fallbackSizePx = (160 * density).toInt()
        val viewW = if (::overlayView.isInitialized && overlayView.width > 0) overlayView.width else fallbackSizePx
        val viewH = if (::overlayView.isInitialized && overlayView.height > 0) overlayView.height else fallbackSizePx
        val edgeOffset = getHorizontalEdgeOffsetPx(viewW)
        val floorY = max(0, screenHeight - viewH - statusBarHeight - bottomInset + getBottomVisualPadPx(viewH))
        val topY = max(0, (6f * density).roundToInt())
        val minX = -edgeOffset
        val maxX = max(minX + 1, screenWidth - viewW + edgeOffset)
        val strideMargin = getVisualHeightPx(viewW) * 0.36f + 10f * density
        val safeMinX = max(minX, (strideMargin - viewW * 0.5f).roundToInt())
        val safeMaxX = max(safeMinX + 1, min(maxX, screenWidth - viewW - safeMinX))
        return WanderBounds(
            minX = minX,
            maxX = maxX,
            floorY = floorY,
            safeMinX = safeMinX,
            safeMaxX = safeMaxX,
            topY = topY
        )
    }

    private fun checkKeyboardPerchAdjustment() {
        if (!::overlayView.isInitialized || !::layoutParams.isInitialized || !::idleEngine.isInitialized) return
        val screenHeight = ScreenMetrics.getScreenHeight(this)
        val imeNow = (DosComAccessibilityService.instance?.getImeOverlapPx(screenHeight) ?: 0) > 0
        if (imeNow != isImeOpenNow) {
            isImeOpenNow = imeNow
            if (currentGhostMode == GhostModePolicy.MODE_SEMI_GHOST) {
                evaluateAndApplyGhostState()
            }
        }
        if (idleEngine.isSleeping || isPhysicsActive || isPerchingOnLedge || isClingingToWallOrCeiling) return
        if (touchCoordinator?.isDragging == true) return
        val bounds = getWanderBounds()
        val gap = layoutParams.y - bounds.floorY
        if (gap > (12f * resources.displayMetrics.density)) {
            if (::wanderEngine.isInitialized) wanderEngine.cancelWander()
            layoutParams.y = bounds.floorY
            updateRobotLayout()
            idleEngine.targetState.bodyRotation = 0f
            idleEngine.targetState.animationName = "Jump_Land"
            idleEngine.targetState.animationPlayOnce = true
            scheduleResetToIdle(650)
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        handler.post { clampOverlayToBounds() }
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

    private fun isMutedByFullGhost(): Boolean =
        effectiveGhostMode == GhostModePolicy.MODE_FULL_GHOST

    private fun isQuietNow(): Boolean =
        isSilentMode || AppPreferenceMemory.shouldBeQuiet(BrainInput.lastAppCategory)

    private fun syncAudioQuietFlag() {
        val q = isQuietNow() || isMutedByFullGhost()
        SoundChirpEngine.isSilentContext = q
        HapticFeedbackHelper.isSilentContext = q
    }

    private fun applyEffectiveAnimSpeed() {
        val moodMult = if (::idleEngine.isInitialized) idleEngine.moodAnimSpeedMultiplier else 1.0f
        val effective = (userAnimSpeedMultiplier * (if (isSilentMode) 0.5f else 1.0f) * moodMult).coerceIn(0.25f, 3.0f)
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
        val is3D = (mode == CompanionMode.AWARE && awareUse3D)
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
            val watchForSemiGhost = currentGhostMode == GhostModePolicy.MODE_SEMI_GHOST &&
                PermissionHelper.hasUsageAccess(this)
            appContextWatcher.setPaused(mode == CompanionMode.ALIVE && !watchForSemiGhost)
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
            ACTION_DISABLE_GHOST_MODE -> {
                semiGhostWakeUntilMs = 0L
                semiGhostWakeTimeoutRunnable?.let { handler.removeCallbacks(it) }
                currentGhostMode = GhostModePolicy.MODE_INTERACTIVE
                serviceScope.launch { settingsRepo.setGhostMode(GhostModePolicy.MODE_INTERACTIVE) }
                evaluateAndApplyGhostState()
            }
            ACTION_TOGGLE_GHOST_MODE -> {
                val newMode = if (currentGhostMode == GhostModePolicy.MODE_INTERACTIVE) {
                    AppPreferenceMemory.recordGhostPreference(this, BrainInput.lastAppCategory)
                    GhostModePolicy.MODE_SEMI_GHOST
                } else {
                    GhostModePolicy.MODE_INTERACTIVE
                }
                semiGhostWakeUntilMs = 0L
                semiGhostWakeTimeoutRunnable?.let { handler.removeCallbacks(it) }
                currentGhostMode = newMode
                serviceScope.launch { settingsRepo.setGhostMode(newMode) }
                evaluateAndApplyGhostState()
            }
            ACTION_PEEK_INTERACTIVE -> {
                val nowMs = System.currentTimeMillis()
                semiGhostWakeUntilMs = nowMs + GhostModePolicy.SEMI_GHOST_WAKE_DURATION_MS
                if (::idleEngine.isInitialized) {
                    idleEngine.interact()
                    idleEngine.targetState.animationName = "Waving"
                    idleEngine.targetState.animationPlayOnce = true
                    scheduleResetToIdle(2000L, scheduleNextWander = true)
                }
                evaluateAndApplyGhostState()
                semiGhostWakeTimeoutRunnable?.let { handler.removeCallbacks(it) }
                val revert = Runnable {
                    semiGhostWakeUntilMs = 0L
                    evaluateAndApplyGhostState()
                }
                semiGhostWakeTimeoutRunnable = revert
                handler.postDelayed(revert, GhostModePolicy.SEMI_GHOST_WAKE_DURATION_MS)
            }
            ACTION_REFRESH_GHOST_STATE -> {
                serviceScope.launch {
                    val mode = settingsRepo.ghostMode.first().coerceIn(0, 2)
                    withContext(Dispatchers.Main) {
                        if (currentGhostMode != mode) {
                            if (currentGhostMode == GhostModePolicy.MODE_INTERACTIVE && mode != GhostModePolicy.MODE_INTERACTIVE) {
                                AppPreferenceMemory.recordGhostPreference(this@CompanionOverlayService, BrainInput.lastAppCategory)
                            }
                            semiGhostWakeUntilMs = 0L
                            currentGhostMode = mode
                        }
                        evaluateAndApplyGhostState()
                    }
                }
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
            BrainAutonomy.warmup(this)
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
                            updateRobotLayout()
                        }
                    }
                }
            }
            serviceScope.launch {
                settingsRepo.ghostMode.collect { mode ->
                    val clamped = mode.coerceIn(GhostModePolicy.MODE_INTERACTIVE, GhostModePolicy.MODE_FULL_GHOST)
                    if (currentGhostMode != clamped) {
                        val enteringGhost = (currentGhostMode == GhostModePolicy.MODE_INTERACTIVE && clamped != GhostModePolicy.MODE_INTERACTIVE)
                        currentGhostMode = clamped
                        semiGhostWakeUntilMs = 0L
                        withContext(Dispatchers.Main) {
                            if (enteringGhost) {
                                AppPreferenceMemory.recordGhostPreference(this@CompanionOverlayService, BrainInput.lastAppCategory)
                            }
                            evaluateAndApplyGhostState()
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
                    val timerMs = com.devenlucaz.doscom.animation.SleepTimerPolicy.positionToBaseMs(sleepPos)
                    val changed = !hasAppliedInitialSleepTimer || userSleepTimerMs != timerMs
                    val wasInitialized = hasAppliedInitialSleepTimer
                    userSleepTimerMs = timerMs
                    hasAppliedInitialSleepTimer = true
                    cachedSleepThresholdAtMs = 0L
                    withContext(Dispatchers.Main) {
                        if (::idleEngine.isInitialized) {
                            if (wasInitialized && changed) {
                                idleEngine.onSleepTimerSettingChanged(timerMs)
                            } else {
                                idleEngine.sleepTimerMs = timerMs
                                if (timerMs == Long.MAX_VALUE && idleEngine.isSleeping) {
                                    idleEngine.wakeUp()
                                }
                            }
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
            serviceScope.launch {
                settingsRepo.propsEnabled.collect { enabled ->
                    withContext(Dispatchers.Main) {
                        if (::overlayView.isInitialized) {
                            overlayView.propsEnabled = enabled
                        }
                        if (!enabled && ::idleEngine.isInitialized) {
                            idleEngine.targetState.activeProp = PropType.NONE
                        }
                    }
                }
            }
            serviceScope.launch {
                settingsRepo.awareUse3D.collect { use3D ->
                    awareUse3D = use3D
                    withContext(Dispatchers.Main) {
                        applyCompanionModeVisuals(ModeManager.getMode(this@CompanionOverlayService))
                    }
                }
            }
            serviceScope.launch {
                settingsRepo.pacePreset.collect { name ->
                    val nextPreset = runCatching {
                        CompanionPacePreset.valueOf(name)
                    }.getOrDefault(CompanionPacePreset.BALANCED)
                    val changed = BrainAutonomy.pacePreset != nextPreset
                    BrainAutonomy.pacePreset = nextPreset
                    cachedSleepThresholdAtMs = 0L
                    if (changed) {
                        withContext(Dispatchers.Main) {
                            if (::wanderEngine.isInitialized && ::idleEngine.isInitialized && !idleEngine.isSleeping) {
                                wanderEngine.scheduleWander()
                            }
                        }
                    }
                }
            }
            handler.postDelayed(caretakerRunnable, 5 * 60 * 1000L)
            val imeCheckRunnable = object : Runnable {
                override fun run() {
                    checkKeyboardPerchAdjustment()
                    handler.postDelayed(this, 1800L)
                }
            }
            handler.postDelayed(imeCheckRunnable, 2000L)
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
            isModel3DMode = (initialMode == CompanionMode.AWARE && awareUse3D)
            onBeforeSleep = { onReadyToSleep ->
                RoutineEngine.stopAll()
                transientAnimResetRunnable?.let { handler.removeCallbacks(it) }
                appReactionResetRunnable?.let { handler.removeCallbacks(it) }
                val bounds = getWanderBounds()
                val dropPx = bounds.floorY - layoutParams.y
                if (dropPx > 20f * density && ::wanderEngine.isInitialized) {
                    val midX = (bounds.minX + bounds.maxX) / 2
                    val sleepRightPadPx = (layoutParams.width * getCurrentScale() * 0.22f).toInt()
                    val wallX = if (layoutParams.x <= midX) {
                        bounds.minX
                    } else {
                        max(bounds.safeMinX, bounds.maxX - sleepRightPadPx)
                    }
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
        idleEngine.sleepTimerMs = userSleepTimerMs
        cachedSleepThresholdAtMs = 0L
        MoodEngine.onSpeedFactorUpdated = { applyEffectiveAnimSpeed() }
        idleEngine.sleepThresholdProvider = {
            val baseTimerMs = idleEngine.sleepTimerMs
            val nowMs = System.currentTimeMillis()
            if (baseTimerMs == Long.MAX_VALUE) {
                Long.MAX_VALUE
            } else if (cachedSleepThresholdAtMs == 0L ||
                (nowMs - cachedSleepThresholdAtMs) >= com.devenlucaz.doscom.animation.SleepTimerPolicy.THRESHOLD_CACHE_TTL_MS
            ) {
                val cal = java.util.Calendar.getInstance()
                val hour = cal.get(java.util.Calendar.HOUR_OF_DAY)
                val (_, isCharging) = BrainInput.getBatteryInfo(this@CompanionOverlayService)
                val computed = com.devenlucaz.doscom.animation.SleepTimerPolicy.computeEffectiveSleepMs(
                    model = BrainAutonomy.model,
                    baseTimerMs = baseTimerMs,
                    isCharging = isCharging,
                    hour = hour,
                    preset = BrainAutonomy.pacePreset
                )
                cachedEffectiveSleepMs = computed
                cachedSleepThresholdAtMs = nowMs
                computed
            } else {
                cachedEffectiveSleepMs
            }
        }
        idleEngine.onWakeUpCallback = {
            BrainAutonomy.recordGrooming(this@CompanionOverlayService, GroomingEvent.SLEEP_RESTED)
        }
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
            setRotationZ = { rotZ ->
                idleEngine.targetState.bodyRotation = rotZ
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
                    overlayLifecycle.fxOverlayView?.addFootprint(stepX + viewW * 0.5f, footY, modeToAntennaColor(ModeManager.getMode(this@CompanionOverlayService)))
                }
            },
            onLadderRung = {
                syncAudioQuietFlag()
                HapticFeedbackHelper.ladderRung(this@CompanionOverlayService)
            }
        ).apply {
            onSleepNavigationCancelled = {
                if (::idleEngine.isInitialized) {
                    idleEngine.cancelSleepPreparation()
                }
            }
            customDestinationPicker = { bounds, curX ->
                BrainAutonomy.planWander(
                    context = this@CompanionOverlayService,
                    bounds = bounds,
                    currentX = curX,
                    brainCategory = BrainManager.brain.getTopCategory(),
                    isSilentMode = isQuietNow()
                )
            }
            nextDelayProvider = {
                BrainAutonomy.nextWanderDelayMs(isQuietNow())
            }
            onWanderFinished = {
                val bounds = getWanderBounds()
                RoutineEngine.chooseNextActivity(
                    this@CompanionOverlayService,
                    this,
                    idleEngine,
                    exploreBounds = bounds.safeMinX to bounds.safeMaxX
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
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = screenWidth - paddedSizePx + edgeOffsetPx
            y = screenHeight / 2 - paddedSizePx / 2
        }

        queryRouter = QueryRouter(
            context = this,
            scope = serviceScope,
            conversationHistory = conversationHistory,
            getForegroundPackage = { if (::appContextWatcher.isInitialized) appContextWatcher.lastPackage else "" },
            getForegroundLabel = { if (::appContextWatcher.isInitialized) appContextWatcher.lastAppLabel else "your phone" },
            getSessionMinutes = { getSessionMinutes() },
            onMoodDetected = { MoodEngine.applyMoodToAnimation(idleEngine) },
            onShowBubble = { text, dismissMs, onClick ->
                showSpeechBubble(text, layoutParams.x, layoutParams.y, autoDismissMs = dismissMs, onClick = onClick)
            },
            onShowConfirmRing = {
                val viewW = if (::overlayView.isInitialized && overlayView.width > 0) overlayView.width else (160 * resources.displayMetrics.density).toInt()
                showConfirmRing(layoutParams.x + viewW / 2, layoutParams.y + viewW / 2)
            },
            onExecuteVernux = { pattern, params, originalQuery, shot, learned ->
                executeVernuxPattern(pattern, params, originalQuery, shot, learned)
            },
            onLocateRequest = { q, shot -> handleLocateRequest(q, shot) }
        )


        fun handleSingleTap() {
            BrainInput.recordInteraction()
            idleEngine.interact()
            PersonalityGrowth.record(PersonalityEvent.TOY_PLAYED, this@CompanionOverlayService)

            if (BirthdaySystem.isDosComBirthday(this@CompanionOverlayService)) {
                idleEngine.targetState.activeProp = PropType.PARTY_HORN
                idleEngine.targetState.bodyRotationY = 0f
                idleEngine.targetState.antennaGlow = 1.45f
                idleEngine.targetState.animationName = "Cheering"
                idleEngine.targetState.animationPlayOnce = true
                EmotionalMemory.recordPositive(this@CompanionOverlayService, 0.3f)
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
                        exploreBounds = bounds.safeMinX to bounds.safeMaxX,
                        onDiscovery = { discovery ->
                            if (ModeManager.getMode(this@CompanionOverlayService) != CompanionMode.ALIVE) {
                                showDiscoveryShowAndTell(discovery)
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

                BrainAutonomy.recordGrooming(this@CompanionOverlayService, GroomingEvent.WARM_CHAT)
                idleEngine.targetState.bodyRotationY = 0f
                if (wasBusy ||
                    idleEngine.targetState.animationName.contains("Sit_") ||
                    idleEngine.targetState.animationName.contains("Lie_")
                ) {
                    idleEngine.targetState.animationName = "Dodge_Backward"
                    idleEngine.targetState.animationPlayOnce = true
                    scheduleResetToIdle(700, scheduleNextWander = true)
                } else {
                    when (BrainAutonomy.chooseTapReaction()) {
                        TapDisposition.WARM_CHEER -> {
                            idleEngine.targetState.animationName = "Cheering"
                            idleEngine.targetState.animationPlayOnce = true
                            scheduleResetToIdle(1800, scheduleNextWander = true)
                        }
                        TapDisposition.SHY_TILT -> {
                            idleEngine.targetState.animationName = "Idle_B"
                            idleEngine.targetState.animationPlayOnce = true
                            if (ModeManager.getMode(this@CompanionOverlayService) != CompanionMode.ALIVE && !isQuietNow()) {
                                showSpeechBubble(ToddlerGrowthStage.shyPoutMessage(currentGrowthStage()), layoutParams.x, layoutParams.y)
                            }
                            scheduleResetToIdle(1600, scheduleNextWander = true)
                        }
                        TapDisposition.FRIENDLY_WAVE -> {
                            idleEngine.targetState.animationName = "Waving"
                            idleEngine.targetState.animationPlayOnce = true
                            scheduleResetToIdle(2200, scheduleNextWander = true)
                        }
                    }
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

        // TouchCoordinator attaches to the compact body-fitted touch proxy managed by OverlayLifecycle
        touchCoordinator = TouchCoordinator(
            context = this,
            layoutParams = layoutParams,
            getScale = { idleEngine.targetState.scale },
            setScale = { newScale ->
                idleEngine.targetState.scale = newScale
                idleEngine.targetState.scaleX = 1f
                updateRobotLayout()
            },
            persistScale = { scale ->
                val scaleInt = scaleToMascotProgress(scale)
                serviceScope.launch { settingsRepo.setMascotScale(scaleInt) }
            },
            getOverlayWidthPx = { if (::overlayView.isInitialized && overlayView.width > 0) overlayView.width else paddedSizePx },
            getOverlayHeightPx = { if (::overlayView.isInitialized && overlayView.height > 0) overlayView.height else paddedSizePx },
            getHorizontalEdgeOffsetPx = { viewW -> getHorizontalEdgeOffsetPx(viewW) },
            getBottomVisualPadPx = { viewH -> getBottomVisualPadPx(viewH) },
            onUpdateLayout = { updateRobotLayout() },
            onClampBounds = { clampOverlayToBounds() },
            onPointerDownReset = {
                cancelPhysicsThrow()
                dismissPeekABoo(popBack = false)
                stopDanceRoutine(resetToIdle = false)
                updateRoomDarknessFlashlight(false)
            },
            onDragStart = {
                transientAnimResetRunnable?.let { handler.removeCallbacks(it) }
                MimeEngine.cancel()
                BrainInput.recordInteraction()
                if (idleEngine.isSleeping) idleEngine.wakeUp() else idleEngine.interact()
                RoutineEngine.interruptCurrentActivity(
                    this@CompanionOverlayService,
                    wanderEngine,
                    idleEngine,
                    scheduleNext = false,
                    penalizeIfPending = false
                )
                idleEngine.targetState.animationName = "Jump_Idle"
                idleEngine.targetState.animationPlayOnce = false
            },
            onDragRelease = { vx, vy -> handleDragRelease(vx, vy) },
            onHeadpat = { triggerHeadpatReaction() },
            onSingleTap = { handleSingleTap() },
            onDoubleTap = { handleDoubleTap() },
            onTripleTap = { handleTripleTap() },
            onLongPress = { showLongPressReactionBox() },
            handler = handler
        )

        windowManager.addView(overlayView, layoutParams)
        setupFxOverlay()
        evaluateAndApplyGhostState()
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
                if (signal == "charging") {
                    BrainAutonomy.recordGrooming(this@CompanionOverlayService, GroomingEvent.CHARGING_BOOST)
                }
                if (!isMutedByFullGhost() && ModeManager.getMode(this@CompanionOverlayService) != CompanionMode.ALIVE && !isQuietNow()) {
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
            },
            onChargerBurst = {
                val fallback = (160 * resources.displayMetrics.density).toInt()
                val vw = if (::overlayView.isInitialized && overlayView.width > 0) overlayView.width else fallback
                val vh = if (::overlayView.isInitialized && overlayView.height > 0) overlayView.height else fallback
                overlayLifecycle.fxOverlayView?.burstElectricSparks(layoutParams.x + vw * 0.5f, layoutParams.y + vh * 0.45f)
            },
            onHeadsetStateChanged = { plugged ->
                if (plugged && !idleEngine.isSleeping && !isMutedByFullGhost() &&
                    ModeManager.getMode(this@CompanionOverlayService) != CompanionMode.ALIVE &&
                    !AppPreferenceMemory.shouldBeQuiet(BrainInput.lastAppCategory)
                ) {
                    val am = getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
                    if (am.isMusicActive) {
                        startDanceRoutine(durationMs = 24_000L, explicitCommand = false)
                    }
                }
            }
        )
        phoneEventReceiver.register(this)

        appContextWatcher = com.devenlucaz.doscom.events.AppContextWatcher(this)
        appContextWatcher.setPaused(initialMode == CompanionMode.ALIVE)
        appContextWatcher.start()

        timeReactionEngine = com.devenlucaz.doscom.events.TimeReactionEngine(
            context = this,
            engine = idleEngine,
            windowManager = windowManager,
            onMusicStateChanged = { isMusic ->
                handler.post {
                    if (!::idleEngine.isInitialized) return@post
                    if (isMusic) {
                        val mode = ModeManager.getMode(this@CompanionOverlayService)
                        if (mode != CompanionMode.ALIVE && !idleEngine.isSleeping &&
                            !AppPreferenceMemory.shouldBeQuiet(BrainInput.lastAppCategory) && !isMutedByFullGhost()
                        ) {
                            startDanceRoutine(durationMs = 26_000L, explicitCommand = false)
                        }
                    } else if (isMusicDanceAuto && isDancingNow) {
                        stopDanceRoutine(resetToIdle = true)
                    }
                }
            },
            onDarknessChanged = { isDark ->
                handler.post { updateRoomDarknessFlashlight(isDark) }
            },
            onGravityTilt = { gx, strongTilt ->
                handler.post { handleGravityTilt(gx, strongTilt) }
            }
        )
        timeReactionEngine.start()
    }

    private fun showLongPressReactionBox() {
        BrainInput.recordInteraction()
        HapticFeedbackHelper.longPress(this)
        idleEngine.interact()
        val reactionBox = com.devenlucaz.doscom.ui.ReactionBox(
            context = this@CompanionOverlayService,
            windowManager = windowManager,
            dosComX = layoutParams.x,
            dosComY = layoutParams.y,
            onChatClicked = {
                serviceScope.launch(Dispatchers.Main) {
                    try { lastScreenshot = ScreenshotHelper.captureScreen(this@CompanionOverlayService) } catch (e: Exception) { e.printStackTrace() }
                    delay(200)
                    layoutParams.flags = layoutParams.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
                    updateRobotLayout()
                    showChatInput()
                }
            },
            onReactedPositive = {
                RoutineEngine.interruptCurrentActivity(this@CompanionOverlayService, wanderEngine, idleEngine, scheduleNext = false)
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
                    scheduleNext = false,
                    penalizeIfPending = true
                )
                RoutineEngine.reinforceLastInteraction(this@CompanionOverlayService, -0.45f)
                idleEngine.targetState.bodyRotationY = 0f
                idleEngine.targetState.antennaGlow = 0.55f
                idleEngine.targetState.animationName = "Hit_A"
                idleEngine.targetState.animationPlayOnce = true
                scheduleResetToIdle(900, scheduleNextWander = true)
            }
        )
        reactionBox.show()
    }

    private fun updateForegroundNotification() {
        overlayLifecycle.updateForegroundNotification(currentGhostMode, effectiveGhostMode)
    }

    override fun onDestroy() {
        super.onDestroy()
        stopDanceRoutine(resetToIdle = false)
        isDarkFlashlightActive = false
        RoutineEngine.isBrainFrozenForGhost = false
        semiGhostWakeTimeoutRunnable = null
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
        try { SmartMeaningEngine.unloadNow() } catch (_: Exception) {}
        try { BrainManager.flushNow(this) } catch (_: Exception) {}
        try { BrainAutonomy.flushNow(this) } catch (_: Exception) {}
        try { cancelPhysicsThrow() } catch (_: Exception) {}
        try { dismissPeekABoo(popBack = false) } catch (_: Exception) {}
        try { dismissBuddyTwin(withBurst = false) } catch (_: Exception) {}
        try { touchCoordinator?.release(); touchCoordinator = null } catch (_: Exception) {}
        try { queryRouter?.clearPending(); queryRouter = null } catch (_: Exception) {}
        try { stopChaseMyFinger() } catch (_: Exception) {}
        try { activeSpeechBubble?.dismissNow(); activeSpeechBubble = null } catch (_: Exception) {}
        try { overlayLifecycle.releaseAll(windowManager) } catch (_: Exception) {}
        try { serviceScope.cancel() } catch (e: Exception) { e.printStackTrace() }
        try {
            if (::overlayView.isInitialized) {
                windowManager.removeView(overlayView)
                overlayView.release()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun onBind(intent: Intent?): IBinder? {
        return null
    }

    private fun showWallLadder(wallX: Int, startY: Int, endY: Int, isLeftWall: Boolean) {
        if (!::windowManager.isInitialized || !::overlayView.isInitialized) return
        val fallbackSize = (160 * resources.displayMetrics.density).toInt()
        val viewH = if (overlayView.height > 0) overlayView.height else fallbackSize
        overlayLifecycle.showWallLadder(
            windowManager = windowManager,
            overlayWidth = overlayView.width,
            overlayHeight = viewH,
            bottomPadPx = getBottomVisualPadPx(viewH),
            startY = startY,
            endY = endY,
            isLeftWall = isLeftWall
        )
    }

    private fun hideWallLadder(immediate: Boolean = false) {
        if (!::windowManager.isInitialized) return
        overlayLifecycle.hideWallLadder(windowManager, immediate)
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
        if (::idleEngine.isInitialized && idleEngine.isSleeping) return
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
        if (::windowManager.isInitialized) {
            overlayLifecycle.setupFxOverlay(windowManager)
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
        BrainAutonomy.recordGrooming(this, GroomingEvent.HEADPAT)
        HapticFeedbackHelper.headpat(this)
        SoundChirpEngine.play(this, SoundChirpEngine.Chirp.HEADPAT)

        val viewW = if (::overlayView.isInitialized && overlayView.width > 0) overlayView.width else (160 * resources.displayMetrics.density).toInt()
        val viewH = if (::overlayView.isInitialized && overlayView.height > 0) overlayView.height else viewW
        overlayLifecycle.fxOverlayView?.burstHeartsAndSparkles(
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
                BrainAutonomy.recordGrooming(this, GroomingEvent.DISCOVERY_PRAISED)
                HapticFeedbackHelper.headpat(this)
                SoundChirpEngine.play(this, SoundChirpEngine.Chirp.HEADPAT)
                val viewW = if (overlayView.width > 0) overlayView.width else (160 * resources.displayMetrics.density).toInt()
                overlayLifecycle.fxOverlayView?.burstHeartsAndSparkles(layoutParams.x + viewW * 0.5f, layoutParams.y + viewW * 0.4f, includeHearts = true)
                idleEngine.targetState.activeProp = PropType.NONE
                showSpeechBubble("Yay! Kept in ToyBox! ${discovery.emoji}", layoutParams.x, layoutParams.y)
                scheduleResetToIdle(1400L, scheduleNextWander = true)
            }
        }
        val pocket = Runnable {
            if (pendingShowDiscovery === discovery) {
                pendingShowDiscovery = null
                if (!idleEngine.isSleeping) {
                    idleEngine.targetState.activeProp = PropType.NONE
                    scheduleResetToIdle(350L, scheduleNextWander = true)
                }
            }
        }
        pendingDiscoveryPocketRunnable = pocket
        handler.postDelayed(pocket, 18_000L)
    }

    private fun maybeTriggerPlayfulEasterEgg() {
        if (idleEngine.isSleeping || isQuietNow() || effectiveGhostMode != GhostModePolicy.MODE_INTERACTIVE || isPhysicsActive || peekOverlayView != null || twinView != null) return
        val isPlayfulMood = MoodEngine.currentMood == com.devenlucaz.doscom.personality.UserMood.HYPED ||
            MoodEngine.currentMood == com.devenlucaz.doscom.personality.UserMood.SILLY
        val choice = BrainAutonomy.evaluatePlayfulEvent(
            context = this,
            isBirthday = BirthdaySystem.isUserBirthday(this) || BirthdaySystem.isDosComBirthday(this),
            isPlayfulMood = isPlayfulMood,
            brainCategory = BrainManager.brain.getTopCategory()
        )
        when (choice) {
            PlayfulChoice.BUDDY_TWIN -> {
                if ((System.currentTimeMillis() - lastTwinSpawnMs) > 20 * 60 * 1000L) {
                    BrainAutonomy.recordChoice(this, "buddy_twin")
                    spawnBuddyTwin(20_000L)
                }
            }
            PlayfulChoice.PEEK_A_BOO -> {
                if (ModeManager.getMode(this) != CompanionMode.ALIVE) {
                    BrainAutonomy.recordChoice(this, "peek_a_boo")
                    startPeekABoo()
                }
            }
            PlayfulChoice.NONE -> {
                val idleMs = System.currentTimeMillis() - BrainInput.lastInteractionTimeMs
                if (idleMs > 90_000L && ModeManager.getMode(this) != CompanionMode.ALIVE && Random.nextFloat() < 0.28f) {
                    val viewW = if (::overlayView.isInitialized && overlayView.width > 0) overlayView.width else (160 * resources.displayMetrics.density).toInt()
                    idleEngine.targetState.activeProp = PropType.NONE
                    idleEngine.targetState.bodyRotationY = 0f
                    idleEngine.targetState.antennaGlow = 1.55f
                    idleEngine.targetState.animationName = "Idle_B"
                    overlayLifecycle.fxOverlayView?.spawnRippleRing(layoutParams.x + viewW * 0.5f, layoutParams.y + viewW * 0.42f)
                    scheduleResetToIdle(2600L)
                }
            }
        }
    }

    private fun startPeekABoo() {
        if (peekOverlayView != null || !::overlayView.isInitialized || !::windowManager.isInitialized) return
        val density = resources.displayMetrics.density
        val screenW = ScreenMetrics.getScreenWidth(this)
        val viewW = if (overlayView.width > 0) overlayView.width else (160 * density).toInt()
        val isLeft = (layoutParams.x + viewW / 2) < screenW / 2
        val peekW = (48 * density).toInt()
        val peekH = (80 * density).toInt()
        val bottomInset = ScreenMetrics.getBottomSystemInset(this)
        val peekY = (layoutParams.y + viewW / 2 - peekH / 2).coerceIn((60 * density).toInt(), max((60 * density).toInt(), ScreenMetrics.getScreenHeight(this) - bottomInset - peekH - (16 * density).toInt()))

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
            overlayLifecycle.fxOverlayView?.burstHeartsAndSparkles(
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
            overlayLifecycle.fxOverlayView?.burstHeartsAndSparkles(twinX + sizePx * 0.5f, twinY + sizePx * 0.45f, includeHearts = false)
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
            overlayLifecycle.fxOverlayView?.burstHeartsAndSparkles(loc[0] + twin.width * 0.5f, loc[1] + twin.height * 0.5f, includeHearts = false)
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
                overlayLifecycle.fxOverlayView?.addFootprint(event.rawX, ScreenMetrics.getScreenHeight(this) - stripH + event.y, Color.parseColor("#FF6B9E"))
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
            if (state.squashFactor < 0.99f) {
                idleEngine.targetState.squashY = state.squashFactor
                idleEngine.targetState.scaleX = (1f / kotlin.math.sqrt(state.squashFactor)).coerceIn(0.85f, 1.30f)
            }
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
        if (vy < -280f * density) {
            val jumpChain = ClipChainGrammar.jumpLaunchChain()
            idleEngine.targetState.animationName = jumpChain[0].animName
            idleEngine.targetState.animationPlayOnce = jumpChain[0].playOnce
            handler.postDelayed({
                if (isPhysicsActive && !idleEngine.isSleeping) {
                    idleEngine.targetState.animationName = jumpChain[1].animName
                    idleEngine.targetState.animationPlayOnce = jumpChain[1].playOnce
                }
            }, jumpChain[0].durationMs)
        } else {
            idleEngine.targetState.animationName = "Jump_Idle"
            idleEngine.targetState.animationPlayOnce = false
        }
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
        if (wasHardBonk) {
            BrainAutonomy.recordGrooming(this, GroomingEvent.HARD_BONK)
        }
        if (idleEngine.isSleeping) return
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
                val perchChain = ClipChainGrammar.ledgePerchChain()
                idleEngine.targetState.animationName = perchChain[0].animName
                idleEngine.targetState.animationPlayOnce = perchChain[0].playOnce
                handler.postDelayed({
                    if (isPerchingOnLedge && !idleEngine.isSleeping) {
                        idleEngine.targetState.animationName = perchChain[1].animName
                        idleEngine.targetState.animationPlayOnce = perchChain[1].playOnce
                    }
                }, perchChain[0].durationMs)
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
        val isFlingDismiss = GhostModePolicy.isFlingDismissDrag(releaseVx, releaseVy, density)
        // Gentle slow drags merely reposition DosCom; only fast angry flings penalize trust & learn quiet strikes
        if (wasQuickDismiss && isFlingDismiss && effectiveGhostMode == GhostModePolicy.MODE_INTERACTIVE) {
            val cat = BrainInput.lastAppCategory
            val wasQuietAlready = AppPreferenceMemory.shouldBeQuiet(cat)
            BrainAutonomy.recordGrooming(this, GroomingEvent.SHOO_DISMISS)
            AppPreferenceMemory.recordShooDismiss(this, cat)
            RoutineEngine.reinforceLastInteraction(this, -0.45f)
            if (!wasQuietAlready && AppPreferenceMemory.shouldBeQuiet(cat)) {
                overlayView.alpha = 0.72f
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
            overlayLifecycle.syncTouchProxy(
                windowManager,
                layoutParams.x,
                layoutParams.y,
                overlayView.width,
                overlayView.height,
                getCurrentScale()
            )
            if (isDarkFlashlightActive) {
                val density = resources.displayMetrics.density
                val vw = if (overlayView.width > 0) overlayView.width else (160 * density).toInt()
                val vh = if (overlayView.height > 0) overlayView.height else vw
                val facingRight = idleEngine.targetState.bodyRotationY >= -5f
                val beamX = layoutParams.x + vw * 0.50f
                val beamY = layoutParams.y + vh * 0.42f
                overlayLifecycle.fxOverlayView?.setFlashlightCone(true, beamX, beamY, facingRight)
            }
        } catch (_: Exception) {}
    }

    private fun resolveForegroundPackage(): String {
        val watcherPkg = if (::appContextWatcher.isInitialized) appContextWatcher.lastPackage else ""
        if (watcherPkg.isNotBlank()) return watcherPkg
        return DosComAccessibilityService.instance?.getForegroundPackageName().orEmpty()
    }

    private fun evaluateAndApplyGhostState() {
        val mode = ModeManager.getMode(this)
        if (::appContextWatcher.isInitialized) {
            val watchForSemiGhost = currentGhostMode == GhostModePolicy.MODE_SEMI_GHOST &&
                PermissionHelper.hasUsageAccess(this)
            appContextWatcher.setPaused(mode == CompanionMode.ALIVE && !watchForSemiGhost)
        }
        val eval = GhostModePolicy.evaluate(
            userGhostMode = currentGhostMode,
            foregroundPkg = resolveForegroundPackage(),
            isImeOpen = isImeOpenNow,
            nowMs = System.currentTimeMillis(),
            semiWakeUntilMs = semiGhostWakeUntilMs,
            hasForegroundObserver = PermissionHelper.hasUsageAccess(this) || PermissionHelper.isAccessibilityGranted()
        )
        effectiveGhostMode = eval.effectiveGhostMode
        RoutineEngine.isBrainFrozenForGhost = eval.freezeBrainLearning
        syncAudioQuietFlag()
        if (::windowManager.isInitialized && ::overlayView.isInitialized && ::layoutParams.isInitialized) {
            val listener = touchCoordinator ?: return
            overlayLifecycle.applyGhostEvaluation(
                eval = eval,
                isQuietApp = AppPreferenceMemory.shouldBeQuiet(BrainInput.lastAppCategory),
                windowManager = windowManager,
                overlayView = overlayView,
                layoutParams = layoutParams,
                touchListener = listener,
                scale = getCurrentScale(),
                onUpdateLayout = { updateRobotLayout() }
            )
        }
        updateForegroundNotification()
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
        activeSpeechBubble?.dismissNow()
        val speechBubble = com.devenlucaz.doscom.ui.SpeechBubble(this)
        speechBubble.setText(text)
        speechBubble.autoDismissMs = autoDismissMs
        speechBubble.onBubbleClick = onClick
        speechBubble.onDismissed = {
            if (activeSpeechBubble === speechBubble) activeSpeechBubble = null
        }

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
        val statusBarHeight = ScreenMetrics.getStatusBarHeight(this)
        val bottomInset = ScreenMetrics.getBottomSystemInset(this)
        val fallbackSizePx = (160 * density).toInt()
        val viewW = if (::overlayView.isInitialized && overlayView.width > 0) overlayView.width else fallbackSizePx
        val visualCenterX = dosComX + viewW / 2
        val visualCenterY = dosComY + viewW / 2
        val visualHalfH = (getVisualHeightPx(viewW) * 0.5f).toInt()

        val isAbove = visualCenterY > (screenHeight - bottomInset) / 2
        speechBubble.setDirection(isAbove)
        speechBubble.measure(
            View.MeasureSpec.makeMeasureSpec((232 * density).toInt(), View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec((screenHeight * 0.45f).toInt(), View.MeasureSpec.AT_MOST)
        )
        val measuredW = speechBubble.measuredWidth.coerceAtLeast((88 * density).toInt())
        val measuredH = speechBubble.measuredHeight.coerceAtLeast((44 * density).toInt())

        val minX = (8 * density).toInt()
        val maxX = max(minX, screenWidth - measuredW - minX)
        params.x = (visualCenterX - measuredW / 2).coerceIn(minX, maxX)

        val minY = statusBarHeight + (4 * density).toInt()
        val maxY = max(minY, screenHeight - bottomInset - measuredH - (4 * density).toInt())
        val rawY = if (isAbove) {
            visualCenterY - visualHalfH - measuredH - (4 * density).toInt()
        } else {
            visualCenterY + visualHalfH + (6 * density).toInt()
        }
        params.y = rawY.coerceIn(minY, maxY)

        try {
            windowManager.addView(speechBubble, params)
            activeSpeechBubble = speechBubble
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
                    if (!idleEngine.isSleeping) {
                        idleEngine.targetState.animationName = "Idle_A"
                        idleEngine.targetState.antennaGlow = 1f
                        idleEngine.targetState.bodyOffsetY = 0f
                    }
                }, 800)
            },
            onVoiceStart = {
                idleEngine.interact()
                idleEngine.targetState.antennaGlow = 1.65f
                idleEngine.targetState.animationName = "Idle_B"
                idleEngine.targetState.animationPlayOnce = false
            },
            onVoiceError = {
                showSpeechBubble("Couldn't hear that, try typing or grant Mic permission!", layoutParams.x, layoutParams.y)
                idleEngine.interact()
                idleEngine.targetState.antennaGlow = 1f
                idleEngine.targetState.animationName = "Idle_A"
                idleEngine.targetState.animationPlayOnce = false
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
        layoutParams.flags = layoutParams.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        updateRobotLayout()
        idleEngine.interact()
        queryRouter?.route(query, screenshot)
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
            val liveSafety = ActionSafetyShield.evaluate(pattern, (queryRouter?.buildActionContext(params["target"].orEmpty()) ?: ActionContext()))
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
        BrainAutonomy.recordGrooming(this, GroomingEvent.VERNUX_COMMAND)
        val appLabel = if (::appContextWatcher.isInitialized) appContextWatcher.lastAppLabel else "this app"
        val learnedBadge = if (learned) " (learned!)" else ""

        when (pattern.id) {
            "creature_nap" -> {
                RoutineEngine.interruptCurrentActivity(this, wanderEngine, idleEngine, scheduleNext = false)
                idleEngine.triggerBookNap(explicitUserCommand = true)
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
                    exploreBounds = bounds.safeMinX to bounds.safeMaxX,
                    onDiscovery = { d ->
                        if (ModeManager.getMode(this) != CompanionMode.ALIVE) {
                            showDiscoveryShowAndTell(d)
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
                idleEngine.targetState.activeProp = PropType.PARTY_HORN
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
                if (effectiveGhostMode == GhostModePolicy.MODE_INTERACTIVE && ::overlayView.isInitialized) overlayView.alpha = 0.72f
                showSpeechBubble(
                    VernuxResponseFormatter.formatReply("Quiet in $appLabel ✓", "Got it! Staying quiet in $appLabel!", style, "🤫"),
                    layoutParams.x, layoutParams.y
                )
            }
            "creature_quiet_off" -> {
                AppPreferenceMemory.setExplicitQuiet(this, BrainInput.lastAppCategory, false)
                if (effectiveGhostMode == GhostModePolicy.MODE_INTERACTIVE && ::overlayView.isInitialized) overlayView.alpha = 1.0f
                showSpeechBubble(
                    VernuxResponseFormatter.formatReply("Active in $appLabel ✓", "Yay! Back to playful mode in $appLabel!", style, "✨"),
                    layoutParams.x, layoutParams.y
                )
            }
            "creature_treasures" -> {
                showSpeechBubble(com.devenlucaz.doscom.systems.DiscoverySystem.formatCollectionSummary(), layoutParams.x, layoutParams.y, autoDismissMs = 7000L)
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
            "creature_dance" -> {
                if (idleEngine.isSleeping) idleEngine.wakeUp()
                val vibe = params["vibe"]
                val chillOverride = when (vibe) {
                    "CHILL" -> true
                    "PARTY" -> false
                    else -> null
                }
                if (chillOverride != null) DanceChoreographyEngine.setChillPreference(this, chillOverride)
                startDanceRoutine(durationMs = 20_000L, explicitCommand = true, chillOverride = chillOverride)
                val msg = if (chillOverride == true) {
                    VernuxResponseFormatter.formatReply("Chill dance vibe ✓$learnedBadge", "Putting on a smooth chill groove! 🎵", style, "🎧")
                } else {
                    VernuxResponseFormatter.formatReply("Dance mix started ✓$learnedBadge", "Watch these groove moves! 🕺", style, "🎵")
                }
                showSpeechBubble(msg, layoutParams.x, layoutParams.y)
            }
            "creature_stop_dance" -> {
                stopDanceRoutine(resetToIdle = true)
                showSpeechBubble(
                    VernuxResponseFormatter.formatReply("Dance stopped ✓", "Catching my breath! ✨", style, "😌"),
                    layoutParams.x, layoutParams.y
                )
            }
            "creature_teach_dance" -> {
                if (idleEngine.isSleeping) idleEngine.wakeUp()
                val rawSteps = params["steps"].orEmpty().ifBlank { originalQuery }
                val parsed = DanceChoreographyEngine.parseTaughtSteps(rawSteps)
                if (parsed.isEmpty()) {
                    showSpeechBubble(
                        "Try: \"teach dance slide bounce spin wave\" or \"teach dance pop jump cheer\"!",
                        layoutParams.x, layoutParams.y, autoDismissMs = 6000L
                    )
                } else {
                    DanceChoreographyEngine.saveTaughtSequence(this, rawSteps, parsed)
                    DanceChoreographyEngine.setChillPreference(this, false)
                    startDanceRoutine(durationMs = 16_000L, explicitCommand = true, chillOverride = false)
                    val moveNames = parsed.joinToString(" → ") { it.animName.substringBefore("_Attack_").replace("Running_Strafe_", "Strafe ") }
                    showSpeechBubble(
                        VernuxResponseFormatter.formatReply("Taught: $moveNames ✓", "Learned your combo! Watch: $moveNames ✨", style, "🕺"),
                        layoutParams.x, layoutParams.y, autoDismissMs = 5500L
                    )
                }
            }
            "creature_magic_trick" -> {
                if (idleEngine.isSleeping) idleEngine.wakeUp()
                stopDanceRoutine(resetToIdle = false)
                updateRoomDarknessFlashlight(false)
                RoutineEngine.interruptCurrentActivity(this, wanderEngine, idleEngine, scheduleNext = false)
                val chain = ClipChainGrammar.magicRitualChain()
                val viewW = if (::overlayView.isInitialized && overlayView.width > 0) overlayView.width else (160 * resources.displayMetrics.density).toInt()
                fun runMagicStep(idx: Int) {
                    if (idx >= chain.size || idleEngine.isSleeping) {
                        scheduleResetToIdle(350L, scheduleNextWander = true)
                        return
                    }
                    val st = chain[idx]
                    idleEngine.targetState.bodyRotationY = 0f
                    idleEngine.targetState.animationName = st.animName
                    idleEngine.targetState.animationPlayOnce = st.playOnce
                    idleEngine.targetState.antennaGlow = st.glow ?: 1.65f
                    if (idx == 1 || idx == 2) {
                        overlayLifecycle.fxOverlayView?.burstMagicSparks(layoutParams.x + viewW * 0.5f, layoutParams.y + viewW * 0.40f)
                    }
                    handler.postDelayed({ runMagicStep(idx + 1) }, st.durationMs)
                }
                runMagicStep(0)
                showSpeechBubble(
                    VernuxResponseFormatter.formatReply("Cosmic spell ✨$learnedBadge", "Abracadabra — cosmic sparkles! ✨", style, "🪄"),
                    layoutParams.x, layoutParams.y
                )
            }
            "creature_knight_fight" -> {
                if (idleEngine.isSleeping) idleEngine.wakeUp()
                stopDanceRoutine(resetToIdle = false)
                updateRoomDarknessFlashlight(false)
                RoutineEngine.interruptCurrentActivity(this, wanderEngine, idleEngine, scheduleNext = false)
                val viewW = if (::overlayView.isInitialized && overlayView.width > 0) overlayView.width else (160 * resources.displayMetrics.density).toInt()
                val combo = listOf(
                    "Melee_1H_Attack_Jump_Chop" to 950L,
                    "Melee_1H_Attack_Slice_Horizontal" to 850L,
                    "Melee_Unarmed_Attack_Kick" to 900L,
                    "Cheering" to 1200L
                )
                idleEngine.targetState.activeProp = PropType.NONE
                fun stepCombo(idx: Int) {
                    if (idx >= combo.size || idleEngine.isSleeping) {
                        scheduleResetToIdle(350L, scheduleNextWander = true)
                        return
                    }
                    val (clip, dur) = combo[idx]
                    idleEngine.targetState.bodyRotationY = -12f
                    idleEngine.targetState.animationName = clip
                    idleEngine.targetState.animationPlayOnce = true
                    idleEngine.targetState.antennaGlow = 1.6f
                    overlayLifecycle.fxOverlayView?.burstElectricSparks(layoutParams.x + viewW * 0.55f, layoutParams.y + viewW * 0.48f)
                    handler.postDelayed({ stepCombo(idx + 1) }, dur)
                }
                stepCombo(0)
                showSpeechBubble(
                    VernuxResponseFormatter.formatReply("Knight combo! ⚔️$learnedBadge", "Hi-yah! Sword combo unleashed! ⚔️", style, "⚔️"),
                    layoutParams.x, layoutParams.y
                )
            }
            "creature_party_time" -> {
                if (idleEngine.isSleeping) idleEngine.wakeUp()
                val viewW = if (::overlayView.isInitialized && overlayView.width > 0) overlayView.width else (160 * resources.displayMetrics.density).toInt()
                DanceChoreographyEngine.setChillPreference(this, false)
                startDanceRoutine(durationMs = 22_000L, explicitCommand = true, chillOverride = false)
                overlayLifecycle.fxOverlayView?.burstConfettiAndParty(layoutParams.x + viewW * 0.5f, layoutParams.y + viewW * 0.35f)
                syncAudioQuietFlag()
                SoundChirpEngine.play(this, SoundChirpEngine.Chirp.HAPPY)
                showSpeechBubble(
                    VernuxResponseFormatter.formatReply("Party time! 🎉$learnedBadge", "Let's celebrate! Confetti & dance mix! 🎉", style, "🥳"),
                    layoutParams.x, layoutParams.y
                )
            }
            "creature_play_dead" -> {
                if (idleEngine.isSleeping) idleEngine.wakeUp()
                stopDanceRoutine(resetToIdle = false)
                updateRoomDarknessFlashlight(false)
                RoutineEngine.interruptCurrentActivity(this, wanderEngine, idleEngine, scheduleNext = false)
                val viewW = if (::overlayView.isInitialized && overlayView.width > 0) overlayView.width else (160 * resources.displayMetrics.density).toInt()
                idleEngine.targetState.activeProp = PropType.NONE
                idleEngine.targetState.bodyRotationY = -30f
                idleEngine.targetState.antennaGlow = 0.35f
                idleEngine.targetState.animationName = "Death_A"
                idleEngine.targetState.animationPlayOnce = true
                overlayLifecycle.fxOverlayView?.spawnRippleRing(layoutParams.x + viewW * 0.5f, layoutParams.y + viewW * 0.65f, Color.parseColor("#FF6B9E"))
                showSpeechBubble(
                    VernuxResponseFormatter.formatReply("Dramatic flop 💀", "Blegh... *dramatic flop* 😵", style, "💀"),
                    layoutParams.x, layoutParams.y, autoDismissMs = 2400L
                )
                handler.postDelayed({
                    if (!idleEngine.isSleeping) {
                        idleEngine.targetState.bodyRotationY = 0f
                        idleEngine.targetState.antennaGlow = 1.35f
                        idleEngine.targetState.animationName = "Sit_Floor_StandUp"
                        idleEngine.targetState.animationPlayOnce = true
                        scheduleResetToIdle(1100L, scheduleNextWander = true)
                    }
                }, 2500L)
            }
            "tool_torch_on" -> {
                val ok = VernuxActionExecutor.setFlashlight(this, true).isSuccess
                if (ok && !idleEngine.isSleeping) {
                    idleEngine.targetState.activeProp = PropType.FLASHLIGHT
                    idleEngine.targetState.animationName = "Idle_B"
                    scheduleResetToIdle(4500L, scheduleNextWander = true)
                }
                val msg = if (ok) {
                    VernuxResponseFormatter.formatReply("Torch on ✓", "Light beam ready!", style, "🔦")
                } else {
                    VernuxResponseFormatter.formatReply("Torch unavailable.", "Couldn't reach the flashlight!", style)
                }
                showSpeechBubble(msg, layoutParams.x, layoutParams.y)
            }
            "tool_torch_off" -> {
                val ok = VernuxActionExecutor.setFlashlight(this, false).isSuccess
                if (idleEngine.targetState.activeProp == PropType.FLASHLIGHT) {
                    idleEngine.targetState.activeProp = PropType.NONE
                }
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
                    val postCheckCtx = queryRouter?.buildActionContext(visibleOverride = text)
                        ?: ActionContext(visibleTextSnippet = text)
                    val postSafety = ActionSafetyShield.evaluate(pattern, postCheckCtx)
                    if (!postSafety.allowed) {
                        withContext(Dispatchers.Main) {
                            showSpeechBubble(VernuxResponseFormatter.formatBlocked(postSafety, style), layoutParams.x, layoutParams.y, autoDismissMs = 6500L)
                        }
                        return@launch
                    }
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
                idleEngine.triggerBookNap(explicitUserCommand = true)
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
                if (effectiveGhostMode == GhostModePolicy.MODE_INTERACTIVE && ::overlayView.isInitialized) overlayView.alpha = 1.0f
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
        val keywords = com.devenlucaz.doscom.screen.KeywordExtractor.extractKeywords(query).second
        if (keywords.isBlank()) {
            showSpeechBubble("Find what? Try \"find search\" or \"find settings\"!", layoutParams.x, layoutParams.y)
            return
        }
        val accessibilityService = DosComAccessibilityService.instance
        if (accessibilityService == null && screenshot == null) {
            val msg = if (ScreenshotHelper.hasPermission()) {
                "Screen capture missed — enable Accessibility or retry Screen Vision in Settings."
            } else {
                "Enable Accessibility or Screen Vision in Settings so I can see the screen! 👀"
            }
            showSpeechBubble(msg, layoutParams.x, layoutParams.y, autoDismissMs = 6000L)
            return
        }

        showSpeechBubble("Looking for \"$keywords\"...", layoutParams.x, layoutParams.y)
        if (!idleEngine.isSleeping) {
            idleEngine.targetState.activeProp = PropType.DETECTIVE_HAT
        }

        serviceScope.launch {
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
                    val hint = if (accessibilityService == null) {
                        "👀 Couldn't spot \"$keywords\" via OCR — enable Accessibility for sharper icon/button search!"
                    } else {
                        "👀 Couldn't spot \"$keywords\" on this screen."
                    }
                    showSpeechBubble(hint, layoutParams.x, layoutParams.y, autoDismissMs = 5000L)
                    idleEngine.targetState.bodyRotation = 15f
                    handler.postDelayed({
                        idleEngine.targetState.bodyRotation = -15f
                        handler.postDelayed({
                            idleEngine.targetState.bodyRotation = 0f
                            if (idleEngine.targetState.activeProp == PropType.DETECTIVE_HAT) {
                                idleEngine.targetState.activeProp = PropType.NONE
                            }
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

                    val bottomInset = ScreenMetrics.getBottomSystemInset(this@CompanionOverlayService)
                    val edgeOffset = getHorizontalEdgeOffsetPx(charSize)
                    val bottomPad = getBottomVisualPadPx(charSize)
                    var finalX = (centerX - charSize / 2f).roundToInt()
                    var finalY = (centerY - charSize / 2f).roundToInt()
                    finalX = max(-edgeOffset, min(finalX, screenWidth - charSize + edgeOffset))
                    finalY = max(-bottomPad, min(finalY, screenHeight - charSize - statusBarHeight - bottomInset + bottomPad))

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
                                    if (idleEngine.targetState.activeProp == PropType.DETECTIVE_HAT) {
                                        idleEngine.targetState.activeProp = PropType.NONE
                                    }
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
                idleEngine.targetState.activeProp = PropType.TINY_PHONE
                idleEngine.targetState.bodyRotation = 12f
                idleEngine.targetState.bodyRotationY = 0f
                idleEngine.targetState.antennaGlow = 1.35f
                idleEngine.targetState.animationName = "Waving"
                idleEngine.targetState.animationPlayOnce = true
                val now = System.currentTimeMillis()
                if (!isMutedByFullGhost() && ModeManager.getMode(this) != CompanionMode.ALIVE && !isQuietNow() && now - lastChirpAppNotifMs > 18_000L) {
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

    private fun startDanceRoutine(
        durationMs: Long,
        explicitCommand: Boolean,
        chillOverride: Boolean? = null
    ) {
        if (!::idleEngine.isInitialized || idleEngine.isSleeping) return
        stopDanceRoutine(resetToIdle = false)
        updateRoomDarknessFlashlight(false)
        RoutineEngine.interruptCurrentActivity(this, wanderEngine, idleEngine, scheduleNext = false)

        val bounds = getWanderBounds()
        val pad = (22 * resources.displayMetrics.density).toInt()
        val stageMin = (bounds.minX + pad).coerceAtMost(bounds.maxX)
        val stageMax = (bounds.maxX - pad).coerceAtLeast(stageMin)
        if (layoutParams.x !in stageMin..stageMax) {
            layoutParams.x = layoutParams.x.coerceIn(stageMin, stageMax)
            updateRobotLayout()
        }

        isDancingNow = true
        isMusicDanceAuto = !explicitCommand
        val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        val isNight = hour >= 22 || hour < 6
        val isChill = chillOverride ?: (DanceChoreographyEngine.isChillPreferred(this) || (isNight && !explicitCommand))
        val taught = DanceChoreographyEngine.loadTaughtSteps(this)

        idleEngine.targetState.activeProp = PropType.NONE

        var queue = DanceChoreographyEngine.buildMixSequence(isChill, taught)
        var stepIdx = 0
        var currentStep = queue[0]
        var stepStartedAtMs = System.currentTimeMillis()
        val density = resources.displayMetrics.density

        fun playNextStep() {
            if (!isDancingNow || !::idleEngine.isInitialized || idleEngine.isSleeping || isPhysicsActive) {
                stopDanceRoutine(resetToIdle = false)
                return
            }
            if (stepIdx >= queue.size) {
                queue = DanceChoreographyEngine.buildMixSequence(isChill, taught)
                stepIdx = 0
            }
            val step = queue[stepIdx++]
            currentStep = step
            stepStartedAtMs = System.currentTimeMillis()
            idleEngine.targetState.bodyRotationY = step.yawDeg
            idleEngine.targetState.antennaGlow = step.glow
            idleEngine.targetState.animationName = step.animName
            idleEngine.targetState.animationPlayOnce = step.playOnce
            if (step.fxPulse && !isMutedByFullGhost()) {
                val vw = if (::overlayView.isInitialized && overlayView.width > 0) overlayView.width else (160 * density).toInt()
                overlayLifecycle.fxOverlayView?.burstMusicNotes(
                    layoutParams.x + vw * 0.5f,
                    layoutParams.y + vw * 0.30f,
                    includePulseRing = !isChill
                )
            }
            val r = Runnable { playNextStep() }
            danceStepRunnable = r
            val speed = idleEngine.animSpeedMultiplier.coerceIn(0.4f, 2.2f)
            handler.postDelayed(r, (step.durationMs / speed).toLong().coerceAtLeast(450L))
        }

        val beatDriver = object : Runnable {
            override fun run() {
                if (!isDancingNow || !::idleEngine.isInitialized || idleEngine.isSleeping || isPhysicsActive) return
                val elapsed = System.currentTimeMillis() - stepStartedAtMs
                val beat = DanceChoreographyEngine.computeBeatMotion(currentStep, elapsed, isChill, density)
                idleEngine.targetState.bodyOffsetX = beat.offsetX
                idleEngine.targetState.bodyOffsetY = beat.offsetY
                idleEngine.targetState.bodyRotation = beat.tiltDeg
                idleEngine.targetState.scaleX = beat.scaleX
                idleEngine.targetState.squashY = beat.squashY
                idleEngine.targetState.antennaGlow = beat.glow
                handler.postDelayed(this, 33L)
            }
        }

        playNextStep()
        danceBeatRunnable = beatDriver
        handler.postDelayed(beatDriver, 33L)

        val stopCheck = Runnable {
            val am = getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
            if (isMusicDanceAuto && am.isMusicActive && !idleEngine.isSleeping && !isMutedByFullGhost()) {
                startDanceRoutine(durationMs = 24_000L, explicitCommand = false, chillOverride = chillOverride)
            } else {
                stopDanceRoutine(resetToIdle = true)
            }
        }
        danceStopRunnable = stopCheck
        handler.postDelayed(stopCheck, durationMs)
    }

    private fun stopDanceRoutine(resetToIdle: Boolean) {
        danceBeatRunnable?.let { handler.removeCallbacks(it) }
        danceStepRunnable?.let { handler.removeCallbacks(it) }
        danceStopRunnable?.let { handler.removeCallbacks(it) }
        danceBeatRunnable = null
        danceStepRunnable = null
        danceStopRunnable = null
        val wasDancing = isDancingNow
        isDancingNow = false
        isMusicDanceAuto = false
        if (::idleEngine.isInitialized) {
            idleEngine.targetState.bodyOffsetX = 0f
            idleEngine.targetState.bodyOffsetY = 0f
            idleEngine.targetState.bodyRotation = 0f
            idleEngine.targetState.scaleX = 1f
            idleEngine.targetState.squashY = 1f
        }
        if (resetToIdle && wasDancing && ::idleEngine.isInitialized && !idleEngine.isSleeping) {
            idleEngine.targetState.activeProp = PropType.NONE
            idleEngine.targetState.bodyRotationY = 0f
            idleEngine.targetState.antennaGlow = 1f
            idleEngine.targetState.animationName = "Idle_A"
            idleEngine.targetState.animationPlayOnce = false
            if (::wanderEngine.isInitialized) wanderEngine.scheduleWander()
        }
    }

    private fun updateRoomDarknessFlashlight(isDark: Boolean) {
        if (!::idleEngine.isInitialized || !::layoutParams.isInitialized) return
        if (!isDark || idleEngine.isSleeping || isDancingNow || isPhysicsActive || isMutedByFullGhost() ||
            ModeManager.getMode(this) == CompanionMode.ALIVE
        ) {
            if (isDarkFlashlightActive) {
                isDarkFlashlightActive = false
                overlayLifecycle.fxOverlayView?.setFlashlightCone(false)
                idleEngine.targetState.activeProp = PropType.NONE
                if (!idleEngine.isSleeping && !isDancingNow && idleEngine.targetState.animationName == "Sneaking") {
                    idleEngine.targetState.animationName = "Idle_A"
                }
            }
            return
        }
        if (!isDarkFlashlightActive) {
            isDarkFlashlightActive = true
            idleEngine.targetState.activeProp = PropType.NONE
            idleEngine.targetState.antennaGlow = 1.85f
            idleEngine.targetState.animationName = "Sneaking"
            idleEngine.targetState.animationPlayOnce = false
        }
        val vw = if (::overlayView.isInitialized && overlayView.width > 0) overlayView.width else (160 * resources.displayMetrics.density).toInt()
        val vh = if (::overlayView.isInitialized && overlayView.height > 0) overlayView.height else vw
        val facingRight = idleEngine.targetState.bodyRotationY >= -5f
        overlayLifecycle.fxOverlayView?.setFlashlightCone(
            enabled = true,
            originX = layoutParams.x + vw * 0.50f,
            originY = layoutParams.y + vh * 0.42f,
            facingRight = facingRight
        )
    }

    private fun handleGravityTilt(gravityX: Float, strongTilt: Boolean) {
        if (!::idleEngine.isInitialized || !::layoutParams.isInitialized) return
        if (idleEngine.isSleeping || isPhysicsActive || isPerchingOnLedge || isClingingToWallOrCeiling ||
            isDancingNow || isImeOpenNow || touchCoordinator?.isDragging == true ||
            effectiveGhostMode == GhostModePolicy.MODE_FULL_GHOST ||
            ModeManager.getMode(this) == CompanionMode.ALIVE ||
            AppPreferenceMemory.shouldBeQuiet(BrainInput.lastAppCategory)
        ) {
            if (!strongTilt && kotlin.math.abs(idleEngine.targetState.bodyRotation) in 1f..24f) {
                idleEngine.targetState.bodyRotation = 0f
            }
            return
        }

        if (!strongTilt) {
            idleEngine.targetState.bodyRotation = 0f
            if (idleEngine.targetState.animationName == "Dodge_Left" ||
                idleEngine.targetState.animationName == "Dodge_Right"
            ) {
                idleEngine.targetState.animationName = "Idle_A"
                idleEngine.targetState.animationPlayOnce = false
            }
            return
        }

        val density = resources.displayMetrics.density
        val bounds = getWanderBounds()
        // Positive accelerometer X tilts phone LEFT side down -> slide right-to-left (-X)
        val dx = (-gravityX * 3.8f * density).toInt()
        val nextX = (layoutParams.x + dx).coerceIn(bounds.minX, bounds.maxX)
        idleEngine.targetState.bodyRotation = (-gravityX * 2.3f).coerceIn(-18f, 18f)
        idleEngine.targetState.bodyRotationY = if (dx < 0) -25f else 25f
        idleEngine.targetState.animationName = if (dx < 0) "Dodge_Left" else "Dodge_Right"
        idleEngine.targetState.animationPlayOnce = false

        if (nextX != layoutParams.x) {
            if (::wanderEngine.isInitialized) wanderEngine.cancelWander()
            layoutParams.x = nextX
            updateRobotLayout()
            val now = System.currentTimeMillis()
            if (now - lastTiltSurfMs >= 210L && !isMutedByFullGhost()) {
                lastTiltSurfMs = now
                val vw = if (::overlayView.isInitialized && overlayView.width > 0) overlayView.width else (160 * density).toInt()
                val vh = if (::overlayView.isInitialized && overlayView.height > 0) overlayView.height else vw
                overlayLifecycle.fxOverlayView?.addFootprint(
                    layoutParams.x + vw * 0.5f,
                    layoutParams.y + vh - getBottomVisualPadPx(vh) - (4 * density)
                )
            }
        }
    }

    private fun handleAppCategoryReaction(categoryName: String) {
        if (!::idleEngine.isInitialized || !::layoutParams.isInitialized) return
        if (idleEngine.isSleeping) return
        val category = runCatching { AppCategory.valueOf(categoryName) }.getOrDefault(AppCategory.OTHER)
        BrainInput.recordAppSwitch(category)
        if (currentGhostMode == GhostModePolicy.MODE_SEMI_GHOST) {
            evaluateAndApplyGhostState()
        }

        if (isPerchingOnLedge) {
            isPerchingOnLedge = false
            startPhysicsThrow(0f, 90f * resources.displayMetrics.density)
        }

        val mode = ModeManager.getMode(this)
        if (mode == CompanionMode.ALIVE) return

        RoutineEngine.interruptCurrentActivity(
            this,
            wanderEngine,
            idleEngine,
            scheduleNext = false,
            penalizeIfPending = false
        )
        appReactionResetRunnable?.let { handler.removeCallbacks(it) }
        lastAppReactionMs = System.currentTimeMillis()

        // Learned Quiet Mode: stay subtle, semi-translucent & out of the way in shooed apps
        if (AppPreferenceMemory.shouldBeQuiet(category)) {
            if (effectiveGhostMode == GhostModePolicy.MODE_INTERACTIVE && ::overlayView.isInitialized) {
                overlayView.alpha = 0.72f
            }
            idleEngine.targetState.activeProp = PropType.NONE
            idleEngine.targetState.bodyRotationY = -15f
            idleEngine.targetState.antennaGlow = 0.65f
            idleEngine.targetState.animationName = "Sit_Floor_Idle"
            idleEngine.targetState.animationPlayOnce = false
            return
        } else if (effectiveGhostMode == GhostModePolicy.MODE_INTERACTIVE && ::overlayView.isInitialized && overlayView.alpha < 0.99f) {
            overlayView.alpha = 1.0f
        }

        var bubbleText: String? = null
        val animDuration = 5000L

        when (categoryName) {
            "MUSIC" -> {
                startDanceRoutine(durationMs = 24_000L, explicitCommand = false)
                bubbleText = "Ooh, what are we listening to? 🎵"
            }
            "VIDEO" -> {
                stopDanceRoutine(resetToIdle = false)
                updateRoomDarknessFlashlight(false)
                val bounds = getWanderBounds()
                val screenW = ScreenMetrics.getScreenWidth(this)
                val fallback = (160 * resources.displayMetrics.density).toInt()
                val viewW = if (::overlayView.isInitialized && overlayView.width > 0) overlayView.width else fallback
                val seatX = if (layoutParams.x + viewW / 2 < screenW / 2) bounds.minX else bounds.maxX
                wanderEngine.walkTo(destX = seatX, destY = bounds.floorY) {
                    if (!idleEngine.isSleeping) {
                        idleEngine.targetState.activeProp = PropType.NONE
                        idleEngine.targetState.bodyRotationY = if (seatX == bounds.minX) 22f else -22f
                        idleEngine.targetState.antennaGlow = 0.55f
                        idleEngine.targetState.animationName = "Sit_Floor_Idle"
                        idleEngine.targetState.animationPlayOnce = false
                    }
                }
                bubbleText = "Movie corner ready! 🍿"
            }
            "CAMERA" -> {
                stopDanceRoutine(resetToIdle = false)
                idleEngine.targetState.activeProp = PropType.NONE
                when (Random.nextInt(3)) {
                    0 -> {
                        idleEngine.targetState.animationName = "Waving"
                        idleEngine.targetState.animationPlayOnce = true
                    }
                    1 -> {
                        idleEngine.targetState.animationName = "Dance_PopLock"
                        idleEngine.targetState.animationPlayOnce = true
                    }
                    else -> {
                        idleEngine.targetState.animationName = "Cheering"
                        idleEngine.targetState.animationPlayOnce = true
                    }
                }
                idleEngine.targetState.bodyRotationY = 0f
                bubbleText = "Say cheese! 📸"
            }
            "MAPS" -> {
                idleEngine.targetState.activeProp = PropType.PIRATE_HAT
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
                idleEngine.targetState.activeProp = PropType.SUNGLASSES
                idleEngine.targetState.bodyRotationY = 0f
                idleEngine.targetState.antennaGlow = 1.5f
                idleEngine.targetState.animationName = "Ranged_Magic_Spellcasting"
                idleEngine.targetState.animationPlayOnce = true
                bubbleText = "Are we winning? 🎮"
            }
            "SOCIAL" -> {
                idleEngine.targetState.activeProp = PropType.TINY_PHONE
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

        if (!isMutedByFullGhost() && mode == CompanionMode.AWARE && bubbleText != null) {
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
