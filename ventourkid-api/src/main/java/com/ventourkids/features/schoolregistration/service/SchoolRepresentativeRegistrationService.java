package com.ventourkids.features.schoolregistration.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.common.validation.PhoneNumberValidator;
import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.entity.AccountRole;
import com.ventourkids.features.identity.entity.AccountRoleAssignment;
import com.ventourkids.features.identity.entity.AccountRoleId;
import com.ventourkids.features.identity.entity.AccountStatus;
import com.ventourkids.features.identity.entity.AuthProvider;
import com.ventourkids.features.identity.entity.RegistrationRequestStatus;
import com.ventourkids.features.identity.entity.Role;
import com.ventourkids.features.identity.entity.School;
import com.ventourkids.features.identity.entity.SchoolRepresentativeProfile;
import com.ventourkids.features.identity.entity.SchoolRepresentativeRegistrationRequest;
import com.ventourkids.features.identity.entity.SchoolStatus;
import com.ventourkids.features.identity.repository.AccountRepository;
import com.ventourkids.features.identity.repository.AccountRoleAssignmentRepository;
import com.ventourkids.features.identity.repository.RoleRepository;
import com.ventourkids.features.identity.repository.SchoolRepository;
import com.ventourkids.features.identity.repository.SchoolRepresentativeProfileRepository;
import com.ventourkids.features.identity.repository.SchoolRepresentativeRegistrationRequestRepository;
import com.ventourkids.features.identity.service.OtpService;
import com.ventourkids.features.identity.service.RateLimitService;
import com.ventourkids.features.identity.service.SchoolDedupeService;
import com.ventourkids.features.identity.service.SchoolDedupeService.SchoolCandidate;
import com.ventourkids.features.identity.service.SchoolDedupeService.SchoolDuplicateMatch;
import com.ventourkids.features.schoolregistration.dto.RegistrationRequestResponse;
import com.ventourkids.features.schoolregistration.dto.RegistrationStatusResponse;
import com.ventourkids.features.schoolregistration.dto.SubmitSchoolRepresentativeRegistrationRequest;
import com.ventourkids.integration.email.EmailClient;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * Soft-onboard school representative registration: account + school (DB or Map4D) + phone OTP.
 * No proof document, no admin approval, no revision/reject flow.
 */
@Service
public class SchoolRepresentativeRegistrationService {

    private final SchoolRepresentativeRegistrationRequestRepository requestRepository;
    private final SchoolRepository schoolRepository;
    private final AccountRepository accountRepository;
    private final SchoolRepresentativeProfileRepository profileRepository;
    private final AccountRoleAssignmentRepository accountRoleAssignmentRepository;
    private final RoleRepository roleRepository;
    private final RateLimitService rateLimitService;
    private final OtpService otpService;
    private final EmailClient emailClient;
    private final PasswordEncoder passwordEncoder;
    private final PhoneNumberValidator phoneNumberValidator;
    private final SchoolDedupeService schoolDedupeService;

    public SchoolRepresentativeRegistrationService(
            SchoolRepresentativeRegistrationRequestRepository requestRepository,
            SchoolRepository schoolRepository,
            AccountRepository accountRepository,
            SchoolRepresentativeProfileRepository profileRepository,
            AccountRoleAssignmentRepository accountRoleAssignmentRepository,
            RoleRepository roleRepository,
            RateLimitService rateLimitService,
            OtpService otpService,
            EmailClient emailClient,
            PasswordEncoder passwordEncoder,
            PhoneNumberValidator phoneNumberValidator,
            SchoolDedupeService schoolDedupeService) {
        this.requestRepository = requestRepository;
        this.schoolRepository = schoolRepository;
        this.accountRepository = accountRepository;
        this.profileRepository = profileRepository;
        this.accountRoleAssignmentRepository = accountRoleAssignmentRepository;
        this.roleRepository = roleRepository;
        this.rateLimitService = rateLimitService;
        this.otpService = otpService;
        this.emailClient = emailClient;
        this.passwordEncoder = passwordEncoder;
        this.phoneNumberValidator = phoneNumberValidator;
        this.schoolDedupeService = schoolDedupeService;
    }

    @Transactional
    public RegistrationRequestResponse submitRequest(SubmitSchoolRepresentativeRegistrationRequest command,
            String clientIp) {
        if (!java.util.Objects.equals(command.password(), command.confirmPassword())) {
            throw new AppException(
                    "AUTH_PASSWORD_CONFIRM_MISMATCH",
                    "Password confirmation does not match",
                    HttpStatus.BAD_REQUEST);
        }
        String normalizedPhone = phoneNumberValidator.requireE164(command.phone());
        String normalizedEmail = normalizeEmail(command.email());

        rateLimitService.check("submit_registration_ip:" + clientIp, 5, 3600);
        rateLimitService.check("submit_registration_phone:" + normalizedPhone, 3, 3600);

        Optional<Account> pendingByEmail = accountRepository.findByEmailIgnoreCase(normalizedEmail)
                .filter(account -> account.getStatus() == AccountStatus.PHONE_VERIFICATION_PENDING);
        if (pendingByEmail.isPresent()) {
            return resumePendingRegistration(pendingByEmail.get(), command, normalizedPhone, normalizedEmail);
        }

        ensureRegistrationIdentifiersAvailable(normalizedEmail, normalizedPhone, null);

        School school = resolveSchool(command);

        Account account = new Account();
        account.setEmail(normalizedEmail);
        account.setPhoneNumber(normalizedPhone);
        account.setFullName(command.fullName());
        account.setPasswordHash(passwordEncoder.encode(command.password()));
        account.setAuthProvider(AuthProvider.LOCAL);
        account.setStatus(AccountStatus.PHONE_VERIFICATION_PENDING);
        accountRepository.save(account);

        String positionTitle = StringUtils.hasText(command.positionTitle())
                ? command.positionTitle().trim()
                : "Người đại diện";

        SchoolRepresentativeProfile profile = new SchoolRepresentativeProfile();
        profile.setAccount(account);
        profile.setSchool(school);
        profile.setFullName(command.fullName());
        profile.setPositionTitle(positionTitle);
        profile.setDepartment(blankToNull(command.department()));
        profile.setParticipationReason(blankToNull(command.reason()));
        profile.setContactEmail(normalizedEmail);
        profile.setContactPhone(normalizedPhone);
        profileRepository.save(profile);

        SchoolRepresentativeRegistrationRequest request = new SchoolRepresentativeRegistrationRequest();
        request.setAccount(account);
        request.setProfile(profile);
        request.setSchool(school);
        request.setStatus(RegistrationRequestStatus.PENDING_PHONE_VERIFICATION);
        request = requestRepository.save(request);

        sendRegistrationOtp(normalizedEmail);

        return new RegistrationRequestResponse(request.getId(), request.getStatus(), "OTP sent to email");
    }

    /**
     * Resend registration OTP for a pending school-representative request (e.g. after OTP TTL expired).
     */
    @Transactional(readOnly = true)
    public RegistrationRequestResponse resendEmailOtp(UUID requestId, String email) {
        String normalizedEmail = normalizeEmail(email);
        SchoolRepresentativeRegistrationRequest request = loadPendingRequestForEmail(requestId, normalizedEmail);

        rateLimitService.check("resend_reg_otp_email:" + normalizedEmail, 5, 3600);
        rateLimitService.check("resend_reg_otp_request:" + requestId, 5, 3600);

        sendRegistrationOtp(normalizedEmail);

        return new RegistrationRequestResponse(request.getId(), request.getStatus(), "OTP resent to email");
    }

    private School resolveSchool(SubmitSchoolRepresentativeRegistrationRequest command) {
        if (command.existingSchoolId() != null) {
            if (StringUtils.hasText(command.schoolName())
                    || StringUtils.hasText(command.schoolAddressLine())) {
                throw new AppException("SCHOOL_SELECTION_CONFLICT",
                        "Choose an existing school or create a new school, not both",
                        HttpStatus.BAD_REQUEST);
            }
            return schoolRepository.findById(command.existingSchoolId())
                    .orElseThrow(() -> new AppException("SCHOOL_NOT_FOUND", "School not found", HttpStatus.NOT_FOUND));
        }

        if (!StringUtils.hasText(command.schoolName()) || !StringUtils.hasText(command.schoolAddressLine())) {
            throw new AppException("SCHOOL_REQUIRED",
                    "School name and address are required when creating a new school",
                    HttpStatus.BAD_REQUEST);
        }
        if (!StringUtils.hasText(command.schoolPhone())) {
            throw new AppException("SCHOOL_PHONE_REQUIRED",
                    "School phone is required when creating a new school",
                    HttpStatus.BAD_REQUEST);
        }

        // Org contact is separate from the representative's personal phone/email.
        String schoolPhone = phoneNumberValidator.requireE164(command.schoolPhone());
        String schoolEmail = blankToNull(command.schoolEmail());

        List<SchoolDuplicateMatch> matches = schoolDedupeService.findMatches(new SchoolCandidate(
                command.schoolName(),
                command.schoolAddressLine(),
                schoolPhone,
                command.schoolLatitude(),
                command.schoolLongitude()));
        SchoolDuplicateMatch hard = matches.stream()
                .filter(m -> SchoolDedupeService.STRENGTH_HARD.equals(m.matchStrength()))
                .findFirst()
                .orElse(null);
        if (hard != null) {
            throw new AppException(
                    "IAM_SCHOOL_DUPLICATE",
                    "Trường \"" + hard.name() + "\" đã tồn tại — hãy chọn trường có sẵn thay vì tạo mới.",
                    HttpStatus.CONFLICT,
                    schoolDedupeService.toDetails(hard, matches));
        }

        School school = new School();
        school.setName(command.schoolName().trim());
        school.setAddressLine(command.schoolAddressLine().trim());
        school.setPhone(schoolPhone);
        school.setEmail(schoolEmail);
        school.setWebsiteUrl(blankToNull(command.schoolWebsiteUrl()));
        school.setLatitude(command.schoolLatitude());
        school.setLongitude(command.schoolLongitude());
        // Soft-onboard: usable immediately (no admin school verification).
        school.setStatus(SchoolStatus.ACTIVE);
        return schoolRepository.save(school);
    }

    @Transactional
    public RegistrationRequestResponse verifyPhoneOtp(UUID requestId, String email, String otpCode) {
        String normalizedEmail = normalizeEmail(email);

        SchoolRepresentativeRegistrationRequest request = loadPendingRequestForEmail(requestId, normalizedEmail);

        otpService.verifyRegisterOtp(normalizedEmail, otpCode);

        Account account = request.getAccount();
        account.setStatus(AccountStatus.ACTIVE);
        accountRepository.save(account);

        assignSchoolRepresentativeRole(account);

        request.setStatus(RegistrationRequestStatus.APPROVED);
        requestRepository.save(request);

        otpService.clearRegisterOtp(normalizedEmail);

        return new RegistrationRequestResponse(request.getId(), request.getStatus(),
                "Phone verified — account is ready to sign in");
    }

    private void assignSchoolRepresentativeRole(Account account) {
        if (account.getId() == null) {
            throw new AppException("IAM-005", "Account not found", HttpStatus.NOT_FOUND);
        }
        if (accountRoleAssignmentRepository.existsByAccount_IdAndRole_Code(
                account.getId(), AccountRole.SCHOOL_REPRESENTATIVE.name())) {
            return;
        }
        Role role = roleRepository.findByCode(AccountRole.SCHOOL_REPRESENTATIVE.name())
                .orElseThrow(() -> new AppException("IAM_ROLE_CONFIG_MISSING",
                        "School representative role is not configured",
                        HttpStatus.INTERNAL_SERVER_ERROR));
        AccountRoleAssignment assignment = new AccountRoleAssignment();
        assignment.setAccount(account);
        assignment.setRole(role);
        assignment.setId(new AccountRoleId(account.getId(), role.getId()));
        accountRoleAssignmentRepository.save(assignment);
    }

    @Transactional(readOnly = true)
    public RegistrationStatusResponse getStatusByRequestId(UUID requestId) {
        SchoolRepresentativeRegistrationRequest request = requestRepository.findById(requestId)
                .orElseThrow(() -> new AppException("REQUEST_NOT_FOUND", "Registration request not found",
                        HttpStatus.NOT_FOUND));
        return new RegistrationStatusResponse(request.getId(), request.getStatus());
    }

    private RegistrationRequestResponse resumePendingRegistration(
            Account account,
            SubmitSchoolRepresentativeRegistrationRequest command,
            String normalizedPhone,
            String normalizedEmail) {
        ensureRegistrationIdentifiersAvailable(normalizedEmail, normalizedPhone, account.getId());

        SchoolRepresentativeRegistrationRequest request = requestRepository
                .findFirstByAccount_IdAndStatus(account.getId(), RegistrationRequestStatus.PENDING_PHONE_VERIFICATION)
                .orElseThrow(() -> new AppException(
                        "REGISTRATION_INCOMPLETE",
                        "Pending registration request not found",
                        HttpStatus.CONFLICT));

        School school = resolveSchool(command);

        account.setPhoneNumber(normalizedPhone);
        account.setFullName(command.fullName());
        account.setPasswordHash(passwordEncoder.encode(command.password()));
        accountRepository.save(account);

        String positionTitle = StringUtils.hasText(command.positionTitle())
                ? command.positionTitle().trim()
                : "Người đại diện";

        SchoolRepresentativeProfile profile = request.getProfile();
        profile.setSchool(school);
        profile.setFullName(command.fullName());
        profile.setPositionTitle(positionTitle);
        profile.setDepartment(blankToNull(command.department()));
        profile.setParticipationReason(blankToNull(command.reason()));
        profile.setContactEmail(normalizedEmail);
        profile.setContactPhone(normalizedPhone);
        profileRepository.save(profile);

        request.setSchool(school);
        requestRepository.save(request);

        sendRegistrationOtp(normalizedEmail);

        return new RegistrationRequestResponse(request.getId(), request.getStatus(), "OTP sent to email");
    }

    private void ensureRegistrationIdentifiersAvailable(String email, String phone, UUID exceptAccountId) {
        accountRepository.findByEmailIgnoreCase(email).ifPresent(account -> {
            if (exceptAccountId != null && exceptAccountId.equals(account.getId())) {
                return;
            }
            if (account.getStatus() != AccountStatus.PHONE_VERIFICATION_PENDING) {
                throw new AppException("AUTH_EMAIL_EXISTS", "Email already registered", HttpStatus.CONFLICT);
            }
        });

        accountRepository.findByPhoneNumber(phone).ifPresent(account -> {
            if (exceptAccountId != null && exceptAccountId.equals(account.getId())) {
                return;
            }
            if (account.getStatus() != AccountStatus.PHONE_VERIFICATION_PENDING) {
                throw new AppException("AUTH_PHONE_EXISTS", "Phone number already registered", HttpStatus.CONFLICT);
            }
            if (!account.getEmail().equalsIgnoreCase(email)) {
                throw new AppException("AUTH_PHONE_EXISTS", "Phone number already registered", HttpStatus.CONFLICT);
            }
        });
    }

    private SchoolRepresentativeRegistrationRequest loadPendingRequestForEmail(UUID requestId, String normalizedEmail) {
        SchoolRepresentativeRegistrationRequest request = requestRepository.findById(requestId)
                .orElseThrow(() -> new AppException("REQUEST_NOT_FOUND", "Registration request not found",
                        HttpStatus.NOT_FOUND));

        if (request.getStatus() != RegistrationRequestStatus.PENDING_PHONE_VERIFICATION) {
            throw new AppException("INVALID_STATE", "Request is not pending phone verification",
                    HttpStatus.BAD_REQUEST);
        }

        if (!request.getAccount().getEmail().equalsIgnoreCase(normalizedEmail)) {
            throw new AppException("EMAIL_MISMATCH", "Email does not match request", HttpStatus.BAD_REQUEST);
        }

        if (request.getAccount().getStatus() != AccountStatus.PHONE_VERIFICATION_PENDING) {
            throw new AppException("INVALID_STATE", "Account is not pending verification", HttpStatus.BAD_REQUEST);
        }

        return request;
    }

    private void sendRegistrationOtp(String normalizedEmail) {
        String otp = otpService.createRegisterOtp(normalizedEmail);
        try {
            emailClient.sendOtp(normalizedEmail, otp);
        } catch (RuntimeException e) {
            otpService.clearPendingAfterDeliveryFailure(normalizedEmail);
            throw e;
        }
    }

    private static String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    private static String blankToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
