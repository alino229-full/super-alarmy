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

    /**
     * Retire la file et la met en attente d'acquittement.
     *
     * Les dénouements ne sont pas supprimés : ils passent dans une file « en vol » que [confirm]
     * purge. Si l'interface meurt entre le transfert et l'enregistrement en base, le prochain
     * appel renverra les mêmes lignes — la déduplication Flutter rend ce second versement
     * muet, là où une purge immédiate les perdait à jamais.
     */
    @Synchronized
    fun consume(): List<NativeAlarmRun> {
        val runs = all() + readKey(KEY_INFLIGHT)
        if (runs.isNotEmpty()) writeKey(KEY_INFLIGHT, runs)
        preferences.edit().remove(KEY_RUNS).apply()
        return runs
    }

    /** Acquitte le transfert : les dénouements sont enregistrés en base locale. */
    @Synchronized
    fun confirm() {
        preferences.edit().remove(KEY_INFLIGHT).apply()
    }

    private fun all(): List<NativeAlarmRun> = readKey(KEY_RUNS)

    private fun readKey(key: String): List<NativeAlarmRun> {
        val raw = preferences.getString(key, "[]") ?: "[]"
        return runCatching {
            val array = JSONArray(raw)
            List(array.length()) { index -> fromJson(array.getJSONObject(index)) }
        }.getOrElse { emptyList() }
    }

    private fun write(runs: List<NativeAlarmRun>) = writeKey(KEY_RUNS, runs)

    private fun writeKey(key: String, runs: List<NativeAlarmRun>) {
        val array = JSONArray()
        runs.forEach { array.put(toJson(it)) }
        preferences.edit().putString(key, array.toString()).apply()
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
        private const val KEY_INFLIGHT = "inflight"
        private const val MAX_RUNS = 50
    }
}
