import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../app/providers.dart';
import '../theme/app_theme.dart';

enum SealState { open, scheduled, locked, mission, completed }

class SealBand extends ConsumerStatefulWidget {
  const SealBand({
    required this.state,
    required this.label,
    this.progress = 0,
    super.key,
  });

  final SealState state;
  final String label;
  final double progress;

  @override
  ConsumerState<SealBand> createState() => _SealBandState();
}

class _SealBandState extends ConsumerState<SealBand>
    with SingleTickerProviderStateMixin {
  late final AnimationController _controller;

  @override
  void initState() {
    super.initState();
    _controller = AnimationController(
      vsync: this,
      duration: const Duration(milliseconds: 760),
    );
    // Aucune vibration à la construction : chaque réveil verrouillé de la liste en déclenchait
    // une à l'ouverture de l'accueil, réglage utilisateur ignoré.
    _controller.value = widget.state == SealState.locked ? 0 : 1;
    if (widget.state == SealState.locked) _controller.forward();
  }

  @override
  void didUpdateWidget(covariant SealBand oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.state != widget.state && widget.state == SealState.locked) {
      unawaited(playHaptic(ref));
      _controller.forward(from: 0);
    }
  }

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final bool reduceMotion = MediaQuery.disableAnimationsOf(context);
    final Color color = switch (widget.state) {
      SealState.open => AppColors.steel,
      SealState.scheduled => AppColors.cobalt,
      SealState.locked => AppColors.amber,
      SealState.mission => AppColors.cobalt,
      SealState.completed => const Color(0xFF55D79D),
    };
    final IconData icon = switch (widget.state) {
      SealState.open => Icons.verified_outlined,
      SealState.scheduled => Icons.schedule_rounded,
      SealState.locked => Icons.lock_outline_rounded,
      SealState.mission => Icons.center_focus_strong_rounded,
      SealState.completed => Icons.verified_rounded,
    };

    return Semantics(
      label: 'Sceau du réveil : ${widget.label}',
      child: AnimatedBuilder(
        animation: _controller,
        builder: (BuildContext context, Widget? child) {
          final double t = reduceMotion
              ? 1
              : Curves.easeOutCubic.transform(_controller.value);
          return Transform.translate(
            offset: Offset((1 - t) * 48, 0),
            child: Opacity(opacity: t, child: child),
          );
        },
        child: ClipRRect(
          borderRadius: BorderRadius.circular(10),
          child: Stack(
            children: <Widget>[
              Container(
                width: double.infinity,
                padding: const EdgeInsets.symmetric(
                  horizontal: 15,
                  vertical: 12,
                ),
                decoration: BoxDecoration(
                  color: color.withValues(alpha: 0.14),
                  border: Border.all(color: color.withValues(alpha: 0.6)),
                ),
                child: Row(
                  children: <Widget>[
                    Icon(icon, size: 20, color: color),
                    const SizedBox(width: 10),
                    Expanded(
                      child: Text(
                        widget.label.toUpperCase(),
                        style: Theme.of(context).textTheme.labelMedium
                            ?.copyWith(color: color, letterSpacing: 0.8),
                      ),
                    ),
                  ],
                ),
              ),
              if (widget.state == SealState.mission)
                Positioned.fill(
                  child: Align(
                    alignment: Alignment.bottomLeft,
                    child: FractionallySizedBox(
                      widthFactor: widget.progress.clamp(0, 1),
                      child: Container(height: 3, color: color),
                    ),
                  ),
                ),
            ],
          ),
        ),
      ),
    );
  }
}
