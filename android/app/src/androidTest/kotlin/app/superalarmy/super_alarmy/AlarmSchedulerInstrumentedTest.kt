package app.superalarmy.super_alarmy

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Intent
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
        MissionReferenceStore.get(context).clear(alarmId)
        scheduler.cancel(alarmId)
        scheduler.cancel(otherAlarmId)
    }

    @Test
    fun countsCapturesIndependentlyOfCropsAndKeepsFirstThumbnail() {
        val store = MissionReferenceStore.get(context)
        store.clear(alarmId)
        val crops = listOf(floatArrayOf(1f, 0f), floatArrayOf(0.9f, 0.1f))
        repeat(5) { index ->
            store.appendCapture(alarmId, crops, byteArrayOf(index.toByte()))
            assertEquals(index + 1, store.count(alarmId))
            assertEquals((index + 1) * 2, store.read(alarmId).embeddings.size)
            assertEquals(0, store.getThumbnailJpeg(alarmId)!!.single().toInt())
        }
    }

    @Test
    fun restoresAndCancelsBothTheAlarmAndItsSnooze() {
        val manager = context.getSystemService(AlarmManager::class.java)
        val trigger = System.currentTimeMillis() + 600_000L
        val snooze = trigger - 300_000L
        scheduler.schedule(record(alarmId, trigger))
        assertTrue(scheduler.scheduleSnooze(alarmId, snooze, trigger - 900_000L))
        fun pending(id: String) = PendingIntent.getBroadcast(
            context, AlarmScheduler.requestCodeFor(context, id),
            Intent(context, AlarmReceiver::class.java).apply { action = AlarmScheduler.ACTION_FIRE },
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        val snoozeId = "$alarmId#snooze"
        // Simule la perte des deux programmations Android, en gardant les données locales.
        for (id in listOf(alarmId, snoozeId)) {
            val operation = requireNotNull(pending(id))
            manager.cancel(operation)
            operation.cancel()
        }
        scheduler.rescheduleAll()
        assertNotNull(pending(alarmId))
        val restored = requireNotNull(pending(snoozeId))
        assertEquals(snooze, manager.nextAlarmClock?.triggerTime)
        scheduler.cancel(alarmId)
        assertTrue(restored.runCatching { send() }.exceptionOrNull() is PendingIntent.CanceledException)
        assertEquals(null, AlarmCycle.pendingSnoozeAlarmId(context))
    }

    @Test
    fun rearmingMovesTheLockAndKeepsTheSelectedDays() {
        val original = record(alarmId, System.currentTimeMillis() - 1_000L)
            .copy(weekdays = (1L..7L).toList())
        val next = requireNotNull(scheduler.scheduleNextAfterFire(original))
        assertEquals(original.weekdays, next.weekdays)
        assertEquals(60_000L, next.triggerAtEpochMs - next.lockAtEpochMs)
        assertEquals(next.triggerAtEpochMs, AlarmStore(context).get(alarmId)?.triggerAtEpochMs)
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
        AlarmStore(context).upsert(record(alarmId, trigger))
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
