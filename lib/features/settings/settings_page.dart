import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../../app/providers.dart';
import '../../core/theme/app_theme.dart';
import 'motivation_settings.dart';

class SettingsPage extends ConsumerStatefulWidget {
  const SettingsPage({super.key});

  @override
  ConsumerState<SettingsPage> createState() => _SettingsPageState();
}

class _SettingsPageState extends ConsumerState<SettingsPage> {
  bool _reducedMotion = false;
  bool _haptics = true;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    final SharedPreferences preferences = await SharedPreferences.getInstance();
    if (!mounted) return;
    setState(() {
      _reducedMotion = preferences.getBool('reduced_motion') ?? false;
      _haptics = preferences.getBool('haptics') ?? true;
    });
    ref.read(reducedMotionProvider.notifier).state = _reducedMotion;
    // Le réglage était enregistré mais jamais relu : les vibrations partaient malgré tout.
    ref.read(hapticsProvider.notifier).state = _haptics;
  }

  Future<void> _set(String key, bool value) async {
    final SharedPreferences preferences = await SharedPreferences.getInstance();
    await preferences.setBool(key, value);
  }

  @override
  Widget build(BuildContext context) => SafeArea(
    child: ListView(
      padding: const EdgeInsets.fromLTRB(22, 24, 22, 28),
      children: <Widget>[
        Text(
          'RÉGLAGES',
          style: Theme.of(context).textTheme.labelMedium?.copyWith(
            color: AppColors.steel,
            letterSpacing: 0.9,
          ),
        ),
        const SizedBox(height: 8),
        Text(
          'Un instrument,\npas une distraction.',
          style: Theme.of(context).textTheme.headlineLarge,
        ),
        const SizedBox(height: 26),
        _SettingsGroup(
          title: 'Expérience',
          children: <Widget>[
            SwitchListTile(
              secondary: const Icon(Icons.accessibility_new_rounded),
              title: const Text('Animations réduites'),
              //subtitle: const Text('Supprime les déplacements et pulsations'),
              value: _reducedMotion,
              onChanged: (bool value) {
                setState(() => _reducedMotion = value);
                ref.read(reducedMotionProvider.notifier).state = value;
                unawaited(_set('reduced_motion', value));
              },
            ),
            SwitchListTile(
              secondary: const Icon(Icons.vibration_rounded),
              title: const Text('Retours haptiques'),
              //subtitle: const Text('Confirmation physique des actions fortes'),
              value: _haptics,
              onChanged: (bool value) {
                setState(() => _haptics = value);
                ref.read(hapticsProvider.notifier).state = value;
                unawaited(_set('haptics', value));
              },
            ),
          ],
        ),
        const SizedBox(height: 18),
        const _ProtectionEntry(),
        const SizedBox(height: 18),
        const MotivationSettingsCard(),
        const SizedBox(height: 18),
      ],
    ),
  );
}

/// Accès au centre de protection, avec l'état lu au passage.
///
/// La pastille indique le nombre d'actions requises sans qu'il faille ouvrir la page.
class _ProtectionEntry extends ConsumerStatefulWidget {
  const _ProtectionEntry();

  @override
  ConsumerState<_ProtectionEntry> createState() => _ProtectionEntryState();
}

class _ProtectionEntryState extends ConsumerState<_ProtectionEntry> {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) => unawaited(_refresh()));
  }

  Future<void> _refresh() async {
    try {
      final status = await ref
          .read(nativeAlarmRepositoryProvider)
          .protectionStatus();
      if (!mounted) return;
      ref.read(protectionStatusProvider.notifier).state = status;
    } catch (_) {
      // La page dédiée affichera l'erreur en détail.
    }
  }

  @override
  Widget build(BuildContext context) {
    final status = ref.watch(protectionStatusProvider);
    final List<bool> checks = status == null
        ? const <bool>[]
        : <bool>[
            status.exactAlarms,
            status.notifications,
            status.fullScreenIntent,
            status.drawOverApps,
            status.batteryOptimizationIgnored,
            status.camera,
            status.audio,
            status.modelAvailable,
          ];
    final int missing = checks.where((bool value) => !value).length;
    final bool ready = checks.isNotEmpty && missing == 0;
    return Material(
      color: AppColors.surface,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(22),
        side: const BorderSide(color: AppColors.divider),
      ),
      clipBehavior: Clip.antiAlias,
      child: ListTile(
        contentPadding: const EdgeInsets.symmetric(horizontal: 18, vertical: 8),
        onTap: () => context.push('/protection'),
        leading: Icon(
          ready ? Icons.verified_user_rounded : Icons.verified_user_outlined,
          color: checks.isEmpty
              ? AppColors.steel
              : ready
              ? const Color(0xFF55D79D)
              : AppColors.amber,
        ),
        title: const Text('Centre de protection'),
        subtitle: Text(
          checks.isEmpty
              ? 'Vérifier ce qui peut vous réveiller'
              : ready
              ? 'Toutes les protections sont prêtes'
              : '$missing action(s) requise(s)',
        ),
        trailing: const Icon(Icons.chevron_right_rounded),
      ),
    );
  }
}

class _SettingsGroup extends StatelessWidget {
  const _SettingsGroup({required this.title, required this.children});
  final String title;
  final List<Widget> children;
  @override
  Widget build(BuildContext context) => Material(
    color: AppColors.surface,
    shape: RoundedRectangleBorder(
      borderRadius: BorderRadius.circular(22),
      side: const BorderSide(color: AppColors.divider),
    ),
    clipBehavior: Clip.antiAlias,
    child: Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: <Widget>[
        Padding(
          padding: const EdgeInsets.fromLTRB(18, 17, 18, 6),
          child: Text(
            title.toUpperCase(),
            style: Theme.of(context).textTheme.labelMedium?.copyWith(
              color: AppColors.steel,
              letterSpacing: 0.8,
            ),
          ),
        ),
        ...children,
      ],
    ),
  );
}
