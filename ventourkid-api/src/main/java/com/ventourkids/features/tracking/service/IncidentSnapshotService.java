package com.ventourkids.features.tracking.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.tracking.dto.IncidentSnapshotDto;
import com.ventourkids.features.tracking.entity.IncidentTrackingSnapshot;
import com.ventourkids.features.tracking.repository.IncidentTrackingSnapshotRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class IncidentSnapshotService {
    private final IncidentTrackingSnapshotRepository snapshotRepository;
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;
    private final DeviceCredentialCryptoService cryptoService;

    public IncidentSnapshotService(
            IncidentTrackingSnapshotRepository snapshotRepository,
            JdbcTemplate jdbcTemplate,
            ObjectMapper objectMapper,
            DeviceCredentialCryptoService cryptoService) {
        this.snapshotRepository = snapshotRepository;
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
        this.cryptoService = cryptoService;
    }

    @Transactional
    public IncidentTrackingSnapshot capture(UUID incidentId, UUID operationPlanId, Instant incidentTime) {
        IncidentTrackingSnapshot existing = snapshotRepository.findByIncidentId(incidentId).orElse(null);
        if (existing != null) {
            return existing;
        }
        Instant to = incidentTime == null ? Instant.now() : incidentTime;
        Instant from = to.minus(Duration.ofMinutes(10));
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("operationPlanId", operationPlanId);
        snapshot.put("capturedFrom", from);
        snapshot.put("capturedTo", to);
        snapshot.put("telemetry", telemetry(operationPlanId, from, to));
        snapshot.put("alerts", alerts(operationPlanId, from, to));
        snapshot.put("checkpointEvents", checkpoints(operationPlanId, from, to));
        snapshot.put("attendance", attendance(operationPlanId, from, to));

        try {
            IncidentTrackingSnapshot value = new IncidentTrackingSnapshot();
            value.setIncidentId(incidentId);
            value.setEncryptedSnapshot(cryptoService.encrypt(objectMapper.writeValueAsString(snapshot)));
            value.setEncryptionKeyVersion("v1");
            value.setCapturedFrom(from);
            value.setCapturedTo(to);
            return snapshotRepository.save(value);
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to capture encrypted incident snapshot", exception);
        }
    }

    @Transactional(readOnly = true)
    public IncidentSnapshotDto read(UUID incidentId) {
        IncidentTrackingSnapshot value = snapshotRepository.findByIncidentId(incidentId)
                .orElseThrow(() -> new IllegalStateException("Incident snapshot was not found"));
        try {
            JsonNode json = objectMapper.readTree(cryptoService.decrypt(value.getEncryptedSnapshot()));
            return new IncidentSnapshotDto(incidentId, value.getCapturedFrom(), value.getCapturedTo(), json);
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to decrypt incident snapshot", exception);
        }
    }

    private List<Map<String, Object>> telemetry(UUID planId, Instant from, Instant to) {
        return jdbcTemplate.queryForList("""
                SELECT telemetry.id,
                       telemetry.assignment_id,
                       telemetry.event_type,
                       COALESCE(telemetry.filtered_latitude, telemetry.latitude) AS latitude,
                       COALESCE(telemetry.filtered_longitude, telemetry.longitude) AS longitude,
                       telemetry.accuracy_meters,
                       telemetry.derived_speed_kph,
                       telemetry.quality_status,
                       telemetry.recorded_at,
                       telemetry.received_at
                FROM telemetry_events telemetry
                JOIN tracker_assignments assignment ON assignment.id = telemetry.assignment_id
                WHERE assignment.operation_plan_id = ?
                  AND telemetry.recorded_at BETWEEN ? AND ?
                ORDER BY telemetry.recorded_at
                """, planId, Timestamp.from(from), Timestamp.from(to));
    }

    private List<Map<String, Object>> alerts(UUID planId, Instant from, Instant to) {
        return jdbcTemplate.queryForList("""
                SELECT id, assignment_id, alert_type, severity, status, title, message,
                       evidence::text AS evidence, first_occurred_at, last_occurred_at,
                       acknowledged_at, resolved_at
                FROM tracking_alerts
                WHERE operation_plan_id = ?
                  AND last_occurred_at BETWEEN ? AND ?
                ORDER BY last_occurred_at
                """, planId, Timestamp.from(from), Timestamp.from(to));
    }

    private List<Map<String, Object>> checkpoints(UUID planId, Instant from, Instant to) {
        return jdbcTemplate.queryForList("""
                SELECT event.id, event.journey_id, event.checkpoint_id, event.event_type,
                       event.source, event.occurred_at
                FROM operation_checkpoint_events event
                JOIN vehicle_journeys journey ON journey.id = event.journey_id
                WHERE journey.operation_plan_id = ?
                  AND event.occurred_at BETWEEN ? AND ?
                ORDER BY event.occurred_at
                """, planId, Timestamp.from(from), Timestamp.from(to));
    }

    private List<Map<String, Object>> attendance(UUID planId, Instant from, Instant to) {
        return jdbcTemplate.queryForList("""
                SELECT session.id AS session_id, session.checkpoint_id, session.status AS session_status,
                       record.student_id, record.final_status, record.method, record.recorded_at
                FROM attendance_sessions session
                LEFT JOIN attendance_records record ON record.session_id = session.id
                WHERE session.tour_id = ?
                  AND session.started_at BETWEEN ? AND ?
                ORDER BY session.started_at, record.recorded_at
                """, planId, Timestamp.from(from), Timestamp.from(to));
    }
}
