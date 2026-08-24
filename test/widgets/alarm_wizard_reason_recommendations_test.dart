import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:super_alarmy/app/providers.dart';
import 'package:super_alarmy/core/theme/app_theme.dart';
import 'package:super_alarmy/features/alarms/alarm_wizard_page.dart';

void main() {
  test('un nouveau réveil sélectionne uniquement le jour actuel', () {
    final ProviderContainer container = ProviderContainer();
    addTearDown(container.dispose);

    final Set<int> weekdays = container.read(alarmDraftProvider).weekdays;

    expect(weekdays, hasLength(1));
    expect(weekdays, contains(DateTime.now().weekday));
  });

  testWidgets('une recommandation remplit le champ compact et le brouillon', (
    WidgetTester tester,
  ) async {
    tester.view
      ..physicalSize = const Size(412, 915)
      ..devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);

    await tester.pumpWidget(
      ProviderScope(
        child: MaterialApp(
          theme: buildAppTheme(),
          home: const AlarmWizardPage(initialStep: 1),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('RECOMMANDÉ POUR VOTRE MATIN'), findsOneWidget);
    expect(find.widgetWithText(InkWell, 'S’étirer 5 minutes'), findsOneWidget);

    final TextField initialField = tester.widget<TextField>(
      find.byType(TextField),
    );
    expect(initialField.maxLines, 1);
    expect(initialField.decoration?.prefixIcon, isA<Icon>());

    await tester.ensureVisible(
      find.widgetWithText(InkWell, 'S’étirer 5 minutes'),
    );
    await tester.tap(find.widgetWithText(InkWell, 'S’étirer 5 minutes'));
    await tester.pump();

    final TextField filledField = tester.widget<TextField>(
      find.byType(TextField),
    );
    expect(filledField.controller?.text, 'S’étirer 5 minutes');

    final ProviderContainer container = ProviderScope.containerOf(
      tester.element(find.byType(AlarmWizardPage)),
    );
    expect(container.read(alarmDraftProvider).reason, 'S’étirer 5 minutes');

    expect(find.byTooltip('Effacer la raison'), findsOneWidget);
    await tester.tap(find.byTooltip('Effacer la raison'));
    await tester.pump();

    expect(filledField.controller?.text, isEmpty);
    expect(container.read(alarmDraftProvider).reason, isEmpty);
    expect(tester.takeException(), isNull);
  });
}
