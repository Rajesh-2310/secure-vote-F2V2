package com.securevote.f2v2.ml

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetector
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlinx.coroutines.tasks.await

/**
 * ML Kit–based face detector replacing YOLOv5 TFLite.
 *
 * Provides:
 *  - Bounding box of the largest detected face
 *  - Eye open probabilities for liveness detection (no custom model needed)
 *  - Head Euler angles for optional head-tilt liveness
 */
class MLKitFaceDetector {

    private val detector: FaceDetector = FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL) // enables eye-open probability
            .setMinFaceSize(0.15f)  // minimum face size as fraction of image width
            .enableTracking()
            .build()
    )

    /**
     * Detects the largest face in the bitmap.
     * Returns [MLKitDetectionResult] or null if no face found.
     */
    suspend fun detectFace(bitmap: Bitmap): MLKitDetectionResult? {
        val image = InputImage.fromBitmap(bitmap, 0)
        val faces = detector.process(image).await()
        if (faces.isEmpty()) return null

        // Pick the largest face by bounding box area
        val best: Face = faces.maxByOrNull {
            it.boundingBox.width() * it.boundingBox.height()
        } ?: return null

        return MLKitDetectionResult(
            boundingBox = best.boundingBox,
            leftEyeOpenProb = best.leftEyeOpenProbability ?: -1f,
            rightEyeOpenProb = best.rightEyeOpenProbability ?: -1f,
            headEulerAngleY = best.headEulerAngleY,  // left/right rotation
            headEulerAngleZ = best.headEulerAngleZ   // tilt
        )
    }

    fun close() {
        detector.close()
    }
}

data class MLKitDetectionResult(
    val boundingBox: Rect,
    val leftEyeOpenProb: Float,   // 0.0 = closed, 1.0 = open
    val rightEyeOpenProb: Float,
    val headEulerAngleY: Float,   // left/right head rotation (degrees)
    val headEulerAngleZ: Float    // head tilt (degrees)
) {
    /** Average eye openness — proxy for EAR in blink detection */
    val avgEyeOpenProb: Float
        get() = if (leftEyeOpenProb < 0 && rightEyeOpenProb < 0) -1f
                else maxOf(leftEyeOpenProb, 0f).plus(maxOf(rightEyeOpenProb, 0f)) / 2f

    fun toDetectionResult() = DetectionResult(boundingBox, confidence = 0.95f)
}
