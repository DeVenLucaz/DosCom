// Required Notice: Copyright (c) 2026 Pruthvi Patole (DeVenLucaz) — Spark Core SNN v3.2.0 (https://github.com/DeVenLucaz/DosCom)
// Licensed under the PolyForm Noncommercial License 1.0.0 (see LICENSE-AI-CORE.md).
package com.devenlucaz.doscom.brain

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Random
import kotlin.math.abs
import kotlin.math.exp

class LIFCore(
    val nIn: Int,
    val nHid: Int,
    private val activeMask: BooleanArray? = null,
    private val inputGain: Float = 1.4f
) {
    val membrane = FloatArray(nHid) { -65f }
    val vRest = -65f
    val vThresh = -59.5f
    val tau = 10f

    private val random = Random()
    private fun gaussian() = random.nextGaussian().toFloat()

    val weightsIn = Array(nIn) { i ->
        FloatArray(nHid) {
            if (activeMask == null || (i < activeMask.size && activeMask[i])) gaussian() * 3.5f else 0f
        }
    }
    val recurrent = Array(nHid) { FloatArray(nHid) { gaussian() * 0.42f } }

    fun resetWeights() {
        for (i in 0 until nIn) {
            val active = activeMask == null || (i < activeMask.size && activeMask[i])
            for (j in 0 until nHid) {
                weightsIn[i][j] = if (active) gaussian() * 3.5f else 0f
            }
        }
        for (i in recurrent.indices) {
            for (j in recurrent[i].indices) {
                recurrent[i][j] = gaussian() * 0.42f
            }
        }
        membrane.fill(vRest)
    }

    fun update(input: FloatArray, lastSpikes: FloatArray): FloatArray {
        val spikes = FloatArray(nHid)
        for (j in 0 until nHid) {
            var current = 0f
            for (i in 0 until nIn) {
                val w = weightsIn[i][j]
                if (w != 0f) current += input[i] * w
            }
            for (k in 0 until nHid) {
                current += lastSpikes[k] * recurrent[k][j]
            }
            val dv = (vRest - membrane[j] + current * inputGain) / tau
            val nextV = (membrane[j] + dv).coerceIn(vRest - 18f, vThresh + 8f)
            if (nextV >= vThresh) {
                spikes[j] = 1f
                membrane[j] = vRest
            } else {
                spikes[j] = 0f
                membrane[j] = nextV
            }
        }
        return spikes
    }
}

class DosCombrain {
    companion object {
        private const val BRAIN_VERSION = 5
        private const val MAX_EPISODES = 96
        const val CAT_CHILL = 0
        const val CAT_WORK = 1
        const val CAT_MAGIC = 2
        const val CAT_TOY = 3
        const val CAT_HOME_NAP = 4

        private fun maskOf(size: Int, vararg indices: Int): BooleanArray =
            BooleanArray(size).apply { for (idx in indices) if (idx in 0 until size) this[idx] = true }
    }

    private data class Episode(
        val inputs: FloatArray,
        val targets: IntArray,
        val reward: Float
    )

    // Specialized SNN topology:
    // 24 real inputs -> Subconscious(32) + Left Logic(56) + Right Creative(56) -> Conscious(80) -> 22 behaviors
    val inputSize = BrainInput.INPUT_SIZE
    val subSize = 32
    val leftSize = 56
    val rightSize = 56
    val consciousSize = 80
    val outputSize = 22 // 0-5 Chill, 6-10 Work, 11-14 Magic, 15-20 ToyBox, 21 HomeNap

    val subCore = LIFCore(inputSize, subSize, maskOf(inputSize, 0, 2, 10, 11, 13, 14, 15, 16, 22, 23))
    val leftCore = LIFCore(inputSize, leftSize, maskOf(inputSize, 0, 1, 2, 3, 10, 11, 12, 17, 19, 20, 21, 22, 23))
    val rightCore = LIFCore(inputSize, rightSize, maskOf(inputSize, 4, 5, 6, 7, 8, 9, 13, 18))
    val consciousCore = LIFCore(subSize + leftSize + rightSize, consciousSize, inputGain = 3.4f)

    private val random = Random()
    private fun gaussian() = random.nextGaussian().toFloat()

    val decisionLayer = Array(consciousSize) { FloatArray(outputSize) { gaussian() * 0.08f } }

    var lastSubSpikes = FloatArray(subSize)
    var lastLeftSpikes = FloatArray(leftSize)
    var lastRightSpikes = FloatArray(rightSize)
    var lastConsciousSpikes = FloatArray(consciousSize)

    @Volatile var lastConfidence = 0f
    @Volatile var totalLearnSteps = 0
    @Volatile var lastOutputScores = FloatArray(outputSize)
    @Volatile var rewardBaseline = 0f
        private set
    @Volatile var isDirty = false
        private set

    private var lastConEligibility = FloatArray(consciousSize)
    private var lastInEligibility = FloatArray(subSize + leftSize + rightSize)
    private val episodes = ArrayList<Episode>(MAX_EPISODES)

    private val lock = Any()

    private fun normalizeInputs(inputs: FloatArray): FloatArray {
        if (inputs.size == inputSize) return inputs
        val normalized = FloatArray(inputSize)
        System.arraycopy(inputs, 0, normalized, 0, minOf(inputs.size, inputSize))
        return normalized
    }

    private data class PassResult(
        val conSpikeCounts: FloatArray,
        val hiddenInputSpikeCounts: FloatArray,
        val ticks: Int
    )

    private fun runSpikingPass(safeInputs: FloatArray, duration: Int): PassResult {
        val safeTicks = duration.coerceAtLeast(1)
        val conSpikeCounts = FloatArray(consciousSize)
        val hiddenInCounts = FloatArray(subSize + leftSize + rightSize)

        var subSpikes = lastSubSpikes
        var leftSpikes = lastLeftSpikes
        var rightSpikes = lastRightSpikes
        var conSpikes = lastConsciousSpikes

        val conInputs = FloatArray(subSize + leftSize + rightSize)
        for (t in 0 until safeTicks) {
            subSpikes = subCore.update(safeInputs, subSpikes)
            leftSpikes = leftCore.update(safeInputs, leftSpikes)
            rightSpikes = rightCore.update(safeInputs, rightSpikes)

            System.arraycopy(subSpikes, 0, conInputs, 0, subSize)
            System.arraycopy(leftSpikes, 0, conInputs, subSize, leftSize)
            System.arraycopy(rightSpikes, 0, conInputs, subSize + leftSize, rightSize)

            conSpikes = consciousCore.update(conInputs, conSpikes)

            for (i in hiddenInCounts.indices) {
                hiddenInCounts[i] += conInputs[i]
            }
            for (i in 0 until consciousSize) {
                conSpikeCounts[i] += conSpikes[i]
            }
        }

        lastSubSpikes = subSpikes
        lastLeftSpikes = leftSpikes
        lastRightSpikes = rightSpikes
        lastConsciousSpikes = conSpikes

        // Maintain decaying eligibility traces from firing rates
        for (i in lastInEligibility.indices) {
            val rate = (hiddenInCounts[i] / safeTicks).coerceIn(0f, 1f)
            lastInEligibility[i] = (lastInEligibility[i] * 0.4f + rate * 0.6f).coerceIn(0f, 1f)
        }
        for (i in 0 until consciousSize) {
            val rate = (conSpikeCounts[i] / safeTicks).coerceIn(0f, 1f)
            lastConEligibility[i] = (lastConEligibility[i] * 0.4f + rate * 0.6f).coerceIn(0f, 1f)
        }

        return PassResult(conSpikeCounts, hiddenInCounts, safeTicks)
    }

    private fun computeOutputScores(spikeCounts: FloatArray): FloatArray {
        val outputScores = FloatArray(outputSize)
        for (i in 0 until outputSize) {
            var score = 0f
            for (h in 0 until consciousSize) {
                score += spikeCounts[h] * decisionLayer[h][i]
            }
            outputScores[i] = score
        }
        return outputScores
    }

    fun think(inputs: FloatArray, duration: Int = 120): IntArray = synchronized(lock) {
        val safeInputs = normalizeInputs(inputs)
        val pass = runSpikingPass(safeInputs, duration)
        val spikeCounts = pass.conSpikeCounts

        val outputScores = computeOutputScores(spikeCounts)
        var maxScore = -Float.MAX_VALUE
        var sumScore = 0f
        for (i in 0 until outputSize) {
            val score = outputScores[i]
            sumScore += score
            if (score > maxScore) maxScore = score
        }
        lastOutputScores = outputScores
        val meanScore = sumScore / outputSize
        lastConfidence = (maxScore - meanScore).coerceAtLeast(0f)

        fun bestInRange(start: Int, end: Int): Int {
            var best = start
            var bestVal = -Float.MAX_VALUE
            for (i in start..end) {
                if (outputScores[i] > bestVal) {
                    bestVal = outputScores[i]
                    best = i
                }
            }
            return best
        }

        val bestChill = bestInRange(0, 5)
        val bestWork = bestInRange(6, 10)
        val bestMagic = bestInRange(11, 14)
        val bestToy = bestInRange(15, 20)

        val catScores = floatArrayOf(
            outputScores[bestChill],
            outputScores[bestWork],
            outputScores[bestMagic],
            outputScores[bestToy],
            outputScores[21]
        )
        var bestCategory = 0
        for (c in catScores.indices) {
            if (catScores[c] > catScores[bestCategory]) bestCategory = c
        }

        return intArrayOf(bestChill, bestWork, bestMagic, bestToy, bestCategory)
    }

    /**
     * Rate-coded, advantage-modulated SNN update with soft-target margin prediction error,
     * gentle homeostatic weight decay, and episodic replay to avoid saturation & forgetting.
     */
    fun learn(inputs: FloatArray, targetOutputs: IntArray, reward: Float, epochs: Int = 16) = synchronized(lock) {
        val safeInputs = normalizeInputs(inputs)
        val clampedTargets = targetOutputs.filter { it in 0 until outputSize }.toIntArray()
        if (clampedTargets.isEmpty()) return@synchronized

        applySingleEpisodeUpdate(safeInputs, clampedTargets, reward, stepIntensity = (epochs.coerceIn(1, 16) / 8f).coerceIn(0.4f, 1.5f))

        // Replay up to 2 prior real experiences gently so new lessons don't erase older habits
        if (episodes.size >= 4) {
            val replayCount = minOf(2, episodes.size)
            for (r in 0 until replayCount) {
                val ep = episodes[random.nextInt(episodes.size)]
                applySingleEpisodeUpdate(ep.inputs, ep.targets, ep.reward, stepIntensity = 0.25f)
            }
        }

        if (abs(reward) >= 0.15f) {
            if (episodes.size >= MAX_EPISODES) {
                episodes.removeAt(0)
            }
            episodes.add(Episode(safeInputs.copyOf(), clampedTargets.copyOf(), reward.coerceIn(-1f, 1f)))
        }

        rewardBaseline = (rewardBaseline * 0.90f + reward * 0.10f).coerceIn(-0.45f, 0.45f)
        totalLearnSteps++
        isDirty = true
    }

    private fun applySingleEpisodeUpdate(
        safeInputs: FloatArray,
        targetOutputs: IntArray,
        reward: Float,
        stepIntensity: Float
    ) {
        val pass = runSpikingPass(safeInputs, 80)
        val spikeCounts = pass.conSpikeCounts
        val inCounts = pass.hiddenInputSpikeCounts
        val ticks = pass.ticks.toFloat()

        // Compute current softmax distribution over outputs so predicted-right outcomes
        // have near-zero error instead of endlessly pushing weights to +-5
        val scores = computeOutputScores(spikeCounts)
        val maxS = scores.maxOrNull() ?: 0f
        var expSum = 0.0
        val probs = FloatArray(outputSize)
        for (o in 0 until outputSize) {
            val e = exp(((scores[o] - maxS) * 0.08f).coerceIn(-12f, 0f).toDouble())
            probs[o] = e.toFloat()
            expSum += e
        }
        val invSum = if (expSum > 0.0) (1.0 / expSum).toFloat() else (1f / outputSize)
        for (o in 0 until outputSize) probs[o] *= invSum

        // Subtract baseline on positive rewards while preserving full strength for explicit negative corrections
        val advantage = if (reward >= 0f) {
            (reward - rewardBaseline * 0.65f).coerceIn(0.05f * reward, reward.coerceAtLeast(0.05f))
        } else {
            (reward - rewardBaseline.coerceAtLeast(0f) * 0.5f).coerceIn(-1.4f, -0.05f)
        }

        val targetSet = targetOutputs.toSet()
        val baseLr = 0.08f * advantage * stepIntensity
        val decay = 0.996f

        for (h in 0 until consciousSize) {
            val conRate = ((spikeCounts[h] / ticks) * 0.7f + lastConEligibility[h] * 0.3f).coerceIn(0f, 1f)
            if (conRate <= 0.01f) continue

            for (o in 0 until outputSize) {
                val isTarget = o in targetSet
                val predError = if (advantage >= 0f) {
                    if (isTarget) (1f - probs[o]).coerceIn(0.08f, 1f) else -(probs[o] * 0.45f)
                } else {
                    if (isTarget) (0.35f + probs[o]).coerceIn(0.35f, 1.35f) else -(probs[o] * 0.15f)
                }
                val nextW = decisionLayer[h][o] * decay + baseLr * conRate * predError
                decisionLayer[h][o] = nextW.coerceIn(-5f, 5f)
            }
        }

        // Targeted consciousCore integration plasticity gated by postsynaptic activity & reward advantage
        val hiddenLr = 0.006f * advantage * stepIntensity
        val hiddenDecay = 0.9985f
        for (pre in inCounts.indices) {
            val preRate = ((inCounts[pre] / ticks) * 0.7f + lastInEligibility[pre] * 0.3f).coerceIn(0f, 1f)
            if (preRate <= 0.01f) continue
            for (h in 0 until consciousSize) {
                val conRate = (spikeCounts[h] / ticks).coerceIn(0f, 1f)
                if (conRate > 0.02f) {
                    val delta = hiddenLr * preRate * conRate
                    consciousCore.weightsIn[pre][h] = (consciousCore.weightsIn[pre][h] * hiddenDecay + delta).coerceIn(-6f, 6f)
                }
            }
        }
    }

    fun getTopCategory(): Int = synchronized(lock) {
        val scores = lastOutputScores
        if (scores.all { it == 0f }) return CAT_CHILL
        fun maxRange(s: Int, e: Int): Float = (s..e).maxOf { scores[it] }
        val cats = floatArrayOf(
            maxRange(0, 5),
            maxRange(6, 10),
            maxRange(11, 14),
            maxRange(15, 20),
            scores[21]
        )
        cats.indices.maxByOrNull { cats[it] } ?: CAT_CHILL
    }

    fun getCategoryLabel(cat: Int = getTopCategory()): String = when (cat) {
        CAT_WORK -> "Working"
        CAT_MAGIC -> "Playful Magic"
        CAT_TOY -> "ToyBox"
        CAT_HOME_NAP -> "Home Nap"
        else -> "Chilling"
    }

    fun getTelemetrySummary(): String = synchronized(lock) {
        val avgAbsWeight = decisionLayer.sumOf { row -> row.sumOf { abs(it.toDouble()) } } / (consciousSize * outputSize)
        val favName = getCategoryLabel()
        "$totalLearnSteps lessons · strength ${"%.2f".format(avgAbsWeight)} · leans $favName"
    }

    private fun saveWeights(json: JSONObject, key: String, weights: Array<FloatArray>) {
        val arr = JSONArray()
        for (row in weights) {
            val r = JSONArray()
            for (v in row) r.put(v.toDouble())
            arr.put(r)
        }
        json.put(key, arr)
    }

    private fun loadWeights(json: JSONObject, key: String, target: Array<FloatArray>) {
        if (!json.has(key)) return
        val arr = json.getJSONArray(key)
        for (i in 0 until minOf(arr.length(), target.size)) {
            val r = arr.getJSONArray(i)
            for (j in 0 until minOf(r.length(), target[i].size)) {
                target[i][j] = r.getDouble(j).toFloat()
            }
        }
    }

    fun save(context: Context) {
        saveToFile(File(context.filesDir, "brain.json"))
    }

    fun saveToFile(file: File): Boolean = synchronized(lock) {
        try {
            val json = JSONObject()
            json.put("version", BRAIN_VERSION)
            json.put("learnSteps", totalLearnSteps)
            json.put("rewardBaseline", rewardBaseline.toDouble())

            saveWeights(json, "sub_wIn", subCore.weightsIn)
            saveWeights(json, "sub_rec", subCore.recurrent)
            saveWeights(json, "left_wIn", leftCore.weightsIn)
            saveWeights(json, "left_rec", leftCore.recurrent)
            saveWeights(json, "right_wIn", rightCore.weightsIn)
            saveWeights(json, "right_rec", rightCore.recurrent)
            saveWeights(json, "con_wIn", consciousCore.weightsIn)
            saveWeights(json, "con_rec", consciousCore.recurrent)
            saveWeights(json, "decisionLayer", decisionLayer)

            file.parentFile?.mkdirs()
            val tmpFile = File(file.parentFile, "${file.name}.tmp")
            tmpFile.writeText(json.toString())
            if (!tmpFile.renameTo(file)) {
                file.writeText(json.toString())
                tmpFile.delete()
            }
            isDirty = false
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    fun load(context: Context): Boolean {
        if (loadFromFile(File(context.filesDir, "brain.json"))) return true
        return loadFromAsset(context, "base_brain.json")
    }

    fun loadFromAsset(context: Context, assetName: String): Boolean {
        return try {
            val raw = context.applicationContext.assets.open(assetName).bufferedReader().use { it.readText() }
            loadFromJsonString(raw)
        } catch (_: Exception) {
            false
        }
    }

    fun loadFromFile(file: File): Boolean {
        if (!file.exists()) return false
        return try {
            loadFromJsonString(file.readText())
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    fun loadFromJsonString(rawJson: String): Boolean = synchronized(lock) {
        return@synchronized try {
            val json = JSONObject(rawJson)
            if (!json.has("version") || json.getInt("version") != BRAIN_VERSION) return@synchronized false

            totalLearnSteps = json.optInt("learnSteps", 0)
            rewardBaseline = json.optDouble("rewardBaseline", 0.0).toFloat().coerceIn(-0.45f, 0.45f)
            loadWeights(json, "sub_wIn", subCore.weightsIn)
            loadWeights(json, "sub_rec", subCore.recurrent)
            loadWeights(json, "left_wIn", leftCore.weightsIn)
            loadWeights(json, "left_rec", leftCore.recurrent)
            loadWeights(json, "right_wIn", rightCore.weightsIn)
            loadWeights(json, "right_rec", rightCore.recurrent)
            loadWeights(json, "con_wIn", consciousCore.weightsIn)
            loadWeights(json, "con_rec", consciousCore.recurrent)
            loadWeights(json, "decisionLayer", decisionLayer)
            isDirty = false
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    fun reset(context: Context) = synchronized(lock) {
        val file = File(context.filesDir, "brain.json")
        if (file.exists()) {
            file.delete()
        }
        subCore.resetWeights()
        leftCore.resetWeights()
        rightCore.resetWeights()
        consciousCore.resetWeights()
        for (i in 0 until consciousSize) {
            for (j in 0 until outputSize) { decisionLayer[i][j] = gaussian() * 0.08f }
        }
        lastSubSpikes = FloatArray(subSize)
        lastLeftSpikes = FloatArray(leftSize)
        lastRightSpikes = FloatArray(rightSize)
        lastConsciousSpikes = FloatArray(consciousSize)
        lastConEligibility = FloatArray(consciousSize)
        lastInEligibility = FloatArray(subSize + leftSize + rightSize)
        episodes.clear()
        lastOutputScores = FloatArray(outputSize)
        lastConfidence = 0f
        totalLearnSteps = 0
        rewardBaseline = 0f
        isDirty = false
    }
}
