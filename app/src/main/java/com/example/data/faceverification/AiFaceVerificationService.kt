package com.example.data.faceverification

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

/**
 * Real AI-Based Facial Recognition, Anti-Spoofing & Liveness Verification Service
 * powered by Firebase AI Logic (`Firebase.ai`):
 *  - Primary model: `gemini-4-hydrogen` (`ThinkingLevel.LOW`, `maxOutputTokens = 4096`)
 *  - Automatic failover: `gemini-3.5-flash-lite` (`ThinkingLevel.MINIMAL`, `maxOutputTokens = 4096`)
 *  - Streaming structured JSON (`generateContentStream`) with split coroutine timeouts.
 *
 * Supports Camera-Only active liveness verification (Neutral Frame + Blink/Head-Turn Challenge Frame,
 * zero gallery dependency) as well as optional 3-image profile comparison.
 */
class AiFaceVerificationService {

    private val verificationSchema = Schema.obj(
        mapOf(
            "faceCount" to Schema.integer("Exact number of human faces visible in the live frames (0 = no face, 1 = single face, 2+ = multiple faces)."),
            "isRealLivePerson" to Schema.boolean("True ONLY if Frame 1 and Frame 2 clearly depict a real, physically present human being directly in front of the camera — NOT a printed photo, phone/monitor screen replay, deepfake, cartoon, mask, or obscured face."),
            "spoofRiskDetected" to Schema.boolean("True if there are any signs of spoofing: screen moire/glare/bezel, printed photo edges, static identical frames, unnatural skin/AI artifacts, sunglasses/mask hiding features, or multiple faces."),
            "spoofReason" to Schema.string("Short actionable explanation if spoofRiskDetected is true or isRealLivePerson is false, otherwise empty string."),
            "livenessChallengePassed" to Schema.boolean("True ONLY if Frame 2 visibly performs the requested live movement (blink or slight head turn/smile) compared to Frame 1 with natural 3D lighting and perspective change."),
            "livenessConfidence" to Schema.double("Confidence between 0.0 and 1.0 that the live scan shows genuine real-time human liveness."),
            "samePersonMatch" to Schema.boolean("True if all provided frames clearly depict the exact same human individual."),
            "faceMatchConfidence" to Schema.double("Facial identity similarity confidence between 0.0 and 1.0 across the frames."),
            "qualityScore" to Schema.double("Overall lighting, sharpness, and framing quality score between 0.0 and 1.0."),
            "outcomeCode" to Schema.string("One of: ok, spoof, no_face, multi_face, low_quality, too_dark."),
            "faceGeometryVector" to Schema.array(
                items = Schema.double("Normalized facial proportion ratio strictly in [0.0, 1.0]."),
                description = "Exactly 16 normalized facial proportion ratios in [0.0, 1.0] measuring stable bone-structure landmarks: [0] inter-ocular distance / face width, [1] left eye width / face width, [2] right eye width / face width, [3] eye-line to nose-tip / face height, [4] nose width / face width, [5] nose-tip to mouth-center / face height, [6] mouth width / face width, [7] mouth-center to chin / face height, [8] forehead-to-brow / face height, [9] brow-to-eye / face height, [10] cheekbone width / face height, [11] jaw width / cheekbone width, [12] chin width / jaw width, [13] eye-to-mouth / face height, [14] nose-bridge length / face height, [15] upper-to-lower face ratio."
            ),
            "summary" to Schema.string("Concise 1-sentence verification summary suitable for audit logs.")
        )
    )

    private val primaryModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = PRIMARY_MODEL_NAME,
            generationConfig = generationConfig {
                temperature = 0.1f
                maxOutputTokens = 4096
                responseMimeType = "application/json"
                responseSchema = verificationSchema
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            }
        )
    }

    private val fallbackModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = FALLBACK_MODEL_NAME,
            generationConfig = generationConfig {
                temperature = 0.1f
                maxOutputTokens = 4096
                responseMimeType = "application/json"
                responseSchema = verificationSchema
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            }
        )
    }

    /**
     * Runs multimodal facial recognition, anti-spoofing, and active liveness verification using Gemini
     * with automatic primary -> fallback failover.
     *
     * When `profilePhoto == null`, runs in Camera-Only Liveness Mode (2 live camera frames only).
     */
    suspend fun analyzeIdentityAndLiveness(
        profilePhoto: Bitmap?,
        liveNeutralFrame: Bitmap,
        liveChallengeFrame: Bitmap,
        challenge: LivenessChallenge
    ): Result<AiFaceAnalysisResult> {
        val scaledProfile = profilePhoto?.let { scaleForAi(it) }
        val scaledNeutral = scaleForAi(liveNeutralFrame)
        val scaledChallenge = scaleForAi(liveChallengeFrame)

        val prompt = content {
            if (scaledProfile != null) {
                text(
                    """
                    You are a strict, high-security biometric identity verification and anti-spoofing analyzer for LALA LIVE.
                    You are provided 3 images in exact order:
                    - Image 1: The user's profile photograph.
                    - Image 2: Live Camera Frame 1 (neutral front-facing capture).
                    - Image 3: Live Camera Frame 2 (liveness challenge capture: ${challenge.aiPromptDetail}).

                    Perform a rigorous security audit and return JSON matching the schema:
                    1. FACE COUNT & QUALITY: Count exact faces in the live frames (reject 0 = no_face, 2+ = multi_face, too dark = too_dark, blurry = low_quality).
                    2. ANTI-SPOOFING: Reject (outcomeCode="spoof") if Image 2 or Image 3 shows a phone screen, monitor pixels/moire/glare, printed photograph, paper border, static identical frames, cartoon/avatar, or mask.
                    3. LIVENESS: Confirm Image 3 shows real physical movement matching the requested challenge (${challenge.aiPromptDetail}) relative to Image 2.
                    4. IDENTITY MATCH: Verify Image 1, Image 2, and Image 3 depict the exact same real person.
                    5. GEOMETRY VECTOR: Output exactly 16 normalized facial proportion ratios (0.0..1.0) derived from stable bone-structure landmarks for cross-account duplicate detection.
                    """.trimIndent()
                )
                image(scaledProfile)
                image(scaledNeutral)
                image(scaledChallenge)
            } else {
                text(
                    """
                    You are a strict, high-security camera-only biometric liveness and anti-spoofing analyzer for LALA LIVE.
                    You are provided 2 live front-camera frames captured seconds apart:
                    - Image 1: Live Camera Frame 1 (neutral centered face).
                    - Image 2: Live Camera Frame 2 (active liveness challenge: ${challenge.aiPromptDetail}).

                    Perform a rigorous security audit and return JSON matching the schema:
                    1. FACE COUNT & QUALITY: Count exact human faces visible (0 -> outcomeCode="no_face", 2+ -> outcomeCode="multi_face", very dark -> outcomeCode="too_dark", very blurry -> outcomeCode="low_quality").
                    2. ANTI-SPOOFING (MiniFASNet-equivalent visual audit): Reject (outcomeCode="spoof", spoofRiskDetected=true) if either frame shows a printed photo, paper edges, phone/tablet/monitor screen, pixel moire, screen glare/bezel, mask, cartoon, or virtually identical static photo replay.
                    3. ACTIVE LIVENESS: Confirm Image 2 shows genuine 3D human motion matching (${challenge.aiPromptDetail}) compared to Image 1 while depicting the EXACT SAME real person (samePersonMatch=true, faceMatchConfidence >= 0.85).
                    4. GEOMETRY VECTOR: Output exactly 16 normalized facial proportion ratios (each in 0.0..1.0) derived from stable bone-structure landmarks so global cross-account duplicate faces can be detected accurately.
                    """.trimIndent()
                )
                image(scaledNeutral)
                image(scaledChallenge)
            }
        }

        // Attempt 1: Primary model (`gemini-4-hydrogen`) with bounded 25s timeout
        val primaryError: Throwable? = try {
            val rawJson = runStreamingInference(primaryModel, prompt, PRIMARY_TIMEOUT_MS)
            if (rawJson.isNotBlank()) {
                return Result.success(parseAnalysisJson(rawJson))
            }
            IllegalStateException("Primary model returned empty JSON")
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Log.w(TAG, "Primary face model ($PRIMARY_MODEL_NAME) failed, failing over to $FALLBACK_MODEL_NAME: ${t.message}")
            t
        }

        // Attempt 2: Automatic failover to `gemini-3.5-flash-lite` (35s timeout)
        return try {
            val fallbackJson = runStreamingInference(fallbackModel, prompt, FALLBACK_TIMEOUT_MS)
            if (fallbackJson.isBlank()) {
                return Result.failure(IllegalStateException("AI verification returned an empty response. Please check lighting and retry."))
            }
            Result.success(parseAnalysisJson(fallbackJson))
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.e(TAG, "Fallback face model ($FALLBACK_MODEL_NAME) also failed (primary=${primaryError?.message})", e)
            val rawMsg = e.message.orEmpty()
            val friendly = when {
                e is QuotaExceededException || rawMsg.contains("429") || rawMsg.contains("quota", ignoreCase = true) ->
                    "Verification servers are busy right now. Please wait 15 seconds and retry."
                rawMsg.contains("network", ignoreCase = true) || rawMsg.contains("unable to resolve", ignoreCase = true) ->
                    "No internet connection detected during face verification."
                rawMsg.contains("403") || rawMsg.contains("App Check", ignoreCase = true) ->
                    "Security token expired (App Check). Please restart LALA LIVE and retry."
                rawMsg.isNotBlank() -> rawMsg.take(180)
                else -> "Face verification service is temporarily unavailable."
            }
            Result.failure(IllegalStateException(friendly, e))
        }
    }

    private suspend fun runStreamingInference(
        model: com.google.firebase.ai.GenerativeModel,
        prompt: com.google.firebase.ai.type.Content,
        timeoutMs: Long
    ): String = withTimeout(timeoutMs) {
        val sb = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
            chunk.text?.let { sb.append(it) }
        }
        sb.toString().trim()
    }

    internal fun parseAnalysisJson(rawText: String): AiFaceAnalysisResult {
        val cleaned = rawText.trim()
        val jsonSlice = cleaned.indexOf('{').let { start ->
            val end = cleaned.lastIndexOf('}')
            if (start >= 0 && end > start) cleaned.substring(start, end + 1) else cleaned
        }
        val obj = JSONObject(jsonSlice)
        val vectorArray = obj.optJSONArray("faceGeometryVector")
        val rawVec = buildList {
            if (vectorArray != null) {
                for (i in 0 until vectorArray.length()) {
                    add(vectorArray.optDouble(i, 0.5))
                }
            }
        }
        val normalizedVec = FaceBiometricCryptoEngine.normalizeGeometryVector(rawVec)
        val faceCount = obj.optInt("faceCount", 1).coerceIn(0, 10)
        val isReal = obj.optBoolean("isRealLivePerson", false)
        val spoof = obj.optBoolean("spoofRiskDetected", true)
        val rawOutcome = obj.optString("outcomeCode", "").trim().lowercase()
        val normalizedOutcome = when {
            rawOutcome in setOf("ok", "spoof", "no_face", "multi_face", "low_quality", "too_dark") -> rawOutcome
            faceCount == 0 -> "no_face"
            faceCount > 1 -> "multi_face"
            spoof || !isReal -> "spoof"
            else -> "ok"
        }
        return AiFaceAnalysisResult(
            isRealLivePerson = isReal,
            spoofRiskDetected = spoof,
            spoofReason = obj.optString("spoofReason", "").trim(),
            livenessChallengePassed = obj.optBoolean("livenessChallengePassed", false),
            livenessConfidence = obj.optDouble("livenessConfidence", 0.0).coerceIn(0.0, 1.0),
            samePersonMatch = obj.optBoolean("samePersonMatch", true),
            faceMatchConfidence = obj.optDouble("faceMatchConfidence", 0.0).coerceIn(0.0, 1.0),
            faceCount = faceCount,
            qualityScore = obj.optDouble("qualityScore", 0.75).coerceIn(0.0, 1.0),
            outcomeCode = normalizedOutcome,
            faceGeometryVector = normalizedVec,
            summary = obj.optString("summary", "").trim()
        )
    }

    private fun scaleForAi(source: Bitmap): Bitmap {
        val maxEdge = 640
        val w = source.width.coerceAtLeast(1)
        val h = source.height.coerceAtLeast(1)
        if (w <= maxEdge && h <= maxEdge) return source
        val scale = maxEdge.toFloat() / maxOf(w, h).toFloat()
        val targetW = (w * scale).toInt().coerceAtLeast(1)
        val targetH = (h * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, targetW, targetH, true)
    }

    companion object {
        private const val TAG = "AiFaceVerification"
        private const val PRIMARY_MODEL_NAME = "gemini-4-hydrogen"
        private const val FALLBACK_MODEL_NAME = "gemini-3.5-flash-lite"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
    }
}
