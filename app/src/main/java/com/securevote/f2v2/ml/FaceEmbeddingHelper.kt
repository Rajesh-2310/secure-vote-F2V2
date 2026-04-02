package com.securevote.f2v2.ml

import android.content.Context
import android.graphics.Bitmap
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.securevote.f2v2.utils.Constants
import com.securevote.f2v2.utils.ImageUtils
import kotlin.math.sqrt

/**
 * High-level helper: ML Kit face detection → FaceNet embedding → cosine similarity.
 * YOLO replaced by ML Kit — no extra .tflite model needed for detection.
 */
class FaceEmbeddingHelper(context: Context) {

    private val faceDetector = MLKitFaceDetector()
    private val faceNetModel = FaceNetModel(context)
    private val gson = Gson()

    /**
     * Detect face in [bitmap], crop it, generate 128-D FaceNet embedding.
     * Returns null if no face detected.
     */
    suspend fun generateEmbeddingFromImage(bitmap: Bitmap): FloatArray? {
        val detection = faceDetector.detectFace(bitmap) ?: return null
        val cropped = ImageUtils.cropBitmap(bitmap, detection.boundingBox)
        return faceNetModel.generateEmbedding(cropped)
    }

    /**
     * Detect face AND return full ML Kit result (includes eye open probabilities).
     * Used by FaceVerificationActivity to drive liveness detection.
     */
    suspend fun detectFaceWithLiveness(bitmap: Bitmap): MLKitDetectionResult? =
        faceDetector.detectFace(bitmap)

    /**
     * Crop detected face from bitmap for FaceNet input.
     */
    fun cropFace(bitmap: Bitmap, result: MLKitDetectionResult): Bitmap =
        ImageUtils.cropBitmap(bitmap, result.boundingBox)

    /** Generate embedding from an already-cropped face bitmap. */
    fun generateEmbeddingFromCrop(cropped: Bitmap): FloatArray =
        faceNetModel.generateEmbedding(cropped)

    // ─── Similarity ───────────────────────────────────────────────────────────

    fun cosineSimilarity(e1: FloatArray, e2: FloatArray): Float {
        var dot = 0f; var norm1 = 0f; var norm2 = 0f
        for (i in e1.indices) { dot += e1[i] * e2[i]; norm1 += e1[i] * e1[i]; norm2 += e2[i] * e2[i] }
        if (norm1 == 0f || norm2 == 0f) return 0f
        return dot / (sqrt(norm1) * sqrt(norm2))
    }

    fun isMatch(e1: FloatArray, e2: FloatArray, threshold: Float = Constants.FACE_MATCH_THRESHOLD): Boolean =
        cosineSimilarity(e1, e2) >= threshold

    // ─── Serialization ───────────────────────────────────────────────────────

    fun embeddingToString(embedding: FloatArray): String = gson.toJson(embedding)

    fun stringToEmbedding(jsonString: String): FloatArray {
        val type = object : TypeToken<FloatArray>() {}.type
        return gson.fromJson(jsonString, type)
    }

    fun close() {
        faceDetector.close()
        faceNetModel.close()
    }
}
