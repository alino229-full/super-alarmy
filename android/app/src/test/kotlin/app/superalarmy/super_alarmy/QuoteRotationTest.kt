package app.superalarmy.super_alarmy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** La règle demandée : aucune citation ne revient avant au moins trente jours. */
class QuoteRotationTest {
    private val random = Random(7)

    /** Rejoue [days] matins et rend la suite des index servis. */
    private fun play(days: Int, total: Int, gap: Int = QuoteRotation.MINIMUM_GAP_DAYS): List<Int> {
        var recent = emptyList<Int>()
        val served = mutableListOf<Int>()
        repeat(days) {
            val index = QuoteRotation.next(total, recent, gap, random)
            served += index
            recent = QuoteRotation.remember(recent, index, total, gap)
        }
        return served
    }

    @Test
    fun `la base embarquee depasse le minimum demande`() {
        assertTrue(
            "citations : ${MorningQuotes.all.size}",
            MorningQuotes.all.size >= MorningQuotes.MINIMUM_SIZE,
        )
    }

    @Test
    fun `aucune citation ne se repete avant trente jours`() {
        val served = play(days = 400, total = MorningQuotes.all.size)
        for (day in served.indices) {
            val window = served.subList(
                maxOf(0, day - QuoteRotation.MINIMUM_GAP_DAYS),
                day,
            )
            assertTrue(
                "jour $day : l'index ${served[day]} est déjà passé dans les 30 derniers",
                served[day] !in window,
            )
        }
    }

    @Test
    fun `un cycle complet passe par toutes les citations`() {
        val total = 40
        val served = play(days = total, total = total)
        assertEquals(total, served.toSet().size)
    }

    @Test
    fun `deux cycles ne se recouvrent pas sur la garde`() {
        val total = 40
        val gap = 10
        val served = play(days = total * 2, total = total, gap = gap)
        for (day in gap until served.size) {
            val window = served.subList(day - gap, day)
            assertTrue("jour $day", served[day] !in window)
        }
    }

    @Test
    fun `une base plus courte que la garde reste utilisable`() {
        // Cas dégénéré : cinq citations, garde de trente jours. Le réveil doit tout de même
        // afficher quelque chose, en écartant simplement les plus récentes.
        val served = play(days = 50, total = 5)
        assertEquals(50, served.size)
        for (day in 1 until served.size) {
            assertTrue("jour $day", served[day] != served[day - 1])
        }
    }

    @Test
    fun `une base vide ne fait pas tomber le reveil`() {
        assertEquals(0, QuoteRotation.next(total = 0, recent = emptyList(), random = random))
    }
}
