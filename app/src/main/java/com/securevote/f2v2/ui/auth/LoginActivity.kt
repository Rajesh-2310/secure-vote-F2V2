package com.securevote.f2v2.ui.auth

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.securevote.f2v2.databinding.ActivityLoginBinding
import com.securevote.f2v2.ui.registration.RegistrationActivity
import com.securevote.f2v2.utils.Constants
import kotlinx.coroutines.launch

class LoginActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLoginBinding
    private val viewModel: AuthViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupUI()
        observeState()
    }

    private fun setupUI() {
        binding.btnVerify.setOnClickListener {
            // Aadhaar + Voter ID Verification Mode
            val voterId = binding.etVoterId.text.toString().trim()
            val aadhar = binding.etAadhar.text.toString().trim()
            var hasError = false
            
            if (voterId.isEmpty()) {
                binding.tilVoterId.error = "Please enter your Voter ID"
                hasError = true
            } else binding.tilVoterId.error = null

            if (aadhar.length != 12) {
                binding.tilAadhar.error = "Please enter 12-digit Aadhaar"
                hasError = true
            } else binding.tilAadhar.error = null

            if (hasError) return@setOnClickListener

            viewModel.lookupVoter(voterId, aadhar)
        }

        binding.etAadhar.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                binding.btnVerify.performClick()
                true
            } else false
        }

        binding.tvRegister.setOnClickListener {
            startActivity(Intent(this, RegistrationActivity::class.java))
        }

        // --- DEV BYPASS ---
        // Double tap the logo/title to skip OTP if environment is blocking Firebase
        var lastClickTime = 0L
        binding.tvAppName.setOnClickListener {
            val currentTime = System.currentTimeMillis()
            if (currentTime - lastClickTime < 500) {
                Toast.makeText(this, "🛡 Dev Bypass: Skipping OTP", Toast.LENGTH_SHORT).show()
                val intent = Intent(this@LoginActivity, FingerprintActivity::class.java).apply {
                    putExtra(Constants.EXTRA_VOTER_ID, "DEV_TEST")
                    putExtra(Constants.EXTRA_VOTER_NAME, "Developer")
                }
                startActivity(intent)
            }
            lastClickTime = currentTime
        }
    }

    private fun observeState() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { uiState ->
                    when (uiState.state) {
                        AuthState.LOADING -> showLoading(true)
                        AuthState.FINGERPRINT_PENDING -> {
                            showLoading(false)
                            // Aadhaar matched, move straight to fingerprint
                            val intent = Intent(this@LoginActivity, FingerprintActivity::class.java).apply {
                                putExtra(Constants.EXTRA_VOTER_ID, uiState.voter?.voterId)
                                putExtra(Constants.EXTRA_VOTER_NAME, uiState.voter?.name)
                            }
                            startActivity(intent)
                        }
                        AuthState.VOTER_NOT_FOUND, AuthState.VOTER_BLOCKED, AuthState.VOTER_ALREADY_VOTED, AuthState.ERROR -> {
                            showLoading(false)
                            binding.tvStatus.text = uiState.message
                            binding.tvStatus.setTextColor(android.graphics.Color.parseColor("#CF6679")) // error color
                            binding.tvStatus.visibility = View.VISIBLE
                        }
                        else -> showLoading(false)
                    }
                }
            }
        }
    }

    private fun showLoading(show: Boolean) {
        binding.progressBar.visibility = if (show) View.VISIBLE else View.GONE
        binding.btnVerify.isEnabled = !show
    }
}
