import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../../app/providers.dart';
import '../../../../shared/theme/app_theme.dart';
import '../../../../shared/widgets/app_back_leading.dart';
import '../../../../shared/widgets/parent_ui.dart';

/// Screen 3.2.39 — Missing Student Alert (UC-EMG-01, BR-103).
class MissingStudentAlertScreen extends ConsumerStatefulWidget {
  const MissingStudentAlertScreen({super.key, required this.tourId});

  final String tourId;

  @override
  ConsumerState<MissingStudentAlertScreen> createState() =>
      _MissingStudentAlertScreenState();
}

class _MissingStudentAlertScreenState
    extends ConsumerState<MissingStudentAlertScreen> {
  final _lastSeenController = TextEditingController();
  final _vehicleIdController = TextEditingController();
  final _studentDeviceIdController = TextEditingController();
  String? _selectedStudentId;
  String _trackerType = 'VEHICLE_GPS';
  bool _isSubmitting = false;

  final List<Map<String, String>> _students = [
    {'id': '11111111-1111-1111-1111-111111111101', 'name': 'Nguyễn Văn An'},
    {'id': '11111111-1111-1111-1111-111111111102', 'name': 'Trần Thị Bình'},
    {'id': '11111111-1111-1111-1111-111111111103', 'name': 'Lê Minh Châu'},
  ];

  @override
  void dispose() {
    _lastSeenController.dispose();
    _vehicleIdController.dispose();
    _studentDeviceIdController.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: AppTheme.surfaceLight,
      appBar: AppBar(
        leading: buildAppBackLeading(context, color: Colors.white),
        backgroundColor: AppTheme.accentRed,
        foregroundColor: Colors.white,
        title: const Row(
          children: [
            Icon(Icons.warning_amber_rounded, color: Colors.white),
            SizedBox(width: 8),
            Flexible(
              child: Text(
                'Báo cáo mất học sinh',
                style: TextStyle(
                  color: Colors.white,
                  fontWeight: FontWeight.w800,
                  fontSize: 16,
                ),
              ),
            ),
          ],
        ),
        iconTheme: const IconThemeData(color: Colors.white),
      ),
      body: SafeArea(
        child: ListView(
          padding: const EdgeInsets.fromLTRB(16, 20, 16, 32),
          children: [
            const ParentBanner(
              icon: Icons.campaign_outlined,
              tone: ParentBannerTone.danger,
              text:
                  'Hành động này sẽ ngay lập tức thông báo khẩn cấp đến Tour Manager, giáo viên phụ trách và toàn bộ nhóm. Chỉ dùng khi thực sự không tìm thấy học sinh.',
            ),
            const SizedBox(height: 20),
            ParentCard(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  Text(
                    'Chọn học sinh *',
                    style: Theme.of(context).textTheme.labelLarge?.copyWith(
                          color: AppTheme.onSurfaceVariant,
                        ),
                  ),
                  const SizedBox(height: 8),
                  DropdownButtonFormField<String>(
                    key: ValueKey(_selectedStudentId ?? 'none'),
                    initialValue: _selectedStudentId,
                    isExpanded: true,
                    decoration: const InputDecoration(
                      hintText: 'Chọn học sinh bị mất liên lạc',
                    ),
                    items: _students
                        .map(
                          (s) => DropdownMenuItem(
                            value: s['id'],
                            child: Text(s['name']!),
                          ),
                        )
                        .toList(),
                    onChanged: (v) => setState(() => _selectedStudentId = v),
                  ),
                  const SizedBox(height: 16),
                  Text(
                    'Nhìn thấy lần cuối ở đâu?',
                    style: Theme.of(context).textTheme.labelLarge?.copyWith(
                          color: AppTheme.onSurfaceVariant,
                        ),
                  ),
                  const SizedBox(height: 8),
                  TextFormField(
                    controller: _lastSeenController,
                    maxLines: 3,
                    decoration: const InputDecoration(
                      hintText:
                          'VD: Khu vực bãi biển số 2 lúc 10:30, mặc áo xanh…',
                    ),
                  ),
                  const SizedBox(height: 16),
                  Text(
                    'Nguồn vị trí hỗ trợ',
                    style: Theme.of(context).textTheme.labelLarge?.copyWith(
                          color: AppTheme.onSurfaceVariant,
                        ),
                  ),
                  const SizedBox(height: 8),
                  SegmentedButton<String>(
                    segments: const [
                      ButtonSegment(
                        value: 'VEHICLE_GPS',
                        icon: Icon(Icons.directions_bus),
                        label: Text('GPS xe'),
                      ),
                      ButtonSegment(
                        value: 'STUDENT_GPS',
                        icon: Icon(Icons.watch),
                        label: Text('GPS cá nhân'),
                      ),
                      ButtonSegment(
                        value: 'NONE',
                        icon: Icon(Icons.location_off),
                        label: Text('Không có'),
                      ),
                    ],
                    selected: {_trackerType},
                    onSelectionChanged: (values) {
                      setState(() => _trackerType = values.first);
                    },
                    style: ButtonStyle(
                      foregroundColor: WidgetStateProperty.resolveWith((
                        states,
                      ) {
                        if (states.contains(WidgetState.selected)) {
                          return Colors.white;
                        }
                        return AppTheme.onSurfaceVariant;
                      }),
                      backgroundColor: WidgetStateProperty.resolveWith((
                        states,
                      ) {
                        if (states.contains(WidgetState.selected)) {
                          return AppTheme.accentRed;
                        }
                        return AppTheme.neutral100;
                      }),
                    ),
                  ),
                  const SizedBox(height: 10),
                  if (_trackerType == 'VEHICLE_GPS')
                    TextFormField(
                      controller: _vehicleIdController,
                      decoration: const InputDecoration(
                        hintText: 'ID xe / thiết bị GPS xe nếu có',
                      ),
                    ),
                  if (_trackerType == 'STUDENT_GPS')
                    TextFormField(
                      controller: _studentDeviceIdController,
                      decoration: const InputDecoration(
                        hintText: 'ID thiết bị GPS cá nhân nếu có',
                      ),
                    ),
                ],
              ),
            ),
            const SizedBox(height: 24),
            FilledButton.icon(
              onPressed: _selectedStudentId == null || _isSubmitting
                  ? null
                  : _submit,
              style: FilledButton.styleFrom(
                backgroundColor: AppTheme.accentRed,
                foregroundColor: Colors.white,
                minimumSize: const Size.fromHeight(52),
              ),
              icon: const Icon(Icons.warning_rounded),
              label: Text(
                _isSubmitting ? 'Đang gửi…' : 'Gửi cảnh báo khẩn cấp',
              ),
            ),
          ],
        ),
      ),
    );
  }

  Future<void> _submit() async {
    if (_selectedStudentId == null) return;

    if (widget.tourId.isEmpty) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(
          content: Text(
            'Không xác định được tour hiện tại. Vui lòng mở màn hình này từ tour đang chạy.',
          ),
          backgroundColor: AppTheme.accentOrange,
        ),
      );
      return;
    }

    setState(() => _isSubmitting = true);

    final vehicleId = _vehicleIdController.text.trim();
    final studentDeviceId = _studentDeviceIdController.text.trim();

    final success = await ref
        .read(incidentViewModelProvider.notifier)
        .handleMissingStudent(
          tourId: widget.tourId,
          missingStudentId: _selectedStudentId!,
          lastSeenDescription: _lastSeenController.text.trim().isEmpty
              ? null
              : _lastSeenController.text.trim(),
          trackerType: _trackerType,
          vehicleId: vehicleId.isEmpty ? null : vehicleId,
          studentDeviceId: studentDeviceId.isEmpty ? null : studentDeviceId,
        );

    if (!mounted) return;

    setState(() => _isSubmitting = false);

    if (success) {
      _showSuccessDialog();
      return;
    }

    final errMsg = ref.read(incidentViewModelProvider).errorMessage;
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(
        content: Text(errMsg ?? 'Gửi cảnh báo thất bại, vui lòng thử lại'),
        backgroundColor: AppTheme.accentRed,
      ),
    );
  }

  void _showSuccessDialog() {
    showDialog<void>(
      context: context,
      barrierDismissible: false,
      builder: (ctx) => AlertDialog(
        backgroundColor: AppTheme.surface,
        title: const Row(
          children: [
            Icon(Icons.check_circle, color: AppTheme.accentGreen),
            SizedBox(width: 8),
            Expanded(child: Text('Đã gửi cảnh báo')),
          ],
        ),
        content: const Text(
          'Cảnh báo khẩn cấp đã được gửi đến Tour Manager và toàn bộ nhóm. '
          'Vui lòng tiếp tục tìm kiếm và chờ hướng dẫn.',
        ),
        actions: [
          TextButton(
            onPressed: () {
              Navigator.of(ctx).pop();
              context.pop();
            },
            child: const Text('OK'),
          ),
        ],
      ),
    );
  }
}
