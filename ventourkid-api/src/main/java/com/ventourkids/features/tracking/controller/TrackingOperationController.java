package com.ventourkids.features.tracking.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.tracking.dto.TrackingContractDto.OperationSummaryView;
import com.ventourkids.features.tracking.dto.TrackingContractDto.StaffClaimResponse;
import com.ventourkids.features.tracking.dto.TrackingContractDto.TrackingSnapshotResponse;
import com.ventourkids.features.tracking.service.TrackingSnapshotService;
import com.ventourkids.features.tracking.service.TrackingStaffService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/tracking")
@RequiredArgsConstructor
public class TrackingOperationController {

    private final TrackingSnapshotService trackingSnapshotService;
    private final TrackingStaffService trackingStaffService;

    @PersistenceContext
    private EntityManager entityManager;

    @GetMapping("/operations/{operationPlanId}/snapshot")
    public ApiResponse<TrackingSnapshotResponse> snapshot(
            @PathVariable UUID operationPlanId,
            Authentication authentication) {
        return ApiResponse.success("Tracking snapshot", trackingSnapshotService.snapshot(operationPlanId));
    }

    @GetMapping("/operations")
    public ApiResponse<Map<String, Object>> operations(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false, defaultValue = "0") int page,
            @RequestParam(required = false, defaultValue = "20") int size,
            Authentication authentication) {
        @SuppressWarnings("unchecked")
        List<Object[]> rows = entityManager.createNativeQuery(
                        """
                        SELECT id, status
                        FROM operation_plans
                        WHERE (:keyword IS NULL OR CAST(id AS text) ILIKE CONCAT('%', CAST(:keyword AS text), '%'))
                        ORDER BY updated_at DESC
                        LIMIT :limit OFFSET :offset
                        """)
                .setParameter("keyword", keyword == null || keyword.isBlank() ? null : keyword)
                .setParameter("limit", Math.max(1, Math.min(size, 100)))
                .setParameter("offset", Math.max(0, page) * Math.max(1, Math.min(size, 100)))
                .getResultList();
        List<OperationSummaryView> summaries = rows.stream()
                .map(row -> OperationSummaryView.builder()
                        .operationPlanId((UUID) row[0])
                        .status(row[1] == null ? null : row[1].toString())
                        .keyword(keyword)
                        .build())
                .toList();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("content", summaries);
        payload.put("number", page);
        payload.put("size", size);
        payload.put("totalElements", summaries.size());
        return ApiResponse.success("Accessible tracking operations", payload);
    }

    @PostMapping("/operations/{operationPlanId}/claim")
    public ApiResponse<StaffClaimResponse> claim(
            @PathVariable UUID operationPlanId,
            Authentication authentication) {
        UUID accountId = UUID.fromString(authentication.getName());
        String role = authentication.getAuthorities().stream()
                .findFirst()
                .map(Object::toString)
                .orElse("STAFF");
        return ApiResponse.success("Operation plan claimed",
                trackingStaffService.claim(operationPlanId, accountId, role));
    }

    @GetMapping("/operations/{operationPlanId}/staff")
    public ApiResponse<String> staff(
            @PathVariable UUID operationPlanId,
            Authentication authentication) {
        return ApiResponse.success("Operation staff assignments",
                trackingStaffService.listStaffJson(operationPlanId));
    }
}
