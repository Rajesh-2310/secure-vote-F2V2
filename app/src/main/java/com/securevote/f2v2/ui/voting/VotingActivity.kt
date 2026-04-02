package com.securevote.f2v2.ui.voting

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.securevote.f2v2.databinding.ActivityVotingBinding
import com.securevote.f2v2.utils.Constants
import kotlinx.coroutines.launch

class VotingActivity : AppCompatActivity() {

    private lateinit var binding: ActivityVotingBinding
    private val viewModel: VotingViewModel by viewModels()
    private lateinit var candidateAdapter: CandidateAdapter
    private var voterId: String = ""
    private var voterName: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityVotingBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val sessionToken = intent.getStringExtra("SESSION_TOKEN") ?: ""
        voterId = com.securevote.f2v2.utils.SessionManager.validateAndConsumeToken(sessionToken) ?: ""
        voterName = intent.getStringExtra(Constants.EXTRA_VOTER_NAME) ?: ""

        if (voterId.isEmpty()) {
            binding.tvGreeting.text = "Session Expired or Invalid"
            binding.tvStatus.text = "Your voting session is no longer valid. Please authenticate again."
            binding.tvStatus.visibility = View.VISIBLE
            binding.btnSubmitVote.isEnabled = false
            return
        }

        binding.tvGreeting.text = "Welcome, $voterName\nCast your vote"

        setupRecyclerView()
        observeState()
        viewModel.loadCandidates()

        binding.btnSubmitVote.setOnClickListener {
            viewModel.submitVote(voterId)
        }
    }

    private fun setupRecyclerView() {
        candidateAdapter = CandidateAdapter { candidate ->
            viewModel.selectCandidate(candidate.id)
        }
        binding.rvCandidates.apply {
            layoutManager = LinearLayoutManager(this@VotingActivity)
            adapter = candidateAdapter
        }
    }

    private fun observeState() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    binding.progressBar.visibility =
                        if (state.state == VotingState.LOADING_CANDIDATES || state.state == VotingState.SUBMITTING)
                            View.VISIBLE else View.GONE

                    if (state.message.isNotEmpty()) {
                        binding.tvStatus.text = state.message
                        binding.tvStatus.visibility = View.VISIBLE
                    }

                    candidateAdapter.submitList(state.candidates)
                    candidateAdapter.setSelectedId(state.selectedCandidateId)
                    binding.btnSubmitVote.isEnabled =
                        state.selectedCandidateId != null && state.state == VotingState.CANDIDATES_LOADED

                    when (state.state) {
                        VotingState.VOTE_SUBMITTED -> navigateToConfirmation()
                        VotingState.ALREADY_VOTED -> {
                            binding.btnSubmitVote.isEnabled = false
                        }
                        else -> {}
                    }
                }
            }
        }
    }

    private fun navigateToConfirmation() {
        val intent = Intent(this, ConfirmationActivity::class.java).apply {
            putExtra(Constants.EXTRA_VOTER_NAME, voterName)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        startActivity(intent)
        finish()
    }

    override fun onBackPressed() {
        // Prevent going back after reaching voting screen
        // (voter is authenticated — should finish, not go back to auth)
        finishAffinity()
    }
}
