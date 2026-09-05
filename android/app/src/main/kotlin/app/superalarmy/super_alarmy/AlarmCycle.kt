package app.superalarmy.super_alarmy

import android.content.Context

/**
 * Un cycle de réveil est-il engagé ?
 *
 * « Engagé » couvre tout l'intervalle pendant lequel la personne est censée se
 * lever : la sonnerie elle-même, mais aussi le silence d'un report — l'alarme
 * s'est tue, elle va revenir, et rien n'est accompli. [AlarmSession] ne
 * répond que de la sonnerie en cours : elle se termine à chaque report, alors
 * que le cycle, lui, continue.
 *
 * C'est cette notion, et non `AlarmSession.isActive`, qui décide si la
 * protection contre la désinstallation peut être retirée.
 */
object AlarmCycle {
    private const val PREFERENCES = "alarm_cycle"
    private const val KEY_SNOOZE_UNTIL = "snoozeUntilMs"
    private const val KEY_SNOOZE_ALARM = "snoozeAlarmId"
    private const val KEY_SNOOZE_ORIGIN = "snoozeOriginalScheduledAtMs"

    /** Sonnerie en cours, ou report en attente de retentir. */
    fun isEngaged(context: Context): Boolean = engaged(
        sessionActive = AlarmSession.isActive,
        snoozeUntilMs = pendingSnoozeUntilMs(context),
        nowMs = System.currentTimeMillis(),
    )

    /**
     * La règle, sans dépendance au système : c'est elle que portent les tests.
     *
     * Un report déjà échu ne retient rien — soit la sonnerie a repris, et
     * `sessionActive` en répond, soit le réveil est clos.
     */
    fun engaged(sessionActive: Boolean, snoozeUntilMs: Long, nowMs: Long): Boolean =
        sessionActive || snoozeUntilMs > nowMs

    /** Échéance du report en attente, `0` s'il n'y en a pas. */
    fun pendingSnoozeUntilMs(context: Context): Long =
        preferences(context).getLong(KEY_SNOOZE_UNTIL, 0L)

    /** Réveil porteur du report en attente, `null` s'il n'y en a pas. */
    fun pendingSnoozeAlarmId(context: Context): String? =
        preferences(context).getString(KEY_SNOOZE_ALARM, null)

    /**
     * Mémorise un report programmé. Appelé au moment où l'alarme se tait.
     *
     * [originalScheduledAtMs] est l'heure à laquelle le réveil devait sonner, pas celle du
     * rappel : c'est elle que l'historique doit retenir, faute de quoi un réveil récurrent —
     * déjà réarmé sur son occurrence suivante — inscrirait une heure prévue dans le futur.
     */
    fun registerSnooze(
        context: Context,
        alarmId: String,
        untilMs: Long,
        originalScheduledAtMs: Long = 0L,
    ) {
        preferences(context).edit()
            .putLong(KEY_SNOOZE_UNTIL, untilMs)
            .putString(KEY_SNOOZE_ALARM, alarmId)
            .putLong(KEY_SNOOZE_ORIGIN, originalScheduledAtMs)
            .apply()
    }

    /** Heure prévue du réveil reporté, `0` si aucun report n'est en attente. */
    fun snoozeOriginalScheduledAtMs(context: Context): Long =
        preferences(context).getLong(KEY_SNOOZE_ORIGIN, 0L)

    /**
     * Oublie le report. Appelé quand le réveil est réellement accompli, ou
     * quand son rappel est annulé : le cycle est alors clos.
     */
    fun clearSnooze(context: Context, alarmId: String? = null) {
        val store = preferences(context)
        val known = store.getString(KEY_SNOOZE_ALARM, null)
        if (alarmId != null && known != null && known != alarmId) return
        store.edit()
            .remove(KEY_SNOOZE_UNTIL)
            .remove(KEY_SNOOZE_ALARM)
            .remove(KEY_SNOOZE_ORIGIN)
            .apply()
    }

    /**
     * Ce qui retient le cycle, en une phrase destinée à l'utilisateur.
     * `null` quand rien ne le retient.
     */
    fun describe(context: Context): String? = describe(
        sessionActive = AlarmSession.isActive,
        snoozeUntilMs = pendingSnoozeUntilMs(context),
        nowMs = System.currentTimeMillis(),
    )

    fun describe(sessionActive: Boolean, snoozeUntilMs: Long, nowMs: Long): String? {
        if (sessionActive) return "Une sonnerie est en cours."
        val remainingMs = snoozeUntilMs - nowMs
        if (remainingMs <= 0L) return null
        val minutes = ((remainingMs + 59_999L) / 60_000L).toInt()
        return if (minutes <= 1) {
            "Un report est en attente : la sonnerie revient dans moins d'une minute."
        } else {
            "Un report est en attente : la sonnerie revient dans $minutes minutes."
        }
    }

    // Un report doit survivre à un redémarrage nocturne : stockage protégé par l'appareil.
    private fun preferences(context: Context) =
        BootAwareStorage.preferences(context, PREFERENCES)
}
