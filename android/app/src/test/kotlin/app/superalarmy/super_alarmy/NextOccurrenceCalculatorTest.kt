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
