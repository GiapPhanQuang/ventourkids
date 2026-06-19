import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../features/auth/presentation/forgot_password_page.dart';
import '../features/auth/data/auth_api_service.dart';
import '../features/auth/presentation/login_page.dart';
import '../features/auth/presentation/register_parent_page.dart';
import '../features/auth/presentation/verify_otp_page.dart';
import '../features/home/presentation/home_page.dart';
import '../features/profile/presentation/profile_page.dart';
import '../features/tour/presentation/tours_page.dart';
import 'providers.dart';

final appRouterProvider = Provider<GoRouter>((ref) {
  final secureStorageService = ref.watch(secureStorageServiceProvider);

  return GoRouter(
    initialLocation: '/home',
    redirect: (context, state) async {
      final token = await secureStorageService.getAccessToken();
      final isAuthenticated = token != null && token.isNotEmpty;
      final isAuthRoute = {
        '/login',
        '/register-parent',
        '/forgot-password',
        '/verify-otp',
      }.contains(state.uri.path);

      if (!isAuthenticated && !isAuthRoute) {
        return '/login';
      }

      if (isAuthenticated && isAuthRoute) {
        return '/home';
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
            phoneNumber: state.uri.queryParameters['phone'],
          );
        },
      ),
      GoRoute(path: '/home', builder: (context, state) => const HomePage()),
      GoRoute(
        path: '/profile',
        builder: (context, state) => const ProfilePage(),
      ),
      GoRoute(path: '/tours', builder: (context, state) => const ToursPage()),
    ],
  );
});
