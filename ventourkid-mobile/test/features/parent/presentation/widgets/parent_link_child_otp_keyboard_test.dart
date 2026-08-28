import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ventourkid_mobile/app/providers.dart';
import 'package:ventourkid_mobile/features/parent/data/models/parent_link_api_models.dart';
import 'package:ventourkid_mobile/features/parent/domain/repositories/parent_link_repository.dart';
import 'package:ventourkid_mobile/features/parent/presentation/widgets/parent_link_child_flow.dart';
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
        tourName: 'Tour test OTP',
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

void main() {
  testWidgets(
    'OTP field can regain focus after keyboard dismiss while still focused',
    (tester) async {
      tester.view.physicalSize = const Size(390, 844);
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.resetPhysicalSize);
      addTearDown(tester.view.resetDevicePixelRatio);

      await tester.pumpWidget(
        ProviderScope(
          overrides: [
            parentLinkRepositoryProvider.overrideWithValue(
              _FakeParentLinkRepository(),
            ),
          ],
          child: MaterialApp(
            theme: AppTheme.light,
            home: Scaffold(
              body: ParentLinkChildFlow(onLinked: ({expiresAt}) {}),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      await tester.enterText(
        find.widgetWithText(TextFormField, 'Mã định danh học sinh (CCCD)'),
        '123456789',
      );
      await tester.tap(find.text('Xác minh & gửi OTP'));
      await tester.pumpAndSettle();

      expect(find.text('Mã OTP (6 chữ số)'), findsOneWidget);

      final otpFinder = find.byKey(const Key('parent-link-otp-field'));
      final textFieldFinder = find.descendant(
        of: otpFinder,
        matching: find.byType(TextField),
      );

      FocusNode otpFocus() =>
          tester.widget<TextField>(textFieldFinder).focusNode!;

      expect(otpFocus().hasFocus, isTrue);

      var sawUnfocus = false;
      var lostThenGained = false;
      otpFocus().addListener(() {
        if (!otpFocus().hasFocus) {
          sawUnfocus = true;
        } else if (sawUnfocus) {
          lostThenGained = true;
        }
      });

      // IME dismiss often leaves the field focused; tap must bounce focus
      // so the keyboard can be shown again.
      await tester.tap(otpFinder);
      await tester.pump();
      await tester.pump();
      await tester.pumpAndSettle();

      expect(lostThenGained, isTrue);
      expect(otpFocus().hasFocus, isTrue);
    },
  );
}
