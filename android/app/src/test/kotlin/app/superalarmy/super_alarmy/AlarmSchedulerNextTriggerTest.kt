package app.superalarmy.super_alarmy

import app.superalarmy.super_alarmy.bridge.NativeAlarmRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * La règle de reprise des déclenchements après effacement des alarmes système : redémarrage
 * (on conserve les instants futurs) et changement de fuseau ou d'heure (on recalcule les
 * récurrences sur l'heure locale choisie).
 */
class AlarmSchedulerNextTriggerTest {
    private val zone = ZoneId.of("Africa/Porto-Novo")

    @Test
    fun `sans rebase, un instant futur est conservé tel quel`() {
        val now = ZonedDateTime.of(2026, 9, 5, 9, 0, 0, 0, zone).toInstant().toEpochMilli()
        val trigger = ZonedDateTime.of(2026, 9, 7, 7, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(
            trigger,
            AlarmScheduler.nextTrigger(alarm(trigger, listOf(1)), now, rebaseRecurring = false, zone = zone),
        )
        assertEquals(
            trigger,
            AlarmScheduler.nextTrigger(alarm(trigger, emptyList()), now, rebaseRecurring = false, zone = zone),
        )
    }

    @Test
    fun `un ponctuel futur garde son instant même lors d'un rebase`() {
        val now = ZonedDateTime.of(2026, 9, 5, 9, 0, 0, 0, zone).toInstant().toEpochMilli()
        val trigger = ZonedDateTime.of(2026, 9, 6, 7, 0, 0, 0, zone).toInstant().toEpochMilli()
        // La date d'un ponctuel a été choisie autant que son heure : le changement de fuseau ne
        // la déplace pas, l'instant absolu reste la promesse tenue.
        assertEquals(
            trigger,
            AlarmScheduler.nextTrigger(alarm(trigger, emptyList()), now, rebaseRecurring = true, zone = zone),
        )
    }

    @Test
    fun `une récurrence future est recalculée sur l'heure locale lors d'un rebase`() {
        val now = ZonedDateTime.of(2026, 9, 5, 9, 0, 0, 0, zone).toInstant().toEpochMilli()
        // Programmé pour lundi 7 h dans l'ancienne zone ; le fuseau a glissé de cinq heures :
        // l'instant stocké correspond désormais à lundi 12 h locales. La règle « 7 h locales »
        // doit primer sur le timestamp.
        val stale = ZonedDateTime.of(2026, 9, 7, 12, 0, 0, 0, zone).toInstant().toEpochMilli()
        val expected = ZonedDateTime.of(2026, 9, 7, 7, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(
            stale,
            AlarmScheduler.nextTrigger(alarm(stale, listOf(1)), now, rebaseRecurring = false, zone = zone),
        )
        assertEquals(
            expected,
            AlarmScheduler.nextTrigger(alarm(stale, listOf(1)), now, rebaseRecurring = true, zone = zone),
        )
    }

    @Test
    fun `une récurrence passée retombe sur sa prochaine occurrence dans tous les cas`() {
        val now = ZonedDateTime.of(2026, 9, 5, 9, 0, 0, 0, zone).toInstant().toEpochMilli()
        val past = ZonedDateTime.of(2026, 9, 4, 7, 0, 0, 0, zone).toInstant().toEpochMilli()
        val expected = ZonedDateTime.of(2026, 9, 7, 7, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(
            expected,
            AlarmScheduler.nextTrigger(alarm(past, listOf(1)), now, rebaseRecurring = false, zone = zone),
        )
        assertEquals(
            expected,
            AlarmScheduler.nextTrigger(alarm(past, listOf(1)), now, rebaseRecurring = true, zone = zone),
        )
    }

    @Test
    fun `un enregistrement sans récurrence ni instant futur n'a plus de déclenchement`() {
        val now = ZonedDateTime.of(2026, 9, 5, 9, 0, 0, 0, zone).toInstant().toEpochMilli()
        val past = ZonedDateTime.of(2026, 9, 4, 7, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertNull(
            AlarmScheduler.nextTrigger(alarm(past, emptyList()), now, rebaseRecurring = false, zone = zone),
        )
        assertNull(
            AlarmScheduler.nextTrigger(alarm(past, emptyList()), now, rebaseRecurring = true, zone = zone),
        )
    }

    private fun alarm(triggerAtEpochMs: Long, weekdays: List<Long>) = NativeAlarmRecord(
        id = "test",
        triggerAtEpochMs = triggerAtEpochMs,
        lockAtEpochMs = 0,
        hour = 7,
        minute = 0,
        weekdays = weekdays,
        reason = "Test",
        referenceLabel = "Cuisine",
        skyFallbackDelayMinutes = 5,
        missionPlanJson = MissionPlanCodec.DEFAULT_JSON,
        soundPlanJson = "",
    )
}
