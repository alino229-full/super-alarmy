package app.superalarmy.super_alarmy

import android.content.Context

/**
 * Réglages du message du matin et texte pré-généré.
 *
 * La clé d'API est chiffrée par le Keystore et n'est jamais renvoyée à l'interface : celle-ci
 * n'apprend que son existence.
 */
class MotivationStore(context: Context) {
    private val preferences = context.applicationContext
        .getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
    private val cipher = KeystoreCipher(KEY_ALIAS)

    var remoteEnabled: Boolean
        get() = preferences.getBoolean(KEY_ENABLED, false) && hasApiKey
        set(value) = preferences.edit().putBoolean(KEY_ENABLED, value).apply()

    var model: String
        get() = preferences.getString(KEY_MODEL, DEFAULT_MODEL)?.takeIf { it.isNotBlank() }
            ?: DEFAULT_MODEL
        set(value) = preferences.edit()
            .putString(KEY_MODEL, value.trim().ifBlank { DEFAULT_MODEL })
            .apply()

    val hasApiKey: Boolean get() = preferences.contains(KEY_API)

    fun apiKey(): String? {
        val stored = preferences.getString(KEY_API, null) ?: return null
        return runCatching { cipher.decryptToString(stored) }.getOrNull()
    }

    fun setApiKey(value: String?) {
        val editor = preferences.edit()
        val trimmed = value?.trim()
        if (trimmed.isNullOrEmpty()) {
            editor.remove(KEY_API).putBoolean(KEY_ENABLED, false)
        } else {
            editor.putString(KEY_API, cipher.encrypt(trimmed))
        }
        editor.apply()
    }

    /** Texte préparé pendant la sonnerie, consommé une seule fois à la réussite de la mission. */
    fun storePrepared(alarmId: String, text: String) {
        preferences.edit().putString(preparedKey(alarmId), text).apply()
    }

    fun takePrepared(alarmId: String): String? {
        val text = preferences.getString(preparedKey(alarmId), null) ?: return null
        preferences.edit().remove(preparedKey(alarmId)).apply()
        return text
    }

    fun clearPrepared(alarmId: String) {
        preferences.edit().remove(preparedKey(alarmId)).apply()
    }

    /** Dernier texte effectivement affiché, utilisé uniquement pour éviter une répétition exacte. */
    fun lastDelivered(): String? = preferences.getString(KEY_LAST_DELIVERED, null)

    fun rememberDelivered(text: String) {
        val cleaned = text.trim()
        if (cleaned.isNotEmpty()) {
            preferences.edit().putString(KEY_LAST_DELIVERED, cleaned).apply()
        }
    }

    private fun preparedKey(alarmId: String) = "prepared:$alarmId"

    companion object {
        const val DEFAULT_MODEL = "meta-llama/llama-3.3-70b-instruct:free"
        private const val PREFERENCES = "super_alarmy_motivation"
        private const val KEY_ALIAS = "super_alarmy_motivation_key_v1"
        private const val KEY_ENABLED = "remote_enabled"
        private const val KEY_MODEL = "model"
        private const val KEY_API = "api_key"
        private const val KEY_LAST_DELIVERED = "last_delivered"
    }
}
