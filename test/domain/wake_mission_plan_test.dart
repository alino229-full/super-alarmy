import 'package:flutter_test/flutter_test.dart';
import 'package:super_alarmy/domain/alarm_models.dart';

void main() {
  group('WakeMissionPlan', () {
    test('conserve l’ordre et les réglages des cinq missions', () {
      const List<WakeMission> source = <WakeMission>[
        WakeMission.math(target: 7, difficulty: 3),
        WakeMission.steps(target: 50),
        WakeMission.placePhoto(),
        WakeMission.squats(target: 15),
        WakeMission.shake(target: 30),
      ];

      final List<WakeMission> decoded = WakeMissionPlan.decode(
        WakeMissionPlan.encode(source),
      );

      expect(
        decoded.map((WakeMission mission) => mission.kind),
        <WakeMissionKind>[
          WakeMissionKind.math,
          WakeMissionKind.steps,
          WakeMissionKind.placePhoto,
          WakeMissionKind.squats,
          WakeMissionKind.shake,
        ],
      );
      expect(decoded.first.target, 7);
      expect(decoded.first.difficulty, 3);
    });

    test('retombe sur la mission photo sûre si les données sont invalides', () {
      final List<WakeMission> decoded = WakeMissionPlan.decode('pas du json');

      expect(decoded, hasLength(1));
      expect(decoded.single.kind, WakeMissionKind.placePhoto);
    });

    test('la photo devient facultative quand elle quitte la chaîne', () {
      const AlarmDraft withPhoto = AlarmDraft(hour: 7, minute: 0);
      final AlarmDraft withoutPhoto = withPhoto.copyWith(
        missions: const <WakeMission>[WakeMission.math(), WakeMission.steps()],
      );

      expect(withPhoto.needsPhotoReference, isTrue);
      expect(withoutPhoto.needsPhotoReference, isFalse);
    });
  });
}
