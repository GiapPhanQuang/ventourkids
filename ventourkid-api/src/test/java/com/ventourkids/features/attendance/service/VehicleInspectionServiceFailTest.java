package com.ventourkids.features.attendance.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.attendance.dto.VehicleInspectionFailRequest;
import com.ventourkids.features.attendance.event.VehicleInspectionFailedEvent;
import com.ventourkids.features.attendance.repository.VehicleInspectionJdbcRepository;
import com.ventourkids.features.identity.config.AuthProperties;
import com.ventourkids.features.identity.entity.DocumentMetadata;
import com.ventourkids.features.media.service.MediaStorageService;
import com.ventourkids.integration.email.EmailClient;
import com.ventourkids.management.operationplan.entity.OperationPlanItem;
import com.ventourkids.management.operationplan.repository.OperationPlanItemRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mock.web.MockMultipartFile;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VehicleInspectionServiceFailTest {

    @Mock
    private VehicleInspectionJdbcRepository inspectionRepo;
    @Mock
    private OperationPlanItemRepository planItemRepository;
    @Mock
    private StringRedisTemplate redis;
    @Mock
    private ValueOperations<String, String> valueOperations;
    @Mock
    private EmailClient emailClient;
    @Mock
    private ApplicationEventPublisher eventPublisher;
    @Mock
    private MediaStorageService mediaStorageService;

    private VehicleInspectionService service;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final AuthProperties authProperties = new AuthProperties(
            new AuthProperties.Otp(300, 60, 5, 6),
            new AuthProperties.RateLimit(60, 5, 10, 30));

    @BeforeEach
    void setUp() {
        lenient().when(redis.opsForValue()).thenReturn(valueOperations);
        service = new VehicleInspectionService(
                inspectionRepo,
                objectMapper,
                planItemRepository,
                redis,
                emailClient,
                authProperties,
                eventPublisher,
                mediaStorageService);
    }

    @Test
    void fail_rejectsWhenAllChecksTrue() {
        UUID tourId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        UUID planItemId = UUID.randomUUID();
        UUID vehicleId = UUID.randomUUID();
        OperationPlanItem item = inspectionItem(tourId, planItemId);
        when(inspectionRepo.countTeacherRole(actorId)).thenReturn(1);
        when(planItemRepository.findById(planItemId)).thenReturn(Optional.of(item));

        Map<String, Boolean> checks = allTrueChecks();
        VehicleInspectionFailRequest request = new VehicleInspectionFailRequest(
                planItemId, vehicleId, "123456", checks, "still fail");

        assertThatThrownBy(() -> service.fail(
                        actorId, tourId, request, List.of(photo("camera")), List.of("camera")))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("code", "VEHICLE_INSPECTION_FAIL_REQUIRES_UNCHECKED");
    }

    @Test
    void fail_rejectsWhenEvidenceMissing() {
        UUID tourId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        UUID planItemId = UUID.randomUUID();
        UUID vehicleId = UUID.randomUUID();
        OperationPlanItem item = inspectionItem(tourId, planItemId);
        when(inspectionRepo.countTeacherRole(actorId)).thenReturn(1);
        when(planItemRepository.findById(planItemId)).thenReturn(Optional.of(item));

        Map<String, Boolean> checks = allTrueChecks();
        checks.put("camera", false);
        VehicleInspectionFailRequest request = new VehicleInspectionFailRequest(
                planItemId, vehicleId, "123456", checks, "Camera hỏng");

        assertThatThrownBy(() -> service.fail(actorId, tourId, request, List.of(), List.of()))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("code", "VEHICLE_INSPECTION_EVIDENCE_REQUIRED");
    }

    @Test
    void fail_persistsFailuresWithEvidence_andPublishesEvent() throws Exception {
        UUID tourId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        UUID planItemId = UUID.randomUUID();
        UUID vehicleId = UUID.randomUUID();
        UUID documentId = UUID.randomUUID();
        OperationPlanItem item = inspectionItem(tourId, planItemId);
        when(inspectionRepo.countTeacherRole(actorId)).thenReturn(1);
        when(planItemRepository.findById(planItemId)).thenReturn(Optional.of(item));
        when(planItemRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        String scope = actorId + ":" + planItemId + ":" + vehicleId;
        when(valueOperations.get("vehicle-inspection:otp:" + scope))
                .thenReturn(com.ventourkids.common.util.HashUtils.sha256(scope + ":123456"));
        when(inspectionRepo.findVehicleIdentity(vehicleId))
                .thenReturn(new VehicleInspectionJdbcRepository.VehicleIdentityRow(
                        "51B-123.45", "Nguyen Van A", "+84912345678"));
        DocumentMetadata metadata = new DocumentMetadata();
        metadata.setId(documentId);
        when(mediaStorageService.uploadTourMedia(any(), anyString(), anyString(), eq(tourId)))
                .thenReturn(metadata);
        when(mediaStorageService.generatePresignedGetUrl(documentId))
                .thenReturn("https://cdn.example/evidence.jpg");

        Map<String, Boolean> checks = allTrueChecks();
        checks.put("camera", false);
        VehicleInspectionFailRequest request = new VehicleInspectionFailRequest(
                planItemId, vehicleId, "123456", checks, "Camera không hoạt động");

        var response = service.fail(
                actorId,
                tourId,
                request,
                List.of(photo("camera")),
                List.of("camera"));

        assertThat(response.failed()).isTrue();
        assertThat(response.reason()).isEqualTo("Camera không hoạt động");
        assertThat(response.evidencePhotos()).hasSize(1);
        assertThat(response.evidencePhotos().get(0).checkKey()).isEqualTo("camera");
        assertThat(response.evidencePhotos().get(0).photoUrl())
                .isEqualTo("https://cdn.example/evidence.jpg");

        ArgumentCaptor<OperationPlanItem> saved = ArgumentCaptor.forClass(OperationPlanItem.class);
        verify(planItemRepository).save(saved.capture());
        @SuppressWarnings("unchecked")
        Map<String, Object> config = objectMapper.readValue(
                saved.getValue().getVehicleInspectionConfig(), Map.class);
        assertThat(config).containsKey("failures");
        assertThat(config).doesNotContainKey("confirmations");
        @SuppressWarnings("unchecked")
        Map<String, Object> failures = (Map<String, Object>) config.get("failures");
        assertThat(failures).containsKey(vehicleId.toString());
        @SuppressWarnings("unchecked")
        Map<String, Object> failure = (Map<String, Object>) failures.get(vehicleId.toString());
        assertThat(failure.get("evidencePhotos")).isInstanceOf(List.class);
        assertThat(failure.get("failedPlate")).isEqualTo("51B-123.45");
        assertThat(failure.get("failedDriverName")).isEqualTo("Nguyen Van A");
        assertThat(failure.get("awaitingReplacement")).isEqualTo(true);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> photos = (List<Map<String, Object>>) failure.get("evidencePhotos");
        assertThat(photos.get(0).get("documentId")).isEqualTo(documentId.toString());

        ArgumentCaptor<VehicleInspectionFailedEvent> eventCaptor =
                ArgumentCaptor.forClass(VehicleInspectionFailedEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getValue().failedCheckKeys()).contains("camera");
        assertThat(eventCaptor.getValue().plateNumber()).isEqualTo("51B-123.45");
        assertThat(eventCaptor.getValue().evidencePhotoCount()).isEqualTo(1);

        Map<String, Object> enriched = service.enrichConfig(config);
        @SuppressWarnings("unchecked")
        Map<String, Object> enrichedFailures = (Map<String, Object>) enriched.get("failures");
        @SuppressWarnings("unchecked")
        Map<String, Object> enrichedFailure =
                (Map<String, Object>) enrichedFailures.get(vehicleId.toString());
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> enrichedPhotos =
                (List<Map<String, Object>>) enrichedFailure.get("evidencePhotos");
        assertThat(enrichedPhotos.get(0).get("photoUrl"))
                .isEqualTo("https://cdn.example/evidence.jpg");
    }

    @Test
    void recordVehicleReplacementAfterFail_clearsAwaitingAndStoresReplacementIdentity() throws Exception {
        UUID tourId = UUID.randomUUID();
        UUID planItemId = UUID.randomUUID();
        UUID vehicleId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        OperationPlanItem item = inspectionItem(tourId, planItemId);
        item.setVehicleInspectionConfig("""
                {"failures":{"%s":{"status":"FAILED","awaitingReplacement":true,"failedPlate":"OLD-1","reason":"x"}}}
                """.formatted(vehicleId));
        when(planItemRepository.findByOperationPlanIdOrderBySortOrderAsc(tourId)).thenReturn(List.of(item));
        when(planItemRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        boolean changed = service.recordVehicleReplacementAfterFail(
                tourId, vehicleId, actorId, "51B-999.99", "Tai Xe Moi", "+84911111111");

        assertThat(changed).isTrue();
        ArgumentCaptor<OperationPlanItem> saved = ArgumentCaptor.forClass(OperationPlanItem.class);
        verify(planItemRepository).save(saved.capture());
        @SuppressWarnings("unchecked")
        Map<String, Object> config = objectMapper.readValue(
                saved.getValue().getVehicleInspectionConfig(), Map.class);
        @SuppressWarnings("unchecked")
        Map<String, Object> failures = (Map<String, Object>) config.get("failures");
        @SuppressWarnings("unchecked")
        Map<String, Object> failure = (Map<String, Object>) failures.get(vehicleId.toString());
        assertThat(failure.get("awaitingReplacement")).isEqualTo(false);
        assertThat(failure.get("replacementPlate")).isEqualTo("51B-999.99");
        assertThat(failure.get("replacementDriverName")).isEqualTo("Tai Xe Moi");
        assertThat(failure.get("replacedBy")).isEqualTo(actorId.toString());
        assertThat(failure.get("replacedAt")).isNotNull();
    }

    private static MockMultipartFile photo(String name) {
        return new MockMultipartFile(
                "photos", name + ".jpg", "image/jpeg", new byte[]{1, 2, 3, 4});
    }

    private static OperationPlanItem inspectionItem(UUID tourId, UUID planItemId) {
        OperationPlanItem item = new OperationPlanItem();
        item.setId(planItemId);
        item.setOperationPlanId(tourId);
        item.setItemKind("VEHICLE_INSPECTION");
        item.setVehicleInspectionConfig("""
                {"perVehicle":true,"checklist":["camera","antiForgetAlarm","seatBelts","vehicleManager","safeCapacity"]}
                """);
        return item;
    }

    private static Map<String, Boolean> allTrueChecks() {
        Map<String, Boolean> checks = new LinkedHashMap<>();
        checks.put("camera", true);
        checks.put("antiForgetAlarm", true);
        checks.put("seatBelts", true);
        checks.put("vehicleManager", true);
        checks.put("safeCapacity", true);
        return checks;
    }
}
