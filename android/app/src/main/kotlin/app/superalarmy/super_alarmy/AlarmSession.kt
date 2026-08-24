package app.superalarmy.super_alarmy

import android.content.Context
import java.util.concurrent.atomic.AtomicInteger

/**
 * État partagé d'une sonnerie en cours.
 *
 * Le service, l'activité Flutter et la mission caméra vivent dans le même processus : cet objet
 * sert de source de vérité unique pour savoir si une alarme est active et si une interface
 * anti-contournement est réellement visible à l'écran.
 */
object AlarmSession {
    @Volatile
    var alarmId: String? = null
        private set

    @Volatile
    var startedAtMs: Long = 0L
        private set

    @Volatile
    var scheduledAtMs: Long = 0L
        private set

    @Volatile
    var skyFallbackDelayMinutes: Long = 5L
        private set

    @Volatile
    private var missionPlanJson: String = MissionPlanCodec.DEFAULT_JSON

    @Volatile
    var missionIndex: Int = 0
        private set

    private val visibleUi = AtomicInteger(0)
    private val missionAttempts = AtomicInteger(0)

    /** Nombre de tentatives de mission réellement engagées pendant cette sonnerie. */
    val attempts: Int get() = missionAttempts.get()

    val isActive: Boolean get() = alarmId != null

    val isUiVisible: Boolean get() = visibleUi.get() > 0

    @Synchronized
    fun begin(
        context: Context,
        id: String,
        startedAtMs: Long,
        scheduledAtMs: Long,
        skyFallbackDelayMinutes: Long,
        missionPlanJson: String,
    ) {
        alarmId = id
        missionAttempts.set(0)
        this.startedAtMs = startedAtMs
        this.scheduledAtMs = scheduledAtMs
        this.skyFallbackDelayMinutes = skyFallbackDelayMinutes
        this.missionPlanJson = missionPlanJson
        missionIndex = 0
        runtimePreferences(context).edit()
            .putString(KEY_ALARM_ID, id)
            .putLong(KEY_STARTED_AT, startedAtMs)
            .putLong(KEY_SCHEDULED_AT, scheduledAtMs)
            .putLong(KEY_SKY_DELAY, skyFallbackDelayMinutes)
            .putString(KEY_MISSION_PLAN, missionPlanJson)
            .putInt(KEY_MISSION_INDEX, 0)
            .apply()
    }

    @Synchronized
    fun end(context: Context) {
        alarmId = null
        startedAtMs = 0L
        scheduledAtMs = 0L
        missionIndex = 0
        missionPlanJson = MissionPlanCodec.DEFAULT_JSON
        runtimePreferences(context).edit()
            .remove(KEY_ALARM_ID)
            .remove(KEY_STARTED_AT)
            .remove(KEY_SCHEDULED_AT)
            .remove(KEY_SKY_DELAY)
            .remove(KEY_MISSION_PLAN)
            .remove(KEY_MISSION_INDEX)
            .apply()
    }

    /**
     * Restaure l'état après une reconstruction du moteur Flutter ou du processus.
     *
     * Une session plus ancienne que [STALE_AFTER_MS] est considérée comme morte : un arrêt forcé
     * de l'application laisserait sinon l'interface bloquée sur un écran de sonnerie muet.
     */
    @Synchronized
    fun restore(context: Context) {
        if (alarmId != null) return
        val preferences = runtimePreferences(context)
        val id = preferences.getString(KEY_ALARM_ID, null) ?: return
        val started = preferences.getLong(KEY_STARTED_AT, 0L)
        if (started <= 0L || System.currentTimeMillis() - started > STALE_AFTER_MS) {
            end(context)
            return
        }
        alarmId = id
        startedAtMs = started
        scheduledAtMs = preferences.getLong(KEY_SCHEDULED_AT, 0L)
        skyFallbackDelayMinutes = preferences.getLong(KEY_SKY_DELAY, 5L)
        missionPlanJson = preferences.getString(KEY_MISSION_PLAN, MissionPlanCodec.DEFAULT_JSON)
            ?: MissionPlanCodec.DEFAULT_JSON
        missionIndex = preferences.getInt(KEY_MISSION_INDEX, 0)
            .coerceIn(0, (MissionPlanCodec.decode(missionPlanJson).size - 1).coerceAtLeast(0))
    }

    fun missionCount(context: Context): Int {
        restore(context)
        return MissionPlanCodec.decode(missionPlanJson).size
    }

    fun currentMission(context: Context): WakeMissionSpec {
        restore(context)
        val plan = MissionPlanCodec.decode(missionPlanJson)
        return plan[missionIndex.coerceIn(0, plan.lastIndex)]
    }

    /** Avance d'un jalon et retourne `true` lorsque toute la chaîne est accomplie. */
    @Synchronized
    fun advanceMission(context: Context): Boolean {
        val plan = MissionPlanCodec.decode(missionPlanJson)
        val next = MissionProgress.nextIndex(missionIndex, plan.size) ?: return true
        missionIndex = next
        runtimePreferences(context).edit().putInt(KEY_MISSION_INDEX, missionIndex).apply()
        return false
    }

    fun registerMissionAttempt() {
        missionAttempts.incrementAndGet()
    }

    /** Nombre de reports déjà utilisés pour ce réveil. */
    fun snoozeCount(context: Context, alarmId: String): Int =
        runtimePreferences(context).getInt(snoozeKey(alarmId), 0)

    fun registerSnooze(context: Context, alarmId: String): Int {
        val next = snoozeCount(context, alarmId) + 1
        runtimePreferences(context).edit().putInt(snoozeKey(alarmId), next).apply()
        return next
    }

    fun resetSnooze(context: Context, alarmId: String) {
        runtimePreferences(context).edit().remove(snoozeKey(alarmId)).apply()
    }

    private fun snoozeKey(alarmId: String) = "snooze_count:" + alarmId

    fun uiVisible() {
        visibleUi.incrementAndGet()
    }

    fun uiHidden() {
        visibleUi.updateAndGet { current -> if (current > 0) current - 1 else 0 }
    }

    fun elapsedSeconds(nowMs: Long = System.currentTimeMillis()): Long {
        val start = startedAtMs
        if (start <= 0L) return 0L
        return ((nowMs - start) / 1000L).coerceAtLeast(0L)
    }

    fun isSkyFallbackAvailable(nowMs: Long = System.currentTimeMillis()): Boolean {
        val start = startedAtMs
        if (start <= 0L) return false
        return nowMs - start >= skyFallbackDelayMinutes * 60_000L
    }

    private fun runtimePreferences(context: Context) =
        context.applicationContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    private const val STALE_AFTER_MS = 2 * 60 * 60 * 1_000L
    private const val PREFERENCES = "super_alarmy_runtime"
    private const val KEY_ALARM_ID = "ringing_alarm_id"
    private const val KEY_STARTED_AT = "ringing_started_at"
    private const val KEY_SCHEDULED_AT = "ringing_scheduled_at"
    private const val KEY_SKY_DELAY = "ringing_sky_delay"
    private const val KEY_MISSION_PLAN = "ringing_mission_plan"
    private const val KEY_MISSION_INDEX = "ringing_mission_index"
}
