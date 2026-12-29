package app.superalarmy.super_alarmy

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.util.Log
import android.widget.Toast
import app.superalarmy.super_alarmy.bridge.NativeAlarmEvent
import app.superalarmy.super_alarmy.bridge.NativeAlarmRun
import app.superalarmy.super_alarmy.bridge.NativeAlarmState
import java.util.Locale
import kotlin.math.ceil

class AlarmService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var audioManager: AudioManager
    private var mediaPlayer: MediaPlayer? = null
    private var originalAlarmVolume: Int? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var currentAlarmId: String? = null
    private var scheduledAtMs: Long = 0L
    private var startedAtMs: Long = 0L
    private var vibrating = false
    private var soundPlan: AlarmSoundPlan = AlarmSoundPlan.DEFAULT
    private var toneGenerator: ToneGenerator? = null
    private var speaker: TextToSpeech? = null
    private var speakerReady = false
    private var alarmReason: String = ""
    private var soundCandidates: List<android.net.Uri> = emptyList()
    private var soundCandidateIndex = 0

    private val foregroundWatchdog = object : Runnable {
        override fun run() {
            if (currentAlarmId == null) return
            if (!AlarmSession.isUiVisible) launchAlarmUi(currentAlarmId!!)
            handler.postDelayed(this, WATCHDOG_INTERVAL_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        audioManager = getSystemService(AudioManager::class.java)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> stopAlarm(intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_ID), overridden = false)
            ACTION_OVERRIDE -> stopAlarm(intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_ID), overridden = true)
            ACTION_SNOOZE -> snoozeAlarm(intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_ID))
            ACTION_START -> startAlarm(
                intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_ID),
                intent.getLongExtra(EXTRA_SCHEDULED_AT, 0L),
            )
            else -> if (currentAlarmId == null) stopSelf()
        }
        return START_REDELIVER_INTENT
    }

    private fun startAlarm(alarmId: String?, scheduledAt: Long) {
        if (alarmId == null) {
            if (currentAlarmId == null) stopSelf()
            return
        }
        if (alarmId == currentAlarmId) {
            // Déjà en sonnerie : on se contente de ramener l'interface au premier plan.
            launchAlarmUi(alarmId)
            return
        }
        val previousAlarmId = currentAlarmId
        if (previousAlarmId != null) {
            // Une seconde sonnerie ne peut pas effacer la première sans laisser de trace : son
            // dénouement part d'abord à l'historique, la nouvelle prend ensuite la place.
            recordInterruption(previousAlarmId)
            releaseRingingResources()
        }

        val record = AlarmStore(this).get(alarmId)
        currentAlarmId = alarmId
        startedAtMs = System.currentTimeMillis()
        scheduledAtMs = if (scheduledAt > 0L) scheduledAt else startedAtMs
        AlarmSession.begin(
            context = this,
            id = alarmId,
            startedAtMs = startedAtMs,
            scheduledAtMs = scheduledAtMs,
            skyFallbackDelayMinutes = record?.skyFallbackDelayMinutes ?: 5L,
            missionPlanJson = record?.missionPlanJson ?: MissionPlanCodec.DEFAULT_JSON,
        )

        soundPlan = AlarmSoundPlan.decode(record?.soundPlanJson)
        alarmReason = record?.reason.orEmpty()
        startForeground(NOTIFICATION_ID, buildNotification(alarmId, alarmReason))
        acquireWakeLock()
        rememberOriginalVolume()
        startSound()
        startVolumeRamp()
        scheduleVibration()
        scheduleBackupSound()
        startTimePressureVoice(record?.hour, record?.minute)

        AlarmEventBridge.send(
            NativeAlarmEvent(
                alarmId = alarmId,
                state = NativeAlarmState.RINGING,
                occurredAtEpochMs = startedAtMs,
                scheduledAtEpochMs = scheduledAtMs,
                startedAtEpochMs = startedAtMs,
                durationSeconds = 0,
                attempts = 0,
                message = null,
            ),
        )

        launchAlarmUi(alarmId)
        handler.postDelayed(foregroundWatchdog, WATCHDOG_INTERVAL_MS)
    }

    /**
     * Reporte la sonnerie.
     *
     * Le report reste borné : au-delà du nombre choisi, le bouton disparaît et seule la mission
     * met fin au réveil. Aucun dénouement n'est inscrit à l'historique, la sonnerie n'est que
     * suspendue.
     */
    private fun snoozeAlarm(requestedId: String?) {
        val id = currentAlarmId ?: return
        if (requestedId != null && requestedId != id) return
        val plan = soundPlan
        if (!plan.snoozeEnabled) return
        if (AlarmSession.snoozeCount(this, id) >= plan.snoozeMaxRepeats) return
        val at = System.currentTimeMillis() + plan.snoozeMinutes * 60_000L
        // La programmation d'abord, la capitulation ensuite : si Android refuse le rappel,
        // la sonnerie doit continuer — couper le son sans report derrière laisserait un réveil
        // muet jusqu'au bout, pire que pas de report du tout.
        if (!AlarmScheduler(this).scheduleSnooze(id, at, scheduledAtMs)) {
            Log.e(TAG, "Report refusé par le système : la sonnerie continue")
            runCatching {
                Toast.makeText(
                    applicationContext,
                    "Report impossible : la sonnerie continue",
                    Toast.LENGTH_LONG,
                ).show()
            }
            return
        }
        AlarmSession.registerSnooze(this, id)
        // Sans cette annonce, l'interface gardait le réveil en « sonnerie » alors qu'il s'était
        // tu : un état visible à l'écran mais faux, et aucun moyen de savoir quand ça revient.
        // `scheduledAtEpochMs` porte l'heure du rappel, `startedAtEpochMs` celle du départ.
        AlarmEventBridge.send(
            NativeAlarmEvent(
                alarmId = id,
                state = NativeAlarmState.SNOOZED,
                occurredAtEpochMs = System.currentTimeMillis(),
                scheduledAtEpochMs = at,
                startedAtEpochMs = startedAtMs,
                durationSeconds = AlarmSession.elapsedSeconds(),
                attempts = AlarmSession.attempts.toLong(),
                message = null,
            ),
        )
        releaseRingingResources()
        AlarmSession.end(this)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    /**
     * Dénouement de la sonnerie remplacée par une autre.
     *
     * Sans cette écriture, un chevauchement faisait disparaître le premier réveil : ni la file
     * d'historique native, ni l'événement terminal vers Flutter, ni la purge du ponctuel
     * consommé n'intervenaient — la première alarme n'avait jamais existé.
     */
    private fun recordInterruption(interruptedId: String) {
        val now = System.currentTimeMillis()
        val duration = if (startedAtMs > 0L) ((now - startedAtMs) / 1000L).coerceAtLeast(0L) else 0L
        val attempts = AlarmSession.attempts.coerceAtLeast(1).toLong()
        val scheduled = if (scheduledAtMs > 0L) scheduledAtMs else now
        val started = if (startedAtMs > 0L) startedAtMs else now
        val message = "Interrompue par le déclenchement d'une autre sonnerie"
        runCatching {
            AlarmRunStore.get(this).append(
                NativeAlarmRun(
                    alarmId = interruptedId,
                    scheduledAtEpochMs = scheduled,
                    startedAtEpochMs = started,
                    durationSeconds = duration,
                    result = "failed",
                    attempts = attempts,
                    message = message,
                ),
            )
        }
        // L'événement referme l'état côté interface pendant qu'elle tourne ; le versement
        // natif ci-dessus couvre le cas inverse, interface éteinte. `addRunIfAbsent` dédouanne,
        // les deux chemins n'écrivent qu'une ligne.
        AlarmEventBridge.send(
            NativeAlarmEvent(
                alarmId = interruptedId,
                state = NativeAlarmState.FAILED,
                occurredAtEpochMs = now,
                scheduledAtEpochMs = scheduled,
                startedAtEpochMs = started,
                durationSeconds = duration,
                attempts = attempts,
                message = message,
            ),
        )
        // Le réveil remplacé n'a plus de mission ni de session : un ponctuel déjà joué ne doit
        // pas rester enregistré sans jamais être purgé par un arrêt qui n'arrivera pas.
        runCatching { AlarmScheduler(this).forgetIfConsumed(interruptedId) }
    }

    /**
     * Ramène l'écran de sonnerie au premier plan.
     *
     * Le premier lancement profite de la fenêtre d'autorisation accordée par `setAlarmClock()`.
     * Les relances ultérieures (retour à l'accueil, bascule vers une autre application) exigent
     * l'autorisation « Afficher par-dessus les autres applications », exposée dans le centre de
     * protection. Sans elle, la notification plein écran reste le seul recours.
     */
    private fun launchAlarmUi(alarmId: String) {
        runCatching { startActivity(MissionRouter.intent(this, alarmId)) }
            .onFailure { error -> Log.w(TAG, "Relance de l'écran de sonnerie refusée par le système", error) }
    }

    private fun startSound() {
        soundCandidates = BundledAlarmSound.candidates(this, soundPlan.soundUri)
        soundCandidateIndex = 0
        openNextSoundCandidate()
    }

    /**
     * Ouvre la sonnerie sans bloquer le thread principal.
     *
     * `prepare()` lisait la source ici même, dans `onStartCommand` : une sonnerie choisie chez un
     * fournisseur de documents — nuage, carte lente, fichier distant — pouvait geler
     * l'application à la seconde exacte du réveil, et Android tue une application gelée.
     * `prepareAsync` rend la main immédiatement ; l'échec arrive alors par rappel, d'où cette
     * chaîne de repli explicite là où une simple boucle suffisait.
     */
    private fun openNextSoundCandidate() {
        val uri = soundCandidates.getOrNull(soundCandidateIndex)
        if (uri == null) {
            Log.e(TAG, "Aucune source de sonnerie n'a pu être lue")
            if (soundPlan.backupSound) startBackupSound()
            return
        }
        soundCandidateIndex++
        var openingPlayer: MediaPlayer? = null
        val player = runCatching {
            MediaPlayer().apply {
                openingPlayer = this
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                setDataSource(this@AlarmService, uri)
                isLooping = true
                val opening = openingFraction().toFloat()
                setVolume(opening, opening)
                setOnPreparedListener { prepared ->
                    if (mediaPlayer === prepared) {
                        runCatching { prepared.start() }.onFailure {
                            mediaPlayer = null
                            runCatching { prepared.release() }
                            openNextSoundCandidate()
                        }
                    }
                }
                setOnErrorListener { failed, what, extra ->
                    Log.w(TAG, "Sonnerie en échec ($what/$extra), candidat suivant")
                    // Une erreur arrivée après la libération ne doit rien relancer : la sonnerie
                    // est déjà terminée, ou une autre source joue.
                    if (mediaPlayer === failed) {
                        mediaPlayer = null
                        runCatching { failed.release() }
                        openNextSoundCandidate()
                    }
                    true
                }
                prepareAsync()
            }
        }.onFailure { error ->
            runCatching { openingPlayer?.release() }
            Log.w(TAG, "Source de sonnerie indisponible : ${error.javaClass.simpleName}")
        }.getOrNull()
        if (player == null) {
            openNextSoundCandidate()
            return
        }
        mediaPlayer = player
    }

    /**
     * Réveil en douceur.
     *
     * Le volume part d'une fraction basse et rejoint le niveau choisi au terme de la durée
     * réglée. Durée nulle : le niveau plein est appliqué immédiatement.
     */
    private fun startVolumeRamp() {
        val target = soundPlan.volumeFraction
        val seconds = soundPlan.gentleWakeSeconds
        if (seconds <= 0) {
            applyVolume(target)
            return
        }
        applyVolume(target * GENTLE_START)
        val stepMs = (seconds * 1000L) / RAMP_STEPS
        for (step in 1..RAMP_STEPS) {
            val fraction = target * (GENTLE_START + (1.0 - GENTLE_START) * step / RAMP_STEPS)
            handler.postDelayed({ applyVolume(fraction) }, stepMs * step)
        }
    }

    private fun openingFraction(): Double =
        if (soundPlan.gentleWakeSeconds <= 0) {
            soundPlan.volumeFraction
        } else {
            soundPlan.volumeFraction * GENTLE_START
        }

    private fun rememberOriginalVolume() {
        originalAlarmVolume =
            runCatching { audioManager.getStreamVolume(AudioManager.STREAM_ALARM) }.getOrNull()
    }

    /**
     * Applique un niveau sonore.
     *
     * `setStreamVolume` lève une `SecurityException` lorsque le mode Ne pas déranger est actif
     * sans l'autorisation d'accès aux règles de notification : le niveau est alors appliqué
     * directement au lecteur, ce qui garantit que la sonnerie continue au lieu de faire tomber
     * le service.
     */
    private fun applyVolume(fraction: Double) {
        val bounded = fraction.coerceIn(0.05, 1.0)
        val systemApplied = runCatching {
            val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            val target = ceil(max * bounded).toInt().coerceIn(1, max)
            audioManager.setStreamVolume(AudioManager.STREAM_ALARM, target, 0)
        }.isSuccess
        if (!systemApplied) {
            Log.w(TAG, "Volume système verrouillé : niveau appliqué au lecteur")
        }
        runCatching { mediaPlayer?.setVolume(bounded.toFloat(), bounded.toFloat()) }
    }

    private fun scheduleVibration() {
        if (!soundPlan.vibrate) return
        val delay = (soundPlan.gentleWakeSeconds * 1000L).coerceAtMost(60_000L)
        handler.postDelayed({ startVibration() }, delay)
    }

    /**
     * Bip de secours.
     *
     * Il prend le relais immédiatement si la sonnerie choisie n'a pas pu démarrer, et vient s'y
     * ajouter après deux minutes si le réveil dure : un fichier inaudible ne doit jamais laisser
     * quelqu'un dormir.
     */
    private fun scheduleBackupSound() {
        if (!soundPlan.backupSound) return
        if (mediaPlayer == null) {
            startBackupSound()
            return
        }
        handler.postDelayed({ startBackupSound() }, BACKUP_DELAY_MS)
    }

    private fun startBackupSound() {
        if (currentAlarmId == null || toneGenerator != null) return
        toneGenerator = runCatching {
            ToneGenerator(AudioManager.STREAM_ALARM, ToneGenerator.MAX_VOLUME)
        }.onFailure { error -> Log.w(TAG, "Bip de secours indisponible", error) }.getOrNull()
        val generator = toneGenerator ?: return
        val beep = object : Runnable {
            override fun run() {
                if (currentAlarmId == null) return
                runCatching { generator.startTone(ToneGenerator.TONE_CDMA_HIGH_L, 700) }
                handler.postDelayed(this, BACKUP_PERIOD_MS)
            }
        }
        handler.post(beep)
    }

    /**
     * Pression du temps : une voix annonce l'heure et la raison, puis les minutes perdues.
     */
    private fun startTimePressureVoice(hour: Long?, minute: Long?) {
        if (!soundPlan.timePressureVoice) return
        speaker = TextToSpeech(applicationContext) { status ->
            if (status != TextToSpeech.SUCCESS) return@TextToSpeech
            speakerReady = true
            runCatching {
                speaker?.language = Locale.FRANCE
                speaker?.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
            }
            val opening = buildString {
                if (hour != null && minute != null) {
                    append("Il est ")
                    append(hour)
                    append(" heure")
                    if (minute > 0L) {
                        append(" ")
                        append(minute)
                    }
                    append(". ")
                }
                if (alarmReason.isNotBlank()) append(alarmReason)
            }
            handler.post { speak(opening) }
            handler.postDelayed(timePressureTicker, VOICE_PERIOD_MS)
        }
    }

    private val timePressureTicker = object : Runnable {
        override fun run() {
            if (currentAlarmId == null) return
            val minutes = ((System.currentTimeMillis() - startedAtMs) / 60_000L)
                .coerceAtLeast(1L)
            speak("$minutes minute" + (if (minutes > 1L) "s" else "") + " perdue" + (if (minutes > 1L) "s" else "") + ".")
            handler.postDelayed(this, VOICE_PERIOD_MS)
        }
    }

    private fun speak(text: String) {
        if (!speakerReady || text.isBlank()) return
        runCatching {
            speaker?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "super-alarmy")
        }
    }

    private fun startVibration() {
        runCatching {
            val effect = VibrationEffect.createWaveform(longArrayOf(0, 650, 350), 0)
            vibrator().vibrate(effect)
            vibrating = true
        }.onFailure { error -> Log.w(TAG, "Vibration indisponible", error) }
    }

    private fun stopAlarm(requestedId: String?, overridden: Boolean) {
        if (requestedId != null && currentAlarmId != null && requestedId != currentAlarmId) return
        val id = currentAlarmId
        val stoppedAt = System.currentTimeMillis()
        val duration = if (startedAtMs > 0L) ((stoppedAt - startedAtMs) / 1000L).coerceAtLeast(0L) else 0L
        val scheduled = scheduledAtMs
        val started = startedAtMs
        val attempts = AlarmSession.attempts.coerceAtLeast(1).toLong()

        releaseRingingResources()
        AlarmSession.end(this)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()

        if (id != null) {
            runCatching {
                AlarmScheduler(this).cancelSnooze(id)
                AlarmSession.resetSnooze(this, id)
            }
            runCatching { AlarmScheduler(this).forgetIfConsumed(id) }
            // Consigne d'abord en local : la sonnerie fonctionne sans moteur Flutter, et
            // l'historique ne doit pas dépendre de la présence de l'interface au moment de
            // l'arrêt.
            runCatching {
                AlarmRunStore.get(this).append(
                    NativeAlarmRun(
                        alarmId = id,
                        scheduledAtEpochMs = if (scheduled > 0L) scheduled else stoppedAt,
                        startedAtEpochMs = if (started > 0L) started else stoppedAt,
                        durationSeconds = duration,
                        result = if (overridden) "overridden" else "completed",
                        attempts = attempts,
                        message = if (overridden) "Dérogation sûre confirmée" else null,
                    ),
                )
            }
            AlarmEventBridge.send(
                NativeAlarmEvent(
                    alarmId = id,
                    state = if (overridden) NativeAlarmState.OVERRIDDEN else NativeAlarmState.COMPLETED,
                    occurredAtEpochMs = stoppedAt,
                    scheduledAtEpochMs = if (scheduled > 0L) scheduled else stoppedAt,
                    startedAtEpochMs = if (started > 0L) started else stoppedAt,
                    durationSeconds = duration,
                    attempts = attempts,
                    message = if (overridden) "Dérogation sûre confirmée" else null,
                ),
            )
        }
    }

    private fun releaseRingingResources() {
        handler.removeCallbacksAndMessages(null)
        runCatching { toneGenerator?.stopTone() }
        runCatching { toneGenerator?.release() }
        toneGenerator = null
        runCatching { speaker?.stop() }
        runCatching { speaker?.shutdown() }
        speaker = null
        speakerReady = false
        runCatching { mediaPlayer?.stop() }
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
        restoreVolume()
        cancelVibration()
        wakeLock?.takeIf { it.isHeld }?.let { runCatching { it.release() } }
        wakeLock = null
        currentAlarmId = null
        startedAtMs = 0L
        scheduledAtMs = 0L
    }

    private fun restoreVolume() {
        originalAlarmVolume?.let { volume ->
            runCatching { audioManager.setStreamVolume(AudioManager.STREAM_ALARM, volume, 0) }
        }
        originalAlarmVolume = null
    }

    private fun cancelVibration() {
        if (!vibrating) return
        runCatching { vibrator().cancel() }
        vibrating = false
    }

    private fun vibrator(): Vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        getSystemService(VibratorManager::class.java).defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    }

    private fun acquireWakeLock() {
        val powerManager = getSystemService(PowerManager::class.java)
        wakeLock = runCatching {
            powerManager.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "super_alarmy:alarm_engine",
            ).apply { acquire(30 * 60 * 1_000L) }
        }.getOrNull()
    }

    private fun buildNotification(alarmId: String, reason: String): Notification {
        val fullScreenIntent = PendingIntent.getActivity(
            this,
            AlarmScheduler.requestCodeFor(this, alarmId),
            MissionRouter.intent(this, alarmId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Il est temps de vous lever")
            .setContentText(reason.ifBlank { "Votre engagement vous attend." })
            .setCategory(Notification.CATEGORY_ALARM)
            .setOngoing(true)
            .setAutoCancel(false)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(fullScreenIntent)
            .setFullScreenIntent(fullScreenIntent, true)
            .addAction(Notification.Action.Builder(null, "Ouvrir la mission", fullScreenIntent).build())
            .build()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Réveils actifs",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Sonnerie et mission des réveils scellés"
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setSound(null, null)
            enableVibration(false)
            setBypassDnd(true)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    override fun onDestroy() {
        releaseRingingResources()
        AlarmSession.end(this)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "app.superalarmy.action.START_ALARM"
        const val ACTION_STOP = "app.superalarmy.action.STOP_ALARM"
        const val ACTION_OVERRIDE = "app.superalarmy.action.OVERRIDE_ALARM"
        const val ACTION_SNOOZE = "app.superalarmy.action.SNOOZE_ALARM"
        const val EXTRA_SCHEDULED_AT = "scheduled_at"
        private const val TAG = "SuperAlarmyService"
        const val CHANNEL_ID = "super_alarmy_ringing"
        private const val NOTIFICATION_ID = 4107
        private const val WATCHDOG_INTERVAL_MS = 2_500L
        private const val GENTLE_START = 0.12
        private const val RAMP_STEPS = 24
        private const val BACKUP_DELAY_MS = 120_000L
        private const val BACKUP_PERIOD_MS = 1_400L
        private const val VOICE_PERIOD_MS = 45_000L
    }
}
