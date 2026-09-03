import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../app/providers.dart';
import '../../core/theme/app_theme.dart';
import '../../native/alarm_api.g.dart';

class ProtectionPage extends ConsumerStatefulWidget {
  const ProtectionPage({super.key});

  @override
  ConsumerState<ProtectionPage> createState() => _ProtectionPageState();
}

class _ProtectionPageState extends ConsumerState<ProtectionPage>
    with WidgetsBindingObserver {
  bool _loading = false;
  String? _error;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    WidgetsBinding.instance.addPostFrameCallback((_) => unawaited(_refresh()));
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    // Sans cette relecture, une autorisation accordée dans les réglages Android continuait
    // d'apparaître en rouge jusqu'au prochain tiré-pour-rafraîchir.
    if (state == AppLifecycleState.resumed) unawaited(_refresh());
  }

  Future<void> _refresh() async {
    if (!mounted) return;
    setState(() => _loading = true);
    try {
      final NativeProtectionStatus status = await ref
          .read(nativeAlarmRepositoryProvider)
          .protectionStatus();
      if (!mounted) return;
      ref.read(protectionStatusProvider.notifier).state = status;
      setState(() => _error = null);
    } catch (error) {
      if (!mounted) return;
      setState(() => _error = 'Lecture des protections impossible : $error');
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  Future<void> _open(String key) async {
    try {
      await ref.read(nativeAlarmRepositoryProvider).openProtectionSettings(key);
    } catch (error) {
      if (!mounted) return;
      setState(() => _error = 'Réglage indisponible : $error');
    }
  }

  /// Retire la protection contre la désinstallation.
  ///
  /// Le refus vient du natif, pas d'ici : lui seul sait si une sonnerie court
  /// ou si un report attend. L'écran se contente de le dire.
  Future<void> _releaseUninstallProtection() async {
    try {
      final bool released = await ref
          .read(nativeAlarmRepositoryProvider)
          .releaseUninstallProtection();
      if (!mounted) return;
      if (!released) {
        setState(() => _error = 'Un réveil est en cours.');
        return;
      }
      setState(() => _error = null);
      await _refresh();
    } catch (error) {
      if (!mounted) return;
      setState(() => _error = 'Retrait impossible : $error');
    }
  }

  @override
  Widget build(BuildContext context) {
    final NativeProtectionStatus? status = ref.watch(protectionStatusProvider);
    final List<_ProtectionItem> items = status == null
        ? const <_ProtectionItem>[]
        : <_ProtectionItem>[
            _ProtectionItem(
              'Alarmes exactes',
              'Déclenchement à l’heure prévue',
              status.exactAlarms,
              'exact_alarm',
            ),
            _ProtectionItem(
              'Notifications',
              'Service visible pendant la sonnerie',
              status.notifications,
              'notifications',
            ),
            _ProtectionItem(
              'Plein écran',
              'Ouverture sur écran verrouillé',
              status.fullScreenIntent,
              'full_screen',
            ),
            _ProtectionItem(
              'Affichage par-dessus les apps',
              'Ramène l’écran de mission si vous quittez l’application',
              status.drawOverApps,
              'overlay',
            ),
            _ProtectionItem(
              'Économie de batterie',
              'Risque de retard réduit',
              status.batteryOptimizationIgnored,
              'battery',
            ),
            _ProtectionItem(
              'Caméra',
              'Nécessaire pour la preuve du lieu',
              status.camera,
              'camera',
            ),
            _ProtectionItem(
              'Volume alarme',
              'Le canal alarme n’est pas à zéro',
              status.audio,
              'audio',
            ),
            _ProtectionItem(
              'Modèle embarqué',
              'Empreinte locale disponible',
              status.modelAvailable,
              'model',
            ),
          ];
    final int ready = items.where((_ProtectionItem item) => item.ready).length;

    return SafeArea(
      child: RefreshIndicator(
        onRefresh: _refresh,
        child: ListView(
          padding: const EdgeInsets.fromLTRB(22, 24, 22, 28),
          children: <Widget>[
            Text(
              'CENTRE DE PROTECTION',
              style: Theme.of(context).textTheme.labelMedium?.copyWith(
                color: AppColors.steel,
                letterSpacing: 0.9,
              ),
            ),
            const SizedBox(height: 8),
            Text(
              'Android ne doit\nrien laisser au hasard.',
              style: Theme.of(context).textTheme.headlineLarge,
            ),
            const SizedBox(height: 22),
            Container(
              padding: const EdgeInsets.all(20),
              decoration: BoxDecoration(
                color: AppColors.surfaceRaised,
                borderRadius: BorderRadius.circular(24),
                border: Border.all(
                  color:
                      (items.isNotEmpty && ready == items.length
                              ? AppColors.cobalt
                              : AppColors.amber)
                          .withValues(alpha: 0.55),
                ),
              ),
              child: Row(
                children: <Widget>[
                  SizedBox(
                    width: 66,
                    height: 66,
                    child: Stack(
                      fit: StackFit.expand,
                      children: <Widget>[
                        CircularProgressIndicator(
                          value: items.isEmpty ? 0 : ready / items.length,
                          strokeWidth: 7,
                          backgroundColor: AppColors.divider,
                        ),
                        Center(
                          child: Text(
                            '$ready/${items.length}',
                            style: Theme.of(context).textTheme.labelLarge,
                          ),
                        ),
                      ],
                    ),
                  ),
                  const SizedBox(width: 18),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: <Widget>[
                        Text(
                          'État du réveil',
                          style: Theme.of(context).textTheme.titleMedium,
                        ),
                        const SizedBox(height: 5),
                        Text(
                          items.isEmpty
                              ? 'Analyse en cours…'
                              : ready == items.length
                              ? 'Toutes les protections sont prêtes.'
                              : '${items.length - ready} action(s) requise(s).',
                          style: Theme.of(context).textTheme.bodySmall,
                        ),
                      ],
                    ),
                  ),
                ],
              ),
            ),
            if (_error != null) ...<Widget>[
              const SizedBox(height: 14),
              Semantics(
                liveRegion: true,
                child: Text(
                  _error!,
                  style: Theme.of(
                    context,
                  ).textTheme.bodyMedium?.copyWith(color: AppColors.coral),
                ),
              ),
            ],
            const SizedBox(height: 18),
            if (_loading && items.isEmpty)
              const Center(
                child: Padding(
                  padding: EdgeInsets.all(32),
                  child: CircularProgressIndicator.adaptive(),
                ),
              )
            else
              ...items.map(
                (_ProtectionItem item) =>
                    _ProtectionTile(item: item, onOpen: () => _open(item.key)),
              ),
            if (status != null) ...<Widget>[
              const SizedBox(height: 8),
              const Divider(color: AppColors.divider),
              const SizedBox(height: 8),
              Text(
                'FACULTATIF',
                style: Theme.of(context).textTheme.labelMedium?.copyWith(
                  color: AppColors.steel,
                  letterSpacing: 0.9,
                ),
              ),
              _UninstallProtectionTile(
                protected: status.uninstallProtected,
                onActivate: () => _open('uninstall'),
                onRelease: _releaseUninstallProtection,
              ),
            ],
            const SizedBox(height: 16),
            Text(
              'Limites Android : un force-stop, la désinstallation ou l’extinction du téléphone empêchent toute application de sonner.',
              style: Theme.of(context).textTheme.bodySmall,
            ),
          ],
        ),
      ),
    );
  }
}

/// Protection facultative, présentée à part.
///
/// Elle ne compte pas parmi les protections requises : l'activer relève du
/// choix, pas de la mise en conformité. Un centre qui afficherait « 8/9 »
/// pour une option non prise ferait passer une décision pour un défaut.
class _UninstallProtectionTile extends StatelessWidget {
  const _UninstallProtectionTile({
    required this.protected,
    required this.onActivate,
    required this.onRelease,
  });

  final bool protected;
  final VoidCallback onActivate;
  final VoidCallback onRelease;

  @override
  Widget build(BuildContext context) => ListTile(
    minTileHeight: 66,
    contentPadding: const EdgeInsets.symmetric(horizontal: 4),
    leading: Icon(
      protected ? Icons.lock_rounded : Icons.lock_open_rounded,
      color: protected ? const Color(0xFF55D79D) : AppColors.steel,
    ),
    title: const Text('Protection contre la désinstallation'),
    subtitle: Text(
      protected
          ? 'Active — Android refuse de désinstaller Super Alarmy. '
                'Retirable, sauf pendant une sonnerie ou un report.'
          : 'Inactive — Super Alarmy peut être désinstallé, y compris '
                'pendant une sonnerie.',
    ),
    trailing: TextButton(
      onPressed: protected ? onRelease : onActivate,
      child: Text(protected ? 'Retirer' : 'Activer'),
    ),
  );
}

class _ProtectionTile extends StatelessWidget {
  const _ProtectionTile({required this.item, required this.onOpen});
  final _ProtectionItem item;
  final VoidCallback onOpen;

  @override
  Widget build(BuildContext context) => ListTile(
    minTileHeight: 66,
    contentPadding: const EdgeInsets.symmetric(horizontal: 4),
    leading: Icon(
      item.ready ? Icons.check_circle_rounded : Icons.warning_rounded,
      color: item.ready ? const Color(0xFF55D79D) : AppColors.amber,
    ),
    title: Text(item.title),
    subtitle: Text(item.description),
    trailing: item.ready
        ? const SizedBox.shrink()
        : IconButton(
            onPressed: onOpen,
            icon: const Icon(Icons.open_in_new_rounded),
            tooltip: 'Ouvrir le réglage',
          ),
  );
}

class _ProtectionItem {
  const _ProtectionItem(this.title, this.description, this.ready, this.key);
  final String title;
  final String description;
  final bool ready;
  final String key;
}

/// Page autonome ouverte depuis les réglages.
///
/// Le contenu reste identique : seule l'enveloppe change, puisque la protection n'est plus un
/// onglet de la barre de navigation.
class ProtectionScreen extends StatelessWidget {
  const ProtectionScreen({super.key});

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(
      title: const Text('Centre de protection'),
      leading: IconButton(
        onPressed: () => context.canPop() ? context.pop() : context.go('/home'),
        icon: const Icon(Icons.arrow_back_rounded),
        tooltip: 'Retour',
      ),
    ),
    body: const ProtectionPage(),
  );
}
