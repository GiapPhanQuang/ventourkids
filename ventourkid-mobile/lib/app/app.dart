import 'dart:async';

import 'package:app_links/app_links.dart';
import 'package:flutter/material.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../shared/i18n/app_language.dart';
import '../shared/i18n/translations.dart';
import '../shared/theme/app_theme.dart';
import 'providers.dart';
import 'router.dart';

/// Listens for HTTPS invitation App Links and routes into `/invite/:token`.
class VentourKidApp extends ConsumerStatefulWidget {
  const VentourKidApp({super.key});

  @override
  ConsumerState<VentourKidApp> createState() => _VentourKidAppState();
}

class _VentourKidAppState extends ConsumerState<VentourKidApp>
    with WidgetsBindingObserver {
  StreamSubscription<Uri>? _linkSub;
  final _appLinks = AppLinks();

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _initDeepLinks();
    Future.microtask(_bootstrapNotifications);
    // Preload all translation catalogs so the first render is already localized.
    unawaited(preloadTranslations());
  }

  Future<void> _bootstrapNotifications() async {
    final push = ref.read(pushNotificationServiceProvider);
    push.onNotificationTap = _handlePushTap;
    await push.initialize();

    final authenticated = await ref.read(routeGuardsProvider).isAuthenticated;
    if (!authenticated) {
      await ref.read(notificationRealtimeProvider.notifier).stop();
      return;
    }
    await ref.read(notificationRealtimeProvider.notifier).start();
    await push.syncTokenWithBackend();
  }

  Future<void> _ensureNotificationStream() async {
    final authenticated = await ref.read(routeGuardsProvider).isAuthenticated;
    if (!authenticated) {
      await ref.read(notificationRealtimeProvider.notifier).stop();
      return;
    }
    await ref.read(notificationRealtimeProvider.notifier).start();
    await ref.read(pushNotificationServiceProvider).syncTokenWithBackend();
  }

  void _handlePushTap(Map<String, dynamic> data) {
    WidgetsBinding.instance.addPostFrameCallback((_) {
      final router = ref.read(appRouterProvider);
      final mobilePath = data['mobileActionPath']?.toString();
      if (mobilePath != null &&
          mobilePath.startsWith('/') &&
          (mobilePath.startsWith('/guide/') ||
              mobilePath.startsWith('/livestream/') ||
              mobilePath.startsWith('/attendance/') ||
              mobilePath.startsWith('/incident') ||
              mobilePath.startsWith('/tracking') ||
              mobilePath.startsWith('/notifications'))) {
        router.push(mobilePath);
        return;
      }
      final tourId =
          data['tourId']?.toString() ?? data['operationPlanId']?.toString();
      if (tourId != null && tourId.isNotEmpty) {
        router.push('/guide/itinerary?tourId=$tourId');
        return;
      }
      router.push('/notifications');
    });
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) {
      unawaited(_ensureNotificationStream());
    }
  }

  Future<void> _initDeepLinks() async {
    try {
      final initial = await _appLinks.getInitialLink();
      if (initial != null) {
        _handleUri(initial);
      }
    } on Object {
      // Ignore cold-start link failures; user can open SMS link again.
    }

    _linkSub = _appLinks.uriLinkStream.listen(_handleUri);
  }

  void _handleUri(Uri uri) {
    final token = _extractInviteToken(uri);
    if (token == null || token.isEmpty) return;

    // Defer until router is ready.
    WidgetsBinding.instance.addPostFrameCallback((_) {
      final router = ref.read(appRouterProvider);
      router.go('/invite/$token');
    });
  }

  static String? _extractInviteToken(Uri uri) {
    // ventourkids://invite/{token}
    if (uri.scheme == 'ventourkids' &&
        (uri.host == 'invite' || uri.pathSegments.isNotEmpty)) {
      if (uri.host == 'invite' && uri.pathSegments.isNotEmpty) {
        return uri.pathSegments.first;
      }
      if (uri.pathSegments.length >= 2 && uri.pathSegments.first == 'invite') {
        return uri.pathSegments[1];
      }
    }
    // https://host/invite/{token}
    if (uri.pathSegments.length >= 2 && uri.pathSegments.first == 'invite') {
      return uri.pathSegments[1];
    }
    return null;
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    _linkSub?.cancel();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final router = ref.watch(appRouterProvider);
    final language = ref.watch(appLanguageControllerProvider);

    return MaterialApp.router(
      title: 'VentourKid',
      theme: AppTheme.light,
      darkTheme: AppTheme.dark,
      // Product UI is light-first; incomplete dark tokens make headings
      // nearly invisible when the OS is in dark mode.
      themeMode: ThemeMode.light,
      // Localization: support Vietnamese, English, Korean.
      locale: Locale(language.htmlLang ?? language.code),
      supportedLocales: const [
        Locale('vi'),
        Locale('en'),
        Locale('ko'),
      ],
      localizationsDelegates: const [
        GlobalMaterialLocalizations.delegate,
        GlobalWidgetsLocalizations.delegate,
        GlobalCupertinoLocalizations.delegate,
      ],
      routerConfig: router,
      debugShowCheckedModeBanner: false,
    );
  }
}
