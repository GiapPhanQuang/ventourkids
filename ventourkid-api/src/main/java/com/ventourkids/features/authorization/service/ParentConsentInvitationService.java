package com.ventourkids.features.authorization.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.common.util.HashUtils;
import com.ventourkids.features.authorization.FaceConsentAttestations;
import com.ventourkids.features.authorization.FaceConsentNoticeCopy;
import com.ventourkids.features.authorization.dto.AuthorizationRecordResponse;
import com.ventourkids.features.authorization.dto.ConsentPackageRequest;
import com.ventourkids.features.authorization.dto.FaceEnrollmentReminderSchedule;
import com.ventourkids.features.authorization.dto.PublicConsentSubmitRequest;
import com.ventourkids.features.authorization.entity.AuthorizationScope;
import com.ventourkids.features.authorization.event.ConsentDeliveryRequestedEvent;
import com.ventourkids.features.authorization.repository.AuthorizationRecordRepository;
import com.ventourkids.features.authorization.repository.ConsentJdbcRepository;
import com.ventourkids.features.authorization.repository.ConsentJdbcRepository.ConsentLinkRow;
import com.ventourkids.features.authorization.repository.ConsentJdbcRepository.PublicConsentLinkRow;
import com.ventourkids.features.identity.config.AuthProperties;
import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.entity.RosterStatus;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.integration.email.EmailClient;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

@Service
public class ParentConsentInvitationService {
    private static final Logger log = LoggerFactory.getLogger(ParentConsentInvitationService.class);
    private static final String PARENT_EMAIL_REGEX = "^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$";
    private static final String OTP_PREFIX = "public-consent:otp:";
    private static final String ATTEMPT_PREFIX = "public-consent:attempt:";
    private static final Set<String> OPT_IN_SCOPES = Set.of("FACE_ATTENDANCE");
    static final String DEFAULT_MANDATORY_TOUR_TERMS =
            "Tham gia chuyến đi đồng nghĩa với việc chấp nhận xử lý các dữ liệu vận hành bắt buộc sau:\n"
                    + "1) Định vị GPS từ điện thoại hướng dẫn viên đang cầm máy. Đây không phải vị trí xe hay từng học sinh; tín hiệu có thể mất khi hết pin, mất mạng, hoặc HDV rời xe.\n"
                    + "2) Chụp, lưu ảnh và video nội bộ phục vụ phụ huynh, nhà trường và đội vận hành — không dùng cho quảng cáo công khai.\n"
                    + "Đây là điều kiện tham gia dịch vụ, không phải lựa chọn riêng.";

    private final OperationPlanRepository planRepository;
    private final BookingRosterStudentRepository studentRepository;
    private final AuthorizationRecordService authorizationService;
    private final ConsentJdbcRepository consentRepository;
    private final ObjectMapper objectMapper;
    private final StringRedisTemplate redis;
    private final AuthProperties authProperties;
    private final EmailClient emailClient;
    private final ApplicationEventPublisher eventPublisher;
    private final SecureRandom random = new SecureRandom();
    private final ConsentConfigurationService consentConfigurationService;
    private final FaceConsentDeadlinePolicy consentDeadlinePolicy;
    private final ConsentGateService consentGateService;
    private final AuthorizationRecordRepository authorizationRecordRepository;
    private final Executor consentDispatchExecutor;
    private final TransactionTemplate transactionTemplate;

    public ParentConsentInvitationService(OperationPlanRepository planRepository,
            BookingRosterStudentRepository studentRepository, AuthorizationRecordService authorizationService,
            ConsentJdbcRepository consentRepository, ObjectMapper objectMapper, StringRedisTemplate redis, AuthProperties authProperties,
             EmailClient emailClient, ApplicationEventPublisher eventPublisher,
            ConsentConfigurationService consentConfigurationService,
            FaceConsentDeadlinePolicy consentDeadlinePolicy,
            ConsentGateService consentGateService,
            AuthorizationRecordRepository authorizationRecordRepository,
            @Qualifier("consentDispatchExecutor") Executor consentDispatchExecutor,
            PlatformTransactionManager transactionManager) {
        this.planRepository = planRepository; this.studentRepository = studentRepository;
        this.authorizationService = authorizationService; this.consentRepository = consentRepository; this.objectMapper = objectMapper;
        this.redis = redis; this.authProperties = authProperties;
        this.emailClient = emailClient; this.eventPublisher = eventPublisher;
        this.consentConfigurationService = consentConfigurationService;
        this.consentDeadlinePolicy = consentDeadlinePolicy;
        this.consentGateService = consentGateService;
        this.authorizationRecordRepository = authorizationRecordRepository;
        this.consentDispatchExecutor = consentDispatchExecutor;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    public Map<String, Object> createAndDispatch(UUID planId, ConsentPackageRequest request) {
        PreparedDispatch work = transactionTemplate.execute(status -> prepareDispatch(planId, request));
        if (work == null) {
            throw new IllegalStateException("Consent dispatch preparation returned no work");
        }
        try {
            consentDispatchExecutor.execute(() -> dispatchPrepared(work));
        } catch (RejectedExecutionException exception) {
            throw new AppException(
                    "CONSENT_DISPATCH_BUSY",
                    "Hệ thống đang bận gửi gói đồng thuận. Vui lòng thử lại.",
                    HttpStatus.SERVICE_UNAVAILABLE);
        }
        return work.result();
    }

    private PreparedDispatch prepareDispatch(UUID planId, ConsentPackageRequest request) {
        OperationPlan plan = requirePlan(planId);
        if (plan.getRosterLockedAt() == null) throw new AppException("CONSENT_ROSTER_NOT_LOCKED", "Roster must be locked before sending consent", HttpStatus.CONFLICT);
        validateOptInScopes(request.scopeDescriptions().keySet());
        List<FaceEnrollmentReminderSchedule> faceEnrollmentReminders = consentDeadlinePolicy
                .resolveReminderSchedule(request.faceEnrollmentReminders(), request.faceEnrollmentReminderDays());
        List<Integer> faceEnrollmentReminderDays = faceEnrollmentReminders.stream()
                .map(FaceEnrollmentReminderSchedule::daysBefore).toList();
        Instant deadlineAt = request.deadlineAt() != null
                ? request.deadlineAt()
                : consentDeadlinePolicy.defaultDeadline(plan.getPlannedDate(), faceEnrollmentReminders, true);
        consentDeadlinePolicy.validateDeadline(plan.getPlannedDate(), deadlineAt, faceEnrollmentReminderDays);
        List<BookingRosterStudent> activeStudents = studentRepository.findByOperationPlan_IdAndRosterStatus(planId, RosterStatus.ACTIVE);
        Set<UUID> requestedIds = request.rosterStudentIds();
        List<BookingRosterStudent> students = activeStudents.stream()
                .filter(student -> requestedIds.contains(student.getId()))
                .toList();
        if (students.size() != requestedIds.size()) {
            throw new AppException("CONSENT_RECIPIENTS_INVALID",
                    "One or more selected students are not active members of this roster", HttpStatus.UNPROCESSABLE_ENTITY);
        }
        List<UUID> missingEmailIds = students.stream()
                .filter(student -> normalizeParentEmail(student.getParentEmail()) == null)
                .map(BookingRosterStudent::getId)
                .toList();
        if (!missingEmailIds.isEmpty()) {
            throw new AppException("CONSENT_PARENT_EMAIL_REQUIRED",
                    "Please add a valid parent email to the roster before dispatching consent",
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    Map.of("rosterStudentIds", missingEmailIds));
        }
        String mandatoryTerms = StringUtils.hasText(request.mandatoryTourTerms())
                ? request.mandatoryTourTerms().trim()
                : DEFAULT_MANDATORY_TOUR_TERMS;
        Map<String, String> scopeDescriptions = new LinkedHashMap<>(request.scopeDescriptions());
        if (!StringUtils.hasText(scopeDescriptions.get("FACE_ATTENDANCE"))) {
            scopeDescriptions.put("FACE_ATTENDANCE", FaceConsentNoticeCopy.DEFAULT_FACE_ATTENDANCE_DESCRIPTION);
        }
        Map<String, Object> consentPackage = new LinkedHashMap<>();
        consentPackage.put("version", request.version().trim());
        consentPackage.put("title", request.title().trim());
        consentPackage.put("noticeText", request.noticeText().trim());
        consentPackage.put("deadlineAt", deadlineAt);
        consentPackage.put("scopeDescriptions", scopeDescriptions);
        consentPackage.put("mandatoryTourTerms", mandatoryTerms);
        consentPackage.put("faceEnrollmentReminderDays", faceEnrollmentReminderDays);
        consentPackage.put("faceEnrollmentReminders", faceEnrollmentReminders);
        consentPackage.put("createdAt", Instant.now().toString());
        plan.setParentConsentPackage(consentPackage);
        planRepository.save(plan);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("version", request.version());
        result.put("totalStudents", students.size());
        result.put("queued", students.size());
        result.put("sent", 0);
        result.put("linksCreated", 0);
        result.put("skippedWithoutParentLink", 0);
        result.put("skippedAlreadyConfirmed", 0);
        result.put("status", "STARTED");
        List<PreparedRecipient> recipients = students.stream()
                .map(student -> new PreparedRecipient(
                        student.getId(),
                        student.getSchoolId(),
                        student.getFullName(),
                        normalizeParentEmail(student.getParentEmail()),
                        student.getParentPhone()))
                .toList();
        return new PreparedDispatch(
                planId,
                consentPackage,
                consentConfigurationService.publicBaseUrl(),
                consentRepository.findTourName(planId),
                recipients,
                result);
    }

    private void dispatchPrepared(PreparedDispatch work) {
        try {
            transactionTemplate.executeWithoutResult(status -> queueRecipients(work));
        } catch (RuntimeException exception) {
            log.error("Background consent dispatch failed for plan {}: {}",
                    work.planId(), exception.getMessage(), exception);
        }
    }

    private void queueRecipients(PreparedDispatch work) {
        for (PreparedRecipient student : work.recipients()) {
            try {
                queueRecipient(work, student);
            } catch (RuntimeException exception) {
                log.error("Consent dispatch failed for roster student {} on plan {}: {}",
                        student.studentId(), work.planId(), exception.getMessage(), exception);
            }
        }
    }

    private void queueRecipient(PreparedDispatch work, PreparedRecipient student) {
        ResolvedLink resolved = findOrCreateLink(
                work.planId(), student.studentId(), student.schoolId(), student.fullName());
        InternalLinkRow link = resolved.link();
        if (isAlreadyConfirmed(work.planId(), student.studentId(), link.attrs())) {
            return;
        }
        authorizationRecordRepository.supersedeActive(
                work.planId(), student.studentId(), AuthorizationScope.FACE_ATTENDANCE, Instant.now());
        String rawToken = token();
        String url = work.publicBaseUrl() + "/consent/" + rawToken;
        Map<String, Object> patch = new LinkedHashMap<>();
        patch.put("consentTokenHash", HashUtils.sha256(rawToken));
        patch.put("consentPackageSnapshot", work.consentPackage());
        patch.put("consentDeliveryStatus", "QUEUED");
        patch.put("consentDeliveryChannels", List.of());
        patch.put("consentQueuedAt", Instant.now().toString());
        patch.put("consentStatus", "PENDING");
        patch.put("consentRespondedAt", null);
        patch.put("consentDeclineReason", null);
        updateAttrs(link.id(), patch);
        eventPublisher.publishEvent(new ConsentDeliveryRequestedEvent(
                link.id(),
                link.accountId(),
                student.studentId(),
                work.planId(),
                student.parentEmail(),
                student.parentPhone(),
                student.fullName(),
                work.tourName(),
                url));
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> statuses(UUID planId) {
        requirePlan(planId);
        return consentRepository.findConsentStatuses(planId).stream().map(raw -> {
            String fullName = decrypt((String) raw.get("full_name_encrypted"));
            if (!StringUtils.hasText(fullName)) fullName = (String) raw.get("full_name_masked");
            return Map.<String, Object>of(
                    "rosterStudentId", raw.get("id"), "studentName", String.valueOf(value(fullName)),
                    "className", raw.get("class_name") == null ? "" : raw.get("class_name"),
                    "hasParentEmail", raw.get("has_parent_email"), "hasParentPhone", raw.get("has_parent_phone"),
                    "status", raw.get("consent_status"), "sentAt", value((String) raw.get("sent_at")),
                    "respondedAt", value((String) raw.get("responded_at")),
                    "deliveryStatus", value((String) raw.get("delivery_status")),
                    "deliveryChannels", value((String) raw.get("delivery_channels")));
        }).toList();
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> statusesForSchool(UUID planId, UUID schoolRepresentativeProfileId) {
        if (!consentRepository.isSchoolAllowed(planId, schoolRepresentativeProfileId)) {
            throw new AppException("CONSENT_STATUS_FORBIDDEN", "Operation plan does not belong to this school", HttpStatus.FORBIDDEN);
        }
        return statuses(planId);
    }

    @Transactional
    public Map<String, Object> open(String token) {
        PublicLink link = requireLink(token);
        consentRepository.markConsentOpened(link.linkId(), Instant.now().toString());
        Map<String, Object> out = new LinkedHashMap<>(link.snapshot());
        out.put("studentName", link.studentName()); out.put("tourName", link.tourName()); out.put("emailMasked", maskEmail(link.email()));
        out.put("status", link.status());
        return out;
    }

    public Map<String, Object> sendOtp(String token) {
        PublicLink link = requireLink(token);
        if (!StringUtils.hasText(link.email())) throw new AppException("CONSENT_EMAIL_MISSING", "Roster parent email is missing", HttpStatus.BAD_REQUEST);
        String key = HashUtils.sha256(token);
        String otp = otp(); Duration ttl = Duration.ofSeconds(authProperties.otp().ttlSeconds());
        redis.opsForValue().set(OTP_PREFIX + key, HashUtils.sha256(key + ":" + otp), ttl);
        redis.delete(ATTEMPT_PREFIX + key); emailClient.sendOtp(link.email(), otp);
        return Map.of("emailMasked", maskEmail(link.email()), "ttlSeconds", ttl.toSeconds());
    }

    @Transactional
    public List<AuthorizationRecordResponse> submit(String token, PublicConsentSubmitRequest request) {
        PublicLink link = requireLink(token);
        validateOptInScopes(request.scopes().keySet());
        if (!Boolean.TRUE.equals(request.acceptedMandatoryTerms())) {
            throw new AppException("CONSENT_TERMS_REQUIRED",
                    "Mandatory tour terms (GPS, media) must be accepted", HttpStatus.BAD_REQUEST);
        }
        boolean faceAuthorized = Boolean.TRUE.equals(request.scopes().get("FACE_ATTENDANCE"));
        FaceConsentAttestations.requireWhenGrantingFace(
                faceAuthorized,
                request.attestedLegalGuardian(),
                request.attestedReadFaceNotice(),
                request.attestedChildAssentIfAge7Plus());
        String key = HashUtils.sha256(token);
        Map<String, Object> proof = new LinkedHashMap<>();
        proof.put("method", "PUBLIC_LINK_TOKEN");
        proof.put("confirmationId", UUID.randomUUID().toString());
        proof.put("tokenHash", key);
        proof.put("noticeSnapshot", link.snapshot());
        proof.put("acceptedMandatoryTerms", true);
        proof.put("verifiedAt", Instant.now().toString());
        FaceConsentAttestations.putProof(
                proof,
                faceAuthorized,
                request.attestedLegalGuardian(),
                request.attestedReadFaceNotice(),
                request.attestedChildAssentIfAge7Plus());
        List<AuthorizationRecordResponse> result = authorizationService.recordParentTripConsents(
                link.planId(), link.studentId(), link.accountId(),
                String.valueOf(link.snapshot().get("version")), request.scopes(), proof);
        boolean faceDeclined = !faceAuthorized;
        updateAttrs(link.linkId(), Map.of("consentStatus", faceDeclined ? "DECLINED" : "CONFIRMED",
                "consentRespondedAt", Instant.now().toString()));
        redis.delete(OTP_PREFIX + key);
        redis.delete(ATTEMPT_PREFIX + key);
        return result;
    }

    private boolean isAlreadyConfirmed(UUID planId, UUID rosterStudentId, Map<String, Object> linkAttrs) {
        if ("CONFIRMED".equals(String.valueOf(linkAttrs.getOrDefault("consentStatus", "PENDING")))) {
            return true;
        }
        return consentGateService.isAuthorized(planId, rosterStudentId, AuthorizationScope.FACE_ATTENDANCE);
    }

    private ResolvedLink findOrCreateLink(UUID planId, UUID studentId, UUID schoolId, String fullName) {
        List<ConsentLinkRow> links = consentRepository.findActiveLink(planId, studentId);
        if (!links.isEmpty()) {
            ConsentLinkRow row = links.get(0);
            return new ResolvedLink(
                    new InternalLinkRow(row.id(), row.accountId(), readMap(row.attrsJson())),
                    false);
        }
        UUID linkId = UUID.randomUUID();
        consentRepository.insertTripLink(linkId, studentId, planId, schoolId, fullName);
        return new ResolvedLink(new InternalLinkRow(linkId, null, Map.of()), true);
    }

    private PublicLink requireLink(String token) {
        String hash = HashUtils.sha256(token);
        List<PublicConsentLinkRow> rows = consentRepository.findByTokenHash(hash);
        if (rows.isEmpty()) throw new AppException("CONSENT_LINK_INVALID", "Consent link is invalid or expired", HttpStatus.NOT_FOUND);
        PublicConsentLinkRow row = rows.get(0);
        Map<String, Object> attrs = readMap(row.attrsJson());
        String fullName = decrypt(row.fullNameEncrypted());
        if (!StringUtils.hasText(fullName)) fullName = row.fullNameMasked();
        PublicLink link = new PublicLink(row.linkId(), row.operationPlanId(), row.rosterStudentId(), row.accountId(),
                fullName, decrypt(row.parentEmailEncrypted()), row.tourName(), row.consentStatus(), map(attrs.get("consentPackageSnapshot")));
        Object deadline = link.snapshot().get("deadlineAt");
        if (deadline != null) {
            try {
                if (Instant.parse(String.valueOf(deadline)).isBefore(Instant.now())) {
                    throw new AppException("CONSENT_LINK_EXPIRED", "Consent response deadline has passed", HttpStatus.GONE);
                }
            } catch (java.time.format.DateTimeParseException ignored) {
            }
        }
        return link;
    }

    private void updateAttrs(UUID id, Map<String, Object> patch) {
        try {
            consentRepository.updateLinkAttrs(id, objectMapper.writeValueAsString(patch));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private Map<String, Object> readMap(String json) { try { return objectMapper.readValue(json, new TypeReference<>(){}); } catch (Exception e) { return new LinkedHashMap<>(); } }
    @SuppressWarnings("unchecked") private Map<String, Object> map(Object value) { return value instanceof Map<?,?> m ? (Map<String,Object>)m : Map.of(); }
    private String decrypt(String value) { if (!StringUtils.hasText(value)) return null; try { return new com.ventourkids.features.roster.service.AesStringConverter().convertToEntityAttribute(value); } catch (Exception e) { return null; } }
    private String normalizeParentEmail(String value) {
        if (!StringUtils.hasText(value)) return null;
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        return normalized.matches(PARENT_EMAIL_REGEX) ? normalized : null;
    }
    private void validateOptInScopes(Set<String> keys) {
        if (!OPT_IN_SCOPES.equals(keys)) {
            throw new AppException("CONSENT_SCOPES_INVALID",
                    "Only FACE_ATTENDANCE opt-in consent is required", HttpStatus.BAD_REQUEST);
        }
    }
    private OperationPlan requirePlan(UUID id) { return planRepository.findById(id).orElseThrow(() -> new AppException("OPPLAN_NOT_FOUND", "Operation plan not found", HttpStatus.NOT_FOUND)); }
    private String token() { byte[] b = new byte[32]; random.nextBytes(b); return Base64.getUrlEncoder().withoutPadding().encodeToString(b); }
    private String otp() { int length = authProperties.otp().length(), bound = (int) Math.pow(10, length), floor = bound / 10; return String.valueOf(floor + random.nextInt(bound - floor)); }
    private Object value(String s) { return s == null ? "" : s; }
    private record InternalLinkRow(UUID id, UUID accountId, Map<String, Object> attrs) {}
    private record ResolvedLink(InternalLinkRow link, boolean created) {}
    private record PreparedRecipient(
            UUID studentId, UUID schoolId, String fullName, String parentEmail, String parentPhone) {}
    private record PreparedDispatch(
            UUID planId,
            Map<String, Object> consentPackage,
            String publicBaseUrl,
            String tourName,
            List<PreparedRecipient> recipients,
            Map<String, Object> result) {}
    private String maskEmail(String email) { if (!StringUtils.hasText(email) || !email.contains("@")) return "***"; String[] p = email.split("@", 2); return p[0].length() <= 2 ? "***@" + p[1] : p[0].substring(0, 2) + "***@" + p[1]; }
    private record PublicLink(UUID linkId, UUID planId, UUID studentId, UUID accountId, String studentName, String email, String tourName, String status, Map<String, Object> snapshot) {}
}
