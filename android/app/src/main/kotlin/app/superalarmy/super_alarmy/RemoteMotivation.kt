package app.superalarmy.super_alarmy

import android.content.Context
import android.util.Log
import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import org.json.JSONArray
import org.json.JSONObject

/**
 * Génération distante du message du matin, via un fournisseur compatible OpenRouter.
 *
 * Strictement optionnelle et désactivée par défaut. Deux garde-fous encadrent son usage :
 * le texte local reste toujours disponible en secours, et la requête est plafonnée en durée pour
 * qu'un réseau lent ne retarde jamais la fin d'un réveil.
 */
object RemoteMotivation {
    private const val TAG = "SuperAlarmyMotivation"
    private const val ENDPOINT = "https://openrouter.ai/api/v1/chat/completions"
    private const val CONNECT_TIMEOUT_MS = 4_000
    private const val READ_TIMEOUT_MS = 6_000
    private const val MAX_CHARACTERS = 240

    private const val SYSTEM_PROMPT =
        "Tu écris le message qu'une personne lit juste après avoir prouvé qu'elle est levée. " +
            "Français, deux phrases maximum, 220 caractères maximum. Ton direct, chaleureux et " +
            "concret. Vouvoiement. Aucun emoji, aucun guillemet, aucune salutation, aucune " +
            "question. Ne répète pas la consigne."

    /**
     * @return le texte généré, ou `null` si la génération n'a pas abouti dans les délais.
     */
    fun generate(
        context: Context,
        reason: String,
        hour: Int,
        minute: Int,
        secondsToProve: Long,
    ): String? {
        val store = MotivationStore(context)
        if (!store.remoteEnabled) return null
        val apiKey = store.apiKey() ?: return null
        return request(apiKey, store.model, reason, hour, minute, secondsToProve)
    }

    /** Variante directe, utilisée par le bouton de test des réglages. */
    fun preview(context: Context, reason: String): String? {
        val store = MotivationStore(context)
        val apiKey = store.apiKey() ?: return null
        return request(apiKey, store.model, reason, 7, 0, 42)
    }

    private fun request(
        apiKey: String,
        model: String,
        reason: String,
        hour: Int,
        minute: Int,
        secondsToProve: Long,
    ): String? {
        val userPrompt = buildString {
            append("Raison écrite hier soir : ")
            append(reason.ifBlank { "aucune raison écrite" })
            append(". Réveil de ")
            append(String.format("%02d:%02d", hour, minute))
            if (secondsToProve >= 0) {
                append(". La preuve a été apportée en ")
                append(secondsToProve)
                append(" secondes")
            }
            append(".")
        }
        val payload = JSONObject().apply {
            put("model", model)
            put("max_tokens", 120)
            put("temperature", 0.9)
            put(
                "messages",
                JSONArray().apply {
                    put(JSONObject().put("role", "system").put("content", SYSTEM_PROMPT))
                    put(JSONObject().put("role", "user").put("content", userPrompt))
                },
            )
        }

        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(ENDPOINT).openConnection() as HttpsURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                doOutput = true
                setRequestProperty("Authorization", "Bearer $apiKey")
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("X-Title", "Super Alarmy")
            }
            connection.outputStream.use { it.write(payload.toString().toByteArray()) }
            if (connection.responseCode !in 200..299) {
                Log.w(TAG, "Génération distante refusée : ${connection.responseCode}")
                return null
            }
            val body = connection.inputStream.bufferedReader().use(BufferedReader::readText)
            parse(body)
        } catch (error: Throwable) {
            Log.w(TAG, "Génération distante indisponible", error)
            null
        } finally {
            connection?.disconnect()
        }
    }

    internal fun parse(body: String): String? {
        val content = runCatching {
            JSONObject(body)
                .getJSONArray("choices")
                .getJSONObject(0)
                .getJSONObject("message")
                .getString("content")
        }.getOrNull() ?: return null
        return sanitize(content)
    }

    /**
     * Un modèle rend parfois des guillemets, un préambule ou un pavé : le message doit rester
     * lisible d'un coup d'œil sur un écran de réveil.
     */
    internal fun sanitize(raw: String): String? {
        val cleaned = raw
            .replace(Regex("[\\r\\n]+"), " ")
            .replace(Regex("[\"«»]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (cleaned.isEmpty()) return null
        if (cleaned.length <= MAX_CHARACTERS) return cleaned
        val cut = cleaned.take(MAX_CHARACTERS)
        val lastStop = cut.lastIndexOfAny(charArrayOf('.', '!', '?'))
        if (lastStop > 40) return cut.take(lastStop + 1)
        // Les points de suspension comptent dans la limite : sans cela, le texte la dépassait.
        return "${cut.take(MAX_CHARACTERS - 1).trimEnd()}…"
    }
}
