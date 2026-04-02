package com.securevote.f2v2.ui.voting

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.securevote.f2v2.data.model.AuditLog
import com.securevote.f2v2.data.model.Candidate
import com.securevote.f2v2.data.repository.FirebaseRepository
import com.securevote.f2v2.data.repository.VotingRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class VotingState {
    LOADING_CANDIDATES,
    CANDIDATES_LOADED,
    SUBMITTING,
    VOTE_SUBMITTED,
    ALREADY_VOTED,
    ERROR
}

data class VotingUiState(
    val state: VotingState = VotingState.LOADING_CANDIDATES,
    val candidates: List<Candidate> = emptyList(),
    val selectedCandidateId: String? = null,
    val message: String = ""
)

class VotingViewModel : ViewModel() {

    private val votingRepo = VotingRepository()
    private val firebaseRepo = FirebaseRepository()

    private val _uiState = MutableStateFlow(VotingUiState())
    val uiState: StateFlow<VotingUiState> = _uiState.asStateFlow()

    fun loadCandidates() {
        viewModelScope.launch {
            _uiState.value = VotingUiState(VotingState.LOADING_CANDIDATES)
            votingRepo.getCandidates()
                .onSuccess { candidates ->
                    _uiState.value = VotingUiState(
                        state = VotingState.CANDIDATES_LOADED,
                        candidates = candidates
                    )
                }
                .onFailure { e ->
                    _uiState.value = VotingUiState(
                        state = VotingState.ERROR,
                        message = "Failed to load candidates: ${e.message}"
                    )
                }
        }
    }

    fun selectCandidate(candidateId: String) {
        _uiState.value = _uiState.value.copy(selectedCandidateId = candidateId)
    }

    fun submitVote(voterId: String) {
        val selected = _uiState.value.selectedCandidateId
        if (selected == null) {
            _uiState.value = _uiState.value.copy(message = "Please select a candidate before submitting.")
            return
        }

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(state = VotingState.SUBMITTING, message = "Submitting your vote...")
            votingRepo.submitVote(voterId, selected)
                .onSuccess {
                    // Log the vote event
                    firebaseRepo.logEvent(
                        AuditLog(
                            voterId = voterId,
                            eventType = "vote_submitted",
                            success = true,
                            details = "Voted for candidate: $selected"
                        )
                    )
                    _uiState.value = _uiState.value.copy(
                        state = VotingState.VOTE_SUBMITTED,
                        message = "✅ Your vote has been recorded securely!"
                    )
                }
                .onFailure { e ->
                    val alreadyVoted = e.message?.contains("already voted") == true
                    _uiState.value = _uiState.value.copy(
                        state = if (alreadyVoted) VotingState.ALREADY_VOTED else VotingState.ERROR,
                        message = if (alreadyVoted)
                            "You have already cast your vote."
                        else
                            "Failed to submit vote: ${e.message}"
                    )
                }
        }
    }
}
