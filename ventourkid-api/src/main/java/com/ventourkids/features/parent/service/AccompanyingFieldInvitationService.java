package com.ventourkids.features.parent.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.common.util.HashUtils;
import com.ventourkids.common.validation.PhoneNumberValidator;
import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.entity.AccountRole;
import com.ventourkids.features.identity.entity.AccountRoleAssignment;
import com.ventourkids.features.identity.entity.AccountRoleId;
import com.ventourkids.features.identity.entity.AccountStatus;
import com.ventourkids.features.identity.entity.AuthProvider;
import com.ventourkids.features.identity.entity.UserProfile;
import com.ventourkids.features.identity.repository.AccountRepository;
import com.ventourkids.features.identity.repository.AccountRoleAssignmentRepository;
import com.ventourkids.features.identity.repository.RoleRepository;
import com.ventourkids.features.identity.repository.UserProfileRepository;
import com.ventourkids.features.parent.config.ParentInvitationProperties;
import com.ventourkids.features.parent.dto.FieldInvitationBatchResponse;
import com.ventourkids.features.parent.dto.FieldInvitationItemResult;
import com.ventourkids.features.parent.dto.FieldInvitationRequest;
import com.ventourkids.features.parent.entity.ParentInvitation;
import com.ventourkids.features.parent.entity.TripFieldGrant;
import com.ventourkids.features.parent.repository.ParentInvitationRepository;
import com.ventourkids.features.parent.repository.TripFieldGrantRepository;
import com.ventourkids.features.roster.entity.AccompanyingParticipantRole;
import com.ventourkids.features.roster.entity.BookingRosterAccompanying;
import com.ventourkids.features.roster.repository.BookingRosterAccompanyingRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Handles Track B (Field Adult) invitations for TEACHER, HOMEROOM_TEACHER, and ACCOMPANYING_PARENT rows
 * in {@code booking_roster_accompanying}.
 *
 * <p>After account provisioning, seeds {@code trip_field_grants} with:
 * ATTENDANCE_OPERATE, MEDIA_UPLOAD, FACE_ENROLLMENT_CAPTURE.</p>
 *
 * <p>Sets {@code booking_roster_accompanying.account_id}, {@code user_profile_id},
 * and {@code account_provision_status} upon success.</p>
 */
@Service
public class AccompanyingFieldInvitationService {

    private static final Logger log = LoggerFactory.getLogger(AccompanyingFieldInvitationService.class);

    /** Only these roles are invited in MVP Track B (D12). */
    private static final Set<AccompanyingParticipantRole> INVITABLE_ROLES = Set.of(
            AccompanyingParticipantRole.TEACHER,
            AccompanyingParticipantRole.HOMEROOM_TEACHER,
            AccompanyingParticipantRole.ACCOMPANYING_PARENT
    );

    private static final Set<String> STAFF_ROLES_CONFLICT = Set.of(
            "ADMIN", "SALES_STAFF", "TOUR_MANAGER", "TOUR_OPERATOR_STAFF", "SCHOOL_REPRESENTATIVE", "TOUR_GUIDE"
    );

    private static final String DEFAULT_FIELD_CAPABILITIES =
            "[\"ATTENDANCE_OPERATE\",\"MEDIA_UPLOAD\",\"FACE_ENROLLMENT_CAPTURE\"]";
    private static final String HOMEROOM_FIELD_CAPABILITIES =
            "[\"ATTENDANCE_OPERATE\",\"MEDIA_UPLOAD\",\"FACE_ENROLLMENT_CAPTURE\"]";

    private final InvitationAuthorizationService authorizationService;
    private final AccountRepository accountRepository;
    private final AccountRoleAssignmentRepository roleAssignmentRepository;
    private final RoleRepository roleRepository;
    private final UserProfileRepository userProfileRepository;
    private final ParentInvitationRepository invitationRepository;
    private final TripFieldGrantRepository tripFieldGrantRepository;
    private final BookingRosterAccompanyingRepository accompanyingRepository;
    private final ParentInvitationProperties properties;
    private final PhoneNumberValidator phoneNumberValidator;
    private final JdbcTemplate jdbcTemplate;
    private final ApplicationEventPublisher eventPublisher;
    private final SecureRandom secureRandom = new SecureRandom();

    public AccompanyingFieldInvitationService(
            InvitationAuthorizationService authorizationService,
            AccountRepository accountRepository,
            AccountRoleAssignmentRepository roleAssignmentRepository,
            RoleRepository roleRepository,
            UserProfileRepository userProfileRepository,
            ParentInvitationRepository invitationRepository,
            TripFieldGrantRepository tripFieldGrantRepository,
            BookingRosterAccompanyingRepository accompanyingRepository,
            ParentInvitationProperties properties,
            PhoneNumberValidator phoneNumberValidator,
            JdbcTemplate jdbcTemplate,
            ApplicationEventPublisher eventPublisher) {
        this.authorizationService = authorizationService;
        this.accountRepository = accountRepository;
        this.roleAssignmentRepository = roleAssignmentRepository;
        this.roleRepository = roleRepository;
        this.userProfileRepository = userProfileRepository;
        this.invitationRepository = invitationRepository;
        this.tripFieldGrantRepository = tripFieldGrantRepository;
        this.accompanyingRepository = accompanyingRepository;
        this.properties = properties;
        this.phoneNumberValidator = phoneNumberValidator;
        this.jdbcTemplate = jdbcTemplate;
        this.eventPublisher = eventPublisher;
    }

    // =========================================================================
    // Public API
    // =========================================================================

    @Transactional
    public FieldInvitationBatchResponse invite(
            UUID actorAccountId,
            Set<String> actorAuthorities,
            UUID operationPlanId,
            FieldInvitationRequest request) {

        validateRequest(request);
        authorizationService.assertCanInvite(actorAccountId, actorAuthorities, operationPlanId);
        assertPlanExists(operationPlanId);

        List<FieldInvitationItemResult> results = new ArrayList<>();
        for (UUID accompanyingId : request.accompanyingIds()) {
            results.add(processOne(actorAccountId, operationPlanId, accompanyingId, false));
        }
        return buildResponse(operationPlanId, results);
    }

    @Transactional
    public FieldInvitationBatchResponse resend(
            UUID actorAccountId,
            Set<String> actorAuthorities,
            UUID operationPlanId,
            FieldInvitationRequest request) {

        validateRequest(request);
        authorizationService.assertCanInvite(actorAccountId, actorAuthorities, operationPlanId);
        assertPlanExists(operationPlanId);

        List<FieldInvitationItemResult> results = new ArrayList<>();
        for (UUID accompanyingId : request.accompanyingIds()) {
            results.add(processOne(actorAccountId, operationPlanId, accompanyingId, true));
        }
        return buildResponse(operationPlanId, results);
    }

    @Transactional(readOnly = true)
    public List<FieldInvitationItemResult> list(
            UUID actorAccountId,
            Set<String> actorAuthorities,
            UUID operationPlanId) {

        authorizationService.assertCanInvite(actorAccountId, actorAuthorities, operationPlanId);

        // Use JDBC to avoid exposing encrypted fields via JPA entity getters
        return jdbcTemplate.query("""
                SELECT bra.id AS accompanying_id,
                       bra.full_name_masked,
                       bra.phone_masked,
                       bra.participant_role,
                       bra.account_id,
                       bra.account_provision_status,
                       pi.id AS invitation_id,
                       tfg.id AS grant_id
                FROM booking_roster_accompanying bra
                LEFT JOIN parent_invitations pi
                       ON pi.account_id = bra.account_id
                      AND pi.operation_plan_id = bra.operation_plan_id
                      AND pi.invite_kind = 'FIELD_ADULT'
                      AND pi.status = 'PENDING'
                LEFT JOIN trip_field_grants tfg
                       ON tfg.accompanying_id = bra.id
                      AND tfg.status = 'ACTIVE'
                WHERE bra.operation_plan_id = ?
                  AND bra.roster_status = 'ACTIVE'
                ORDER BY bra.created_at ASC
                """,
                (rs, rowNum) -> new FieldInvitationItemResult(
                        rs.getObject("accompanying_id", UUID.class),
                        rs.getString("full_name_masked"),
                        rs.getString("phone_masked"),
                        rs.getString("participant_role"),
                        rs.getObject("account_id", UUID.class),
                        rs.getObject("invitation_id", UUID.class),
                        rs.getObject("grant_id", UUID.class),
                        resolveFieldOutcome(rs.getString("account_provision_status")),
                        null, null),
                operationPlanId);
    }

    private static String resolveFieldOutcome(String provisionStatus) {
        if (provisionStatus == null) return "NOT_INVITED";
        return switch (provisionStatus) {
            case "PROVISIONED"    -> "INVITED";
            case "LINKED_EXISTING" -> "LINKED_EXISTING";
            case "PENDING"        -> "NOT_INVITED";
            case "FAILED"         -> "FAILED";
            default               -> provisionStatus;
        };
    }

    // =========================================================================
    // Core processing
    // =========================================================================

    private FieldInvitationItemResult processOne(
            UUID actorAccountId, UUID operationPlanId, UUID accompanyingId, boolean forceResend) {
        try {
            return doProcess(actorAccountId, operationPlanId, accompanyingId, forceResend);
        } catch (AppException ex) {
            return failedResult(accompanyingId,
                    rowName(accompanyingId), rowPhone(accompanyingId), null,
                    ex.getCode(), ex.getMessage());
        } catch (Exception ex) {
            log.error("Error inviting accompanying {} for plan {}", accompanyingId, operationPlanId, ex);
            return failedResult(accompanyingId,
                    rowName(accompanyingId), rowPhone(accompanyingId), null,
                    "FIELD_INVITE_INTERNAL", "Internal error");
        }
    }

    private String rowName(UUID accompanyingId) {
        return accompanyingRepository.findById(accompanyingId)
                .map(BookingRosterAccompanying::getFullNameMasked)
                .orElse(null);
    }

    private String rowPhone(UUID accompanyingId) {
        return accompanyingRepository.findById(accompanyingId)
                .map(BookingRosterAccompanying::getPhoneMasked)
                .orElse(null);
    }

    private FieldInvitationItemResult doProcess(
            UUID actorAccountId, UUID operationPlanId, UUID accompanyingId, boolean forceResend) {

        BookingRosterAccompanying row = accompanyingRepository.findById(accompanyingId)
                .orElseThrow(() -> new AppException("FIELD_INVITE_NOT_FOUND",
                        "Accompanying row not found", HttpStatus.NOT_FOUND));

        if (row.getOperationPlanId() == null
                || !operationPlanId.equals(row.getOperationPlanId())) {
            throw new AppException("FIELD_INVITE_NOT_IN_PLAN",
                    "Accompanying row does not belong to this operation plan",
                    HttpStatus.UNPROCESSABLE_ENTITY);
        }

        // Role filter: only TEACHER / HOMEROOM_TEACHER / ACCOMPANYING_PARENT
        if (!INVITABLE_ROLES.contains(row.getParticipantRole())) {
            return new FieldInvitationItemResult(
                    accompanyingId, row.getFullNameMasked(), row.getPhoneMasked(),
                    row.getParticipantRole().name(), null, null, null,
                    "SKIPPED_ROLE", null,
                    "Role " + row.getParticipantRole() + " is not invited in this MVP");
        }

        // phoneEncrypted / emailEncrypted are @Convert(AesStringConverter) — getters return plaintext
        String phone = row.getPhone();
        String email = normalizeEmail(row.getEmail());
        if (!StringUtils.hasText(phone) && !StringUtils.hasText(email)) {
            return new FieldInvitationItemResult(
                    accompanyingId, row.getFullNameMasked(), row.getPhoneMasked(),
                    row.getParticipantRole().name(), null, null, null,
                    "SKIPPED_NO_CONTACT", null, null);
        }

        if (StringUtils.hasText(phone)) {
            try {
                phone = phoneNumberValidator.requireE164(phone);
            } catch (AppException ex) {
                if (!StringUtils.hasText(email)) {
                    return new FieldInvitationItemResult(
                            accompanyingId, row.getFullNameMasked(), row.getPhoneMasked(),
                            row.getParticipantRole().name(), null, null, null,
                            "SKIPPED_NO_PHONE", null, "Phone normalization failed");
                }
                phone = null;
            }
        }

        // Determine required account role based on participant role
        AccountRole requiredRole = (row.getParticipantRole() == AccompanyingParticipantRole.TEACHER
                || row.getParticipantRole() == AccompanyingParticipantRole.HOMEROOM_TEACHER)
                ? AccountRole.TEACHER : AccountRole.PARENT;

        // Find or create account (phone preferred, else email). Never attach a contact
        // already owned by a different account (idx_accounts_email_lower / phone unique).
        final String normalizedPhone = phone;
        final String normalizedEmail = email;
        String rosterFullName = StringUtils.hasText(row.getFullName()) ? row.getFullName().trim() : null;
        Account account = resolveOrCreateAccount(normalizedPhone, normalizedEmail, requiredRole, rosterFullName);

        List<String> roleCodes = roleAssignmentRepository.findRoleCodesByAccountId(account.getId());
        boolean isStaff = roleCodes.stream().anyMatch(STAFF_ROLES_CONFLICT::contains);
        boolean isTeacher = roleCodes.contains(AccountRole.TEACHER.name());
        boolean isParent = roleCodes.contains(AccountRole.PARENT.name());

        // D6d: staff phone conflict (for ACCOMPANYING_PARENT track only; TEACHER track reuses TEACHER account)
        if (isStaff && !isTeacher && !isParent) {
            throw new AppException("FIELD_INVITE_PHONE_CONFLICT",
                    "Phone belongs to a non-parent/non-teacher staff account",
                    HttpStatus.CONFLICT);
        }

        // Ensure correct role exists
        if (!roleCodes.contains(requiredRole.name())) {
            assignRole(account, requiredRole);
        }

        UserProfile profile = ensureProfile(account, requiredRole);
        applyRosterDisplayName(account, profile, rosterFullName);

        // Seed / update trip_field_grants
        TripFieldGrant grant = upsertTripFieldGrant(account.getId(), operationPlanId, accompanyingId,
                row.getParticipantRole(), row.getOperationVehicleId(), null, row);

        // Update accompanying row
        jdbcTemplate.update("""
                UPDATE booking_roster_accompanying
                SET account_id = ?,
                    user_profile_id = ?,
                    account_provision_status = ?,
                    updated_at = now()
                WHERE id = ?
                """,
                account.getId(),
                profile.getId(),
                account.isMustChangePassword() ? "PROVISIONED" : "LINKED_EXISTING",
                accompanyingId);

        // Send invitation if account is new / pending
        UUID invitationId = null;
        String outcome;
        if (account.isMustChangePassword()) {
            boolean hadPending = invitationRepository
                    .findPending(account.getId(), operationPlanId, ParentInvitation.KIND_FIELD_ADULT)
                    .isPresent();
            ParentInvitation invitation = doSendFieldInvitation(
                    actorAccountId, operationPlanId, accompanyingId, account, profile,
                    normalizedPhone, normalizedEmail, grant, forceResend);
            invitationId = invitation.getId();
            // Update grant with invitation reference
            grant.setInvitationId(invitationId);
            tripFieldGrantRepository.save(grant);
            outcome = (forceResend || hadPending) ? "RESENT" : "INVITED";
        } else if (forceResend) {
            throw new AppException("PAR_INVITE_NOT_PENDING",
                    "Account is already activated; cannot resend",
                    HttpStatus.CONFLICT);
        } else {
            outcome = "LINKED_EXISTING";
            String notifyEmail = StringUtils.hasText(account.getEmail()) ? account.getEmail() : normalizedEmail;
            eventPublisher.publishEvent(new ParentInvitationService.ExistingAccountTourInviteAfterCommitEvent(
                    notifyEmail,
                    resolveTourName(operationPlanId),
                    "người đi kèm / giáo viên",
                    account.getId(),
                    operationPlanId));
        }

        return new FieldInvitationItemResult(
                accompanyingId, row.getFullNameMasked(), row.getPhoneMasked(),
                row.getParticipantRole().name(), account.getId(),
                invitationId, grant.getId(), outcome, null, null);
    }

    private ParentInvitation doSendFieldInvitation(
            UUID actorAccountId, UUID operationPlanId, UUID accompanyingId,
            Account account, UserProfile profile, String phone, String email,
            TripFieldGrant grant, boolean forceResend) {

        if (forceResend) {
            // For resend: check account is still pending
            if (!account.isMustChangePassword()) {
                throw new AppException("PAR_INVITE_NOT_PENDING",
                        "Account is already activated; cannot resend",
                        HttpStatus.CONFLICT);
            }
        }

        Instant now = Instant.now();
        invitationRepository.revokeAllPending(account.getId(), operationPlanId,
                ParentInvitation.KIND_FIELD_ADULT, now);

        byte[] tokenBytes = new byte[properties.tokenBytes()];
        secureRandom.nextBytes(tokenBytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes);
        String tokenHash = HashUtils.sha256(rawToken);

        ParentInvitation invitation = new ParentInvitation();
        invitation.setAccountId(account.getId());
        invitation.setParentProfileId(profile.getId());
        invitation.setOperationPlanId(operationPlanId);
        invitation.setInviteKind(ParentInvitation.KIND_FIELD_ADULT);
        invitation.setTokenHash(tokenHash);
        invitation.setStatus(ParentInvitation.STATUS_PENDING);
        invitation.setExpiresAt(now.plus(Duration.ofHours(properties.ttlHours())));
        invitation.setInvitedByAccountId(actorAccountId);
        invitation.setLastSentAt(now);
        invitation.setSendCount(1);
        invitationRepository.save(invitation);

        String url = properties.buildInvitationUrl(rawToken);
        eventPublisher.publishEvent(new ParentInvitationService.InviteDeliveryAfterCommitEvent(
                email, phone, url, "FIELD_ADULT"));

        return invitation;
    }

    // =========================================================================
    // Trip field grant
    // =========================================================================

    private TripFieldGrant upsertTripFieldGrant(
            UUID accountId, UUID operationPlanId, UUID accompanyingId,
            AccompanyingParticipantRole role, UUID vehicleId,
            UUID invitationId, BookingRosterAccompanying row) {

        // Get tour end date for expiry
        LocalDate tourDate = loadTourDate(operationPlanId);
        Instant expiresAt = fieldGrantExpiresAt(tourDate);

        return tripFieldGrantRepository.findActiveByAccompanyingId(accompanyingId)
                .map(existing -> {
                    // Update vehicle scope if vehicle was assigned since last invite
                    boolean changed = false;
                    if (vehicleId != null && existing.getOperationVehicleId() == null) {
                        existing.setOperationVehicleId(vehicleId);
                        existing.setVehicleScope(TripFieldGrant.SCOPE_ASSIGNED_VEHICLE);
                        changed = true;
                    }
                    String capabilities = capabilitiesFor(role);
                    if (!capabilities.equals(existing.getCapabilities())) {
                        existing.setCapabilities(capabilities);
                        changed = true;
                    }
                    existing.setExpiresAt(expiresAt);
                    return changed ? tripFieldGrantRepository.save(existing) : existing;
                })
                .orElseGet(() -> {
                    TripFieldGrant grant = new TripFieldGrant();
                    grant.setAccountId(accountId);
                    grant.setOperationPlanId(operationPlanId);
                    grant.setAccompanyingId(accompanyingId);
                    grant.setParticipantRole(role.name());
                    grant.setOperationVehicleId(vehicleId);
                    grant.setVehicleScope(vehicleId != null
                            ? TripFieldGrant.SCOPE_ASSIGNED_VEHICLE
                            : TripFieldGrant.SCOPE_ALL_PLAN);
                    grant.setCapabilities(capabilitiesFor(role));
                    grant.setStatus(TripFieldGrant.STATUS_ACTIVE);
                    grant.setExpiresAt(expiresAt);
                    grant.setInvitationId(invitationId);
                    return tripFieldGrantRepository.save(grant);
                });
    }

    private String capabilitiesFor(AccompanyingParticipantRole role) {
        return role == AccompanyingParticipantRole.HOMEROOM_TEACHER
                ? HOMEROOM_FIELD_CAPABILITIES
                : DEFAULT_FIELD_CAPABILITIES;
    }

    private Instant fieldGrantExpiresAt(LocalDate tourDate) {
        if (tourDate == null) {
            return Instant.now().plus(Duration.ofDays(3));
        }
        // End of tour local day + 24h grace
        return tourDate.atStartOfDay(ZoneId.systemDefault()).toInstant()
                .plus(Duration.ofDays(1))
                .plus(Duration.ofHours(24));
    }

    private LocalDate loadTourDate(UUID operationPlanId) {
        List<LocalDate> rows = jdbcTemplate.query("""
                SELECT b.desired_tour_date FROM operation_plans op
                JOIN bookings b ON b.id = op.booking_id
                WHERE op.id = ? LIMIT 1
                """,
                (rs, rowNum) -> rs.getDate("desired_tour_date") == null
                        ? null : rs.getDate("desired_tour_date").toLocalDate(),
                operationPlanId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    // =========================================================================
    // Account helpers
    // =========================================================================

    /**
     * Resolve account by phone then email. If both hit different accounts (common when the same
     * person is Track-A parent with email and a phone-only field provisional account), prefer the
     * already-activated account and never copy a unique contact onto the other row.
     */
    private Account resolveOrCreateAccount(String phone, String email, AccountRole requiredRole,
                                           String rosterFullName) {
        Account byPhone = StringUtils.hasText(phone)
                ? accountRepository.findByPhoneNumber(phone).orElse(null) : null;
        Account byEmail = StringUtils.hasText(email)
                ? accountRepository.findByEmailIgnoreCase(email).orElse(null) : null;

        if (byPhone == null && byEmail == null) {
            return createAccount(phone, email, requiredRole, rosterFullName);
        }
        if (byPhone != null && byEmail == null) {
            attachMissingContactsIfFree(byPhone, phone, email);
            return byPhone;
        }
        if (byEmail != null && byPhone == null) {
            attachMissingContactsIfFree(byEmail, phone, email);
            return byEmail;
        }
        if (byPhone.getId().equals(byEmail.getId())) {
            return byPhone;
        }

        Account preferred;
        if (!byEmail.isMustChangePassword() && byPhone.isMustChangePassword()) {
            preferred = byEmail;
        } else if (!byPhone.isMustChangePassword() && byEmail.isMustChangePassword()) {
            preferred = byPhone;
        } else {
            preferred = byPhone;
        }
        log.info("Field invite contact maps to two accounts phoneId={} emailId={} — using {}",
                byPhone.getId(), byEmail.getId(), preferred.getId());
        attachMissingContactsIfFree(preferred, phone, email);
        return preferred;
    }

    private void attachMissingContactsIfFree(Account account, String phone, String email) {
        boolean dirty = false;
        if (StringUtils.hasText(email) && !StringUtils.hasText(account.getEmail())) {
            Account owner = accountRepository.findByEmailIgnoreCase(email).orElse(null);
            if (owner == null || owner.getId().equals(account.getId())) {
                account.setEmail(email);
                dirty = true;
            } else {
                log.warn("Skip attaching email to account {} — already on account {}",
                        account.getId(), owner.getId());
            }
        }
        if (StringUtils.hasText(phone) && !StringUtils.hasText(account.getPhoneNumber())) {
            Account owner = accountRepository.findByPhoneNumber(phone).orElse(null);
            if (owner == null || owner.getId().equals(account.getId())) {
                account.setPhoneNumber(phone);
                dirty = true;
            } else {
                log.warn("Skip attaching phone to account {} — already on account {}",
                        account.getId(), owner.getId());
            }
        }
        if (dirty) {
            accountRepository.save(account);
        }
    }

    private Account createAccount(String phone, String email, AccountRole role, String rosterFullName) {
        Account account = new Account();
        account.setPhoneNumber(phone);
        account.setEmail(email);
        account.setFullName(resolveFieldDisplayName(rosterFullName, role));
        account.setPasswordHash(null);
        account.setAuthProvider(AuthProvider.LOCAL);
        account.setStatus(AccountStatus.ACTIVE);
        account.setMustChangePassword(true);
        return accountRepository.saveAndFlush(account);
    }

    private void applyRosterDisplayName(Account account, UserProfile profile, String rosterFullName) {
        if (!StringUtils.hasText(rosterFullName)) {
            return;
        }
        String trimmed = truncateName(rosterFullName.trim());
        boolean updateAccount = account.isMustChangePassword()
                || isProvisionalDisplayName(account.getFullName());
        if (updateAccount && !trimmed.equals(account.getFullName())) {
            account.setFullName(trimmed);
            accountRepository.save(account);
        }
        if (profile != null && isProvisionalDisplayName(profile.getFullName())
                && !trimmed.equals(profile.getFullName())) {
            profile.setFullName(trimmed);
            userProfileRepository.save(profile);
        }
    }

    private static String resolveFieldDisplayName(String rosterFullName, AccountRole role) {
        if (StringUtils.hasText(rosterFullName)) {
            return truncateName(rosterFullName.trim());
        }
        return role == AccountRole.TEACHER ? "Giáo viên" : "Phụ huynh đi cùng";
    }

    private static boolean isProvisionalDisplayName(String name) {
        if (!StringUtils.hasText(name)) {
            return true;
        }
        String n = name.trim();
        return "Phụ huynh".equalsIgnoreCase(n)
                || "Giáo viên".equalsIgnoreCase(n)
                || "Phụ huynh đi cùng".equalsIgnoreCase(n)
                || "Phụ huynh đi kèm".equalsIgnoreCase(n);
    }

    private static String truncateName(String name) {
        return name.length() <= 150 ? name : name.substring(0, 150);
    }

    private static String normalizeEmail(String email) {
        if (!StringUtils.hasText(email)) {
            return null;
        }
        String trimmed = email.trim().toLowerCase();
        return trimmed.contains("@") ? trimmed : null;
    }

    private void assignRole(Account account, AccountRole role) {
        if (roleAssignmentRepository.existsByAccount_IdAndRole_Code(account.getId(), role.name())) {
            return;
        }
        var roleEntity = roleRepository.findByCode(role.name())
                .orElseThrow(() -> new AppException("AUTH_ROLE_CONFIG_MISSING",
                        "System role not configured: " + role.name(),
                        HttpStatus.INTERNAL_SERVER_ERROR));
        AccountRoleAssignment assignment = new AccountRoleAssignment();
        assignment.setAccount(account);
        assignment.setRole(roleEntity);
        assignment.setId(new AccountRoleId(account.getId(), roleEntity.getId()));
        roleAssignmentRepository.saveAndFlush(assignment);
    }

    private UserProfile ensureProfile(Account account, AccountRole role) {
        String roleType = role == AccountRole.TEACHER ? UserProfile.ROLE_TEACHER : UserProfile.ROLE_PARENT;
        return userProfileRepository.findByAccount_IdAndRoleType(account.getId(), roleType)
                .orElseGet(() -> {
                    UserProfile profile = new UserProfile();
                    profile.setAccount(account);
                    profile.setRoleType(roleType);
                    profile.setFullName(account.getFullName());
                    profile.setContactPhone(account.getPhoneNumber());
                    // Must flush before raw JDBC updates booking_roster_accompanying.user_profile_id
                    return userProfileRepository.saveAndFlush(profile);
                });
    }

    // =========================================================================
    // Validation
    // =========================================================================

    private void validateRequest(FieldInvitationRequest request) {
        if (request == null || request.accompanyingIds() == null || request.accompanyingIds().isEmpty()) {
            throw new AppException("FIELD_INVITE_EMPTY",
                    "accompanyingIds must not be empty", HttpStatus.BAD_REQUEST);
        }
        if (request.accompanyingIds().size() > properties.maxRosterIdsPerRequest()) {
            throw new AppException("FIELD_INVITE_TOO_MANY",
                    "Batch exceeds maximum of " + properties.maxRosterIdsPerRequest(),
                    HttpStatus.BAD_REQUEST);
        }
    }

    private void assertPlanExists(UUID operationPlanId) {
        List<UUID> rows = jdbcTemplate.query(
                "SELECT id FROM operation_plans WHERE id = ? LIMIT 1",
                (rs, rowNum) -> rs.getObject("id", UUID.class),
                operationPlanId);
        if (rows.isEmpty()) {
            throw new AppException("PAR_INVITE_PLAN_NOT_FOUND",
                    "Operation plan not found", HttpStatus.NOT_FOUND);
        }
    }

    private String resolveTourName(UUID operationPlanId) {
        try {
            List<String> names = jdbcTemplate.query("""
                    SELECT COALESCE(tp.name, 'Tour') AS tour_name
                    FROM operation_plans op
                    JOIN bookings b ON b.id = op.booking_id
                    LEFT JOIN tour_packages tp ON tp.id = b.tour_package_id
                    WHERE op.id = ?
                    LIMIT 1
                    """,
                    (rs, rowNum) -> rs.getString("tour_name"),
                    operationPlanId);
            if (!names.isEmpty() && StringUtils.hasText(names.get(0))) {
                return names.get(0);
            }
        } catch (Exception ignored) {
            // fall through
        }
        return "Tour";
    }

    // =========================================================================
    // Response builders
    // =========================================================================

    private static FieldInvitationBatchResponse buildResponse(UUID planId, List<FieldInvitationItemResult> results) {
        int invited = 0, resent = 0, linked = 0, skippedPhone = 0, skippedRole = 0, failed = 0;
        for (FieldInvitationItemResult r : results) {
            switch (r.outcome()) {
                case "INVITED"        -> invited++;
                case "RESENT"         -> resent++;
                case "LINKED_EXISTING" -> linked++;
                case "SKIPPED_NO_PHONE", "SKIPPED_NO_CONTACT" -> skippedPhone++;
                case "SKIPPED_ROLE"   -> skippedRole++;
                case "FAILED"         -> failed++;
                default -> {}
            }
        }
        return new FieldInvitationBatchResponse(planId, results,
                new FieldInvitationBatchResponse.Summary(
                        invited, resent, linked, skippedPhone, skippedRole, failed));
    }

    private static FieldInvitationItemResult failedResult(UUID accompanyingId, String fullNameMasked,
                                                           String phoneMasked, String role,
                                                           String code, String message) {
        return new FieldInvitationItemResult(
                accompanyingId, fullNameMasked, phoneMasked, role,
                null, null, null, "FAILED", code, message);
    }
}
