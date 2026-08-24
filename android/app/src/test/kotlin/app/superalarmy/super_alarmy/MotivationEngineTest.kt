package app.superalarmy.super_alarmy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class MotivationEngineTest {
    private fun compose(reason: String, seconds: Long = 42) =
        MotivationEngine.compose(reason, 7, 0, seconds, Random(7))

    @Test
    fun `reconnait l intention derriere la raison`() {
        assertEquals(MotivationEngine.Intent.SPORT, MotivationEngine.detect("Courir avant le travail"))
        assertEquals(MotivationEngine.Intent.ETUDE, MotivationEngine.detect("Réviser mon concours"))
        assertEquals(MotivationEngine.Intent.PROCHES, MotivationEngine.detect("Emmener ma fille à l'école"))
        assertEquals(MotivationEngine.Intent.PROJET, MotivationEngine.detect("Écrire mon roman"))
        assertEquals(MotivationEngine.Intent.NEUTRE, MotivationEngine.detect("Parce que oui"))
    }

    @Test
    fun `reprend la raison de la personne`() {
        val message = compose("Courir avant le travail")
        assertTrue(message, message.contains("courir avant le travail"))
    }

    @Test
    fun `ne laisse jamais d emplacement vide`() {
        for (reason in listOf("", "   ", "Courir", "Réviser", "Ma fille", "Mon projet")) {
            val message = compose(reason)
            assertFalse(message, message.contains("{raison}"))
            assertTrue(message, message.length > 20)
        }
    }

    @Test
    fun `reste court et ponctue`() {
        for (seed in 1..40) {
            val message = MotivationEngine.compose("Courir avant le travail", 6, 30, 55, Random(seed))
            assertTrue(message, message.length <= 220)
            assertTrue(message, message.endsWith(".") || message.endsWith("!"))
        }
    }

    @Test
    fun `mentionne la duree seulement quand elle est parlante`() {
        val slow = MotivationEngine.compose("Courir", 7, 0, 4000, Random(3))
        assertFalse(slow, slow.contains("4000 secondes"))
    }

    @Test
    fun `compose un message different du precedent`() {
        val previous = MotivationEngine.compose("Faire du sport", 7, 0, 42, Random(11))
        val next = MotivationEngine.composeDistinct(
            "Faire du sport",
            7,
            0,
            42,
            previous,
            Random(11),
        )

        assertFalse(next, MotivationEngine.sameMessage(previous, next))
        assertTrue(next, next.contains("faire du sport"))
    }

    @Test
    fun `compare les messages sans tenir compte de la casse et ponctuation`() {
        assertTrue(MotivationEngine.sameMessage("Promesse tenue !", " promesse tenue "))
    }

    @Test
    fun `nettoie une reponse distante bavarde`() {
        val cleaned = RemoteMotivation.sanitize("  \"Bien joué.\n\nVous êtes debout.\"  ")
        assertEquals("Bien joué. Vous êtes debout.", cleaned)
    }

    @Test
    fun `tronque une reponse distante trop longue`() {
        val long = "Phrase courte. " + "mot ".repeat(200)
        val cleaned = RemoteMotivation.sanitize(long)!!
        assertTrue(cleaned, cleaned.length <= 240)
    }

    @Test
    fun `ignore une reponse distante illisible`() {
        assertEquals(null, RemoteMotivation.parse("pas du json"))
        assertEquals(null, RemoteMotivation.sanitize("   "))
    }
}
