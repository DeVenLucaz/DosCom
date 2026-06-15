package com.devenlucaz.doscom.ai

import android.graphics.Bitmap
import android.util.Log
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
            
            val queryLower = query.lowercase()
            for (block in result.textBlocks) {
                for (line in block.lines) {
                    if (line.text.lowercase().contains(queryLower)) {
                        val box = line.boundingBox
                        if (box != null) {
                            val xPercent = box.centerX() / screenshot.width.toFloat()
                            val yPercent = box.centerY() / screenshot.height.toFloat()
                            return VisionResponse(true, xPercent, yPercent, "Found matching text locally.", line.text)
                        }
                    }
                }
            }
            return VisionResponse(false, 0f, 0f, "Could not find text '$query' on screen.")
        } catch (e: Exception) {
            Log.e(TAG, "Local vision failed", e)
            return null
        }
    }
}
