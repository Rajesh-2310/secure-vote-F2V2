package com.securevote.f2v2.data.model

import com.google.firebase.Timestamp

data class AuditLog(
    val voterId: String = "",
    val eventType: String = "",   // "login_attempt", "vote_submitted", "face_failed", etc.
    val success: Boolean = false,
    val timestamp: Timestamp = Timestamp.now(),
    val details: String = "",
    val faceMatchConfidence: Float? = null,
    val fingerprintSuccess: Boolean? = null
)
