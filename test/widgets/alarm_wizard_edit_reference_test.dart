import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:super_alarmy/app/providers.dart';
import 'package:super_alarmy/core/theme/app_theme.dart';
import 'package:super_alarmy/data/app_database.dart';
import 'package:super_alarmy/domain/alarm_models.dart';
import 'package:super_alarmy/domain/alarm_sound.dart';
import 'package:super_alarmy/features/alarms/alarm_wizard_page.dart';
import 'package:super_alarmy/native/alarm_api.g.dart';
import 'package:super_alarmy/native/alarm_native_repository.dart';

class _ReferenceNativeRepository extends AlarmNativeRepository {
  String? preparedAlarmId;
  (String, NativeMissionMode)? launched;

  @override
  Future<void> startMission(String alarmId, NativeMissionMode mode) async {
    launched = (alarmId, mode);
  }

  @override
  Future<void> prepareEnrollment(String? alarmId) async {
    preparedAlarmId = alarmId;
  }

  @override
  Future<int> enrollmentCaptureCount() async => 3;

  @override
  Future<void> clearEnrollment() async {}
}

void main() {
  testWidgets('l’édition reprend les trois photos chiffrées existantes', (
    WidgetTester tester,
  ) async {
    tester.view
      ..physicalSize = const Size(412, 915)
      ..devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);

    final _ReferenceNativeRepository native = _ReferenceNativeRepository();
    final Alarm alarm = Alarm(
      id: 'alarm-with-reference',
      hour: 12,
      minute: 30,
      weekdaysCsv: '1,2,3,4,5,6,7',
      reason: 'Me lever tôt',
      referenceLabel: 'Ma tasse',
      triggerAtMs: DateTime(2026, 8, 25, 12, 30).millisecondsSinceEpoch,
      lockAtMs: DateTime(2026, 8, 25, 10, 30).millisecondsSinceEpoch,
      lockKind: StrictLockKind.oneHourBefore.name,
      state: 'scheduled',
      skyFallbackDelayMinutes: 5,
      missionPlanJson: WakeMissionPlan.encode(const <WakeMission>[
        WakeMission.placePhoto(),
        WakeMission.math(),
      ]),
      soundPlanJson: AlarmSoundPlan.defaults.encode(),
      enabled: true,
      createdAt: DateTime(2026, 8, 24),
    );

    await tester.pumpWidget(
      ProviderScope(
        overrides: <Override>[
          nativeAlarmRepositoryProvider.overrideWithValue(native),
        ],
        child: MaterialApp(
          theme: buildAppTheme(),
          home: AlarmWizardPage(initialStep: 2, editingAlarm: alarm),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(native.preparedAlarmId, alarm.id);
    expect(find.text('3/5'), findsOneWidget);
    expect(find.text('Repère prêt'), findsOneWidget);
    final Finder preview = find.text('Tester le repère');
    await tester.ensureVisible(preview);
    await tester.pumpAndSettle();
    await tester.tap(preview);
    await tester.pumpAndSettle();
    expect(native.launched, (
      'draft-enrollment',
      NativeMissionMode.precisePlace,
    ));
    expect(find.text('3/5'), findsOneWidget);
    expect(tester.takeException(), isNull);
  });
}
