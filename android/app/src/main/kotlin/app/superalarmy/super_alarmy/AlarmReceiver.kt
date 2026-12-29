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
        // Un rappel de report porte l'heure prévue d'origine ; un déclenchement normal la lit
        // dans l'enregistrement.
        val scheduledAt = intent.getLongExtra(AlarmService.EXTRA_SCHEDULED_AT, 0L)
            .takeIf { it > 0L } ?: record.triggerAtEpochMs

        // Le service émet lui-même l'événement `RINGING` : il connaît l'heure réelle de départ,
        // l'heure prévue et la durée, indispensables à un historique juste.
        val serviceIntent = Intent(context, AlarmService::class.java).apply {
            action = AlarmService.ACTION_START
            putExtra(AlarmScheduler.EXTRA_ALARM_ID, id)
            putExtra(AlarmService.EXTRA_SCHEDULED_AT, scheduledAt)
        }
        ContextCompat.startForegroundService(context, serviceIntent)

        // Réarme uniquement les réveils récurrents ; le réveil ponctuel garde son enregistrement
        // jusqu'à l'arrêt de la sonnerie, sans quoi la mission et le secours ciel perdent leur
        // contexte.
        // Un report ne doit jamais décaler l'occurrence déjà reprogrammée.
        if (intent.hasExtra(AlarmService.EXTRA_SCHEDULED_AT)) return

        // Sans cette annonce, la base locale gardait l'heure déjà passée et l'accueil affichait
        // un réveil récurrent au mauvais horaire jusqu'à sa prochaine modification.
        AlarmScheduler(context).scheduleNextAfterFire(record)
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
