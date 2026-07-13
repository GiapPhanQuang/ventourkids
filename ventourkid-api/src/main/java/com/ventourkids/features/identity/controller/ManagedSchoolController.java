package com.ventourkids.features.identity.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.identity.service.ManagedSchoolService;
import com.ventourkids.features.identity.service.ManagedSchoolService.CreateManagedSchoolRequest;
import com.ventourkids.features.identity.service.ManagedSchoolService.ManagedSchoolResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Trường managed cho luồng booking OFFLINE (ADR-ALT-01, thử nghiệm — chờ auth-dev sign-off).
 */
@RestController
@RequestMapping("/api/v1/managed-schools")
public class ManagedSchoolController {

    private final ManagedSchoolService managedSchoolService;

    public ManagedSchoolController(ManagedSchoolService managedSchoolService) {
        this.managedSchoolService = managedSchoolService;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('SALES_STAFF','TOUR_MANAGER','ADMIN')")
    public ResponseEntity<ApiResponse<ManagedSchoolResponse>> create(@RequestBody CreateManagedSchoolRequest req,
            Authentication authentication) {
        UUID actorAccountId = UUID.fromString(authentication.getName());
        ManagedSchoolResponse response = managedSchoolService.create(req, actorAccountId);
        return ResponseEntity.status(201).body(ApiResponse.success("Managed school created successfully", response));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('SALES_STAFF','TOUR_MANAGER','ADMIN')")
    public ResponseEntity<ApiResponse<List<ManagedSchoolResponse>>> search(@RequestParam String query) {
        return ResponseEntity.ok(ApiResponse.success("Schools retrieved successfully",
                managedSchoolService.search(query)));
    }
}
