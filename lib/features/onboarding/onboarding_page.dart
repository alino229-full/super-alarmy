import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../../app/providers.dart';
import '../../core/theme/app_theme.dart';
import '../../native/alarm_api.g.dart';
import '../alarms/home_shell.dart';

class LaunchGate extends ConsumerStatefulWidget {
  const LaunchGate({super.key});

  @override
  ConsumerState<LaunchGate> createState() => _LaunchGateState();
}

class _LaunchGateState extends ConsumerState<LaunchGate> {
  GoRouter? _router;

  /// Vrai dès que la personne a navigué elle-même pendant la résolution.
  ///
  /// L'accueil est interactif avant que [_resolve] ait ses réponses : sans ce drapeau, une
  /// redirection tardive (« /home » ou « /onboarding ») téléportait en arrière quelqu'un qui
  /// avait déjà tapé « créer un réveil ». Une sonnerie, elle, reste prioritaire — le bloc
  /// sonnerie de [_resolve] impose sa destination sciemment.
  bool _userNavigated = false;

  @override
  void initState() {
    super.initState();
    _resolve();
  }

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    if (_router == null) {
      _router = GoRouter.of(context);
      _router!.routerDelegate.addListener(_onRouteChanged);
    }
  }

  void _onRouteChanged() {
    if (!mounted) return;
    final Object? last =
        _router!.routerDelegate.currentConfiguration.lastOrNull;
    if (last is RouteMatch && last.matchedLocation != '/') {
      _userNavigated = true;
    }
  }

  @override
  void dispose() {
    _router?.routerDelegate.removeListener(_onRouteChanged);
    super.dispose();
  }

  /// Détermine la première destination.
  ///
  /// Le réveil vit entièrement côté Android : cette porte d'entrée se contente de récupérer ce
  /// qui s'est passé pendant que l'interface était fermée, puis de rendre la main à l'écran de
  /// mission si une sonnerie est encore en cours.
  Future<void> _resolve() async {
    final repository = ref.read(nativeAlarmRepositoryProvider);

    unawaited(_drainPendingRuns());
    final Future<bool> onboardedFuture = _readOnboarded();

    String? alarmId;
    String? route;
    NativeRingingStatus? status;
    try {
      final List<Object?> startupState =
          await Future.wait<Object?>(<Future<Object?>>[
            repository.consumeLaunchAlarmId(),
            repository.consumeLaunchRoute(),
            repository.ringingStatus(),
          ]);
      alarmId = startupState[0] as String?;
      route = startupState[1] as String?;
      status = startupState[2] as NativeRingingStatus;
    } catch (error) {
      debugPrint('Statut natif indisponible au démarrage : $error');
    }
    if (!mounted) return;

    final String? ringingId = status?.alarmId ?? alarmId;
    if (ringingId != null) {
      ref.read(ringingAlarmIdProvider.notifier).state = ringingId;
      if (route == 'emergency' || route == 'sky_override') {
        context.go(alarmNavigationPath(ringingId, route!));
        return;
      }
      // Toute ouverture de l'application pendant une sonnerie ramène la caméra : c'est elle,
      // et non un écran de navigation, qui met fin au réveil.
      try {
        await repository.startMission(
          ringingId,
          NativeMissionMode.precisePlace,
        );
        if (!mounted) return;
        context.go('/home');
      } catch (error) {
        if (!mounted) return;
        final String message = error is PlatformException
            ? (error.message ?? '$error')
            : '$error';
        context.go('/alarm/$ringingId/ringing', extra: message);
      }
      return;
    }

    final bool onboarded = await onboardedFuture;
    if (!mounted) return;
    if (_userNavigated) return;
    context.go(onboarded ? '/home' : '/onboarding');
  }

  Future<bool> _readOnboarded() async {
    try {
      final SharedPreferences preferences =
          await SharedPreferences.getInstance();
      return preferences.getBool('onboarding_completed') ?? false;
    } catch (error) {
      debugPrint('Préférences illisibles : $error');
      return false;
    }
  }

  Future<void> _drainPendingRuns() async {
    final AlarmRepository repository = ref.read(alarmRepositoryProvider);
    try {
      await repository.drainPendingRuns();
    } catch (error) {
      debugPrint('Historique local non transféré : $error');
    }
    // Indépendant du transfert : un réveil manqué pendant que le téléphone était éteint
    // n'émet aucun dénouement, et resterait sinon scellé à jamais.
    try {
      await repository.reconcileMissedAlarms();
    } catch (error) {
      debugPrint('Réveils manqués non réconciliés : $error');
    }
  }

  @override
  Widget build(BuildContext context) => const HomeShell();
}

class OnboardingPage extends ConsumerStatefulWidget {
  const OnboardingPage({super.key});

  @override
  ConsumerState<OnboardingPage> createState() => _OnboardingPageState();
}

class _OnboardingPageState extends ConsumerState<OnboardingPage> {
  int _page = 0;
  bool _loadingProtection = false;
  String? _protectionSummary;

  static const List<_OnboardingContent> _pages = <_OnboardingContent>[
    _OnboardingContent(
      eyebrow: 'UNE PROMESSE QUI SONNE',
      title: 'Demain matin ne se négocie pas.',
      body:
          'Programmez une raison, scellez le réveil et prouvez que vous êtes réellement levé.',
      icon: Icons.verified_outlined,
    ),
    _OnboardingContent(
      eyebrow: 'PREUVE LOCALE',
      title: 'Votre repère devient la clé.',
      body:
          'Une tasse, vos baskets, votre moto, un coin de la cuisine. Trois vues créent une empreinte chiffrée qui ne quitte jamais ce téléphone.',
      icon: Icons.photo_camera_outlined,
    ),
    _OnboardingContent(
      eyebrow: 'PROTECTION ANDROID',
      title: 'Vérifions ce qui peut vous réveiller.',
      body:
          'Alarmes exactes, notifications, plein écran, batterie, caméra et volume : chaque protection est visible et expliquée.',
      icon: Icons.verified_user_outlined,
    ),
  ];

  Future<void> _next() async {
    if (_page < _pages.length - 1) {
      setState(() => _page++);
      return;
    }
    final SharedPreferences preferences = await SharedPreferences.getInstance();
    await preferences.setBool('onboarding_completed', true);
    if (mounted) context.go('/home');
  }

  Future<void> _checkProtection() async {
    setState(() {
      _loadingProtection = true;
      _protectionSummary = null;
    });
    try {
      final status = await ref
          .read(nativeAlarmRepositoryProvider)
          .protectionStatus();
      ref.read(protectionStatusProvider.notifier).state = status;
      final List<bool> checks = <bool>[
        status.exactAlarms,
        status.notifications,
        status.fullScreenIntent,
        status.drawOverApps,
        status.batteryOptimizationIgnored,
        status.camera,
        status.audio,
        status.modelAvailable,
      ];
      final int ready = checks.where((bool value) => value).length;
      if (mounted) {
        // Le test ne renvoyait aucun retour visible : l'utilisateur ne savait pas s'il avait servi.
        setState(
          () => _protectionSummary = ready == checks.length
              ? 'Toutes les protections sont prêtes.'
              : '$ready/${checks.length} protections prêtes. Le centre de protection détaille les actions restantes.',
        );
      }
    } catch (error) {
      if (mounted) {
        setState(() => _protectionSummary = 'Lecture impossible : $error');
      }
    } finally {
      if (mounted) setState(() => _loadingProtection = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final _OnboardingContent content = _pages[_page];
    return Scaffold(
      body: SafeArea(
        child: Padding(
          padding: const EdgeInsets.fromLTRB(24, 20, 24, 20),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: <Widget>[
              Row(
                children: <Widget>[
                  Container(
                    width: 36,
                    height: 5,
                    decoration: BoxDecoration(
                      color: AppColors.cobalt,
                      borderRadius: BorderRadius.circular(20),
                    ),
                  ),
                  const SizedBox(width: 10),
                  Text(
                    'SUPER ALARMY',
                    style: Theme.of(context).textTheme.labelMedium?.copyWith(
                      letterSpacing: 1.2,
                      color: AppColors.steel,
                    ),
                  ),
                ],
              ),
              const Spacer(),
              Container(
                width: 86,
                height: 86,
                decoration: BoxDecoration(
                  color: AppColors.cobalt.withValues(alpha: 0.14),
                  borderRadius: BorderRadius.circular(28),
                  border: Border.all(
                    color: AppColors.cobalt.withValues(alpha: 0.4),
                  ),
                ),
                child: Icon(content.icon, size: 42, color: AppColors.cobalt),
              ),
              const SizedBox(height: 36),
              Text(
                content.eyebrow,
                style: Theme.of(context).textTheme.labelMedium?.copyWith(
                  color: AppColors.amber,
                  letterSpacing: 1.1,
                ),
              ),
              const SizedBox(height: 14),
              Text(
                content.title,
                style: Theme.of(context).textTheme.headlineLarge,
              ),
              const SizedBox(height: 18),
              Text(
                content.body,
                style: Theme.of(
                  context,
                ).textTheme.bodyLarge?.copyWith(color: AppColors.steel),
              ),
              if (_page == 2) ...<Widget>[
                const SizedBox(height: 22),
                OutlinedButton.icon(
                  onPressed: _loadingProtection ? null : _checkProtection,
                  icon: _loadingProtection
                      ? const SizedBox.square(
                          dimension: 18,
                          child: CircularProgressIndicator(strokeWidth: 2),
                        )
                      : const Icon(Icons.graphic_eq_rounded),
                  label: const Text('Tester les protections'),
                ),
                if (_protectionSummary != null) ...<Widget>[
                  const SizedBox(height: 12),
                  Semantics(
                    liveRegion: true,
                    child: Text(
                      _protectionSummary!,
                      style: Theme.of(context).textTheme.bodyMedium,
                    ),
                  ),
                ],
              ],
              const Spacer(),
              Row(
                children: List<Widget>.generate(
                  _pages.length,
                  (int index) => AnimatedContainer(
                    duration: MediaQuery.disableAnimationsOf(context)
                        ? Duration.zero
                        : const Duration(milliseconds: 260),
                    width: index == _page ? 28 : 8,
                    height: 8,
                    margin: const EdgeInsets.only(right: 8),
                    decoration: BoxDecoration(
                      color: index == _page
                          ? AppColors.cobalt
                          : AppColors.divider,
                      borderRadius: BorderRadius.circular(8),
                    ),
                  ),
                ),
              ),
              const SizedBox(height: 22),
              FilledButton(
                onPressed: _next,
                child: Text(
                  _page == _pages.length - 1
                      ? 'Créer mon premier réveil'
                      : 'Continuer',
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _OnboardingContent {
  const _OnboardingContent({
    required this.eyebrow,
    required this.title,
    required this.body,
    required this.icon,
  });

  final String eyebrow;
  final String title;
  final String body;
  final IconData icon;
}
