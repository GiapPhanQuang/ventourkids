import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../features/auth/presentation/login_page.dart';
import '../features/auth/presentation/register_page.dart';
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
      final isLoggingIn = state.uri.path == '/login';
      final isRegistering = state.uri.path == '/register';

      if (!isAuthenticated && !isLoggingIn && !isRegistering) {
        return '/login';
      }

      if (isAuthenticated && (isLoggingIn || isRegistering)) {
        return '/home';
      }

      return null;
    },
    routes: [
      GoRoute(path: '/login', builder: (context, state) => const LoginPage()),
      GoRoute(
        path: '/register',
        builder: (context, state) => const RegisterPage(),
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
