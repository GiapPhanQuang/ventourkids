package com.ventourkids.features.attendance.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.common.util.HashUtils;
import com.ventourkids.features.attendance.dto.VehicleInspectionConfirmRequest;
import com.ventourkids.features.attendance.dto.VehicleInspectionConfirmResponse;
import com.ventourkids.features.attendance.dto.VehicleInspectionFailRequest;
import com.ventourkids.features.attendance.dto.VehicleInspectionFailResponse;
import com.ventourkids.features.attendance.dto.VehicleInspectionOpenFailureResponse;
import com.ventourkids.features.attendance.dto.VehicleInspectionOtpResponse;
import com.ventourkids.features.attendance.event.VehicleInspectionFailedEvent;
import com.ventourkids.features.attendance.repository.VehicleInspectionJdbcRepository;
import com.ventourkids.features.identity.config.AuthProperties;
import com.ventourkids.features.identity.entity.DocumentMetadata;
import com.ventourkids.features.media.service.MediaStorageService;
import com.ventourkids.integration.email.EmailClient;
import com.ventourkids.management.operationplan.entity.OperationPlanItem;
import com.ventourkids.management.operationplan.repository.OperationPlanItemRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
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

    private static final long MAX_PHOTO_BYTES = 8L * 1024 * 1024;

    private final VehicleInspectionJdbcRepository inspectionRepo;
    private final ObjectMapper objectMapper;
    private final OperationPlanItemRepository planItemRepository;
    private final StringRedisTemplate redis;
    private final EmailClient emailClient;
    private final AuthProperties authProperties;
    private final ApplicationEventPublisher eventPublisher;
    private final MediaStorageService mediaStorageService;
    private final SecureRandom secureRandom = new SecureRandom();

    public VehicleInspectionService(
            VehicleInspectionJdbcRepository inspectionRepo,
            ObjectMapper objectMapper,
            OperationPlanItemRepository planItemRepository,
            StringRedisTemplate redis,
            EmailClient emailClient,
            AuthProperties authProperties,
            ApplicationEventPublisher eventPublisher,
            MediaStorageService mediaStorageService) {
        this.inspectionRepo = inspectionRepo;
        this.objectMapper = objectMapper;
        this.planItemRepository = planItemRepository;
        this.redis = redis;
        this.emailClient = emailClient;
        this.authProperties = authProperties;
        this.eventPublisher = eventPublisher;
        this.mediaStorageService = mediaStorageService;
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
        Map<String, Object> config = readConfig(item.getVehicleInspectionConfig());
        rejectPassWhileAwaitingReplacement(config, vehicleKey);

        Instant now = Instant.now();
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
        // Passing after ops replacement closes the fail gate for this vehicle.
        clearAwaitingReplacementFlag(config, vehicleKey);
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

    @Transactional
    public VehicleInspectionFailResponse fail(
            UUID actorId,
            UUID tourId,
            VehicleInspectionFailRequest request,
            List<MultipartFile> photos,
            List<String> photoCheckKeys) {
        requireTeacher(actorId);
        if (!StringUtils.hasText(request.reason())) {
            throw new AppException(
                    "VEHICLE_INSPECTION_FAIL_REASON_REQUIRED",
                    "Vui lòng ghi rõ lý do xe không đạt.",
                    HttpStatus.BAD_REQUEST);
        }
        OperationPlanItem item = requireInspectionItem(tourId, request.planItemId());
        List<String> failedKeys = validateFailChecks(request.checks());
        List<Map<String, Object>> evidencePhotos = storeEvidencePhotos(
                tourId, failedKeys, photos, photoCheckKeys);
        String vehicleKey = resolveVehicleKey(item, request.operationVehicleId());
        String scopeKey = otpScopeKey(actorId, item.getId(), vehicleKey);
        verifyOtp(scopeKey, request.otpCode());

        Instant now = Instant.now();
        Map<String, Object> config = readConfig(item.getVehicleInspectionConfig());
        @SuppressWarnings("unchecked")
        Map<String, Object> failures = config.get("failures") instanceof Map<?, ?> raw
                ? new LinkedHashMap<>((Map<String, Object>) raw)
                : new LinkedHashMap<>();

        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("checks", request.checks());
        entry.put("reason", request.reason().trim());
        entry.put("failedAt", now.toString());
        entry.put("failedBy", actorId.toString());
        entry.put("status", "FAILED");
        entry.put("awaitingReplacement", true);
        entry.put("evidencePhotos", evidencePhotos);

        UUID vehicleId = "ALL".equals(vehicleKey) ? null : UUID.fromString(vehicleKey);
        VehicleInspectionJdbcRepository.VehicleIdentityRow identity =
                inspectionRepo.findVehicleIdentity(vehicleId);
        if (identity != null) {
            if (StringUtils.hasText(identity.plateNumber())) {
                entry.put("failedPlate", identity.plateNumber());
            }
            if (StringUtils.hasText(identity.driverName())) {
                entry.put("failedDriverName", identity.driverName());
            }
            if (StringUtils.hasText(identity.driverPhone())) {
                entry.put("failedDriverPhone", identity.driverPhone());
            }
        }

        failures.put(vehicleKey, entry);
        config.put("failures", failures);
        // Fail must never unlock attendance — ensure no confirmation key for this vehicle.
        @SuppressWarnings("unchecked")
        Map<String, Object> confirmations = config.get("confirmations") instanceof Map<?, ?> raw
                ? new LinkedHashMap<>((Map<String, Object>) raw)
                : new LinkedHashMap<>();
        confirmations.remove(vehicleKey);
        if (!confirmations.isEmpty()) {
            config.put("confirmations", confirmations);
        } else {
            config.remove("confirmations");
        }
        item.setVehicleInspectionConfig(writeConfig(config));
        planItemRepository.save(item);

        redis.delete(OTP_PREFIX + scopeKey);
        redis.delete(ATTEMPT_PREFIX + scopeKey);

        eventPublisher.publishEvent(new VehicleInspectionFailedEvent(
                tourId,
                item.getId(),
                vehicleId,
                actorId,
                request.reason().trim(),
                request.checks(),
                failedKeys,
                identity == null ? null : identity.plateNumber(),
                identity == null ? null : identity.driverName(),
                evidencePhotos.size()));

        return new VehicleInspectionFailResponse(
                true,
                now,
                actorId,
                item.getId(),
                vehicleId,
                request.checks(),
                request.reason().trim(),
                toEvidencePhotoDtos(evidencePhotos));
    }

    /** Attach presigned URLs for failure evidence photos (ops + school plan views). */
    public Map<String, Object> enrichConfig(Map<String, Object> config) {
        if (config == null || config.isEmpty()) {
            return config == null ? Map.of() : config;
        }
        Object rawFailures = config.get("failures");
        if (!(rawFailures instanceof Map<?, ?> failures) || failures.isEmpty()) {
            return config;
        }
        Map<String, Object> copy = new LinkedHashMap<>(config);
        Map<String, Object> enrichedFailures = new LinkedHashMap<>();
        for (Map.Entry<?, ?> failureEntry : failures.entrySet()) {
            if (!(failureEntry.getValue() instanceof Map<?, ?> failureMap)) {
                enrichedFailures.put(String.valueOf(failureEntry.getKey()), failureEntry.getValue());
                continue;
            }
            Map<String, Object> failureCopy = new LinkedHashMap<>();
            failureMap.forEach((k, v) -> failureCopy.put(String.valueOf(k), v));
            Object photosRaw = failureCopy.get("evidencePhotos");
            if (photosRaw instanceof List<?> photos) {
                List<Map<String, Object>> enrichedPhotos = new ArrayList<>();
                for (Object photoObj : photos) {
                    if (!(photoObj instanceof Map<?, ?> photoMap)) {
                        continue;
                    }
                    Map<String, Object> photoCopy = new LinkedHashMap<>();
                    photoMap.forEach((k, v) -> photoCopy.put(String.valueOf(k), v));
                    Object documentId = photoCopy.get("documentId");
                    if (documentId != null && StringUtils.hasText(documentId.toString())) {
                        try {
                            photoCopy.put(
                                    "photoUrl",
                                    mediaStorageService.generatePresignedGetUrl(
                                            UUID.fromString(documentId.toString())));
                        } catch (Exception ex) {
                            log.warn("Unable to presign vehicle inspection evidence {}: {}",
                                    documentId, ex.getMessage());
                        }
                    }
                    enrichedPhotos.add(photoCopy);
                }
                failureCopy.put("evidencePhotos", enrichedPhotos);
            }
            enrichedFailures.put(String.valueOf(failureEntry.getKey()), failureCopy);
        }
        copy.put("failures", enrichedFailures);
        return copy;
    }

    /**
     * After ops replaces plate/driver on a failed vehicle, drop any PASS confirmation so the
     * teacher must inspect again. Failures history is kept; awaitingReplacement is cleared and
     * replacement identity is recorded for post-tour reporting.
     */
    @Transactional
    public boolean recordVehicleReplacementAfterFail(
            UUID operationPlanId,
            UUID operationVehicleId,
            UUID actorAccountId,
            String replacementPlate,
            String replacementDriverName,
            String replacementDriverPhone) {
        if (operationPlanId == null || operationVehicleId == null) {
            return false;
        }
        String vehicleKey = operationVehicleId.toString();
        boolean changed = false;
        Instant now = Instant.now();
        List<OperationPlanItem> items = planItemRepository.findByOperationPlanIdOrderBySortOrderAsc(operationPlanId);
        for (OperationPlanItem item : items) {
            if (!"VEHICLE_INSPECTION".equalsIgnoreCase(item.getItemKind())) {
                continue;
            }
            Map<String, Object> config = readConfig(item.getVehicleInspectionConfig());
            boolean localChange = false;
            Object raw = config.get("confirmations");
            if (raw instanceof Map<?, ?>) {
                @SuppressWarnings("unchecked")
                Map<String, Object> confirmations = new LinkedHashMap<>((Map<String, Object>) raw);
                if (confirmations.remove(vehicleKey) != null || confirmations.remove("ALL") != null) {
                    if (confirmations.isEmpty()) {
                        config.remove("confirmations");
                    } else {
                        config.put("confirmations", confirmations);
                    }
                    localChange = true;
                }
            }
            if (recordReplacementOnFailure(config, vehicleKey, actorAccountId, now,
                    replacementPlate, replacementDriverName, replacementDriverPhone)
                    || recordReplacementOnFailure(config, "ALL", actorAccountId, now,
                    replacementPlate, replacementDriverName, replacementDriverPhone)) {
                localChange = true;
            }
            if (!localChange) {
                continue;
            }
            item.setVehicleInspectionConfig(writeConfig(config));
            planItemRepository.save(item);
            changed = true;
        }
        return changed;
    }

    /** @deprecated Prefer {@link #recordVehicleReplacementAfterFail} which also snapshots replacement identity. */
    @Transactional
    public boolean clearPassConfirmationForVehicle(UUID operationPlanId, UUID operationVehicleId) {
        return recordVehicleReplacementAfterFail(
                operationPlanId, operationVehicleId, null, null, null, null);
    }

    public boolean hasFailureForVehicle(UUID operationPlanId, UUID operationVehicleId) {
        if (operationPlanId == null || operationVehicleId == null) {
            return false;
        }
        String vehicleKey = operationVehicleId.toString();
        List<OperationPlanItem> items = planItemRepository.findByOperationPlanIdOrderBySortOrderAsc(operationPlanId);
        for (OperationPlanItem item : items) {
            if (!"VEHICLE_INSPECTION".equalsIgnoreCase(item.getItemKind())) {
                continue;
            }
            Map<String, Object> config = readConfig(item.getVehicleInspectionConfig());
            Object raw = config.get("failures");
            if (raw instanceof Map<?, ?> failures
                    && (failures.containsKey(vehicleKey) || failures.containsKey("ALL"))) {
                return true;
            }
        }
        return false;
    }

    /**
     * Open failures for the ops dashboard.
     * @param leadOperatorProfileId when non-null, only that lead's plans; null = all (TM/Admin)
     */
    @Transactional(readOnly = true)
    public List<VehicleInspectionOpenFailureResponse> listOpenFailures(UUID leadOperatorProfileId) {
        List<VehicleInspectionJdbcRepository.OpenFailureRow> rows =
                inspectionRepo.findOpenFailures(leadOperatorProfileId);
        List<VehicleInspectionOpenFailureResponse> result = new ArrayList<>();
        for (VehicleInspectionJdbcRepository.OpenFailureRow row : rows) {
            result.add(new VehicleInspectionOpenFailureResponse(
                    row.operationPlanId(),
                    row.planItemId(),
                    row.operationVehicleId(),
                    row.bookingId(),
                    row.schoolName(),
                    row.tourLabel(),
                    row.plannedDate(),
                    row.failedPlate(),
                    row.failedDriverName(),
                    row.reason(),
                    row.failedAt(),
                    row.awaitingReplacement(),
                    extractFailedCheckKeys(row.checksJson())));
        }
        return result;
    }

    /** All inspection failure entries for a plan (for post-tour report snapshot). */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> listFailureHistoryForReport(UUID operationPlanId) {
        List<Map<String, Object>> result = new ArrayList<>();
        if (operationPlanId == null) {
            return result;
        }
        List<OperationPlanItem> items =
                planItemRepository.findByOperationPlanIdOrderBySortOrderAsc(operationPlanId);
        for (OperationPlanItem item : items) {
            if (!"VEHICLE_INSPECTION".equalsIgnoreCase(item.getItemKind())) {
                continue;
            }
            Map<String, Object> config = readConfig(item.getVehicleInspectionConfig());
            Object raw = config.get("failures");
            if (!(raw instanceof Map<?, ?> failures) || failures.isEmpty()) {
                continue;
            }
            for (Map.Entry<?, ?> entry : failures.entrySet()) {
                if (!(entry.getValue() instanceof Map<?, ?> failureMap)) {
                    continue;
                }
                Map<String, Object> row = new LinkedHashMap<>();
                String vehicleKey = String.valueOf(entry.getKey());
                row.put("planItemId", item.getId().toString());
                row.put("operationVehicleId", "ALL".equals(vehicleKey) ? null : vehicleKey);
                failureMap.forEach((k, v) -> row.put(String.valueOf(k), v));
                if (!row.containsKey("failedPlate") || !StringUtils.hasText(String.valueOf(row.get("failedPlate")))) {
                    UUID vehicleId = null;
                    try {
                        if (!"ALL".equals(vehicleKey)) {
                            vehicleId = UUID.fromString(vehicleKey);
                        }
                    } catch (IllegalArgumentException ignored) {
                        vehicleId = null;
                    }
                    VehicleInspectionJdbcRepository.VehicleIdentityRow identity =
                            inspectionRepo.findVehicleIdentity(vehicleId);
                    if (identity != null) {
                        if (!row.containsKey("failedPlate") && StringUtils.hasText(identity.plateNumber())) {
                            row.put("failedPlate", identity.plateNumber());
                        }
                        if (!row.containsKey("failedDriverName") && StringUtils.hasText(identity.driverName())) {
                            row.put("failedDriverName", identity.driverName());
                        }
                    }
                }
                List<String> failedKeys = new ArrayList<>();
                Object checks = row.get("checks");
                if (checks instanceof Map<?, ?> checkMap) {
                    for (Map.Entry<?, ?> check : checkMap.entrySet()) {
                        if (!Boolean.TRUE.equals(check.getValue())) {
                            failedKeys.add(String.valueOf(check.getKey()));
                        }
                    }
                }
                row.put("failedCheckKeys", failedKeys);
                result.add(row);
            }
        }
        return result;
    }

    private List<String> extractFailedCheckKeys(String checksJson) {
        if (!StringUtils.hasText(checksJson)) {
            return List.of();
        }
        try {
            Map<String, Object> checks = objectMapper.readValue(checksJson, new TypeReference<>() {});
            List<String> failed = new ArrayList<>();
            for (Map.Entry<String, Object> e : checks.entrySet()) {
                if (!Boolean.TRUE.equals(e.getValue())) {
                    failed.add(e.getKey());
                }
            }
            return failed;
        } catch (Exception ex) {
            return List.of();
        }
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

    private List<Map<String, Object>> storeEvidencePhotos(
            UUID tourId,
            List<String> failedKeys,
            List<MultipartFile> photos,
            List<String> photoCheckKeys) {
        if (photos == null || photos.isEmpty()) {
            throw new AppException(
                    "VEHICLE_INSPECTION_EVIDENCE_REQUIRED",
                    "Cần chụp ảnh bằng chứng cho các hạng mục không đạt.",
                    HttpStatus.BAD_REQUEST);
        }
        if (photoCheckKeys == null || photoCheckKeys.size() != photos.size()) {
            throw new AppException(
                    "VEHICLE_INSPECTION_EVIDENCE_MISMATCH",
                    "Mỗi ảnh bằng chứng cần gắn với một hạng mục không đạt.",
                    HttpStatus.BAD_REQUEST);
        }
        Set<String> covered = new HashSet<>();
        List<Map<String, Object>> stored = new ArrayList<>();
        for (int i = 0; i < photos.size(); i++) {
            String checkKey = photoCheckKeys.get(i) == null ? "" : photoCheckKeys.get(i).trim();
            if (!failedKeys.contains(checkKey)) {
                throw new AppException(
                        "VEHICLE_INSPECTION_EVIDENCE_KEY_INVALID",
                        "Ảnh phải gắn với hạng mục đang không đạt: " + failedKeys,
                        HttpStatus.BAD_REQUEST);
            }
            DocumentMetadata metadata = storePhoto(tourId, photos.get(i));
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("checkKey", checkKey);
            row.put("documentId", metadata.getId().toString());
            stored.add(row);
            covered.add(checkKey);
        }
        if (!covered.containsAll(failedKeys)) {
            List<String> missing = failedKeys.stream().filter(key -> !covered.contains(key)).toList();
            throw new AppException(
                    "VEHICLE_INSPECTION_EVIDENCE_INCOMPLETE",
                    "Thiếu ảnh bằng chứng cho: " + String.join(", ", missing),
                    HttpStatus.BAD_REQUEST);
        }
        return stored;
    }

    private DocumentMetadata storePhoto(UUID tourId, MultipartFile photo) {
        if (photo == null || photo.isEmpty()) {
            throw new AppException(
                    "VEHICLE_INSPECTION_EVIDENCE_REQUIRED",
                    "Cần ảnh bằng chứng hợp lệ.",
                    HttpStatus.BAD_REQUEST);
        }
        String contentType = photo.getContentType();
        if (contentType == null || !contentType.toLowerCase(Locale.ROOT).startsWith("image/")) {
            throw new AppException(
                    "VEHICLE_INSPECTION_EVIDENCE_INVALID",
                    "Chỉ nhận file ảnh (jpg/png/webp).",
                    HttpStatus.BAD_REQUEST);
        }
        if (photo.getSize() > MAX_PHOTO_BYTES) {
            throw new AppException(
                    "VEHICLE_INSPECTION_EVIDENCE_TOO_LARGE",
                    "Ảnh vượt quá 8MB.",
                    HttpStatus.BAD_REQUEST);
        }
        try {
            return mediaStorageService.uploadTourMedia(
                    photo.getBytes(), photo.getOriginalFilename(), contentType, tourId);
        } catch (IOException exception) {
            throw new AppException(
                    "VEHICLE_INSPECTION_EVIDENCE_FAILED",
                    "Không đọc được ảnh bằng chứng.",
                    HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    private List<VehicleInspectionFailResponse.EvidencePhoto> toEvidencePhotoDtos(
            List<Map<String, Object>> evidencePhotos) {
        List<VehicleInspectionFailResponse.EvidencePhoto> result = new ArrayList<>();
        for (Map<String, Object> row : evidencePhotos) {
            String checkKey = row.get("checkKey") == null ? null : row.get("checkKey").toString();
            UUID documentId = row.get("documentId") == null
                    ? null
                    : UUID.fromString(row.get("documentId").toString());
            String photoUrl = null;
            if (documentId != null) {
                try {
                    photoUrl = mediaStorageService.generatePresignedGetUrl(documentId);
                } catch (Exception ex) {
                    log.warn("Unable to presign evidence {}: {}", documentId, ex.getMessage());
                }
            }
            result.add(new VehicleInspectionFailResponse.EvidencePhoto(checkKey, documentId, photoUrl));
        }
        return result;
    }

    /** Fail requires at least one required checklist item not true. */
    private List<String> validateFailChecks(Map<String, Boolean> checks) {
        List<String> failedKeys = new ArrayList<>();
        for (String key : REQUIRED_CHECKS) {
            if (!Boolean.TRUE.equals(checks.get(key))) {
                failedKeys.add(key);
            }
        }
        if (failedKeys.isEmpty()) {
            throw new AppException(
                    "VEHICLE_INSPECTION_FAIL_REQUIRES_UNCHECKED",
                    "Xe không đạt cần ít nhất một hạng mục chưa đạt. Nếu đủ hạng mục, hãy dùng xác nhận đạt.",
                    HttpStatus.BAD_REQUEST);
        }
        return failedKeys;
    }

    private void rejectPassWhileAwaitingReplacement(Map<String, Object> config, String vehicleKey) {
        Object raw = config.get("failures");
        if (!(raw instanceof Map<?, ?> failures) || failures.isEmpty()) {
            return;
        }
        Object entry = failures.containsKey(vehicleKey) ? failures.get(vehicleKey) : failures.get("ALL");
        if (!(entry instanceof Map<?, ?> map)) {
            return;
        }
        if (Boolean.TRUE.equals(map.get("awaitingReplacement"))) {
            throw new AppException(
                    "VEHICLE_INSPECTION_AWAITING_REPLACEMENT",
                    "Xe đã ký không đạt — chờ vận hành đổi xe rồi kiểm tra lại.",
                    HttpStatus.CONFLICT);
        }
    }

    private boolean recordReplacementOnFailure(
            Map<String, Object> config,
            String vehicleKey,
            UUID actorAccountId,
            Instant replacedAt,
            String replacementPlate,
            String replacementDriverName,
            String replacementDriverPhone) {
        Object raw = config.get("failures");
        if (!(raw instanceof Map<?, ?>)) {
            return false;
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> failures = new LinkedHashMap<>((Map<String, Object>) raw);
        Object entry = failures.get(vehicleKey);
        if (!(entry instanceof Map<?, ?>)) {
            return false;
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> failureEntry = new LinkedHashMap<>((Map<String, Object>) entry);
        boolean changed = false;
        if (Boolean.TRUE.equals(failureEntry.get("awaitingReplacement"))) {
            failureEntry.put("awaitingReplacement", false);
            changed = true;
        }
        if (StringUtils.hasText(replacementPlate)) {
            failureEntry.put("replacementPlate", replacementPlate.trim());
            changed = true;
        }
        if (replacementDriverName != null) {
            failureEntry.put("replacementDriverName", replacementDriverName.trim());
            changed = true;
        }
        if (replacementDriverPhone != null) {
            failureEntry.put("replacementDriverPhone", replacementDriverPhone.trim());
            changed = true;
        }
        if (replacedAt != null && (changed || failureEntry.get("replacedAt") == null)) {
            failureEntry.put("replacedAt", replacedAt.toString());
            changed = true;
        }
        if (actorAccountId != null) {
            failureEntry.put("replacedBy", actorAccountId.toString());
            changed = true;
        }
        if (!changed) {
            return false;
        }
        failures.put(vehicleKey, failureEntry);
        config.put("failures", failures);
        return true;
    }

    private boolean clearAwaitingReplacementFlag(Map<String, Object> config, String vehicleKey) {
        return recordReplacementOnFailure(config, vehicleKey, null, Instant.now(), null, null, null);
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
