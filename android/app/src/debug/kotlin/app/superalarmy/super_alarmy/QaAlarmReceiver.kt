package app.superalarmy.super_alarmy

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import app.superalarmy.super_alarmy.bridge.NativeAlarmRecord

/** Point d'entrée réservé au build debug pour vérifier les activités de mission avec adb. */
class QaAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val now = System.currentTimeMillis()
        val alarmId = "qa-mission-chain"
        val plan = intent.getStringExtra(EXTRA_PLAN) ?: DEFAULT_PLAN
        AlarmStore(context).upsert(
            NativeAlarmRecord(
                id = alarmId,
                triggerAtEpochMs = now,
                lockAtEpochMs = now,
                hour = 7,
                minute = 0,
                weekdays = emptyList(),
                reason = "Tester une chaîne de réveil complète",
                referenceLabel = "",
                skyFallbackDelayMinutes = 5,
                missionPlanJson = plan,
                soundPlanJson = intent.getStringExtra(EXTRA_SOUND).orEmpty(),
            ),
        )
        ContextCompat.startForegroundService(
            context,
            Intent(context, AlarmService::class.java).apply {
                action = AlarmService.ACTION_START
                putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
                putExtra(AlarmService.EXTRA_SCHEDULED_AT, now)
            },
        )
    }

    companion object {
        private const val EXTRA_SOUND = "sound"
        private const val EXTRA_PLAN = "plan"
        private const val DEFAULT_PLAN =
            "[{\"kind\":\"math\",\"target\":1,\"difficulty\":1}," +
                "{\"kind\":\"shake\",\"target\":1,\"difficulty\":1}]"
    }
}
