package app.superalarmy.super_alarmy

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import app.superalarmy.super_alarmy.bridge.NativeAlarmRecord

class AlarmScheduler(private val context: Context) {
    private val alarmManager = context.getSystemService(AlarmManager::class.java)
    private val store = AlarmStore(context)

    fun schedule(record: NativeAlarmRecord) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
            throw IllegalStateException("Autorisez les alarmes exactes dans les réglages Android.")
        }
        store.upsert(record)
        scheduleAt(record, record.triggerAtEpochMs)
    }

    fun reprogram(record: NativeAlarmRecord) {
        cancelPending(record.id)
        schedule(record)
    }

    fun cancel(id: String) {
        // Un réveil annulé n'a plus de cycle : sans cet oubli, un report
        // encore mémorisé retiendrait la protection jusqu'à son échéance.
        AlarmCycle.clearSnooze(context, id)
        cancelPending(id)
        store.remove(id)
        releaseRequestCode(context, id)
    }

    /**
     * Reprogramme tout ce qui peut l'être, chaque réveil isolé des autres.
     *
     * Appelée au démarrage du téléphone : un enregistrement fautif ne doit pas emporter les
     * réveils suivants avec lui. Mieux vaut sonner quatre fois sur cinq que zéro.
     */
    fun rescheduleAll() {
        val now = System.currentTimeMillis()
        store.all().forEach { record ->
            runCatching {
                val next = if (record.triggerAtEpochMs > now) {
                    record.triggerAtEpochMs
                } else {
                    NextOccurrenceCalculator.compute(record, now)
                }
                if (next != null) {
                    val updated = record.copy(triggerAtEpochMs = next)
                    store.upsert(updated)
                    scheduleAt(updated, next)
                }
            }.onFailure { error ->
                Log.e(TAG, "Réveil ${record.id} non reprogrammé", error)
            }
        }
    }

    /**
     * Réarme la récurrence après un déclenchement.
     *
     * L'enregistrement d'un réveil ponctuel est volontairement conservé : la sonnerie, la mission
     * et le secours ciel en ont encore besoin. Il est purgé par [forgetIfConsumed] à l'arrêt.
     */
    fun scheduleNextAfterFire(record: NativeAlarmRecord) {
        val next = NextOccurrenceCalculator.compute(record, System.currentTimeMillis() + 1_000L) ?: return
        val updated = record.copy(triggerAtEpochMs = next)
        store.upsert(updated)
        runCatching { scheduleAt(updated, next) }
    }

    /**
     * Reporte la sonnerie sans toucher à la prochaine occurrence.
     *
     * Le report utilise son propre code de requête : le réveil récurrent programmé pour demain
     * ne doit pas être écrasé par un rappel de cinq minutes.
     */
    fun scheduleSnooze(id: String, atMs: Long, originalScheduledAtMs: Long = 0L) {
        // Le cycle de réveil continue pendant le silence du report : c'est ce
        // que retient AlarmCycle, et ce qui empêche la désinstallation.
        AlarmCycle.registerSnooze(context, id, atMs, originalScheduledAtMs)
        val requestCode = requestCodeFor(context, "$id#snooze")
        val fireIntent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_FIRE
            putExtra(EXTRA_ALARM_ID, id)
            // L'heure prévue voyage avec le rappel : l'enregistrement, lui, pointe déjà sur
            // l'occurrence suivante et donnerait à l'historique une heure prévue à venir.
            if (originalScheduledAtMs > 0L) {
                putExtra(AlarmService.EXTRA_SCHEDULED_AT, originalScheduledAtMs)
            }
        }
        val operation = PendingIntent.getBroadcast(
            context,
            requestCode,
            fireIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val showIntent = PendingIntent.getActivity(
            context,
            requestCode,
            MissionRouter.intent(context, id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        runCatching {
            alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(atMs, showIntent), operation)
        }
    }

    fun cancelSnooze(id: String) {
        AlarmCycle.clearSnooze(context, id)
        val intent = Intent(context, AlarmReceiver::class.java).apply { action = ACTION_FIRE }
        PendingIntent.getBroadcast(
            context,
            requestCodeFor(context, "$id#snooze"),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )?.let { pending ->
            alarmManager.cancel(pending)
            pending.cancel()
        }
    }

    /** Supprime un réveil ponctuel déjà joué, une fois la sonnerie terminée. */
    fun forgetIfConsumed(id: String) {
        val record = store.get(id) ?: return
        if (record.weekdays.isEmpty() && record.triggerAtEpochMs <= System.currentTimeMillis()) {
            cancel(id)
        }
    }

    private fun scheduleAt(record: NativeAlarmRecord, triggerAt: Long) {
        val requestCode = requestCodeFor(context, record.id)
        val fireIntent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_FIRE
            putExtra(EXTRA_ALARM_ID, record.id)
        }
        val operation = PendingIntent.getBroadcast(
            context,
            requestCode,
            fireIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val showIntent = PendingIntent.getActivity(
            context,
            requestCode,
            MainActivity.launchIntent(context, record.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAt, showIntent), operation)
    }

    private fun cancelPending(id: String) {
        val intent = Intent(context, AlarmReceiver::class.java).apply { action = ACTION_FIRE }
        PendingIntent.getBroadcast(
            context,
            requestCodeFor(context, id),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )?.let { pending ->
            alarmManager.cancel(pending)
            pending.cancel()
        }
    }

    companion object {
        private const val TAG = "SuperAlarmyScheduler"

        const val ACTION_FIRE = "app.superalarmy.action.FIRE"
        const val EXTRA_ALARM_ID = "alarm_id"

        private const val REQUEST_CODES = "super_alarmy_request_codes"
        private const val KEY_NEXT = "__next"
        private const val FIRST_REQUEST_CODE = 1_000

        /**
         * Attribue un code de requête stable et unique par réveil.
         *
         * `id.hashCode()` pouvait faire collisionner deux réveils distincts et écraser
         * silencieusement l'un des `PendingIntent`.
         */
        @Synchronized
        fun requestCodeFor(context: Context, id: String): Int {
            val preferences = BootAwareStorage.preferences(context, REQUEST_CODES)
            val existing = preferences.getInt(id, -1)
            if (existing != -1) return existing
            val next = preferences.getInt(KEY_NEXT, FIRST_REQUEST_CODE)
            preferences.edit().putInt(id, next).putInt(KEY_NEXT, next + 1).apply()
            return next
        }

        @Synchronized
        private fun releaseRequestCode(context: Context, id: String) {
            BootAwareStorage.preferences(context, REQUEST_CODES)
                .edit()
                .remove(id)
                .apply()
        }
    }
}
