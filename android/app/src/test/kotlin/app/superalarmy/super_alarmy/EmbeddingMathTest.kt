package app.superalarmy.super_alarmy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EmbeddingMathTest {
    @Test
    fun `identical embeddings score one`() {
        val vector = floatArrayOf(0.2f, 0.5f, 0.1f, 0.8f)
        assertEquals(1.0, EmbeddingMath.cosine(vector, vector), 1e-6)
    }

    @Test
    fun `orthogonal embeddings score zero`() {
        assertEquals(
            0.0,
            EmbeddingMath.cosine(floatArrayOf(1f, 0f), floatArrayOf(0f, 1f)),
            1e-6,
        )
    }

    @Test
    fun `mismatched or empty embeddings never validate a mission`() {
        assertEquals(0.0, EmbeddingMath.cosine(floatArrayOf(1f, 0f), floatArrayOf(1f)), 1e-6)
        assertEquals(0.0, EmbeddingMath.cosine(floatArrayOf(), floatArrayOf()), 1e-6)
        assertEquals(
            0.0,
            EmbeddingMath.cosine(floatArrayOf(0f, 0f), floatArrayOf(1f, 1f)),
            1e-6,
        )
    }

    @Test
    fun `a close view scores above the default threshold`() {
        val reference = floatArrayOf(0.9f, 0.35f, 0.2f)
        val slightlyMoved = floatArrayOf(0.88f, 0.37f, 0.22f)
        assertTrue(EmbeddingMath.cosine(reference, slightlyMoved) > 0.78)
    }
}
