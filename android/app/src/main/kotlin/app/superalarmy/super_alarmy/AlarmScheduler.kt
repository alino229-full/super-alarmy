package app.superalarmy.super_alarmy

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import app.superalarmy.super_alarmy.bridge.NativeAlarmRecord
import java.time.ZoneId

class AlarmScheduler(private val context: Context) {
    private val alarmManager = context.getSystemService(AlarmManager::class.java)
    private val store = AlarmStore(context)

    fun schedule(record: NativeAlarmRecord) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
            throw IllegalStateException("Autorisez les alarmes exactes dans les réglages Android.")
        }
        scheduleAt(record, record.triggerAtEpochMs)
        store.upsert(record)
    }

    fun reprogram(record: NativeAlarmRecord) {
        // Le même PendingIntent remplace l'échéance sans annuler l'ancienne avant autorisation.
        schedule(record)
    }

    fun cancel(id: String) {
        // Un réveil annulé n'a plus de cycle : sans cet oubli, un report
        // encore mémorisé retiendrait la protection jusqu'à son échéance.
        cancelSnooze(id)
        cancelPending(id)
        store.remove(id)
        releaseRequestCode(context, id)
        releaseRequestCode(context, "$id#snooze")
    }

    /**
     * Reprogramme tout ce qui peut l'être, chaque réveil isolé des autres.
     *
     * Appelée au démarrage du téléphone : un enregistrement fautif ne doit pas emporter les
     * réveils suivants avec lui. Mieux vaut sonner quatre fois sur cinq que zéro.
     *
     * [rebaseOnClockChange] porte la sémantique « heure choisie » : après un changement de
     * fuseau ou d'heure système, un réveil récurrent doit redevenir 7 h **locales**, pas
     * sonner à l'instant calculé dans l'ancienne zone — les alarmes du système ont de toute
     * façon été effacées par l'événement. Le report en attente est lui aussi réarmé : un
     * redémarrage au milieu d'un report ne doit pas éteindre le rappel pour de bon.
     */
    fun rescheduleAll(rebaseOnClockChange: Boolean = false) {
        val now = System.currentTimeMillis()
        store.all().forEach { record ->
            runCatching {
                val next = nextTrigger(record, now, rebaseOnClockChange)
                if (next != null) {
                    val updated = record.atOccurrence(next)
                    schedule(updated)
                }
            }.onFailure { error ->
                Log.e(TAG, "Réveil ${record.id} non reprogrammé", error)
            }
        }
        restorePendingSnooze(now)
    }

    /**
     * Réarme le report en attente.
     *
     * Son PendingIntent ne survit pas au redémarrage ; [AlarmCycle], lui, survit — c'est de lui
     * qu'on relève l'échéance, le réveil porteur et l'heure prévue d'origine.
     */
    private fun restorePendingSnooze(now: Long) {
        val atMs = AlarmCycle.pendingSnoozeUntilMs(context)
        val alarmId = AlarmCycle.pendingSnoozeAlarmId(context) ?: return
        if (atMs <= now) return
        if (store.get(alarmId) == null) {
            AlarmCycle.clearSnooze(context, alarmId)
            return
        }
        if (!scheduleSnooze(alarmId, atMs, AlarmCycle.snoozeOriginalScheduledAtMs(context))) {
            Log.e(TAG, "Report de $alarmId non reprogrammé")
        }
    }

    /**
     * Réarme la récurrence après un déclenchement.
     *
     * L'enregistrement d'un réveil ponctuel est volontairement conservé : la sonnerie, la mission
     * et le secours ciel en ont encore besoin. Il est purgé par [forgetIfConsumed] à l'arrêt.
     */
    fun scheduleNextAfterFire(record: NativeAlarmRecord): NativeAlarmRecord? {
        val next = NextOccurrenceCalculator.compute(record, maxOf(System.currentTimeMillis(), record.triggerAtEpochMs)) ?: return null
        val updated = record.atOccurrence(next)
        return runCatching {
            schedule(updated)
            updated
        }.onFailure { error ->
            Log.e(TAG, "Prochaine occurrence de ${record.id} non programmée", error)
        }.getOrNull()
    }

    /**
     * Reporte la sonnerie sans toucher à la prochaine occurrence.
     *
     * Le report utilise son propre code de requête : le réveil récurrent programmé pour demain
     * ne doit pas être écrasé par un rappel de cinq minutes.
     *
     * Renvoie `false` sans rien mémoriser si Android refuse la programmation : l'appelant doit
     * alors garder la sonnerie allumée — un report perdu n'a pas le droit d'être silencieux.
     */
    fun scheduleSnooze(id: String, atMs: Long, originalScheduledAtMs: Long = 0L): Boolean {
        val requestCode = requestCodeFor(context, "$id#snooze")
        val fireIntent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_FIRE
            putExtra(EXTRA_ALARM_ID, id)
            // L'heure prévue voyage avec le rappel : l'enregistrement, lui, pointe déjà sur
            // l'occurrence suivante et donnerait à l'historique une heure prévue à venir.
            putExtra(AlarmService.EXTRA_SCHEDULED_AT, originalScheduledAtMs)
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
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val scheduled = runCatching {
            alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(atMs, showIntent), operation)
        }.isSuccess
        if (!scheduled) return false
        // Le cycle de réveil continue pendant le silence du report : c'est ce
        // que retient AlarmCycle, et ce qui empêche la désinstallation. Mémorisé une fois la
        // programmation confirmée : un cycle engagé sans alarme derrière retiendrait la
        // protection sans jamais sonner.
        AlarmCycle.registerSnooze(context, id, atMs, originalScheduledAtMs)
        return true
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

    private fun NativeAlarmRecord.atOccurrence(trigger: Long) = copy(
        triggerAtEpochMs = trigger,
        lockAtEpochMs = trigger - (triggerAtEpochMs - lockAtEpochMs).coerceAtLeast(0L),
    )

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
            Intent(context, MainActivity::class.java),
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

        /**
         * Prochain déclenchement d'un enregistrement, règle de rebase explicite.
         *
         * Sans rebase, un déclenchement encore futur est conservé tel quel. Avec rebase, un
         * récurrent est recalculé sur l'heure locale choisie ; un ponctuel garde son instant,
         * car sa date a été choisie tout autant que son heure. C'est la règle pure que portent
         * les tests — [rescheduleAll] ne fait que l'appliquer.
         */
        fun nextTrigger(
            record: NativeAlarmRecord,
            nowMs: Long,
            rebaseRecurring: Boolean,
            zone: ZoneId = ZoneId.systemDefault(),
        ): Long? {
            val keepInstant = record.triggerAtEpochMs > nowMs &&
                !(rebaseRecurring && record.weekdays.isNotEmpty())
            return if (keepInstant) {
                record.triggerAtEpochMs
            } else {
                NextOccurrenceCalculator.compute(record, nowMs, zone)
            }
        }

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
