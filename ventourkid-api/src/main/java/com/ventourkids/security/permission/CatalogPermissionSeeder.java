package com.ventourkids.security.permission;

import com.ventourkids.features.identity.entity.Permission;
import com.ventourkids.features.identity.entity.Role;
import com.ventourkids.features.identity.entity.RolePermissionAssignment;
import com.ventourkids.features.identity.entity.RolePermissionId;
import com.ventourkids.features.identity.repository.RoleRepository;
import com.ventourkids.management.admin.repository.PermissionRepository;
import com.ventourkids.management.admin.repository.RolePermissionAssignmentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Idempotently seeds the catalog management permissions (ADR-05) and the default
 * role grants (EDS-000 §16 authorization matrix) at application startup.
 *
 * <p>Only missing rows are inserted — existing permissions and grants are never
 * updated or deleted, so any customization an admin made via the (future) Role &amp;
 * Permission UI is preserved. Roles are never created here: if a role row is
 * missing, the grant is skipped with a warning (roles are seeded elsewhere).</p>
 */
@Component
public class CatalogPermissionSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(CatalogPermissionSeeder.class);

    static final String DESTINATION_VIEW = "DESTINATION_VIEW";
    static final String DESTINATION_MANAGE = "DESTINATION_MANAGE";
    static final String ACTIVITY_VIEW = "ACTIVITY_VIEW";
    static final String ACTIVITY_MANAGE = "ACTIVITY_MANAGE";
    static final String TOURPACKAGE_VIEW = "TOURPACKAGE_VIEW";
    static final String TOURPACKAGE_MANAGE = "TOURPACKAGE_MANAGE";

    private final PermissionRepository permissionRepository;
    private final RoleRepository roleRepository;
    private final RolePermissionAssignmentRepository rolePermissionAssignmentRepository;

    public CatalogPermissionSeeder(PermissionRepository permissionRepository,
            RoleRepository roleRepository,
            RolePermissionAssignmentRepository rolePermissionAssignmentRepository) {
        this.permissionRepository = permissionRepository;
        this.roleRepository = roleRepository;
        this.rolePermissionAssignmentRepository = rolePermissionAssignmentRepository;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        Map<String, Permission> permissions = seedPermissions();

        List<String> destinationAndActivity = List.of(
                DESTINATION_VIEW, DESTINATION_MANAGE, ACTIVITY_VIEW, ACTIVITY_MANAGE);
        List<String> tourPackage = List.of(TOURPACKAGE_VIEW, TOURPACKAGE_MANAGE);

        grant("TOUR_MANAGER", destinationAndActivity, permissions);
        grant("TOUR_OPERATOR_STAFF", tourPackage, permissions);
        // Sales Staff soạn lịch trình khi tạo đề xuất (CreateProposalPage): cần VIEW để chọn
        // activity/destination có sẵn, và MANAGE để thêm mới inline khi catalog còn thiếu
        // (luồng offline sale tự quản — quyết định BA/SA 2026-07-13).
        grant("SALES_STAFF", destinationAndActivity, permissions);
        grant("ADMIN", destinationAndActivity, permissions);
        grant("ADMIN", tourPackage, permissions);
    }

    private Map<String, Permission> seedPermissions() {
        Map<String, String[]> definitions = new LinkedHashMap<>();
        definitions.put(DESTINATION_VIEW, new String[] {
                "View destinations", "Allows viewing destination partner catalog entries." });
        definitions.put(DESTINATION_MANAGE, new String[] {
                "Manage destinations", "Allows creating, updating, activating and deactivating destination partners." });
        definitions.put(ACTIVITY_VIEW, new String[] {
                "View activities", "Allows viewing activity catalog entries." });
        definitions.put(ACTIVITY_MANAGE, new String[] {
                "Manage activities", "Allows creating, updating, activating and deactivating activities." });
        definitions.put(TOURPACKAGE_VIEW, new String[] {
                "View tour packages", "Allows viewing tour package catalog entries." });
        definitions.put(TOURPACKAGE_MANAGE, new String[] {
                "Manage tour packages", "Allows creating, updating and changing status of tour packages." });

        Map<String, Permission> byCode = new LinkedHashMap<>();
        definitions.forEach((code, nameAndDescription) -> {
            Permission permission = permissionRepository.findByCode(code).orElseGet(() -> {
                Permission created = new Permission();
                created.setCode(code);
                created.setName(nameAndDescription[0]);
                created.setDescription(nameAndDescription[1]);
                Permission saved = permissionRepository.save(created);
                log.info("Seeded catalog permission {}", code);
                return saved;
            });
            byCode.put(code, permission);
        });
        return byCode;
    }

    private void grant(String roleCode, List<String> permissionCodes, Map<String, Permission> permissions) {
        Optional<Role> role = roleRepository.findByCode(roleCode);
        if (role.isEmpty()) {
            log.warn("Role {} does not exist — skipping default grant of {} (roles are not created by this seeder)",
                    roleCode, permissionCodes);
            return;
        }
        for (String permissionCode : permissionCodes) {
            Permission permission = permissions.get(permissionCode);
            RolePermissionId id = new RolePermissionId(role.get().getId(), permission.getId());
            if (rolePermissionAssignmentRepository.existsById(id)) {
                continue;
            }
            RolePermissionAssignment assignment = new RolePermissionAssignment();
            assignment.setRole(role.get());
            assignment.setPermission(permission);
            rolePermissionAssignmentRepository.save(assignment);
            log.info("Granted {} to role {}", permissionCode, roleCode);
        }
    }
}
