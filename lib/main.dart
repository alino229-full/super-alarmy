import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:intl/date_symbol_data_local.dart';

import 'app/super_alarmy_app.dart';

void main() {
  WidgetsFlutterBinding.ensureInitialized();
  // L'enregistrement des symboles est synchrone dans intl ; le Future retourné est déjà
  // résolu. Ne pas l'attendre évite de retenir inutilement la première frame.
  unawaited(initializeDateFormatting('fr_FR'));
  SystemChrome.setSystemUIOverlayStyle(
    const SystemUiOverlayStyle(
      statusBarColor: Colors.transparent,
      statusBarIconBrightness: Brightness.light,
      systemNavigationBarColor: Color(0xFF0E1726),
      systemNavigationBarIconBrightness: Brightness.light,
    ),
  );
  runApp(const ProviderScope(child: SuperAlarmyApp()));
}
