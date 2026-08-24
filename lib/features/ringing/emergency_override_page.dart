import 'dart:async';

import 'package:drift/drift.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../app/providers.dart';
import '../../core/theme/app_theme.dart';
import '../../data/app_database.dart';
import '../../domain/alarm_models.dart';
import '../../native/alarm_api.g.dart';

class EmergencyOverridePage extends ConsumerStatefulWidget {
  const EmergencyOverridePage({
    required this.alarmId,
    this.countdownSeconds = 60,
    this.skyValidated = false,
    super.key,
  });
  final String alarmId;
  final int countdownSeconds;
  final bool skyValidated;

  @override
  ConsumerState<EmergencyOverridePage> createState() =>
      _EmergencyOverridePageState();
}

class _EmergencyOverridePageState extends ConsumerState<EmergencyOverridePage> {
  final TextEditingController _controller = TextEditingController();
  Timer? _timer;
  late int _remaining;
  bool _finalConfirmation = false;
  bool _submitting = false;
  String? _error;

  @override
  void initState() {
    super.initState();
    _remaining = widget.countdownSeconds;
    if (_remaining > 0) {
      _timer = Timer.periodic(const Duration(seconds: 1), (Timer timer) {
        if (!mounted) {
          timer.cancel();
          return;
        }
        if (_remaining <= 1) {
          timer.cancel();
          setState(() => _remaining = 0);
        } else {
          setState(() => _remaining--);
        }
      });
    }
    _controller.addListener(() => setState(() {}));
  }

  @override
  void dispose() {
    _timer?.cancel();
    _controller.dispose();
    super.dispose();
  }

  /// Quitte la sortie d'urgence.
  ///
  /// Cette page est ouverte directement depuis l'écran de réveil natif : la pile Flutter est
  /// vide, et un simple retour arrière n'aurait nulle part où aller. La caméra reprend donc la
  /// main tant que la sonnerie dure.
  Future<void> _leave() async {
    if (_submitting) return;
    final String? ringing = ref.read(ringingAlarmIdProvider);
    if (ringing == widget.alarmId) {
      try {
        await ref
            .read(nativeAlarmRepositoryProvider)
            .startMission(widget.alarmId, NativeMissionMode.precisePlace);
        return;
      } catch (_) {
        // Caméra indisponible : l'écran de repli reste accessible.
      }
      if (mounted) context.go('/alarm/${widget.alarmId}/ringing');
      return;
    }
    if (!mounted) return;
    if (context.canPop()) {
      context.pop();
    } else {
      context.go('/home');
    }
  }

  bool get _phraseValid => OverridePhrase.matches(_controller.text);
  bool get _canSubmit => _remaining == 0 && _phraseValid && _finalConfirmation;

  Future<void> _submit() async {
    if (!_canSubmit || _submitting) return;
    setState(() {
      _submitting = true;
      _error = null;
    });
    try {
      // L'heure de départ vient du natif : elle aligne cette ligne d'historique sur celle émise
      // par le service, que la déduplication fusionne ensuite en un seul enregistrement.
      int startedAtMs = DateTime.now().millisecondsSinceEpoch;
      int durationSeconds = widget.countdownSeconds;
      try {
        final status = await ref
            .read(nativeAlarmRepositoryProvider)
            .ringingStatus();
        if (status.startedAtEpochMs > 0) {
          startedAtMs = status.startedAtEpochMs;
          durationSeconds =
              ((DateTime.now().millisecondsSinceEpoch - startedAtMs) / 1000)
                  .round();
        }
      } catch (_) {
        // Statut indisponible : les valeurs locales suffisent.
      }

      await ref.read(nativeAlarmRepositoryProvider).stopRinging(widget.alarmId);
      final AppDatabase database = ref.read(databaseProvider);
      await database.updateAlarmState(widget.alarmId, 'overridden');
      final bool inserted = await database.addRunIfAbsent(
        AlarmRunsCompanion.insert(
          alarmId: widget.alarmId,
          scheduledAtMs: startedAtMs,
          startedAtMs: startedAtMs,
          durationSeconds: durationSeconds < 0 ? 0 : durationSeconds,
          result: 'overridden',
          attempts: const Value<int>(1),
          overrideReason: Value<String>(
            widget.skyValidated
                ? 'Secours ciel confirmé'
                : 'Urgence réelle confirmée',
          ),
        ),
      );
      if (inserted) ref.invalidate(historyProvider);
      ref.read(ringingAlarmIdProvider.notifier).state = null;
      if (mounted) context.go('/home');
    } catch (error) {
      if (!mounted) return;
      setState(() {
        _submitting = false;
        _error = 'La sonnerie n’a pas pu être arrêtée : $error';
      });
    }
  }

  @override
  Widget build(BuildContext context) => PopScope(
    canPop: false,
    onPopInvokedWithResult: (bool didPop, Object? result) {
      if (!didPop) unawaited(_leave());
    },
    child: _buildScaffold(context),
  );

  Widget _buildScaffold(BuildContext context) => Scaffold(
    appBar: AppBar(
      title: Text(widget.skyValidated ? 'Secours ciel' : 'Urgence réelle'),
      leading: IconButton(
        onPressed: _submitting ? null : () => unawaited(_leave()),
        icon: const Icon(Icons.arrow_back_rounded),
        tooltip: 'Retour',
      ),
    ),
    body: SafeArea(
      top: false,
      child: ListView(
        padding: const EdgeInsets.fromLTRB(22, 20, 22, 24),
        children: <Widget>[
          Container(
            width: 92,
            height: 92,
            alignment: Alignment.center,
            decoration: BoxDecoration(
              shape: BoxShape.circle,
              color: AppColors.amber.withValues(alpha: 0.12),
              border: Border.all(
                color: AppColors.amber.withValues(alpha: 0.55),
              ),
            ),
            child: Text(
              '$_remaining',
              style: Theme.of(
                context,
              ).textTheme.headlineLarge?.copyWith(color: AppColors.amber),
            ),
          ),
          const SizedBox(height: 24),
          Text(
            widget.skyValidated
                ? 'Le ciel a été validé.'
                : 'Cette sortie sera enregistrée.',
            style: Theme.of(context).textTheme.headlineLarge,
          ),
          const SizedBox(height: 12),
          Text(
            widget.skyValidated
                ? 'Confirmez l’abandon des missions restantes pour arrêter définitivement la sonnerie.'
                : 'Le compte à rebours est incompressible. Il existe pour une urgence réelle, pas comme raccourci de réveil.',
            style: Theme.of(
              context,
            ).textTheme.bodyLarge?.copyWith(color: AppColors.steel),
          ),
          const SizedBox(height: 26),
          Text(
            'Recopiez exactement :',
            style: Theme.of(context).textTheme.labelLarge,
          ),
          const SizedBox(height: 8),
          SelectableText(
            OverridePhrase.display,
            style: Theme.of(
              context,
            ).textTheme.titleMedium?.copyWith(color: AppColors.amber),
          ),
          const SizedBox(height: 6),
          Text(
            'L’apostrophe droite et les majuscules sont acceptées.',
            style: Theme.of(context).textTheme.bodySmall,
          ),
          const SizedBox(height: 12),
          TextField(
            controller: _controller,
            enabled: _remaining == 0 && !_submitting,
            autocorrect: false,
            enableSuggestions: false,
            decoration: InputDecoration(
              labelText: _remaining == 0
                  ? 'Phrase de confirmation'
                  : 'Disponible dans $_remaining s',
              suffixIcon: _phraseValid
                  ? const Icon(
                      Icons.check_circle_rounded,
                      color: Color(0xFF55D79D),
                    )
                  : null,
            ),
          ),
          const SizedBox(height: 14),
          CheckboxListTile(
            value: _finalConfirmation,
            onChanged: _remaining == 0 && _phraseValid && !_submitting
                ? (bool? value) =>
                      setState(() => _finalConfirmation = value ?? false)
                : null,
            contentPadding: EdgeInsets.zero,
            controlAffinity: ListTileControlAffinity.leading,
            title: Text(
              widget.skyValidated
                  ? 'Je confirme l’abandon des missions restantes.'
                  : 'Je confirme qu’il s’agit d’une urgence réelle.',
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
          const SizedBox(height: 22),
          FilledButton(
            onPressed: _canSubmit && !_submitting ? _submit : null,
            style: FilledButton.styleFrom(
              backgroundColor: AppColors.amber,
              foregroundColor: AppColors.night,
            ),
            child: _submitting
                ? const SizedBox.square(
                    dimension: 22,
                    child: CircularProgressIndicator(strokeWidth: 2),
                  )
                : const Text('Abandonner et enregistrer'),
          ),
        ],
      ),
    ),
  );
}
