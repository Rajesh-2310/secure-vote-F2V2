package com.securevote.f2v2.utils

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.YuvImage
import androidx.camera.core.ImageProxy
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer

object ImageUtils {

    /**
     * Resize a bitmap to the target width and height.
     */
    fun resizeBitmap(bitmap: Bitmap, width: Int, height: Int): Bitmap =
        Bitmap.createScaledBitmap(bitmap, width, height, true)

    /**
     * Crop a sub-region from a bitmap using a bounding rect (clamped to image bounds).
     */
    fun cropBitmap(bitmap: Bitmap, rect: Rect): Bitmap {
        val safeLeft = rect.left.coerceIn(0, bitmap.width - 1)
        val safeTop = rect.top.coerceIn(0, bitmap.height - 1)
        val safeRight = rect.right.coerceIn(safeLeft + 1, bitmap.width)
        val safeBottom = rect.bottom.coerceIn(safeTop + 1, bitmap.height)
        return Bitmap.createBitmap(
            bitmap,
            safeLeft,
            safeTop,
            safeRight - safeLeft,
            safeBottom - safeTop
        )
    }

    /**
     * Normalize pixel values from [0, 255] to [-1, 1] for FaceNet.
     * Returns a float array of size [width * height * 3].
     */
    fun normalizeForFaceNet(bitmap: Bitmap): FloatArray {
        val resized = resizeBitmap(bitmap, Constants.FACENET_INPUT_SIZE, Constants.FACENET_INPUT_SIZE)
        val floatArray = FloatArray(Constants.FACENET_INPUT_SIZE * Constants.FACENET_INPUT_SIZE * 3)
        var idx = 0
        for (y in 0 until resized.height) {
            for (x in 0 until resized.width) {
                val pixel = resized.getPixel(x, y)
                floatArray[idx++] = ((pixel shr 16 and 0xFF) - 128f) / 128f  // R
                floatArray[idx++] = ((pixel shr 8 and 0xFF) - 128f) / 128f   // G
                floatArray[idx++] = ((pixel and 0xFF) - 128f) / 128f          // B
            }
        }
        return floatArray
    }

    /**
     * Convert an ImageProxy (YUV_420_888) to a Bitmap, with optional rotation.
     */
    fun imageProxyToBitmap(imageProxy: ImageProxy): Bitmap {
        val bitmap = if (imageProxy.format == 256) { // ImageFormat.JPEG == 256
            val buffer = imageProxy.planes[0].buffer
            val bytes = ByteArray(buffer.remaining())
            buffer.get(bytes)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } else {
            val yBuffer: ByteBuffer = imageProxy.planes[0].buffer
            val uBuffer: ByteBuffer = imageProxy.planes[1].buffer
            val vBuffer: ByteBuffer = imageProxy.planes[2].buffer

            val ySize = yBuffer.remaining()
            val uSize = uBuffer.remaining()
            val vSize = vBuffer.remaining()

            val nv21 = ByteArray(ySize + uSize + vSize)
            yBuffer.get(nv21, 0, ySize)
            vBuffer.get(nv21, ySize, vSize)
            uBuffer.get(nv21, ySize + vSize, uSize)

            val yuvImage = YuvImage(nv21, ImageFormat.NV21, imageProxy.width, imageProxy.height, null)
            val out = ByteArrayOutputStream()
            yuvImage.compressToJpeg(Rect(0, 0, imageProxy.width, imageProxy.height), 90, out)
            val rawBytes = out.toByteArray()
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size)
        }

        // Rotate to match display orientation
        val rotationDegrees = imageProxy.imageInfo.rotationDegrees
        return if (rotationDegrees != 0) {
            val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        } else {
            bitmap
        }
    }

    /**
     * Mirror bitmap horizontally (for front-camera preview).
     */
    fun flipHorizontal(bitmap: Bitmap): Bitmap {
        val matrix = Matrix().apply { preScale(-1f, 1f) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }
}
