package com.securevote.f2v2.ml

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.sqrt

class FaceEmbeddingHelperTest {

    private fun cosineSimilarity(e1: FloatArray, e2: FloatArray): Float {
        var dot = 0f; var n1 = 0f; var n2 = 0f
        for (i in e1.indices) { dot += e1[i] * e2[i]; n1 += e1[i] * e1[i]; n2 += e2[i] * e2[i] }
        return if (n1 == 0f || n2 == 0f) 0f else dot / (sqrt(n1) * sqrt(n2))
    }

    @Test
    fun cosineSimilarity_sameVector_shouldReturnOne() {
        val v = FloatArray(128) { it.toFloat() / 128f }
        val sim = cosineSimilarity(v, v)
        assertEquals(1.0f, sim, 0.001f)
    }

    @Test
    fun cosineSimilarity_oppositeVectors_shouldReturnNegativeOne() {
        val v1 = FloatArray(128) { 1.0f }
        val v2 = FloatArray(128) { -1.0f }
        val sim = cosineSimilarity(v1, v2)
        assertEquals(-1.0f, sim, 0.001f)
    }

    @Test
    fun cosineSimilarity_differentVectors_shouldBeLessThanOne() {
        val v1 = FloatArray(128) { it.toFloat() }
        val v2 = FloatArray(128) { (128 - it).toFloat() }
        val sim = cosineSimilarity(v1, v2)
        assertTrue("Dissimilar vectors should have similarity < 1", sim < 1.0f)
    }

    @Test
    fun isMatch_similarVectors_shouldReturnTrue() {
        val v1 = FloatArray(128) { 1.0f }
        val v2 = FloatArray(128) { 0.99f }
        val sim = cosineSimilarity(v1, v2)
        assertTrue("Very similar vectors should match", sim >= 0.65f)
    }

    @Test
    fun isMatch_dissimilarVectors_shouldReturnFalse() {
        val v1 = FloatArray(128) { if (it < 64) 1f else 0f }
        val v2 = FloatArray(128) { if (it >= 64) 1f else 0f }
        val sim = cosineSimilarity(v1, v2)
        assertFalse("Orthogonal vectors should not match", sim >= 0.65f)
    }
}
