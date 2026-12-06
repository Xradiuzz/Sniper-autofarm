package com.xradiuzz.sniperautofarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.util.DisplayMetrics
import android.view.WindowManager
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.atomic.AtomicBoolean

/**
 * User-consented screen OCR. It taps only visible x2/x3 booster labels.
 * Text matching is exact enough to exclude x50 and other multipliers.
 */
class ScreenCaptureService : Service() {
    private var projection: MediaProjection? = null
    private var reader: ImageReader? = null
    private var display: VirtualDisplay? = null
    private var worker: HandlerThread? = null
    private var workerHandler: Handler? = null
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    private val processing = AtomicBoolean(false)
    private var lastTapAt = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        startCaptureForeground()
        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0)
        val data = if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(EXTRA_RESULT_DATA)
        }
        if (data == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projection = manager.getMediaProjection(resultCode, data)
        beginCapture()
        return START_STICKY
    }

    private fun startCaptureForeground() {
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Booster detection", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val notification = if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }.setContentTitle("Sniper AutoFarm")
            .setContentText("Looking for x2/x3 boosters only • x50 ignored")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIFICATION_ID, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun beginCapture() {
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        (getSystemService(WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealMetrics(metrics)
        val width = metrics.widthPixels
        val height = metrics.heightPixels
        val density = metrics.densityDpi

        worker = HandlerThread("booster-ocr").also { it.start() }
        workerHandler = Handler(worker!!.looper)
        reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        reader?.setOnImageAvailableListener({ source ->
            val image = source.acquireLatestImage() ?: return@setOnImageAvailableListener
            if (processing.compareAndSet(false, true)) {
                analyze(image)
            } else {
                image.close()
            }
        }, workerHandler)

        projection?.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                stopCapture()
            }
        }, workerHandler)

        display = projection?.createVirtualDisplay(
            "SniperBoosterScan",
            width,
            height,
            density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader?.surface,
            null,
            workerHandler
        )
    }

    private fun analyze(image: Image) {
        val bitmap = imageToBitmap(image)
        image.close()
        if (bitmap == null) {
            processing.set(false)
            return
        }
        recognizer.process(InputImage.fromBitmap(bitmap, 0))
            .addOnSuccessListener { result ->
                val now = System.currentTimeMillis()
                if (now - lastTapAt >= TAP_COOLDOWN_MS) {
                    val candidate = result.textBlocks.asSequence()
                        .flatMap { it.lines.asSequence() }
                        .mapNotNull { line ->
                            val normalized = line.text.lowercase().filter { it.isLetterOrDigit() }
                            // Accept common OCR punctuation/spacing variants, but never x50.
                            val isAllowed = normalized in setOf("x2", "2x", "x3", "3x")
                            val bounds = line.boundingBox
                            if (isAllowed && bounds != null) bounds else null
                        }
                        .firstOrNull()
                    if (candidate != null) {
                        val metrics = DisplayMetrics()
                        @Suppress("DEPRECATION")
                        (getSystemService(WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealMetrics(metrics)
                        val x = (candidate.centerX() * metrics.widthPixels.toFloat() / bitmap.width).toInt()
                        val y = (candidate.centerY() * metrics.heightPixels.toFloat() / bitmap.height).toInt()
                        if (AutomationAccessibilityService.tapScreenPoint(x, y)) {
                            lastTapAt = now
                        }
                    }
                }
            }
            .addOnCompleteListener {
                bitmap.recycle()
                processing.set(false)
            }
    }

    private fun imageToBitmap(image: Image): Bitmap? {
        return try {
            val plane = image.planes[0]
            val buffer = plane.buffer
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val pixels = IntArray(image.width * image.height)
            for (row in 0 until image.height) {
                for (col in 0 until image.width) {
                    val offset = row * rowStride + col * pixelStride
                    val red = buffer.get(offset).toInt() and 0xFF
                    val green = buffer.get(offset + 1).toInt() and 0xFF
                    val blue = buffer.get(offset + 2).toInt() and 0xFF
                    val alpha = buffer.get(offset + 3).toInt() and 0xFF
                    pixels[row * image.width + col] =
                        (alpha shl 24) or (red shl 16) or (green shl 8) or blue
                }
            }
            Bitmap.createBitmap(pixels, image.width, image.height, Bitmap.Config.ARGB_8888)
        } catch (_: Exception) {
            null
        }
    }

    private var stopping = false

    private fun stopCapture() {
        if (stopping) return
        stopping = true
        display?.release()
        display = null
        reader?.close()
        reader = null
        val activeProjection = projection
        projection = null
        activeProjection?.stop()
        worker?.quitSafely()
        worker = null
        workerHandler = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stopCapture()
        recognizer.close()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_RESULT_CODE = "projection_result_code"
        const val EXTRA_RESULT_DATA = "projection_result_data"
        private const val CHANNEL_ID = "booster_scan"
        private const val NOTIFICATION_ID = 9001
        private const val TAP_COOLDOWN_MS = 1800L
    }
}
