package com.devenlucaz.doscom.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Pure-math procedural chirp synthesizer (`0 KB` `.mp3` bloat).
 * Auto-mutes when the phone ringer is silent/vibrate, Quiet Mode is active,
 * or the user disabled chirps in Settings.
 */
object SoundChirpEngine {

    enum class Chirp {
        HAPPY,
        CURIOUS,
        HEADPAT,
        BONK,
        BOUNCE,
        PEEK,
        SLEEP
    }

    const val SAMPLE_RATE = 22050
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile var chirpsEnabled: Boolean = false
    @Volatile var isSilentContext: Boolean = false
    @Volatile private var lastPlayedMs: Long = 0L

    /**
     * Generates normalized PCM 16-bit samples for one tiny chirp. Pure JVM math — unit-testable.
     */
    fun synthesizeSamples(chirp: Chirp): ShortArray {
        return when (chirp) {
            Chirp.HAPPY -> renderGlide(startHz = 520.0, endHz = 880.0, durationMs = 110, volume = 0.22)
            Chirp.CURIOUS -> renderGlide(startHz = 440.0, endHz = 740.0, durationMs = 130, volume = 0.20)
            Chirp.HEADPAT -> {
                val a = renderGlide(startHz = 620.0, endHz = 790.0, durationMs = 75, volume = 0.20)
                val b = renderGlide(startHz = 790.0, endHz = 990.0, durationMs = 95, volume = 0.20)
                a + b
            }
            Chirp.BONK -> renderGlide(startHz = 210.0, endHz = 95.0, durationMs = 90, volume = 0.28)
            Chirp.BOUNCE -> renderGlide(startHz = 260.0, endHz = 420.0, durationMs = 75, volume = 0.18)
            Chirp.PEEK -> renderGlide(startHz = 680.0, endHz = 1040.0, durationMs = 80, volume = 0.16)
            Chirp.SLEEP -> renderGlide(startHz = 390.0, endHz = 240.0, durationMs = 180, volume = 0.14)
        }
    }

    private fun renderGlide(startHz: Double, endHz: Double, durationMs: Int, volume: Double): ShortArray {
        val count = ((SAMPLE_RATE * durationMs) / 1000.0).toInt().coerceAtLeast(1)
        val out = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val t = i.toDouble() / count
            val freq = startHz + (endHz - startHz) * t
            phase += (2.0 * PI * freq) / SAMPLE_RATE
            // Smooth attack + exponential tail decay prevents clicks/pops
            val attack = (i / (SAMPLE_RATE * 0.008)).coerceAtMost(1.0)
            val decay = exp(-3.2 * t)
            val env = attack * decay
            val sample = (sin(phase) * env * volume * Short.MAX_VALUE).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            out[i] = sample.toShort()
        }
        return out
    }

    fun play(context: Context, chirp: Chirp) {
        if (!chirpsEnabled || isSilentContext) return
        val audioMgr = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (audioMgr != null && audioMgr.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        val now = SystemClock.uptimeMillis()
        if (now - lastPlayedMs < 85L) return
        lastPlayedMs = now

        scope.launch {
            var track: AudioTrack? = null
            try {
                val samples = synthesizeSamples(chirp)
                val rawBytes = samples.size * 2
                val minBuf = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(rawBytes)
                val paddedSamples = if (minBuf > rawBytes) {
                    samples.copyOf((minBuf + 1) / 2)
                } else {
                    samples
                }
                val bufferBytes = paddedSamples.size * 2
                track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .setBufferSizeInBytes(bufferBytes)
                    .build()
                track.write(paddedSamples, 0, paddedSamples.size)
                track.play()
                val sleepMs = (samples.size * 1000L / SAMPLE_RATE) + 45L
                delay(sleepMs)
            } catch (_: Exception) {
            } finally {
                runCatching { track?.stop() }
                runCatching { track?.release() }
            }
        }
    }
}
