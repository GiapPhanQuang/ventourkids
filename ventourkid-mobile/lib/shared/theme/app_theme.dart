import 'package:flutter/material.dart';
import 'package:google_fonts/google_fonts.dart';

class AppTheme {
  static const neutral950 = Color(0xFF0A0A0A);
  static const neutral900 = Color(0xFF171717);
  static const neutral700 = Color(0xFF404040);
  static const neutral500 = Color(0xFF737373);
  static const neutral400 = Color(0xFFA3A3A3);
  static const neutral300 = Color(0xFFD4D4D4);
  static const neutral200 = Color(0xFFE5E5E5);
  static const neutral100 = Color(0xFFF5F5F5);

  static const navy = neutral950;
  static const secondary = neutral950;
  static const surface = Color(0xFFFFFFFF);
  static const surfaceLight = Color(0xFFEFEFEF);
  static const surfaceLowest = Color(0xFFFFFFFF);
  static const surfaceLow = neutral100;
  static const surfaceContainer = Color(0xFFF7F7F7);
  static const surfaceContainerHigh = Color(0xFFF0F0F0);
  static const surfaceVariant = neutral200;
  static const secondaryContainer = Color(0xFFF5F5F5);
  static const errorContainer = Color(0xFFFEE2E2);
  static const outline = neutral500;
  static const outlineVariant = neutral200;
  static const onSurface = neutral950;
  static const onSurfaceVariant = neutral500;
  static const onPrimaryContainer = neutral500;
  static const accentGreen = Color(0xFF10B981);
  static const accentOrange = Color(0xFFF59E0B);
  static const accentRed = Color(0xFFF87171);
  static const warmMediaAccent = Color(0x4DFF894B);

  static ThemeData get light {
    const colorScheme = ColorScheme(
      brightness: Brightness.light,
      primary: neutral950,
      onPrimary: Colors.white,
      secondary: neutral700,
      onSecondary: Colors.white,
      error: accentRed,
      onError: neutral950,
      surface: surface,
      onSurface: neutral950,
    );
    final textTheme = GoogleFonts.plusJakartaSansTextTheme().apply(
      bodyColor: neutral950,
      displayColor: neutral950,
    );

    return ThemeData(
      useMaterial3: true,
      colorScheme: colorScheme,
      textTheme: textTheme,
      scaffoldBackgroundColor: surfaceLight,
      appBarTheme: AppBarTheme(
        centerTitle: false,
        backgroundColor: surface,
        foregroundColor: neutral950,
        elevation: 0,
        titleTextStyle: textTheme.titleLarge?.copyWith(
          color: neutral950,
          fontWeight: FontWeight.w700,
        ),
      ),
      cardTheme: CardThemeData(
        color: surface,
        elevation: 0,
        margin: EdgeInsets.zero,
        shape: RoundedRectangleBorder(
          borderRadius: BorderRadius.circular(16),
          side: const BorderSide(color: neutral200),
        ),
      ),
      filledButtonTheme: FilledButtonThemeData(
        style: FilledButton.styleFrom(
          backgroundColor: neutral950,
          foregroundColor: Colors.white,
          minimumSize: const Size.fromHeight(48),
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(999),
          ),
          textStyle: GoogleFonts.plusJakartaSans(
            fontSize: 14,
            fontWeight: FontWeight.w700,
          ),
        ),
      ),
      outlinedButtonTheme: OutlinedButtonThemeData(
        style: OutlinedButton.styleFrom(
          foregroundColor: neutral950,
          minimumSize: const Size.fromHeight(48),
          side: const BorderSide(color: neutral200),
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(999),
          ),
          textStyle: GoogleFonts.plusJakartaSans(
            fontSize: 14,
            fontWeight: FontWeight.w700,
          ),
        ),
      ),
      textButtonTheme: TextButtonThemeData(
        style: TextButton.styleFrom(
          foregroundColor: neutral950,
          textStyle: GoogleFonts.plusJakartaSans(
            fontSize: 14,
            fontWeight: FontWeight.w700,
          ),
        ),
      ),
      inputDecorationTheme: InputDecorationTheme(
        border: OutlineInputBorder(borderRadius: BorderRadius.circular(12)),
        enabledBorder: OutlineInputBorder(
          borderRadius: BorderRadius.circular(12),
          borderSide: const BorderSide(color: neutral200),
        ),
        focusedBorder: OutlineInputBorder(
          borderRadius: BorderRadius.circular(12),
          borderSide: const BorderSide(color: neutral950, width: 1.5),
        ),
        errorBorder: OutlineInputBorder(
          borderRadius: BorderRadius.circular(12),
          borderSide: const BorderSide(color: accentRed),
        ),
        focusedErrorBorder: OutlineInputBorder(
          borderRadius: BorderRadius.circular(12),
          borderSide: const BorderSide(color: accentRed, width: 1.5),
        ),
        filled: true,
        fillColor: Colors.white,
        contentPadding: const EdgeInsets.symmetric(
          horizontal: 16,
          vertical: 16,
        ),
      ),
      navigationBarTheme: NavigationBarThemeData(
        backgroundColor: surface,
        indicatorColor: neutral100,
        labelTextStyle: WidgetStatePropertyAll(
          textTheme.labelSmall?.copyWith(fontWeight: FontWeight.w700),
        ),
      ),
    );
  }

  static ThemeData get dark {
    final textTheme = GoogleFonts.plusJakartaSansTextTheme(
      ThemeData.dark().textTheme,
    );

    return ThemeData(
      useMaterial3: true,
      colorScheme: ColorScheme.fromSeed(
        seedColor: neutral950,
        brightness: Brightness.dark,
      ),
      textTheme: textTheme,
    );
  }
}
