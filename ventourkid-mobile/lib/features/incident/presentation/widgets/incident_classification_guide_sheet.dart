import 'package:flutter/material.dart';

import '../../../../shared/theme/app_theme.dart';
import '../../domain/entities/incident_severity.dart';
import '../../domain/entities/incident_type.dart';

/// Field guide for picking incident type + severity (UC-INC-01).
class IncidentClassificationGuideSheet extends StatelessWidget {
  const IncidentClassificationGuideSheet({super.key});

  static Future<void> show(BuildContext context) {
    return showModalBottomSheet<void>(
      context: context,
      isScrollControlled: true,
      useSafeArea: true,
      backgroundColor: AppTheme.surface,
      shape: const RoundedRectangleBorder(
        borderRadius: BorderRadius.vertical(top: Radius.circular(20)),
      ),
      builder: (_) => const IncidentClassificationGuideSheet(),
    );
  }

  @override
  Widget build(BuildContext context) {
    final height = MediaQuery.sizeOf(context).height * 0.92;
    return SizedBox(
      height: height,
      child: Column(
        children: [
          const SizedBox(height: 8),
          Container(
            width: 40,
            height: 4,
            decoration: BoxDecoration(
              color: AppTheme.neutral300,
              borderRadius: BorderRadius.circular(AppTheme.radiusPill),
            ),
          ),
          Padding(
            padding: const EdgeInsets.fromLTRB(8, 4, 4, 0),
            child: Row(
              children: [
                const SizedBox(width: 8),
                Expanded(
                  child: Text(
                    'Hướng dẫn phân loại sự cố',
                    style: Theme.of(context).textTheme.titleMedium,
                  ),
                ),
                IconButton(
                  tooltip: 'Đóng',
                  onPressed: () => Navigator.of(context).pop(),
                  icon: Icon(
                    Icons.close_rounded,
                    color: AppTheme.onSurfaceVariant,
                  ),
                ),
              ],
            ),
          ),
          Expanded(
            child: ListView(
              padding: const EdgeInsets.fromLTRB(16, 0, 16, 24),
              children: [
                Text(
                  'Loại sự cố là việc gì xảy ra. Mức độ là cần can thiệp đến đâu. '
                  'Cùng một loại (ví dụ chấn thương) có thể Thấp hoặc Cao tuỳ quan sát.',
                  style: Theme.of(context).textTheme.bodySmall?.copyWith(
                    color: AppTheme.onSurfaceVariant,
                  ),
                ),
                const SizedBox(height: 16),
                Text(
                  'Cách chấm mức độ',
                  style: Theme.of(context).textTheme.titleSmall,
                ),
                const SizedBox(height: 6),
                Text(
                  'Trả lời 5 câu. Lấy mức cao nhất. Phân vân thì chọn cao hơn '
                  '(đối tượng là trẻ em). Không lấy trung bình.',
                  style: Theme.of(context).textTheme.bodySmall?.copyWith(
                    color: AppTheme.onSurfaceVariant,
                  ),
                ),
                const SizedBox(height: 10),
                const _ScoreTable(),
                const SizedBox(height: 20),
                Text(
                  'Ý nghĩa từng mức',
                  style: Theme.of(context).textTheme.titleSmall,
                ),
                const SizedBox(height: 8),
                ...IncidentSeverity.selectableOnCreate.map(
                  (severity) => Padding(
                    padding: const EdgeInsets.only(bottom: 8),
                    child: _SeverityMeaningCard(severity: severity),
                  ),
                ),
                const SizedBox(height: 16),
                Text(
                  'Ví dụ theo loại',
                  style: Theme.of(context).textTheme.titleSmall,
                ),
                const SizedBox(height: 4),
                Text(
                  'Hệ thống gợi ý mức mặc định khi chọn loại. Bạn được hạ hoặc nâng theo 5 câu trên.',
                  style: Theme.of(context).textTheme.bodySmall?.copyWith(
                    color: AppTheme.onSurfaceVariant,
                  ),
                ),
                const SizedBox(height: 8),
                ..._typeExamples.map(_TypeExampleTile.new),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

class _ScoreTable extends StatelessWidget {
  const _ScoreTable();

  static const _rows = <(String, String, String, String)>[
    (
      'A. An toàn người',
      'Sơ cứu xong, đi tiếp',
      'Theo dõi / nghỉ chặng',
      'Cần viện, chấn thương đầu, dị ứng nặng',
    ),
    (
      'B. Phạm vi',
      '1 học sinh',
      '1 nhóm / 1 xe',
      'Cả đoàn hoặc nhiều HS',
    ),
    (
      'C. Xử lý tại chỗ',
      'HDV + GV tự xử',
      'Cần Tour Manager',
      'Viện / công an / phụ huynh đón gấp',
    ),
    (
      'D. Lịch trình',
      'Trễ dưới 15 phút',
      'Mất / dời 1 điểm',
      'Xe không chạy, kẹt tối muộn',
    ),
    (
      'E. Báo phụ huynh',
      'Nội bộ / không cần',
      'Báo sau khi ổn',
      'Phải báo ngay',
    ),
  ];

  @override
  Widget build(BuildContext context) {
    final headerStyle = Theme.of(context).textTheme.labelSmall?.copyWith(
      fontWeight: FontWeight.w800,
      color: AppTheme.ink,
    );
    final cellStyle = Theme.of(context).textTheme.labelSmall?.copyWith(
      color: AppTheme.onSurfaceVariant,
      height: 1.3,
    );

    return Container(
      decoration: BoxDecoration(
        color: AppTheme.surfaceLow,
        borderRadius: BorderRadius.circular(AppTheme.radiusMd),
        border: Border.all(color: AppTheme.neutral200),
      ),
      child: SingleChildScrollView(
        scrollDirection: Axis.horizontal,
        child: ConstrainedBox(
          constraints: const BoxConstraints(minWidth: 560),
          child: DataTable(
            headingRowHeight: 36,
            dataRowMinHeight: 44,
            dataRowMaxHeight: 72,
            columnSpacing: 12,
            horizontalMargin: 12,
            headingRowColor: WidgetStateProperty.all(AppTheme.primarySoft),
            columns: [
              DataColumn(label: Text('Câu hỏi', style: headerStyle)),
              DataColumn(
                label: Text(
                  IncidentSeverity.low.label,
                  style: headerStyle?.copyWith(color: IncidentSeverity.low.color),
                ),
              ),
              DataColumn(
                label: Text(
                  IncidentSeverity.medium.label,
                  style: headerStyle?.copyWith(
                    color: IncidentSeverity.medium.color,
                  ),
                ),
              ),
              DataColumn(
                label: Text(
                  IncidentSeverity.high.label,
                  style: headerStyle?.copyWith(color: IncidentSeverity.high.color),
                ),
              ),
            ],
            rows: _rows
                .map(
                  (row) => DataRow(
                    cells: [
                      DataCell(
                        SizedBox(
                          width: 108,
                          child: Text(
                            row.$1,
                            style: cellStyle?.copyWith(
                              fontWeight: FontWeight.w700,
                              color: AppTheme.ink,
                            ),
                          ),
                        ),
                      ),
                      DataCell(SizedBox(width: 120, child: Text(row.$2, style: cellStyle))),
                      DataCell(SizedBox(width: 120, child: Text(row.$3, style: cellStyle))),
                      DataCell(SizedBox(width: 140, child: Text(row.$4, style: cellStyle))),
                    ],
                  ),
                )
                .toList(),
          ),
        ),
      ),
    );
  }
}

class _SeverityMeaningCard extends StatelessWidget {
  const _SeverityMeaningCard({required this.severity});

  final IncidentSeverity severity;

  String get _meaning => switch (severity) {
        IncidentSeverity.low => 'Xử lý tại chỗ, không lệch tour.',
        IncidentSeverity.medium => 'Cần Tour Manager điều phối; có thể lệch 1 chặng.',
        IncidentSeverity.high =>
          'An toàn học sinh bị đe dọa hoặc tour không tiếp tục bình thường.',
        IncidentSeverity.critical => 'Xử lý theo luồng khẩn cấp riêng.',
      };

  @override
  Widget build(BuildContext context) {
    return Container(
      width: double.infinity,
      padding: const EdgeInsets.all(12),
      decoration: BoxDecoration(
        color: severity.color.withValues(alpha: 0.08),
        borderRadius: BorderRadius.circular(AppTheme.radiusMd),
        border: Border.all(color: severity.color.withValues(alpha: 0.28)),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            severity.label,
            style: Theme.of(context).textTheme.labelLarge?.copyWith(
              color: severity.color,
              fontWeight: FontWeight.w800,
            ),
          ),
          const SizedBox(height: 2),
          Text(
            _meaning,
            style: Theme.of(context).textTheme.bodySmall?.copyWith(height: 1.35),
          ),
        ],
      ),
    );
  }
}

class _TypeExample {
  const _TypeExample({
    required this.type,
    required this.defaultHint,
    required this.low,
    required this.medium,
    required this.high,
  });

  final IncidentType type;
  final String defaultHint;
  final String low;
  final String medium;
  final String high;
}

const _typeExamples = [
  _TypeExample(
    type: IncidentType.medical,
    defaultHint: 'mặc định Cao',
    low: 'Đau bụng nhẹ, say xe 1 lần rồi ổn, sốt dưới 38°C không mệt.',
    medium: 'Sốt 38–39°C, hen nhẹ có thuốc và đáp ứng, đau đầu kéo dài.',
    high: 'Co giật, khó thở không đỡ, dị ứng nặng, sốt cao + li bì.',
  ),
  _TypeExample(
    type: IncidentType.injury,
    defaultHint: 'mặc định Cao',
    low: 'Trầy gối, bầm tay, sơ cứu xong đi lại được.',
    medium: 'Bong gân, cắt nông cần băng và theo dõi.',
    high: 'Đập đầu, nghi gãy xương, chảy máu không cầm.',
  ),
  _TypeExample(
    type: IncidentType.behavioral,
    defaultHint: 'mặc định Trung bình',
    low: 'Cãi nhau nhỏ, nhắc nhở là xong.',
    medium: 'Gây rối nhóm, phải tách học sinh. Đã tìm thấy trong tầm mắt.',
    high: 'Bạo lực có thương tích, tự hại, cần đón về / công an.',
  ),
  _TypeExample(
    type: IncidentType.delay,
    defaultHint: 'mặc định Thấp',
    low: 'Kẹt xe 10–15 phút, bù được.',
    medium: 'Ăn trễ, bỏ 1 điểm phụ, cần chỉnh giờ.',
    high: 'Xe hỏng giữa đường, đoàn kẹt tối muộn.',
  ),
  _TypeExample(
    type: IncidentType.propertyDamage,
    defaultHint: 'mặc định Trung bình',
    low: 'Ghế rách, đồ cá nhân vỡ — không ảnh hưởng an toàn.',
    medium: 'Kính xe nứt, thiết bị thuê hỏng, cần bồi thường.',
    high: 'Nổ lốp, hỏng phanh, cửa xe không đóng.',
  ),
  _TypeExample(
    type: IncidentType.other,
    defaultHint: 'mặc định Thấp',
    low: 'Chấm theo 5 câu A–E.',
    medium: 'Chấm theo 5 câu A–E.',
    high: 'Chấm theo 5 câu A–E. Đừng dùng Khác nếu đã khớp loại trên.',
  ),
];

class _TypeExampleTile extends StatelessWidget {
  const _TypeExampleTile(this.example);

  final _TypeExample example;

  @override
  Widget build(BuildContext context) {
    return Theme(
      data: Theme.of(context).copyWith(dividerColor: Colors.transparent),
      child: Container(
        margin: const EdgeInsets.only(bottom: 8),
        decoration: BoxDecoration(
          color: AppTheme.surfaceLow,
          borderRadius: BorderRadius.circular(AppTheme.radiusMd),
          border: Border.all(color: AppTheme.neutral200),
        ),
        child: ExpansionTile(
          tilePadding: const EdgeInsets.symmetric(horizontal: 12),
          childrenPadding: const EdgeInsets.fromLTRB(12, 0, 12, 12),
          title: Text(
            example.type.label,
            style: Theme.of(context).textTheme.titleSmall,
          ),
          subtitle: Text(
            example.defaultHint,
            style: Theme.of(context).textTheme.labelSmall?.copyWith(
              color: AppTheme.onSurfaceVariant,
            ),
          ),
          children: [
            _ExampleLine(severity: IncidentSeverity.low, text: example.low),
            const SizedBox(height: 6),
            _ExampleLine(
              severity: IncidentSeverity.medium,
              text: example.medium,
            ),
            const SizedBox(height: 6),
            _ExampleLine(severity: IncidentSeverity.high, text: example.high),
          ],
        ),
      ),
    );
  }
}

class _ExampleLine extends StatelessWidget {
  const _ExampleLine({required this.severity, required this.text});

  final IncidentSeverity severity;
  final String text;

  @override
  Widget build(BuildContext context) {
    return Row(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Container(
          width: 88,
          padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 4),
          decoration: BoxDecoration(
            color: severity.color.withValues(alpha: 0.12),
            borderRadius: BorderRadius.circular(AppTheme.radiusSm),
          ),
          child: Text(
            severity.label,
            textAlign: TextAlign.center,
            style: Theme.of(context).textTheme.labelSmall?.copyWith(
              color: severity.color,
              fontWeight: FontWeight.w800,
            ),
          ),
        ),
        const SizedBox(width: 8),
        Expanded(
          child: Text(
            text,
            style: Theme.of(context).textTheme.bodySmall?.copyWith(height: 1.35),
          ),
        ),
      ],
    );
  }
}

class IncidentClassificationHelpButton extends StatelessWidget {
  const IncidentClassificationHelpButton({
    super.key,
    this.compact = false,
  });

  final bool compact;

  @override
  Widget build(BuildContext context) {
    return IconButton(
      tooltip: 'Hướng dẫn phân loại sự cố',
      visualDensity: compact ? VisualDensity.compact : VisualDensity.standard,
      padding: compact ? EdgeInsets.zero : null,
      constraints: compact
          ? const BoxConstraints(minWidth: 32, minHeight: 32)
          : null,
      icon: Icon(
        Icons.help_outline_rounded,
        size: compact ? 18 : 22,
        color: AppTheme.primary,
      ),
      onPressed: () => IncidentClassificationGuideSheet.show(context),
    );
  }
}
