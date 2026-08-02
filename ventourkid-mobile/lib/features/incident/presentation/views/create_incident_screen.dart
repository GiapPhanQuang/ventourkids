import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:image_picker/image_picker.dart';

import '../../../../app/providers.dart';
import '../../../../shared/widgets/app_back_leading.dart';
import '../../../attendance/domain/entities/offline_attendance.dart';
import '../../domain/entities/incident_severity.dart';
import '../../domain/entities/incident_type.dart';
import '../../../livestream/data/models/livestream_setup_models.dart';

/// Screen 3.2.50 — Report Incidents (UC-INC-01, UC-GUI-03).
class CreateIncidentScreen extends ConsumerStatefulWidget {
  const CreateIncidentScreen({
    super.key,
    required this.tourId,
    this.reporterRole = 'TOUR_GUIDE',
    this.initialAffectedStudentIds = const [],
  });

  final String tourId;
  final String reporterRole;
  final List<String> initialAffectedStudentIds;

  @override
  ConsumerState<CreateIncidentScreen> createState() =>
      _CreateIncidentScreenState();
}

class _PendingImage {
  const _PendingImage({required this.path, required this.name});

  final String path;
  final String name;
}

class _CreateIncidentScreenState extends ConsumerState<CreateIncidentScreen> {
  final _formKey = GlobalKey<FormState>();
  final _titleController = TextEditingController();
  final _descriptionController = TextEditingController();
  final _locationController = TextEditingController();
  final _studentSearchController = TextEditingController();
  final _picker = ImagePicker();

  IncidentType _selectedType = IncidentType.medical;
  IncidentSeverity _selectedSeverity = IncidentSeverity.medium;
  DateTime _incidentTime = DateTime.now();
  bool _isSubmitting = false;

  bool _hasAffectedStudents = false;
  List<AttendanceStudent> _rosterStudents = [];
  List<LivestreamSetupVehicleOption> _vehicles = [];
  bool _loadingRoster = false;
  String? _rosterError;
  String? _selectedVehicleFilter;
  String? _selectedClassFilter;
  final Set<String> _selectedStudentIds = {};
  final List<_PendingImage> _pendingImages = [];

  @override
  void initState() {
    super.initState();
    if (widget.initialAffectedStudentIds.isNotEmpty) {
      _hasAffectedStudents = true;
      _selectedStudentIds.addAll(widget.initialAffectedStudentIds);
    }
    _studentSearchController.addListener(() => setState(() {}));
  }

  @override
  void dispose() {
    _titleController.dispose();
    _descriptionController.dispose();
    _locationController.dispose();
    _studentSearchController.dispose();
    super.dispose();
  }

  Future<void> _loadRosterData() async {
    if (_loadingRoster) return;
    setState(() {
      _loadingRoster = true;
      _rosterError = null;
    });
    try {
      final results = await Future.wait([
        ref
            .read(attendanceRemoteDataSourceProvider)
            .listStudents(widget.tourId),
        ref
            .read(livestreamRepositoryProvider)
            .getGuideSetupOptions(tourId: widget.tourId),
      ]);
      if (!mounted) return;
      setState(() {
        _rosterStudents = results[0] as List<AttendanceStudent>;
        _vehicles = (results[1] as LivestreamSetupOptions).vehicles;
        _loadingRoster = false;
      });
    } catch (_) {
      if (!mounted) return;
      setState(() {
        _loadingRoster = false;
        _rosterError = 'Không tải được danh sách học sinh';
      });
    }
  }

  void _onAffectedStudentsToggled(bool? value) {
    final enabled = value ?? false;
    setState(() {
      _hasAffectedStudents = enabled;
      if (!enabled) {
        _selectedStudentIds.clear();
        _selectedVehicleFilter = null;
        _selectedClassFilter = null;
        _studentSearchController.clear();
      }
    });
    if (enabled && _rosterStudents.isEmpty && _rosterError == null) {
      _loadRosterData();
    }
  }

  List<String> get _classOptions {
    final classes =
        _rosterStudents
            .map((s) => s.className?.trim())
            .whereType<String>()
            .where((name) => name.isNotEmpty)
            .toSet()
            .toList()
          ..sort();
    return classes;
  }

  List<AttendanceStudent> get _filteredStudents {
    final query = _studentSearchController.text.trim().toLowerCase();
    return _rosterStudents.where((student) {
      if (_selectedVehicleFilter != null &&
          student.operationVehicleId != _selectedVehicleFilter) {
        return false;
      }
      if (_selectedClassFilter != null &&
          (student.className ?? '') != _selectedClassFilter) {
        return false;
      }
      if (query.isEmpty) return true;
      final haystack = [
        student.fullName,
        student.studentCode ?? '',
        student.className ?? '',
      ].join(' ').toLowerCase();
      return haystack.contains(query);
    }).toList();
  }

  String _vehicleLabel(String? vehicleId) {
    if (vehicleId == null || vehicleId.isEmpty) return 'Chưa phân xe';
    for (final vehicle in _vehicles) {
      if (vehicle.id == vehicleId) return vehicle.label;
    }
    return 'Xe';
  }

  Future<void> _pickImage(ImageSource source) async {
    final file = await _picker.pickImage(
      source: source,
      imageQuality: 85,
      maxWidth: 1600,
    );
    if (file == null) return;
    setState(() {
      _pendingImages.add(
        _PendingImage(
          path: file.path,
          name: file.name.isNotEmpty ? file.name : 'evidence.jpg',
        ),
      );
    });
  }

  Future<void> _submit() async {
    if (!_formKey.currentState!.validate()) return;

    if (_hasAffectedStudents && _selectedStudentIds.isEmpty) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(
          content: Text('Vui lòng chọn ít nhất một học sinh liên quan'),
          backgroundColor: Colors.orange,
        ),
      );
      return;
    }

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

    try {
      final repository = ref.read(incidentRepositoryProvider);
      final evidences = <Map<String, dynamic>>[];

      for (final image in _pendingImages) {
        final uploaded = await repository.uploadEvidenceFile(
          tourId: widget.tourId,
          path: image.path,
          filename: image.name,
        );
        evidences.add({
          'evidenceType': 'IMAGE',
          'fileUrl': uploaded.fileUrl,
          'documentMetadataId': uploaded.documentMetadataId,
          'description': 'Ảnh hiện trường',
        });
      }

      final success = await ref
          .read(incidentViewModelProvider.notifier)
          .createIncident(
            tourId: widget.tourId,
            tourInstanceId: widget.tourId,
            reporterRole: widget.reporterRole,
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
            affectedStudentIds:
                !_hasAffectedStudents || _selectedStudentIds.isEmpty
                ? null
                : _selectedStudentIds.toList(),
            evidences: evidences.isEmpty ? null : evidences,
          );

      if (!mounted) return;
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
    } catch (e) {
      if (!mounted) return;
      setState(() => _isSubmitting = false);
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text('Gửi báo cáo thất bại: $e'),
          backgroundColor: Colors.red,
        ),
      );
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: const Color(0xFF0F1117),
      appBar: AppBar(
        leading: buildAppBackLeading(context, color: Colors.white),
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
              _EmergencyBanner(tourId: widget.tourId),
              const SizedBox(height: 20),
              _buildLabel('Tiêu đề sự cố *'),
              const SizedBox(height: 8),
              _buildTextField(
                controller: _titleController,
                hint: 'VD: Học sinh bị ngã tại khu vực A',
                validator: (v) => (v == null || v.trim().isEmpty)
                    ? 'Vui lòng nhập tiêu đề'
                    : null,
              ),
              const SizedBox(height: 16),
              _buildLabel('Loại sự cố *'),
              const SizedBox(height: 8),
              _buildDropdown<IncidentType>(
                value: _selectedType,
                items: IncidentType.values,
                label: (t) => t.label,
                onChanged: (t) => setState(() => _selectedType = t!),
              ),
              const SizedBox(height: 16),
              _buildLabel('Mức độ nghiêm trọng *'),
              const SizedBox(height: 8),
              _SeveritySelector(
                selected: _selectedSeverity,
                onChanged: (s) => setState(() => _selectedSeverity = s),
              ),
              const SizedBox(height: 16),
              _buildLabel('Thời gian xảy ra *'),
              const SizedBox(height: 8),
              _DateTimePicker(
                initialDateTime: _incidentTime,
                onChanged: (dt) => setState(() => _incidentTime = dt),
              ),
              const SizedBox(height: 16),
              _buildLabel('Vị trí'),
              const SizedBox(height: 8),
              _buildTextField(
                controller: _locationController,
                hint: 'VD: Bãi đỗ xe khu A, điểm tham quan B',
              ),
              const SizedBox(height: 16),
              _buildStudentsSection(),
              const SizedBox(height: 16),
              _buildEvidenceSection(),
              const SizedBox(height: 16),
              _buildLabel('Mô tả chi tiết'),
              const SizedBox(height: 8),
              _buildTextField(
                controller: _descriptionController,
                hint: 'Mô tả đầy đủ những gì đã xảy ra...',
                maxLines: 5,
              ),
              const SizedBox(height: 32),
              SizedBox(
                width: double.infinity,
                child: ElevatedButton(
                  onPressed: _isSubmitting ? null : _submit,
                  style: ElevatedButton.styleFrom(
                    backgroundColor: const Color(0xFF7C3AED),
                    padding: const EdgeInsets.symmetric(vertical: 16),
                    shape: RoundedRectangleBorder(
                      borderRadius: BorderRadius.circular(12),
                    ),
                  ),
                  child: _isSubmitting
                      ? const SizedBox(
                          height: 20,
                          width: 20,
                          child: CircularProgressIndicator(
                            color: Colors.white,
                            strokeWidth: 2,
                          ),
                        )
                      : const Text(
                          'Gửi báo cáo',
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
    );
  }

  Widget _buildStudentsSection() {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        _buildLabel('Học sinh liên quan'),
        const SizedBox(height: 8),
        Container(
          decoration: BoxDecoration(
            color: const Color(0xFF1A1D27),
            borderRadius: BorderRadius.circular(12),
            border: Border.all(
              color: _hasAffectedStudents
                  ? const Color(0xFF7C3AED).withValues(alpha: 0.4)
                  : const Color(0xFF2A2F45),
            ),
          ),
          child: Column(
            children: [
              SwitchListTile(
                value: _hasAffectedStudents,
                onChanged: _isSubmitting ? null : _onAffectedStudentsToggled,
                activeThumbColor: Colors.white,
                activeTrackColor: const Color(0xFF7C3AED),
                inactiveThumbColor: Colors.white70,
                inactiveTrackColor: const Color(0xFF3A3F55),
                title: const Text(
                  'Có học sinh liên quan',
                  style: TextStyle(
                    color: Colors.white,
                    fontSize: 14,
                    fontWeight: FontWeight.w600,
                  ),
                ),
                subtitle: const Text(
                  'Bật nếu sự cố liên quan đến học sinh',
                  style: TextStyle(color: Colors.white54, fontSize: 12),
                ),
              ),
              if (_hasAffectedStudents) ...[
                const Divider(height: 1, color: Color(0xFF2A2F45)),
                Padding(
                  padding: const EdgeInsets.fromLTRB(14, 14, 14, 14),
                  child: _buildStudentPickerPanel(),
                ),
              ],
            ],
          ),
        ),
      ],
    );
  }

  Widget _buildStudentPickerPanel() {
    if (_loadingRoster) {
      return const Padding(
        padding: EdgeInsets.symmetric(vertical: 12),
        child: Center(
          child: SizedBox(
            width: 24,
            height: 24,
            child: CircularProgressIndicator(
              color: Color(0xFF7C3AED),
              strokeWidth: 2,
            ),
          ),
        ),
      );
    }

    if (_rosterError != null) {
      return Column(
        children: [
          Text(
            _rosterError!,
            style: const TextStyle(color: Colors.white54, fontSize: 13),
          ),
          const SizedBox(height: 8),
          Align(
            alignment: Alignment.centerLeft,
            child: TextButton.icon(
              onPressed: _loadRosterData,
              icon: const Icon(Icons.refresh, size: 16),
              label: const Text('Thử lại'),
            ),
          ),
        ],
      );
    }

    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        _buildStudentFilters(),
        if (_selectedStudentIds.isNotEmpty) ...[
          const SizedBox(height: 12),
          _buildSelectedStudentChips(),
        ],
        const SizedBox(height: 12),
        _buildStudentPickerList(),
      ],
    );
  }

  Widget _buildSelectedStudentChips() {
    final selected = _rosterStudents
        .where((s) => _selectedStudentIds.contains(s.rosterStudentId))
        .toList();
    return Wrap(
      spacing: 8,
      runSpacing: 8,
      children: selected.map((student) {
        return InputChip(
          label: Text(
            student.fullName,
            style: const TextStyle(color: Colors.white, fontSize: 12),
          ),
          deleteIconColor: Colors.white70,
          onDeleted: _isSubmitting
              ? null
              : () => setState(
                  () => _selectedStudentIds.remove(student.rosterStudentId),
                ),
          backgroundColor: const Color(0xFF7C3AED).withValues(alpha: 0.25),
          side: BorderSide(
            color: const Color(0xFF7C3AED).withValues(alpha: 0.5),
          ),
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(20),
          ),
        );
      }).toList(),
    );
  }

  Widget _buildStudentFilters() {
    final classes = _classOptions;
    final hasVehicleFilter = _vehicles.isNotEmpty;
    final hasClassFilter = classes.isNotEmpty;

    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        if (hasVehicleFilter || hasClassFilter)
          Row(
            children: [
              if (hasVehicleFilter)
                Expanded(
                  child: _buildDarkSelect<String?>(
                    label: 'Xe',
                    value: _selectedVehicleFilter,
                    displayText: _selectedVehicleFilter == null
                        ? 'Tất cả'
                        : _vehicleLabel(_selectedVehicleFilter),
                    items: [
                      _SelectOption<String?>(null, 'Tất cả xe'),
                      ..._vehicles.map(
                        (v) => _SelectOption<String?>(v.id, v.label),
                      ),
                    ],
                    onChanged: (value) =>
                        setState(() => _selectedVehicleFilter = value),
                  ),
                ),
              if (hasVehicleFilter && hasClassFilter) const SizedBox(width: 10),
              if (hasClassFilter)
                Expanded(
                  child: _buildDarkSelect<String?>(
                    label: 'Lớp',
                    value: _selectedClassFilter,
                    displayText: _selectedClassFilter ?? 'Tất cả',
                    items: [
                      const _SelectOption<String?>(null, 'Tất cả lớp'),
                      ...classes.map(
                        (name) => _SelectOption<String?>(name, name),
                      ),
                    ],
                    onChanged: (value) =>
                        setState(() => _selectedClassFilter = value),
                  ),
                ),
            ],
          ),
        if (hasVehicleFilter || hasClassFilter) const SizedBox(height: 10),
        TextField(
          controller: _studentSearchController,
          enabled: !_isSubmitting,
          style: const TextStyle(color: Colors.white, fontSize: 14),
          decoration: InputDecoration(
            hintText: 'Tìm theo tên hoặc mã học sinh',
            hintStyle: const TextStyle(color: Colors.white38, fontSize: 13),
            prefixIcon: const Icon(
              Icons.search,
              color: Colors.white38,
              size: 20,
            ),
            filled: true,
            fillColor: const Color(0xFF0F1117),
            contentPadding: const EdgeInsets.symmetric(
              horizontal: 12,
              vertical: 12,
            ),
            border: OutlineInputBorder(
              borderRadius: BorderRadius.circular(10),
              borderSide: const BorderSide(color: Color(0xFF2A2F45)),
            ),
            enabledBorder: OutlineInputBorder(
              borderRadius: BorderRadius.circular(10),
              borderSide: const BorderSide(color: Color(0xFF2A2F45)),
            ),
            focusedBorder: OutlineInputBorder(
              borderRadius: BorderRadius.circular(10),
              borderSide: const BorderSide(color: Color(0xFF7C3AED)),
            ),
          ),
        ),
      ],
    );
  }

  Widget _buildDarkSelect<T>({
    required String label,
    required T value,
    required String displayText,
    required List<_SelectOption<T>> items,
    required void Function(T?) onChanged,
  }) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(
          label,
          style: const TextStyle(color: Colors.white54, fontSize: 11),
        ),
        const SizedBox(height: 4),
        Container(
          decoration: BoxDecoration(
            color: const Color(0xFF0F1117),
            borderRadius: BorderRadius.circular(10),
            border: Border.all(color: const Color(0xFF2A2F45)),
          ),
          padding: const EdgeInsets.symmetric(horizontal: 10),
          child: DropdownButtonHideUnderline(
            child: DropdownButton<T>(
              value: value,
              isExpanded: true,
              isDense: true,
              dropdownColor: const Color(0xFF1A1D27),
              icon: const Icon(
                Icons.keyboard_arrow_down_rounded,
                color: Colors.white54,
                size: 20,
              ),
              style: const TextStyle(color: Colors.white, fontSize: 13),
              items: items
                  .map(
                    (opt) => DropdownMenuItem<T>(
                      value: opt.value,
                      child: Text(
                        opt.label,
                        overflow: TextOverflow.ellipsis,
                        style: const TextStyle(color: Colors.white),
                      ),
                    ),
                  )
                  .toList(),
              selectedItemBuilder: (context) => items
                  .map(
                    (_) => Align(
                      alignment: Alignment.centerLeft,
                      child: Text(
                        displayText,
                        overflow: TextOverflow.ellipsis,
                        style: const TextStyle(
                          color: Colors.white,
                          fontSize: 13,
                        ),
                      ),
                    ),
                  )
                  .toList(),
              onChanged: _isSubmitting ? null : onChanged,
            ),
          ),
        ),
      ],
    );
  }

  Widget _buildStudentPickerList() {
    final students = _filteredStudents;

    if (_rosterStudents.isEmpty) {
      return _buildEmptyStudentState(
        icon: Icons.people_outline,
        message: 'Tour chưa có danh sách học sinh.',
      );
    }

    if (students.isEmpty) {
      return _buildEmptyStudentState(
        icon: Icons.search_off,
        message: 'Không tìm thấy học sinh phù hợp.',
      );
    }

    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(
          '${students.length} học sinh • đã chọn ${_selectedStudentIds.length}',
          style: const TextStyle(color: Colors.white54, fontSize: 11),
        ),
        const SizedBox(height: 8),
        Container(
          constraints: const BoxConstraints(maxHeight: 240),
          decoration: BoxDecoration(
            color: const Color(0xFF0F1117),
            borderRadius: BorderRadius.circular(10),
            border: Border.all(color: const Color(0xFF2A2F45)),
          ),
          child: ListView.separated(
            shrinkWrap: true,
            padding: const EdgeInsets.symmetric(vertical: 4),
            itemCount: students.length,
            separatorBuilder: (_, __) => const Divider(
              height: 1,
              color: Color(0xFF2A2F45),
              indent: 12,
              endIndent: 12,
            ),
            itemBuilder: (context, index) {
              final student = students[index];
              final selected = _selectedStudentIds.contains(
                student.rosterStudentId,
              );
              final classLabel = student.className?.isNotEmpty == true
                  ? student.className!
                  : '—';
              final vehicleLabel = _vehicleLabel(student.operationVehicleId);

              return Material(
                color: Colors.transparent,
                child: InkWell(
                  onTap: _isSubmitting
                      ? null
                      : () => setState(() {
                          if (selected) {
                            _selectedStudentIds.remove(student.rosterStudentId);
                          } else {
                            _selectedStudentIds.add(student.rosterStudentId);
                          }
                        }),
                  child: Padding(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 12,
                      vertical: 10,
                    ),
                    child: Row(
                      children: [
                        _StudentCheckBox(selected: selected),
                        const SizedBox(width: 12),
                        Expanded(
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Text(
                                student.fullName,
                                style: TextStyle(
                                  color: selected
                                      ? Colors.white
                                      : Colors.white.withValues(alpha: 0.9),
                                  fontSize: 14,
                                  fontWeight: selected
                                      ? FontWeight.w600
                                      : FontWeight.normal,
                                ),
                              ),
                              const SizedBox(height: 2),
                              Text(
                                '$classLabel • $vehicleLabel',
                                style: const TextStyle(
                                  color: Colors.white54,
                                  fontSize: 11,
                                ),
                              ),
                            ],
                          ),
                        ),
                      ],
                    ),
                  ),
                ),
              );
            },
          ),
        ),
      ],
    );
  }

  Widget _buildEmptyStudentState({
    required IconData icon,
    required String message,
  }) {
    return Container(
      width: double.infinity,
      padding: const EdgeInsets.symmetric(vertical: 20, horizontal: 12),
      decoration: BoxDecoration(
        color: const Color(0xFF0F1117),
        borderRadius: BorderRadius.circular(10),
        border: Border.all(color: const Color(0xFF2A2F45)),
      ),
      child: Column(
        children: [
          Icon(icon, color: Colors.white38, size: 28),
          const SizedBox(height: 8),
          Text(
            message,
            textAlign: TextAlign.center,
            style: const TextStyle(color: Colors.white54, fontSize: 13),
          ),
        ],
      ),
    );
  }

  Widget _buildEvidenceSection() {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        _buildLabel('Ảnh bằng chứng'),
        const SizedBox(height: 8),
        Row(
          children: [
            Expanded(
              child: OutlinedButton.icon(
                onPressed: _isSubmitting
                    ? null
                    : () => _pickImage(ImageSource.camera),
                icon: const Icon(
                  Icons.photo_camera_outlined,
                  color: Colors.white70,
                ),
                label: const Text(
                  'Chụp ảnh',
                  style: TextStyle(color: Colors.white70),
                ),
                style: OutlinedButton.styleFrom(
                  side: const BorderSide(color: Color(0xFF3A3F55)),
                  padding: const EdgeInsets.symmetric(vertical: 12),
                ),
              ),
            ),
            const SizedBox(width: 8),
            Expanded(
              child: OutlinedButton.icon(
                onPressed: _isSubmitting
                    ? null
                    : () => _pickImage(ImageSource.gallery),
                icon: const Icon(
                  Icons.photo_library_outlined,
                  color: Colors.white70,
                ),
                label: const Text(
                  'Thư viện',
                  style: TextStyle(color: Colors.white70),
                ),
                style: OutlinedButton.styleFrom(
                  side: const BorderSide(color: Color(0xFF3A3F55)),
                  padding: const EdgeInsets.symmetric(vertical: 12),
                ),
              ),
            ),
          ],
        ),
        if (_pendingImages.isEmpty)
          const Padding(
            padding: EdgeInsets.only(top: 8),
            child: Text(
              'Tùy chọn — chụp ảnh hiện trường để Tour Manager xem sau.',
              style: TextStyle(color: Colors.white38, fontSize: 12),
            ),
          )
        else
          Padding(
            padding: const EdgeInsets.only(top: 12),
            child: SizedBox(
              height: 88,
              child: ListView.separated(
                scrollDirection: Axis.horizontal,
                itemCount: _pendingImages.length,
                separatorBuilder: (_, __) => const SizedBox(width: 8),
                itemBuilder: (context, index) {
                  final image = _pendingImages[index];
                  return Stack(
                    children: [
                      ClipRRect(
                        borderRadius: BorderRadius.circular(8),
                        child: Image.file(
                          File(image.path),
                          width: 88,
                          height: 88,
                          fit: BoxFit.cover,
                        ),
                      ),
                      Positioned(
                        top: 2,
                        right: 2,
                        child: GestureDetector(
                          onTap: _isSubmitting
                              ? null
                              : () => setState(
                                  () => _pendingImages.removeAt(index),
                                ),
                          child: Container(
                            decoration: BoxDecoration(
                              color: Colors.black.withValues(alpha: 0.6),
                              shape: BoxShape.circle,
                            ),
                            padding: const EdgeInsets.all(2),
                            child: const Icon(
                              Icons.close,
                              color: Colors.white,
                              size: 16,
                            ),
                          ),
                        ),
                      ),
                    ],
                  );
                },
              ),
            ),
          ),
      ],
    );
  }

  Widget _buildLabel(String text) => Text(
    text,
    style: const TextStyle(
      color: Colors.white70,
      fontSize: 13,
      fontWeight: FontWeight.w600,
    ),
  );

  Widget _buildTextField({
    required TextEditingController controller,
    required String hint,
    String? Function(String?)? validator,
    int maxLines = 1,
  }) => TextFormField(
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
  }) => Container(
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
          .map(
            (item) => DropdownMenuItem(value: item, child: Text(label(item))),
          )
          .toList(),
    ),
  );
}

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
                      fontSize: 15,
                    ),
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
  const _SeveritySelector({required this.selected, required this.onChanged});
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
                  color: isSelected
                      ? s.color.withValues(alpha: 0.2)
                      : const Color(0xFF1E2130),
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
                      fontWeight: isSelected
                          ? FontWeight.bold
                          : FontWeight.normal,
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
  const _DateTimePicker({
    required this.initialDateTime,
    required this.onChanged,
  });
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
              colorScheme: const ColorScheme.dark(primary: Color(0xFF7C3AED)),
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
        onChanged(
          DateTime(date.year, date.month, date.day, time.hour, time.minute),
        );
      },
      child: Container(
        padding: const EdgeInsets.all(14),
        decoration: BoxDecoration(
          color: const Color(0xFF1E2130),
          borderRadius: BorderRadius.circular(10),
        ),
        child: Row(
          children: [
            const Icon(
              Icons.schedule_rounded,
              color: Color(0xFF7C3AED),
              size: 20,
            ),
            const SizedBox(width: 10),
            Text(
              '${initialDateTime.day.toString().padLeft(2, '0')}/'
              '${initialDateTime.month.toString().padLeft(2, '0')}/'
              '${initialDateTime.year}  '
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

class _SelectOption<T> {
  const _SelectOption(this.value, this.label);

  final T value;
  final String label;
}

class _StudentCheckBox extends StatelessWidget {
  const _StudentCheckBox({required this.selected});

  final bool selected;

  @override
  Widget build(BuildContext context) {
    return Container(
      width: 22,
      height: 22,
      decoration: BoxDecoration(
        color: selected
            ? const Color(0xFF7C3AED).withValues(alpha: 0.25)
            : Colors.transparent,
        borderRadius: BorderRadius.circular(6),
        border: Border.all(
          color: selected ? const Color(0xFF7C3AED) : const Color(0xFF5A6078),
          width: 1.5,
        ),
      ),
      child: selected
          ? const Icon(Icons.check_rounded, size: 16, color: Color(0xFF7C3AED))
          : null,
    );
  }
}
