// Required Notice: Copyright (c) 2026 Pruthvi Patole (DeVenLucaz) — DosCom-Vernux v1.0.0 (https://github.com/DeVenLucaz/DosCom)
// Licensed under the PolyForm Noncommercial License 1.0.0 (see LICENSE-AI-CORE.md).
package com.devenlucaz.doscom.vernux

import org.json.JSONObject
import java.io.File

/**
 * 100% local user talking-style memory.
 * Tracks whether the user prefers crisp short command confirmations ("Torch on ✓")
 * or playful creature banter ("Light beam ready! 🔦"), mirrors safe emojis, and
 * emits gentle signal deltas back to Spark Core.
 */
class UserStyleMemory {

    companion object {
        private val PLAYFUL_MARKERS = setOf(
            "haha", "hehe", "lol", "lmao", "bro", "dude", "buddy", "yay", "woah",
            "aww", "cute", "yo", "hey", "hii", "pls", "plz", "hehehe", "yaar", "bhai"
        )
        private val SAFE_EMOJI_MIRRORS = listOf(
            "✨", "😄", "😂", "🔥", "♥", "❤", "👍", "🌙", "👀", "⚡", "🎉", "🤫", "😊", "🙌", "💪"
        )
    }

    private val lock = Any()

    @Volatile var totalMessages: Int = 0
        private set
    @Volatile var commandCount: Int = 0
        private set
    @Volatile var playfulnessScore: Float = 0.55f // 0 = crisp, 1 = playful
        private set
    @Volatile var verbosityScore: Float = 0.55f   // 0 = super short, 1 = chatty
        private set
    private val emojiCounts = LinkedHashMap<String, Int>()

    fun observeMessage(rawMessage: String, wasCommand: Boolean): BrainStyleSignal = synchronized(lock) {
        val text = rawMessage.trim()
        if (text.isEmpty()) return exportSignal()

        totalMessages++
        if (wasCommand) commandCount++

        val lower = text.lowercase()
        val words = lower.split(Regex("""\s+""")).filter { it.isNotBlank() }
        val wordCount = words.size

        val hasPlayfulWord = words.any { it.trim(',', '.', '!', '?') in PLAYFUL_MARKERS }
        val hasExclaim = text.contains("!") || text.contains("!!")
        val matchedEmojis = SAFE_EMOJI_MIRRORS.filter { text.contains(it) }
        for (emoji in matchedEmojis) {
            emojiCounts[emoji] = (emojiCounts[emoji] ?: 0) + 1
        }

        // Exponential moving updates keep adaptation smooth and reversible
        val msgPlayfulTarget = when {
            hasPlayfulWord || matchedEmojis.isNotEmpty() || hasExclaim -> 0.85f
            wasCommand && wordCount <= 3 -> 0.20f
            wordCount <= 2 -> 0.28f
            else -> 0.50f
        }
        val msgVerbosityTarget = when {
            wordCount <= 2 -> 0.20f
            wordCount <= 5 -> 0.45f
            else -> 0.80f
        }

        val alpha = if (totalMessages < 6) 0.25f else 0.12f
        playfulnessScore = (playfulnessScore * (1f - alpha) + msgPlayfulTarget * alpha).coerceIn(0f, 1f)
        verbosityScore = (verbosityScore * (1f - alpha) + msgVerbosityTarget * alpha).coerceIn(0f, 1f)

        exportSignal()
    }

    fun getPreferredTone(): StyleTone = synchronized(lock) {
        when {
            playfulnessScore < 0.38f -> StyleTone.CRISP
            playfulnessScore > 0.62f -> StyleTone.PLAYFUL
            else -> StyleTone.BALANCED
        }
    }

    fun getFavoriteEmoji(): String? = synchronized(lock) {
        emojiCounts.maxByOrNull { it.value }?.takeIf { it.value >= 2 }?.key
    }

    fun exportSignal(): BrainStyleSignal = synchronized(lock) {
        val tone = getPreferredTone()
        val cmdRatio = if (totalMessages > 0) commandCount.toFloat() / totalMessages else 0f
        BrainStyleSignal(
            talkativeDelta = if (verbosityScore >= 0.55f) 0.10f else 0.03f,
            playfulDelta = if (tone == StyleTone.PLAYFUL) 0.10f else 0.02f,
            curiousDelta = if (cmdRatio < 0.5f) 0.06f else 0.02f,
            commandBias = cmdRatio.coerceIn(0f, 1f),
            preferredTone = tone
        )
    }

    fun getSummary(): String = synchronized(lock) {
        val toneName = when (getPreferredTone()) {
            StyleTone.CRISP -> "Crisp"
            StyleTone.BALANCED -> "Balanced"
            StyleTone.PLAYFUL -> "Playful"
        }
        val fav = getFavoriteEmoji()?.let { " · fav $it" } ?: ""
        "$toneName (${(playfulnessScore * 100).toInt()}% playful · $totalMessages msgs$fav)"
    }

    fun reset() = synchronized(lock) {
        totalMessages = 0
        commandCount = 0
        playfulnessScore = 0.55f
        verbosityScore = 0.55f
        emojiCounts.clear()
    }

    fun toJson(): String = synchronized(lock) {
        val root = JSONObject()
        root.put("version", 1)
        root.put("totalMessages", totalMessages)
        root.put("commandCount", commandCount)
        root.put("playfulness", playfulnessScore.toDouble())
        root.put("verbosity", verbosityScore.toDouble())
        val emojis = JSONObject()
        for ((k, v) in emojiCounts) emojis.put(k, v)
        root.put("emojis", emojis)
        root.toString()
    }

    fun loadFromJson(rawJson: String): Boolean = synchronized(lock) {
        return try {
            val root = JSONObject(rawJson)
            totalMessages = root.optInt("totalMessages", 0).coerceAtLeast(0)
            commandCount = root.optInt("commandCount", 0).coerceAtLeast(0)
            playfulnessScore = root.optDouble("playfulness", 0.55).toFloat().coerceIn(0f, 1f)
            verbosityScore = root.optDouble("verbosity", 0.55).toFloat().coerceIn(0f, 1f)
            emojiCounts.clear()
            val emojis = root.optJSONObject("emojis")
            if (emojis != null) {
                val keys = emojis.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    if (k in SAFE_EMOJI_MIRRORS) {
                        emojiCounts[k] = emojis.optInt(k, 0).coerceAtLeast(0)
                    }
                }
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun saveToFile(file: File): Boolean {
        return try {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(toJson())
            if (!tmp.renameTo(file)) {
                file.writeText(toJson())
                tmp.delete()
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun loadFromFile(file: File): Boolean {
        if (!file.exists()) return false
        return try {
            loadFromJson(file.readText())
        } catch (_: Exception) {
            false
        }
    }
}
