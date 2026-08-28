import 'package:flutter/material.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ventourkid_mobile/app/providers.dart';
import 'package:ventourkid_mobile/features/parent/data/models/parent_link_api_models.dart';
import 'package:ventourkid_mobile/features/parent/domain/repositories/parent_link_repository.dart';
import 'package:ventourkid_mobile/features/parent/presentation/widgets/parent_link_child_flow.dart';
import 'package:ventourkid_mobile/features/parent/presentation/widgets/parent_link_dob_field.dart';
import 'package:ventourkid_mobile/shared/theme/app_theme.dart';

class _FakeParentLinkRepository implements ParentLinkRepository {
  @override
  Future<ParentLinkPrerequisitesModel> getPrerequisites() async {
    return const ParentLinkPrerequisitesModel(
      hasParentProfile: true,
      hasPhoneNumber: true,
    );
  }

  @override
  Future<List<TripLinkActivityModel>> getTripLinkCandidates() async {
    return const [
      TripLinkActivityModel(
        operationPlanId: 'plan-1',
        tourName: 'Tour test DOB',
        schoolName: 'Trường A',
        tourDate: '2026-09-01',
      ),
    ];
  }

  @override
  Future<TripLinkOtpResultModel> sendTripLinkOtp({
    required String operationPlanId,
    required TripLinkStudentMatchRequest request,
  }) async {
    return const TripLinkOtpResultModel(
      rosterStudentId: 'student-1',
      emailMasked: 'p***@example.com',
      ttlSeconds: 300,
    );
  }

  @override
  Future<TripLinkVerifyResultModel> verifyTripLinkOtp({
    required String rosterStudentId,
    required String otpCode,
  }) async {
    return const TripLinkVerifyResultModel(rosterStudentId: 'student-1');
  }
}

Widget _app() {
  return ProviderScope(
    overrides: [
      parentLinkRepositoryProvider.overrideWithValue(
        _FakeParentLinkRepository(),
      ),
    ],
    child: MaterialApp(
      theme: AppTheme.light,
      locale: const Locale('vi'),
      supportedLocales: const [Locale('vi'), Locale('en')],
      localizationsDelegates: const [
        GlobalMaterialLocalizations.delegate,
        GlobalWidgetsLocalizations.delegate,
        GlobalCupertinoLocalizations.delegate,
      ],
      home: Scaffold(
        body: ParentLinkChildFlow(onLinked: ({expiresAt}) {}),
      ),
    ),
  );
}

void main() {
  testWidgets('shows dd / mm / yyyy slots without a 15052018 example', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(390, 844);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);

    await tester.pumpWidget(_app());
    await tester.pumpAndSettle();

    expect(find.text('dd'), findsOneWidget);
    expect(find.text('mm'), findsOneWidget);
    expect(find.text('yyyy'), findsOneWidget);
    expect(find.text('/'), findsNWidgets(2));
    expect(find.textContaining('15052018'), findsNothing);
  });

  testWidgets('typing digits into slots fills the date', (tester) async {
    tester.view.physicalSize = const Size(390, 844);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);

    await tester.pumpWidget(_app());
    await tester.pumpAndSettle();

    await tester.enterText(find.byKey(ParentLinkDobField.dayFieldKey), '15');
    await tester.enterText(find.byKey(ParentLinkDobField.monthFieldKey), '05');
    await tester.enterText(find.byKey(ParentLinkDobField.yearFieldKey), '2018');
    await tester.pumpAndSettle();

    expect(find.text('15'), findsOneWidget);
    expect(find.text('05'), findsOneWidget);
    expect(find.text('2018'), findsOneWidget);
  });

  testWidgets('calendar picker does not open a type-in date field', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(390, 844);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);

    await tester.pumpWidget(_app());
    await tester.pumpAndSettle();

    await tester.tap(find.byTooltip('Chọn từ lịch'));
    await tester.pumpAndSettle();

    expect(find.byType(DatePickerDialog), findsOneWidget);
    expect(find.byType(InputDatePickerFormField), findsNothing);
    expect(find.text('Nhập ngày'), findsNothing);
  });
}
