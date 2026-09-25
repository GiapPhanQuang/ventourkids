package com.ventourkids.features.parent.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.event.MedicalNoteChangedEvent;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.features.authorization.FaceConsentAttestations;
import com.ventourkids.features.authorization.dto.AuthorizationRecordResponse;
import com.ventourkids.features.authorization.service.AuthorizationRecordService;
import com.ventourkids.features.facevector.dto.FaceEnrollmentRequest;
import com.ventourkids.features.facevector.dto.FaceEnrollmentResponse;
import com.ventourkids.features.facevector.dto.FaceImageUploadResponse;
import com.ventourkids.features.facevector.dto.FaceSearchRequest;
import com.ventourkids.features.facevector.dto.FaceSearchResult;
import com.ventourkids.features.facevector.service.FaceVectorService;
import com.ventourkids.features.parent.dto.ChildProfileResponse;
import com.ventourkids.features.parent.dto.LinkChildDetailsRequest;
import com.ventourkids.features.parent.dto.LinkChildResponse;
import com.ventourkids.features.parent.dto.ParentFaceSampleRequest;
import com.ventourkids.features.parent.dto.ParentFaceSampleResponse;
import com.ventourkids.features.parent.dto.ParentFaceAuthorizationRequest;
import com.ventourkids.features.parent.dto.ParentTripConsentRequest;
import com.ventourkids.features.parent.dto.ParentTripLinkOtpResponse;
import com.ventourkids.features.parent.dto.ParentLinkPrerequisiteResponse;
import com.ventourkids.features.parent.dto.ParentStudentSearchResponse;
import com.ventourkids.features.parent.dto.UpsertParentMedicalNoteRequest;
import com.ventourkids.features.parent.repository.ParentChildJdbcRepository;
import com.ventourkids.features.parent.repository.ParentChildJdbcRepository.ChildProfileRawRow;
import com.ventourkids.features.parent.repository.ParentChildJdbcRepository.ExistingLinkRow;
import com.ventourkids.features.parent.repository.ParentChildJdbcRepository.ParentContextRow;
import com.ventourkids.features.parent.repository.ParentChildJdbcRepository.ParentLinkPrerequisiteRow;
import com.ventourkids.features.parent.repository.ParentChildJdbcRepository.ParentTripCandidateRow;
import com.ventourkids.features.parent.repository.ParentChildJdbcRepository.SchoolRow;
import com.ventourkids.features.parent.repository.ParentChildJdbcRepository.StudentRow;
import com.ventourkids.features.parent.repository.ParentChildJdbcRepository.TripLinkAccessRow;
import com.ventourkids.features.search.dto.StudentImageSearchResponse;
import com.ventourkids.features.search.service.StudentImageSearchService;
import com.ventourkids.features.media.service.MediaStorageService;
import com.ventourkids.features.retention.service.MediaRetentionStatusService;
import com.ventourkids.features.roster.service.AesStringConverter;
import com.ventourkids.features.roster.service.RosterStudentMedicalService;
import com.ventourkids.features.roster.service.StudentIdentityService;
import com.ventourkids.features.tracking.service.CheckpointProgressService;
import com.ventourkids.integration.kafka.KafkaEventPublisher;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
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

    private final ParentChildJdbcRepository parentChildJdbcRepository;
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
    private final RosterStudentMedicalService rosterStudentMedicalService;
    private final ApplicationEventPublisher eventPublisher;
    private final AesStringConverter aesStringConverter = new AesStringConverter();

    public ParentChildService(
            ParentChildJdbcRepository parentChildJdbcRepository,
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
            BookingRosterStudentRepository bookingRosterStudentRepository,
            RosterStudentMedicalService rosterStudentMedicalService,
            ApplicationEventPublisher eventPublisher) {
        this.parentChildJdbcRepository = parentChildJdbcRepository;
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
        this.rosterStudentMedicalService = rosterStudentMedicalService;
        this.eventPublisher = eventPublisher;
    }

    @Transactional(readOnly = true)
    public ParentLinkPrerequisiteResponse getLinkPrerequisites(UUID parentId) {
        Optional<ParentLinkPrerequisiteRow> row = parentChildJdbcRepository.findLinkPrerequisites(parentId);
        if (row.isEmpty()) {
            return new ParentLinkPrerequisiteResponse(false, false,
                    "Tài khoản chưa có hồ sơ. Vui lòng cập nhật hồ sơ trước khi liên kết học sinh.");
        }
        ParentLinkPrerequisiteRow prereq = row.get();
        String message = null;
        if (!prereq.hasParentProfile()) {
            message = "Tài khoản chưa có hồ sơ phụ huynh. Vui lòng cập nhật hồ sơ trước khi liên kết học sinh.";
        } else if (!prereq.hasEmail()) {
            message = "Tài khoản chưa có email. Vui lòng cập nhật email trong hồ sơ trước khi liên kết học sinh.";
        }
        return new ParentLinkPrerequisiteResponse(prereq.hasParentProfile(), prereq.hasEmail(), message);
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
        StringBuilder where = new StringBuilder("WHERE brs.parent_email_hash = ?");
        whereArgs.add(parent.emailHash());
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

        return parentChildJdbcRepository.searchChildrenAvailableForLinking(where.toString(), args);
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
        for (UUID sid : studentIds) {
            studentSearchRow(parentId, sid).ifPresent(results::add);
        }
        return results;
    }

    private LinkChildResponse createActiveLink(
            UUID parentId,
            StudentRow student,
            SchoolRow school,
            LinkChildDetailsRequest details,
            String eventType,
            Map<String, Object> metadata) {
        Optional<ExistingLinkRow> existingLink = parentChildJdbcRepository.findParentChildLink(parentId, student.id());
        if (existingLink.isPresent() && "ACTIVE".equals(existingLink.get().status())) {
            if (details != null) {
                parentChildJdbcRepository.updateActiveChildLinkDetails(
                        existingLink.get().id(),
                        safeTrim(details.guardianName()),
                        safeTrim(details.relationship()),
                        safeTrim(details.phone()),
                        safeTrim(details.note()));
            }
            publishLinkEvent(existingLink.get().id(), parentId, student.id(), school.id(), eventType, metadata);
            return new LinkChildResponse(existingLink.get().id(), student.id(), student.fullName(), school.name(), student.grade(), "ACTIVE");
        }

        Integer activeParentCount = parentChildJdbcRepository.countActiveParentsForStudent(student.id());
        if (activeParentCount != null && activeParentCount >= MAX_ACTIVE_PARENTS_PER_STUDENT) {
            throw new AppException("PAR-004", "Student already has the maximum number of linked parents", HttpStatus.UNPROCESSABLE_ENTITY);
        }

        UUID linkId = existingLink.map(ExistingLinkRow::id).orElseGet(UUID::randomUUID);
        if (existingLink.isPresent()) {
            parentChildJdbcRepository.reactivateChildLink(
                    linkId,
                    school.id(),
                    details == null ? null : safeTrim(details.guardianName()),
                    details == null ? null : safeTrim(details.relationship()),
                    details == null ? null : safeTrim(details.phone()),
                    details == null ? null : safeTrim(details.note()));
        } else {
            try {
                parentChildJdbcRepository.insertChildLink(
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

    private record ParentContext(UUID accountId, UUID profileId, String email, String emailHash) {
    }

    @Transactional(readOnly = true)
    public ChildProfileResponse getChildProfile(UUID parentId, UUID rosterStudentId) {
        TripLinkAccessRow access = assertActiveTripLink(parentId, rosterStudentId);
        String faceStatusExpression = faceStatusExpression(
                parentChildJdbcRepository.hasTable("public", "face_enrollment_capture"));
        Optional<ChildProfileRawRow> row = parentChildJdbcRepository.findChildProfileByLinkId(
                access.linkId(), faceStatusExpression);
        if (row.isEmpty()) {
            throw new AppException("PAR-007", "Child profile not found", HttpStatus.NOT_FOUND);
        }
        return toChildProfile(row.get());
    }

    /**
     * Adds or updates the parent's medical note and danger level on
     * {@code roster_student_medical}. The note is {@code food_allergies_encrypted}.
     * Requires an ACTIVE, non-expired trip link (same gate as {@link #getChildProfile}).
     * Diet on the same row is left unchanged.
     */
    @Transactional
    public ChildProfileResponse upsertMedicalNote(
            UUID parentId, UUID rosterStudentId, UpsertParentMedicalNoteRequest request) {
        TripLinkAccessRow access = assertActiveTripLink(parentId, rosterStudentId);
        String note = request == null || request.note() == null || request.note().isBlank()
                ? null : request.note().trim();
        String severity = request == null ? null : request.severity();
        BookingRosterStudent student = bookingRosterStudentRepository.findById(access.rosterStudentId())
                .orElseThrow(() -> new AppException("ROSTER_STUDENT_NOT_FOUND",
                        "Roster student not found", HttpStatus.NOT_FOUND));
        rosterStudentMedicalService.upsertParentMedicalNote(
                access.rosterStudentId(), note, severity, parentId);
        eventPublisher.publishEvent(new MedicalNoteChangedEvent(
                access.rosterStudentId(),
                student.getOperationPlanId(),
                student.getFullNameMasked(),
                parentId,
                "PARENT"));
        return getChildProfile(parentId, rosterStudentId);
    }

    @Transactional(readOnly = true)
    public List<ChildProfileResponse> getLinkedChildren(UUID parentId) {
        ParentContext parent = parentContext(parentId, false);
        String faceStatusExpression = faceStatusExpression(
                parentChildJdbcRepository.hasTable("public", "face_enrollment_capture"));
        List<ChildProfileRawRow> rows = parentChildJdbcRepository.findLinkedChildren(
                parent.profileId(), parent.accountId(), faceStatusExpression);
        return rows.stream().map(this::toChildProfile).toList();
    }

    private ChildProfileResponse toChildProfile(ChildProfileRawRow row) {
        String fullName = firstText(
                decryptRosterValue(row.fullNameEncrypted()),
                row.maskedFullName(),
                "Học sinh");
        LocalDate dateOfBirth = parseRosterDate(decryptRosterValue(row.dateOfBirthEncrypted()));
        String medicalNote = decryptRosterValue(row.notesEncrypted());
        return new ChildProfileResponse(
                row.rosterStudentId(),
                row.studentId(),
                row.operationPlanId(),
                row.bookingId(),
                row.tourName(),
                row.plannedDate(),
                row.tripLinkStatus(),
                row.tripLinkExpiresAt(),
                fullName,
                displayName(fullName),
                dateOfBirth,
                row.className(),
                row.schoolName(),
                row.className(),
                viewableImageUrl(row.profileImageDocumentMetadataId(), row.profileImageUrl()),
                null,
                medicalNote,
                row.medicalSeverity() == null || row.medicalSeverity().isBlank()
                        ? "NONE" : row.medicalSeverity(),
                new ChildProfileResponse.FaceEnrollment(
                    row.faceStatus() == null ? "NOT_ENROLLED" : row.faceStatus(),
                    row.faceEnrolledAt()),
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
        if (!StringUtils.hasText(request.otpCode())) {
            throw new AppException(
                    "PAR_FACE_AUTHZ_OTP_REQUIRED",
                    "Consent OTP is required to change face attendance authorization",
                    HttpStatus.BAD_REQUEST);
        }
        TripLinkAccessRow access = assertActiveTripLink(parentId, rosterStudentId);
        if (!request.operationPlanId().equals(access.operationPlanId())) {
            throw new AppException("PAR-FACE-AUTHZ-002",
                    "Parent trip link does not match the requested operation plan",
                    HttpStatus.FORBIDDEN);
        }
        parentTripLinkService.verifyConsentOtp(
                parentId, request.operationPlanId(), access.rosterStudentId(), request.otpCode());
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
        TripLinkAccessRow access = assertActiveTripLink(parentId, rosterStudentId);
        if (!request.operationPlanId().equals(access.operationPlanId())) {
            throw new AppException("PAR-CONSENT-PLAN", "Parent trip link does not match plan", HttpStatus.FORBIDDEN);
        }
        if (!Boolean.TRUE.equals(request.acceptedMandatoryTerms())) {
            throw new AppException("CONSENT_TERMS_REQUIRED",
                    "Mandatory tour terms (GPS, media) must be accepted", HttpStatus.BAD_REQUEST);
        }
        if (request.scopes() == null || !request.scopes().containsKey("FACE_ATTENDANCE") || request.scopes().size() != 1) {
            throw new AppException("CONSENT_SCOPES_INVALID",
                    "Only FACE_ATTENDANCE opt-in consent is required", HttpStatus.BAD_REQUEST);
        }
        boolean faceAuthorized = Boolean.TRUE.equals(request.scopes().get("FACE_ATTENDANCE"));
        FaceConsentAttestations.requireWhenGrantingFace(
                faceAuthorized,
                request.attestedLegalGuardian(),
                request.attestedReadFaceNotice(),
                request.attestedChildAssentIfAge7Plus());
        parentTripLinkService.verifyConsentOtp(parentId, request.operationPlanId(), access.rosterStudentId(), request.otpCode());
        Map<String, Object> proof = new java.util.LinkedHashMap<>();
        proof.put("acceptedMandatoryTerms", true);
        FaceConsentAttestations.putProof(
                proof,
                faceAuthorized,
                request.attestedLegalGuardian(),
                request.attestedReadFaceNotice(),
                request.attestedChildAssentIfAge7Plus());
        return authorizationRecordService.recordParentTripConsents(request.operationPlanId(), access.rosterStudentId(),
                parentId, request.noticeVersion(), request.scopes(), proof);
    }

    @Transactional(readOnly = true)
    public ParentTripLinkOtpResponse sendTripConsentOtp(UUID parentId, UUID rosterStudentId, UUID operationPlanId) {
        TripLinkAccessRow access = assertActiveTripLink(parentId, rosterStudentId);
        if (!operationPlanId.equals(access.operationPlanId())) {
            throw new AppException("PAR-CONSENT-PLAN", "Parent trip link does not match plan", HttpStatus.FORBIDDEN);
        }
        return parentTripLinkService.sendConsentOtp(parentId, operationPlanId, access.rosterStudentId());
    }

    @Transactional(readOnly = true)
    public List<AuthorizationRecordResponse> getTripConsents(UUID parentId, UUID rosterStudentId, UUID operationPlanId) {
        TripLinkAccessRow access = assertActiveTripLink(parentId, rosterStudentId);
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
        TripLinkAccessRow access = assertActiveTripLink(parentId, rosterStudentId);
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

        parentChildJdbcRepository.insertFaceSampleSubmission(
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
        TripLinkAccessRow access = assertActiveTripLink(parentId, rosterStudentId);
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

        parentChildJdbcRepository.insertFaceSampleSubmission(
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
        final TripLinkAccessRow access;
        try {
            access = tourId == null
                    ? assertActiveTripLink(parentId, rosterStudentId)
                    : assertActiveTripLinkForTour(parentId, rosterStudentId, tourId);
        } catch (AppException ex) {
            return Map.of();
        }
        List<Map<String, Object>> rows = parentChildJdbcRepository.findCurrentTourForLink(access.linkId());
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
            }
        }
        return tour;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> listChildTours(UUID parentId, UUID rosterStudentId, Integer year) {
        ParentContext parent = parentContext(parentId, false);
        assertParentLinkedToStudent(parent.profileId(), rosterStudentId);

        List<Map<String, Object>> rows = parentChildJdbcRepository.listChildTours(
                parent.profileId(), rosterStudentId, year);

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
                }
                past.add(tour);
            } else if ("live".equals(bucket)) {
                live.add(tour);
            } else {
                upcoming.add(tour);
            }
        }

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
        List<Map<String, Object>> rows = parentChildJdbcRepository.getTourHistory(
                parent.profileId(), rosterStudentId, year, attendanceStudentColumn);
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
        TripLinkAccessRow access = assertTripLinkForMediaAccess(parentId, rosterStudentId);
        UUID studentId = access.studentId();
        String normalizedStudentName = StringUtils.hasText(studentName)
                ? studentName.trim().toLowerCase(Locale.ROOT)
                : null;
        int normalizedSize = Math.max(1, Math.min(100, size));
        int offset = Math.max(0, page) * normalizedSize;
        int mediaRetentionDays = mediaRetentionStatusService.mediaRetentionDays();
        List<Map<String, Object>> mediaRows = parentChildJdbcRepository.findApprovedMedia(
                studentId,
                normalizedStudentName,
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
        Integer total = parentChildJdbcRepository.countApprovedMedia(
                studentId,
                normalizedStudentName,
                tourId,
                access.parentProfileId(),
                access.rosterStudentId(),
                mediaRetentionDays);
        return Map.of("total", total == null ? 0 : total, "media", media);
    }

    private SchoolRow findSchool(String schoolCode) {
        return parentChildJdbcRepository.findSchoolByCode(schoolCode.trim())
                .orElseThrow(() -> new AppException("PAR-001", "School not found", HttpStatus.NOT_FOUND));
    }

    private StudentRow findVerifiedStudent(UUID schoolId, String studentCode, String fullName, LocalDate dateOfBirth) {
        List<StudentRow> candidates = parentChildJdbcRepository.findVerifiedStudentsByCode(schoolId, studentCode.trim());
        String expectedName = normalizeName(fullName);
        return candidates.stream()
                .filter(candidate -> expectedName.equals(normalizeName(candidate.fullName())))
                .findFirst()
                .orElseThrow(() -> new AppException("PAR-002", "Student not found", HttpStatus.NOT_FOUND));
    }

    private StudentRow findStudentById(UUID schoolId, UUID studentId) {
        return parentChildJdbcRepository.findStudentByIdAndSchool(schoolId, studentId)
                .orElseThrow(() -> new AppException("PAR-002", "Student not found", HttpStatus.NOT_FOUND));
    }

    private StudentRow findStudentById(UUID studentId) {
        return parentChildJdbcRepository.findStudentById(studentId)
                .orElseThrow(() -> new AppException("PAR-002", "Student not found", HttpStatus.NOT_FOUND));
    }

    private Optional<ParentStudentSearchResponse> studentSearchRow(UUID parentId, UUID studentId) {
        return parentChildJdbcRepository.findStudentSearchRow(parentId, studentId);
    }

    private ParentContext parentContext(UUID accountId, boolean requireEmailHash) {
        Optional<ParentContextRow> row = parentChildJdbcRepository.findParentContext(accountId);
        if (row.isEmpty()) {
            throw new AppException("PAR-014", "Parent profile not found for account", HttpStatus.FORBIDDEN);
        }
        ParentContextRow ctx = row.get();
        String emailHash = studentIdentityService.emailLookupHash(ctx.email());
        ParentContext parent = new ParentContext(accountId, ctx.parentProfileId(), ctx.email(), emailHash);
        if (requireEmailHash && !StringUtils.hasText(parent.emailHash())) {
            throw new AppException("PAR-013", "Parent account email is required for trip linking", HttpStatus.FORBIDDEN);
        }
        return parent;
    }

    private ParentTripCandidateRow findLinkableTripCandidate(UUID parentId, UUID operationPlanId, UUID rosterStudentId) {
        ParentContext parent = parentContext(parentId, true);
        return parentChildJdbcRepository.findLinkableTripCandidate(parent.emailHash(), operationPlanId, rosterStudentId)
                .orElseThrow(() -> new AppException("PAR-015", "No linkable trip matches this parent email", HttpStatus.FORBIDDEN));
    }

    private Optional<ExistingLinkRow> findParentTripLink(UUID parentProfileId, UUID operationPlanId, UUID rosterStudentId) {
        return parentChildJdbcRepository.findParentTripLink(parentProfileId, operationPlanId, rosterStudentId);
    }

    private TripLinkAccessRow assertActiveTripLink(UUID parentId, UUID rosterStudentId) {
        ParentContext parent = parentContext(parentId, false);
        return parentChildJdbcRepository.findActiveTripLink(parent.profileId(), rosterStudentId)
                .orElseThrow(() -> new AppException("PAR-005", "Parent is not linked to this trip", HttpStatus.FORBIDDEN));
    }

    private TripLinkAccessRow assertActiveTripLinkForTour(UUID parentId, UUID rosterStudentId, UUID tourId) {
        ParentContext parent = parentContext(parentId, false);
        return parentChildJdbcRepository.findActiveTripLinkForTour(parent.profileId(), rosterStudentId, tourId)
                .orElseThrow(() -> new AppException("PAR-005", "Parent is not linked to this trip", HttpStatus.FORBIDDEN));
    }

    private void assertParentLinkedToStudent(UUID parentProfileId, UUID rosterStudentId) {
        Integer count = parentChildJdbcRepository.countActiveTripLinksForStudent(parentProfileId, rosterStudentId);
        if (count == null || count == 0) {
            throw new AppException("PAR-005", "Parent is not linked to this student", HttpStatus.FORBIDDEN);
        }
    }

    private TripLinkAccessRow assertTripLinkForMediaAccess(UUID parentId, UUID rosterStudentId) {
        ParentContext parent = parentContext(parentId, false);
        int mediaRetentionDays = mediaRetentionStatusService.mediaRetentionDays();
        return parentChildJdbcRepository.findTripLinkForMediaAccess(parent.profileId(), rosterStudentId, mediaRetentionDays)
                .orElseThrow(() -> new AppException("PAR-005", "Parent is not linked to this trip", HttpStatus.FORBIDDEN));
    }

    private void assertActiveLink(UUID parentId, UUID studentId) {
        Integer count = parentChildJdbcRepository.countActiveChildLink(parentId, studentId);
        if (count == null || count == 0) {
            throw new AppException("PAR-005", "Parent is not linked to this student", HttpStatus.FORBIDDEN);
        }
    }

    private String schoolNameForId(UUID schoolId) {
        return parentChildJdbcRepository.findSchoolNameById(schoolId)
                .orElseThrow(() -> new AppException("PAR-001", "School not found", HttpStatus.NOT_FOUND));
    }

    private String safeTrim(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private UUID schoolIdForStudent(UUID studentId) {
        return parentChildJdbcRepository.findSchoolIdForStudent(studentId)
                .orElseThrow(() -> new AppException("PAR-006", "Student not found", HttpStatus.NOT_FOUND));
    }

    private UUID tryParseUuid(String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private String attendanceRecordStudentColumn() {
        return parentChildJdbcRepository.hasColumn("public", "attendance_records", "roster_student_id")
                ? "roster_student_id"
                : "student_id";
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
        parentChildJdbcRepository.insertAuditLog(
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
}
