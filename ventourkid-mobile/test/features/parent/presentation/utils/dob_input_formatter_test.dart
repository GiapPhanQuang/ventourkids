import 'package:flutter_test/flutter_test.dart';
import 'package:ventourkid_mobile/features/parent/presentation/utils/dob_input_formatter.dart';

void main() {
  test('splitDobDigits fills dd/mm/yyyy slots from typed digits', () {
    expect(splitDobDigits('').day, '');
    expect(splitDobDigits('1').day, '1');
    expect(splitDobDigits('15').day, '15');
    expect(splitDobDigits('1505').month, '05');
    expect(splitDobDigits('15052018').composed, '15/05/2018');
  });

  test('parses a complete dd/MM/yyyy date and rejects invalid ones', () {
    expect(parseParentLinkDob('15/05/2018'), DateTime(2018, 5, 15));
    expect(parseParentLinkDob('31/02/2018'), isNull);
    expect(parseParentLinkDob('2018-05-15'), isNull);
    expect(parseParentLinkDob('15052018'), isNull);
    expect(parseParentLinkDob('1/1/2016'), isNull);
    expect(parseParentLinkDob(''), isNull);
  });
}
