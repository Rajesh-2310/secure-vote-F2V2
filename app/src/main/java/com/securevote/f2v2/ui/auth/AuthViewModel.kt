package com.securevote.f2v2.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.securevote.f2v2.data.model.AuditLog
import com.securevote.f2v2.data.model.Voter
import com.securevote.f2v2.data.repository.FirebaseRepository
import com.securevote.f2v2.utils.Constants
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class AuthState {
    IDLE,
    LOADING,
    VOTER_NOT_FOUND,
    VOTER_BLOCKED,
    VOTER_ALREADY_VOTED,
    FINGERPRINT_PENDING,
    FINGERPRINT_SUCCESS,
    FINGERPRINT_FAILED,
    FACE_PENDING,
    FACE_SUCCESS,
    FACE_FAILED,
    LIVENESS_FAILED,
    AUTH_COMPLETE,
    ERROR
}

data class AuthUiState(
    val state: AuthState = AuthState.IDLE,
    val message: String = "",
    val voter: Voter? = null,
    val attemptsLeft: Int = Constants.MAX_FAILED_ATTEMPTS,
    val pendingPhoneNumber: String = ""
)

class AuthViewModel : ViewModel() {

    private val repository = FirebaseRepository()

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    // Removed mock _currentOtp

    fun loadVoter(voterId: String) {
        viewModelScope.launch {
            val result = repository.getVoterById(voterId.trim())
            result.onSuccess { voter ->
                if (voter != null) {
                    if (!repository.isVoterUnlocked(voter)) {
                        _uiState.value = AuthUiState(
                            state = AuthState.VOTER_BLOCKED,
                            message = "Account temporarily locked due to multiple failed attempts.",
                            voter = voter
                        )
                    } else {
                        _uiState.value = AuthUiState(
                            state = AuthState.IDLE,
                            voter = voter,
                            attemptsLeft = Constants.MAX_FAILED_ATTEMPTS - voter.attemptCount
                        )
                    }
                }
            }
        }
    }

    fun lookupVoter(voterId: String, aadhar: String) {
        viewModelScope.launch {
            _uiState.value = AuthUiState(AuthState.LOADING)
            val result = repository.getVoterById(voterId.trim())
            result.onSuccess { voter ->
                when {
                    voter == null -> _uiState.value = AuthUiState(
                        state = AuthState.VOTER_NOT_FOUND,
                        message = "Voter ID not found. Please register first."
                    )
                    voter.hasVoted -> _uiState.value = AuthUiState(
                        state = AuthState.VOTER_ALREADY_VOTED,
                        message = "You have already cast your vote. Thank you!",
                        voter = voter
                    )
                    !repository.isVoterUnlocked(voter) -> _uiState.value = AuthUiState(
                        state = AuthState.VOTER_BLOCKED,
                        message = "Account temporarily locked due to multiple failed attempts. Try again in 10 minutes.",
                        voter = voter
                    )
                    else -> {
                        // Decrypt stored Aadhaar to verify identity
                        val decryptedAadhar = try {
                            com.securevote.f2v2.utils.EncryptionUtil.decrypt(voter.aadharNumber)
                        } catch (e: Exception) { "" }

                        if (decryptedAadhar != aadhar.trim()) {
                            _uiState.value = AuthUiState(
                                state = AuthState.ERROR,
                                message = "Identity Verification Failed: Aadhaar does not match."
                            )
                        } else {
                            // Aadhaar matched, proceed direct to Fingerprint
                            _uiState.value = AuthUiState(
                                state = AuthState.FINGERPRINT_PENDING,
                                message = "Aadhaar Verified! Proceeding to biometric...",
                                voter = voter,
                                attemptsLeft = Constants.MAX_FAILED_ATTEMPTS - voter.attemptCount
                            )
                            logEvent("identity_verified", true, "Aadhaar verified successfully")
                        }
                    }
                }
            }
            result.onFailure { e ->
                _uiState.value = AuthUiState(
                    state = AuthState.ERROR,
                    message = "Error: ${e.message}"
                )
            }
        }
    }

// OTP methods removed as requested

    fun onFingerprintSuccess() {
        _uiState.value = _uiState.value.copy(
            state = AuthState.FINGERPRINT_SUCCESS,
            message = "✅ Fingerprint Verified! Proceeding to face scan..."
        )
        logEvent("fingerprint_auth", true)
    }

    fun onFingerprintFailed(reason: String) {
        val voter = _uiState.value.voter ?: return
        viewModelScope.launch {
            repository.incrementAttempt(voter.voterId)
            logEvent("fingerprint_auth", false, reason)
            val updatedVoter = repository.getVoterById(voter.voterId).getOrNull()
            val attemptsLeft = Constants.MAX_FAILED_ATTEMPTS - (updatedVoter?.attemptCount ?: 0)
            _uiState.value = _uiState.value.copy(
                state = if (attemptsLeft <= 0) AuthState.VOTER_BLOCKED else AuthState.FINGERPRINT_FAILED,
                message = if (attemptsLeft <= 0)
                    "Account locked: too many failed attempts."
                else
                    "Fingerprint not recognized. $attemptsLeft attempt(s) remaining.",
                attemptsLeft = attemptsLeft
            )
        }
    }

    fun onFaceVerificationSuccess(confidence: Float) {
        val voter = _uiState.value.voter ?: return
        viewModelScope.launch {
            repository.resetAttempts(voter.voterId)
            logEvent("face_auth", true, "Match confidence: $confidence%")
            _uiState.value = _uiState.value.copy(
                state = AuthState.AUTH_COMPLETE,
                message = "✅ Face Match Successful! Redirecting to voting..."
            )
        }
    }

    fun onFaceVerificationFailed(reason: String) {
        val voter = _uiState.value.voter ?: return
        viewModelScope.launch {
            repository.incrementAttempt(voter.voterId)
            logEvent("face_auth", false, reason)
            val updatedVoter = repository.getVoterById(voter.voterId).getOrNull()
            val attemptsLeft = Constants.MAX_FAILED_ATTEMPTS - (updatedVoter?.attemptCount ?: 0)
            _uiState.value = _uiState.value.copy(
                state = if (attemptsLeft <= 0) AuthState.VOTER_BLOCKED else AuthState.FACE_FAILED,
                message = if (attemptsLeft <= 0)
                    "Account locked: too many failed attempts."
                else
                    "Face verification failed. $attemptsLeft attempt(s) remaining.",
                attemptsLeft = attemptsLeft
            )
        }
    }

    fun onLivenessFailed() {
        _uiState.value = _uiState.value.copy(
            state = AuthState.LIVENESS_FAILED,
            message = "Liveness check failed. Please blink naturally during scan."
        )
        logEvent("liveness_check", false, "No blink detected")
    }

    private fun logEvent(eventType: String, success: Boolean, details: String = "") {
        val voter = _uiState.value.voter ?: return
        viewModelScope.launch {
            repository.logEvent(
                AuditLog(
                    voterId = voter.voterId,
                    eventType = eventType,
                    success = success,
                    details = details
                )
            )
        }
    }
}
