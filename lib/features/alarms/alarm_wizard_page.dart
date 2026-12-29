import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:intl/intl.dart';

import '../../app/providers.dart';
import '../../core/theme/app_theme.dart';
import '../../core/widgets/seal_band.dart';
import '../../data/app_database.dart';
import '../../domain/alarm_models.dart';
import '../../native/alarm_api.g.dart';
import '../../native/alarm_native_repository.dart';
import 'alarm_sound_step.dart';

class AlarmWizardPage extends ConsumerStatefulWidget {
  const AlarmWizardPage({
    super.key,
    this.initialStep = 0,
    this.editingAlarm,
    this.editingAlarmId,
  });

  /// Permet de restaurer un assistant interrompu ou d'ouvrir un jalon précis en QA.
  final int initialStep;
  final Alarm? editingAlarm;

  /// Repli persistant quand Android recrée la route et que `GoRouter.extra` est perdu.
  final String? editingAlarmId;

  @override
  ConsumerState<AlarmWizardPage> createState() => _AlarmWizardPageState();
}

class _AlarmWizardPageState extends ConsumerState<AlarmWizardPage>
    with WidgetsBindingObserver {
  late final PageController _pageController;
  late final TextEditingController _reasonController;
  late final TextEditingController _labelController;
  late final AlarmNativeRepository _nativeRepository;
  late final String? _editingAlarmId;
  late int _step;
  bool _saving = false;
  bool _loadingExisting = false;
  String? _error;

  static const List<String> _stepTitles = <String>[
    'Quand ?',
    'Pourquoi ?',
    'Missions',
    'Son',
    'Mode strict',
    'Vérifier',
    'Sceller',
  ];

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _nativeRepository = ref.read(nativeAlarmRepositoryProvider);
    _step = widget.initialStep.clamp(0, _stepTitles.length - 1);
    _pageController = PageController(initialPage: _step);
    _editingAlarmId = widget.editingAlarm?.id ?? widget.editingAlarmId;
    // Une création repart d'un brouillon vierge. Sans cela, quitter l'édition d'un autre
    // réveil par le geste Retour système laissait sa copie de travail dans le fournisseur, et
    // le « nouveau réveil » suivant s'ouvrait pré-rempli avec les données d'une alarme sans
    // rapport — raison, repère et missions comprises.
    final bool creating =
        widget.editingAlarm == null && _editingAlarmId == null;
    final AlarmDraft draft = widget.editingAlarm != null
        ? alarmDraftFromAlarm(widget.editingAlarm!)
        : creating && widget.initialStep == 0
        ? AlarmDraftController.initialDraft()
        : ref.read(alarmDraftProvider);
    _reasonController = TextEditingController(text: draft.reason);
    _labelController = TextEditingController(
      text: draft.referenceLabel.isEmpty ? 'Ma tasse' : draft.referenceLabel,
    );
    // La modification d'un provider doit attendre la fin de la construction de l'arbre.
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted) return;
      if (widget.editingAlarm != null || _editingAlarmId == null) {
        ref
            .read(alarmDraftProvider.notifier)
            .replace(draft.copyWith(referenceLabel: _labelController.text));
        unawaited(_prepareEnrollment());
      } else {
        unawaited(_restoreEditingAlarm(_editingAlarmId));
      }
    });
  }

  Future<void> _restoreEditingAlarm(String alarmId) async {
    setState(() => _loadingExisting = true);
    final Alarm? alarm = await ref.read(databaseProvider).findAlarm(alarmId);
    if (!mounted) return;
    if (alarm == null) {
      setState(() {
        _loadingExisting = false;
        _error = 'Ce réveil n’existe plus.';
      });
      return;
    }
    final AlarmDraft draft = alarmDraftFromAlarm(alarm);
    _reasonController.value = TextEditingValue(
      text: draft.reason,
      selection: TextSelection.collapsed(offset: draft.reason.length),
    );
    final String label = draft.referenceLabel.isEmpty
        ? 'Ma tasse'
        : draft.referenceLabel;
    _labelController.value = TextEditingValue(
      text: label,
      selection: TextSelection.collapsed(offset: label.length),
    );
    ref
        .read(alarmDraftProvider.notifier)
        .replace(draft.copyWith(referenceLabel: label));
    await _prepareEnrollment();
    if (mounted) setState(() => _loadingExisting = false);
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    // La caméra d'enrôlement est une activité Android : le compte réel n'est connu qu'au retour.
    if (state == AppLifecycleState.resumed) unawaited(_refreshCaptureCount());
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    // Le geste Retour Android contourne `_back` : la copie de travail doit aussi être purgée ici.
    // Après un enregistrement, Android l'a déjà déplacée vers le réveil et cet appel est neutre.
    unawaited(_discardEnrollment());
    _pageController.dispose();
    _reasonController.dispose();
    _labelController.dispose();
    super.dispose();
  }

  /// Lit le nombre de vues réellement stockées côté Android.
  ///
  /// Le compteur était auparavant incrémenté dès l'ouverture de la caméra : trois annulations
  /// suffisaient à sceller un réveil sans la moindre empreinte, donc impossible à accomplir.
  Future<void> _prepareEnrollment() async {
    try {
      await _nativeRepository.prepareEnrollment(_editingAlarmId);
    } catch (_) {
      // Plateforme non Android ou ancien canal durant un hot reload.
    }
    await _refreshCaptureCount();
  }

  Future<void> _discardEnrollment() async {
    try {
      await _nativeRepository.clearEnrollment();
    } catch (_) {
      // Rien à nettoyer si le canal natif est indisponible.
    }
  }

  Future<void> _refreshCaptureCount() async {
    try {
      final int count = await _nativeRepository.enrollmentCaptureCount();
      if (!mounted) return;
      ref.read(alarmDraftProvider.notifier).setCaptureCount(count);
    } catch (_) {
      // Plateforme non Android ou canal indisponible : le compteur reste à sa valeur connue.
    }
  }

  Future<void> _next() async {
    setState(() => _error = null);
    if (_step == 1 && _reasonController.text.trim().length < 3) {
      setState(() => _error = 'Écrivez une raison précise avant de continuer.');
      return;
    }
    if (_step == 2) {
      final AlarmDraft beforeCheck = ref.read(alarmDraftProvider);
      if (beforeCheck.missions.isEmpty) {
        setState(() => _error = 'Ajoutez au moins une mission de réveil.');
        return;
      }
      if (!beforeCheck.needsPhotoReference) {
        // Une chaîne sans photo ne doit pas être bloquée par l'ancien enrôlement obligatoire.
      } else {
        await _refreshCaptureCount();
      }
      if (!mounted) return;
      final AlarmDraft checked = ref.read(alarmDraftProvider);
      if (checked.needsPhotoReference && !checked.referenceCaptured) {
        setState(() => _error = 'Prenez les trois vues de votre repère.');
        return;
      }
    }
    if (_step >= _stepTitles.length - 1) {
      await _seal();
      return;
    }
    if (!mounted) return;
    if (MediaQuery.disableAnimationsOf(context)) {
      _pageController.jumpToPage(_step + 1);
      return;
    }
    await _pageController.nextPage(
      duration: const Duration(milliseconds: 480),
      curve: const Cubic(0.22, 0.8, 0.2, 1),
    );
  }

  Future<void> _back() async {
    if (_step == 0) {
      if (_editingAlarmId != null) {
        ref.read(alarmDraftProvider.notifier).reset();
      }
      context.pop();
      return;
    }
    if (MediaQuery.disableAnimationsOf(context)) {
      _pageController.jumpToPage(_step - 1);
      return;
    }
    await _pageController.previousPage(
      duration: const Duration(milliseconds: 360),
      curve: const Cubic(0.22, 0.8, 0.2, 1),
    );
  }

  Future<void> _capture({bool preview = false}) async {
    final String label = _labelController.text.trim();
    if (label.length < 2) {
      setState(() => _error = 'Nommez votre repère avant d’ouvrir la caméra.');
      return;
    }
    ref.read(alarmDraftProvider.notifier).setReferenceLabel(label);
    try {
      await ref
          .read(nativeAlarmRepositoryProvider)
          .startMission(
            _enrollmentAlarmId,
            preview
                ? NativeMissionMode.precisePlace
                : NativeMissionMode.enrollment,
          );
      if (mounted) setState(() => _error = null);
    } on PlatformException catch (exception) {
      if (!mounted) return;
      setState(
        () => _error = exception.message ?? 'La caméra n’a pas pu démarrer.',
      );
    } catch (exception) {
      if (mounted) {
        setState(
          () => _error = 'Vérifiez l’accès à la caméra, puis réessayez.',
        );
      }
    }
  }

  Future<void> _resetCaptures() async {
    try {
      await ref.read(nativeAlarmRepositoryProvider).clearEnrollment();
    } catch (_) {
      // Rien à effacer côté natif.
    }
    if (!mounted) return;
    ref.read(alarmDraftProvider.notifier).setCaptureCount(0);
    setState(() => _error = null);
  }

  Future<void> _seal() async {
    setState(() {
      _saving = true;
      _error = null;
    });
    final AlarmDraft draft = ref.read(alarmDraftProvider);
    final DateTime now = DateTime.now();
    final DateTime trigger = AlarmSchedule.nextOccurrence(
      now: now,
      hour: draft.hour,
      minute: draft.minute,
      weekdays: draft.weekdays,
    );
    final DateTime lock = AlarmSchedule.lockAt(
      now: now,
      triggerAt: trigger,
      kind: draft.lockKind,
      fixedHour: draft.fixedLockHour,
      fixedMinute: draft.fixedLockMinute,
    );
    final String id = _editingAlarmId ?? 'alarm-${now.microsecondsSinceEpoch}';

    try {
      await ref
          .read(alarmRepositoryProvider)
          .seal(id: id, draft: draft, trigger: trigger, lock: lock, now: now);
      await playHaptic(ref);
      ref.read(alarmDraftProvider.notifier).reset();
      if (mounted) context.go('/home');
    } on StateError catch (exception) {
      setState(() {
        _saving = false;
        _error = exception.message;
      });
    } on PlatformException catch (exception) {
      setState(() {
        _saving = false;
        _error =
            exception.message ??
            'Android n’a pas pu programmer ce réveil. Vérifiez le centre de protection.';
      });
    } catch (exception) {
      setState(() {
        _saving = false;
        // Rien n'est enregistré tant qu'Android n'a pas accepté la programmation : le réveil ne
        // peut plus rester en base sans alarme réelle derrière lui.
        _error = 'Le réveil n’a pas été scellé : $exception';
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    final AlarmDraft draft = ref.watch(alarmDraftProvider);
    if (_loadingExisting) {
      return const Scaffold(
        body: SafeArea(
          child: Center(child: CircularProgressIndicator.adaptive()),
        ),
      );
    }
    return Scaffold(
      appBar: AppBar(
        leading: IconButton(
          onPressed: _saving ? null : _back,
          icon: const Icon(Icons.arrow_back_rounded),
          tooltip: 'Retour',
        ),
        title: Text(_stepTitles[_step]),
        actions: <Widget>[
          Padding(
            padding: const EdgeInsets.only(right: 20),
            child: Center(
              child: Text(
                '${_step + 1}/${_stepTitles.length}',
                style: Theme.of(
                  context,
                ).textTheme.labelMedium?.copyWith(color: AppColors.steel),
              ),
            ),
          ),
        ],
      ),
      body: SafeArea(
        top: false,
        child: Column(
          children: <Widget>[
            Padding(
              padding: const EdgeInsets.symmetric(horizontal: 22),
              child: ClipRRect(
                borderRadius: BorderRadius.circular(4),
                child: LinearProgressIndicator(
                  value: (_step + 1) / _stepTitles.length,
                  minHeight: 5,
                  backgroundColor: AppColors.divider,
                ),
              ),
            ),
            Expanded(
              child: PageView(
                controller: _pageController,
                physics: const NeverScrollableScrollPhysics(),
                onPageChanged: (int page) => setState(() => _step = page),
                children: <Widget>[
                  _TimeStep(draft: draft),
                  _ReasonStep(controller: _reasonController),
                  _MissionSequenceStep(
                    draft: draft,
                    labelController: _labelController,
                    onCapture: _capture,
                    onPreview: () => _capture(preview: true),
                    onReset: _resetCaptures,
                  ),
                  AlarmSoundStep(plan: draft.sound),
                  _StrictStep(draft: draft),
                  _SummaryStep(draft: draft),
                  _SealStep(draft: draft),
                ],
              ),
            ),
            if (_error != null)
              Semantics(
                liveRegion: true,
                child: Container(
                  width: double.infinity,
                  margin: const EdgeInsets.fromLTRB(22, 8, 22, 0),
                  padding: const EdgeInsets.all(14),
                  decoration: BoxDecoration(
                    color: AppColors.coral.withValues(alpha: 0.12),
                    borderRadius: BorderRadius.circular(14),
                    border: Border.all(
                      color: AppColors.coral.withValues(alpha: 0.55),
                    ),
                  ),
                  child: Text(
                    _error!,
                    style: Theme.of(
                      context,
                    ).textTheme.bodyMedium?.copyWith(color: AppColors.coral),
                  ),
                ),
              ),
            Padding(
              padding: const EdgeInsets.fromLTRB(22, 14, 22, 20),
              child: FilledButton(
                onPressed: _saving ? null : _next,
                style: _step == _stepTitles.length - 1
                    ? FilledButton.styleFrom(
                        backgroundColor: AppColors.amber,
                        foregroundColor: AppColors.night,
                      )
                    : null,
                child: _saving
                    ? const SizedBox.square(
                        dimension: 22,
                        child: CircularProgressIndicator(strokeWidth: 2),
                      )
                    : Text(
                        _step == _stepTitles.length - 1
                            ? _editingAlarmId == null
                                  ? 'Sceller ce réveil'
                                  : 'Enregistrer les modifications'
                            : 'Continuer',
                      ),
              ),
            ),
          ],
        ),
      ),
    );
  }

  static const String _enrollmentAlarmId = 'draft-enrollment';
}

class _StepFrame extends StatelessWidget {
  const _StepFrame({
    required this.eyebrow,
    required this.title,
    required this.body,
    required this.child,
  });
  final String eyebrow;
  final String title;
  final String body;
  final Widget child;
  @override
  Widget build(BuildContext context) => SingleChildScrollView(
    padding: const EdgeInsets.fromLTRB(22, 28, 22, 20),
    child: Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: <Widget>[
        Text(
          eyebrow,
          style: Theme.of(context).textTheme.labelMedium?.copyWith(
            color: AppColors.cobalt,
            letterSpacing: 0.9,
          ),
        ),
        const SizedBox(height: 10),
        Text(title, style: Theme.of(context).textTheme.headlineLarge),
        const SizedBox(height: 12),
        Text(
          body,
          style: Theme.of(
            context,
          ).textTheme.bodyLarge?.copyWith(color: AppColors.steel),
        ),
        const SizedBox(height: 28),
        child,
      ],
    ),
  );
}

class _TimeStep extends ConsumerWidget {
  const _TimeStep({required this.draft});
  final AlarmDraft draft;
  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final bool wholeWeekSelected = draft.weekdays.length == 7;

    Widget dayChip(int index) {
      final int weekday = index + 1;
      final bool selected = draft.weekdays.contains(weekday);
      const List<String> labels = <String>['L', 'M', 'M', 'J', 'V', 'S', 'D'];
      const List<String> semanticLabels = <String>[
        'Lundi',
        'Mardi',
        'Mercredi',
        'Jeudi',
        'Vendredi',
        'Samedi',
        'Dimanche',
      ];
      return Expanded(
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 4),
          child: Semantics(
            selected: selected,
            label: semanticLabels[index],
            child: FilterChip(
              label: SizedBox(
                width: double.infinity,
                child: Text(labels[index], textAlign: TextAlign.center),
              ),
              labelPadding: EdgeInsets.zero,
              selected: selected,
              onSelected: (bool value) {
                final Set<int> updated = <int>{...draft.weekdays};
                value ? updated.add(weekday) : updated.remove(weekday);
                ref.read(alarmDraftProvider.notifier).setWeekdays(updated);
              },
            ),
          ),
        ),
      );
    }

    return _StepFrame(
      eyebrow: 'DÉCLENCHEMENT',
      title: 'À quelle heure devez-vous être debout ?',
      body:
          'Le réveil utilise l’heure locale et suit les changements de fuseau du téléphone.',
      child: Column(
        children: <Widget>[
          InkWell(
            onTap: () async {
              final TimeOfDay? selected = await showTimePicker(
                context: context,
                initialTime: TimeOfDay(hour: draft.hour, minute: draft.minute),
                helpText: 'HEURE DU RÉVEIL',
                cancelText: 'Annuler',
                confirmText: 'Choisir',
              );
              if (selected != null) {
                ref
                    .read(alarmDraftProvider.notifier)
                    .setTime(selected.hour, selected.minute);
              }
            },
            borderRadius: BorderRadius.circular(24),
            child: Container(
              width: double.infinity,
              padding: const EdgeInsets.symmetric(vertical: 26),
              decoration: BoxDecoration(
                color: AppColors.surfaceRaised,
                borderRadius: BorderRadius.circular(24),
                border: Border.all(
                  color: AppColors.cobalt.withValues(alpha: 0.5),
                ),
              ),
              child: Text(
                '${draft.hour.toString().padLeft(2, '0')}:${draft.minute.toString().padLeft(2, '0')}',
                textAlign: TextAlign.center,
                style: Theme.of(context).textTheme.displayLarge,
              ),
            ),
          ),
          const SizedBox(height: 20),
          Row(
            children: <Widget>[
              for (int index = 0; index < 4; index++) dayChip(index),
            ],
          ),
          const SizedBox(height: 8),
          Row(
            children: <Widget>[
              for (int index = 4; index < 7; index++) dayChip(index),
              const Spacer(),
            ],
          ),
          const SizedBox(height: 10),
          Align(
            alignment: Alignment.centerLeft,
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.start,
              children: <Widget>[
                Text(
                  AlarmSchedule.weekdaysLabel(draft.weekdays),
                  style: Theme.of(context).textTheme.bodySmall,
                ),
                ListTileTheme(
                  data: const ListTileThemeData(
                    horizontalTitleGap: 0,
                    minLeadingWidth: 32,
                  ),
                  child: CheckboxListTile(
                    value: wholeWeekSelected,
                    onChanged: (bool? selected) => ref
                        .read(alarmDraftProvider.notifier)
                        .setWeekdays(
                          selected ?? false
                              ? <int>{1, 2, 3, 4, 5, 6, 7}
                              : <int>{DateTime.now().weekday},
                        ),
                    controlAffinity: ListTileControlAffinity.leading,
                    contentPadding: EdgeInsets.zero,
                    dense: true,
                    title: Text(
                      'Quotidien',
                      style: Theme.of(context).textTheme.bodySmall?.copyWith(
                        color: AppColors.chalk,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

class _ReasonRecommendation {
  const _ReasonRecommendation(this.label, this.icon);

  final String label;
  final IconData icon;
}

const List<_ReasonRecommendation>
_reasonRecommendations = <_ReasonRecommendation>[
  _ReasonRecommendation('Se lever tôt', Icons.wb_sunny_rounded),
  _ReasonRecommendation('Boire un verre d’eau', Icons.water_drop_rounded),
  _ReasonRecommendation('S’étirer 5 minutes', Icons.accessibility_new_rounded),
  _ReasonRecommendation('Méditer 2 minutes', Icons.self_improvement_rounded),
  _ReasonRecommendation('Faire du sport', Icons.fitness_center_rounded),
  _ReasonRecommendation('Préparer ma journée', Icons.checklist_rounded),
];

class _ReasonStep extends ConsumerWidget {
  const _ReasonStep({required this.controller});
  final TextEditingController controller;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final String reason = ref.watch(alarmDraftProvider).reason;
    final _ReasonRecommendation? selectedRecommendation = _reasonRecommendations
        .cast<_ReasonRecommendation?>()
        .firstWhere(
          (_ReasonRecommendation? item) => item?.label == reason,
          orElse: () => null,
        );

    void chooseRecommendation(_ReasonRecommendation recommendation) {
      controller.value = TextEditingValue(
        text: recommendation.label,
        selection: TextSelection.collapsed(offset: recommendation.label.length),
      );
      ref.read(alarmDraftProvider.notifier).setReason(recommendation.label);
    }

    return _StepFrame(
      eyebrow: 'VOTRE RAISON',
      title: 'Qu’est-ce qui mérite ce matin ?',
      body:
          'Choisissez une activité ou écrivez votre propre raison. Elle apparaîtra pendant la sonnerie.',
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: <Widget>[
          TextField(
            controller: controller,
            autofocus: true,
            maxLength: 120,
            maxLines: 1,
            textCapitalization: TextCapitalization.sentences,
            decoration: InputDecoration(
              hintText: 'Ex. S’étirer 5 minutes',
              counterText: '',
              prefixIcon: Icon(
                selectedRecommendation?.icon ?? Icons.flag_rounded,
                color: AppColors.cobalt,
              ),
              suffixIcon: reason.isEmpty
                  ? null
                  : IconButton(
                      tooltip: 'Effacer la raison',
                      onPressed: () {
                        controller.clear();
                        ref.read(alarmDraftProvider.notifier).setReason('');
                      },
                      icon: const Icon(Icons.close_rounded),
                    ),
              contentPadding: const EdgeInsets.symmetric(
                horizontal: 16,
                vertical: 17,
              ),
            ),
            onChanged: ref.read(alarmDraftProvider.notifier).setReason,
          ),
          const SizedBox(height: 22),
          Text(
            'RECOMMANDÉ POUR VOTRE MATIN',
            style: Theme.of(context).textTheme.labelLarge?.copyWith(
              color: AppColors.steel,
              fontWeight: FontWeight.w700,
              letterSpacing: 0.7,
            ),
          ),
          const SizedBox(height: 12),
          LayoutBuilder(
            builder: (BuildContext context, BoxConstraints constraints) {
              const double gap = 10;
              final double tileWidth = (constraints.maxWidth - gap) / 2;
              return Wrap(
                spacing: gap,
                runSpacing: gap,
                children: <Widget>[
                  for (final _ReasonRecommendation recommendation
                      in _reasonRecommendations)
                    SizedBox(
                      width: tileWidth,
                      child: _ReasonRecommendationTile(
                        recommendation: recommendation,
                        selected: reason == recommendation.label,
                        onTap: () => chooseRecommendation(recommendation),
                      ),
                    ),
                ],
              );
            },
          ),
        ],
      ),
    );
  }
}

class _ReasonRecommendationTile extends StatelessWidget {
  const _ReasonRecommendationTile({
    required this.recommendation,
    required this.selected,
    required this.onTap,
  });

  final _ReasonRecommendation recommendation;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) => Semantics(
    button: true,
    selected: selected,
    label: recommendation.label,
    child: Material(
      color: selected
          ? AppColors.cobalt.withValues(alpha: 0.14)
          : AppColors.surfaceRaised,
      borderRadius: BorderRadius.circular(18),
      child: InkWell(
        onTap: onTap,
        borderRadius: BorderRadius.circular(18),
        child: Container(
          constraints: const BoxConstraints(minHeight: 72),
          padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 12),
          decoration: BoxDecoration(
            borderRadius: BorderRadius.circular(18),
            border: Border.all(
              color: selected
                  ? AppColors.cobalt
                  : AppColors.divider.withValues(alpha: 0.7),
            ),
          ),
          child: Row(
            children: <Widget>[
              Container(
                width: 38,
                height: 38,
                decoration: BoxDecoration(
                  color: AppColors.cobalt.withValues(alpha: 0.16),
                  borderRadius: BorderRadius.circular(12),
                ),
                child: Icon(
                  recommendation.icon,
                  size: 21,
                  color: AppColors.cobalt,
                ),
              ),
              const SizedBox(width: 10),
              Expanded(
                child: Text(
                  recommendation.label,
                  maxLines: 2,
                  overflow: TextOverflow.ellipsis,
                  style: Theme.of(context).textTheme.bodySmall?.copyWith(
                    color: AppColors.chalk,
                    fontWeight: selected ? FontWeight.w700 : FontWeight.w600,
                    height: 1.2,
                  ),
                ),
              ),
            ],
          ),
        ),
      ),
    ),
  );
}

class _MissionSequenceStep extends ConsumerWidget {
  const _MissionSequenceStep({
    required this.draft,
    required this.labelController,
    required this.onCapture,
    required this.onPreview,
    required this.onReset,
  });

  final AlarmDraft draft;
  final TextEditingController labelController;
  final VoidCallback onCapture;
  final VoidCallback onPreview;
  final VoidCallback onReset;

  Future<void> _addMission(BuildContext context, WidgetRef ref) async {
    if (draft.missions.length >= WakeMissionPlan.maximumMissions) return;
    final Set<WakeMissionKind> selected = draft.missions
        .map((WakeMission mission) => mission.kind)
        .toSet();
    final WakeMissionKind? kind = await showModalBottomSheet<WakeMissionKind>(
      context: context,
      isScrollControlled: true,
      backgroundColor: AppColors.surfaceRaised,
      showDragHandle: true,
      builder: (BuildContext sheetContext) => SafeArea(
        child: Padding(
          padding: const EdgeInsets.fromLTRB(22, 4, 22, 24),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.start,
            children: <Widget>[
              Text(
                'Ajouter une mission',
                style: Theme.of(context).textTheme.headlineMedium,
              ),
              const SizedBox(height: 8),
              Text(
                'Chaque type ne peut apparaître qu’une fois dans la chaîne.',
                style: Theme.of(
                  context,
                ).textTheme.bodyMedium?.copyWith(color: AppColors.steel),
              ),
              const SizedBox(height: 18),
              for (final WakeMissionKind option in WakeMissionKind.values)
                _MissionCatalogTile(
                  kind: option,
                  enabled: !selected.contains(option),
                  onTap: () => Navigator.of(sheetContext).pop(option),
                ),
            ],
          ),
        ),
      ),
    );
    if (kind == null) return;
    final WakeMission mission = switch (kind) {
      WakeMissionKind.placePhoto => const WakeMission.placePhoto(),
      WakeMissionKind.math => const WakeMission.math(),
      WakeMissionKind.steps => const WakeMission.steps(),
      WakeMissionKind.squats => const WakeMission.squats(),
      WakeMissionKind.shake => const WakeMission.shake(),
    };
    ref.read(alarmDraftProvider.notifier).setMissions(<WakeMission>[
      ...draft.missions,
      mission,
    ]);
  }

  Future<void> _configureMission(
    BuildContext context,
    WidgetRef ref,
    int index,
  ) async {
    final WakeMission mission = draft.missions[index];
    int target = mission.target;
    int difficulty = mission.difficulty;
    final WakeMission? configured = await showModalBottomSheet<WakeMission>(
      context: context,
      backgroundColor: AppColors.surfaceRaised,
      showDragHandle: true,
      builder: (BuildContext sheetContext) => StatefulBuilder(
        builder: (BuildContext context, StateSetter setSheetState) {
          final List<int> targets = switch (mission.kind) {
            WakeMissionKind.placePhoto => const <int>[1],
            WakeMissionKind.math => const <int>[3, 5, 7, 10],
            WakeMissionKind.steps => const <int>[20, 30, 50, 75, 100],
            WakeMissionKind.squats => const <int>[5, 10, 15, 20, 30],
            WakeMissionKind.shake => const <int>[10, 20, 30, 40, 50],
          };
          return SafeArea(
            child: Padding(
              padding: const EdgeInsets.fromLTRB(22, 4, 22, 24),
              child: Column(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.start,
                children: <Widget>[
                  Row(
                    children: <Widget>[
                      Icon(
                        _missionIcon(mission.kind),
                        color: _missionColor(mission.kind),
                      ),
                      const SizedBox(width: 12),
                      Expanded(
                        child: Text(
                          mission.title,
                          style: Theme.of(context).textTheme.titleLarge,
                        ),
                      ),
                    ],
                  ),
                  const SizedBox(height: 22),
                  if (mission.kind != WakeMissionKind.placePhoto) ...<Widget>[
                    Text(
                      _targetLabel(mission.kind),
                      style: Theme.of(context).textTheme.labelLarge,
                    ),
                    const SizedBox(height: 10),
                    Wrap(
                      spacing: 8,
                      runSpacing: 8,
                      children: targets
                          .map(
                            (int value) => ChoiceChip(
                              label: Text('$value'),
                              selected: target == value,
                              onSelected: (_) =>
                                  setSheetState(() => target = value),
                            ),
                          )
                          .toList(),
                    ),
                  ],
                  if (mission.kind != WakeMissionKind.placePhoto) ...<Widget>[
                    const SizedBox(height: 20),
                    Text(
                      'Difficulté',
                      style: Theme.of(context).textTheme.labelLarge,
                    ),
                    const SizedBox(height: 10),
                    SegmentedButton<int>(
                      segments: mission.kind == WakeMissionKind.math
                          ? const <ButtonSegment<int>>[
                              ButtonSegment<int>(
                                value: 1,
                                label: Text('Facile'),
                              ),
                              ButtonSegment<int>(
                                value: 2,
                                label: Text('Soutenu'),
                              ),
                              ButtonSegment<int>(
                                value: 3,
                                label: Text('Intense'),
                              ),
                            ]
                          : const <ButtonSegment<int>>[
                              ButtonSegment<int>(
                                value: 1,
                                label: Text('Facile'),
                              ),
                              ButtonSegment<int>(
                                value: 2,
                                label: Text('Normal'),
                              ),
                              ButtonSegment<int>(
                                value: 3,
                                label: Text('Difficile'),
                              ),
                            ],
                      selected: <int>{difficulty},
                      onSelectionChanged: (Set<int> value) =>
                          setSheetState(() => difficulty = value.first),
                    ),
                    const SizedBox(height: 10),
                    Text(
                      _difficultyHint(mission.kind),
                      style: Theme.of(
                        context,
                      ).textTheme.bodySmall?.copyWith(color: AppColors.steel),
                    ),
                  ],
                  if (mission.kind == WakeMissionKind.placePhoto)
                    Text(
                      'Le repère et ses vues se règlent directement dans la séquence.',
                      style: Theme.of(
                        context,
                      ).textTheme.bodyMedium?.copyWith(color: AppColors.steel),
                    ),
                  const SizedBox(height: 24),
                  FilledButton(
                    onPressed: () => Navigator.of(sheetContext).pop(
                      mission.copyWith(target: target, difficulty: difficulty),
                    ),
                    child: const Text('Enregistrer le réglage'),
                  ),
                ],
              ),
            ),
          );
        },
      ),
    );
    if (configured == null) return;
    final List<WakeMission> updated = <WakeMission>[...draft.missions];
    updated[index] = configured;
    ref.read(alarmDraftProvider.notifier).setMissions(updated);
  }

  void _move(WidgetRef ref, int from, int to) {
    if (to < 0 || to >= draft.missions.length) return;
    final List<WakeMission> updated = <WakeMission>[...draft.missions];
    final WakeMission item = updated.removeAt(from);
    updated.insert(to, item);
    ref.read(alarmDraftProvider.notifier).setMissions(updated);
  }

  void _remove(WidgetRef ref, int index) {
    final List<WakeMission> updated = <WakeMission>[...draft.missions]
      ..removeAt(index);
    ref.read(alarmDraftProvider.notifier).setMissions(updated);
  }

  @override
  Widget build(BuildContext context, WidgetRef ref) => _StepFrame(
    eyebrow: 'CHAÎNE DE RÉVEIL',
    title: 'Que devrez-vous accomplir ?',
    body:
        'Composez jusqu’à cinq missions. La sonnerie continue et chaque jalon se déverrouille seulement après le précédent.',
    child: Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: <Widget>[
        Container(
          padding: const EdgeInsets.fromLTRB(16, 16, 16, 12),
          decoration: BoxDecoration(
            color: AppColors.surfaceRaised,
            borderRadius: BorderRadius.circular(24),
            border: Border.all(color: AppColors.cobalt.withValues(alpha: 0.38)),
          ),
          child: Column(
            children: <Widget>[
              Row(
                children: <Widget>[
                  Expanded(
                    child: Text(
                      'Séquence scellée',
                      style: Theme.of(context).textTheme.titleMedium,
                    ),
                  ),
                  Text(
                    '${draft.missions.length}/${WakeMissionPlan.maximumMissions}',
                    style: Theme.of(context).textTheme.titleMedium?.copyWith(
                      color: draft.missions.isEmpty
                          ? AppColors.amber
                          : AppColors.cobalt,
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 14),
              Row(
                children: List<Widget>.generate(
                  WakeMissionPlan.maximumMissions,
                  (int index) => Expanded(
                    child: Container(
                      height: 6,
                      margin: EdgeInsets.only(right: index == 4 ? 0 : 7),
                      decoration: BoxDecoration(
                        color: index < draft.missions.length
                            ? AppColors.cobalt
                            : AppColors.divider,
                        borderRadius: BorderRadius.circular(8),
                      ),
                    ),
                  ),
                ),
              ),
            ],
          ),
        ),
        const SizedBox(height: 14),
        for (int index = 0; index < draft.missions.length; index++) ...<Widget>[
          _MissionCard(
            index: index,
            mission: draft.missions[index],
            canMoveUp: index > 0,
            canMoveDown: index < draft.missions.length - 1,
            onConfigure: () => _configureMission(context, ref, index),
            onMoveUp: () => _move(ref, index, index - 1),
            onMoveDown: () => _move(ref, index, index + 1),
            onRemove: () => _remove(ref, index),
          ),
          const SizedBox(height: 10),
        ],
        OutlinedButton.icon(
          onPressed: draft.missions.length >= WakeMissionPlan.maximumMissions
              ? null
              : () => _addMission(context, ref),
          icon: const Icon(Icons.add_rounded),
          label: Text(
            draft.missions.isEmpty
                ? 'Ajouter la première mission'
                : 'Ajouter une mission',
          ),
        ),
        if (draft.needsPhotoReference) ...<Widget>[
          const SizedBox(height: 22),
          _PhotoReferencePanel(
            labelController: labelController,
            captureCount: draft.captureCount,
            onCapture: onCapture,
            onPreview: onPreview,
            onReset: onReset,
          ),
        ],
      ],
    ),
  );
}

class _MissionCard extends StatelessWidget {
  const _MissionCard({
    required this.index,
    required this.mission,
    required this.canMoveUp,
    required this.canMoveDown,
    required this.onConfigure,
    required this.onMoveUp,
    required this.onMoveDown,
    required this.onRemove,
  });

  final int index;
  final WakeMission mission;
  final bool canMoveUp;
  final bool canMoveDown;
  final VoidCallback onConfigure;
  final VoidCallback onMoveUp;
  final VoidCallback onMoveDown;
  final VoidCallback onRemove;

  @override
  Widget build(BuildContext context) => Material(
    color: AppColors.surface,
    borderRadius: BorderRadius.circular(20),
    child: InkWell(
      onTap: onConfigure,
      borderRadius: BorderRadius.circular(20),
      child: Padding(
        padding: const EdgeInsets.fromLTRB(12, 12, 6, 12),
        child: Row(
          children: <Widget>[
            Container(
              width: 46,
              height: 54,
              decoration: BoxDecoration(
                color: _missionColor(mission.kind).withValues(alpha: 0.16),
                borderRadius: BorderRadius.circular(14),
              ),
              child: Stack(
                alignment: Alignment.center,
                children: <Widget>[
                  Icon(
                    _missionIcon(mission.kind),
                    color: _missionColor(mission.kind),
                  ),
                  Positioned(
                    top: 3,
                    right: 5,
                    child: Text(
                      '${index + 1}',
                      style: Theme.of(context).textTheme.labelMedium?.copyWith(
                        color: AppColors.chalk,
                        fontFeatures: const <FontFeature>[
                          FontFeature.tabularFigures(),
                        ],
                      ),
                    ),
                  ),
                ],
              ),
            ),
            const SizedBox(width: 12),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: <Widget>[
                  Text(
                    mission.title,
                    style: Theme.of(context).textTheme.titleMedium,
                  ),
                  const SizedBox(height: 3),
                  Text(
                    mission.detail,
                    style: Theme.of(context).textTheme.bodySmall,
                  ),
                ],
              ),
            ),
            PopupMenuButton<String>(
              tooltip: 'Actions de ${mission.title}',
              onSelected: (String value) => switch (value) {
                'up' => onMoveUp(),
                'down' => onMoveDown(),
                'remove' => onRemove(),
                _ => null,
              },
              itemBuilder: (BuildContext context) => <PopupMenuEntry<String>>[
                PopupMenuItem<String>(
                  value: 'up',
                  enabled: canMoveUp,
                  child: const Text('Monter'),
                ),
                PopupMenuItem<String>(
                  value: 'down',
                  enabled: canMoveDown,
                  child: const Text('Descendre'),
                ),
                const PopupMenuDivider(),
                const PopupMenuItem<String>(
                  value: 'remove',
                  child: Text('Retirer'),
                ),
              ],
            ),
          ],
        ),
      ),
    ),
  );
}

class _MissionCatalogTile extends StatelessWidget {
  const _MissionCatalogTile({
    required this.kind,
    required this.enabled,
    required this.onTap,
  });

  final WakeMissionKind kind;
  final bool enabled;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final WakeMission preview = switch (kind) {
      WakeMissionKind.placePhoto => const WakeMission.placePhoto(),
      WakeMissionKind.math => const WakeMission.math(),
      WakeMissionKind.steps => const WakeMission.steps(),
      WakeMissionKind.squats => const WakeMission.squats(),
      WakeMissionKind.shake => const WakeMission.shake(),
    };
    return ListTile(
      enabled: enabled,
      onTap: enabled ? onTap : null,
      contentPadding: EdgeInsets.zero,
      minTileHeight: 62,
      leading: Container(
        width: 48,
        height: 48,
        decoration: BoxDecoration(
          color: _missionColor(kind).withValues(alpha: 0.16),
          borderRadius: BorderRadius.circular(14),
        ),
        child: Icon(_missionIcon(kind), color: _missionColor(kind)),
      ),
      title: Text(preview.title),
      subtitle: Text(preview.detail),
      trailing: Icon(
        enabled ? Icons.add_circle_outline_rounded : Icons.check_rounded,
      ),
    );
  }
}

class _PhotoReferencePanel extends ConsumerWidget {
  const _PhotoReferencePanel({
    required this.labelController,
    required this.captureCount,
    required this.onCapture,
    required this.onPreview,
    required this.onReset,
  });

  final TextEditingController labelController;
  final int captureCount;
  final VoidCallback onCapture;
  final VoidCallback onPreview;
  final VoidCallback onReset;

  @override
  Widget build(BuildContext context, WidgetRef ref) => Container(
    padding: const EdgeInsets.all(18),
    decoration: BoxDecoration(
      color: AppColors.surface,
      borderRadius: BorderRadius.circular(22),
      border: Border.all(
        color: captureCount >= AlarmDraft.requiredCaptures
            ? const Color(0xFF55D79D).withValues(alpha: 0.55)
            : AppColors.amber.withValues(alpha: 0.55),
      ),
    ),
    child: Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: <Widget>[
        Text('Repère photo', style: Theme.of(context).textTheme.titleMedium),
        const SizedBox(height: 12),
        TextField(
          controller: labelController,
          decoration: const InputDecoration(
            labelText: 'Objet ou lieu attendu',
            hintText: 'Ex. ma tasse, mes baskets, ma moto',
            prefixIcon: Icon(Icons.center_focus_strong_outlined),
          ),
          onChanged: ref.read(alarmDraftProvider.notifier).setReferenceLabel,
        ),
        const SizedBox(height: 14),
        Row(
          children: <Widget>[
            Expanded(
              child: Text(
                captureCount >= AlarmDraft.requiredCaptures
                    ? 'Repère prêt'
                    : 'Trois vues obligatoires',
                style: Theme.of(context).textTheme.bodySmall,
              ),
            ),
            Text(
              '$captureCount/5',
              style: Theme.of(context).textTheme.titleMedium?.copyWith(
                color: captureCount >= AlarmDraft.requiredCaptures
                    ? const Color(0xFF55D79D)
                    : AppColors.amber,
              ),
            ),
          ],
        ),
        const SizedBox(height: 10),
        Row(
          children: List<Widget>.generate(
            5,
            (int index) => Expanded(
              child: Container(
                height: 6,
                margin: EdgeInsets.only(right: index == 4 ? 0 : 6),
                decoration: BoxDecoration(
                  color: index < captureCount
                      ? AppColors.cobalt
                      : AppColors.divider,
                  borderRadius: BorderRadius.circular(8),
                ),
              ),
            ),
          ),
        ),
        const SizedBox(height: 14),
        OutlinedButton.icon(
          onPressed: captureCount >= 5 ? null : onCapture,
          icon: const Icon(Icons.photo_camera_outlined),
          label: Text(
            captureCount == 0 ? 'Prendre la première vue' : 'Ajouter une vue',
          ),
        ),
        if (captureCount >= AlarmDraft.requiredCaptures)
          OutlinedButton.icon(
            onPressed: onPreview,
            icon: const Icon(Icons.center_focus_strong_outlined),
            label: const Text('Tester le repère'),
          ),
        if (captureCount > 0)
          TextButton.icon(
            onPressed: onReset,
            icon: const Icon(Icons.restart_alt_rounded),
            label: const Text('Recommencer les vues'),
          ),
        Text(
          'Aucune vidéo conservée. Empreinte et vignette restent chiffrées sur ce téléphone.',
          style: Theme.of(context).textTheme.bodySmall,
        ),
      ],
    ),
  );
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

/// Ce que la difficulté change réellement.
///
/// Elle porte sur l'effort demandé, jamais sur la sévérité de la détection : celle-ci reste
/// identique à tous les niveaux, sans quoi le mode facile serait aussi le plus facile à tromper.
String _difficultyHint(WakeMissionKind kind) => switch (kind) {
  WakeMissionKind.steps =>
    'Facile : aucune contrainte d’enchaînement. Difficile : la moitié du total doit être marchée sans pause.',
  WakeMissionKind.squats =>
    'Facile : flexion partielle acceptée. Difficile : cuisses proches de l’horizontale, tenues une demi-seconde.',
  WakeMissionKind.shake =>
    'Facile : gestes modérés. Difficile : mouvements plus amples et plus soutenus.',
  WakeMissionKind.math =>
    'Le niveau change la taille des opérations, pas leur nombre.',
  WakeMissionKind.placePhoto => '',
};

String _targetLabel(WakeMissionKind kind) => switch (kind) {
  WakeMissionKind.math => 'Nombre de calculs',
  WakeMissionKind.steps => 'Nombre de pas',
  WakeMissionKind.squats => 'Nombre de squats',
  WakeMissionKind.shake => 'Nombre de mouvements',
  WakeMissionKind.placePhoto => 'Repère',
};

class _StrictStep extends ConsumerWidget {
  const _StrictStep({required this.draft});
  final AlarmDraft draft;

  @override
  Widget build(BuildContext context, WidgetRef ref) => _StepFrame(
    eyebrow: 'VERROUILLAGE',
    title: 'Deux heures pour protéger votre réveil.',
    body:
        'Jusqu’à deux heures avant la sonnerie, vous pouvez corriger, suspendre ou supprimer ce réveil. Ensuite, il devient immuable jusqu’à sa résolution.',
    child: Column(
      children: <Widget>[
        Container(
          width: double.infinity,
          padding: const EdgeInsets.all(16),
          decoration: BoxDecoration(
            color: AppColors.cobalt.withValues(alpha: 0.1),
            borderRadius: BorderRadius.circular(18),
            border: Border.all(color: AppColors.cobalt.withValues(alpha: 0.45)),
          ),
          child: const Row(
            children: <Widget>[
              Icon(Icons.edit_calendar_rounded, color: AppColors.cobalt),
              SizedBox(width: 12),
              Expanded(child: Text('Modifiable jusqu’à H − 2 h')),
            ],
          ),
        ),
        const SizedBox(height: 10),
        _SkyDelaySelector(draft: draft),
        const SizedBox(height: 14),
        Container(
          padding: const EdgeInsets.all(15),
          decoration: BoxDecoration(
            color: AppColors.amber.withValues(alpha: 0.1),
            borderRadius: BorderRadius.circular(16),
            border: Border.all(color: AppColors.amber.withValues(alpha: 0.4)),
          ),
          child: Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: <Widget>[
              const Icon(Icons.warning_amber_rounded, color: AppColors.amber),
              const SizedBox(width: 10),
              Expanded(
                child: Text(
                  'Une urgence réelle reste possible via un délai incompressible de 60 secondes et une phrase de confirmation.',
                  style: Theme.of(context).textTheme.bodyMedium,
                ),
              ),
            ],
          ),
        ),
      ],
    ),
  );
}

class _SkyDelaySelector extends ConsumerWidget {
  const _SkyDelaySelector({required this.draft});
  final AlarmDraft draft;

  static const List<int> _options = <int>[3, 5, 10, 15];

  @override
  Widget build(BuildContext context, WidgetRef ref) => Container(
    width: double.infinity,
    padding: const EdgeInsets.all(15),
    decoration: BoxDecoration(
      color: AppColors.surface,
      borderRadius: BorderRadius.circular(16),
      border: Border.all(color: AppColors.divider),
    ),
    child: Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: <Widget>[
        Text('Secours ciel', style: Theme.of(context).textTheme.titleMedium),
        const SizedBox(height: 4),
        Text(
          'Délai avant que la preuve du ciel devienne disponible.',
          style: Theme.of(context).textTheme.bodySmall,
        ),
        const SizedBox(height: 12),
        Wrap(
          spacing: 8,
          children: <Widget>[
            for (final int minutes in _options)
              ChoiceChip(
                label: Text('$minutes min'),
                selected: draft.skyFallbackDelayMinutes == minutes,
                onSelected: (_) => ref
                    .read(alarmDraftProvider.notifier)
                    .setSkyFallbackDelay(minutes),
              ),
          ],
        ),
      ],
    ),
  );
}

class _SummaryStep extends StatelessWidget {
  const _SummaryStep({required this.draft});
  final AlarmDraft draft;

  @override
  Widget build(BuildContext context) {
    final DateTime now = DateTime.now();
    final DateTime trigger = AlarmSchedule.nextOccurrence(
      now: now,
      hour: draft.hour,
      minute: draft.minute,
      weekdays: draft.weekdays,
    );
    final DateTime lock = AlarmSchedule.lockAt(
      now: now,
      triggerAt: trigger,
      kind: draft.lockKind,
      fixedHour: draft.fixedLockHour,
      fixedMinute: draft.fixedLockMinute,
    );
    // « Demain » était affiché quel que soit le jour : un réveil créé à 6 h pour 7 h le
    // matin même annonçait le lendemain. Le récapitulatif doit dire la vérité, c'est tout
    // ce qu'on lui demande.
    final DateTime today = DateTime(now.year, now.month, now.day);
    final int daysAhead = DateTime(
      trigger.year,
      trigger.month,
      trigger.day,
    ).difference(today).inDays;
    final String when = switch (daysAhead) {
      0 => 'aujourd’hui',
      1 => 'demain',
      _ => 'le ${DateFormat('d MMMM', 'fr_FR').format(trigger)}',
    };
    return _StepFrame(
      eyebrow: 'RÉCAPITULATIF',
      title: 'Tout est prêt pour $when.',
      body:
          'Relisez maintenant. Vous pourrez encore corriger ce réveil jusqu’à deux heures avant la sonnerie.',
      child: Container(
        padding: const EdgeInsets.all(20),
        decoration: BoxDecoration(
          color: AppColors.surfaceRaised,
          borderRadius: BorderRadius.circular(24),
          border: Border.all(color: AppColors.cobalt.withValues(alpha: 0.45)),
        ),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: <Widget>[
            Text(
              DateFormat('HH:mm').format(trigger),
              style: Theme.of(context).textTheme.displayMedium,
            ),
            const SizedBox(height: 8),
            Text(draft.reason, style: Theme.of(context).textTheme.titleMedium),
            const SizedBox(height: 18),
            _SummaryRow(
              icon: Icons.event_repeat_outlined,
              label: 'Répétition',
              value: AlarmSchedule.weekdaysLabel(draft.weekdays),
            ),
            const SizedBox(height: 12),
            _SummaryRow(
              icon: Icons.route_rounded,
              label: 'Chaîne',
              value:
                  '${draft.missions.length} mission${draft.missions.length > 1 ? 's' : ''}',
            ),
            const SizedBox(height: 14),
            for (
              int index = 0;
              index < draft.missions.length;
              index++
            ) ...<Widget>[
              Row(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: <Widget>[
                  Container(
                    width: 28,
                    height: 28,
                    alignment: Alignment.center,
                    decoration: BoxDecoration(
                      color: _missionColor(
                        draft.missions[index].kind,
                      ).withValues(alpha: 0.16),
                      borderRadius: BorderRadius.circular(9),
                    ),
                    child: Text(
                      '${index + 1}',
                      style: Theme.of(context).textTheme.labelMedium,
                    ),
                  ),
                  const SizedBox(width: 10),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: <Widget>[
                        Text(draft.missions[index].title),
                        Text(
                          draft.missions[index].kind ==
                                  WakeMissionKind.placePhoto
                              ? draft.referenceLabel
                              : draft.missions[index].detail,
                          style: Theme.of(context).textTheme.bodySmall,
                        ),
                      ],
                    ),
                  ),
                ],
              ),
              if (index < draft.missions.length - 1) const SizedBox(height: 10),
            ],
            const SizedBox(height: 12),
            _SummaryRow(
              icon: Icons.cloud_outlined,
              label: 'Secours',
              value: 'Ciel après ${draft.skyFallbackDelayMinutes} minutes',
            ),
            const SizedBox(height: 18),
            SealBand(
              state: SealState.scheduled,
              label:
                  'Verrouillage ${DateFormat('EEE HH:mm', 'fr_FR').format(lock)}',
            ),
          ],
        ),
      ),
    );
  }
}

class _SummaryRow extends StatelessWidget {
  const _SummaryRow({
    required this.icon,
    required this.label,
    required this.value,
  });
  final IconData icon;
  final String label;
  final String value;
  @override
  Widget build(BuildContext context) => Row(
    children: <Widget>[
      Icon(icon, size: 20, color: AppColors.steel),
      const SizedBox(width: 10),
      Text('$label :', style: Theme.of(context).textTheme.bodySmall),
      const SizedBox(width: 6),
      Expanded(
        child: Text(
          value,
          textAlign: TextAlign.right,
          style: Theme.of(context).textTheme.bodyMedium,
        ),
      ),
    ],
  );
}

class _SealStep extends StatelessWidget {
  const _SealStep({required this.draft});
  final AlarmDraft draft;
  @override
  Widget build(BuildContext context) => _StepFrame(
    eyebrow: 'DERNIER GESTE',
    title: 'Scellez votre engagement.',
    body:
        'Vous pourrez le corriger jusqu’à H − 2 h. Après cette limite, seule la sortie « Urgence réelle » restera disponible.',
    child: Column(
      children: <Widget>[
        Container(
          width: 126,
          height: 126,
          decoration: BoxDecoration(
            shape: BoxShape.circle,
            color: AppColors.amber.withValues(alpha: 0.12),
            border: Border.all(
              color: AppColors.amber.withValues(alpha: 0.55),
              width: 2,
            ),
          ),
          child: const Icon(
            Icons.verified_outlined,
            size: 62,
            color: AppColors.amber,
          ),
        ),
        const SizedBox(height: 28),
        Text(
          '« ${draft.reason} »',
          textAlign: TextAlign.center,
          style: Theme.of(context).textTheme.titleLarge,
        ),
        const SizedBox(height: 24),
        const SealBand(state: SealState.open, label: 'Prêt à être scellé'),
      ],
    ),
  );
}
