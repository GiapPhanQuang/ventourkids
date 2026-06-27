import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../features/auth/domain/entities/register_draft.dart';
import '../features/auth/presentation/views/forgot_password_page.dart';
import '../features/auth/presentation/views/login_page.dart';
import '../features/auth/presentation/views/register_parent_page.dart';
import '../features/auth/presentation/views/verify_otp_page.dart';
import '../features/guide/presentation/views/guide_dashboard_page.dart';
import '../features/livestream/presentation/views/guide_active_stream_page.dart';
import '../features/livestream/presentation/views/guide_live_setup_page.dart';
import '../features/livestream/presentation/views/guide_stream_summary_page.dart';
import '../features/parent/presentation/views/parent_dashboard_page.dart';
import '../features/profile/presentation/views/profile_page.dart';
import '../features/tour/presentation/views/tours_page.dart';
import 'providers.dart';

final appRouterProvider = Provider<GoRouter>((ref) {
  final routeGuards = ref.watch(routeGuardsProvider);

  return GoRouter(
    initialLocation: '/home',
    redirect: (context, state) async {
      final isAuthenticated = await routeGuards.isAuthenticated;
      final isAuthRoute = {
        '/login',
        '/register-parent',
        '/forgot-password',
        '/verify-otp',
      }.contains(state.uri.path);

      if (!isAuthenticated && !isAuthRoute) {
        return '/login';
      }
      if (isAuthenticated && (isAuthRoute || state.uri.path == '/home')) {
        final role = await routeGuards.userRole;
        if (role == 'TOUR_GUIDE') {
          return '/guide/dashboard';
        }
        return '/parent/dashboard';
      }
      return null;
    },
    routes: [
      GoRoute(path: '/login', builder: (context, state) => const LoginPage()),
      GoRoute(
        path: '/register-parent',
        builder: (context, state) => const RegisterParentPage(),
      ),
      GoRoute(
        path: '/forgot-password',
        builder: (context, state) => const ForgotPasswordPage(),
      ),
      GoRoute(
        path: '/verify-otp',
        builder: (context, state) {
          final extra = state.extra;
          return VerifyOtpPage(
            draft: extra is RegisterDraft ? extra : null,
            identifier: state.uri.queryParameters['identifier'],
          );
        },
      ),
      GoRoute(
        path: '/parent/dashboard',
        builder: (context, state) => const ParentDashboardPage(),
      ),
      GoRoute(
        path: '/guide/dashboard',
        builder: (context, state) => const GuideDashboardPage(),
      ),
      GoRoute(
        path: '/livestream/setup',
        builder: (context, state) {
          final tourId = state.extra as String? ?? 'mock-tour-id';
          return GuideLiveSetupPage(tourId: tourId);
        },
      ),
      GoRoute(
        path: '/livestream/active',
        builder: (context, state) {
          final tourId = state.extra as String? ?? 'mock-tour-id';
          return GuideActiveStreamPage(tourId: tourId);
        },
      ),
      GoRoute(
        path: '/livestream/summary',
        builder: (context, state) {
          final duration = state.extra as int? ?? 0;
          return GuideStreamSummaryPage(durationSeconds: duration);
        },
      ),
      GoRoute(
        path: '/profile',
        builder: (context, state) => const ProfilePage(),
      ),
      GoRoute(path: '/tours', builder: (context, state) => const ToursPage()),
    ],
  );
});
