package com.securevote.f2v2.ml

import android.graphics.Rect

/** Represents a single face detection result from the YOLO model. */
data class DetectionResult(
    val boundingBox: Rect,
    val confidence: Float
)

/** States for the liveness detection engine. */
enum class LivenessState {
    PENDING,  // Still collecting frames
    PASSED,   // Blink(s) detected
    FAILED    // Timeout without detecting liveness
}
