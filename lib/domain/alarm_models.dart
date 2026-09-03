import 'dart:convert';

import 'alarm_sound.dart';

enum AlarmState {
  draft,
  scheduled,
  locked,
  ringing,
  mission,
  completed,
  overridden,
  failed,
  snoozed,
}

enum StrictLockKind { immediate, oneHourBefore, fixedTime }

enum WakeMissionKind { placePhoto, math, steps, squats, shake }

/// Une étape de la chaîne qui doit être accomplie avant l'arrêt de la sonnerie.
class WakeMission {
  const WakeMission({
    required this.kind,
    required this.target,
    this.difficulty = 1,
  });

  const WakeMission.placePhoto()
    : kind = WakeMissionKind.placePhoto,
      target = 1,
      difficulty = 1;

  const WakeMission.math({this.target = 3, this.difficulty = 1})
    : kind = WakeMissionKind.math;

  const WakeMission.steps({this.target = 30, this.difficulty = 1})
    : kind = WakeMissionKind.steps;

  const WakeMission.squats({this.target = 10, this.difficulty = 1})
    : kind = WakeMissionKind.squats;

  const WakeMission.shake({this.target = 20, this.difficulty = 1})
    : kind = WakeMissionKind.shake;

  final WakeMissionKind kind;
  final int target;
  final int difficulty;

  WakeMission copyWith({int? target, int? difficulty}) => WakeMission(
    kind: kind,
    target: target ?? this.target,
    difficulty: difficulty ?? this.difficulty,
  );

  String get title => switch (kind) {
    WakeMissionKind.placePhoto => 'Photo du repère',
    WakeMissionKind.math => 'Calcul mental',
    WakeMissionKind.steps => 'Marche',
    WakeMissionKind.squats => 'Squats',
    WakeMissionKind.shake => 'Secouer',
  };

  String get detail => switch (kind) {
    WakeMissionKind.placePhoto => 'Montrer le lieu ou l’objet enregistré',
    WakeMissionKind.math =>
      '$target calcul${target > 1 ? 's' : ''} · ${switch (difficulty) {
        1 => 'facile',
        2 => 'soutenu',
        _ => 'intense',
      }}',
    WakeMissionKind.steps => '$target pas · $effortLabel',
    WakeMissionKind.squats => '$target répétitions · $effortLabel · caméra',
    WakeMissionKind.shake => '$target mouvements · $effortLabel',
  };

  /// Exigence de détection des missions physiques.
  ///
  /// La difficulté ne change pas le nombre à atteindre — c'est le rôle de [target] — mais la
  /// sévérité du capteur : un mode facile compte large, un mode difficile écarte tout ce qui ne
  /// ressemble pas au geste demandé.
  String get effortLabel => switch (difficulty) {
    1 => 'facile',
    2 => 'normal',
    _ => 'difficile',
  };

  Map<String, Object> toJson() => <String, Object>{
    'kind': kind.name,
    'target': target,
    'difficulty': difficulty,
  };

  static WakeMission? fromJson(Object? raw) {
    if (raw is! Map<String, dynamic>) return null;
    final WakeMissionKind? kind = WakeMissionKind.values
        .where((WakeMissionKind value) => value.name == raw['kind'])
        .firstOrNull;
    if (kind == null) return null;
    final int target = (raw['target'] as num?)?.toInt() ?? 1;
    final int difficulty = (raw['difficulty'] as num?)?.toInt() ?? 1;
    return WakeMission(
      kind: kind,
      target: target.clamp(1, 500),
      difficulty: difficulty.clamp(1, 3),
    );
  }
}

class WakeMissionPlan {
  const WakeMissionPlan._();

  static const int maximumMissions = 5;
  static const List<WakeMission> defaultMissions = <WakeMission>[
    WakeMission.placePhoto(),
  ];

  static String encode(List<WakeMission> missions) => jsonEncode(
    missions.map((WakeMission mission) => mission.toJson()).toList(),
  );

  static List<WakeMission> decode(String raw) {
    try {
      final Object? decoded = jsonDecode(raw);
      if (decoded is! List<Object?>) return defaultMissions;
      final List<WakeMission> missions = decoded
          .map(WakeMission.fromJson)
          .whereType<WakeMission>()
          .take(maximumMissions)
          .toList(growable: false);
      return missions.isEmpty ? defaultMissions : missions;
    } catch (_) {
      return defaultMissions;
    }
  }

  static String summary(List<WakeMission> missions) =>
      missions.map((WakeMission mission) => mission.title).join(' → ');
}

enum AlarmRunResult { completed, overridden, failed }

class AlarmDraft {
  const AlarmDraft({
    required this.hour,
    required this.minute,
    this.weekdays = const <int>{},
    this.reason = '',
    this.referenceLabel = '',
    this.captureCount = 0,
    this.lockKind = StrictLockKind.oneHourBefore,
    this.fixedLockHour = 21,
    this.fixedLockMinute = 0,
    this.skyFallbackDelayMinutes = 5,
    this.missions = WakeMissionPlan.defaultMissions,
    this.sound = AlarmSoundPlan.defaults,
  });

  final int hour;
  final int minute;
  final Set<int> weekdays;
  final String reason;
  final String referenceLabel;
  final int captureCount;
  final StrictLockKind lockKind;
  final int fixedLockHour;
  final int fixedLockMinute;
  final int skyFallbackDelayMinutes;
  final List<WakeMission> missions;
  final AlarmSoundPlan sound;

  static const int requiredCaptures = 3;

  /// Une empreinte n'est prête que lorsque les vues sont réellement enregistrées côté natif.
  bool get referenceCaptured => captureCount >= requiredCaptures;
  bool get needsPhotoReference => missions.any(
    (WakeMission mission) => mission.kind == WakeMissionKind.placePhoto,
  );

  AlarmDraft copyWith({
    int? hour,
    int? minute,
    Set<int>? weekdays,
    String? reason,
    String? referenceLabel,
    int? captureCount,
    StrictLockKind? lockKind,
    int? fixedLockHour,
    int? fixedLockMinute,
    int? skyFallbackDelayMinutes,
    List<WakeMission>? missions,
    AlarmSoundPlan? sound,
  }) {
    return AlarmDraft(
      hour: hour ?? this.hour,
      minute: minute ?? this.minute,
      weekdays: weekdays ?? this.weekdays,
      reason: reason ?? this.reason,
      referenceLabel: referenceLabel ?? this.referenceLabel,
      captureCount: captureCount ?? this.captureCount,
      lockKind: lockKind ?? this.lockKind,
      fixedLockHour: fixedLockHour ?? this.fixedLockHour,
      fixedLockMinute: fixedLockMinute ?? this.fixedLockMinute,
      skyFallbackDelayMinutes:
          skyFallbackDelayMinutes ?? this.skyFallbackDelayMinutes,
      missions: missions ?? this.missions,
      sound: sound ?? this.sound,
    );
  }
}

class AlarmSchedule {
  const AlarmSchedule._();

  static const Duration modificationLockBefore = Duration(hours: 2);

  /// Prochaine occurrence en heure locale.
  ///
  /// L'arithmétique est calendaire et non en durée : ajouter 24 heures décale le réveil d'une
  /// heure lors des changements d'heure d'été, alors que l'utilisateur attend « 7 h 00 » chaque
  /// jour. Le calcul reste ainsi aligné sur `ZonedDateTime.plusDays()` côté Android.
  static DateTime nextOccurrence({
    required DateTime now,
    required int hour,
    required int minute,
    Set<int> weekdays = const <int>{},
  }) {
    DateTime candidateAt(int offset) =>
        DateTime(now.year, now.month, now.day + offset, hour, minute);

    // Second filet, après [csvTo] : cette fonction est appelée pendant la construction de
    // l'accueil, où une exception vide l'écran au lieu de manquer une donnée.
    final Set<int> days = weekdays
        .where((int day) => day >= DateTime.monday && day <= DateTime.sunday)
        .toSet();

    if (days.isEmpty) {
      final DateTime today = candidateAt(0);
      return today.isAfter(now) ? today : candidateAt(1);
    }

    for (int offset = 0; offset <= 7; offset++) {
      final DateTime candidate = candidateAt(offset);
      if (days.contains(candidate.weekday) && candidate.isAfter(now)) {
        return candidate;
      }
    }
    throw StateError('Aucune prochaine occurrence calculable.');
  }

  static DateTime lockAt({
    required DateTime now,
    required DateTime triggerAt,
    required StrictLockKind kind,
    int fixedHour = 21,
    int fixedMinute = 0,
  }) => triggerAt.subtract(modificationLockBefore);

  static bool isModificationLocked({
    required DateTime now,
    required DateTime triggerAt,
  }) => !now.isBefore(triggerAt.subtract(modificationLockBefore));

  static bool isLocked({required DateTime now, required DateTime lockAt}) =>
      !now.isBefore(lockAt);

  static DateTime skyFallbackAvailableAt(
    DateTime ringingAt,
    int delayMinutes,
  ) => ringingAt.add(Duration(minutes: delayMinutes));

  /// Libellé de répétition lisible, y compris pour les combinaisons libres.
  static String weekdaysLabel(Set<int> weekdays) {
    if (weekdays.isEmpty) return 'Une seule fois';
    const List<String> names = <String>[
      'Lun',
      'Mar',
      'Mer',
      'Jeu',
      'Ven',
      'Sam',
      'Dim',
    ];
    final List<int> sorted = weekdays.toList()..sort();
    if (sorted.length == 7) return 'Tous les jours';
    if (sorted.join(',') == '1,2,3,4,5') return 'Lun — Ven';
    if (sorted.join(',') == '6,7') return 'Week-end';
    return sorted
        .where((int day) => day >= 1 && day <= 7)
        .map((int day) => names[day - 1])
        .join(' · ');
  }

  static String csvFrom(Set<int> weekdays) =>
      (weekdays.toList()..sort()).join(',');

  /// Un jour hors 1..7 ne correspond à aucun `DateTime.weekday` : le laisser passer faisait
  /// échouer [nextOccurrence] par épuisement de la boucle, en pleine construction de l'écran
  /// d'accueil. La donnée douteuse est écartée à la lecture, pas rattrapée plus loin.
  static Set<int> csvTo(String csv) => csv
      .split(',')
      .map((String value) => int.tryParse(value.trim()))
      .whereType<int>()
      .where((int day) => day >= DateTime.monday && day <= DateTime.sunday)
      .toSet();
}

/// Phrase exacte de la dérogation.
///
/// La comparaison stricte à une apostrophe typographique rendait la sortie d'urgence impossible :
/// les claviers Android produisent une apostrophe droite. La normalisation garde l'exigence de
/// recopie tout en acceptant les variantes de ponctuation, de casse et d'espaces.
class OverridePhrase {
  const OverridePhrase._();

  static const String display = 'J’abandonne ce réveil';

  static bool matches(String input) => _normalize(input) == _normalize(display);

  static String _normalize(String value) => value
      .trim()
      .toLowerCase()
      .replaceAll(RegExp(r"[‘’ʼ`´']"), "'")
      .replaceAll(RegExp(r'\s+'), ' ');
}
