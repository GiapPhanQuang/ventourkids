import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import 'package:ventourkid_mobile/app/app.dart';
import 'package:ventourkid_mobile/app/providers.dart';
import 'package:ventourkid_mobile/core/storage/token_storage.dart';

class FakeTokenStorage implements TokenStorage {
  FakeTokenStorage({this.accessToken, this.refreshToken});

  String? accessToken;
  String? refreshToken;

  @override
  Future<String?> getAccessToken() async => accessToken;

  @override
  Future<String?> getRefreshToken() async => refreshToken;

  @override
  Future<void> saveAccessToken(String token) async {
    accessToken = token;
  }

  @override
  Future<void> saveRefreshToken(String token) async {
    refreshToken = token;
  }

  @override
  Future<void> clearTokens() async {
    accessToken = null;
    refreshToken = null;
  }
}

void main() {
  testWidgets('shows login page when no token exists', (
    WidgetTester tester,
  ) async {
    await tester.pumpWidget(
      ProviderScope(
        overrides: [tokenStorageProvider.overrideWithValue(FakeTokenStorage())],
        child: const VentourKidApp(),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('VENTOURKIDS'), findsOneWidget);
    expect(
      find.text('Email hoặc số điện thoại', findRichText: true),
      findsOneWidget,
    );
    expect(find.text('Chưa có tài khoản? Đăng ký phụ huynh'), findsOneWidget);
  });

  testWidgets('shows parent dashboard when repository session exists', (
    WidgetTester tester,
  ) async {
    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          tokenStorageProvider.overrideWithValue(
            FakeTokenStorage(
              accessToken: 'access-token',
              refreshToken: 'refresh-token',
            ),
          ),
        ],
        child: const VentourKidApp(),
      ),
    );
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 500));

    expect(find.text('Bảng điều khiển phụ huynh'), findsOneWidget);
  });
}
