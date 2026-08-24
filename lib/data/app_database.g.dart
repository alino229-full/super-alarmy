// GENERATED CODE - DO NOT MODIFY BY HAND

part of 'app_database.dart';

// ignore_for_file: type=lint
class $AlarmsTable extends Alarms with TableInfo<$AlarmsTable, Alarm> {
  @override
  final GeneratedDatabase attachedDatabase;
  final String? _alias;
  $AlarmsTable(this.attachedDatabase, [this._alias]);
  static const VerificationMeta _idMeta = const VerificationMeta('id');
  @override
  late final GeneratedColumn<String> id = GeneratedColumn<String>(
    'id',
    aliasedName,
    false,
    type: DriftSqlType.string,
    requiredDuringInsert: true,
  );
  static const VerificationMeta _hourMeta = const VerificationMeta('hour');
  @override
  late final GeneratedColumn<int> hour = GeneratedColumn<int>(
    'hour',
    aliasedName,
    false,
    type: DriftSqlType.int,
    requiredDuringInsert: true,
  );
  static const VerificationMeta _minuteMeta = const VerificationMeta('minute');
  @override
  late final GeneratedColumn<int> minute = GeneratedColumn<int>(
    'minute',
    aliasedName,
    false,
    type: DriftSqlType.int,
    requiredDuringInsert: true,
  );
  static const VerificationMeta _weekdaysCsvMeta = const VerificationMeta(
    'weekdaysCsv',
  );
  @override
  late final GeneratedColumn<String> weekdaysCsv = GeneratedColumn<String>(
    'weekdays_csv',
    aliasedName,
    false,
    type: DriftSqlType.string,
    requiredDuringInsert: false,
    defaultValue: const Constant(''),
  );
  static const VerificationMeta _reasonMeta = const VerificationMeta('reason');
  @override
  late final GeneratedColumn<String> reason = GeneratedColumn<String>(
    'reason',
    aliasedName,
    false,
    type: DriftSqlType.string,
    requiredDuringInsert: true,
  );
  static const VerificationMeta _referenceLabelMeta = const VerificationMeta(
    'referenceLabel',
  );
  @override
  late final GeneratedColumn<String> referenceLabel = GeneratedColumn<String>(
    'reference_label',
    aliasedName,
    false,
    type: DriftSqlType.string,
    requiredDuringInsert: true,
  );
  static const VerificationMeta _triggerAtMsMeta = const VerificationMeta(
    'triggerAtMs',
  );
  @override
  late final GeneratedColumn<int> triggerAtMs = GeneratedColumn<int>(
    'trigger_at_ms',
    aliasedName,
    false,
    type: DriftSqlType.int,
    requiredDuringInsert: true,
  );
  static const VerificationMeta _lockAtMsMeta = const VerificationMeta(
    'lockAtMs',
  );
  @override
  late final GeneratedColumn<int> lockAtMs = GeneratedColumn<int>(
    'lock_at_ms',
    aliasedName,
    false,
    type: DriftSqlType.int,
    requiredDuringInsert: true,
  );
  static const VerificationMeta _lockKindMeta = const VerificationMeta(
    'lockKind',
  );
  @override
  late final GeneratedColumn<String> lockKind = GeneratedColumn<String>(
    'lock_kind',
    aliasedName,
    false,
    type: DriftSqlType.string,
    requiredDuringInsert: true,
  );
  static const VerificationMeta _stateMeta = const VerificationMeta('state');
  @override
  late final GeneratedColumn<String> state = GeneratedColumn<String>(
    'state',
    aliasedName,
    false,
    type: DriftSqlType.string,
    requiredDuringInsert: false,
    defaultValue: const Constant('scheduled'),
  );
  static const VerificationMeta _skyFallbackDelayMinutesMeta =
      const VerificationMeta('skyFallbackDelayMinutes');
  @override
  late final GeneratedColumn<int> skyFallbackDelayMinutes =
      GeneratedColumn<int>(
        'sky_fallback_delay_minutes',
        aliasedName,
        false,
        type: DriftSqlType.int,
        requiredDuringInsert: false,
        defaultValue: const Constant(5),
      );
  static const VerificationMeta _missionPlanJsonMeta = const VerificationMeta(
    'missionPlanJson',
  );
  @override
  late final GeneratedColumn<String> missionPlanJson = GeneratedColumn<String>(
    'mission_plan_json',
    aliasedName,
    false,
    type: DriftSqlType.string,
    requiredDuringInsert: false,
    defaultValue: const Constant(
      '[{"kind":"placePhoto","target":1,"difficulty":1}]',
    ),
  );
  static const VerificationMeta _soundPlanJsonMeta = const VerificationMeta(
    'soundPlanJson',
  );
  @override
  late final GeneratedColumn<String> soundPlanJson = GeneratedColumn<String>(
    'sound_plan_json',
    aliasedName,
    false,
    type: DriftSqlType.string,
    requiredDuringInsert: false,
    defaultValue: const Constant(''),
  );
  static const VerificationMeta _enabledMeta = const VerificationMeta(
    'enabled',
  );
  @override
  late final GeneratedColumn<bool> enabled = GeneratedColumn<bool>(
    'enabled',
    aliasedName,
    false,
    type: DriftSqlType.bool,
    requiredDuringInsert: false,
    defaultConstraints: GeneratedColumn.constraintIsAlways(
      'CHECK ("enabled" IN (0, 1))',
    ),
    defaultValue: const Constant(true),
  );
  static const VerificationMeta _createdAtMeta = const VerificationMeta(
    'createdAt',
  );
  @override
  late final GeneratedColumn<DateTime> createdAt = GeneratedColumn<DateTime>(
    'created_at',
    aliasedName,
    false,
    type: DriftSqlType.dateTime,
    requiredDuringInsert: false,
    defaultValue: currentDateAndTime,
  );
  @override
  List<GeneratedColumn> get $columns => [
    id,
    hour,
    minute,
    weekdaysCsv,
    reason,
    referenceLabel,
    triggerAtMs,
    lockAtMs,
    lockKind,
    state,
    skyFallbackDelayMinutes,
    missionPlanJson,
    soundPlanJson,
    enabled,
    createdAt,
  ];
  @override
  String get aliasedName => _alias ?? actualTableName;
  @override
  String get actualTableName => $name;
  static const String $name = 'alarms';
  @override
  VerificationContext validateIntegrity(
    Insertable<Alarm> instance, {
    bool isInserting = false,
  }) {
    final context = VerificationContext();
    final data = instance.toColumns(true);
    if (data.containsKey('id')) {
      context.handle(_idMeta, id.isAcceptableOrUnknown(data['id']!, _idMeta));
    } else if (isInserting) {
      context.missing(_idMeta);
    }
    if (data.containsKey('hour')) {
      context.handle(
        _hourMeta,
        hour.isAcceptableOrUnknown(data['hour']!, _hourMeta),
      );
    } else if (isInserting) {
      context.missing(_hourMeta);
    }
    if (data.containsKey('minute')) {
      context.handle(
        _minuteMeta,
        minute.isAcceptableOrUnknown(data['minute']!, _minuteMeta),
      );
    } else if (isInserting) {
      context.missing(_minuteMeta);
    }
    if (data.containsKey('weekdays_csv')) {
      context.handle(
        _weekdaysCsvMeta,
        weekdaysCsv.isAcceptableOrUnknown(
          data['weekdays_csv']!,
          _weekdaysCsvMeta,
        ),
      );
    }
    if (data.containsKey('reason')) {
      context.handle(
        _reasonMeta,
        reason.isAcceptableOrUnknown(data['reason']!, _reasonMeta),
      );
    } else if (isInserting) {
      context.missing(_reasonMeta);
    }
    if (data.containsKey('reference_label')) {
      context.handle(
        _referenceLabelMeta,
        referenceLabel.isAcceptableOrUnknown(
          data['reference_label']!,
          _referenceLabelMeta,
        ),
      );
    } else if (isInserting) {
      context.missing(_referenceLabelMeta);
    }
    if (data.containsKey('trigger_at_ms')) {
      context.handle(
        _triggerAtMsMeta,
        triggerAtMs.isAcceptableOrUnknown(
          data['trigger_at_ms']!,
          _triggerAtMsMeta,
        ),
      );
    } else if (isInserting) {
      context.missing(_triggerAtMsMeta);
    }
    if (data.containsKey('lock_at_ms')) {
      context.handle(
        _lockAtMsMeta,
        lockAtMs.isAcceptableOrUnknown(data['lock_at_ms']!, _lockAtMsMeta),
      );
    } else if (isInserting) {
      context.missing(_lockAtMsMeta);
    }
    if (data.containsKey('lock_kind')) {
      context.handle(
        _lockKindMeta,
        lockKind.isAcceptableOrUnknown(data['lock_kind']!, _lockKindMeta),
      );
    } else if (isInserting) {
      context.missing(_lockKindMeta);
    }
    if (data.containsKey('state')) {
      context.handle(
        _stateMeta,
        state.isAcceptableOrUnknown(data['state']!, _stateMeta),
      );
    }
    if (data.containsKey('sky_fallback_delay_minutes')) {
      context.handle(
        _skyFallbackDelayMinutesMeta,
        skyFallbackDelayMinutes.isAcceptableOrUnknown(
          data['sky_fallback_delay_minutes']!,
          _skyFallbackDelayMinutesMeta,
        ),
      );
    }
    if (data.containsKey('mission_plan_json')) {
      context.handle(
        _missionPlanJsonMeta,
        missionPlanJson.isAcceptableOrUnknown(
          data['mission_plan_json']!,
          _missionPlanJsonMeta,
        ),
      );
    }
    if (data.containsKey('sound_plan_json')) {
      context.handle(
        _soundPlanJsonMeta,
        soundPlanJson.isAcceptableOrUnknown(
          data['sound_plan_json']!,
          _soundPlanJsonMeta,
        ),
      );
    }
    if (data.containsKey('enabled')) {
      context.handle(
        _enabledMeta,
        enabled.isAcceptableOrUnknown(data['enabled']!, _enabledMeta),
      );
    }
    if (data.containsKey('created_at')) {
      context.handle(
        _createdAtMeta,
        createdAt.isAcceptableOrUnknown(data['created_at']!, _createdAtMeta),
      );
    }
    return context;
  }

  @override
  Set<GeneratedColumn> get $primaryKey => {id};
  @override
  Alarm map(Map<String, dynamic> data, {String? tablePrefix}) {
    final effectivePrefix = tablePrefix != null ? '$tablePrefix.' : '';
    return Alarm(
      id: attachedDatabase.typeMapping.read(
        DriftSqlType.string,
        data['${effectivePrefix}id'],
      )!,
      hour: attachedDatabase.typeMapping.read(
        DriftSqlType.int,
        data['${effectivePrefix}hour'],
      )!,
      minute: attachedDatabase.typeMapping.read(
        DriftSqlType.int,
        data['${effectivePrefix}minute'],
      )!,
      weekdaysCsv: attachedDatabase.typeMapping.read(
        DriftSqlType.string,
        data['${effectivePrefix}weekdays_csv'],
      )!,
      reason: attachedDatabase.typeMapping.read(
        DriftSqlType.string,
        data['${effectivePrefix}reason'],
      )!,
      referenceLabel: attachedDatabase.typeMapping.read(
        DriftSqlType.string,
        data['${effectivePrefix}reference_label'],
      )!,
      triggerAtMs: attachedDatabase.typeMapping.read(
        DriftSqlType.int,
        data['${effectivePrefix}trigger_at_ms'],
      )!,
      lockAtMs: attachedDatabase.typeMapping.read(
        DriftSqlType.int,
        data['${effectivePrefix}lock_at_ms'],
      )!,
      lockKind: attachedDatabase.typeMapping.read(
        DriftSqlType.string,
        data['${effectivePrefix}lock_kind'],
      )!,
      state: attachedDatabase.typeMapping.read(
        DriftSqlType.string,
        data['${effectivePrefix}state'],
      )!,
      skyFallbackDelayMinutes: attachedDatabase.typeMapping.read(
        DriftSqlType.int,
        data['${effectivePrefix}sky_fallback_delay_minutes'],
      )!,
      missionPlanJson: attachedDatabase.typeMapping.read(
        DriftSqlType.string,
        data['${effectivePrefix}mission_plan_json'],
      )!,
      soundPlanJson: attachedDatabase.typeMapping.read(
        DriftSqlType.string,
        data['${effectivePrefix}sound_plan_json'],
      )!,
      enabled: attachedDatabase.typeMapping.read(
        DriftSqlType.bool,
        data['${effectivePrefix}enabled'],
      )!,
      createdAt: attachedDatabase.typeMapping.read(
        DriftSqlType.dateTime,
        data['${effectivePrefix}created_at'],
      )!,
    );
  }

  @override
  $AlarmsTable createAlias(String alias) {
    return $AlarmsTable(attachedDatabase, alias);
  }
}

class Alarm extends DataClass implements Insertable<Alarm> {
  final String id;
  final int hour;
  final int minute;
  final String weekdaysCsv;
  final String reason;
  final String referenceLabel;
  final int triggerAtMs;
  final int lockAtMs;
  final String lockKind;
  final String state;
  final int skyFallbackDelayMinutes;
  final String missionPlanJson;
  final String soundPlanJson;
  final bool enabled;
  final DateTime createdAt;
  const Alarm({
    required this.id,
    required this.hour,
    required this.minute,
    required this.weekdaysCsv,
    required this.reason,
    required this.referenceLabel,
    required this.triggerAtMs,
    required this.lockAtMs,
    required this.lockKind,
    required this.state,
    required this.skyFallbackDelayMinutes,
    required this.missionPlanJson,
    required this.soundPlanJson,
    required this.enabled,
    required this.createdAt,
  });
  @override
  Map<String, Expression> toColumns(bool nullToAbsent) {
    final map = <String, Expression>{};
    map['id'] = Variable<String>(id);
    map['hour'] = Variable<int>(hour);
    map['minute'] = Variable<int>(minute);
    map['weekdays_csv'] = Variable<String>(weekdaysCsv);
    map['reason'] = Variable<String>(reason);
    map['reference_label'] = Variable<String>(referenceLabel);
    map['trigger_at_ms'] = Variable<int>(triggerAtMs);
    map['lock_at_ms'] = Variable<int>(lockAtMs);
    map['lock_kind'] = Variable<String>(lockKind);
    map['state'] = Variable<String>(state);
    map['sky_fallback_delay_minutes'] = Variable<int>(skyFallbackDelayMinutes);
    map['mission_plan_json'] = Variable<String>(missionPlanJson);
    map['sound_plan_json'] = Variable<String>(soundPlanJson);
    map['enabled'] = Variable<bool>(enabled);
    map['created_at'] = Variable<DateTime>(createdAt);
    return map;
  }

  AlarmsCompanion toCompanion(bool nullToAbsent) {
    return AlarmsCompanion(
      id: Value(id),
      hour: Value(hour),
      minute: Value(minute),
      weekdaysCsv: Value(weekdaysCsv),
      reason: Value(reason),
      referenceLabel: Value(referenceLabel),
      triggerAtMs: Value(triggerAtMs),
      lockAtMs: Value(lockAtMs),
      lockKind: Value(lockKind),
      state: Value(state),
      skyFallbackDelayMinutes: Value(skyFallbackDelayMinutes),
      missionPlanJson: Value(missionPlanJson),
      soundPlanJson: Value(soundPlanJson),
      enabled: Value(enabled),
      createdAt: Value(createdAt),
    );
  }

  factory Alarm.fromJson(
    Map<String, dynamic> json, {
    ValueSerializer? serializer,
  }) {
    serializer ??= driftRuntimeOptions.defaultSerializer;
    return Alarm(
      id: serializer.fromJson<String>(json['id']),
      hour: serializer.fromJson<int>(json['hour']),
      minute: serializer.fromJson<int>(json['minute']),
      weekdaysCsv: serializer.fromJson<String>(json['weekdaysCsv']),
      reason: serializer.fromJson<String>(json['reason']),
      referenceLabel: serializer.fromJson<String>(json['referenceLabel']),
      triggerAtMs: serializer.fromJson<int>(json['triggerAtMs']),
      lockAtMs: serializer.fromJson<int>(json['lockAtMs']),
      lockKind: serializer.fromJson<String>(json['lockKind']),
      state: serializer.fromJson<String>(json['state']),
      skyFallbackDelayMinutes: serializer.fromJson<int>(
        json['skyFallbackDelayMinutes'],
      ),
      missionPlanJson: serializer.fromJson<String>(json['missionPlanJson']),
      soundPlanJson: serializer.fromJson<String>(json['soundPlanJson']),
      enabled: serializer.fromJson<bool>(json['enabled']),
      createdAt: serializer.fromJson<DateTime>(json['createdAt']),
    );
  }
  @override
  Map<String, dynamic> toJson({ValueSerializer? serializer}) {
    serializer ??= driftRuntimeOptions.defaultSerializer;
    return <String, dynamic>{
      'id': serializer.toJson<String>(id),
      'hour': serializer.toJson<int>(hour),
      'minute': serializer.toJson<int>(minute),
      'weekdaysCsv': serializer.toJson<String>(weekdaysCsv),
      'reason': serializer.toJson<String>(reason),
      'referenceLabel': serializer.toJson<String>(referenceLabel),
      'triggerAtMs': serializer.toJson<int>(triggerAtMs),
      'lockAtMs': serializer.toJson<int>(lockAtMs),
      'lockKind': serializer.toJson<String>(lockKind),
      'state': serializer.toJson<String>(state),
      'skyFallbackDelayMinutes': serializer.toJson<int>(
        skyFallbackDelayMinutes,
      ),
      'missionPlanJson': serializer.toJson<String>(missionPlanJson),
      'soundPlanJson': serializer.toJson<String>(soundPlanJson),
      'enabled': serializer.toJson<bool>(enabled),
      'createdAt': serializer.toJson<DateTime>(createdAt),
    };
  }

  Alarm copyWith({
    String? id,
    int? hour,
    int? minute,
    String? weekdaysCsv,
    String? reason,
    String? referenceLabel,
    int? triggerAtMs,
    int? lockAtMs,
    String? lockKind,
    String? state,
    int? skyFallbackDelayMinutes,
    String? missionPlanJson,
    String? soundPlanJson,
    bool? enabled,
    DateTime? createdAt,
  }) => Alarm(
    id: id ?? this.id,
    hour: hour ?? this.hour,
    minute: minute ?? this.minute,
    weekdaysCsv: weekdaysCsv ?? this.weekdaysCsv,
    reason: reason ?? this.reason,
    referenceLabel: referenceLabel ?? this.referenceLabel,
    triggerAtMs: triggerAtMs ?? this.triggerAtMs,
    lockAtMs: lockAtMs ?? this.lockAtMs,
    lockKind: lockKind ?? this.lockKind,
    state: state ?? this.state,
    skyFallbackDelayMinutes:
        skyFallbackDelayMinutes ?? this.skyFallbackDelayMinutes,
    missionPlanJson: missionPlanJson ?? this.missionPlanJson,
    soundPlanJson: soundPlanJson ?? this.soundPlanJson,
    enabled: enabled ?? this.enabled,
    createdAt: createdAt ?? this.createdAt,
  );
  Alarm copyWithCompanion(AlarmsCompanion data) {
    return Alarm(
      id: data.id.present ? data.id.value : this.id,
      hour: data.hour.present ? data.hour.value : this.hour,
      minute: data.minute.present ? data.minute.value : this.minute,
      weekdaysCsv: data.weekdaysCsv.present
          ? data.weekdaysCsv.value
          : this.weekdaysCsv,
      reason: data.reason.present ? data.reason.value : this.reason,
      referenceLabel: data.referenceLabel.present
          ? data.referenceLabel.value
          : this.referenceLabel,
      triggerAtMs: data.triggerAtMs.present
          ? data.triggerAtMs.value
          : this.triggerAtMs,
      lockAtMs: data.lockAtMs.present ? data.lockAtMs.value : this.lockAtMs,
      lockKind: data.lockKind.present ? data.lockKind.value : this.lockKind,
      state: data.state.present ? data.state.value : this.state,
      skyFallbackDelayMinutes: data.skyFallbackDelayMinutes.present
          ? data.skyFallbackDelayMinutes.value
          : this.skyFallbackDelayMinutes,
      missionPlanJson: data.missionPlanJson.present
          ? data.missionPlanJson.value
          : this.missionPlanJson,
      soundPlanJson: data.soundPlanJson.present
          ? data.soundPlanJson.value
          : this.soundPlanJson,
      enabled: data.enabled.present ? data.enabled.value : this.enabled,
      createdAt: data.createdAt.present ? data.createdAt.value : this.createdAt,
    );
  }

  @override
  String toString() {
    return (StringBuffer('Alarm(')
          ..write('id: $id, ')
          ..write('hour: $hour, ')
          ..write('minute: $minute, ')
          ..write('weekdaysCsv: $weekdaysCsv, ')
          ..write('reason: $reason, ')
          ..write('referenceLabel: $referenceLabel, ')
          ..write('triggerAtMs: $triggerAtMs, ')
          ..write('lockAtMs: $lockAtMs, ')
          ..write('lockKind: $lockKind, ')
          ..write('state: $state, ')
          ..write('skyFallbackDelayMinutes: $skyFallbackDelayMinutes, ')
          ..write('missionPlanJson: $missionPlanJson, ')
          ..write('soundPlanJson: $soundPlanJson, ')
          ..write('enabled: $enabled, ')
          ..write('createdAt: $createdAt')
          ..write(')'))
        .toString();
  }

  @override
  int get hashCode => Object.hash(
    id,
    hour,
    minute,
    weekdaysCsv,
    reason,
    referenceLabel,
    triggerAtMs,
    lockAtMs,
    lockKind,
    state,
    skyFallbackDelayMinutes,
    missionPlanJson,
    soundPlanJson,
    enabled,
    createdAt,
  );
  @override
  bool operator ==(Object other) =>
      identical(this, other) ||
      (other is Alarm &&
          other.id == this.id &&
          other.hour == this.hour &&
          other.minute == this.minute &&
          other.weekdaysCsv == this.weekdaysCsv &&
          other.reason == this.reason &&
          other.referenceLabel == this.referenceLabel &&
          other.triggerAtMs == this.triggerAtMs &&
          other.lockAtMs == this.lockAtMs &&
          other.lockKind == this.lockKind &&
          other.state == this.state &&
          other.skyFallbackDelayMinutes == this.skyFallbackDelayMinutes &&
          other.missionPlanJson == this.missionPlanJson &&
          other.soundPlanJson == this.soundPlanJson &&
          other.enabled == this.enabled &&
          other.createdAt == this.createdAt);
}

class AlarmsCompanion extends UpdateCompanion<Alarm> {
  final Value<String> id;
  final Value<int> hour;
  final Value<int> minute;
  final Value<String> weekdaysCsv;
  final Value<String> reason;
  final Value<String> referenceLabel;
  final Value<int> triggerAtMs;
  final Value<int> lockAtMs;
  final Value<String> lockKind;
  final Value<String> state;
  final Value<int> skyFallbackDelayMinutes;
  final Value<String> missionPlanJson;
  final Value<String> soundPlanJson;
  final Value<bool> enabled;
  final Value<DateTime> createdAt;
  final Value<int> rowid;
  const AlarmsCompanion({
    this.id = const Value.absent(),
    this.hour = const Value.absent(),
    this.minute = const Value.absent(),
    this.weekdaysCsv = const Value.absent(),
    this.reason = const Value.absent(),
    this.referenceLabel = const Value.absent(),
    this.triggerAtMs = const Value.absent(),
    this.lockAtMs = const Value.absent(),
    this.lockKind = const Value.absent(),
    this.state = const Value.absent(),
    this.skyFallbackDelayMinutes = const Value.absent(),
    this.missionPlanJson = const Value.absent(),
    this.soundPlanJson = const Value.absent(),
    this.enabled = const Value.absent(),
    this.createdAt = const Value.absent(),
    this.rowid = const Value.absent(),
  });
  AlarmsCompanion.insert({
    required String id,
    required int hour,
    required int minute,
    this.weekdaysCsv = const Value.absent(),
    required String reason,
    required String referenceLabel,
    required int triggerAtMs,
    required int lockAtMs,
    required String lockKind,
    this.state = const Value.absent(),
    this.skyFallbackDelayMinutes = const Value.absent(),
    this.missionPlanJson = const Value.absent(),
    this.soundPlanJson = const Value.absent(),
    this.enabled = const Value.absent(),
    this.createdAt = const Value.absent(),
    this.rowid = const Value.absent(),
  }) : id = Value(id),
       hour = Value(hour),
       minute = Value(minute),
       reason = Value(reason),
       referenceLabel = Value(referenceLabel),
       triggerAtMs = Value(triggerAtMs),
       lockAtMs = Value(lockAtMs),
       lockKind = Value(lockKind);
  static Insertable<Alarm> custom({
    Expression<String>? id,
    Expression<int>? hour,
    Expression<int>? minute,
    Expression<String>? weekdaysCsv,
    Expression<String>? reason,
    Expression<String>? referenceLabel,
    Expression<int>? triggerAtMs,
    Expression<int>? lockAtMs,
    Expression<String>? lockKind,
    Expression<String>? state,
    Expression<int>? skyFallbackDelayMinutes,
    Expression<String>? missionPlanJson,
    Expression<String>? soundPlanJson,
    Expression<bool>? enabled,
    Expression<DateTime>? createdAt,
    Expression<int>? rowid,
  }) {
    return RawValuesInsertable({
      if (id != null) 'id': id,
      if (hour != null) 'hour': hour,
      if (minute != null) 'minute': minute,
      if (weekdaysCsv != null) 'weekdays_csv': weekdaysCsv,
      if (reason != null) 'reason': reason,
      if (referenceLabel != null) 'reference_label': referenceLabel,
      if (triggerAtMs != null) 'trigger_at_ms': triggerAtMs,
      if (lockAtMs != null) 'lock_at_ms': lockAtMs,
      if (lockKind != null) 'lock_kind': lockKind,
      if (state != null) 'state': state,
      if (skyFallbackDelayMinutes != null)
        'sky_fallback_delay_minutes': skyFallbackDelayMinutes,
      if (missionPlanJson != null) 'mission_plan_json': missionPlanJson,
      if (soundPlanJson != null) 'sound_plan_json': soundPlanJson,
      if (enabled != null) 'enabled': enabled,
      if (createdAt != null) 'created_at': createdAt,
      if (rowid != null) 'rowid': rowid,
    });
  }

  AlarmsCompanion copyWith({
    Value<String>? id,
    Value<int>? hour,
    Value<int>? minute,
    Value<String>? weekdaysCsv,
    Value<String>? reason,
    Value<String>? referenceLabel,
    Value<int>? triggerAtMs,
    Value<int>? lockAtMs,
    Value<String>? lockKind,
    Value<String>? state,
    Value<int>? skyFallbackDelayMinutes,
    Value<String>? missionPlanJson,
    Value<String>? soundPlanJson,
    Value<bool>? enabled,
    Value<DateTime>? createdAt,
    Value<int>? rowid,
  }) {
    return AlarmsCompanion(
      id: id ?? this.id,
      hour: hour ?? this.hour,
      minute: minute ?? this.minute,
      weekdaysCsv: weekdaysCsv ?? this.weekdaysCsv,
      reason: reason ?? this.reason,
      referenceLabel: referenceLabel ?? this.referenceLabel,
      triggerAtMs: triggerAtMs ?? this.triggerAtMs,
      lockAtMs: lockAtMs ?? this.lockAtMs,
      lockKind: lockKind ?? this.lockKind,
      state: state ?? this.state,
      skyFallbackDelayMinutes:
          skyFallbackDelayMinutes ?? this.skyFallbackDelayMinutes,
      missionPlanJson: missionPlanJson ?? this.missionPlanJson,
      soundPlanJson: soundPlanJson ?? this.soundPlanJson,
      enabled: enabled ?? this.enabled,
      createdAt: createdAt ?? this.createdAt,
      rowid: rowid ?? this.rowid,
    );
  }

  @override
  Map<String, Expression> toColumns(bool nullToAbsent) {
    final map = <String, Expression>{};
    if (id.present) {
      map['id'] = Variable<String>(id.value);
    }
    if (hour.present) {
      map['hour'] = Variable<int>(hour.value);
    }
    if (minute.present) {
      map['minute'] = Variable<int>(minute.value);
    }
    if (weekdaysCsv.present) {
      map['weekdays_csv'] = Variable<String>(weekdaysCsv.value);
    }
    if (reason.present) {
      map['reason'] = Variable<String>(reason.value);
    }
    if (referenceLabel.present) {
      map['reference_label'] = Variable<String>(referenceLabel.value);
    }
    if (triggerAtMs.present) {
      map['trigger_at_ms'] = Variable<int>(triggerAtMs.value);
    }
    if (lockAtMs.present) {
      map['lock_at_ms'] = Variable<int>(lockAtMs.value);
    }
    if (lockKind.present) {
      map['lock_kind'] = Variable<String>(lockKind.value);
    }
    if (state.present) {
      map['state'] = Variable<String>(state.value);
    }
    if (skyFallbackDelayMinutes.present) {
      map['sky_fallback_delay_minutes'] = Variable<int>(
        skyFallbackDelayMinutes.value,
      );
    }
    if (missionPlanJson.present) {
      map['mission_plan_json'] = Variable<String>(missionPlanJson.value);
    }
    if (soundPlanJson.present) {
      map['sound_plan_json'] = Variable<String>(soundPlanJson.value);
    }
    if (enabled.present) {
      map['enabled'] = Variable<bool>(enabled.value);
    }
    if (createdAt.present) {
      map['created_at'] = Variable<DateTime>(createdAt.value);
    }
    if (rowid.present) {
      map['rowid'] = Variable<int>(rowid.value);
    }
    return map;
  }

  @override
  String toString() {
    return (StringBuffer('AlarmsCompanion(')
          ..write('id: $id, ')
          ..write('hour: $hour, ')
          ..write('minute: $minute, ')
          ..write('weekdaysCsv: $weekdaysCsv, ')
          ..write('reason: $reason, ')
          ..write('referenceLabel: $referenceLabel, ')
          ..write('triggerAtMs: $triggerAtMs, ')
          ..write('lockAtMs: $lockAtMs, ')
          ..write('lockKind: $lockKind, ')
          ..write('state: $state, ')
          ..write('skyFallbackDelayMinutes: $skyFallbackDelayMinutes, ')
          ..write('missionPlanJson: $missionPlanJson, ')
          ..write('soundPlanJson: $soundPlanJson, ')
          ..write('enabled: $enabled, ')
          ..write('createdAt: $createdAt, ')
          ..write('rowid: $rowid')
          ..write(')'))
        .toString();
  }
}

class $AlarmRunsTable extends AlarmRuns
    with TableInfo<$AlarmRunsTable, AlarmRun> {
  @override
  final GeneratedDatabase attachedDatabase;
  final String? _alias;
  $AlarmRunsTable(this.attachedDatabase, [this._alias]);
  static const VerificationMeta _idMeta = const VerificationMeta('id');
  @override
  late final GeneratedColumn<int> id = GeneratedColumn<int>(
    'id',
    aliasedName,
    false,
    hasAutoIncrement: true,
    type: DriftSqlType.int,
    requiredDuringInsert: false,
    defaultConstraints: GeneratedColumn.constraintIsAlways(
      'PRIMARY KEY AUTOINCREMENT',
    ),
  );
  static const VerificationMeta _alarmIdMeta = const VerificationMeta(
    'alarmId',
  );
  @override
  late final GeneratedColumn<String> alarmId = GeneratedColumn<String>(
    'alarm_id',
    aliasedName,
    false,
    type: DriftSqlType.string,
    requiredDuringInsert: true,
  );
  static const VerificationMeta _scheduledAtMsMeta = const VerificationMeta(
    'scheduledAtMs',
  );
  @override
  late final GeneratedColumn<int> scheduledAtMs = GeneratedColumn<int>(
    'scheduled_at_ms',
    aliasedName,
    false,
    type: DriftSqlType.int,
    requiredDuringInsert: true,
  );
  static const VerificationMeta _startedAtMsMeta = const VerificationMeta(
    'startedAtMs',
  );
  @override
  late final GeneratedColumn<int> startedAtMs = GeneratedColumn<int>(
    'started_at_ms',
    aliasedName,
    false,
    type: DriftSqlType.int,
    requiredDuringInsert: true,
  );
  static const VerificationMeta _durationSecondsMeta = const VerificationMeta(
    'durationSeconds',
  );
  @override
  late final GeneratedColumn<int> durationSeconds = GeneratedColumn<int>(
    'duration_seconds',
    aliasedName,
    false,
    type: DriftSqlType.int,
    requiredDuringInsert: true,
  );
  static const VerificationMeta _resultMeta = const VerificationMeta('result');
  @override
  late final GeneratedColumn<String> result = GeneratedColumn<String>(
    'result',
    aliasedName,
    false,
    type: DriftSqlType.string,
    requiredDuringInsert: true,
  );
  static const VerificationMeta _attemptsMeta = const VerificationMeta(
    'attempts',
  );
  @override
  late final GeneratedColumn<int> attempts = GeneratedColumn<int>(
    'attempts',
    aliasedName,
    false,
    type: DriftSqlType.int,
    requiredDuringInsert: false,
    defaultValue: const Constant(1),
  );
  static const VerificationMeta _overrideReasonMeta = const VerificationMeta(
    'overrideReason',
  );
  @override
  late final GeneratedColumn<String> overrideReason = GeneratedColumn<String>(
    'override_reason',
    aliasedName,
    true,
    type: DriftSqlType.string,
    requiredDuringInsert: false,
  );
  @override
  List<GeneratedColumn> get $columns => [
    id,
    alarmId,
    scheduledAtMs,
    startedAtMs,
    durationSeconds,
    result,
    attempts,
    overrideReason,
  ];
  @override
  String get aliasedName => _alias ?? actualTableName;
  @override
  String get actualTableName => $name;
  static const String $name = 'alarm_runs';
  @override
  VerificationContext validateIntegrity(
    Insertable<AlarmRun> instance, {
    bool isInserting = false,
  }) {
    final context = VerificationContext();
    final data = instance.toColumns(true);
    if (data.containsKey('id')) {
      context.handle(_idMeta, id.isAcceptableOrUnknown(data['id']!, _idMeta));
    }
    if (data.containsKey('alarm_id')) {
      context.handle(
        _alarmIdMeta,
        alarmId.isAcceptableOrUnknown(data['alarm_id']!, _alarmIdMeta),
      );
    } else if (isInserting) {
      context.missing(_alarmIdMeta);
    }
    if (data.containsKey('scheduled_at_ms')) {
      context.handle(
        _scheduledAtMsMeta,
        scheduledAtMs.isAcceptableOrUnknown(
          data['scheduled_at_ms']!,
          _scheduledAtMsMeta,
        ),
      );
    } else if (isInserting) {
      context.missing(_scheduledAtMsMeta);
    }
    if (data.containsKey('started_at_ms')) {
      context.handle(
        _startedAtMsMeta,
        startedAtMs.isAcceptableOrUnknown(
          data['started_at_ms']!,
          _startedAtMsMeta,
        ),
      );
    } else if (isInserting) {
      context.missing(_startedAtMsMeta);
    }
    if (data.containsKey('duration_seconds')) {
      context.handle(
        _durationSecondsMeta,
        durationSeconds.isAcceptableOrUnknown(
          data['duration_seconds']!,
          _durationSecondsMeta,
        ),
      );
    } else if (isInserting) {
      context.missing(_durationSecondsMeta);
    }
    if (data.containsKey('result')) {
      context.handle(
        _resultMeta,
        result.isAcceptableOrUnknown(data['result']!, _resultMeta),
      );
    } else if (isInserting) {
      context.missing(_resultMeta);
    }
    if (data.containsKey('attempts')) {
      context.handle(
        _attemptsMeta,
        attempts.isAcceptableOrUnknown(data['attempts']!, _attemptsMeta),
      );
    }
    if (data.containsKey('override_reason')) {
      context.handle(
        _overrideReasonMeta,
        overrideReason.isAcceptableOrUnknown(
          data['override_reason']!,
          _overrideReasonMeta,
        ),
      );
    }
    return context;
  }

  @override
  Set<GeneratedColumn> get $primaryKey => {id};
  @override
  AlarmRun map(Map<String, dynamic> data, {String? tablePrefix}) {
    final effectivePrefix = tablePrefix != null ? '$tablePrefix.' : '';
    return AlarmRun(
      id: attachedDatabase.typeMapping.read(
        DriftSqlType.int,
        data['${effectivePrefix}id'],
      )!,
      alarmId: attachedDatabase.typeMapping.read(
        DriftSqlType.string,
        data['${effectivePrefix}alarm_id'],
      )!,
      scheduledAtMs: attachedDatabase.typeMapping.read(
        DriftSqlType.int,
        data['${effectivePrefix}scheduled_at_ms'],
      )!,
      startedAtMs: attachedDatabase.typeMapping.read(
        DriftSqlType.int,
        data['${effectivePrefix}started_at_ms'],
      )!,
      durationSeconds: attachedDatabase.typeMapping.read(
        DriftSqlType.int,
        data['${effectivePrefix}duration_seconds'],
      )!,
      result: attachedDatabase.typeMapping.read(
        DriftSqlType.string,
        data['${effectivePrefix}result'],
      )!,
      attempts: attachedDatabase.typeMapping.read(
        DriftSqlType.int,
        data['${effectivePrefix}attempts'],
      )!,
      overrideReason: attachedDatabase.typeMapping.read(
        DriftSqlType.string,
        data['${effectivePrefix}override_reason'],
      ),
    );
  }

  @override
  $AlarmRunsTable createAlias(String alias) {
    return $AlarmRunsTable(attachedDatabase, alias);
  }
}

class AlarmRun extends DataClass implements Insertable<AlarmRun> {
  final int id;
  final String alarmId;
  final int scheduledAtMs;
  final int startedAtMs;
  final int durationSeconds;
  final String result;
  final int attempts;
  final String? overrideReason;
  const AlarmRun({
    required this.id,
    required this.alarmId,
    required this.scheduledAtMs,
    required this.startedAtMs,
    required this.durationSeconds,
    required this.result,
    required this.attempts,
    this.overrideReason,
  });
  @override
  Map<String, Expression> toColumns(bool nullToAbsent) {
    final map = <String, Expression>{};
    map['id'] = Variable<int>(id);
    map['alarm_id'] = Variable<String>(alarmId);
    map['scheduled_at_ms'] = Variable<int>(scheduledAtMs);
    map['started_at_ms'] = Variable<int>(startedAtMs);
    map['duration_seconds'] = Variable<int>(durationSeconds);
    map['result'] = Variable<String>(result);
    map['attempts'] = Variable<int>(attempts);
    if (!nullToAbsent || overrideReason != null) {
      map['override_reason'] = Variable<String>(overrideReason);
    }
    return map;
  }

  AlarmRunsCompanion toCompanion(bool nullToAbsent) {
    return AlarmRunsCompanion(
      id: Value(id),
      alarmId: Value(alarmId),
      scheduledAtMs: Value(scheduledAtMs),
      startedAtMs: Value(startedAtMs),
      durationSeconds: Value(durationSeconds),
      result: Value(result),
      attempts: Value(attempts),
      overrideReason: overrideReason == null && nullToAbsent
          ? const Value.absent()
          : Value(overrideReason),
    );
  }

  factory AlarmRun.fromJson(
    Map<String, dynamic> json, {
    ValueSerializer? serializer,
  }) {
    serializer ??= driftRuntimeOptions.defaultSerializer;
    return AlarmRun(
      id: serializer.fromJson<int>(json['id']),
      alarmId: serializer.fromJson<String>(json['alarmId']),
      scheduledAtMs: serializer.fromJson<int>(json['scheduledAtMs']),
      startedAtMs: serializer.fromJson<int>(json['startedAtMs']),
      durationSeconds: serializer.fromJson<int>(json['durationSeconds']),
      result: serializer.fromJson<String>(json['result']),
      attempts: serializer.fromJson<int>(json['attempts']),
      overrideReason: serializer.fromJson<String?>(json['overrideReason']),
    );
  }
  @override
  Map<String, dynamic> toJson({ValueSerializer? serializer}) {
    serializer ??= driftRuntimeOptions.defaultSerializer;
    return <String, dynamic>{
      'id': serializer.toJson<int>(id),
      'alarmId': serializer.toJson<String>(alarmId),
      'scheduledAtMs': serializer.toJson<int>(scheduledAtMs),
      'startedAtMs': serializer.toJson<int>(startedAtMs),
      'durationSeconds': serializer.toJson<int>(durationSeconds),
      'result': serializer.toJson<String>(result),
      'attempts': serializer.toJson<int>(attempts),
      'overrideReason': serializer.toJson<String?>(overrideReason),
    };
  }

  AlarmRun copyWith({
    int? id,
    String? alarmId,
    int? scheduledAtMs,
    int? startedAtMs,
    int? durationSeconds,
    String? result,
    int? attempts,
    Value<String?> overrideReason = const Value.absent(),
  }) => AlarmRun(
    id: id ?? this.id,
    alarmId: alarmId ?? this.alarmId,
    scheduledAtMs: scheduledAtMs ?? this.scheduledAtMs,
    startedAtMs: startedAtMs ?? this.startedAtMs,
    durationSeconds: durationSeconds ?? this.durationSeconds,
    result: result ?? this.result,
    attempts: attempts ?? this.attempts,
    overrideReason: overrideReason.present
        ? overrideReason.value
        : this.overrideReason,
  );
  AlarmRun copyWithCompanion(AlarmRunsCompanion data) {
    return AlarmRun(
      id: data.id.present ? data.id.value : this.id,
      alarmId: data.alarmId.present ? data.alarmId.value : this.alarmId,
      scheduledAtMs: data.scheduledAtMs.present
          ? data.scheduledAtMs.value
          : this.scheduledAtMs,
      startedAtMs: data.startedAtMs.present
          ? data.startedAtMs.value
          : this.startedAtMs,
      durationSeconds: data.durationSeconds.present
          ? data.durationSeconds.value
          : this.durationSeconds,
      result: data.result.present ? data.result.value : this.result,
      attempts: data.attempts.present ? data.attempts.value : this.attempts,
      overrideReason: data.overrideReason.present
          ? data.overrideReason.value
          : this.overrideReason,
    );
  }

  @override
  String toString() {
    return (StringBuffer('AlarmRun(')
          ..write('id: $id, ')
          ..write('alarmId: $alarmId, ')
          ..write('scheduledAtMs: $scheduledAtMs, ')
          ..write('startedAtMs: $startedAtMs, ')
          ..write('durationSeconds: $durationSeconds, ')
          ..write('result: $result, ')
          ..write('attempts: $attempts, ')
          ..write('overrideReason: $overrideReason')
          ..write(')'))
        .toString();
  }

  @override
  int get hashCode => Object.hash(
    id,
    alarmId,
    scheduledAtMs,
    startedAtMs,
    durationSeconds,
    result,
    attempts,
    overrideReason,
  );
  @override
  bool operator ==(Object other) =>
      identical(this, other) ||
      (other is AlarmRun &&
          other.id == this.id &&
          other.alarmId == this.alarmId &&
          other.scheduledAtMs == this.scheduledAtMs &&
          other.startedAtMs == this.startedAtMs &&
          other.durationSeconds == this.durationSeconds &&
          other.result == this.result &&
          other.attempts == this.attempts &&
          other.overrideReason == this.overrideReason);
}

class AlarmRunsCompanion extends UpdateCompanion<AlarmRun> {
  final Value<int> id;
  final Value<String> alarmId;
  final Value<int> scheduledAtMs;
  final Value<int> startedAtMs;
  final Value<int> durationSeconds;
  final Value<String> result;
  final Value<int> attempts;
  final Value<String?> overrideReason;
  const AlarmRunsCompanion({
    this.id = const Value.absent(),
    this.alarmId = const Value.absent(),
    this.scheduledAtMs = const Value.absent(),
    this.startedAtMs = const Value.absent(),
    this.durationSeconds = const Value.absent(),
    this.result = const Value.absent(),
    this.attempts = const Value.absent(),
    this.overrideReason = const Value.absent(),
  });
  AlarmRunsCompanion.insert({
    this.id = const Value.absent(),
    required String alarmId,
    required int scheduledAtMs,
    required int startedAtMs,
    required int durationSeconds,
    required String result,
    this.attempts = const Value.absent(),
    this.overrideReason = const Value.absent(),
  }) : alarmId = Value(alarmId),
       scheduledAtMs = Value(scheduledAtMs),
       startedAtMs = Value(startedAtMs),
       durationSeconds = Value(durationSeconds),
       result = Value(result);
  static Insertable<AlarmRun> custom({
    Expression<int>? id,
    Expression<String>? alarmId,
    Expression<int>? scheduledAtMs,
    Expression<int>? startedAtMs,
    Expression<int>? durationSeconds,
    Expression<String>? result,
    Expression<int>? attempts,
    Expression<String>? overrideReason,
  }) {
    return RawValuesInsertable({
      if (id != null) 'id': id,
      if (alarmId != null) 'alarm_id': alarmId,
      if (scheduledAtMs != null) 'scheduled_at_ms': scheduledAtMs,
      if (startedAtMs != null) 'started_at_ms': startedAtMs,
      if (durationSeconds != null) 'duration_seconds': durationSeconds,
      if (result != null) 'result': result,
      if (attempts != null) 'attempts': attempts,
      if (overrideReason != null) 'override_reason': overrideReason,
    });
  }

  AlarmRunsCompanion copyWith({
    Value<int>? id,
    Value<String>? alarmId,
    Value<int>? scheduledAtMs,
    Value<int>? startedAtMs,
    Value<int>? durationSeconds,
    Value<String>? result,
    Value<int>? attempts,
    Value<String?>? overrideReason,
  }) {
    return AlarmRunsCompanion(
      id: id ?? this.id,
      alarmId: alarmId ?? this.alarmId,
      scheduledAtMs: scheduledAtMs ?? this.scheduledAtMs,
      startedAtMs: startedAtMs ?? this.startedAtMs,
      durationSeconds: durationSeconds ?? this.durationSeconds,
      result: result ?? this.result,
      attempts: attempts ?? this.attempts,
      overrideReason: overrideReason ?? this.overrideReason,
    );
  }

  @override
  Map<String, Expression> toColumns(bool nullToAbsent) {
    final map = <String, Expression>{};
    if (id.present) {
      map['id'] = Variable<int>(id.value);
    }
    if (alarmId.present) {
      map['alarm_id'] = Variable<String>(alarmId.value);
    }
    if (scheduledAtMs.present) {
      map['scheduled_at_ms'] = Variable<int>(scheduledAtMs.value);
    }
    if (startedAtMs.present) {
      map['started_at_ms'] = Variable<int>(startedAtMs.value);
    }
    if (durationSeconds.present) {
      map['duration_seconds'] = Variable<int>(durationSeconds.value);
    }
    if (result.present) {
      map['result'] = Variable<String>(result.value);
    }
    if (attempts.present) {
      map['attempts'] = Variable<int>(attempts.value);
    }
    if (overrideReason.present) {
      map['override_reason'] = Variable<String>(overrideReason.value);
    }
    return map;
  }

  @override
  String toString() {
    return (StringBuffer('AlarmRunsCompanion(')
          ..write('id: $id, ')
          ..write('alarmId: $alarmId, ')
          ..write('scheduledAtMs: $scheduledAtMs, ')
          ..write('startedAtMs: $startedAtMs, ')
          ..write('durationSeconds: $durationSeconds, ')
          ..write('result: $result, ')
          ..write('attempts: $attempts, ')
          ..write('overrideReason: $overrideReason')
          ..write(')'))
        .toString();
  }
}

abstract class _$AppDatabase extends GeneratedDatabase {
  _$AppDatabase(QueryExecutor e) : super(e);
  $AppDatabaseManager get managers => $AppDatabaseManager(this);
  late final $AlarmsTable alarms = $AlarmsTable(this);
  late final $AlarmRunsTable alarmRuns = $AlarmRunsTable(this);
  @override
  Iterable<TableInfo<Table, Object?>> get allTables =>
      allSchemaEntities.whereType<TableInfo<Table, Object?>>();
  @override
  List<DatabaseSchemaEntity> get allSchemaEntities => [alarms, alarmRuns];
}

typedef $$AlarmsTableCreateCompanionBuilder =
    AlarmsCompanion Function({
      required String id,
      required int hour,
      required int minute,
      Value<String> weekdaysCsv,
      required String reason,
      required String referenceLabel,
      required int triggerAtMs,
      required int lockAtMs,
      required String lockKind,
      Value<String> state,
      Value<int> skyFallbackDelayMinutes,
      Value<String> missionPlanJson,
      Value<String> soundPlanJson,
      Value<bool> enabled,
      Value<DateTime> createdAt,
      Value<int> rowid,
    });
typedef $$AlarmsTableUpdateCompanionBuilder =
    AlarmsCompanion Function({
      Value<String> id,
      Value<int> hour,
      Value<int> minute,
      Value<String> weekdaysCsv,
      Value<String> reason,
      Value<String> referenceLabel,
      Value<int> triggerAtMs,
      Value<int> lockAtMs,
      Value<String> lockKind,
      Value<String> state,
      Value<int> skyFallbackDelayMinutes,
      Value<String> missionPlanJson,
      Value<String> soundPlanJson,
      Value<bool> enabled,
      Value<DateTime> createdAt,
      Value<int> rowid,
    });

class $$AlarmsTableFilterComposer
    extends Composer<_$AppDatabase, $AlarmsTable> {
  $$AlarmsTableFilterComposer({
    required super.$db,
    required super.$table,
    super.joinBuilder,
    super.$addJoinBuilderToRootComposer,
    super.$removeJoinBuilderFromRootComposer,
  });
  ColumnFilters<String> get id => $composableBuilder(
    column: $table.id,
    builder: (column) => ColumnFilters(column),
  );

  ColumnFilters<int> get hour => $composableBuilder(
    column: $table.hour,
    builder: (column) => ColumnFilters(column),
  );

  ColumnFilters<int> get minute => $composableBuilder(
    column: $table.minute,
    builder: (column) => ColumnFilters(column),
  );

  ColumnFilters<String> get weekdaysCsv => $composableBuilder(
    column: $table.weekdaysCsv,
    builder: (column) => ColumnFilters(column),
  );

  ColumnFilters<String> get reason => $composableBuilder(
    column: $table.reason,
    builder: (column) => ColumnFilters(column),
  );

  ColumnFilters<String> get referenceLabel => $composableBuilder(
    column: $table.referenceLabel,
    builder: (column) => ColumnFilters(column),
  );

  ColumnFilters<int> get triggerAtMs => $composableBuilder(
    column: $table.triggerAtMs,
    builder: (column) => ColumnFilters(column),
  );

  ColumnFilters<int> get lockAtMs => $composableBuilder(
    column: $table.lockAtMs,
    builder: (column) => ColumnFilters(column),
  );

  ColumnFilters<String> get lockKind => $composableBuilder(
    column: $table.lockKind,
    builder: (column) => ColumnFilters(column),
  );

  ColumnFilters<String> get state => $composableBuilder(
    column: $table.state,
    builder: (column) => ColumnFilters(column),
  );

  ColumnFilters<int> get skyFallbackDelayMinutes => $composableBuilder(
    column: $table.skyFallbackDelayMinutes,
    builder: (column) => ColumnFilters(column),
  );

  ColumnFilters<String> get missionPlanJson => $composableBuilder(
    column: $table.missionPlanJson,
    builder: (column) => ColumnFilters(column),
  );

  ColumnFilters<String> get soundPlanJson => $composableBuilder(
    column: $table.soundPlanJson,
    builder: (column) => ColumnFilters(column),
  );

  ColumnFilters<bool> get enabled => $composableBuilder(
    column: $table.enabled,
    builder: (column) => ColumnFilters(column),
  );

  ColumnFilters<DateTime> get createdAt => $composableBuilder(
    column: $table.createdAt,
    builder: (column) => ColumnFilters(column),
  );
}

class $$AlarmsTableOrderingComposer
    extends Composer<_$AppDatabase, $AlarmsTable> {
  $$AlarmsTableOrderingComposer({
    required super.$db,
    required super.$table,
    super.joinBuilder,
    super.$addJoinBuilderToRootComposer,
    super.$removeJoinBuilderFromRootComposer,
  });
  ColumnOrderings<String> get id => $composableBuilder(
    column: $table.id,
    builder: (column) => ColumnOrderings(column),
  );

  ColumnOrderings<int> get hour => $composableBuilder(
    column: $table.hour,
    builder: (column) => ColumnOrderings(column),
  );

  ColumnOrderings<int> get minute => $composableBuilder(
    column: $table.minute,
    builder: (column) => ColumnOrderings(column),
  );

  ColumnOrderings<String> get weekdaysCsv => $composableBuilder(
    column: $table.weekdaysCsv,
    builder: (column) => ColumnOrderings(column),
  );

  ColumnOrderings<String> get reason => $composableBuilder(
    column: $table.reason,
    builder: (column) => ColumnOrderings(column),
  );

  ColumnOrderings<String> get referenceLabel => $composableBuilder(
    column: $table.referenceLabel,
    builder: (column) => ColumnOrderings(column),
  );

  ColumnOrderings<int> get triggerAtMs => $composableBuilder(
    column: $table.triggerAtMs,
    builder: (column) => ColumnOrderings(column),
  );

  ColumnOrderings<int> get lockAtMs => $composableBuilder(
    column: $table.lockAtMs,
    builder: (column) => ColumnOrderings(column),
  );

  ColumnOrderings<String> get lockKind => $composableBuilder(
    column: $table.lockKind,
    builder: (column) => ColumnOrderings(column),
  );

  ColumnOrderings<String> get state => $composableBuilder(
    column: $table.state,
    builder: (column) => ColumnOrderings(column),
  );

  ColumnOrderings<int> get skyFallbackDelayMinutes => $composableBuilder(
    column: $table.skyFallbackDelayMinutes,
    builder: (column) => ColumnOrderings(column),
  );

  ColumnOrderings<String> get missionPlanJson => $composableBuilder(
    column: $table.missionPlanJson,
    builder: (column) => ColumnOrderings(column),
  );

  ColumnOrderings<String> get soundPlanJson => $composableBuilder(
    column: $table.soundPlanJson,
    builder: (column) => ColumnOrderings(column),
  );

  ColumnOrderings<bool> get enabled => $composableBuilder(
    column: $table.enabled,
    builder: (column) => ColumnOrderings(column),
  );

  ColumnOrderings<DateTime> get createdAt => $composableBuilder(
    column: $table.createdAt,
    builder: (column) => ColumnOrderings(column),
  );
}

class $$AlarmsTableAnnotationComposer
    extends Composer<_$AppDatabase, $AlarmsTable> {
  $$AlarmsTableAnnotationComposer({
    required super.$db,
    required super.$table,
    super.joinBuilder,
    super.$addJoinBuilderToRootComposer,
    super.$removeJoinBuilderFromRootComposer,
  });
  GeneratedColumn<String> get id =>
      $composableBuilder(column: $table.id, builder: (column) => column);

  GeneratedColumn<int> get hour =>
      $composableBuilder(column: $table.hour, builder: (column) => column);

  GeneratedColumn<int> get minute =>
      $composableBuilder(column: $table.minute, builder: (column) => column);

  GeneratedColumn<String> get weekdaysCsv => $composableBuilder(
    column: $table.weekdaysCsv,
    builder: (column) => column,
  );

  GeneratedColumn<String> get reason =>
      $composableBuilder(column: $table.reason, builder: (column) => column);

  GeneratedColumn<String> get referenceLabel => $composableBuilder(
    column: $table.referenceLabel,
    builder: (column) => column,
  );

  GeneratedColumn<int> get triggerAtMs => $composableBuilder(
    column: $table.triggerAtMs,
    builder: (column) => column,
  );

  GeneratedColumn<int> get lockAtMs =>
      $composableBuilder(column: $table.lockAtMs, builder: (column) => column);

  GeneratedColumn<String> get lockKind =>
      $composableBuilder(column: $table.lockKind, builder: (column) => column);

  GeneratedColumn<String> get state =>
      $composableBuilder(column: $table.state, builder: (column) => column);

  GeneratedColumn<int> get skyFallbackDelayMinutes => $composableBuilder(
    column: $table.skyFallbackDelayMinutes,
    builder: (column) => column,
  );

  GeneratedColumn<String> get missionPlanJson => $composableBuilder(
    column: $table.missionPlanJson,
    builder: (column) => column,
  );

  GeneratedColumn<String> get soundPlanJson => $composableBuilder(
    column: $table.soundPlanJson,
    builder: (column) => column,
  );

  GeneratedColumn<bool> get enabled =>
      $composableBuilder(column: $table.enabled, builder: (column) => column);

  GeneratedColumn<DateTime> get createdAt =>
      $composableBuilder(column: $table.createdAt, builder: (column) => column);
}

class $$AlarmsTableTableManager
    extends
        RootTableManager<
          _$AppDatabase,
          $AlarmsTable,
          Alarm,
          $$AlarmsTableFilterComposer,
          $$AlarmsTableOrderingComposer,
          $$AlarmsTableAnnotationComposer,
          $$AlarmsTableCreateCompanionBuilder,
          $$AlarmsTableUpdateCompanionBuilder,
          (Alarm, BaseReferences<_$AppDatabase, $AlarmsTable, Alarm>),
          Alarm,
          PrefetchHooks Function()
        > {
  $$AlarmsTableTableManager(_$AppDatabase db, $AlarmsTable table)
    : super(
        TableManagerState(
          db: db,
          table: table,
          createFilteringComposer: () =>
              $$AlarmsTableFilterComposer($db: db, $table: table),
          createOrderingComposer: () =>
              $$AlarmsTableOrderingComposer($db: db, $table: table),
          createComputedFieldComposer: () =>
              $$AlarmsTableAnnotationComposer($db: db, $table: table),
          updateCompanionCallback:
              ({
                Value<String> id = const Value.absent(),
                Value<int> hour = const Value.absent(),
                Value<int> minute = const Value.absent(),
                Value<String> weekdaysCsv = const Value.absent(),
                Value<String> reason = const Value.absent(),
                Value<String> referenceLabel = const Value.absent(),
                Value<int> triggerAtMs = const Value.absent(),
                Value<int> lockAtMs = const Value.absent(),
                Value<String> lockKind = const Value.absent(),
                Value<String> state = const Value.absent(),
                Value<int> skyFallbackDelayMinutes = const Value.absent(),
                Value<String> missionPlanJson = const Value.absent(),
                Value<String> soundPlanJson = const Value.absent(),
                Value<bool> enabled = const Value.absent(),
                Value<DateTime> createdAt = const Value.absent(),
                Value<int> rowid = const Value.absent(),
              }) => AlarmsCompanion(
                id: id,
                hour: hour,
                minute: minute,
                weekdaysCsv: weekdaysCsv,
                reason: reason,
                referenceLabel: referenceLabel,
                triggerAtMs: triggerAtMs,
                lockAtMs: lockAtMs,
                lockKind: lockKind,
                state: state,
                skyFallbackDelayMinutes: skyFallbackDelayMinutes,
                missionPlanJson: missionPlanJson,
                soundPlanJson: soundPlanJson,
                enabled: enabled,
                createdAt: createdAt,
                rowid: rowid,
              ),
          createCompanionCallback:
              ({
                required String id,
                required int hour,
                required int minute,
                Value<String> weekdaysCsv = const Value.absent(),
                required String reason,
                required String referenceLabel,
                required int triggerAtMs,
                required int lockAtMs,
                required String lockKind,
                Value<String> state = const Value.absent(),
                Value<int> skyFallbackDelayMinutes = const Value.absent(),
                Value<String> missionPlanJson = const Value.absent(),
                Value<String> soundPlanJson = const Value.absent(),
                Value<bool> enabled = const Value.absent(),
                Value<DateTime> createdAt = const Value.absent(),
                Value<int> rowid = const Value.absent(),
              }) => AlarmsCompanion.insert(
                id: id,
                hour: hour,
                minute: minute,
                weekdaysCsv: weekdaysCsv,
                reason: reason,
                referenceLabel: referenceLabel,
                triggerAtMs: triggerAtMs,
                lockAtMs: lockAtMs,
                lockKind: lockKind,
                state: state,
                skyFallbackDelayMinutes: skyFallbackDelayMinutes,
                missionPlanJson: missionPlanJson,
                soundPlanJson: soundPlanJson,
                enabled: enabled,
                createdAt: createdAt,
                rowid: rowid,
              ),
          withReferenceMapper: (p0) => p0
              .map((e) => (e.readTable(table), BaseReferences(db, table, e)))
              .toList(),
          prefetchHooksCallback: null,
        ),
      );
}

typedef $$AlarmsTableProcessedTableManager =
    ProcessedTableManager<
      _$AppDatabase,
      $AlarmsTable,
      Alarm,
      $$AlarmsTableFilterComposer,
      $$AlarmsTableOrderingComposer,
      $$AlarmsTableAnnotationComposer,
      $$AlarmsTableCreateCompanionBuilder,
      $$AlarmsTableUpdateCompanionBuilder,
      (Alarm, BaseReferences<_$AppDatabase, $AlarmsTable, Alarm>),
      Alarm,
      PrefetchHooks Function()
    >;
typedef $$AlarmRunsTableCreateCompanionBuilder =
    AlarmRunsCompanion Function({
      Value<int> id,
      required String alarmId,
      required int scheduledAtMs,
      required int startedAtMs,
      required int durationSeconds,
      required String result,
      Value<int> attempts,
      Value<String?> overrideReason,
    });
typedef $$AlarmRunsTableUpdateCompanionBuilder =
    AlarmRunsCompanion Function({
      Value<int> id,
      Value<String> alarmId,
      Value<int> scheduledAtMs,
      Value<int> startedAtMs,
      Value<int> durationSeconds,
      Value<String> result,
      Value<int> attempts,
      Value<String?> overrideReason,
    });

class $$AlarmRunsTableFilterComposer
    extends Composer<_$AppDatabase, $AlarmRunsTable> {
  $$AlarmRunsTableFilterComposer({
    required super.$db,
    required super.$table,
    super.joinBuilder,
    super.$addJoinBuilderToRootComposer,
    super.$removeJoinBuilderFromRootComposer,
  });
  ColumnFilters<int> get id => $composableBuilder(
    column: $table.id,
    builder: (column) => ColumnFilters(column),
  );

  ColumnFilters<String> get alarmId => $composableBuilder(
    column: $table.alarmId,
    builder: (column) => ColumnFilters(column),
  );

  ColumnFilters<int> get scheduledAtMs => $composableBuilder(
    column: $table.scheduledAtMs,
    builder: (column) => ColumnFilters(column),
  );

  ColumnFilters<int> get startedAtMs => $composableBuilder(
    column: $table.startedAtMs,
    builder: (column) => ColumnFilters(column),
  );

  ColumnFilters<int> get durationSeconds => $composableBuilder(
    column: $table.durationSeconds,
    builder: (column) => ColumnFilters(column),
  );

  ColumnFilters<String> get result => $composableBuilder(
    column: $table.result,
    builder: (column) => ColumnFilters(column),
  );

  ColumnFilters<int> get attempts => $composableBuilder(
    column: $table.attempts,
    builder: (column) => ColumnFilters(column),
  );

  ColumnFilters<String> get overrideReason => $composableBuilder(
    column: $table.overrideReason,
    builder: (column) => ColumnFilters(column),
  );
}

class $$AlarmRunsTableOrderingComposer
    extends Composer<_$AppDatabase, $AlarmRunsTable> {
  $$AlarmRunsTableOrderingComposer({
    required super.$db,
    required super.$table,
    super.joinBuilder,
    super.$addJoinBuilderToRootComposer,
    super.$removeJoinBuilderFromRootComposer,
  });
  ColumnOrderings<int> get id => $composableBuilder(
    column: $table.id,
    builder: (column) => ColumnOrderings(column),
  );

  ColumnOrderings<String> get alarmId => $composableBuilder(
    column: $table.alarmId,
    builder: (column) => ColumnOrderings(column),
  );

  ColumnOrderings<int> get scheduledAtMs => $composableBuilder(
    column: $table.scheduledAtMs,
    builder: (column) => ColumnOrderings(column),
  );

  ColumnOrderings<int> get startedAtMs => $composableBuilder(
    column: $table.startedAtMs,
    builder: (column) => ColumnOrderings(column),
  );

  ColumnOrderings<int> get durationSeconds => $composableBuilder(
    column: $table.durationSeconds,
    builder: (column) => ColumnOrderings(column),
  );

  ColumnOrderings<String> get result => $composableBuilder(
    column: $table.result,
    builder: (column) => ColumnOrderings(column),
  );

  ColumnOrderings<int> get attempts => $composableBuilder(
    column: $table.attempts,
    builder: (column) => ColumnOrderings(column),
  );

  ColumnOrderings<String> get overrideReason => $composableBuilder(
    column: $table.overrideReason,
    builder: (column) => ColumnOrderings(column),
  );
}

class $$AlarmRunsTableAnnotationComposer
    extends Composer<_$AppDatabase, $AlarmRunsTable> {
  $$AlarmRunsTableAnnotationComposer({
    required super.$db,
    required super.$table,
    super.joinBuilder,
    super.$addJoinBuilderToRootComposer,
    super.$removeJoinBuilderFromRootComposer,
  });
  GeneratedColumn<int> get id =>
      $composableBuilder(column: $table.id, builder: (column) => column);

  GeneratedColumn<String> get alarmId =>
      $composableBuilder(column: $table.alarmId, builder: (column) => column);

  GeneratedColumn<int> get scheduledAtMs => $composableBuilder(
    column: $table.scheduledAtMs,
    builder: (column) => column,
  );

  GeneratedColumn<int> get startedAtMs => $composableBuilder(
    column: $table.startedAtMs,
    builder: (column) => column,
  );

  GeneratedColumn<int> get durationSeconds => $composableBuilder(
    column: $table.durationSeconds,
    builder: (column) => column,
  );

  GeneratedColumn<String> get result =>
      $composableBuilder(column: $table.result, builder: (column) => column);

  GeneratedColumn<int> get attempts =>
      $composableBuilder(column: $table.attempts, builder: (column) => column);

  GeneratedColumn<String> get overrideReason => $composableBuilder(
    column: $table.overrideReason,
    builder: (column) => column,
  );
}

class $$AlarmRunsTableTableManager
    extends
        RootTableManager<
          _$AppDatabase,
          $AlarmRunsTable,
          AlarmRun,
          $$AlarmRunsTableFilterComposer,
          $$AlarmRunsTableOrderingComposer,
          $$AlarmRunsTableAnnotationComposer,
          $$AlarmRunsTableCreateCompanionBuilder,
          $$AlarmRunsTableUpdateCompanionBuilder,
          (AlarmRun, BaseReferences<_$AppDatabase, $AlarmRunsTable, AlarmRun>),
          AlarmRun,
          PrefetchHooks Function()
        > {
  $$AlarmRunsTableTableManager(_$AppDatabase db, $AlarmRunsTable table)
    : super(
        TableManagerState(
          db: db,
          table: table,
          createFilteringComposer: () =>
              $$AlarmRunsTableFilterComposer($db: db, $table: table),
          createOrderingComposer: () =>
              $$AlarmRunsTableOrderingComposer($db: db, $table: table),
          createComputedFieldComposer: () =>
              $$AlarmRunsTableAnnotationComposer($db: db, $table: table),
          updateCompanionCallback:
              ({
                Value<int> id = const Value.absent(),
                Value<String> alarmId = const Value.absent(),
                Value<int> scheduledAtMs = const Value.absent(),
                Value<int> startedAtMs = const Value.absent(),
                Value<int> durationSeconds = const Value.absent(),
                Value<String> result = const Value.absent(),
                Value<int> attempts = const Value.absent(),
                Value<String?> overrideReason = const Value.absent(),
              }) => AlarmRunsCompanion(
                id: id,
                alarmId: alarmId,
                scheduledAtMs: scheduledAtMs,
                startedAtMs: startedAtMs,
                durationSeconds: durationSeconds,
                result: result,
                attempts: attempts,
                overrideReason: overrideReason,
              ),
          createCompanionCallback:
              ({
                Value<int> id = const Value.absent(),
                required String alarmId,
                required int scheduledAtMs,
                required int startedAtMs,
                required int durationSeconds,
                required String result,
                Value<int> attempts = const Value.absent(),
                Value<String?> overrideReason = const Value.absent(),
              }) => AlarmRunsCompanion.insert(
                id: id,
                alarmId: alarmId,
                scheduledAtMs: scheduledAtMs,
                startedAtMs: startedAtMs,
                durationSeconds: durationSeconds,
                result: result,
                attempts: attempts,
                overrideReason: overrideReason,
              ),
          withReferenceMapper: (p0) => p0
              .map((e) => (e.readTable(table), BaseReferences(db, table, e)))
              .toList(),
          prefetchHooksCallback: null,
        ),
      );
}

typedef $$AlarmRunsTableProcessedTableManager =
    ProcessedTableManager<
      _$AppDatabase,
      $AlarmRunsTable,
      AlarmRun,
      $$AlarmRunsTableFilterComposer,
      $$AlarmRunsTableOrderingComposer,
      $$AlarmRunsTableAnnotationComposer,
      $$AlarmRunsTableCreateCompanionBuilder,
      $$AlarmRunsTableUpdateCompanionBuilder,
      (AlarmRun, BaseReferences<_$AppDatabase, $AlarmRunsTable, AlarmRun>),
      AlarmRun,
      PrefetchHooks Function()
    >;

class $AppDatabaseManager {
  final _$AppDatabase _db;
  $AppDatabaseManager(this._db);
  $$AlarmsTableTableManager get alarms =>
      $$AlarmsTableTableManager(_db, _db.alarms);
  $$AlarmRunsTableTableManager get alarmRuns =>
      $$AlarmRunsTableTableManager(_db, _db.alarmRuns);
}
