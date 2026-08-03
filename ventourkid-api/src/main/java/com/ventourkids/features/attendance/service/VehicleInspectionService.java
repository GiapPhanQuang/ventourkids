package com.ventourkids.features.attendance.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.common.util.HashUtils;
import com.ventourkids.features.attendance.dto.VehicleInspectionConfirmRequest;
import com.ventourkids.features.attendance.dto.VehicleInspectionConfirmResponse;
import com.ventourkids.features.attendance.dto.VehicleInspectionOtpResponse;
import com.ventourkids.features.identity.config.AuthProperties;
import com.ventourkids.integration.sms.SmsClient;
import com.ventourkids.management.operationplan.entity.OperationPlanItem;
import com.ventourkids.management.operationplan.repository.OperationPlanItemRepository;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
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
    private static final String OTP_PREFIX = "vehicle-inspection:otp:";
    private static final String ATTEMPT_PREFIX = "vehicle-inspection:otp:attempt:";
    private static final String COOLDOWN_PREFIX = "vehicle-inspection:otp:cooldown:";
    private static final List<String> REQUIRED_CHECKS = List.of(
            "camera", "antiForgetAlarm", "seatBelts", "vehicleManager", "safeCapacity");

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;
    private final OperationPlanItemRepository planItemRepository;
    private final StringRedisTemplate redis;
    private final SmsClient smsClient;
    private final AuthProperties authProperties;
    private final SecureRandom secureRandom = new SecureRandom();

    public VehicleInspectionService(
            JdbcTemplate jdbcTemplate,
            ObjectMapper objectMapper,
            OperationPlanItemRepository planItemRepository,
            StringRedisTemplate redis,
            SmsClient smsClient,
            AuthProperties authProperties) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
        this.planItemRepository = planItemRepository;
        this.redis = redis;
        this.smsClient = smsClient;
        this.authProperties = authProperties;
    }

    public VehicleInspectionOtpResponse sendOtp(
            UUID actorId,
            UUID tourId,
            UUID planItemId,
            UUID operationVehicleId) {
        requireTeacher(actorId);
        OperationPlanItem item = requireInspectionItem(tourId, planItemId);
        TeacherContact teacher = requireTeacherPhone(actorId);
        String scopeKey = otpScopeKey(actorId, item.getId(), resolveVehicleKey(item, operationVehicleId));

        Boolean cooling = redis.hasKey(COOLDOWN_PREFIX + scopeKey);
        if (Boolean.TRUE.equals(cooling)) {
            throw new AppException(
                    "VEHICLE_INSPECTION_OTP_COOLDOWN",
                    "Vui lòng đợi trước khi gửi lại OTP.",
                    HttpStatus.TOO_MANY_REQUESTS);
        }

        String otp = generateOtp();
        Duration ttl = Duration.ofSeconds(authProperties.otp().ttlSeconds());
        Duration cooldown = Duration.ofSeconds(authProperties.otp().resendCooldownSeconds());
        redis.opsForValue().set(
                OTP_PREFIX + scopeKey,
                HashUtils.sha256(scopeKey + ":" + otp),
                ttl);
        redis.delete(ATTEMPT_PREFIX + scopeKey);
        redis.opsForValue().set(COOLDOWN_PREFIX + scopeKey, "1", cooldown);
        smsClient.sendOtp(teacher.phone(), otp);

        return new VehicleInspectionOtpResponse(
                maskPhone(teacher.phone()),
                authProperties.otp().resendCooldownSeconds());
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
        Integer count = jdbcTemplate.queryForObject("""
                SELECT count(*)
                FROM account_roles ar
                JOIN roles r ON r.id = ar.role_id
                WHERE ar.account_id = ?
                  AND upper(r.code) = 'TEACHER'
                """, Integer.class, actorId);
        if (count == null || count == 0) {
            throw new AppException(
                    "VEHICLE_INSPECTION_TEACHER_ONLY",
                    "Chỉ giáo viên được xác nhận kiểm tra xe.",
                    HttpStatus.FORBIDDEN);
        }
    }

    private TeacherContact requireTeacherPhone(UUID actorId) {
        List<TeacherContact> rows = jdbcTemplate.query("""
                SELECT phone_number
                FROM accounts
                WHERE id = ?
                """,
                (rs, n) -> new TeacherContact(rs.getString("phone_number")),
                actorId);
        if (rows.isEmpty() || !StringUtils.hasText(rows.get(0).phone())) {
            throw new AppException(
                    "VEHICLE_INSPECTION_PHONE_MISSING",
                    "Tài khoản giáo viên chưa có số điện thoại để nhận OTP.",
                    HttpStatus.BAD_REQUEST);
        }
        return rows.get(0);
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

    private record TeacherContact(String phone) {
    }
}
