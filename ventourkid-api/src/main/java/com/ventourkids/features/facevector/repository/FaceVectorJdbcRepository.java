package com.ventourkids.features.facevector.repository;

import com.ventourkids.features.facevector.dto.FaceEnrollStatusStudentResponse;
import com.ventourkids.features.facevector.dto.FaceNeedsEnrollStudentResponse;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * JDBC data access for {@code FaceVectorService}. Owns every raw {@code JdbcTemplate} call that
 * used to live in the service so business logic (embedding validation, model routing, S3 upload,
 * consent gating) stays in the service and SQL / row shaping stays here.
 *
 * <p>Because parts of the schema evolved lazily (e.g. some columns are only present on newer
 * deployments) several methods do capability checks via {@link #hasColumn(String, String, String)}
 * / {@link #hasTable(String, String)} to build the correct SQL. Those helpers are exposed for the
 * service too when it needs to pick between two column names on its own.
 */
@Repository
public class FaceVectorJdbcRepository {

    private final JdbcTemplate jdbcTemplate;

    public FaceVectorJdbcRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    // -----------------------------------------------------------------------------------------
    // Row records
    // -----------------------------------------------------------------------------------------

    public record RosterFaceRow(
            UUID rosterStudentId,
            UUID schoolId,
            UUID operationPlanId,
            String profileImageUrl,
            Instant profileImageUploadedAt) {
    }

    /** Raw offline-template row — service parses the vector text into {@code List<Double>}. */
    public record OfflineFaceTemplateRawRow(
            UUID rosterStudentId,
            UUID embeddingId,
            String modelName,
            String modelVersion,
            BigDecimal qualityScore,
            String embeddingText) {
    }

    /** Raw face-search hit — service applies numeric scaling before returning the DTO. */
    public record FaceSearchRawRow(
            UUID studentId,
            UUID rosterStudentId,
            UUID embeddingId,
            UUID imageId,
            UUID faceSampleId,
            BigDecimal confidence,
            BigDecimal distance) {
    }

    /** Parameters for a face-embedding insert. Values may be null when the source doesn't populate them. */
    public record FaceEmbeddingInsertParams(
            UUID rosterStudentId,
            String vectorLiteral,
            BigDecimal qualityScore,
            boolean primary,
            String modelName,
            String modelVersion,
            String embeddingSource,
            UUID imageId,
            UUID faceSampleId,
            UUID modelId,
            Integer embeddingDimension,
            int defaultEmbeddingDimension,
            String sourceType,
            String metadataJson) {
    }

    // -----------------------------------------------------------------------------------------
    // Column/table introspection
    // -----------------------------------------------------------------------------------------

    public boolean hasColumn(String schema, String table, String column) {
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
    }

    public boolean hasTable(String schema, String table) {
        Boolean exists = jdbcTemplate.queryForObject("""
                SELECT EXISTS (
                    SELECT 1
                    FROM information_schema.tables
                    WHERE table_schema = ?
                      AND table_name = ?
                )
                """,
                Boolean.class,
                schema,
                table);
        return Boolean.TRUE.equals(exists);
    }

    // -----------------------------------------------------------------------------------------
    // Roster / student lookups
    // -----------------------------------------------------------------------------------------

    public Optional<RosterFaceRow> findRosterStudent(UUID studentId, UUID schoolId) {
        boolean hasRosterStudentIdColumn = hasColumn("public", "booking_roster_students", "student_id");
        String lookupCondition = hasRosterStudentIdColumn
                ? "(id = ? OR student_id = ?)"
                : "id = ?";
        String profileImageSelect = hasColumn("public", "booking_roster_students", "profile_image_url")
                ? "profile_image_url"
                : "NULL::text AS profile_image_url";
        String profileImageUploadedAtSelect = hasColumn("public", "booking_roster_students", "profile_image_uploaded_at")
                ? "profile_image_uploaded_at"
                : "NULL::timestamp AS profile_image_uploaded_at";
        List<Object> params = new ArrayList<>();
        params.add(studentId);
        if (hasRosterStudentIdColumn) {
            params.add(studentId);
        }
        String schoolFilter = "";
        if (schoolId != null) {
            schoolFilter = "AND school_id = ?";
            params.add(schoolId);
        }
        List<RosterFaceRow> rows = jdbcTemplate.query("""
                SELECT id, school_id, operation_plan_id, %s, %s
                FROM booking_roster_students
                WHERE %s
                  AND roster_status = 'ACTIVE'
                  %s
                ORDER BY updated_at DESC NULLS LAST
                LIMIT 1
                """.formatted(profileImageSelect, profileImageUploadedAtSelect, lookupCondition, schoolFilter),
                (rs, rowNum) -> new RosterFaceRow(
                        rs.getObject("id", UUID.class),
                        rs.getObject("school_id", UUID.class),
                        rs.getObject("operation_plan_id", UUID.class),
                        rs.getString("profile_image_url"),
                        rs.getTimestamp("profile_image_uploaded_at") == null
                                ? null
                                : rs.getTimestamp("profile_image_uploaded_at").toInstant()),
                params.toArray());
        return rows.stream().findFirst();
    }

    public void updateRosterProfileImage(
            UUID rosterStudentId,
            String imageUrl,
            UUID documentMetadataId,
            Instant capturedAt) {
        if (!hasColumn("public", "booking_roster_students", "profile_image_url")) {
            return;
        }
        List<String> assignments = new ArrayList<>();
        List<Object> params = new ArrayList<>();
        assignments.add("profile_image_url = ?");
        params.add(imageUrl);
        if (hasColumn("public", "booking_roster_students", "profile_image_document_metadata_id")) {
            assignments.add("profile_image_document_metadata_id = COALESCE(?, profile_image_document_metadata_id)");
            params.add(documentMetadataId);
        }
        if (hasColumn("public", "booking_roster_students", "profile_image_uploaded_at")) {
            assignments.add("profile_image_uploaded_at = COALESCE(?, now())");
            params.add(capturedAt == null ? null : Timestamp.from(capturedAt));
        }
        assignments.add("updated_at = now()");
        params.add(rosterStudentId);
        jdbcTemplate.update("""
                UPDATE booking_roster_students
                SET %s
                WHERE id = ?
                  AND roster_status = 'ACTIVE'
                """.formatted(String.join(",\n                    ", assignments)),
                params.toArray());
    }

    public Optional<String> findRosterStudentMaskedName(UUID rosterStudentId) {
        try {
            return Optional.ofNullable(jdbcTemplate.queryForObject("""
                    SELECT COALESCE(brs.full_name_masked, 'Student ' || brs.row_number)
                    FROM booking_roster_students brs
                    WHERE brs.id = ?
                    """,
                    String.class,
                    rosterStudentId));
        } catch (EmptyResultDataAccessException exception) {
            return Optional.empty();
        }
    }

    // -----------------------------------------------------------------------------------------
    // Face embedding CRUD
    // -----------------------------------------------------------------------------------------

    /**
     * Retires the current ACTIVE primary embedding for this student in the given source pool so a
     * new primary can be inserted. Scoped by {@code embedding_source} (KTBMS-FACE-IMP-007): mobile
     * and server pools are revoked independently.
     */
    public void revokeActivePrimaryEmbedding(UUID rosterStudentId, String embeddingSource) {
        jdbcTemplate.update("""
                UPDATE face_embedding
                SET is_primary = false,
                    status = 'REVOKED'
                WHERE roster_student_id = ?
                  AND status = 'ACTIVE'
                  AND is_primary = true
                  AND embedding_source = ?
                """,
                rosterStudentId,
                embeddingSource);
    }

    /**
     * Inserts a new face_embedding row. Optional columns (image_id, face_sample_id, model_id,
     * embedding_dimension, source_type, metadata) are only written when present in the deployed
     * schema. Returns the generated embedding id.
     */
    public UUID insertFaceEmbedding(FaceEmbeddingInsertParams params) {
        UUID embeddingId = UUID.randomUUID();
        List<String> columns = new ArrayList<>(List.of(
                "id",
                "roster_student_id",
                "embedding",
                "quality_score",
                "is_primary",
                "status",
                "created_at",
                "model_name",
                "model_version",
                "embedding_source"));
        List<String> values = new ArrayList<>(List.of(
                "?",
                "?",
                "?::extensions.vector",
                "?",
                "?",
                "'ACTIVE'",
                "now()",
                "?",
                "?",
                "?"));
        List<Object> sqlParams = new ArrayList<>();
        sqlParams.add(embeddingId);
        sqlParams.add(params.rosterStudentId());
        sqlParams.add(params.vectorLiteral());
        sqlParams.add(params.qualityScore());
        sqlParams.add(params.primary());
        sqlParams.add(params.modelName());
        sqlParams.add(params.modelVersion());
        sqlParams.add(params.embeddingSource());

        addOptionalEmbeddingColumn(columns, values, sqlParams, "image_id", params.imageId());
        addOptionalEmbeddingColumn(columns, values, sqlParams, "face_sample_id", params.faceSampleId());
        addOptionalEmbeddingColumn(columns, values, sqlParams, "model_id", params.modelId());
        addOptionalEmbeddingColumn(columns, values, sqlParams, "embedding_dimension",
                params.embeddingDimension() == null ? params.defaultEmbeddingDimension() : params.embeddingDimension());
        addOptionalEmbeddingColumn(columns, values, sqlParams, "source_type", params.sourceType());
        if (hasColumn("public", "face_embedding", "metadata")) {
            columns.add("metadata");
            values.add("CAST(? AS jsonb)");
            sqlParams.add(params.metadataJson() == null ? "{}" : params.metadataJson());
        }

        jdbcTemplate.update("""
                INSERT INTO face_embedding
                    (%s)
                VALUES
                    (%s)
                """.formatted(String.join(", ", columns), String.join(", ", values)),
                sqlParams.toArray());
        return embeddingId;
    }

    private void addOptionalEmbeddingColumn(
            List<String> columns,
            List<String> values,
            List<Object> params,
            String column,
            Object value) {
        if (!hasColumn("public", "face_embedding", column)) {
            return;
        }
        columns.add(column);
        values.add("?");
        params.add(value);
    }

    /**
     * KTBMS-FACE-IMP-007: a student can now have up to 2 ACTIVE primary rows (one per
     * embedding_source) — count distinct sources so "enrolled" doesn't read as double.
     */
    public long countActivePrimaryEmbeddingSources(UUID rosterStudentId) {
        Long count = jdbcTemplate.queryForObject(
                "SELECT count(DISTINCT embedding_source) FROM face_embedding WHERE roster_student_id = ? AND status = 'ACTIVE' AND is_primary = true",
                Long.class,
                rosterStudentId);
        return count == null ? 0 : count;
    }

    public long countAcceptedEnrollmentCaptures(UUID rosterStudentId) {
        if (!hasTable("public", "face_enrollment_capture")) {
            return 0;
        }
        Long count = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM face_enrollment_capture WHERE roster_student_id = ? AND accepted = true",
                Long.class,
                rosterStudentId);
        return count == null ? 0 : count;
    }

    /**
     * KTBMS-FACE-IMP-007: offline on-device matching always runs the mobile ONNX model, so the
     * downloaded template set must be the MOBILE_ONNX vectors — matching them against a
     * server-InsightFace vector would silently degrade accuracy (different preprocessing).
     */
    public List<OfflineFaceTemplateRawRow> listOfflineFaceTemplates(
            UUID tourId, String embeddingSource, UUID operationVehicleId) {
        // Scoped to operationVehicleId when the caller has one (the normal case — the guide's
        // screen always knows its own vehicle): downloading every student's face vector for the
        // WHOLE tour onto the device was unnecessary both for speed (on-device search over a much
        // larger set) and for biometric-data minimization (the phone had no business holding
        // vectors for students it will never actually need to match). Falls back to unscoped
        // (whole-tour) when no vehicle is known, same as the online search does.
        boolean scopeToVehicle = operationVehicleId != null
                && hasTable("public", "operation_vehicle_rosters");
        String vehicleJoin = scopeToVehicle
                ? "JOIN operation_vehicle_rosters ovr ON ovr.roster_student_id = brs.id AND ovr.active = true"
                : "";
        String vehicleFilter = scopeToVehicle ? "AND ovr.operation_vehicle_id = ?" : "";
        List<Object> params = new ArrayList<>();
        params.add(tourId);
        params.add(embeddingSource);
        if (scopeToVehicle) {
            params.add(operationVehicleId);
        }
        return jdbcTemplate.query("""
                SELECT
                    brs.id AS roster_student_id,
                    fe.id AS embedding_id,
                    fe.model_name,
                    fe.model_version,
                    fe.quality_score,
                    fe.embedding::text AS embedding
                FROM face_embedding fe
                JOIN booking_roster_students brs ON brs.id = fe.roster_student_id
                %s
                WHERE brs.operation_plan_id = ?
                  AND brs.roster_status = 'ACTIVE'
                  AND fe.status = 'ACTIVE'
                  AND fe.is_primary = true
                  AND fe.embedding_source = ?
                  %s
                ORDER BY brs.row_number NULLS LAST, brs.id
                """.formatted(vehicleJoin, vehicleFilter),
                (rs, rowNum) -> new OfflineFaceTemplateRawRow(
                        rs.getObject("roster_student_id", UUID.class),
                        rs.getObject("embedding_id", UUID.class),
                        rs.getString("model_name"),
                        rs.getString("model_version"),
                        rs.getBigDecimal("quality_score"),
                        rs.getString("embedding")),
                params.toArray());
    }

    /**
     * pgvector cosine-distance search within the tenant's roster, optionally scoped to a tour and
     * roster group. Callers pass the encoded vector literal (e.g. {@code "[0.1,0.2,...]"}) so the
     * repository does not depend on the service's vector formatting helper.
     */
    public List<FaceSearchRawRow> searchSimilarEmbeddings(
            UUID schoolId,
            UUID tourId,
            UUID groupId,
            UUID operationVehicleId,
            String vectorLiteral,
            int topK,
            String embeddingSource) {
        String imageIdSelect = hasColumn("public", "face_embedding", "image_id")
                ? "fe.image_id AS image_id"
                : "NULL::uuid AS image_id";
        String faceSampleIdSelect = hasColumn("public", "face_embedding", "face_sample_id")
                ? "fe.face_sample_id AS face_sample_id"
                : "NULL::uuid AS face_sample_id";
        StringBuilder sql = new StringBuilder("""
                SELECT
                    brs.id AS student_id,
                    brs.id AS roster_student_id,
                    fe.id AS embedding_id,
                    %s,
                    %s,
                    ((fe.embedding OPERATOR(extensions.<=>) ?::extensions.vector))::numeric AS distance,
                    (1 - (fe.embedding OPERATOR(extensions.<=>) ?::extensions.vector))::numeric AS confidence
                FROM face_embedding fe
                JOIN booking_roster_students brs ON brs.id = fe.roster_student_id
                WHERE brs.school_id = ?
                  AND brs.roster_status = 'ACTIVE'
                  AND fe.status = 'ACTIVE'
                  AND fe.is_primary = true
                  AND fe.embedding_source = ?
                """.formatted(imageIdSelect, faceSampleIdSelect));
        List<Object> params = new ArrayList<>();
        params.add(vectorLiteral);
        params.add(vectorLiteral);
        params.add(schoolId);
        params.add(embeddingSource);
        if (tourId != null) {
            sql.append("  AND brs.operation_plan_id = ?\n");
            params.add(tourId);
        }
        if (groupId != null) {
            String groupColumn = rosterGroupColumn();
            if (groupColumn == null) {
                sql.append("  AND false\n");
            } else {
                sql.append("  AND brs.").append(groupColumn).append(" = ?\n");
                params.add(groupId);
            }
        }
        // Attendance capture passes the session's own vehicle here so the vector search itself
        // only ever considers students actually assigned to that vehicle — cheaper (smaller
        // candidate set) and, more importantly, makes an OUT_OF_VEHICLE result structurally
        // impossible instead of relying solely on studentBelongsToAttendanceSessionVehicle() as a
        // post-hoc check. Uses the same brs.operation_plan_id source as that check (not
        // ovr.operation_plan_id) for the same reason — see its comment.
        if (operationVehicleId != null && hasTable("public", "operation_vehicle_rosters")) {
            sql.append("""
                      AND EXISTS (
                          SELECT 1 FROM operation_vehicle_rosters ovr
                          WHERE ovr.roster_student_id = brs.id
                            AND ovr.operation_vehicle_id = ?
                            AND ovr.active = true
                      )
                    """);
            params.add(operationVehicleId);
        }
        sql.append("""
                ORDER BY fe.embedding OPERATOR(extensions.<=>) ?::extensions.vector
                LIMIT ?
                """);
        params.add(vectorLiteral);
        params.add(topK);
        return jdbcTemplate.query(sql.toString(),
                (rs, rowNum) -> new FaceSearchRawRow(
                        rs.getObject("student_id", UUID.class),
                        rs.getObject("roster_student_id", UUID.class),
                        rs.getObject("embedding_id", UUID.class),
                        rs.getObject("image_id", UUID.class),
                        rs.getObject("face_sample_id", UUID.class),
                        rs.getBigDecimal("confidence"),
                        rs.getBigDecimal("distance")),
                params.toArray());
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

    // -----------------------------------------------------------------------------------------
    // Face enrollment capture
    // -----------------------------------------------------------------------------------------

    public UUID insertEnrollmentCapture(
            UUID enrollmentBatchId,
            UUID rosterStudentId,
            UUID documentMetadataId,
            String imageUrl,
            String storageProvider,
            String pose,
            int detectedFaceCount,
            String providerFaceId,
            String boundingBox,
            UUID capturedBy) {
        if (!hasTable("public", "face_enrollment_capture")) {
            return null;
        }
        UUID captureId = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO face_enrollment_capture
                    (id, enrollment_batch_id, roster_student_id, document_metadata_id, image_url,
                     storage_provider, pose, detected_face_count, provider_face_id, bounding_box,
                     accepted, captured_by, captured_at, created_at)
                VALUES
                    (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, true, ?, now(), now())
                """,
                captureId,
                enrollmentBatchId,
                rosterStudentId,
                documentMetadataId,
                imageUrl,
                storageProvider,
                pose,
                detectedFaceCount,
                providerFaceId,
                boundingBox,
                capturedBy);
        return captureId;
    }

    // -----------------------------------------------------------------------------------------
    // Attendance session
    // -----------------------------------------------------------------------------------------

    public Optional<String> findAttendanceSessionStatus(UUID attendanceSessionId) {
        try {
            return Optional.ofNullable(jdbcTemplate.queryForObject(
                    "SELECT status FROM attendance_sessions WHERE id = ?",
                    String.class,
                    attendanceSessionId));
        } catch (EmptyResultDataAccessException exception) {
            return Optional.empty();
        }
    }

    /**
     * The vehicle a capture's attendance session is actually bound to — used to narrow the face
     * vector search to that vehicle's own roster (see searchSimilarEmbeddings/
     * listOfflineFaceTemplates) instead of searching the whole tour and filtering after.
     */
    public Optional<UUID> findOperationVehicleIdForSession(UUID attendanceSessionId) {
        if (attendanceSessionId == null
                || !hasColumn("public", "attendance_sessions", "operation_vehicle_id")) {
            return Optional.empty();
        }
        try {
            return Optional.ofNullable(jdbcTemplate.queryForObject(
                    "SELECT operation_vehicle_id FROM attendance_sessions WHERE id = ?",
                    UUID.class,
                    attendanceSessionId));
        } catch (EmptyResultDataAccessException exception) {
            return Optional.empty();
        }
    }

    public Optional<UUID> findOpenAttendanceSessionForTour(UUID tourId, UUID checkpointId) {
        List<Object> params = new ArrayList<>();
        params.add(tourId);
        String checkpointFilter = "";
        if (checkpointId != null) {
            List<String> checkpointClauses = new ArrayList<>();
            if (hasColumn("public", "attendance_sessions", "checkpoint_id")) {
                checkpointClauses.add("checkpoint_id = ?");
                params.add(checkpointId);
            }
            if (hasColumn("public", "attendance_sessions", "operation_checkpoint_id")) {
                checkpointClauses.add("operation_checkpoint_id = ?");
                params.add(checkpointId);
            }
            if (!checkpointClauses.isEmpty()) {
                checkpointFilter = " AND (" + String.join(" OR ", checkpointClauses) + ")";
            }
        }
        try {
            return Optional.ofNullable(jdbcTemplate.queryForObject("""
                    SELECT id
                    FROM attendance_sessions
                    WHERE tour_id = ?
                      AND status = 'OPEN'
                    %s
                    ORDER BY started_at DESC NULLS LAST, created_at DESC NULLS LAST
                    LIMIT 1
                    """.formatted(checkpointFilter),
                    UUID.class,
                    params.toArray()));
        } catch (EmptyResultDataAccessException exception) {
            return Optional.empty();
        }
    }

    public Optional<UUID> findAttendanceSessionCheckpointId(UUID attendanceSessionId) {
        try {
            return Optional.ofNullable(jdbcTemplate.queryForObject(
                    "SELECT operation_checkpoint_id FROM attendance_sessions WHERE id = ?",
                    UUID.class,
                    attendanceSessionId));
        } catch (EmptyResultDataAccessException exception) {
            return Optional.empty();
        }
    }

    /**
     * Answers whether the roster student is assigned to the vehicle of the given attendance
     * session. Returns {@code true} when either the deployed schema lacks the operation-vehicle
     * link (older deployments) or the session doesn't pin a specific vehicle.
     */
    public boolean studentBelongsToAttendanceSessionVehicle(UUID attendanceSessionId, UUID rosterStudentId) {
        if (!hasColumn("public", "attendance_sessions", "operation_vehicle_id")
                || !hasTable("public", "operation_vehicle_rosters")) {
            return true;
        }
        // Deliberately joins booking_roster_students and checks brs.operation_plan_id here —
        // NOT ovr.operation_plan_id — to match the exact same source of truth every other roster
        // query in the codebase uses for "does this student belong to this tour" (see
        // AttendanceSessionService.loadRosterByVehicle and the attendance-history roster query).
        // ovr.operation_plan_id is set once at assignment time and isn't guaranteed to stay in
        // sync if a roster row is ever reused/reassigned across tours — trusting it here (as this
        // query originally did) let a student who is genuinely on this vehicle for THIS tour still
        // get rejected as OUT_OF_VEHICLE by a stale value on their own assignment row, while every
        // other screen (including offline attendance, which never re-checks this at all) correctly
        // showed them as present on the vehicle.
        Boolean belongs = jdbcTemplate.queryForObject("""
                SELECT COALESCE((
                    SELECT CASE
                        WHEN s.operation_vehicle_id IS NULL THEN true
                        ELSE EXISTS (
                            SELECT 1
                            FROM operation_vehicle_rosters ovr
                            JOIN booking_roster_students brs ON brs.id = ovr.roster_student_id
                            WHERE ovr.operation_vehicle_id = s.operation_vehicle_id
                              AND ovr.roster_student_id = ?
                              AND ovr.active = true
                              AND brs.operation_plan_id = s.tour_id
                              AND brs.roster_status = 'ACTIVE'
                              AND brs.anonymized_at IS NULL
                        )
                    END
                    FROM attendance_sessions s
                    WHERE s.id = ?
                ), true)
                """,
                Boolean.class,
                rosterStudentId,
                attendanceSessionId);
        return Boolean.TRUE.equals(belongs);
    }

    /**
     * Persists the outcome of a face capture onto attendance records. When the deployed schema
     * carries {@code checkpoint_id}, does an upsert keyed on (session, checkpoint, student);
     * otherwise falls back to updating the existing session-scoped row for the student.
     */
    public void writeAttendanceOutcome(
            UUID attendanceSessionId,
            UUID checkpointId,
            UUID rosterStudentId,
            UUID logId,
            String finalStatus,
            String method,
            BigDecimal confidence) {
        String studentColumn = attendanceRecordStudentColumn();
        if (hasColumn("public", "attendance_records", "checkpoint_id")) {
            jdbcTemplate.update("""
                INSERT INTO attendance_records
                    (id, session_id, checkpoint_id, %s, final_status, method, confidence, source_match_log_id, recorded_at, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, CASE WHEN ? = 'PRESENT' THEN now() ELSE NULL END, now(), now())
                ON CONFLICT (session_id, checkpoint_id, %s) DO UPDATE SET
                    final_status = EXCLUDED.final_status,
                    method = EXCLUDED.method,
                    confidence = EXCLUDED.confidence,
                    source_match_log_id = EXCLUDED.source_match_log_id,
                    recorded_at = CASE WHEN EXCLUDED.final_status = 'PRESENT' THEN now() ELSE attendance_records.recorded_at END,
                    updated_at = now()
                """.formatted(studentColumn, studentColumn),
                    UUID.randomUUID(),
                    attendanceSessionId,
                    checkpointId,
                    rosterStudentId,
                    finalStatus,
                    method,
                    confidence,
                    logId,
                    finalStatus);
            return;
        }

        jdbcTemplate.update("""
                UPDATE attendance_records
                SET final_status = ?,
                    method = ?,
                    confidence = ?,
                    source_match_log_id = ?,
                    recorded_at = CASE WHEN ? = 'PRESENT' THEN now() ELSE recorded_at END,
                    updated_at = now()
                WHERE session_id = ?
                  AND %s = ?
                  AND EXISTS (
                      SELECT 1
                      FROM attendance_sessions s
                      WHERE s.id = ?
                        AND s.status = 'OPEN'
                  )
                """.formatted(studentColumn),
                finalStatus,
                method,
                confidence,
                logId,
                finalStatus,
                attendanceSessionId,
                rosterStudentId,
                attendanceSessionId);
    }

    public String attendanceRecordStudentColumn() {
        return hasColumn("public", "attendance_records", "roster_student_id")
                ? "roster_student_id"
                : "student_id";
    }

    // -----------------------------------------------------------------------------------------
    // Tour / school lookups
    // -----------------------------------------------------------------------------------------

    public Optional<UUID> findSchoolIdForTourFromRoster(UUID tourId) {
        try {
            return Optional.ofNullable(jdbcTemplate.queryForObject("""
                    SELECT brs.school_id
                    FROM booking_roster_students brs
                    WHERE brs.operation_plan_id = ?
                      AND brs.roster_status = 'ACTIVE'
                      AND brs.school_id IS NOT NULL
                    LIMIT 1
                    """,
                    UUID.class,
                    tourId));
        } catch (EmptyResultDataAccessException exception) {
            return Optional.empty();
        }
    }

    public Optional<UUID> findSchoolIdForTourFromBooking(UUID tourId) {
        try {
            return Optional.ofNullable(jdbcTemplate.queryForObject("""
                    SELECT b.school_id
                    FROM operation_plans op
                    JOIN bookings b ON b.id = op.booking_id
                    WHERE op.id = ?
                      AND b.school_id IS NOT NULL
                    LIMIT 1
                    """,
                    UUID.class,
                    tourId));
        } catch (EmptyResultDataAccessException exception) {
            return Optional.empty();
        }
    }

    /**
     * Same active-tour window and eligible-actor set as
     * {@code AttendanceSessionService.ensureManagedTourInPrepWindow}: the trip shows on the
     * dashboard, so every prep screen (including offline template download) must open.
     */
    public boolean isManagedActiveTour(UUID tourId, int prepLeadDays, UUID actorId) {
        try {
            Boolean active = jdbcTemplate.queryForObject("""
                    SELECT EXISTS (
                        SELECT 1
                        FROM operation_plans op
                        JOIN bookings b ON b.id = op.booking_id
                        WHERE op.id = ?
                          AND (
                              b.status = 'ONGOING'
                              OR (b.status = 'CONFIRMED'
                                  AND b.desired_tour_date >= current_date
                                  AND b.desired_tour_date <= current_date + ?)
                          )
                          AND op.status NOT IN ('COMPLETED', 'CANCELLED')
                          AND (
                              EXISTS (
                                  SELECT 1
                                  FROM user_profiles guide
                                  JOIN operation_vehicles ov
                                    ON ov.tour_guide_profile_id = guide.id
                                   AND ov.operation_plan_id = op.id
                                  WHERE guide.account_id = ?
                                    AND guide.role_type = 'TOUR_GUIDE'
                                    AND COALESCE(guide.status, 'ACTIVE') = 'ACTIVE'
                              )
                              OR EXISTS (
                                  SELECT 1
                                  FROM booking_roster_accompanying bra
                                  JOIN user_profiles guide
                                    ON guide.id = bra.user_profile_id
                                  WHERE bra.operation_plan_id = op.id
                                    AND bra.participant_role = 'TOUR_GUIDE'
                                    AND bra.roster_status = 'ACTIVE'
                                    AND bra.operation_vehicle_id IS NOT NULL
                                    AND guide.account_id = ?
                                    AND guide.role_type = 'TOUR_GUIDE'
                                    AND COALESCE(guide.status, 'ACTIVE') = 'ACTIVE'
                              )
                              OR EXISTS (
                                  SELECT 1
                                  FROM jsonb_array_elements(COALESCE(op.staff, '[]'::jsonb)) staff_entry
                                  WHERE (NULLIF(staff_entry->>'accountId', ''))::uuid = ?
                                    AND COALESCE((staff_entry->>'active')::boolean, true)
                              )
                              OR EXISTS (
                                  SELECT 1
                                  FROM booking_roster_accompanying accompanying
                                  WHERE accompanying.operation_plan_id = op.id
                                    AND accompanying.account_id = ?
                                    AND accompanying.participant_role IN ('TEACHER', 'HOMEROOM_TEACHER')
                                    AND accompanying.roster_status = 'ACTIVE'
                              )
                          )
                    )
                    """,
                    Boolean.class,
                    tourId,
                    prepLeadDays,
                    actorId,
                    actorId,
                    actorId,
                    actorId);
            return Boolean.TRUE.equals(active);
        } catch (EmptyResultDataAccessException exception) {
            return false;
        }
    }

    // -----------------------------------------------------------------------------------------
    // Teacher scope checks
    // -----------------------------------------------------------------------------------------

    public Integer countActiveTeacherAssignments(UUID operationPlanId, UUID actorId) {
        return jdbcTemplate.queryForObject("""
                SELECT count(*)
                FROM booking_roster_accompanying
                WHERE operation_plan_id = ?
                  AND account_id = ?
                  AND participant_role IN ('TEACHER', 'HOMEROOM_TEACHER')
                  AND roster_status = 'ACTIVE'
                """, Integer.class, operationPlanId, actorId);
    }

    // TEMP BYPASS 2026-08-21 (3rd copy of the same grant-expiry rule, this one gates the actual
    // save, not just the picker list — see ensureTeacherFaceAssistAccess and
    // findTeacherAssignedVehicleIds too). Un-comment the 3 AND lines in the SQL to re-enable.
    public Integer countTeacherFieldGrants(UUID operationPlanId, UUID actorId) {
        return jdbcTemplate.queryForObject("""
                SELECT count(*)
                FROM booking_roster_accompanying accompanying
                -- alias "field_grant": GRANT là từ khoá bảo lưu của Postgres,
                -- dùng làm alias không trích dẫn sẽ lỗi cú pháp.
                JOIN trip_field_grants field_grant ON field_grant.accompanying_id = accompanying.id
                WHERE accompanying.operation_plan_id = ?
                  AND accompanying.account_id = ?
                  AND accompanying.participant_role IN ('TEACHER', 'HOMEROOM_TEACHER')
                  AND accompanying.roster_status = 'ACTIVE'
                  -- AND field_grant.status = 'ACTIVE'
                  -- AND field_grant.expires_at > now()
                  -- AND field_grant.capabilities::text LIKE '%FACE_ENROLLMENT_CAPTURE%'
                """, Integer.class, operationPlanId, actorId);
    }

    // TEMP BYPASS 2026-08-21 (same rule, 4th copy). Un-comment the 3 AND lines to re-enable.
    public Integer countTeacherOnVehicleForStudent(UUID rosterStudentId, UUID operationPlanId, UUID actorId) {
        return jdbcTemplate.queryForObject("""
                SELECT count(*)
                FROM booking_roster_accompanying accompanying
                JOIN trip_field_grants tfg ON tfg.accompanying_id = accompanying.id
                JOIN operation_vehicle_rosters ovr
                  ON ovr.operation_plan_id = accompanying.operation_plan_id
                 AND ovr.roster_student_id = ?
                 AND ovr.active = true
                 AND ovr.operation_vehicle_id = accompanying.operation_vehicle_id
                WHERE accompanying.operation_plan_id = ?
                  AND accompanying.account_id = ?
                  AND accompanying.participant_role IN ('TEACHER', 'HOMEROOM_TEACHER')
                  AND accompanying.roster_status = 'ACTIVE'
                  AND accompanying.operation_vehicle_id IS NOT NULL
                  -- AND tfg.status = 'ACTIVE'
                  -- AND tfg.expires_at > now()
                  -- AND tfg.capabilities::text LIKE '%FACE_ENROLLMENT_CAPTURE%'
                """, Integer.class, rosterStudentId, operationPlanId, actorId);
    }

    public boolean hasActiveTeacherFieldGrant(UUID actorId, UUID tourId) {
        try {
            Boolean ok = jdbcTemplate.queryForObject("""
                    SELECT EXISTS (
                        SELECT 1
                        FROM operation_plans op
                        JOIN booking_roster_accompanying accompanying
                          ON accompanying.operation_plan_id = op.id
                        JOIN trip_field_grants tfg ON tfg.accompanying_id = accompanying.id
                        WHERE op.id = ?
                          AND op.status NOT IN ('COMPLETED', 'CANCELLED')
                          AND accompanying.account_id = ?
                          AND accompanying.participant_role IN ('TEACHER', 'HOMEROOM_TEACHER')
                          AND accompanying.roster_status = 'ACTIVE'
                          AND tfg.status = 'ACTIVE'
                          AND tfg.expires_at > now()
                          AND tfg.capabilities::text LIKE '%FACE_ENROLLMENT_CAPTURE%'
                    )
                    """,
                    Boolean.class,
                    tourId,
                    actorId);
            return Boolean.TRUE.equals(ok);
        } catch (EmptyResultDataAccessException exception) {
            return false;
        }
    }

    // TEMP BYPASS 2026-08-21 (same grant-expiry/capability rule, 2nd copy of ensureTeacherFaceAssistAccess).
    // Un-comment the 3 AND lines to re-enable.
    public List<UUID> findTeacherAssignedVehicleIds(UUID actorId, UUID tourId) {
        return jdbcTemplate.query("""
                SELECT DISTINCT accompanying.operation_vehicle_id
                FROM booking_roster_accompanying accompanying
                JOIN trip_field_grants tfg ON tfg.accompanying_id = accompanying.id
                WHERE accompanying.operation_plan_id = ?
                  AND accompanying.account_id = ?
                  AND accompanying.participant_role IN ('TEACHER', 'HOMEROOM_TEACHER')
                  AND accompanying.roster_status = 'ACTIVE'
                  AND accompanying.operation_vehicle_id IS NOT NULL
                  -- TEMP BYPASS 2026-08-21, un-comment to re-enable:
                  -- AND tfg.status = 'ACTIVE'
                  -- AND tfg.expires_at > now()
                  -- AND tfg.capabilities::text LIKE '%FACE_ENROLLMENT_CAPTURE%'
                """,
                (rs, rowNum) -> rs.getObject("operation_vehicle_id", UUID.class),
                tourId,
                actorId);
    }

    // -----------------------------------------------------------------------------------------
    // Parent link check
    // -----------------------------------------------------------------------------------------

    public Integer countActiveParentTripLinks(UUID rosterStudentId, UUID operationPlanId, UUID actorId) {
        return jdbcTemplate.queryForObject("""
                SELECT count(*)
                FROM parent_links ptl
                WHERE ptl.roster_student_id = ?
                  AND ptl.operation_plan_id = ?
                  AND ptl.status = 'ACTIVE'
                  AND (ptl.expires_at IS NULL OR ptl.expires_at > now())
                  AND (
                      ptl.parent_user_id = ?
                      OR ptl.parent_profile_id IN (
                          SELECT up.id
                          FROM user_profiles up
                          WHERE up.account_id = ?
                            AND up.role_type = 'PARENT'
                      )
                  )
                """,
                Integer.class,
                rosterStudentId,
                operationPlanId,
                actorId,
                actorId);
    }

    // -----------------------------------------------------------------------------------------
    // Face enroll listings
    // -----------------------------------------------------------------------------------------

    public List<FaceNeedsEnrollStudentResponse> findStudentsNeedingFaceEnroll(UUID tourId, List<UUID> vehicleIds) {
        if (vehicleIds == null || vehicleIds.isEmpty()) {
            return List.of();
        }
        String placeholders = vehicleIds.stream().map(id -> "?").collect(java.util.stream.Collectors.joining(", "));
        List<Object> args = new ArrayList<>();
        args.add(tourId);
        args.addAll(vehicleIds);
        return jdbcTemplate.query("""
                SELECT
                    brs.id AS roster_student_id,
                    -- Masked fallback only; FaceVectorService overlays decrypted names via
                    -- RosterStudentNameResolver before returning to teacher face-enroll UIs.
                    COALESCE(brs.full_name_masked, 'Student ' || brs.row_number) AS full_name,
                    brs.class_name,
                    ovr.operation_vehicle_id,
                    COALESCE(ov.vehicle_type, ov.plate_number, 'Xe') AS vehicle_label
                FROM booking_roster_students brs
                JOIN operation_vehicle_rosters ovr
                  ON ovr.roster_student_id = brs.id
                 AND ovr.active = true
                LEFT JOIN operation_vehicles ov ON ov.id = ovr.operation_vehicle_id
                JOIN authorization_records ar
                  ON ar.operation_plan_id = brs.operation_plan_id
                 AND ar.roster_student_id = brs.id
                 AND ar.scope = 'FACE_ATTENDANCE'
                 AND ar.authorized = true
                 AND ar.superseded_at IS NULL
                WHERE brs.operation_plan_id = ?
                  AND brs.roster_status = 'ACTIVE'
                  AND ovr.operation_vehicle_id IN (%s)
                  AND NOT EXISTS (
                      SELECT 1
                      FROM face_embedding fe
                      WHERE fe.roster_student_id = brs.id
                        AND fe.status = 'ACTIVE'
                        AND fe.is_primary = true
                  )
                ORDER BY brs.class_name, full_name
                """.formatted(placeholders),
                (rs, rowNum) -> new FaceNeedsEnrollStudentResponse(
                        rs.getObject("roster_student_id", UUID.class),
                        rs.getString("full_name"),
                        rs.getString("class_name"),
                        rs.getObject("operation_vehicle_id", UUID.class),
                        rs.getString("vehicle_label")),
                args.toArray());
    }

    public List<FaceEnrollStatusStudentResponse> findStudentsForFaceEnroll(UUID tourId, List<UUID> vehicleIds) {
        if (vehicleIds == null || vehicleIds.isEmpty()) {
            return List.of();
        }
        String placeholders = vehicleIds.stream().map(id -> "?").collect(java.util.stream.Collectors.joining(", "));
        List<Object> args = new ArrayList<>();
        args.add(tourId);
        args.addAll(vehicleIds);
        return jdbcTemplate.query("""
                SELECT
                    brs.id AS roster_student_id,
                    -- Masked fallback only; FaceVectorService overlays decrypted names via
                    -- RosterStudentNameResolver before returning to teacher face-enroll UIs.
                    COALESCE(brs.full_name_masked, 'Student ' || brs.row_number) AS full_name,
                    brs.class_name,
                    ovr.operation_vehicle_id,
                    COALESCE(ov.vehicle_type, ov.plate_number, 'Xe') AS vehicle_label,
                    EXISTS (
                        SELECT 1
                        FROM face_embedding fe
                        WHERE fe.roster_student_id = brs.id
                          AND fe.status = 'ACTIVE'
                          AND fe.is_primary = true
                    ) AS already_enrolled
                FROM booking_roster_students brs
                JOIN operation_vehicle_rosters ovr
                  ON ovr.roster_student_id = brs.id
                 AND ovr.active = true
                LEFT JOIN operation_vehicles ov ON ov.id = ovr.operation_vehicle_id
                JOIN authorization_records ar
                  ON ar.operation_plan_id = brs.operation_plan_id
                 AND ar.roster_student_id = brs.id
                 AND ar.scope = 'FACE_ATTENDANCE'
                 AND ar.authorized = true
                 AND ar.superseded_at IS NULL
                WHERE brs.operation_plan_id = ?
                  AND brs.roster_status = 'ACTIVE'
                  AND ovr.operation_vehicle_id IN (%s)
                ORDER BY already_enrolled, brs.class_name, full_name
                """.formatted(placeholders),
                (rs, rowNum) -> new FaceEnrollStatusStudentResponse(
                        rs.getObject("roster_student_id", UUID.class),
                        rs.getString("full_name"),
                        rs.getString("class_name"),
                        rs.getObject("operation_vehicle_id", UUID.class),
                        rs.getString("vehicle_label"),
                        rs.getBoolean("already_enrolled")),
                args.toArray());
    }
}
