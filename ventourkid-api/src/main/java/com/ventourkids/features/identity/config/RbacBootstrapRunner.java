package com.ventourkids.features.identity.config;

import com.ventourkids.features.identity.entity.AccountRole;
import com.ventourkids.features.identity.entity.Role;
import com.ventourkids.features.identity.repository.RoleRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Ensures system roles exist. New roles are seeded with default {@code ROLE_GRANTS}.
 * Existing {@code roles.permissions} are merged additively with missing default grants
 * (never removes admin customizations). {@link PermissionCatalog} is metadata only.
 */
@Component
public class RbacBootstrapRunner implements ApplicationRunner {
    private static final Map<AccountRole, Set<String>> ROLE_GRANTS = roleGrants();

    private final RoleRepository roleRepository;

    public RbacBootstrapRunner(RoleRepository roleRepository) {
        this.roleRepository = roleRepository;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        for (AccountRole accountRole : AccountRole.values()) {
            Set<String> defaults = ROLE_GRANTS.getOrDefault(accountRole, Set.of());
            Role role = roleRepository.findByCode(accountRole.name())
                    .orElseGet(() -> roleRepository.save(newRole(accountRole)));
            mergeMissingPermissions(role, defaults);
        }
    }

    private void mergeMissingPermissions(Role role, Set<String> defaults) {
        LinkedHashSet<String> merged = new LinkedHashSet<>(role.getPermissions());
        int before = merged.size();
        merged.addAll(defaults);
        if (merged.size() == before) {
            return;
        }
        role.setPermissions(new ArrayList<>(merged));
        roleRepository.save(role);
    }

    private Role newRole(AccountRole accountRole) {
        Role role = new Role();
        role.setId(stableId("role:" + accountRole.name()));
        role.setCode(accountRole.name());
        role.setName(roleName(accountRole));
        role.setDescription(roleName(accountRole) + " account role");
        role.setSystemRole(true);
        role.setPermissions(new ArrayList<>(ROLE_GRANTS.getOrDefault(accountRole, Set.of())));
        return role;
    }

    private static Map<AccountRole, Set<String>> roleGrants() {
        Map<AccountRole, Set<String>> grants = new EnumMap<>(AccountRole.class);
        Set<String> base = Set.of("PROFILE_READ", "PROFILE_UPDATE", "DATA_ANONYMIZATION_REQUEST");
        for (AccountRole role : AccountRole.values()) {
            grants.put(role, base);
        }
        // ADMIN: device registry + resource admin; no live TRACKING_VIEW (feature/tracking policy).
        grants.put(AccountRole.ADMIN, Set.of(
                "PROFILE_READ", "PROFILE_UPDATE", "DATA_ANONYMIZATION_REQUEST",
                "DATA_ANONYMIZATION_APPROVE", "ACCOUNT_MANAGE",
                "DASHBOARD_ADMIN_VIEW", "SCHOOL_MANAGE", "USER_MANAGE", "ROLE_MANAGE",
                "APPROVAL_VIEW", "AUDIT_LOG_VIEW", "TOUR_VIEW", "GPS_DEVICE_MANAGE",
                "TOUR_REQUEST_VIEW", "TOUR_REQUEST_VIEW_OWN", "TOUR_REQUEST_VIEW_ASSIGNED",
                "TOUR_REQUEST_REVIEW", "ROSTER_VIEW", "DOCUMENT_REVIEW", "TEACHER_VIEW",
                "MESSAGE_VIEW", "BOOKING_VIEW", "BOOKING_MANAGE", "BOOKING_CONFIRM",
                "CONTRACT_VIEW", "CONTRACT_MANAGE", "CONTRACT_APPROVE", "LIVESTREAM_VIEW", "LIVESTREAM_MANAGE",
                "SESSION_MANAGE", "SYSTEM_POLICY_MANAGE", "DATA_RETENTION_MANAGE",
                "MEDIA_VIEW", "MEDIA_MODERATE",
                // ADR-05 catalog/registry/operation-plan permissions (§ tourcatalog, resource-management,
                // operation-plan-core) — restored 2026-07-21: missing here since this Java-driven bootstrap
                // became the sole source of roles.permissions, silently locking every role (incl. ADMIN)
                // out of these features. Admin always gets full VIEW+MANAGE across the board.
                "ACTIVITY_VIEW", "ACTIVITY_MANAGE", "DESTINATION_VIEW", "DESTINATION_MANAGE",
                "TOURPACKAGE_VIEW", "TOURPACKAGE_MANAGE",
                "TOURGUIDE_VIEW", "TOURGUIDE_MANAGE", "TRANSPORT_PROVIDER_VIEW", "TRANSPORT_PROVIDER_MANAGE",
                "VEHICLE_VIEW", "VEHICLE_MANAGE", "TRACKER_VIEW", "TRACKER_MANAGE",
                "OPERATIONPLAN_VIEW", "OPERATIONPLAN_MANAGE", "OPERATIONPLAN_APPROVE",
                "AI_CHATBOT_MANAGE", "BLOG_MANAGE", "MEDIA_MANAGE",
                "ATTENDANCE_OPERATE",
                "INCIDENT_REPORT", "INCIDENT_VIEW", "INCIDENT_VIEW_CHILD", "INCIDENT_MANAGE"));
        grants.put(AccountRole.PARENT, union(base,
                "TRACKING_VIEW", "LIVESTREAM_VIEW", "MEDIA_UPLOAD", "MEDIA_VIEW",
                "INCIDENT_REPORT", "INCIDENT_VIEW_CHILD", "ATTENDANCE_OPERATE"));
        grants.put(AccountRole.SCHOOL_REPRESENTATIVE, union(base,
                "DASHBOARD_SCHOOL_VIEW", "TOUR_VIEW", "TRACKING_VIEW", "TOUR_REQUEST_CREATE",
                "TOUR_REQUEST_VIEW", "TOUR_REQUEST_VIEW_OWN", "ROSTER_VIEW", "DOCUMENT_REVIEW",
                "TEACHER_VIEW", "MESSAGE_VIEW", "LIVESTREAM_VIEW", "ATTENDANCE_OPERATE"));
        // TOURPACKAGE_VIEW: sale cần tham chiếu gói tour có sẵn khi tạo booking OFFLINE (ADR-ALT-01).
        // ACTIVITY_VIEW + DESTINATION_VIEW: sale cần xem catalog hoạt động/điểm đến khi tạo đề xuất.
        grants.put(AccountRole.SALES_STAFF, union(base,
                "DASHBOARD_STAFF_VIEW", "TOUR_VIEW", "TOUR_REQUEST_VIEW_ASSIGNED",
                "BOOKING_VIEW", "BOOKING_MANAGE", "CONTRACT_VIEW", "CONTRACT_MANAGE",
                "LIVESTREAM_VIEW", "ROSTER_VIEW",
                "DESTINATION_VIEW", "ACTIVITY_VIEW", "TOURPACKAGE_VIEW"));
        // Đủ VIEW registry (V46) + full catalog quản lý (V39) + duyệt Operation Plan (V44, APPROVE
        // không MANAGE — operator giữ MANAGE) — TM không tự tay quản lý guide/provider/vehicle/tracker.
        grants.put(AccountRole.TOUR_MANAGER, union(base,
                "DASHBOARD_STAFF_VIEW", "TOUR_VIEW", "TRACKING_VIEW", "APPROVAL_VIEW",
                "TOUR_REQUEST_VIEW_ASSIGNED", "TOUR_REQUEST_REVIEW", "BOOKING_VIEW",
                "BOOKING_MANAGE", "BOOKING_CONFIRM", "CONTRACT_VIEW", "CONTRACT_MANAGE",
                "CONTRACT_APPROVE",
                "LIVESTREAM_VIEW", "LIVESTREAM_MANAGE", "MEDIA_VIEW", "MEDIA_MODERATE",
                "INCIDENT_VIEW", "INCIDENT_MANAGE",
                "DATA_RETENTION_MANAGE", "TRACKING_ALERT_MANAGE", "TRACKING_POLICY_MANAGE",
                "TRACKING_INCIDENT_MANAGE", "TRACKING_STAFF_MANAGE", "ROSTER_VIEW",
                "DESTINATION_VIEW", "DESTINATION_MANAGE", "ACTIVITY_VIEW", "ACTIVITY_MANAGE",
                "TOURPACKAGE_VIEW", "TOURPACKAGE_MANAGE",
                "TOURGUIDE_VIEW", "TRANSPORT_PROVIDER_VIEW", "VEHICLE_VIEW", "TRACKER_VIEW",
                "OPERATIONPLAN_VIEW", "OPERATIONPLAN_APPROVE", "ATTENDANCE_OPERATE"));
        // VEHICLE_MANAGE/TRACKER_MANAGE riêng cho operator (V46 — tự đăng ký xe/tracker mới không
        // chờ admin); OPERATIONPLAN_MANAGE (không APPROVE — TM giữ duyệt).
        // TOURGUIDE_MANAGE (2026-07-24): operator cần tự thêm HDV không thuộc biên chế công ty
        // (đăng ký nhanh tên+SĐT) ngay trong Operation Plan — không chờ Admin, cùng tinh thần
        // VEHICLE_MANAGE/TRACKER_MANAGE tự phục vụ đã có sẵn ở dòng dưới.
        grants.put(AccountRole.TOUR_OPERATOR_STAFF, union(base,
                "DASHBOARD_STAFF_VIEW", "TOUR_VIEW", "TRACKING_VIEW", "ROSTER_VIEW",
                "TOUR_REQUEST_VIEW_ASSIGNED", "BOOKING_VIEW", "BOOKING_MANAGE",
                "LIVESTREAM_VIEW", "MEDIA_VIEW", "MEDIA_MODERATE", "TRACKING_ASSIGN",
                "DESTINATION_VIEW", "ACTIVITY_VIEW", "TOURPACKAGE_VIEW", "TOURPACKAGE_MANAGE",
                "TOURGUIDE_VIEW", "TOURGUIDE_MANAGE", "TRANSPORT_PROVIDER_VIEW", "VEHICLE_VIEW", "VEHICLE_MANAGE",
                "TRACKER_VIEW", "TRACKER_MANAGE", "OPERATIONPLAN_VIEW", "OPERATIONPLAN_MANAGE",
                "ATTENDANCE_OPERATE", "INCIDENT_VIEW"));
        grants.put(AccountRole.TEACHER, union(base,
                "DASHBOARD_STAFF_VIEW", "TOUR_VIEW", "TRACKING_VIEW", "ROSTER_VIEW",
                "DOCUMENT_REVIEW", "LIVESTREAM_VIEW", "MEDIA_UPLOAD", "MEDIA_VIEW",
                "FACE_ENROLLMENT_CAPTURE", "ATTENDANCE_OPERATE", "INCIDENT_REPORT", "INCIDENT_VIEW"));
        grants.put(AccountRole.TOUR_GUIDE, union(base,
                "DASHBOARD_STAFF_VIEW", "TOUR_VIEW", "TRACKING_VIEW", "ROSTER_VIEW",
                "LIVESTREAM_VIEW", "LIVESTREAM_MANAGE", "MEDIA_UPLOAD", "MEDIA_VIEW", "MEDIA_MODERATE",
                "TRACKING_REPLACE", "TRACKING_ALERT_MANAGE", "TRACKING_INCIDENT_MANAGE",
                "ATTENDANCE_OPERATE", "INCIDENT_REPORT", "INCIDENT_VIEW"));
        return grants;
    }

    /** Public catalog of all known permission codes (for admin UI). */
    public static List<String> allPermissionCodes() {
        LinkedHashSet<String> codes = new LinkedHashSet<>();
        ROLE_GRANTS.values().forEach(codes::addAll);
        return List.copyOf(codes);
    }

    private static Set<String> union(Set<String> base, String... extra) {
        LinkedHashSet<String> values = new LinkedHashSet<>(base);
        values.addAll(List.of(extra));
        return Set.copyOf(values);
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
}
