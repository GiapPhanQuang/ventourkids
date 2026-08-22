import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:image_picker/image_picker.dart';

import '../../../../app/providers.dart';
import '../../../../core/network/api_exception.dart';
import '../../../../shared/theme/app_theme.dart';
import '../../../../shared/widgets/app_back_leading.dart';
import '../../../../shared/widgets/app_button.dart';
import '../../../attendance/domain/entities/offline_attendance.dart';

class ActualHeadcountPage extends ConsumerStatefulWidget {
  const ActualHeadcountPage({
    super.key,
    required this.tourId,
    required this.planItemId,
    required this.operationVehicleId,
    this.vehicleLabel,
    this.itemTitle,
  });

  final String tourId;
  final String planItemId;
  final String operationVehicleId;
  final String? vehicleLabel;
  final String? itemTitle;

  @override
  ConsumerState<ActualHeadcountPage> createState() => _ActualHeadcountPageState();
}

class _ActualHeadcountPageState extends ConsumerState<ActualHeadcountPage> {
  final _studentController = TextEditingController();
  final _teacherController = TextEditingController();
  final _parentController = TextEditingController();
  final _picker = ImagePicker();

  ActualHeadcountView? _view;
  XFile? _photo;
  bool _loading = true;
  bool _submitting = false;
  String? _error;

  @override
  void initState() {
    super.initState();
    Future.microtask(_load);
  }

  @override
  void dispose() {
    _studentController.dispose();
    _teacherController.dispose();
    _parentController.dispose();
    super.dispose();
  }

  Future<void> _load() async {
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final view = await ref.read(offlineAttendanceRepositoryProvider).getActualHeadcount(
            tourId: widget.tourId,
            planItemId: widget.planItemId,
            operationVehicleId: widget.operationVehicleId,
          );
      if (!mounted) return;
      _studentController.text = '${view.studentCount ?? view.plannedStudentCount}';
      _teacherController.text = '${view.teacherCount ?? view.plannedTeacherCount}';
      _parentController.text = '${view.parentCount ?? view.plannedParentCount}';
      setState(() {
        _view = view;
        _loading = false;
      });
    } on Object catch (error) {
      if (!mounted) return;
      final api = ApiException.maybeFrom(error);
      setState(() {
        _loading = false;
        _error = api?.message ?? error.toString().replaceFirst('Exception: ', '');
      });
    }
  }

  Future<void> _pickPhoto({required bool camera}) async {
    final file = await _picker.pickImage(
      source: camera ? ImageSource.camera : ImageSource.gallery,
      imageQuality: 85,
      maxWidth: 1600,
    );
    if (file == null) return;
    setState(() => _photo = file);
  }

  Future<void> _submit() async {
    final students = int.tryParse(_studentController.text.trim());
    final teachers = int.tryParse(_teacherController.text.trim());
    final parents = int.tryParse(_parentController.text.trim());
    if (students == null || teachers == null || parents == null) {
      setState(() => _error = 'Nhập sĩ số học sinh, giáo viên và phụ huynh.');
      return;
    }
    if (_photo == null && !(_view?.submitted ?? false)) {
      setState(() => _error = 'Cần chụp ảnh giấy xác nhận có chữ ký HDV và giáo viên.');
      return;
    }
    if (_photo == null) {
      setState(() => _error = 'Chụp lại ảnh giấy xác nhận trước khi gửi.');
      return;
    }
    setState(() {
      _submitting = true;
      _error = null;
    });
    try {
      await ref.read(offlineAttendanceRepositoryProvider).submitActualHeadcount(
            tourId: widget.tourId,
            planItemId: widget.planItemId,
            operationVehicleId: widget.operationVehicleId,
            studentCount: students,
            teacherCount: teachers,
            parentCount: parents,
            photoPath: _photo!.path,
            photoFilename: _photo!.name,
          );
      if (!mounted) return;
      context.pop(true);
    } on Object catch (error) {
      if (!mounted) return;
      final api = ApiException.maybeFrom(error);
      setState(() {
        _submitting = false;
        _error = api?.message ?? error.toString().replaceFirst('Exception: ', '');
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    final title = (widget.itemTitle ?? '').trim().isEmpty
        ? 'Sĩ số thực tế'
        : widget.itemTitle!;
    return Scaffold(
      appBar: AppBar(
        leading: const AppBackLeading(),
        title: Text(title),
      ),
      body: _loading
          ? const Center(child: CircularProgressIndicator())
          : ListView(
              padding: const EdgeInsets.all(16),
              children: [
                Text(
                  'Ghi sĩ số người đi thực tế trên xe (học sinh + giáo viên + phụ huynh) và chụp ảnh giấy xác nhận có chữ ký hướng dẫn viên và giáo viên. Vận hành dùng số này để tính tiền.',
                  style: TextStyle(color: AppTheme.onSurfaceVariant, height: 1.4),
                ),
                if ((widget.vehicleLabel ?? '').isNotEmpty) ...[
                  const SizedBox(height: 8),
                  Text('Xe: ${widget.vehicleLabel}', style: const TextStyle(fontWeight: FontWeight.w700)),
                ],
                if (_view != null) ...[
                  const SizedBox(height: 12),
                  Text(
                    'Theo danh sách xếp xe: ${_view!.plannedStudentCount} HS · ${_view!.plannedTeacherCount} GV · ${_view!.plannedParentCount} PH',
                    style: const TextStyle(fontSize: 13),
                  ),
                ],
                const SizedBox(height: 16),
                _CountField(controller: _studentController, label: 'Số học sinh thực tế'),
                const SizedBox(height: 12),
                _CountField(controller: _teacherController, label: 'Số giáo viên đi cùng'),
                const SizedBox(height: 12),
                _CountField(controller: _parentController, label: 'Số phụ huynh đi cùng'),
                const SizedBox(height: 16),
                if (_photo != null)
                  ClipRRect(
                    borderRadius: BorderRadius.circular(12),
                    child: Image.file(File(_photo!.path), height: 180, fit: BoxFit.cover),
                  )
                else if ((_view?.photoUrl ?? '').isNotEmpty)
                  const Text('Đã có ảnh gửi trước đó. Chụp lại nếu cần cập nhật.'),
                const SizedBox(height: 12),
                Row(
                  children: [
                    Expanded(
                      child: AppButton(
                        label: 'Chụp ảnh',
                        onPressed: _submitting ? null : () => _pickPhoto(camera: true),
                      ),
                    ),
                    const SizedBox(width: 8),
                    Expanded(
                      child: AppButton(
                        label: 'Chọn ảnh',
                        onPressed: _submitting ? null : () => _pickPhoto(camera: false),
                      ),
                    ),
                  ],
                ),
                if (_error != null) ...[
                  const SizedBox(height: 12),
                  Text(_error!, style: const TextStyle(color: Colors.red)),
                ],
                const SizedBox(height: 20),
                AppButton(
                  label: _submitting ? 'Đang gửi…' : 'Gửi về vận hành',
                  onPressed: _submitting ? null : _submit,
                ),
              ],
            ),
    );
  }
}

class _CountField extends StatelessWidget {
  const _CountField({required this.controller, required this.label});

  final TextEditingController controller;
  final String label;

  @override
  Widget build(BuildContext context) {
    return TextField(
      controller: controller,
      keyboardType: TextInputType.number,
      decoration: InputDecoration(
        labelText: label,
        border: const OutlineInputBorder(),
      ),
    );
  }
}
