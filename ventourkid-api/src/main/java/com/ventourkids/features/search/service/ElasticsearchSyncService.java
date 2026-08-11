package com.ventourkids.features.search.service;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import com.ventourkids.common.exception.AppException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.sql.Timestamp;
import java.text.Normalizer;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class ElasticsearchSyncService {
    private static final Logger log = LoggerFactory.getLogger(ElasticsearchSyncService.class);

    private final ElasticsearchClient client;
    private final JdbcTemplate jdbcTemplate;
    private final String studentsIndex;
    private final String mediaIndex;
    private final String tourPackagesIndex;

    public ElasticsearchSyncService(
            ObjectProvider<ElasticsearchClient> clientProvider,
            JdbcTemplate jdbcTemplate,
            @Value("${elasticsearch.indexes.students:ventourkids-students}") String studentsIndex,
            @Value("${elasticsearch.indexes.media:ventourkids-media}") String mediaIndex,
            @Value("${elasticsearch.indexes.tour-packages:ventourkids-tour-packages}") String tourPackagesIndex) {
        this.client = clientProvider.getIfAvailable();
        this.jdbcTemplate = jdbcTemplate;
        this.studentsIndex = studentsIndex;
        this.mediaIndex = mediaIndex;
        this.tourPackagesIndex = tourPackagesIndex;
    }

    /**
     * Legacy PG outbox table {@code elasticsearch_sync_outbox} was dropped.
     * Producers now call this service directly or publish a Kafka sync event.
     * Kept as a no-op scheduled method so existing config keys remain harmless.
     */
    @Scheduled(fixedDelayString = "${elasticsearch.outbox.fixed-delay-ms:5000}")
    public void relayOutbox() {
        // no-op — outbox table removed in schema refactor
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
                case "TOUR_PACKAGE_CREATED", "TOUR_PACKAGE_UPDATED", "TOUR_PACKAGE_PUBLISHED",
                        "TOUR_PACKAGE_STATUS_CHANGED" -> syncTourPackage(payload);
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
        boolean hasRosterStudentIdColumn = hasColumn("public", "booking_roster_students", "student_id");
        boolean hasProfileImageUrlColumn = hasColumn("public", "booking_roster_students", "profile_image_url");
        String lookupCondition = hasRosterStudentIdColumn
                ? "(brs.id = ? OR brs.student_id = ?)"
                : "brs.id = ?";
        String groupColumn = rosterGroupColumn();
        String groupSelect = groupColumn == null
                ? "NULL::uuid AS class_id"
                : "brs.%s AS class_id".formatted(groupColumn);
        String enrollingStatusWhen = hasProfileImageUrlColumn
                ? "                           WHEN brs.profile_image_url IS NOT NULL THEN 'ENROLLING'\n"
                : "";
        String profileImageSelect = hasProfileImageUrlColumn
                ? "brs.profile_image_url"
                : "NULL::text";
        List<Object> params = new ArrayList<>();
        params.add(studentId);
        if (hasRosterStudentIdColumn) {
            params.add(studentId);
        }
        Map<String, Object> doc = jdbcTemplate.queryForObject("""
                SELECT brs.id AS student_id,
                       brs.school_id,
                       %s,
                       op.id AS tour_id,
                       brs.class_name,
                       COALESCE(brs.full_name_masked, 'Student ' || brs.row_number) AS full_name,
                       CASE
                           WHEN EXISTS (
                               SELECT 1 FROM face_embedding fe
                               WHERE fe.roster_student_id = brs.id
                                 AND fe.status = 'ACTIVE'
                                 AND fe.is_primary = true
                           ) THEN 'ACTIVE'
%s
                           ELSE 'NOT_ENROLLED'
                       END AS face_status,
                       %s AS image_url
                FROM booking_roster_students brs
                JOIN operation_plans op ON op.id = brs.operation_plan_id
                WHERE %s
                  AND brs.roster_status = 'ACTIVE'
                ORDER BY brs.updated_at DESC NULLS LAST
                LIMIT 1
                """.formatted(groupSelect, enrollingStatusWhen, profileImageSelect, lookupCondition),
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
                params.toArray());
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
                LEFT JOIN user_profiles srp ON srp.id = b.school_representative_profile_id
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
                SELECT
                    mfm.student_id,
                    mfm.student_display_name
                FROM media_face_matches mfm
                WHERE mfm.media_id = ?
                  AND mfm.student_id IS NOT NULL
                """,
                mediaId);
        doc.put("taggedStudents", matches.stream()
                .map(row -> row.get("student_id"))
                .filter(value -> value != null)
                .map(String::valueOf)
                .toList());
        doc.put("taggedStudentNames", matches.stream()
                .map(row -> row.get("student_display_name"))
                .filter(value -> value != null)
                .map(String::valueOf)
                .toList());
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

    private void syncTourPackage(Map<String, Object> payload) throws IOException {
        UUID tourPackageId = uuid(payload.get("tourPackageId"));
        if (tourPackageId == null) {
            return;
        }
        Map<String, Object> doc = tourPackageDocument(tourPackageId);
        if (doc == null || !"PUBLISHED".equals(doc.get("status"))) {
            deleteTourPackage(tourPackageId);
            return;
        }
        client.index(i -> i.index(tourPackagesIndex).id(tourPackageId.toString()).document(doc));
    }

    private void deleteTourPackage(UUID tourPackageId) throws IOException {
        boolean exists = client.exists(e -> e.index(tourPackagesIndex).id(tourPackageId.toString())).value();
        if (exists) {
            client.delete(d -> d.index(tourPackagesIndex).id(tourPackageId.toString()));
        }
    }

    private Map<String, Object> tourPackageDocument(UUID tourPackageId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT id,
                       name,
                       target_grade,
                       description,
                       duration_days,
                       min_capacity,
                       max_capacity,
                       base_price,
                       status,
                       tags,
                       updated_at
                FROM tour_packages
                WHERE id = ?
                """, tourPackageId);
        if (rows.isEmpty()) {
            return null;
        }
        Map<String, Object> row = rows.get(0);
        Map<String, Object> doc = new LinkedHashMap<>();
        doc.put("tourPackageId", String.valueOf(row.get("id")));
        doc.put("name", row.get("name"));
        doc.put("nameSearch", normalizeForSearch(row.get("name")));
        doc.put("targetGrade", row.get("target_grade"));
        doc.put("description", row.get("description"));
        doc.put("durationDays", row.get("duration_days"));
        doc.put("minCapacity", row.get("min_capacity"));
        doc.put("maxCapacity", row.get("max_capacity"));
        doc.put("basePrice", row.get("base_price"));
        doc.put("status", row.get("status"));
        doc.put("tagNames", stringList(row.get("tags")));
        Timestamp updatedAt = (Timestamp) row.get("updated_at");
        doc.put("updatedAt", updatedAt == null ? Instant.now().toString() : updatedAt.toInstant().toString());
        doc.put("destinationNames", jdbcTemplate.queryForList("""
                SELECT DISTINCT d.destination_name
                FROM tour_package_itinerary_item tpi
                JOIN activity_templates a ON a.id = tpi.activity_id
                JOIN destinations d ON d.id = a.destination_id
                WHERE tpi.tour_package_id = ?
                  AND tpi.activity_id IS NOT NULL
                ORDER BY d.destination_name
                """, String.class, tourPackageId));
        doc.put("activityNames", jdbcTemplate.queryForList("""
                SELECT DISTINCT a.name
                FROM tour_package_itinerary_item tpi
                JOIN activity_templates a ON a.id = tpi.activity_id
                WHERE tpi.tour_package_id = ?
                  AND tpi.activity_id IS NOT NULL
                ORDER BY a.name
                """, String.class, tourPackageId));
        return doc;
    }

    private List<String> stringList(Object value) {
        if (value == null) {
            return List.of();
        }
        if (value instanceof java.sql.Array array) {
            try {
                Object raw = array.getArray();
                if (raw instanceof String[] strings) {
                    return List.of(strings);
                }
                if (raw instanceof Object[] objects) {
                    return java.util.Arrays.stream(objects).map(String::valueOf).toList();
                }
            } catch (java.sql.SQLException ignored) {
                return List.of();
            }
        }
        if (value instanceof String[] strings) {
            return List.of(strings);
        }
        if (value instanceof Iterable<?> iterable) {
            List<String> result = new ArrayList<>();
            for (Object item : iterable) {
                if (item != null) {
                    result.add(String.valueOf(item));
                }
            }
            return result;
        }
        return List.of(String.valueOf(value));
    }

    private UUID uuid(Object value) {
        return value == null ? null : UUID.fromString(String.valueOf(value));
    }

    private String normalizeForSearch(Object value) {
        if (value == null) {
            return "";
        }
        String text = String.valueOf(value).toLowerCase(Locale.ROOT).replace('đ', 'd');
        return Normalizer.normalize(text, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .replaceAll("[^a-z0-9]+", " ")
                .trim();
    }

    private String displayName(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return "";
        }
        String[] parts = fullName.trim().split("\\s+");
        return parts[parts.length - 1];
    }

    private String rosterGroupColumn() {
        if (hasColumn("public", "booking_roster_students", "operation_group_id")) {
            return "operation_group_id";
        }
        if (hasColumn("public", "booking_roster_students", "class_id")) {
            return "class_id";
        }
        return null;
    }

    private boolean hasColumn(String schema, String table, String column) {
        try {
            Boolean exists = jdbcTemplate.queryForObject("""
                    SELECT EXISTS (
                        SELECT 1
                        FROM information_schema.columns
                        WHERE table_schema = ?
                          AND table_name = ?
                          AND column_name = ?
                    )
                    """,
                    Boolean.class,
                    schema,
                    table,
                    column);
            return Boolean.TRUE.equals(exists);
        } catch (RuntimeException exception) {
            return false;
        }
    }
}
