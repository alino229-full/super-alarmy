import 'package:flutter_test/flutter_test.dart';
import 'package:super_alarmy/app/providers.dart';
import 'package:super_alarmy/data/app_database.dart';
import 'package:super_alarmy/domain/alarm_models.dart';
import 'package:super_alarmy/domain/alarm_sound.dart';

void main() {
  test('l’édition restaure toutes les données enregistrées du réveil', () {
    const List<WakeMission> missions = <WakeMission>[
      WakeMission.math(target: 6, difficulty: 2),
      WakeMission.steps(target: 40, difficulty: 3),
      WakeMission.squats(target: 15),
    ];
    const AlarmSoundPlan sound = AlarmSoundPlan(
      soundUri: 'content://alarm/test',
      soundLabel: 'Son test',
      volumePercent: 70,
      vibrate: false,
      gentleWakeSeconds: 60,
      timePressureVoice: true,
      backupSound: false,
      snoozeEnabled: true,
      snoozeMinutes: 10,
      snoozeMaxRepeats: 5,
    );
    final Alarm alarm = Alarm(
      id: 'alarm-edit-test',
      hour: 12,
      minute: 30,
      weekdaysCsv: '1,3,5',
      reason: 'Faire une séance de sport',
      referenceLabel: 'Mon tapis',
      triggerAtMs: DateTime(2026, 8, 24, 12, 30).millisecondsSinceEpoch,
      lockAtMs: DateTime(2026, 8, 24, 10, 30).millisecondsSinceEpoch,
      lockKind: StrictLockKind.oneHourBefore.name,
      state: 'scheduled',
      skyFallbackDelayMinutes: 10,
      missionPlanJson: WakeMissionPlan.encode(missions),
      soundPlanJson: sound.encode(),
      enabled: true,
      createdAt: DateTime(2026, 8, 20),
    );

    final AlarmDraft draft = alarmDraftFromAlarm(alarm);

    expect((draft.hour, draft.minute), (12, 30));
    expect(draft.weekdays, <int>{1, 3, 5});
    expect(draft.reason, 'Faire une séance de sport');
    expect(draft.referenceLabel, 'Mon tapis');
    expect(draft.skyFallbackDelayMinutes, 10);
    expect(
      draft.missions.map((WakeMission mission) => mission.kind),
      <WakeMissionKind>[
        WakeMissionKind.math,
        WakeMissionKind.steps,
        WakeMissionKind.squats,
      ],
    );
    expect(draft.missions.first.target, 6);
    expect(draft.missions.first.difficulty, 2);
    expect(draft.sound.soundUri, 'content://alarm/test');
    expect(draft.sound.soundLabel, 'Son test');
    expect(draft.sound.volumePercent, 70);
    expect(draft.sound.vibrate, isFalse);
    expect(draft.sound.gentleWakeSeconds, 60);
    expect(draft.sound.timePressureVoice, isTrue);
    expect(draft.sound.backupSound, isFalse);
    expect(draft.sound.snoozeEnabled, isTrue);
    expect(draft.sound.snoozeMinutes, 10);
    expect(draft.sound.snoozeMaxRepeats, 5);
  });
}
