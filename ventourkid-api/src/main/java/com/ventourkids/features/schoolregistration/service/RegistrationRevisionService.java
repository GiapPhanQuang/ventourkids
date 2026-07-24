package com.ventourkids.features.schoolregistration.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.common.util.HashUtils;
import com.ventourkids.common.validation.PhoneNumberValidator;
import com.ventourkids.features.identity.entity.*;
import com.ventourkids.features.identity.repository.*;
import com.ventourkids.features.schoolregistration.dto.RevisionAccessResponse;
import com.ventourkids.features.schoolregistration.dto.ResubmitSchoolRepresentativeRegistrationRequest;
import org.springframework.web.multipart.MultipartFile;
import com.ventourkids.features.identity.service.OtpService;
import com.ventourkids.integration.sms.SmsClient;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@Service
public class RegistrationRevisionService {

    private final SchoolRepresentativeRegistrationRequestRepository requestRepository;
    private final RegistrationRevisionSessionRepository sessionRepository;
    private final SchoolRepository schoolRepository;
    private final SchoolRepresentativeProfileRepository profileRepository;
    private final AccountRepository accountRepository;
    private final ProofDocumentStorageService storageService;
    private final OtpService otpService;
    private final SmsClient smsClient;
    private final PhoneNumberValidator phoneNumberValidator;

    public RegistrationRevisionService(
            SchoolRepresentativeRegistrationRequestRepository requestRepository,
            RegistrationRevisionSessionRepository sessionRepository,
            SchoolRepository schoolRepository,
            SchoolRepresentativeProfileRepository profileRepository,
            AccountRepository accountRepository,
            ProofDocumentStorageService storageService,
            OtpService otpService,
            SmsClient smsClient,
            PhoneNumberValidator phoneNumberValidator) {
        this.requestRepository = requestRepository;
        this.sessionRepository = sessionRepository;
        this.schoolRepository = schoolRepository;
        this.profileRepository = profileRepository;
        this.accountRepository = accountRepository;
        this.storageService = storageService;
        this.otpService = otpService;
        this.smsClient = smsClient;
        this.phoneNumberValidator = phoneNumberValidator;
    }

    @Transactional
    public void requestRevisionOtp(String phone) {
        String normalizedPhone = phoneNumberValidator.requireE164(phone);

        // Find request by phone that is in REVISION_REQUIRED
        Account account = accountRepository.findByPhoneNumber(normalizedPhone)
                .orElseThrow(() -> new AppException("ACCOUNT_NOT_FOUND", "No account found for this phone", HttpStatus.NOT_FOUND));

        if (account.getStatus() != AccountStatus.REVISION_REQUIRED) {
            throw new AppException("INVALID_STATE", "Account is not in revision required state", HttpStatus.BAD_REQUEST);
        }

        // Generate OTP
        String otp = otpService.createRegisterOtp(normalizedPhone);
        
        try {
            smsClient.sendOtp(normalizedPhone, otp);
        } catch (RuntimeException e) {
            otpService.clearPendingAfterDeliveryFailure(normalizedPhone);
            throw e;
        }
    }

    @Transactional
    public RevisionAccessResponse verifyRevisionOtp(String phone, String otpCode) {
        String normalizedPhone = phoneNumberValidator.requireE164(phone);

        Account account = accountRepository.findByPhoneNumber(normalizedPhone)
                .orElseThrow(() -> new AppException("ACCOUNT_NOT_FOUND", "No account found", HttpStatus.NOT_FOUND));

        if (account.getStatus() != AccountStatus.REVISION_REQUIRED) {
            throw new AppException("INVALID_STATE", "Account is not in revision required state", HttpStatus.BAD_REQUEST);
        }

        otpService.verifyRegisterOtp(normalizedPhone, otpCode);
        otpService.clearRegisterOtp(normalizedPhone);

        // Find Request
        // Assuming one active request per account
        SchoolRepresentativeRegistrationRequest request = findRequestByAccountId(account.getId());

        // Create Session
        String rawToken = UUID.randomUUID().toString();
        String tokenHash = HashUtils.sha256(rawToken);

        RegistrationRevisionSession session = sessionRepository.findByRequestId(request.getId())
                .orElse(new RegistrationRevisionSession());
        
        session.setRequestId(request.getId());
        session.setPhone(normalizedPhone);
        session.setRevisionTokenHash(tokenHash);
        session.setTokenExpiresAt(Instant.now().plus(1, ChronoUnit.HOURS));
        session.setConsumedAt(null);
        
        sessionRepository.save(session);

        return new RevisionAccessResponse(session.getId(), rawToken, session.getTokenExpiresAt());
    }

    @Transactional
    public void resubmitRevision(UUID requestId, String token, ResubmitSchoolRepresentativeRegistrationRequest command, MultipartFile proofDocument) {
        RegistrationRevisionSession session = sessionRepository.findByRequestId(requestId)
                .orElseThrow(() -> new AppException("SESSION_NOT_FOUND", "Invalid session", HttpStatus.UNAUTHORIZED));

        if (session.getConsumedAt() != null || session.getTokenExpiresAt().isBefore(Instant.now())) {
            throw new AppException("SESSION_EXPIRED", "Session has expired or already consumed", HttpStatus.UNAUTHORIZED);
        }

        if (!HashUtils.sha256(token).equals(session.getRevisionTokenHash())) {
            throw new AppException("INVALID_TOKEN", "Invalid revision token", HttpStatus.UNAUTHORIZED);
        }

        SchoolRepresentativeRegistrationRequest request = requestRepository.findById(session.getRequestId())
                .orElseThrow(() -> new AppException("REQUEST_NOT_FOUND", "Registration request not found", HttpStatus.NOT_FOUND));
        if (request.getStatus() != RegistrationRequestStatus.REVISION_REQUIRED) {
            throw new AppException("INVALID_STATE", "Request is not in REVISION_REQUIRED state", HttpStatus.BAD_REQUEST);
        }

        // Consume token
        session.setConsumedAt(Instant.now());
        sessionRepository.save(session);

        School school = resolveSchoolForRevision(request, command);
        request.setSchool(school);
        request.setExistingSchoolSelected(command.existingSchoolId() != null);

        // Update Profile
        SchoolRepresentativeProfile profile = request.getProfile();
        profile.setSchool(school);
        profile.setFullName(command.fullName());
        profile.setPositionTitle(command.positionTitle());
        profile.setDepartment(command.department());
        // For contact email/phone, we use what was submitted if changed
        if (command.newPhone() != null && !command.newPhone().isBlank()) {
            profile.setContactPhone(command.newPhone());
        }
        profileRepository.save(profile);

        // Update Document if provided
        if (proofDocument != null && !proofDocument.isEmpty()) {
            DocumentMetadata newDoc = storageService.uploadDocument(proofDocument);
            request.setProofDocument(newDoc);
        }

        // Update Request status
        request.setStatus(RegistrationRequestStatus.PENDING_ADMIN_APPROVAL);
        request.setLastResubmittedAt(Instant.now());
        requestRepository.save(request);
        
        // Update Account Status
        Account account = request.getAccount();
        account.setStatus(AccountStatus.ADMIN_APPROVAL_PENDING);
        accountRepository.save(account);
    }

    private School resolveSchoolForRevision(SchoolRepresentativeRegistrationRequest request,
                                            ResubmitSchoolRepresentativeRegistrationRequest command) {
        if (command.existingSchoolId() != null) {
            if (StringUtils.hasText(command.schoolName())
                    || StringUtils.hasText(command.schoolAddressLine())
                    || StringUtils.hasText(command.schoolPhone())) {
                throw new AppException("SCHOOL_SELECTION_CONFLICT",
                        "Choose an existing school or create a new school, not both",
                        HttpStatus.BAD_REQUEST);
            }
            School school = schoolRepository.findById(command.existingSchoolId())
                    .orElseThrow(() -> new AppException("SCHOOL_NOT_FOUND", "School not found", HttpStatus.NOT_FOUND));
            if (school.getStatus() != SchoolStatus.ACTIVE) {
                throw new AppException("SCHOOL_NOT_ACTIVE", "Selected school is not active", HttpStatus.BAD_REQUEST);
            }
            return school;
        }

        if (!StringUtils.hasText(command.schoolName())
                || !StringUtils.hasText(command.schoolAddressLine())
                || !StringUtils.hasText(command.schoolPhone())) {
            throw new AppException("SCHOOL_REQUIRED",
                    "School name, address, and phone are required when creating a new school",
                    HttpStatus.BAD_REQUEST);
        }

        School school = request.isExistingSchoolSelected() ? new School() : request.getSchool();
        school.setName(command.schoolName().trim());
        school.setAddressLine(command.schoolAddressLine().trim());
        school.setPhone(command.schoolPhone().trim());
        school.setEmail(command.schoolEmail());
        school.setWebsiteUrl(command.schoolWebsiteUrl());
        school.setStatus(SchoolStatus.PENDING_VERIFICATION);
        return schoolRepository.save(school);
    }

    private SchoolRepresentativeRegistrationRequest findRequestByAccountId(UUID accountId) {
        // Find latest request for account that is in REVISION_REQUIRED
        return requestRepository.findAll().stream()
                .filter(req -> req.getAccount().getId().equals(accountId) && req.getStatus() == RegistrationRequestStatus.REVISION_REQUIRED)
                .findFirst()
                .orElseThrow(() -> new AppException("REQUEST_NOT_FOUND", "Request not found", HttpStatus.NOT_FOUND));
    }
}
