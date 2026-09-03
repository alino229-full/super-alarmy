package app.superalarmy.super_alarmy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Le seuil de reconnaissance du repère.
 *
 * Retour de terrain à l'origine de ces cas : un haltère enrôlé sous plusieurs angles, déplacé de
 * quelques dizaines de centimètres sur la même table, n'était plus jamais reconnu.
 */
class ReferenceThresholdTest {
    private fun vector(vararg values: Float) = floatArrayOf(*values)

    /** Deux vecteurs dont la similarité cosinus vaut approximativement la valeur demandée. */
    private fun pairWithSimilarity(similarity: Float): List<FloatArray> {
        val angle = Math.acos(similarity.toDouble())
        return listOf(
            vector(1f, 0f),
            vector(Math.cos(angle).toFloat(), Math.sin(angle).toFloat()),
        )
    }

    @Test
    fun `un enrolement soigne ne durcit jamais la barre`() {
        // Le défaut corrigé : des vues quasi identiques poussaient le seuil vers 0,86.
        val threshold = ReferenceThreshold.forEmbeddings(pairWithSimilarity(0.97f))
        assertEquals(ReferenceThreshold.BASE, threshold, 1e-6)
    }

    @Test
    fun `des vues tres differentes assouplissent la barre`() {
        val threshold = ReferenceThreshold.forEmbeddings(pairWithSimilarity(0.60f))
        assertTrue("seuil : $threshold", threshold < ReferenceThreshold.BASE)
        assertTrue("seuil : $threshold", threshold >= ReferenceThreshold.MINIMUM)
    }

    @Test
    fun `le seuil ne descend jamais sous son plancher`() {
        val threshold = ReferenceThreshold.forEmbeddings(pairWithSimilarity(0.10f))
        assertEquals(ReferenceThreshold.MINIMUM, threshold, 1e-6)
    }

    @Test
    fun `une seule vue retombe sur le seuil de base`() {
        assertEquals(
            ReferenceThreshold.BASE,
            ReferenceThreshold.forEmbeddings(listOf(vector(1f, 0f))),
            1e-6,
        )
        assertEquals(
            ReferenceThreshold.BASE,
            ReferenceThreshold.forEmbeddings(emptyList()),
            1e-6,
        )
    }

    @Test
    fun `le seuil reste atteignable par un objet deplace`() {
        // Un même objet vu ailleurs sur la table tombe typiquement entre 0,65 et 0,80 :
        // la barre doit rester en dessous, sans quoi la mission est insoluble.
        assertTrue(ReferenceThreshold.BASE < 0.65)
    }
}
