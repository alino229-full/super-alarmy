import 'package:drift/native.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:super_alarmy/data/app_database.dart';

void main() {
  late AppDatabase database;

  setUp(() => database = AppDatabase.forTesting(NativeDatabase.memory()));
  tearDown(() => database.close());

  AlarmRunsCompanion run(int startedAtMs, {String result = 'completed'}) =>
      AlarmRunsCompanion.insert(
        alarmId: 'alarm-1',
        scheduledAtMs: startedAtMs,
        startedAtMs: startedAtMs,
        durationSeconds: 42,
        result: result,
      );

  test('fusionne deux signalements du même dénouement', () async {
    // Le service natif et la confirmation Flutter décrivent le même réveil : l'historique ne
    // doit en garder qu'une seule ligne.
    expect(await database.addRunIfAbsent(run(1000000)), isTrue);
    expect(await database.addRunIfAbsent(run(1005000)), isFalse);
    expect((await database.recentRuns()).length, 1);
  });

  test('garde deux dénouements distincts', () async {
    await database.addRunIfAbsent(run(1000000));
    await database.addRunIfAbsent(run(1000000, result: 'overridden'));
    await database.addRunIfAbsent(run(1000000 + 120000));
    expect((await database.recentRuns()).length, 3);
  });

  test('supprime un réveil sans toucher à son historique', () async {
    await database.saveAlarm(
      AlarmsCompanion.insert(
        id: 'alarm-1',
        hour: 7,
        minute: 0,
        reason: 'Courir',
        referenceLabel: 'Cuisine',
        triggerAtMs: 1000,
        lockAtMs: 500,
        lockKind: 'oneHourBefore',
      ),
    );
    await database.addRunIfAbsent(run(1000000));
    await database.deleteAlarm('alarm-1');
    expect(await database.findAlarm('alarm-1'), isNull);
    expect((await database.recentRuns()).length, 1);
  });
}
