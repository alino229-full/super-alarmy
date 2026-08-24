import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../app/providers.dart';
import '../../core/theme/app_theme.dart';
import '../../native/alarm_api.g.dart';

/// Réglages du message affiché après la mission.
///
/// La génération distante est facultative et désactivée par défaut : elle envoie la raison du
/// réveil à un fournisseur tiers, ce que l'écran énonce sans détour. Sans elle, le message reste
/// composé localement, hors ligne et instantanément.
class MotivationSettingsCard extends ConsumerStatefulWidget {
  const MotivationSettingsCard({super.key});

  @override
  ConsumerState<MotivationSettingsCard> createState() =>
      _MotivationSettingsCardState();
}

class _MotivationSettingsCardState
    extends ConsumerState<MotivationSettingsCard> {
  final TextEditingController _keyController = TextEditingController();
  final TextEditingController _modelController = TextEditingController();
  NativeMotivationSettings? _settings;
  String? _preview;
  String? _error;
  bool _busy = false;

  @override
  void initState() {
    super.initState();
    unawaited(_load());
  }

  @override
  void dispose() {
    _keyController.dispose();
    _modelController.dispose();
    super.dispose();
  }

  Future<void> _load() async {
    try {
      final NativeMotivationSettings settings = await ref
          .read(nativeAlarmRepositoryProvider)
          .motivationSettings();
      if (!mounted) return;
      setState(() {
        _settings = settings;
        _modelController.text = settings.model;
      });
    } catch (error) {
      if (mounted) setState(() => _error = 'Réglages illisibles : $error');
    }
  }

  Future<void> _run(Future<void> Function() action) async {
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      await action();
      await _load();
    } catch (error) {
      if (mounted) setState(() => _error = '$error');
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _saveKey() async {
    final String key = _keyController.text.trim();
    if (key.isEmpty) return;
    await _run(() async {
      await ref.read(nativeAlarmRepositoryProvider).setMotivationApiKey(key);
      _keyController.clear();
    });
  }

  Future<void> _preview4() async {
    setState(() {
      _busy = true;
      _error = null;
      _preview = null;
    });
    try {
      final String text = await ref
          .read(nativeAlarmRepositoryProvider)
          .previewMotivation('Courir avant le travail');
      if (mounted) setState(() => _preview = text);
    } catch (error) {
      if (mounted) setState(() => _error = 'Aperçu impossible : $error');
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final NativeMotivationSettings? settings = _settings;
    return Material(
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
              'MESSAGE DU MATIN',
              style: Theme.of(context).textTheme.labelMedium?.copyWith(
                color: AppColors.steel,
                letterSpacing: 0.8,
              ),
            ),
          ),
          const ListTile(
            leading: Icon(Icons.auto_awesome_outlined),
            title: Text('Texte local'),
            subtitle: Text(
              'Composé sur l’appareil à partir de votre raison. Toujours actif.',
            ),
          ),
          SwitchListTile(
            secondary: const Icon(Icons.cloud_outlined),
            title: const Text('Génération par IA en ligne'),
            subtitle: Text(
              settings?.hasApiKey == true
                  ? 'Votre raison de réveil est envoyée à OpenRouter pour rédiger le message.'
                  : 'Ajoutez une clé OpenRouter pour activer cette option.',
            ),
            value: settings?.remoteEnabled ?? false,
            onChanged: settings?.hasApiKey == true && !_busy
                ? (bool value) => _run(
                    () => ref
                        .read(nativeAlarmRepositoryProvider)
                        .setMotivationRemoteEnabled(value),
                  )
                : null,
          ),
          Padding(
            padding: const EdgeInsets.fromLTRB(18, 4, 18, 18),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: <Widget>[
                if (settings?.hasApiKey == true)
                  Row(
                    children: <Widget>[
                      const Icon(
                        Icons.key_rounded,
                        size: 18,
                        color: Color(0xFF55D79D),
                      ),
                      const SizedBox(width: 8),
                      Expanded(
                        child: Text(
                          'Clé enregistrée et chiffrée par le Keystore Android.',
                          style: Theme.of(context).textTheme.bodySmall,
                        ),
                      ),
                      TextButton(
                        onPressed: _busy
                            ? null
                            : () => _run(
                                () => ref
                                    .read(nativeAlarmRepositoryProvider)
                                    .setMotivationApiKey(null),
                              ),
                        child: const Text('Retirer'),
                      ),
                    ],
                  ),
                const SizedBox(height: 8),
                TextField(
                  controller: _keyController,
                  obscureText: true,
                  autocorrect: false,
                  enableSuggestions: false,
                  decoration: InputDecoration(
                    labelText: settings?.hasApiKey == true
                        ? 'Remplacer la clé OpenRouter'
                        : 'Clé OpenRouter',
                    hintText: 'sk-or-…',
                    suffixIcon: IconButton(
                      tooltip: 'Enregistrer la clé',
                      onPressed: _busy ? null : _saveKey,
                      icon: const Icon(Icons.check_rounded),
                    ),
                  ),
                ),
                const SizedBox(height: 12),
                TextField(
                  controller: _modelController,
                  autocorrect: false,
                  enableSuggestions: false,
                  decoration: InputDecoration(
                    labelText: 'Modèle',
                    helperText: 'Un modèle gratuit d’OpenRouter suffit.',
                    suffixIcon: IconButton(
                      tooltip: 'Enregistrer le modèle',
                      onPressed: _busy
                          ? null
                          : () => _run(
                              () => ref
                                  .read(nativeAlarmRepositoryProvider)
                                  .setMotivationModel(
                                    _modelController.text.trim(),
                                  ),
                            ),
                      icon: const Icon(Icons.check_rounded),
                    ),
                  ),
                ),
                const SizedBox(height: 14),
                OutlinedButton.icon(
                  onPressed: _busy ? null : _preview4,
                  icon: _busy
                      ? const SizedBox.square(
                          dimension: 18,
                          child: CircularProgressIndicator(strokeWidth: 2),
                        )
                      : const Icon(Icons.visibility_outlined),
                  label: const Text('Voir un exemple'),
                ),
                if (_preview != null) ...<Widget>[
                  const SizedBox(height: 12),
                  Container(
                    width: double.infinity,
                    padding: const EdgeInsets.all(14),
                    decoration: BoxDecoration(
                      color: AppColors.surfaceRaised,
                      borderRadius: BorderRadius.circular(14),
                    ),
                    child: Text(
                      _preview!,
                      style: Theme.of(context).textTheme.bodyLarge,
                    ),
                  ),
                ],
                if (_error != null) ...<Widget>[
                  const SizedBox(height: 12),
                  Text(
                    _error!,
                    style: Theme.of(
                      context,
                    ).textTheme.bodySmall?.copyWith(color: AppColors.coral),
                  ),
                ],
                const SizedBox(height: 12),
                Text(
                  'Le réveil n’attend jamais le réseau : le message est préparé pendant la sonnerie, et le texte local prend le relais s’il n’arrive pas.',
                  style: Theme.of(context).textTheme.bodySmall,
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}
