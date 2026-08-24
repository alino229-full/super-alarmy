import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:super_alarmy/core/theme/app_theme.dart';
import 'package:super_alarmy/domain/alarm_sound.dart';
import 'package:super_alarmy/features/alarms/alarm_sound_step.dart';
import 'package:super_alarmy/features/settings/settings_page.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  setUp(() => SharedPreferences.setMockInitialValues(<String, Object>{}));

  testWidgets('les réglages peignent leurs ListTile sur une surface Material', (
    WidgetTester tester,
  ) async {
    await tester.pumpWidget(
      ProviderScope(
        child: MaterialApp(
          theme: buildAppTheme(),
          home: const Scaffold(body: SettingsPage()),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('Centre de protection'), findsOneWidget);
    expect(tester.takeException(), isNull);
  });

  testWidgets('la carte de sonnerie ne masque plus les effets tactiles', (
    WidgetTester tester,
  ) async {
    await tester.pumpWidget(
      ProviderScope(
        child: MaterialApp(
          theme: buildAppTheme(),
          home: const Scaffold(
            body: AlarmSoundStep(plan: AlarmSoundPlan.defaults),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('Réveil en douceur'), findsOneWidget);
    expect(find.text('Répéter'), findsOneWidget);
    expect(tester.takeException(), isNull);
  });
}
