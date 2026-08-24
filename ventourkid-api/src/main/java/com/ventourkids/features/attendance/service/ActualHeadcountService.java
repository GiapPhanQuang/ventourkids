package com.ventourkids.features.attendance.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.attendance.dto.ActualHeadcountSubmitResponse;
import com.ventourkids.features.attendance.dto.ActualHeadcountViewResponse;
import com.ventourkids.features.identity.entity.DocumentMetadata;
import com.ventourkids.features.media.service.MediaStorageService;
import com.ventourkids.management.operationplan.entity.OperationPlanItem;
import com.ventourkids.management.operationplan.repository.OperationPlanItemRepository;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class ActualHeadcountService {
    public static final String KIND = "ACTUAL_HEADCOUNT";
    private static final long MAX_PHOTO_BYTES = 8L * 1024 * 1024;

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;
    private final OperationPlanItemRepository planItemRepository;
    private final MediaStorageService mediaStorageService;

    public ActualHeadcountService(
            JdbcTemplate jdbcTemplate,
            ObjectMapper objectMapper,
            OperationPlanItemRepository planItemRepository,
            MediaStorageService mediaStorageService) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
        this.planItemRepository = planItemRepository;
        this.mediaStorageService = mediaStorageService;
    }

    @Transactional(readOnly = true)
    public ActualHeadcountViewResponse view(
            UUID actorId,
            UUID tourId,
            UUID planItemId,
            UUID operationVehicleId) {
        requireActorOnTour(actorId, tourId);
        OperationPlanItem item = requireItem(tourId, planItemId);
        UUID vehicleId = requireVehicle(item, operationVehicleId);
        PlannedCounts planned = plannedCounts(tourId, vehicleId);
        Map<String, Object> confirmation = confirmationFor(item, vehicleId);
        return toView(item.getId(), vehicleId, planned, confirmation);
    }

    @Transactional
    public ActualHeadcountSubmitResponse submit(
            UUID actorId,
            UUID tourId,
            UUID planItemId,
            UUID operationVehicleId,
            int studentCount,
            int teacherCount,
            int parentCount,
            MultipartFile photo) {
        requireActorOnTour(actorId, tourId);
        requireGuideOrOps(actorId, tourId, operationVehicleId);
        OperationPlanItem item = requireItem(tourId, planItemId);
        UUID vehicleId = requireVehicle(item, operationVehicleId);
        requireNonNegative(studentCount, teacherCount, parentCount);
        DocumentMetadata metadata = storePhoto(tourId, photo);

        Instant now = Instant.now();
        Map<String, Object> config = readConfig(item.getActualHeadcountConfig());
        @SuppressWarnings("unchecked")
        Map<String, Object> confirmations = config.get("confirmations") instanceof Map<?, ?> raw
                ? new LinkedHashMap<>((Map<String, Object>) raw)
                : new LinkedHashMap<>();

        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("studentCount", studentCount);
        entry.put("teacherCount", teacherCount);
        entry.put("parentCount", parentCount);
        entry.put("totalCount", studentCount + teacherCount + parentCount);
        entry.put("photoDocumentId", metadata.getId().toString());
        entry.put("submittedAt", now.toString());
        entry.put("submittedBy", actorId.toString());
        confirmations.put(vehicleId.toString(), entry);
        config.put("confirmations", confirmations);
        item.setActualHeadcountConfig(writeConfig(config));
        planItemRepository.save(item);

        return new ActualHeadcountSubmitResponse(
                item.getId(),
                vehicleId,
                studentCount,
                teacherCount,
                parentCount,
                studentCount + teacherCount + parentCount,
                mediaStorageService.generatePresignedGetUrl(metadata.getId()),
                now,
                actorId);
    }

    public Map<String, Object> enrichConfig(Map<String, Object> config) {
        if (config == null || config.isEmpty()) {
            return config == null ? Map.of() : config;
        }
        Object raw = config.get("confirmations");
        if (!(raw instanceof Map<?, ?> confirmations) || confirmations.isEmpty()) {
            return config;
        }
        Map<String, Object> copy = new LinkedHashMap<>(config);
        Map<String, Object> enriched = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : confirmations.entrySet()) {
            if (!(entry.getValue() instanceof Map<?, ?> confirmation)) {
                continue;
            }
            Map<String, Object> row = new LinkedHashMap<>();
            confirmation.forEach((k, v) -> row.put(String.valueOf(k), v));
            attachPhotoUrl(row);
            enriched.put(String.valueOf(entry.getKey()), row);
        }
        copy.put("confirmations", enriched);
        return copy;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listSubmittedForPlan(UUID operationPlanId) {
        List<String> configs = jdbcTemplate.query("""
                SELECT actual_headcount_config::text
                FROM operation_plan_items
                WHERE operation_plan_id = ?
                  AND item_kind = 'ACTUAL_HEADCOUNT'
                """,
                (rs, rowNum) -> rs.getString(1),
                operationPlanId);
        Map<String, String> vehicleLabels = vehicleLabels(operationPlanId);
        List<Map<String, Object>> out = new ArrayList<>();
        for (String raw : configs) {
            Map<String, Object> config = readConfig(raw);
            Object confirmations = config.get("confirmations");
            if (!(confirmations instanceof Map<?, ?> map)) {
                continue;
            }
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (!(entry.getValue() instanceof Map<?, ?> confirmation)) {
                    continue;
                }
                Map<String, Object> row = new LinkedHashMap<>();
                String vehicleId = String.valueOf(entry.getKey());
                row.put("operationVehicleId", vehicleId);
                confirmation.forEach((k, v) -> row.put(String.valueOf(k), v));
                attachPhotoUrl(row);
                String label = vehicleLabels.get(vehicleId);
                if (StringUtils.hasText(label)) {
                    row.put("vehicleLabel", label);
                }
                out.add(row);
            }
        }
        return out;
    }

    private void attachPhotoUrl(Map<String, Object> row) {
        Object photoId = row.get("photoDocumentId");
        if (photoId == null || photoId.toString().isBlank()) {
            return;
        }
        try {
            row.put("photoUrl", mediaStorageService.generatePresignedGetUrl(UUID.fromString(photoId.toString())));
        } catch (RuntimeException ignored) {
            // keep document id even if URL generation fails
        }
    }

    private Map<String, String> vehicleLabels(UUID operationPlanId) {
        try {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                    SELECT id::text AS id,
                           COALESCE(NULLIF(btrim(external_label), ''), NULLIF(btrim(plate_number), ''), vehicle_type) AS label
                    FROM operation_vehicles
                    WHERE operation_plan_id = ?
                    """, operationPlanId);
            Map<String, String> labels = new LinkedHashMap<>();
            for (Map<String, Object> row : rows) {
                Object id = row.get("id");
                Object label = row.get("label");
                if (id != null && label != null && StringUtils.hasText(label.toString())) {
                    labels.put(id.toString(), label.toString());
                }
            }
            return labels;
        } catch (RuntimeException ex) {
            return Map.of();
        }
    }

    private ActualHeadcountViewResponse toView(
            UUID planItemId,
            UUID vehicleId,
            PlannedCounts planned,
            Map<String, Object> confirmation) {
        Integer students = intOrNull(confirmation.get("studentCount"));
        Integer teachers = intOrNull(confirmation.get("teacherCount"));
        Integer parents = intOrNull(confirmation.get("parentCount"));
        Integer total = students == null ? null : students + (teachers == null ? 0 : teachers) + (parents == null ? 0 : parents);
        Map<String, Object> photoRow = new LinkedHashMap<>();
        if (confirmation.get("photoDocumentId") != null) {
            photoRow.put("photoDocumentId", confirmation.get("photoDocumentId"));
            attachPhotoUrl(photoRow);
        }
        String photoUrl = photoRow.get("photoUrl") instanceof String url ? url : null;
        Instant submittedAt = null;
        Object submittedRaw = confirmation.get("submittedAt");
        if (submittedRaw != null) {
            try {
                submittedAt = Instant.parse(submittedRaw.toString());
            } catch (RuntimeException ignored) {
                submittedAt = null;
            }
        }
        UUID submittedBy = null;
        Object submittedByRaw = confirmation.get("submittedBy");
        if (submittedByRaw != null) {
            try {
                submittedBy = UUID.fromString(submittedByRaw.toString());
            } catch (RuntimeException ignored) {
                submittedBy = null;
            }
        }
        return new ActualHeadcountViewResponse(
                planItemId,
                vehicleId,
                planned.students(),
                planned.teachers(),
                planned.parents(),
                students,
                teachers,
                parents,
                total,
                photoUrl,
                submittedAt,
                submittedBy);
    }

    private Map<String, Object> confirmationFor(OperationPlanItem item, UUID vehicleId) {
        Map<String, Object> config = readConfig(item.getActualHeadcountConfig());
        Object raw = config.get("confirmations");
        if (!(raw instanceof Map<?, ?> confirmations)) {
            return Map.of();
        }
        Object entry = confirmations.get(vehicleId.toString());
        if (entry instanceof Map<?, ?> map) {
            Map<String, Object> out = new LinkedHashMap<>();
            map.forEach((k, v) -> out.put(String.valueOf(k), v));
            return out;
        }
        return Map.of();
    }

    private OperationPlanItem requireItem(UUID tourId, UUID planItemId) {
        OperationPlanItem item = planItemRepository.findById(planItemId)
                .orElseThrow(() -> new AppException(
                        "ACTUAL_HEADCOUNT_ITEM_NOT_FOUND",
                        "Không tìm thấy hoạt động kiểm soát sĩ số thực tế.",
                        HttpStatus.NOT_FOUND));
        if (!tourId.equals(item.getOperationPlanId())) {
            throw new AppException(
                    "ACTUAL_HEADCOUNT_TOUR_MISMATCH",
                    "Hoạt động không thuộc tour này.",
                    HttpStatus.BAD_REQUEST);
        }
        if (!KIND.equalsIgnoreCase(item.getItemKind())) {
            throw new AppException(
                    "ACTUAL_HEADCOUNT_INVALID_ITEM",
                    "Hạng mục này không phải kiểm soát sĩ số thực tế.",
                    HttpStatus.BAD_REQUEST);
        }
        return item;
    }

    private UUID requireVehicle(OperationPlanItem item, UUID requestedVehicleId) {
        if (item.getOperationVehicleId() != null) {
            return item.getOperationVehicleId();
        }
        if (requestedVehicleId == null) {
            throw new AppException(
                    "ACTUAL_HEADCOUNT_VEHICLE_REQUIRED",
                    "Cần chọn xe để ghi sĩ số thực tế.",
                    HttpStatus.BAD_REQUEST);
        }
        Integer count = jdbcTemplate.queryForObject("""
                SELECT count(*) FROM operation_vehicles
                WHERE id = ? AND operation_plan_id = ?
                """, Integer.class, requestedVehicleId, item.getOperationPlanId());
        if (count == null || count == 0) {
            throw new AppException(
                    "ACTUAL_HEADCOUNT_VEHICLE_INVALID",
                    "Xe không thuộc tour này.",
                    HttpStatus.BAD_REQUEST);
        }
        return requestedVehicleId;
    }

    private void requireActorOnTour(UUID actorId, UUID tourId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT count(*)
                FROM operation_plans op
                WHERE op.id = ?
                  AND (
                      EXISTS (
                          SELECT 1 FROM booking_roster_accompanying bra
                          WHERE bra.operation_plan_id = op.id
                            AND bra.account_id = ?
                            AND bra.roster_status = 'ACTIVE'
                      )
                      OR EXISTS (
                          SELECT 1 FROM account_roles ar
                          JOIN roles r ON r.id = ar.role_id
                          WHERE ar.account_id = ?
                            AND upper(r.code) IN ('TOUR_OPERATOR_STAFF', 'TOUR_MANAGER', 'ADMIN')
                      )
                  )
                """, Integer.class, tourId, actorId, actorId);
        if (count == null || count == 0) {
            throw new AppException(
                    "ACTUAL_HEADCOUNT_FORBIDDEN",
                    "Bạn không được ghi sĩ số cho tour này.",
                    HttpStatus.FORBIDDEN);
        }
    }

    private void requireGuideOrOps(UUID actorId, UUID tourId, UUID operationVehicleId) {
        Integer ops = jdbcTemplate.queryForObject("""
                SELECT count(*)
                FROM account_roles ar
                JOIN roles r ON r.id = ar.role_id
                WHERE ar.account_id = ?
                  AND upper(r.code) IN ('TOUR_OPERATOR_STAFF', 'TOUR_MANAGER', 'ADMIN')
                """, Integer.class, actorId);
        if (ops != null && ops > 0) {
            return;
        }
        Integer guide = jdbcTemplate.queryForObject("""
                SELECT count(*)
                FROM booking_roster_accompanying bra
                WHERE bra.operation_plan_id = ?
                  AND bra.account_id = ?
                  AND bra.participant_role = 'TOUR_GUIDE'
                  AND bra.roster_status = 'ACTIVE'
                  AND (bra.operation_vehicle_id = ? OR bra.operation_vehicle_id IS NULL)
                """, Integer.class, tourId, actorId, operationVehicleId);
        if (guide == null || guide == 0) {
            throw new AppException(
                    "ACTUAL_HEADCOUNT_GUIDE_ONLY",
                    "Chỉ hướng dẫn viên của xe (hoặc vận hành) được gửi sĩ số thực tế.",
                    HttpStatus.FORBIDDEN);
        }
    }

    private PlannedCounts plannedCounts(UUID tourId, UUID vehicleId) {
        Integer students = jdbcTemplate.queryForObject("""
                SELECT count(*)::int
                FROM operation_vehicle_rosters
                WHERE operation_vehicle_id = ? AND active = true
                """, Integer.class, vehicleId);
        Integer teachers = jdbcTemplate.queryForObject("""
                SELECT count(*)::int
                FROM booking_roster_accompanying
                WHERE operation_plan_id = ?
                  AND operation_vehicle_id = ?
                  AND roster_status = 'ACTIVE'
                  AND participant_role IN ('TEACHER', 'HOMEROOM_TEACHER')
                """, Integer.class, tourId, vehicleId);
        Integer parents = jdbcTemplate.queryForObject("""
                SELECT count(*)::int
                FROM booking_roster_accompanying
                WHERE operation_plan_id = ?
                  AND operation_vehicle_id = ?
                  AND roster_status = 'ACTIVE'
                  AND participant_role = 'ACCOMPANYING_PARENT'
                """, Integer.class, tourId, vehicleId);
        return new PlannedCounts(
                students == null ? 0 : students,
                teachers == null ? 0 : teachers,
                parents == null ? 0 : parents);
    }

    private DocumentMetadata storePhoto(UUID tourId, MultipartFile photo) {
        if (photo == null || photo.isEmpty()) {
            throw new AppException(
                    "ACTUAL_HEADCOUNT_PHOTO_REQUIRED",
                    "Cần ảnh giấy xác nhận có chữ ký hướng dẫn viên và giáo viên.",
                    HttpStatus.BAD_REQUEST);
        }
        String contentType = photo.getContentType();
        if (contentType == null || !contentType.toLowerCase().startsWith("image/")) {
            throw new AppException(
                    "ACTUAL_HEADCOUNT_PHOTO_INVALID",
                    "Chỉ nhận file ảnh (jpg/png/webp).",
                    HttpStatus.BAD_REQUEST);
        }
        if (photo.getSize() > MAX_PHOTO_BYTES) {
            throw new AppException(
                    "ACTUAL_HEADCOUNT_PHOTO_TOO_LARGE",
                    "Ảnh vượt quá 8MB.",
                    HttpStatus.BAD_REQUEST);
        }
        try {
            return mediaStorageService.uploadTourMedia(
                    photo.getBytes(), photo.getOriginalFilename(), contentType, tourId);
        } catch (IOException exception) {
            throw new AppException(
                    "ACTUAL_HEADCOUNT_PHOTO_FAILED",
                    "Không đọc được ảnh bằng chứng.",
                    HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    private static void requireNonNegative(int studentCount, int teacherCount, int parentCount) {
        if (studentCount < 0 || teacherCount < 0 || parentCount < 0) {
            throw new AppException(
                    "ACTUAL_HEADCOUNT_COUNT_INVALID",
                    "Sĩ số không được âm.",
                    HttpStatus.BAD_REQUEST);
        }
    }

    private static Integer intOrNull(Object value) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value == null) {
            return null;
        }
        try {
            return Integer.parseInt(value.toString());
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private Map<String, Object> readConfig(String raw) {
        if (!StringUtils.hasText(raw)) {
            return new LinkedHashMap<>();
        }
        try {
            return objectMapper.readValue(raw, new TypeReference<>() {});
        } catch (Exception exception) {
            return new LinkedHashMap<>();
        }
    }

    private String writeConfig(Map<String, Object> config) {
        try {
            return objectMapper.writeValueAsString(config != null ? config : Map.of());
        } catch (Exception exception) {
            throw new AppException(
                    "ACTUAL_HEADCOUNT_CONFIG_WRITE_FAILED",
                    "Không lưu được sĩ số thực tế.",
                    HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    private record PlannedCounts(int students, int teachers, int parents) {
    }
}
