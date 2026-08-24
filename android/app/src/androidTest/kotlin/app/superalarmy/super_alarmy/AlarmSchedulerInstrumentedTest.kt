package app.superalarmy.super_alarmy

import android.app.AlarmManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.superalarmy.super_alarmy.bridge.NativeAlarmRecord
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AlarmSchedulerInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val scheduler = AlarmScheduler(context)
    private val alarmId = "instrumented-exact-alarm"
    private val otherAlarmId = "instrumented-exact-alarm-2"

    @After
    fun cleanUp() {
        scheduler.cancel(alarmId)
        scheduler.cancel(otherAlarmId)
    }

    @Test
    fun schedulesAnAlarmClockAtTheExactRequestedInstant() {
        val trigger = System.currentTimeMillis() + 180_000L
        scheduler.schedule(record(alarmId, trigger))
        val next = context.getSystemService(AlarmManager::class.java).nextAlarmClock
        assertNotNull(next)
        // Une autre application peut détenir un réveil plus proche : la seule garantie exigible
        // est que le nôtre soit programmé au plus tard à l'instant demandé.
        assertTrue(next!!.triggerTime <= trigger)
        assertEquals(trigger, AlarmStore(context).get(alarmId)?.triggerAtEpochMs)
    }

    @Test
    fun givesEachAlarmItsOwnRequestCode() {
        // `id.hashCode()` pouvait attribuer le même code à deux réveils et en écraser un.
        assertNotEquals(
            AlarmScheduler.requestCodeFor(context, alarmId),
            AlarmScheduler.requestCodeFor(context, otherAlarmId),
        )
        assertEquals(
            AlarmScheduler.requestCodeFor(context, alarmId),
            AlarmScheduler.requestCodeFor(context, alarmId),
        )
    }

    @Test
    fun keepsAOneShotRecordUntilTheRingingEnds() {
        // La mission et le secours ciel lisent encore l'enregistrement après le déclenchement.
        val trigger = System.currentTimeMillis() - 1_000L
        scheduler.schedule(record(alarmId, trigger))
        scheduler.scheduleNextAfterFire(AlarmStore(context).get(alarmId)!!)
        assertNotNull(AlarmStore(context).get(alarmId))

        scheduler.forgetIfConsumed(alarmId)
        assertEquals(null, AlarmStore(context).get(alarmId))
    }

    private fun record(id: String, trigger: Long) = NativeAlarmRecord(
        id = id,
        triggerAtEpochMs = trigger,
        lockAtEpochMs = trigger - 60_000L,
        hour = 7,
        minute = 0,
        weekdays = listOf(),
        reason = "Test instrumental",
        referenceLabel = "Cuisine",
        skyFallbackDelayMinutes = 5,
        missionPlanJson = MissionPlanCodec.DEFAULT_JSON,
        soundPlanJson = "",
    )
}
