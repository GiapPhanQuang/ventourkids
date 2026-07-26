import 'dart:async';

import 'package:app_links/app_links.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../shared/theme/app_theme.dart';
import 'router.dart';

/// Listens for HTTPS invitation App Links and routes into `/invite/:token`.
class VentourKidApp extends ConsumerStatefulWidget {
  const VentourKidApp({super.key});

  @override
  ConsumerState<VentourKidApp> createState() => _VentourKidAppState();
}

class _VentourKidAppState extends ConsumerState<VentourKidApp> {
  StreamSubscription<Uri>? _linkSub;
  final _appLinks = AppLinks();

  @override
  void initState() {
    super.initState();
    _initDeepLinks();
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
    _linkSub?.cancel();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final router = ref.watch(appRouterProvider);

    return MaterialApp.router(
      title: 'VentourKid',
      theme: AppTheme.light,
      darkTheme: AppTheme.dark,
      routerConfig: router,
      debugShowCheckedModeBanner: false,
    );
  }
}
