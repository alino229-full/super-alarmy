import 'package:flutter_test/flutter_test.dart';
import 'package:super_alarmy/domain/alarm_models.dart';

void main() {
  group('AlarmSchedule.nextOccurrence', () {
    test('programme le lendemain lorsque l’heure du jour est passée', () {
      final DateTime now = DateTime(2026, 8, 23, 9, 0);
      final DateTime next = AlarmSchedule.nextOccurrence(
        now: now,
        hour: 7,
        minute: 30,
      );
      expect(next, DateTime(2026, 8, 24, 7, 30));
    });

    test('respecte une récurrence en semaine', () {
      final DateTime sunday = DateTime(2026, 8, 23, 22, 0);
      final DateTime next = AlarmSchedule.nextOccurrence(
        now: sunday,
        hour: 6,
        minute: 45,
        weekdays: <int>{1, 2, 3, 4, 5},
      );
      expect(next, DateTime(2026, 8, 24, 6, 45));
    });

    test('saute un jour non sélectionné', () {
      final DateTime monday = DateTime(2026, 8, 24, 7, 0);
      final DateTime next = AlarmSchedule.nextOccurrence(
        now: monday,
        hour: 6,
        minute: 30,
        weekdays: <int>{1, 3},
      );
      expect(next, DateTime(2026, 8, 26, 6, 30));
    });

    test('garde l’heure murale lors d’un changement d’heure', () {
      // Le calcul doit rester calendaire : une arithmétique en durée décalerait le réveil d'une
      // heure dans les fuseaux qui changent d'heure cette nuit-là.
      final DateTime beforeShift = DateTime(2027, 3, 27, 9, 0);
      final DateTime next = AlarmSchedule.nextOccurrence(
        now: beforeShift,
        hour: 7,
        minute: 0,
      );
      expect(next.hour, 7);
      expect(next.minute, 0);
      expect(next.day, 28);
    });

    test('traverse une semaine complète sans dériver', () {
      final DateTime now = DateTime(2026, 8, 24, 8, 0);
      final DateTime next = AlarmSchedule.nextOccurrence(
        now: now,
        hour: 7,
        minute: 0,
        weekdays: <int>{1},
      );
      expect(next, DateTime(2026, 8, 31, 7, 0));
    });
  });

  group('verrouillage', () {
    test('verrouille exactement deux heures avant', () {
      final DateTime trigger = DateTime(2026, 8, 24, 7);
      final DateTime lock = AlarmSchedule.lockAt(
        now: DateTime(2026, 8, 23, 20),
        triggerAt: trigger,
        kind: StrictLockKind.oneHourBefore,
      );
      expect(lock, DateTime(2026, 8, 24, 5));
      expect(
        AlarmSchedule.isLocked(now: DateTime(2026, 8, 24, 5), lockAt: lock),
        isTrue,
      );
    });

    test('les anciens modes convergent vers la même règle', () {
      final DateTime trigger = DateTime(2026, 8, 24, 7);
      final DateTime lock = AlarmSchedule.lockAt(
        now: DateTime(2026, 8, 23, 10),
        triggerAt: trigger,
        kind: StrictLockKind.fixedTime,
        fixedHour: 21,
      );
      final DateTime legacyImmediate = AlarmSchedule.lockAt(
        now: DateTime(2026, 8, 23, 10),
        triggerAt: trigger,
        kind: StrictLockKind.immediate,
      );
      expect(lock, DateTime(2026, 8, 24, 5));
      expect(legacyImmediate, lock);
    });

    test(
      'autorise une correction avant la limite et la bloque à la limite',
      () {
        final DateTime trigger = DateTime(2026, 8, 24, 7);
        expect(
          AlarmSchedule.isModificationLocked(
            now: DateTime(2026, 8, 24, 4, 59),
            triggerAt: trigger,
          ),
          isFalse,
        );
        expect(
          AlarmSchedule.isModificationLocked(
            now: DateTime(2026, 8, 24, 5),
            triggerAt: trigger,
          ),
          isTrue,
        );
      },
    );
  });

  group('répétition', () {
    test('nomme les combinaisons courantes et libres', () {
      expect(AlarmSchedule.weekdaysLabel(<int>{}), 'Une seule fois');
      expect(AlarmSchedule.weekdaysLabel(<int>{1, 2, 3, 4, 5}), 'Lun — Ven');
      expect(AlarmSchedule.weekdaysLabel(<int>{6, 7}), 'Week-end');
      expect(
        AlarmSchedule.weekdaysLabel(<int>{1, 2, 3, 4, 5, 6, 7}),
        'Tous les jours',
      );
      expect(AlarmSchedule.weekdaysLabel(<int>{2, 4}), 'Mar · Jeu');
    });

    test('convertit les jours vers le CSV stocké et inversement', () {
      expect(AlarmSchedule.csvFrom(<int>{5, 1, 3}), '1,3,5');
      expect(AlarmSchedule.csvTo('1,3,5'), <int>{1, 3, 5});
      expect(AlarmSchedule.csvTo(''), isEmpty);
    });
  });

  group('phrase de dérogation', () {
    test('accepte l’apostrophe droite des claviers Android', () {
      expect(OverridePhrase.matches("J'abandonne ce réveil"), isTrue);
    });

    test('accepte la casse et les espaces surnuméraires', () {
      expect(OverridePhrase.matches('  j’abandonne  ce  réveil '), isTrue);
    });

    test('refuse une phrase approximative', () {
      expect(OverridePhrase.matches('j abandonne ce reveil'), isFalse);
      expect(OverridePhrase.matches('abandonne'), isFalse);
      expect(OverridePhrase.matches(''), isFalse);
    });
  });

  group('empreinte du lieu', () {
    test('n’est prête qu’avec trois vues réellement enregistrées', () {
      const AlarmDraft draft = AlarmDraft(hour: 7, minute: 0);
      expect(draft.referenceCaptured, isFalse);
      expect(draft.copyWith(captureCount: 2).referenceCaptured, isFalse);
      expect(draft.copyWith(captureCount: 3).referenceCaptured, isTrue);
    });
  });

  test('le secours ciel respecte le délai configuré', () {
    final DateTime ringing = DateTime(2026, 8, 24, 7);
    expect(
      AlarmSchedule.skyFallbackAvailableAt(ringing, 5),
      DateTime(2026, 8, 24, 7, 5),
    );
    expect(
      AlarmSchedule.skyFallbackAvailableAt(ringing, 15),
      DateTime(2026, 8, 24, 7, 15),
    );
  });
  test('un jour hors bornes est écarté à la lecture du CSV', () {
    // Une donnée abîmée ne doit pas atteindre `nextOccurrence`, appelée pendant la
    // construction de l'accueil : une exception y vide l'écran au lieu de manquer une ligne.
    expect(AlarmSchedule.csvTo('1,9,3,0,-2'), <int>{1, 3});
    expect(AlarmSchedule.csvTo('8'), isEmpty);
  });

  test('une récurrence entièrement invalide retombe sur le prochain jour', () {
    final DateTime now = DateTime(2026, 8, 24, 8, 0);
    expect(
      AlarmSchedule.nextOccurrence(
        now: now,
        hour: 7,
        minute: 0,
        weekdays: <int>{9},
      ),
      DateTime(2026, 8, 25, 7, 0),
    );
  });
}
