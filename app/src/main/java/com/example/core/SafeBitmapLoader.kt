package com.example.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.camera.core.ImageProxy
import kotlin.math.roundToInt

/**
 * Memory-safe, hardware-bitmap-safe image decoder for LALA LIVE.
 *
 * Eliminates the three most common mobile crash causes:
 * 1. `IllegalStateException: Software rendering doesn't support hardware bitmaps`
 *    when compressing or passing API 28+ `ImageDecoder` bitmaps to Gemini / JPEG upload.
 * 2. `OutOfMemoryError` when decoding 12MP–200MP gallery photos, announcement posters,
 *    or raw CameraX frames without downsampling.
 * 3. Main-thread freezes / ANRs caused by decoding or rotating full-resolution bitmaps on UI thread.
 */
object SafeBitmapLoader {
    private const val TAG = "SafeBitmapLoader"

    /**
     * Computes a power-of-two `inSampleSize` so neither decoded dimension excessively exceeds [maxEdgePx].
     */
    fun computeInSampleSize(srcWidth: Int, srcHeight: Int, maxEdgePx: Int): Int {
        if (srcWidth <= 0 || srcHeight <= 0 || maxEdgePx <= 0) return 1
        var sample = 1
        val maxDim = maxOf(srcWidth, srcHeight)
        while ((maxDim / (sample * 2)) >= maxEdgePx) {
            sample *= 2
        }
        return sample.coerceAtLeast(1)
    }

    /**
     * Computes aspect-ratio-preserving target dimensions capped at [maxEdgePx] on the longest edge.
     */
    fun computeTargetDimensions(srcWidth: Int, srcHeight: Int, maxEdgePx: Int): Pair<Int, Int> {
        if (srcWidth <= 0 || srcHeight <= 0 || maxEdgePx <= 0) {
            return srcWidth.coerceAtLeast(1) to srcHeight.coerceAtLeast(1)
        }
        val maxDim = maxOf(srcWidth, srcHeight)
        if (maxDim <= maxEdgePx) return srcWidth to srcHeight
        val ratio = maxEdgePx.toFloat() / maxDim.toFloat()
        val targetW = (srcWidth * ratio).roundToInt().coerceAtLeast(1)
        val targetH = (srcHeight * ratio).roundToInt().coerceAtLeast(1)
        return targetW to targetH
    }

    /**
     * Ensures a bitmap uses a software-backed config (never `Bitmap.Config.HARDWARE`) so
     * `compress()`, pixel reads, and AI SDK encoding never throw `IllegalStateException`.
     */
    fun ensureSoftwareBitmap(bitmap: Bitmap): Bitmap {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && bitmap.config == Bitmap.Config.HARDWARE) {
            return try {
                bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: bitmap
            } catch (oom: OutOfMemoryError) {
                Log.e(TAG, "OOM copying hardware bitmap to software", oom)
                bitmap
            }
        }
        return bitmap
    }

    /**
     * Decodes a Photo Picker / content [uri] into a bounded, software-allocated [Bitmap].
     * Safe to call on `Dispatchers.IO`; catches `OutOfMemoryError` and retries at half size.
     */
    fun decodeSoftwareBitmapFromUri(
        context: Context,
        uri: Uri,
        maxEdgePx: Int = 960
    ): Bitmap? {
        // Attempt 1: Android 9+ ImageDecoder with explicit ALLOCATOR_SOFTWARE + bounded target size
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.isMutableRequired = false
                    val (tw, th) = computeTargetDimensions(info.size.width, info.size.height, maxEdgePx)
                    decoder.setTargetSize(tw, th)
                }
            } catch (oom: OutOfMemoryError) {
                Log.w(TAG, "OOM in ImageDecoder at ${maxEdgePx}px, retrying at half size", oom)
                return runCatching {
                    val halfEdge = (maxEdgePx / 2).coerceAtLeast(320)
                    val source = ImageDecoder.createSource(context.contentResolver, uri)
                    ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        decoder.isMutableRequired = false
                        val (tw, th) = computeTargetDimensions(info.size.width, info.size.height, halfEdge)
                        decoder.setTargetSize(tw, th)
                    }
                }.getOrNull()
            } catch (e: Exception) {
                Log.w(TAG, "ImageDecoder failed, falling back to BitmapFactory: ${e.message}")
            }
        }

        // Attempt 2: Two-pass BitmapFactory with inJustDecodeBounds + inSampleSize + OOM retry
        return decodeStreamTwoPass(context, uri, maxEdgePx, Bitmap.Config.ARGB_8888)
            ?: decodeStreamTwoPass(context, uri, (maxEdgePx / 2).coerceAtLeast(320), Bitmap.Config.RGB_565)
    }

    private fun decodeStreamTwoPass(
        context: Context,
        uri: Uri,
        maxEdgePx: Int,
        config: Bitmap.Config
    ): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            val opts = BitmapFactory.Options().apply {
                inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxEdgePx)
                inPreferredConfig = config
            }
            val sampled = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            } ?: return null

            scaleDownAndRecycleOriginal(sampled, maxEdgePx)
        } catch (oom: OutOfMemoryError) {
            Log.e(TAG, "OOM during stream bitmap decode ($maxEdgePx, $config)", oom)
            null
        } catch (e: Exception) {
            Log.w(TAG, "Stream bitmap decode error: ${e.message}")
            null
        }
    }

    /**
     * Decodes a raw image [bytes] buffer safely using `inJustDecodeBounds` + `inSampleSize`.
     */
    fun decodeSoftwareBitmapFromBytes(
        bytes: ByteArray,
        maxEdgePx: Int = 960
    ): Bitmap? {
        if (bytes.isEmpty()) return null
        return decodeBytesWithConfig(bytes, maxEdgePx, Bitmap.Config.ARGB_8888)
            ?: decodeBytesWithConfig(bytes, (maxEdgePx / 2).coerceAtLeast(320), Bitmap.Config.RGB_565)
    }

    private fun decodeBytesWithConfig(
        bytes: ByteArray,
        maxEdgePx: Int,
        config: Bitmap.Config
    ): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            val opts = BitmapFactory.Options().apply {
                inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxEdgePx)
                inPreferredConfig = config
            }
            val sampled = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
            scaleDownAndRecycleOriginal(sampled, maxEdgePx)
        } catch (oom: OutOfMemoryError) {
            Log.e(TAG, "OOM decoding byte array bitmap ($maxEdgePx, $config)", oom)
            null
        } catch (e: Exception) {
            Log.w(TAG, "Byte array bitmap decode error: ${e.message}")
            null
        }
    }

    /**
     * Converts a CameraX [ImageProxy] into a bounded, upright software [Bitmap] off the main thread.
     *
     * Key memory optimizations:
     * - For JPEG ImageProxy planes (the default for `ImageCapture`), reads the compressed JPEG bytes
     *   and downsamples BEFORE decoding via `inSampleSize`, avoiding 48MP–192MB full-frame allocations.
     * - Downscales BEFORE rotating and immediately recycles intermediate bitmaps.
     */
    fun imageProxyToSafeDownscaledBitmap(
        image: ImageProxy,
        maxEdgePx: Int = 960
    ): Bitmap? {
        return try {
            val rotation = image.imageInfo.rotationDegrees
            val baseBitmap: Bitmap? = if (image.planes.size == 1) {
                // Compressed JPEG buffer from ImageCapture -> decode downsampled directly
                val buffer = image.planes[0].buffer
                val bytes = ByteArray(buffer.remaining())
                buffer.get(bytes)
                decodeSoftwareBitmapFromBytes(bytes, maxEdgePx)
            } else {
                // YUV / RGBA fallback -> convert and immediately downscale
                val raw = image.toBitmap()
                scaleDownAndRecycleOriginal(raw, maxEdgePx)
            }

            if (baseBitmap == null) return null
            if (rotation == 0) return baseBitmap

            val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
            val rotated = Bitmap.createBitmap(
                baseBitmap,
                0,
                0,
                baseBitmap.width,
                baseBitmap.height,
                matrix,
                true
            )
            if (rotated !== baseBitmap) {
                baseBitmap.recycle()
            }
            rotated
        } catch (oom: OutOfMemoryError) {
            Log.e(TAG, "OOM processing CameraX ImageProxy", oom)
            null
        } catch (e: Exception) {
            Log.e(TAG, "CameraX ImageProxy decode failed: ${e.message}", e)
            null
        }
    }

    private fun scaleDownAndRecycleOriginal(source: Bitmap, maxEdgePx: Int): Bitmap {
        val (tw, th) = computeTargetDimensions(source.width, source.height, maxEdgePx)
        if (tw == source.width && th == source.height) return source
        return try {
            val scaled = Bitmap.createScaledBitmap(source, tw, th, true)
            if (scaled !== source) {
                source.recycle()
            }
            scaled
        } catch (oom: OutOfMemoryError) {
            Log.w(TAG, "OOM scaling bitmap, keeping sampled size", oom)
            source
        }
    }
}
