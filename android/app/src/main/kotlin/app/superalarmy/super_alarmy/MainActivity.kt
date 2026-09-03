package app.superalarmy.super_alarmy

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.WindowManager
import app.superalarmy.super_alarmy.bridge.AlarmEventApi
import app.superalarmy.super_alarmy.bridge.AlarmNativeApi
import io.flutter.embedding.android.FlutterActivity
import app.superalarmy.super_alarmy.bridge.NativeSoundChoice
import io.flutter.embedding.engine.FlutterEngine
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.suspendCancellableCoroutine

class MainActivity : FlutterActivity() {
    private var launchAlarmId: String? = null
    private var launchRoute: String? = null
    private var uiCounted = false
    private var soundPickerContinuation: CancellableContinuation<NativeSoundChoice?>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        launchAlarmId = intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_ID)
        launchRoute = intent.getStringExtra(EXTRA_ROUTE)
        super.onCreate(savedInstanceState)
        AlarmSession.restore(this)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        if (AlarmSession.isActive) engageAlarmMode()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val id = intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_ID) ?: return
        val route = intent.getStringExtra(EXTRA_ROUTE) ?: ROUTE_RINGING
        launchAlarmId = id
        launchRoute = route
        engageAlarmMode()
        // L'application était déjà ouverte : sans cette demande, l'interface resterait sur
        // l'accueil au lieu d'afficher l'écran demandé.
        AlarmEventBridge.sendNavigation(id, route)
    }

    // onStart/onStop plutôt que onResume/onPause : pendant une transition entre l'écran de
    // mission et l'interface Flutter, le compteur de visibilité ne doit jamais retomber à zéro,
    // sinon le chien de garde du service relance l'alarme et détruit l'activité qui vient de
    // s'ouvrir.
    override fun onStart() {
        super.onStart()
        if (AlarmSession.isActive) engageAlarmMode()
        if (!uiCounted) {
            AlarmSession.uiVisible()
            uiCounted = true
        }
    }

    override fun onStop() {
        releaseUiCount()
        super.onStop()
    }

    override fun onDestroy() {
        // Une activité détruite ne recevra jamais son `onActivityResult` : sans cette libération,
        // l'appel Flutter restait suspendu indéfiniment et le sélecteur de sonnerie ne répondait
        // plus jusqu'au redémarrage de l'application.
        soundPickerContinuation?.takeIf { it.isActive }?.resume(null) { _, _, _ -> }
        soundPickerContinuation = null
        releaseUiCount()
        super.onDestroy()
    }

    /**
     * Ramène l'écran de réveil quand l'utilisateur tente de sortir par l'accueil ou les
     * applications récentes. Le lancement est encore autorisé à cet instant précis puisque
     * l'activité est toujours au premier plan.
     */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val id = AlarmSession.alarmId ?: return
        runCatching { startActivity(MissionRouter.intent(this, id)) }
    }

    /** Ouvre les fichiers audio du téléphone et conserve durablement l'autorisation de lecture. */
    suspend fun pickAlarmSound(currentUri: String): NativeSoundChoice? =
        suspendCancellableCoroutine { continuation ->
            soundPickerContinuation?.let { pending ->
                if (pending.isActive) pending.resume(null) { _, _, _ -> }
            }
            soundPickerContinuation = continuation
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "audio/*"
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
            }
            val launched = runCatching {
                startActivityForResult(intent, REQUEST_SOUND)
            }.isSuccess
            if (!launched) {
                soundPickerContinuation = null
                continuation.resume(null) { _, _, _ -> }
            }
            continuation.invokeOnCancellation { soundPickerContinuation = null }
        }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_SOUND) return
        val continuation = soundPickerContinuation ?: return
        soundPickerContinuation = null
        val uri: Uri? = if (resultCode == RESULT_OK) data?.data else null
        val choice = uri?.let { picked ->
            runCatching {
                contentResolver.takePersistableUriPermission(
                    picked,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            val label = runCatching {
                contentResolver.query(
                    picked,
                    arrayOf(OpenableColumns.DISPLAY_NAME),
                    null,
                    null,
                    null,
                )?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
            }.getOrNull().orEmpty().ifBlank { "Fichier audio choisi" }
            NativeSoundChoice(picked.toString(), label)
        }
        if (continuation.isActive) continuation.resume(choice) { _, _, _ -> }
    }

    private fun engageAlarmMode() {
        window.addFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD,
        )
        runCatching {
            getSystemService(KeyguardManager::class.java)?.requestDismissKeyguard(this, null)
        }
    }

    private fun releaseUiCount() {
        if (uiCounted) {
            AlarmSession.uiHidden()
            uiCounted = false
        }
    }

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        val messenger = flutterEngine.dartExecutor.binaryMessenger
        AlarmNativeApi.setUp(messenger, AlarmNativeApiImpl(this))
        AlarmEventBridge.attach(AlarmEventApi(messenger))
    }

    override fun cleanUpFlutterEngine(flutterEngine: FlutterEngine) {
        AlarmNativeApi.setUp(flutterEngine.dartExecutor.binaryMessenger, null)
        AlarmEventBridge.detach()
        super.cleanUpFlutterEngine(flutterEngine)
    }

    fun consumeLaunchAlarmId(): String? = launchAlarmId.also { launchAlarmId = null }

    fun consumeLaunchRoute(): String? = launchRoute.also { launchRoute = null }

    companion object {
        private const val REQUEST_SOUND = 4301
        const val EXTRA_ROUTE = "launch_route"
        const val ROUTE_EMERGENCY = "emergency"
        const val ROUTE_SKY_OVERRIDE = "sky_override"
        const val ROUTE_RINGING = "ringing"

        /**
         * `FLAG_ACTIVITY_CLEAR_TOP` détruisait l'écran de mission ouvert par-dessus : la caméra
         * disparaissait dans la seconde qui suivait son ouverture. `REORDER_TO_FRONT` remonte
         * l'instance existante sans toucher au reste de la pile, si bien que le retour ramène la
         * mission au lieu de la supprimer.
         */
        fun launchIntent(
            context: Context,
            alarmId: String,
            route: String? = null,
        ) = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
            if (route != null) putExtra(EXTRA_ROUTE, route)
        }
    }
}
