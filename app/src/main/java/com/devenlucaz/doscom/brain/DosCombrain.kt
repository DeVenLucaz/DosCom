package com.devenlucaz.doscom.brain

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Random

class LIFCore(
    val nIn: Int,
    val nHid: Int,
    private val activeMask: BooleanArray? = null
) {
    val membrane = FloatArray(nHid) { -65f }
    val vRest = -65f
    val vThresh = -50f
    val tau = 10f

    private val random = Random()
    private fun gaussian() = random.nextGaussian().toFloat()

    val weightsIn = Array(nIn) { i ->
        FloatArray(nHid) {
            if (activeMask == null || (i < activeMask.size && activeMask[i])) gaussian() * 3.5f else 0f
        }
    }
    val recurrent = Array(nHid) { FloatArray(nHid) { gaussian() * 0.45f } }

    fun resetWeights() {
        for (i in 0 until nIn) {
            val active = activeMask == null || (i < activeMask.size && activeMask[i])
            for (j in 0 until nHid) {
                weightsIn[i][j] = if (active) gaussian() * 3.5f else 0f
            }
        }
        for (i in recurrent.indices) {
            for (j in recurrent[i].indices) {
                recurrent[i][j] = gaussian() * 0.45f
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
            val dv = (vRest - membrane[j] + current) / tau
            membrane[j] += dv
            if (membrane[j] >= vThresh) {
                spikes[j] = 1f
                membrane[j] = vRest
            } else {
                spikes[j] = 0f
            }
        }
        return spikes
    }
}

class DosCombrain {
    companion object {
        private const val BRAIN_VERSION = 5
        const val CAT_CHILL = 0
        const val CAT_WORK = 1
        const val CAT_MAGIC = 2
        const val CAT_TOY = 3
        const val CAT_HOME_NAP = 4

        private fun maskOf(size: Int, vararg indices: Int): BooleanArray =
            BooleanArray(size).apply { for (idx in indices) if (idx in 0 until size) this[idx] = true }
    }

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
    val consciousCore = LIFCore(subSize + leftSize + rightSize, consciousSize)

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

    private val lock = Any()

    private fun normalizeInputs(inputs: FloatArray): FloatArray {
        if (inputs.size == inputSize) return inputs
        val normalized = FloatArray(inputSize)
        System.arraycopy(inputs, 0, normalized, 0, minOf(inputs.size, inputSize))
        return normalized
    }

    private data class PassResult(
        val conSpikeCounts: FloatArray,
        val hiddenInputSpikeCounts: FloatArray
    )

    private fun runSpikingPass(safeInputs: FloatArray, duration: Int): PassResult {
        val conSpikeCounts = FloatArray(consciousSize)
        val hiddenInCounts = FloatArray(subSize + leftSize + rightSize)

        var subSpikes = lastSubSpikes
        var leftSpikes = lastLeftSpikes
        var rightSpikes = lastRightSpikes
        var conSpikes = lastConsciousSpikes

        val conInputs = FloatArray(subSize + leftSize + rightSize)
        for (t in 0 until duration) {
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

        return PassResult(conSpikeCounts, hiddenInCounts)
    }

    fun think(inputs: FloatArray, duration: Int = 120): IntArray = synchronized(lock) {
        val safeInputs = normalizeInputs(inputs)
        val pass = runSpikingPass(safeInputs, duration)
        val spikeCounts = pass.conSpikeCounts

        val outputScores = FloatArray(outputSize)
        var maxScore = -Float.MAX_VALUE
        var sumScore = 0f
        for (i in 0 until outputSize) {
            var score = 0f
            for (h in 0 until consciousSize) {
                score += spikeCounts[h] * decisionLayer[h][i]
            }
            outputScores[i] = score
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

        // Determine highest-scoring category overall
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

    fun learn(inputs: FloatArray, targetOutputs: IntArray, reward: Float, epochs: Int = 16) = synchronized(lock) {
        val safeInputs = normalizeInputs(inputs)
        val pass = runSpikingPass(safeInputs, 100)
        val spikeCounts = pass.conSpikeCounts
        val inCounts = pass.hiddenInputSpikeCounts

        val lr = 0.012f * reward
        for (epoch in 0 until epochs) {
            for (h in 0 until consciousSize) {
                if (spikeCounts[h] > 0f) {
                    for (o in 0 until outputSize) {
                        var wasSelected = false
                        for (t in targetOutputs) {
                            if (t == o) {
                                wasSelected = true
                                break
                            }
                        }
                        if (wasSelected) {
                            decisionLayer[h][o] = (decisionLayer[h][o] + lr).coerceIn(-5f, 5f)
                        } else {
                            decisionLayer[h][o] = (decisionLayer[h][o] - lr * 0.12f).coerceIn(-5f, 5f)
                        }
                    }
                }
            }
        }

        // Gentle plasticity in consciousCore integration pathways so hemispheres re-balance over time
        val hiddenLr = 0.002f * reward
        for (pre in inCounts.indices) {
            if (inCounts[pre] > 0f) {
                for (h in 0 until consciousSize) {
                    if (spikeCounts[h] > 0f) {
                        consciousCore.weightsIn[pre][h] = (consciousCore.weightsIn[pre][h] + hiddenLr).coerceIn(-6f, 6f)
                    }
                }
            }
        }
        totalLearnSteps++
    }

    fun getTelemetrySummary(): String = synchronized(lock) {
        val avgAbsWeight = decisionLayer.sumOf { row -> row.sumOf { kotlin.math.abs(it.toDouble()) } } / (consciousSize * outputSize)
        val favName = when (val topIdx = lastOutputScores.indices.maxByOrNull { lastOutputScores[it] } ?: 0) {
            in 0..5 -> "Chilling"
            in 6..10 -> "Working"
            in 11..14 -> "Playful Magic"
            in 15..20 -> "ToyBox"
            else -> "Home Nap"
        }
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
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    fun load(context: Context): Boolean = loadFromFile(File(context.filesDir, "brain.json"))

    fun loadFromFile(file: File): Boolean = synchronized(lock) {
        if (!file.exists()) return@synchronized false
        return@synchronized try {
            val json = JSONObject(file.readText())
            if (!json.has("version") || json.getInt("version") != BRAIN_VERSION) return@synchronized false

            totalLearnSteps = json.optInt("learnSteps", 0)
            loadWeights(json, "sub_wIn", subCore.weightsIn)
            loadWeights(json, "sub_rec", subCore.recurrent)
            loadWeights(json, "left_wIn", leftCore.weightsIn)
            loadWeights(json, "left_rec", leftCore.recurrent)
            loadWeights(json, "right_wIn", rightCore.weightsIn)
            loadWeights(json, "right_rec", rightCore.recurrent)
            loadWeights(json, "con_wIn", consciousCore.weightsIn)
            loadWeights(json, "con_rec", consciousCore.recurrent)
            loadWeights(json, "decisionLayer", decisionLayer)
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
        lastOutputScores = FloatArray(outputSize)
        lastConfidence = 0f
        totalLearnSteps = 0
    }
}
