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
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    data class VisionResponse(
        val found: Boolean,
        val xPercent: Float,
        val yPercent: Float,
        val explanation: String,
        val elementDescription: String = ""
    )

    suspend fun analyze(screenshot: Bitmap, query: String): VisionResponse? {
        try {
            val image = InputImage.fromBitmap(screenshot, 0)
            val result = recognizer.process(image).await()

            val queryLower = query.lowercase().trim()
            if (queryLower.isEmpty()) {
                return VisionResponse(false, 0f, 0f, "No target keyword to search on screen.")
            }
            val queryWords = queryLower.split(Regex("""\s+""")).filter { it.length >= 2 }

            // 1. Exact phrase match on full line text (most precise)
            for (block in result.textBlocks) {
                for (line in block.lines) {
                    val lineLow = line.text.lowercase()
                    if (lineLow.contains(queryLower)) {
                        val box = line.boundingBox
                        if (box != null) {
                            val xPercent = box.centerX() / screenshot.width.toFloat()
                            val yPercent = box.centerY() / screenshot.height.toFloat()
                            BrainInput.recordVisualDetection(true)
                            return VisionResponse(true, xPercent, yPercent, "Found \"${line.text.trim()}\" on screen!", line.text)
                        }
                    }
                }
            }

            // 2. Fallback: individual word match on OCR elements (e.g., "play store" -> "Play")
            if (queryWords.isNotEmpty()) {
                for (block in result.textBlocks) {
                    for (line in block.lines) {
                        for (element in line.elements) {
                            val wordLow = element.text.lowercase().trim()
                            if (wordLow.length >= 2 && queryWords.any { wordLow == it || wordLow.contains(it) }) {
                                val box = element.boundingBox ?: line.boundingBox ?: continue
                                val xPercent = box.centerX() / screenshot.width.toFloat()
                                val yPercent = box.centerY() / screenshot.height.toFloat()
                                BrainInput.recordVisualDetection(true)
                                return VisionResponse(true, xPercent, yPercent, "Found \"${element.text.trim()}\" on screen!", element.text)
                            }
                        }
                    }
                }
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
