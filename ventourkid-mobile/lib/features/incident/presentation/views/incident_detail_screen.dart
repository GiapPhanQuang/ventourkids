import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../app/providers.dart';
import '../../../attendance/domain/entities/offline_attendance.dart';
import '../../domain/entities/incident_report.dart';
import '../../domain/entities/incident_severity.dart';
import '../widgets/incident_status_badge.dart';

/// Incident detail screen — shown when tapping an item in the list.
class IncidentDetailScreen extends ConsumerStatefulWidget {
  const IncidentDetailScreen({super.key, required this.incidentId});

  final String incidentId;

  @override
  ConsumerState<IncidentDetailScreen> createState() =>
      _IncidentDetailScreenState();
}

class _IncidentDetailScreenState extends ConsumerState<IncidentDetailScreen> {
  List<AttendanceStudent> _rosterStudents = [];
  bool _rosterLoaded = false;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      ref
          .read(incidentViewModelProvider.notifier)
          .loadIncidentDetail(widget.incidentId);
    });
  }

  Future<void> _loadRosterIfNeeded(String tourId) async {
    if (_rosterLoaded || tourId.isEmpty) return;
    _rosterLoaded = true;
    try {
      final students =
          await ref.read(attendanceRemoteDataSourceProvider).listStudents(tourId);
      if (mounted) setState(() => _rosterStudents = students);
    } catch (_) {
      _rosterLoaded = false;
    }
  }

  String _studentLabel(String studentId) {
    for (final student in _rosterStudents) {
      if (student.rosterStudentId == studentId) {
        if (student.className?.isNotEmpty == true) {
          return '${student.fullName} (${student.className})';
        }
        return student.fullName;
      }
    }
    return studentId;
  }

  @override
  Widget build(BuildContext context) {
    final state = ref.watch(incidentViewModelProvider);
    final incident = state.selectedIncident;

    if (incident != null) {
      final rosterTourId = incident.tourInstanceId ?? incident.tourId;
      WidgetsBinding.instance.addPostFrameCallback((_) {
        _loadRosterIfNeeded(rosterTourId);
      });
    }

    return Scaffold(
      backgroundColor: const Color(0xFF0F1117),
      appBar: AppBar(
        backgroundColor: const Color(0xFF1A1D27),
        title: const Text(
          'Chi tiết sự cố',
          style: TextStyle(color: Colors.white, fontWeight: FontWeight.bold),
        ),
        iconTheme: const IconThemeData(color: Colors.white),
      ),
      body: state.isLoadingDetail && incident == null
          ? const Center(
              child: CircularProgressIndicator(color: Color(0xFF7C3AED)),
            )
          : state.errorMessage != null && incident == null
              ? Center(
                  child: Padding(
                    padding: const EdgeInsets.all(24),
                    child: Column(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        Text(
                          state.errorMessage!,
                          textAlign: TextAlign.center,
                          style: const TextStyle(color: Colors.white70),
                        ),
                        const SizedBox(height: 16),
                        ElevatedButton(
                          onPressed: () => ref
                              .read(incidentViewModelProvider.notifier)
                              .loadIncidentDetail(widget.incidentId),
                          style: ElevatedButton.styleFrom(
                            backgroundColor: const Color(0xFF7C3AED),
                          ),
                          child: const Text('Thử lại'),
                        ),
                      ],
                    ),
                  ),
                )
              : incident == null
                  ? const Center(
                      child: Text(
                        'Không tìm thấy sự cố.',
                        style: TextStyle(color: Colors.white54),
                      ),
                    )
                  : RefreshIndicator(
                      color: const Color(0xFF7C3AED),
                      onRefresh: () => ref
                          .read(incidentViewModelProvider.notifier)
                          .loadIncidentDetail(widget.incidentId),
                      child: ListView(
                        physics: const AlwaysScrollableScrollPhysics(),
                        padding: const EdgeInsets.all(20),
                        children: [
                          Row(
                            children: [
                              Expanded(
                                child: Text(
                                  incident.title,
                                  style: const TextStyle(
                                    color: Colors.white,
                                    fontSize: 20,
                                    fontWeight: FontWeight.bold,
                                  ),
                                ),
                              ),
                              IncidentStatusBadge(status: incident.status),
                            ],
                          ),
                          const SizedBox(height: 12),
                          Wrap(
                            spacing: 8,
                            runSpacing: 8,
                            children: [
                              _Chip(
                                label: incident.incidentType.label,
                                color: const Color(0xFF7C3AED),
                              ),
                              _Chip(
                                label: incident.severity.label,
                                color: incident.severity.color,
                              ),
                              if (incident.offlineCreated)
                                const _Chip(
                                  label: 'Offline',
                                  color: Color(0xFFFF9800),
                                ),
                            ],
                          ),
                          const SizedBox(height: 20),
                          _InfoCard(
                            children: [
                              _InfoRow(
                                label: 'Thời gian',
                                value: _formatDateTime(incident.incidentTime),
                              ),
                              _InfoRow(
                                label: 'Vị trí',
                                value: incident.locationText ?? 'Không rõ',
                              ),
                              if (incident.latitude != null &&
                                  incident.longitude != null)
                                _InfoRow(
                                  label: 'GPS',
                                  value:
                                      '${incident.latitude!.toStringAsFixed(5)}, ${incident.longitude!.toStringAsFixed(5)}',
                                ),
                              if (incident.acknowledgedAt != null)
                                _InfoRow(
                                  label: 'Tiếp nhận lúc',
                                  value: _formatDateTime(incident.acknowledgedAt!),
                                ),
                              if (incident.resolvedAt != null)
                                _InfoRow(
                                  label: 'Giải quyết lúc',
                                  value: _formatDateTime(incident.resolvedAt!),
                                ),
                            ],
                          ),
                          const SizedBox(height: 16),
                          _buildStudentsSection(incident),
                          if (incident.description != null &&
                              incident.description!.isNotEmpty) ...[
                            const SizedBox(height: 16),
                            const Text(
                              'Mô tả',
                              style: TextStyle(
                                color: Colors.white70,
                                fontWeight: FontWeight.bold,
                              ),
                            ),
                            const SizedBox(height: 8),
                            Text(
                              incident.description!,
                              style: const TextStyle(
                                color: Colors.white,
                                height: 1.4,
                              ),
                            ),
                          ],
                          if (incident.resolutionNote != null &&
                              incident.resolutionNote!.isNotEmpty) ...[
                            const SizedBox(height: 16),
                            const Text(
                              'Ghi chú giải quyết',
                              style: TextStyle(
                                color: Colors.white70,
                                fontWeight: FontWeight.bold,
                              ),
                            ),
                            const SizedBox(height: 8),
                            Text(
                              incident.resolutionNote!,
                              style: const TextStyle(
                                color: Colors.white,
                                height: 1.4,
                              ),
                            ),
                          ],
                          const SizedBox(height: 16),
                          _buildEvidenceSection(incident),
                          if (incident.severity == IncidentSeverity.critical) ...[
                            const SizedBox(height: 24),
                            Container(
                              padding: const EdgeInsets.all(14),
                              decoration: BoxDecoration(
                                color: const Color(0xFF7B0000)
                                    .withValues(alpha: 0.25),
                                borderRadius: BorderRadius.circular(12),
                                border: Border.all(
                                  color: const Color(0xFFF44336),
                                ),
                              ),
                              child: const Text(
                                'Sự cố mức khẩn cấp. Tiếp tục theo dõi và chờ hướng dẫn từ Tour Manager.',
                                style: TextStyle(color: Color(0xFFFFAB91)),
                              ),
                            ),
                          ],
                        ],
                      ),
                    ),
    );
  }

  Widget _buildStudentsSection(IncidentReport incident) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(
          'Học sinh liên quan (${incident.affectedStudentIds.length})',
          style: const TextStyle(
            color: Colors.white70,
            fontWeight: FontWeight.bold,
          ),
        ),
        const SizedBox(height: 8),
        if (incident.affectedStudentIds.isEmpty)
          Container(
            width: double.infinity,
            padding: const EdgeInsets.all(12),
            decoration: BoxDecoration(
              color: const Color(0xFF1A1D27),
              borderRadius: BorderRadius.circular(10),
            ),
            child: const Text(
              'Không có học sinh nào được chọn trong báo cáo này.',
              style: TextStyle(color: Colors.white54, fontSize: 13),
            ),
          )
        else
          ...incident.affectedStudentIds.map(
            (id) => Container(
              width: double.infinity,
              margin: const EdgeInsets.only(bottom: 8),
              padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 10),
              decoration: BoxDecoration(
                color: const Color(0xFF1A1D27),
                borderRadius: BorderRadius.circular(10),
              ),
              child: Row(
                children: [
                  const Icon(Icons.person_outline, color: Color(0xFF7C3AED), size: 18),
                  const SizedBox(width: 8),
                  Expanded(
                    child: Text(
                      _studentLabel(id),
                      style: const TextStyle(color: Colors.white, fontSize: 13),
                    ),
                  ),
                ],
              ),
            ),
          ),
      ],
    );
  }

  Widget _buildEvidenceSection(IncidentReport incident) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(
          'Bằng chứng (${incident.evidences.length})',
          style: const TextStyle(
            color: Colors.white70,
            fontWeight: FontWeight.bold,
          ),
        ),
        const SizedBox(height: 8),
        if (incident.evidences.isEmpty)
          Container(
            width: double.infinity,
            padding: const EdgeInsets.all(12),
            decoration: BoxDecoration(
              color: const Color(0xFF1A1D27),
              borderRadius: BorderRadius.circular(10),
            ),
            child: const Text(
              'Chưa có ảnh hoặc ghi chú đính kèm.',
              style: TextStyle(color: Colors.white54, fontSize: 13),
            ),
          )
        else
          ...incident.evidences.map((evidence) {
            final isImage = evidence.evidenceType == 'IMAGE' &&
                evidence.fileUrl != null &&
                evidence.fileUrl!.isNotEmpty;
            return Container(
              margin: const EdgeInsets.only(bottom: 8),
              padding: const EdgeInsets.all(12),
              decoration: BoxDecoration(
                color: const Color(0xFF1A1D27),
                borderRadius: BorderRadius.circular(10),
              ),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  if (isImage)
                    ClipRRect(
                      borderRadius: BorderRadius.circular(8),
                      child: Image.network(
                        evidence.fileUrl!,
                        height: 160,
                        width: double.infinity,
                        fit: BoxFit.cover,
                        errorBuilder: (_, __, ___) => const Text(
                          'Không tải được ảnh',
                          style: TextStyle(color: Colors.white54),
                        ),
                      ),
                    )
                  else
                    Text(
                      evidence.noteContent ??
                          evidence.fileUrl ??
                          evidence.evidenceType,
                      style: const TextStyle(color: Colors.white),
                    ),
                ],
              ),
            );
          }),
      ],
    );
  }

  String _formatDateTime(DateTime dt) =>
      '${dt.day.toString().padLeft(2, '0')}/'
      '${dt.month.toString().padLeft(2, '0')}/'
      '${dt.year}  '
      '${dt.hour.toString().padLeft(2, '0')}:'
      '${dt.minute.toString().padLeft(2, '0')}';
}

class _Chip extends StatelessWidget {
  const _Chip({required this.label, required this.color});

  final String label;
  final Color color;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
      decoration: BoxDecoration(
        color: color.withValues(alpha: 0.15),
        borderRadius: BorderRadius.circular(16),
        border: Border.all(color: color.withValues(alpha: 0.5)),
      ),
      child: Text(
        label,
        style: TextStyle(
          color: color,
          fontSize: 12,
          fontWeight: FontWeight.bold,
        ),
      ),
    );
  }
}

class _InfoCard extends StatelessWidget {
  const _InfoCard({required this.children});

  final List<Widget> children;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(
        color: const Color(0xFF1A1D27),
        borderRadius: BorderRadius.circular(12),
      ),
      child: Column(children: children),
    );
  }
}

class _InfoRow extends StatelessWidget {
  const _InfoRow({required this.label, required this.value});

  final String label;
  final String value;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 6),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          SizedBox(
            width: 130,
            child: Text(
              label,
              style: const TextStyle(color: Colors.white54, fontSize: 13),
            ),
          ),
          Expanded(
            child: Text(
              value,
              style: const TextStyle(color: Colors.white, fontSize: 13),
            ),
          ),
        ],
      ),
    );
  }
}
