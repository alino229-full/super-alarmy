import 'package:flutter_test/flutter_test.dart';
import 'package:super_alarmy/domain/alarm_sound.dart';

void main() {
  group('AlarmSoundPlan', () {
    test('utilise le son intégré par défaut', () {
      expect(AlarmSoundPlan.defaults.soundUri, isEmpty);
      expect(AlarmSoundPlan.defaults.soundLabel, 'Wake Up You Lazy');
    });

    test('un ancien réveil sans URI adopte le nouveau son intégré', () {
      final AlarmSoundPlan restored = AlarmSoundPlan.decode(
        '{"soundUri":"","soundLabel":"Sonnerie du téléphone"}',
      );
      expect(restored.soundUri, isEmpty);
      expect(restored.soundLabel, 'Wake Up You Lazy');
    });

    test('conserve les réglages au passage en JSON', () {
      const AlarmSoundPlan plan = AlarmSoundPlan(
        soundUri: 'content://media/42',
        soundLabel: 'Wake up',
        volumePercent: 80,
        vibrate: false,
        gentleWakeSeconds: 300,
        timePressureVoice: true,
        backupSound: true,
        snoozeEnabled: true,
        snoozeMinutes: 10,
        snoozeMaxRepeats: 2,
      );
      final AlarmSoundPlan restored = AlarmSoundPlan.decode(plan.encode());
      expect(restored.soundUri, 'content://media/42');
      expect(restored.soundLabel, 'Wake up');
      expect(restored.volumePercent, 80);
      expect(restored.vibrate, isFalse);
      expect(restored.gentleWakeSeconds, 300);
      expect(restored.timePressureVoice, isTrue);
      expect(restored.snoozeEnabled, isTrue);
      expect(restored.snoozeMinutes, 10);
      expect(restored.snoozeMaxRepeats, 2);
    });

    test('retombe sur des réglages sûrs quand la donnée est illisible', () {
      // Un réveil ne doit jamais rester muet à cause d'une préférence corrompue.
      for (final String raw in <String>[
        '',
        '   ',
        'pas du json',
        '[]',
        '{"volumePercent":"fort"}',
      ]) {
        final AlarmSoundPlan plan = AlarmSoundPlan.decode(raw);
        expect(plan.volumePercent, 100);
        expect(plan.backupSound, isTrue);
        expect(plan.snoozeEnabled, isFalse);
      }
    });

    test('ramène les valeurs hors barème sur l’option la plus proche', () {
      expect(
        AlarmSoundPlan.decode('{"gentleWakeSeconds":50}').gentleWakeSeconds,
        60,
      );
      // À égalité, l'option la plus courte l'emporte : mieux vaut un réveil plus tôt.
      expect(
        AlarmSoundPlan.decode('{"gentleWakeSeconds":45}').gentleWakeSeconds,
        30,
      );
      expect(
        AlarmSoundPlan.decode('{"gentleWakeSeconds":-10}').gentleWakeSeconds,
        0,
      );
      expect(AlarmSoundPlan.decode('{"snoozeMinutes":4}').snoozeMinutes, 5);
      expect(
        AlarmSoundPlan.decode('{"snoozeMaxRepeats":99}').snoozeMaxRepeats,
        5,
      );
      expect(AlarmSoundPlan.decode('{"volumePercent":250}').volumePercent, 100);
      expect(AlarmSoundPlan.decode('{"volumePercent":0}').volumePercent, 10);
    });

    test('résume les réglages pour l’écran de configuration', () {
      expect(
        const AlarmSoundPlan(gentleWakeSeconds: 0).gentleLabel,
        'Désactivé',
      );
      expect(
        const AlarmSoundPlan(gentleWakeSeconds: 30).gentleLabel,
        '30 secondes',
      );
      expect(
        const AlarmSoundPlan(gentleWakeSeconds: 600).gentleLabel,
        '10 minutes',
      );
      expect(const AlarmSoundPlan().snoozeLabel, 'Désactivé');
      expect(
        const AlarmSoundPlan(
          snoozeEnabled: true,
          snoozeMinutes: 5,
          snoozeMaxRepeats: 5,
        ).snoozeLabel,
        '5 min, 5 fois',
      );
    });
  });
}
