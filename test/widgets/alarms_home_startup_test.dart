import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:intl/date_symbol_data_local.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:super_alarmy/app/providers.dart';
import 'package:super_alarmy/core/theme/app_theme.dart';
import 'package:super_alarmy/data/app_database.dart';
import 'package:super_alarmy/features/alarms/home_shell.dart';

void main() {
  setUpAll(() => initializeDateFormatting('fr_FR'));
  setUp(() => SharedPreferences.setMockInitialValues(<String, Object>{}));

  testWidgets('affiche immédiatement l accueil pendant la lecture locale', (
    WidgetTester tester,
  ) async {
    final StreamController<List<Alarm>> alarms =
        StreamController<List<Alarm>>();
    addTearDown(alarms.close);

    await tester.pumpWidget(
      ProviderScope(
        overrides: <Override>[
          alarmsProvider.overrideWith((ref) => alarms.stream),
        ],
        child: MaterialApp(
          theme: buildAppTheme(),
          home: const AlarmsHomePage(),
        ),
      ),
    );

    expect(find.text('Votre prochain\nengagement'), findsOneWidget);
    expect(find.byTooltip('Créer un réveil'), findsOneWidget);
    expect(find.byType(CircularProgressIndicator), findsNothing);
  });

  testWidgets('diffère les onglets secondaires jusqu au premier toucher', (
    WidgetTester tester,
  ) async {
    await tester.pumpWidget(
      ProviderScope(
        overrides: <Override>[
          alarmsProvider.overrideWith(
            (ref) => const Stream<List<Alarm>>.empty(),
          ),
        ],
        child: MaterialApp(theme: buildAppTheme(), home: const HomeShell()),
      ),
    );

    expect(find.text('RÉGLAGES', skipOffstage: false), findsNothing);

    await tester.tap(find.text('Réglages'));
    await tester.pump();

    expect(find.text('RÉGLAGES'), findsOneWidget);
  });
}
