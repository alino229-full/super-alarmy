package app.superalarmy.super_alarmy

import org.json.JSONObject

/**
 * Réglages sonores d'un réveil, transmis en JSON depuis l'interface.
 *
 * Toute valeur douteuse retombe sur un réglage sûr : un réveil ne doit jamais rester muet à cause
 * d'une préférence corrompue.
 */
data class AlarmSoundPlan(
    val soundUri: String = "",
    val volumePercent: Int = 100,
    val vibrate: Boolean = true,
    val gentleWakeSeconds: Int = 30,
    val timePressureVoice: Boolean = false,
    val backupSound: Boolean = true,
    val snoozeEnabled: Boolean = false,
    val snoozeMinutes: Int = 5,
    val snoozeMaxRepeats: Int = 3,
) {
    val volumeFraction: Double get() = volumePercent.coerceIn(10, 100) / 100.0

    companion object {
        val DEFAULT = AlarmSoundPlan()

        fun decode(raw: String?): AlarmSoundPlan {
            if (raw.isNullOrBlank()) return DEFAULT
            return runCatching {
                val json = JSONObject(raw)
                AlarmSoundPlan(
                    soundUri = json.optString("soundUri", ""),
                    volumePercent = json.optInt("volumePercent", 100).coerceIn(10, 100),
                    vibrate = json.optBoolean("vibrate", true),
                    gentleWakeSeconds = json.optInt("gentleWakeSeconds", 30).coerceIn(0, 600),
                    timePressureVoice = json.optBoolean("timePressureVoice", false),
                    backupSound = json.optBoolean("backupSound", true),
                    snoozeEnabled = json.optBoolean("snoozeEnabled", false),
                    snoozeMinutes = json.optInt("snoozeMinutes", 5).coerceIn(1, 30),
                    snoozeMaxRepeats = json.optInt("snoozeMaxRepeats", 3).coerceIn(1, 10),
                )
            }.getOrDefault(DEFAULT)
        }
    }
}
