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

  /// Écran demandé par la couche native lors du lancement (sortie d'urgence, repli).
  Future<String?> consumeLaunchRoute() => _api.consumeLaunchRoute();

  /// Réglages du message affiché après la mission.
  Future<NativeMotivationSettings> motivationSettings() =>
      _api.getMotivationSettings();
  Future<void> setMotivationRemoteEnabled(bool enabled) =>
      _api.setMotivationRemoteEnabled(enabled);
  Future<void> setMotivationModel(String model) =>
      _api.setMotivationModel(model);

  /// La clé n'est jamais relue par l'interface : elle part directement au Keystore.
  Future<void> setMotivationApiKey(String? key) =>
      _api.setMotivationApiKey(key);
  Future<String> previewMotivation(String reason) =>
      _api.previewMotivation(reason);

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
