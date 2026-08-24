import 'package:pigeon/pigeon.dart';

@ConfigurePigeon(
  PigeonOptions(
    dartOut: 'lib/native/alarm_api.g.dart',
    dartOptions: DartOptions(),
    kotlinOut:
        'android/app/src/main/kotlin/app/superalarmy/super_alarmy/bridge/AlarmApi.g.kt',
    kotlinOptions: KotlinOptions(
      package: 'app.superalarmy.super_alarmy.bridge',
    ),
  ),
)
enum NativeAlarmState {
  scheduled,
  locked,
  ringing,
  mission,
  completed,
  overridden,
  failed,
}

enum NativeMissionMode { enrollment, precisePlace, skyFallback }

class NativeAlarmRecord {
  NativeAlarmRecord({
    required this.id,
    required this.triggerAtEpochMs,
    required this.lockAtEpochMs,
    required this.hour,
    required this.minute,
    required this.weekdays,
    required this.reason,
    required this.referenceLabel,
    required this.skyFallbackDelayMinutes,
    required this.missionPlanJson,
    required this.soundPlanJson,
  });

  String id;
  int triggerAtEpochMs;
  int lockAtEpochMs;
  int hour;
  int minute;
  List<int> weekdays;
  String reason;
  String referenceLabel;
  int skyFallbackDelayMinutes;
  String missionPlanJson;
  String soundPlanJson;
}

class NativeProtectionStatus {
  NativeProtectionStatus({
    required this.exactAlarms,
    required this.notifications,
    required this.fullScreenIntent,
    required this.batteryOptimizationIgnored,
    required this.camera,
    required this.audio,
    required this.modelAvailable,
    required this.drawOverApps,
  });

  bool exactAlarms;
  bool notifications;
  bool fullScreenIntent;
  bool batteryOptimizationIgnored;
  bool camera;
  bool audio;
  bool modelAvailable;
  bool drawOverApps;
}

class NativeAlarmEvent {
  NativeAlarmEvent({
    required this.alarmId,
    required this.state,
    required this.occurredAtEpochMs,
    this.scheduledAtEpochMs = 0,
    this.startedAtEpochMs = 0,
    this.durationSeconds = 0,
    this.attempts = 0,
    this.message,
  });

  String alarmId;
  NativeAlarmState state;
  int occurredAtEpochMs;
  int scheduledAtEpochMs;
  int startedAtEpochMs;
  int durationSeconds;
  int attempts;
  String? message;
}

class NativeRingingStatus {
  NativeRingingStatus({
    this.alarmId,
    this.startedAtEpochMs = 0,
    this.skyFallbackDelayMinutes = 5,
    this.referenceLabel = '',
    this.hasReference = false,
  });

  String? alarmId;
  int startedAtEpochMs;
  int skyFallbackDelayMinutes;
  String referenceLabel;
  bool hasReference;
}

/// Dénouement enregistré côté Android.
///
/// La sonnerie doit fonctionner sans moteur Flutter : les exécutions sont conservées en local
/// puis versées à l'historique au prochain démarrage de l'interface.
class NativeAlarmRun {
  NativeAlarmRun({
    required this.alarmId,
    required this.scheduledAtEpochMs,
    required this.startedAtEpochMs,
    required this.durationSeconds,
    required this.result,
    required this.attempts,
    this.message,
  });

  String alarmId;
  int scheduledAtEpochMs;
  int startedAtEpochMs;
  int durationSeconds;
  String result;
  int attempts;
  String? message;
}

/// Réglages du message affiché après la mission.
class NativeMotivationSettings {
  NativeMotivationSettings({
    required this.remoteEnabled,
    required this.model,
    required this.hasApiKey,
  });

  bool remoteEnabled;
  String model;

  /// La clé elle-même ne remonte jamais à l'interface : seule son existence est exposée.
  bool hasApiKey;
}

/// Sonnerie choisie dans le sélecteur système.
class NativeSoundChoice {
  NativeSoundChoice({required this.uri, required this.label});

  String uri;
  String label;
}

@HostApi()
abstract class AlarmNativeApi {
  void schedule(NativeAlarmRecord alarm);
  void reprogram(NativeAlarmRecord alarm);

  /// Déprogramme temporairement le réveil sans effacer son empreinte photo.
  void cancel(String alarmId);

  /// Supprime définitivement le réveil et son empreinte photo locale.
  void delete(String alarmId);
  NativeProtectionStatus getProtectionStatus();
  void openProtectionSettings(String protection);
  void startMission(String alarmId, NativeMissionMode mode);
  void stopRinging(String alarmId);
  String? consumeLaunchAlarmId();

  /// Prépare le brouillon photo : vide pour une création, copie chiffrée pour une édition.
  void prepareEnrollment(String? alarmId);
  int getEnrollmentCaptureCount();
  void clearEnrollment();
  NativeRingingStatus getRingingStatus();
  List<NativeAlarmRun> consumePendingRuns();
  String? consumeLaunchRoute();
  NativeMotivationSettings getMotivationSettings();
  void setMotivationRemoteEnabled(bool enabled);
  void setMotivationModel(String model);
  void setMotivationApiKey(String? key);

  /// Génère un exemple de message : distant si le service est configuré, local sinon.
  @async
  String previewMotivation(String reason);

  /// Ouvre le sélecteur de sonnerie d'Android. `null` si la personne annule.
  @async
  NativeSoundChoice? pickAlarmSound(String currentUri);

  /// Écoute d'un extrait, avec le volume et la montée progressive du réglage.
  void previewSound(String soundPlanJson);
  void stopSoundPreview();
}

@FlutterApi()
abstract class AlarmEventApi {
  void onAlarmEvent(NativeAlarmEvent event);
  void onNavigationRequest(String alarmId, String route);
}
