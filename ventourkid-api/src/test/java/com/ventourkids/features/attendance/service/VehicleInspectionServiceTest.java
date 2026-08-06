package com.ventourkids.features.attendance.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.common.util.HashUtils;
import com.ventourkids.features.attendance.dto.VehicleInspectionConfirmRequest;
import com.ventourkids.features.attendance.dto.VehicleInspectionConfirmResponse;
import com.ventourkids.integration.email.EmailClient;
import com.ventourkids.integration.sms.SmsClient;
import com.ventourkids.management.operationplan.entity.OperationPlanItem;
import com.ventourkids.management.operationplan.repository.OperationPlanItemRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit test cho {@link VehicleInspectionService#confirm} — chỉ GV, đúng mốc VEHICLE_INSPECTION,
 * OTP hợp lệ + đủ checklist an toàn thì mới ghi xác nhận.
 */
@ExtendWith(MockitoExtension.class)
class VehicleInspectionServiceTest {

    @Mock private JdbcTemplate jdbcTemplate;
    @Mock private OperationPlanItemRepository planItemRepository;
    @Mock private StringRedisTemplate redis;
    @Mock private ValueOperations<String, String> valueOps;
    @Mock private SmsClient smsClient;
    @Mock private EmailClient emailClient;

    // AuthProperties là record (final) → không mock được; các nhánh confirm test ở đây không dùng nó nên truyền null.
    private final ObjectMapper objectMapper = new ObjectMapper();
    private VehicleInspectionService service;

    private final UUID actorId = UUID.randomUUID();
    private final UUID tourId = UUID.randomUUID();
    private final UUID itemId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new VehicleInspectionService(
                jdbcTemplate, objectMapper, planItemRepository, redis, emailClient, smsClient, null);
    }

    private void teacher(int count) {
        when(jdbcTemplate.queryForObject(contains("TEACHER"), eq(Integer.class), eq(actorId))).thenReturn(count);
    }

    private OperationPlanItem inspectionItem() {
        OperationPlanItem item = mock(OperationPlanItem.class);
        lenient().when(item.getId()).thenReturn(itemId);
        lenient().when(item.getOperationPlanId()).thenReturn(tourId);
        lenient().when(item.getItemKind()).thenReturn("VEHICLE_INSPECTION");
        lenient().when(item.getOperationVehicleId()).thenReturn(null);
        lenient().when(item.getVehicleInspectionConfig()).thenReturn(null);
        return item;
    }

    private Map<String, Boolean> allChecks() {
        Map<String, Boolean> checks = new LinkedHashMap<>();
        checks.put("camera", true);
        checks.put("antiForgetAlarm", true);
        checks.put("seatBelts", true);
        checks.put("vehicleManager", true);
        checks.put("safeCapacity", true);
        return checks;
    }

    private String scopeKey() {
        return actorId + ":" + itemId + ":ALL";
    }

    private VehicleInspectionConfirmRequest request(String otp, Map<String, Boolean> checks) {
        return new VehicleInspectionConfirmRequest(itemId, null, otp, checks);
    }

    @Test
    void confirm_notTeacher_forbidden() {
        teacher(0);
        assertThat(assertThrows(AppException.class,
                () -> service.confirm(actorId, tourId, request("1", allChecks()))).getCode())
                .isEqualTo("VEHICLE_INSPECTION_TEACHER_ONLY");
    }

    @Test
    void confirm_itemNotFound_throws() {
        teacher(1);
        when(planItemRepository.findById(itemId)).thenReturn(Optional.empty());
        assertThat(assertThrows(AppException.class,
                () -> service.confirm(actorId, tourId, request("1", allChecks()))).getCode())
                .isEqualTo("VEHICLE_INSPECTION_ITEM_NOT_FOUND");
    }

    @Test
    void confirm_tourMismatch_throws() {
        teacher(1);
        OperationPlanItem item = mock(OperationPlanItem.class);
        when(item.getOperationPlanId()).thenReturn(UUID.randomUUID());
        when(planItemRepository.findById(itemId)).thenReturn(Optional.of(item));

        assertThat(assertThrows(AppException.class,
                () -> service.confirm(actorId, tourId, request("1", allChecks()))).getCode())
                .isEqualTo("VEHICLE_INSPECTION_TOUR_MISMATCH");
    }

    @Test
    void confirm_wrongItemKind_throws() {
        teacher(1);
        OperationPlanItem item = mock(OperationPlanItem.class);
        when(item.getOperationPlanId()).thenReturn(tourId);
        when(item.getItemKind()).thenReturn("ATTENDANCE");
        when(planItemRepository.findById(itemId)).thenReturn(Optional.of(item));

        assertThat(assertThrows(AppException.class,
                () -> service.confirm(actorId, tourId, request("1", allChecks()))).getCode())
                .isEqualTo("VEHICLE_INSPECTION_INVALID_ITEM");
    }

    @Test
    void confirm_otpExpired_throws() {
        teacher(1);
        OperationPlanItem item = inspectionItem();
        when(planItemRepository.findById(itemId)).thenReturn(Optional.of(item));
        when(redis.opsForValue()).thenReturn(valueOps);
        when(valueOps.get("vehicle-inspection:otp:" + scopeKey())).thenReturn(null);

        assertThat(assertThrows(AppException.class,
                () -> service.confirm(actorId, tourId, request("123456", allChecks()))).getCode())
                .isEqualTo("VEHICLE_INSPECTION_OTP_EXPIRED");
    }

    @Test
    void confirm_checklistIncomplete_throws() {
        teacher(1);
        OperationPlanItem item = inspectionItem();
        when(planItemRepository.findById(itemId)).thenReturn(Optional.of(item));
        when(redis.opsForValue()).thenReturn(valueOps);
        when(valueOps.get("vehicle-inspection:otp:" + scopeKey()))
                .thenReturn(HashUtils.sha256(scopeKey() + ":123456"));

        Map<String, Boolean> incomplete = allChecks();
        incomplete.put("seatBelts", false);

        assertThat(assertThrows(AppException.class,
                () -> service.confirm(actorId, tourId, request("123456", incomplete))).getCode())
                .isEqualTo("VEHICLE_INSPECTION_CHECKLIST_INCOMPLETE");
    }

    @Test
    void confirm_success_persistsAndClearsOtp() {
        teacher(1);
        OperationPlanItem item = inspectionItem();
        when(planItemRepository.findById(itemId)).thenReturn(Optional.of(item));
        when(redis.opsForValue()).thenReturn(valueOps);
        when(valueOps.get("vehicle-inspection:otp:" + scopeKey()))
                .thenReturn(HashUtils.sha256(scopeKey() + ":123456"));

        VehicleInspectionConfirmResponse response =
                service.confirm(actorId, tourId, request("123456", allChecks()));

        assertThat(response.confirmed()).isTrue();
        assertThat(response.confirmedBy()).isEqualTo(actorId);
        assertThat(response.checks()).containsEntry("camera", true);
        verify(item).setVehicleInspectionConfig(contains("confirmations"));
        verify(planItemRepository).save(item);
        verify(redis).delete("vehicle-inspection:otp:" + scopeKey());
    }
}
