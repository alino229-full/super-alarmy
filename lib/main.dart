import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:intl/date_symbol_data_local.dart';
import 'package:shared_preferences/shared_preferences.dart';

import 'app/providers.dart';
import 'app/super_alarmy_app.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  await initializeDateFormatting('fr_FR');
  final SharedPreferences preferences = await SharedPreferences.getInstance();
  final bool reducedMotion = preferences.getBool('reduced_motion') ?? false;
  final bool haptics = preferences.getBool('haptics') ?? true;
  await SystemChrome.setPreferredOrientations(<DeviceOrientation>[
    DeviceOrientation.portraitUp,
  ]);
  SystemChrome.setSystemUIOverlayStyle(
    const SystemUiOverlayStyle(
      statusBarColor: Colors.transparent,
      statusBarIconBrightness: Brightness.light,
      systemNavigationBarColor: Color(0xFF0E1726),
      systemNavigationBarIconBrightness: Brightness.light,
    ),
  );
  runApp(
    ProviderScope(
      overrides: <Override>[
        reducedMotionProvider.overrideWith((ref) => reducedMotion),
        hapticsProvider.overrideWith((ref) => haptics),
      ],
      child: const SuperAlarmyApp(),
    ),
  );
}
