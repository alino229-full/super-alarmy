import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:intl/intl.dart';

import '../../app/providers.dart';
import '../../core/theme/app_theme.dart';
import '../../core/widgets/alarm_cycle_indicator.dart';
import '../../core/widgets/mission_icon_chain.dart';
import '../../data/app_database.dart';
import '../../domain/alarm_models.dart';
import '../history/history_page.dart';
import '../settings/settings_page.dart';

class HomeShell extends StatefulWidget {
  const HomeShell({super.key});

  @override
  State<HomeShell> createState() => _HomeShellState();
}

class _HomeShellState extends State<HomeShell> {
  int _index = 0;
  final List<Widget?> _pages = <Widget?>[const AlarmsHomePage(), null, null];

  Widget _createPage(int index) => switch (index) {
    0 => const AlarmsHomePage(),
    1 => const HistoryPage(),
    _ => const SettingsPage(),
  };

  void _selectPage(int value) {
    if (value == _index) return;
    setState(() {
      _pages[value] ??= _createPage(value);
      _index = value;
    });
  }

  @override
  Widget build(BuildContext context) {
    // Protection a quitté la barre : c'est un centre de vérification que l'on consulte, pas
    // une destination quotidienne. Il s'ouvre désormais depuis les réglages.
    return Scaffold(
      body: IndexedStack(
        index: _index,
        children: _pages
            .map((Widget? page) => page ?? const SizedBox.shrink())
            .toList(growable: false),
      ),
      bottomNavigationBar: NavigationBar(
        selectedIndex: _index,
        onDestinationSelected: _selectPage,
        destinations: const <NavigationDestination>[
          NavigationDestination(
            icon: Icon(Icons.alarm_outlined),
            selectedIcon: Icon(Icons.alarm_rounded),
            label: 'Réveils',
          ),
          NavigationDestination(
            icon: Icon(Icons.insights_outlined),
            selectedIcon: Icon(Icons.insights_rounded),
            label: 'Historique',
          ),
          NavigationDestination(
            icon: Icon(Icons.tune_outlined),
            selectedIcon: Icon(Icons.tune_rounded),
            label: 'Réglages',
          ),
        ],
      ),
    );
  }
}

class AlarmsHomePage extends ConsumerWidget {
  const AlarmsHomePage({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final AsyncValue<List<Alarm>> alarms = ref.watch(alarmsProvider);
    return SafeArea(
      child: CustomScrollView(
        slivers: <Widget>[
          SliverPadding(
            padding: const EdgeInsets.fromLTRB(22, 22, 22, 12),
            sliver: SliverToBoxAdapter(
              child: Row(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: <Widget>[
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: <Widget>[
                        const _TodayLabel(),
                        const SizedBox(height: 7),
                        Text(
                          'Votre prochain\nengagement',
                          style: Theme.of(context).textTheme.headlineLarge,
                        ),
                      ],
                    ),
                  ),
                  Semantics(
                    button: true,
                    label: 'Créer un réveil',
                    child: IconButton.filled(
                      onPressed: () => context.push('/alarm/new'),
                      icon: const Icon(Icons.add_rounded),
                      tooltip: 'Créer un réveil',
                      style: IconButton.styleFrom(
                        minimumSize: const Size.square(52),
                      ),
                    ),
                  ),
                ],
              ),
            ),
          ),
          alarms.when(
            data: (List<Alarm> data) {
              if (data.isEmpty) {
                return SliverFillRemaining(
                  hasScrollBody: false,
                  child: _EmptyAlarm(
                    onCreate: () => context.push('/alarm/new'),
                  ),
                );
              }
              return SliverPadding(
                padding: const EdgeInsets.fromLTRB(22, 18, 22, 28),
                sliver: SliverList.separated(
                  itemCount: data.length,
                  separatorBuilder: (context, index) =>
                      const SizedBox(height: 14),
                  itemBuilder: (BuildContext context, int index) =>
                      _AlarmCard(alarm: data[index], featured: index == 0),
                ),
              );
            },
            // L'en-tête et la navigation sont déjà utilisables : la première lecture SQLite
            // complète simplement la liste sans imposer un écran d'attente supplémentaire.
            loading: () => const SliverToBoxAdapter(child: SizedBox.shrink()),
            error: (Object error, StackTrace stackTrace) => SliverFillRemaining(
              child: Center(
                child: Text('Impossible de lire les réveils locaux.\n$error'),
              ),
            ),
          ),
        ],
      ),
    );
  }
}

/// Date du jour, renouvelée au passage de minuit.
///
/// Le libellé était calculé une fois pour toutes à la construction : une application laissée
/// ouverte pendant la nuit affichait encore la veille au réveil, juste au-dessus de l'heure de
/// la sonnerie. Le minuteur ne vise que le prochain minuit, pas une seconde de plus.
class _TodayLabel extends StatefulWidget {
  const _TodayLabel();

  @override
  State<_TodayLabel> createState() => _TodayLabelState();
}

class _TodayLabelState extends State<_TodayLabel> {
  Timer? _midnight;

  @override
  void initState() {
    super.initState();
    _scheduleMidnight();
  }

  @override
  void dispose() {
    _midnight?.cancel();
    super.dispose();
  }

  void _scheduleMidnight() {
    final DateTime now = DateTime.now();
    final DateTime tomorrow = DateTime(now.year, now.month, now.day + 1);
    _midnight?.cancel();
    _midnight = Timer(
      tomorrow.difference(now) + const Duration(seconds: 1),
      () {
        if (!mounted) return;
        setState(_scheduleMidnight);
      },
    );
  }

  @override
  Widget build(BuildContext context) => Text(
    DateFormat('EEEE d MMMM', 'fr_FR').format(DateTime.now()).toUpperCase(),
    style: Theme.of(context).textTheme.labelMedium?.copyWith(
      color: AppColors.steel,
      letterSpacing: 0.8,
    ),
  );
}

class _AlarmCard extends ConsumerStatefulWidget {
  const _AlarmCard({required this.alarm, required this.featured});

  final Alarm alarm;
  final bool featured;

  @override
  ConsumerState<_AlarmCard> createState() => _AlarmCardState();
}

class _AlarmCardState extends ConsumerState<_AlarmCard> {
  Timer? _stateTimer;
  DateTime? _scheduledRefreshAt;

  Alarm get alarm => widget.alarm;
  bool get featured => widget.featured;

  @override
  void dispose() {
    _stateTimer?.cancel();
    super.dispose();
  }

  /// Programme uniquement les deux transitions temporelles visibles : scellement et sonnerie.
  void _scheduleStateRefresh(DateTime now, DateTime lock, DateTime trigger) {
    final List<DateTime> transitions = <DateTime>[
      if (lock.isAfter(now)) lock,
      if (trigger.isAfter(now)) trigger,
    ]..sort();
    final DateTime? next = transitions.firstOrNull;
    if (next == _scheduledRefreshAt) return;
    _stateTimer?.cancel();
    _scheduledRefreshAt = next;
    if (next == null) return;
    _stateTimer = Timer(
      next.difference(now) + const Duration(milliseconds: 150),
      () {
        if (!mounted) return;
        _scheduledRefreshAt = null;
        setState(() {});
      },
    );
  }

  Future<void> _confirmDelete(BuildContext context, WidgetRef ref) async {
    final bool confirmed =
        await showDialog<bool>(
          context: context,
          builder: (BuildContext dialogContext) => AlertDialog(
            title: const Text('Supprimer ce réveil ?'),
            content: const Text(
              'Il ne sonnera plus et son empreinte locale sera effacée. L’historique déjà enregistré est conservé.',
            ),
            actions: <Widget>[
              TextButton(
                onPressed: () => Navigator.of(dialogContext).pop(false),
                child: const Text('Annuler'),
              ),
              FilledButton(
                onPressed: () => Navigator.of(dialogContext).pop(true),
                style: FilledButton.styleFrom(backgroundColor: AppColors.coral),
                child: const Text('Supprimer'),
              ),
            ],
          ),
        ) ??
        false;
    if (!confirmed) return;
    try {
      await ref.read(alarmRepositoryProvider).delete(alarm);
    } catch (error) {
      if (context.mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(content: Text('Suppression impossible : $error')),
        );
      }
    }
  }

  Future<void> _toggleEnabled(BuildContext context, WidgetRef ref) async {
    try {
      await ref.read(alarmRepositoryProvider).setEnabled(alarm, !alarm.enabled);
    } catch (error) {
      if (context.mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(content: Text('Modification impossible : $error')),
        );
      }
    }
  }

  Future<void> _openEditor(BuildContext context, {required bool locked}) async {
    if (locked) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(
          content: Text(
            'Modification bloquée : le réveil sonnera dans moins de 2 heures.',
          ),
        ),
      );
      return;
    }
    // Le brouillon est chargé avant la navigation : la première image de l'assistant contient
    // déjà l'heure, les jours, les missions et le son du réveil, sans afficher brièvement les
    // valeurs d'un nouveau réveil. L'identifiant dans l'URL permet aussi une restauration si
    // Android recrée la page et perd l'objet `extra` de GoRouter.
    ref.read(alarmDraftProvider.notifier).replace(alarmDraftFromAlarm(alarm));
    await context.push(
      '/alarm/new?edit=${Uri.encodeQueryComponent(alarm.id)}',
      extra: alarm,
    );
  }

  @override
  Widget build(BuildContext context) {
    final DateTime now = DateTime.now();
    final Set<int> weekdays = AlarmSchedule.csvTo(alarm.weekdaysCsv);
    const Set<String> terminalStates = <String>{
      'completed',
      'overridden',
      'failed',
    };
    final bool recurring = weekdays.isNotEmpty;
    // Sur un réveil récurrent, le résultat terminal appartient à l'occurrence précédente.
    final bool resolved = terminalStates.contains(alarm.state) && !recurring;

    DateTime trigger = DateTime.fromMillisecondsSinceEpoch(alarm.triggerAtMs);
    DateTime lock = DateTime.fromMillisecondsSinceEpoch(alarm.lockAtMs);
    // Un réveil récurrent est réarmé par Android : si l'annonce n'a pas pu remonter (application
    // fermée au déclenchement), l'affichage recalcule l'occurrence plutôt que de montrer une
    // heure déjà passée.
    if (weekdays.isNotEmpty && trigger.isBefore(now)) {
      trigger = AlarmSchedule.nextOccurrence(
        now: now,
        hour: alarm.hour,
        minute: alarm.minute,
        weekdays: weekdays,
      );
    }
    // Les anciens réveils pouvaient contenir un verrouillage immédiat ou fixe. La nouvelle règle
    // unique les réaligne également afin de rendre leur correction possible jusqu'à H - 2 h.
    lock = AlarmSchedule.lockAt(
      now: now,
      triggerAt: trigger,
      kind: StrictLockKind.oneHourBefore,
    );
    _scheduleStateRefresh(now, lock, trigger);

    // Un ponctuel dont l'heure est passée depuis plus de deux heures sans dénouement ne scelle
    // plus rien : la sonnerie a eu lieu, ou n'aura jamais lieu. Même règle que dans
    // `AlarmRepository`, sans quoi la carte resterait verrouillée alors que le dépôt accepte.
    final bool expired =
        !recurring &&
        now.isAfter(trigger.add(AlarmSchedule.modificationLockBefore));
    // Un réveil résolu n'est plus scellé : il doit redevenir supprimable.
    final bool locked =
        alarm.enabled && !resolved && !expired && !now.isBefore(lock);
    final String repetition = AlarmSchedule.weekdaysLabel(weekdays);
    final AlarmCycleState cycleState = AlarmCycleState.resolve(
      enabled: alarm.enabled,
      recurring: recurring,
      storedState: alarm.state,
      now: now,
      lockAt: lock,
    );

    return Semantics(
      container: true,
      label:
          'Réveil à ${DateFormat('HH:mm').format(trigger)}. ${alarm.reason}. ${resolved
              ? 'Résolu'
              : locked
              ? 'Verrouillé'
              : alarm.enabled
              ? 'Modifiable'
              : 'Suspendu'}',
      child: Opacity(
        opacity: alarm.enabled ? 1 : 0.55,
        child: Material(
          color: Colors.transparent,
          child: InkWell(
            borderRadius: BorderRadius.circular(24),
            onTap: () => unawaited(_openEditor(context, locked: locked)),
            child: Ink(
              padding: const EdgeInsets.fromLTRB(20, 18, 20, 20),
              decoration: BoxDecoration(
                color: featured ? AppColors.surfaceRaised : AppColors.surface,
                borderRadius: BorderRadius.circular(24),
                border: Border.all(
                  color: featured
                      ? AppColors.cobalt.withValues(alpha: 0.5)
                      : AppColors.divider,
                ),
                boxShadow: featured
                    ? <BoxShadow>[
                        BoxShadow(
                          color: AppColors.cobalt.withValues(alpha: 0.12),
                          blurRadius: 28,
                          offset: const Offset(0, 12),
                        ),
                      ]
                    : null,
              ),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: <Widget>[
                  Row(
                    crossAxisAlignment: CrossAxisAlignment.end,
                    children: <Widget>[
                      Text(
                        DateFormat('HH:mm').format(trigger),
                        style: Theme.of(context).textTheme.displayMedium
                            ?.copyWith(
                              fontFeatures: const <FontFeature>[
                                FontFeature.tabularFigures(),
                              ],
                            ),
                      ),
                      const SizedBox(width: 12),
                      Expanded(
                        child: Padding(
                          padding: const EdgeInsets.only(bottom: 5),
                          child: Text(
                            repetition,
                            textAlign: TextAlign.right,
                            style: Theme.of(context).textTheme.labelMedium
                                ?.copyWith(color: AppColors.steel),
                          ),
                        ),
                      ),
                    ],
                  ),
                  const SizedBox(height: 10),
                  Row(
                    children: <Widget>[
                      Expanded(
                        child: Text(
                          alarm.reason,
                          style: Theme.of(context).textTheme.titleMedium,
                        ),
                      ),
                      const SizedBox(width: 12),
                      AlarmCycleIndicator(state: cycleState),
                    ],
                  ),
                  const SizedBox(height: 6),
                  MissionIconChain(
                    missions: WakeMissionPlan.decode(alarm.missionPlanJson),
                  ),
                  const SizedBox(height: 14),
                  Row(
                    children: <Widget>[
                      const Icon(
                        Icons.cloud_off_outlined,
                        size: 17,
                        color: AppColors.steel,
                      ),
                      const SizedBox(width: 7),
                      Expanded(
                        child: Text(
                          // Le délai affiché reprend celui réellement enregistré pour ce réveil.
                          'Secours ciel après ${alarm.skyFallbackDelayMinutes} min',
                          style: Theme.of(context).textTheme.bodySmall,
                        ),
                      ),
                      PopupMenuButton<String>(
                        tooltip: 'Actions du réveil',
                        icon: const Icon(Icons.more_horiz_rounded),
                        onSelected: (String value) async {
                          switch (value) {
                            case 'delete':
                              await _confirmDelete(context, ref);
                            case 'toggle':
                              await _toggleEnabled(context, ref);
                          }
                        },
                        itemBuilder: (BuildContext context) =>
                            <PopupMenuEntry<String>>[
                              PopupMenuItem<String>(
                                value: 'toggle',
                                // Un réveil scellé ne peut plus être suspendu : c'est tout l'objet du sceau.
                                enabled: !locked,
                                child: Text(
                                  alarm.enabled ? 'Suspendre' : 'Réactiver',
                                ),
                              ),
                              PopupMenuItem<String>(
                                value: 'delete',
                                enabled: !locked,
                                child: const Text('Supprimer'),
                              ),
                              if (locked)
                                const PopupMenuItem<String>(
                                  enabled: false,
                                  child: Text(
                                    'Modifications bloquées 2 h avant',
                                  ),
                                ),
                            ],
                      ),
                    ],
                  ),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}

class _EmptyAlarm extends StatelessWidget {
  const _EmptyAlarm({required this.onCreate});

  final VoidCallback onCreate;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.fromLTRB(22, 40, 22, 28),
      child: Column(
        mainAxisAlignment: MainAxisAlignment.center,
        children: <Widget>[
          Container(
            width: 88,
            height: 88,
            decoration: BoxDecoration(
              color: AppColors.surface,
              borderRadius: BorderRadius.circular(30),
              border: Border.all(color: AppColors.divider),
            ),
            child: const Icon(
              Icons.wb_twilight_outlined,
              size: 42,
              color: AppColors.amber,
            ),
          ),
          const SizedBox(height: 26),
          Text(
            'Rien n’est encore promis.',
            style: Theme.of(context).textTheme.headlineMedium,
            textAlign: TextAlign.center,
          ),
          const SizedBox(height: 12),
          Text(
            'Créez un réveil avec une raison et une chaîne de missions qui réveille vraiment le cerveau et le corps.',
            textAlign: TextAlign.center,
            style: Theme.of(
              context,
            ).textTheme.bodyLarge?.copyWith(color: AppColors.steel),
          ),
          const SizedBox(height: 28),
          FilledButton.icon(
            onPressed: onCreate,
            icon: const Icon(Icons.add_rounded),
            label: const Text('Créer un réveil'),
          ),
        ],
      ),
    );
  }
}
