import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:ventourkid_mobile/app/providers.dart';
import 'package:ventourkid_mobile/app/route_guards.dart';
import 'package:ventourkid_mobile/features/auth/data/models/accept_invitation_model.dart';
import 'package:ventourkid_mobile/features/auth/domain/entities/register_draft.dart';
import 'package:ventourkid_mobile/features/auth/domain/repositories/auth_repository.dart';
import 'package:ventourkid_mobile/shared/widgets/app_back_leading.dart';

void main() {
  GoRouter router() {
    return GoRouter(
      initialLocation: '/tracking',
      routes: [
        GoRoute(
          path: '/tracking',
          builder: (context, state) => Scaffold(
            appBar: AppBar(leading: const RoleHomeBackLeading()),
            body: const Text('tracking'),
          ),
        ),
        GoRoute(
          path: '/guide/dashboard',
          builder: (context, state) => const Text('guide-home'),
        ),
        GoRoute(
          path: '/teacher/dashboard',
          builder: (context, state) => const Text('teacher-home'),
        ),
        GoRoute(
          path: '/parent/dashboard',
          builder: (context, state) => const Text('parent-home'),
        ),
      ],
    );
  }

  Future<void> pumpRole(WidgetTester tester, String role) async {
    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          routeGuardsProvider.overrideWithValue(_Guards(role: role)),
        ],
        child: MaterialApp.router(routerConfig: router()),
      ),
    );
    await tester.pumpAndSettle();
  }

  testWidgets('HDV back from tracking goes to guide home, not parent', (
    tester,
  ) async {
    await pumpRole(tester, 'TOUR_GUIDE');
    await tester.tap(find.byTooltip('Quay lại'));
    await tester.pumpAndSettle();

    expect(find.text('guide-home'), findsOneWidget);
    expect(find.text('parent-home'), findsNothing);
  });

  testWidgets('teacher back from tracking goes to teacher home, not parent', (
    tester,
  ) async {
    await pumpRole(tester, 'TEACHER');
    await tester.tap(find.byTooltip('Quay lại'));
    await tester.pumpAndSettle();

    expect(find.text('teacher-home'), findsOneWidget);
    expect(find.text('parent-home'), findsNothing);
  });
}

class _Guards extends RouteGuards {
  _Guards({required this.role}) : super(_UnusedAuth());

  final String role;

  @override
  Future<bool> get isAuthenticated async => true;

  @override
  Future<String?> get userRole async => role;
}

class _UnusedAuth implements AuthRepository {
  @override
  dynamic noSuchMethod(Invocation invocation) => super.noSuchMethod(invocation);

  @override
  Future<String?> getUserRole() async => null;

  @override
  Future<bool> isAuthenticated() async => true;

  @override
  Future<void> confirmSessionWithServer() async {}

  @override
  Future<void> login({
    required String identifier,
    required String password,
  }) async {}

  @override
  Future<void> logout() async {}

  @override
  Future<void> googleLogin({required String googleToken}) async {}

  @override
  Future<void> register(RegisterDraft draft, String otpCode) async {}

  @override
  Future<void> sendRegisterOtp({required String identifier}) async {}

  @override
  Future<void> sendPasswordResetOtp({required String email}) async {}

  @override
  Future<void> resetPassword({
    required String email,
    required String otpCode,
    required String newPassword,
    required String confirmPassword,
  }) async {}

  @override
  Future<AcceptInvitationModel> acceptInvitation({required String token}) {
    throw UnimplementedError();
  }

  @override
  Future<void> setInvitationPassword({
    required String challengeToken,
    required String newPassword,
    required String confirmPassword,
  }) async {}

  @override
  Future<String?> getAccountId() async => null;
}
