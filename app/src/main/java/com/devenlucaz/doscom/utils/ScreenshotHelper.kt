package com.devenlucaz.doscom.utils

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.Looper
import android.util.Base64
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume

object ScreenshotHelper {

    private var mediaProjectionManager: MediaProjectionManager? = null
    private var mediaProjection: MediaProjection? = null
    private var projectionIntentData: Intent? = null
    private var projectionResultCode: Int = Activity.RESULT_CANCELED
    private var callbackRegistered = false

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            mediaProjection = null
            projectionIntentData = null
            projectionResultCode = Activity.RESULT_CANCELED
            callbackRegistered = false
        }
    }

    fun createScreenCaptureIntent(context: Context): Intent? {
        if (mediaProjectionManager == null) {
            mediaProjectionManager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        }
        return mediaProjectionManager?.createScreenCaptureIntent()
    }

    fun requestPermission(activity: Activity, requestCode: Int) {
        if (hasPermission()) return
        createScreenCaptureIntent(activity)?.let { intent ->
            @Suppress("DEPRECATION")
            activity.startActivityForResult(intent, requestCode)
        }
    }

    fun hasPermission(): Boolean {
        return (projectionIntentData != null && projectionResultCode == Activity.RESULT_OK) || mediaProjection != null
    }

    fun onPermissionResult(resultCode: Int, data: Intent?) {
        if (resultCode == Activity.RESULT_OK && data != null) {
            try { mediaProjection?.unregisterCallback(projectionCallback) } catch (_: Exception) {}
            try { mediaProjection?.stop() } catch (_: Exception) {}
            mediaProjection = null
            callbackRegistered = false
            projectionResultCode = resultCode
            projectionIntentData = data
        }
    }

    suspend fun captureScreen(context: Context): Bitmap? = kotlinx.coroutines.withTimeoutOrNull(5000L) {
        suspendCancellableCoroutine { continuation ->
            if (!hasPermission()) {
                continuation.resume(null)
                return@suspendCancellableCoroutine
            }

            if (mediaProjectionManager == null) {
                mediaProjectionManager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            }

            if (mediaProjection == null) {
                val data = projectionIntentData
                if (data != null && projectionResultCode == Activity.RESULT_OK) {
                    mediaProjection = try {
                        mediaProjectionManager?.getMediaProjection(projectionResultCode, data)
                    } catch (_: Exception) {
                        null
                    }
                    callbackRegistered = false
                }
            }

            val projection = mediaProjection ?: run {
                projectionIntentData = null
                projectionResultCode = Activity.RESULT_CANCELED
                continuation.resume(null)
                return@suspendCancellableCoroutine
            }

            val mainHandler = Handler(Looper.getMainLooper())
            if (!callbackRegistered) {
                try {
                    projection.registerCallback(projectionCallback, mainHandler)
                    callbackRegistered = true
                } catch (_: Exception) {
                }
            }

            val screenWidth = ScreenMetrics.getScreenWidth(context)
            val screenHeight = ScreenMetrics.getScreenHeight(context)
            val densityDpi = context.resources.displayMetrics.densityDpi

            val imageReader = ImageReader.newInstance(screenWidth, screenHeight, PixelFormat.RGBA_8888, 2)
            var virtualDisplay: VirtualDisplay? = null

            imageReader.setOnImageAvailableListener({ reader ->
                var finalBitmap: Bitmap? = null
                try {
                    val image = reader.acquireLatestImage()
                    if (image != null) {
                        val planes = image.planes
                        val buffer = planes[0].buffer
                        val pixelStride = planes[0].pixelStride
                        val rowStride = planes[0].rowStride
                        val rowPadding = rowStride - pixelStride * screenWidth

                        val tmpBitmap = Bitmap.createBitmap(screenWidth + rowPadding / pixelStride, screenHeight, Bitmap.Config.ARGB_8888)
                        tmpBitmap.copyPixelsFromBuffer(buffer)

                        val croppedBitmap = Bitmap.createBitmap(tmpBitmap, 0, 0, screenWidth, screenHeight)

                        finalBitmap = if (croppedBitmap.width > 800) {
                            val ratio = 800f / croppedBitmap.width
                            val height = (croppedBitmap.height * ratio).toInt()
                            Bitmap.createScaledBitmap(croppedBitmap, 800, height, true)
                        } else {
                            croppedBitmap
                        }

                        image.close()
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                } finally {
                    virtualDisplay?.release()
                    virtualDisplay = null
                    reader.setOnImageAvailableListener(null, null)
                    reader.close()

                    if (continuation.isActive) {
                        continuation.resume(finalBitmap)
                    }
                }
            }, mainHandler)

            try {
                virtualDisplay = projection.createVirtualDisplay(
                    "ScreenCapture",
                    screenWidth,
                    screenHeight,
                    densityDpi,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                    imageReader.surface,
                    null,
                    mainHandler
                )
            } catch (e: Exception) {
                e.printStackTrace()
                imageReader.setOnImageAvailableListener(null, null)
                imageReader.close()
                mediaProjection = null
                projectionIntentData = null
                projectionResultCode = Activity.RESULT_CANCELED
                callbackRegistered = false
                if (continuation.isActive) {
                    continuation.resume(null)
                }
                return@suspendCancellableCoroutine
            }

            continuation.invokeOnCancellation {
                virtualDisplay?.release()
                imageReader.setOnImageAvailableListener(null, null)
                imageReader.close()
            }
        }
    }

    fun bitmapToBase64(bitmap: Bitmap): String {
        val outputStream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 70, outputStream)
        val bytes = outputStream.toByteArray()
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }
}
