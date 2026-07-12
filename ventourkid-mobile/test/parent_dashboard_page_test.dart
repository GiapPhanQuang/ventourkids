import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ventourkid_mobile/features/parent/presentation/views/parent_dashboard_page.dart';
import 'package:ventourkid_mobile/shared/theme/app_theme.dart';

void main() {
  testWidgets('shows parent UC-PAR dashboard actions and details', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(390, 844);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);

    await tester.pumpWidget(
      ProviderScope(
        child: MaterialApp(
          theme: AppTheme.light,
          home: const ParentDashboardPage(),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('Bảng điều khiển phụ huynh'), findsOneWidget);
    expect(find.text('HÀNH TRÌNH ĐANG DIỄN RA'), findsOneWidget);
    expect(find.text('Liên kết con'), findsOneWidget);
    expect(find.text('Ủy quyền'), findsOneWidget);
    expect(find.text('Chuyến đi'), findsOneWidget);
    expect(find.text('Livestream'), findsOneWidget);

    await tester.ensureVisible(find.text('Ủy quyền'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Ủy quyền'));
    await tester.pumpAndSettle();

    expect(find.text('Trạng thái uy quyen'), findsOneWidget);
    expect(find.text('Điểm danh khuôn mặt'), findsOneWidget);
    expect(find.text('Tracker cá nhân'), findsOneWidget);
    expect(find.textContaining('Phụ huynh không thay đổi'), findsOneWidget);
  });
}
