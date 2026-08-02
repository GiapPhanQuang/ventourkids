package com.ventourkids.features.authorization.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.common.util.HashUtils;
import com.ventourkids.features.authorization.dto.AuthorizationRecordResponse;
import com.ventourkids.features.authorization.dto.ConsentPackageRequest;
import com.ventourkids.features.authorization.dto.PublicConsentSubmitRequest;
import com.ventourkids.features.identity.config.AuthProperties;
import com.ventourkids.features.notification.entity.NotificationCategory;
import com.ventourkids.features.notification.entity.NotificationPriority;
import com.ventourkids.features.notification.entity.NotificationType;
import com.ventourkids.features.notification.service.NotificationService;
import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.entity.RosterStatus;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.integration.email.EmailClient;
import com.ventourkids.integration.sms.SmsClient;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class ParentConsentInvitationService {
    private static final String OTP_PREFIX = "public-consent:otp:";
    private static final String ATTEMPT_PREFIX = "public-consent:attempt:";
    private static final Set<String> SCOPES = Set.of("FACE_ATTENDANCE", "VEHICLE_GPS_TRACKING", "MEDIA_VISIBILITY", "LIVESTREAM_ACCESS");

    private final OperationPlanRepository planRepository;
    private final BookingRosterStudentRepository studentRepository;
    private final AuthorizationRecordService authorizationService;
    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final StringRedisTemplate redis;
    private final AuthProperties authProperties;
    private final EmailClient emailClient;
    private final SmsClient smsClient;
    private final NotificationService notificationService;
    private final SecureRandom random = new SecureRandom();
    private final ConsentConfigurationService consentConfigurationService;

    public ParentConsentInvitationService(OperationPlanRepository planRepository,
            BookingRosterStudentRepository studentRepository, AuthorizationRecordService authorizationService,
            JdbcTemplate jdbc, ObjectMapper objectMapper, StringRedisTemplate redis, AuthProperties authProperties,
            EmailClient emailClient, SmsClient smsClient, NotificationService notificationService,
            ConsentConfigurationService consentConfigurationService) {
        this.planRepository = planRepository; this.studentRepository = studentRepository;
        this.authorizationService = authorizationService; this.jdbc = jdbc; this.objectMapper = objectMapper;
        this.redis = redis; this.authProperties = authProperties; this.emailClient = emailClient;
        this.smsClient = smsClient; this.notificationService = notificationService;
        this.consentConfigurationService = consentConfigurationService;
    }

    @Transactional
    public Map<String, Object> createAndDispatch(UUID planId, ConsentPackageRequest request) {
        OperationPlan plan = requirePlan(planId);
        if (plan.getRosterLockedAt() == null) throw new AppException("CONSENT_ROSTER_NOT_LOCKED", "Roster must be locked before sending consent", HttpStatus.CONFLICT);
        validateScopes(request.scopeDescriptions().keySet());
        Map<String, Object> consentPackage = new LinkedHashMap<>();
        consentPackage.put("version", request.version().trim()); consentPackage.put("title", request.title().trim());
        consentPackage.put("noticeText", request.noticeText().trim()); consentPackage.put("deadlineAt", request.deadlineAt());
        consentPackage.put("scopeDescriptions", request.scopeDescriptions()); consentPackage.put("createdAt", Instant.now().toString());
        plan.setParentConsentPackage(consentPackage); planRepository.save(plan);

        String publicBaseUrl = consentConfigurationService.publicBaseUrl();
        List<BookingRosterStudent> students = studentRepository.findByOperationPlan_IdAndRosterStatus(planId, RosterStatus.ACTIVE);
        int sent = 0, skipped = 0;
        for (BookingRosterStudent student : students) {
            List<LinkRow> links = findLinks(planId, student.getId());
            if (links.isEmpty()) { skipped++; continue; }
            for (LinkRow link : links) {
                String rawToken = token();
                String url = publicBaseUrl + "/consent/" + rawToken;
                List<String> channels = deliver(link, student, url, planId);
                Map<String, Object> patch = new LinkedHashMap<>();
                patch.put("consentTokenHash", HashUtils.sha256(rawToken)); patch.put("consentPackageSnapshot", consentPackage);
                patch.put("consentDeliveryChannels", channels); patch.put("consentSentAt", Instant.now().toString());
                patch.put("consentStatus", "PENDING"); patch.put("consentRespondedAt", null);
                updateAttrs(link.id(), patch); sent++;
            }
        }
        return Map.of("version", request.version(), "sent", sent, "skippedWithoutParentLink", skipped);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> statuses(UUID planId) {
        requirePlan(planId);
        return jdbc.query("""
                SELECT brs.id, brs.full_name_masked, brs.class_name,
                       COALESCE(pl.attrs->>'consentStatus','PENDING') consent_status,
                       pl.attrs->>'consentSentAt' sent_at, pl.attrs->>'consentRespondedAt' responded_at
                FROM booking_roster_students brs LEFT JOIN parent_links pl
                  ON pl.operation_plan_id=brs.operation_plan_id AND pl.roster_student_id=brs.id
                 AND pl.link_type='TRIP' AND pl.status='ACTIVE'
                WHERE brs.operation_plan_id=? AND brs.roster_status='ACTIVE'
                ORDER BY brs.class_name, brs.row_number
                """, (rs, n) -> Map.of(
                "rosterStudentId", rs.getObject("id", UUID.class), "studentName", String.valueOf(value(rs.getString("full_name_masked"))),
                "className", rs.getString("class_name") == null ? "" : rs.getString("class_name"),
                "status", rs.getString("consent_status"), "sentAt", value(rs.getString("sent_at")),
                "respondedAt", value(rs.getString("responded_at"))), planId);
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
        out.put("studentName", link.studentName()); out.put("tourName", link.tourName()); out.put("phoneMasked", link.phoneMasked());
        out.put("status", link.status());
        return out;
    }

    public Map<String, Object> sendOtp(String token) {
        PublicLink link = requireLink(token);
        if (!StringUtils.hasText(link.phone())) throw new AppException("CONSENT_PHONE_MISSING", "Roster parent phone is missing", HttpStatus.BAD_REQUEST);
        String key = HashUtils.sha256(token);
        String otp = otp(); Duration ttl = Duration.ofSeconds(authProperties.otp().ttlSeconds());
        redis.opsForValue().set(OTP_PREFIX + key, HashUtils.sha256(key + ":" + otp), ttl);
        redis.delete(ATTEMPT_PREFIX + key); smsClient.sendOtp(link.phone(), otp);
        return Map.of("phoneMasked", link.phoneMasked(), "ttlSeconds", ttl.toSeconds());
    }

    @Transactional
    public List<AuthorizationRecordResponse> submit(String token, PublicConsentSubmitRequest request) {
        PublicLink link = requireLink(token); validateScopes(request.scopes().keySet());
        String key = HashUtils.sha256(token); String stored = redis.opsForValue().get(OTP_PREFIX + key);
        if (stored == null) throw new AppException("CONSENT_OTP_EXPIRED", "Consent OTP expired", HttpStatus.BAD_REQUEST);
        if (!stored.equals(HashUtils.sha256(key + ":" + request.otpCode()))) {
            Long attempts = redis.opsForValue().increment(ATTEMPT_PREFIX + key);
            if (attempts != null && attempts >= authProperties.otp().maxAttempts()) redis.delete(OTP_PREFIX + key);
            throw new AppException("CONSENT_OTP_INVALID", "Consent OTP is incorrect", HttpStatus.BAD_REQUEST);
        }
        redis.delete(OTP_PREFIX + key); redis.delete(ATTEMPT_PREFIX + key);
        Map<String, Object> proof = Map.of("otpTransactionId", UUID.randomUUID().toString(), "tokenHash", key,
                "noticeSnapshot", link.snapshot(), "verifiedAt", Instant.now().toString());
        List<AuthorizationRecordResponse> result = authorizationService.recordParentTripConsents(
                link.planId(), link.studentId(), link.accountId(), String.valueOf(link.snapshot().get("version")), request.scopes(), proof);
        boolean declined = request.scopes().values().stream().anyMatch(v -> !Boolean.TRUE.equals(v));
        updateAttrs(link.linkId(), Map.of("consentStatus", declined ? "DECLINED" : "CONFIRMED",
                "consentRespondedAt", Instant.now().toString()));
        return result;
    }

    private List<String> deliver(LinkRow link, BookingRosterStudent student, String url, UUID planId) {
        List<String> channels = new ArrayList<>();
        String tourName = tourName(planId);
        if (StringUtils.hasText(student.getParentEmail())) {
            try { emailClient.sendConsentInvitation(student.getParentEmail(), student.getFullNameMasked(), tourName, url); channels.add("EMAIL"); }
            catch (RuntimeException ignored) { if (StringUtils.hasText(student.getParentPhone())) { smsClient.sendText(student.getParentPhone(), "VentourKids: Xác nhận đồng thuận cho " + student.getFullNameMasked() + ": " + url); channels.add("SMS_FALLBACK"); } }
        } else if (StringUtils.hasText(student.getParentPhone())) {
            smsClient.sendText(student.getParentPhone(), "VentourKids: Xác nhận đồng thuận cho " + student.getFullNameMasked() + ": " + url); channels.add("SMS_FALLBACK");
        }
        if (link.accountId() != null) {
            notificationService.createInApp(NotificationType.SYSTEM, NotificationPriority.HIGH, NotificationCategory.ACTIVITY,
                    "Cần xác nhận đồng thuận dữ liệu", "Vui lòng xác nhận từng lựa chọn cho " + student.getFullNameMasked(),
                    planId, "OPERATION_PLAN", Map.of("actionPath", "/consent/" + url.substring(url.lastIndexOf('/') + 1)),
                    "PARENT_CONSENT_REQUESTED", Set.of(link.accountId())); channels.add("IN_APP");
        }
        return channels;
    }

    private List<LinkRow> findLinks(UUID planId, UUID studentId) {
        return jdbc.query("""
                SELECT pl.id, COALESCE(up.account_id,pl.parent_user_id) account_id FROM parent_links pl
                LEFT JOIN user_profiles up ON up.id=pl.parent_profile_id
                WHERE pl.operation_plan_id=? AND pl.roster_student_id=? AND pl.link_type='TRIP' AND pl.status='ACTIVE'
                """, (rs,n)->new LinkRow(rs.getObject("id",UUID.class),rs.getObject("account_id",UUID.class)), planId, studentId);
    }

    private PublicLink requireLink(String token) {
        String hash = HashUtils.sha256(token);
        List<PublicLink> rows = jdbc.query("""
                SELECT pl.id,pl.operation_plan_id,pl.roster_student_id,COALESCE(up.account_id,pl.parent_user_id) account_id,
                       pl.attrs,COALESCE(pl.attrs->>'consentStatus','PENDING') consent_status,
                       brs.full_name_masked,brs.parent_phone_encrypted,brs.parent_phone_masked,COALESCE(tp.name,'Hoạt động trải nghiệm') tour_name
                FROM parent_links pl JOIN booking_roster_students brs ON brs.id=pl.roster_student_id
                LEFT JOIN user_profiles up ON up.id=pl.parent_profile_id JOIN operation_plans op ON op.id=pl.operation_plan_id
                JOIN bookings b ON b.id=op.booking_id LEFT JOIN tour_packages tp ON tp.id=b.tour_package_id
                WHERE pl.attrs->>'consentTokenHash'=? AND pl.status='ACTIVE'
                """, (rs,n)-> {
                    Map<String,Object> attrs = readMap(rs.getString("attrs"));
                    return new PublicLink(rs.getObject("id",UUID.class),rs.getObject("operation_plan_id",UUID.class),
                            rs.getObject("roster_student_id",UUID.class),rs.getObject("account_id",UUID.class),
                            rs.getString("full_name_masked"),decrypt(rs.getString("parent_phone_encrypted")),rs.getString("parent_phone_masked"),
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
        if(link.accountId()==null) throw new AppException("CONSENT_PARENT_ACCOUNT_REQUIRED","Parent account is not linked",HttpStatus.CONFLICT);
        return link;
    }

    private void updateAttrs(UUID id, Map<String,Object> patch) { try { jdbc.update("UPDATE parent_links SET attrs=attrs || CAST(? AS jsonb),updated_at=now() WHERE id=?", objectMapper.writeValueAsString(patch), id); } catch(Exception e){ throw new IllegalStateException(e); } }
    private Map<String,Object> readMap(String json) { try { return objectMapper.readValue(json,new TypeReference<>(){}); } catch(Exception e){ return new LinkedHashMap<>(); } }
    @SuppressWarnings("unchecked") private Map<String,Object> map(Object value){ return value instanceof Map<?,?> m ? (Map<String,Object>)m : Map.of(); }
    private String decrypt(String value){ if(!StringUtils.hasText(value)) return null; try{return new com.ventourkids.features.roster.service.AesStringConverter().convertToEntityAttribute(value);}catch(Exception e){return null;} }
    private void validateScopes(Set<String> keys){ if(!keys.equals(SCOPES)) throw new AppException("CONSENT_SCOPES_INVALID","Exactly four consent scopes are required",HttpStatus.BAD_REQUEST); }
    private OperationPlan requirePlan(UUID id){return planRepository.findById(id).orElseThrow(()->new AppException("OPPLAN_NOT_FOUND","Operation plan not found",HttpStatus.NOT_FOUND));}
    private String tourName(UUID planId){return jdbc.queryForObject("SELECT COALESCE(tp.name,'Hoạt động trải nghiệm') FROM operation_plans op JOIN bookings b ON b.id=op.booking_id LEFT JOIN tour_packages tp ON tp.id=b.tour_package_id WHERE op.id=?",String.class,planId);}
    private String token(){byte[] b=new byte[32];random.nextBytes(b);return Base64.getUrlEncoder().withoutPadding().encodeToString(b);}
    private String otp(){int length=authProperties.otp().length(),bound=(int)Math.pow(10,length),floor=bound/10;return String.valueOf(floor+random.nextInt(bound-floor));}
    private Object value(String s){return s==null?"":s;}
    private record LinkRow(UUID id,UUID accountId){}
    private record PublicLink(UUID linkId,UUID planId,UUID studentId,UUID accountId,String studentName,String phone,String phoneMasked,String tourName,String status,Map<String,Object> snapshot){}
}
