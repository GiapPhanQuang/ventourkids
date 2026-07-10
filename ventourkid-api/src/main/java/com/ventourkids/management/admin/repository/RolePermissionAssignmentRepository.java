package com.ventourkids.management.admin.repository;

import com.ventourkids.features.identity.entity.RolePermissionAssignment;
import com.ventourkids.features.identity.entity.RolePermissionId;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface RolePermissionAssignmentRepository extends JpaRepository<RolePermissionAssignment, RolePermissionId> {
    List<RolePermissionAssignment> findByRole_IdOrderByPermission_Code(UUID roleId);

    void deleteByRole_Id(UUID roleId);
}
