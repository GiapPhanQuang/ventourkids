package com.ventourkids.management.admin.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.identity.entity.SchoolStatus;
import com.ventourkids.management.admin.dto.AdminDashboardResponse;
import com.ventourkids.management.admin.dto.AdminSessionResponse;
import com.ventourkids.management.admin.dto.AuditLogResponse;
import com.ventourkids.management.admin.dto.DataRetentionPolicyResponse;
import com.ventourkids.management.admin.dto.PermissionResponse;
import com.ventourkids.management.admin.dto.RegisteredSchoolResponse;
import com.ventourkids.management.admin.dto.RoleSummaryResponse;
import com.ventourkids.management.admin.dto.SystemPolicyResponse;
import com.ventourkids.management.admin.dto.UpdateDataRetentionPolicyRequest;
import com.ventourkids.management.admin.dto.UpdateRolePermissionsRequest;
import com.ventourkids.management.admin.dto.UpdateSystemPolicyRequest;
import com.ventourkids.management.admin.service.AdminManagementService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin")
public class AdminManagementController {
    private final AdminManagementService adminManagementService;

    public AdminManagementController(AdminManagementService adminManagementService) {
        this.adminManagementService = adminManagementService;
    }

    @GetMapping("/dashboard")
    @PreAuthorize("hasAuthority('DASHBOARD_ADMIN_VIEW')")
    public ApiResponse<AdminDashboardResponse> dashboard() {
        return ApiResponse.success("Admin dashboard retrieved successfully", adminManagementService.dashboard());
    }

    @GetMapping("/roles")
    @PreAuthorize("hasAuthority('ROLE_MANAGE')")
    public ApiResponse<List<RoleSummaryResponse>> listRoles() {
        return ApiResponse.success("Roles retrieved successfully", adminManagementService.listRoles());
    }

    @GetMapping("/permissions")
    @PreAuthorize("hasAuthority('ROLE_MANAGE')")
    public ApiResponse<List<PermissionResponse>> listPermissions() {
        return ApiResponse.success("Permissions retrieved successfully", adminManagementService.listPermissions());
    }

    @PutMapping("/roles/{roleId}/permissions")
    @PreAuthorize("hasAuthority('ROLE_MANAGE')")
    public ApiResponse<RoleSummaryResponse> updateRolePermissions(
            Authentication authentication,
            @PathVariable UUID roleId,
            @Valid @RequestBody UpdateRolePermissionsRequest request
    ) {
        return ApiResponse.success("Role permissions updated successfully",
                adminManagementService.updateRolePermissions(actorId(authentication), roleId, request));
    }

    @GetMapping("/audit-logs")
    @PreAuthorize("hasAuthority('AUDIT_LOG_VIEW')")
    public ApiResponse<Page<AuditLogResponse>> listAuditLogs(
            @RequestParam(required = false) String domain,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) UUID actorAccountId,
            @RequestParam(required = false) UUID targetAccountId,
            Pageable pageable
    ) {
        return ApiResponse.success("Audit logs retrieved successfully",
                adminManagementService.listAuditLogs(domain, action, actorAccountId, targetAccountId, pageable));
    }

    @GetMapping("/system-policies")
    @PreAuthorize("hasAuthority('SYSTEM_POLICY_MANAGE')")
    public ApiResponse<List<SystemPolicyResponse>> listSystemPolicies() {
        return ApiResponse.success("System policies retrieved successfully",
                adminManagementService.listSystemPolicies());
    }

    @PutMapping("/system-policies/{code}")
    @PreAuthorize("hasAuthority('SYSTEM_POLICY_MANAGE')")
    public ApiResponse<SystemPolicyResponse> updateSystemPolicy(
            Authentication authentication,
            @PathVariable String code,
            @Valid @RequestBody UpdateSystemPolicyRequest request
    ) {
        return ApiResponse.success("System policy updated successfully",
                adminManagementService.updateSystemPolicy(actorId(authentication), code, request));
    }

    @GetMapping("/retention-policies")
    @PreAuthorize("hasAuthority('DATA_RETENTION_MANAGE')")
    public ApiResponse<List<DataRetentionPolicyResponse>> listRetentionPolicies() {
        return ApiResponse.success("Data retention policies retrieved successfully",
                adminManagementService.listRetentionPolicies());
    }

    @PutMapping("/retention-policies/{code}")
    @PreAuthorize("hasAuthority('DATA_RETENTION_MANAGE')")
    public ApiResponse<DataRetentionPolicyResponse> updateRetentionPolicy(
            Authentication authentication,
            @PathVariable String code,
            @Valid @RequestBody UpdateDataRetentionPolicyRequest request
    ) {
        return ApiResponse.success("Data retention policy updated successfully",
                adminManagementService.updateRetentionPolicy(actorId(authentication), code, request));
    }

    @GetMapping("/sessions")
    @PreAuthorize("hasAuthority('SESSION_MANAGE')")
    public ApiResponse<Page<AdminSessionResponse>> listSessions(
            @RequestParam(required = false) Boolean active,
            @RequestParam(required = false) String keyword,
            Pageable pageable
    ) {
        return ApiResponse.success("Sessions retrieved successfully",
                adminManagementService.listSessions(active, keyword, pageable));
    }

    @DeleteMapping("/sessions/{sessionId}")
    @PreAuthorize("hasAuthority('SESSION_MANAGE')")
    public ApiResponse<Void> revokeSession(Authentication authentication, @PathVariable String sessionId) {
        adminManagementService.revokeSession(actorId(authentication), sessionId);
        return ApiResponse.success("Session revoked successfully", null);
    }

    @GetMapping("/schools")
    @PreAuthorize("hasAuthority('SCHOOL_MANAGE')")
    public ApiResponse<Page<RegisteredSchoolResponse>> listSchools(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) SchoolStatus status,
            Pageable pageable
    ) {
        return ApiResponse.success("Schools retrieved successfully",
                adminManagementService.listSchools(keyword, status, pageable));
    }

    private UUID actorId(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }
}
