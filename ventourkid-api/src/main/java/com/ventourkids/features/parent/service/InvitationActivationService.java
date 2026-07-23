package com.ventourkids.features.parent.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.common.util.HashUtils;
import com.ventourkids.common.validation.PasswordValidator;
import com.ventourkids.features.identity.dto.AuthTokensResponse;
import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.repository.AccountPermissionRepository;
import com.ventourkids.features.identity.repository.AccountRepository;
import com.ventourkids.features.identity.repository.AccountRoleAssignmentRepository;
import com.ventourkids.features.identity.service.RefreshTokenService;
import com.ventourkids.features.parent.config.ParentInvitationProperties;
import com.ventourkids.features.parent.dto.AcceptInvitationRequest;
import com.ventourkids.features.parent.dto.AcceptInvitationResponse;
import com.ventourkids.features.parent.dto.SetInvitationPasswordRequest;
import com.ventourkids.features.parent.entity.ParentInvitation;
import com.ventourkids.features.parent.repository.ParentInvitationRepository;
import com.ventourkids.security.jwt.JwtTokenProvider;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Handles the two-step invitation activation flow:
 *
 * <ol>
 *   <li><b>Accept</b>: validates raw token → returns a challenge JWT + masked phone.</li>
 *   <li><b>SetPassword</b>: validates challenge JWT → sets password → issues full auth session.</li>
 * </ol>
 */
@Service
public class InvitationActivationService {

    private static final Logger log = LoggerFactory.getLogger(InvitationActivationService.class);
    private static final String CURRENT_TERMS_VERSION = "2026-06-22-v1";

    private final ParentInvitationRepository invitationRepository;
    private final AccountRepository accountRepository;
    private final AccountRoleAssignmentRepository roleAssignmentRepository;
    private final AccountPermissionRepository permissionRepository;
    private final PasswordValidator passwordValidator;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;
    private final RefreshTokenService refreshTokenService;
    private final ParentInvitationProperties properties;

    public InvitationActivationService(
            ParentInvitationRepository invitationRepository,
            AccountRepository accountRepository,
            AccountRoleAssignmentRepository roleAssignmentRepository,
            AccountPermissionRepository permissionRepository,
            PasswordValidator passwordValidator,
            PasswordEncoder passwordEncoder,
            JwtTokenProvider jwtTokenProvider,
            RefreshTokenService refreshTokenService,
            ParentInvitationProperties properties) {
        this.invitationRepository = invitationRepository;
        this.accountRepository = accountRepository;
        this.roleAssignmentRepository = roleAssignmentRepository;
        this.permissionRepository = permissionRepository;
        this.passwordValidator = passwordValidator;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenProvider = jwtTokenProvider;
        this.refreshTokenService = refreshTokenService;
        this.properties = properties;
    }

    @Transactional
    public AcceptInvitationResponse acceptInvitation(AcceptInvitationRequest request) {
        if (!StringUtils.hasText(request.token())) {
            throw tokenInvalid();
        }

        String tokenHash = HashUtils.sha256(request.token());
        ParentInvitation invitation = invitationRepository.findByTokenHash(tokenHash)
                .orElseThrow(this::tokenInvalid);

        if (ParentInvitation.STATUS_ACCEPTED.equals(invitation.getStatus())
                || invitation.getUsedAt() != null) {
            throw new AppException("AUTH_INVITE_USED",
                    "Invitation link has already been used",
                    HttpStatus.CONFLICT);
        }
        if (ParentInvitation.STATUS_REVOKED.equals(invitation.getStatus())) {
            throw new AppException("AUTH_INVITE_REVOKED",
                    "Invitation link has been revoked",
                    HttpStatus.CONFLICT);
        }
        if (invitation.getExpiresAt() != null && invitation.getExpiresAt().isBefore(Instant.now())) {
            if (ParentInvitation.STATUS_PENDING.equals(invitation.getStatus())) {
                invitation.setStatus(ParentInvitation.STATUS_EXPIRED);
                invitationRepository.save(invitation);
            }
            throw new AppException("AUTH_INVITE_EXPIRED",
                    "Invitation link has expired",
                    HttpStatus.BAD_REQUEST);
        }
        if (!ParentInvitation.STATUS_PENDING.equals(invitation.getStatus())) {
            throw tokenInvalid();
        }

        Account account = accountRepository.findById(invitation.getAccountId())
                .orElseThrow(() -> new AppException("AUTH_INVITE_INVALID",
                        "Account not found for this invitation", HttpStatus.BAD_REQUEST));

        String challengeToken = jwtTokenProvider.generateChallengeToken(
                account.getId(), invitation.getId(), properties.challengeTtlSeconds());

        log.info("Invitation {} accepted (step 1) for account {}", invitation.getId(), account.getId());
        return new AcceptInvitationResponse(
                challengeToken,
                properties.challengeTtlSeconds(),
                maskPhone(account.getPhoneNumber()),
                account.getFullName());
    }

    @Transactional
    public AuthTokensResponse setPassword(SetInvitationPasswordRequest request, String deviceId) {
        Claims claims;
        try {
            claims = jwtTokenProvider.parseChallengeToken(request.challengeToken());
        } catch (JwtException | IllegalArgumentException ex) {
            throw new AppException("AUTH_INVITE_CHALLENGE_INVALID",
                    "Challenge token is invalid or expired", HttpStatus.UNAUTHORIZED);
        }

        UUID accountId = UUID.fromString(claims.getSubject());
        UUID invitationId = UUID.fromString(claims.get("invId", String.class));

        ParentInvitation invitation = invitationRepository.findById(invitationId)
                .orElseThrow(() -> new AppException("AUTH_INVITE_CHALLENGE_INVALID",
                        "Invitation not found", HttpStatus.UNAUTHORIZED));
        if (!ParentInvitation.STATUS_PENDING.equals(invitation.getStatus())
                || !invitation.getAccountId().equals(accountId)
                || (invitation.getExpiresAt() != null && invitation.getExpiresAt().isBefore(Instant.now()))) {
            throw new AppException("AUTH_INVITE_CHALLENGE_INVALID",
                    "Invitation is no longer valid", HttpStatus.UNAUTHORIZED);
        }

        if (!StringUtils.hasText(request.newPassword())) {
            throw new AppException("VALIDATION_FAILED",
                    "New password is required", HttpStatus.BAD_REQUEST);
        }
        if (!request.newPassword().equals(request.confirmPassword())) {
            throw new AppException("AUTH_PASSWORD_CONFIRM_MISMATCH",
                    "Password confirmation does not match", HttpStatus.BAD_REQUEST);
        }
        passwordValidator.validate(request.newPassword());

        Account account = accountRepository.findById(accountId)
                .orElseThrow(() -> new AppException("AUTH_INVITE_INVALID",
                        "Account not found", HttpStatus.BAD_REQUEST));

        account.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        account.setMustChangePassword(false);
        account.setInvitationActivatedAt(Instant.now());
        account.setTermsAcceptedAt(Instant.now());
        account.setTermsVersion(CURRENT_TERMS_VERSION);
        accountRepository.save(account);

        invitation.setStatus(ParentInvitation.STATUS_ACCEPTED);
        invitation.setUsedAt(Instant.now());
        invitationRepository.save(invitation);

        refreshTokenService.revokeAll(account);

        log.info("Invitation {} accepted (step 2) — account {} activated", invitationId, accountId);

        List<String> roles = roleAssignmentRepository.findRoleCodesByAccountId(accountId);
        List<String> permissions = permissionRepository.findPermissionCodesByAccountId(accountId);
        String accessToken = jwtTokenProvider.generateAccessToken(account, roles, permissions);
        String refreshToken = refreshTokenService.create(account, deviceId, null, null);

        return new AuthTokensResponse(accessToken, refreshToken, "Bearer",
                jwtTokenProvider.getAccessTtlSeconds());
    }

    private AppException tokenInvalid() {
        return new AppException("AUTH_INVITE_INVALID",
                "Invitation link is invalid or has expired", HttpStatus.BAD_REQUEST);
    }

    private static String maskPhone(String phone) {
        if (!StringUtils.hasText(phone) || phone.length() < 5) return "***";
        return "****" + phone.substring(phone.length() - 4);
    }
}
