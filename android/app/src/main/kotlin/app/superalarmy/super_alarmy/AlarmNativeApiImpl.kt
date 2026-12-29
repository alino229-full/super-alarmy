package app.superalarmy.super_alarmy

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import app.superalarmy.super_alarmy.bridge.AlarmNativeApi
import app.superalarmy.super_alarmy.bridge.NativeAlarmEvent
import app.superalarmy.super_alarmy.bridge.NativeAlarmRecord
import app.superalarmy.super_alarmy.bridge.NativeAlarmRun
import app.superalarmy.super_alarmy.bridge.NativeAlarmState
import app.superalarmy.super_alarmy.bridge.NativeMissionMode
import app.superalarmy.super_alarmy.bridge.NativeProtectionStatus
import app.superalarmy.super_alarmy.bridge.NativeRingingStatus
import app.superalarmy.super_alarmy.bridge.NativeSoundChoice

class AlarmNativeApiImpl(private val activity: MainActivity) : AlarmNativeApi {
    private val scheduler = AlarmScheduler(activity.applicationContext)
    private val references = MissionReferenceStore.get(activity)

    override fun schedule(alarm: NativeAlarmRecord) {
        scheduler.schedule(alarm)
        references.moveDraftToAlarm(alarm.id)
        AlarmEventBridge.send(
            NativeAlarmEvent(
                alarmId = alarm.id,
                state = if (alarm.lockAtEpochMs <= System.currentTimeMillis()) {
                    NativeAlarmState.LOCKED
                } else {
                    NativeAlarmState.SCHEDULED
                },
                occurredAtEpochMs = System.currentTimeMillis(),
                scheduledAtEpochMs = alarm.triggerAtEpochMs,
                startedAtEpochMs = 0,
                durationSeconds = 0,
                attempts = 0,
                message = null,
            ),
        )
    }

    override fun reprogram(alarm: NativeAlarmRecord) = scheduler.reprogram(alarm)

    override fun cancel(alarmId: String) {
        scheduler.cancel(alarmId)
    }

    override fun delete(alarmId: String) {
        scheduler.cancel(alarmId)
        references.clear(alarmId)
    }

    override fun getProtectionStatus(): NativeProtectionStatus {
        val alarmManager = activity.getSystemService(AlarmManager::class.java)
        val notificationManager = activity.getSystemService(NotificationManager::class.java)
        val powerManager = activity.getSystemService(PowerManager::class.java)
        val audioManager = activity.getSystemService(AudioManager::class.java)
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
        val channel = notificationManager.getNotificationChannel(AlarmService.CHANNEL_ID)
        val notifications = notificationManager.areNotificationsEnabled() &&
            channel?.importance != NotificationManager.IMPORTANCE_NONE
        val fullScreen = Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE || notificationManager.canUseFullScreenIntent()
        val battery = powerManager.isIgnoringBatteryOptimizations(activity.packageName)
        val camera = ContextCompat.checkSelfPermission(activity, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        // Les deux modèles comptent : la reconnaissance d'objet et la détection de posture. Le
        // centre annonçait « modèle embarqué » au vu du seul embedder, pendant qu'une mission de
        // squats pouvait être impossible à accomplir. Une mission insoluble est pire qu'absente.
        val model = hasAsset(MODEL_ASSET_PATH) && hasAsset(SquatActivity.MODEL_ASSET_PATH)
        // Un volume d'alarme à zéro rend la sonnerie inaudible : `getStreamMaxVolume` était
        // toujours positif et validait donc cette protection à tort.
        val audible = runCatching { audioManager.getStreamVolume(AudioManager.STREAM_ALARM) > 0 }.getOrDefault(false)
        val overlay = Settings.canDrawOverlays(activity)
        return NativeProtectionStatus(
            exactAlarms = exact,
            notifications = notifications,
            fullScreenIntent = fullScreen,
            batteryOptimizationIgnored = battery,
            camera = camera,
            audio = audible,
            modelAvailable = model,
            drawOverApps = overlay,
            uninstallProtected = UninstallProtectionAdmin.isActive(activity),
        )
    }

    private fun hasAsset(path: String): Boolean =
        runCatching { activity.assets.open(path).use { it.available() > 0 } }.getOrDefault(false)

    override fun releaseUninstallProtection(): Boolean =
        UninstallProtectionAdmin.release(activity)

    override fun openProtectionSettings(protection: String) {
        when (protection) {
            "camera" -> ActivityCompat.requestPermissions(activity, arrayOf(Manifest.permission.CAMERA), REQUEST_CAMERA)
            "notifications" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(activity, Manifest.permission.POST_NOTIFICATIONS) !=
                    PackageManager.PERMISSION_GRANTED &&
                !activity.getPreferences(android.content.Context.MODE_PRIVATE)
                    .getBoolean("notificationPromptShown", false)
            ) {
                activity.getPreferences(android.content.Context.MODE_PRIVATE)
                    .edit().putBoolean("notificationPromptShown", true).apply()
                ActivityCompat.requestPermissions(activity, arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_NOTIFICATIONS)
            } else {
                val manager = activity.getSystemService(NotificationManager::class.java)
                val channelBlocked = manager.areNotificationsEnabled() &&
                    manager.getNotificationChannel(AlarmService.CHANNEL_ID)?.importance == NotificationManager.IMPORTANCE_NONE
                val action = if (channelBlocked) Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS
                    else Settings.ACTION_APP_NOTIFICATION_SETTINGS
                activity.startActivity(Intent(action).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, activity.packageName)
                    if (channelBlocked) putExtra(Settings.EXTRA_CHANNEL_ID, AlarmService.CHANNEL_ID)
                })
            }
            "exact_alarm" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                activity.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, packageUri()))
            }
            "full_screen" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                activity.startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, packageUri()))
            }
            "battery" -> activity.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            "audio" -> activity.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS))
            "overlay" -> activity.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, packageUri()))
            "uninstall" -> activity.startActivity(
                UninstallProtectionAdmin.activationIntent(activity),
            )
            else -> activity.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri()))
        }
    }

    override fun startMission(alarmId: String, mode: NativeMissionMode) {
        if (AlarmSession.isActive && alarmId == AlarmSession.alarmId) {
            activity.startActivity(MissionRouter.intent(activity, alarmId))
            return
        }
        if (ContextCompat.checkSelfPermission(activity, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(activity, arrayOf(Manifest.permission.CAMERA), REQUEST_CAMERA)
            throw IllegalStateException("Autorisez la caméra, puis relancez la mission.")
        }
        activity.startActivity(
            Intent(activity, MissionActivity::class.java).apply {
                putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
                putExtra(MissionActivity.EXTRA_MODE, mode.raw)
            },
        )
    }

    override fun stopRinging(alarmId: String) {
        activity.startService(
            Intent(activity, AlarmService::class.java).apply {
                action = AlarmService.ACTION_OVERRIDE
                putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
            },
        )
    }

    override fun consumeLaunchAlarmId(): String? = activity.consumeLaunchAlarmId()

    override fun prepareEnrollment(alarmId: String?) =
        references.prepareDraftFromAlarm(alarmId)

    override fun getEnrollmentCaptureCount(): Long =
        references.count(MissionReferenceStore.DRAFT_ID).toLong()

    override fun clearEnrollment() = references.clear(MissionReferenceStore.DRAFT_ID)

    override fun getRingingStatus(): NativeRingingStatus {
        AlarmSession.restore(activity)
        val id = AlarmSession.alarmId
        val record = id?.let { AlarmStore(activity).get(it) }
        return NativeRingingStatus(
            alarmId = id,
            startedAtEpochMs = AlarmSession.startedAtMs,
            skyFallbackDelayMinutes = AlarmSession.skyFallbackDelayMinutes,
            referenceLabel = record?.referenceLabel.orEmpty(),
            hasReference = id != null && references.count(id) > 0,
        )
    }

    override fun consumePendingRuns(): List<NativeAlarmRun> =
        AlarmRunStore.get(activity).consume()

    override fun confirmPendingRuns() = AlarmRunStore.get(activity).confirm()

    override fun consumeLaunchRoute(): String? = activity.consumeLaunchRoute()

    override suspend fun pickAlarmSound(currentUri: String): NativeSoundChoice? =
        activity.pickAlarmSound(currentUri)

    override fun previewSound(soundPlanJson: String) {
        SoundPreview.start(activity, AlarmSoundPlan.decode(soundPlanJson))
    }

    override fun stopSoundPreview() = SoundPreview.stop()

    private fun packageUri(): Uri = Uri.parse("package:${activity.packageName}")

    companion object {
        const val MODEL_ASSET_PATH = "flutter_assets/assets/models/mobilenet_v3_small_075_224_embedder.tflite"
        private const val REQUEST_CAMERA = 4101
        private const val REQUEST_NOTIFICATIONS = 4102
    }
}
