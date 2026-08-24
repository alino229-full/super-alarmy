package app.superalarmy.super_alarmy

import android.content.Context
import app.superalarmy.super_alarmy.bridge.NativeAlarmRecord
import org.json.JSONArray
import org.json.JSONObject

class AlarmStore(context: Context) {
    private val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    @Synchronized
    fun upsert(record: NativeAlarmRecord) {
        val records = all().associateBy { it.id }.toMutableMap()
        records[record.id] = record
        write(records.values.toList())
    }

    @Synchronized
    fun remove(id: String) {
        write(all().filterNot { it.id == id })
    }

    @Synchronized
    fun get(id: String): NativeAlarmRecord? = all().firstOrNull { it.id == id }

    @Synchronized
    fun all(): List<NativeAlarmRecord> {
        val raw = preferences.getString(KEY_RECORDS, "[]") ?: "[]"
        return runCatching {
            val array = JSONArray(raw)
            List(array.length()) { index -> fromJson(array.getJSONObject(index)) }
        }.getOrElse { emptyList() }
    }

    private fun write(records: List<NativeAlarmRecord>) {
        val array = JSONArray()
        records.forEach { array.put(toJson(it)) }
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

    private fun fromJson(json: JSONObject): NativeAlarmRecord {
        val weekdaysJson = json.getJSONArray("weekdays")
        val weekdays = List(weekdaysJson.length()) { index -> weekdaysJson.getLong(index) }
        return NativeAlarmRecord(
            id = json.getString("id"),
            triggerAtEpochMs = json.getLong("triggerAtEpochMs"),
            lockAtEpochMs = json.getLong("lockAtEpochMs"),
            hour = json.getLong("hour"),
            minute = json.getLong("minute"),
            weekdays = weekdays,
            reason = json.getString("reason"),
            referenceLabel = json.getString("referenceLabel"),
            skyFallbackDelayMinutes = json.optLong("skyFallbackDelayMinutes", 5L),
            missionPlanJson = json.optString(
                "missionPlanJson",
                "[{\"kind\":\"placePhoto\",\"target\":1,\"difficulty\":1}]",
            ),
            soundPlanJson = json.optString("soundPlanJson", ""),
        )
    }

    private companion object {
        const val PREFERENCES = "super_alarmy_native_alarms"
        const val KEY_RECORDS = "records"
    }
}
