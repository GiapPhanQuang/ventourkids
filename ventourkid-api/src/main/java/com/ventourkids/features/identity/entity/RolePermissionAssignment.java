package com.ventourkids.features.identity.entity;

import java.time.Instant;

/**
 * Legacy join entity — no longer persisted (permissions stored in roles.permissions jsonb).
 * Kept as a stub so existing service code compiles; usages should migrate to role.getPermissions().
 */
public class RolePermissionAssignment {

    private RolePermissionId id = new RolePermissionId();
    private Role role;
    private Permission permission;
    private Instant grantedAt;

    public RolePermissionAssignment() {}

    public RolePermissionId getId() { return id; }
    public void setId(RolePermissionId id) { this.id = id; }
    public Role getRole() { return role; }
    public void setRole(Role role) { this.role = role; }
    public Permission getPermission() { return permission; }
    public void setPermission(Permission permission) { this.permission = permission; }
    public Instant getGrantedAt() { return grantedAt; }
    public void setGrantedAt(Instant grantedAt) { this.grantedAt = grantedAt; }
}
