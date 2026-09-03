package app.superalarmy.super_alarmy

import android.content.Context
import android.media.RingtoneManager
import android.net.Uri
import android.provider.Settings

/** Sources essayées dans l'ordre pour garantir une sonnerie audible. */
object BundledAlarmSound {
    fun uri(context: Context): Uri = Uri.parse(
        "android.resource://${context.packageName}/${R.raw.wake_up_you_lazy}",
    )

    fun candidates(context: Context, configuredUri: String): List<Uri> = buildList {
        configuredUri.takeIf { it.isNotBlank() }
            ?.let { raw -> runCatching { Uri.parse(raw) }.getOrNull() }
            ?.let(::add)
            ?: add(uri(context))
        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)?.let(::add)
        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)?.let(::add)
        add(Settings.System.DEFAULT_ALARM_ALERT_URI)
    }.distinct()
}
