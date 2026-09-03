import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../core/theme/app_theme.dart';
import '../data/app_database.dart';
import '../features/alarms/alarm_wizard_page.dart';
import '../features/alarms/home_shell.dart';
import '../features/onboarding/onboarding_page.dart';
import '../features/protection/protection_page.dart';
import '../features/ringing/emergency_override_page.dart';
import '../features/ringing/ringing_page.dart';
import 'providers.dart';

final String _platformInitialRoute =
    WidgetsBinding.instance.platformDispatcher.defaultRouteName;

final GoRouter appRouter = GoRouter(
  initialLocation: _platformInitialRoute == '/' ? '/' : _platformInitialRoute,
  routes: <RouteBase>[
    GoRoute(path: '/', builder: (context, state) => const LaunchGate()),
    GoRoute(
      path: '/onboarding',
      builder: (context, state) => const OnboardingPage(),
    ),
    GoRoute(path: '/home', builder: (context, state) => const HomeShell()),
    GoRoute(
      path: '/protection',
      builder: (context, state) => const ProtectionScreen(),
    ),
    GoRoute(
      path: '/alarm/new',
      builder: (context, state) => AlarmWizardPage(
        initialStep: int.tryParse(state.uri.queryParameters['step'] ?? '') ?? 0,
        editingAlarm: state.extra is Alarm ? state.extra! as Alarm : null,
        editingAlarmId: state.uri.queryParameters['edit'],
      ),
    ),
    GoRoute(
      path: '/alarm/:id/ringing',
      builder: (context, state) => RingingPage(
        alarmId: state.pathParameters['id']!,
        reason: state.extra as String?,
      ),
    ),
    GoRoute(
      path: '/alarm/:id/emergency',
      builder: (context, state) {
        final bool skyValidated = state.uri.queryParameters['source'] == 'sky';
        return EmergencyOverridePage(
          alarmId: state.pathParameters['id']!,
          countdownSeconds: skyValidated ? 0 : 60,
          skyValidated: skyValidated,
        );
      },
    ),
  ],
);

class SuperAlarmyApp extends ConsumerWidget {
  const SuperAlarmyApp({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    ref.watch(alarmEventListenerProvider);
    ref.watch(userPreferencesProvider);

    // La couche native demande explicitement une destination : sortie d'urgence depuis l'ecran
    // de reveil, ou ecran de repli quand la camera n'a pas pu s'ouvrir.
    ref.listen<String?>(pendingNavigationProvider, (
      String? previous,
      String? next,
    ) {
      if (next == null) return;
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (appRouter.routerDelegate.currentConfiguration.uri.path != next) {
          appRouter.go(next);
        }
        ref.read(pendingNavigationProvider.notifier).state = null;
      });
    });

    final bool reducedMotion = ref.watch(reducedMotionProvider);
    return MaterialApp.router(
      title: 'Super Alarmy',
      debugShowCheckedModeBanner: false,
      theme: buildAppTheme(),
      routerConfig: appRouter,
      builder: (BuildContext context, Widget? child) {
        final MediaQueryData media = MediaQuery.of(context);
        return MediaQuery(
          data: media.copyWith(
            // Le plancher à 1 empêchait les utilisateurs qui réduisent la taille système de
            // retrouver leur réglage ; seul un plafond reste nécessaire à la mise en page.
            textScaler: media.textScaler.clamp(
              minScaleFactor: 0.8,
              maxScaleFactor: 2,
            ),
            disableAnimations: media.disableAnimations || reducedMotion,
          ),
          child: child!,
        );
      },
    );
  }
}
