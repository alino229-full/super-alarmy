import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:intl/intl.dart';

import '../../app/providers.dart';
import '../../core/theme/app_theme.dart';
import '../../data/app_database.dart';

class HistoryPage extends ConsumerWidget {
  const HistoryPage({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final AsyncValue<List<AlarmRun>> runs = ref.watch(historyProvider);
    return SafeArea(
      child: Padding(
        padding: const EdgeInsets.fromLTRB(22, 24, 22, 0),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: <Widget>[
            Text(
              'HISTORIQUE LOCAL',
              style: Theme.of(context).textTheme.labelMedium?.copyWith(
                color: AppColors.steel,
                letterSpacing: 0.9,
              ),
            ),
            const SizedBox(height: 8),
            Text(
              'Ce que vous avez\ntenu.',
              style: Theme.of(context).textTheme.headlineLarge,
            ),
            const SizedBox(height: 24),
            _SummaryStrip(runs: runs.valueOrNull ?? const <AlarmRun>[]),
            const SizedBox(height: 18),
            Expanded(
              child: runs.when(
                data: (List<AlarmRun> data) => data.isEmpty
                    ? const _EmptyHistory()
                    : ListView.separated(
                        padding: const EdgeInsets.only(bottom: 24),
                        itemCount: data.length,
                        separatorBuilder: (context, index) =>
                            const Divider(height: 1),
                        itemBuilder: (context, index) =>
                            _RunTile(run: data[index]),
                      ),
                loading: () =>
                    const Center(child: CircularProgressIndicator.adaptive()),
                error: (error, stack) =>
                    const Center(child: Text('Historique indisponible.')),
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _SummaryStrip extends StatelessWidget {
  const _SummaryStrip({required this.runs});
  final List<AlarmRun> runs;

  @override
  Widget build(BuildContext context) {
    final int completed = runs
        .where((AlarmRun run) => run.result == 'completed')
        .length;
    return Container(
      padding: const EdgeInsets.all(18),
      decoration: BoxDecoration(
        color: AppColors.surface,
        borderRadius: BorderRadius.circular(20),
      ),
      child: Row(
        children: <Widget>[
          _Metric(value: '$completed', label: 'accomplis'),
          const SizedBox(width: 16),
          Container(width: 1, height: 42, color: AppColors.divider),
          const SizedBox(width: 16),
          _Metric(value: '${runs.length}', label: 'réveils joués'),
          const Spacer(),
          const Icon(Icons.trending_up_rounded, color: AppColors.cobalt),
        ],
      ),
    );
  }
}

class _Metric extends StatelessWidget {
  const _Metric({required this.value, required this.label});
  final String value;
  final String label;
  @override
  Widget build(BuildContext context) => Column(
    crossAxisAlignment: CrossAxisAlignment.start,
    children: <Widget>[
      Text(value, style: Theme.of(context).textTheme.headlineMedium),
      Text(label, style: Theme.of(context).textTheme.bodySmall),
    ],
  );
}

class _RunTile extends StatelessWidget {
  const _RunTile({required this.run});
  final AlarmRun run;
  @override
  Widget build(BuildContext context) {
    final bool success = run.result == 'completed';
    return ListTile(
      contentPadding: const EdgeInsets.symmetric(vertical: 8),
      leading: Container(
        width: 46,
        height: 46,
        decoration: BoxDecoration(
          color: (success ? const Color(0xFF55D79D) : AppColors.amber)
              .withValues(alpha: 0.14),
          borderRadius: BorderRadius.circular(15),
        ),
        child: Icon(
          success ? Icons.verified_outlined : Icons.warning_amber_rounded,
          color: success ? const Color(0xFF55D79D) : AppColors.amber,
        ),
      ),
      title: Text(success ? 'Engagement accompli' : 'Réveil abandonné'),
      subtitle: Text(
        '${DateFormat('EEE d MMM · HH:mm', 'fr_FR').format(DateTime.fromMillisecondsSinceEpoch(run.startedAtMs))}'
        '${run.durationSeconds > 0 ? ' · ${_formatDuration(run.durationSeconds)}' : ''}',
      ),
      trailing: Text(
        '${run.attempts} essai${run.attempts > 1 ? 's' : ''}',
        style: Theme.of(context).textTheme.bodySmall,
      ),
    );
  }
}

String _formatDuration(int seconds) {
  final int minutes = seconds ~/ 60;
  final int rest = seconds % 60;
  if (minutes <= 0) return '$rest s';
  return '$minutes min ${rest.toString().padLeft(2, '0')} s';
}

class _EmptyHistory extends StatelessWidget {
  const _EmptyHistory();
  @override
  Widget build(BuildContext context) => Center(
    child: Column(
      mainAxisSize: MainAxisSize.min,
      children: <Widget>[
        const Icon(Icons.history_rounded, size: 48, color: AppColors.steel),
        const SizedBox(height: 16),
        Text(
          'Votre première preuve apparaîtra ici.',
          style: Theme.of(context).textTheme.titleMedium,
          textAlign: TextAlign.center,
        ),
      ],
    ),
  );
}
