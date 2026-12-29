import 'dart:async';

import 'package:drift/drift.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../data/app_database.dart';
import '../domain/alarm_models.dart';
import '../domain/alarm_sound.dart';
import '../native/alarm_api.g.dart';
import '../native/alarm_native_repository.dart';

final Provider<AppDatabase> databaseProvider = Provider<AppDatabase>((ref) {
  final AppDatabase database = AppDatabase();
  ref.onDispose(database.close);
  return database;
});

final Provider<AlarmNativeRepository> nativeAlarmRepositoryProvider =
    Provider<AlarmNativeRepository>((ref) => AlarmNativeRepository());

final StreamProvider<List<Alarm>> alarmsProvider = StreamProvider<List<Alarm>>(
  (ref) => ref.watch(databaseProvider).watchAlarms(),
);

final FutureProvider<List<AlarmRun>> historyProvider =
    FutureProvider<List<AlarmRun>>(
      (ref) => ref.watch(databaseProvider).recentRuns(),
    );

final StateNotifierProvider<AlarmDraftController, AlarmDraft>
alarmDraftProvider = StateNotifierProvider<AlarmDraftController, AlarmDraft>(
  (ref) => AlarmDraftController(),
);

class AlarmDraftController extends StateNotifier<AlarmDraft> {
  AlarmDraftController() : super(initialDraft());

  /// Brouillon vierge. Publique parce que l'assistant en a besoin : une création doit repartir
  /// d'une page blanche même si la copie de travail précédente n'a pas été nettoyée.
  static AlarmDraft initialDraft() {
    final DateTime now = DateTime.now();
    final DateTime target = now.add(const Duration(hours: 8));
    return AlarmDraft(
      hour: target.hour,
      minute: 0,
      weekdays: <int>{now.weekday},
    );
  }

  void setTime(int hour, int minute) =>
      state = state.copyWith(hour: hour, minute: minute);
  void setWeekdays(Set<int> weekdays) =>
      state = state.copyWith(weekdays: weekdays);
  void setReason(String reason) => state = state.copyWith(reason: reason);
  void setReferenceLabel(String label) =>
      state = state.copyWith(referenceLabel: label);
  void setCaptureCount(int count) =>
      state = state.copyWith(captureCount: count.clamp(0, 5));
  void setLockKind(StrictLockKind kind) =>
      state = state.copyWith(lockKind: kind);
  void setFixedLockTime(int hour, int minute) =>
      state = state.copyWith(fixedLockHour: hour, fixedLockMinute: minute);
  void setSound(AlarmSoundPlan sound) => state = state.copyWith(sound: sound);
  void setSkyFallbackDelay(int minutes) =>
      state = state.copyWith(skyFallbackDelayMinutes: minutes);
  void setMissions(List<WakeMission> missions) => state = state.copyWith(
    missions: List<WakeMission>.unmodifiable(missions),
  );
  void replace(AlarmDraft draft) => state = draft;
  void reset() => state = initialDraft();
}

AlarmDraft alarmDraftFromAlarm(Alarm alarm) {
  final List<WakeMission> missions = WakeMissionPlan.decode(
    alarm.missionPlanJson,
  );
  return AlarmDraft(
    hour: alarm.hour,
    minute: alarm.minute,
    weekdays: AlarmSchedule.csvTo(alarm.weekdaysCsv),
    reason: alarm.reason,
    referenceLabel: alarm.referenceLabel,
    captureCount:
        missions.any(
          (WakeMission mission) => mission.kind == WakeMissionKind.placePhoto,
        )
        ? AlarmDraft.requiredCaptures
        : 0,
    // Les anciennes variantes sont volontairement ramenées à la règle unique H - 2 h.
    lockKind: StrictLockKind.oneHourBefore,
    skyFallbackDelayMinutes: alarm.skyFallbackDelayMinutes,
    missions: missions,
    sound: AlarmSoundPlan.decode(alarm.soundPlanJson),
  );
}

final StateProvider<NativeProtectionStatus?> protectionStatusProvider =
    StateProvider<NativeProtectionStatus?>((ref) => null);

final StateProvider<bool> reducedMotionProvider = StateProvider<bool>(
  (ref) => false,
);

final StateProvider<bool> hapticsProvider = StateProvider<bool>((ref) => true);

/// Identifiant du réveil qui sonne actuellement, ou `null`.
///
/// Piloté par les événements natifs : c'est ce qui permet à l'interface de basculer sur l'écran
/// de sonnerie même lorsque l'application était déjà ouverte au moment du déclenchement.
final StateProvider<String?> ringingAlarmIdProvider = StateProvider<String?>(
  (ref) => null,
);

/// Destination demandee par la couche native, ou `null`.
final StateProvider<String?> pendingNavigationProvider = StateProvider<String?>(
  (ref) => null,
);

String alarmNavigationPath(String alarmId, String route) => switch (route) {
  'emergency' => '/alarm/$alarmId/emergency',
  'sky_override' => '/alarm/$alarmId/emergency?source=sky',
  _ => '/alarm/$alarmId/ringing',
};

/// Retour haptique respectant le réglage utilisateur.
Future<void> playHaptic(WidgetRef ref) async {
  if (!ref.read(hapticsProvider)) return;
  await HapticFeedback.mediumImpact();
}

Future<void> loadUserPreferences(Ref ref) async {
  final SharedPreferences preferences = await SharedPreferences.getInstance();
  ref.read(reducedMotionProvider.notifier).state =
      preferences.getBool('reduced_motion') ?? false;
  ref.read(hapticsProvider.notifier).state =
      preferences.getBool('haptics') ?? true;
}

/// Charge les préférences après la première frame, sans retenir l'affichage de l'accueil.
final FutureProvider<void> userPreferencesProvider = FutureProvider<void>(
  loadUserPreferences,
);

class AlarmEventListener extends AlarmEventApi {
  AlarmEventListener(this.ref);

  final Ref ref;

  static const Set<NativeAlarmState> _terminalStates = <NativeAlarmState>{
    NativeAlarmState.completed,
    NativeAlarmState.overridden,
    NativeAlarmState.failed,
  };

  @override
  void onAlarmEvent(NativeAlarmEvent event) {
    unawaited(_guard(event));
  }

  /// Un événement natif qui échoue ne doit ni disparaître sans bruit, ni remonter en erreur
  /// asynchrone non capturée : la base peut être verrouillée, le disque plein, l'écriture
  /// refusée. L'historique perd alors une ligne, mais l'application reste capable de servir le
  /// réveil suivant.
  Future<void> _guard(NativeAlarmEvent event) async {
    try {
      await _handle(event);
    } catch (error, stack) {
      debugPrint('Événement ${event.state.name} non traité : $error\n$stack');
    }
  }

  @override
  void onNavigationRequest(String alarmId, String route) {
    // L'ecran de reveil est natif : Flutter n'est sollicite que pour la sortie d'urgence ou
    // l'ecran de repli.
    final String path = alarmNavigationPath(alarmId, route);
    ref.read(pendingNavigationProvider.notifier).state = path;
  }

  Future<void> _handle(NativeAlarmEvent event) async {
    final AppDatabase database = ref.read(databaseProvider);
    final bool ringingNow = ref.read(ringingAlarmIdProvider) == event.alarmId;

    if (event.state == NativeAlarmState.scheduled) {
      await _applyNextOccurrence(database, event, keepState: ringingNow);
      return;
    }

    await database.updateAlarmState(event.alarmId, event.state.name);

    if (event.state == NativeAlarmState.ringing) {
      ref.read(ringingAlarmIdProvider.notifier).state = event.alarmId;
      return;
    }

    if (event.state == NativeAlarmState.snoozed) {
      // Un report n'est pas un dénouement : rien n'entre dans l'historique. Mais l'écran doit
      // cesser d'annoncer une sonnerie en cours, sans quoi il montre un état que le téléphone
      // a quitté — et la carte reste rouge pendant que l'appartement est silencieux.
      if (ringingNow) {
        ref.read(ringingAlarmIdProvider.notifier).state = null;
      }
      return;
    }

    if (!_terminalStates.contains(event.state)) return;

    if (ref.read(ringingAlarmIdProvider) == event.alarmId) {
      ref.read(ringingAlarmIdProvider.notifier).state = null;
    }

    final int startedAt = event.startedAtEpochMs > 0
        ? event.startedAtEpochMs
        : event.occurredAtEpochMs;
    final int scheduledAt = event.scheduledAtEpochMs > 0
        ? event.scheduledAtEpochMs
        : startedAt;
    // `addRunIfAbsent` garantit une seule ligne par dénouement : l'arrêt natif et la
    // confirmation Flutter décrivaient auparavant le même réveil deux fois.
    final bool inserted = await database.addRunIfAbsent(
      AlarmRunsCompanion.insert(
        alarmId: event.alarmId,
        scheduledAtMs: scheduledAt,
        startedAtMs: startedAt,
        durationSeconds: event.durationSeconds,
        result: event.state.name,
        attempts: Value<int>(event.attempts < 1 ? 1 : event.attempts),
        overrideReason: Value<String?>(event.message),
      ),
    );
    if (inserted) ref.invalidate(historyProvider);
  }

  /// Réaligne la base locale sur la récurrence réarmée par Android.
  Future<void> _applyNextOccurrence(
    AppDatabase database,
    NativeAlarmEvent event, {
    required bool keepState,
  }) async {
    final Alarm? alarm = await database.findAlarm(event.alarmId);
    if (alarm == null) return;
    if (event.scheduledAtEpochMs <= 0) {
      if (!keepState) {
        await database.updateAlarmState(event.alarmId, 'scheduled');
      }
      return;
    }
    final DateTime trigger = DateTime.fromMillisecondsSinceEpoch(
      event.scheduledAtEpochMs,
    );
    final StrictLockKind kind = StrictLockKind.values.firstWhere(
      (StrictLockKind value) => value.name == alarm.lockKind,
      orElse: () => StrictLockKind.oneHourBefore,
    );
    final DateTime lock = AlarmSchedule.lockAt(
      now: DateTime.now(),
      triggerAt: trigger,
      kind: kind,
    );
    await database.updateSchedule(
      alarm.id,
      triggerAtMs: trigger.millisecondsSinceEpoch,
      lockAtMs: lock.millisecondsSinceEpoch,
      // Un événement `scheduled` prouve que le planificateur Android possède une alarme active.
      // Réutiliser `alarm.enabled` lu avant la fin de `setEnabled()` rétablissait parfois `false`
      // après une réactivation réussie : les deux écritures couraient en parallèle.
      enabled: true,
      // L'état « sonnerie en cours » prime sur la reprogrammation de l'occurrence suivante.
      state: keepState ? alarm.state : 'scheduled',
    );
  }
}

final Provider<AlarmEventListener> alarmEventListenerProvider =
    Provider<AlarmEventListener>((ref) {
      final AlarmEventListener listener = AlarmEventListener(ref);
      AlarmEventApi.setUp(listener);
      ref.onDispose(() => AlarmEventApi.setUp(null));
      return listener;
    });

/// Écritures coordonnées entre la base locale et le planificateur Android.
class AlarmRepository {
  AlarmRepository(this.ref);

  final Ref ref;

  AppDatabase get _database => ref.read(databaseProvider);
  AlarmNativeRepository get _native => ref.read(nativeAlarmRepositoryProvider);

  /// Programme d'abord côté Android : une alarme enregistrée localement mais jamais planifiée
  /// donnerait une promesse silencieusement vide.
  Future<void> seal({
    required String id,
    required AlarmDraft draft,
    required DateTime trigger,
    required DateTime lock,
    required DateTime now,
  }) async {
    final Alarm? existing = await _database.findAlarm(id);
    if (existing != null && _modificationLocked(existing, now)) {
      throw StateError(
        'Ce réveil est verrouillé deux heures avant sa sonnerie.',
      );
    }
    await _native.schedule(
      NativeAlarmRecord(
        id: id,
        triggerAtEpochMs: trigger.millisecondsSinceEpoch,
        lockAtEpochMs: lock.millisecondsSinceEpoch,
        hour: draft.hour,
        minute: draft.minute,
        weekdays: draft.weekdays.toList()..sort(),
        reason: draft.reason,
        referenceLabel: draft.referenceLabel,
        skyFallbackDelayMinutes: draft.skyFallbackDelayMinutes,
        missionPlanJson: WakeMissionPlan.encode(draft.missions),
        soundPlanJson: draft.sound.encode(),
      ),
    );
    await _database.saveAlarm(
      AlarmsCompanion.insert(
        id: id,
        hour: draft.hour,
        minute: draft.minute,
        weekdaysCsv: Value<String>(AlarmSchedule.csvFrom(draft.weekdays)),
        reason: draft.reason,
        referenceLabel: draft.referenceLabel,
        triggerAtMs: trigger.millisecondsSinceEpoch,
        lockAtMs: lock.millisecondsSinceEpoch,
        lockKind: draft.lockKind.name,
        state: Value<String>(
          AlarmSchedule.isLocked(now: now, lockAt: lock)
              ? 'locked'
              : 'scheduled',
        ),
        skyFallbackDelayMinutes: Value<int>(draft.skyFallbackDelayMinutes),
        missionPlanJson: Value<String>(WakeMissionPlan.encode(draft.missions)),
        soundPlanJson: Value<String>(draft.sound.encode()),
      ),
    );
  }

  /// Verse dans l'historique les denouements enregistres pendant que l'interface etait fermee.
  ///
  /// Le reveil, la mission et l'arret sont entierement natifs : sans ce transfert, tout reveil
  /// accompli application fermee disparaissait de l'historique.
  ///
  /// L'acquittement arrive en dernier : la file native n'est purgée qu'après l'insertion. Une
  /// interruption en cours de route représentera donc les mêmes dénouements au prochain
  /// transfert, et `addRunIfAbsent` rend ce second versement muet.
  Future<int> drainPendingRuns() async {
    final List<NativeAlarmRun> pending = await _native.consumePendingRuns();
    if (pending.isEmpty) return 0;
    int inserted = 0;
    await _database.transaction(() async {
      for (final NativeAlarmRun run in pending) {
        await _database.updateAlarmState(run.alarmId, run.result);
        final bool added = await _database.addRunIfAbsent(
          AlarmRunsCompanion.insert(
            alarmId: run.alarmId,
            scheduledAtMs: run.scheduledAtEpochMs,
            startedAtMs: run.startedAtEpochMs,
            durationSeconds: run.durationSeconds,
            result: run.result,
            attempts: Value<int>(run.attempts < 1 ? 1 : run.attempts),
            overrideReason: Value<String?>(run.message),
          ),
        );
        if (added) inserted++;
      }
    });
    await _native.confirmPendingRuns();
    if (inserted > 0) ref.invalidate(historyProvider);
    return inserted;
  }

  /// Marque perdus les réveils ponctuels dont l'heure est passée sans dénouement.
  ///
  /// Le téléphone était éteint, ou l'application a été tuée : aucun événement terminal n'a été
  /// émis et le réveil reste `scheduled` avec un déclenchement révolu. Sans ce rattrapage il
  /// s'affiche indéfiniment comme à venir, avec une heure du passé.
  ///
  /// L'état ne suffit pas : une ligne d'historique accompagne le passage en `failed`, sinon la
  /// nuit perdue disparaissait des stats — et la réconciliation, idempotente grâce à
  /// `addRunIfAbsent`, ne la dupliquerait pas au démarrage suivant.
  Future<int> reconcileMissedAlarms() async {
    final DateTime now = DateTime.now();
    final List<Alarm> all = await _database.allAlarms();
    int repaired = 0;
    for (final Alarm alarm in all) {
      if (!alarm.enabled) continue;
      if (AlarmSchedule.csvTo(alarm.weekdaysCsv).isNotEmpty) continue;
      if (const <String>{
        'completed',
        'overridden',
        'failed',
      }.contains(alarm.state)) {
        continue;
      }
      final DateTime trigger = DateTime.fromMillisecondsSinceEpoch(
        alarm.triggerAtMs,
      );
      if (!now.isAfter(trigger.add(AlarmSchedule.modificationLockBefore))) {
        continue;
      }
      final bool recorded = await _database.addRunIfAbsent(
        AlarmRunsCompanion.insert(
          alarmId: alarm.id,
          scheduledAtMs: alarm.triggerAtMs,
          startedAtMs: alarm.triggerAtMs,
          durationSeconds: 0,
          result: 'failed',
          attempts: const Value<int>(0),
          overrideReason: const Value<String?>(
            'Aucune fin de sonnerie enregistrée.',
          ),
        ),
      );
      await _database.updateAlarmState(alarm.id, 'failed');
      repaired++;
      if (recorded) ref.invalidate(historyProvider);
    }
    return repaired;
  }

  Future<void> delete(Alarm alarm) async {
    if (_modificationLocked(alarm, DateTime.now())) {
      throw StateError(
        'Ce réveil est verrouillé deux heures avant sa sonnerie.',
      );
    }
    await _native.delete(alarm.id);
    await _database.deleteAlarm(alarm.id);
  }

  /// Active ou suspend un réveil non scellé.
  ///
  /// La colonne `enabled` existait sans aucune commande pour la changer, et `cancel()` n'était
  /// appelé nulle part : un réveil créé restait définitif.
  Future<void> setEnabled(Alarm alarm, bool enabled) async {
    if (_modificationLocked(alarm, DateTime.now())) {
      throw StateError(
        'Ce réveil est verrouillé deux heures avant sa sonnerie.',
      );
    }
    if (!enabled) {
      await _native.cancel(alarm.id);
      await _database.setAlarmEnabled(alarm.id, false);
      return;
    }
    final DateTime now = DateTime.now();
    final Set<int> weekdays = AlarmSchedule.csvTo(alarm.weekdaysCsv);
    final DateTime trigger = AlarmSchedule.nextOccurrence(
      now: now,
      hour: alarm.hour,
      minute: alarm.minute,
      weekdays: weekdays,
    );
    final StrictLockKind kind = StrictLockKind.values.firstWhere(
      (StrictLockKind value) => value.name == alarm.lockKind,
      orElse: () => StrictLockKind.oneHourBefore,
    );
    final DateTime lock = AlarmSchedule.lockAt(
      now: now,
      triggerAt: trigger,
      kind: kind,
    );
    // Seul l'enregistrement depuis l'assistant doit transférer le brouillon photo.
    await _native.reprogram(
      NativeAlarmRecord(
        id: alarm.id,
        triggerAtEpochMs: trigger.millisecondsSinceEpoch,
        lockAtEpochMs: lock.millisecondsSinceEpoch,
        hour: alarm.hour,
        minute: alarm.minute,
        weekdays: weekdays.toList()..sort(),
        reason: alarm.reason,
        referenceLabel: alarm.referenceLabel,
        skyFallbackDelayMinutes: alarm.skyFallbackDelayMinutes,
        missionPlanJson: alarm.missionPlanJson,
        soundPlanJson: alarm.soundPlanJson,
      ),
    );
    await _database.updateSchedule(
      alarm.id,
      triggerAtMs: trigger.millisecondsSinceEpoch,
      lockAtMs: lock.millisecondsSinceEpoch,
      enabled: true,
      state: AlarmSchedule.isLocked(now: now, lockAt: lock)
          ? 'locked'
          : 'scheduled',
    );
  }

  bool _modificationLocked(Alarm alarm, DateTime now) {
    final Set<int> weekdays = AlarmSchedule.csvTo(alarm.weekdaysCsv);
    const Set<String> terminalStates = <String>{
      'completed',
      'overridden',
      'failed',
    };
    if (!alarm.enabled ||
        (weekdays.isEmpty && terminalStates.contains(alarm.state))) {
      return false;
    }
    DateTime trigger = DateTime.fromMillisecondsSinceEpoch(alarm.triggerAtMs);
    if (weekdays.isNotEmpty && !trigger.isAfter(now)) {
      trigger = AlarmSchedule.nextOccurrence(
        now: now,
        hour: alarm.hour,
        minute: alarm.minute,
        weekdays: weekdays,
      );
    } else if (weekdays.isEmpty &&
        now.isAfter(trigger.add(AlarmSchedule.modificationLockBefore))) {
      // Ponctuel dont l'heure est passée depuis longtemps sans aucun dénouement : téléphone
      // éteint à l'heure prévue, ou processus tué. Aucun événement terminal n'arrivera jamais,
      // et le réveil restait scellé pour toujours — ni modifiable, ni suspendable, ni
      // supprimable. Le verrou anti-contournement se retournait contre la personne qu'il sert.
      //
      // La fenêtre symétrique (deux heures après l'heure prévue) laisse intact le scellement
      // pendant la sonnerie, le report et la mission : c'est précisément là qu'il doit tenir.
      return false;
    }
    return AlarmSchedule.isModificationLocked(now: now, triggerAt: trigger);
  }
}

final Provider<AlarmRepository> alarmRepositoryProvider =
    Provider<AlarmRepository>(AlarmRepository.new);
