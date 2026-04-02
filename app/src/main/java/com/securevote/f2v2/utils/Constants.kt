package com.securevote.f2v2.utils

object Constants {

    // Firestore Collections
    const val COLLECTION_VOTERS = "voters"
    const val COLLECTION_CANDIDATES = "candidates"
    const val COLLECTION_AUDIT_LOGS = "audit_logs"

    // Voter Status
    const val STATUS_ACTIVE = "active"
    const val STATUS_BLOCKED = "temporarily_blocked"

    // Attempt Limiting
    const val MAX_FAILED_ATTEMPTS = 5
    const val LOCKOUT_DURATION_MS = 10 * 60 * 1000L // 10 minutes

    const val FACE_MATCH_THRESHOLD = 0.65f    // strict for voting
    const val FACE_EMBEDDING_SIZE = 512

    // Image Processing
    const val FACENET_INPUT_SIZE = 160
    const val YOLO_INPUT_SIZE = 640

    // TFLite Models (only FaceNet needed; ML Kit handles face detection)
    const val FACENET_MODEL_FILE = "facenet.tflite"

    // Liveness
    const val EAR_BLINK_THRESHOLD = 0.21f
    const val BLINK_CONSEC_FRAMES = 2
    const val LIVENESS_BLINKS_REQUIRED = 1

    // Duplicate Check
    const val DUPLICATE_FACE_THRESHOLD = 0.60f // more lenient for dedupe

    // Intent Keys
    const val EXTRA_VOTER_ID = "extra_voter_id"
    const val EXTRA_VOTER_NAME = "extra_voter_name"
    const val EXTRA_CANDIDATE_ID = "extra_candidate_id"
    const val EXTRA_CANDIDATE_NAME = "extra_candidate_name"

    // Keystore Alias
    const val KEYSTORE_ALIAS = "SecureVoteF2V2Key"

    // Encryption
    const val AES_TRANSFORMATION = "AES/GCM/NoPadding"
    const val GCM_IV_LENGTH = 12
    const val GCM_TAG_LENGTH = 128
}
