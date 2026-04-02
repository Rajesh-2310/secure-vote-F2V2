package com.securevote.f2v2.ui.registration

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Bundle
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.securevote.f2v2.databinding.ActivityRegistrationBinding
import com.securevote.f2v2.ml.FaceEmbeddingHelper
import com.securevote.f2v2.ui.auth.BiometricHelper
import com.securevote.f2v2.utils.ImageUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class RegistrationActivity : AppCompatActivity() {

    private lateinit var binding: ActivityRegistrationBinding
    private val viewModel: RegistrationViewModel by viewModels()

    private lateinit var cameraExecutor: ExecutorService
    private lateinit var faceEmbeddingHelper: FaceEmbeddingHelper
    private lateinit var biometricHelper: BiometricHelper
    private var capturedBitmap: Bitmap? = null
    private var biometricConfirmed = false

    private val requestCameraPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startCameraPreview()
        else binding.tvStatus.text = "Camera permission required to capture face."
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityRegistrationBinding.inflate(layoutInflater)
        setContentView(binding.root)

        cameraExecutor = Executors.newSingleThreadExecutor()
        faceEmbeddingHelper = FaceEmbeddingHelper(this)
        biometricHelper = BiometricHelper(this)

        observeState()
        setupButtons()

        if (hasCameraPermission()) startCameraPreview()
        else requestCameraPermission.launch(Manifest.permission.CAMERA)
    }

    private fun setupButtons() {
        // Capture face from camera preview
        binding.btnCaptureFace.setOnClickListener {
            captureCurrentFrame()
        }

        // Biometric confirmation step
        binding.btnConfirmBiometric.setOnClickListener {
            biometricHelper.authenticate(
                title = "Confirm Identity",
                subtitle = "Use your fingerprint to confirm registration",
                onSuccess = {
                    biometricConfirmed = true
                    binding.btnConfirmBiometric.text = "✅ Biometric Confirmed"
                    binding.btnConfirmBiometric.isEnabled = false
                },
                onError = { err -> binding.tvStatus.text = "Biometric error: $err" },
                onFailed = { binding.tvStatus.text = "Biometric confirmation failed. Try again." }
            )
        }

        // Submit registration
        binding.btnRegister.setOnClickListener {
            val name = binding.etName.text.toString().trim()
            val voterId = binding.etVoterId.text.toString().trim()
            val aadhar = binding.etAadhar.text.toString().trim()
            val dob = binding.etDob.text.toString().trim()
            val phone = binding.etPhone.text.toString().trim()

            when {
                name.isBlank() -> binding.tilName.error = "Name is required"
                voterId.isBlank() -> binding.tilVoterId.error = "Voter ID is required"
                aadhar.length != 12 -> binding.tilAadhar.error = "Enter valid 12-digit Aadhaar"
                dob.isBlank() -> binding.tilDob.error = "DOB is required"
                phone.length != 10 -> binding.tilPhone.error = "Enter valid 10-digit mobile"
                capturedBitmap == null -> binding.tvStatus.text = "Please capture your face first."
                !biometricConfirmed -> binding.tvStatus.text = "Please confirm biometric first."
                else -> {
                    binding.tilName.error = null
                    binding.tilVoterId.error = null
                    binding.tilAadhar.error = null
                    binding.tilDob.error = null
                    binding.tilPhone.error = null
                    viewModel.registerVoter(name, voterId, aadhar, dob, phone, capturedBitmap!!, faceEmbeddingHelper)
                }
            }
        }

        binding.btnBack.setOnClickListener { finish() }
    }

    private fun startCameraPreview() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()
            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(binding.cameraPreview.surfaceProvider)
            }
            try {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(this, CameraSelector.DEFAULT_FRONT_CAMERA, preview)
            } catch (e: Exception) { e.printStackTrace() }
        }, ContextCompat.getMainExecutor(this))
    }

    @androidx.camera.core.ExperimentalGetImage
    private fun captureCurrentFrame() {
        // Use an ImageCapture for a proper still
        val imageCaptureFuture = ProcessCameraProvider.getInstance(this)
        imageCaptureFuture.addListener({
            val cameraProvider = imageCaptureFuture.get()
            val imageCapture = ImageCapture.Builder().build()
            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(binding.cameraPreview.surfaceProvider)
            }
            try {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(this, CameraSelector.DEFAULT_FRONT_CAMERA, preview, imageCapture)

                imageCapture.takePicture(
                    ContextCompat.getMainExecutor(this),
                    object : ImageCapture.OnImageCapturedCallback() {
                        override fun onCaptureSuccess(image: ImageProxy) {
                            @androidx.camera.core.ExperimentalGetImage
                            val bitmap = ImageUtils.imageProxyToBitmap(image)
                            val flipped = ImageUtils.flipHorizontal(bitmap)
                            image.close()
                            capturedBitmap = flipped
                            binding.ivCapturedFace.setImageBitmap(flipped)
                            binding.ivCapturedFace.visibility = View.VISIBLE
                            viewModel.setFaceCaptured(flipped)
                        }
                        override fun onError(exception: ImageCaptureException) {
                            binding.tvStatus.text = "Capture error: ${exception.message}"
                        }
                    }
                )
            } catch (e: Exception) { e.printStackTrace() }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun observeState() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    binding.tvStatus.text = state.message
                    binding.tvStatus.visibility = if (state.message.isNotEmpty()) View.VISIBLE else View.GONE
                    binding.progressBar.visibility =
                        if (state.state == RegistrationState.LOADING) View.VISIBLE else View.GONE
                    binding.btnRegister.isEnabled = state.state != RegistrationState.LOADING

                    if (state.state == RegistrationState.SUCCESS) {
                        binding.btnRegister.isEnabled = false
                        binding.btnCaptureFace.isEnabled = false
                    }
                }
            }
        }
    }

    private fun hasCameraPermission() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    override fun onDestroy() {
        super.onDestroy()
        cameraExecutor.shutdown()
        faceEmbeddingHelper.close()
    }
}
