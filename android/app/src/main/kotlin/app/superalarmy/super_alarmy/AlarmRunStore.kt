package app.superalarmy.super_alarmy

import android.content.Context
import app.superalarmy.super_alarmy.bridge.NativeAlarmRun
import org.json.JSONArray
import org.json.JSONObject

/**
 * File d'attente locale des dénouements de réveil.
 *
 * La sonnerie, la mission et l'arrêt fonctionnent sans moteur Flutter : sans cette file, tout
 * réveil accompli alors que l'interface n'était pas ouverte disparaissait de l'historique.
 */
class AlarmRunStore private constructor(context: Context) {
    private val preferences = BootAwareStorage.preferences(context, PREFERENCES)

    @Synchronized
    fun append(run: NativeAlarmRun) {
        val runs = all().toMutableList()
        runs += run
        while (runs.size > MAX_RUNS) runs.removeAt(0)
        write(runs)
    }

    @Synchronized
    fun consume(): List<NativeAlarmRun> {
        val runs = all()
        if (runs.isNotEmpty()) preferences.edit().remove(KEY_RUNS).apply()
        return runs
    }

    private fun all(): List<NativeAlarmRun> {
        val raw = preferences.getString(KEY_RUNS, "[]") ?: "[]"
        return runCatching {
            val array = JSONArray(raw)
            List(array.length()) { index -> fromJson(array.getJSONObject(index)) }
        }.getOrElse { emptyList() }
    }

    private fun write(runs: List<NativeAlarmRun>) {
        val array = JSONArray()
        runs.forEach { array.put(toJson(it)) }
        preferences.edit().putString(KEY_RUNS, array.toString()).apply()
    }

    private fun toJson(run: NativeAlarmRun) = JSONObject().apply {
        put("alarmId", run.alarmId)
        put("scheduledAtEpochMs", run.scheduledAtEpochMs)
        put("startedAtEpochMs", run.startedAtEpochMs)
        put("durationSeconds", run.durationSeconds)
        put("result", run.result)
        put("attempts", run.attempts)
        put("message", run.message ?: JSONObject.NULL)
    }

    private fun fromJson(json: JSONObject) = NativeAlarmRun(
        alarmId = json.getString("alarmId"),
        scheduledAtEpochMs = json.getLong("scheduledAtEpochMs"),
        startedAtEpochMs = json.getLong("startedAtEpochMs"),
        durationSeconds = json.getLong("durationSeconds"),
        result = json.getString("result"),
        attempts = json.optLong("attempts", 1L),
        message = if (json.isNull("message")) null else json.optString("message", "").ifBlank { null },
    )

    companion object {
        @Volatile
        private var instance: AlarmRunStore? = null

        /**
         * Instance unique du processus : le service et le pont Flutter écrivent tous deux ici, et
         * `@Synchronized` sur des instances distinctes ne les excluait pas.
         */
        fun get(context: Context): AlarmRunStore =
            instance ?: synchronized(this) {
                instance ?: AlarmRunStore(context.applicationContext).also { instance = it }
            }

        private const val PREFERENCES = "super_alarmy_pending_runs"
        private const val KEY_RUNS = "runs"
        private const val MAX_RUNS = 50
    }
}
