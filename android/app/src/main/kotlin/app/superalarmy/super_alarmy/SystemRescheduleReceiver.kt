package app.superalarmy.super_alarmy

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Reprogramme les réveils après tout événement qui efface les alarmes du système.
 *
 * Déclaré `directBootAware` : il s'exécute dès `LOCKED_BOOT_COMPLETED`, sans attendre que
 * quelqu'un déverrouille le téléphone. C'est le seul moyen qu'un redémarrage nocturne — mise à
 * jour, batterie vidée — ne fasse pas disparaître la sonnerie du lendemain.
 */
class SystemRescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        // Fuseau ou heure système changés : les alarmes du système ont été effacées et les
        // instants stockés ne décrivent plus l'heure locale choisie. La reprogrammation doit
        // alors recalculer les récurrences au lieu de conserver les timestamps à l'identique.
        val rebase = intent.action == Intent.ACTION_TIMEZONE_CHANGED ||
            intent.action == Intent.ACTION_TIME_CHANGED
        CoroutineScope(Dispatchers.Default).launch {
            try {
                AlarmScheduler(context.applicationContext)
                    .rescheduleAll(rebaseOnClockChange = rebase)
            } catch (error: Throwable) {
                // Sans ce filet, la moindre donnée abîmée fait tomber le processus au démarrage,
                // exactement là où l'application doit tenir. Un réveil peut manquer à l'appel ;
                // l'application, elle, doit rester debout pour reprogrammer les autres.
                Log.e(TAG, "Reprogrammation après ${intent.action} interrompue", error)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private companion object {
        const val TAG = "SuperAlarmyBoot"
    }
}
