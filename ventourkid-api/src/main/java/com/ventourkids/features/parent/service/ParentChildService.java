package com.ventourkids.features.parent.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.facevector.dto.FaceEnrollmentRequest;
import com.ventourkids.features.facevector.dto.FaceEnrollmentResponse;
import com.ventourkids.features.facevector.dto.FaceSearchRequest;
import com.ventourkids.features.facevector.dto.FaceSearchResult;
import com.ventourkids.features.facevector.service.FaceVectorService;
import com.ventourkids.features.parent.dto.ChildProfileResponse;
import com.ventourkids.features.parent.dto.ConsentResponse;
import com.ventourkids.features.parent.dto.LinkChildByFaceRequest;
import com.ventourkids.features.parent.dto.LinkChildByFaceResponse;
import com.ventourkids.features.parent.dto.LinkChildDetailsRequest;
import com.ventourkids.features.parent.dto.LinkChildRequest;
import com.ventourkids.features.parent.dto.LinkChildResponse;
import com.ventourkids.features.parent.dto.ParentFaceSampleRequest;
import com.ventourkids.features.parent.dto.ParentFaceSampleResponse;
import com.ventourkids.features.parent.dto.ParentStudentSearchResponse;
import com.ventourkids.features.parent.dto.UpdateConsentRequest;
import com.ventourkids.features.search.dto.StudentImageSearchResponse;
import com.ventourkids.features.search.service.StudentImageSearchService;
import com.ventourkids.features.media.service.MediaStorageService;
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
    private final StudentImageSearchService studentImageSearchService;
    private final MediaStorageService mediaStorageService;

    public ParentChildService(
            JdbcTemplate jdbcTemplate,
            ObjectMapper objectMapper,
            KafkaEventPublisher kafkaEventPublisher,
            FaceVectorService faceVectorService,
            StudentImageSearchService studentImageSearchService,
            MediaStorageService mediaStorageService) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
        this.kafkaEventPublisher = kafkaEventPublisher;
        this.faceVectorService = faceVectorService;
        this.studentImageSearchService = studentImageSearchService;
        this.mediaStorageService = mediaStorageService;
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
    public List<ParentStudentSearchResponse> searchChildren(
            UUID parentId,
            String query,
            String studentId,
            String name,
            int size) {
        String rawQuery = StringUtils.hasText(query) ? query.trim() : "";
        String identifier = StringUtils.hasText(studentId) ? studentId.trim() : "";
        String nameTerm = StringUtils.hasText(name) ? name.trim() : "";
        if (!StringUtils.hasText(rawQuery) && !StringUtils.hasText(identifier) && !StringUtils.hasText(nameTerm)) {
            throw new AppException("PAR-011", "Student ID, student code, or name is required", HttpStatus.BAD_REQUEST);
        }

        int limit = Math.max(1, Math.min(size, 25));
        if (StringUtils.hasText(nameTerm)) {
            List<ParentStudentSearchResponse> hits = searchChildrenByNameWithElasticsearch(parentId, nameTerm, limit);
            if (!hits.isEmpty()) {
                return hits;
            }
        }
        if (StringUtils.hasText(rawQuery) && !StringUtils.hasText(identifier) && tryParseUuid(rawQuery) == null) {
            List<ParentStudentSearchResponse> hits = searchChildrenByNameWithElasticsearch(parentId, rawQuery, limit);
            if (!hits.isEmpty()) {
                return hits;
            }
        }

        List<Object> whereArgs = new ArrayList<>();
        StringBuilder where = new StringBuilder("WHERE 1 = 1");
        if (StringUtils.hasText(rawQuery) && !StringUtils.hasText(identifier) && !StringUtils.hasText(nameTerm)) {
            UUID uuid = tryParseUuid(rawQuery);
            if (uuid != null) {
                where.append(" AND (COALESCE(brs.student_id, brs.id) = ? OR lower(coalesce(brs.student_code_hash, '')) LIKE lower(?) OR lower(coalesce(brs.full_name_masked, '')) LIKE lower(?))");
                whereArgs.add(uuid);
                whereArgs.add("%" + rawQuery + "%");
                whereArgs.add("%" + rawQuery + "%");
            } else {
                where.append(" AND (lower(coalesce(brs.student_code_hash, '')) LIKE lower(?) OR lower(coalesce(brs.full_name_masked, '')) LIKE lower(?))");
                whereArgs.add("%" + rawQuery + "%");
                whereArgs.add("%" + rawQuery + "%");
            }
        }
        if (StringUtils.hasText(identifier)) {
            UUID uuid = tryParseUuid(identifier);
            if (uuid != null) {
                where.append(" AND COALESCE(brs.student_id, brs.id) = ?");
                whereArgs.add(uuid);
            } else {
                where.append(" AND lower(coalesce(brs.student_code_hash, '')) LIKE lower(?)");
                whereArgs.add("%" + identifier + "%");
            }
        }
        if (StringUtils.hasText(nameTerm)) {
            where.append(" AND lower(coalesce(brs.full_name_masked, '')) LIKE lower(?)");
            whereArgs.add("%" + nameTerm + "%");
        }
        List<Object> args = new ArrayList<>();
        args.add(parentId);
        args.addAll(whereArgs);
        args.add(limit);

        return jdbcTemplate.query("""
                SELECT COALESCE(brs.student_id, brs.id) AS student_id,
                       brs.student_code_hash AS student_code,
                       COALESCE(brs.full_name_masked, 'Student ' || brs.row_number) AS full_name,
                       NULL::date AS date_of_birth,
                       brs.school_id,
                       sch.name AS school_name,
                       brs.class_name,
                       EXISTS (
                           SELECT 1
                           FROM parent.parent_child_links pcl
                           WHERE pcl.parent_user_id = ?
                             AND pcl.student_id = COALESCE(brs.student_id, brs.id)
                             AND pcl.link_status = 'ACTIVE'
                       ) AS linked
                FROM booking_roster_students brs
                JOIN schools sch ON sch.id = brs.school_id
                %s
                  AND brs.roster_status = 'ACTIVE'
                ORDER BY full_name ASC, brs.updated_at DESC NULLS LAST
                LIMIT ?
                """.formatted(where),
                (rs, rowNum) -> new ParentStudentSearchResponse(
                        rs.getObject("student_id", UUID.class),
                        rs.getString("student_code"),
                        rs.getString("full_name"),
                        rs.getDate("date_of_birth") == null ? null : rs.getDate("date_of_birth").toLocalDate(),
                        rs.getObject("school_id", UUID.class),
                        rs.getString("school_name"),
                        rs.getString("class_name"),
                        rs.getBoolean("linked")),
                args.toArray());
    }

    @Transactional
    public LinkChildResponse linkChildByStudentId(UUID parentId, UUID studentId, LinkChildDetailsRequest request) {
        StudentRow student = findStudentById(studentId);
        SchoolRow school = new SchoolRow(student.schoolId(), schoolNameForId(student.schoolId()));
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("verificationMethod", "STUDENT_SEARCH");
        metadata.put("studentId", studentId);
        if (request != null) {
            metadata.put("guardianName", safeTrim(request.guardianName()));
            metadata.put("relationship", safeTrim(request.relationship()));
            metadata.put("phone", safeTrim(request.phone()));
            metadata.put("note", safeTrim(request.note()));
        }
        return createActiveLink(parentId, student, school, request, "CHILD_LINKED", metadata);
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
                "matchedFaceProfileId", best.faceProfileId(),
                "inputImageUrl", request.inputImageUrl() == null ? "" : request.inputImageUrl()));
        return new LinkChildByFaceResponse(
                link.linkId(),
                link.studentId(),
                link.studentName(),
                link.schoolName(),
                link.grade(),
                link.linkStatus(),
                best.confidence(),
                best.faceProfileId(),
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
                        UPDATE parent.parent_child_links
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
                FROM parent.parent_child_links
                WHERE student_id = ? AND link_status = 'ACTIVE'
                """,
                Integer.class,
                student.id());
        if (activeParentCount != null && activeParentCount >= MAX_ACTIVE_PARENTS_PER_STUDENT) {
            throw new AppException("PAR-004", "Student already has the maximum number of linked parents", HttpStatus.UNPROCESSABLE_ENTITY);
        }

        UUID linkId = existingLink.map(ExistingLinkRow::id).orElseGet(UUID::randomUUID);
        if (existingLink.isPresent()) {
            jdbcTemplate.update("""
                    UPDATE parent.parent_child_links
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
                        INSERT INTO parent.parent_child_links
                            (id, parent_user_id, student_id, school_id, link_status, linked_at,
                             guardian_name, relationship, contact_phone, note,
                             created_at, updated_at)
                        VALUES (?, ?, ?, ?, 'ACTIVE', now(), ?, ?, ?, ?, now(), now())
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
                    FROM parent.parent_child_links
                    WHERE parent_user_id = ? AND student_id = ?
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
        payload.putAll(metadata);
        kafkaEventPublisher.publishParentEvent(eventType, payload);
        writeParentAudit(parentId, studentId, eventType, null, payload);
    }

    private record ExistingLinkRow(UUID id, String status) {
    }

    @Transactional(readOnly = true)
    public ChildProfileResponse getChildProfile(UUID parentId, UUID studentId) {
        assertActiveLink(parentId, studentId);
        return jdbcTemplate.queryForObject("""
                SELECT COALESCE(brs.student_id, brs.id) AS student_id,
                       COALESCE(brs.full_name_masked, 'Student ' || brs.row_number) AS full_name,
                       NULL::date AS date_of_birth,
                       brs.class_name,
                       sch.name AS school_name,
                       COALESCE(brs.profile_image_url, fs.image_url) AS profile_image_url,
                       brs.profile_image_document_metadata_id,
                       fp.status AS face_status,
                       fp.updated_at AS face_enrolled_at
                FROM booking_roster_students brs
                JOIN schools sch ON sch.id = brs.school_id
                LEFT JOIN face_profile fp ON fp.student_id = COALESCE(brs.student_id, brs.id)
                LEFT JOIN LATERAL (
                    SELECT sample.image_url
                    FROM face_sample sample
                    WHERE sample.face_profile_id = fp.id
                      AND sample.is_accepted = true
                    ORDER BY sample.captured_at DESC NULLS LAST, sample.id DESC
                    LIMIT 1
                ) fs ON true
                WHERE COALESCE(brs.student_id, brs.id) = ?
                  AND brs.roster_status = 'ACTIVE'
                ORDER BY brs.updated_at DESC NULLS LAST
                LIMIT 1
                """,
                (rs, rowNum) -> toChildProfile(rs.getObject("student_id", UUID.class), rs),
                studentId);
    }

    @Transactional(readOnly = true)
    public List<ChildProfileResponse> getLinkedChildren(UUID parentId) {
        return jdbcTemplate.query("""
                SELECT COALESCE(brs.student_id, brs.id) AS student_id,
                       COALESCE(brs.full_name_masked, 'Student ' || brs.row_number) AS full_name,
                       NULL::date AS date_of_birth,
                       brs.class_name,
                       sch.name AS school_name,
                       COALESCE(brs.profile_image_url, fs.image_url) AS profile_image_url,
                       brs.profile_image_document_metadata_id,
                       fp.status AS face_status,
                       fp.updated_at AS face_enrolled_at
                FROM parent.parent_child_links pcl
                JOIN booking_roster_students brs ON COALESCE(brs.student_id, brs.id) = pcl.student_id
                JOIN schools sch ON sch.id = brs.school_id
                LEFT JOIN face_profile fp ON fp.student_id = COALESCE(brs.student_id, brs.id)
                LEFT JOIN LATERAL (
                    SELECT sample.image_url
                    FROM face_sample sample
                    WHERE sample.face_profile_id = fp.id
                      AND sample.is_accepted = true
                    ORDER BY sample.captured_at DESC NULLS LAST, sample.id DESC
                    LIMIT 1
                ) fs ON true
                WHERE pcl.parent_user_id = ?
                  AND pcl.link_status = 'ACTIVE'
                  AND brs.roster_status = 'ACTIVE'
                ORDER BY brs.full_name_masked ASC, brs.updated_at DESC NULLS LAST
                """,
                (rs, rowNum) -> toChildProfile(rs.getObject("student_id", UUID.class), rs),
                parentId);
    }

    private ChildProfileResponse toChildProfile(UUID studentId, ResultSet rs) throws SQLException {
        String rawImageUrl = rs.getString("profile_image_url");
        UUID imageDocumentId = rs.getObject("profile_image_document_metadata_id", UUID.class);
        return new ChildProfileResponse(
                studentId,
                rs.getString("full_name"),
                displayName(rs.getString("full_name")),
                rs.getDate("date_of_birth") == null ? null : rs.getDate("date_of_birth").toLocalDate(),
                rs.getString("class_name"),
                rs.getString("school_name"),
                rs.getString("class_name"),
                viewableImageUrl(imageDocumentId, rawImageUrl),
                null,
                null,
                new ChildProfileResponse.FaceEnrollment(
                        rs.getString("face_status") == null ? "NOT_ENROLLED" : rs.getString("face_status"),
                        rs.getTimestamp("face_enrolled_at") == null ? null : rs.getTimestamp("face_enrolled_at").toInstant()),
                Map.of(),
                consentSummary(studentId));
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
    public ConsentResponse revokeFaceConsent(UUID parentId, UUID studentId, UpdateConsentRequest request) {
        return revokeConsent(parentId, studentId, "FACE_ATTENDANCE", request);
    }

    @Transactional
    public ConsentResponse revokeConsent(
            UUID parentId,
            UUID studentId,
            String requestedConsentType,
            UpdateConsentRequest request) {
        assertActiveLink(parentId, studentId);
        if (!"REVOKE".equalsIgnoreCase(request.action())) {
            throw new AppException("PAR-007", "Parents can only request consent revoke in app", HttpStatus.BAD_REQUEST);
        }

        String consentType = normalizeConsentType(requestedConsentType);
        UUID schoolId = schoolIdForStudent(studentId);
        Instant revokedAt = Instant.now();
        jdbcTemplate.update("""
                INSERT INTO parent.child_consents
                    (id, student_id, school_id, consent_type, status, revoked_by, revoked_reason, revoked_at, created_at, updated_at)
                VALUES (?, ?, ?, ?, 'REVOKED', ?, ?, ?, now(), now())
                ON CONFLICT (student_id, consent_type) DO UPDATE SET
                    status = 'REVOKED',
                    revoked_by = EXCLUDED.revoked_by,
                    revoked_reason = EXCLUDED.revoked_reason,
                    revoked_at = EXCLUDED.revoked_at,
                    updated_at = now()
                """,
                UUID.randomUUID(),
                studentId,
                schoolId,
                consentType,
                parentId,
                request.reason().trim(),
                Timestamp.from(revokedAt));

        if ("FACE_ATTENDANCE".equals(consentType)) {
            jdbcTemplate.update("""
                    UPDATE face_profile
                    SET status = 'REVOKED', updated_at = now()
                    WHERE student_id = ?
                    """,
                    studentId);
            jdbcTemplate.update("""
                    UPDATE face_embedding fe
                    SET status = 'REVOKED'
                    FROM face_profile fp
                    WHERE fp.id = fe.face_profile_id
                      AND fp.student_id = ?
                      AND fe.status = 'ACTIVE'
                    """,
                    studentId);
        }

        String eventType = "CONSENT_" + consentType + "_REVOKED";
        Map<String, Object> payload = Map.of(
                "studentId", studentId,
                "schoolId", schoolId,
                "consentType", consentType,
                "revokedBy", parentId,
                "revokedAt", revokedAt,
                "reason", request.reason().trim());
        kafkaEventPublisher.publishConsentEvent(eventType, payload);
        writeOutbox(eventType, "STUDENT", studentId, payload);
        writeParentAudit(parentId, studentId, eventType, request.reason().trim(), payload);

        return new ConsentResponse(studentId, consentType, "REVOKED", revokedAt);
    }

    private String normalizeConsentType(String consentType) {
        String normalized = consentType == null ? "" : consentType.trim().toUpperCase(Locale.ROOT);
        return switch (normalized) {
            case "FACE", "FACE_ATTENDANCE" -> "FACE_ATTENDANCE";
            case "MEDIA", "MEDIA_AND_LIVESTREAM" -> "MEDIA_AND_LIVESTREAM";
            case "TRACKER", "INDIVIDUAL_TRACKER" -> "INDIVIDUAL_TRACKER";
            default -> throw new AppException("PAR-009", "Unsupported consent type", HttpStatus.BAD_REQUEST);
        };
    }

    @Transactional
    public ParentFaceSampleResponse submitFaceSample(
            UUID parentId,
            UUID studentId,
            ParentFaceSampleRequest request) {
        assertActiveLink(parentId, studentId);
        ensureFaceConsentForEnrollment(parentId, studentId);

        UUID schoolId = schoolIdForStudent(studentId);
        FaceEnrollmentResponse enrollment = faceVectorService.enroll(parentId, new FaceEnrollmentRequest(
                studentId,
                schoolId,
                null,
                request.imageUrl(),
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

        UUID submissionId = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO parent.face_sample_submissions
                    (id, parent_user_id, student_id, image_url, captured_at, status, face_profile_id, face_sample_id, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, 'ENROLLING', ?, ?, now(), now())
                """,
                submissionId,
                parentId,
                studentId,
                request.imageUrl(),
                request.capturedAt() == null ? null : Timestamp.from(request.capturedAt()),
                enrollment.profileId(),
                enrollment.sampleId());

        return new ParentFaceSampleResponse(
                submissionId,
                studentId,
                enrollment.profileId(),
                enrollment.sampleId(),
                "ENROLLING");
    }

    @Transactional
    public ParentFaceSampleResponse uploadFaceSample(
            UUID parentId,
            UUID studentId,
            MultipartFile file,
            Instant capturedAt) {
        assertActiveLink(parentId, studentId);
        ensureFaceConsentForEnrollment(parentId, studentId);

        UUID schoolId = schoolIdForStudent(studentId);
        FaceEnrollmentResponse enrollment = faceVectorService.enrollWithImage(
                parentId,
                studentId,
                schoolId,
                null,
                file,
                "FRONTAL",
                null,
                null,
                null,
                true,
                capturedAt == null ? Instant.now() : capturedAt,
                null,
                "InsightFace",
                "buffalo_l",
                null,
                false);

        String imageUrl = faceSampleImageUrl(enrollment.sampleId());
        UUID submissionId = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO parent.face_sample_submissions
                    (id, parent_user_id, student_id, image_url, captured_at, status, face_profile_id, face_sample_id, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, 'ENROLLING', ?, ?, now(), now())
                """,
                submissionId,
                parentId,
                studentId,
                imageUrl,
                capturedAt == null ? Timestamp.from(Instant.now()) : Timestamp.from(capturedAt),
                enrollment.profileId(),
                enrollment.sampleId());

        return new ParentFaceSampleResponse(
                submissionId,
                studentId,
                enrollment.profileId(),
                enrollment.sampleId(),
                "ENROLLING");
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getCurrentTour(UUID parentId, UUID studentId) {
        assertActiveLink(parentId, studentId);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT b.id AS tour_id,
                       tp.name AS tour_name,
                       b.status,
                       b.desired_tour_date AS departure_date
                FROM booking_roster_students brs
                JOIN bookings b ON b.id = brs.booking_id
                LEFT JOIN tour_packages tp ON tp.id = b.tour_package_id
                WHERE brs.student_id = ?
                  AND b.status IN ('CONFIRMED', 'ONGOING')
                ORDER BY b.desired_tour_date ASC
                LIMIT 1
                """,
                studentId);
        return rows.isEmpty() ? Map.of() : rows.get(0);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getTourHistory(UUID parentId, UUID studentId, Integer year) {
        assertActiveLink(parentId, studentId);
        String yearFilter = year == null ? "" : " AND EXTRACT(YEAR FROM b.desired_tour_date) = ? ";
        Object[] args = year == null ? new Object[]{studentId} : new Object[]{studentId, year};
        return jdbcTemplate.queryForList("""
                SELECT b.id AS tour_id,
                       tp.name AS tour_name,
                       b.desired_tour_date AS date,
                       COALESCE(ar.final_status, 'PENDING') AS attendance_status,
                       0 AS media_count,
                       0 AS incident_count
                FROM booking_roster_students brs
                JOIN bookings b ON b.id = brs.booking_id
                LEFT JOIN tour_packages tp ON tp.id = b.tour_package_id
                LEFT JOIN attendance_sessions ats ON ats.tour_id = b.id
                LEFT JOIN attendance_records ar ON ar.session_id = ats.id AND ar.student_id = brs.student_id
                WHERE brs.student_id = ?
                  AND b.status IN ('COMPLETED', 'CLOSED')
                %s
                ORDER BY b.desired_tour_date DESC
                """.formatted(yearFilter),
                args);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getApprovedMedia(UUID parentId, UUID studentId, UUID tourId, int page, int size) {
        assertActiveLink(parentId, studentId);
        if (!"GRANTED".equals(consentStatus(studentId, "MEDIA_AND_LIVESTREAM"))) {
            throw new AppException("PAR-009", "Media consent is required to view child media", HttpStatus.FORBIDDEN);
        }
        int normalizedSize = Math.max(1, Math.min(100, size));
        int offset = Math.max(0, page) * normalizedSize;
        List<Map<String, Object>> media = jdbcTemplate.queryForList("""
                SELECT tm.id AS media_id,
                       concat(lower(dm.storage_provider), '://', dm.bucket_name, '/', dm.object_key) AS file_url,
                       concat(lower(dm.storage_provider), '://', dm.bucket_name, '/', dm.object_key) AS thumbnail_url,
                       tm.caption,
                       tm.captured_at AS taken_at
                FROM tour_media tm
                JOIN document_metadata dm ON dm.id = tm.document_metadata_id
                JOIN media_face_matches mfm ON mfm.media_id = tm.id
                WHERE mfm.student_id = ?
                  AND tm.status = 'APPROVED'
                  AND (?::uuid IS NULL OR tm.tour_id = ?::uuid)
                ORDER BY tm.captured_at DESC NULLS LAST, tm.created_at DESC
                LIMIT ? OFFSET ?
                """,
                studentId,
                tourId,
                tourId,
                normalizedSize,
                offset);
        Integer total = jdbcTemplate.queryForObject("""
                SELECT count(*)
                FROM tour_media tm
                JOIN media_face_matches mfm ON mfm.media_id = tm.id
                WHERE mfm.student_id = ?
                  AND tm.status = 'APPROVED'
                  AND (?::uuid IS NULL OR tm.tour_id = ?::uuid)
                """,
                Integer.class,
                studentId,
                tourId,
                tourId);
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
                SELECT COALESCE(brs.student_id, brs.id) AS id,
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
                    SELECT COALESCE(brs.student_id, brs.id) AS id,
                           COALESCE(brs.full_name_masked, 'Student ' || brs.row_number) AS full_name,
                           brs.school_id,
                           NULL::date AS date_of_birth,
                           brs.class_name AS grade
                    FROM booking_roster_students brs
                    WHERE brs.school_id = ?
                      AND COALESCE(brs.student_id, brs.id) = ?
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
                    SELECT COALESCE(brs.student_id, brs.id) AS id,
                           COALESCE(brs.full_name_masked, 'Student ' || brs.row_number) AS full_name,
                           brs.school_id,
                           NULL::date AS date_of_birth,
                           brs.class_name AS grade
                    FROM booking_roster_students brs
                    WHERE COALESCE(brs.student_id, brs.id) = ?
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
                SELECT COALESCE(brs.student_id, brs.id) AS student_id,
                       brs.student_code_hash AS student_code,
                       COALESCE(brs.full_name_masked, 'Student ' || brs.row_number) AS full_name,
                       NULL::date AS date_of_birth,
                       brs.school_id,
                       sch.name AS school_name,
                       brs.class_name,
                       EXISTS (
                           SELECT 1
                           FROM parent.parent_child_links pcl
                           WHERE pcl.parent_user_id = ?
                             AND pcl.student_id = COALESCE(brs.student_id, brs.id)
                             AND pcl.link_status = 'ACTIVE'
                       ) AS linked
                FROM booking_roster_students brs
                JOIN schools sch ON sch.id = brs.school_id
                WHERE COALESCE(brs.student_id, brs.id) = ?
                  AND brs.roster_status = 'ACTIVE'
                ORDER BY brs.updated_at DESC NULLS LAST
                LIMIT 1
                """,
                (rs, rowNum) -> new ParentStudentSearchResponse(
                        rs.getObject("student_id", UUID.class),
                        rs.getString("student_code"),
                        rs.getString("full_name"),
                        rs.getDate("date_of_birth") == null ? null : rs.getDate("date_of_birth").toLocalDate(),
                        rs.getObject("school_id", UUID.class),
                        rs.getString("school_name"),
                        rs.getString("class_name"),
                        rs.getBoolean("linked")),
                parentId,
                studentId);
        return rows.stream().findFirst();
    }

    private void assertActiveLink(UUID parentId, UUID studentId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT count(*)
                FROM parent.parent_child_links
                WHERE parent_user_id = ?
                  AND student_id = ?
                  AND link_status = 'ACTIVE'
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

    private ChildProfileResponse.ConsentSummary consentSummary(UUID studentId) {
        return new ChildProfileResponse.ConsentSummary(
                consentStatus(studentId, "FACE_ATTENDANCE"),
                consentStatus(studentId, "MEDIA_AND_LIVESTREAM"),
                consentStatus(studentId, "INDIVIDUAL_TRACKER"));
    }

    private String consentStatus(UUID studentId, String consentType) {
        List<String> statuses = jdbcTemplate.queryForList("""
                SELECT status
                FROM parent.child_consents
                WHERE student_id = ? AND consent_type = ?
                """,
                String.class,
                studentId,
                consentType);
        return statuses.isEmpty() ? "PENDING" : statuses.get(0);
    }

    private void ensureFaceConsentForEnrollment(UUID parentId, UUID studentId) {
        String status = consentStatus(studentId, "FACE_ATTENDANCE");
        if ("GRANTED".equals(status)) {
            return;
        }
        if ("REVOKED".equals(status) || "NOT_APPLICABLE".equals(status)) {
            throw new AppException("PAR-008", "Face consent is not active for this student", HttpStatus.FORBIDDEN);
        }
        UUID schoolId = schoolIdForStudent(studentId);
        jdbcTemplate.update("""
                INSERT INTO parent.child_consents
                    (id, student_id, school_id, consent_type, status, confirmed_by, confirmed_at, created_at, updated_at)
                VALUES (?, ?, ?, 'FACE_ATTENDANCE', 'GRANTED', ?, now(), now(), now())
                ON CONFLICT (student_id, consent_type) DO UPDATE SET
                    status = 'GRANTED',
                    confirmed_by = EXCLUDED.confirmed_by,
                    confirmed_at = now(),
                    revoked_by = NULL,
                    revoked_reason = NULL,
                    revoked_at = NULL,
                    updated_at = now()
                WHERE parent.child_consents.status IN ('PENDING', 'GRANTED')
                """,
                UUID.randomUUID(),
                studentId,
                schoolId,
                parentId);
    }

    private String faceSampleImageUrl(UUID sampleId) {
        try {
            return jdbcTemplate.queryForObject("SELECT image_url FROM face_sample WHERE id = ?", String.class, sampleId);
        } catch (EmptyResultDataAccessException exception) {
            throw new AppException("PAR-012", "Face sample image not found", HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    private UUID tryParseUuid(String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException exception) {
            return null;
        }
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
        jdbcTemplate.update("""
                INSERT INTO parent.audit_events
                    (id, parent_user_id, student_id, action, reason, payload, created_at)
                VALUES (?, ?, ?, ?, ?, ?::jsonb, now())
                """,
                UUID.randomUUID(),
                parentId,
                studentId,
                action,
                reason,
                toJson(payload));
    }

    private void writeOutbox(String eventType, String aggregateType, UUID aggregateId, Object payload) {
        jdbcTemplate.update("""
                INSERT INTO elasticsearch_sync_outbox
                    (id, event_type, aggregate_type, aggregate_id, payload, sync_status, retry_count, created_at)
                VALUES (?, ?, ?, ?, ?::jsonb, 'PENDING', 0, now())
                """,
                UUID.randomUUID(),
                eventType,
                aggregateType,
                aggregateId,
                toJson(payload));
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
