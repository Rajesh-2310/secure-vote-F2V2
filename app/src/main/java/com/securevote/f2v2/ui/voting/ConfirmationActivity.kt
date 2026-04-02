package com.securevote.f2v2.ui.voting

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.securevote.f2v2.databinding.ActivityConfirmationBinding
import com.securevote.f2v2.utils.Constants

class ConfirmationActivity : AppCompatActivity() {

    private lateinit var binding: ActivityConfirmationBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityConfirmationBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val voterName = intent.getStringExtra(Constants.EXTRA_VOTER_NAME) ?: "Voter"
        binding.tvThankYou.text = "Thank you, $voterName!"
        binding.tvMessage.text = "Your vote has been securely submitted.\nThis device cannot be used to vote again."

        // Play success animation
        binding.lottieSuccess.playAnimation()

        // No back navigation
        binding.btnExit.setOnClickListener {
            finishAffinity()
        }
    }

    override fun onBackPressed() {
        // Prevent navigating back from confirmation
        finishAffinity()
    }
}
