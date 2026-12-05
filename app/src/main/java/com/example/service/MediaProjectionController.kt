package com.example.service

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
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileOutputStream

/**
 * Coordinates genuine Android MediaProjection screen sharing,
 * VirtualDisplay + ImageReader frame acquisition, Android 14+ MediaProjection.Callback,
 * and automatic resource cleanup on user/system interruption.
 */
object MediaProjectionController {

    private const val TAG = "MediaProjectionCtrl"

    private val _hasPermission = MutableStateFlow(false)
    val hasPermission: StateFlow<Boolean> = _hasPermission.asStateFlow()

    private val _wasInterrupted = MutableStateFlow(false)
    val wasInterrupted: StateFlow<Boolean> = _wasInterrupted.asStateFlow()

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null

    // Continuously drained frame buffer (prevents the ImageReader queue from filling with stale frames)
    private var frameThread: HandlerThread? = null
    private var frameHandler: Handler? = null
    @Volatile private var latestFrame: Bitmap? = null
    @Volatile private var latestFrameTimeMs: Long = 0L
    @Volatile private var lastConvertMs: Long = 0L
    @Volatile private var wantFrameAfterMs: Long = 0L

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private var pendingResultCode: Int = Activity.RESULT_CANCELED
    private var pendingResultData: Intent? = null

    private var screenWidth = 1080
    private var screenHeight = 2400
    private var screenDensity = 320

    private val mainHandler = Handler(Looper.getMainLooper())

    fun storePermissionGrant(resultCode: Int, data: Intent?, width: Int, height: Int, densityDpi: Int) {
        if (resultCode == Activity.RESULT_OK && data != null) {
            pendingResultCode = resultCode
            pendingResultData = data
            screenWidth = width.coerceIn(480, 1440)
            screenHeight = height.coerceIn(800, 3200)
            screenDensity = densityDpi.coerceAtLeast(160)
            _wasInterrupted.value = false
            _hasPermission.value = true
        }
    }

    fun initializeProjection(context: Context): Boolean {
        val data = pendingResultData ?: return false
        if (mediaProjection != null) return true

        return try {
            val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val projection = mgr.getMediaProjection(pendingResultCode, data) ?: return false

            projection.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    Log.w(TAG, "MediaProjection stopped by user or system.")
                    releaseResources()
                    _hasPermission.value = false
                    _wasInterrupted.value = true
                }

                override fun onCapturedContentResize(width: Int, height: Int) {
                    if (width > 100 && height > 100) {
                        resizeCaptureSurface(width, height)
                    }
                }
            }, mainHandler)

            mediaProjection = projection
            setupVirtualDisplay(projection, screenWidth, screenHeight)
            _hasPermission.value = true
            _wasInterrupted.value = false
            _lastError.value = null
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize MediaProjection", e)
            _lastError.value = e.javaClass.simpleName + ": " + (e.message ?: "")
            releaseResources()
            _hasPermission.value = false
            false
        }
    }

    private fun setupVirtualDisplay(projection: MediaProjection, width: Int, height: Int) {
        if (frameThread == null) {
            frameThread = HandlerThread("HDFrameDrain").also { it.start() }
            frameHandler = Handler(frameThread!!.looper)
        }

        val oldReader = imageReader
        val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 3)
        imageReader = reader
        reader.setOnImageAvailableListener({ r ->
            val img = (try { r.acquireLatestImage() } catch (e: Exception) { null }) ?: return@setOnImageAvailableListener
            try {
                val now = SystemClock.elapsedRealtime()
                val forced = wantFrameAfterMs in 1L..now
                if (forced || now - lastConvertMs >= 400L || latestFrame == null) {
                    val bmp = imageToBitmap(img)
                    if (bmp != null) {
                        latestFrame = bmp
                        latestFrameTimeMs = now
                        lastConvertMs = now
                    }
                }
            } finally {
                runCatching { img.close() }
            }
        }, frameHandler)

        val existing = virtualDisplay
        if (existing == null) {
            // Android 14+: only ONE VirtualDisplay may ever be created per MediaProjection.
            virtualDisplay = projection.createVirtualDisplay(
                "HDTradingProCapture",
                width,
                height,
                screenDensity,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                mainHandler
            )
        } else {
            // Re-use the same display: swap surface and resize (no second createVirtualDisplay).
            runCatching { existing.resize(width, height, screenDensity) }
            runCatching { existing.surface = reader.surface }
        }
        oldReader?.let {
            runCatching { it.setOnImageAvailableListener(null, null) }
            runCatching { it.close() }
        }
    }

    private fun resizeCaptureSurface(newWidth: Int, newHeight: Int) {
        val projection = mediaProjection ?: return
        screenWidth = newWidth.coerceIn(320, 1440)
        screenHeight = newHeight.coerceIn(480, 3200)
        runCatching { setupVirtualDisplay(projection, screenWidth, screenHeight) }
            .onFailure { Log.e(TAG, "resize failed", it) }
    }

    /**
     * Returns a frame captured AFTER [notBeforeMs] (SystemClock.elapsedRealtime base) when possible.
     * Falls back to the newest available frame if the screen did not change within the timeout.
     */
    suspend fun captureFrameBitmap(notBeforeMs: Long = 0L): Bitmap? = withContext(Dispatchers.Default) {
        if (imageReader == null) return@withContext null
        wantFrameAfterMs = if (notBeforeMs > 0L) notBeforeMs else SystemClock.elapsedRealtime()
        val deadline = SystemClock.elapsedRealtime() + 2200L
        while (SystemClock.elapsedRealtime() < deadline) {
            val f = latestFrame
            if (f != null && latestFrameTimeMs >= wantFrameAfterMs) {
                wantFrameAfterMs = 0L
                return@withContext f.copy(Bitmap.Config.ARGB_8888, false)
            }
            kotlinx.coroutines.delay(50L)
        }
        wantFrameAfterMs = 0L
        latestFrame?.copy(Bitmap.Config.ARGB_8888, false)
    }

    private fun imageToBitmap(image: android.media.Image): Bitmap? {
        return try {
            val planes = image.planes
            val buffer = planes[0].buffer
            val pixelStride = planes[0].pixelStride
            val rowStride = planes[0].rowStride
            val rowPadding = rowStride - pixelStride * image.width
            val bitmap = Bitmap.createBitmap(
                image.width + rowPadding / pixelStride,
                image.height,
                Bitmap.Config.ARGB_8888
            )
            bitmap.copyPixelsFromBuffer(buffer)
            Bitmap.createBitmap(bitmap, 0, 0, image.width, image.height)
        } catch (e: Exception) {
            Log.e(TAG, "Failed converting captured image to Bitmap", e)
            null
        }
    }

    suspend fun saveScreenshotThumbnail(context: Context, bitmap: Bitmap, id: String): String? =
        withContext(Dispatchers.IO) {
            try {
                val dir = File(context.filesDir, "chart_captures")
                if (!dir.exists()) dir.mkdirs()
                val file = File(dir, "capture_$id.jpg")
                val scaled = Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width * 0.4f).toInt().coerceAtLeast(240),
                    (bitmap.height * 0.4f).toInt().coerceAtLeast(400),
                    true
                )
                FileOutputStream(file).use { out ->
                    scaled.compress(Bitmap.CompressFormat.JPEG, 78, out)
                }
                file.absolutePath
            } catch (e: Exception) {
                Log.e(TAG, "Failed saving capture thumbnail", e)
                null
            }
        }

    @Volatile private var releasing = false

    fun releaseResources() {
        if (releasing) return
        releasing = true
        try {
            val proj = mediaProjection
            mediaProjection = null
            runCatching { virtualDisplay?.release() }
            runCatching { imageReader?.setOnImageAvailableListener(null, null) }
            runCatching { imageReader?.close() }
            runCatching { frameThread?.quitSafely() }
            frameThread = null
            frameHandler = null
            latestFrame = null
            virtualDisplay = null
            imageReader = null
            pendingResultData = null
            pendingResultCode = Activity.RESULT_CANCELED
            _hasPermission.value = false
            runCatching { proj?.stop() }
        } finally {
            releasing = false
        }
    }
}
