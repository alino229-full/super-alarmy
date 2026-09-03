import 'dart:io';

import 'package:drift/drift.dart';
import 'package:drift/native.dart';
import 'package:path/path.dart' as p;
import 'package:path_provider/path_provider.dart';

part 'app_database.g.dart';

class Alarms extends Table {
  TextColumn get id => text()();
  IntColumn get hour => integer()();
  IntColumn get minute => integer()();
  TextColumn get weekdaysCsv => text().withDefault(const Constant(''))();
  TextColumn get reason => text()();
  TextColumn get referenceLabel => text()();
  IntColumn get triggerAtMs => integer()();
  IntColumn get lockAtMs => integer()();
  TextColumn get lockKind => text()();
  TextColumn get state => text().withDefault(const Constant('scheduled'))();
  IntColumn get skyFallbackDelayMinutes =>
      integer().withDefault(const Constant(5))();
  TextColumn get missionPlanJson => text().withDefault(
    const Constant('[{"kind":"placePhoto","target":1,"difficulty":1}]'),
  )();
  TextColumn get soundPlanJson => text().withDefault(const Constant(''))();
  BoolColumn get enabled => boolean().withDefault(const Constant(true))();
  DateTimeColumn get createdAt => dateTime().withDefault(currentDateAndTime)();

  @override
  Set<Column<Object>> get primaryKey => <Column<Object>>{id};
}

class AlarmRuns extends Table {
  IntColumn get id => integer().autoIncrement()();
  TextColumn get alarmId => text()();
  IntColumn get scheduledAtMs => integer()();
  IntColumn get startedAtMs => integer()();
  IntColumn get durationSeconds => integer()();
  TextColumn get result => text()();
  IntColumn get attempts => integer().withDefault(const Constant(1))();
  TextColumn get overrideReason => text().nullable()();
}

@DriftDatabase(tables: <Type>[Alarms, AlarmRuns])
class AppDatabase extends _$AppDatabase {
  AppDatabase() : super(_openConnection());

  AppDatabase.forTesting(super.executor);

  @override
  int get schemaVersion => 4;

  @override
  MigrationStrategy get migration => MigrationStrategy(
    onCreate: (Migrator migrator) => migrator.createAll(),
    onUpgrade: (Migrator migrator, int from, int to) async {
      // v2 : les empreintes vivent uniquement dans le Keystore Android. La table Drift
      // `mission_references` n'a jamais été ni lue ni écrite et laissait croire à un second
      // stockage des données visuelles.
      if (from < 2) {
        await migrator.deleteTable('mission_references');
      }
      if (from < 3) {
        await migrator.addColumn(alarms, alarms.missionPlanJson);
      }
      if (from < 4) {
        // v4 : réglages sonores par réveil, sérialisés comme le plan de missions.
        await migrator.addColumn(alarms, alarms.soundPlanJson);
      }
    },
  );

  Stream<List<Alarm>> watchAlarms() =>
      (select(alarms)..orderBy(<OrderingTerm Function(Alarms)>[
            (Alarms row) => OrderingTerm.asc(row.triggerAtMs),
          ]))
          .watch();

  Future<Alarm?> findAlarm(String id) => (select(
    alarms,
  )..where((Alarms row) => row.id.equals(id))).getSingleOrNull();

  /// Lecture ponctuelle de tous les réveils, pour les traitements qui ne peuvent pas s'abonner.
  Future<List<Alarm>> allAlarms() => select(alarms).get();

  Future<List<AlarmRun>> recentRuns() =>
      (select(alarmRuns)
            ..orderBy(<OrderingTerm Function(AlarmRuns)>[
              (AlarmRuns row) => OrderingTerm.desc(row.startedAtMs),
            ])
            ..limit(50))
          .get();

  Future<void> saveAlarm(AlarmsCompanion alarm) =>
      into(alarms).insertOnConflictUpdate(alarm);

  Future<void> updateAlarmState(String id, String state) =>
      (update(alarms)..where((Alarms row) => row.id.equals(id))).write(
        AlarmsCompanion(state: Value<String>(state)),
      );

  Future<void> updateSchedule(
    String id, {
    required int triggerAtMs,
    required int lockAtMs,
    required bool enabled,
    required String state,
  }) => (update(alarms)..where((Alarms row) => row.id.equals(id))).write(
    AlarmsCompanion(
      triggerAtMs: Value<int>(triggerAtMs),
      lockAtMs: Value<int>(lockAtMs),
      enabled: Value<bool>(enabled),
      state: Value<String>(state),
    ),
  );

  Future<void> setAlarmEnabled(String id, bool enabled) =>
      (update(alarms)..where((Alarms row) => row.id.equals(id))).write(
        AlarmsCompanion(enabled: Value<bool>(enabled)),
      );

  Future<void> deleteAlarm(String id) =>
      (delete(alarms)..where((Alarms row) => row.id.equals(id))).go();

  Future<void> addRun(AlarmRunsCompanion run) => into(alarmRuns).insert(run);

  /// Évite les doublons d'historique lorsqu'un même dénouement est signalé deux fois
  /// (arrêt natif puis confirmation Flutter, par exemple).
  Future<bool> addRunIfAbsent(
    AlarmRunsCompanion run, {
    Duration window = const Duration(seconds: 30),
  }) async {
    final int startedAt = run.startedAtMs.value;
    final String alarmId = run.alarmId.value;
    final String result = run.result.value;
    // Lecture et insertion dans la même transaction : entre les deux, un autre chemin
    // asynchrone (événement natif, confirmation Flutter) pouvait insérer le même dénouement et
    // produire le doublon que cette méthode existe précisément pour éviter.
    return transaction(() async {
      final AlarmRun? existing =
          await (select(alarmRuns)
                ..where(
                  (AlarmRuns row) =>
                      row.alarmId.equals(alarmId) &
                      row.result.equals(result) &
                      row.startedAtMs.isBiggerOrEqualValue(
                        startedAt - window.inMilliseconds,
                      ) &
                      row.startedAtMs.isSmallerOrEqualValue(
                        startedAt + window.inMilliseconds,
                      ),
                )
                ..limit(1))
              .getSingleOrNull();
      if (existing != null) return false;
      await into(alarmRuns).insert(run);
      return true;
    });
  }
}

LazyDatabase _openConnection() {
  return LazyDatabase(() async {
    final Directory directory = await getApplicationDocumentsDirectory();
    final File file = File(p.join(directory.path, 'super_alarmy.sqlite'));
    return NativeDatabase.createInBackground(file);
  });
}
