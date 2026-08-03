import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../../app/providers.dart';
import '../../../../shared/widgets/app_back_leading.dart';

/// Screen 3.2.39 — Missing Student Alert (UC-EMG-01, BR-103).
///
/// CRITICAL emergency flow — should be as simple and fast as possible.
/// Auto-submits with minimum required information. Server auto-attaches
/// tracker and checkpoint context.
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

  // Placeholder students — replace with roster provider when wired.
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
      backgroundColor: const Color(0xFF0F1117),
      appBar: AppBar(
        leading: buildAppBackLeading(context, color: Colors.white),
        backgroundColor: const Color(0xFF7B0000),
        title: const Row(
          children: [
            Icon(Icons.warning_amber_rounded, color: Colors.white),
            SizedBox(width: 8),
            Text(
              'BÁO CÁO MẤT HỌC SINH',
              style: TextStyle(
                color: Colors.white,
                fontWeight: FontWeight.bold,
                fontSize: 16,
              ),
            ),
          ],
        ),
        iconTheme: const IconThemeData(color: Colors.white),
      ),
      body: SafeArea(
        child: Padding(
          padding: const EdgeInsets.all(20),
          child: SingleChildScrollView(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                // ── Alert banner ───────────────────────────────────────────────
                Container(
                  padding: const EdgeInsets.all(14),
                  decoration: BoxDecoration(
                    color: const Color(0xFF7B0000).withValues(alpha: 0.3),
                    borderRadius: BorderRadius.circular(12),
                    border: Border.all(color: const Color(0xFFF44336)),
                  ),
                  child: const Text(
                    'Hành động này sẽ ngay lập tức thông báo khẩn cấp đến '
                    'Tour Manager, Giáo viên phụ trách, và toàn bộ nhóm.\n'
                    'Vui lòng chỉ sử dụng khi thực sự không tìm thấy học sinh.',
                    style: TextStyle(color: Color(0xFFFFAB91), fontSize: 13),
                  ),
                ),
                const SizedBox(height: 24),

                // ── Student selector ───────────────────────────────────────────
                const Text(
                  'Chọn học sinh *',
                  style: TextStyle(
                    color: Colors.white70,
                    fontWeight: FontWeight.bold,
                    fontSize: 13,
                  ),
                ),
                const SizedBox(height: 8),
                Container(
                  padding: const EdgeInsets.symmetric(horizontal: 14),
                  decoration: BoxDecoration(
                    color: const Color(0xFF1E2130),
                    borderRadius: BorderRadius.circular(10),
                  ),
                  child: DropdownButton<String>(
                    value: _selectedStudentId,
                    isExpanded: true,
                    dropdownColor: const Color(0xFF1E2130),
                    underline: const SizedBox(),
                    hint: const Text(
                      'Chọn học sinh bị mất liên lạc',
                      style: TextStyle(color: Colors.white38),
                    ),
                    style: const TextStyle(color: Colors.white),
                    onChanged: (v) => setState(() => _selectedStudentId = v),
                    items: _students
                        .map(
                          (s) => DropdownMenuItem(
                            value: s['id'],
                            child: Text(s['name']!),
                          ),
                        )
                        .toList(),
                  ),
                ),
                const SizedBox(height: 16),

                // ── Last seen description ──────────────────────────────────────
                const Text(
                  'Nhìn thấy lần cuối ở đâu?',
                  style: TextStyle(
                    color: Colors.white70,
                    fontWeight: FontWeight.bold,
                    fontSize: 13,
                  ),
                ),
                const SizedBox(height: 8),
                TextFormField(
                  controller: _lastSeenController,
                  maxLines: 3,
                  style: const TextStyle(color: Colors.white),
                  decoration: InputDecoration(
                    hintText:
                        'VD: Khu vực bãi biển số 2 lúc 10:30, mặc áo xanh...',
                    hintStyle: const TextStyle(color: Colors.white38),
                    filled: true,
                    fillColor: const Color(0xFF1E2130),
                    border: OutlineInputBorder(
                      borderRadius: BorderRadius.circular(10),
                      borderSide: BorderSide.none,
                    ),
                  ),
                ),
                const SizedBox(height: 16),

                const Text(
                  'Nguon vi tri ho tro',
                  style: TextStyle(
                    color: Colors.white70,
                    fontWeight: FontWeight.bold,
                    fontSize: 13,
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
                      label: Text('GPS ca nhan'),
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
                    foregroundColor: WidgetStateProperty.resolveWith<Color>((
                      states,
                    ) {
                      if (states.contains(WidgetState.selected)) {
                        return Colors.white;
                      }
                      return Colors.white70;
                    }),
                    backgroundColor: WidgetStateProperty.resolveWith<Color>((
                      states,
                    ) {
                      if (states.contains(WidgetState.selected)) {
                        return const Color(0xFF7B0000);
                      }
                      return const Color(0xFF1E2130);
                    }),
                  ),
                ),
                const SizedBox(height: 10),
                if (_trackerType == 'VEHICLE_GPS')
                  TextFormField(
                    controller: _vehicleIdController,
                    style: const TextStyle(color: Colors.white),
                    decoration: InputDecoration(
                      hintText: 'ID xe / thiet bi GPS xe neu co',
                      hintStyle: const TextStyle(color: Colors.white38),
                      filled: true,
                      fillColor: const Color(0xFF1E2130),
                      border: OutlineInputBorder(
                        borderRadius: BorderRadius.circular(10),
                        borderSide: BorderSide.none,
                      ),
                    ),
                  ),
                if (_trackerType == 'STUDENT_GPS')
                  TextFormField(
                    controller: _studentDeviceIdController,
                    style: const TextStyle(color: Colors.white),
                    decoration: InputDecoration(
                      hintText: 'ID thiet bi GPS ca nhan neu co',
                      hintStyle: const TextStyle(color: Colors.white38),
                      filled: true,
                      fillColor: const Color(0xFF1E2130),
                      border: OutlineInputBorder(
                        borderRadius: BorderRadius.circular(10),
                        borderSide: BorderSide.none,
                      ),
                    ),
                  ),
                const SizedBox(height: 24),

                // ── Submit button ──────────────────────────────────────────────
                SizedBox(
                  width: double.infinity,
                  child: ElevatedButton.icon(
                    onPressed: _selectedStudentId == null || _isSubmitting
                        ? null
                        : _submit,
                    style: ElevatedButton.styleFrom(
                      backgroundColor: const Color(0xFFF44336),
                      padding: const EdgeInsets.symmetric(vertical: 16),
                      shape: RoundedRectangleBorder(
                        borderRadius: BorderRadius.circular(12),
                      ),
                    ),
                    icon: const Icon(
                      Icons.warning_rounded,
                      color: Colors.white,
                    ),
                    label: _isSubmitting
                        ? const SizedBox(
                            height: 20,
                            width: 20,
                            child: CircularProgressIndicator(
                              color: Colors.white,
                              strokeWidth: 2,
                            ),
                          )
                        : const Text(
                            'GỬI CẢNH BÁO KHẨN CẤP',
                            style: TextStyle(
                              color: Colors.white,
                              fontWeight: FontWeight.bold,
                              fontSize: 16,
                            ),
                          ),
                  ),
                ),
              ],
            ),
          ),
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
          backgroundColor: Colors.orange,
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
        backgroundColor: Colors.red,
      ),
    );
  }

  void _showSuccessDialog() {
    showDialog(
      context: context,
      barrierDismissible: false,
      builder: (ctx) => AlertDialog(
        backgroundColor: const Color(0xFF1A1D27),
        title: const Row(
          children: [
            Icon(Icons.check_circle, color: Color(0xFF4CAF50)),
            SizedBox(width: 8),
            Text('Đã gửi cảnh báo', style: TextStyle(color: Colors.white)),
          ],
        ),
        content: const Text(
          'Cảnh báo khẩn cấp đã được gửi đến Tour Manager và toàn bộ nhóm. '
          'Vui lòng tiếp tục tìm kiếm và chờ hướng dẫn.',
          style: TextStyle(color: Colors.white70),
        ),
        actions: [
          TextButton(
            onPressed: () {
              Navigator.of(ctx).pop();
              context.pop();
            },
            child: const Text('OK', style: TextStyle(color: Color(0xFF7C3AED))),
          ),
        ],
      ),
    );
  }
}
