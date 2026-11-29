package com.example.data.faceverification

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

/**
 * Real AI-Based Facial Recognition, Anti-Spoofing & Liveness Verification Service
 * powered by Firebase AI Logic (`Firebase.ai`, `gemini-3.8-flash`) with structured JSON schema.
 *
 * Compares:
 * 1. The user's uploaded real profile photograph,
 * 2. Live CameraX Frame 1 (neutral front-facing capture),
 * 3. Live CameraX Frame 2 (real-time liveness challenge capture).
 */
class AiFaceVerificationService {

    private val verificationSchema = Schema.obj(
        mapOf(
            "isRealLivePerson" to Schema.boolean("True ONLY if Frame 1 and Frame 2 clearly depict a real, physically present human being directly in front of the camera — NOT a printed photo, phone/monitor screen replay, deepfake, cartoon, mask, or obscured face."),
            "spoofRiskDetected" to Schema.boolean("True if there are any signs of spoofing: screen moire/glare/bezel, printed photo edges, static identical frames, unnatural skin/AI artifacts, sunglasses/mask hiding features, or multiple faces."),
            "spoofReason" to Schema.string("Short explanation if spoofRiskDetected is true or isRealLivePerson is false, otherwise empty string."),
            "livenessChallengePassed" to Schema.boolean("True ONLY if Frame 2 visibly performs the requested live movement compared to Frame 1 with natural 3D lighting and perspective change."),
            "livenessConfidence" to Schema.double("Confidence between 0.0 and 1.0 that the live scan shows genuine real-time human liveness."),
            "samePersonMatch" to Schema.boolean("True ONLY if the uploaded profile photograph and the live camera frames clearly depict the exact same human individual."),
            "faceMatchConfidence" to Schema.double("Facial identity similarity confidence between 0.0 and 1.0 comparing the uploaded profile photo with the live frames."),
            "faceGeometryVector" to Schema.array(
                items = Schema.double("Normalized facial proportion ratio strictly in [0.0, 1.0]."),
                description = "Exactly 16 normalized facial proportion ratios in [0.0, 1.0] measuring stable bone-structure landmarks: [0] inter-ocular distance / face width, [1] left eye width / face width, [2] right eye width / face width, [3] eye-line to nose-tip / face height, [4] nose width / face width, [5] nose-tip to mouth-center / face height, [6] mouth width / face width, [7] mouth-center to chin / face height, [8] forehead-to-brow / face height, [9] brow-to-eye / face height, [10] cheekbone width / face height, [11] jaw width / cheekbone width, [12] chin width / jaw width, [13] eye-to-mouth / face height, [14] nose-bridge length / face height, [15] upper-to-lower face ratio."
            ),
            "summary" to Schema.string("Concise 1-sentence verification summary suitable for audit logs.")
        )
    )

    private val model by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                temperature = 0.1f
                responseMimeType = "application/json"
                responseSchema = verificationSchema
            }
        )
    }

    /**
     * Runs multimodal facial recognition, anti-spoofing, and liveness verification using Gemini.
     */
    suspend fun analyzeIdentityAndLiveness(
        profilePhoto: Bitmap,
        liveNeutralFrame: Bitmap,
        liveChallengeFrame: Bitmap,
        challenge: LivenessChallenge
    ): Result<AiFaceAnalysisResult> {
        return try {
            val scaledProfile = scaleForAi(profilePhoto)
            val scaledNeutral = scaleForAi(liveNeutralFrame)
            val scaledChallenge = scaleForAi(liveChallengeFrame)

            val prompt = content {
                text(
                    """
                    You are a strict, high-security biometric identity verification and anti-spoofing analyzer for LALA LIVE.
                    You are provided 3 images in exact order:
                    - Image 1: The user's uploaded profile photograph.
                    - Image 2: Live Camera Frame 1 (neutral front-facing capture).
                    - Image 3: Live Camera Frame 2 (liveness challenge capture where the user was asked to perform: ${challenge.aiPromptDetail}).

                    Perform a rigorous security audit and return JSON matching the schema:
                    1. ANTI-SPOOFING: Reject if Image 2 or Image 3 shows a phone screen, monitor pixels/glare, printed photograph, paper border, static duplicate frame, cartoon/avatar, mask, or no clear human face.
                    2. LIVENESS: Confirm Image 3 shows real physical movement matching the requested challenge (${challenge.aiPromptDetail}) relative to Image 2.
                    3. IDENTITY MATCH: Verify Image 1 (profile photo) is the exact same real person as Images 2 and 3 (match eye spacing, nose structure, jawline, brow ridge, ear/cheek proportions). Reject heavy filters, cartoons, celebrities/stock photos that don't match the live camera person, or different individuals.
                    4. GEOMETRY VECTOR: Output exactly 16 normalized facial proportion ratios (each between 0.0 and 1.0) derived from the live person's stable bone-structure landmarks so cross-account duplicate faces can be detected accurately.
                    """.trimIndent()
                )
                image(scaledProfile)
                image(scaledNeutral)
                image(scaledChallenge)
            }

            val response = withTimeout(TIMEOUT_MS) {
                model.generateContent(prompt)
            }
            val rawJson = response.text?.trim().orEmpty()
            if (rawJson.isBlank()) {
                return Result.failure(IllegalStateException("AI verification returned an empty response. Please try again."))
            }

            val parsed = parseAnalysisJson(rawJson)
            Result.success(parsed)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.e(TAG, "AI face verification failed", e)
            Result.failure(
                IllegalStateException(
                    e.message?.take(180)?.ifBlank { null }
                        ?: "Face verification service is temporarily unavailable. Please try again.",
                    e
                )
            )
        }
    }

    internal fun parseAnalysisJson(rawText: String): AiFaceAnalysisResult {
        val cleaned = rawText
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val obj = JSONObject(cleaned)
        val vectorArray = obj.optJSONArray("faceGeometryVector")
        val rawVec = buildList {
            if (vectorArray != null) {
                for (i in 0 until vectorArray.length()) {
                    add(vectorArray.optDouble(i, 0.5))
                }
            }
        }
        val normalizedVec = FaceBiometricCryptoEngine.normalizeGeometryVector(rawVec)
        return AiFaceAnalysisResult(
            isRealLivePerson = obj.optBoolean("isRealLivePerson", false),
            spoofRiskDetected = obj.optBoolean("spoofRiskDetected", true),
            spoofReason = obj.optString("spoofReason", "").trim(),
            livenessChallengePassed = obj.optBoolean("livenessChallengePassed", false),
            livenessConfidence = obj.optDouble("livenessConfidence", 0.0).coerceIn(0.0, 1.0),
            samePersonMatch = obj.optBoolean("samePersonMatch", false),
            faceMatchConfidence = obj.optDouble("faceMatchConfidence", 0.0).coerceIn(0.0, 1.0),
            faceGeometryVector = normalizedVec,
            summary = obj.optString("summary", "").trim()
        )
    }

    private fun scaleForAi(source: Bitmap): Bitmap {
        val maxEdge = 640
        val w = source.width
        val h = source.height
        if (w <= maxEdge && h <= maxEdge) return source
        val scale = maxEdge.toFloat() / maxOf(w, h).toFloat()
        val targetW = (w * scale).toInt().coerceAtLeast(1)
        val targetH = (h * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, targetW, targetH, true)
    }

    companion object {
        private const val TAG = "AiFaceVerification"
        private const val MODEL_NAME = "gemini-3.8-flash"
        private const val TIMEOUT_MS = 60_000L
    }
}
