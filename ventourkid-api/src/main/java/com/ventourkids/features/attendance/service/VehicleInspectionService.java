package com.ventourkids.features.attendance.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.common.util.HashUtils;
import com.ventourkids.features.attendance.dto.VehicleInspectionConfirmRequest;
import com.ventourkids.features.attendance.dto.VehicleInspectionConfirmResponse;
import com.ventourkids.features.attendance.dto.VehicleInspectionOtpResponse;
import com.ventourkids.features.attendance.repository.VehicleInspectionJdbcRepository;
import com.ventourkids.features.identity.config.AuthProperties;
import com.ventourkids.integration.email.EmailClient;
import com.ventourkids.management.operationplan.entity.OperationPlanItem;
import com.ventourkids.management.operationplan.repository.OperationPlanItemRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class VehicleInspectionService {
    private static final Logger log = LoggerFactory.getLogger(VehicleInspectionService.class);
    private static final String OTP_PREFIX = "vehicle-inspection:otp:";
    private static final String ATTEMPT_PREFIX = "vehicle-inspection:otp:attempt:";
    private static final String COOLDOWN_PREFIX = "vehicle-inspection:otp:cooldown:";
    private static final String CHANNEL_EMAIL = "EMAIL";
    private static final String CHANNEL_SMS = "SMS";
    private static final List<String> REQUIRED_CHECKS = List.of(
            "camera", "antiForgetAlarm", "seatBelts", "vehicleManager", "safeCapacity");

    private final VehicleInspectionJdbcRepository inspectionRepo;
    private final ObjectMapper objectMapper;
    private final OperationPlanItemRepository planItemRepository;
    private final StringRedisTemplate redis;
    private final EmailClient emailClient;
    private final AuthProperties authProperties;
    private final SecureRandom secureRandom = new SecureRandom();

    public VehicleInspectionService(
            VehicleInspectionJdbcRepository inspectionRepo,
            ObjectMapper objectMapper,
            OperationPlanItemRepository planItemRepository,
            StringRedisTemplate redis,
            EmailClient emailClient,
            AuthProperties authProperties) {
        this.inspectionRepo = inspectionRepo;
        this.objectMapper = objectMapper;
        this.planItemRepository = planItemRepository;
        this.redis = redis;
        this.emailClient = emailClient;
        this.authProperties = authProperties;
    }

    public VehicleInspectionOtpResponse sendOtp(
            UUID actorId,
            UUID tourId,
            UUID planItemId,
            UUID operationVehicleId) {
        requireTeacher(actorId);
        OperationPlanItem item = requireInspectionItem(tourId, planItemId);
        VehicleInspectionJdbcRepository.TeacherContactRow teacher = requireTeacherContact(actorId);
        String scopeKey = otpScopeKey(actorId, item.getId(), resolveVehicleKey(item, operationVehicleId));

        Boolean cooling = redis.hasKey(COOLDOWN_PREFIX + scopeKey);
        if (Boolean.TRUE.equals(cooling)) {
            throw new AppException(
                    "VEHICLE_INSPECTION_OTP_COOLDOWN",
                    "Vui lòng đợi trước khi gửi lại OTP.",
                    HttpStatus.TOO_MANY_REQUESTS);
        }

        String otp = generateOtp();
        // ============================================================================
        // !!! TEMP DEBUG — DO NOT COMMIT !!!
        // Added only for local testing without email/inbox access (no dev mail-catcher
        // configured in this repo, and the raw OTP is never stored anywhere retrievable —
        // Redis only holds a one-way SHA-256 hash of it, see HashUtils.sha256 a few lines
        // below). This line prints the real OTP in plaintext to the app log, which is a
        // security-sensitive secret leak if it ever ships. DELETE this log.warn(...) call
        // (and this whole comment block) before committing/pushing/merging.
        // ============================================================================
        log.warn(">>> [DEBUG-OTP-REMOVE-ME] vehicle-inspection OTP for teacher {} = {}", actorId, otp);
        Duration ttl = Duration.ofSeconds(authProperties.otp().ttlSeconds());
        Duration cooldown = Duration.ofSeconds(authProperties.otp().resendCooldownSeconds());
        redis.opsForValue().set(
                OTP_PREFIX + scopeKey,
                HashUtils.sha256(scopeKey + ":" + otp),
                ttl);
        redis.delete(ATTEMPT_PREFIX + scopeKey);

        DeliveryResult delivery;
        try {
            delivery = deliverOtp(teacher, otp);
        } catch (AppException ex) {
            redis.delete(OTP_PREFIX + scopeKey);
            throw ex;
        }

        redis.opsForValue().set(COOLDOWN_PREFIX + scopeKey, "1", cooldown);
        return new VehicleInspectionOtpResponse(
                delivery.maskedDestination(),
                authProperties.otp().resendCooldownSeconds(),
                delivery.channel());
    }

    @Transactional
    public VehicleInspectionConfirmResponse confirm(
            UUID actorId,
            UUID tourId,
            VehicleInspectionConfirmRequest request) {
        requireTeacher(actorId);
        OperationPlanItem item = requireInspectionItem(tourId, request.planItemId());
        String vehicleKey = resolveVehicleKey(item, request.operationVehicleId());
        String scopeKey = otpScopeKey(actorId, item.getId(), vehicleKey);
        verifyOtp(scopeKey, request.otpCode());
        validateChecks(request.checks());

        Instant now = Instant.now();
        Map<String, Object> config = readConfig(item.getVehicleInspectionConfig());
        @SuppressWarnings("unchecked")
        Map<String, Object> confirmations = config.get("confirmations") instanceof Map<?, ?> raw
                ? new LinkedHashMap<>((Map<String, Object>) raw)
                : new LinkedHashMap<>();

        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("checks", request.checks());
        entry.put("confirmedAt", now.toString());
        entry.put("confirmedBy", actorId.toString());
        confirmations.put(vehicleKey, entry);
        config.put("confirmations", confirmations);
        item.setVehicleInspectionConfig(writeConfig(config));
        planItemRepository.save(item);

        redis.delete(OTP_PREFIX + scopeKey);
        redis.delete(ATTEMPT_PREFIX + scopeKey);

        UUID vehicleId = "ALL".equals(vehicleKey) ? null : UUID.fromString(vehicleKey);
        return new VehicleInspectionConfirmResponse(
                true,
                now,
                actorId,
                item.getId(),
                vehicleId,
                request.checks());
    }

    private DeliveryResult deliverOtp(VehicleInspectionJdbcRepository.TeacherContactRow teacher, String otp) {
        boolean hasEmail = StringUtils.hasText(teacher.email());
        if (hasEmail) {
            try {
                emailClient.sendOtp(teacher.email(), otp);
                log.info("Vehicle inspection OTP emailed to {}", maskEmail(teacher.email()));
                return new DeliveryResult(CHANNEL_EMAIL, maskEmail(teacher.email()));
            } catch (Exception ex) {
                throw new AppException(
                        "VEHICLE_INSPECTION_EMAIL_DELIVERY_FAILED",
                        "Unable to send OTP email. Please try again.",
                        HttpStatus.BAD_GATEWAY);
            }
        }

        throw new AppException(
                "VEHICLE_INSPECTION_EMAIL_MISSING",
                "Teacher account must have an email address to receive OTP.",
                HttpStatus.BAD_REQUEST);
    }

    private void verifyOtp(String scopeKey, String otpCode) {
        String stored = redis.opsForValue().get(OTP_PREFIX + scopeKey);
        if (stored == null) {
            throw new AppException(
                    "VEHICLE_INSPECTION_OTP_EXPIRED",
                    "OTP đã hết hạn. Vui lòng gửi lại mã.",
                    HttpStatus.BAD_REQUEST);
        }
        if (!stored.equals(HashUtils.sha256(scopeKey + ":" + otpCode))) {
            Long attempts = redis.opsForValue().increment(ATTEMPT_PREFIX + scopeKey);
            if (attempts != null && attempts >= authProperties.otp().maxAttempts()) {
                redis.delete(OTP_PREFIX + scopeKey);
            }
            throw new AppException(
                    "VEHICLE_INSPECTION_OTP_INVALID",
                    "Mã OTP không đúng.",
                    HttpStatus.BAD_REQUEST);
        }
    }

    private void validateChecks(Map<String, Boolean> checks) {
        for (String key : REQUIRED_CHECKS) {
            if (!Boolean.TRUE.equals(checks.get(key))) {
                throw new AppException(
                        "VEHICLE_INSPECTION_CHECKLIST_INCOMPLETE",
                        "Vui lòng xác nhận đủ các hạng mục an toàn xe.",
                        HttpStatus.BAD_REQUEST);
            }
        }
    }

    private OperationPlanItem requireInspectionItem(UUID tourId, UUID planItemId) {
        OperationPlanItem item = planItemRepository.findById(planItemId)
                .orElseThrow(() -> new AppException(
                        "VEHICLE_INSPECTION_ITEM_NOT_FOUND",
                        "Không tìm thấy mốc kiểm tra xe.",
                        HttpStatus.NOT_FOUND));
        if (!tourId.equals(item.getOperationPlanId())) {
            throw new AppException(
                    "VEHICLE_INSPECTION_TOUR_MISMATCH",
                    "Mốc kiểm tra xe không thuộc tour này.",
                    HttpStatus.BAD_REQUEST);
        }
        if (!"VEHICLE_INSPECTION".equalsIgnoreCase(item.getItemKind())) {
            throw new AppException(
                    "VEHICLE_INSPECTION_INVALID_ITEM",
                    "Mốc này không phải kiểm tra xe.",
                    HttpStatus.BAD_REQUEST);
        }
        return item;
    }

    private void requireTeacher(UUID actorId) {
        if (inspectionRepo.countTeacherRole(actorId) == 0) {
            throw new AppException(
                    "VEHICLE_INSPECTION_TEACHER_ONLY",
                    "Chỉ giáo viên được xác nhận kiểm tra xe.",
                    HttpStatus.FORBIDDEN);
        }
    }

    private VehicleInspectionJdbcRepository.TeacherContactRow requireTeacherContact(UUID actorId) {
        List<VehicleInspectionJdbcRepository.TeacherContactRow> rows = inspectionRepo.findTeacherContact(actorId);
        if (rows.isEmpty()) {
            throw new AppException(
                    "VEHICLE_INSPECTION_TEACHER_ONLY",
                    "Không tìm thấy tài khoản giáo viên.",
                    HttpStatus.NOT_FOUND);
        }
        VehicleInspectionJdbcRepository.TeacherContactRow contact = rows.get(0);
        if (!StringUtils.hasText(contact.email()) && !StringUtils.hasText(contact.phone())) {
            throw new AppException(
                    "VEHICLE_INSPECTION_CONTACT_MISSING",
                    "Tài khoản giáo viên chưa có email hoặc số điện thoại để nhận OTP.",
                    HttpStatus.BAD_REQUEST);
        }
        return contact;
    }

    private String resolveVehicleKey(OperationPlanItem item, UUID requestedVehicleId) {
        if (item.getOperationVehicleId() != null) {
            return item.getOperationVehicleId().toString();
        }
        if (requestedVehicleId != null) {
            return requestedVehicleId.toString();
        }
        return "ALL";
    }

    private String otpScopeKey(UUID actorId, UUID planItemId, String vehicleKey) {
        return actorId + ":" + planItemId + ":" + vehicleKey;
    }

    private String generateOtp() {
        int length = Math.max(4, authProperties.otp().length());
        int bound = (int) Math.pow(10, length);
        int value = secureRandom.nextInt(bound / 10, bound);
        return String.format(Locale.ROOT, "%0" + length + "d", value);
    }

    private static String maskPhone(String phone) {
        String digits = phone.replaceAll("\\D", "");
        if (digits.length() < 6) {
            return "***";
        }
        return digits.substring(0, 3) + " *** " + digits.substring(digits.length() - 4);
    }

    private static String maskEmail(String email) {
        String value = email.trim();
        int at = value.indexOf('@');
        if (at <= 1) {
            return "***";
        }
        String local = value.substring(0, at);
        String domain = value.substring(at);
        String visible = local.substring(0, Math.min(2, local.length()));
        return visible + "***" + domain;
    }

    private Map<String, Object> readConfig(String raw) {
        if (!StringUtils.hasText(raw)) {
            return new LinkedHashMap<>();
        }
        try {
            return objectMapper.readValue(raw, new TypeReference<>() {});
        } catch (Exception ex) {
            return new LinkedHashMap<>();
        }
    }

    private String writeConfig(Map<String, Object> config) {
        try {
            return objectMapper.writeValueAsString(config);
        } catch (Exception ex) {
            throw new AppException(
                    "VEHICLE_INSPECTION_CONFIG_WRITE_FAILED",
                    "Không lưu được xác nhận kiểm tra xe.",
                    HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    private record DeliveryResult(String channel, String maskedDestination) {
    }
}
