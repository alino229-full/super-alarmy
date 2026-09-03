package app.superalarmy.super_alarmy

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log

/**
 * Administrateur de l'appareil — le seul mécanisme par lequel Android refuse
 * réellement la désinstallation d'une application.
 *
 * Tant que ce statut est actif, « Désinstaller » est grisé dans les Paramètres
 * comme depuis l'écran d'accueil. Super Alarmy ne le garde pas de force :
 * l'utilisateur peut le retirer quand il veut — **sauf pendant un cycle de
 * réveil engagé**, c'est-à-dire au moment précis où désinstaller reviendrait à
 * faire taire le réveil.
 *
 * Aucune politique n'est demandée ([R.xml.uninstall_protection] déclare un
 * `<uses-policies />` vide) : ni verrouillage d'écran, ni mot de passe, ni
 * accès aux données. Seul le statut lui-même est recherché.
 */
class UninstallProtectionAdmin : DeviceAdminReceiver() {

    override fun onEnabled(context: Context, intent: Intent) {
        Log.i(TAG, "Protection contre la desinstallation activee")
    }

    override fun onDisabled(context: Context, intent: Intent) {
        Log.i(TAG, "Protection contre la desinstallation retiree")
    }

    /**
     * Dernier mot avant une désactivation lancée depuis les Paramètres.
     *
     * Android affiche ce texte, puis laisse l'utilisateur décider : aucune
     * application ne peut l'en empêcher. Le message dit donc ce qui est en jeu,
     * en nommant ce qui retient le cycle.
     */
    override fun onDisableRequested(context: Context, intent: Intent): CharSequence {
        val reason = AlarmCycle.describe(context)
        return if (reason == null) {
            "Super Alarmy pourra de nouveau être désinstallé. Aucun réveil " +
                "n'est en cours."
        } else {
            "$reason Retirer la protection maintenant permettrait de " +
                "désinstaller Super Alarmy avant que le réveil soit accompli."
        }
    }

    companion object {
        private const val TAG = "SuperAlarmyAdmin"

        fun component(context: Context): ComponentName =
            ComponentName(context, UninstallProtectionAdmin::class.java)

        /** L'application est-elle administrateur de l'appareil ? */
        fun isActive(context: Context): Boolean {
            val manager = context.getSystemService(DevicePolicyManager::class.java)
                ?: return false
            return manager.isAdminActive(component(context))
        }

        /**
         * Intention d'activation, à lancer depuis une activité. Android
         * présente son propre écran de confirmation : l'application ne peut
         * pas s'accorder ce statut elle-même.
         */
        fun activationIntent(context: Context): Intent =
            Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, component(context))
                .putExtra(
                    DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                    "Empêche la désinstallation de Super Alarmy. Aucune autre " +
                        "permission n'est demandée : ni verrouillage, ni mot de " +
                        "passe, ni accès aux données. Vous pourrez la retirer " +
                        "quand aucun réveil n'est en cours.",
                )

        /**
         * Retire le statut d'administrateur, sauf pendant un cycle engagé.
         *
         * Renvoie `false` quand la demande est refusée : sonnerie en cours ou
         * report en attente. Hors de ces moments, le retrait est immédiat —
         * une protection dont on ne peut jamais sortir n'est plus un outil.
         */
        fun release(context: Context): Boolean {
            if (AlarmCycle.isEngaged(context)) {
                Log.i(TAG, "Retrait refuse : un cycle de reveil est engage")
                return false
            }
            val manager = context.getSystemService(DevicePolicyManager::class.java)
                ?: return false
            if (manager.isAdminActive(component(context))) {
                manager.removeActiveAdmin(component(context))
            }
            return true
        }
    }
}
