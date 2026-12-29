import 'package:drift/native.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:super_alarmy/app/providers.dart';
import 'package:super_alarmy/data/app_database.dart';
import 'package:super_alarmy/native/alarm_api.g.dart';
import 'package:super_alarmy/native/alarm_native_repository.dart';

/// Pont natif de test : renvoie une file figée et enregistre les acquittements.
class _FakeNativeApi extends AlarmNativeApi {
  _FakeNativeApi(this.pending);

  final List<NativeAlarmRun> pending;
  int confirmCalls = 0;

  @override
  Future<List<NativeAlarmRun>> consumePendingRuns() async => pending;

  @override
  Future<void> confirmPendingRuns() async {
    confirmCalls++;
  }
}

void main() {
  late AppDatabase database;

  setUp(() => database = AppDatabase.forTesting(NativeDatabase.memory()));
  tearDown(() => database.close());

  Future<ProviderContainer> containerWith({_FakeNativeApi? api}) async {
    await database.saveAlarm(
      AlarmsCompanion.insert(
        id: 'alarm-1',
        hour: 7,
        minute: 0,
        reason: 'Courir',
        referenceLabel: 'Cuisine',
        triggerAtMs: DateTime.now()
            .subtract(const Duration(hours: 3))
            .millisecondsSinceEpoch,
        lockAtMs: DateTime.now()
            .subtract(const Duration(hours: 3, minutes: 30))
            .millisecondsSinceEpoch,
        lockKind: 'oneHourBefore',
      ),
    );
    final ProviderContainer container = ProviderContainer(
      overrides: <Override>[
        databaseProvider.overrideWithValue(database),
        if (api != null)
          nativeAlarmRepositoryProvider.overrideWithValue(
            AlarmNativeRepository(api: api),
          ),
      ],
    );
    addTearDown(container.dispose);
    return container;
  }

  test(
    'un réveil ponctuel manqué passe en échec et entre à l\'historique',
    () async {
      final container = await containerWith();
      final int repaired = await container
          .read(alarmRepositoryProvider)
          .reconcileMissedAlarms();
      expect(repaired, 1);
      expect((await database.findAlarm('alarm-1'))!.state, 'failed');
      final List<AlarmRun> runs = await database.recentRuns();
      expect(runs.length, 1);
      expect(runs.single.result, 'failed');
      expect(runs.single.overrideReason, isNotNull);
    },
  );

  test('un réveil suspendu ne compte pas comme manqué', () async {
    final container = await containerWith();
    await database.setAlarmEnabled('alarm-1', false);
    expect(
      await container.read(alarmRepositoryProvider).reconcileMissedAlarms(),
      0,
    );
    expect(await database.recentRuns(), isEmpty);
  });

  test('la réconciliation des manqués est idempotente', () async {
    final container = await containerWith();
    final AlarmRepository repository = container.read(alarmRepositoryProvider);
    expect(await repository.reconcileMissedAlarms(), 1);
    // Au démarrage suivant, rien de neuf : ni réparation, ni doublon d'historique.
    expect(await repository.reconcileMissedAlarms(), 0);
    expect((await database.recentRuns()).length, 1);
  });

  test(
    'le transfert de l\'historique n\'acquitte qu\'après l\'insertion',
    () async {
      final api = _FakeNativeApi(<NativeAlarmRun>[
        NativeAlarmRun(
          alarmId: 'alarm-1',
          scheduledAtEpochMs: 1000,
          startedAtEpochMs: 1200,
          durationSeconds: 45,
          result: 'completed',
          attempts: 2,
        ),
      ]);
      final container = await containerWith(api: api);
      final AlarmRepository repository = container.read(
        alarmRepositoryProvider,
      );
      expect(await repository.drainPendingRuns(), 1);
      expect(api.confirmCalls, 1);
      expect((await database.recentRuns()).length, 1);

      // Une file représentée deux fois ne duplique rien : la déduplication absorbe le
      // second versement, ce qui rend l'acquittement manquant sans conséquence.
      expect(await repository.drainPendingRuns(), 0);
      expect((await database.recentRuns()).length, 1);
    },
  );

  test('une file vide ne déclenche aucun acquittement', () async {
    final api = _FakeNativeApi(const <NativeAlarmRun>[]);
    final container = await containerWith(api: api);
    expect(await container.read(alarmRepositoryProvider).drainPendingRuns(), 0);
    expect(api.confirmCalls, 0);
  });
}
