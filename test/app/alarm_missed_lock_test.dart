import 'package:drift/drift.dart' show Value;
import 'package:drift/native.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:super_alarmy/app/providers.dart';
import 'package:super_alarmy/data/app_database.dart';
import 'package:super_alarmy/domain/alarm_models.dart';
import 'package:super_alarmy/native/alarm_api.g.dart';
import 'package:super_alarmy/native/alarm_native_repository.dart';

class _FakeNativeRepository extends AlarmNativeRepository {
  int cancelCalls = 0;
  int deleteCalls = 0;

  @override
  Future<void> cancel(String alarmId) async {
    cancelCalls++;
  }

  @override
  Future<void> delete(String alarmId) async {
    deleteCalls++;
  }

  @override
  Future<void> schedule(NativeAlarmRecord alarm) async {}
}

/// Un réveil ponctuel dont l'heure est passée sans dénouement.
///
/// C'est ce que laisse un téléphone éteint à l'heure prévue : aucun événement terminal n'arrive
/// jamais, l'état reste `scheduled` et le déclenchement appartient au passé.
void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  late AppDatabase database;
  late _FakeNativeRepository native;
  late ProviderContainer container;

  setUp(() {
    database = AppDatabase.forTesting(NativeDatabase.memory());
    native = _FakeNativeRepository();
    container = ProviderContainer(
      overrides: <Override>[
        databaseProvider.overrideWithValue(database),
        nativeAlarmRepositoryProvider.overrideWithValue(native),
      ],
    );
  });

  tearDown(() async {
    container.dispose();
    await database.close();
  });

  Future<Alarm> saveOneShot({
    required Duration ago,
    String state = 'scheduled',
  }) async {
    final DateTime trigger = DateTime.now().subtract(ago);
    await database.saveAlarm(
      AlarmsCompanion.insert(
        id: 'alarm-manque',
        hour: trigger.hour,
        minute: trigger.minute,
        weekdaysCsv: const Value<String>(''),
        reason: 'Prendre le premier train',
        referenceLabel: 'Mon sac',
        triggerAtMs: trigger.millisecondsSinceEpoch,
        lockAtMs: trigger
            .subtract(AlarmSchedule.modificationLockBefore)
            .millisecondsSinceEpoch,
        lockKind: StrictLockKind.oneHourBefore.name,
        state: Value<String>(state),
        missionPlanJson: Value<String>(
          WakeMissionPlan.encode(const <WakeMission>[WakeMission.math()]),
        ),
      ),
    );
    return (await database.findAlarm('alarm-manque'))!;
  }

  test('un ponctuel manqué redevient suppressible', () async {
    final AlarmRepository repository = container.read(alarmRepositoryProvider);
    final Alarm alarm = await saveOneShot(ago: const Duration(hours: 5));

    await repository.delete(alarm);

    expect(await database.findAlarm(alarm.id), isNull);
    expect(native.deleteCalls, 1);
  });

  test('un ponctuel manqué redevient suspendable', () async {
    final AlarmRepository repository = container.read(alarmRepositoryProvider);
    final Alarm alarm = await saveOneShot(ago: const Duration(hours: 5));

    await repository.setEnabled(alarm, false);

    expect((await database.findAlarm(alarm.id))!.enabled, isFalse);
  });

  test('le scellement tient pendant la sonnerie et le report', () async {
    // Fenêtre symétrique : dans les deux heures qui suivent l'heure prévue, la sonnerie peut
    // encore être en cours ou en report. C'est précisément là que le verrou sert à quelque
    // chose, et il ne doit pas céder sous prétexte que l'heure est passée.
    final AlarmRepository repository = container.read(alarmRepositoryProvider);
    final Alarm alarm = await saveOneShot(ago: const Duration(minutes: 10));

    await expectLater(repository.delete(alarm), throwsA(isA<StateError>()));
    expect(native.deleteCalls, 0);
  });

  test('la réconciliation marque le réveil manqué comme échoué', () async {
    final AlarmRepository repository = container.read(alarmRepositoryProvider);
    final Alarm alarm = await saveOneShot(ago: const Duration(hours: 5));

    final int repaired = await repository.reconcileMissedAlarms();

    expect(repaired, 1);
    expect((await database.findAlarm(alarm.id))!.state, 'failed');
  });

  test('la réconciliation laisse intact un réveil encore à venir', () async {
    final AlarmRepository repository = container.read(alarmRepositoryProvider);
    final Alarm alarm = await saveOneShot(ago: const Duration(minutes: -180));

    expect(await repository.reconcileMissedAlarms(), 0);
    expect((await database.findAlarm(alarm.id))!.state, 'scheduled');
  });
}
