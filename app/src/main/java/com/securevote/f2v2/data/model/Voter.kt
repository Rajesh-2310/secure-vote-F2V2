package com.securevote.f2v2.data.model

import com.google.firebase.Timestamp

data class Voter(
    val voterId: String = "",
    val name: String = "",
    val faceEmbeddingEncrypted: String = "",
    val faceEmbeddingDedupe: String = "", // Non-device-locked for global dedupe
    val aadharNumber: String = "",
    val dob: String = "",
    val phoneNumber: String = "",
    val hasVoted: Boolean = false,
    val attemptCount: Int = 0,
    val status: String = "active",
    val lockedUntil: Timestamp? = null
)
