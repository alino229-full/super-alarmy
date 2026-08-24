import 'package:flutter/material.dart';

abstract final class AppColors {
  static const Color night = Color(0xFF0E1726);
  static const Color chalk = Color(0xFFF4F7F5);
  static const Color steel = Color(0xFF8593A2);
  static const Color cobalt = Color(0xFF2F5CFF);
  static const Color amber = Color(0xFFFFB547);
  static const Color coral = Color(0xFFFF4F3D);
  static const Color surface = Color(0xFF162337);
  static const Color surfaceRaised = Color(0xFF1C2C43);
  static const Color divider = Color(0xFF2C3A4D);
}

ThemeData buildAppTheme() {
  final ColorScheme scheme =
      ColorScheme.fromSeed(
        seedColor: AppColors.cobalt,
        brightness: Brightness.dark,
        surface: AppColors.surface,
        error: AppColors.coral,
      ).copyWith(
        primary: AppColors.cobalt,
        onPrimary: Colors.white,
        secondary: AppColors.amber,
        onSecondary: AppColors.night,
        surface: AppColors.surface,
        onSurface: AppColors.chalk,
        outline: AppColors.divider,
        error: AppColors.coral,
      );

  const TextStyle body = TextStyle(
    fontFamily: 'Atkinson Hyperlegible',
    color: AppColors.chalk,
    height: 1.35,
  );
  const TextStyle display = TextStyle(
    fontFamily: 'Saira',
    color: AppColors.chalk,
    fontWeight: FontWeight.w600,
    height: 0.98,
  );

  return ThemeData(
    useMaterial3: true,
    brightness: Brightness.dark,
    colorScheme: scheme,
    scaffoldBackgroundColor: AppColors.night,
    fontFamily: 'Atkinson Hyperlegible',
    textTheme:
        const TextTheme(
              displayLarge: TextStyle(fontSize: 64, letterSpacing: -2.8),
              displayMedium: TextStyle(fontSize: 48, letterSpacing: -1.8),
              headlineLarge: TextStyle(fontSize: 34, letterSpacing: -0.8),
              headlineMedium: TextStyle(fontSize: 28, letterSpacing: -0.4),
              titleLarge: TextStyle(fontSize: 22),
              titleMedium: TextStyle(fontSize: 17),
              bodyLarge: TextStyle(fontSize: 17),
              bodyMedium: TextStyle(fontSize: 15),
              bodySmall: TextStyle(fontSize: 13),
              labelLarge: TextStyle(fontSize: 15, fontWeight: FontWeight.w700),
              labelMedium: TextStyle(fontSize: 13, fontWeight: FontWeight.w700),
            )
            .apply(bodyColor: AppColors.chalk, displayColor: AppColors.chalk)
            .copyWith(
              displayLarge: display.copyWith(fontSize: 64, letterSpacing: -2.8),
              displayMedium: display.copyWith(
                fontSize: 48,
                letterSpacing: -1.8,
              ),
              headlineLarge: display.copyWith(
                fontSize: 34,
                letterSpacing: -0.8,
              ),
              headlineMedium: display.copyWith(
                fontSize: 28,
                letterSpacing: -0.4,
              ),
              titleLarge: display.copyWith(fontSize: 22),
              titleMedium: body.copyWith(
                fontSize: 17,
                fontWeight: FontWeight.w700,
              ),
              bodyLarge: body.copyWith(fontSize: 17),
              bodyMedium: body.copyWith(fontSize: 15),
              bodySmall: body.copyWith(fontSize: 13, color: AppColors.steel),
              labelLarge: body.copyWith(
                fontSize: 15,
                fontWeight: FontWeight.w700,
              ),
              labelMedium: body.copyWith(
                fontSize: 13,
                fontWeight: FontWeight.w700,
              ),
            ),
    appBarTheme: const AppBarTheme(
      backgroundColor: AppColors.night,
      surfaceTintColor: Colors.transparent,
      elevation: 0,
      centerTitle: false,
    ),
    navigationBarTheme: NavigationBarThemeData(
      backgroundColor: AppColors.night,
      indicatorColor: AppColors.cobalt.withValues(alpha: 0.2),
      height: 72,
      labelTextStyle: WidgetStateProperty.resolveWith<TextStyle>((states) {
        return body.copyWith(
          fontSize: 12,
          fontWeight: states.contains(WidgetState.selected)
              ? FontWeight.w700
              : FontWeight.w500,
          color: states.contains(WidgetState.selected)
              ? AppColors.chalk
              : AppColors.steel,
        );
      }),
    ),
    filledButtonTheme: FilledButtonThemeData(
      style: FilledButton.styleFrom(
        minimumSize: const Size.fromHeight(54),
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(16)),
        textStyle: body.copyWith(fontSize: 16, fontWeight: FontWeight.w700),
      ),
    ),
    outlinedButtonTheme: OutlinedButtonThemeData(
      style: OutlinedButton.styleFrom(
        minimumSize: const Size.fromHeight(52),
        foregroundColor: AppColors.chalk,
        side: const BorderSide(color: AppColors.divider),
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(16)),
        textStyle: body.copyWith(fontSize: 15, fontWeight: FontWeight.w700),
      ),
    ),
    inputDecorationTheme: InputDecorationTheme(
      filled: true,
      fillColor: AppColors.surface,
      hintStyle: body.copyWith(color: AppColors.steel),
      contentPadding: const EdgeInsets.symmetric(horizontal: 18, vertical: 17),
      border: OutlineInputBorder(
        borderRadius: BorderRadius.circular(16),
        borderSide: const BorderSide(color: AppColors.divider),
      ),
      enabledBorder: OutlineInputBorder(
        borderRadius: BorderRadius.circular(16),
        borderSide: const BorderSide(color: AppColors.divider),
      ),
      focusedBorder: OutlineInputBorder(
        borderRadius: BorderRadius.circular(16),
        borderSide: const BorderSide(color: AppColors.cobalt, width: 2),
      ),
    ),
    dividerTheme: const DividerThemeData(color: AppColors.divider),
    pageTransitionsTheme: const PageTransitionsTheme(
      builders: <TargetPlatform, PageTransitionsBuilder>{
        TargetPlatform.android: PredictiveBackPageTransitionsBuilder(),
      },
    ),
    visualDensity: VisualDensity.standard,
  );
}
