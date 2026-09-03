package app.superalarmy.super_alarmy

import android.content.Context
import android.util.Log
import app.superalarmy.super_alarmy.bridge.NativeAlarmRecord
import org.json.JSONArray
import org.json.JSONObject

/**
 * Liste des réveils côté Android, seule source consultée au moment de sonner.
 *
 * Deux règles gouvernent ce fichier, et elles priment sur l'élégance :
 *
 * 1. **Rien ne s'efface en silence.** Une lecture qui échoue ne doit jamais se transformer en
 *    écriture vide : c'est ainsi qu'un seul enregistrement abîmé faisait disparaître tous les
 *    réveils, sans un mot, et que la sonnerie du matin n'arrivait jamais.
 * 2. **Une donnée inconnue se conserve.** Un enregistrement illisible par cette version — champ
 *    ajouté depuis, version antérieure réinstallée — est réécrit tel quel plutôt que jeté.
 *
 * Le stockage est protégé par l'appareil et non par les identifiants : voir [BootAwareStorage].
 */
class AlarmStore(context: Context) {
    private val preferences = BootAwareStorage.preferences(context, PREFERENCES)

    fun upsert(record: NativeAlarmRecord) = synchronized(LOCK) {
        val snapshot = readAll()
        val records = snapshot.records.associateBy { it.id }.toMutableMap()
        records[record.id] = record
        write(records.values.toList(), snapshot.orphans)
    }

    fun remove(id: String) = synchronized(LOCK) {
        val snapshot = readAll()
        write(snapshot.records.filterNot { it.id == id }, snapshot.orphans)
    }

    fun get(id: String): NativeAlarmRecord? = synchronized(LOCK) {
        readAll().records.firstOrNull { it.id == id }
    }

    fun all(): List<NativeAlarmRecord> = synchronized(LOCK) { readAll().records }

    /**
     * Lecture tolérante : un enregistrement fautif est isolé, pas propagé au reste de la liste.
     */
    private fun readAll(): Snapshot {
        val raw = preferences.getString(KEY_RECORDS, "[]") ?: "[]"
        val array = runCatching { JSONArray(raw) }.getOrElse { error ->
            // Le contenu entier est inexploitable. On en garde une copie : perdre des réveils est
            // grave, mais les perdre sans laisser de trace rend le diagnostic impossible.
            Log.e(TAG, "Liste des réveils illisible, contenu archivé avant réécriture", error)
            archiveCorrupted(raw)
            return Snapshot(emptyList(), emptyList())
        }
        val records = ArrayList<NativeAlarmRecord>(array.length())
        val orphans = ArrayList<JSONObject>()
        for (index in 0 until array.length()) {
            val json = runCatching { array.getJSONObject(index) }.getOrNull() ?: continue
            val record = runCatching { fromJson(json) }.getOrElse { error ->
                Log.w(TAG, "Réveil n°$index illisible, conservé tel quel et ignoré", error)
                orphans += json
                null
            }
            if (record != null) records += record
        }
        return Snapshot(records, orphans)
    }

    private fun archiveCorrupted(raw: String) {
        if (preferences.contains(KEY_CORRUPTED)) return
        preferences.edit().putString(KEY_CORRUPTED, raw).apply()
    }

    private fun write(records: List<NativeAlarmRecord>, orphans: List<JSONObject>) {
        val array = JSONArray()
        records.forEach { array.put(toJson(it)) }
        orphans.forEach { array.put(it) }
        preferences.edit().putString(KEY_RECORDS, array.toString()).apply()
    }

    private fun toJson(record: NativeAlarmRecord) = JSONObject().apply {
        put("id", record.id)
        put("triggerAtEpochMs", record.triggerAtEpochMs)
        put("lockAtEpochMs", record.lockAtEpochMs)
        put("hour", record.hour)
        put("minute", record.minute)
        put("weekdays", JSONArray(record.weekdays))
        put("reason", record.reason)
        put("referenceLabel", record.referenceLabel)
        put("skyFallbackDelayMinutes", record.skyFallbackDelayMinutes)
        put("missionPlanJson", record.missionPlanJson)
        put("soundPlanJson", record.soundPlanJson)
    }

    /**
     * Seuls l'identifiant et l'horaire sont exigés : ce sont les seules données sans lesquelles un
     * réveil n'existe pas. Tout le reste a une valeur de repli, pour qu'un champ ajouté plus tard
     * ne condamne pas les réveils écrits avant lui.
     */
    private fun fromJson(json: JSONObject): NativeAlarmRecord {
        val weekdaysJson = json.optJSONArray("weekdays")
        val weekdays = if (weekdaysJson == null) {
            emptyList()
        } else {
            List(weekdaysJson.length()) { index -> weekdaysJson.getLong(index) }
        }
        return NativeAlarmRecord(
            id = json.getString("id"),
            triggerAtEpochMs = json.getLong("triggerAtEpochMs"),
            lockAtEpochMs = json.optLong("lockAtEpochMs", json.getLong("triggerAtEpochMs")),
            hour = json.getLong("hour"),
            minute = json.getLong("minute"),
            weekdays = weekdays,
            reason = json.optString("reason", ""),
            referenceLabel = json.optString("referenceLabel", ""),
            skyFallbackDelayMinutes = json.optLong("skyFallbackDelayMinutes", 5L),
            missionPlanJson = json.optString(
                "missionPlanJson",
                "[{\"kind\":\"placePhoto\",\"target\":1,\"difficulty\":1}]",
            ),
            soundPlanJson = json.optString("soundPlanJson", ""),
        )
    }

    private class Snapshot(
        val records: List<NativeAlarmRecord>,
        val orphans: List<JSONObject>,
    )

    private companion object {
        const val PREFERENCES = "super_alarmy_native_alarms"
        const val KEY_RECORDS = "records"
        const val KEY_CORRUPTED = "records_corrupted_backup"
        const val TAG = "SuperAlarmyStore"

        /**
         * Verrou commun à toutes les instances.
         *
         * `@Synchronized` verrouillait `this`, or ce magasin est construit à neuf dans le
         * récepteur, le service, l'ordonnanceur et l'interface : quatre verrous distincts qui ne
         * s'excluaient pas. Deux lire-modifier-écrire pouvaient s'entrelacer sur la donnée la plus
         * critique de l'application.
         */
        val LOCK = Any()
    }
}
