import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../app/providers.dart';
import '../../core/theme/app_theme.dart';
import '../../domain/alarm_sound.dart';
import '../../native/alarm_api.g.dart';

/// Réglages sonores du réveil : sonnerie, montée progressive, voix, secours et report.
class AlarmSoundStep extends ConsumerStatefulWidget {
  const AlarmSoundStep({required this.plan, super.key});

  final AlarmSoundPlan plan;

  @override
  ConsumerState<AlarmSoundStep> createState() => _AlarmSoundStepState();
}

class _AlarmSoundStepState extends ConsumerState<AlarmSoundStep> {
  bool _previewing = false;
  String? _error;

  @override
  void dispose() {
    unawaited(_stopPreview());
    super.dispose();
  }

  AlarmSoundPlan get _plan => widget.plan;

  void _update(AlarmSoundPlan plan) =>
      ref.read(alarmDraftProvider.notifier).setSound(plan);

  Future<void> _stopPreview() async {
    try {
      await ref.read(nativeAlarmRepositoryProvider).stopSoundPreview();
    } catch (_) {
      // Aucun extrait en cours.
    }
  }

  Future<void> _togglePreview() async {
    if (_previewing) {
      await _stopPreview();
      if (mounted) setState(() => _previewing = false);
      return;
    }
    setState(() {
      _previewing = true;
      _error = null;
    });
    try {
      await ref
          .read(nativeAlarmRepositoryProvider)
          .previewSound(_plan.encode());
      // L'extrait s'arrête seul côté Android : le bouton revient à son état de repos.
      Future<void>.delayed(const Duration(seconds: 8), () {
        if (mounted) setState(() => _previewing = false);
      });
    } catch (error) {
      if (mounted) {
        setState(() {
          _previewing = false;
          _error = 'Extrait indisponible : $error';
        });
      }
    }
  }

  Future<void> _pickSound() async {
    await _stopPreview();
    try {
      final NativeSoundChoice? choice = await ref
          .read(nativeAlarmRepositoryProvider)
          .pickAlarmSound(_plan.soundUri);
      if (choice == null || !mounted) return;
      _update(_plan.copyWith(soundUri: choice.uri, soundLabel: choice.label));
    } catch (error) {
      if (mounted) setState(() => _error = 'Sélecteur indisponible : $error');
    }
  }

  void _restoreBundledSound() {
    _update(
      _plan.copyWith(
        soundUri: '',
        soundLabel: AlarmSoundPlan.defaults.soundLabel,
      ),
    );
  }

  Future<void> _pickGentle() async {
    final int? chosen = await _showOptions<int>(
      title: 'Réveil en douceur',
      subtitle: 'Le volume augmente progressivement pendant la période définie',
      options: AlarmSoundPlan.gentleOptions,
      selected: _plan.gentleWakeSeconds,
      label: (int value) =>
          AlarmSoundPlan(gentleWakeSeconds: value).gentleLabel,
    );
    if (chosen != null) _update(_plan.copyWith(gentleWakeSeconds: chosen));
  }

  Future<void> _configureSnooze() async {
    AlarmSoundPlan draft = _plan;
    final AlarmSoundPlan? result = await showModalBottomSheet<AlarmSoundPlan>(
      context: context,
      backgroundColor: AppColors.surfaceRaised,
      showDragHandle: true,
      isScrollControlled: true,
      builder: (BuildContext sheetContext) => StatefulBuilder(
        builder: (BuildContext context, StateSetter setSheetState) => SafeArea(
          child: SingleChildScrollView(
            padding: const EdgeInsets.fromLTRB(22, 4, 22, 24),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: <Widget>[
                Text('Répéter', style: Theme.of(context).textTheme.titleLarge),
                const SizedBox(height: 6),
                Text(
                  'La sonnerie revient après le délai choisi, un nombre de fois limité. Au-delà, seule la mission l’arrête.',
                  style: Theme.of(
                    context,
                  ).textTheme.bodySmall?.copyWith(color: AppColors.steel),
                ),
                const SizedBox(height: 14),
                SwitchListTile(
                  contentPadding: EdgeInsets.zero,
                  title: const Text('Autoriser le report'),
                  value: draft.snoozeEnabled,
                  onChanged: (bool value) => setSheetState(
                    () => draft = draft.copyWith(snoozeEnabled: value),
                  ),
                ),
                if (draft.snoozeEnabled) ...<Widget>[
                  const SizedBox(height: 10),
                  Text(
                    'Intervalle',
                    style: Theme.of(context).textTheme.labelLarge,
                  ),
                  const SizedBox(height: 8),
                  Wrap(
                    spacing: 8,
                    children: <Widget>[
                      for (final int minutes in AlarmSoundPlan.snoozeIntervals)
                        ChoiceChip(
                          label: Text('$minutes min'),
                          selected: draft.snoozeMinutes == minutes,
                          onSelected: (_) => setSheetState(
                            () =>
                                draft = draft.copyWith(snoozeMinutes: minutes),
                          ),
                        ),
                    ],
                  ),
                  const SizedBox(height: 16),
                  Text(
                    'Nombre maximal de répétitions',
                    style: Theme.of(context).textTheme.labelLarge,
                  ),
                  const SizedBox(height: 8),
                  Wrap(
                    spacing: 8,
                    children: <Widget>[
                      for (final int repeats in AlarmSoundPlan.snoozeRepeats)
                        ChoiceChip(
                          label: Text('$repeats fois'),
                          selected: draft.snoozeMaxRepeats == repeats,
                          onSelected: (_) => setSheetState(
                            () => draft = draft.copyWith(
                              snoozeMaxRepeats: repeats,
                            ),
                          ),
                        ),
                    ],
                  ),
                ],
                const SizedBox(height: 22),
                FilledButton(
                  onPressed: () => Navigator.of(sheetContext).pop(draft),
                  child: const Text('Enregistrer le réglage'),
                ),
              ],
            ),
          ),
        ),
      ),
    );
    if (result != null) _update(result);
  }

  Future<T?> _showOptions<T>({
    required String title,
    required String subtitle,
    required List<T> options,
    required T selected,
    required String Function(T value) label,
  }) => showModalBottomSheet<T>(
    context: context,
    backgroundColor: AppColors.surfaceRaised,
    showDragHandle: true,
    builder: (BuildContext sheetContext) => SafeArea(
      child: SingleChildScrollView(
        padding: const EdgeInsets.fromLTRB(22, 4, 22, 24),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: <Widget>[
            Text(title, style: Theme.of(sheetContext).textTheme.titleLarge),
            const SizedBox(height: 6),
            Text(
              subtitle,
              style: Theme.of(
                sheetContext,
              ).textTheme.bodySmall?.copyWith(color: AppColors.steel),
            ),
            const SizedBox(height: 10),
            // `RadioGroup` remplace `groupValue`/`onChanged`, dépréciés depuis Flutter 3.32.
            RadioGroup<T>(
              groupValue: selected,
              onChanged: (T? value) => Navigator.of(sheetContext).pop(value),
              child: Column(
                children: <Widget>[
                  for (final T option in options)
                    RadioListTile<T>(
                      contentPadding: EdgeInsets.zero,
                      value: option,
                      title: Text(label(option)),
                    ),
                ],
              ),
            ),
          ],
        ),
      ),
    ),
  );

  @override
  Widget build(BuildContext context) {
    return SingleChildScrollView(
      padding: const EdgeInsets.fromLTRB(22, 28, 22, 20),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: <Widget>[
          Text(
            'SON DE L’ALARME',
            style: Theme.of(context).textTheme.labelMedium?.copyWith(
              color: AppColors.cobalt,
              letterSpacing: 0.9,
            ),
          ),
          const SizedBox(height: 10),
          Text(
            'Qu’est-ce qui vous réveille ?',
            style: Theme.of(context).textTheme.headlineLarge,
          ),
          const SizedBox(height: 24),
          Material(
            color: AppColors.surface,
            shape: RoundedRectangleBorder(
              borderRadius: BorderRadius.circular(22),
              side: const BorderSide(color: AppColors.divider),
            ),
            clipBehavior: Clip.antiAlias,
            child: Padding(
              padding: const EdgeInsets.all(18),
              child: Column(
                children: <Widget>[
                  Row(
                    children: <Widget>[
                      IconButton.filledTonal(
                        onPressed: _togglePreview,
                        tooltip: _previewing
                            ? 'Arrêter l’extrait'
                            : 'Écouter un extrait',
                        icon: Icon(
                          _previewing
                              ? Icons.stop_rounded
                              : Icons.play_arrow_rounded,
                        ),
                      ),
                      const SizedBox(width: 12),
                      Expanded(
                        child: Text(
                          _plan.soundLabel,
                          maxLines: 2,
                          overflow: TextOverflow.ellipsis,
                          style: Theme.of(context).textTheme.titleMedium,
                        ),
                      ),
                      IconButton(
                        onPressed: _pickSound,
                        tooltip: 'Choisir une sonnerie',
                        icon: const Icon(Icons.chevron_right_rounded),
                      ),
                    ],
                  ),
                  if (_plan.soundUri.isNotEmpty)
                    Align(
                      alignment: Alignment.centerLeft,
                      child: TextButton.icon(
                        onPressed: _restoreBundledSound,
                        icon: const Icon(Icons.restart_alt_rounded),
                        label: const Text('Revenir au son Super Alarmy'),
                      ),
                    ),
                  const SizedBox(height: 8),
                  Row(
                    children: <Widget>[
                      const Icon(
                        Icons.volume_up_rounded,
                        color: AppColors.steel,
                      ),
                      Expanded(
                        child: Slider(
                          value: _plan.volumePercent.toDouble(),
                          min: 10,
                          max: 100,
                          divisions: 18,
                          label: _plan.volumeLabel,
                          onChanged: (double value) => _update(
                            _plan.copyWith(volumePercent: value.round()),
                          ),
                        ),
                      ),
                      IconButton(
                        onPressed: () =>
                            _update(_plan.copyWith(vibrate: !_plan.vibrate)),
                        tooltip: _plan.vibrate
                            ? 'Désactiver la vibration'
                            : 'Activer la vibration',
                        icon: Icon(
                          _plan.vibrate
                              ? Icons.vibration_rounded
                              : Icons.smartphone_rounded,
                          color: _plan.vibrate
                              ? AppColors.cobalt
                              : AppColors.steel,
                        ),
                      ),
                    ],
                  ),
                  const Divider(height: 24),
                  ListTile(
                    contentPadding: EdgeInsets.zero,
                    onTap: _pickGentle,
                    title: const Text('Réveil en douceur'),
                    subtitle: const Text('Le volume monte progressivement'),
                    trailing: Row(
                      mainAxisSize: MainAxisSize.min,
                      children: <Widget>[
                        Text(
                          _plan.gentleLabel,
                          style: Theme.of(context).textTheme.bodyMedium,
                        ),
                        const Icon(Icons.chevron_right_rounded),
                      ],
                    ),
                  ),
                  SwitchListTile(
                    contentPadding: EdgeInsets.zero,
                    title: const Text('Pression du temps'),
                    subtitle: const Text(
                      'Une voix annonce l’heure, votre raison, puis les minutes perdues',
                    ),
                    value: _plan.timePressureVoice,
                    onChanged: (bool value) =>
                        _update(_plan.copyWith(timePressureVoice: value)),
                  ),
                  SwitchListTile(
                    contentPadding: EdgeInsets.zero,
                    title: const Text('Son de sauvegarde'),
                    subtitle: const Text(
                      'Bip fort si la sonnerie choisie reste inaudible',
                    ),
                    value: _plan.backupSound,
                    onChanged: (bool value) =>
                        _update(_plan.copyWith(backupSound: value)),
                  ),
                ],
              ),
            ),
          ),
          const SizedBox(height: 18),
          Material(
            color: AppColors.surface,
            shape: RoundedRectangleBorder(
              borderRadius: BorderRadius.circular(22),
              side: const BorderSide(color: AppColors.divider),
            ),
            clipBehavior: Clip.antiAlias,
            child: Padding(
              padding: const EdgeInsets.symmetric(horizontal: 18, vertical: 4),
              child: ListTile(
                contentPadding: EdgeInsets.zero,
                onTap: _configureSnooze,
                title: const Text('Répéter'),
                subtitle: const Text(
                  'Report borné, puis la mission reprend la main',
                ),
                trailing: Row(
                  mainAxisSize: MainAxisSize.min,
                  children: <Widget>[
                    Text(
                      _plan.snoozeLabel,
                      style: Theme.of(context).textTheme.bodyMedium,
                    ),
                    const Icon(Icons.chevron_right_rounded),
                  ],
                ),
              ),
            ),
          ),
          if (_error != null) ...<Widget>[
            const SizedBox(height: 14),
            Text(
              _error!,
              style: Theme.of(
                context,
              ).textTheme.bodySmall?.copyWith(color: AppColors.coral),
            ),
          ],
        ],
      ),
    );
  }
}
