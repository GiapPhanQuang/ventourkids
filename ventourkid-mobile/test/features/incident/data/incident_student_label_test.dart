import 'package:flutter_test/flutter_test.dart';
import 'package:ventourkid_mobile/features/incident/data/mappers/incident_student_label.dart';

void main() {
  test('parses affectedStudents display names from the API payload', () {
    final names = parseAffectedStudentNames({
      'affectedStudents': [
        {'id': 'stu-1', 'displayName': 'Nguyễn Văn An'},
        {'id': 'stu-2', 'displayName': '  Trần Thị Bình  '},
      ],
    });

    expect(names['stu-1'], 'Nguyễn Văn An');
    expect(names['stu-2'], 'Trần Thị Bình');
  });

  test('uses API display name instead of the create-form placeholder', () {
    expect(
      resolveIncidentStudentLabel(
        studentId: 'stu-1',
        namesFromApi: const {'stu-1': 'Nguyễn Văn An'},
      ),
      'Nguyễn Văn An',
    );
    expect(
      resolveIncidentStudentLabel(studentId: 'stu-1'),
      isNot('Học sinh đã chọn'),
    );
  });
}
