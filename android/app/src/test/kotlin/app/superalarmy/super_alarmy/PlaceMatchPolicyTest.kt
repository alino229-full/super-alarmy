package app.superalarmy.super_alarmy

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaceMatchPolicyTest {
    private val seuil = 0.72

    @Test
    fun `nextConsecutive avance quand le meilleur score atteint le seuil`() {
        assertEquals(1, PlaceMatchPolicy.nextConsecutive(0, 0.72, seuil))
        assertEquals(2, PlaceMatchPolicy.nextConsecutive(1, 0.95, seuil))
    }

    @Test
    fun `nextConsecutive remet la série à zéro dès qu'une frame manque le seuil`() {
        // Une fixation immobile doit suffire : aucune condition gyroscopique dans la remise à zéro.
        assertEquals(0, PlaceMatchPolicy.nextConsecutive(2, 0.71, seuil))
        assertEquals(0, PlaceMatchPolicy.nextConsecutive(0, -1.0, seuil))
    }

    @Test
    fun `prompt montre l'objet tant que la série n'a pas démarré`() {
        assertEquals(
            "Montrez la clé",
            PlaceMatchPolicy.prompt("la clé", consecutive = 0, lastScore = -1.0, threshold = seuil, required = 3),
        )
        assertEquals(
            "Montrez la clé",
            PlaceMatchPolicy.prompt(
                "la clé",
                consecutive = 0,
                lastScore = seuil - PlaceMatchPolicy.NEAR_MISS_DELTA - 0.01,
                threshold = seuil,
                required = 3,
            ),
        )
    }

    @Test
    fun `prompt signale le repère aperçu juste sous le seuil`() {
        assertEquals(
            "Repère aperçu · ne bougez plus",
            PlaceMatchPolicy.prompt(
                "la clé",
                consecutive = 0,
                lastScore = seuil - 0.01,
                threshold = seuil,
                required = 3,
            ),
        )
    }

    @Test
    fun `prompt n'annonce aucun compteur quand une seule frame suffit`() {
        // Réglage réel du réveil : la mission s'arrête à la première frame reconnue, il n'existe
        // donc pas de progression à afficher entre la consigne et l'accompli.
        assertEquals(
            "Repère aperçu · ne bougez plus",
            PlaceMatchPolicy.prompt("la clé", consecutive = 1, lastScore = 0.9, threshold = seuil, required = 1),
        )
        assertEquals(
            "Montrez la clé",
            PlaceMatchPolicy.prompt("la clé", consecutive = 0, lastScore = -1.0, threshold = seuil, required = 1),
        )
    }

    @Test
    fun `prompt affiche la progression dès que la série a démarré`() {
        assertEquals(
            "1 / 3",
            PlaceMatchPolicy.prompt("la clé", consecutive = 1, lastScore = 0.9, threshold = seuil, required = 3),
        )
        assertEquals(
            "3 / 3",
            PlaceMatchPolicy.prompt("la clé", consecutive = 3, lastScore = 0.8, threshold = seuil, required = 3),
        )
    }
}
