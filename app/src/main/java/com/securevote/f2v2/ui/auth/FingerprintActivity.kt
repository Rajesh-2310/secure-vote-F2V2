package com.securevote.f2v2.ui.auth

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.securevote.f2v2.R
import com.securevote.f2v2.databinding.ActivityFingerprintBinding
import com.securevote.f2v2.utils.Constants
import kotlinx.coroutines.launch

class FingerprintActivity : AppCompatActivity() {

    private lateinit var binding: ActivityFingerprintBinding
    private val viewModel: AuthViewModel by viewModels()
    private lateinit var biometricHelper: BiometricHelper
    private var voterId: String = ""
    private var voterName: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityFingerprintBinding.inflate(layoutInflater)
        setContentView(binding.root)

        voterId = intent.getStringExtra(Constants.EXTRA_VOTER_ID) ?: ""
        voterName = intent.getStringExtra(Constants.EXTRA_VOTER_NAME) ?: ""

        binding.tvWelcome.text = "Hello, $voterName"

        biometricHelper = BiometricHelper(this)

        if (!BiometricHelper.isBiometricAvailable(this)) {
            binding.tvStatus.text = "No biometric hardware or enrolled fingerprint found on this device."
            binding.tvStatus.visibility = View.VISIBLE
            binding.btnScan.isEnabled = false
            return
        }

        viewModel.loadVoter(voterId) // pre-load voter model for state machine
        observeState()
        startFingerprintScan()
    }

    private fun startFingerprintScan() {
        binding.lottieFingerprint.playAnimation()
        biometricHelper.authenticate(
            onSuccess = {
                viewModel.onFingerprintSuccess()
            },
            onError = { errMsg ->
                viewModel.onFingerprintFailed(errMsg)
            },
            onFailed = {
                viewModel.onFingerprintFailed("Fingerprint not recognized")
            }
        )
    }

    private fun observeState() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { uiState ->
                    binding.tvStatus.text = uiState.message
                    binding.tvStatus.visibility = if (uiState.message.isNotEmpty()) View.VISIBLE else View.GONE

                    when (uiState.state) {
                        AuthState.FINGERPRINT_SUCCESS -> {
                            binding.lottieFingerprint.setAnimation(R.raw.anim_success)
                            binding.lottieFingerprint.playAnimation()
                            val intent = Intent(this@FingerprintActivity, FaceVerificationActivity::class.java).apply {
                                putExtra(Constants.EXTRA_VOTER_ID, voterId)
                                putExtra(Constants.EXTRA_VOTER_NAME, voterName)
                            }
                            startActivity(intent)
                            finish()
                        }
                        AuthState.FINGERPRINT_FAILED -> {
                            binding.lottieFingerprint.setAnimation(R.raw.anim_error)
                            binding.lottieFingerprint.playAnimation()
                            binding.btnScan.visibility = View.VISIBLE
                        }
                        AuthState.VOTER_BLOCKED -> {
                            binding.btnScan.isEnabled = false
                        }
                        else -> {}
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        binding.btnScan.setOnClickListener { startFingerprintScan() }
    }
}
