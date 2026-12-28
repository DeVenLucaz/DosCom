// Required Notice: Copyright (c) 2026 Pruthvi Patole (DeVenLucaz) — DosCom-Vernux v1.0.0 (https://github.com/DeVenLucaz/DosCom)
// Licensed under the PolyForm Noncommercial License 1.0.0 (see LICENSE-AI-CORE.md).
package com.devenlucaz.doscom.vernux

import kotlin.math.min

/**
 * Pure-Kotlin port of Vernux's deterministic natural-language pattern matcher.
 * Features:
 * - STOP_WORDS noise filtering & SYNONYMS normalization (English + casual/Hinglish)
 * - Pre-tokenized trigger index + inverted token index + vocab bigram fuzzy index
 * - Length-bounded Gestalt similarity ratio (matching Python's SequenceMatcher.ratio)
 * - Slot extraction (minutes/duration, alarm time, app names, math expr, screen target, mode)
 * - Exact & fuzzy top-3 "Did you mean...?" near-misses
 * - Integration with [PersonalPhraseMemory] for learned slang/shortcuts
 */
class IntentMatcher(
    private val patterns: List<IntentPattern> = DosComIntentCatalog.PATTERNS,
    private val personalMemory: PersonalPhraseMemory? = null
) {

    companion object {
        const val CONFIDENCE_THRESHOLD = 0.42f

        val STOP_WORDS: Set<String> = setOf(
            "i", "want", "to", "can", "you", "please", "pls", "plz", "help", "me", "my",
            "how", "do", "a", "an", "the", "in", "for", "of", "at", "your",
            "need", "would", "like", "could", "should", "is", "are", "it",
            "this", "that", "with", "from", "just", "now", "and", "let",
            "give", "tell", "hey", "yo", "doscom", "buddy", "bro",
            "what", "which", "who", "does", "explain", "mean", "why", "when"
        )

        val SYNONYMS: Map<String, String> = mapOf(
            // Phone tools & lighting
            "flash" to "flashlight",
            "light" to "flashlight",
            "lights" to "flashlight",
            "lamp" to "flashlight",
            "batti" to "flashlight",
            "torchlight" to "torch",
            "charge" to "battery",
            "charging" to "battery",
            "batt" to "battery",
            "mins" to "minutes",
            "min" to "minutes",
            "minute" to "minutes",
            "secs" to "seconds",
            "sec" to "seconds",
            "hrs" to "hours",
            "hr" to "hours",
            "hour" to "hours",
            "launch" to "open",
            "start" to "open",
            "kholo" to "open",
            "khol" to "open",
            "calc" to "calculate",
            "compute" to "calculate",
            "solve" to "calculate",
            "evaluate" to "calculate",
            "grab" to "copy",
            "steal" to "copy",
            "code" to "otp",
            // Creature actions & moods
            "nap" to "sleep",
            "sleeping" to "sleep",
            "snooze" to "sleep",
            "soja" to "sleep",
            "neend" to "sleep",
            "wake" to "wake",
            "uthja" to "wake",
            "blade" to "sword",
            "katana" to "sword",
            "talwar" to "sword",
            "fish" to "fishing",
            "rod" to "fishing",
            "novel" to "book",
            "reading" to "read",
            "story" to "book",
            "explore" to "treasure",
            "hunting" to "hunt",
            "quietly" to "quiet",
            "shh" to "quiet",
            "shhh" to "quiet",
            "mute" to "quiet",
            "silent" to "quiet",
            "chup" to "quiet",
            "shant" to "quiet",
            "unshh" to "unmute",
            "speak" to "talk",
            // Screen navigation & recipes
            "swipe" to "scroll",
            "niche" to "down",
            "upar" to "up",
            "piche" to "back",
            "locate" to "find",
            "search" to "find",
            "studying" to "focus",
            "study" to "focus",
            "coding" to "dev",
            "programming" to "dev",
            "goodnight" to "bedtime",
            "gn" to "bedtime",
            "commands" to "help",
            "cheatsheet" to "help",
            "naach" to "dance",
            "nacho" to "dance",
            "jaadu" to "magic"
        )

        val FILLER_NOUNS: Set<String> = setOf(
            "app", "application", "button", "icon", "text", "screen", "thing", "mode"
        )

        private val TOKEN_RE = Regex("""[a-z0-9_]+(?:[.\-:][a-z0-9_]+)*""")
        private val ALARM_RE = Regex("""\b(\d{1,2})(?::(\d{2}))?\s*(am|pm)?\b""", RegexOption.IGNORE_CASE)
        private val MODE_RE = Regex("""\b(alive|awake|aware)\b""", RegexOption.IGNORE_CASE)
        private val MATH_PREFIX_RE = Regex("""^(?:calculate|calc|compute|solve|evaluate|math|what\s+is|what's)\s+""", RegexOption.IGNORE_CASE)
        private val BARE_MATH_RE = Regex("""^\s*\(*\s*-?\d+(?:\.\d+)?\s*(?:%|percent)?\s*(?:of|[+\-*/^%×÷xX])\s*.+$""", RegexOption.IGNORE_CASE)
    }

    private data class CompiledTrigger(
        val literalTokens: List<String>,
        val normTokens: List<String>,
        val litSet: Set<String>,
        val normSet: Set<String>,
        val slotCount: Int,
        val isId: Boolean
    )

    private data class CompiledPattern(
        val pattern: IntentPattern,
        val triggers: List<CompiledTrigger>
    )

    private val compiledPatterns: List<CompiledPattern>
    private val tokenIndex = HashMap<String, MutableSet<Int>>()
    private val vocabBigrams = HashMap<String, MutableSet<String>>()
    private val exactTriggers = HashMap<List<String>, Int>()
    private val fuzzyCache = HashMap<String, List<String>>()

    init {
        val list = ArrayList<CompiledPattern>(patterns.size)
        for ((idx, p) in patterns.withIndex()) {
            val trigs = ArrayList<CompiledTrigger>()
            for (t in p.triggers) {
                val ct = compileTrigger(t, isId = false) ?: continue
                trigs.add(ct)
                if (ct.slotCount == 0 && !exactTriggers.containsKey(ct.literalTokens)) {
                    exactTriggers[ct.literalTokens] = idx
                }
            }
            compileTrigger(p.id.replace("_", " "), isId = true)?.let { trigs.add(it) }
            for (ct in trigs) {
                for (tok in ct.litSet) tokenIndex.getOrPut(tok) { HashSet() }.add(idx)
                for (tok in ct.normSet) tokenIndex.getOrPut(tok) { HashSet() }.add(idx)
            }
            list.add(CompiledPattern(p, trigs))
        }
        compiledPatterns = list

        for (tok in tokenIndex.keys) {
            if (tok.length >= 2) {
                for (i in 0 until tok.length - 1) {
                    val bg = tok.substring(i, i + 2)
                    vocabBigrams.getOrPut(bg) { HashSet() }.add(tok)
                }
            }
        }
    }

    private fun compileTrigger(trigger: String, isId: Boolean): CompiledTrigger? {
        val rawParts = trigger.lowercase().trim().split(Regex("""\s+""")).filter { it.isNotEmpty() }
        var slots = 0
        val literal = ArrayList<String>()
        for (part in rawParts) {
            if (part.startsWith("{") && part.endsWith("}")) {
                slots++
            } else if (part !in STOP_WORDS) {
                literal.add(part)
            }
        }
        if (literal.isEmpty()) return null
        val norm = literal.map { SYNONYMS[it] ?: it }
        return CompiledTrigger(
            literalTokens = literal,
            normTokens = norm,
            litSet = literal.toSet(),
            normSet = norm.toSet(),
            slotCount = slots,
            isId = isId
        )
    }

    fun extractKeywords(userInput: String): List<String> {
        val lower = userInput.lowercase().trim()
        return TOKEN_RE.findAll(lower)
            .map { it.value }
            .filter { it !in STOP_WORDS && (it.length > 1 || it.all(Char::isDigit)) }
            .toList()
    }

    private fun normalizeTokens(tokens: List<String>): List<String> =
        tokens.map { SYNONYMS[it] ?: it }

    private fun matchingVocabTokens(tok: String): List<String> {
        fuzzyCache[tok]?.let { return it }
        val hits = HashSet<String>()
        if (tokenIndex.containsKey(tok)) hits.add(tok)
        val lt = tok.length
        if (lt >= 3) {
            val candidates = HashSet<String>()
            for (i in 0 until lt - 1) {
                vocabBigrams[tok.substring(i, i + 2)]?.let { candidates.addAll(it) }
            }
            for (w in candidates) {
                if (w in hits) continue
                val lw = w.length
                if (5 * min(lt, lw) < 2 * (lt + lw)) continue
                if (fuzzyRatio(tok, w) >= 0.78f) hits.add(w)
            }
        }
        val result = hits.toList()
        if (fuzzyCache.size < 2048) fuzzyCache[tok] = result
        return result
    }

    /**
     * Length-bounded similarity ratio similar to Python's difflib.SequenceMatcher.ratio().
     */
    internal fun fuzzyRatio(a: String, b: String): Float {
        if (a == b) return 1f
        val la = a.length
        val lb = b.length
        if (la == 0 || lb == 0) return 0f
        if (5 * min(la, lb) < 2 * (la + lb)) return 0f

        var shared = 0
        for (ch in a) {
            if (b.indexOf(ch) >= 0) shared++
        }
        if (shared == 0) return 0f

        val matched = countMatchingBlocks(a, 0, la, b, 0, lb)
        return (2f * matched) / (la + lb)
    }

    private fun countMatchingBlocks(a: String, a0: Int, a1: Int, b: String, b0: Int, b1: Int): Int {
        if (a0 >= a1 || b0 >= b1) return 0
        var bestLen = 0
        var bestI = a0
        var bestJ = b0
        val prev = IntArray(b1 - b0 + 1)
        val curr = IntArray(b1 - b0 + 1)
        for (i in a0 until a1) {
            for (j in b0 until b1) {
                val col = j - b0 + 1
                if (a[i] == b[j]) {
                    val v = prev[col - 1] + 1
                    curr[col] = v
                    if (v > bestLen) {
                        bestLen = v
                        bestI = i - v + 1
                        bestJ = j - v + 1
                    }
                } else {
                    curr[col] = 0
                }
            }
            System.arraycopy(curr, 0, prev, 0, prev.size)
        }
        if (bestLen == 0) return 0
        return bestLen +
            countMatchingBlocks(a, a0, bestI, b, b0, bestJ) +
            countMatchingBlocks(a, bestI + bestLen, a1, b, bestJ + bestLen, b1)
    }

    private fun scoreTokensFast(
        keywords: List<String>,
        trigLen: Int,
        trigSet: Set<String>,
        slotCount: Int,
        fuzzyMap: Map<String, Map<String, Float>>
    ): Pair<Float, Int> {
        if (trigLen == 0 || keywords.isEmpty()) return 0f to 0
        var matched = 0f
        var hits = 0
        var unmatchedKw = 0
        val usedTriggerTokens = HashSet<String>()

        for (kw in keywords) {
            if (kw in trigSet) {
                if (usedTriggerTokens.add(kw)) {
                    matched += 1f
                    hits++
                }
                continue
            }
            var bestWeighted = 0f
            var bestTok: String? = null
            val fw = fuzzyMap[kw]
            if (!fw.isNullOrEmpty()) {
                for (tt in trigSet) {
                    if (tt in usedTriggerTokens) continue
                    val w = fw[tt] ?: 0f
                    if (w > bestWeighted) {
                        bestWeighted = w
                        bestTok = tt
                    }
                }
            } else if (kw.length == 2) {
                for (tt in trigSet) {
                    if (tt in usedTriggerTokens) continue
                    if (tt.length == 3) {
                        val r = fuzzyRatio(kw, tt)
                        if (r >= 0.8f && r * 0.8f > bestWeighted) {
                            bestWeighted = r * 0.8f
                            bestTok = tt
                        }
                    }
                }
            }
            if (bestWeighted > 0f && bestTok != null) {
                usedTriggerTokens.add(bestTok)
                matched += bestWeighted
                hits++
            } else {
                unmatchedKw++
            }
        }

        // Multi-word slot values (e.g. "set timer 1 hour 30 min", "open Google Play Store")
        // shouldn't dilute confidence once every literal trigger token matched.
        if (slotCount > 0 && hits >= trigLen && unmatchedKw > 0) {
            val slotScore = (matched + slotCount * 0.50f) / (trigLen + slotCount).toFloat()
            return min(0.95f, slotScore) to hits
        }

        if (hits > 0 && slotCount > 0 && unmatchedKw > 0) {
            matched += min(slotCount, unmatchedKw) * 0.50f
        }
        val denom = maxOf(trigLen + slotCount, keywords.size).toFloat()
        return (matched / denom) to hits
    }

    private fun scoreCompiledTrigger(
        keywords: List<String>,
        normKw: List<String>,
        ct: CompiledTrigger,
        hasPlaceholders: Boolean,
        fuzzyMap: Map<String, Map<String, Float>>
    ): Float {
        if (keywords == ct.literalTokens && ct.slotCount == 0) return 1.0f

        val (rawScore, rawHits) = scoreTokensFast(keywords, ct.literalTokens.size, ct.litSet, ct.slotCount, fuzzyMap)
        val (rawNormScore, normHits) = scoreTokensFast(normKw, ct.normTokens.size, ct.normSet, ct.slotCount, fuzzyMap)
        val normScore = rawNormScore * 0.95f

        var score = maxOf(rawScore, normScore)
        val bestHits = maxOf(rawHits, normHits)

        // Guard against a single stray word firing a multi-word no-slot trigger
        if (ct.slotCount == 0 && ct.literalTokens.size >= 2 && keywords.size >= 2 && bestHits <= 1) {
            score *= 0.65f
        }
        return score
    }

    fun match(userInput: String): MatchResult {
        val trimmed = userInput.trim()
        if (trimmed.isEmpty()) {
            return MatchResult(false, null, 0f, emptyMap(), emptyList())
        }

        // 0. Learned personal phrase memory takes priority (user explicitly taught DosCom this slang/shortcut)
        personalMemory?.lookup(trimmed)?.let { entry ->
            val learnedPattern = DosComIntentCatalog.findById(entry.intentId)
                ?: patterns.find { it.id == entry.intentId }
            if (learnedPattern != null) {
                val extracted = extractParams(trimmed, learnedPattern)
                val merged = LinkedHashMap<String, String>(entry.defaultParams)
                merged.putAll(extracted)
                val boostedConf = (0.90f + entry.strength * 0.02f).coerceAtMost(1.0f)
                return MatchResult(
                    found = true,
                    pattern = learnedPattern,
                    confidence = boostedConf,
                    params = merged,
                    candidates = emptyList(),
                    matchedLearnedPhrase = true
                )
            }
        }

        // 0.5 Direct arithmetic queries even without "calculate" prefix (e.g. "25% of 480", "12 * 8")
        if (BARE_MATH_RE.matches(trimmed) && OfflineMathEvaluator.extractAndEvaluate(trimmed) != null) {
            val mathPattern = patterns.find { it.id == "tool_math" }
            if (mathPattern != null) {
                return MatchResult(
                    found = true,
                    pattern = mathPattern,
                    confidence = 0.98f,
                    params = extractParams(trimmed, mathPattern),
                    candidates = emptyList()
                )
            }
        }

        val keywords = extractKeywords(trimmed)
        if (keywords.isEmpty()) {
            return MatchResult(false, null, 0f, emptyMap(), emptyList())
        }

        // 1. Exact no-slot trigger fast path
        exactTriggers[keywords]?.let { idx ->
            val exactPat = compiledPatterns[idx].pattern
            return MatchResult(
                found = true,
                pattern = exactPat,
                confidence = 1.0f,
                params = extractParams(trimmed, exactPat),
                candidates = emptyList()
            )
        }

        // 2. Inverted token + bigram fuzzy candidate retrieval
        val normKw = normalizeTokens(keywords)
        val candidateIndices = HashSet<Int>()
        val fuzzyMap = HashMap<String, Map<String, Float>>()
        val matchVocab = HashSet<String>()

        for (tok in (keywords + normKw).toSet()) {
            val vtoks = matchingVocabTokens(tok)
            matchVocab.addAll(vtoks)
            val fw = HashMap<String, Float>()
            for (vtok in vtoks) {
                tokenIndex[vtok]?.let { candidateIndices.addAll(it) }
                if (vtok != tok) {
                    fw[vtok] = fuzzyRatio(tok, vtok) * 0.8f
                }
            }
            fuzzyMap[tok] = fw
        }

        // 3. Score candidates
        val scored = ArrayList<Pair<Float, IntentPattern>>()
        for (idx in candidateIndices.sorted()) {
            val cp = compiledPatterns[idx]
            var best = 0f
            for (ct in cp.triggers) {
                if (ct.litSet.none { it in matchVocab } && ct.normSet.none { it in matchVocab }) continue
                var s = scoreCompiledTrigger(keywords, normKw, ct, cp.pattern.hasSlots, fuzzyMap)
                if (ct.isId) s *= 0.9f
                if (s > best) best = s
            }
            val rounded = kotlin.math.round(best * 1000f) / 1000f
            if (rounded > 0f) {
                scored.add(rounded to cp.pattern)
            }
        }

        if (scored.isEmpty()) {
            return MatchResult(false, null, 0f, emptyMap(), emptyList())
        }

        scored.sortWith(
            compareByDescending<Pair<Float, IntentPattern>> { it.first }
                .thenByDescending { if (it.second.isCore) 1 else 0 }
        )

        val (bestScore, bestPattern) = scored[0]
        return if (bestScore >= CONFIDENCE_THRESHOLD) {
            MatchResult(
                found = true,
                pattern = bestPattern,
                confidence = bestScore,
                params = extractParams(trimmed, bestPattern),
                candidates = scored.drop(1).take(3).map { it.second }
            )
        } else {
            MatchResult(
                found = false,
                pattern = null,
                confidence = bestScore,
                params = emptyMap(),
                candidates = scored.take(3).map { it.second }
            )
        }
    }

    /**
     * Slot extraction for durations/timers, alarm times, app names, math expressions, modes, and screen targets.
     */
    fun extractParams(rawInput: String, pattern: IntentPattern): Map<String, String> {
        val params = LinkedHashMap<String, String>()
        val trimmed = rawInput.trim()

        when (pattern.id) {
            "tool_timer" -> {
                val secs = extractDurationSeconds(trimmed)
                if (secs != null && secs > 0) {
                    params["seconds"] = secs.toString()
                    params["minutes"] = maxOf(1, secs / 60).toString()
                    params["label"] = formatDurationLabel(secs)
                }
            }
            "tool_alarm" -> {
                val alarm = extractAlarmTime(trimmed)
                if (alarm != null) {
                    params["hour"] = alarm.first.toString()
                    params["minute"] = alarm.second.toString()
                    params["time"] = String.format("%02d:%02d", alarm.first, alarm.second)
                }
            }
            "tool_math" -> {
                val expr = trimmed.replace(MATH_PREFIX_RE, "").trim()
                params["expr"] = expr
                OfflineMathEvaluator.extractAndEvaluate(trimmed)?.let { (cleanExpr, result) ->
                    params["expr"] = cleanExpr
                    params["result"] = result
                }
            }
            "tool_open_app" -> {
                val app = extractRemainderAfterTrigger(trimmed, listOf("open app", "open", "launch", "start", "kholo"))
                if (app.isNotBlank()) params["app"] = app
            }
            "screen_find" -> {
                val target = extractRemainderAfterTrigger(trimmed, listOf("where is", "show me", "locate", "find"))
                if (target.isNotBlank()) params["target"] = target
            }
            "creature_switch_mode" -> {
                MODE_RE.find(trimmed)?.groupValues?.get(1)?.uppercase()?.let {
                    params["mode"] = it
                }
            }
            "creature_dance" -> {
                val lower = trimmed.lowercase()
                if ("chill" in lower || "lofi" in lower || "calm" in lower || "slow" in lower) {
                    params["vibe"] = "CHILL"
                } else if ("party" in lower || "hype" in lower || "fast" in lower) {
                    params["vibe"] = "PARTY"
                }
            }
            "creature_teach_dance" -> {
                val steps = extractRemainderAfterTrigger(trimmed, listOf("teach dance", "learn dance", "dance moves", "mix dance"))
                if (steps.isNotBlank()) params["steps"] = steps
            }
        }
        return params
    }

    private fun extractRemainderAfterTrigger(raw: String, prefixes: List<String>): String {
        val clean = raw.replace(Regex("""^(?:please|pls|plz|can you|could you|hey|doscom)\s+""", RegexOption.IGNORE_CASE), "")
            .trim()
            .trimEnd('.', '!', '?')
        val lower = clean.lowercase()
        for (prefix in prefixes) {
            val idx = lower.indexOf(prefix)
            if (idx >= 0) {
                var after = clean.substring(idx + prefix.length).trim()
                after = after.replace(Regex("""^(?:the|my|app|button|icon)\s+""", RegexOption.IGNORE_CASE), "")
                after = after.replace(Regex("""\s+(?:app|please|pls|plz|for me|now)$""", RegexOption.IGNORE_CASE), "")
                if (after.isNotBlank()) return after.trim()
            }
        }
        val words = clean.split(Regex("""\s+""")).filter { it.lowercase() !in STOP_WORDS && it.lowercase() !in FILLER_NOUNS }
        return words.joinToString(" ").trim()
    }

    internal fun extractDurationSeconds(text: String): Int? {
        val lower = text.lowercase()
        val numberUnitMatches = Regex("""(\d+)\s*(h|hr|hrs|hour|hours|m|min|mins|minute|minutes|s|sec|secs|second|seconds)\b""")
            .findAll(lower)
            .toList()
        if (numberUnitMatches.isNotEmpty()) {
            var total = 0
            for (m in numberUnitMatches) {
                val v = m.groupValues[1].toIntOrNull() ?: continue
                val u = m.groupValues[2]
                total += when {
                    u.startsWith("h") -> v * 3600
                    u.startsWith("m") -> v * 60
                    else -> v
                }
            }
            if (total > 0) return total
        }
        // Fallback: bare integer means minutes (e.g. "timer 5")
        val bare = Regex("""\b(\d{1,3})\b""").find(lower)?.groupValues?.get(1)?.toIntOrNull()
        if (bare != null && bare > 0) return bare * 60
        return null
    }

    internal fun extractAlarmTime(text: String): Pair<Int, Int>? {
        val m = ALARM_RE.find(text) ?: return null
        var hour = m.groupValues[1].toIntOrNull() ?: return null
        val minute = m.groupValues[2].toIntOrNull() ?: 0
        val mer = m.groupValues[3].lowercase()
        if (minute !in 0..59) return null
        if (mer == "pm" && hour in 1..11) hour += 12
        if (mer == "am" && hour == 12) hour = 0
        if (hour !in 0..23) return null
        return hour to minute
    }

    private fun formatDurationLabel(seconds: Int): String = when {
        seconds >= 3600 && seconds % 3600 == 0 -> "${seconds / 3600}h"
        seconds >= 60 && seconds % 60 == 0 -> "${seconds / 60}m"
        seconds >= 60 -> "${seconds / 60}m ${seconds % 60}s"
        else -> "${seconds}s"
    }
}
