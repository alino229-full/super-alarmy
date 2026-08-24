package app.superalarmy.super_alarmy

import app.superalarmy.super_alarmy.bridge.AlarmEventApi
import app.superalarmy.super_alarmy.bridge.NativeAlarmEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Pont vers l'interface Flutter, quand elle est vivante.
 *
 * Rien de critique ne doit en dépendre : la sonnerie, la mission et l'arrêt fonctionnent sans
 * moteur Flutter, et les dénouements sont conservés par [AlarmRunStore].
 */
object AlarmEventBridge {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    @Volatile private var api: AlarmEventApi? = null

    fun attach(eventApi: AlarmEventApi) { api = eventApi }
    fun detach() { api = null }

    fun send(event: NativeAlarmEvent) {
        val current = api ?: return
        scope.launch { runCatching { current.onAlarmEvent(event) } }
    }

    fun sendNavigation(alarmId: String, route: String) {
        val current = api ?: return
        scope.launch { runCatching { current.onNavigationRequest(alarmId, route) } }
    }
}
