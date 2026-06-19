import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import 'package:ventourkid_mobile/app/app.dart';
import 'package:ventourkid_mobile/app/providers.dart';
import 'package:ventourkid_mobile/core/storage/secure_storage_service.dart';

class FakeSecureStorageService extends SecureStorageService {
  @override
  Future<String?> getAccessToken() async => null;
}

void main() {
  testWidgets('shows login page when no token exists', (
    WidgetTester tester,
  ) async {
    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          secureStorageServiceProvider.overrideWithValue(
            FakeSecureStorageService(),
          ),
        ],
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
}
