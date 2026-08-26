package com.ventourkids.management.admin.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.catalog.PermissionCatalog;
import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.entity.AccountStatus;
import com.ventourkids.features.identity.entity.AnonymizationRequestStatus;
import com.ventourkids.features.identity.entity.AuditLog;
import com.ventourkids.features.identity.entity.Role;
import com.ventourkids.features.identity.entity.School;
import com.ventourkids.features.identity.entity.SchoolStatus;
import com.ventourkids.features.identity.repository.AccountRepository;
import com.ventourkids.features.identity.repository.AuditLogRepository;
import com.ventourkids.features.identity.repository.AccountRoleAssignmentRepository;
import com.ventourkids.features.identity.repository.DataAnonymizationRequestRepository;
import com.ventourkids.features.identity.repository.RoleRepository;
import com.ventourkids.features.identity.repository.SchoolRepository;
import com.ventourkids.features.identity.service.AuditEventService;
import com.ventourkids.features.identity.service.RefreshTokenService;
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
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ventourkids.management.admin.entity.ExpirationAction;
import com.ventourkids.management.admin.entity.SystemPolicy;
import com.ventourkids.management.admin.repository.SystemPolicyRepository;
import com.ventourkids.features.appdistribution.service.AppDistributionPolicyService;
import com.ventourkids.features.authorization.service.ConsentConfigurationService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class AdminManagementService {
    private final AccountRepository accountRepository;
    private final SchoolRepository schoolRepository;
    private final RefreshTokenService refreshTokenService;
    private final DataAnonymizationRequestRepository anonymizationRequestRepository;
    private final AuditLogRepository auditLogRepository;
    private final RoleRepository roleRepository;
    private final AccountRoleAssignmentRepository accountRoleAssignmentRepository;
    private final SystemPolicyRepository systemPolicyRepository;
    private final AuditEventService auditEventService;
    private final ObjectMapper objectMapper;

    public AdminManagementService(AccountRepository accountRepository,
                                  SchoolRepository schoolRepository,
                                  RefreshTokenService refreshTokenService,
                                  DataAnonymizationRequestRepository anonymizationRequestRepository,
                                  AuditLogRepository auditLogRepository,
                                  RoleRepository roleRepository,
                                  AccountRoleAssignmentRepository accountRoleAssignmentRepository,
                                  SystemPolicyRepository systemPolicyRepository,
                                  AuditEventService auditEventService,
                                  ObjectMapper objectMapper) {
        this.accountRepository = accountRepository;
        this.schoolRepository = schoolRepository;
        this.refreshTokenService = refreshTokenService;
        this.anonymizationRequestRepository = anonymizationRequestRepository;
        this.auditLogRepository = auditLogRepository;
        this.roleRepository = roleRepository;
        this.accountRoleAssignmentRepository = accountRoleAssignmentRepository;
        this.systemPolicyRepository = systemPolicyRepository;
        this.auditEventService = auditEventService;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public AdminDashboardResponse dashboard() {
        List<AuditLogResponse> recentAudit = listAuditLogs(null, null, null, null,
                PageRequest.of(0, 5, Sort.by(Sort.Direction.DESC, "createdAt"))).getContent();
        return new AdminDashboardResponse(
                accountRepository.count(),
                accountRepository.countByStatus(AccountStatus.ACTIVE),
                accountRepository.countByStatus(AccountStatus.LOCKED),
                schoolRepository.count(),
                schoolRepository.countByStatus(SchoolStatus.ACTIVE),
                refreshTokenService.countActive(),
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
        return PermissionCatalog.all().stream()
                .map(e -> new PermissionResponse(e.id(), e.code(), e.name(), e.description()))
                .toList();
    }

    @Transactional
    public RoleSummaryResponse updateRolePermissions(UUID actorId, UUID roleId, UpdateRolePermissionsRequest request) {
        Role role = roleRepository.findById(roleId)
                .orElseThrow(() -> new AppException("ADM_ROLE_NOT_FOUND", "Role not found", HttpStatus.NOT_FOUND));
        List<String> codes = request.permissionIds().stream()
                .map(id -> PermissionCatalog.findById(id)
                        .orElseThrow(() -> new AppException("ADM_PERMISSION_INVALID",
                                "One or more permissions do not exist", HttpStatus.BAD_REQUEST))
                        .code())
                .distinct()
                .toList();
        role.setPermissions(codes);
        roleRepository.save(role);
        auditEventService.write(actorId, actorId, "ROLE_PERMISSIONS_UPDATED",
                role.getCode() + ": " + normalizeReason(request.reason()));
        return toRoleSummary(role);
    }

    @Transactional(readOnly = true)
    public Page<AuditLogResponse> listAuditLogs(
            String domain,
            String action,
            UUID actorAccountId,
            UUID targetAccountId,
            Pageable pageable) {
        Specification<AuditLog> spec = (root, query, cb) -> cb.conjunction();
        if (StringUtils.hasText(domain)) {
            spec = spec.and((root, query, cb) -> cb.equal(cb.upper(root.get("domain")), domain.trim().toUpperCase()));
        }
        if (StringUtils.hasText(action)) {
            spec = spec.and((root, query, cb) -> cb.like(cb.upper(root.get("action")), "%" + action.trim().toUpperCase() + "%"));
        }
        if (actorAccountId != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("actorAccountId"), actorAccountId));
        }
        if (targetAccountId != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("targetId"), targetAccountId));
        }

        Page<AuditLog> page = auditLogRepository.findAll(spec, pageable);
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
        String value = request.value().trim();
        if (AppDistributionPolicyService.APK_DOWNLOAD_URL_POLICY.equals(policy.getCode()) && !value.isEmpty()) {
            validateApkDownloadUrl(value);
        }
        if (ConsentConfigurationService.PUBLIC_BASE_URL_POLICY.equals(policy.getCode())) {
            value = ConsentConfigurationService.normalizeAndValidate(value);
        }
        policy.setValueText(value);
        policy.setUpdatedBy(actorId);
        auditEventService.write(actorId, actorId, "SYSTEM_POLICY_UPDATED",
                policy.getCode() + ": " + normalizeReason(request.reason()));
        return toSystemPolicyResponse(policy);
    }

    private void validateApkDownloadUrl(String value) {
        try {
            URI uri = URI.create(value);
            if (!"https".equalsIgnoreCase(uri.getScheme()) || !StringUtils.hasText(uri.getHost())) {
                throw new IllegalArgumentException();
            }
        } catch (IllegalArgumentException exception) {
            throw new AppException("ADM_POLICY_INVALID_VALUE",
                    "Android APK download URL must be an absolute HTTPS URL", HttpStatus.BAD_REQUEST);
        }
    }

    @Transactional(readOnly = true)
    public List<DataRetentionPolicyResponse> listRetentionPolicies() {
        return systemPolicyRepository.findByCategoryOrderByCode("RETENTION").stream()
                .map(this::toRetentionPolicyResponse)
                .toList();
    }

    @Transactional
    public DataRetentionPolicyResponse updateRetentionPolicy(UUID actorId, String code, UpdateDataRetentionPolicyRequest request) {
        SystemPolicy policy = systemPolicyRepository.findByCode(code)
                .orElseThrow(() -> new AppException("ADM_RETENTION_NOT_FOUND", "Data retention policy not found", HttpStatus.NOT_FOUND));
        ObjectNode valueMap = policy.getValueJsonb() != null && policy.getValueJsonb().isObject()
                ? (ObjectNode) policy.getValueJsonb().deepCopy()
                : objectMapper.createObjectNode();
        valueMap.put("retentionDays", request.retentionDays());
        valueMap.put("expirationAction", request.expirationAction().name());
        policy.setValueJsonb(valueMap);
        policy.setValueText(String.valueOf(request.retentionDays()));
        policy.setUpdatedBy(actorId);
        systemPolicyRepository.save(policy);
        auditEventService.write(actorId, actorId, "DATA_RETENTION_POLICY_UPDATED",
                policy.getCode() + ": " + normalizeReason(request.reason()));
        return toRetentionPolicyResponse(policy);
    }

    @Transactional(readOnly = true)
    public Page<AdminSessionResponse> listSessions(Boolean active, String keyword, Pageable pageable) {
        List<RefreshTokenService.RefreshSessionView> sessions = refreshTokenService.listSessions();
        if (active != null) {
            sessions = sessions.stream().filter((session) -> session.active() == active).toList();
        }
        Map<UUID, Account> accounts = loadSessionAccounts(sessions);
        String query = keyword == null ? "" : keyword.trim().toLowerCase();
        List<AdminSessionResponse> mapped = sessions.stream()
                .map((session) -> toSessionResponse(session, accounts.get(session.accountId())))
                .filter((session) -> matchesSessionKeyword(session, query))
                .toList();
        int page = Math.max(pageable.getPageNumber(), 0);
        int size = Math.max(pageable.getPageSize(), 1);
        int fromIndex = Math.min(page * size, mapped.size());
        int toIndex = Math.min(fromIndex + size, mapped.size());
        return new PageImpl<>(mapped.subList(fromIndex, toIndex), PageRequest.of(page, size), mapped.size());
    }

    @Transactional
    public void revokeSession(UUID actorId, String sessionId) {
        RefreshTokenService.RefreshSessionView session = refreshTokenService.revokeByTokenHash(sessionId);
        auditEventService.write(
                actorId,
                session.accountId(),
                "SESSION_REVOKED",
                session.tokenHash());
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
        List<PermissionResponse> permissions = (role.getPermissions() == null ? List.<String>of() : role.getPermissions())
                .stream()
                .map(code -> PermissionCatalog.findByCode(code)
                        .map(e -> new PermissionResponse(e.id(), e.code(), e.name(), e.description()))
                        .orElseGet(() -> new PermissionResponse(PermissionCatalog.idForCode(code), code, code, null)))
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

    private Map<UUID, Account> loadAuditAccounts(List<AuditLog> events) {
        List<UUID> ids = events.stream()
                .flatMap(event -> java.util.stream.Stream.of(event.getActorAccountId(), event.getTargetId()))
                .filter(java.util.Objects::nonNull)
                .distinct()
                .toList();
        return accountRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(Account::getId, Function.identity()));
    }

    private AuditLogResponse toAuditLogResponse(AuditLog event, Map<UUID, Account> accounts) {
        Account actor = accounts.get(event.getActorAccountId());
        Account target = accounts.get(event.getTargetId());
        return new AuditLogResponse(
                event.getId(),
                event.getActorAccountId(),
                actor == null ? null : actor.getFullName(),
                event.getTargetId(),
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

    private DataRetentionPolicyResponse toRetentionPolicyResponse(SystemPolicy policy) {
        Map<String, Object> valueMap = valueJsonbAsMap(policy);
        Integer retentionDays = null;
        if (valueMap.get("retentionDays") instanceof Number n) {
            retentionDays = n.intValue();
        } else if (policy.getValueText() != null) {
            try { retentionDays = Integer.parseInt(policy.getValueText()); } catch (NumberFormatException ignored) {}
        }
        ExpirationAction expirationAction = null;
        Object actionVal = valueMap.get("expirationAction");
        if (actionVal instanceof String s) {
            try { expirationAction = ExpirationAction.valueOf(s); } catch (IllegalArgumentException ignored) {}
        }
        return new DataRetentionPolicyResponse(
                policy.getId(),
                policy.getCode(),
                policy.getName(),
                retentionDays,
                expirationAction,
                policy.getDescription(),
                policy.getUpdatedBy(),
                policy.getUpdatedAt()
        );
    }

    private AdminSessionResponse toSessionResponse(
            RefreshTokenService.RefreshSessionView session,
            Account account) {
        return new AdminSessionResponse(
                session.tokenHash(),
                session.accountId(),
                account == null ? "—" : account.getFullName(),
                account == null ? null : account.getEmail(),
                session.deviceId(),
                session.ipAddress(),
                session.userAgent(),
                session.active(),
                session.createdAt(),
                session.expiresAt(),
                session.revokedAt()
        );
    }

    private Map<UUID, Account> loadSessionAccounts(List<RefreshTokenService.RefreshSessionView> sessions) {
        List<UUID> accountIds = sessions.stream()
                .map(RefreshTokenService.RefreshSessionView::accountId)
                .filter((id) -> id != null)
                .distinct()
                .toList();
        if (accountIds.isEmpty()) {
            return Map.of();
        }
        return accountRepository.findAllById(accountIds).stream()
                .collect(Collectors.toMap(Account::getId, Function.identity()));
    }

    private boolean matchesSessionKeyword(AdminSessionResponse session, String query) {
        if (!StringUtils.hasText(query)) {
            return true;
        }
        return List.of(
                        session.accountName(),
                        session.email(),
                        session.deviceId(),
                        session.ipAddress(),
                        session.userAgent())
                .stream()
                .filter(StringUtils::hasText)
                .anyMatch((value) -> value.toLowerCase().contains(query));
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

    private Map<String, Object> valueJsonbAsMap(SystemPolicy policy) {
        if (policy.getValueJsonb() == null || !policy.getValueJsonb().isObject()) {
            return Map.of();
        }
        return objectMapper.convertValue(policy.getValueJsonb(), new TypeReference<>() {});
    }
}
