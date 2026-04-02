package com.securevote.f2v2.ml

import android.content.Context
import android.graphics.Bitmap
import com.securevote.f2v2.utils.Constants
import com.securevote.f2v2.utils.ImageUtils
import org.tensorflow.lite.Interpreter
import org.tensorflow.lite.support.common.FileUtil
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * FaceNet TFLite wrapper.
 *
 * Input:  [1, 160, 160, 3] float32, normalized to [-1, 1]
 * Output: [1, 128]          float32 face embedding
 *
 * Place `facenet.tflite` in app/src/main/assets/
 */
class FaceNetModel(context: Context) {

    private val interpreter: Interpreter by lazy {
        val model = FileUtil.loadMappedFile(context, Constants.FACENET_MODEL_FILE)
        Interpreter(model, Interpreter.Options().apply { numThreads = 4 })
    }

    /**
     * Generate a 128-dimensional embedding for the given face bitmap.
     * The bitmap will be resized and normalized internally.
     */
    fun generateEmbedding(faceBitmap: Bitmap): FloatArray {
        val normalizedInput = ImageUtils.normalizeForFaceNet(faceBitmap)
        val inputBuffer = normalizedToBuffer(normalizedInput)

        // Output buffer: [1, 128]
        val output = Array(1) { FloatArray(Constants.FACE_EMBEDDING_SIZE) }
        interpreter.run(inputBuffer, output)
        return output[0]
    }

    private fun normalizedToBuffer(floatArray: FloatArray): ByteBuffer {
        val buffer = ByteBuffer.allocateDirect(floatArray.size * 4).apply {
            order(ByteOrder.nativeOrder())
        }
        for (f in floatArray) buffer.putFloat(f)
        buffer.rewind()
        return buffer
    }

    fun close() {
        try { interpreter.close() } catch (_: Exception) {}
    }
}
