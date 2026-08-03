import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:image_picker/image_picker.dart';

import '../../../../app/providers.dart';
import '../../../../shared/widgets/app_back_leading.dart';

class AttachEvidenceScreen extends ConsumerStatefulWidget {
  const AttachEvidenceScreen({
    super.key,
    required this.incidentId,
    required this.tourId,
  });

  final String incidentId;
  final String tourId;

  @override
  ConsumerState<AttachEvidenceScreen> createState() =>
      _AttachEvidenceScreenState();
}

class _AttachEvidenceScreenState extends ConsumerState<AttachEvidenceScreen> {
  final _noteController = TextEditingController();
  final _descriptionController = TextEditingController();
  final _picker = ImagePicker();
  XFile? _selectedFile;
  bool _submitting = false;

  @override
  void dispose() {
    _noteController.dispose();
    _descriptionController.dispose();
    super.dispose();
  }

  Future<void> _pickImage() async {
    final file = await _picker.pickImage(
      source: ImageSource.gallery,
      imageQuality: 85,
      maxWidth: 1600,
    );
    if (file == null) return;
    setState(() => _selectedFile = file);
  }

  Future<void> _submit() async {
    final note = _noteController.text.trim();
    final description = _descriptionController.text.trim();
    if (_selectedFile == null && note.isEmpty) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('Chọn ảnh hoặc nhập ghi chú bằng chứng.')),
      );
      return;
    }
    if (_selectedFile != null && widget.tourId.isEmpty) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('Thiếu tourId để tải ảnh bằng chứng.')),
      );
      return;
    }

    setState(() => _submitting = true);
    try {
      final repository = ref.read(incidentRepositoryProvider);
      if (_selectedFile != null) {
        final file = _selectedFile!;
        final uploaded = await repository.uploadEvidenceFile(
          tourId: widget.tourId,
          path: file.path,
          filename: file.name,
        );
        await repository.attachEvidence(
          incidentId: widget.incidentId,
          evidenceType: 'IMAGE',
          fileUrl: uploaded.fileUrl,
          description: description.isEmpty ? null : description,
        );
      }
      if (note.isNotEmpty) {
        await repository.attachEvidence(
          incidentId: widget.incidentId,
          evidenceType: 'NOTE',
          noteContent: note,
          description: description.isEmpty ? null : description,
        );
      }
      if (!mounted) return;
      await ref
          .read(incidentViewModelProvider.notifier)
          .loadIncidentDetail(widget.incidentId);
      if (!mounted) return;
      context.pop(true);
    } catch (error) {
      if (!mounted) return;
      ScaffoldMessenger.of(
        context,
      ).showSnackBar(SnackBar(content: Text(error.toString())));
    } finally {
      if (mounted) setState(() => _submitting = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final file = _selectedFile;
    return Scaffold(
      backgroundColor: const Color(0xFF0F1117),
      appBar: AppBar(
        leading: buildAppBackLeading(context, color: Colors.white),
        backgroundColor: const Color(0xFF1A1D27),
        title: const Text(
          'Đính kèm bằng chứng',
          style: TextStyle(color: Colors.white, fontWeight: FontWeight.bold),
        ),
      ),
      body: ListView(
        padding: const EdgeInsets.all(20),
        children: [
          _Panel(
            children: [
              OutlinedButton.icon(
                onPressed: _submitting ? null : _pickImage,
                icon: const Icon(Icons.image_outlined),
                label: Text(file == null ? 'Chọn ảnh' : 'Đổi ảnh'),
              ),
              if (file != null) ...[
                const SizedBox(height: 12),
                ClipRRect(
                  borderRadius: BorderRadius.circular(10),
                  child: Image.file(
                    File(file.path),
                    height: 180,
                    width: double.infinity,
                    fit: BoxFit.cover,
                  ),
                ),
                const SizedBox(height: 8),
                Text(
                  file.name,
                  style: const TextStyle(color: Colors.white70, fontSize: 12),
                ),
              ],
            ],
          ),
          const SizedBox(height: 14),
          _Panel(
            children: [
              TextField(
                controller: _noteController,
                minLines: 3,
                maxLines: 5,
                style: const TextStyle(color: Colors.white),
                decoration: const InputDecoration(
                  labelText: 'Ghi chú',
                  labelStyle: TextStyle(color: Colors.white70),
                  hintText:
                      'Mô tả thêm tình huống hoặc xác nhận từ hiện trường',
                  hintStyle: TextStyle(color: Colors.white38),
                  border: OutlineInputBorder(),
                ),
              ),
              const SizedBox(height: 12),
              TextField(
                controller: _descriptionController,
                style: const TextStyle(color: Colors.white),
                decoration: const InputDecoration(
                  labelText: 'Mô tả ngắn',
                  labelStyle: TextStyle(color: Colors.white70),
                  border: OutlineInputBorder(),
                ),
              ),
            ],
          ),
          const SizedBox(height: 20),
          ElevatedButton.icon(
            onPressed: _submitting ? null : _submit,
            icon: _submitting
                ? const SizedBox(
                    height: 18,
                    width: 18,
                    child: CircularProgressIndicator(strokeWidth: 2),
                  )
                : const Icon(Icons.cloud_upload_outlined),
            label: const Text('Lưu bằng chứng'),
            style: ElevatedButton.styleFrom(
              backgroundColor: const Color(0xFF7C3AED),
              foregroundColor: Colors.white,
              minimumSize: const Size.fromHeight(48),
            ),
          ),
        ],
      ),
    );
  }
}

class _Panel extends StatelessWidget {
  const _Panel({required this.children});

  final List<Widget> children;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(
        color: const Color(0xFF1A1D27),
        borderRadius: BorderRadius.circular(12),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: children,
      ),
    );
  }
}
