import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ventourkid_mobile/features/incident/presentation/widgets/incident_classification_guide_sheet.dart';
import 'package:ventourkid_mobile/shared/theme/app_theme.dart';

void main() {
  testWidgets('help button opens classification guide with scoring table', (
    tester,
  ) async {
    await tester.pumpWidget(
      MaterialApp(
        theme: AppTheme.light,
        home: Scaffold(
          appBar: AppBar(
            title: const Text('Báo cáo sự cố'),
            actions: const [IncidentClassificationHelpButton()],
          ),
          body: const SizedBox.shrink(),
        ),
      ),
    );

    await tester.tap(find.byTooltip('Hướng dẫn phân loại sự cố'));
    await tester.pumpAndSettle();

    expect(find.text('Hướng dẫn phân loại sự cố'), findsWidgets);
    expect(find.text('Cách chấm mức độ'), findsOneWidget);
    expect(find.text('A. An toàn người'), findsOneWidget);
  });
}
