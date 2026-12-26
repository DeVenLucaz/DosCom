// Required Notice: Copyright (c) 2026 Pruthvi Patole (DeVenLucaz) — DosCom AI Core (https://github.com/DeVenLucaz/DosCom)
// Licensed under the PolyForm Noncommercial License 1.0.0 (see LICENSE-AI-CORE.md).
package com.devenlucaz.doscom.ai

import android.graphics.Bitmap
import android.util.Log
import com.devenlucaz.doscom.brain.BrainInput
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await

object LocalVisionEngine {
    private const val TAG = "LocalVisionEngine"
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    data class VisionResponse(
        val found: Boolean,
        val xPercent: Float,
        val yPercent: Float,
        val explanation: String,
        val elementDescription: String = ""
    )

    private val ocrNoiseWords = setOf("the", "and", "for", "with", "on", "at", "in", "to", "my", "is", "it")
    private val wordSplitRegex = Regex("""[^a-z0-9]+""")

    /**
     * Pure-JVM OCR candidate scorer: prefers full phrase hits, then multi-word overlap,
     * then whole-word matches over weak partial substrings.
     */
    internal fun scoreOcrCandidate(candidateText: String, exactQuery: String, queryWords: List<String>): Int {
        val cand = candidateText.lowercase().trim()
        if (cand.isEmpty() || exactQuery.isEmpty()) return 0
        if (cand == exactQuery) return 120
        if (cand.contains(exactQuery)) return 100

        val candTokens = cand.split(wordSplitRegex).filter { it.isNotBlank() }
        if (candTokens.isEmpty() || queryWords.isEmpty()) return 0

        var matchedWords = 0
        var wholeWordHits = 0
        var partialHits = 0
        for (qw in queryWords) {
            when {
                candTokens.any { it == qw } -> {
                    matchedWords++
                    wholeWordHits++
                }
                qw.length >= 3 && candTokens.any { it.contains(qw) } -> {
                    matchedWords++
                    partialHits++
                }
            }
        }
        if (matchedWords == 0) return 0

        val allMatchedBonus = if (matchedWords == queryWords.size) 35 else 0
        return allMatchedBonus + (wholeWordHits * 25) + (partialHits * 10)
    }

    suspend fun analyze(screenshot: Bitmap, query: String): VisionResponse? {
        try {
            val image = InputImage.fromBitmap(screenshot, 0)
            val result = recognizer.process(image).await()

            val queryLower = query.lowercase().trim()
            if (queryLower.isEmpty()) {
                return VisionResponse(false, 0f, 0f, "No target keyword to search on screen.")
            }
            val rawWords = queryLower.split(Regex("""\s+""")).filter { it.length >= 2 }
            val queryWords = rawWords.filter { it !in ocrNoiseWords }.ifEmpty { rawWords }

            var bestScore = 0
            var bestBox: android.graphics.Rect? = null
            var bestText = ""

            for (block in result.textBlocks) {
                for (line in block.lines) {
                    val lineScore = scoreOcrCandidate(line.text, queryLower, queryWords)
                    if (lineScore > bestScore && line.boundingBox != null) {
                        bestScore = lineScore
                        bestBox = line.boundingBox
                        bestText = line.text.trim()
                    }
                    for (element in line.elements) {
                        val elemScore = scoreOcrCandidate(element.text, queryLower, queryWords)
                        if (elemScore > bestScore && (element.boundingBox ?: line.boundingBox) != null) {
                            bestScore = elemScore
                            bestBox = element.boundingBox ?: line.boundingBox
                            bestText = element.text.trim()
                        }
                    }
                }
            }

            if (bestBox != null && bestScore >= 15) {
                val xPercent = bestBox.centerX() / screenshot.width.toFloat()
                val yPercent = bestBox.centerY() / screenshot.height.toFloat()
                BrainInput.recordVisualDetection(true)
                return VisionResponse(true, xPercent, yPercent, "Found \"$bestText\" on screen!", bestText)
            }

            BrainInput.recordVisualDetection(false)
            return VisionResponse(false, 0f, 0f, "Could not find text '$query' on screen.")
        } catch (e: Exception) {
            Log.e(TAG, "Local vision failed", e)
            return null
        }
    }

    suspend fun extractReadableSnippet(screenshot: Bitmap, maxChars: Int = 140): String {
        return try {
            val image = InputImage.fromBitmap(screenshot, 0)
            val result = recognizer.process(image).await()
            val joined = result.textBlocks
                .flatMap { it.lines }
                .map { it.text.trim() }
                .filter { it.length >= 2 }
                .take(8)
                .joinToString(" · ")
            BrainInput.recordVisualDetection(joined.isNotBlank())
            if (joined.length > maxChars) joined.take(maxChars - 3) + "..." else joined
        } catch (e: Exception) {
            Log.e(TAG, "Local OCR snippet failed", e)
            ""
        }
    }
}
