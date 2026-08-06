package com.ventourkids.features.parent.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.common.validation.PhoneNumberValidator;
import com.ventourkids.features.identity.repository.AccountRepository;
import com.ventourkids.features.identity.repository.AccountRoleAssignmentRepository;
import com.ventourkids.features.identity.repository.RoleRepository;
import com.ventourkids.features.identity.repository.UserProfileRepository;
import com.ventourkids.features.parent.config.ParentInvitationProperties;
import com.ventourkids.features.parent.dto.FieldInvitationRequest;
import com.ventourkids.features.parent.repository.ParentInvitationRepository;
import com.ventourkids.features.parent.repository.TripFieldGrantRepository;
import com.ventourkids.features.roster.repository.BookingRosterAccompanyingRepository;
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
 * Unit test cho {@link AccompanyingFieldInvitationService} — batch mời người lớn đi cùng (Track B):
 * chặn danh sách rỗng/quá lớn, kiểm tra quyền, và tồn tại operation plan trước khi xử lý.
 */
@ExtendWith(MockitoExtension.class)
class AccompanyingFieldInvitationServiceTest {

    @Mock private InvitationAuthorizationService authorizationService;
    @Mock private AccountRepository accountRepository;
    @Mock private AccountRoleAssignmentRepository roleAssignmentRepository;
    @Mock private RoleRepository roleRepository;
    @Mock private UserProfileRepository userProfileRepository;
    @Mock private ParentInvitationRepository invitationRepository;
    @Mock private TripFieldGrantRepository tripFieldGrantRepository;
    @Mock private BookingRosterAccompanyingRepository accompanyingRepository;
    @Mock private PhoneNumberValidator phoneNumberValidator;
    @Mock private JdbcTemplate jdbcTemplate;
    @Mock private ApplicationEventPublisher eventPublisher;

    private final UUID actorId = UUID.randomUUID();
    private final UUID planId = UUID.randomUUID();
    private final Set<String> authorities = Set.of("FIELD_INVITE");

    private ParentInvitationProperties props(int maxRosterIds) {
        return new ParentInvitationProperties(
                72, 900L, 32, maxRosterIds, 60L,
                "https://ventourkids.example", "{url}", "{url}", false);
    }

    private AccompanyingFieldInvitationService service(int maxRosterIds) {
        return new AccompanyingFieldInvitationService(
                authorizationService, accountRepository, roleAssignmentRepository, roleRepository,
                userProfileRepository, invitationRepository, tripFieldGrantRepository, accompanyingRepository,
                props(maxRosterIds), phoneNumberValidator, jdbcTemplate, eventPublisher);
    }

    @Test
    void inviteRejectsNullRequest() {
        assertThatThrownBy(() -> service(50).invite(actorId, authorities, planId, null))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("accompanyingIds must not be empty");
    }

    @Test
    void inviteRejectsEmptyAccompanyingIds() {
        FieldInvitationRequest request = new FieldInvitationRequest(List.of());

        assertThatThrownBy(() -> service(50).invite(actorId, authorities, planId, request))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("accompanyingIds must not be empty");
    }

    @Test
    void inviteRejectsBatchExceedingMax() {
        FieldInvitationRequest request = new FieldInvitationRequest(
                List.of(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()));

        assertThatThrownBy(() -> service(2).invite(actorId, authorities, planId, request))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("Batch exceeds maximum");
    }

    @Test
    void inviteFailsWhenActorNotAuthorized() {
        FieldInvitationRequest request = new FieldInvitationRequest(List.of(UUID.randomUUID()));
        doThrow(new AppException("FIELD_INVITE_FORBIDDEN", "not allowed", HttpStatus.FORBIDDEN))
                .when(authorizationService).assertCanInvite(actorId, authorities, planId);

        assertThatThrownBy(() -> service(50).invite(actorId, authorities, planId, request))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("not allowed");
    }

    @Test
    void inviteFailsWhenOperationPlanMissing() {
        FieldInvitationRequest request = new FieldInvitationRequest(List.of(UUID.randomUUID()));
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), any())).thenReturn(List.of());

        assertThatThrownBy(() -> service(50).invite(actorId, authorities, planId, request))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("Operation plan not found");
    }

    @Test
    void listFailsWhenActorNotAuthorized() {
        doThrow(new AppException("FIELD_INVITE_FORBIDDEN", "not allowed", HttpStatus.FORBIDDEN))
                .when(authorizationService).assertCanInvite(actorId, authorities, planId);

        assertThatThrownBy(() -> service(50).list(actorId, authorities, planId))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("not allowed");
    }
}
