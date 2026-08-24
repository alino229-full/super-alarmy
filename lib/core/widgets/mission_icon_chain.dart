import 'package:flutter/material.dart';

import '../../domain/alarm_models.dart';
import '../theme/app_theme.dart';

/// Représentation compacte et accessible de la chaîne qui éteindra le réveil.
///
/// Les libellés restent disponibles pour TalkBack et dans une infobulle, mais ne prennent plus
/// de place dans la carte du réveil.
class MissionIconChain extends StatelessWidget {
  const MissionIconChain({required this.missions, super.key});

  final List<WakeMission> missions;

  @override
  Widget build(BuildContext context) {
    return Semantics(
      container: true,
      label: 'Chaîne de ${missions.length} missions',
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: <Widget>[
          for (int index = 0; index < missions.length; index++) ...<Widget>[
            if (index > 0)
              const ExcludeSemantics(
                child: Padding(
                  padding: EdgeInsets.symmetric(horizontal: 3),
                  child: Icon(
                    Icons.chevron_right_rounded,
                    size: 16,
                    color: AppColors.steel,
                  ),
                ),
              ),
            _MissionIcon(
              mission: missions[index],
              index: index,
              count: missions.length,
            ),
          ],
        ],
      ),
    );
  }
}

class _MissionIcon extends StatelessWidget {
  const _MissionIcon({
    required this.mission,
    required this.index,
    required this.count,
  });

  final WakeMission mission;
  final int index;
  final int count;

  @override
  Widget build(BuildContext context) {
    final Color color = _missionColor(mission.kind);
    final String label = 'Mission ${index + 1} sur $count : ${mission.title}';
    return Tooltip(
      message: mission.title,
      child: Semantics(
        key: ValueKey<String>('mission-icon-${mission.kind.name}'),
        label: label,
        child: ExcludeSemantics(
          child: Container(
            width: 34,
            height: 34,
            decoration: BoxDecoration(
              color: color.withValues(alpha: 0.12),
              borderRadius: BorderRadius.circular(11),
              border: Border.all(color: color.withValues(alpha: 0.34)),
            ),
            child: Icon(_missionIcon(mission.kind), size: 19, color: color),
          ),
        ),
      ),
    );
  }
}

IconData _missionIcon(WakeMissionKind kind) => switch (kind) {
  WakeMissionKind.placePhoto => Icons.center_focus_strong_rounded,
  WakeMissionKind.math => Icons.calculate_rounded,
  WakeMissionKind.steps => Icons.directions_walk_rounded,
  WakeMissionKind.squats => Icons.fitness_center_rounded,
  WakeMissionKind.shake => Icons.vibration_rounded,
};

Color _missionColor(WakeMissionKind kind) => switch (kind) {
  WakeMissionKind.placePhoto => AppColors.cobalt,
  WakeMissionKind.math => const Color(0xFF5DD6E8),
  WakeMissionKind.steps => const Color(0xFF55D79D),
  WakeMissionKind.squats => AppColors.amber,
  WakeMissionKind.shake => const Color(0xFFB58CFF),
};
