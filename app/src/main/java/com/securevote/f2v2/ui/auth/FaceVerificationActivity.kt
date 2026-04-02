package com.securevote.f2v2.ui.auth

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.annotation.OptIn
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.securevote.f2v2.databinding.ActivityFaceVerificationBinding
import com.securevote.f2v2.ml.FaceEmbeddingHelper
import com.securevote.f2v2.ml.LivenessDetector
import com.securevote.f2v2.ml.LivenessState
import com.securevote.f2v2.ui.voting.VotingActivity
import com.securevote.f2v2.utils.Constants
import com.securevote.f2v2.utils.EncryptionUtil
import com.securevote.f2v2.utils.ImageUtils
import kotlinx.coroutines.*
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class FaceVerificationActivity : AppCompatActivity() {

    private lateinit var binding: ActivityFaceVerificationBinding
    private val viewModel: AuthViewModel by viewModels()

    private lateinit var cameraExecutor: ExecutorService
    private lateinit var faceEmbeddingHelper: FaceEmbeddingHelper
    private val livenessDetector = LivenessDetector()

    private var voterId: String = ""
    private var voterName: String = ""
    private var encryptedEmbeddingStored: String = ""

    private var isProcessingFrame = false
    private var verificationDone = false
    private var matchCounter = 0
    private val CONSECUTIVE_MATCHES_REQUIRED = 3

    // ML Kit requires coroutines — await() under the hood
    private val verificationScope = CoroutineScope(Dispatchers.Default + SupervisorJob())

    private val requestCameraPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startCamera()
        else {
            binding.tvStatus.text = "Camera permission denied. Cannot verify face."
            binding.tvStatus.visibility = View.VISIBLE
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityFaceVerificationBinding.inflate(layoutInflater)
        setContentView(binding.root)

        voterId = intent.getStringExtra(Constants.EXTRA_VOTER_ID) ?: ""
        voterName = intent.getStringExtra(Constants.EXTRA_VOTER_NAME) ?: ""
        binding.tvTitle.text = "Hello, $voterName — Face Scan"

        cameraExecutor = Executors.newSingleThreadExecutor()
        faceEmbeddingHelper = FaceEmbeddingHelper(this)

        observeAuth()
        viewModel.loadVoter(voterId)

        if (hasCameraPermission()) startCamera()
        else requestCameraPermission.launch(Manifest.permission.CAMERA)
    }

    private fun observeAuth() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { uiState ->
                    binding.tvStatus.text = uiState.message
                    binding.tvStatus.visibility = if (uiState.message.isNotEmpty()) View.VISIBLE else View.GONE

                    if (uiState.voter != null && encryptedEmbeddingStored.isEmpty()) {
                        encryptedEmbeddingStored = uiState.voter.faceEmbeddingEncrypted
                    }

                    when (uiState.state) {
                        AuthState.AUTH_COMPLETE -> {
                            val token = com.securevote.f2v2.utils.SessionManager.generateToken(voterId)
                            verificationDone = true
                            startActivity(
                                Intent(this@FaceVerificationActivity, VotingActivity::class.java).apply {
                                    putExtra("SESSION_TOKEN", token)
                                    putExtra(Constants.EXTRA_VOTER_NAME, voterName)
                                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                                }
                            )
                            finish()
                        }
                        AuthState.FACE_FAILED, AuthState.LIVENESS_FAILED -> {
                            verificationDone = false
                            livenessDetector.reset()
                        }
                        AuthState.VOTER_BLOCKED -> verificationDone = true
                        else -> {}
                    }
                }
            }
        }
    }

    @OptIn(ExperimentalGetImage::class)
    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()

            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(binding.cameraPreview.surfaceProvider)
            }

            val imageAnalyzer = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
                .also { it.setAnalyzer(cameraExecutor, ::analyzeFrame) }

            try {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    this,
                    CameraSelector.DEFAULT_FRONT_CAMERA,
                    preview,
                    imageAnalyzer
                )
            } catch (e: Exception) { e.printStackTrace() }
        }, ContextCompat.getMainExecutor(this))
    }

    @androidx.camera.core.ExperimentalGetImage
    private fun analyzeFrame(imageProxy: ImageProxy) {
        if (isProcessingFrame || verificationDone || encryptedEmbeddingStored.isEmpty()) {
            imageProxy.close()
            return
        }

        isProcessingFrame = true
        val bitmap = ImageUtils.imageProxyToBitmap(imageProxy)
        imageProxy.close()

        verificationScope.launch {
            try {
                // ── Step 1: ML Kit detects face + eye-open probabilities ──────
                val mlKitResult = faceEmbeddingHelper.detectFaceWithLiveness(bitmap)

                if (mlKitResult == null) {
                    withContext(Dispatchers.Main) {
                        binding.tvStatus.text = "No face detected — center your face."
                        binding.tvStatus.visibility = View.VISIBLE
                    }
                    isProcessingFrame = false
                    return@launch
                }

                // ── Step 2: Liveness check (ML Kit eye-open probability) ──────
                val livenessResult = livenessDetector.processMLKitFrame(mlKitResult)

                // ── Step 3: FaceNet embedding on cropped face ─────────────────
                val cropped = faceEmbeddingHelper.cropFace(bitmap, mlKitResult)
                val liveEmbedding = faceEmbeddingHelper.generateEmbeddingFromCrop(cropped)

                // ── Step 4: Compare with stored encrypted embedding ───────────
                val storedJson = EncryptionUtil.decrypt(encryptedEmbeddingStored)
                val storedEmbedding = faceEmbeddingHelper.stringToEmbedding(storedJson)
                val similarity = faceEmbeddingHelper.cosineSimilarity(liveEmbedding, storedEmbedding)
                val isMatch = similarity >= Constants.FACE_MATCH_THRESHOLD

                withContext(Dispatchers.Main) {
                    val pct = "%.1f".format(similarity * 100)
                    
                    if (livenessResult == LivenessState.PASSED && isMatch) {
                        matchCounter++
                    } else {
                        matchCounter = 0 // Must be consecutive
                    }

                    binding.tvConfidence.text = "Match: $pct% (${matchCounter}/$CONSECUTIVE_MATCHES_REQUIRED)  |  ${livenessResult.name}"
                    binding.tvConfidence.visibility = View.VISIBLE

                    when {
                        livenessResult == LivenessState.FAILED -> {
                            viewModel.onLivenessFailed()
                            verificationDone = true
                        }
                        matchCounter >= CONSECUTIVE_MATCHES_REQUIRED -> {
                            viewModel.onFaceVerificationSuccess(similarity * 100)
                            verificationDone = true
                        }
                        livenessResult == LivenessState.PASSED && !isMatch && !verificationDone -> {
                            // Only fail if it's consistently failing (e.g. after a timeout)
                            // or just wait for more frames. For now, let it retry until timeout.
                            binding.tvStatus.text = "Keep steady... Match $pct% below threshold."
                        }
                        else -> {
                            // Still collecting blink frames or waiting for matches
                            val eyePct = "%.0f".format(mlKitResult.avgEyeOpenProb * 100)
                            binding.tvStatus.text = "Scanning… eye openness: $eyePct%  |  Please blink."
                        }
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    binding.tvStatus.text = "Scan error: ${e.message}"
                    binding.tvStatus.visibility = View.VISIBLE
                }
            } finally {
                isProcessingFrame = false
            }
        }
    }

    private fun hasCameraPermission() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    override fun onDestroy() {
        super.onDestroy()
        verificationScope.cancel()
        cameraExecutor.shutdown()
        faceEmbeddingHelper.close()
    }
}
