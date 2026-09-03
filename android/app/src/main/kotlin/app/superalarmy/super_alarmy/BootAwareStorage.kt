package app.superalarmy.super_alarmy

import android.content.Context
import android.content.SharedPreferences
import android.os.UserManager
import android.util.Log

/**
 * Stockage lisible avant le premier déverrouillage du téléphone.
 *
 * Android chiffre par défaut les données d'une application avec les identifiants de la personne :
 * elles restent inaccessibles entre le démarrage et la première saisie du code. Un réveil ne peut
 * pas vivre avec cette contrainte. Un téléphone qui redémarre à 3 h du matin — mise à jour
 * système, batterie vidée, plantage — n'est plus déverrouillé avant la sonnerie : sans stockage
 * protégé par l'appareil, la liste des alarmes serait illisible au redémarrage et plus rien ne
 * serait reprogrammé. L'alarme ne sonnerait pas, sans le moindre message.
 *
 * Ce qui transite ici est donc strictement ce qu'exige le déclenchement : heures, récurrences,
 * plans de mission et de son, état du cycle en cours. Les empreintes photo, elles, restent
 * chiffrées côté identifiant (voir [MissionReferenceStore]) : elles n'ont aucune raison d'être
 * lisibles avant que la personne n'ait prouvé que le téléphone est le sien.
 */
object BootAwareStorage {

    /**
     * Ouvre des préférences en stockage protégé par l'appareil, en migrant une seule fois celles
     * qui existaient déjà côté identifiant.
     *
     * La migration n'est tentée que téléphone déverrouillé : avant cela la source est illisible et
     * l'appel échouerait. Une installation existante garde donc ses réveils — ils sont transférés
     * au premier lancement qui suit la mise à jour, et les redémarrages suivants sont couverts.
     */
    fun preferences(context: Context, name: String): SharedPreferences {
        val application = context.applicationContext
        val protectedContext = application.createDeviceProtectedStorageContext() ?: application
        if (application.getSystemService(UserManager::class.java)?.isUserUnlocked == true) {
            runCatching { protectedContext.moveSharedPreferencesFrom(application, name) }
                .onFailure { error ->
                    Log.w(TAG, "Migration de $name vers le stockage d'appareil impossible", error)
                }
        }
        return protectedContext.getSharedPreferences(name, Context.MODE_PRIVATE)
    }

    private const val TAG = "SuperAlarmyStorage"
}
