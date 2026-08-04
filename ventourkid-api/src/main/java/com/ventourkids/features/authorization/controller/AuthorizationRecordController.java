package com.ventourkids.features.authorization.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.authorization.dto.AuthorizationRecordResponse;
import com.ventourkids.features.authorization.service.AuthorizationRecordService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * School-managed authorization records — FACE_ATTENDANCE opt-in per student × tour.
 * GPS / media / livestream are mandatory tour terms (not parental opt-in scopes).
 */
@RestController
@RequestMapping("/api/v1/operation-plans/{operationPlanId}/authorization-records")
public class AuthorizationRecordController {

    private final AuthorizationRecordService authorizationRecordService;
    public AuthorizationRecordController(AuthorizationRecordService authorizationRecordService) {
        this.authorizationRecordService = authorizationRecordService;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_VIEW', 'ROSTER_VIEW', 'BOOKING_VIEW') or hasRole('PARENT')")
    public ResponseEntity<ApiResponse<List<AuthorizationRecordResponse>>> list(
            @PathVariable UUID operationPlanId,
            @RequestParam(required = false) UUID rosterStudentId) {
        return ResponseEntity.ok(ApiResponse.success("Authorization records",
                authorizationRecordService.listActive(operationPlanId, rosterStudentId)));
    }

}
