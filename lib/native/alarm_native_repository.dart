import 'alarm_api.g.dart';

class AlarmNativeRepository {
  AlarmNativeRepository({AlarmNativeApi? api}) : _api = api ?? AlarmNativeApi();

  final AlarmNativeApi _api;

  Future<void> schedule(NativeAlarmRecord alarm) => _api.schedule(alarm);
  Future<void> reprogram(NativeAlarmRecord alarm) => _api.reprogram(alarm);
  Future<void> cancel(String alarmId) => _api.cancel(alarmId);
  Future<void> delete(String alarmId) => _api.delete(alarmId);
  Future<NativeProtectionStatus> protectionStatus() =>
      _api.getProtectionStatus();
  Future<void> openProtectionSettings(String protection) =>
      _api.openProtectionSettings(protection);

  /// Retire la protection contre la désinstallation.
  ///
  /// Renvoie `false` quand un cycle de réveil est engagé — sonnerie ou report
  /// en attente : c'est le moment précis où la protection doit tenir.
  Future<bool> releaseUninstallProtection() =>
      _api.releaseUninstallProtection();
  Future<void> startMission(String alarmId, NativeMissionMode mode) =>
      _api.startMission(alarmId, mode);
  Future<void> stopRinging(String alarmId) => _api.stopRinging(alarmId);
  Future<String?> consumeLaunchAlarmId() => _api.consumeLaunchAlarmId();

  /// Initialise l'enrôlement avec les photos existantes lors d'une modification.
  Future<void> prepareEnrollment(String? alarmId) =>
      _api.prepareEnrollment(alarmId);

  /// Nombre de vues réellement enregistrées pour l'empreinte en cours de création.
  Future<int> enrollmentCaptureCount() => _api.getEnrollmentCaptureCount();
  Future<void> clearEnrollment() => _api.clearEnrollment();

  /// Dénouements enregistrés pendant que l'interface était fermée.
  Future<List<NativeAlarmRun>> consumePendingRuns() =>
      _api.consumePendingRuns();

  /// Acquitte le transfert : la file native n'est purgée qu'après l'enregistrement en base.
  Future<void> confirmPendingRuns() => _api.confirmPendingRuns();

  /// Écran demandé par la couche native lors du lancement (sortie d'urgence, repli).
  Future<String?> consumeLaunchRoute() => _api.consumeLaunchRoute();

  /// Sélecteur de sonnerie d'Android. `null` si la personne annule.
  Future<NativeSoundChoice?> pickAlarmSound(String currentUri) =>
      _api.pickAlarmSound(currentUri);
  Future<void> previewSound(String soundPlanJson) =>
      _api.previewSound(soundPlanJson);
  Future<void> stopSoundPreview() => _api.stopSoundPreview();

  /// État de la sonnerie côté Android : sert à restaurer l'écran de mission après un
  /// redémarrage du moteur Flutter.
  Future<NativeRingingStatus> ringingStatus() => _api.getRingingStatus();
}
