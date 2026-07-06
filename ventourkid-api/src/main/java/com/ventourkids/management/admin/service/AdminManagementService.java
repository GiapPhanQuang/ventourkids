package com.ventourkids.management.admin.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.entity.AccountAuditEvent;
import com.ventourkids.features.identity.entity.AccountStatus;
import com.ventourkids.features.identity.entity.AnonymizationRequestStatus;
import com.ventourkids.features.identity.entity.Permission;
import com.ventourkids.features.identity.entity.RefreshSession;
import com.ventourkids.features.identity.entity.Role;
import com.ventourkids.features.identity.entity.RolePermissionAssignment;
import com.ventourkids.features.identity.entity.RolePermissionId;
import com.ventourkids.features.identity.entity.School;
import com.ventourkids.features.identity.entity.SchoolStatus;
import com.ventourkids.features.identity.repository.AccountAuditEventRepository;
import com.ventourkids.features.identity.repository.AccountRepository;
import com.ventourkids.features.identity.repository.AccountRoleAssignmentRepository;
import com.ventourkids.features.identity.repository.DataAnonymizationRequestRepository;
import com.ventourkids.features.identity.repository.RefreshSessionRepository;
import com.ventourkids.features.identity.repository.RoleRepository;
import com.ventourkids.features.identity.repository.SchoolRepository;
import com.ventourkids.features.identity.service.AuditEventService;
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
import com.ventourkids.management.admin.entity.DataRetentionPolicy;
import com.ventourkids.management.admin.entity.SystemPolicy;
import com.ventourkids.management.admin.repository.DataRetentionPolicyRepository;
import com.ventourkids.management.admin.repository.PermissionRepository;
import com.ventourkids.management.admin.repository.RolePermissionAssignmentRepository;
import com.ventourkids.management.admin.repository.SystemPolicyRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class AdminManagementService {
    private final AccountRepository accountRepository;
    private final SchoolRepository schoolRepository;
    private final RefreshSessionRepository refreshSessionRepository;
    private final DataAnonymizationRequestRepository anonymizationRequestRepository;
    private final AccountAuditEventRepository auditEventRepository;
    private final RoleRepository roleRepository;
    private final PermissionRepository permissionRepository;
    private final RolePermissionAssignmentRepository rolePermissionAssignmentRepository;
    private final AccountRoleAssignmentRepository accountRoleAssignmentRepository;
    private final SystemPolicyRepository systemPolicyRepository;
    private final DataRetentionPolicyRepository dataRetentionPolicyRepository;
    private final AuditEventService auditEventService;

    public AdminManagementService(AccountRepository accountRepository,
                                  SchoolRepository schoolRepository,
                                  RefreshSessionRepository refreshSessionRepository,
                                  DataAnonymizationRequestRepository anonymizationRequestRepository,
                                  AccountAuditEventRepository auditEventRepository,
                                  RoleRepository roleRepository,
                                  PermissionRepository permissionRepository,
                                  RolePermissionAssignmentRepository rolePermissionAssignmentRepository,
                                  AccountRoleAssignmentRepository accountRoleAssignmentRepository,
                                  SystemPolicyRepository systemPolicyRepository,
                                  DataRetentionPolicyRepository dataRetentionPolicyRepository,
                                  AuditEventService auditEventService) {
        this.accountRepository = accountRepository;
        this.schoolRepository = schoolRepository;
        this.refreshSessionRepository = refreshSessionRepository;
        this.anonymizationRequestRepository = anonymizationRequestRepository;
        this.auditEventRepository = auditEventRepository;
        this.roleRepository = roleRepository;
        this.permissionRepository = permissionRepository;
        this.rolePermissionAssignmentRepository = rolePermissionAssignmentRepository;
        this.accountRoleAssignmentRepository = accountRoleAssignmentRepository;
        this.systemPolicyRepository = systemPolicyRepository;
        this.dataRetentionPolicyRepository = dataRetentionPolicyRepository;
        this.auditEventService = auditEventService;
    }

    @Transactional(readOnly = true)
    public AdminDashboardResponse dashboard() {
        List<AuditLogResponse> recentAudit = listAuditLogs(null, null, null,
                PageRequest.of(0, 5, Sort.by(Sort.Direction.DESC, "createdAt"))).getContent();
        return new AdminDashboardResponse(
                accountRepository.count(),
                accountRepository.countByStatus(AccountStatus.ACTIVE),
                accountRepository.countByStatus(AccountStatus.LOCKED),
                schoolRepository.count(),
                schoolRepository.countByStatus(SchoolStatus.ACTIVE),
                refreshSessionRepository.countActive(Instant.now()),
                anonymizationRequestRepository.countByStatus(AnonymizationRequestStatus.REQUESTED),
                listRoles(),
                recentAudit,
                List.of(
                        new AdminDashboardResponse.SystemHealthResponse("API", "UP", "Spring Boot service reachable", Instant.now()),
                        new AdminDashboardResponse.SystemHealthResponse("Database", "UP", "JPA repositories responding", Instant.now()),
                        new AdminDashboardResponse.SystemHealthResponse("RBAC", "UP", "Role and permission tables loaded", Instant.now())
                )
        );
    }

    @Transactional(readOnly = true)
    public List<RoleSummaryResponse> listRoles() {
        return roleRepository.findAll(Sort.by("code")).stream()
                .map(this::toRoleSummary)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PermissionResponse> listPermissions() {
        return permissionRepository.findAll(Sort.by("code")).stream()
                .map(this::toPermissionResponse)
                .toList();
    }

    @Transactional
    public RoleSummaryResponse updateRolePermissions(UUID actorId, UUID roleId, UpdateRolePermissionsRequest request) {
        Role role = roleRepository.findById(roleId)
                .orElseThrow(() -> new AppException("ADM_ROLE_NOT_FOUND", "Role not found", HttpStatus.NOT_FOUND));
        List<Permission> permissions = permissionRepository.findByIdIn(request.permissionIds());
        if (permissions.size() != request.permissionIds().stream().distinct().count()) {
            throw new AppException("ADM_PERMISSION_INVALID", "One or more permissions do not exist", HttpStatus.BAD_REQUEST);
        }

        rolePermissionAssignmentRepository.deleteByRole_Id(roleId);
        permissions.forEach(permission -> {
            RolePermissionAssignment assignment = new RolePermissionAssignment();
            assignment.setRole(role);
            assignment.setPermission(permission);
            assignment.setId(new RolePermissionId(role.getId(), permission.getId()));
            rolePermissionAssignmentRepository.save(assignment);
        });
        auditEventService.write(actorId, actorId, "ROLE_PERMISSIONS_UPDATED",
                role.getCode() + ": " + normalizeReason(request.reason()));
        return toRoleSummary(role);
    }

    @Transactional(readOnly = true)
    public Page<AuditLogResponse> listAuditLogs(String action, UUID actorAccountId, UUID targetAccountId, Pageable pageable) {
        Specification<AccountAuditEvent> spec = (root, query, cb) -> cb.conjunction();
        if (StringUtils.hasText(action)) {
            spec = spec.and((root, query, cb) -> cb.like(cb.upper(root.get("action")), "%" + action.trim().toUpperCase() + "%"));
        }
        if (actorAccountId != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("actorAccountId"), actorAccountId));
        }
        if (targetAccountId != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("targetAccountId"), targetAccountId));
        }

        Page<AccountAuditEvent> page = auditEventRepository.findAll(spec, pageable);
        Map<UUID, Account> accountById = loadAuditAccounts(page.getContent());
        return page.map(event -> toAuditLogResponse(event, accountById));
    }

    @Transactional(readOnly = true)
    public List<SystemPolicyResponse> listSystemPolicies() {
        return systemPolicyRepository.findAll(Sort.by("category", "code")).stream()
                .map(this::toSystemPolicyResponse)
                .toList();
    }

    @Transactional
    public SystemPolicyResponse updateSystemPolicy(UUID actorId, String code, UpdateSystemPolicyRequest request) {
        SystemPolicy policy = systemPolicyRepository.findByCode(code)
                .orElseThrow(() -> new AppException("ADM_POLICY_NOT_FOUND", "System policy not found", HttpStatus.NOT_FOUND));
        policy.setValueText(request.value().trim());
        policy.setUpdatedBy(actorId);
        auditEventService.write(actorId, actorId, "SYSTEM_POLICY_UPDATED",
                policy.getCode() + ": " + normalizeReason(request.reason()));
        return toSystemPolicyResponse(policy);
    }

    @Transactional(readOnly = true)
    public List<DataRetentionPolicyResponse> listRetentionPolicies() {
        return dataRetentionPolicyRepository.findAll(Sort.by("code")).stream()
                .map(this::toRetentionPolicyResponse)
                .toList();
    }

    @Transactional
    public DataRetentionPolicyResponse updateRetentionPolicy(UUID actorId, String code, UpdateDataRetentionPolicyRequest request) {
        DataRetentionPolicy policy = dataRetentionPolicyRepository.findByCode(code)
                .orElseThrow(() -> new AppException("ADM_RETENTION_NOT_FOUND", "Data retention policy not found", HttpStatus.NOT_FOUND));
        policy.setRetentionDays(request.retentionDays());
        policy.setExpirationAction(request.expirationAction());
        policy.setUpdatedBy(actorId);
        auditEventService.write(actorId, actorId, "DATA_RETENTION_POLICY_UPDATED",
                policy.getCode() + ": " + normalizeReason(request.reason()));
        return toRetentionPolicyResponse(policy);
    }

    @Transactional(readOnly = true)
    public Page<AdminSessionResponse> listSessions(Boolean active, Pageable pageable) {
        Specification<RefreshSession> spec = (root, query, cb) -> {
            if (active == null) {
                return cb.conjunction();
            }
            Instant now = Instant.now();
            return active
                    ? cb.and(cb.isNull(root.get("revokedAt")), cb.greaterThan(root.get("expiresAt"), now))
                    : cb.or(cb.isNotNull(root.get("revokedAt")), cb.lessThanOrEqualTo(root.get("expiresAt"), now));
        };
        return refreshSessionRepository.findAll(spec, pageable).map(this::toSessionResponse);
    }

    @Transactional
    public void revokeSession(UUID actorId, UUID sessionId) {
        RefreshSession session = refreshSessionRepository.findById(sessionId)
                .orElseThrow(() -> new AppException("ADM_SESSION_NOT_FOUND", "Session not found", HttpStatus.NOT_FOUND));
        if (session.getRevokedAt() == null) {
            session.setRevokedAt(Instant.now());
        }
        auditEventService.write(actorId, session.getAccount().getId(), "SESSION_REVOKED", sessionId.toString());
    }

    @Transactional(readOnly = true)
    public Page<RegisteredSchoolResponse> listSchools(String keyword, SchoolStatus status, Pageable pageable) {
        Specification<School> spec = (root, query, cb) -> cb.conjunction();
        if (StringUtils.hasText(keyword)) {
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            spec = spec.and((root, query, cb) -> cb.or(
                    cb.like(cb.lower(root.get("name")), pattern),
                    cb.like(cb.lower(root.get("email")), pattern),
                    cb.like(root.get("phone"), "%" + keyword.trim() + "%")
            ));
        }
        if (status != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), status));
        }
        return schoolRepository.findAll(spec, pageable).map(this::toSchoolResponse);
    }

    private RoleSummaryResponse toRoleSummary(Role role) {
        List<PermissionResponse> permissions = rolePermissionAssignmentRepository
                .findByRole_IdOrderByPermission_Code(role.getId())
                .stream()
                .map(RolePermissionAssignment::getPermission)
                .map(this::toPermissionResponse)
                .toList();
        return new RoleSummaryResponse(
                role.getId(),
                role.getCode(),
                role.getName(),
                role.getDescription(),
                role.isSystemRole(),
                accountRoleAssignmentRepository.countByRole_Id(role.getId()),
                permissions,
                role.getUpdatedAt()
        );
    }

    private PermissionResponse toPermissionResponse(Permission permission) {
        return new PermissionResponse(permission.getId(), permission.getCode(), permission.getName(), permission.getDescription());
    }

    private Map<UUID, Account> loadAuditAccounts(List<AccountAuditEvent> events) {
        List<UUID> ids = events.stream()
                .flatMap(event -> java.util.stream.Stream.of(event.getActorAccountId(), event.getTargetAccountId()))
                .distinct()
                .toList();
        return accountRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(Account::getId, Function.identity()));
    }

    private AuditLogResponse toAuditLogResponse(AccountAuditEvent event, Map<UUID, Account> accounts) {
        Account actor = accounts.get(event.getActorAccountId());
        Account target = accounts.get(event.getTargetAccountId());
        return new AuditLogResponse(
                event.getId(),
                event.getActorAccountId(),
                actor == null ? null : actor.getFullName(),
                event.getTargetAccountId(),
                target == null ? null : target.getFullName(),
                event.getAction(),
                event.getReason(),
                event.getCreatedAt()
        );
    }

    private SystemPolicyResponse toSystemPolicyResponse(SystemPolicy policy) {
        return new SystemPolicyResponse(
                policy.getId(),
                policy.getCode(),
                policy.getName(),
                policy.getCategory(),
                policy.getValueText(),
                policy.getDescription(),
                policy.getUpdatedBy(),
                policy.getUpdatedAt()
        );
    }

    private DataRetentionPolicyResponse toRetentionPolicyResponse(DataRetentionPolicy policy) {
        return new DataRetentionPolicyResponse(
                policy.getId(),
                policy.getCode(),
                policy.getName(),
                policy.getRetentionDays(),
                policy.getExpirationAction(),
                policy.getDescription(),
                policy.getUpdatedBy(),
                policy.getUpdatedAt()
        );
    }

    private AdminSessionResponse toSessionResponse(RefreshSession session) {
        Account account = session.getAccount();
        return new AdminSessionResponse(
                session.getId(),
                account.getId(),
                account.getFullName(),
                account.getEmail(),
                session.getDeviceId(),
                session.getIpAddress(),
                session.getUserAgent(),
                session.isActive(),
                session.getCreatedAt(),
                session.getExpiresAt(),
                session.getRevokedAt()
        );
    }

    private RegisteredSchoolResponse toSchoolResponse(School school) {
        return new RegisteredSchoolResponse(
                school.getId(),
                school.getName(),
                school.getAddressLine(),
                school.getPhone(),
                school.getEmail(),
                school.getWebsiteUrl(),
                school.getStatus(),
                school.getCreatedAt(),
                school.getUpdatedAt()
        );
    }

    private String normalizeReason(String reason) {
        return StringUtils.hasText(reason) ? reason.trim() : "No reason provided";
    }
}
