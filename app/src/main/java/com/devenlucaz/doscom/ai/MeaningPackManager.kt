// Required Notice: Copyright (c) 2026 Pruthvi Patole (DeVenLucaz) — DosCom AI Core (https://github.com/DeVenLucaz/DosCom)
// Licensed under the PolyForm Noncommercial License 1.0.0 (see LICENSE-AI-CORE.md).
package com.devenlucaz.doscom.ai

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/**
 * Manages the optional on-demand Smart Meaning Pack (~14.2 MB compressed / ~22.4 MB unpacked)
 * downloaded straight into private app storage (`filesDir/meaning_pack`) with strict SHA-256 verification.
 * Phones that skip downloading keep the tiny ~8.5 MB APK with zero extra disk/RAM cost.
 */
object MeaningPackManager {

    const val PACK_VERSION = 1
    const val DOWNLOAD_URL =
        "https://github.com/DeVenLucaz/DosCom/releases/download/meaning-pack-v1/smart-meaning-pack-v1.zip"
    const val EXPECTED_ZIP_SHA256 =
        "09ee4b418d7a20b58d5cc8f4e589b4d778f0b9b1088dbfc95a6a42a3e246dfe8"
    const val EXPECTED_ZIP_SIZE_BYTES = 14_918_728L

    private val lock = Any()

    data class PackStatus(
        val installed: Boolean,
        val diskMb: Float = 0f,
        val sha256Prefix: String = "",
        val intentCount: Int = 0,
        val modelLoaded: Boolean = false
    )

    fun packDir(context: Context): File = File(context.applicationContext.filesDir, "meaning_pack")
    fun modelFile(context: Context): File = File(packDir(context), "model.tflite")
    fun vocabFile(context: Context): File = File(packDir(context), "vocab.txt")
    fun anchorsFile(context: Context): File = File(packDir(context), "anchors.json")
    private fun metaFile(context: Context): File = File(packDir(context), "pack_meta.json")

    fun isInstalled(context: Context): Boolean {
        val m = modelFile(context)
        val v = vocabFile(context)
        val a = anchorsFile(context)
        return m.isFile && m.length() > 1_000_000L && v.isFile && v.length() > 10_000L && a.isFile && a.length() > 1_000L
    }

    fun getStatus(context: Context): PackStatus {
        val appContext = context.applicationContext
        if (!isInstalled(appContext)) {
            return PackStatus(installed = false, modelLoaded = SmartMeaningEngine.isModelLoaded())
        }
        val totalBytes = modelFile(appContext).length() + vocabFile(appContext).length() + anchorsFile(appContext).length()
        val metaJson = runCatching { metaFile(appContext).takeIf { it.isFile }?.readText() }.getOrNull()
        val meta = metaJson?.let { runCatching { JSONObject(it) }.getOrNull() }
        return PackStatus(
            installed = true,
            diskMb = totalBytes / (1024f * 1024f),
            sha256Prefix = meta?.optString("zipSha256", EXPECTED_ZIP_SHA256)?.take(12).orEmpty(),
            intentCount = meta?.optInt("intentCount", 34) ?: 34,
            modelLoaded = SmartMeaningEngine.isModelLoaded()
        )
    }

    suspend fun downloadAndInstall(
        context: Context,
        onProgress: (percent: Int) -> Unit = {}
    ): Result<PackStatus> = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val rootDir = packDir(appContext)
        val stagingDir = File(appContext.filesDir, "meaning_pack_staging")
        val tmpZip = File(appContext.cacheDir, "smart_meaning_pack_dl.tmp")
        try {
            if (stagingDir.exists()) stagingDir.deleteRecursively()
            stagingDir.mkdirs()
            tmpZip.delete()

            val conn = (URL(DOWNLOAD_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 45_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "DosCom-Android")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                return@withContext Result.failure(IllegalStateException("HTTP $code downloading Meaning Pack"))
            }
            val contentLength = conn.contentLengthLong.takeIf { it > 0L } ?: EXPECTED_ZIP_SIZE_BYTES
            val digest = MessageDigest.getInstance("SHA-256")
            var downloaded = 0L
            var lastReportedPct = -1

            conn.inputStream.use { input ->
                FileOutputStream(tmpZip).use { output ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        output.write(buf, 0, read)
                        digest.update(buf, 0, read)
                        downloaded += read
                        val pct = ((downloaded * 100L) / contentLength).toInt().coerceIn(0, 99)
                        if (pct != lastReportedPct) {
                            lastReportedPct = pct
                            onProgress(pct)
                        }
                    }
                }
            }

            val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
            if (!actualSha.equals(EXPECTED_ZIP_SHA256, ignoreCase = true)) {
                return@withContext Result.failure(
                    SecurityException("SHA-256 mismatch ($actualSha)")
                )
            }

            val stagingCanonical = stagingDir.canonicalPath + File.separator
            ZipInputStream(BufferedInputStream(FileInputStream(tmpZip))).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val simpleName = File(entry.name).name
                        if (simpleName in setOf("model.tflite", "vocab.txt", "anchors.json")) {
                            val target = File(stagingDir, simpleName)
                            if (!target.canonicalPath.startsWith(stagingCanonical)) {
                                return@withContext Result.failure(SecurityException("Unsafe zip path"))
                            }
                            FileOutputStream(target).use { fos -> zis.copyTo(fos) }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            val stagedAnchors = File(stagingDir, "anchors.json")
            val parsedIndex = stagedAnchors.takeIf { it.isFile }?.let {
                MeaningVectorMatcher.parseAnchorsJson(it.readText())
            } ?: return@withContext Result.failure(IllegalStateException("Missing or invalid anchors.json"))

            val stagedModel = File(stagingDir, "model.tflite")
            val stagedVocab = File(stagingDir, "vocab.txt")
            if (!hasTfliteHeader(stagedModel) || stagedVocab.length() < 10_000L) {
                return@withContext Result.failure(IllegalStateException("Pack assets corrupted"))
            }

            val modelSha = sha256File(stagedModel)
            val vocabSha = sha256File(stagedVocab)
            val anchorsSha = sha256File(stagedAnchors)

            File(stagingDir, "pack_meta.json").writeText(
                JSONObject().apply {
                    put("version", PACK_VERSION)
                    put("zipSha256", actualSha)
                    put("modelSha256", modelSha)
                    put("vocabSha256", vocabSha)
                    put("anchorsSha256", anchorsSha)
                    put("intentCount", parsedIndex.anchors.size)
                    put("installedAtMs", System.currentTimeMillis())
                }.toString()
            )

            SmartMeaningEngine.unloadNow()
            synchronized(lock) {
                if (rootDir.exists()) rootDir.deleteRecursively()
                if (!stagingDir.renameTo(rootDir)) {
                    rootDir.mkdirs()
                    stagingDir.listFiles()?.forEach { f ->
                        f.copyTo(File(rootDir, f.name), overwrite = true)
                    }
                    stagingDir.deleteRecursively()
                }
            }
            onProgress(100)
            Result.success(getStatus(appContext))
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            tmpZip.delete()
            if (stagingDir.exists()) stagingDir.deleteRecursively()
        }
    }

    suspend fun verifyInstalledPack(context: Context): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        if (!isInstalled(appContext)) return@withContext false to "Pack not installed."
        val model = modelFile(appContext)
        val vocab = vocabFile(appContext)
        val anchors = anchorsFile(appContext)

        if (!hasTfliteHeader(model)) {
            return@withContext false to "Invalid TFLite flatbuffer header."
        }
        val parsed = MeaningVectorMatcher.parseAnchorsJson(anchors.readText())
            ?: return@withContext false to "Corrupt anchors index."
        val tokenizer = runCatching { WordPieceTokenizer.fromFile(vocab, parsed.seqLen) }.getOrNull()
            ?: return@withContext false to "Failed reading vocab.txt."
        if (tokenizer.vocabSize() < 20_000) {
            return@withContext false to "Incomplete WordPiece vocab (${tokenizer.vocabSize()})."
        }

        val meta = runCatching {
            metaFile(appContext).takeIf { it.isFile }?.let { JSONObject(it.readText()) }
        }.getOrNull()
        if (meta != null) {
            val expectedModel = meta.optString("modelSha256", "")
            val expectedVocab = meta.optString("vocabSha256", "")
            val expectedAnchors = meta.optString("anchorsSha256", "")
            if (expectedModel.isNotEmpty() && !expectedModel.equals(sha256File(model), ignoreCase = true)) {
                return@withContext false to "model.tflite checksum mismatch — re-download recommended."
            }
            if (expectedVocab.isNotEmpty() && !expectedVocab.equals(sha256File(vocab), ignoreCase = true)) {
                return@withContext false to "vocab.txt checksum mismatch."
            }
            if (expectedAnchors.isNotEmpty() && !expectedAnchors.equals(sha256File(anchors), ignoreCase = true)) {
                return@withContext false to "anchors.json checksum mismatch."
            }
        }
        true to "Verified ✓ (${parsed.anchors.size} intents, ${tokenizer.vocabSize()} tokens)"
    }

    fun deletePack(context: Context) {
        val appContext = context.applicationContext
        SmartMeaningEngine.unloadNow()
        synchronized(lock) {
            val dir = packDir(appContext)
            if (dir.exists()) dir.deleteRecursively()
        }
    }

    private fun hasTfliteHeader(file: File): Boolean {
        if (!file.isFile || file.length() < 16L) return false
        return try {
            FileInputStream(file).use { fis ->
                val header = ByteArray(8)
                if (fis.read(header) < 8) return false
                // FlatBuffer file identifier "TFL3" sits at bytes 4..7
                header[4] == 'T'.code.toByte() &&
                    header[5] == 'F'.code.toByte() &&
                    header[6] == 'L'.code.toByte() &&
                    header[7] == '3'.code.toByte()
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun sha256File(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        BufferedInputStream(FileInputStream(file)).use { bis ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val r = bis.read(buf)
                if (r <= 0) break
                digest.update(buf, 0, r)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
