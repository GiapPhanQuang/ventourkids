import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:ventourkid_mobile/app/providers.dart';
import 'package:ventourkid_mobile/features/parent/data/datasources/parent_dashboard_local_data_source.dart';
import 'package:ventourkid_mobile/features/parent/domain/entities/parent_dashboard.dart';
import 'package:ventourkid_mobile/features/parent/domain/repositories/parent_dashboard_repository.dart';
import 'package:ventourkid_mobile/features/parent/presentation/views/parent_dashboard_page.dart';
import 'package:ventourkid_mobile/shared/theme/app_theme.dart';

class _LocalOnlyParentDashboardRepository implements ParentDashboardRepository {
  const _LocalOnlyParentDashboardRepository({this.pendingTripLinks = const []});

  final List<ParentPendingTripLink> pendingTripLinks;

  @override
  Future<ParentDashboardData> getDashboard({String? selectedRosterStudentId, String? selectedTourId}) {
    return const ParentDashboardLocalDataSourceImpl()
        .getDashboard()
        .then((value) => value.copyWith(pendingTripLinks: pendingTripLinks));
  }

  @override
  Future<void> updateMedicalNote({required String rosterStudentId, required String? note, required String severity}) async {}
}

void main() {
  testWidgets('shows parent UC-PAR dashboard actions', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(390, 844);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    final router = GoRouter(
      initialLocation: '/parent/dashboard',
      routes: [
        GoRoute(
          path: '/parent/dashboard',
          builder: (context, state) => const ParentDashboardPage(),
        ),
      ],
    );
    addTearDown(router.dispose);

    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          parentDashboardRepositoryProvider.overrideWithValue(
            _LocalOnlyParentDashboardRepository(),
          ),
        ],
        child: MaterialApp.router(
          theme: AppTheme.light,
          routerConfig: router,
        ),
      ),
    );
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 300));

    expect(find.text('Bảng điều khiển phụ huynh'), findsOneWidget);
    expect(find.text('Không có tour nào đang diễn ra'), findsOneWidget);
    expect(find.text('Cảnh báo gần đây'), findsNothing);
    expect(find.text('Liên kết con'), findsOneWidget);
    expect(find.text('Livestream'), findsNothing);

    expect(find.text('Thêm thao tác'), findsOneWidget);

    await tester.scrollUntilVisible(
      find.text('Chưa có học sinh nào'),
      300,
      scrollable: find.byType(Scrollable).first,
    );
    expect(find.text('Chưa có học sinh nào'), findsOneWidget);

    final moreActions = find.text('Thêm thao tác');
    await tester.ensureVisible(moreActions);
    await tester.tap(moreActions);
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 300));

    expect(find.text('Livestream'), findsNothing);
    expect(find.text('Đăng ký khuôn mặt'), findsOneWidget);
    expect(find.text('Hồ sơ con'), findsOneWidget);
  });

  testWidgets('shows a blocked warning and disables linking for a passed activity', (tester) async {
    tester.view.physicalSize = const Size(390, 844);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    final router = GoRouter(
      initialLocation: '/parent/dashboard',
      routes: [
        GoRoute(
          path: '/parent/dashboard',
          builder: (context, state) => const ParentDashboardPage(),
        ),
      ],
    );
    addTearDown(router.dispose);

    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          parentDashboardRepositoryProvider.overrideWithValue(
            const _LocalOnlyParentDashboardRepository(
              pendingTripLinks: [
                ParentPendingTripLink(
                  operationPlanId: 'plan-passed',
                  tourName: 'Hoạt động đã qua',
                  tourDate: '2026-08-14',
                  linkAllowed: false,
                  blockingReason: 'TOUR_DATE_PASSED',
                ),
              ],
            ),
          ),
        ],
        child: MaterialApp.router(theme: AppTheme.light, routerConfig: router),
      ),
    );
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 300));

    await tester.scrollUntilVisible(
      find.text('Hoạt động đã quá ngày dự kiến, đang chờ đơn vị vận hành cập nhật.'),
      300,
      scrollable: find.byType(Scrollable).first,
    );
    expect(find.text('Hoạt động đã quá ngày dự kiến, đang chờ đơn vị vận hành cập nhật.'), findsOneWidget);
    final linkLabel = find.text('Liên kết học sinh');
    await tester.scrollUntilVisible(
      linkLabel,
      80,
      scrollable: find.byType(Scrollable).first,
    );
    expect(linkLabel, findsOneWidget);
    final linkButton = find.ancestor(
      of: linkLabel,
      matching: find.byWidgetPredicate((widget) => widget is ButtonStyleButton),
    );
    expect(linkButton, findsOneWidget);
    expect(tester.widget<ButtonStyleButton>(linkButton).onPressed, isNull);
  });
}
