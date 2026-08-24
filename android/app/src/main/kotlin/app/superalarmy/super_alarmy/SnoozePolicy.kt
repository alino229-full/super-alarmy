package app.superalarmy.super_alarmy

import android.content.Context
import android.content.Intent

/**
 * Règles du report de sonnerie.
 *
 * Le report reste borné par le réglage du réveil : au-delà, le bouton disparaît et seule la
 * mission met fin à la sonnerie.
 */
object SnoozePolicy {
    fun remaining(context: Context, alarmId: String): Int {
        val plan = AlarmSoundPlan.decode(AlarmStore(context).get(alarmId)?.soundPlanJson)
        if (!plan.snoozeEnabled) return 0
        val used = AlarmSession.snoozeCount(context, alarmId)
        return (plan.snoozeMaxRepeats - used).coerceAtLeast(0)
    }

    fun minutes(context: Context, alarmId: String): Int =
        AlarmSoundPlan.decode(AlarmStore(context).get(alarmId)?.soundPlanJson).snoozeMinutes

    fun request(context: Context, alarmId: String) {
        runCatching {
            context.startService(
                Intent(context, AlarmService::class.java).apply {
                    action = AlarmService.ACTION_SNOOZE
                    putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
                },
            )
        }
    }
}
