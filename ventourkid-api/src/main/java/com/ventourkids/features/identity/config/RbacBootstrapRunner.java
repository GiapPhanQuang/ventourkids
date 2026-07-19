package com.ventourkids.features.identity.config;

import com.ventourkids.features.identity.entity.AccountRole;
import com.ventourkids.features.identity.entity.Permission;
import com.ventourkids.features.identity.entity.Role;
import com.ventourkids.features.identity.entity.RolePermissionAssignment;
import com.ventourkids.features.identity.entity.RolePermissionId;
import com.ventourkids.features.identity.repository.RoleRepository;
import com.ventourkids.management.admin.repository.PermissionRepository;
import com.ventourkids.management.admin.repository.RolePermissionAssignmentRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Component
public class RbacBootstrapRunner implements ApplicationRunner {
    private static final Map<String, PermissionSeed> PERMISSIONS = permissions();
    private static final Map<AccountRole, Set<String>> ROLE_GRANTS = roleGrants();

    private final RoleRepository roleRepository;
    private final PermissionRepository permissionRepository;
    private final RolePermissionAssignmentRepository rolePermissionRepository;

    public RbacBootstrapRunner(
            RoleRepository roleRepository,
            PermissionRepository permissionRepository,
            RolePermissionAssignmentRepository rolePermissionRepository) {
        this.roleRepository = roleRepository;
        this.permissionRepository = permissionRepository;
        this.rolePermissionRepository = rolePermissionRepository;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        Map<AccountRole, Role> roles = ensureRoles();
        Map<String, Permission> permissions = ensurePermissions();
        ensureRolePermissions(roles, permissions);
        removeForbiddenTrackingGrants(roles, permissions);
    }

    private Map<AccountRole, Role> ensureRoles() {
        Map<AccountRole, Role> roles = new EnumMap<>(AccountRole.class);
        for (AccountRole accountRole : AccountRole.values()) {
            Role role = roleRepository.findByCode(accountRole.name())
                    .orElseGet(() -> roleRepository.save(newRole(accountRole)));
            roles.put(accountRole, role);
        }
        return roles;
    }

    private Role newRole(AccountRole accountRole) {
        Role role = new Role();
        role.setId(stableId("role:" + accountRole.name()));
        role.setCode(accountRole.name());
        role.setName(roleName(accountRole));
        role.setDescription(roleName(accountRole) + " account role");
        role.setSystemRole(true);
        return role;
    }

    private Map<String, Permission> ensurePermissions() {
        Map<String, Permission> permissions = new LinkedHashMap<>();
        PERMISSIONS.forEach((code, seed) -> {
            Permission permission = permissionRepository.findByCode(code)
                    .orElseGet(() -> permissionRepository.save(newPermission(code, seed)));
            permissions.put(code, permission);
        });
        return permissions;
    }

    private Permission newPermission(String code, PermissionSeed seed) {
        Permission permission = new Permission();
        permission.setId(stableId("permission:" + code));
        permission.setCode(code);
        permission.setName(seed.name());
        permission.setDescription(seed.description());
        return permission;
    }

    private void ensureRolePermissions(Map<AccountRole, Role> roles, Map<String, Permission> permissions) {
        ROLE_GRANTS.forEach((roleCode, permissionCodes) -> {
            Role role = roles.get(roleCode);
            if (role == null) {
                return;
            }
            for (String permissionCode : permissionCodes) {
                Permission permission = permissions.get(permissionCode);
                if (permission == null) {
                    continue;
                }
                RolePermissionId id = new RolePermissionId(role.getId(), permission.getId());
                if (rolePermissionRepository.existsById(id)) {
                    continue;
                }
                RolePermissionAssignment assignment = new RolePermissionAssignment();
                assignment.setId(id);
                assignment.setRole(role);
                assignment.setPermission(permission);
                rolePermissionRepository.save(assignment);
            }
        });
    }

    private static Map<String, PermissionSeed> permissions() {
        Map<String, PermissionSeed> permissions = new LinkedHashMap<>();
        put(permissions, "PROFILE_READ", "Read own profile", "Read the authenticated account profile");
        put(permissions, "PROFILE_UPDATE", "Update own profile", "Update the authenticated account profile");
        put(permissions, "DATA_ANONYMIZATION_REQUEST", "Request anonymization", "Request account anonymization");
        put(permissions, "DATA_ANONYMIZATION_APPROVE", "Approve anonymization", "Approve account anonymization requests");
        put(permissions, "ACCOUNT_MANAGE", "Manage accounts", "Lock, unlock, and assign account roles");
        put(permissions, "DASHBOARD_ADMIN_VIEW", "View admin dashboard", "Access the administrator dashboard");
        put(permissions, "DASHBOARD_SCHOOL_VIEW", "View school dashboard", "Access the school dashboard");
        put(permissions, "DASHBOARD_STAFF_VIEW", "View staff dashboard", "Access the operational staff dashboard");
        put(permissions, "SCHOOL_MANAGE", "Manage schools", "Create and maintain school records");
        put(permissions, "USER_MANAGE", "Manage users", "View and maintain user accounts");
        put(permissions, "ROLE_MANAGE", "Manage roles", "Configure roles and permissions");
        put(permissions, "APPROVAL_VIEW", "View approvals", "Review administrative approval requests");
        put(permissions, "AUDIT_LOG_VIEW", "View audit logs", "Review security and administration audit logs");
        put(permissions, "TOUR_VIEW", "View tours", "View tour information");
        put(permissions, "TRACKING_VIEW", "View tracking", "View live tour tracking");
        put(permissions, "GPS_DEVICE_MANAGE", "Manage GPS devices", "Provision, rotate, and revoke GPS devices");
        put(permissions, "TRACKING_ASSIGN", "Assign GPS trackers", "Assign GPS devices to operation vehicles");
        put(permissions, "TRACKING_REPLACE", "Replace GPS trackers", "Replace a failed GPS device using a signed QR code");
        put(permissions, "TRACKING_ALERT_MANAGE", "Manage tracking alerts", "Acknowledge and resolve safety alerts");
        put(permissions, "TRACKING_POLICY_MANAGE", "Manage tracking policies", "Configure operation tracking thresholds");
        put(permissions, "TRACKING_INCIDENT_MANAGE", "Manage tracking incidents", "Create and review tracking incidents");
        put(permissions, "TRACKING_STAFF_MANAGE", "Manage tracking staff", "Assign operational staff to an operation plan");
        put(permissions, "TOUR_REQUEST_CREATE", "Create tour requests", "Create tour booking requests");
        put(permissions, "TOUR_REQUEST_VIEW", "View tour requests", "View and process tour requests");
        put(permissions, "TOUR_REQUEST_VIEW_OWN", "View own tour requests", "View own submitted tour requests");
        put(permissions, "TOUR_REQUEST_VIEW_ASSIGNED", "View assigned tour requests", "View assigned tour requests");
        put(permissions, "TOUR_REQUEST_REVIEW", "Review tour requests", "Review and approve tour requests");
        put(permissions, "BOOKING_VIEW", "View bookings", "View tour bookings");
        put(permissions, "BOOKING_MANAGE", "Manage bookings", "Manage tour bookings");
        put(permissions, "BOOKING_CONFIRM", "Confirm bookings", "Confirm tour bookings");
        put(permissions, "CONTRACT_VIEW", "View contracts", "View booking contracts");
        put(permissions, "CONTRACT_MANAGE", "Manage contracts", "Manage booking contracts");
        put(permissions, "ROSTER_VIEW", "View rosters", "View tour participant rosters");
        put(permissions, "DOCUMENT_REVIEW", "Review documents", "Review tour documents and consent records");
        put(permissions, "TEACHER_VIEW", "View teachers", "View teacher records");
        put(permissions, "MESSAGE_VIEW", "View messages", "Access platform messaging");
        put(permissions, "LIVESTREAM_VIEW", "View livestream", "Watch live tour streams");
        put(permissions, "LIVESTREAM_MANAGE", "Manage livestream", "Start and stop live tour streams");
        put(permissions, "SESSION_MANAGE", "Manage sessions", "View and invalidate active sessions");
        put(permissions, "SYSTEM_POLICY_MANAGE", "Manage system policies", "Configure global system policies");
        put(permissions, "DATA_RETENTION_MANAGE", "Manage data retention", "Configure data retention policies");
        put(permissions, "MEDIA_UPLOAD", "Upload tour media", "Upload tour photos and videos for moderation");
        put(permissions, "MEDIA_VIEW", "View tour media", "View approved tour media timeline");
        put(permissions, "MEDIA_MODERATE", "Moderate tour media", "Review, approve, or reject uploaded tour media");
        return permissions;
    }

    private static Map<AccountRole, Set<String>> roleGrants() {
        Map<AccountRole, Set<String>> grants = new EnumMap<>(AccountRole.class);
        Set<String> base = Set.of("PROFILE_READ", "PROFILE_UPDATE", "DATA_ANONYMIZATION_REQUEST");
        for (AccountRole role : AccountRole.values()) {
            grants.put(role, base);
        }
        grants.put(AccountRole.ADMIN, Set.of(
                "PROFILE_READ", "PROFILE_UPDATE", "DATA_ANONYMIZATION_REQUEST",
                "DATA_ANONYMIZATION_APPROVE", "ACCOUNT_MANAGE",
                "DASHBOARD_ADMIN_VIEW", "SCHOOL_MANAGE", "USER_MANAGE", "ROLE_MANAGE",
                "APPROVAL_VIEW", "AUDIT_LOG_VIEW", "TOUR_VIEW", "GPS_DEVICE_MANAGE",
                "TOUR_REQUEST_VIEW", "TOUR_REQUEST_VIEW_OWN", "TOUR_REQUEST_VIEW_ASSIGNED",
                "TOUR_REQUEST_REVIEW", "ROSTER_VIEW", "DOCUMENT_REVIEW", "TEACHER_VIEW",
                "MESSAGE_VIEW", "BOOKING_VIEW", "BOOKING_MANAGE", "BOOKING_CONFIRM",
                "CONTRACT_VIEW", "CONTRACT_MANAGE", "LIVESTREAM_VIEW", "LIVESTREAM_MANAGE",
                "SESSION_MANAGE", "SYSTEM_POLICY_MANAGE", "DATA_RETENTION_MANAGE",
                "MEDIA_VIEW", "MEDIA_MODERATE"));
        grants.put(AccountRole.PARENT, union(base,
                "TRACKING_VIEW", "LIVESTREAM_VIEW", "MEDIA_UPLOAD", "MEDIA_VIEW"));
        grants.put(AccountRole.SCHOOL_REPRESENTATIVE, union(base,
                "DASHBOARD_SCHOOL_VIEW", "TOUR_VIEW", "TRACKING_VIEW", "TOUR_REQUEST_CREATE",
                "TOUR_REQUEST_VIEW", "TOUR_REQUEST_VIEW_OWN", "ROSTER_VIEW", "DOCUMENT_REVIEW",
                "TEACHER_VIEW", "MESSAGE_VIEW", "LIVESTREAM_VIEW"));
        grants.put(AccountRole.SALES_STAFF, union(base,
                "DASHBOARD_STAFF_VIEW", "TOUR_VIEW", "TOUR_REQUEST_VIEW_ASSIGNED",
                "BOOKING_VIEW", "CONTRACT_VIEW", "LIVESTREAM_VIEW"));
        grants.put(AccountRole.TOUR_MANAGER, union(base,
                "DASHBOARD_STAFF_VIEW", "TOUR_VIEW", "TRACKING_VIEW", "APPROVAL_VIEW",
                "TOUR_REQUEST_VIEW_ASSIGNED", "TOUR_REQUEST_REVIEW", "BOOKING_VIEW",
                "BOOKING_MANAGE", "BOOKING_CONFIRM", "CONTRACT_VIEW", "CONTRACT_MANAGE",
                "LIVESTREAM_VIEW", "LIVESTREAM_MANAGE", "MEDIA_VIEW", "MEDIA_MODERATE",
                "DATA_RETENTION_MANAGE", "TRACKING_ALERT_MANAGE", "TRACKING_POLICY_MANAGE",
                "TRACKING_INCIDENT_MANAGE", "TRACKING_STAFF_MANAGE"));
        grants.put(AccountRole.TOUR_OPERATOR_STAFF, union(base,
                "DASHBOARD_STAFF_VIEW", "TOUR_VIEW", "TRACKING_VIEW", "ROSTER_VIEW",
                "TOUR_REQUEST_VIEW_ASSIGNED", "BOOKING_VIEW", "BOOKING_MANAGE",
                "LIVESTREAM_VIEW", "MEDIA_VIEW", "MEDIA_MODERATE", "TRACKING_ASSIGN"));
        grants.put(AccountRole.TEACHER, union(base,
                "DASHBOARD_STAFF_VIEW", "TOUR_VIEW", "TRACKING_VIEW", "ROSTER_VIEW",
                "DOCUMENT_REVIEW", "LIVESTREAM_VIEW", "MEDIA_UPLOAD", "MEDIA_VIEW"));
        grants.put(AccountRole.TOUR_GUIDE, union(base,
                "DASHBOARD_STAFF_VIEW", "TOUR_VIEW", "TRACKING_VIEW", "ROSTER_VIEW",
                "LIVESTREAM_VIEW", "LIVESTREAM_MANAGE", "MEDIA_UPLOAD", "MEDIA_VIEW", "MEDIA_MODERATE",
                "TRACKING_REPLACE", "TRACKING_ALERT_MANAGE", "TRACKING_INCIDENT_MANAGE"));
        return grants;
    }

    private void removeForbiddenTrackingGrants(
            Map<AccountRole, Role> roles,
            Map<String, Permission> permissions) {
        Role admin = roles.get(AccountRole.ADMIN);
        Permission trackingView = permissions.get("TRACKING_VIEW");
        if (admin != null && trackingView != null) {
            rolePermissionRepository.deleteById(new RolePermissionId(admin.getId(), trackingView.getId()));
        }
    }

    private static Set<String> union(Set<String> base, String... extra) {
        java.util.LinkedHashSet<String> values = new java.util.LinkedHashSet<>(base);
        values.addAll(List.of(extra));
        return Set.copyOf(values);
    }

    private static void put(Map<String, PermissionSeed> permissions, String code, String name, String description) {
        permissions.put(code, new PermissionSeed(name, description));
    }

    private static UUID stableId(String value) {
        return UUID.nameUUIDFromBytes(("ventourkids:" + value).getBytes(StandardCharsets.UTF_8));
    }

    private static String roleName(AccountRole role) {
        String lower = role.name().toLowerCase(java.util.Locale.ROOT).replace('_', ' ');
        return java.util.Arrays.stream(lower.split(" "))
                .map(part -> part.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + part.substring(1))
                .reduce((left, right) -> left + " " + right)
                .orElse(role.name());
    }

    private record PermissionSeed(String name, String description) {
    }
}
