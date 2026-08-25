package com.ventourkids.features.authorization.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.common.util.HashUtils;
import com.ventourkids.features.authorization.dto.AuthorizationRecordResponse;
import com.ventourkids.features.authorization.dto.ConsentPackageRequest;
import com.ventourkids.features.authorization.dto.FaceEnrollmentReminderSchedule;
import com.ventourkids.features.authorization.dto.PublicConsentSubmitRequest;
import com.ventourkids.features.authorization.entity.AuthorizationScope;
import com.ventourkids.features.authorization.event.ConsentDeliveryRequestedEvent;
import com.ventourkids.features.authorization.repository.AuthorizationRecordRepository;
import com.ventourkids.features.identity.config.AuthProperties;
import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.entity.RosterStatus;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.integration.email.EmailClient;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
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

@Service
public class ParentConsentInvitationService {
    private static final String PARENT_EMAIL_REGEX = "^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$";
    private static final String OTP_PREFIX = "public-consent:otp:";
    private static final String ATTEMPT_PREFIX = "public-consent:attempt:";
    /** Only face is parental opt-in; guide-phone GPS/media are mandatory tour terms. */
    private static final Set<String> OPT_IN_SCOPES = Set.of("FACE_ATTENDANCE");
    static final String DEFAULT_MANDATORY_TOUR_TERMS =
            "Tham gia chuyến đi đồng nghĩa với việc chấp nhận xử lý các dữ liệu vận hành bắt buộc sau:\n"
                    + "1) Định vị GPS từ điện thoại hướng dẫn viên đang cầm máy. Đây không phải vị trí xe hay từng học sinh; tín hiệu có thể mất khi hết pin, mất mạng, hoặc HDV rời xe.\n"
                    + "2) Chụp, lưu ảnh và video nội bộ phục vụ phụ huynh, nhà trường và đội vận hành — không dùng cho quảng cáo công khai.\n"
                    + "Đây là điều kiện tham gia dịch vụ, không phải lựa chọn riêng.";

    private final OperationPlanRepository planRepository;
    private final BookingRosterStudentRepository studentRepository;
    private final AuthorizationRecordService authorizationService;
    private final JdbcTemplate jdbc;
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

    public ParentConsentInvitationService(OperationPlanRepository planRepository,
            BookingRosterStudentRepository studentRepository, AuthorizationRecordService authorizationService,
            JdbcTemplate jdbc, ObjectMapper objectMapper, StringRedisTemplate redis, AuthProperties authProperties,
             EmailClient emailClient, ApplicationEventPublisher eventPublisher,
            ConsentConfigurationService consentConfigurationService,
            FaceConsentDeadlinePolicy consentDeadlinePolicy,
            ConsentGateService consentGateService,
            AuthorizationRecordRepository authorizationRecordRepository) {
        this.planRepository = planRepository; this.studentRepository = studentRepository;
        this.authorizationService = authorizationService; this.jdbc = jdbc; this.objectMapper = objectMapper;
        this.redis = redis; this.authProperties = authProperties;
        this.emailClient = emailClient; this.eventPublisher = eventPublisher;
        this.consentConfigurationService = consentConfigurationService;
        this.consentDeadlinePolicy = consentDeadlinePolicy;
        this.consentGateService = consentGateService;
        this.authorizationRecordRepository = authorizationRecordRepository;
    }

    @Transactional
    public Map<String, Object> createAndDispatch(UUID planId, ConsentPackageRequest request) {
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
        Map<String, Object> consentPackage = new LinkedHashMap<>();
        consentPackage.put("version", request.version().trim());
        consentPackage.put("title", request.title().trim());
        consentPackage.put("noticeText", request.noticeText().trim());
        consentPackage.put("deadlineAt", deadlineAt);
        consentPackage.put("scopeDescriptions", request.scopeDescriptions());
        consentPackage.put("mandatoryTourTerms", mandatoryTerms);
        consentPackage.put("faceEnrollmentReminderDays", faceEnrollmentReminderDays);
        consentPackage.put("faceEnrollmentReminders", faceEnrollmentReminders);
        consentPackage.put("createdAt", Instant.now().toString());
        plan.setParentConsentPackage(consentPackage);
        planRepository.save(plan);

        String publicBaseUrl = consentConfigurationService.publicBaseUrl();
        int linksCreated = 0;
        int queued = 0;
        int skippedAlreadyConfirmed = 0;
        String tourName = tourName(planId);
        for (BookingRosterStudent student : students) {
            ResolvedLink resolved = findOrCreateLink(planId, student);
            LinkRow link = resolved.link();
            if (resolved.created()) linksCreated++;
            if (isAlreadyConfirmed(planId, student.getId(), link.attrs())) {
                skippedAlreadyConfirmed++;
                continue;
            }
            // Clear prior FACE declines/timeouts so resend starts a fresh PENDING cycle.
            // Already-granted consent is skipped above and kept intact.
            authorizationRecordRepository.supersedeActive(
                    planId, student.getId(), AuthorizationScope.FACE_ATTENDANCE, Instant.now());
            String rawToken = token();
            String url = publicBaseUrl + "/consent/" + rawToken;
            Map<String, Object> patch = new LinkedHashMap<>();
            patch.put("consentTokenHash", HashUtils.sha256(rawToken)); patch.put("consentPackageSnapshot", consentPackage);
            patch.put("consentDeliveryStatus", "QUEUED"); patch.put("consentDeliveryChannels", List.of());
            patch.put("consentQueuedAt", Instant.now().toString()); patch.put("consentSentAt", Instant.now().toString());
            patch.put("consentStatus", "PENDING"); patch.put("consentRespondedAt", null);
            patch.put("consentDeclineReason", null);
            updateAttrs(link.id(), patch);
            eventPublisher.publishEvent(new ConsentDeliveryRequestedEvent(link.id(), link.accountId(), student.getId(),
                    planId, normalizeParentEmail(student.getParentEmail()), student.getParentPhone(), student.getFullName(), tourName, url));
            queued++;
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("version", request.version());
        result.put("totalStudents", students.size());
        result.put("queued", queued);
        result.put("sent", 0);
        result.put("linksCreated", linksCreated);
        result.put("skippedWithoutParentLink", 0);
        result.put("skippedAlreadyConfirmed", skippedAlreadyConfirmed);
        return result;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> statuses(UUID planId) {
        requirePlan(planId);
        return jdbc.query("""
                SELECT brs.id, brs.full_name_encrypted, brs.full_name_masked, brs.class_name,
                       (NULLIF(brs.parent_email_encrypted, '') IS NOT NULL) has_parent_email,
                       (NULLIF(brs.parent_phone_encrypted, '') IS NOT NULL) has_parent_phone,
                       COALESCE(pl.attrs->>'consentStatus','PENDING') consent_status,
                       pl.attrs->>'consentSentAt' sent_at, pl.attrs->>'consentRespondedAt' responded_at,
                       pl.attrs->>'consentDeliveryStatus' delivery_status,
                       pl.attrs->>'consentDeliveryChannels' delivery_channels
                FROM booking_roster_students brs
                LEFT JOIN LATERAL (
                    SELECT candidate.attrs
                    FROM parent_links candidate
                    WHERE candidate.operation_plan_id=brs.operation_plan_id
                      AND candidate.roster_student_id=brs.id
                      AND candidate.link_type='TRIP' AND candidate.status='ACTIVE'
                    ORDER BY candidate.updated_at DESC
                    LIMIT 1
                ) pl ON true
                WHERE brs.operation_plan_id=? AND brs.roster_status='ACTIVE'
                ORDER BY brs.class_name, brs.row_number
                """, (rs, n) -> {
                    String fullName = decrypt(rs.getString("full_name_encrypted"));
                    if (!StringUtils.hasText(fullName)) fullName = rs.getString("full_name_masked");
                    return Map.of(
                            "rosterStudentId", rs.getObject("id", UUID.class), "studentName", String.valueOf(value(fullName)),
                            "className", rs.getString("class_name") == null ? "" : rs.getString("class_name"),
                            "hasParentEmail", rs.getBoolean("has_parent_email"), "hasParentPhone", rs.getBoolean("has_parent_phone"),
                            "status", rs.getString("consent_status"), "sentAt", value(rs.getString("sent_at")),
                            "respondedAt", value(rs.getString("responded_at")),
                            "deliveryStatus", value(rs.getString("delivery_status")),
                            "deliveryChannels", value(rs.getString("delivery_channels")));
                }, planId);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> statusesForSchool(UUID planId, UUID schoolRepresentativeProfileId) {
        Boolean allowed = jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM operation_plans op JOIN bookings b ON b.id=op.booking_id
                  JOIN school_representative_profiles srp ON srp.school_id=b.school_id
                  WHERE op.id=? AND srp.id=?)
                """, Boolean.class, planId, schoolRepresentativeProfileId);
        if (!Boolean.TRUE.equals(allowed)) throw new AppException("CONSENT_STATUS_FORBIDDEN", "Operation plan does not belong to this school", HttpStatus.FORBIDDEN);
        return statuses(planId);
    }

    @Transactional
    public Map<String, Object> open(String token) {
        PublicLink link = requireLink(token);
        jdbc.update("UPDATE parent_links SET attrs=jsonb_set(attrs,'{consentOpenedAt}',to_jsonb(?::text),true),updated_at=now() WHERE id=?",
                Instant.now().toString(), link.linkId());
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
        // Possession of the emailed consent link token is sufficient proof (no second OTP step).
        String key = HashUtils.sha256(token);
        Map<String, Object> proof = new LinkedHashMap<>();
        proof.put("method", "PUBLIC_LINK_TOKEN");
        proof.put("confirmationId", UUID.randomUUID().toString());
        proof.put("tokenHash", key);
        proof.put("noticeSnapshot", link.snapshot());
        proof.put("acceptedMandatoryTerms", true);
        proof.put("verifiedAt", Instant.now().toString());
        List<AuthorizationRecordResponse> result = authorizationService.recordParentTripConsents(
                link.planId(), link.studentId(), link.accountId(),
                String.valueOf(link.snapshot().get("version")), request.scopes(), proof);
        boolean faceDeclined = !Boolean.TRUE.equals(request.scopes().get("FACE_ATTENDANCE"));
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

    private ResolvedLink findOrCreateLink(UUID planId, BookingRosterStudent student) {
        List<LinkRow> links = jdbc.query("""
                SELECT pl.id, COALESCE(up.account_id,pl.parent_user_id) account_id, pl.attrs FROM parent_links pl
                LEFT JOIN user_profiles up ON up.id=pl.parent_profile_id
                WHERE pl.operation_plan_id=? AND pl.roster_student_id=? AND pl.link_type='TRIP' AND pl.status='ACTIVE'
                ORDER BY CASE WHEN COALESCE(up.account_id,pl.parent_user_id) IS NULL THEN 1 ELSE 0 END, pl.updated_at DESC
                LIMIT 1
                """, (rs, n) -> new LinkRow(
                        rs.getObject("id", UUID.class),
                        rs.getObject("account_id", UUID.class),
                        readMap(rs.getString("attrs"))),
                planId, student.getId());
        if (!links.isEmpty()) return new ResolvedLink(links.get(0), false);

        UUID linkId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO parent_links
                    (id, link_type, roster_student_id, operation_plan_id, school_id, status,
                     student_display_name, linked_at, verified_by_system, attrs, created_at, updated_at)
                VALUES (?, 'TRIP', ?, ?, ?, 'ACTIVE', ?, now(), false, '{}'::jsonb, now(), now())
                """, linkId, student.getId(), planId, student.getSchoolId(), student.getFullName());
        return new ResolvedLink(new LinkRow(linkId, null, Map.of()), true);
    }

    private PublicLink requireLink(String token) {
        String hash = HashUtils.sha256(token);
        List<PublicLink> rows = jdbc.query("""
                SELECT pl.id,pl.operation_plan_id,pl.roster_student_id,COALESCE(up.account_id,pl.parent_user_id) account_id,
                       pl.attrs,COALESCE(pl.attrs->>'consentStatus','PENDING') consent_status,
                        brs.full_name_encrypted,brs.full_name_masked,brs.parent_email_encrypted,
                       COALESCE(tp.name,'Hoạt động trải nghiệm') tour_name
                FROM parent_links pl JOIN booking_roster_students brs ON brs.id=pl.roster_student_id
                LEFT JOIN user_profiles up ON up.id=pl.parent_profile_id JOIN operation_plans op ON op.id=pl.operation_plan_id
                JOIN bookings b ON b.id=op.booking_id LEFT JOIN tour_packages tp ON tp.id=b.tour_package_id
                WHERE pl.attrs->>'consentTokenHash'=? AND pl.status='ACTIVE'
                """, (rs,n)-> {
                    Map<String,Object> attrs = readMap(rs.getString("attrs"));
                    String fullName = decrypt(rs.getString("full_name_encrypted"));
                    if (!StringUtils.hasText(fullName)) fullName = rs.getString("full_name_masked");
                    return new PublicLink(rs.getObject("id",UUID.class),rs.getObject("operation_plan_id",UUID.class),
                            rs.getObject("roster_student_id",UUID.class),rs.getObject("account_id",UUID.class),
                             fullName,decrypt(rs.getString("parent_email_encrypted")),
                            rs.getString("tour_name"),rs.getString("consent_status"), map(attrs.get("consentPackageSnapshot")));
                }, hash);
        if (rows.isEmpty()) throw new AppException("CONSENT_LINK_INVALID", "Consent link is invalid or expired", HttpStatus.NOT_FOUND);
        PublicLink link=rows.get(0);
        Object deadline = link.snapshot().get("deadlineAt");
        if (deadline != null) {
            try {
                if (Instant.parse(String.valueOf(deadline)).isBefore(Instant.now())) {
                    throw new AppException("CONSENT_LINK_EXPIRED", "Consent response deadline has passed", HttpStatus.GONE);
                }
            } catch (java.time.format.DateTimeParseException ignored) {
                // Older packages may not have an ISO deadline; keep them readable.
            }
        }
        return link;
    }

    private void updateAttrs(UUID id, Map<String,Object> patch) { try { jdbc.update("UPDATE parent_links SET attrs=attrs || CAST(? AS jsonb),updated_at=now() WHERE id=?", objectMapper.writeValueAsString(patch), id); } catch(Exception e){ throw new IllegalStateException(e); } }
    private Map<String,Object> readMap(String json) { try { return objectMapper.readValue(json,new TypeReference<>(){}); } catch(Exception e){ return new LinkedHashMap<>(); } }
    @SuppressWarnings("unchecked") private Map<String,Object> map(Object value){ return value instanceof Map<?,?> m ? (Map<String,Object>)m : Map.of(); }
    private String decrypt(String value){ if(!StringUtils.hasText(value)) return null; try{return new com.ventourkids.features.roster.service.AesStringConverter().convertToEntityAttribute(value);}catch(Exception e){return null;} }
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
    private OperationPlan requirePlan(UUID id){return planRepository.findById(id).orElseThrow(()->new AppException("OPPLAN_NOT_FOUND","Operation plan not found",HttpStatus.NOT_FOUND));}
    private String tourName(UUID planId){return jdbc.queryForObject("SELECT COALESCE(tp.name,'Hoạt động trải nghiệm') FROM operation_plans op JOIN bookings b ON b.id=op.booking_id LEFT JOIN tour_packages tp ON tp.id=b.tour_package_id WHERE op.id=?",String.class,planId);}
    private String token(){byte[] b=new byte[32];random.nextBytes(b);return Base64.getUrlEncoder().withoutPadding().encodeToString(b);}
    private String otp(){int length=authProperties.otp().length(),bound=(int)Math.pow(10,length),floor=bound/10;return String.valueOf(floor+random.nextInt(bound-floor));}
    private Object value(String s){return s==null?"":s;}
    private record LinkRow(UUID id, UUID accountId, Map<String, Object> attrs) {}
    private record ResolvedLink(LinkRow link, boolean created){}
    private String maskEmail(String email) { if (!StringUtils.hasText(email) || !email.contains("@")) return "***"; String[] p=email.split("@",2); return p[0].length() <= 2 ? "***@" + p[1] : p[0].substring(0,2) + "***@" + p[1]; }
    private record PublicLink(UUID linkId,UUID planId,UUID studentId,UUID accountId,String studentName,String email,String tourName,String status,Map<String,Object> snapshot){}
}
