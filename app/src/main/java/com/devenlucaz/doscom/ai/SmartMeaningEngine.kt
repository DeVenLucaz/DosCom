// Required Notice: Copyright (c) 2026 Pruthvi Patole (DeVenLucaz) — DosCom AI Core (https://github.com/DeVenLucaz/DosCom)
// Licensed under the PolyForm Noncommercial License 1.0.0 (see LICENSE-AI-CORE.md).
package com.devenlucaz.doscom.ai

import android.content.Context
import com.devenlucaz.doscom.vernux.DosComIntentCatalog
import com.devenlucaz.doscom.vernux.IntentPattern
import com.devenlucaz.doscom.vernux.VernuxStore
import com.google.android.gms.tflite.java.TfLite
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.tensorflow.lite.InterpreterApi
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Unbundled Play Services TFLite semantic fallback (`all-MiniLM-L6-v2` INT8, ~15-22 MB optional pack).
 *
 * Runtime guarantees:
 * - Zero background CPU or idle RAM when not invoked; auto-unloads interpreter after 2 minutes idle.
 * - Uses 2-thread XNNPACK CPU delegates for fast ~15-45 ms midrange phone inference.
 * - Falls back silently to [Outcome.Unavailable] on de-Googled / MicroG phones without Play Services TFLite.
 */
object SmartMeaningEngine {

    private const val AUTO_UNLOAD_DELAY_MS = 2 * 60 * 1000L
    private const val DIRECT_EXECUTE_SCORE = 0.56f

    sealed class Outcome {
        data class Hit(
            val pattern: IntentPattern,
            val params: Map<String, String>,
            val score: Float,
            val margin: Float,
            val askSuggestionFirst: Boolean
        ) : Outcome()

        object NoMatch : Outcome()
        object Unavailable : Outcome()
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutex = Mutex()

    @Volatile
    private var interpreter: InterpreterApi? = null

    @Volatile
    private var tokenizer: WordPieceTokenizer? = null

    @Volatile
    private var anchorIndex: MeaningVectorMatcher.AnchorIndex? = null

    @Volatile
    private var idsTensorIdx = 0

    @Volatile
    private var maskTensorIdx = 1

    @Volatile
    private var seqLen = WordPieceTokenizer.DEFAULT_SEQ_LEN

    @Volatile
    private var tfliteModuleUnavailable = false

    private var unloadJob: Job? = null

    fun isModelLoaded(): Boolean = interpreter != null

    suspend fun classifyIfAvailable(context: Context, query: String): Outcome {
        val appContext = context.applicationContext
        if (tfliteModuleUnavailable || !MeaningPackManager.isInstalled(appContext)) {
            return Outcome.Unavailable
        }
        val clean = query.trim()
        if (clean.length < 3) return Outcome.NoMatch

        return withContext(Dispatchers.Default) {
            mutex.withLock {
                val ready = ensureLoadedLocked(appContext)
                if (!ready) return@withLock Outcome.Unavailable

                val interp = interpreter ?: return@withLock Outcome.Unavailable
                val tok = tokenizer ?: return@withLock Outcome.Unavailable
                val anchors = anchorIndex ?: return@withLock Outcome.Unavailable

                val hit = runCatching {
                    val encoded = tok.tokenize(clean)
                    val idsBuf = intArrayToDirectBuffer(encoded.inputIds)
                    val maskBuf = intArrayToDirectBuffer(encoded.attentionMask)
                    val outArr = Array(1) { FloatArray(anchors.embeddingDim) }

                    val inputs = Array<Any>(2) { ByteBuffer.allocateDirect(0) }
                    inputs[idsTensorIdx] = idsBuf
                    inputs[maskTensorIdx] = maskBuf

                    val outputs = HashMap<Int, Any>(1)
                    outputs[0] = outArr

                    interp.runForMultipleInputsOutputs(inputs, outputs)
                    MeaningVectorMatcher.match(outArr[0], anchors)
                }.getOrNull()

                scheduleIdleUnloadLocked()

                if (hit == null) {
                    Outcome.NoMatch
                } else {
                    val pattern = DosComIntentCatalog.findById(hit.intentId) ?: return@withLock Outcome.NoMatch
                    val params = VernuxStore.engine.matcher.extractParams(clean, pattern)
                    Outcome.Hit(
                        pattern = pattern,
                        params = params,
                        score = hit.score,
                        margin = hit.margin,
                        askSuggestionFirst = hit.score < DIRECT_EXECUTE_SCORE
                    )
                }
            }
        }
    }

    private suspend fun ensureLoadedLocked(appContext: Context): Boolean {
        if (interpreter != null && tokenizer != null && anchorIndex != null) return true
        return try {
            val loadedAnchors = MeaningPackManager.anchorsFile(appContext).readText().let {
                MeaningVectorMatcher.parseAnchorsJson(it)
            } ?: return false

            val loadedTokenizer = WordPieceTokenizer.fromFile(
                MeaningPackManager.vocabFile(appContext),
                seqLen = loadedAnchors.seqLen
            )

            TfLite.initialize(appContext).await()

            val options = InterpreterApi.Options()
                .setRuntime(InterpreterApi.Options.TfLiteRuntime.FROM_SYSTEM_ONLY)
                .setNumThreads(2)
                .setUseXNNPACK(true)

            val modelFile = MeaningPackManager.modelFile(appContext)
            val interp = InterpreterApi.create(modelFile, options)

            val firstName = runCatching { interp.getInputTensor(0).name() }.getOrDefault("")
            val iIdx = if (firstName.contains("inputs_1") || firstName.contains("input_ids")) 0 else 1
            val mIdx = if (iIdx == 0) 1 else 0

            interp.resizeInput(iIdx, intArrayOf(1, loadedAnchors.seqLen))
            interp.resizeInput(mIdx, intArrayOf(1, loadedAnchors.seqLen))
            interp.allocateTensors()

            idsTensorIdx = iIdx
            maskTensorIdx = mIdx
            seqLen = loadedAnchors.seqLen
            anchorIndex = loadedAnchors
            tokenizer = loadedTokenizer
            interpreter = interp
            true
        } catch (_: Throwable) {
            // Gracefully disable on phones missing Google Play Services TFLite dynamic module
            tfliteModuleUnavailable = true
            unloadInternal()
            false
        }
    }

    private fun scheduleIdleUnloadLocked() {
        unloadJob?.cancel()
        unloadJob = scope.launch {
            delay(AUTO_UNLOAD_DELAY_MS)
            mutex.withLock {
                unloadInternal()
            }
        }
    }

    fun unloadNow() {
        unloadJob?.cancel()
        unloadJob = null
        scope.launch {
            mutex.withLock {
                unloadInternal()
            }
        }
    }

    private fun unloadInternal() {
        try {
            interpreter?.close()
        } catch (_: Exception) {
        }
        interpreter = null
        tokenizer = null
        anchorIndex = null
    }

    private fun intArrayToDirectBuffer(values: IntArray): ByteBuffer {
        val buf = ByteBuffer.allocateDirect(values.size * 4).order(ByteOrder.nativeOrder())
        val intView = buf.asIntBuffer()
        intView.put(values)
        buf.rewind()
        return buf
    }
}
