// Required Notice: Copyright (c) 2026 Pruthvi Patole (DeVenLucaz) — DosCom AI Core (https://github.com/DeVenLucaz/DosCom)
// Licensed under the PolyForm Noncommercial License 1.0.0 (see LICENSE-AI-CORE.md).
package com.devenlucaz.doscom.ai

import org.json.JSONObject
import kotlin.math.sqrt

/**
 * Pure-Kotlin cosine-similarity matcher over precomputed 384-dim Smart Meaning Pack anchors.
 * Separated from Android/Play Services TFLite APIs so JVM unit tests verify anchor loading,
 * cosine ranking, confidence thresholding, and ambiguity rejection directly.
 */
object MeaningVectorMatcher {

    data class AnchorEntry(
        val intentId: String,
        val vector: FloatArray
    )

    data class AnchorIndex(
        val version: Int,
        val modelName: String,
        val seqLen: Int,
        val embeddingDim: Int,
        val minSimilarity: Float,
        val minMargin: Float,
        val anchors: List<AnchorEntry>
    )

    data class SemanticHit(
        val intentId: String,
        val score: Float,
        val margin: Float
    )

    fun l2Normalize(vec: FloatArray): FloatArray {
        var normSq = 0.0
        for (v in vec) {
            normSq += v.toDouble() * v.toDouble()
        }
        val norm = sqrt(normSq).toFloat()
        if (!norm.isFinite() || norm <= 1e-6f) return FloatArray(vec.size)
        val out = FloatArray(vec.size)
        val inv = 1f / norm
        for (i in vec.indices) {
            out[i] = vec[i] * inv
        }
        return out
    }

    fun dot(a: FloatArray, b: FloatArray): Float {
        if (a.size != b.size) return 0f
        var sum = 0f
        for (i in a.indices) {
            sum += a[i] * b[i]
        }
        return sum
    }

    fun parseAnchorsJson(raw: String): AnchorIndex? {
        return try {
            val root = JSONObject(raw)
            val version = root.optInt("version", 1)
            val modelName = root.optString("modelName", "all-MiniLM-L6-v2-quant-int8")
            val seqLen = root.optInt("seqLen", WordPieceTokenizer.DEFAULT_SEQ_LEN)
            val dim = root.optInt("embeddingDim", 384)
            val minSim = root.optDouble("minSimilarity", 0.45).toFloat().coerceIn(0.25f, 0.90f)
            val minMargin = root.optDouble("minMargin", 0.02).toFloat().coerceIn(0.0f, 0.30f)

            val arr = root.getJSONArray("intents")
            val entries = ArrayList<AnchorEntry>(arr.length())
            for (i in 0 until arr.length()) {
                val item = arr.getJSONObject(i)
                val id = item.optString("id", "").trim()
                val vecArr = item.optJSONArray("vector") ?: continue
                if (id.isEmpty() || vecArr.length() != dim) continue
                val vec = FloatArray(dim) { idx -> vecArr.getDouble(idx).toFloat() }
                entries.add(AnchorEntry(id, l2Normalize(vec)))
            }
            if (entries.isEmpty()) return null
            AnchorIndex(version, modelName, seqLen, dim, minSim, minMargin, entries)
        } catch (_: Exception) {
            null
        }
    }

    fun match(queryEmbedding: FloatArray, index: AnchorIndex): SemanticHit? {
        if (queryEmbedding.size != index.embeddingDim || index.anchors.isEmpty()) return null
        val qNorm = l2Normalize(queryEmbedding)

        var bestId = ""
        var bestScore = Float.NEGATIVE_INFINITY
        var secondScore = Float.NEGATIVE_INFINITY

        for (entry in index.anchors) {
            val sim = dot(qNorm, entry.vector)
            if (sim > bestScore) {
                secondScore = bestScore
                bestScore = sim
                bestId = entry.intentId
            } else if (sim > secondScore) {
                secondScore = sim
            }
        }

        val margin = if (secondScore.isFinite()) bestScore - secondScore else bestScore
        if (bestScore < index.minSimilarity || margin < index.minMargin) {
            return null
        }
        return SemanticHit(intentId = bestId, score = bestScore, margin = margin)
    }
}
