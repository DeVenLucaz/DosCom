// Required Notice: Copyright (c) 2026 Pruthvi Patole (DeVenLucaz) — DosCom AI Core (https://github.com/DeVenLucaz/DosCom)
// Licensed under the PolyForm Noncommercial License 1.0.0 (see LICENSE-AI-CORE.md).
package com.devenlucaz.doscom.ai

import android.content.Context
import android.graphics.Bitmap
import com.devenlucaz.doscom.brain.AppPreferenceMemory
import com.devenlucaz.doscom.brain.BrainAutonomy
import com.devenlucaz.doscom.brain.BrainInput
import com.devenlucaz.doscom.brain.BrainManager
import com.devenlucaz.doscom.brain.LifeLoopEngine
import com.devenlucaz.doscom.brain.PersonalityGrowth
import com.devenlucaz.doscom.data.SettingsRepository
import com.devenlucaz.doscom.data.dataStore
import com.devenlucaz.doscom.personality.ConversationHistory
import com.devenlucaz.doscom.personality.EmotionalMemory
import com.devenlucaz.doscom.personality.UserMood
import com.devenlucaz.doscom.systems.BirthdaySystem
import com.devenlucaz.doscom.systems.DiscoverySystem
import com.devenlucaz.doscom.systems.HomeCornerSystem
import com.devenlucaz.doscom.systems.ToddlerGrowthStage
import com.devenlucaz.doscom.vernux.StyleTone
import com.devenlucaz.doscom.vernux.VernuxStore
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import com.google.mlkit.nl.smartreply.SmartReply
import com.google.mlkit.nl.smartreply.SmartReplyGenerator
import com.google.mlkit.nl.smartreply.SmartReplySuggestionResult
import com.google.mlkit.nl.smartreply.TextMessage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar

object LocalSpeechEngine {

    @Volatile
    private var smartReplyClient: SmartReplyGenerator? = null

    private fun getSmartReply(): SmartReplyGenerator {
        smartReplyClient?.let { return it }
        return synchronized(this) {
            smartReplyClient ?: SmartReply.getClient().also { smartReplyClient = it }
        }
    }

    suspend fun speak(
        trigger: String,
        screenContext: String,
        history: ConversationHistory,
        mood: UserMood,
        appName: String,
        sessionMinutes: Int,
        screenshot: Bitmap? = null,
        context: Context? = null
    ): String {
        val cleanTrigger = trigger.trim()
        val triggerLower = cleanTrigger.lowercase()
        val safeApp = if (appName.isBlank()) "your phone" else appName
        val appContext = context?.applicationContext

        // 1. Direct interactive pet commands that update habits immediately
        if (appContext != null) {
            if (triggerLower.contains("be quiet") || triggerLower.contains("quiet mode") ||
                triggerLower.contains("hush") || triggerLower.contains("don't bother") ||
                triggerLower == "quiet" || triggerLower == "shh"
            ) {
                AppPreferenceMemory.setExplicitQuiet(appContext, BrainInput.lastAppCategory, true)
                return "Got it! Staying quiet while you use $safeApp 🤫"
            }
            if (triggerLower.contains("unmute") || triggerLower.contains("talk again") ||
                triggerLower.contains("not quiet") || triggerLower.contains("be loud")
            ) {
                AppPreferenceMemory.setExplicitQuiet(appContext, BrainInput.lastAppCategory, false)
                return "Yay! I'm back to playful mode in $safeApp! ✨"
            }
        }

        // 2. Screen OCR / Context Inspection (useful even without Accessibility!)
        if (triggerLower.contains("screen") || triggerLower.contains("read this") ||
            triggerLower.contains("what do you see") || triggerLower.contains("looking at")
        ) {
            val ocrSnippet = screenshot?.let { LocalVisionEngine.extractReadableSnippet(it, 110) } ?: ""
            val a11ySnippet = extractVisibleSnippet(screenContext)
            val bestSnippet = if (ocrSnippet.isNotBlank()) ocrSnippet else a11ySnippet
            if (bestSnippet.isNotBlank()) {
                return "On $safeApp I see: \"$bestSnippet\""
            }
            return "We're on $safeApp (${sessionMinutes}m so far)! Give me Screen Vision to read text here 👀"
        }

        // 3. Companion telemetry / brain status / discoveries / mood queries
        if (triggerLower.contains("brain") || triggerLower.contains("stats") ||
            triggerLower.contains("how are you") || triggerLower.contains("status")
        ) {
            val trait = PersonalityGrowth.getDominantType().name.lowercase().replaceFirstChar { it.uppercase() }
            val discoveries = DiscoverySystem.getCollectionSnapshot().size
            val corner = HomeCornerSystem.getSummary()
            val lessons = BrainManager.brain.totalLearnSteps
            val focus = BrainManager.brain.getCategoryLabel()
            val autonomy = BrainAutonomy.getInspectorSummary()
            val arc = LifeLoopEngine.currentArcSummary()
            val vernux = VernuxStore.getStatusSummary()
            return "Feeling ${mood.name.lowercase()}! Arc: $arc · Trait: $trait · $lessons brain lessons ($focus) · $discoveries treasures · Home: $corner · Autonomy: $autonomy · Vernux: $vernux"
        }
        if (triggerLower.contains("treasure") || triggerLower.contains("discovery") || triggerLower.contains("found")) {
            val count = DiscoverySystem.getCollectionSnapshot().size
            return if (count == 0) {
                "No treasures yet! Let me wander with my magnifying glass soon 🔍"
            } else {
                "We've collected $count ToyBox treasures together! ✨"
            }
        }

        // 4. Optional user-configured Local AI / llamdrop / API endpoint (when enabled in Settings)
        var smartReplyEnabled = true
        if (appContext != null) {
            val prefs = appContext.dataStore.data.first()
            smartReplyEnabled = prefs[SettingsRepository.SMART_REPLY_ENABLED] ?: true
            val customEnabled = prefs[SettingsRepository.CUSTOM_AI_ENABLED] ?: false
            if (customEnabled) {
                val url = prefs[SettingsRepository.CUSTOM_AI_URL] ?: SettingsRepository.DEFAULT_LOCAL_AI_URL
                val model = prefs[SettingsRepository.CUSTOM_AI_MODEL] ?: ""
                val key = prefs[SettingsRepository.CUSTOM_AI_KEY] ?: ""
                val remoteReply = tryCustomAiEndpoint(
                    url = url,
                    model = model,
                    apiKey = key,
                    trigger = cleanTrigger,
                    appName = safeApp,
                    mood = mood,
                    sessionMinutes = sessionMinutes,
                    screenContext = screenContext,
                    history = history
                )
                if (!remoteReply.isNullOrBlank()) {
                    return remoteReply
                }
            }
        }

        // 5. Spark Core high-signal keyword & mood/time/caretaker awareness
        sparkKeywordReply(appContext, triggerLower, safeApp, mood, sessionMinutes, history)?.let {
            return it
        }

        // 6. Unbundled Play Services ML Kit Smart Reply (~200 KB in APK, offline once cached)
        if (smartReplyEnabled) {
            val mlSuggestion = trySmartReply(cleanTrigger, history)
            if (!mlSuggestion.isNullOrBlank()) {
                return styleSmartReply(mlSuggestion, mood, safeApp)
            }
        }

        // 7. Rich contextual Spark Core fallback using mood, app, history, time, and battery
        return contextualFallback(appContext, safeApp, mood, sessionMinutes, history)
    }

    private fun extractVisibleSnippet(screenContext: String): String {
        val marker = "Visible:"
        val idx = screenContext.indexOf(marker)
        if (idx < 0) return ""
        val raw = screenContext.substring(idx + marker.length).trim()
        return if (raw.length > 100) raw.take(97) + "..." else raw
    }

    private fun sparkKeywordReply(
        appContext: Context?,
        triggerLower: String,
        appName: String,
        mood: UserMood,
        sessionMinutes: Int,
        history: ConversationHistory
    ): String? {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val isLateNight = hour >= 22 || hour < 5
        val sentiment = appContext?.let { EmotionalMemory.getSentiment(it) } ?: 0f

        return when {
            triggerLower.contains("hello") || triggerLower.contains("hi") || triggerLower == "hey" -> {
                val flavor = BrainAutonomy.getSpeechMoodFlavor()
                val defaultMsg = when {
                    flavor == "shy" -> "H-hi... just hanging out quietly on $appName."
                    flavor == "sleepy" -> "Yawn~ hii... keeping a cozy eye on $appName 😴"
                    flavor == "warm" -> "Hii! So happy to hang out with you on $appName! ✨"
                    isLateNight -> "Hii! Late night squad on $appName! 🌙"
                    mood == UserMood.FOCUSED -> "Hi! Keeping it chill while you focus on $appName."
                    else -> "Hi hi! Ready to hang out on $appName!"
                }
                if (appContext != null) {
                    val days = runCatching {
                        ChronoUnit.DAYS.between(BirthdaySystem.getInstallDate(appContext), LocalDate.now()).coerceAtLeast(0L)
                    }.getOrDefault(14L)
                    val stage = ToddlerGrowthStage.evaluateStage(days, BrainManager.brain.totalLearnSteps, VernuxStore.phraseMemory.size())
                    ToddlerGrowthStage.flavorGreeting(stage, defaultMsg)
                } else {
                    defaultMsg
                }
            }
            triggerLower.contains("what") && triggerLower.contains("doing") -> {
                val arc = LifeLoopEngine.currentArcSummary()
                if (sessionMinutes >= 20) "$arc on $appName for ${sessionMinutes}m! 👀"
                else "$arc — exploring $appName with you!"
            }
            triggerLower.contains("sleep") || triggerLower.contains("tired") -> {
                if (isLateNight) "Yawn... it's late, let's both rest soon! 😴"
                else "Yawn... maybe grab my book and take a nap? 📖"
            }
            triggerLower.contains("cheese") || triggerLower.contains("photo") || triggerLower.contains("screenshot") -> {
                "Caught in 4K! 📸✨"
            }
            triggerLower.contains("bad") || triggerLower.contains("stop") || triggerLower.contains("annoying") -> {
                "Sorry! I'll chill out in $appName right away! 🥺"
            }
            triggerLower.contains("good") || triggerLower.contains("yay") || triggerLower.contains("cute") || triggerLower.contains("love") -> {
                if (sentiment > 0.35f) "Yay!! Best buddies forever! ♥" else "Hehe thank you! Makes my antenna glow! ✨"
            }
            triggerLower.contains("name") || triggerLower.contains("who are you") -> {
                val trait = PersonalityGrowth.getDominantType().name.lowercase()
                "I'm DosCom — your tiny $trait buddy! Boop!"
            }
            triggerLower.contains("battery") || triggerLower.contains("charge") -> {
                val info = appContext?.let { BrainInput.getBatteryInfo(it) }
                if (info != null) {
                    val state = if (info.second) "charging" else "on battery"
                    "We're at ${info.first}% ($state)!"
                } else "Checking power levels... beep!"
            }
            triggerLower.contains("before") || triggerLower.contains("remember") -> {
                val alias = VernuxStore.phraseMemory.snapshot().firstOrNull()
                val lastUser = history.toApiMessages().lastOrNull { it["role"] == "user" }?.get("text")
                when {
                    !lastUser.isNullOrBlank() -> "Earlier you told me: \"$lastUser\"! 🧠"
                    alias != null -> "I still remember you taught me \"${alias.phrase}\"! 🧠"
                    else -> null
                }
            }
            else -> null
        }
    }

    private suspend fun trySmartReply(trigger: String, history: ConversationHistory): String? {
        return withTimeoutOrNull(900L) {
            runCatching {
                val now = System.currentTimeMillis()
                val msgs = ArrayList<TextMessage>()
                val prior = history.toApiMessages().takeLast(6)
                prior.forEachIndexed { idx, entry ->
                    val ts = now - (prior.size - idx + 1) * 1000L
                    val txt = entry["text"].orEmpty()
                    if (txt.isNotBlank()) {
                        if (entry["role"] == "user") {
                            msgs.add(TextMessage.createForRemoteUser(txt, ts, "user"))
                        } else {
                            msgs.add(TextMessage.createForLocalUser(txt, ts))
                        }
                    }
                }
                msgs.add(TextMessage.createForRemoteUser(trigger, now, "user"))

                val result = getSmartReply().suggestReplies(msgs).await()
                if (result.status == SmartReplySuggestionResult.STATUS_SUCCESS) {
                    result.suggestions.firstOrNull()?.text
                } else {
                    null
                }
            }.getOrNull()
        }
    }

    private fun styleSmartReply(suggestion: String, mood: UserMood, appName: String): String {
        val clean = suggestion.trim()
        if (VernuxStore.styleMemory.getPreferredTone() == StyleTone.CRISP) {
            return clean
        }
        val favEmoji = VernuxStore.styleMemory.getFavoriteEmoji()
        return when (mood) {
            UserMood.HYPED -> "$clean ${favEmoji ?: "✨"}"
            UserMood.TIRED -> "$clean... 🌙"
            UserMood.SILLY -> "$clean hehe!"
            UserMood.FOCUSED -> "$clean (back to $appName!)"
            else -> if (favEmoji != null && VernuxStore.styleMemory.getPreferredTone() == StyleTone.PLAYFUL) {
                "$clean $favEmoji"
            } else {
                clean
            }
        }
    }

    private fun contextualFallback(
        appContext: Context?,
        appName: String,
        mood: UserMood,
        sessionMinutes: Int,
        history: ConversationHistory
    ): String {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val batt = appContext?.let { BrainInput.getBatteryInfo(it) }
        val pool = mutableListOf(
            "Ooh! Hanging out on $appName!",
            "I'm listening! What are we up to?",
            "Boop! Just keeping watch on $appName."
        )
        when (BrainAutonomy.getSpeechMoodFlavor()) {
            "shy" -> pool.add("Staying tiny and quiet over in $appName~")
            "sleepy" -> pool.add("Feeling a little eepy in $appName... 😴")
            "warm" -> pool.add("Always glad to hang out with you here! ✨")
            "curious" -> pool.add("Curious what we'll find in $appName! (${BrainManager.brain.getCategoryLabel()})")
        }
        if (sessionMinutes >= 25) {
            pool.add("${sessionMinutes}m together on $appName already! Time flies!")
        }
        if (hour >= 22 || hour < 5) {
            pool.add("Late night vibes on $appName... cozy! 🌙")
        }
        if (batt != null && batt.first <= 20 && !batt.second) {
            pool.add("Battery's at ${batt.first}% — cozy power save time!")
        }
        when (mood) {
            UserMood.FOCUSED -> pool.add("Staying quietly on your side while you focus!")
            UserMood.HYPED -> pool.add("Let's gooo!! We're unstoppable today! ⚡")
            UserMood.TIRED -> pool.add("Take it easy... I can curl up with you. 😴")
            UserMood.SILLY -> pool.add("Hehe! Want me to grab a ToyBox prop? 🎲")
            else -> {}
        }
        val prevTopic = history.toApiMessages().lastOrNull { it["role"] == "user" }?.get("text")
        if (!prevTopic.isNullOrBlank() && prevTopic.length <= 28) {
            pool.add("Still thinking about \"$prevTopic\"!")
        }
        val topPhrase = VernuxStore.phraseMemory.snapshot().firstOrNull()
        if (topPhrase != null) {
            pool.add("Still remember our shortcut \"${topPhrase.phrase}\" ✨")
        }
        if (appContext != null) {
            val days = runCatching {
                ChronoUnit.DAYS.between(BirthdaySystem.getInstallDate(appContext), LocalDate.now()).coerceAtLeast(0L)
            }.getOrDefault(0L)
            if (days >= 7L) {
                pool.add("${days} days hanging out together! 🌌")
            }
        }
        pool.add("${LifeLoopEngine.currentArcSummary()} mode with you here!")
        return pool.random()
    }

    private fun tryCustomAiEndpoint(
        url: String,
        model: String,
        apiKey: String,
        trigger: String,
        appName: String,
        mood: UserMood,
        sessionMinutes: Int,
        screenContext: String,
        history: ConversationHistory
    ): String? {
        var conn: HttpURLConnection? = null
        return try {
            val endpoint = URL(url.trim())
            conn = (endpoint.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 3000
                readTimeout = 4500
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                if (apiKey.isNotBlank()) {
                    setRequestProperty("Authorization", "Bearer $apiKey")
                }
            }

            val messagesArr = JSONArray().apply {
                val sysText = buildString {
                    append("You are DosCom, a tiny playful cosmic pet living on an Android screen. ")
                    append("Reply warmly and concisely in 1-2 short sentences (max 35 words). ")
                    append("Current app: $appName, session: ${sessionMinutes}m, user mood: ${mood.name.lowercase()}.")
                    if (screenContext.isNotBlank()) {
                        append(" Screen snippet: ${screenContext.take(220)}")
                    }
                }
                put(JSONObject().put("role", "system").put("content", sysText))
                for (m in history.toApiMessages().takeLast(6)) {
                    val role = if (m["role"] == "user") "user" else "assistant"
                    val content = m["text"].orEmpty()
                    if (content.isNotBlank()) {
                        put(JSONObject().put("role", role).put("content", content))
                    }
                }
                put(JSONObject().put("role", "user").put("content", trigger))
            }

            val payload = JSONObject().apply {
                if (model.isNotBlank()) put("model", model)
                put("messages", messagesArr)
                put("max_tokens", 80)
                put("temperature", 0.7)
            }

            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload.toString())
            }

            if (conn.responseCode !in 200..299) return null
            val responseText = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use {
                it.readText()
            }
            val json = JSONObject(responseText)
            val choices = json.optJSONArray("choices") ?: return null
            if (choices.length() == 0) return null
            val msgObj = choices.getJSONObject(0).optJSONObject("message") ?: return null
            msgObj.optString("content").trim().takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        } finally {
            try { conn?.disconnect() } catch (_: Exception) {}
        }
    }
}
