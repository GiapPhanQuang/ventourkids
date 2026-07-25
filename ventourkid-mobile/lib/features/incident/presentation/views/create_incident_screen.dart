import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../../app/providers.dart';
import '../../domain/entities/incident_severity.dart';
import '../../domain/entities/incident_type.dart';

/// Screen 3.2.50 — Report Incidents (UC-INC-01, UC-GUI-03).
///
/// Tour Guide or Teacher fills in this form to create a new incident report.
/// Supports offline creation (FR-21, BR-85) — the [offlineCreated] flag is
/// set automatically if the device has no network at submission time.
class CreateIncidentScreen extends ConsumerStatefulWidget {
  const CreateIncidentScreen({super.key, required this.tourId});

  final String tourId;

  @override
  ConsumerState<CreateIncidentScreen> createState() =>
      _CreateIncidentScreenState();
}

class _CreateIncidentScreenState
    extends ConsumerState<CreateIncidentScreen> {
  final _formKey = GlobalKey<FormState>();
  final _titleController = TextEditingController();
  final _descriptionController = TextEditingController();
  final _locationController = TextEditingController();

  IncidentType _selectedType = IncidentType.medical;
  IncidentSeverity _selectedSeverity = IncidentSeverity.medium;
  DateTime _incidentTime = DateTime.now();
  bool _isSubmitting = false;

  @override
  void dispose() {
    _titleController.dispose();
    _descriptionController.dispose();
    _locationController.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: const Color(0xFF0F1117),
      appBar: AppBar(
        backgroundColor: const Color(0xFF1A1D27),
        title: const Text(
          'Báo cáo sự cố',
          style: TextStyle(color: Colors.white, fontWeight: FontWeight.bold),
        ),
        iconTheme: const IconThemeData(color: Colors.white),
      ),
      body: SingleChildScrollView(
        padding: const EdgeInsets.all(20),
        child: Form(
          key: _formKey,
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              // ── Emergency shortcut banner ──────────────────────────────────
              _EmergencyBanner(tourId: widget.tourId),
              const SizedBox(height: 20),

              // ── Title ──────────────────────────────────────────────────────
              _buildLabel('Tiêu đề sự cố *'),
              const SizedBox(height: 8),
              _buildTextField(
                controller: _titleController,
                hint: 'VD: Học sinh bị ngã tại khu vực A',
                validator: (v) =>
                    (v == null || v.trim().isEmpty) ? 'Vui lòng nhập tiêu đề' : null,
              ),
              const SizedBox(height: 16),

              // ── Incident Type ──────────────────────────────────────────────
              _buildLabel('Loại sự cố *'),
              const SizedBox(height: 8),
              _buildDropdown<IncidentType>(
                value: _selectedType,
                items: IncidentType.values,
                label: (t) => t.label,
                onChanged: (t) => setState(() => _selectedType = t!),
              ),
              const SizedBox(height: 16),

              // ── Severity ───────────────────────────────────────────────────
              _buildLabel('Mức độ nghiêm trọng *'),
              const SizedBox(height: 8),
              _SeveritySelector(
                selected: _selectedSeverity,
                onChanged: (s) => setState(() => _selectedSeverity = s),
              ),
              const SizedBox(height: 16),

              // ── Incident Time ──────────────────────────────────────────────
              _buildLabel('Thời gian xảy ra *'),
              const SizedBox(height: 8),
              _DateTimePicker(
                initialDateTime: _incidentTime,
                onChanged: (dt) => setState(() => _incidentTime = dt),
              ),
              const SizedBox(height: 16),

              // ── Location ───────────────────────────────────────────────────
              _buildLabel('Vị trí'),
              const SizedBox(height: 8),
              _buildTextField(
                controller: _locationController,
                hint: 'VD: Bãi đỗ xe khu A, điểm tham quan B',
              ),
              const SizedBox(height: 16),

              // ── Description ────────────────────────────────────────────────
              _buildLabel('Mô tả chi tiết'),
              const SizedBox(height: 8),
              _buildTextField(
                controller: _descriptionController,
                hint: 'Mô tả đầy đủ những gì đã xảy ra...',
                maxLines: 5,
              ),
              const SizedBox(height: 32),

              // ── Submit ─────────────────────────────────────────────────────
              SizedBox(
                width: double.infinity,
                child: ElevatedButton(
                  onPressed: _isSubmitting ? null : _submit,
                  style: ElevatedButton.styleFrom(
                    backgroundColor: const Color(0xFF7C3AED),
                    padding: const EdgeInsets.symmetric(vertical: 16),
                    shape: RoundedRectangleBorder(
                        borderRadius: BorderRadius.circular(12)),
                  ),
                  child: _isSubmitting
                      ? const SizedBox(
                          height: 20,
                          width: 20,
                          child: CircularProgressIndicator(
                              color: Colors.white, strokeWidth: 2))
                      : const Text(
                          'Gửi báo cáo',
                          style: TextStyle(
                              color: Colors.white,
                              fontWeight: FontWeight.bold,
                              fontSize: 16),
                        ),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }

  Future<void> _submit() async {
    if (!_formKey.currentState!.validate()) return;

    // Guard: tourId must be a valid UUID — if empty, tour context wasn't passed properly
    if (widget.tourId.isEmpty) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(
          content: Text('Không xác định được tour hiện tại. Vui lòng mở màn hình này từ tour đang chạy.'),
          backgroundColor: Colors.orange,
          duration: Duration(seconds: 4),
        ),
      );
      return;
    }

    setState(() => _isSubmitting = true);

    final success = await ref.read(incidentViewModelProvider.notifier).createIncident(
      tourId: widget.tourId,
      reporterRole: 'TOUR_GUIDE',
      incidentType: _selectedType,
      severity: _selectedSeverity,
      title: _titleController.text.trim(),
      description: _descriptionController.text.trim().isEmpty
          ? null
          : _descriptionController.text.trim(),
      incidentTime: _incidentTime,
      locationText: _locationController.text.trim().isEmpty
          ? null
          : _locationController.text.trim(),
    );

    if (mounted) {
      setState(() => _isSubmitting = false);
      if (success) {
        ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(
            content: Text('Báo cáo sự cố đã được gửi thành công'),
            backgroundColor: Color(0xFF4CAF50),
          ),
        );
        context.pop();
      } else {
        final errMsg = ref.read(incidentViewModelProvider).errorMessage;
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(
            content: Text(errMsg ?? 'Gửi báo cáo thất bại, vui lòng thử lại'),
            backgroundColor: Colors.red,
          ),
        );
      }
    }
  }

  // ─── Shared UI helpers ────────────────────────────────────────────────────

  Widget _buildLabel(String text) => Text(
        text,
        style: const TextStyle(
            color: Colors.white70, fontSize: 13, fontWeight: FontWeight.w600),
      );

  Widget _buildTextField({
    required TextEditingController controller,
    required String hint,
    String? Function(String?)? validator,
    int maxLines = 1,
  }) =>
      TextFormField(
        controller: controller,
        maxLines: maxLines,
        validator: validator,
        style: const TextStyle(color: Colors.white),
        decoration: InputDecoration(
          hintText: hint,
          hintStyle: const TextStyle(color: Colors.white38),
          filled: true,
          fillColor: const Color(0xFF1E2130),
          border: OutlineInputBorder(
            borderRadius: BorderRadius.circular(10),
            borderSide: BorderSide.none,
          ),
          focusedBorder: OutlineInputBorder(
            borderRadius: BorderRadius.circular(10),
            borderSide: const BorderSide(color: Color(0xFF7C3AED)),
          ),
        ),
      );

  Widget _buildDropdown<T>({
    required T value,
    required List<T> items,
    required String Function(T) label,
    required void Function(T?) onChanged,
  }) =>
      Container(
        padding: const EdgeInsets.symmetric(horizontal: 14),
        decoration: BoxDecoration(
          color: const Color(0xFF1E2130),
          borderRadius: BorderRadius.circular(10),
        ),
        child: DropdownButton<T>(
          value: value,
          isExpanded: true,
          dropdownColor: const Color(0xFF1E2130),
          underline: const SizedBox(),
          style: const TextStyle(color: Colors.white),
          onChanged: onChanged,
          items: items
              .map((item) =>
                  DropdownMenuItem(value: item, child: Text(label(item))))
              .toList(),
        ),
      );
}

// ─── Sub-widgets ─────────────────────────────────────────────────────────────

class _EmergencyBanner extends StatelessWidget {
  const _EmergencyBanner({required this.tourId});
  final String tourId;

  @override
  Widget build(BuildContext context) {
    return GestureDetector(
      onTap: () => context.push('/incident/missing?tourId=$tourId'),
      child: Container(
        padding: const EdgeInsets.all(14),
        decoration: BoxDecoration(
          gradient: const LinearGradient(
            colors: [Color(0xFF9C27B0), Color(0xFFE91E63)],
          ),
          borderRadius: BorderRadius.circular(12),
        ),
        child: const Row(
          children: [
            Icon(Icons.warning_amber_rounded, color: Colors.white, size: 28),
            SizedBox(width: 12),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    '⚠ Mất liên lạc học sinh?',
                    style: TextStyle(
                        color: Colors.white,
                        fontWeight: FontWeight.bold,
                        fontSize: 15),
                  ),
                  Text(
                    'Nhấn để báo cáo khẩn cấp ngay lập tức',
                    style: TextStyle(color: Colors.white70, fontSize: 12),
                  ),
                ],
              ),
            ),
            Icon(Icons.arrow_forward_ios, color: Colors.white70, size: 16),
          ],
        ),
      ),
    );
  }
}

class _SeveritySelector extends StatelessWidget {
  const _SeveritySelector(
      {required this.selected, required this.onChanged});
  final IncidentSeverity selected;
  final void Function(IncidentSeverity) onChanged;

  @override
  Widget build(BuildContext context) {
    return Row(
      children: IncidentSeverity.values.map((s) {
        final isSelected = s == selected;
        return Expanded(
          child: Padding(
            padding: const EdgeInsets.only(right: 8),
            child: GestureDetector(
              onTap: () => onChanged(s),
              child: Container(
                padding: const EdgeInsets.symmetric(vertical: 10),
                decoration: BoxDecoration(
                  color: isSelected ? s.color.withValues(alpha: 0.2) : const Color(0xFF1E2130),
                  borderRadius: BorderRadius.circular(8),
                  border: Border.all(
                    color: isSelected ? s.color : Colors.transparent,
                    width: 1.5,
                  ),
                ),
                child: Center(
                  child: Text(
                    s.label,
                    style: TextStyle(
                      color: isSelected ? s.color : Colors.white54,
                      fontWeight:
                          isSelected ? FontWeight.bold : FontWeight.normal,
                      fontSize: 12,
                    ),
                  ),
                ),
              ),
            ),
          ),
        );
      }).toList(),
    );
  }
}

class _DateTimePicker extends StatelessWidget {
  const _DateTimePicker(
      {required this.initialDateTime, required this.onChanged});
  final DateTime initialDateTime;
  final void Function(DateTime) onChanged;

  @override
  Widget build(BuildContext context) {
    return GestureDetector(
      onTap: () async {
        final date = await showDatePicker(
          context: context,
          initialDate: initialDateTime,
          firstDate: DateTime.now().subtract(const Duration(days: 7)),
          lastDate: DateTime.now(),
          builder: (ctx, child) => Theme(
            data: Theme.of(ctx).copyWith(
              colorScheme: const ColorScheme.dark(
                primary: Color(0xFF7C3AED),
              ),
            ),
            child: child!,
          ),
        );
        if (date == null || !context.mounted) return;
        final time = await showTimePicker(
          context: context,
          initialTime: TimeOfDay.fromDateTime(initialDateTime),
        );
        if (time == null) return;
        onChanged(DateTime(
            date.year, date.month, date.day, time.hour, time.minute));
      },
      child: Container(
        padding: const EdgeInsets.all(14),
        decoration: BoxDecoration(
          color: const Color(0xFF1E2130),
          borderRadius: BorderRadius.circular(10),
        ),
        child: Row(
          children: [
            const Icon(Icons.schedule_rounded,
                color: Color(0xFF7C3AED), size: 20),
            const SizedBox(width: 10),
            Text(
              '${initialDateTime.day}/${initialDateTime.month}/${initialDateTime.year}  '
              '${initialDateTime.hour.toString().padLeft(2, '0')}:'
              '${initialDateTime.minute.toString().padLeft(2, '0')}',
              style: const TextStyle(color: Colors.white),
            ),
            const Spacer(),
            const Icon(Icons.edit_rounded, color: Colors.white38, size: 16),
          ],
        ),
      ),
    );
  }
}
