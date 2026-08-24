import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:super_alarmy/core/widgets/alarm_cycle_indicator.dart';

void main() {
  final DateTime now = DateTime(2026, 8, 24, 13);

  test('un réveil récurrent accompli représente son prochain cycle', () {
    final AlarmCycleState state = AlarmCycleState.resolve(
      enabled: true,
      recurring: true,
      storedState: 'completed',
      now: now,
      lockAt: now.add(const Duration(hours: 2)),
    );

    expect(state, AlarmCycleState.scheduled);
  });

  test('le prochain cycle devient scellé à l’heure de verrouillage', () {
    final AlarmCycleState state = AlarmCycleState.resolve(
      enabled: true,
      recurring: true,
      storedState: 'completed',
      now: now,
      lockAt: now.subtract(const Duration(seconds: 1)),
    );

    expect(state, AlarmCycleState.locked);
  });

  test('un réveil ponctuel accompli reste validé', () {
    final AlarmCycleState state = AlarmCycleState.resolve(
      enabled: true,
      recurring: false,
      storedState: 'completed',
      now: now,
      lockAt: now.subtract(const Duration(hours: 1)),
    );

    expect(state, AlarmCycleState.completed);
  });

  testWidgets('l’indicateur ne rend aucun texte visible', (
    WidgetTester tester,
  ) async {
    await tester.pumpWidget(
      const MaterialApp(
        home: Scaffold(
          body: AlarmCycleIndicator(state: AlarmCycleState.locked),
        ),
      ),
    );

    expect(find.text('Prochain réveil scellé'), findsNothing);
    expect(find.byIcon(Icons.lock_outline_rounded), findsOneWidget);
  });
}
