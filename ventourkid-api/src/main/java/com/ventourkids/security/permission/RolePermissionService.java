package com.ventourkids.security.permission;

import com.ventourkids.features.identity.entity.AccountRole;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class RolePermissionService {
    private static final Set<AccountPermission> DEFAULT_AUTHENTICATED_PERMISSIONS = immutableSet(EnumSet.of(
            AccountPermission.PROFILE_READ,
            AccountPermission.PROFILE_UPDATE,
            AccountPermission.DATA_ANONYMIZATION_REQUEST
    ));

    private static final Map<AccountRole, Set<AccountPermission>> ROLE_PERMISSIONS = rolePermissions();

    public Set<AccountPermission> permissionsFor(AccountRole role) {
        return ROLE_PERMISSIONS.getOrDefault(role, Set.of());
    }

    public Collection<String> permissionCodesFor(AccountRole role) {
        return permissionsFor(role).stream()
                .map(AccountPermission::authority)
                .sorted()
                .toList();
    }

    public Collection<SimpleGrantedAuthority> authoritiesFor(String roleName) {
        AccountRole role = parseRole(roleName);
        if (role == null) {
            return List.of();
        }

        Collection<SimpleGrantedAuthority> authorities = new ArrayList<>();
        authorities.add(new SimpleGrantedAuthority("ROLE_" + role.name()));
        permissionsFor(role).stream()
                .map(AccountPermission::authority)
                .map(SimpleGrantedAuthority::new)
                .forEach(authorities::add);
        return authorities;
    }

    private static Map<AccountRole, Set<AccountPermission>> rolePermissions() {
        Map<AccountRole, Set<AccountPermission>> permissions = new EnumMap<>(AccountRole.class);
        for (AccountRole role : AccountRole.values()) {
            permissions.put(role, DEFAULT_AUTHENTICATED_PERMISSIONS);
        }

        EnumSet<AccountPermission> adminPermissions = EnumSet.copyOf(DEFAULT_AUTHENTICATED_PERMISSIONS);
        adminPermissions.add(AccountPermission.ACCOUNT_MANAGE);
        adminPermissions.add(AccountPermission.DATA_ANONYMIZATION_APPROVE);
        permissions.put(AccountRole.ADMIN, immutableSet(adminPermissions));
        return Collections.unmodifiableMap(permissions);
    }

    private static Set<AccountPermission> immutableSet(EnumSet<AccountPermission> permissions) {
        return Collections.unmodifiableSet(EnumSet.copyOf(permissions));
    }

    private AccountRole parseRole(String roleName) {
        try {
            return AccountRole.valueOf(roleName);
        } catch (RuntimeException exception) {
            return null;
        }
    }
}
