package com.ventourkids.features.parent.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.common.validation.PhoneNumberValidator;
import com.ventourkids.features.identity.repository.AccountRepository;
import com.ventourkids.features.identity.repository.AccountRoleAssignmentRepository;
import com.ventourkids.features.identity.repository.RoleRepository;
import com.ventourkids.features.identity.repository.UserProfileRepository;
import com.ventourkids.features.parent.config.ParentInvitationProperties;
import com.ventourkids.features.parent.dto.ParentInvitationRequest;
import com.ventourkids.features.parent.repository.ParentInvitationRepository;
import com.ventourkids.integration.email.EmailClient;
import com.ventourkids.integration.sms.SmsClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

/**
 * Unit test cho {@link ParentInvitationService} — cổng batch mời phụ huynh (Track A): chặn danh sách
 * rỗng/quá lớn, kiểm tra quyền, và tồn tại operation plan trước khi xử lý từng học sinh.
 */
@ExtendWith(MockitoExtension.class)
class ParentInvitationServiceTest {

    @Mock private InvitationAuthorizationService authorizationService;
    @Mock private AccountRepository accountRepository;
    @Mock private AccountRoleAssignmentRepository roleAssignmentRepository;
    @Mock private RoleRepository roleRepository;
    @Mock private UserProfileRepository userProfileRepository;
    @Mock private ParentInvitationRepository invitationRepository;
    @Mock private SmsClient smsClient;
    @Mock private EmailClient emailClient;
    @Mock private PhoneNumberValidator phoneNumberValidator;
    @Mock private JdbcTemplate jdbcTemplate;
    @Mock private ApplicationEventPublisher eventPublisher;

    private final UUID actorId = UUID.randomUUID();
    private final UUID planId = UUID.randomUUID();
    private final Set<String> authorities = Set.of("PARENT_INVITE");

    private ParentInvitationProperties props(int maxRosterIds) {
        return new ParentInvitationProperties(
                72, 900L, 32, maxRosterIds, 60L,
                "https://ventourkids.example", "{url}", "{url}", false);
    }

    private ParentInvitationService service(int maxRosterIds) {
        return new ParentInvitationService(
                authorizationService, accountRepository, roleAssignmentRepository, roleRepository,
                userProfileRepository, invitationRepository, smsClient, emailClient, props(maxRosterIds),
                phoneNumberValidator, jdbcTemplate, eventPublisher);
    }

    @Test
    void inviteRejectsNullRequest() {
        assertThatThrownBy(() -> service(50).invite(actorId, authorities, planId, null))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("rosterStudentIds must not be empty");
    }

    @Test
    void inviteRejectsEmptyRosterStudentIds() {
        ParentInvitationRequest request = new ParentInvitationRequest(List.of());

        assertThatThrownBy(() -> service(50).invite(actorId, authorities, planId, request))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("rosterStudentIds must not be empty");
    }

    @Test
    void inviteRejectsBatchExceedingMax() {
        ParentInvitationRequest request = new ParentInvitationRequest(
                List.of(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()));

        assertThatThrownBy(() -> service(2).invite(actorId, authorities, planId, request))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("Batch size exceeds maximum");
    }

    @Test
    void inviteFailsWhenActorNotAuthorized() {
        ParentInvitationRequest request = new ParentInvitationRequest(List.of(UUID.randomUUID()));
        doThrow(new AppException("PAR_INVITE_FORBIDDEN", "not allowed", HttpStatus.FORBIDDEN))
                .when(authorizationService).assertCanInvite(actorId, authorities, planId);

        assertThatThrownBy(() -> service(50).invite(actorId, authorities, planId, request))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("not allowed");
    }

    @Test
    void inviteFailsWhenOperationPlanMissing() {
        ParentInvitationRequest request = new ParentInvitationRequest(List.of(UUID.randomUUID()));
        // authorization passes (void mock), plan existence query returns nothing
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), any())).thenReturn(List.of());

        assertThatThrownBy(() -> service(50).invite(actorId, authorities, planId, request))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("Operation plan not found");
    }
}
