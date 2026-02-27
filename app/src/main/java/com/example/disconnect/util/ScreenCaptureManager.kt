package com.example.disconnect.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection

/**
 * Placeholder for MediaProjection-based screen capture.
 *
 * ## Real implementation requires:
 * 1. Parent Activity calls [android.media.projection.MediaProjectionManager.createScreenCaptureIntent]
 *    and starts the system permission dialog.
 * 2. On RESULT_OK the Activity passes the [MediaProjection] instance here via [setProjection].
 * 3. [capture] then uses a [VirtualDisplay] + [ImageReader] to grab frames.
 *
 * For this prototype [capture] returns a deterministic synthetic bitmap so the
 * OCR pipeline can be tested end-to-end without granting screen-record permission.
 */
class ScreenCaptureManager {

    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null

    // ── Projection lifecycle ──────────────────────────────────────────────────

    /**
     * Called by the Activity after the user approves screen capture.
     * Stores the [MediaProjection] for later use by [capture].
     */
    fun setProjection(p: MediaProjection) {
        release()
        projection = p
    }

    val hasProjection: Boolean get() = projection != null

    // ── Frame capture ─────────────────────────────────────────────────────────

    /**
     * Returns a [Bitmap] representing the current screen.
     *
     * - If a real [MediaProjection] is available: TODO — wire up VirtualDisplay.
     * - Otherwise: returns a synthetic bitmap with social-media-like text so the
     *   OCR keyword detector has something to find during development.
     */
    suspend fun capture(): Bitmap {
        if (projection != null) {
            // ── Real capture (future implementation) ──────────────────────────
            // val metrics = Resources.getSystem().displayMetrics
            // imageReader = ImageReader.newInstance(metrics.widthPixels, metrics.heightPixels,
            //     PixelFormat.RGBA_8888, 2)
            // virtualDisplay = projection!!.createVirtualDisplay(
            //     "DisConnect", metrics.widthPixels, metrics.heightPixels, metrics.densityDpi,
            //     DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            //     imageReader!!.surface, null, null)
            // val image = imageReader!!.acquireLatestImage() ?: return syntheticBitmap()
            // val planes = image.planes
            // val buffer = planes[0].buffer
            // val pixelStride = planes[0].pixelStride
            // val rowStride   = planes[0].rowStride
            // ...convert to Bitmap, image.close()
        }
        return syntheticBitmap()
    }

    // ── Release ───────────────────────────────────────────────────────────────

    fun release() {
        virtualDisplay?.release()
        imageReader?.close()
        projection?.stop()
        projection = null
        virtualDisplay = null
        imageReader = null
    }

    // ── Synthetic bitmap (prototype only) ─────────────────────────────────────

    /**
     * Renders a 540×960 white canvas with text for the OCR keyword detector.
     *
     * Returns educational content every 3rd 30-second poll cycle (~90 s interval)
     * to demonstrate that the OCR layer can override the package classification.
     * All other cycles return typical brainrot keywords (70 % of the time overall).
     */
    private fun syntheticBitmap(): Bitmap {
        val bmp    = Bitmap.createBitmap(540, 960, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)

        val paint = Paint().apply {
            color    = Color.BLACK
            textSize = 48f
            isAntiAlias = true
        }

        // true once every 3rd 30-second tick → educational; otherwise brainrot
        val useEducational = (System.currentTimeMillis() / 30_000) % 3 == 0L

        val lines = if (useEducational) listOf(
            "How photosynthesis works",
            "Khan Academy · Science",
            "Learn · Tutorial",
            "Chapter 3 explained",
        ) else listOf(
            "Reels",
            "For You",
            "Trending Now",
            "TikTok · 2.4M views",
            "Shorts",
            "FYP",
        )

        lines.forEachIndexed { i, line ->
            canvas.drawText(line, 60f, 120f + i * 100f, paint)
        }
        return bmp
    }
}
