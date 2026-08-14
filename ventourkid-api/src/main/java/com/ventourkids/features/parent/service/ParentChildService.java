package com.ventourkids.features.parent.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.features.authorization.dto.AuthorizationRecordResponse;
import com.ventourkids.features.authorization.service.AuthorizationRecordService;
import com.ventourkids.features.facevector.dto.FaceEnrollmentRequest;
import com.ventourkids.features.facevector.dto.FaceEnrollmentResponse;
import com.ventourkids.features.facevector.dto.FaceImageUploadResponse;
import com.ventourkids.features.facevector.dto.FaceSearchRequest;
import com.ventourkids.features.facevector.dto.FaceSearchResult;
import com.ventourkids.features.facevector.service.FaceVectorService;
import com.ventourkids.features.parent.dto.ChildProfileResponse;
import com.ventourkids.features.parent.dto.CreateParentTripLinkRequest;
import com.ventourkids.features.parent.dto.LinkChildByFaceRequest;
import com.ventourkids.features.parent.dto.LinkChildByFaceResponse;
import com.ventourkids.features.parent.dto.LinkChildDetailsRequest;
import com.ventourkids.features.parent.dto.LinkChildRequest;
import com.ventourkids.features.parent.dto.LinkChildResponse;
import com.ventourkids.features.parent.dto.ParentFaceSampleRequest;
import com.ventourkids.features.parent.dto.ParentFaceSampleResponse;
import com.ventourkids.features.parent.dto.ParentFaceAuthorizationRequest;
import com.ventourkids.features.parent.dto.ParentTripConsentRequest;
import com.ventourkids.features.parent.dto.ParentTripLinkOtpResponse;
import com.ventourkids.features.parent.dto.ParentLinkPrerequisiteResponse;
import com.ventourkids.features.parent.dto.ParentStudentSearchResponse;
import com.ventourkids.features.search.dto.StudentImageSearchResponse;
import com.ventourkids.features.search.service.StudentImageSearchService;
import com.ventourkids.features.media.service.MediaStorageService;
import com.ventourkids.features.retention.service.MediaRetentionStatusService;
import com.ventourkids.features.parent.dto.UpsertParentMedicalNoteRequest;
import com.ventourkids.features.roster.service.AesStringConverter;
import com.ventourkids.features.roster.service.StudentIdentityService;
import com.ventourkids.features.tracking.service.CheckpointProgressService;
import com.ventourkids.integration.kafka.KafkaEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.text.Normalizer;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class ParentChildService {
    private static final Pattern DIACRITICS = Pattern.compile("\\p{M}+");
    private static final int MAX_ACTIVE_PARENTS_PER_STUDENT = 4;
    private static final BigDecimal DEFAULT_FACE_LINK_THRESHOLD = new BigDecimal("0.80");
    private static final BigDecimal AMBIGUOUS_FACE_GAP = new BigDecimal("0.03");

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;
    private final KafkaEventPublisher kafkaEventPublisher;
    private final FaceVectorService faceVectorService;
    private final AuthorizationRecordService authorizationRecordService;
    private final StudentImageSearchService studentImageSearchService;
    private final MediaStorageService mediaStorageService;
    private final StudentIdentityService studentIdentityService;
    private final ParentTripLinkService parentTripLinkService;
    private final CheckpointProgressService checkpointProgressService;
    private final MediaRetentionStatusService mediaRetentionStatusService;
    private final BookingRosterStudentRepository bookingRosterStudentRepository;
    private final AesStringConverter aesStringConverter = new AesStringConverter();

    public ParentChildService(
            JdbcTemplate jdbcTemplate,
            ObjectMapper objectMapper,
            KafkaEventPublisher kafkaEventPublisher,
            FaceVectorService faceVectorService,
            AuthorizationRecordService authorizationRecordService,
            StudentImageSearchService studentImageSearchService,
            MediaStorageService mediaStorageService,
            StudentIdentityService studentIdentityService,
            ParentTripLinkService parentTripLinkService,
            CheckpointProgressService checkpointProgressService,
            MediaRetentionStatusService mediaRetentionStatusService,
            BookingRosterStudentRepository bookingRosterStudentRepository) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
        this.kafkaEventPublisher = kafkaEventPublisher;
        this.faceVectorService = faceVectorService;
        this.authorizationRecordService = authorizationRecordService;
        this.studentImageSearchService = studentImageSearchService;
        this.mediaStorageService = mediaStorageService;
        this.studentIdentityService = studentIdentityService;
        this.parentTripLinkService = parentTripLinkService;
        this.checkpointProgressService = checkpointProgressService;
        this.mediaRetentionStatusService = mediaRetentionStatusService;
        this.bookingRosterStudentRepository = bookingRosterStudentRepository;
    }

    @Transactional
    public LinkChildResponse linkChild(UUID parentId, LinkChildRequest request) {
        SchoolRow school = findSchool(request.schoolCode());
        StudentRow student = findVerifiedStudent(
                school.id(),
                request.studentCode(),
                request.fullName(),
                request.dateOfBirth());

        return createActiveLink(parentId, student, school, null, "CHILD_LINKED", Map.of(
                "verificationMethod", "IDENTIFIERS",
                "studentCode", request.studentCode().trim()));
    }

    @Transactional(readOnly = true)
    public ParentLinkPrerequisiteResponse getLinkPrerequisites(UUID parentId) {
        List<ParentLinkPrerequisiteResponse> rows = jdbcTemplate.query("""
                SELECT pp.id IS NOT NULL AS has_parent_profile,
                       a.phone_number IS NOT NULL AND a.phone_number <> '' AS has_phone_number
                FROM accounts a
                LEFT JOIN user_profiles pp ON pp.account_id = a.id AND pp.role_type = 'PARENT'
                WHERE a.id = ?
                LIMIT 1
                """,
                (rs, rowNum) -> {
                    boolean hasParentProfile = rs.getBoolean("has_parent_profile");
                    boolean hasPhoneNumber = rs.getBoolean("has_phone_number");
                    String message = null;
                    if (!hasParentProfile) {
                        message = "Tài khoản chưa có hồ sơ phụ huynh. Vui lòng cập nhật hồ sơ trước khi liên kết học sinh.";
                    } else if (!hasPhoneNumber) {
                        message = "Tài khoản chưa có số điện thoại. Vui lòng cập nhật số điện thoại trong hồ sơ trước khi liên kết học sinh.";
                    }
                    return new ParentLinkPrerequisiteResponse(hasParentProfile, hasPhoneNumber, message);
                },
                parentId);
        if (rows.isEmpty()) {
            return new ParentLinkPrerequisiteResponse(false, false,
                    "Tài khoản chưa có hồ sơ. Vui lòng cập nhật hồ sơ trước khi liên kết học sinh.");
        }
        return rows.get(0);
    }

    @Transactional(readOnly = true)
    public List<ParentStudentSearchResponse> searchChildren(
            UUID parentId,
            String query,
            String studentId,
            String name,
            int size) {
        ParentContext parent = parentContext(parentId, true);
        String rawQuery = StringUtils.hasText(query) ? query.trim() : "";
        String identifier = StringUtils.hasText(studentId) ? studentId.trim() : "";
        String nameTerm = StringUtils.hasText(name) ? name.trim() : "";

        int limit = Math.max(1, Math.min(size, 25));

        List<Object> whereArgs = new ArrayList<>();
        StringBuilder where = new StringBuilder("WHERE brs.parent_phone_hash = ?");
        whereArgs.add(parent.phoneHash());
        if (StringUtils.hasText(rawQuery) && !StringUtils.hasText(identifier) && !StringUtils.hasText(nameTerm)) {
            UUID uuid = tryParseUuid(rawQuery);
            if (uuid != null) {
                where.append(" AND (brs.id = ? OR brs.id = ?)");
                whereArgs.add(uuid);
                whereArgs.add(uuid);
            }
        }
        if (StringUtils.hasText(identifier)) {
            UUID uuid = tryParseUuid(identifier);
            if (uuid != null) {
                where.append(" AND (brs.id = ? OR brs.id = ?)");
                whereArgs.add(uuid);
                whereArgs.add(uuid);
            } else {
                where.append(" AND 1 = 0");
            }
        }
        if (StringUtils.hasText(nameTerm)) {
            UUID uuid = tryParseUuid(nameTerm);
            if (uuid != null) {
                where.append(" AND (brs.id = ? OR brs.id = ?)");
                whereArgs.add(uuid);
                whereArgs.add(uuid);
            }
        }
        List<Object> args = new ArrayList<>();
        args.add(parent.profileId());
        args.addAll(whereArgs);
        args.add(limit);

        return jdbcTemplate.query("""
                SELECT brs.id AS roster_student_id,
                       brs.id AS student_id,
                       op.id AS operation_plan_id,
                       b.id AS booking_id,
                       brs.student_code_hash AS student_code,
                       COALESCE(brs.full_name_masked, 'Student ' || brs.row_number) AS full_name,
                       NULL::date AS date_of_birth,
                       brs.school_id,
                       sch.name AS school_name,
                       brs.class_name,
                       COALESCE(tp.name, 'Hoạt động trải nghiệm') AS tour_name,
                       b.desired_tour_date AS planned_date,
                       EXISTS (
                           SELECT 1
                           FROM parent_links ptl
                           WHERE ptl.parent_profile_id = ?
                             AND ptl.roster_student_id = brs.id
                             AND ptl.operation_plan_id = op.id
                             AND ptl.link_type = 'TRIP'
                             AND ptl.status = 'ACTIVE'
                             AND (ptl.expires_at IS NULL OR ptl.expires_at > now())
                       ) AS already_linked
                FROM booking_roster_students brs
                JOIN schools sch ON sch.id = brs.school_id
                JOIN operation_plans op ON op.id = brs.operation_plan_id
                JOIN bookings b ON b.id = op.booking_id
                LEFT JOIN tour_packages tp ON tp.id = b.tour_package_id
                %s
                  AND brs.roster_status = 'ACTIVE'
                  AND b.status IN ('CONFIRMED', 'ONGOING', 'COMPLETED')
                  AND op.status NOT IN ('COMPLETED', 'CANCELLED')
                ORDER BY full_name ASC, brs.updated_at DESC NULLS LAST
                LIMIT ?
                """.formatted(where),
                (rs, rowNum) -> new ParentStudentSearchResponse(
                        rs.getObject("roster_student_id", UUID.class),
                        rs.getObject("student_id", UUID.class),
                        rs.getObject("operation_plan_id", UUID.class),
                        rs.getObject("booking_id", UUID.class),
                        rs.getString("student_code"),
                        rs.getString("full_name"),
                        rs.getDate("date_of_birth") == null ? null : rs.getDate("date_of_birth").toLocalDate(),
                        rs.getObject("school_id", UUID.class),
                        rs.getString("school_name"),
                        rs.getString("class_name"),
                        rs.getString("tour_name"),
                        rs.getDate("planned_date") == null ? null : rs.getDate("planned_date").toLocalDate(),
                        rs.getBoolean("already_linked")),
                args.toArray());
    }

    @Transactional
    public LinkChildResponse linkChildByStudentId(UUID parentId, UUID studentId, LinkChildDetailsRequest request) {
        ParentTripCandidate candidate = findLinkableTripCandidate(parentId, null, studentId);
        CreateParentTripLinkRequest tripRequest = new CreateParentTripLinkRequest(
                candidate.operationPlanId(),
                candidate.rosterStudentId(),
                request == null ? null : request.guardianName(),
                request == null ? null : request.relationship(),
                request == null ? null : request.phone(),
                request == null ? null : request.note());
        return createParentTripLink(parentId, tripRequest);
    }

    @Transactional
    public LinkChildResponse createParentTripLink(UUID parentId, CreateParentTripLinkRequest request) {
        ParentContext parent = parentContext(parentId, true);
        ParentTripCandidate candidate = findLinkableTripCandidate(parentId, request.operationPlanId(), request.rosterStudentId());
        Optional<ExistingLinkRow> existingLink = findParentTripLink(
                parent.profileId(),
                request.operationPlanId(),
                request.rosterStudentId());
        UUID linkId = existingLink.map(ExistingLinkRow::id).orElseGet(UUID::randomUUID);
        if (existingLink.isPresent()) {
            jdbcTemplate.update("""
                    UPDATE parent_links
                    SET status = 'ACTIVE',
                        guardian_name = ?,
                        relationship = ?,
                        contact_phone = ?,
                        note = ?,
                        revoked_at = NULL,
                        updated_at = now()
                    WHERE id = ?
                    """,
                    safeTrim(request.guardianName()),
                    safeTrim(request.relationship()),
                    safeTrim(request.phone()),
                    safeTrim(request.note()),
                    linkId);
        } else {
            jdbcTemplate.update("""
                    INSERT INTO parent_links
                        (id, parent_profile_id, operation_plan_id, roster_student_id, status, link_type,
                         guardian_name, relationship, contact_phone, note, linked_at, created_at, updated_at)
                    VALUES (?, ?, ?, ?, 'ACTIVE', 'TRIP', ?, ?, ?, ?, now(), now(), now())
                    """,
                    linkId,
                    parent.profileId(),
                    request.operationPlanId(),
                    request.rosterStudentId(),
                    safeTrim(request.guardianName()),
                    safeTrim(request.relationship()),
                    safeTrim(request.phone()),
                    safeTrim(request.note()));
        }

        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("verificationMethod", "PARENT_PHONE_HASH");
        metadata.put("operationPlanId", request.operationPlanId());
        metadata.put("rosterStudentId", request.rosterStudentId());
        metadata.put("guardianName", safeTrim(request.guardianName()));
        metadata.put("relationship", safeTrim(request.relationship()));
        metadata.put("phone", safeTrim(request.phone()));
        metadata.put("note", safeTrim(request.note()));
        publishLinkEvent(linkId, parentId, candidate.studentId(), candidate.schoolId(), "PARENT_TRIP_LINKED", metadata);

        return new LinkChildResponse(
                linkId,
                candidate.studentId(),
                candidate.fullName(),
                candidate.schoolName(),
                candidate.className(),
                "ACTIVE");
    }

    private List<ParentStudentSearchResponse> searchChildrenByNameWithElasticsearch(
            UUID parentId,
            String name,
            int limit) {
        StudentImageSearchResponse response = studentImageSearchService.searchStudents(
                name,
                null,
                null,
                null,
                null,
                0,
                limit);
        LinkedHashSet<UUID> studentIds = new LinkedHashSet<>();
        for (StudentImageSearchResponse.StudentImageHit hit : response.hits()) {
            if (hit.studentId() != null) {
                studentIds.add(hit.studentId());
            }
        }
        List<ParentStudentSearchResponse> results = new ArrayList<>();
        for (UUID studentId : studentIds) {
            studentSearchRow(parentId, studentId).ifPresent(results::add);
        }
        return results;
    }

    @Transactional
    public LinkChildByFaceResponse linkChildByFace(UUID parentId, LinkChildByFaceRequest request) {
        SchoolRow school = findSchool(request.schoolCode());
        BigDecimal threshold = request.matchThreshold() == null ? DEFAULT_FACE_LINK_THRESHOLD : request.matchThreshold();
        List<FaceSearchResult> candidates = faceVectorService.search(new FaceSearchRequest(
                school.id(),
                request.embedding(),
                request.topK()));
        if (candidates.isEmpty()) {
            throw new AppException("PAR-FACE-001", "No enrolled child face matched this scan", HttpStatus.NOT_FOUND);
        }

        FaceSearchResult best = candidates.get(0);
        if (best.confidence() == null || best.confidence().compareTo(threshold) < 0) {
            throw new AppException("PAR-FACE-002", "Face match confidence is too low to link child", HttpStatus.UNPROCESSABLE_ENTITY);
        }
        if (candidates.size() > 1 && best.confidence().subtract(candidates.get(1).confidence()).abs().compareTo(AMBIGUOUS_FACE_GAP) < 0) {
            throw new AppException("PAR-FACE-003", "Face scan is ambiguous; please use student identifiers", HttpStatus.CONFLICT);
        }

        StudentRow student = findStudentById(school.id(), best.studentId());
        LinkChildResponse link = createActiveLink(parentId, student, school, null, "CHILD_LINKED_BY_FACE", Map.of(
                "verificationMethod", "FACE_SCAN",
                "confidence", best.confidence(),
                "matchedRosterStudentId", best.rosterStudentId(),
                "inputImageUrl", request.inputImageUrl() == null ? "" : request.inputImageUrl()));
        return new LinkChildByFaceResponse(
                link.linkId(),
                link.studentId(),
                link.studentName(),
                link.schoolName(),
                link.grade(),
                link.linkStatus(),
                best.confidence(),
                best.rosterStudentId(),
                "FACE_SCAN",
                candidates);
    }

    private LinkChildResponse createActiveLink(
            UUID parentId,
            StudentRow student,
            SchoolRow school,
            LinkChildDetailsRequest details,
            String eventType,
            Map<String, Object> metadata) {
        Optional<ExistingLinkRow> existingLink = findParentChildLink(parentId, student.id());
        if (existingLink.isPresent() && "ACTIVE".equals(existingLink.get().status())) {
            if (details != null) {
                jdbcTemplate.update("""
                        UPDATE parent_links
                        SET guardian_name = ?,
                            relationship = ?,
                            contact_phone = ?,
                            note = ?,
                            updated_at = now()
                        WHERE id = ?
                        """,
                        safeTrim(details.guardianName()),
                        safeTrim(details.relationship()),
                        safeTrim(details.phone()),
                        safeTrim(details.note()),
                        existingLink.get().id());
            }
            publishLinkEvent(existingLink.get().id(), parentId, student.id(), school.id(), eventType, metadata);
            return new LinkChildResponse(existingLink.get().id(), student.id(), student.fullName(), school.name(), student.grade(), "ACTIVE");
        }

        Integer activeParentCount = jdbcTemplate.queryForObject("""
                SELECT count(*)
                FROM parent_links
                WHERE student_id = ? AND link_status = 'ACTIVE' AND link_type = 'CHILD'
                """,
                Integer.class,
                student.id());
        if (activeParentCount != null && activeParentCount >= MAX_ACTIVE_PARENTS_PER_STUDENT) {
            throw new AppException("PAR-004", "Student already has the maximum number of linked parents", HttpStatus.UNPROCESSABLE_ENTITY);
        }

        UUID linkId = existingLink.map(ExistingLinkRow::id).orElseGet(UUID::randomUUID);
        if (existingLink.isPresent()) {
            jdbcTemplate.update("""
                    UPDATE parent_links
                    SET school_id = ?,
                        link_status = 'ACTIVE',
                        linked_at = now(),
                        revoked_at = NULL,
                        revoked_reason = NULL,
                        guardian_name = ?,
                        relationship = ?,
                        contact_phone = ?,
                        note = ?,
                        updated_at = now()
                    WHERE id = ?
                    """,
                    school.id(),
                    details == null ? null : safeTrim(details.guardianName()),
                    details == null ? null : safeTrim(details.relationship()),
                    details == null ? null : safeTrim(details.phone()),
                    details == null ? null : safeTrim(details.note()),
                    linkId);
        } else {
            try {
                jdbcTemplate.update("""
                        INSERT INTO parent_links
                            (id, link_type, parent_user_id, student_id, school_id, link_status, linked_at,
                             guardian_name, relationship, contact_phone, note,
                             created_at, updated_at)
                        VALUES (?, 'CHILD', ?, ?, ?, 'ACTIVE', now(), ?, ?, ?, ?, now(), now())
                        """,
                        linkId,
                        parentId,
                        student.id(),
                        school.id(),
                        details == null ? null : safeTrim(details.guardianName()),
                        details == null ? null : safeTrim(details.relationship()),
                        details == null ? null : safeTrim(details.phone()),
                        details == null ? null : safeTrim(details.note()));
            } catch (DuplicateKeyException exception) {
                throw new AppException("PAR-003", "Parent already linked this student", HttpStatus.CONFLICT);
            }
        }

        publishLinkEvent(linkId, parentId, student.id(), school.id(), eventType, metadata);
        return new LinkChildResponse(linkId, student.id(), student.fullName(), school.name(), student.grade(), "ACTIVE");
    }

    private Optional<ExistingLinkRow> findParentChildLink(UUID parentId, UUID studentId) {
        try {
            return Optional.ofNullable(jdbcTemplate.queryForObject("""
                    SELECT id, link_status
                    FROM parent_links
                    WHERE parent_user_id = ? AND student_id = ? AND link_type = 'CHILD'
                    """,
                    (rs, rowNum) -> new ExistingLinkRow(
                            rs.getObject("id", UUID.class),
                            rs.getString("link_status")),
                    parentId,
                    studentId));
        } catch (EmptyResultDataAccessException exception) {
            return Optional.empty();
        }
    }

    private void publishLinkEvent(
            UUID linkId,
            UUID parentId,
            UUID studentId,
            UUID schoolId,
            String eventType,
            Map<String, Object> metadata) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("linkId", linkId);
        payload.put("parentUserId", parentId);
        payload.put("studentId", studentId);
        payload.put("schoolId", schoolId);
        writeParentAudit(parentId, studentId, eventType, null, payload);
    }

    private record ExistingLinkRow(UUID id, String status) {
    }

    private record ParentContext(UUID accountId, UUID profileId, String phoneNumber, String phoneHash) {
    }

    private record ParentTripCandidate(
            UUID rosterStudentId,
            UUID studentId,
            UUID operationPlanId,
            UUID bookingId,
            UUID schoolId,
            String schoolName,
            String fullName,
            String className) {
    }

    private record TripLinkAccess(
            UUID linkId,
            UUID parentProfileId,
            UUID operationPlanId,
            UUID rosterStudentId,
            UUID studentId,
            UUID bookingId,
            UUID schoolId) {
    }

    @Transactional(readOnly = true)
    public ChildProfileResponse getChildProfile(UUID parentId, UUID rosterStudentId) {
        TripLinkAccess access = assertActiveTripLink(parentId, rosterStudentId);
        String faceStatusExpression = faceStatusExpression(hasTable("public", "face_enrollment_capture"));
        return jdbcTemplate.queryForObject("""
                SELECT brs.id AS roster_student_id,
                       brs.id AS student_id,
                       op.id AS operation_plan_id,
                       b.id AS booking_id,
                       COALESCE(tp.name, 'Hoạt động trải nghiệm') AS tour_name,
                       b.desired_tour_date AS planned_date,
                       ptl.status AS trip_link_status,
                       brs.full_name_encrypted,
                       brs.date_of_birth_encrypted,
                       COALESCE(brs.full_name_masked, 'Student ' || brs.row_number) AS masked_full_name,
                       brs.class_name,
                       sch.name AS school_name,
                       brs.profile_image_url,
                       brs.profile_image_document_metadata_id,
                       brs.notes_encrypted,
                       """ + faceStatusExpression + """
                       AS face_status,
                       COALESCE((
                           SELECT max(fe.created_at)
                           FROM face_embedding fe
                           WHERE fe.roster_student_id = brs.id
                             AND fe.status = 'ACTIVE'
                             AND fe.is_primary = true
                       ), brs.profile_image_uploaded_at) AS face_enrolled_at
                FROM booking_roster_students brs
                JOIN parent_links ptl ON ptl.roster_student_id = brs.id
                JOIN operation_plans op ON op.id = ptl.operation_plan_id
                JOIN bookings b ON b.id = op.booking_id
                JOIN schools sch ON sch.id = brs.school_id
                LEFT JOIN tour_packages tp ON tp.id = b.tour_package_id
                WHERE ptl.id = ?
                  AND brs.roster_status = 'ACTIVE'
                ORDER BY brs.updated_at DESC NULLS LAST
                LIMIT 1
                """,
                (rs, rowNum) -> toChildProfile(access.studentId(), rs),
                access.linkId());
    }

    /**
     * Adds or updates the parent's own free-text medical note for a linked child's trip.
     * Requires an ACTIVE, non-expired trip link (same gate as {@link #getChildProfile}) — a parent
     * can only write a note for a child/trip they are currently linked to.
     */
    @Transactional
    public ChildProfileResponse upsertMedicalNote(
            UUID parentId, UUID rosterStudentId, UpsertParentMedicalNoteRequest request) {
        TripLinkAccess access = assertActiveTripLink(parentId, rosterStudentId);
        String note = request == null || request.note() == null || request.note().isBlank()
                ? null : request.note().trim();
        // Parent writes straight into the shared roster note (booking_roster_students.notes_encrypted)
        // via JPA — staff only initialise it at import and never overwrite it, so no separate column is needed.
        BookingRosterStudent student = bookingRosterStudentRepository.findById(access.rosterStudentId())
                .orElseThrow(() -> new AppException("ROSTER_STUDENT_NOT_FOUND",
                        "Roster student not found", HttpStatus.NOT_FOUND));
        student.updateNotes(note);
        bookingRosterStudentRepository.save(student);
        return getChildProfile(parentId, rosterStudentId);
    }

    @Transactional(readOnly = true)
    public List<ChildProfileResponse> getLinkedChildren(UUID parentId) {
        ParentContext parent = parentContext(parentId, false);
        String faceStatusExpression = faceStatusExpression(hasTable("public", "face_enrollment_capture"));
        return jdbcTemplate.query("""
                SELECT brs.id AS roster_student_id,
                       brs.id AS student_id,
                       op.id AS operation_plan_id,
                       b.id AS booking_id,
                       COALESCE(tp.name, 'Hoạt động trải nghiệm') AS tour_name,
                       b.desired_tour_date AS planned_date,
                       ptl.status AS trip_link_status,
                       brs.full_name_encrypted,
                       brs.date_of_birth_encrypted,
                       COALESCE(brs.full_name_masked, 'Student ' || brs.row_number) AS masked_full_name,
                       brs.class_name,
                       sch.name AS school_name,
                       brs.profile_image_url,
                       brs.profile_image_document_metadata_id,
                       brs.notes_encrypted,
                       """ + faceStatusExpression + """
                       AS face_status,
                       COALESCE((
                           SELECT max(fe.created_at)
                           FROM face_embedding fe
                           WHERE fe.roster_student_id = brs.id
                             AND fe.status = 'ACTIVE'
                             AND fe.is_primary = true
                       ), brs.profile_image_uploaded_at) AS face_enrolled_at
                FROM parent_links ptl
                JOIN booking_roster_students brs ON brs.id = ptl.roster_student_id
                JOIN operation_plans op ON op.id = ptl.operation_plan_id
                JOIN bookings b ON b.id = op.booking_id
                JOIN schools sch ON sch.id = brs.school_id
                LEFT JOIN tour_packages tp ON tp.id = b.tour_package_id
                WHERE (ptl.parent_profile_id = ? OR ptl.parent_user_id = ?)
                  AND ptl.link_type = 'TRIP'
                  AND ptl.status = 'ACTIVE'
                  AND (ptl.expires_at IS NULL OR ptl.expires_at > now())
                  AND brs.roster_status = 'ACTIVE'
                ORDER BY brs.full_name_masked ASC, brs.updated_at DESC NULLS LAST
                """,
                (rs, rowNum) -> toChildProfile(rs.getObject("student_id", UUID.class), rs),
                parent.profileId(),
                parent.accountId());
    }

    private ChildProfileResponse toChildProfile(UUID studentId, ResultSet rs) throws SQLException {
        String rawImageUrl = rs.getString("profile_image_url");
        UUID imageDocumentId = rs.getObject("profile_image_document_metadata_id", UUID.class);
        String fullName = firstText(
                decryptRosterValue(rs.getString("full_name_encrypted")),
                rs.getString("masked_full_name"),
                "Học sinh");
        LocalDate dateOfBirth = parseRosterDate(decryptRosterValue(rs.getString("date_of_birth_encrypted")));
        String medicalNote = decryptRosterValue(rs.getString("notes_encrypted"));
        return new ChildProfileResponse(
                rs.getObject("roster_student_id", UUID.class),
                studentId,
                rs.getObject("operation_plan_id", UUID.class),
                rs.getObject("booking_id", UUID.class),
                rs.getString("tour_name"),
                rs.getDate("planned_date") == null ? null : rs.getDate("planned_date").toLocalDate(),
                rs.getString("trip_link_status"),
                fullName,
                displayName(fullName),
                dateOfBirth,
                rs.getString("class_name"),
                rs.getString("school_name"),
                rs.getString("class_name"),
                viewableImageUrl(imageDocumentId, rawImageUrl),
                null,
                medicalNote,
                new ChildProfileResponse.FaceEnrollment(
                    rs.getString("face_status") == null ? "NOT_ENROLLED" : rs.getString("face_status"),
                    rs.getTimestamp("face_enrolled_at") == null ? null : rs.getTimestamp("face_enrolled_at").toInstant()),
                Map.of());
    }

    private String decryptRosterValue(String encryptedValue) {
        if (!StringUtils.hasText(encryptedValue)) {
            return null;
        }
        try {
            return aesStringConverter.convertToEntityAttribute(encryptedValue);
        } catch (RuntimeException exception) {
            return null;
        }
    }

    private LocalDate parseRosterDate(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        try {
            return LocalDate.parse(value.trim());
        } catch (RuntimeException exception) {
            return null;
        }
    }

    private String firstText(String... values) {
        for (String value : values) {
            if (StringUtils.hasText(value)) {
                return value;
            }
        }
        return null;
    }

    private String viewableImageUrl(UUID documentMetadataId, String fallbackUrl) {
        if (documentMetadataId == null) {
            return fallbackUrl;
        }
        try {
            return mediaStorageService.generatePresignedGetUrl(documentMetadataId);
        } catch (RuntimeException exception) {
            return fallbackUrl;
        }
    }

    @Transactional
    public AuthorizationRecordResponse authorizeFaceAttendance(
            UUID parentId,
            UUID rosterStudentId,
            ParentFaceAuthorizationRequest request) {
        if (request == null || request.operationPlanId() == null) {
            throw new AppException("PAR-FACE-AUTHZ-001",
                    "operationPlanId is required to authorize face attendance",
                    HttpStatus.BAD_REQUEST);
        }
        TripLinkAccess access = assertActiveTripLink(parentId, rosterStudentId);
        if (!request.operationPlanId().equals(access.operationPlanId())) {
            throw new AppException("PAR-FACE-AUTHZ-002",
                    "Parent trip link does not match the requested operation plan",
                    HttpStatus.FORBIDDEN);
        }
        return authorizationRecordService.recordParentFaceConsent(
                request.operationPlanId(),
                access.rosterStudentId(),
                parentId,
                !Boolean.FALSE.equals(request.authorized()),
                request.confirmationNote());
    }

    @Transactional
    public List<AuthorizationRecordResponse> submitTripConsents(UUID parentId, UUID rosterStudentId,
            ParentTripConsentRequest request) {
        TripLinkAccess access = assertActiveTripLink(parentId, rosterStudentId);
        if (!request.operationPlanId().equals(access.operationPlanId())) {
            throw new AppException("PAR-CONSENT-PLAN", "Parent trip link does not match plan", HttpStatus.FORBIDDEN);
        }
        if (!Boolean.TRUE.equals(request.acceptedMandatoryTerms())) {
            throw new AppException("CONSENT_TERMS_REQUIRED",
                    "Mandatory tour terms (GPS, media, livestream) must be accepted", HttpStatus.BAD_REQUEST);
        }
        if (request.scopes() == null || !request.scopes().containsKey("FACE_ATTENDANCE") || request.scopes().size() != 1) {
            throw new AppException("CONSENT_SCOPES_INVALID",
                    "Only FACE_ATTENDANCE opt-in consent is required", HttpStatus.BAD_REQUEST);
        }
        parentTripLinkService.verifyConsentOtp(parentId, request.operationPlanId(), access.rosterStudentId(), request.otpCode());
        Map<String, Object> proof = new java.util.LinkedHashMap<>();
        proof.put("acceptedMandatoryTerms", true);
        return authorizationRecordService.recordParentTripConsents(request.operationPlanId(), access.rosterStudentId(),
                parentId, request.noticeVersion(), request.scopes(), proof);
    }

    @Transactional(readOnly = true)
    public ParentTripLinkOtpResponse sendTripConsentOtp(UUID parentId, UUID rosterStudentId, UUID operationPlanId) {
        TripLinkAccess access = assertActiveTripLink(parentId, rosterStudentId);
        if (!operationPlanId.equals(access.operationPlanId())) {
            throw new AppException("PAR-CONSENT-PLAN", "Parent trip link does not match plan", HttpStatus.FORBIDDEN);
        }
        return parentTripLinkService.sendConsentOtp(parentId, operationPlanId, access.rosterStudentId());
    }

    @Transactional(readOnly = true)
    public List<AuthorizationRecordResponse> getTripConsents(UUID parentId, UUID rosterStudentId, UUID operationPlanId) {
        TripLinkAccess access = assertActiveTripLink(parentId, rosterStudentId);
        if (!operationPlanId.equals(access.operationPlanId())) {
            throw new AppException("PAR-CONSENT-PLAN", "Parent trip link does not match plan", HttpStatus.FORBIDDEN);
        }
        return authorizationRecordService.listActive(operationPlanId, access.rosterStudentId());
    }

    @Transactional
    public ParentFaceSampleResponse submitFaceSample(
            UUID parentId,
            UUID rosterStudentId,
            ParentFaceSampleRequest request) {
        TripLinkAccess access = assertActiveTripLink(parentId, rosterStudentId);
        UUID studentId = access.studentId();

        UUID schoolId = schoolIdForStudent(studentId);
        UUID submissionId = UUID.randomUUID();
        FaceEnrollmentResponse enrollment = faceVectorService.enroll(parentId, new FaceEnrollmentRequest(
                studentId,
                schoolId == null ? null : schoolId.toString(),
                null,
                request.imageUrl(),
                null,
                submissionId,
                "S3",
                null,
                null,
                null,
                null,
                true,
                request.capturedAt(),
                null,
                "InsightFace",
                "buffalo_l",
                List.of(),
                false));

        jdbcTemplate.update("""
                INSERT INTO face_sample_submissions
                    (id, parent_user_id, student_id, image_url, captured_at, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, 'ENROLLING', now(), now())
                """,
                submissionId,
                parentId,
                studentId,
                request.imageUrl(),
                request.capturedAt() == null ? null : Timestamp.from(request.capturedAt()));

        return new ParentFaceSampleResponse(
                submissionId,
                studentId,
                enrollment.rosterStudentId(),
                enrollment.embeddingId(),
                "ENROLLING");
    }

    @Transactional
    public ParentFaceSampleResponse uploadFaceSample(
            UUID parentId,
            UUID rosterStudentId,
            MultipartFile file,
            Instant capturedAt) {
        TripLinkAccess access = assertActiveTripLink(parentId, rosterStudentId);
        UUID studentId = access.studentId();

        UUID schoolId = schoolIdForStudent(studentId);
        FaceImageUploadResponse upload = faceVectorService.uploadEnrollmentImage(studentId, file);
        Instant effectiveCapturedAt = capturedAt == null ? Instant.now() : capturedAt;
        UUID submissionId = UUID.randomUUID();
        FaceEnrollmentResponse enrollment = faceVectorService.enroll(parentId, new FaceEnrollmentRequest(
                studentId,
                schoolId == null ? null : schoolId.toString(),
                null,
                upload.imageUrl(),
                upload.documentMetadataId(),
                submissionId,
                upload.storageProvider(),
                "FRONTAL",
                null,
                null,
                null,
                true,
                effectiveCapturedAt,
                null,
                "InsightFace",
                "buffalo_l",
                upload.embedding(),
                false));

        jdbcTemplate.update("""
                INSERT INTO face_sample_submissions
                    (id, parent_user_id, student_id, image_url, captured_at, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, 'ENROLLING', now(), now())
                """,
                submissionId,
                parentId,
                studentId,
                upload.imageUrl(),
                Timestamp.from(effectiveCapturedAt));

        return new ParentFaceSampleResponse(
                submissionId,
                studentId,
                enrollment.rosterStudentId(),
                enrollment.embeddingId(),
                "ENROLLING");
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getCurrentTour(UUID parentId, UUID rosterStudentId) {
        return getCurrentTour(parentId, rosterStudentId, null);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getCurrentTour(UUID parentId, UUID rosterStudentId, UUID tourId) {
        final TripLinkAccess access;
        try {
            access = tourId == null
                    ? assertActiveTripLink(parentId, rosterStudentId)
                    : assertActiveTripLinkForTour(parentId, rosterStudentId, tourId);
        } catch (AppException ex) {
            // No active trip for this child/tour — return empty for parent dashboard.
            return Map.of();
        }
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT op.id AS tour_id,
                       COALESCE(tp.name, 'Hoạt động trải nghiệm') AS tour_name,
                       op.status AS plan_status,
                       b.status AS booking_status,
                       b.desired_tour_date AS planned_date,
                       ptl.status AS trip_link_status,
                       ptl.id AS link_id,
                       ovr.operation_vehicle_id AS operation_vehicle_id,
                       b.expected_student_count AS roster_count,
                       CASE
                         WHEN op.status = 'IN_PROGRESS' THEN 'live'
                         WHEN op.status IN ('COMPLETED', 'CANCELLED') THEN 'past'
                         ELSE 'upcoming'
                       END AS tour_bucket
                FROM parent_links ptl
                JOIN operation_plans op ON op.id = ptl.operation_plan_id
                JOIN bookings b ON b.id = op.booking_id
                LEFT JOIN tour_packages tp ON tp.id = b.tour_package_id
                LEFT JOIN LATERAL (
                    SELECT ovr.operation_vehicle_id
                    FROM operation_vehicle_rosters ovr
                    WHERE ovr.roster_student_id = ptl.roster_student_id
                      AND ovr.active = true
                    ORDER BY ovr.assigned_at DESC NULLS LAST
                    LIMIT 1
                ) ovr ON true
                WHERE ptl.id = ?
                  AND ptl.status = 'ACTIVE'
                  AND (ptl.expires_at IS NULL OR ptl.expires_at > now())
                  AND op.status NOT IN ('COMPLETED', 'CANCELLED')
                ORDER BY b.desired_tour_date ASC
                LIMIT 1
                """,
                access.linkId());
        if (rows.isEmpty()) {
            return Map.of();
        }
        Map<String, Object> tour = new LinkedHashMap<>(rows.get(0));
        Object vehicleIdObj = tour.get("operation_vehicle_id");
        Object tourIdObj = tour.get("tour_id");
        if (vehicleIdObj instanceof UUID vehicleId && tourIdObj instanceof UUID resolvedTourId) {
            try {
                var progress = checkpointProgressService.getProgress(resolvedTourId, vehicleId);
                tour.put("current_checkpoint_id", progress.currentCheckpointId());
                tour.put("current_checkpoint_name", progress.currentCheckpointName());
                tour.put("next_checkpoint_id", progress.nextCheckpointId());
                tour.put("next_checkpoint_name", progress.nextCheckpointName());
                progress.checkpoints().stream()
                        .filter(stop -> stop.id().equals(progress.currentCheckpointId()))
                        .findFirst()
                        .ifPresent(stop -> {
                            tour.put("current_checkpoint_status", stop.status());
                            if (stop.arrivedAt() != null) {
                                tour.put("current_checkpoint_arrived_at", stop.arrivedAt());
                            }
                        });
            } catch (Exception ignored) {
                // Parent view stays available even if progress lookup fails.
            }
        }
        return tour;
    }

    /**
     * Lists all tours linked to this parent+child, bucketed for UI tabs:
     * upcoming (prep/ready), live (in progress), past (completed history).
     */
    @Transactional(readOnly = true)
    public Map<String, Object> listChildTours(UUID parentId, UUID rosterStudentId, Integer year) {
        ParentContext parent = parentContext(parentId, false);
        assertParentLinkedToStudent(parent.profileId(), rosterStudentId);

        String yearFilter = year == null ? "" : " AND EXTRACT(YEAR FROM b.desired_tour_date) = ? ";
        // Same child can have a new booking_roster_students row per tour; match peers by
        // parent phone + masked name so past tours still appear under the active roster chip.
        Object[] args = year == null
                ? new Object[]{parent.profileId(), rosterStudentId, rosterStudentId}
                : new Object[]{parent.profileId(), rosterStudentId, rosterStudentId, year};

        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT op.id AS tour_id,
                       COALESCE(tp.name, 'Hoạt động trải nghiệm') AS tour_name,
                       op.status AS plan_status,
                       b.status AS booking_status,
                       b.desired_tour_date AS planned_date,
                       b.desired_tour_date AS date,
                       ptl.status AS trip_link_status,
                       ptl.id AS link_id,
                       op.updated_at AS completed_at,
                       CASE
                         WHEN op.status = 'IN_PROGRESS'
                              AND ptl.status = 'ACTIVE'
                              AND (ptl.expires_at IS NULL OR ptl.expires_at > now())
                           THEN 'live'
                         WHEN op.status NOT IN ('COMPLETED', 'CANCELLED')
                              AND ptl.status = 'ACTIVE'
                              AND (ptl.expires_at IS NULL OR ptl.expires_at > now())
                           THEN 'upcoming'
                         ELSE 'past'
                       END AS tour_bucket
                FROM parent_links ptl
                JOIN operation_plans op ON op.id = ptl.operation_plan_id
                JOIN bookings b ON b.id = op.booking_id
                LEFT JOIN tour_packages tp ON tp.id = b.tour_package_id
                WHERE ptl.parent_profile_id = ?
                  AND (
                        ptl.roster_student_id = ?
                     OR ptl.roster_student_id IN (
                            SELECT peer.id
                            FROM booking_roster_students selected
                            JOIN booking_roster_students peer
                              ON peer.parent_phone_hash = selected.parent_phone_hash
                             AND peer.full_name_masked = selected.full_name_masked
                            WHERE selected.id = ?
                              AND selected.parent_phone_hash IS NOT NULL
                              AND selected.full_name_masked IS NOT NULL
                        )
                  )
                  AND (
                        (
                          ptl.status = 'ACTIVE'
                          AND (ptl.expires_at IS NULL OR ptl.expires_at > now())
                          AND op.status NOT IN ('COMPLETED', 'CANCELLED')
                        )
                     OR (ptl.status = 'EXPIRED' OR b.status = 'COMPLETED' OR op.status = 'COMPLETED')
                  )
                %s
                ORDER BY b.desired_tour_date DESC NULLS LAST, op.updated_at DESC
                """.formatted(yearFilter),
                args);

        List<Map<String, Object>> upcoming = new ArrayList<>();
        List<Map<String, Object>> live = new ArrayList<>();
        List<Map<String, Object>> past = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            Map<String, Object> tour = new LinkedHashMap<>(row);
            String bucket = String.valueOf(tour.getOrDefault("tour_bucket", "past"));
            if ("past".equals(bucket)) {
                try {
                    enrichMediaRetention(tour);
                } catch (Exception ignored) {
                    // Keep past tour visible even if retention enrichment fails.
                }
                past.add(tour);
            } else if ("live".equals(bucket)) {
                live.add(tour);
            } else {
                upcoming.add(tour);
            }
        }

        // Prefer soonest upcoming first for prep switcher.
        upcoming.sort((a, b) -> Long.compare(
                toEpochMillis(a.get("planned_date")),
                toEpochMillis(b.get("planned_date"))));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("upcoming", upcoming);
        result.put("live", live);
        result.put("past", past);
        result.put("active", concatMaps(live, upcoming));
        return result;
    }

    private static long toEpochMillis(Object value) {
        if (value == null) {
            return Long.MAX_VALUE;
        }
        if (value instanceof java.time.LocalDate localDate) {
            return localDate.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
        }
        if (value instanceof java.time.LocalDateTime localDateTime) {
            return localDateTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        }
        if (value instanceof Instant instant) {
            return instant.toEpochMilli();
        }
        if (value instanceof Timestamp timestamp) {
            return timestamp.toInstant().toEpochMilli();
        }
        if (value instanceof java.util.Date date) {
            return date.getTime();
        }
        try {
            return Instant.parse(String.valueOf(value)).toEpochMilli();
        } catch (Exception ignored) {
            return Long.MAX_VALUE;
        }
    }

    private static List<Map<String, Object>> concatMaps(
            List<Map<String, Object>> first,
            List<Map<String, Object>> second) {
        List<Map<String, Object>> all = new ArrayList<>(first.size() + second.size());
        all.addAll(first);
        all.addAll(second);
        return all;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getTourHistory(UUID parentId, UUID rosterStudentId, Integer year) {
        ParentContext parent = parentContext(parentId, false);
        String attendanceStudentColumn = attendanceRecordStudentColumn();
        String yearFilter = year == null ? "" : " AND EXTRACT(YEAR FROM b.desired_tour_date) = ? ";
        Object[] args = year == null
                ? new Object[]{parent.profileId(), rosterStudentId, rosterStudentId}
                : new Object[]{parent.profileId(), rosterStudentId, rosterStudentId, year};
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT DISTINCT ON (op.id)
                       op.id AS tour_id,
                       COALESCE(tp.name, 'Hoạt động trải nghiệm') AS tour_name,
                       b.desired_tour_date AS date,
                       COALESCE((
                           SELECT ar.final_status
                           FROM attendance_sessions ats
                           JOIN attendance_records ar
                             ON ar.session_id = ats.id
                            AND ar.%s = brs.id
                           WHERE ats.tour_id = op.id
                           ORDER BY ats.created_at DESC NULLS LAST
                           LIMIT 1
                       ), 'PENDING') AS attendance_status,
                       COALESCE(media_counts.media_count, 0) AS media_count,
                       0 AS incident_count,
                       op.status AS plan_status,
                       op.updated_at AS completed_at
                FROM parent_links ptl
                JOIN booking_roster_students brs ON brs.id = ptl.roster_student_id
                JOIN operation_plans op ON op.id = ptl.operation_plan_id
                JOIN bookings b ON b.id = op.booking_id
                LEFT JOIN tour_packages tp ON tp.id = b.tour_package_id
                LEFT JOIN LATERAL (
                    SELECT count(*) AS media_count
                    FROM tour_media tm
                    WHERE tm.tour_id = op.id
                      AND tm.status = 'APPROVED'
                      AND EXISTS (
                          SELECT 1
                          FROM media_face_matches mfm
                          WHERE mfm.media_id = tm.id
                            AND mfm.student_id = brs.id
                      )
                ) media_counts ON true
                WHERE ptl.parent_profile_id = ?
                  AND (
                        ptl.roster_student_id = ?
                     OR ptl.roster_student_id IN (
                            SELECT peer.id
                            FROM booking_roster_students selected
                            JOIN booking_roster_students peer
                              ON peer.parent_phone_hash = selected.parent_phone_hash
                             AND peer.full_name_masked = selected.full_name_masked
                            WHERE selected.id = ?
                              AND selected.parent_phone_hash IS NOT NULL
                              AND selected.full_name_masked IS NOT NULL
                        )
                  )
                  AND (ptl.status = 'EXPIRED' OR b.status = 'COMPLETED' OR op.status = 'COMPLETED')
                %s
                ORDER BY op.id, b.desired_tour_date DESC NULLS LAST
                """.formatted(attendanceStudentColumn, yearFilter),
                args);
        // Re-sort by tour date after DISTINCT ON (op.id) which requires op.id first in ORDER BY.
        rows.sort((left, right) -> Long.compare(
                toEpochMillis(right.get("date")),
                toEpochMillis(left.get("date"))));
        for (Map<String, Object> row : rows) {
            enrichMediaRetention(row);
        }
        return rows;
    }

    private void enrichMediaRetention(Map<String, Object> row) {
        if (!"COMPLETED".equals(String.valueOf(row.get("plan_status")))) {
            return;
        }
        Instant completedAt = toInstant(row.get("completed_at"));
        if (completedAt == null) {
            return;
        }
        row.putAll(mediaRetentionStatusService.describe(completedAt, ZoneId.systemDefault()));
    }

    private Instant toInstant(Object value) {
        if (value instanceof Instant instant) {
            return instant;
        }
        if (value instanceof Timestamp timestamp) {
            return timestamp.toInstant();
        }
        if (value instanceof java.util.Date date) {
            return date.toInstant();
        }
        return null;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getApprovedMedia(
            UUID parentId,
            UUID rosterStudentId,
            UUID tourId,
            String studentName,
            int page,
            int size) {
        TripLinkAccess access = assertTripLinkForMediaAccess(parentId, rosterStudentId);
        UUID studentId = access.studentId();
        String normalizedStudentName = StringUtils.hasText(studentName)
                ? studentName.trim().toLowerCase(Locale.ROOT)
                : null;
        int normalizedSize = Math.max(1, Math.min(100, size));
        int offset = Math.max(0, page) * normalizedSize;
        int mediaRetentionDays = mediaRetentionStatusService.mediaRetentionDays();
        List<Map<String, Object>> mediaRows = jdbcTemplate.queryForList("""
                SELECT tm.id AS media_id,
                       tm.document_metadata_id,
                       concat(lower(dm.storage_provider), '://', dm.bucket_name, '/', dm.object_key) AS file_url,
                       concat(lower(dm.storage_provider), '://', dm.bucket_name, '/', dm.object_key) AS thumbnail_url,
                       tm.caption,
                       tm.captured_at AS taken_at,
                       COALESCE(best_match.student_display_name, brs.full_name_masked, 'Student') AS student_name
                FROM tour_media tm
                JOIN document_metadata dm ON dm.id = tm.document_metadata_id
                LEFT JOIN booking_roster_students brs ON brs.id = ?::uuid
                LEFT JOIN LATERAL (
                    SELECT mfm.student_display_name
                    FROM media_face_matches mfm
                    WHERE mfm.media_id = tm.id
                      AND mfm.student_id = ?::uuid
                    ORDER BY mfm.confidence DESC NULLS LAST
                    LIMIT 1
                ) best_match ON true
                WHERE EXISTS (
                      SELECT 1
                      FROM media_face_matches mfm
                      WHERE mfm.media_id = tm.id
                        AND mfm.student_id = ?
                        AND (
                            ?::text IS NULL
                            OR lower(COALESCE(mfm.student_display_name, '')) LIKE concat('%', ?::text, '%')
                            OR lower(COALESCE(brs.full_name_masked, '')) LIKE concat('%', ?::text, '%')
                        )
                  )
                  AND tm.status = 'APPROVED'
                  AND (?::uuid IS NULL OR tm.tour_id = ?::uuid)
                  AND EXISTS (
                      SELECT 1
                      FROM parent_links ptl
                      JOIN operation_plans op ON op.id = ptl.operation_plan_id
                      WHERE ptl.parent_profile_id = ?
                        AND ptl.roster_student_id = ?
                        AND ptl.operation_plan_id = tm.tour_id
                        AND (
                            (
                                ptl.status = 'ACTIVE'
                                AND (ptl.expires_at IS NULL OR ptl.expires_at > now())
                                AND op.status NOT IN ('COMPLETED', 'CANCELLED')
                            )
                            OR (
                                ptl.status IN ('ACTIVE', 'EXPIRED')
                                AND op.status = 'COMPLETED'
                                AND op.updated_at > now() - (? * interval '1 day')
                            )
                        )
                  )
                ORDER BY tm.captured_at DESC NULLS LAST, tm.created_at DESC
                LIMIT ? OFFSET ?
                """,
                studentId,
                studentId,
                studentId,
                normalizedStudentName,
                normalizedStudentName,
                normalizedStudentName,
                tourId,
                tourId,
                access.parentProfileId(),
                access.rosterStudentId(),
                mediaRetentionDays,
                normalizedSize,
                offset);
        List<Map<String, Object>> media = new ArrayList<>();
        for (Map<String, Object> row : mediaRows) {
            Map<String, Object> item = new LinkedHashMap<>(row);
            UUID documentMetadataId = (UUID) item.remove("document_metadata_id");
            String fileUrl = viewableImageUrl(documentMetadataId, (String) item.get("file_url"));
            item.put("file_url", fileUrl);
            item.put("thumbnail_url", fileUrl);
            media.add(item);
        }
        Integer total = jdbcTemplate.queryForObject("""
                SELECT count(*)
                FROM tour_media tm
                WHERE EXISTS (
                      SELECT 1
                      FROM media_face_matches mfm
                      LEFT JOIN booking_roster_students brs ON brs.id = ?::uuid
                      WHERE mfm.media_id = tm.id
                        AND mfm.student_id = ?
                        AND (
                            ?::text IS NULL
                            OR lower(COALESCE(mfm.student_display_name, '')) LIKE concat('%', ?::text, '%')
                            OR lower(COALESCE(brs.full_name_masked, '')) LIKE concat('%', ?::text, '%')
                        )
                  )
                  AND tm.status = 'APPROVED'
                  AND (?::uuid IS NULL OR tm.tour_id = ?::uuid)
                  AND EXISTS (
                      SELECT 1
                      FROM parent_links ptl
                      JOIN operation_plans op ON op.id = ptl.operation_plan_id
                      WHERE ptl.parent_profile_id = ?
                        AND ptl.roster_student_id = ?
                        AND ptl.operation_plan_id = tm.tour_id
                        AND (
                            (
                                ptl.status = 'ACTIVE'
                                AND (ptl.expires_at IS NULL OR ptl.expires_at > now())
                                AND op.status NOT IN ('COMPLETED', 'CANCELLED')
                            )
                            OR (
                                ptl.status IN ('ACTIVE', 'EXPIRED')
                                AND op.status = 'COMPLETED'
                                AND op.updated_at > now() - (? * interval '1 day')
                            )
                        )
                  )
                """,
                Integer.class,
                studentId,
                studentId,
                normalizedStudentName,
                normalizedStudentName,
                normalizedStudentName,
                tourId,
                tourId,
                access.parentProfileId(),
                access.rosterStudentId(),
                mediaRetentionDays);
        return Map.of("total", total == null ? 0 : total, "media", media);
    }

    private SchoolRow findSchool(String schoolCode) {
        try {
            return jdbcTemplate.queryForObject("""
                    SELECT id, name
                    FROM schools
                    WHERE lower(coalesce(school_code, '')) = lower(?)
                       OR id::text = ?
                       OR lower(name) = lower(?)
                    LIMIT 1
                    """,
                    (rs, rowNum) -> new SchoolRow(rs.getObject("id", UUID.class), rs.getString("name")),
                    schoolCode.trim(),
                    schoolCode.trim(),
                    schoolCode.trim());
        } catch (EmptyResultDataAccessException exception) {
            throw new AppException("PAR-001", "School not found", HttpStatus.NOT_FOUND);
        }
    }

    private StudentRow findVerifiedStudent(UUID schoolId, String studentCode, String fullName, LocalDate dateOfBirth) {
        List<StudentRow> candidates = jdbcTemplate.query("""
                SELECT brs.id AS id,
                       COALESCE(brs.full_name_masked, 'Student ' || brs.row_number) AS full_name,
                       brs.school_id,
                       NULL::date AS date_of_birth,
                       brs.class_name AS grade
                FROM booking_roster_students brs
                WHERE brs.school_id = ?
                  AND lower(coalesce(brs.student_code_hash, '')) = lower(?)
                  AND brs.roster_status = 'ACTIVE'
                ORDER BY brs.updated_at DESC NULLS LAST
                """,
                (rs, rowNum) -> new StudentRow(
                        rs.getObject("id", UUID.class),
                        rs.getObject("school_id", UUID.class),
                        rs.getString("full_name"),
                        rs.getDate("date_of_birth") == null ? null : rs.getDate("date_of_birth").toLocalDate(),
                        rs.getString("grade")),
                schoolId,
                studentCode.trim());
        String expectedName = normalizeName(fullName);
        return candidates.stream()
                .filter(candidate -> expectedName.equals(normalizeName(candidate.fullName())))
                .findFirst()
                .orElseThrow(() -> new AppException("PAR-002", "Student not found", HttpStatus.NOT_FOUND));
    }

    private StudentRow findStudentById(UUID schoolId, UUID studentId) {
        try {
            return jdbcTemplate.queryForObject("""
                    SELECT brs.id AS id,
                           COALESCE(brs.full_name_masked, 'Student ' || brs.row_number) AS full_name,
                           brs.school_id,
                           NULL::date AS date_of_birth,
                           brs.class_name AS grade
                    FROM booking_roster_students brs
                    WHERE brs.school_id = ?
                      AND brs.id = ?
                      AND brs.roster_status = 'ACTIVE'
                    ORDER BY brs.updated_at DESC NULLS LAST
                    LIMIT 1
                    """,
                    (rs, rowNum) -> new StudentRow(
                            rs.getObject("id", UUID.class),
                            rs.getObject("school_id", UUID.class),
                            rs.getString("full_name"),
                            rs.getDate("date_of_birth") == null ? null : rs.getDate("date_of_birth").toLocalDate(),
                            rs.getString("grade")),
                    schoolId,
                    studentId);
        } catch (EmptyResultDataAccessException exception) {
            throw new AppException("PAR-002", "Student not found", HttpStatus.NOT_FOUND);
        }
    }

    private StudentRow findStudentById(UUID studentId) {
        try {
            return jdbcTemplate.queryForObject("""
                    SELECT brs.id AS id,
                           COALESCE(brs.full_name_masked, 'Student ' || brs.row_number) AS full_name,
                           brs.school_id,
                           NULL::date AS date_of_birth,
                           brs.class_name AS grade
                    FROM booking_roster_students brs
                    WHERE brs.id = ?
                      AND brs.roster_status = 'ACTIVE'
                    ORDER BY brs.updated_at DESC NULLS LAST
                    LIMIT 1
                    """,
                    (rs, rowNum) -> new StudentRow(
                            rs.getObject("id", UUID.class),
                            rs.getObject("school_id", UUID.class),
                            rs.getString("full_name"),
                            rs.getDate("date_of_birth") == null ? null : rs.getDate("date_of_birth").toLocalDate(),
                            rs.getString("grade")),
                    studentId);
        } catch (EmptyResultDataAccessException exception) {
            throw new AppException("PAR-002", "Student not found", HttpStatus.NOT_FOUND);
        }
    }

    private Optional<ParentStudentSearchResponse> studentSearchRow(UUID parentId, UUID studentId) {
        List<ParentStudentSearchResponse> rows = jdbcTemplate.query("""
                SELECT brs.id AS student_id,
                       brs.student_code_hash AS student_code,
                       COALESCE(brs.full_name_masked, 'Student ' || brs.row_number) AS full_name,
                       NULL::date AS date_of_birth,
                       brs.school_id,
                       sch.name AS school_name,
                       brs.class_name,
                       EXISTS (
                           SELECT 1
                           FROM parent_links pcl
                           WHERE pcl.parent_user_id = ?
                             AND pcl.student_id = brs.id
                             AND pcl.link_status = 'ACTIVE'
                             AND pcl.link_type = 'CHILD'
                       ) AS linked
                FROM booking_roster_students brs
                JOIN schools sch ON sch.id = brs.school_id
                WHERE brs.id = ?
                  AND brs.roster_status = 'ACTIVE'
                ORDER BY brs.updated_at DESC NULLS LAST
                LIMIT 1
                """,
                (rs, rowNum) -> new ParentStudentSearchResponse(
                        rs.getObject("student_id", UUID.class),
                        rs.getObject("student_id", UUID.class),
                        null,
                        null,
                        rs.getString("student_code"),
                        rs.getString("full_name"),
                        rs.getDate("date_of_birth") == null ? null : rs.getDate("date_of_birth").toLocalDate(),
                        rs.getObject("school_id", UUID.class),
                        rs.getString("school_name"),
                        rs.getString("class_name"),
                        null,
                        null,
                        rs.getBoolean("linked")),
                parentId,
                studentId);
        return rows.stream().findFirst();
    }

    private ParentContext parentContext(UUID accountId, boolean requirePhoneHash) {
        try {
            ParentContext parent = jdbcTemplate.queryForObject("""
                    SELECT pp.id AS parent_profile_id,
                           a.phone_number
                    FROM user_profiles pp
                    JOIN accounts a ON a.id = pp.account_id
                    WHERE pp.account_id = ? AND pp.role_type = 'PARENT'
                    """,
                    (rs, rowNum) -> {
                        String phoneNumber = rs.getString("phone_number");
                        return new ParentContext(
                                accountId,
                                rs.getObject("parent_profile_id", UUID.class),
                                phoneNumber,
                                studentIdentityService.phoneLookupHash(phoneNumber));
                    },
                    accountId);
            if (parent == null || (requirePhoneHash && !StringUtils.hasText(parent.phoneHash()))) {
                throw new AppException("PAR-013", "Parent account phone number is required for trip linking", HttpStatus.FORBIDDEN);
            }
            return parent;
        } catch (EmptyResultDataAccessException exception) {
            throw new AppException("PAR-014", "Parent profile not found for account", HttpStatus.FORBIDDEN);
        }
    }

    private ParentTripCandidate findLinkableTripCandidate(UUID parentId, UUID operationPlanId, UUID rosterStudentId) {
        ParentContext parent = parentContext(parentId, true);
        List<Object> args = new ArrayList<>();
        args.add(parent.phoneHash());
        String filter = "";
        if (operationPlanId != null) {
            filter += " AND op.id = ? ";
            args.add(operationPlanId);
        }
        if (rosterStudentId != null) {
            filter += " AND (brs.id = ? OR brs.id = ?) ";
            args.add(rosterStudentId);
            args.add(rosterStudentId);
        }
        List<ParentTripCandidate> rows = jdbcTemplate.query("""
                SELECT brs.id AS roster_student_id,
                       brs.id AS student_id,
                       op.id AS operation_plan_id,
                       b.id AS booking_id,
                       brs.school_id,
                       sch.name AS school_name,
                       COALESCE(brs.full_name_masked, 'Student ' || brs.row_number) AS full_name,
                       brs.class_name
                FROM booking_roster_students brs
                JOIN schools sch ON sch.id = brs.school_id
                JOIN operation_plans op ON op.id = brs.operation_plan_id
                JOIN bookings b ON b.id = op.booking_id
                WHERE brs.parent_phone_hash = ?
                  AND brs.roster_status = 'ACTIVE'
                  AND b.status IN ('CONFIRMED', 'ONGOING', 'COMPLETED')
                  AND op.status NOT IN ('COMPLETED', 'CANCELLED')
                %s
                ORDER BY b.desired_tour_date ASC, brs.updated_at DESC NULLS LAST
                LIMIT 1
                """.formatted(filter),
                (rs, rowNum) -> new ParentTripCandidate(
                        rs.getObject("roster_student_id", UUID.class),
                        rs.getObject("student_id", UUID.class),
                        rs.getObject("operation_plan_id", UUID.class),
                        rs.getObject("booking_id", UUID.class),
                        rs.getObject("school_id", UUID.class),
                        rs.getString("school_name"),
                        rs.getString("full_name"),
                        rs.getString("class_name")),
                args.toArray());
        if (rows.isEmpty()) {
            throw new AppException("PAR-015", "No linkable trip matches this parent phone number", HttpStatus.FORBIDDEN);
        }
        return rows.get(0);
    }

    private Optional<ExistingLinkRow> findParentTripLink(UUID parentProfileId, UUID operationPlanId, UUID rosterStudentId) {
        List<ExistingLinkRow> rows = jdbcTemplate.query("""
                SELECT id, status
                FROM parent_links
                WHERE parent_profile_id = ?
                  AND operation_plan_id = ?
                  AND roster_student_id = ?
                ORDER BY CASE WHEN status = 'ACTIVE' THEN 0 ELSE 1 END, updated_at DESC NULLS LAST
                LIMIT 1
                """,
                (rs, rowNum) -> new ExistingLinkRow(
                        rs.getObject("id", UUID.class),
                        rs.getString("status")),
                parentProfileId,
                operationPlanId,
                rosterStudentId);
        return rows.stream().findFirst();
    }

    private TripLinkAccess assertActiveTripLink(UUID parentId, UUID rosterStudentId) {
        ParentContext parent = parentContext(parentId, false);
        List<TripLinkAccess> rows = jdbcTemplate.query("""
                SELECT ptl.id AS link_id,
                       ptl.parent_profile_id,
                       ptl.operation_plan_id,
                       ptl.roster_student_id,
                       brs.id AS student_id,
                       op.booking_id,
                       brs.school_id
                FROM parent_links ptl
                JOIN booking_roster_students brs ON brs.id = ptl.roster_student_id
                JOIN operation_plans op ON op.id = ptl.operation_plan_id
                JOIN bookings b ON b.id = op.booking_id
                WHERE ptl.parent_profile_id = ?
                  AND ptl.roster_student_id = ?
                  AND ptl.status = 'ACTIVE'
                  AND (ptl.expires_at IS NULL OR ptl.expires_at > now())
                  AND brs.roster_status = 'ACTIVE'
                  AND op.status NOT IN ('COMPLETED', 'CANCELLED')
                ORDER BY CASE WHEN op.status = 'IN_PROGRESS' THEN 0 ELSE 1 END,
                         b.desired_tour_date ASC NULLS LAST
                LIMIT 1
                """,
                (rs, rowNum) -> new TripLinkAccess(
                        rs.getObject("link_id", UUID.class),
                        rs.getObject("parent_profile_id", UUID.class),
                        rs.getObject("operation_plan_id", UUID.class),
                        rs.getObject("roster_student_id", UUID.class),
                        rs.getObject("student_id", UUID.class),
                        rs.getObject("booking_id", UUID.class),
                        rs.getObject("school_id", UUID.class)),
                parent.profileId(),
                rosterStudentId);
        if (rows.isEmpty()) {
            throw new AppException("PAR-005", "Parent is not linked to this trip", HttpStatus.FORBIDDEN);
        }
        return rows.get(0);
    }

    private TripLinkAccess assertActiveTripLinkForTour(UUID parentId, UUID rosterStudentId, UUID tourId) {
        ParentContext parent = parentContext(parentId, false);
        List<TripLinkAccess> rows = jdbcTemplate.query("""
                SELECT ptl.id AS link_id,
                       ptl.parent_profile_id,
                       ptl.operation_plan_id,
                       ptl.roster_student_id,
                       brs.id AS student_id,
                       op.booking_id,
                       brs.school_id
                FROM parent_links ptl
                JOIN booking_roster_students brs ON brs.id = ptl.roster_student_id
                JOIN operation_plans op ON op.id = ptl.operation_plan_id
                WHERE ptl.parent_profile_id = ?
                  AND ptl.roster_student_id = ?
                  AND ptl.operation_plan_id = ?
                  AND ptl.status = 'ACTIVE'
                  AND (ptl.expires_at IS NULL OR ptl.expires_at > now())
                  AND brs.roster_status = 'ACTIVE'
                  AND op.status NOT IN ('COMPLETED', 'CANCELLED')
                LIMIT 1
                """,
                (rs, rowNum) -> new TripLinkAccess(
                        rs.getObject("link_id", UUID.class),
                        rs.getObject("parent_profile_id", UUID.class),
                        rs.getObject("operation_plan_id", UUID.class),
                        rs.getObject("roster_student_id", UUID.class),
                        rs.getObject("student_id", UUID.class),
                        rs.getObject("booking_id", UUID.class),
                        rs.getObject("school_id", UUID.class)),
                parent.profileId(),
                rosterStudentId,
                tourId);
        if (rows.isEmpty()) {
            throw new AppException("PAR-005", "Parent is not linked to this trip", HttpStatus.FORBIDDEN);
        }
        return rows.get(0);
    }

    private void assertParentLinkedToStudent(UUID parentProfileId, UUID rosterStudentId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT count(*)
                FROM parent_links
                WHERE parent_profile_id = ?
                  AND roster_student_id = ?
                """,
                Integer.class,
                parentProfileId,
                rosterStudentId);
        if (count == null || count == 0) {
            throw new AppException("PAR-005", "Parent is not linked to this student", HttpStatus.FORBIDDEN);
        }
    }

    /**
     * Media access during active trip, or after COMPLETED while MEDIA retention window is open (BR-72).
     */
    private TripLinkAccess assertTripLinkForMediaAccess(UUID parentId, UUID rosterStudentId) {
        ParentContext parent = parentContext(parentId, false);
        int mediaRetentionDays = mediaRetentionStatusService.mediaRetentionDays();
        List<TripLinkAccess> rows = jdbcTemplate.query("""
                SELECT ptl.id AS link_id,
                       ptl.parent_profile_id,
                       ptl.operation_plan_id,
                       ptl.roster_student_id,
                       brs.id AS student_id,
                       op.booking_id,
                       brs.school_id
                FROM parent_links ptl
                JOIN booking_roster_students brs ON brs.id = ptl.roster_student_id
                JOIN operation_plans op ON op.id = ptl.operation_plan_id
                WHERE ptl.parent_profile_id = ?
                  AND ptl.roster_student_id = ?
                  AND (
                      (
                          ptl.status = 'ACTIVE'
                          AND (ptl.expires_at IS NULL OR ptl.expires_at > now())
                          AND brs.roster_status = 'ACTIVE'
                          AND op.status NOT IN ('COMPLETED', 'CANCELLED')
                      )
                      OR (
                          ptl.status IN ('ACTIVE', 'EXPIRED')
                          AND op.status = 'COMPLETED'
                          AND op.updated_at > now() - (? * interval '1 day')
                      )
                  )
                ORDER BY CASE WHEN op.status = 'COMPLETED' THEN 1 ELSE 0 END, op.updated_at DESC
                LIMIT 1
                """,
                (rs, rowNum) -> new TripLinkAccess(
                        rs.getObject("link_id", UUID.class),
                        rs.getObject("parent_profile_id", UUID.class),
                        rs.getObject("operation_plan_id", UUID.class),
                        rs.getObject("roster_student_id", UUID.class),
                        rs.getObject("student_id", UUID.class),
                        rs.getObject("booking_id", UUID.class),
                        rs.getObject("school_id", UUID.class)),
                parent.profileId(),
                rosterStudentId,
                mediaRetentionDays);
        if (rows.isEmpty()) {
            throw new AppException("PAR-005", "Parent is not linked to this trip", HttpStatus.FORBIDDEN);
        }
        return rows.get(0);
    }

    private void assertActiveLink(UUID parentId, UUID studentId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT count(*)
                FROM parent_links
                WHERE parent_user_id = ?
                  AND student_id = ?
                  AND link_status = 'ACTIVE'
                  AND link_type = 'CHILD'
                """,
                Integer.class,
                parentId,
                studentId);
        if (count == null || count == 0) {
            throw new AppException("PAR-005", "Parent is not linked to this student", HttpStatus.FORBIDDEN);
        }
    }

    private String schoolNameForId(UUID schoolId) {
        try {
            return jdbcTemplate.queryForObject("SELECT name FROM schools WHERE id = ?", String.class, schoolId);
        } catch (EmptyResultDataAccessException exception) {
            throw new AppException("PAR-001", "School not found", HttpStatus.NOT_FOUND);
        }
    }

    private String safeTrim(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private UUID schoolIdForStudent(UUID studentId) {
        try {
            return jdbcTemplate.queryForObject("""
                    SELECT school_id
                    FROM booking_roster_students
                    WHERE COALESCE(student_id, id) = ?
                      AND roster_status = 'ACTIVE'
                    ORDER BY updated_at DESC NULLS LAST
                    LIMIT 1
                    """, UUID.class, studentId);
        } catch (EmptyResultDataAccessException exception) {
            throw new AppException("PAR-006", "Student not found", HttpStatus.NOT_FOUND);
        }
    }

    private UUID tryParseUuid(String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private String attendanceRecordStudentColumn() {
        return hasColumn("public", "attendance_records", "roster_student_id")
                ? "roster_student_id"
                : "student_id";
    }

    private boolean hasColumn(String schema, String table, String column) {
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

    private boolean hasTable(String schema, String table) {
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

    private String faceStatusExpression(boolean hasEnrollmentCaptureTable) {
        if (hasEnrollmentCaptureTable) {
            return """
                    CASE
                        WHEN EXISTS (
                            SELECT 1 FROM face_embedding fe
                            WHERE fe.roster_student_id = brs.id
                              AND fe.status = 'ACTIVE'
                              AND fe.is_primary = true
                        ) THEN 'ACTIVE'
                        WHEN EXISTS (
                            SELECT 1 FROM face_enrollment_capture fec
                            WHERE fec.roster_student_id = brs.id
                              AND fec.accepted = true
                        ) THEN 'NEEDS_RECAPTURE'
                        WHEN brs.profile_image_url IS NOT NULL THEN 'ENROLLING'
                        ELSE 'NOT_ENROLLED'
                    END
                    """;
        }
        return """
                CASE
                    WHEN EXISTS (
                        SELECT 1 FROM face_embedding fe
                        WHERE fe.roster_student_id = brs.id
                          AND fe.status = 'ACTIVE'
                          AND fe.is_primary = true
                    ) THEN 'ACTIVE'
                    WHEN brs.profile_image_url IS NOT NULL THEN 'ENROLLING'
                    ELSE 'NOT_ENROLLED'
                END
                """;
    }

    private String displayName(String fullName) {
        if (!StringUtils.hasText(fullName)) {
            return "";
        }
        String[] parts = fullName.trim().split("\\s+");
        return parts[parts.length - 1];
    }

    private String normalizeName(String value) {
        String normalized = Normalizer.normalize(value == null ? "" : value, Normalizer.Form.NFD);
        return DIACRITICS.matcher(normalized)
                .replaceAll("")
                .replace('đ', 'd')
                .replace('Đ', 'D')
                .trim()
                .replaceAll("\\s+", " ")
                .toLowerCase(Locale.ROOT);
    }

    private void writeParentAudit(UUID parentId, UUID studentId, String action, String reason, Object payload) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("parentUserId", parentId);
        body.put("studentId", studentId);
        if (payload != null) {
            body.put("detail", payload);
        }
        jdbcTemplate.update("""
                INSERT INTO audit_logs
                    (id, domain, action, actor_account_id, target_id, target_type, reason, payload, created_at)
                VALUES (?, 'PARENT', ?, ?, ?, 'ROSTER_STUDENT', ?, ?::jsonb, now())
                """,
                UUID.randomUUID(),
                action,
                parentId,
                studentId,
                reason,
                toJson(body));
    }

    private void writeOutbox(String eventType, String aggregateType, UUID aggregateId, Object payload) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("aggregateType", aggregateType);
        body.put("aggregateId", aggregateId);
        body.put("detail", payload);
        kafkaEventPublisher.publishElasticsearchSyncEvent(eventType, body);
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new AppException("PAR-010", "Unable to serialize parent payload", HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    private record SchoolRow(UUID id, String name) {
    }

    private record StudentRow(UUID id, UUID schoolId, String fullName, LocalDate dateOfBirth, String grade) {
    }
}
