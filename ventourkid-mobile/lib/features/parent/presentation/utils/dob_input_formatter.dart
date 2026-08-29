import 'package:intl/intl.dart';

final parentLinkDobFormat = DateFormat('dd/MM/yyyy');

class DobSegments {
  const DobSegments({required this.day, required this.month, required this.year});

  final String day;
  final String month;
  final String year;

  String get composed {
    if (day.isEmpty && month.isEmpty && year.isEmpty) return '';
    return '$day/$month/$year';
  }
}

DobSegments splitDobDigits(String raw) {
  final digits = raw.replaceAll(RegExp(r'\D'), '');
  final clipped = digits.length > 8 ? digits.substring(0, 8) : digits;
  return DobSegments(
    day: clipped.substring(0, clipped.length.clamp(0, 2)),
    month: clipped.length <= 2 ? '' : clipped.substring(2, clipped.length.clamp(2, 4)),
    year: clipped.length <= 4 ? '' : clipped.substring(4),
  );
}

DobSegments splitDobDisplay(String raw) {
  final text = raw.trim();
  if (text.isEmpty) return const DobSegments(day: '', month: '', year: '');
  final parts = text.split('/');
  if (parts.length == 3) {
    return DobSegments(
      day: parts[0].replaceAll(RegExp(r'\D'), ''),
      month: parts[1].replaceAll(RegExp(r'\D'), ''),
      year: parts[2].replaceAll(RegExp(r'\D'), ''),
    );
  }
  return splitDobDigits(text);
}

DateTime? parseParentLinkDob(String? raw) {
  final text = raw?.trim() ?? '';
  if (!RegExp(r'^\d{2}/\d{2}/\d{4}$').hasMatch(text)) return null;
  try {
    final parsed = parentLinkDobFormat.parseStrict(text);
    if (parentLinkDobFormat.format(parsed) != text) return null;
    final today = DateTime.now();
    final latest = DateTime(today.year, today.month, today.day);
    if (parsed.isAfter(latest)) return null;
    if (parsed.year < today.year - 25) return null;
    return parsed;
  } on FormatException {
    return null;
  }
}
