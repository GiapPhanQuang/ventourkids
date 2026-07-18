package com.ventourkids.features.search.service;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.integration.kafka.KafkaEventPublisher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class ElasticsearchSyncService {
    private static final Logger log = LoggerFactory.getLogger(ElasticsearchSyncService.class);
    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {
    };

    private final ElasticsearchClient client;
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;
    private final KafkaEventPublisher kafkaEventPublisher;
    private final String studentsIndex;
    private final String mediaIndex;

    public ElasticsearchSyncService(
            ObjectProvider<ElasticsearchClient> clientProvider,
            JdbcTemplate jdbcTemplate,
            ObjectMapper objectMapper,
            KafkaEventPublisher kafkaEventPublisher,
            @Value("${elasticsearch.indexes.students:ventourkids-students}") String studentsIndex,
            @Value("${elasticsearch.indexes.media:ventourkids-media}") String mediaIndex) {
        this.client = clientProvider.getIfAvailable();
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
        this.kafkaEventPublisher = kafkaEventPublisher;
        this.studentsIndex = studentsIndex;
        this.mediaIndex = mediaIndex;
    }

    @Scheduled(fixedDelayString = "${elasticsearch.outbox.fixed-delay-ms:5000}")
    @Transactional
    public void relayOutbox() {
        List<OutboxRow> rows = jdbcTemplate.query("""
                SELECT id, event_type, payload::text AS payload
                FROM elasticsearch_sync_outbox
                WHERE sync_status IN ('PENDING', 'FAILED')
                  AND retry_count < 5
                ORDER BY created_at ASC
                LIMIT 100
                FOR UPDATE SKIP LOCKED
                """,
                (rs, rowNum) -> new OutboxRow(
                        rs.getObject("id", UUID.class),
                        rs.getString("event_type"),
                        rs.getString("payload")));

        for (OutboxRow row : rows) {
            try {
                Map<String, Object> payload = objectMapper.readValue(row.payload(), MAP_TYPE);
                payload.put("outboxId", row.id().toString());
                kafkaEventPublisher.publishElasticsearchSyncEvent(row.eventType(), payload);
                jdbcTemplate.update("""
                        UPDATE elasticsearch_sync_outbox
                        SET sync_status = 'SYNCED', synced_at = now(), processed_at = now(), last_error = NULL
                        WHERE id = ?
                        """,
                        row.id());
            } catch (Exception exception) {
                jdbcTemplate.update("""
                        UPDATE elasticsearch_sync_outbox
                        SET sync_status = 'FAILED', retry_count = retry_count + 1, last_error = ?, processed_at = now()
                        WHERE id = ?
                        """,
                        exception.getMessage(),
                        row.id());
            }
        }
    }

    public void handleSyncEvent(String eventType, Map<String, Object> payload) {
        if (client == null) {
            log.debug("Elasticsearch disabled, skip {}", eventType);
            return;
        }
        try {
            switch (eventType) {
                case "FACE_ENROLLMENT_SAVED", "ROSTER_IMPORTED", "CONSENT_FACE_REVOKED" -> upsertStudent(payload);
                case "MEDIA_APPROVED" -> upsertMedia(payload);
                case "MEDIA_REJECTED", "MEDIA_HIDDEN", "MEDIA_DELETED_BY_POLICY" -> deleteMedia(payload);
                default -> log.debug("No Elasticsearch handler for {}", eventType);
            }
        } catch (IOException exception) {
            throw new AppException("ES-004", "Unable to sync Elasticsearch document", HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    private void upsertStudent(Map<String, Object> payload) throws IOException {
        UUID studentId = uuid(payload.get("studentId"));
        if (studentId == null) {
            return;
        }
        Map<String, Object> doc = jdbcTemplate.queryForObject("""
                SELECT COALESCE(brs.student_id, brs.id) AS student_id,
                       brs.school_id,
                       brs.class_id,
                       op.booking_id AS tour_id,
                       brs.class_name,
                       COALESCE(brs.full_name_masked, 'Student ' || brs.row_number) AS full_name,
                       CASE
                           WHEN EXISTS (
                               SELECT 1 FROM face_embedding fe
                               WHERE fe.roster_student_id = brs.id
                                 AND fe.status = 'ACTIVE'
                                 AND fe.is_primary = true
                           ) THEN 'ACTIVE'
                           WHEN brs.profile_image_url IS NOT NULL THEN 'ENROLLING'
                           ELSE 'NOT_ENROLLED'
                       END AS face_status,
                       brs.profile_image_url AS image_url
                FROM booking_roster_students brs
                JOIN operation_plans op ON op.id = brs.operation_plan_id
                WHERE COALESCE(brs.student_id, brs.id) = ?
                  AND brs.roster_status = 'ACTIVE'
                ORDER BY brs.updated_at DESC NULLS LAST
                LIMIT 1
                """,
                (rs, rowNum) -> {
                    Map<String, Object> map = new LinkedHashMap<>();
                    map.put("studentId", rs.getString("student_id"));
                    map.put("schoolId", rs.getString("school_id"));
                    map.put("classId", rs.getString("class_id"));
                    map.put("tourId", rs.getString("tour_id"));
                    map.put("fullName", rs.getString("full_name"));
                    map.put("displayName", displayName(rs.getString("full_name")));
                    map.put("grade", rs.getString("class_name"));
                    map.put("faceEnrollmentStatus", rs.getString("face_status") == null ? "NOT_ENROLLED" : rs.getString("face_status"));
                    map.put("primaryFaceImageUrl", rs.getString("image_url"));
                    map.put("updatedAt", Instant.now().toString());
                    return map;
                },
                studentId);
        client.index(i -> i.index(studentsIndex).id(studentId.toString()).document(doc));
    }

    private void upsertMedia(Map<String, Object> payload) throws IOException {
        UUID mediaId = uuid(payload.get("mediaId"));
        if (mediaId == null) {
            return;
        }
        Map<String, Object> doc = jdbcTemplate.queryForObject("""
                SELECT tm.id AS media_id,
                       tm.tour_id,
                       tm.uploader_account_id,
                       tm.uploader_role,
                       tm.media_type,
                       tm.status,
                       tm.caption,
                       tm.captured_at,
                       srp.school_id,
                       tm.group_id,
                       concat(lower(dm.storage_provider), '://', dm.bucket_name, '/', dm.object_key) AS file_url
                FROM tour_media tm
                JOIN document_metadata dm ON dm.id = tm.document_metadata_id
                LEFT JOIN operation_plans op ON op.id = tm.tour_id
                LEFT JOIN bookings b ON b.id = op.booking_id
                LEFT JOIN school_representative_profiles srp ON srp.id = b.school_representative_profile_id
                WHERE tm.id = ?
                """,
                (rs, rowNum) -> {
                    Map<String, Object> map = new LinkedHashMap<>();
                    map.put("mediaId", rs.getString("media_id"));
                    map.put("tourId", rs.getString("tour_id"));
                    map.put("schoolId", rs.getString("school_id"));
                    map.put("groupId", rs.getString("group_id"));
                    map.put("uploadedBy", rs.getString("uploader_account_id"));
                    map.put("uploaderRole", rs.getString("uploader_role"));
                    map.put("mediaType", rs.getString("media_type"));
                    map.put("fileUrl", rs.getString("file_url"));
                    map.put("thumbnailUrl", rs.getString("file_url"));
                    map.put("caption", rs.getString("caption"));
                    map.put("moderationStatus", rs.getString("status"));
                    Timestamp capturedAt = rs.getTimestamp("captured_at");
                    map.put("takenAt", capturedAt == null ? null : capturedAt.toInstant().toString());
                    map.put("visibilityScope", "AUTHORIZED_PARENT");
                    return map;
                },
                mediaId);
        List<Map<String, Object>> matches = jdbcTemplate.queryForList("""
                SELECT student_id, student_display_name
                FROM media_face_matches
                WHERE media_id = ?
                  AND student_id IS NOT NULL
                """,
                mediaId);
        doc.put("taggedStudents", matches.stream().map(row -> String.valueOf(row.get("student_id"))).toList());
        doc.put("taggedStudentNames", matches.stream().map(row -> String.valueOf(row.get("student_display_name"))).toList());
        client.index(i -> i.index(mediaIndex).id(mediaId.toString()).document(doc));
    }

    private void deleteMedia(Map<String, Object> payload) throws IOException {
        UUID mediaId = uuid(payload.get("mediaId"));
        if (mediaId == null) {
            return;
        }
        boolean exists = client.exists(e -> e.index(mediaIndex).id(mediaId.toString())).value();
        if (exists) {
            client.delete(d -> d.index(mediaIndex).id(mediaId.toString()));
        }
    }

    private UUID uuid(Object value) {
        return value == null ? null : UUID.fromString(String.valueOf(value));
    }

    private String displayName(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return "";
        }
        String[] parts = fullName.trim().split("\\s+");
        return parts[parts.length - 1];
    }

    private record OutboxRow(UUID id, String eventType, String payload) {
    }
}
