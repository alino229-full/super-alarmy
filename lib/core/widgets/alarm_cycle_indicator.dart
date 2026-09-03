import 'package:flutter/material.dart';

import '../theme/app_theme.dart';

/// État visuel du prochain cycle d'un réveil.
enum AlarmCycleState {
  suspended,
  scheduled,
  locked,
  ringing,
  mission,
  snoozed,
  completed,
  issue;

  static const Set<String> _terminalStates = <String>{
    'completed',
    'overridden',
    'failed',
  };

  /// Un résultat terminal appartient à l'occurrence passée lorsqu'un réveil est récurrent.
  static AlarmCycleState resolve({
    required bool enabled,
    required bool recurring,
    required String storedState,
    required DateTime now,
    required DateTime lockAt,
  }) {
    if (!enabled) return AlarmCycleState.suspended;
    if (storedState == 'ringing') return AlarmCycleState.ringing;
    // Le report n'est ni une sonnerie ni un scellement : l'alarme s'est tue, elle va revenir,
    // et rien n'est accompli. Sans état propre, la carte annonçait « scellé ».
    if (storedState == 'snoozed') return AlarmCycleState.snoozed;
    if (storedState == 'mission') return AlarmCycleState.mission;
    if (_terminalStates.contains(storedState) && !recurring) {
      return storedState == 'completed'
          ? AlarmCycleState.completed
          : AlarmCycleState.issue;
    }
    if (!now.isBefore(lockAt)) {
      return AlarmCycleState.locked;
    }
    return AlarmCycleState.scheduled;
  }

  String get accessibilityLabel => switch (this) {
    AlarmCycleState.suspended => 'Réveil suspendu',
    AlarmCycleState.scheduled => 'Prochain réveil programmé',
    AlarmCycleState.locked => 'Prochain réveil scellé',
    AlarmCycleState.ringing => 'Réveil en train de sonner',
    AlarmCycleState.mission => 'Mission de réveil en cours',
    AlarmCycleState.snoozed => 'Réveil reporté, la sonnerie va revenir',
    AlarmCycleState.completed => 'Réveil ponctuel accompli',
    AlarmCycleState.issue => 'Réveil ponctuel non résolu',
  };
}

/// Indicateur sans texte : sa couleur et son pictogramme suivent le prochain cycle.
class AlarmCycleIndicator extends StatelessWidget {
  const AlarmCycleIndicator({required this.state, super.key});

  final AlarmCycleState state;

  @override
  Widget build(BuildContext context) {
    final Color color = switch (state) {
      AlarmCycleState.suspended => AppColors.steel,
      AlarmCycleState.scheduled => AppColors.cobalt,
      AlarmCycleState.locked => AppColors.amber,
      AlarmCycleState.ringing => AppColors.coral,
      AlarmCycleState.mission => AppColors.cobalt,
      AlarmCycleState.snoozed => AppColors.amber,
      AlarmCycleState.completed => const Color(0xFF55D79D),
      AlarmCycleState.issue => AppColors.coral,
    };
    final IconData icon = switch (state) {
      AlarmCycleState.suspended => Icons.alarm_off_rounded,
      AlarmCycleState.scheduled => Icons.schedule_rounded,
      AlarmCycleState.locked => Icons.lock_outline_rounded,
      AlarmCycleState.ringing => Icons.notifications_active_rounded,
      AlarmCycleState.mission => Icons.center_focus_strong_rounded,
      AlarmCycleState.snoozed => Icons.snooze_rounded,
      AlarmCycleState.completed => Icons.verified_rounded,
      AlarmCycleState.issue => Icons.warning_amber_rounded,
    };

    return Tooltip(
      message: state.accessibilityLabel,
      child: Semantics(
        label: state.accessibilityLabel,
        child: ExcludeSemantics(
          child: AnimatedContainer(
            key: ValueKey<AlarmCycleState>(state),
            duration: const Duration(milliseconds: 260),
            curve: Curves.easeOutCubic,
            width: 42,
            height: 42,
            decoration: BoxDecoration(
              color: color.withValues(alpha: 0.13),
              shape: BoxShape.circle,
              border: Border.all(color: color.withValues(alpha: 0.5)),
            ),
            child: AnimatedSwitcher(
              duration: const Duration(milliseconds: 220),
              child: Icon(
                icon,
                key: ValueKey<IconData>(icon),
                size: 21,
                color: color,
              ),
            ),
          ),
        ),
      ),
    );
  }
}
