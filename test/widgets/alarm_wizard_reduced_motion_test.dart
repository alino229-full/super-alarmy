import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:super_alarmy/core/theme/app_theme.dart';
import 'package:super_alarmy/features/alarms/alarm_wizard_page.dart';

void main() {
  testWidgets(
    'Continuer avance sans animation lorsque les animations sont désactivées',
    (WidgetTester tester) async {
      tester.view
        ..physicalSize = const Size(412, 915)
        ..devicePixelRatio = 1;
      addTearDown(tester.view.resetPhysicalSize);
      addTearDown(tester.view.resetDevicePixelRatio);

      await tester.pumpWidget(
        ProviderScope(
          child: MaterialApp(
            theme: buildAppTheme(),
            builder: (BuildContext context, Widget? child) => MediaQuery(
              data: MediaQuery.of(context).copyWith(disableAnimations: true),
              child: child!,
            ),
            home: const AlarmWizardPage(),
          ),
        ),
      );
      await tester.pumpAndSettle();

      expect(find.text('Quand ?'), findsOneWidget);
      await tester.tap(find.widgetWithText(FilledButton, 'Continuer'));
      await tester.pump();

      expect(find.text('Pourquoi ?'), findsOneWidget);
      expect(tester.takeException(), isNull);
    },
  );
}
