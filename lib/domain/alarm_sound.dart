import 'dart:convert';

/// Réglages sonores d'un réveil.
///
/// Ils voyagent en JSON, comme le plan de missions : une seule colonne en base et un seul champ
/// natif, ce qui évite de faire migrer le schéma à chaque nouvelle option.
class AlarmSoundPlan {
  const AlarmSoundPlan({
    this.soundUri = '',
    this.soundLabel = 'Wake Up You Lazy',
    this.volumePercent = 100,
    this.vibrate = true,
    this.gentleWakeSeconds = 30,
    this.timePressureVoice = false,
    this.backupSound = true,
    this.snoozeEnabled = false,
    this.snoozeMinutes = 5,
    this.snoozeMaxRepeats = 3,
  });

  /// URI du fichier choisi. Vide : sonnerie intégrée à l'application.
  final String soundUri;
  final String soundLabel;
  final int volumePercent;
  final bool vibrate;

  /// Durée de la montée progressive du volume. `0` : volume plein immédiatement.
  final int gentleWakeSeconds;

  /// Une voix annonce l'heure, la raison, puis le temps perdu.
  final bool timePressureVoice;

  /// Bip fort de secours si la sonnerie choisie reste inaudible.
  final bool backupSound;

  final bool snoozeEnabled;
  final int snoozeMinutes;
  final int snoozeMaxRepeats;

  static const List<int> gentleOptions = <int>[0, 15, 30, 60, 300, 600];
  static const List<int> snoozeIntervals = <int>[1, 5, 10];
  static const List<int> snoozeRepeats = <int>[1, 2, 3, 5];

  static const AlarmSoundPlan defaults = AlarmSoundPlan();

  AlarmSoundPlan copyWith({
    String? soundUri,
    String? soundLabel,
    int? volumePercent,
    bool? vibrate,
    int? gentleWakeSeconds,
    bool? timePressureVoice,
    bool? backupSound,
    bool? snoozeEnabled,
    int? snoozeMinutes,
    int? snoozeMaxRepeats,
  }) => AlarmSoundPlan(
    soundUri: soundUri ?? this.soundUri,
    soundLabel: soundLabel ?? this.soundLabel,
    volumePercent: volumePercent ?? this.volumePercent,
    vibrate: vibrate ?? this.vibrate,
    gentleWakeSeconds: gentleWakeSeconds ?? this.gentleWakeSeconds,
    timePressureVoice: timePressureVoice ?? this.timePressureVoice,
    backupSound: backupSound ?? this.backupSound,
    snoozeEnabled: snoozeEnabled ?? this.snoozeEnabled,
    snoozeMinutes: snoozeMinutes ?? this.snoozeMinutes,
    snoozeMaxRepeats: snoozeMaxRepeats ?? this.snoozeMaxRepeats,
  );

  String get gentleLabel => switch (gentleWakeSeconds) {
    <= 0 => 'Désactivé',
    < 60 => '$gentleWakeSeconds secondes',
    60 => '60 secondes',
    _ => '${gentleWakeSeconds ~/ 60} minutes',
  };

  String get snoozeLabel => snoozeEnabled
      ? '$snoozeMinutes min, $snoozeMaxRepeats fois'
      : 'Désactivé';

  String get volumeLabel => '$volumePercent %';

  Map<String, Object> toJson() => <String, Object>{
    'soundUri': soundUri,
    'soundLabel': soundLabel,
    'volumePercent': volumePercent,
    'vibrate': vibrate,
    'gentleWakeSeconds': gentleWakeSeconds,
    'timePressureVoice': timePressureVoice,
    'backupSound': backupSound,
    'snoozeEnabled': snoozeEnabled,
    'snoozeMinutes': snoozeMinutes,
    'snoozeMaxRepeats': snoozeMaxRepeats,
  };

  String encode() => jsonEncode(toJson());

  /// Toute valeur illisible retombe sur un réglage sûr : un réveil ne doit jamais rester muet
  /// à cause d'une préférence corrompue.
  static AlarmSoundPlan decode(String? raw) {
    if (raw == null || raw.trim().isEmpty) return defaults;
    try {
      final Object? decoded = jsonDecode(raw);
      if (decoded is! Map<String, dynamic>) return defaults;
      final String soundUri = decoded['soundUri'] as String? ?? '';
      return AlarmSoundPlan(
        soundUri: soundUri,
        soundLabel: soundUri.isEmpty
            ? defaults.soundLabel
            : (decoded['soundLabel'] as String?)?.trim().isNotEmpty == true
            ? decoded['soundLabel'] as String
            : 'Fichier audio choisi',
        volumePercent: ((decoded['volumePercent'] as num?)?.toInt() ?? 100)
            .clamp(10, 100),
        vibrate: decoded['vibrate'] as bool? ?? true,
        gentleWakeSeconds: _closest(
          (decoded['gentleWakeSeconds'] as num?)?.toInt() ?? 30,
          gentleOptions,
        ),
        timePressureVoice: decoded['timePressureVoice'] as bool? ?? false,
        backupSound: decoded['backupSound'] as bool? ?? true,
        snoozeEnabled: decoded['snoozeEnabled'] as bool? ?? false,
        snoozeMinutes: _closest(
          (decoded['snoozeMinutes'] as num?)?.toInt() ?? 5,
          snoozeIntervals,
        ),
        snoozeMaxRepeats: _closest(
          (decoded['snoozeMaxRepeats'] as num?)?.toInt() ?? 3,
          snoozeRepeats,
        ),
      );
    } catch (_) {
      return defaults;
    }
  }

  static int _closest(int value, List<int> allowed) {
    if (allowed.contains(value)) return value;
    return allowed.reduce(
      (int a, int b) => (a - value).abs() <= (b - value).abs() ? a : b,
    );
  }
}
