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
  final List<NativeAlarmRecord> scheduled = <NativeAlarmRecord>[];
  final List<NativeAlarmRecord> reprogrammed = <NativeAlarmRecord>[];

  @override
  Future<void> reprogram(NativeAlarmRecord alarm) async {
    reprogrammed.add(alarm);
  }

  @override
  Future<void> cancel(String alarmId) async {
    cancelCalls++;
  }

  @override
  Future<void> delete(String alarmId) async {
    deleteCalls++;
  }

  @override
  Future<void> schedule(NativeAlarmRecord alarm) async {
    scheduled.add(alarm);
  }
}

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

  Future<Alarm> saveEditableAlarm() async {
    final DateTime future = DateTime.now().add(const Duration(hours: 4));
    await database.saveAlarm(
      AlarmsCompanion.insert(
        id: 'alarm-toggle-test',
        hour: future.hour,
        minute: future.minute,
        weekdaysCsv: const Value<String>(''),
        reason: 'Me lever pour courir',
        referenceLabel: 'Mes chaussures',
        triggerAtMs: future.millisecondsSinceEpoch,
        lockAtMs: future
            .subtract(AlarmSchedule.modificationLockBefore)
            .millisecondsSinceEpoch,
        lockKind: StrictLockKind.oneHourBefore.name,
        missionPlanJson: Value<String>(
          WakeMissionPlan.encode(const <WakeMission>[WakeMission.math()]),
        ),
      ),
    );
    return (await database.findAlarm('alarm-toggle-test'))!;
  }

  test('suspend puis réactive en replanifiant le même réveil', () async {
    final AlarmRepository repository = container.read(alarmRepositoryProvider);
    final Alarm alarm = await saveEditableAlarm();

    await repository.setEnabled(alarm, false);
    final Alarm suspended = (await database.findAlarm(alarm.id))!;
    expect(suspended.enabled, isFalse);
    expect(native.cancelCalls, 1);
    expect(native.deleteCalls, 0);

    await repository.setEnabled(suspended, true);
    final Alarm reactivated = (await database.findAlarm(alarm.id))!;
    expect(reactivated.enabled, isTrue);
    expect(reactivated.state, 'scheduled');
    expect(native.scheduled, isEmpty, reason: 'Préserver le brouillon photo');
    expect(native.reprogrammed.single.id, alarm.id);
    expect(native.reprogrammed.single.missionPlanJson, alarm.missionPlanJson);
    expect(native.deleteCalls, 0);
  });

  test('la suppression utilise seule la commande destructive native', () async {
    final AlarmRepository repository = container.read(alarmRepositoryProvider);
    final Alarm alarm = await saveEditableAlarm();

    await repository.delete(alarm);

    expect(await database.findAlarm(alarm.id), isNull);
    expect(native.deleteCalls, 1);
    expect(native.cancelCalls, 0);
  });

  test('l’événement scheduled confirme la réactivation dans SQLite', () async {
    final Alarm alarm = await saveEditableAlarm();
    await database.setAlarmEnabled(alarm.id, false);
    final AlarmEventListener listener = container.read(
      alarmEventListenerProvider,
    );

    listener.onAlarmEvent(
      NativeAlarmEvent(
        alarmId: alarm.id,
        state: NativeAlarmState.scheduled,
        occurredAtEpochMs: DateTime.now().millisecondsSinceEpoch,
        scheduledAtEpochMs: alarm.triggerAtMs,
      ),
    );

    Alarm? updated;
    for (int attempt = 0; attempt < 20; attempt++) {
      await Future<void>.delayed(const Duration(milliseconds: 10));
      updated = await database.findAlarm(alarm.id);
      if (updated?.enabled ?? false) break;
    }
    expect(updated?.enabled, isTrue);
    expect(updated?.state, 'scheduled');
  });
}
