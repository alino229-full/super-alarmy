import 'package:flutter/material.dart';
import 'package:flutter/semantics.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:super_alarmy/core/widgets/mission_icon_chain.dart';
import 'package:super_alarmy/domain/alarm_models.dart';

void main() {
  testWidgets('remplace les noms de missions par leurs icônes', (
    WidgetTester tester,
  ) async {
    const List<WakeMission> missions = <WakeMission>[
      WakeMission.placePhoto(),
      WakeMission.math(),
      WakeMission.steps(),
      WakeMission.squats(),
      WakeMission.shake(),
    ];

    await tester.pumpWidget(
      const MaterialApp(
        home: Scaffold(body: MissionIconChain(missions: missions)),
      ),
    );

    for (final WakeMission mission in missions) {
      expect(find.text(mission.title), findsNothing);
      expect(
        find.byKey(ValueKey<String>('mission-icon-${mission.kind.name}')),
        findsOneWidget,
      );
    }
    expect(find.byIcon(Icons.chevron_right_rounded), findsNWidgets(4));
  });

  testWidgets('conserve le nom de chaque mission pour TalkBack', (
    WidgetTester tester,
  ) async {
    final SemanticsHandle handle = tester.ensureSemantics();
    await tester.pumpWidget(
      const MaterialApp(
        home: Scaffold(
          body: MissionIconChain(
            missions: <WakeMission>[
              WakeMission.placePhoto(),
              WakeMission.math(),
            ],
          ),
        ),
      ),
    );

    final SemanticsNode photo = tester.getSemantics(
      find.byKey(const ValueKey<String>('mission-icon-placePhoto')),
    );
    final SemanticsNode math = tester.getSemantics(
      find.byKey(const ValueKey<String>('mission-icon-math')),
    );
    expect(photo.label, contains('Mission 1 sur 2 : Photo du repère'));
    expect(math.label, contains('Mission 2 sur 2 : Calcul mental'));
    handle.dispose();
  });
}
