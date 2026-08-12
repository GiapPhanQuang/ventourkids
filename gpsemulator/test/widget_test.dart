import 'package:flutter_test/flutter_test.dart';
import 'package:gpsemulator/main.dart';

void main() {
  testWidgets('GPS emulator screen loads', (tester) async {
    await tester.pumpWidget(const GpsEmulatorApp());
    expect(find.text('VTK GPS Emulator'), findsOneWidget);
    expect(find.text('KẾT NỐI'), findsOneWidget);
    expect(find.textContaining('credentialRef'), findsWidgets);
    expect(find.textContaining('MQTT Password'), findsWidgets);
  });
}
