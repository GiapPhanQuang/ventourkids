package com.ventourkids.features.parent.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.common.validation.PasswordValidator;
import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.repository.AccountPermissionRepository;
import com.ventourkids.features.identity.repository.AccountRepository;
import com.ventourkids.features.identity.repository.AccountRoleAssignmentRepository;
import com.ventourkids.features.identity.service.RefreshTokenService;
import com.ventourkids.features.parent.config.ParentInvitationProperties;
import com.ventourkids.features.parent.dto.AcceptInvitationRequest;
import com.ventourkids.features.parent.dto.AcceptInvitationResponse;
import com.ventourkids.features.parent.entity.ParentInvitation;
import com.ventourkids.features.parent.repository.ParentInvitationRepository;
import com.ventourkids.security.jwt.JwtTokenProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit test cho {@link InvitationActivationService#acceptInvitation} — các nhánh trạng thái lời mời.
 */
@ExtendWith(MockitoExtension.class)
class InvitationActivationServiceTest {

    @Mock private ParentInvitationRepository invitationRepository;
    @Mock private AccountRepository accountRepository;
    @Mock private AccountRoleAssignmentRepository roleAssignmentRepository;
    @Mock private AccountPermissionRepository permissionRepository;
    @Mock private PasswordValidator passwordValidator;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private JwtTokenProvider jwtTokenProvider;
    @Mock private RefreshTokenService refreshTokenService;

    private final ParentInvitationProperties properties = new ParentInvitationProperties(
            72, 900L, 32, 50, 60L, "https://ventourkids.io.vn", "{url}", "{url}", false);

    private InvitationActivationService service;

    @BeforeEach
    void setUp() {
        service = new InvitationActivationService(invitationRepository, accountRepository, roleAssignmentRepository,
                permissionRepository, passwordValidator, passwordEncoder, jwtTokenProvider, refreshTokenService,
                properties);
    }

    private ParentInvitation invitationWithStatus(String status) {
        ParentInvitation invitation = mock(ParentInvitation.class);
        when(invitation.getStatus()).thenReturn(status);
        return invitation;
    }

    private String codeOf(Runnable r) {
        return assertThrows(AppException.class, r::run).getCode();
    }

    @Test
    void acceptInvitation_blankToken_invalid() {
        assertThat(codeOf(() -> service.acceptInvitation(new AcceptInvitationRequest("  "))))
                .isEqualTo("AUTH_INVITE_INVALID");
    }

    @Test
    void acceptInvitation_tokenNotFound_invalid() {
        when(invitationRepository.findByTokenHash(anyString())).thenReturn(Optional.empty());
        assertThat(codeOf(() -> service.acceptInvitation(new AcceptInvitationRequest("tok"))))
                .isEqualTo("AUTH_INVITE_INVALID");
    }

    @Test
    void acceptInvitation_alreadyAccepted_used() {
        ParentInvitation invitation = invitationWithStatus(ParentInvitation.STATUS_ACCEPTED);
        when(invitationRepository.findByTokenHash(anyString())).thenReturn(Optional.of(invitation));
        assertThat(codeOf(() -> service.acceptInvitation(new AcceptInvitationRequest("tok"))))
                .isEqualTo("AUTH_INVITE_USED");
    }

    @Test
    void acceptInvitation_revoked_revoked() {
        ParentInvitation invitation = invitationWithStatus(ParentInvitation.STATUS_REVOKED);
        when(invitationRepository.findByTokenHash(anyString())).thenReturn(Optional.of(invitation));
        assertThat(codeOf(() -> service.acceptInvitation(new AcceptInvitationRequest("tok"))))
                .isEqualTo("AUTH_INVITE_REVOKED");
    }

    @Test
    void acceptInvitation_expired_marksExpiredAndThrows() {
        ParentInvitation invitation = invitationWithStatus(ParentInvitation.STATUS_PENDING);
        when(invitation.getExpiresAt()).thenReturn(Instant.now().minusSeconds(60));
        when(invitationRepository.findByTokenHash(anyString())).thenReturn(Optional.of(invitation));

        assertThat(codeOf(() -> service.acceptInvitation(new AcceptInvitationRequest("tok"))))
                .isEqualTo("AUTH_INVITE_EXPIRED");
        verify(invitation).setStatus(ParentInvitation.STATUS_EXPIRED);
        verify(invitationRepository).save(invitation);
    }

    @Test
    void acceptInvitation_nonPendingStatus_invalid() {
        ParentInvitation invitation = invitationWithStatus(ParentInvitation.STATUS_EXPIRED);
        when(invitationRepository.findByTokenHash(anyString())).thenReturn(Optional.of(invitation));
        assertThat(codeOf(() -> service.acceptInvitation(new AcceptInvitationRequest("tok"))))
                .isEqualTo("AUTH_INVITE_INVALID");
    }

    @Test
    void acceptInvitation_valid_returnsChallengeAndMaskedPhone() {
        UUID accountId = UUID.randomUUID();
        UUID invitationId = UUID.randomUUID();
        ParentInvitation invitation = invitationWithStatus(ParentInvitation.STATUS_PENDING);
        when(invitation.getAccountId()).thenReturn(accountId);
        when(invitation.getId()).thenReturn(invitationId);
        when(invitationRepository.findByTokenHash(anyString())).thenReturn(Optional.of(invitation));

        Account account = mock(Account.class);
        when(account.getId()).thenReturn(accountId);
        when(account.getPhoneNumber()).thenReturn("0912345678");
        when(account.getFullName()).thenReturn("Nguyễn Văn A");
        when(accountRepository.findById(accountId)).thenReturn(Optional.of(account));
        when(jwtTokenProvider.generateChallengeToken(eqUuid(accountId), eqUuid(invitationId), anyLong()))
                .thenReturn("challenge-jwt");

        AcceptInvitationResponse response = service.acceptInvitation(new AcceptInvitationRequest("tok"));

        assertThat(response.challengeToken()).isEqualTo("challenge-jwt");
        assertThat(response.phoneNumberMasked()).isEqualTo("****5678");
        assertThat(response.fullName()).isEqualTo("Nguyễn Văn A");
        assertThat(response.expiresInSeconds()).isEqualTo(900L);
    }

    private static UUID eqUuid(UUID value) {
        return org.mockito.ArgumentMatchers.eq(value);
    }
}
