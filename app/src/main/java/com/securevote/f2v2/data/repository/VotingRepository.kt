package com.securevote.f2v2.data.repository

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FieldValue
import com.securevote.f2v2.data.model.Candidate
import com.securevote.f2v2.utils.Constants
import kotlinx.coroutines.tasks.await

class VotingRepository {

    private val db = FirebaseFirestore.getInstance()
    private val candidatesCollection = db.collection(Constants.COLLECTION_CANDIDATES)
    private val votersCollection = db.collection(Constants.COLLECTION_VOTERS)

    /**
     * Fetch all candidates from Firestore.
     * Falls back to hardcoded demo candidates if collection is empty.
     */
    suspend fun getCandidates(): Result<List<Candidate>> = runCatching {
        val snapshot = candidatesCollection.get().await()
        val list = snapshot.documents.mapNotNull { doc ->
            doc.toObject(Candidate::class.java)?.copy(id = doc.id)
        }
        if (list.isEmpty()) {
            seedDemoCandidates() // Upload to Firestore so they physically exist for updates
            getDemoCandidates()
        } else {
            list
        }
    }

    /** Submit a vote: mark voter as voted and increment candidate vote count atomically. */
    suspend fun submitVote(voterId: String, candidateId: String): Result<Unit> = runCatching {
        db.runTransaction { transaction ->
            val voterRef = votersCollection.document(voterId)
            val candidateRef = candidatesCollection.document(candidateId)

            val voter = transaction.get(voterRef)
            if (voter.getBoolean("hasVoted") == true) {
                throw IllegalStateException("Voter has already voted.")
            }

            transaction.update(voterRef, "hasVoted", true)
            transaction.update(candidateRef, "voteCount", FieldValue.increment(1))
        }.await()
    }

    /** Seed demo candidates if Firestore is empty. */
    suspend fun seedDemoCandidates(): Result<Unit> = runCatching {
        val existing = candidatesCollection.get().await()
        if (!existing.isEmpty) return@runCatching

        getDemoCandidates().forEach { candidate ->
            candidatesCollection.document(candidate.id).set(candidate).await()
        }
    }

    private fun getDemoCandidates() = listOf(
        Candidate(id = "c001", name = "Ava Sharma", party = "National Progressive Party", symbol = "🌟"),
        Candidate(id = "c002", name = "Rohan Mehta", party = "People's Alliance", symbol = "🦁"),
        Candidate(id = "c003", name = "Priya Nair", party = "United Democratic Front", symbol = "🌿"),
        Candidate(id = "c004", name = "Arjun Kapoor", party = "Reform Coalition", symbol = "⚡")
    )
}
