package com.example.data.faceverification

import android.graphics.Bitmap
import android.graphics.Color
import java.io.ByteArrayOutputStream
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Fast, zero-dependency on-device image quality & anti-glare analyzer for real-time
 * CameraX face liveness frames (runs in <15ms on a downscaled preview frame).
 *
 * Checks:
 *  - Luminance / lighting (rejects too_dark & severe overexposure)
 *  - Specular glare ratio (detects bright phone/monitor screen reflections)
 *  - Edge sharpness via center-region Laplacian variance (rejects motion blur / low_quality)
 *  - Compressed JPEG encoding at max 640px, quality 85 (target <= 200KB for weak networks)
 */
object FaceFrameQualityAnalyzer {

    data class FrameQualityReport(
        val brightness: Double,      // 0.0 (pitch black) .. 1.0 (pure white)
        val sharpness: Double,       // 0.0 (blurry) .. 1.0 (crisp)
        val glareRatio: Double,      // 0.0 .. 1.0 fraction of clipped highlights in center face zone
        val qualityScore: Double,    // combined 0.0 .. 1.0
        val outcomeCode: String,     // "ok", "too_dark", "low_quality", "glare"
        val guidance: String,
        val isAcceptable: Boolean
    )

    fun analyzeBitmap(bitmap: Bitmap, minQuality: Double = 0.45): FrameQualityReport {
        val sampleW = 96
        val sampleH = 96
        val scaled = if (bitmap.width == sampleW && bitmap.height == sampleH) {
            bitmap
        } else {
            Bitmap.createScaledBitmap(bitmap, sampleW, sampleH, true)
        }
        val pixels = IntArray(sampleW * sampleH)
        scaled.getPixels(pixels, 0, sampleW, 0, 0, sampleW, sampleH)
        if (scaled !== bitmap) {
            scaled.recycle()
        }

        // Analyze central face oval region (20%..80% X, 15%..85% Y)
        val xStart = (sampleW * 0.20).toInt()
        val xEnd = (sampleW * 0.80).toInt()
        val yStart = (sampleH * 0.15).toInt()
        val yEnd = (sampleH * 0.85).toInt()

        val luma = FloatArray(sampleW * sampleH)
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = Color.red(c)
            val g = Color.green(c)
            val b = Color.blue(c)
            luma[i] = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
        }

        var sumLuma = 0.0
        var glarePixels = 0
        var count = 0
        var lapSum = 0.0
        var lapSqSum = 0.0
        var lapCount = 0

        for (y in yStart until yEnd) {
            val rowOff = y * sampleW
            for (x in xStart until xEnd) {
                val v = luma[rowOff + x].toDouble()
                sumLuma += v
                if (v >= 0.96) glarePixels++
                count++

                if (x in (xStart + 1) until (xEnd - 1) && y in (yStart + 1) until (yEnd - 1)) {
                    val center = luma[rowOff + x]
                    val lap = abs(
                        4f * center -
                            luma[rowOff + x - 1] -
                            luma[rowOff + x + 1] -
                            luma[rowOff - sampleW + x] -
                            luma[rowOff + sampleW + x]
                    ).toDouble()
                    lapSum += lap
                    lapSqSum += lap * lap
                    lapCount++
                }
            }
        }

        val brightness = if (count > 0) (sumLuma / count).coerceIn(0.0, 1.0) else 0.0
        val glareRatio = if (count > 0) (glarePixels.toDouble() / count.toDouble()).coerceIn(0.0, 1.0) else 0.0
        val lapMean = if (lapCount > 0) lapSum / lapCount else 0.0
        val lapVar = if (lapCount > 0) ((lapSqSum / lapCount) - lapMean * lapMean).coerceAtLeast(0.0) else 0.0
        val sharpness = (sqrt(lapVar) * 6.5).coerceIn(0.0, 1.0)

        val brightnessScore = when {
            brightness < 0.18 -> (brightness / 0.18) * 0.4
            brightness > 0.90 -> ((1.0 - brightness) / 0.10).coerceAtLeast(0.0) * 0.5
            else -> 1.0 - abs(brightness - 0.52) * 0.65
        }.coerceIn(0.0, 1.0)

        val glarePenalty = if (glareRatio > 0.18) ((glareRatio - 0.18) * 2.5).coerceIn(0.0, 0.6) else 0.0
        val qualityScore = (brightnessScore * 0.5 + sharpness * 0.5 - glarePenalty).coerceIn(0.0, 1.0)

        return when {
            brightness < 0.16 -> FrameQualityReport(
                brightness = brightness,
                sharpness = sharpness,
                glareRatio = glareRatio,
                qualityScore = qualityScore,
                outcomeCode = "too_dark",
                guidance = "Too dark — move to brighter lighting",
                isAcceptable = false
            )
            glareRatio > 0.24 -> FrameQualityReport(
                brightness = brightness,
                sharpness = sharpness,
                glareRatio = glareRatio,
                qualityScore = qualityScore,
                outcomeCode = "glare",
                guidance = "Strong glare detected — tilt away from bright light",
                isAcceptable = false
            )
            sharpness < 0.14 -> FrameQualityReport(
                brightness = brightness,
                sharpness = sharpness,
                glareRatio = glareRatio,
                qualityScore = qualityScore,
                outcomeCode = "low_quality",
                guidance = "Hold still — camera image is blurry",
                isAcceptable = false
            )
            qualityScore < minQuality.coerceIn(0.20, 0.85) -> FrameQualityReport(
                brightness = brightness,
                sharpness = sharpness,
                glareRatio = glareRatio,
                qualityScore = qualityScore,
                outcomeCode = "low_quality",
                guidance = "Improve lighting & center your face clearly",
                isAcceptable = false
            )
            else -> FrameQualityReport(
                brightness = brightness,
                sharpness = sharpness,
                glareRatio = glareRatio,
                qualityScore = qualityScore,
                outcomeCode = "ok",
                guidance = "Lighting & focus good — hold steady",
                isAcceptable = true
            )
        }
    }

    /**
     * Ultra-fast (<3ms) zero-Bitmap-allocation quality check directly on a CameraX
     * `YUV_420_888` Y-plane luminance buffer for real-time live HUD feedback.
     */
    fun analyzeYPlane(
        yBuffer: java.nio.ByteBuffer,
        rowStride: Int,
        pixelStride: Int,
        width: Int,
        height: Int,
        minQuality: Double = 0.45
    ): FrameQualityReport {
        if (width < 16 || height < 16 || rowStride <= 0 || pixelStride <= 0) {
            return FrameQualityReport(0.5, 0.5, 0.0, 0.5, "ok", "Center your face in the oval", true)
        }
        val sampleW = 64
        val sampleH = 64
        val luma = FloatArray(sampleW * sampleH)
        val limit = yBuffer.limit()

        for (sy in 0 until sampleH) {
            val srcY = ((sy.toLong() * height) / sampleH).toInt().coerceIn(0, height - 1)
            val rowOff = srcY * rowStride
            val dstRow = sy * sampleW
            for (sx in 0 until sampleW) {
                val srcX = ((sx.toLong() * width) / sampleW).toInt().coerceIn(0, width - 1)
                val idx = rowOff + srcX * pixelStride
                val yByte = if (idx in 0 until limit) (yBuffer.get(idx).toInt() and 0xFF) else 128
                luma[dstRow + sx] = yByte / 255f
            }
        }

        val xStart = (sampleW * 0.20).toInt()
        val xEnd = (sampleW * 0.80).toInt()
        val yStart = (sampleH * 0.15).toInt()
        val yEnd = (sampleH * 0.85).toInt()

        var sumLuma = 0.0
        var glarePixels = 0
        var count = 0
        var lapSum = 0.0
        var lapSqSum = 0.0
        var lapCount = 0

        for (y in yStart until yEnd) {
            val rowOff = y * sampleW
            for (x in xStart until xEnd) {
                val v = luma[rowOff + x].toDouble()
                sumLuma += v
                if (v >= 0.96) glarePixels++
                count++
                if (x in (xStart + 1) until (xEnd - 1) && y in (yStart + 1) until (yEnd - 1)) {
                    val center = luma[rowOff + x]
                    val lap = abs(
                        4f * center -
                            luma[rowOff + x - 1] -
                            luma[rowOff + x + 1] -
                            luma[rowOff - sampleW + x] -
                            luma[rowOff + sampleW + x]
                    ).toDouble()
                    lapSum += lap
                    lapSqSum += lap * lap
                    lapCount++
                }
            }
        }

        val brightness = if (count > 0) (sumLuma / count).coerceIn(0.0, 1.0) else 0.0
        val glareRatio = if (count > 0) (glarePixels.toDouble() / count.toDouble()).coerceIn(0.0, 1.0) else 0.0
        val lapMean = if (lapCount > 0) lapSum / lapCount else 0.0
        val lapVar = if (lapCount > 0) ((lapSqSum / lapCount) - lapMean * lapMean).coerceAtLeast(0.0) else 0.0
        val sharpness = (sqrt(lapVar) * 6.5).coerceIn(0.0, 1.0)

        val brightnessScore = when {
            brightness < 0.18 -> (brightness / 0.18) * 0.4
            brightness > 0.90 -> ((1.0 - brightness) / 0.10).coerceAtLeast(0.0) * 0.5
            else -> 1.0 - abs(brightness - 0.52) * 0.65
        }.coerceIn(0.0, 1.0)

        val glarePenalty = if (glareRatio > 0.18) ((glareRatio - 0.18) * 2.5).coerceIn(0.0, 0.6) else 0.0
        val qualityScore = (brightnessScore * 0.5 + sharpness * 0.5 - glarePenalty).coerceIn(0.0, 1.0)

        return when {
            brightness < 0.16 -> FrameQualityReport(
                brightness, sharpness, glareRatio, qualityScore,
                "too_dark", "Too dark — move to brighter lighting", false
            )
            glareRatio > 0.24 -> FrameQualityReport(
                brightness, sharpness, glareRatio, qualityScore,
                "glare", "Strong glare — tilt away from bright light", false
            )
            sharpness < 0.14 -> FrameQualityReport(
                brightness, sharpness, glareRatio, qualityScore,
                "low_quality", "Hold still — camera image is blurry", false
            )
            qualityScore < minQuality.coerceIn(0.20, 0.85) -> FrameQualityReport(
                brightness, sharpness, glareRatio, qualityScore,
                "low_quality", "Improve lighting & center your face", false
            )
            else -> FrameQualityReport(
                brightness, sharpness, glareRatio, qualityScore,
                "ok", "Lighting & focus good — hold steady", true
            )
        }
    }

    /**
     * Compresses a live verification frame to max 640px JPEG (q85, stepping down if > 200KB)
     * so uploads stay fast and reliable even on weak mobile networks.
     */
    fun encodeCompactVerificationJpeg(source: Bitmap, maxEdgePx: Int = 640, maxBytes: Int = 200_000): ByteArray {
        val w = source.width.coerceAtLeast(1)
        val h = source.height.coerceAtLeast(1)
        val longest = maxOf(w, h)
        val scaled = if (longest > maxEdgePx) {
            val ratio = maxEdgePx.toFloat() / longest.toFloat()
            Bitmap.createScaledBitmap(
                source,
                (w * ratio).toInt().coerceAtLeast(1),
                (h * ratio).toInt().coerceAtLeast(1),
                true
            )
        } else {
            source
        }

        val baos = ByteArrayOutputStream()
        var quality = 85
        var bytes: ByteArray
        while (true) {
            baos.reset()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos)
            bytes = baos.toByteArray()
            if (bytes.size <= maxBytes || quality <= 55) break
            quality = min(quality - 10, 75)
        }
        if (scaled !== source) {
            scaled.recycle()
        }
        return bytes
    }
}
