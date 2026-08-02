package com.ventourkids.features.identity.config;

import com.ventourkids.features.identity.entity.AccountRole;
import com.ventourkids.features.identity.entity.Role;
import com.ventourkids.features.identity.repository.RoleRepository;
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
    void seedsMissingRolesWithPermissionsJsonb() {
        RoleRepository roleRepository = mock(RoleRepository.class);
        when(roleRepository.findByCode(any())).thenReturn(Optional.empty());
        when(roleRepository.save(any(Role.class))).thenAnswer(invocation -> invocation.getArgument(0));

        RbacBootstrapRunner runner = new RbacBootstrapRunner(roleRepository);
        runner.run(mock(ApplicationArguments.class));

        ArgumentCaptor<Role> roleCaptor = ArgumentCaptor.forClass(Role.class);
        verify(roleRepository, atLeastOnce()).save(roleCaptor.capture());
        assertThat(roleCaptor.getAllValues())
                .extracting(Role::getCode)
                .contains(AccountRole.ADMIN.name(), AccountRole.PARENT.name(), AccountRole.TOUR_GUIDE.name());

        Role admin = roleCaptor.getAllValues().stream()
                .filter(role -> AccountRole.ADMIN.name().equals(role.getCode()))
                .findFirst()
                .orElseThrow();
        assertThat(admin.getPermissions())
                .contains("ACCOUNT_MANAGE", "APPROVAL_VIEW", "LIVESTREAM_MANAGE", "MEDIA_VIEW");

        Role parent = roleCaptor.getAllValues().stream()
                .filter(role -> AccountRole.PARENT.name().equals(role.getCode()))
                .findFirst()
                .orElseThrow();
        assertThat(parent.getPermissions())
                .contains("MEDIA_UPLOAD", "MEDIA_VIEW", "INCIDENT_REPORT", "INCIDENT_VIEW_CHILD",
                        "ATTENDANCE_OPERATE", "LIVESTREAM_VIEW");

        Role teacher = roleCaptor.getAllValues().stream()
                .filter(role -> AccountRole.TEACHER.name().equals(role.getCode()))
                .findFirst()
                .orElseThrow();
        assertThat(teacher.getPermissions())
                .contains("FACE_ENROLLMENT_CAPTURE", "MEDIA_UPLOAD", "MEDIA_VIEW", "LIVESTREAM_VIEW",
                        "INCIDENT_REPORT", "INCIDENT_VIEW", "ATTENDANCE_OPERATE");

        Role tourGuide = roleCaptor.getAllValues().stream()
                .filter(role -> AccountRole.TOUR_GUIDE.name().equals(role.getCode()))
                .findFirst()
                .orElseThrow();
        assertThat(tourGuide.getPermissions())
                .contains("LIVESTREAM_MANAGE", "LIVESTREAM_VIEW", "ATTENDANCE_OPERATE",
                        "INCIDENT_REPORT", "INCIDENT_VIEW");
    }

    @Test
    void addsMissingDefaultPermissionsWithoutRemovingCustomOnes() {
        RoleRepository roleRepository = mock(RoleRepository.class);
        Role existing = new Role();
        existing.setCode(AccountRole.TOUR_OPERATOR_STAFF.name());
        existing.setPermissions(java.util.List.of("PROFILE_READ", "CUSTOM_ONLY"));
        when(roleRepository.findByCode(any())).thenReturn(Optional.of(existing));
        when(roleRepository.save(any(Role.class))).thenAnswer(invocation -> invocation.getArgument(0));

        RbacBootstrapRunner runner = new RbacBootstrapRunner(roleRepository);
        runner.run(mock(ApplicationArguments.class));

        verify(roleRepository, atLeastOnce()).save(existing);
        assertThat(existing.getPermissions())
                .contains("CUSTOM_ONLY", "ATTENDANCE_OPERATE", "OPERATIONPLAN_MANAGE");
    }
}
