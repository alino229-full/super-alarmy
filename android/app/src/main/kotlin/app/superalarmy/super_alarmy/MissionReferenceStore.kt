package app.superalarmy.super_alarmy

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class MissionReferenceStore private constructor(context: Context) {
    private val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
    private val key: SecretKey by lazy { loadOrCreateKey() }

    data class Reference(
        val embeddings: List<FloatArray> = emptyList(),
        val threshold: Double = ReferenceThreshold.BASE,
        val captureCount: Int = 0,
    )

    @Synchronized
    fun appendCapture(alarmId: String, vectors: List<FloatArray>, thumbnailJpeg: ByteArray?): Int {
        require(vectors.isNotEmpty() && vectors.all { it.isNotEmpty() })
        val previous = read(alarmId)
        if (previous.captureCount >= MAX_CAPTURES) return previous.captureCount
        val count = previous.captureCount + 1
        val current = previous.embeddings + vectors
        val threshold = calibrateThreshold(current)
        val json = JSONObject().apply {
            val embeddings = JSONArray()
            current.forEach { values ->
                embeddings.put(JSONArray().apply { values.forEach { put(it.toDouble()) } })
            }
            put("embeddings", embeddings)
            put("captureCount", count)
            put("threshold", threshold)
            put("capturedAt", System.currentTimeMillis())
            // Les empreintes v1 couvraient la scène entière : elles sont incompatibles avec les
            // empreintes d'objet recadré et doivent forcer un ré-enrôlement plutôt qu'échouer.
            put("formatVersion", FORMAT_VERSION)
        }
        val editor = preferences.edit().putString(referenceKey(alarmId), encrypt(json.toString().toByteArray()))
        if (thumbnailJpeg != null && (count == 1 || !preferences.contains(thumbnailKey(alarmId)))) {
            editor.putString(thumbnailKey(alarmId), encrypt(thumbnailJpeg))
        }
        editor.apply()
        return count
    }

    @Synchronized
    fun read(alarmId: String): Reference {
        val encrypted = preferences.getString(referenceKey(alarmId), null) ?: return Reference()
        return runCatching {
            val json = JSONObject(String(decrypt(encrypted)))
            if (json.optInt("formatVersion", 1) < FORMAT_VERSION) return Reference()
            val array = json.getJSONArray("embeddings")
            val vectors = List(array.length()) { index ->
                val values = array.getJSONArray(index)
                FloatArray(values.length()) { valueIndex -> values.getDouble(valueIndex).toFloat() }
            }
            // Les anciens enregistrements ne distinguaient pas les recadrages des photos.
            Reference(
                vectors,
                json.optDouble("threshold", ReferenceThreshold.BASE)
                    .coerceIn(ReferenceThreshold.MINIMUM, ReferenceThreshold.BASE),
                json.optInt("captureCount", vectors.size).coerceIn(0, minOf(MAX_CAPTURES, vectors.size)),
            )
        }.getOrElse { Reference() }
    }

    /**
     * Déchiffre uniquement la petite vignette enregistrée lors de l'enrôlement.
     * La photo reste chiffrée au repos et n'est chargée en mémoire que pendant la mission.
     */
    @Synchronized
    fun getThumbnailJpeg(alarmId: String): ByteArray? {
        val encrypted = preferences.getString(thumbnailKey(alarmId), null) ?: return null
        return runCatching { decrypt(encrypted) }.getOrNull()
    }

    /** Nombre de vues réellement enregistrées : seule mesure fiable de l'avancement. */
    @Synchronized
    fun count(alarmId: String): Int = read(alarmId).captureCount

    @Synchronized
    fun clear(alarmId: String) {
        preferences.edit()
            .remove(referenceKey(alarmId))
            .remove(thumbnailKey(alarmId))
            .apply()
    }

    /**
     * Prépare l'enrôlement sans déchiffrer ni réencoder les données.
     *
     * En création, tout brouillon abandonné est supprimé. En modification, l'empreinte du réveil
     * est copiée vers le brouillon : les vues existantes sont immédiatement visibles et peuvent
     * être complétées. Le réveil d'origine reste intact tant que l'utilisateur n'enregistre pas.
     */
    @Synchronized
    fun prepareDraftFromAlarm(alarmId: String?) {
        val editor = preferences.edit()
            .remove(referenceKey(DRAFT_ID))
            .remove(thumbnailKey(DRAFT_ID))
        if (alarmId != null) {
            preferences.getString(referenceKey(alarmId), null)?.let { reference ->
                editor.putString(referenceKey(DRAFT_ID), reference)
            }
            preferences.getString(thumbnailKey(alarmId), null)?.let { thumbnail ->
                editor.putString(thumbnailKey(DRAFT_ID), thumbnail)
            }
        }
        editor.apply()
    }

    @Synchronized
    fun moveDraftToAlarm(alarmId: String) {
        val reference = preferences.getString(referenceKey(DRAFT_ID), null) ?: return
        val thumbnail = preferences.getString(thumbnailKey(DRAFT_ID), null)
        preferences.edit()
            .putString(referenceKey(alarmId), reference)
            .apply {
                putString(thumbnailKey(alarmId), thumbnail)
            }
            .remove(referenceKey(DRAFT_ID))
            .remove(thumbnailKey(DRAFT_ID))
            .apply()
    }

    /**
     * Seuil calibré sur la **pire** similarité entre les vues enrôlées.
     *
     * La validation retient le meilleur score parmi plusieurs recadrages ; le point de coupure
     * doit donc rester sous ce qu'une vue légitime obtient face à ses sœurs — y compris la moins
     * ressemblante. La moyenne était optimiste : cinq captures prises dans la même seconde y
     * grimpent ensemble et poussent le seuil vers des sommets qu'un objet déplacé n'atteint plus.
     * Une marge soustraite au minimum garde l'objet reconnaissable après un déplacement ou sous
     * une autre lumière, tandis que la borne haute préserve l'exigence anti-contournement.
     */
    /** Délégué à [ReferenceThreshold], où la règle est vérifiable par des tests. */
    private fun calibrateThreshold(embeddings: List<FloatArray>): Double =
        ReferenceThreshold.forEmbeddings(embeddings)

    private fun encrypt(data: ByteArray): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val payload = cipher.iv + cipher.doFinal(data)
        return Base64.encodeToString(payload, Base64.NO_WRAP)
    }

    private fun decrypt(value: String): ByteArray {
        val payload = Base64.decode(value, Base64.NO_WRAP)
        val iv = payload.copyOfRange(0, IV_SIZE)
        val encrypted = payload.copyOfRange(IV_SIZE, payload.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        return cipher.doFinal(encrypted)
    }

    private fun loadOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return generator.generateKey()
    }

    private fun referenceKey(id: String) = "reference:$id"
    private fun thumbnailKey(id: String) = "thumbnail:$id"

    companion object {
        @Volatile
        private var instance: MissionReferenceStore? = null

        /**
         * Instance unique du processus.
         *
         * `@Synchronized` verrouille `this` : avec un magasin reconstruit dans chaque écran, les
         * verrous ne s'excluaient pas et deux lire-modifier-écrire pouvaient s'entrelacer sur les
         * empreintes. Une seule instance rend ces méthodes réellement exclusives.
         */
        fun get(context: Context): MissionReferenceStore =
            instance ?: synchronized(this) {
                instance ?: MissionReferenceStore(context.applicationContext).also { instance = it }
            }

        const val DRAFT_ID = "draft-enrollment"

        /**
         * Version du format des empreintes.
         *
         * v1 : scènes complètes, incompatibles avec les empreintes d'objets recadrés — elles sont
         * ignorées à la lecture pour forcer un ré-enrôlement plutôt qu'une mission insoluble.
         */
        private const val FORMAT_VERSION = 2
        private const val PREFERENCES = "super_alarmy_mission_references"
        private const val KEY_ALIAS = "super_alarmy_reference_key_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_SIZE = 12

        const val MAX_CAPTURES = 5
    }
}
