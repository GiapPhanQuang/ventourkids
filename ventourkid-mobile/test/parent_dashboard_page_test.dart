import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ventourkid_mobile/features/parent/presentation/views/parent_dashboard_page.dart';
import 'package:ventourkid_mobile/shared/theme/app_theme.dart';

void main() {
  testWidgets('hiển thị dashboard phụ huynh hoàn toàn bằng tiếng Việt', (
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
    await tester.pump();

    expect(find.text('Bảng điều khiển phụ huynh'), findsOneWidget);
    expect(find.text('HÀNH TRÌNH ĐANG DIỄN RA'), findsOneWidget);
    expect(find.text('Đang di chuyển'), findsOneWidget);
    expect(find.text('Truy cập nhanh'), findsOneWidget);
    expect(find.text('Parent Dashboard'), findsNothing);
    expect(find.text('Quick Access'), findsNothing);

    await tester.drag(
      find.byKey(const Key('parent-dashboard-scroll')),
      const Offset(0, -900),
    );
    await tester.pump(const Duration(milliseconds: 500));

    expect(find.text('Hồ sơ của con'), findsOneWidget);
    expect(find.text('Cảnh báo gần đây'), findsOneWidget);
    expect(find.text('Đã xác nhận đón trẻ'), findsOneWidget);
    expect(find.text('Recent Alerts'), findsNothing);
  });
}
