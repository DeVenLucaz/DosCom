package com.devenlucaz.doscom.service

import android.app.KeyguardManager
import android.content.Context
import android.graphics.Bitmap
import com.devenlucaz.doscom.ai.LocalSpeechEngine
import com.devenlucaz.doscom.ai.LocalVisionEngine
import com.devenlucaz.doscom.ai.MeaningPackManager
import com.devenlucaz.doscom.ai.SmartMeaningEngine
import com.devenlucaz.doscom.brain.BrainInput
import com.devenlucaz.doscom.brain.PersonalityEvent
import com.devenlucaz.doscom.brain.PersonalityGrowth
import com.devenlucaz.doscom.mode.CompanionMode
import com.devenlucaz.doscom.mode.ModeManager
import com.devenlucaz.doscom.personality.ConversationHistory
import com.devenlucaz.doscom.personality.EmotionalMemory
import com.devenlucaz.doscom.personality.MoodEngine
import com.devenlucaz.doscom.screen.ScreenReader
import com.devenlucaz.doscom.vernux.ActionContext
import com.devenlucaz.doscom.vernux.ActionSafetyShield
import com.devenlucaz.doscom.vernux.IntentPattern
import com.devenlucaz.doscom.vernux.SafetyDecision
import com.devenlucaz.doscom.vernux.VernuxDecision
import com.devenlucaz.doscom.vernux.VernuxResponseFormatter
import com.devenlucaz.doscom.vernux.VernuxStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Routes chat/voice queries through DosCom-Vernux (with pending confirmation & "Did you mean?"
 * learning state and live safety shield re-checks) before falling back to screen locating or
 * conversational Spark Core + Smart Reply.
 */
class QueryRouter(
    private val context: Context,
    private val scope: CoroutineScope,
    private val conversationHistory: ConversationHistory,
    private val getForegroundPackage: () -> String,
    private val getForegroundLabel: () -> String,
    private val getSessionMinutes: () -> Int,
    private val onMoodDetected: () -> Unit,
    private val onShowBubble: (text: String, autoDismissMs: Long, onClick: (() -> Unit)?) -> Unit,
    private val onShowConfirmRing: () -> Unit,
    private val onExecuteVernux: (pattern: IntentPattern, params: Map<String, String>, originalQuery: String, screenshot: Bitmap?, learned: Boolean) -> Unit,
    private val onLocateRequest: (query: String, screenshot: Bitmap?) -> Unit
) {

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

    private fun modeRank(mode: CompanionMode): Int = when (mode) {
        CompanionMode.ALIVE -> 0
        CompanionMode.AWAKE -> 1
        CompanionMode.AWARE -> 2
    }

    private fun canRunInMode(pattern: IntentPattern, mode: CompanionMode): Boolean {
        val required = runCatching { CompanionMode.valueOf(pattern.minModeName) }.getOrDefault(CompanionMode.AWAKE)
        return modeRank(mode) >= modeRank(required)
    }

    fun buildActionContext(requestedTarget: String = "", visibleOverride: String = ""): ActionContext {
        val a11y = DosComAccessibilityService.instance
        val pkg = a11y?.getForegroundPackageName()?.ifBlank { getForegroundPackage() } ?: getForegroundPackage()
        val label = getForegroundLabel()
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val isLocked = km?.isKeyguardLocked == true
        val hasPwd = a11y?.isPasswordFieldFocused() == true
        val visible = visibleOverride.ifBlank { if (a11y != null) ScreenReader.buildScreenContext(a11y) else "" }
        return ActionContext(
            foregroundPackage = pkg,
            foregroundLabel = label,
            visibleTextSnippet = visible,
            isPasswordFieldFocused = hasPwd,
            isLockScreenActive = isLocked,
            requestedTargetText = requestedTarget
        )
    }

    /**
     * Enriches sensitive copy/action safety checks with an OCR snippet when Usage Access & Accessibility
     * haven't provided foreground app metadata (closes the AWAKE blind spot on banking/UPI screens).
     */
    private fun runWithSafeContext(
        pattern: IntentPattern,
        baseCtx: ActionContext,
        screenshot: Bitmap?,
        onAllowed: (SafetyDecision) -> Unit
    ) {
        val needsOcrScreenCheck = (pattern.isSensitiveDataCopy || pattern.isAutomatedScreenAction) &&
            baseCtx.visibleTextSnippet.isBlank() &&
            screenshot != null
        if (!needsOcrScreenCheck) {
            val safety = ActionSafetyShield.evaluate(pattern, baseCtx)
            if (!safety.allowed) {
                onShowBubble(VernuxResponseFormatter.formatBlocked(safety, VernuxStore.styleMemory), 6000L, null)
            } else {
                onAllowed(safety)
            }
            return
        }

        scope.launch {
            val ocrSnippet = screenshot?.let { LocalVisionEngine.extractReadableSnippet(it, 320) }.orEmpty()
            val enriched = baseCtx.copy(visibleTextSnippet = ocrSnippet)
            val safety = ActionSafetyShield.evaluate(pattern, enriched)
            withContext(Dispatchers.Main) {
                if (!safety.allowed) {
                    onShowBubble(VernuxResponseFormatter.formatBlocked(safety, VernuxStore.styleMemory), 6000L, null)
                } else {
                    onAllowed(safety)
                }
            }
        }
    }

    fun route(query: String, screenshot: Bitmap?) {
        val currentMode = ModeManager.getMode(context)
        BrainInput.recordInteraction()
        PersonalityGrowth.record(PersonalityEvent.CHAT_INITIATED, context)
        VernuxStore.init(context)

        val trimmed = query.trim()
        val qLower = trimmed.lowercase()
        val now = System.currentTimeMillis()

        pendingAction?.let { if (now - it.createdAtMs > 30_000L) pendingAction = null }
        pendingSuggestion?.let { if (now - it.createdAtMs > 30_000L) pendingSuggestion = null }

        pendingAction?.let { action ->
            if (qLower in setOf("yes", "y", "ok", "okay", "confirm", "haan", "ha", "do it", "yep")) {
                pendingAction = null
                onExecuteVernux(action.pattern, action.params, action.originalQuery, action.screenshot, false)
                return
            }
            if (qLower in setOf("no", "n", "cancel", "nah", "stop", "skip")) {
                pendingAction = null
                val msg = VernuxResponseFormatter.formatReply("Cancelled.", "Okay, skipping that!", VernuxStore.styleMemory)
                onShowBubble(msg, 4000L, null)
                return
            }
        }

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
                VernuxStore.learnAliasAndSave(context, sugg.originalQuery, chosen)
                val params = VernuxStore.engine.matcher.extractParams(sugg.originalQuery, chosen)
                val ctx = buildActionContext(params["target"].orEmpty())
                runWithSafeContext(chosen, ctx, sugg.screenshot) {
                    onExecuteVernux(chosen, params, sugg.originalQuery, sugg.screenshot, true)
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
            onMoodDetected()
        }

        val actionCtx = if (currentMode == CompanionMode.AWARE) {
            buildActionContext()
        } else {
            val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            ActionContext(
                foregroundPackage = getForegroundPackage(),
                foregroundLabel = getForegroundLabel(),
                isLockScreenActive = km?.isKeyguardLocked == true
            )
        }

        when (val decision = VernuxStore.engine.process(trimmed, actionCtx)) {
            is VernuxDecision.Blocked -> {
                VernuxStore.recordOutcomeAndSyncBrain(context, trimmed, wasCommand = true, reward = 0.0f)
                onShowBubble(decision.message, 6500L, null)
                return
            }
            is VernuxDecision.ExecuteAuto -> {
                if (canRunInMode(decision.pattern, currentMode)) {
                    if ((decision.pattern.isSensitiveDataCopy || decision.pattern.isAutomatedScreenAction) &&
                        actionCtx.visibleTextSnippet.isBlank() && screenshot != null
                    ) {
                        val ctx = actionCtx.copy(requestedTargetText = decision.params["target"].orEmpty())
                        runWithSafeContext(decision.pattern, ctx, screenshot) {
                            onExecuteVernux(decision.pattern, decision.params, trimmed, screenshot, decision.matchedLearnedPhrase)
                        }
                    } else {
                        onExecuteVernux(decision.pattern, decision.params, trimmed, screenshot, decision.matchedLearnedPhrase)
                    }
                    return
                }
                val need = decision.pattern.minModeName
                val msg = VernuxResponseFormatter.formatReply(
                    crispText = "Switch to $need mode for ${decision.pattern.label.lowercase()}.",
                    playfulText = "Double-tap me to enter $need mode first for ${decision.pattern.label.lowercase()}! ✨",
                    style = VernuxStore.styleMemory
                )
                onShowBubble(msg, 5500L, null)
                return
            }
            is VernuxDecision.NeedsConfirm -> {
                if (!canRunInMode(decision.pattern, currentMode)) {
                    showNeedModeBubble(decision.pattern, currentMode)
                    return
                }
                confirmAndRunPattern(
                    pattern = decision.pattern,
                    params = decision.params,
                    originalQuery = decision.originalQuery,
                    prompt = decision.prompt,
                    actionCtx = actionCtx,
                    screenshot = screenshot
                )
                return
            }
            is VernuxDecision.DidYouMean -> {
                if (currentMode == CompanionMode.ALIVE) {
                    onShowBubble("...", 4000L, null)
                    return
                }
                offerSuggestion(decision.originalQuery, decision.candidates, decision.message, screenshot)
                return
            }
            VernuxDecision.NoMatch -> {}
        }

        if (currentMode == CompanionMode.ALIVE) {
            onShowBubble("...", 4000L, null)
            return
        }

        val isExplicitLocate = qLower.startsWith("find") || qLower.startsWith("where is") ||
            qLower.startsWith("show me") || qLower.startsWith("locate")
        if (isExplicitLocate) {
            onLocateRequest(query, screenshot)
            return
        }

        onShowBubble("Hmm...", 4000L, null)

        var screenCtx = ""
        var passScreenshot: Bitmap? = null
        if (currentMode == CompanionMode.AWARE) {
            screenCtx = ScreenReader.buildScreenContext(DosComAccessibilityService.instance)
            if (qLower.contains("can you see") || qLower.contains("look at this") ||
                qLower.contains("show you") || qLower.contains("see this")
            ) {
                passScreenshot = screenshot
            }
        }

        val appName = getForegroundLabel().ifBlank { "your phone" }
        scope.launch {
            // Phase 11: Unbundled on-demand Play Services TFLite semantic meaning fallback (~15-45ms)
            if (MeaningPackManager.isInstalled(context)) {
                val semantic = SmartMeaningEngine.classifyIfAvailable(context, trimmed)
                if (semantic is SmartMeaningEngine.Outcome.Hit) {
                    val dispatched = withContext(Dispatchers.Main) {
                        handleSemanticHit(semantic, trimmed, actionCtx, currentMode, screenshot)
                    }
                    if (dispatched) return@launch
                }
            }

            EmotionalMemory.recordPositive(context, 0.05f)
            VernuxStore.recordOutcomeAndSyncBrain(context, trimmed, wasCommand = false)
            val response = LocalSpeechEngine.speak(
                trigger = query,
                screenContext = screenCtx,
                history = conversationHistory,
                mood = MoodEngine.currentMood,
                appName = appName,
                sessionMinutes = getSessionMinutes(),
                screenshot = passScreenshot,
                context = context
            )
            withContext(Dispatchers.Main) {
                onShowBubble(response, 4000L, null)
                conversationHistory.addMessage("user", query)
                conversationHistory.addMessage("model", response)
            }
        }
    }

    private fun showNeedModeBubble(pattern: IntentPattern, currentMode: CompanionMode) {
        val need = pattern.minModeName
        val msg = VernuxResponseFormatter.formatReply(
            crispText = "Switch to $need mode for ${pattern.label.lowercase()}.",
            playfulText = "Switch me to $need mode first for ${pattern.label.lowercase()}! ✨",
            style = VernuxStore.styleMemory
        )
        onShowBubble(msg, 5500L, null)
    }

    private fun confirmAndRunPattern(
        pattern: IntentPattern,
        params: Map<String, String>,
        originalQuery: String,
        prompt: String,
        actionCtx: ActionContext,
        screenshot: Bitmap?
    ) {
        val checkCtx = actionCtx.copy(requestedTargetText = params["target"].orEmpty())
        runWithSafeContext(pattern, checkCtx, screenshot) {
            val action = PendingVernuxAction(pattern, params, originalQuery, screenshot)
            pendingAction = action
            onShowConfirmRing()
            onShowBubble(prompt, 7500L) {
                if (pendingAction === action) {
                    pendingAction = null
                    onExecuteVernux(action.pattern, action.params, action.originalQuery, action.screenshot, false)
                }
            }
        }
    }

    private fun offerSuggestion(
        originalQuery: String,
        candidates: List<IntentPattern>,
        message: String,
        screenshot: Bitmap?
    ) {
        val sugg = PendingVernuxSuggestion(originalQuery, candidates, screenshot)
        pendingSuggestion = sugg
        onShowBubble(message, 7500L) {
            if (pendingSuggestion === sugg) {
                pendingSuggestion = null
                val first = sugg.candidates.first()
                VernuxStore.learnAliasAndSave(context, sugg.originalQuery, first)
                val params = VernuxStore.engine.matcher.extractParams(sugg.originalQuery, first)
                val ctx = buildActionContext(params["target"].orEmpty())
                runWithSafeContext(first, ctx, sugg.screenshot) {
                    onExecuteVernux(first, params, sugg.originalQuery, sugg.screenshot, true)
                }
            }
        }
    }

    private fun handleSemanticHit(
        hit: SmartMeaningEngine.Outcome.Hit,
        trimmed: String,
        actionCtx: ActionContext,
        currentMode: CompanionMode,
        screenshot: Bitmap?
    ): Boolean {
        val pattern = hit.pattern
        if (!canRunInMode(pattern, currentMode)) {
            showNeedModeBubble(pattern, currentMode)
            return true
        }
        if (pattern.id == "screen_find" && hit.params["target"].isNullOrBlank()) {
            onLocateRequest(trimmed, screenshot)
            return true
        }
        if (hit.askSuggestionFirst) {
            val msg = "Did you mean \"${pattern.label}\"? Tap to run & remember! ✨"
            offerSuggestion(trimmed, listOf(pattern), msg, screenshot)
            return true
        }
        val evalCtx = actionCtx.copy(requestedTargetText = hit.params["target"].orEmpty())
        val safety = ActionSafetyShield.evaluate(pattern, evalCtx)
        if (!safety.allowed) {
            VernuxStore.recordOutcomeAndSyncBrain(context, trimmed, wasCommand = true, reward = 0.0f)
            onShowBubble(VernuxResponseFormatter.formatBlocked(safety, VernuxStore.styleMemory), 6500L, null)
            return true
        }
        if (safety.requiresConfirmation) {
            val prompt = safety.reason ?: "Run ${pattern.label}? Tap me or say yes."
            confirmAndRunPattern(pattern, hit.params, trimmed, prompt, actionCtx, screenshot)
            return true
        }
        runWithSafeContext(pattern, evalCtx, screenshot) {
            onExecuteVernux(pattern, hit.params, trimmed, screenshot, false)
        }
        return true
    }

    fun clearPending() {
        pendingAction = null
        pendingSuggestion = null
    }
}
