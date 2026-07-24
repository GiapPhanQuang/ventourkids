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
 * Handles Track A (Guardian) parent SMS invitations.
 *
 * <p>Decision rules implemented (per plan D6/D6b/D6c/D6d):</p>
 * <ul>
 *   <li>No phone → SKIPPED_NO_PHONE</li>
 *   <li>Phone belongs to non-PARENT staff → FAILED / PAR_INVITE_PHONE_CONFLICT</li>
 *   <li>Phone belongs to PARENT, activated (must_change_password=false) → upsert TRIP link, LINKED_EXISTING_ACTIVE</li>
 *   <li>Phone belongs to PARENT, still pending (must_change_password=true) → resend SMS, RESENT</li>
 *   <li>No account found → create PARENT account + TRIP link + invite SMS, INVITED</li>
 * </ul>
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
    private static final String OUTCOME_FAILED               = "FAILED";

    private final InvitationAuthorizationService authorizationService;
    private final AccountRepository accountRepository;
    private final AccountRoleAssignmentRepository roleAssignmentRepository;
    private final RoleRepository roleRepository;
    private final UserProfileRepository userProfileRepository;
    private final ParentInvitationRepository invitationRepository;
    private final SmsClient smsClient;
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
     * Process invite/resend grouped by parent phone so one SMS covers many children.
     */
    private ParentInvitationBatchResponse processBatch(
            UUID actorAccountId,
            UUID operationPlanId,
            List<UUID> rosterStudentIds,
            boolean forceResend) {

        List<ParentInvitationItemResult> results = new ArrayList<>();
        Map<String, List<RosterStudent>> byPhone = new LinkedHashMap<>();

        for (UUID rosterStudentId : rosterStudentIds) {
            RosterStudent student = loadRosterStudent(rosterStudentId, operationPlanId);
            if (student == null) {
                results.add(failed(rosterStudentId, null, null,
                        "PAR_INVITE_ROSTER_NOT_IN_PLAN", "Roster student not found in this plan"));
                continue;
            }

            String rawPhone = decryptPhone(student.phoneEncrypted());
            if (!StringUtils.hasText(rawPhone)) {
                results.add(skippedNoPhone(rosterStudentId, student.studentName(), student.phoneMasked()));
                continue;
            }

            String phone;
            try {
                phone = phoneNumberValidator.requireE164(rawPhone);
            } catch (AppException ex) {
                results.add(skippedNoPhone(rosterStudentId, student.studentName(), student.phoneMasked()));
                continue;
            }

            byPhone.computeIfAbsent(phone, key -> new ArrayList<>()).add(student);
        }

        for (Map.Entry<String, List<RosterStudent>> entry : byPhone.entrySet()) {
            results.addAll(processPhoneGroup(
                    actorAccountId, operationPlanId, entry.getKey(), entry.getValue(), forceResend));
        }

        return buildResponse(operationPlanId, results);
    }

    private List<ParentInvitationItemResult> processPhoneGroup(
            UUID actorAccountId,
            UUID operationPlanId,
            String phone,
            List<RosterStudent> students,
            boolean forceResend) {

        try {
            return accountRepository.findByPhoneNumber(phone)
                    .map(account -> handleExistingAccountGroup(
                            account, actorAccountId, operationPlanId, students, phone, forceResend))
                    .orElseGet(() -> handleNewAccountGroup(
                            actorAccountId, operationPlanId, students, phone));
        } catch (AppException ex) {
            log.warn("Invitation failed for phone group plan {}: {} {}",
                    operationPlanId, ex.getCode(), ex.getMessage());
            return students.stream()
                    .map(s -> failed(s.id(), s.studentName(), s.phoneMasked(), ex.getCode(), ex.getMessage()))
                    .toList();
        } catch (Exception ex) {
            log.error("Unexpected error inviting phone group for plan {}", operationPlanId, ex);
            return students.stream()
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
    // SMS event (sent AFTER_COMMIT to avoid SMS on rollback)
    // =========================================================================

    record SmsAfterCommitEvent(String phoneNumber, String message) {}

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onSmsAfterCommit(SmsAfterCommitEvent event) {
        try {
            smsClient.sendText(event.phoneNumber(), event.message());
        } catch (Exception ex) {
            // Log failure but do not re-throw — invitation already persisted as PENDING
            log.error("Invitation SMS failed for {}: {}", maskPhone(event.phoneNumber()), ex.getMessage());
        }
    }

    // =========================================================================
    // Core per-phone-group processing
    // =========================================================================

    private List<ParentInvitationItemResult> handleExistingAccountGroup(
            Account account,
            UUID actorAccountId,
            UUID operationPlanId,
            List<RosterStudent> students,
            String phone,
            boolean forceResend) {

        List<String> roleCodes = roleAssignmentRepository.findRoleCodesByAccountId(account.getId());
        boolean isParent = roleCodes.contains(AccountRole.PARENT.name());
        boolean isStaff  = roleCodes.stream().anyMatch(STAFF_ROLES::contains);

        if (isStaff && !isParent) {
            throw new AppException("PAR_INVITE_PHONE_CONFLICT",
                    "Phone belongs to a staff account; cannot invite as parent",
                    HttpStatus.CONFLICT);
        }

        if (!isParent) {
            assignRole(account, AccountRole.PARENT);
        }
        UserProfile profile = ensureParentProfile(account);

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
                actorAccountId, operationPlanId, account, profile, phone, outcome);

        return students.stream()
                .map(s -> result(s.id(), s.studentName(), s.phoneMasked(),
                        account.getId(), invitation.getId(), outcome))
                .toList();
    }

    private List<ParentInvitationItemResult> handleNewAccountGroup(
            UUID actorAccountId,
            UUID operationPlanId,
            List<RosterStudent> students,
            String phone) {

        for (RosterStudent student : students) {
            checkParentCap(student.id(), null);
        }

        Account account = new Account();
        account.setPhoneNumber(phone);
        account.setFullName("Phụ huynh");
        account.setPasswordHash(null);
        account.setAuthProvider(AuthProvider.LOCAL);
        account.setStatus(AccountStatus.ACTIVE);
        account.setMustChangePassword(true);
        accountRepository.saveAndFlush(account);

        assignRole(account, AccountRole.PARENT);
        UserProfile profile = ensureParentProfile(account);

        for (RosterStudent student : students) {
            upsertTripLink(profile.getId(), operationPlanId, student.id(),
                    student.phoneMasked(), student.tourDate());
        }

        ParentInvitation invitation = doSendInvitation(
                actorAccountId, operationPlanId, account, profile, phone, OUTCOME_INVITED);

        return students.stream()
                .map(s -> result(s.id(), s.studentName(), s.phoneMasked(),
                        account.getId(), invitation.getId(), OUTCOME_INVITED))
                .toList();
    }

    private ParentInvitation doSendInvitation(
            UUID actorAccountId,
            UUID operationPlanId,
            Account account,
            UserProfile profile,
            String phone,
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
        String smsMessage = properties.buildSmsMessage(url);
        eventPublisher.publishEvent(new SmsAfterCommitEvent(phone, smsMessage));

        log.info("Invitation {} ({}) created for phone {} plan {} by {}",
                invitation.getId(), outcome, maskPhone(phone), operationPlanId, actorAccountId);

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

    private Instant tripLinkExpiresAt(LocalDate tourDate) {
        if (tourDate == null) {
            return Instant.now().plus(Duration.ofDays(2));
        }
        return tourDate.plusDays(2).atStartOfDay(ZoneId.systemDefault()).toInstant();
    }

    // =========================================================================
    // Account helpers
    // =========================================================================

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

    // =========================================================================
    // Roster helpers (via JdbcTemplate to avoid roster entity coupling)
    // =========================================================================

    private RosterStudent loadRosterStudent(UUID rosterStudentId, UUID operationPlanId) {
        List<RosterStudent> rows = jdbcTemplate.query("""
                SELECT brs.id,
                       brs.full_name_masked AS student_name,
                       brs.parent_phone_encrypted,
                       brs.parent_phone_masked,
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
                        rs.getString("parent_phone_encrypted"),
                        rs.getString("parent_phone_masked"),
                        rs.getDate("tour_date") == null ? null : rs.getDate("tour_date").toLocalDate()),
                rosterStudentId, operationPlanId);
        return rows.isEmpty() ? null : rows.get(0);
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
                case "SKIPPED_NO_PHONE"     -> skipped++;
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

    private static ParentInvitationItemResult skippedNoPhone(UUID rosterStudentId, String name, String phoneMasked) {
        return new ParentInvitationItemResult(rosterStudentId, name, phoneMasked, null, null,
                OUTCOME_SKIPPED_NO_PHONE, null, null);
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

    // =========================================================================
    // Internal records
    // =========================================================================

    private record RosterStudent(
            UUID id,
            String studentName,
            String phoneEncrypted,
            String phoneMasked,
            LocalDate tourDate) {}
}
