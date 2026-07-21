import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../../domain/entities/incident_report.dart';
import '../widgets/incident_status_badge.dart';
import '../../domain/entities/incident_severity.dart';

/// Card widget for displaying an incident summary in the list.
class IncidentCard extends StatelessWidget {
  const IncidentCard({super.key, required this.incident});

  final IncidentReport incident;

  @override
  Widget build(BuildContext context) {
    return GestureDetector(
      onTap: () => context.push('/incident/${incident.id}'),
      child: Container(
        margin: const EdgeInsets.only(bottom: 12),
        padding: const EdgeInsets.all(16),
        decoration: BoxDecoration(
          color: const Color(0xFF1A1D27),
          borderRadius: BorderRadius.circular(14),
          border: incident.severity == IncidentSeverity.critical
              ? Border.all(color: const Color(0xFF9C27B0).withValues(alpha: 0.5))
              : null,
        ),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            // ── Header: title + severity indicator ──────────────────────────
            Row(
              children: [
                Container(
                  width: 4,
                  height: 40,
                  decoration: BoxDecoration(
                    color: incident.severity.color,
                    borderRadius: BorderRadius.circular(2),
                  ),
                ),
                const SizedBox(width: 12),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        incident.title,
                        style: const TextStyle(
                          color: Colors.white,
                          fontWeight: FontWeight.bold,
                          fontSize: 15,
                        ),
                        maxLines: 2,
                        overflow: TextOverflow.ellipsis,
                      ),
                      const SizedBox(height: 2),
                      Text(
                        incident.incidentType.label,
                        style: const TextStyle(
                            color: Colors.white54, fontSize: 12),
                      ),
                    ],
                  ),
                ),
                IncidentStatusBadge(status: incident.status),
              ],
            ),
            const SizedBox(height: 12),

            // ── Meta info ──────────────────────────────────────────────────
            Row(
              children: [
                const Icon(Icons.schedule_rounded,
                    size: 14, color: Colors.white38),
                const SizedBox(width: 4),
                Text(
                  _formatTime(incident.incidentTime),
                  style:
                      const TextStyle(color: Colors.white38, fontSize: 12),
                ),
                if (incident.locationText != null) ...[
                  const SizedBox(width: 12),
                  const Icon(Icons.location_on_outlined,
                      size: 14, color: Colors.white38),
                  const SizedBox(width: 4),
                  Expanded(
                    child: Text(
                      incident.locationText!,
                      style: const TextStyle(
                          color: Colors.white38, fontSize: 12),
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                    ),
                  ),
                ],
                if (incident.affectedStudentIds.isNotEmpty) ...[
                  const SizedBox(width: 12),
                  const Icon(Icons.person_outlined,
                      size: 14, color: Colors.white38),
                  const SizedBox(width: 4),
                  Text(
                    '${incident.affectedStudentIds.length} HS',
                    style: const TextStyle(
                        color: Colors.white38, fontSize: 12),
                  ),
                ],
              ],
            ),
          ],
        ),
      ),
    );
  }

  String _formatTime(DateTime dt) =>
      '${dt.day}/${dt.month}  ${dt.hour.toString().padLeft(2, '0')}:${dt.minute.toString().padLeft(2, '0')}';
}
