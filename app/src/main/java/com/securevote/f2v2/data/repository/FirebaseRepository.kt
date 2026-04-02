package com.securevote.f2v2.data.repository

import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.securevote.f2v2.data.model.AuditLog
import com.securevote.f2v2.data.model.Voter
import com.securevote.f2v2.utils.Constants
import kotlinx.coroutines.tasks.await
import java.util.Date

class FirebaseRepository {

    private val db = FirebaseFirestore.getInstance()
    private val votersCollection = db.collection(Constants.COLLECTION_VOTERS)
    private val logsCollection = db.collection(Constants.COLLECTION_AUDIT_LOGS)

    // ─── Registration ───────────────────────────────────────────────────────────

    suspend fun registerVoter(voter: Voter): Result<Unit> = runCatching {
        votersCollection.document(voter.voterId).set(voter).await()
    }

    suspend fun voterExists(voterId: String): Boolean {
        val doc = votersCollection.document(voterId).get().await()
        return doc.exists()
    }

    // ─── Retrieval ───────────────────────────────────────────────────────────────

    suspend fun getVoterById(voterId: String): Result<Voter?> = runCatching {
        val doc = votersCollection.document(voterId).get().await()
        if (doc.exists()) doc.toObject(Voter::class.java) else null
    }

    /** Get ALL voters — used for duplicate face check during registration. */
    suspend fun getAllVoters(): Result<List<Voter>> = runCatching {
        val snapshot = votersCollection.get().await()
        snapshot.documents.mapNotNull { it.toObject(Voter::class.java) }
    }

    // ─── Voting ──────────────────────────────────────────────────────────────────

    suspend fun markVoted(voterId: String): Result<Unit> = runCatching {
        votersCollection.document(voterId)
            .update("hasVoted", true)
            .await()
    }

    // ─── Attempt Tracking ────────────────────────────────────────────────────────

    suspend fun incrementAttempt(voterId: String): Result<Unit> = runCatching {
        db.runTransaction { transaction ->
            val ref = votersCollection.document(voterId)
            val snap = transaction.get(ref)
            val current = snap.getLong("attemptCount")?.toInt() ?: 0
            val newCount = current + 1

            val updates = mutableMapOf<String, Any>(
                "attemptCount" to newCount
            )

            if (newCount >= Constants.MAX_FAILED_ATTEMPTS) {
                val lockUntil = Timestamp(Date(System.currentTimeMillis() + Constants.LOCKOUT_DURATION_MS))
                updates["status"] = Constants.STATUS_BLOCKED
                updates["lockedUntil"] = lockUntil
            }
            transaction.update(ref, updates)
        }.await()
    }

    suspend fun resetAttempts(voterId: String): Result<Unit> = runCatching {
        votersCollection.document(voterId).update(
            mapOf(
                "attemptCount" to 0,
                "status" to Constants.STATUS_ACTIVE,
                "lockedUntil" to null
            )
        ).await()
    }

    suspend fun isVoterUnlocked(voter: Voter): Boolean {
        if (voter.status == Constants.STATUS_ACTIVE) return true
        val lockedUntil = voter.lockedUntil ?: return true  // no lock time = active
        val isExpired = lockedUntil.toDate().time < System.currentTimeMillis()
        if (isExpired) {
            // Auto-unlock in background
            resetAttempts(voter.voterId)
        }
        return isExpired
    }

    // ─── Audit Logging ───────────────────────────────────────────────────────────

    suspend fun logEvent(log: AuditLog): Result<Unit> = runCatching {
        logsCollection.add(log).await()
    }
}
