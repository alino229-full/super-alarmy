package app.superalarmy.super_alarmy

import app.superalarmy.super_alarmy.bridge.NativeAlarmRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class NextOccurrenceCalculatorTest {
    private val zone = ZoneId.of("Africa/Porto-Novo")

    @Test
    fun `moves a weekday alarm to the next selected day`() {
        val after = ZonedDateTime.of(2026, 8, 24, 7, 0, 0, 0, zone).toInstant().toEpochMilli()
        val record = alarm(hour = 6, minute = 30, weekdays = listOf(1, 3))
        val actual = NextOccurrenceCalculator.compute(record, after, zone)
        val expected = ZonedDateTime.of(2026, 8, 26, 6, 30, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(expected, actual)
    }

    @Test
    fun `uses the provided timezone after a timezone change`() {
        val paris = ZoneId.of("Europe/Paris")
        val after = ZonedDateTime.of(2026, 10, 24, 23, 0, 0, 0, paris).toInstant().toEpochMilli()
        val record = alarm(hour = 7, minute = 15, weekdays = listOf(7))
        val actual = NextOccurrenceCalculator.compute(record, after, paris)
        val expected = ZonedDateTime.of(2026, 10, 25, 7, 15, 0, 0, paris).toInstant().toEpochMilli()
        assertEquals(expected, actual)
    }

    @Test
    fun `une heure hors bornes ne lève pas d'exception`() {
        // `withHour` lève `DateTimeException` au-delà de 23, et cette fonction est appelée au
        // démarrage du téléphone comme à l'instant de sonner : une donnée abîmée doit coûter un
        // réveil, jamais le processus entier.
        assertNull(NextOccurrenceCalculator.compute(alarm(25, 0, listOf(1)), 0, zone))
        assertNull(NextOccurrenceCalculator.compute(alarm(-1, 0, listOf(1)), 0, zone))
        assertNull(NextOccurrenceCalculator.compute(alarm(7, 60, listOf(1)), 0, zone))
    }

    @Test
    fun `un jour de semaine hors bornes est ignoré`() {
        val after = ZonedDateTime.of(2026, 8, 24, 7, 0, 0, 0, zone).toInstant().toEpochMilli()
        // 9 n'existe pas : sans filtrage, la boucle s'épuisait sans jamais trouver de candidat.
        assertNull(NextOccurrenceCalculator.compute(alarm(6, 30, listOf(9)), after, zone))
        // Un jour valide accompagné d'un jour absurde reste honoré.
        val actual = NextOccurrenceCalculator.compute(alarm(6, 30, listOf(9, 3)), after, zone)
        val expected = ZonedDateTime.of(2026, 8, 26, 6, 30, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(expected, actual)
    }

    @Test
    fun `un dimanche sans 2h30 ne décale pas le réveil du lundi`() {
        val paris = ZoneId.of("Europe/Paris")
        val after = ZonedDateTime.of(2026, 3, 29, 8, 0, 0, 0, paris)
        val monday = ZonedDateTime.of(2026, 3, 30, 2, 30, 0, 0, paris)
        assertEquals(
            monday.toInstant().toEpochMilli(),
            NextOccurrenceCalculator.compute(alarm(2, 30, listOf(1)), after.toInstant().toEpochMilli(), paris),
        )
    }

    @Test
    fun `a one shot alarm has no native recurrence`() {
        assertNull(NextOccurrenceCalculator.compute(alarm(7, 0, emptyList()), 0, zone))
    }

    private fun alarm(hour: Long, minute: Long, weekdays: List<Long>) = NativeAlarmRecord(
        id = "test",
        triggerAtEpochMs = 0,
        lockAtEpochMs = 0,
        hour = hour,
        minute = minute,
        weekdays = weekdays,
        reason = "Test",
        referenceLabel = "Cuisine",
        skyFallbackDelayMinutes = 5,
        missionPlanJson = MissionPlanCodec.DEFAULT_JSON,
        soundPlanJson = "",
    )
}
