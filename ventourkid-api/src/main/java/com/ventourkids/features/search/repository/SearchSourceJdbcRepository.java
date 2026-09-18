package com.ventourkids.features.search.repository;

import com.ventourkids.features.search.dto.MediaSearchResponse;
import com.ventourkids.features.search.dto.StudentImageSearchResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.text.Normalizer;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * JDBC repository backing Elasticsearch sync, tour-package search, and student-image search.
 * All SQL is copied verbatim from the service layer.
 */
@Repository
public class SearchSourceJdbcRepository {

    private static final String VIETNAMESE_SOURCE =
            "\u00e0\u00e1\u1ea1\u1ea3\u00e3\u00e2\u1ea7\u1ea5\u1ead\u1ea9\u1eab\u0103\u1eb1\u1eaf\u1eb7\u1eb3\u1eb5"
                    + "\u00e8\u00e9\u1eb9\u1ebb\u1ebd\u00ea\u1ec1\u1ebf\u1ec7\u1ec3\u1ec5"
                    + "\u00ec\u00ed\u1ecb\u1ec9\u0129"
                    + "\u00f2\u00f3\u1ecd\u1ecf\u00f5\u00f4\u1ed3\u1ed1\u1ed9\u1ed5\u1ed7\u01a1\u1edd\u1edb\u1ee3\u1edf\u1ee1"
                    + "\u00f9\u00fa\u1ee5\u1ee7\u0169\u01b0\u1eeb\u1ee9\u1ef1\u1eed\u1eef"
                    + "\u1ef3\u00fd\u1ef5\u1ef7\u1ef9\u0111";
    private static final String VIETNAMESE_TARGET =
            "aaaaaaaaaaaaaaaaaeeeeeeeeeeeiiiiiooooooooooooooooouuuuuuuuuuuyyyyyd";

    private final JdbcTemplate jdbcTemplate;

    public SearchSourceJdbcRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    // =========================================================================
    // Elasticsearch sync — student
    // =========================================================================

    public Map<String, Object> findStudentForIndex(UUID studentId,
                                                    boolean hasRosterStudentIdColumn,
                                                    boolean hasProfileImageUrlColumn,
                                                    String groupColumn) {
        String lookupCondition = hasRosterStudentIdColumn
                ? "(brs.id = ? OR brs.student_id = ?)"
                : "brs.id = ?";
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
        return jdbcTemplate.queryForObject("""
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
    }

    // =========================================================================
    // Elasticsearch sync — media
    // =========================================================================

    public Map<String, Object> findMediaForIndex(UUID mediaId) {
        return jdbcTemplate.queryForObject("""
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
    }

    public List<Map<String, Object>> findMediaFaceMatches(UUID mediaId) {
        return jdbcTemplate.queryForList("""
                SELECT
                    mfm.student_id,
                    mfm.student_display_name
                FROM media_face_matches mfm
                WHERE mfm.media_id = ?
                  AND mfm.student_id IS NOT NULL
                """,
                mediaId);
    }

    // =========================================================================
    // Elasticsearch sync / TourPackageSearchService — tour packages
    // =========================================================================

    public Map<String, Object> findTourPackageForIndex(UUID tourPackageId) {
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
        return toTourPackageDocument(tourPackageId, rows.get(0));
    }

    public long countPublishedTourPackages() {
        Long count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM tour_packages
                WHERE status = 'PUBLISHED'
                """, Long.class);
        return count == null ? 0L : count;
    }

    public List<Map<String, Object>> findPublishedTourPackagesForIndex() {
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
                WHERE status = 'PUBLISHED'
                ORDER BY name ASC
                """);
        return rows.stream()
                .map(row -> toTourPackageDocument((UUID) row.get("id"), row))
                .toList();
    }

    private Map<String, Object> toTourPackageDocument(UUID tourPackageId, Map<String, Object> row) {
        Map<String, Object> doc = new LinkedHashMap<>();
        doc.put("tourPackageId", tourPackageId.toString());
        doc.put("name", row.get("name"));
        doc.put("nameSearch", normalizeForSearch(row.get("name")));
        doc.put("targetGrade", row.get("target_grade"));
        doc.put("description", row.get("description"));
        doc.put("durationDays", row.get("duration_days"));
        doc.put("minCapacity", row.get("min_capacity"));
        doc.put("maxCapacity", row.get("max_capacity"));
        doc.put("basePrice", numericField(row.get("base_price")));
        doc.put("status", row.get("status"));
        doc.put("tagNames", stringList(row.get("tags")));
        Timestamp updatedAt = (Timestamp) row.get("updated_at");
        doc.put("updatedAt", updatedAt == null ? Instant.now().toString() : updatedAt.toInstant().toString());
        doc.put("destinationNames", findDestinationNamesForPackage(tourPackageId));
        doc.put("activityNames", findActivityNamesForPackage(tourPackageId));
        return doc;
    }

    public List<String> findDestinationNamesForPackage(UUID tourPackageId) {
        return jdbcTemplate.queryForList("""
                SELECT DISTINCT d.destination_name
                FROM tour_package_itinerary_item tpi
                JOIN activity_templates a ON a.id = tpi.activity_id
                JOIN destinations d ON d.id = a.destination_id
                WHERE tpi.tour_package_id = ?
                  AND tpi.activity_id IS NOT NULL
                ORDER BY d.destination_name
                """, String.class, tourPackageId);
    }

    public List<String> findActivityNamesForPackage(UUID tourPackageId) {
        return jdbcTemplate.queryForList("""
                SELECT DISTINCT a.name
                FROM tour_package_itinerary_item tpi
                JOIN activity_templates a ON a.id = tpi.activity_id
                WHERE tpi.tour_package_id = ?
                  AND tpi.activity_id IS NOT NULL
                ORDER BY a.name
                """, String.class, tourPackageId);
    }

    // =========================================================================
    // StudentImageSearchService — student index and search
    // =========================================================================

    public List<Map<String, Object>> findStudentsForIndex(boolean hasProfileImageUrlColumn,
                                                           boolean hasProfileImageDocumentMetadataIdColumn,
                                                           String groupColumn) {
        String groupSelect = groupColumn == null
                ? "NULL::uuid AS class_id"
                : "brs.%s AS class_id".formatted(groupColumn);
        String enrollingStatusWhen = hasProfileImageUrlColumn
                ? "                           WHEN brs.profile_image_url IS NOT NULL THEN 'ENROLLING'\n"
                : "";
        String profileImageSelect = hasProfileImageUrlColumn
                ? "brs.profile_image_url"
                : "NULL::text";
        String profileImageDocumentMetadataSelect = hasProfileImageDocumentMetadataIdColumn
                ? "brs.profile_image_document_metadata_id"
                : "NULL::uuid";

        return jdbcTemplate.query("""
                SELECT brs.id AS student_id,
                       brs.school_id,
                       %s,
                       brs.operation_plan_id AS tour_id,
                       brs.class_name,
                       COALESCE(brs.full_name_masked, 'Student ' || brs.row_number) AS full_name,
                       CASE
                           WHEN EXISTS (
                               SELECT 1
                               FROM face_embedding fe
                               WHERE fe.roster_student_id = brs.id
                                 AND fe.status = 'ACTIVE'
                           ) THEN 'ACTIVE'
%s
                           ELSE 'NOT_ENROLLED'
                       END AS face_status,
                       %s AS profile_image_url,
                       %s AS profile_image_document_metadata_id,
                       brs.updated_at
                FROM booking_roster_students brs
                WHERE brs.roster_status = 'ACTIVE'
                ORDER BY brs.updated_at DESC NULLS LAST, brs.id
                """.formatted(groupSelect, enrollingStatusWhen, profileImageSelect, profileImageDocumentMetadataSelect),
                (rs, rowNum) -> {
                    UUID profileImageDocumentMetadataId = rs.getObject("profile_image_document_metadata_id", UUID.class);
                    Map<String, Object> document = new LinkedHashMap<>();
                    document.put("studentId", rs.getString("student_id"));
                    document.put("schoolId", rs.getString("school_id"));
                    document.put("classId", rs.getString("class_id"));
                    document.put("tourId", rs.getString("tour_id"));
                    document.put("fullName", rs.getString("full_name"));
                    document.put("displayName", displayName(rs.getString("full_name")));
                    document.put("grade", rs.getString("class_name"));
                    document.put("faceEnrollmentStatus", rs.getString("face_status") == null ? "NOT_ENROLLED" : rs.getString("face_status"));
                    document.put("primaryFaceImageUrl", rs.getString("profile_image_url"));
                    document.put("profileImageDocumentMetadataId", profileImageDocumentMetadataId == null ? null : profileImageDocumentMetadataId.toString());
                    document.put("updatedAt", rs.getTimestamp("updated_at") == null ? Instant.now().toString() : rs.getTimestamp("updated_at").toInstant().toString());
                    return document;
                });
    }

    public long countStudentsFromDatabase(String name, UUID schoolId, UUID classId, UUID tourId,
                                           Boolean enrolled, String groupColumn,
                                           boolean hasRosterStudentIdColumn,
                                           boolean hasProfileImageUrlColumn) {
        String studentIdentityExpression = hasRosterStudentIdColumn
                ? "coalesce(brs.student_id::text, brs.id::text)"
                : "brs.id::text";
        StringBuilder where = buildStudentSearchWhere(name, schoolId, classId, tourId, enrolled, groupColumn, studentIdentityExpression);
        List<Object> params = studentSearchParams(name, schoolId, classId, tourId, enrolled, groupColumn);
        Long total = jdbcTemplate.queryForObject("""
                SELECT count(*)
                FROM booking_roster_students brs
                %s
                """.formatted(where),
                Long.class,
                params.toArray());
        return total == null ? 0L : total;
    }

    public List<StudentImageSearchResponse.StudentImageHit> searchStudentsFromDatabase(
            String name, UUID schoolId, UUID classId, UUID tourId, Boolean enrolled,
            int page, int size,
            boolean hasRosterStudentIdColumn,
            boolean hasProfileImageUrlColumn,
            boolean hasProfileImageDocumentMetadataIdColumn,
            String groupColumn) {
        String studentIdentityExpression = hasRosterStudentIdColumn
                ? "coalesce(brs.student_id::text, brs.id::text)"
                : "brs.id::text";
        String groupSelect = groupColumn == null
                ? "NULL::uuid AS class_id"
                : "brs.%s AS class_id".formatted(groupColumn);
        String enrollingStatusWhen = hasProfileImageUrlColumn
                ? "                        WHEN brs.profile_image_url IS NOT NULL THEN 'ENROLLING'\n"
                : "";
        String profileImageSelect = hasProfileImageUrlColumn
                ? "brs.profile_image_url"
                : "NULL::text";
        String profileImageDocumentMetadataSelect = hasProfileImageDocumentMetadataIdColumn
                ? "brs.profile_image_document_metadata_id"
                : "NULL::uuid";
        StringBuilder where = buildStudentSearchWhere(name, schoolId, classId, tourId, enrolled, groupColumn, studentIdentityExpression);
        List<Object> params = studentSearchParams(name, schoolId, classId, tourId, enrolled, groupColumn);
        List<Object> searchParams = prepend(params, name.trim().toLowerCase(), "%" + name.trim().toLowerCase() + "%");
        searchParams.add(size);
        searchParams.add(Math.max(0, page) * size);
        return jdbcTemplate.query("""
                SELECT
                    brs.id AS student_id,
                    brs.school_id,
                    %s,
                    brs.operation_plan_id AS tour_id,
                    brs.class_name,
                    COALESCE(brs.full_name_masked, 'Student ' || brs.row_number) AS full_name,
                    CASE
                        WHEN EXISTS (
                            SELECT 1
                            FROM face_embedding fe
                            WHERE fe.roster_student_id = brs.id
                              AND fe.status = 'ACTIVE'
                        ) THEN 'ACTIVE'
%s
                        ELSE 'NOT_ENROLLED'
                    END AS face_status,
                    %s AS profile_image_url,
                    %s AS profile_image_document_metadata_id,
                    CASE
                        WHEN lower(coalesce(brs.full_name_masked, '')) = ? THEN 3.0
                        WHEN lower(coalesce(brs.full_name_masked, '')) LIKE ? THEN 2.0
                        ELSE 1.0
                    END AS score
                FROM booking_roster_students brs
                %s
                ORDER BY score DESC, brs.updated_at DESC NULLS LAST, full_name ASC
                LIMIT ? OFFSET ?
                """.formatted(groupSelect, enrollingStatusWhen, profileImageSelect, profileImageDocumentMetadataSelect, where),
                (rs, rowNum) -> {
                    UUID profileImageDocumentMetadataId = rs.getObject("profile_image_document_metadata_id", UUID.class);
                    String profileImageUrl = rs.getString("profile_image_url");
                    String resolvedUrl = profileImageDocumentMetadataId != null ? profileImageUrl : profileImageUrl;
                    return new StudentImageSearchResponse.StudentImageHit(
                            rs.getObject("student_id", UUID.class),
                            rs.getString("full_name"),
                            rs.getString("class_name"),
                            rs.getString("face_status"),
                            resolvedUrl,
                            rs.getObject("school_id", UUID.class),
                            rs.getObject("class_id", UUID.class),
                            rs.getObject("tour_id", UUID.class),
                            rs.getDouble("score"));
                },
                searchParams.toArray());
    }

    public long countMediaFromDatabase(String studentName, UUID studentId, UUID tourId, UUID schoolId,
                                        Boolean approved, java.math.BigDecimal matchThreshold,
                                        boolean hasRosterStudentIdColumn) {
        String rosterJoin = hasRosterStudentIdColumn
                ? "LEFT JOIN booking_roster_students brs ON brs.id = mfm.student_id OR brs.student_id = mfm.student_id\n"
                : "LEFT JOIN booking_roster_students brs ON brs.id = mfm.student_id\n";
        String from = buildMediaSearchFrom(rosterJoin);
        StringBuilder where = new StringBuilder("WHERE mfm.student_id IS NOT NULL\n  AND COALESCE(mfm.match_status, 'UNKNOWN') <> 'UNKNOWN'\n  AND mfm.confidence >= ?\n");
        List<Object> params = new ArrayList<>();
        params.add(matchThreshold);
        appendMediaSearchFilters(where, params, studentName, studentId, tourId, schoolId, approved, hasRosterStudentIdColumn);

        Long total = jdbcTemplate.queryForObject("""
                SELECT count(DISTINCT tm.id)
                %s
                %s
                """.formatted(from, where),
                Long.class,
                params.toArray());
        return total == null ? 0L : total;
    }

    public List<MediaSearchResponse.MediaHit> searchMediaFromDatabase(
            String studentName, UUID studentId, UUID tourId, UUID schoolId,
            Boolean approved, java.math.BigDecimal matchThreshold,
            int page, int size,
            boolean hasRosterStudentIdColumn,
            java.util.function.Function<UUID, String> mediaUrlResolver) {
        String rosterJoin = hasRosterStudentIdColumn
                ? "LEFT JOIN booking_roster_students brs ON brs.id = mfm.student_id OR brs.student_id = mfm.student_id\n"
                : "LEFT JOIN booking_roster_students brs ON brs.id = mfm.student_id\n";
        String from = buildMediaSearchFrom(rosterJoin);
        StringBuilder where = new StringBuilder("WHERE mfm.student_id IS NOT NULL\n  AND COALESCE(mfm.match_status, 'UNKNOWN') <> 'UNKNOWN'\n  AND mfm.confidence >= ?\n");
        List<Object> params = new ArrayList<>();
        params.add(matchThreshold);
        appendMediaSearchFilters(where, params, studentName, studentId, tourId, schoolId, approved, hasRosterStudentIdColumn);
        List<Object> searchParams = new ArrayList<>(params);
        searchParams.add(size);
        searchParams.add(Math.max(0, page) * size);
        return jdbcTemplate.query("""
                SELECT
                    tm.id AS media_id,
                    tm.document_metadata_id,
                    concat(lower(dm.storage_provider), '://', dm.bucket_name, '/', dm.object_key) AS raw_file_url,
                    tm.status,
                    COALESCE(tm.captured_at, tm.created_at) AS taken_at,
                    max(mfm.confidence) AS score,
                    string_agg(DISTINCT COALESCE(mfm.student_display_name, brs.full_name_masked, mfm.student_id::text), '||') AS tagged_student_names
                %s
                JOIN document_metadata dm ON dm.id = tm.document_metadata_id
                %s
                GROUP BY tm.id, tm.document_metadata_id, dm.storage_provider, dm.bucket_name, dm.object_key, tm.status, tm.captured_at, tm.created_at
                ORDER BY max(mfm.confidence) DESC, COALESCE(tm.captured_at, tm.created_at) DESC
                LIMIT ? OFFSET ?
                """.formatted(from, where),
                (rs, rowNum) -> {
                    UUID documentMetadataId = rs.getObject("document_metadata_id", UUID.class);
                    String rawFileUrl = rs.getString("raw_file_url");
                    String fileUrl = mediaUrlResolver.apply(documentMetadataId);
                    if (fileUrl == null) fileUrl = rawFileUrl;
                    return new MediaSearchResponse.MediaHit(
                            rs.getObject("media_id", UUID.class),
                            fileUrl,
                            fileUrl,
                            splitNames(rs.getString("tagged_student_names")),
                            rs.getString("status"),
                            rs.getTimestamp("taken_at") == null ? null : rs.getTimestamp("taken_at").toInstant(),
                            rs.getBigDecimal("score") == null ? null : rs.getBigDecimal("score").doubleValue());
                },
                searchParams.toArray());
    }

    // =========================================================================
    // Schema introspection
    // =========================================================================

    public boolean hasColumn(String schema, String table, String column) {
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
        } catch (RuntimeException ex) {
            return false;
        }
    }

    public String rosterGroupColumn() {
        if (hasColumn("public", "booking_roster_students", "operation_group_id")) {
            return "operation_group_id";
        }
        if (hasColumn("public", "booking_roster_students", "class_id")) {
            return "class_id";
        }
        return null;
    }

    // =========================================================================
    // Private helpers
    // =========================================================================

    private StringBuilder buildStudentSearchWhere(String name, UUID schoolId, UUID classId, UUID tourId,
                                                   Boolean enrolled, String groupColumn,
                                                   String studentIdentityExpression) {
        StringBuilder where = new StringBuilder("""
                WHERE brs.roster_status = 'ACTIVE'
                  AND (
                      lower(coalesce(brs.full_name_masked, '')) LIKE ?
                      OR lower(coalesce(brs.student_code_hash, '')) LIKE ?
                      OR lower(%s) LIKE ?
                      OR translate(lower(coalesce(brs.full_name_masked, '')), '%s', '%s') LIKE ?
                  )
                """.formatted(studentIdentityExpression, VIETNAMESE_SOURCE, VIETNAMESE_TARGET));
        if (schoolId != null) {
            where.append(" AND brs.school_id = ?\n");
        }
        if (classId != null) {
            if (groupColumn == null) {
                where.append(" AND false\n");
            } else {
                where.append(" AND brs.%s = ?\n".formatted(groupColumn));
            }
        }
        if (tourId != null) {
            where.append(" AND brs.operation_plan_id = ?\n");
        }
        if (Boolean.TRUE.equals(enrolled)) {
            where.append("""
                    AND EXISTS (
                        SELECT 1
                        FROM face_embedding fe
                        WHERE fe.roster_student_id = brs.id
                          AND fe.status = 'ACTIVE'
                    )
                    """);
        }
        return where;
    }

    private List<Object> studentSearchParams(String name, UUID schoolId, UUID classId, UUID tourId,
                                              Boolean enrolled, String groupColumn) {
        List<Object> params = new ArrayList<>();
        String searchPattern = "%" + name.trim().toLowerCase() + "%";
        String normalizedSearchPattern = "%" + normalizeSearchText(name) + "%";
        params.add(searchPattern);
        params.add(searchPattern);
        params.add(searchPattern);
        params.add(normalizedSearchPattern);
        if (schoolId != null) params.add(schoolId);
        if (classId != null && groupColumn != null) params.add(classId);
        if (tourId != null) params.add(tourId);
        return params;
    }

    private String buildMediaSearchFrom(String rosterJoin) {
        return """
                FROM tour_media tm
                JOIN media_face_matches mfm ON mfm.media_id = tm.id
                %s
                LEFT JOIN operation_plans op ON op.id = tm.tour_id
                LEFT JOIN bookings b ON b.id = op.booking_id
                LEFT JOIN user_profiles srp ON srp.id = b.school_representative_profile_id
                """.formatted(rosterJoin);
    }

    private void appendMediaSearchFilters(StringBuilder where, List<Object> params,
                                           String studentName, UUID studentId,
                                           UUID tourId, UUID schoolId, Boolean approved,
                                           boolean hasRosterStudentIdColumn) {
        if (studentId != null) {
            where.append(hasRosterStudentIdColumn
                    ? " AND (mfm.student_id = ? OR brs.id = ? OR brs.student_id = ?)\n"
                    : " AND (mfm.student_id = ? OR brs.id = ?)\n");
            params.add(studentId);
            params.add(studentId);
            if (hasRosterStudentIdColumn) params.add(studentId);
        } else {
            where.append("""
                  AND (
                      lower(coalesce(mfm.student_display_name, '')) LIKE ?
                      OR lower(coalesce(brs.full_name_masked, '')) LIKE ?
                      OR lower(coalesce(brs.student_code_hash, '')) LIKE ?
                      OR lower(mfm.student_id::text) LIKE ?
                      OR translate(lower(coalesce(mfm.student_display_name, '')), '%s', '%s') LIKE ?
                      OR translate(lower(coalesce(brs.full_name_masked, '')), '%s', '%s') LIKE ?
                  )
                """.formatted(VIETNAMESE_SOURCE, VIETNAMESE_TARGET, VIETNAMESE_SOURCE, VIETNAMESE_TARGET));
            String searchPattern = "%" + studentName.trim().toLowerCase() + "%";
            String normalizedSearchPattern = "%" + normalizeSearchText(studentName) + "%";
            params.add(searchPattern);
            params.add(searchPattern);
            params.add(searchPattern);
            params.add(searchPattern);
            params.add(normalizedSearchPattern);
            params.add(normalizedSearchPattern);
        }
        if (tourId != null) { where.append(" AND tm.tour_id = ?\n"); params.add(tourId); }
        if (schoolId != null) { where.append(" AND (brs.school_id = ? OR srp.school_id = ?)\n"); params.add(schoolId); params.add(schoolId); }
        if (approved == null || approved) { where.append(" AND tm.status = 'APPROVED'\n"); }
    }

    private static String displayName(String fullName) {
        if (fullName == null || fullName.isBlank()) return "";
        String[] parts = fullName.trim().split("\\s+");
        return parts[parts.length - 1];
    }

    private String normalizeForSearch(Object value) {
        if (value == null) return "";
        String text = String.valueOf(value).toLowerCase(Locale.ROOT).replace('đ', 'd');
        return Normalizer.normalize(text, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .replaceAll("[^a-z0-9]+", " ")
                .trim();
    }

    private String normalizeSearchText(String value) {
        String normalized = Normalizer.normalize(value.trim().toLowerCase(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        return normalized.replace('đ', 'd').replace('Đ', 'D');
    }

    private static Double numericField(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof BigDecimal decimal) {
            return decimal.doubleValue();
        }
        if (value instanceof Number number) {
            return number.doubleValue();
        }
        try {
            return Double.parseDouble(String.valueOf(value));
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private static List<String> stringList(Object value) {
        if (value == null) return List.of();
        if (value instanceof java.sql.Array array) {
            try {
                Object raw = array.getArray();
                if (raw instanceof String[] strings) return List.of(strings);
                if (raw instanceof Object[] objects) return Arrays.stream(objects).map(String::valueOf).toList();
            } catch (java.sql.SQLException ignored) {
                return List.of();
            }
        }
        if (value instanceof String[] strings) return List.of(strings);
        if (value instanceof Iterable<?> iterable) {
            List<String> result = new ArrayList<>();
            for (Object item : iterable) { if (item != null) result.add(String.valueOf(item)); }
            return result;
        }
        return List.of(String.valueOf(value));
    }

    private static List<String> splitNames(String value) {
        if (value == null || value.isBlank()) return List.of();
        return Arrays.stream(value.split("\\|\\|"))
                .filter(s -> s != null && !s.isBlank())
                .distinct()
                .toList();
    }

    private static List<Object> prepend(List<Object> values, Object... prefix) {
        List<Object> result = new ArrayList<>(prefix.length + values.size());
        result.addAll(Arrays.asList(prefix));
        result.addAll(values);
        return result;
    }
}
