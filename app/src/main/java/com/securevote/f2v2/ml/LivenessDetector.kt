package com.securevote.f2v2.ml

import com.securevote.f2v2.utils.Constants

/**
 * ML Kit–powered liveness detector.
 *
 * Uses eye-open probabilities from [MLKitDetectionResult] directly —
 * no landmark model or EAR calculation needed.
 *
 * A "blink" is detected when:
 *   - avgEyeOpenProb drops below [BLINK_CLOSED_THRESHOLD] (eyes closing),
 *   - then rises back above [BLINK_OPEN_THRESHOLD] (eyes opening).
 */
class LivenessDetector {

    companion object {
        const val BLINK_CLOSED_THRESHOLD = 0.3f  // eyes considered closed below this
        const val BLINK_OPEN_THRESHOLD   = 0.7f  // eyes considered open above this
    }

    private var blinkCount = 0
    private var eyesWereClosed = false
    private var frameCount = 0
    private var state = LivenessState.PENDING
    private val maxFrames = 150  // ~5 seconds at 30fps

    val currentState get() = state

    /**
     * Feed the latest [MLKitDetectionResult].
     * Pass null if no face was detected in the frame.
     */
    fun processMLKitFrame(result: MLKitDetectionResult?): LivenessState {
        if (state != LivenessState.PENDING) return state
        frameCount++

        if (result == null || result.avgEyeOpenProb < 0f) {
            // No face / no eye data this frame — don't penalise
            return state
        }

        val avg = result.avgEyeOpenProb

        // Blink state machine: open → closed → open
        when {
            avg < BLINK_CLOSED_THRESHOLD && !eyesWereClosed -> {
                eyesWereClosed = true  // eyes just closed
            }
            avg > BLINK_OPEN_THRESHOLD && eyesWereClosed -> {
                blinkCount++           // eyes re-opened → full blink counted
                eyesWereClosed = false
            }
        }

        state = when {
            blinkCount >= Constants.LIVENESS_BLINKS_REQUIRED -> LivenessState.PASSED
            frameCount >= maxFrames -> LivenessState.FAILED
            else -> LivenessState.PENDING
        }

        return state
    }

    /** Legacy EAR interface — delegates to processMLKitFrame(null) when ear < 0. */
    fun processFrame(ear: Float): LivenessState = processMLKitFrame(null)

    fun reset() {
        blinkCount = 0
        eyesWereClosed = false
        frameCount = 0
        state = LivenessState.PENDING
    }
}
