package app.superalarmy.super_alarmy

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log

/**
 * Écoute d'un extrait depuis les réglages.
 *
 * L'extrait s'arrête seul : un aperçu ne doit jamais se transformer en sonnerie oubliée.
 */
object SoundPreview {
    private const val TAG = "SuperAlarmyPreview"
    private const val PREVIEW_MS = 8_000L

    private val handler = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null

    fun start(context: Context, plan: AlarmSoundPlan) {
        stop()
        val uri: Uri = plan.soundUri.takeIf { it.isNotBlank() }
            ?.let { runCatching { Uri.parse(it) }.getOrNull() }
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: return
        val volume = plan.volumeFraction.toFloat()
        player = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                setDataSource(context.applicationContext, uri)
                isLooping = true
                setVolume(volume, volume)
                prepare()
                start()
            }
        }.onFailure { error -> Log.w(TAG, "Extrait indisponible", error) }.getOrNull()
        handler.postDelayed(::stop, PREVIEW_MS)
    }

    fun stop() {
        handler.removeCallbacksAndMessages(null)
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
    }
}
