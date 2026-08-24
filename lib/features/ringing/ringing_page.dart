import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../app/providers.dart';
import '../../core/theme/app_theme.dart';
import '../../data/app_database.dart';
import '../../domain/alarm_models.dart';
import '../../native/alarm_api.g.dart';

/// Écran de repli.
///
/// Le réveil s'ouvre normalement sur la caméra native, sans passer par Flutter. Cette page ne
/// s'affiche que si cette caméra n'a pas pu démarrer — autorisation refusée, repère manquant,
/// modèle indisponible — et propose la seule action utile dans ce cas.
class RingingPage extends ConsumerStatefulWidget {
  const RingingPage({required this.alarmId, this.reason, super.key});
  final String alarmId;
  final String? reason;

  @override
  ConsumerState<RingingPage> createState() => _RingingPageState();
}

class _RingingPageState extends ConsumerState<RingingPage> {
  Timer? _ticker;
  String? _error;
  bool _busy = false;
  DateTime? _startedAt;
  int _skyDelayMinutes = 5;
  bool _hasReference = true;

  @override
  void initState() {
    super.initState();
    _error = widget.reason;
    unawaited(
      SystemChrome.setEnabledSystemUIMode(SystemUiMode.immersiveSticky),
    );
    unawaited(_sync());
    _ticker = Timer.periodic(const Duration(seconds: 1), (_) {
      if (mounted) setState(() {});
    });
  }

  @override
  void dispose() {
    _ticker?.cancel();
    unawaited(
      SystemChrome.setEnabledSystemUIMode(
        SystemUiMode.edgeToEdge,
        overlays: SystemUiOverlay.values,
      ),
    );
    super.dispose();
  }

  Future<void> _sync() async {
    try {
      final NativeRingingStatus status = await ref
          .read(nativeAlarmRepositoryProvider)
          .ringingStatus();
      if (!mounted) return;
      if (status.alarmId == null) {
        // Plus aucune sonnerie : sans cette sortie, le retour bloqué enfermerait l'utilisateur.
        ref.read(ringingAlarmIdProvider.notifier).state = null;
        context.go('/home');
        return;
      }
      setState(() {
        if (status.startedAtEpochMs > 0) {
          _startedAt = DateTime.fromMillisecondsSinceEpoch(
            status.startedAtEpochMs,
          );
        }
        _skyDelayMinutes = status.skyFallbackDelayMinutes;
        _hasReference = status.hasReference;
      });
    } catch (_) {
      // Canal indisponible : la page reste utilisable avec ses valeurs par défaut.
    }
  }

  bool get _skyReady {
    final DateTime? start = _startedAt;
    if (start == null) return false;
    return !DateTime.now().isBefore(
      AlarmSchedule.skyFallbackAvailableAt(start, _skyDelayMinutes),
    );
  }

  Future<void> _open(NativeMissionMode mode) async {
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      await ref
          .read(nativeAlarmRepositoryProvider)
          .startMission(widget.alarmId, mode);
    } on PlatformException catch (error) {
      if (mounted) {
        setState(() => _error = error.message ?? 'Caméra indisponible.');
      }
    } catch (error) {
      if (mounted) setState(() => _error = 'Caméra indisponible : $error');
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final Alarm? alarm = ref
        .watch(alarmsProvider)
        .valueOrNull
        ?.where((Alarm item) => item.id == widget.alarmId)
        .firstOrNull;

    ref.listen<String?>(ringingAlarmIdProvider, (
      String? previous,
      String? next,
    ) {
      if (next == null && previous == widget.alarmId && mounted) {
        context.go('/home');
      }
    });

    return PopScope(
      canPop: false,
      child: Scaffold(
        backgroundColor: AppColors.coral,
        body: SafeArea(
          child: Padding(
            padding: const EdgeInsets.fromLTRB(24, 24, 24, 24),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: <Widget>[
                Text(
                  alarm == null
                      ? '--:--'
                      : '${alarm.hour.toString().padLeft(2, '0')}:${alarm.minute.toString().padLeft(2, '0')}',
                  style: Theme.of(
                    context,
                  ).textTheme.displayLarge?.copyWith(color: AppColors.night),
                ),
                if (alarm != null && alarm.reason.trim().isNotEmpty)
                  Text(
                    alarm.reason,
                    maxLines: 2,
                    overflow: TextOverflow.ellipsis,
                    style: Theme.of(
                      context,
                    ).textTheme.titleMedium?.copyWith(color: AppColors.night),
                  ),
                const Spacer(),
                if (_error != null)
                  Semantics(
                    liveRegion: true,
                    child: Text(
                      _error!,
                      textAlign: TextAlign.center,
                      style: Theme.of(
                        context,
                      ).textTheme.bodyLarge?.copyWith(color: AppColors.night),
                    ),
                  ),
                const Spacer(),
                if (_hasReference)
                  FilledButton.icon(
                    onPressed: _busy
                        ? null
                        : () => _open(NativeMissionMode.precisePlace),
                    style: FilledButton.styleFrom(
                      backgroundColor: AppColors.night,
                      foregroundColor: AppColors.chalk,
                    ),
                    icon: const Icon(Icons.photo_camera_rounded),
                    label: const Text('Ouvrir la caméra'),
                  ),
                if (_skyReady) ...<Widget>[
                  const SizedBox(height: 8),
                  OutlinedButton.icon(
                    onPressed: _busy
                        ? null
                        : () => _open(NativeMissionMode.skyFallback),
                    style: OutlinedButton.styleFrom(
                      foregroundColor: AppColors.night,
                      side: const BorderSide(color: AppColors.night),
                    ),
                    icon: const Icon(Icons.cloud_outlined),
                    label: const Text('Preuve du ciel'),
                  ),
                ],
                const SizedBox(height: 8),
                TextButton(
                  onPressed: () =>
                      context.push('/alarm/${widget.alarmId}/emergency'),
                  style: TextButton.styleFrom(
                    foregroundColor: AppColors.night,
                    minimumSize: const Size.fromHeight(48),
                  ),
                  child: const Text('Urgence réelle'),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}
