package com.ventourkids.features.identity.config;

import com.ventourkids.features.identity.entity.AccountRole;
import com.ventourkids.features.identity.entity.Permission;
import com.ventourkids.features.identity.entity.Role;
import com.ventourkids.features.identity.entity.RolePermissionAssignment;
import com.ventourkids.features.identity.repository.RoleRepository;
import com.ventourkids.management.admin.repository.PermissionRepository;
import com.ventourkids.management.admin.repository.RolePermissionAssignmentRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.ApplicationArguments;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RbacBootstrapRunnerTest {

    @Test
    void seedsMissingRolesPermissionsAndRoleGrants() {
        RoleRepository roleRepository = mock(RoleRepository.class);
        PermissionRepository permissionRepository = mock(PermissionRepository.class);
        RolePermissionAssignmentRepository rolePermissionRepository = mock(RolePermissionAssignmentRepository.class);
        when(roleRepository.findByCode(any())).thenReturn(Optional.empty());
        when(roleRepository.save(any(Role.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(permissionRepository.findByCode(any())).thenReturn(Optional.empty());
        when(permissionRepository.save(any(Permission.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(rolePermissionRepository.existsById(any())).thenReturn(false);

        RbacBootstrapRunner runner = new RbacBootstrapRunner(
                roleRepository,
                permissionRepository,
                rolePermissionRepository);

        runner.run(mock(ApplicationArguments.class));

        ArgumentCaptor<Role> roleCaptor = ArgumentCaptor.forClass(Role.class);
        verify(roleRepository, atLeastOnce()).save(roleCaptor.capture());
        assertThat(roleCaptor.getAllValues())
                .extracting(Role::getCode)
                .contains(AccountRole.ADMIN.name(), AccountRole.PARENT.name(), AccountRole.TOUR_GUIDE.name());

        ArgumentCaptor<Permission> permissionCaptor = ArgumentCaptor.forClass(Permission.class);
        verify(permissionRepository, atLeastOnce()).save(permissionCaptor.capture());
        assertThat(permissionCaptor.getAllValues())
                .extracting(Permission::getCode)
                .contains("ACCOUNT_MANAGE", "APPROVAL_VIEW", "LIVESTREAM_MANAGE", "MEDIA_VIEW");

        ArgumentCaptor<RolePermissionAssignment> grantCaptor =
                ArgumentCaptor.forClass(RolePermissionAssignment.class);
        verify(rolePermissionRepository, atLeastOnce()).save(grantCaptor.capture());
        assertThat(grantCaptor.getAllValues())
                .anySatisfy(grant -> {
                    assertThat(grant.getRole().getCode()).isEqualTo("ADMIN");
                    assertThat(grant.getPermission().getCode()).isEqualTo("ACCOUNT_MANAGE");
                })
                .anySatisfy(grant -> {
                    assertThat(grant.getRole().getCode()).isEqualTo("TOUR_GUIDE");
                    assertThat(grant.getPermission().getCode()).isEqualTo("LIVESTREAM_MANAGE");
                })
                .anySatisfy(grant -> {
                    assertThat(grant.getRole().getCode()).isEqualTo("TOUR_GUIDE");
                    assertThat(grant.getPermission().getCode()).isEqualTo("LIVESTREAM_VIEW");
                });
    }
}
