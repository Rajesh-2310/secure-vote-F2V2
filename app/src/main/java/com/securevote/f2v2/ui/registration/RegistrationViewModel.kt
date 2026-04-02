package com.securevote.f2v2.ui.registration

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.securevote.f2v2.data.model.Voter
import com.securevote.f2v2.data.repository.FirebaseRepository
import com.securevote.f2v2.ml.FaceEmbeddingHelper
import com.securevote.f2v2.utils.Constants
import com.securevote.f2v2.utils.EncryptionUtil
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class RegistrationState {
    IDLE,
    LOADING,
    FACE_CAPTURED,
    DUPLICATE_FOUND,
    BIOMETRIC_CONFIRMED,
    SUCCESS,
    ERROR
}

data class RegistrationUiState(
    val state: RegistrationState = RegistrationState.IDLE,
    val message: String = "",
    val capturedFaceBitmap: Bitmap? = null
)

class RegistrationViewModel : ViewModel() {

    private val repository = FirebaseRepository()

    private val _uiState = MutableStateFlow(RegistrationUiState())
    val uiState: StateFlow<RegistrationUiState> = _uiState.asStateFlow()

    /**
     * Full registration pipeline:
     * 1. Validate inputs
     * 2. Check voter ID not already registered
     * 3. Generate face embedding
     * 4. Check for duplicate face in database
     * 5. Encrypt embedding
     * 6. Store in Firestore
     */
    fun registerVoter(
        name: String,
        voterId: String,
        aadhar: String,
        dob: String,
        phone: String,
        faceBitmap: Bitmap,
        embeddingHelper: FaceEmbeddingHelper
    ) {
        if (name.isBlank() || voterId.isBlank() || aadhar.isBlank()) {
            _uiState.value = RegistrationUiState(
                state = RegistrationState.ERROR,
                message = "Please fill all required fields."
            )
            return
        }

        viewModelScope.launch {
            try {
                _uiState.value = RegistrationUiState(RegistrationState.LOADING, "Registering...")

                // Check ID uniqueness
                if (repository.voterExists(voterId)) {
                    _uiState.value = RegistrationUiState(
                        state = RegistrationState.ERROR,
                        message = "Voter ID '$voterId' is already registered."
                    )
                    return@launch
                }

                // Generate embedding from captured face
                val liveEmbedding = embeddingHelper.generateEmbeddingFromImage(faceBitmap)
                if (liveEmbedding == null) {
                    _uiState.value = RegistrationUiState(
                        state = RegistrationState.ERROR,
                        message = "No face detected in the captured photo. Please recapture."
                    )
                    return@launch
                }

                // Duplicate face check against all existing voters
                val allVotersResult = repository.getAllVoters()
                allVotersResult.onSuccess { voters ->
                    val isDuplicate = voters.any { registeredVoter ->
                        if (registeredVoter.faceEmbeddingDedupe.isBlank()) return@any false
                        try {
                            // Use non-device-locked field for cross-device check
                            val storedEmbedding = embeddingHelper.stringToEmbedding(registeredVoter.faceEmbeddingDedupe)
                            embeddingHelper.isMatch(liveEmbedding, storedEmbedding, Constants.DUPLICATE_FACE_THRESHOLD)
                        } catch (e: Exception) {
                            false
                        }
                    }

                    if (isDuplicate) {
                        _uiState.value = RegistrationUiState(
                            state = RegistrationState.DUPLICATE_FOUND,
                            message = "This face is already registered with another Voter ID."
                        )
                        return@onSuccess
                    }

                    // Encrypt for local storage security
                    val embeddingJson = embeddingHelper.embeddingToString(liveEmbedding)
                    val encryptedEmbedding = EncryptionUtil.encrypt(embeddingJson)

                    val voter = Voter(
                        voterId = voterId.trim(),
                        name = name.trim(),
                        aadharNumber = EncryptionUtil.encrypt(aadhar.trim()), // Encrypting sensitive PII
                        dob = dob.trim(),
                        phoneNumber = phone.trim(),
                        faceEmbeddingEncrypted = encryptedEmbedding,
                        faceEmbeddingDedupe = embeddingJson // Base64 JSON for global search
                    )

                    repository.registerVoter(voter)
                        .onSuccess {
                            _uiState.value = RegistrationUiState(
                                state = RegistrationState.SUCCESS,
                                message = "Registration successful! You may now log in to vote."
                            )
                        }
                        .onFailure { e ->
                            _uiState.value = RegistrationUiState(
                                state = RegistrationState.ERROR,
                                message = "Registration failed: ${e.message}"
                            )
                        }
                }
                allVotersResult.onFailure { e ->
                    _uiState.value = RegistrationUiState(
                        state = RegistrationState.ERROR,
                        message = "Network error during duplicate check: ${e.message}"
                    )
                }
            } catch (e: Exception) {
                _uiState.value = RegistrationUiState(
                    state = RegistrationState.ERROR,
                    message = "Error: ${e.message ?: "Unknown error"}"
                )
            }
        }
    }

    fun setFaceCaptured(bitmap: Bitmap) {
        _uiState.value = _uiState.value.copy(
            state = RegistrationState.FACE_CAPTURED,
            capturedFaceBitmap = bitmap,
            message = "Face captured! Complete registration below."
        )
    }

    fun resetState() {
        _uiState.value = RegistrationUiState()
    }
}
