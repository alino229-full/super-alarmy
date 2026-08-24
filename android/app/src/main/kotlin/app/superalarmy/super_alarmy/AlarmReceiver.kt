package app.superalarmy.super_alarmy

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import app.superalarmy.super_alarmy.bridge.NativeAlarmEvent
import app.superalarmy.super_alarmy.bridge.NativeAlarmState

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_ID) ?: return
        val record = AlarmStore(context).get(id) ?: return

        // Le service émet lui-même l'événement `RINGING` : il connaît l'heure réelle de départ,
        // l'heure prévue et la durée, indispensables à un historique juste.
        val serviceIntent = Intent(context, AlarmService::class.java).apply {
            action = AlarmService.ACTION_START
            putExtra(AlarmScheduler.EXTRA_ALARM_ID, id)
            putExtra(AlarmService.EXTRA_SCHEDULED_AT, record.triggerAtEpochMs)
        }
        ContextCompat.startForegroundService(context, serviceIntent)

        // Réarme uniquement les réveils récurrents ; le réveil ponctuel garde son enregistrement
        // jusqu'à l'arrêt de la sonnerie, sans quoi la mission et le secours ciel perdent leur
        // contexte.
        AlarmScheduler(context).scheduleNextAfterFire(record)

        // Sans cette annonce, la base locale gardait l'heure déjà passée et l'accueil affichait
        // un réveil récurrent au mauvais horaire jusqu'à sa prochaine modification.
        AlarmStore(context).get(id)
            ?.takeIf { it.triggerAtEpochMs > record.triggerAtEpochMs }
            ?.let { updated ->
                AlarmEventBridge.send(
                    NativeAlarmEvent(
                        alarmId = id,
                        state = NativeAlarmState.SCHEDULED,
                        occurredAtEpochMs = System.currentTimeMillis(),
                        scheduledAtEpochMs = updated.triggerAtEpochMs,
                        startedAtEpochMs = 0,
                        durationSeconds = 0,
                        attempts = 0,
                        message = null,
                    ),
                )
            }
    }
}
