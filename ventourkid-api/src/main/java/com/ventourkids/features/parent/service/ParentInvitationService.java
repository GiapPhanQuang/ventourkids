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
import com.ventourkids.features.parent.dto.ParentInvitationBatchResponse;
import com.ventourkids.features.parent.dto.ParentInvitationItemResult;
import com.ventourkids.features.parent.dto.ParentInvitationRequest;
import com.ventourkids.features.parent.entity.ParentInvitation;
import com.ventourkids.features.parent.repository.ParentInvitationRepository;
import com.ventourkids.features.roster.service.AesStringConverter;
import com.ventourkids.features.roster.service.RosterEncryptionException;
import com.ventourkids.integration.sms.SmsClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.util.StringUtils;

import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Handles Track A (Guardian) parent invitations.
 *
 * <p>Delivery: prefer email when roster has parent_email; fallback SMS when email missing or send fails.
 * Account identity still prefers phone when present.</p>
 */
@Service
public class ParentInvitationService {

    private static final Logger log = LoggerFactory.getLogger(ParentInvitationService.class);

    /** Staff roles that must NOT be invited as parents (phone conflict). */
    private static final Set<String> STAFF_ROLES = Set.of(
            "ADMIN", "SALES_STAFF", "TOUR_MANAGER", "TOUR_OPERATOR_STAFF", "SCHOOL_REPRESENTATIVE", "TOUR_GUIDE"
    );

    private static final int MAX_ACTIVE_PARENTS_PER_STUDENT = 4;

    private static final String OUTCOME_INVITED              = "INVITED";
    private static final String OUTCOME_RESENT               = "RESENT";
    private static final String OUTCOME_LINKED_EXISTING      = "LINKED_EXISTING_ACTIVE";
    private static final String OUTCOME_SKIPPED_NO_PHONE     = "SKIPPED_NO_PHONE";
    private static final String OUTCOME_SKIPPED_NO_CONTACT   = "SKIPPED_NO_CONTACT";
    private static final String OUTCOME_FAILED               = "FAILED";

    private final InvitationAuthorizationService authorizationService;
    private final AccountRepository accountRepository;
    private final AccountRoleAssignmentRepository roleAssignmentRepository;
    private final RoleRepository roleRepository;
    private final UserProfileRepository userProfileRepository;
    private final ParentInvitationRepository invitationRepository;
    private final SmsClient smsClient;
    private final com.ventourkids.integration.email.EmailClient emailClient;
    private final ParentInvitationProperties properties;
    private final PhoneNumberValidator phoneNumberValidator;
    private final JdbcTemplate jdbcTemplate;
    private final ApplicationEventPublisher eventPublisher;
    private final AesStringConverter aesStringConverter = new AesStringConverter();
    private final SecureRandom secureRandom = new SecureRandom();

    public ParentInvitationService(
            InvitationAuthorizationService authorizationService,
            AccountRepository accountRepository,
            AccountRoleAssignmentRepository roleAssignmentRepository,
            RoleRepository roleRepository,
            UserProfileRepository userProfileRepository,
            ParentInvitationRepository invitationRepository,
            SmsClient smsClient,
            com.ventourkids.integration.email.EmailClient emailClient,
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
        this.smsClient = smsClient;
        this.emailClient = emailClient;
        this.properties = properties;
        this.phoneNumberValidator = phoneNumberValidator;
        this.jdbcTemplate = jdbcTemplate;
        this.eventPublisher = eventPublisher;
    }

    // =========================================================================
    // Public API
    // =========================================================================

    /**
     * Invite parents in batch for an operation plan (Track A — Guardian).
     *
     * @param actorAccountId    the account of the staff member performing the invite
     * @param actorAuthorities  Spring Security authority strings for the actor
     * @param operationPlanId   the plan whose student roster is being invited
     * @param request           the invite request with rosterStudentIds
     * @return batch results with per-student outcomes and summary counts
     */
    @Transactional
    public ParentInvitationBatchResponse invite(
            UUID actorAccountId,
            Set<String> actorAuthorities,
            UUID operationPlanId,
            ParentInvitationRequest request) {

        validateRequest(request);
        authorizationService.assertCanInvite(actorAccountId, actorAuthorities, operationPlanId);
        assertPlanExists(operationPlanId);
        return processBatch(actorAccountId, operationPlanId, request.rosterStudentIds(), false);
    }

    /**
     * Resend invitations for students whose account is still pending activation.
     *
     * <p>Only students with {@code must_change_password=true} (not yet activated) will be resent.
     * Already-activated parents will receive outcome FAILED/PAR_INVITE_NOT_PENDING.</p>
     */
    @Transactional
    public ParentInvitationBatchResponse resend(
            UUID actorAccountId,
            Set<String> actorAuthorities,
            UUID operationPlanId,
            ParentInvitationRequest request) {

        validateRequest(request);
        authorizationService.assertCanInvite(actorAccountId, actorAuthorities, operationPlanId);
        assertPlanExists(operationPlanId);
        return processBatch(actorAccountId, operationPlanId, request.rosterStudentIds(), true);
    }

    /**
     * Process invite/resend grouped by phone (preferred) or email so one delivery covers many children.
     */
    private ParentInvitationBatchResponse processBatch(
            UUID actorAccountId,
            UUID operationPlanId,
            List<UUID> rosterStudentIds,
            boolean forceResend) {

        List<ParentInvitationItemResult> results = new ArrayList<>();
        Map<String, ContactGroup> byContact = new LinkedHashMap<>();

        for (UUID rosterStudentId : rosterStudentIds) {
            RosterStudent student = loadRosterStudent(rosterStudentId, operationPlanId);
            if (student == null) {
                results.add(failed(rosterStudentId, null, null,
                        "PAR_INVITE_ROSTER_NOT_IN_PLAN", "Roster student not found in this plan"));
                continue;
            }

            String rawPhone = decryptPhone(student.phoneEncrypted());
            String phone = null;
            if (StringUtils.hasText(rawPhone)) {
                try {
                    phone = phoneNumberValidator.requireE164(rawPhone);
                } catch (AppException ex) {
                    phone = null;
                }
            }
            String email = normalizeEmail(decryptEmail(student.emailEncrypted()));
            if (!StringUtils.hasText(phone) && !StringUtils.hasText(email)) {
                results.add(skippedNoContact(rosterStudentId, student.studentName(), student.phoneMasked()));
                continue;
            }

            String groupKey = StringUtils.hasText(phone) ? "P:" + phone : "E:" + email;
            final String resolvedPhone = phone;
            final String resolvedEmail = email;
            ContactGroup group = byContact.computeIfAbsent(groupKey,
                    key -> new ContactGroup(resolvedPhone, resolvedEmail));
            if (!StringUtils.hasText(group.email) && StringUtils.hasText(resolvedEmail)) {
                group.email = resolvedEmail;
            }
            if (!StringUtils.hasText(group.phone) && StringUtils.hasText(resolvedPhone)) {
                group.phone = resolvedPhone;
            }
            group.students.add(student);
        }

        for (ContactGroup group : byContact.values()) {
            results.addAll(processContactGroup(actorAccountId, operationPlanId, group, forceResend));
        }

        return buildResponse(operationPlanId, results);
    }

    private List<ParentInvitationItemResult> processContactGroup(
            UUID actorAccountId,
            UUID operationPlanId,
            ContactGroup group,
            boolean forceResend) {

        try {
            Account byPhone = StringUtils.hasText(group.phone)
                    ? accountRepository.findByPhoneNumber(group.phone).orElse(null) : null;
            Account byEmail = StringUtils.hasText(group.email)
                    ? accountRepository.findByEmailIgnoreCase(group.email).orElse(null) : null;
            Account account = resolveExistingAccount(byPhone, byEmail);
            if (account != null) {
                return handleExistingAccountGroup(
                        account, actorAccountId, operationPlanId, group, forceResend);
            }
            return handleNewAccountGroup(actorAccountId, operationPlanId, group);
        } catch (AppException ex) {
            log.warn("Invitation failed for contact group plan {}: {} {}",
                    operationPlanId, ex.getCode(), ex.getMessage());
            return group.students.stream()
                    .map(s -> failed(s.id(), s.studentName(), s.phoneMasked(), ex.getCode(), ex.getMessage()))
                    .toList();
        } catch (Exception ex) {
            log.error("Unexpected error inviting contact group for plan {}", operationPlanId, ex);
            return group.students.stream()
                    .map(s -> failed(s.id(), s.studentName(), s.phoneMasked(),
                            "PAR_INVITE_INTERNAL", "Internal error"))
                    .toList();
        }
    }

    /**
     * List invitation statuses for all students in a plan.
     */
    @Transactional(readOnly = true)
    public List<ParentInvitationItemResult> list(
            UUID actorAccountId,
            Set<String> actorAuthorities,
            UUID operationPlanId) {

        authorizationService.assertCanInvite(actorAccountId, actorAuthorities, operationPlanId);
        assertPlanExists(operationPlanId);

        // Join via parent_links (not encrypted phone) so list status is accurate
        return jdbcTemplate.query("""
                SELECT brs.id AS roster_student_id,
                       brs.full_name_masked AS student_display_name,
                       brs.parent_phone_masked,
                       a.id AS account_id,
                       pi.id AS invitation_id,
                       pi.status AS invitation_status,
                       a.must_change_password
                FROM booking_roster_students brs
                LEFT JOIN parent_links pl
                       ON pl.roster_student_id = brs.id
                      AND pl.operation_plan_id = brs.operation_plan_id
                      AND pl.link_type = 'TRIP'
                      AND pl.status = 'ACTIVE'
                      AND (pl.expires_at IS NULL OR pl.expires_at > now())
                LEFT JOIN user_profiles up
                       ON up.id = pl.parent_profile_id
                      AND up.role_type = 'PARENT'
                LEFT JOIN accounts a ON a.id = up.account_id
                LEFT JOIN LATERAL (
                       SELECT i.id, i.status
                       FROM parent_invitations i
                       WHERE i.account_id = a.id
                         AND i.operation_plan_id = brs.operation_plan_id
                         AND i.invite_kind = 'GUARDIAN'
                       ORDER BY i.created_at DESC
                       LIMIT 1
                ) pi ON true
                WHERE brs.operation_plan_id = ?
                  AND brs.roster_status = 'ACTIVE'
                ORDER BY brs.created_at ASC
                """,
                (rs, rowNum) -> {
                    String invStatus = rs.getString("invitation_status");
                    Boolean mustChange = rs.getObject("must_change_password", Boolean.class);
                    UUID accountId = rs.getObject("account_id", UUID.class);
                    String outcome;
                    if (accountId != null && Boolean.FALSE.equals(mustChange)) {
                        outcome = OUTCOME_LINKED_EXISTING;
                    } else {
                        outcome = resolveOutcomeFromStatus(invStatus, mustChange);
                    }
                    return new ParentInvitationItemResult(
                            rs.getObject("roster_student_id", UUID.class),
                            rs.getString("student_display_name"),
                            rs.getString("parent_phone_masked"),
                            accountId,
                            rs.getObject("invitation_id", UUID.class),
                            outcome, null, null);
                },
                operationPlanId);
    }

    // =========================================================================
    // Invite delivery (email first, SMS fallback) — AFTER_COMMIT
    // =========================================================================

    /** Shared with field-adult invites. Prefer email; fallback SMS. */
    public record InviteDeliveryAfterCommitEvent(
            String email, String phoneNumber, String inviteUrl, String inviteKind) {}

    /** @deprecated use {@link InviteDeliveryAfterCommitEvent} */
    public record SmsAfterCommitEvent(String phoneNumber, String message) {}

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onInviteDeliveryAfterCommit(InviteDeliveryAfterCommitEvent event) {
        boolean emailSent = false;
        if (StringUtils.hasText(event.email())) {
            try {
                emailClient.sendAccountInvitation(event.email(), event.inviteUrl(), event.inviteKind());
                emailSent = true;
                log.info("Invitation email sent ({}) to {}", event.inviteKind(), maskEmail(event.email()));
            } catch (Exception ex) {
                log.warn("Invitation email failed for {}: {}; trying SMS fallback",
                        maskEmail(event.email()), ex.getMessage());
            }
        }
        if (!emailSent && StringUtils.hasText(event.phoneNumber())) {
            try {
                String smsMessage = "GUARDIAN".equalsIgnoreCase(event.inviteKind())
                        ? properties.buildSmsMessage(event.inviteUrl())
                        : properties.buildFieldSmsMessage(event.inviteUrl());
                smsClient.sendText(event.phoneNumber(), smsMessage);
                log.info("Invitation SMS fallback sent ({}) to {}", event.inviteKind(),
                        maskPhone(event.phoneNumber()));
            } catch (Exception ex) {
                log.error("Invitation SMS failed for {}: {}", maskPhone(event.phoneNumber()), ex.getMessage());
            }
        } else if (!emailSent) {
            log.error("Invitation has no delivery channel (email/SMS both unavailable) kind={}",
                    event.inviteKind());
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onSmsAfterCommit(SmsAfterCommitEvent event) {
        try {
            smsClient.sendText(event.phoneNumber(), event.message());
        } catch (Exception ex) {
            log.error("Invitation SMS failed for {}: {}", maskPhone(event.phoneNumber()), ex.getMessage());
        }
    }

    // =========================================================================
    // Core per-contact-group processing
    // =========================================================================

    private List<ParentInvitationItemResult> handleExistingAccountGroup(
            Account account,
            UUID actorAccountId,
            UUID operationPlanId,
            ContactGroup group,
            boolean forceResend) {

        List<RosterStudent> students = group.students;
        List<String> roleCodes = roleAssignmentRepository.findRoleCodesByAccountId(account.getId());
        boolean isParent = roleCodes.contains(AccountRole.PARENT.name());
        boolean isStaff  = roleCodes.stream().anyMatch(STAFF_ROLES::contains);

        if (isStaff && !isParent) {
            throw new AppException("PAR_INVITE_PHONE_CONFLICT",
                    "Phone/email belongs to a staff account; cannot invite as parent",
                    HttpStatus.CONFLICT);
        }

        if (!isParent) {
            assignRole(account, AccountRole.PARENT);
        }
        attachMissingContactsIfFree(account, group.phone, group.email);
        UserProfile profile = ensureParentProfile(account);
        applyRosterDisplayName(account, profile, resolveParentDisplayName(group));

        for (RosterStudent student : students) {
            checkParentCap(student.id(), profile.getId());
            upsertTripLink(profile.getId(), operationPlanId, student.id(),
                    student.phoneMasked(), student.tourDate());
        }

        if (!account.isMustChangePassword()) {
            if (forceResend) {
                throw new AppException("PAR_INVITE_NOT_PENDING",
                        "Account is already activated; no pending invitation to resend",
                        HttpStatus.CONFLICT);
            }
            return students.stream()
                    .map(s -> result(s.id(), s.studentName(), s.phoneMasked(),
                            account.getId(), null, OUTCOME_LINKED_EXISTING))
                    .toList();
        }

        boolean hadPending = invitationRepository
                .findPending(account.getId(), operationPlanId, ParentInvitation.KIND_GUARDIAN)
                .isPresent();
        String outcome = (forceResend || hadPending) ? OUTCOME_RESENT : OUTCOME_INVITED;
        ParentInvitation invitation = doSendInvitation(
                actorAccountId, operationPlanId, account, profile, group, outcome);

        return students.stream()
                .map(s -> result(s.id(), s.studentName(), s.phoneMasked(),
                        account.getId(), invitation.getId(), outcome))
                .toList();
    }

    private List<ParentInvitationItemResult> handleNewAccountGroup(
            UUID actorAccountId,
            UUID operationPlanId,
            ContactGroup group) {

        for (RosterStudent student : group.students) {
            checkParentCap(student.id(), null);
        }

        Account account = new Account();
        account.setPhoneNumber(group.phone);
        account.setEmail(group.email);
        account.setFullName(resolveParentDisplayName(group));
        account.setPasswordHash(null);
        account.setAuthProvider(AuthProvider.LOCAL);
        account.setStatus(AccountStatus.ACTIVE);
        account.setMustChangePassword(true);
        accountRepository.saveAndFlush(account);

        assignRole(account, AccountRole.PARENT);
        UserProfile profile = ensureParentProfile(account);

        for (RosterStudent student : group.students) {
            upsertTripLink(profile.getId(), operationPlanId, student.id(),
                    student.phoneMasked(), student.tourDate());
        }

        ParentInvitation invitation = doSendInvitation(
                actorAccountId, operationPlanId, account, profile, group, OUTCOME_INVITED);

        return group.students.stream()
                .map(s -> result(s.id(), s.studentName(), s.phoneMasked(),
                        account.getId(), invitation.getId(), OUTCOME_INVITED))
                .toList();
    }

    private ParentInvitation doSendInvitation(
            UUID actorAccountId,
            UUID operationPlanId,
            Account account,
            UserProfile profile,
            ContactGroup group,
            String outcome) {

        Instant now = Instant.now();
        invitationRepository.findPending(account.getId(), operationPlanId, ParentInvitation.KIND_GUARDIAN)
                .ifPresent(pending -> {
                    Instant cooldownUntil = pending.getLastSentAt()
                            .plusSeconds(properties.resendCooldownSeconds());
                    if (now.isBefore(cooldownUntil)) {
                        throw new AppException("PAR_INVITE_RESEND_COOLDOWN",
                                "Invitation resend cooldown is active",
                                HttpStatus.TOO_MANY_REQUESTS);
                    }
                });

        invitationRepository.revokeAllPending(account.getId(), operationPlanId,
                ParentInvitation.KIND_GUARDIAN, now);

        byte[] tokenBytes = new byte[properties.tokenBytes()];
        secureRandom.nextBytes(tokenBytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes);
        String tokenHash = HashUtils.sha256(rawToken);

        ParentInvitation invitation = new ParentInvitation();
        invitation.setAccountId(account.getId());
        invitation.setParentProfileId(profile.getId());
        invitation.setOperationPlanId(operationPlanId);
        invitation.setInviteKind(ParentInvitation.KIND_GUARDIAN);
        invitation.setTokenHash(tokenHash);
        invitation.setStatus(ParentInvitation.STATUS_PENDING);
        invitation.setExpiresAt(now.plus(Duration.ofHours(properties.ttlHours())));
        invitation.setInvitedByAccountId(actorAccountId);
        invitation.setLastSentAt(now);
        invitation.setSendCount(1);
        invitationRepository.save(invitation);

        String url = properties.buildInvitationUrl(rawToken);
        eventPublisher.publishEvent(new InviteDeliveryAfterCommitEvent(
                group.email, group.phone, url, "GUARDIAN"));

        log.info("Invitation {} ({}) created for contact phone={} email={} plan {} by {}",
                invitation.getId(), outcome,
                group.phone != null ? maskPhone(group.phone) : "-",
                group.email != null ? maskEmail(group.email) : "-",
                operationPlanId, actorAccountId);

        return invitation;
    }

    // =========================================================================
    // Trip link upsert
    // =========================================================================

    private void upsertTripLink(UUID parentProfileId, UUID operationPlanId, UUID rosterStudentId,
                                String contactPhone, LocalDate tourDate) {
        Timestamp expiresAt = Timestamp.from(tripLinkExpiresAt(tourDate));
        int updated = jdbcTemplate.update("""
                UPDATE parent_links
                SET status = 'ACTIVE',
                    contact_phone = ?,
                    expires_at = ?,
                    revoked_at = NULL,
                    updated_at = now()
                WHERE parent_profile_id = ?
                  AND operation_plan_id = ?
                  AND roster_student_id = ?
                """, contactPhone, expiresAt, parentProfileId, operationPlanId, rosterStudentId);
        if (updated == 0) {
            jdbcTemplate.update("""
                    INSERT INTO parent_links
                        (id, parent_profile_id, operation_plan_id, roster_student_id, status, link_type,
                         contact_phone, linked_at, expires_at, created_at, updated_at)
                    VALUES (?, ?, ?, ?, 'ACTIVE', 'TRIP', ?, now(), ?, now(), now())
                    """, UUID.randomUUID(), parentProfileId, operationPlanId,
                    rosterStudentId, contactPhone, expiresAt);
        }
    }

    /**
     * Same rule as {@code ParentTripLinkService}: never create an already-expired trip link.
     */
    private Instant tripLinkExpiresAt(LocalDate tourDate) {
        Instant floor = Instant.now().plus(Duration.ofDays(7));
        if (tourDate == null) {
            return floor;
        }
        Instant byTour = tourDate.plusDays(7).atStartOfDay(ZoneId.systemDefault()).toInstant();
        return byTour.isAfter(floor) ? byTour : floor;
    }

    // =========================================================================
    // Account helpers
    // =========================================================================

    private static Account resolveExistingAccount(Account byPhone, Account byEmail) {
        if (byPhone == null) {
            return byEmail;
        }
        if (byEmail == null || byPhone.getId().equals(byEmail.getId())) {
            return byPhone;
        }
        // Same person split across two accounts — prefer activated.
        if (!byEmail.isMustChangePassword() && byPhone.isMustChangePassword()) {
            return byEmail;
        }
        if (!byPhone.isMustChangePassword() && byEmail.isMustChangePassword()) {
            return byPhone;
        }
        return byPhone;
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

    private UserProfile ensureParentProfile(Account account) {
        return userProfileRepository.findByAccount_IdAndRoleType(account.getId(), UserProfile.ROLE_PARENT)
                .orElseGet(() -> {
                    UserProfile profile = new UserProfile();
                    profile.setAccount(account);
                    profile.setRoleType(UserProfile.ROLE_PARENT);
                    profile.setFullName(account.getFullName());
                    profile.setContactPhone(account.getPhoneNumber());
                    return userProfileRepository.saveAndFlush(profile);
                });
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

    private static String resolveParentDisplayName(ContactGroup group) {
        for (RosterStudent student : group.students) {
            if (StringUtils.hasText(student.parentName())) {
                return truncateName(student.parentName().trim());
            }
        }
        return "Phụ huynh";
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

    // =========================================================================
    // Roster helpers (via JdbcTemplate to avoid roster entity coupling)
    // =========================================================================

    private RosterStudent loadRosterStudent(UUID rosterStudentId, UUID operationPlanId) {
        List<RosterStudent> rows = jdbcTemplate.query("""
                SELECT brs.id,
                       brs.full_name_masked AS student_name,
                       brs.parent_name_encrypted,
                       brs.parent_phone_encrypted,
                       brs.parent_phone_masked,
                       brs.parent_email_encrypted,
                       b.desired_tour_date AS tour_date
                FROM booking_roster_students brs
                JOIN operation_plans op ON op.id = brs.operation_plan_id
                JOIN bookings b ON b.id = op.booking_id
                WHERE brs.id = ?
                  AND brs.operation_plan_id = ?
                  AND brs.roster_status = 'ACTIVE'
                  AND brs.anonymized_at IS NULL
                LIMIT 1
                """,
                (rs, rowNum) -> new RosterStudent(
                        rs.getObject("id", UUID.class),
                        rs.getString("student_name"),
                        decryptName(rs.getString("parent_name_encrypted")),
                        rs.getString("parent_phone_encrypted"),
                        rs.getString("parent_phone_masked"),
                        rs.getString("parent_email_encrypted"),
                        rs.getDate("tour_date") == null ? null : rs.getDate("tour_date").toLocalDate()),
                rosterStudentId, operationPlanId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private String decryptName(String encrypted) {
        if (!StringUtils.hasText(encrypted)) {
            return null;
        }
        try {
            return aesStringConverter.convertToEntityAttribute(encrypted);
        } catch (RosterEncryptionException ex) {
            log.warn("Failed to decrypt parent name: {}", ex.getMessage());
            return null;
        }
    }

    private String decryptPhone(String encrypted) {
        if (!StringUtils.hasText(encrypted)) {
            return null;
        }
        try {
            return aesStringConverter.convertToEntityAttribute(encrypted);
        } catch (RosterEncryptionException ex) {
            log.warn("Failed to decrypt parent phone: {}", ex.getMessage());
            return null;
        }
    }

    private String decryptEmail(String encrypted) {
        if (!StringUtils.hasText(encrypted)) {
            return null;
        }
        try {
            return aesStringConverter.convertToEntityAttribute(encrypted);
        } catch (RosterEncryptionException ex) {
            log.warn("Failed to decrypt parent email: {}", ex.getMessage());
            return null;
        }
    }

    private static String normalizeEmail(String email) {
        if (!StringUtils.hasText(email)) {
            return null;
        }
        String trimmed = email.trim().toLowerCase();
        return trimmed.contains("@") ? trimmed : null;
    }

    private void checkParentCap(UUID rosterStudentId, UUID excludingParentProfileId) {
        Integer count;
        if (excludingParentProfileId == null) {
            count = jdbcTemplate.queryForObject("""
                    SELECT COUNT(*) FROM parent_links
                    WHERE roster_student_id = ?
                      AND status = 'ACTIVE'
                      AND (expires_at IS NULL OR expires_at > now())
                    """, Integer.class, rosterStudentId);
        } else {
            count = jdbcTemplate.queryForObject("""
                    SELECT COUNT(*) FROM parent_links
                    WHERE roster_student_id = ?
                      AND status = 'ACTIVE'
                      AND (expires_at IS NULL OR expires_at > now())
                      AND parent_profile_id <> ?
                    """, Integer.class, rosterStudentId, excludingParentProfileId);
        }
        if (count != null && count >= MAX_ACTIVE_PARENTS_PER_STUDENT) {
            throw new AppException("PAR_INVITE_PARENT_CAP",
                    "Maximum number of linked parents reached for this student",
                    HttpStatus.UNPROCESSABLE_ENTITY);
        }
    }

    // =========================================================================
    // Validation helpers
    // =========================================================================

    private void validateRequest(ParentInvitationRequest request) {
        if (request == null || request.rosterStudentIds() == null || request.rosterStudentIds().isEmpty()) {
            throw new AppException("PAR_INVITE_EMPTY", "rosterStudentIds must not be empty", HttpStatus.BAD_REQUEST);
        }
        if (request.rosterStudentIds().size() > properties.maxRosterIdsPerRequest()) {
            throw new AppException("PAR_INVITE_TOO_MANY",
                    "Batch size exceeds maximum of " + properties.maxRosterIdsPerRequest(),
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

    // =========================================================================
    // Result builders
    // =========================================================================

    private static ParentInvitationBatchResponse buildResponse(UUID planId, List<ParentInvitationItemResult> results) {
        int invited = 0, resent = 0, linked = 0, skipped = 0, failed = 0;
        for (ParentInvitationItemResult r : results) {
            switch (r.outcome()) {
                case "INVITED"              -> invited++;
                case "RESENT"               -> resent++;
                case "LINKED_EXISTING_ACTIVE" -> linked++;
                case "SKIPPED_NO_PHONE", "SKIPPED_NO_CONTACT" -> skipped++;
                case "FAILED"               -> failed++;
                default -> {}
            }
        }
        return new ParentInvitationBatchResponse(planId, results,
                new ParentInvitationBatchResponse.Summary(invited, resent, linked, skipped, failed));
    }

    private static ParentInvitationItemResult result(UUID rosterStudentId, String name, String phoneMasked,
                                                      UUID accountId, UUID invId, String outcome) {
        return new ParentInvitationItemResult(rosterStudentId, name, phoneMasked, accountId, invId,
                outcome, null, null);
    }

    private static ParentInvitationItemResult skippedNoContact(UUID rosterStudentId, String name, String phoneMasked) {
        return new ParentInvitationItemResult(rosterStudentId, name, phoneMasked, null, null,
                OUTCOME_SKIPPED_NO_CONTACT, null, null);
    }

    private static ParentInvitationItemResult failed(UUID rosterStudentId, String name, String phoneMasked,
                                                      String code, String message) {
        return new ParentInvitationItemResult(rosterStudentId, name, phoneMasked, null, null,
                OUTCOME_FAILED, code, message);
    }

    private static String resolveOutcomeFromStatus(String invStatus, Boolean mustChangePassword) {
        if (invStatus == null) return "NOT_INVITED";
        return switch (invStatus) {
            case "PENDING"  -> mustChangePassword == Boolean.TRUE ? "INVITED" : "LINKED_EXISTING_ACTIVE";
            case "ACCEPTED" -> "LINKED_EXISTING_ACTIVE";
            case "EXPIRED"  -> "EXPIRED";
            case "REVOKED"  -> "REVOKED";
            default         -> invStatus;
        };
    }

    private static String maskPhone(String phone) {
        if (!StringUtils.hasText(phone) || phone.length() < 5) return "***";
        return "****" + phone.substring(phone.length() - 4);
    }

    private static String maskEmail(String email) {
        if (!StringUtils.hasText(email) || !email.contains("@")) return "***";
        String[] parts = email.split("@", 2);
        String name = parts[0];
        return (name.length() <= 2 ? "***" : name.substring(0, 2) + "***") + "@" + parts[1];
    }

    // =========================================================================
    // Internal records
    // =========================================================================

    private static final class ContactGroup {
        String phone;
        String email;
        final List<RosterStudent> students = new ArrayList<>();

        ContactGroup(String phone, String email) {
            this.phone = phone;
            this.email = email;
        }
    }

    private record RosterStudent(
            UUID id,
            String studentName,
            String parentName,
            String phoneEncrypted,
            String phoneMasked,
            String emailEncrypted,
            LocalDate tourDate) {}
}
