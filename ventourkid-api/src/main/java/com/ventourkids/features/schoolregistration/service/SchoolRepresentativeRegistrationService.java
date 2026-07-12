package com.ventourkids.features.schoolregistration.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.common.validation.PhoneNumberValidator;
import com.ventourkids.features.identity.entity.*;
import com.ventourkids.features.identity.repository.*;
import com.ventourkids.features.schoolregistration.dto.RegistrationRequestResponse;
import com.ventourkids.features.schoolregistration.dto.SubmitSchoolRepresentativeRegistrationRequest;
import com.ventourkids.features.schoolregistration.dto.RegistrationStatusResponse;
import com.ventourkids.features.identity.service.OtpService;
import com.ventourkids.features.identity.service.RateLimitService;
import com.ventourkids.integration.sms.SmsClient;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.UUID;

@Service
public class SchoolRepresentativeRegistrationService {

    private final SchoolRepresentativeRegistrationRequestRepository requestRepository;
    private final SchoolRepository schoolRepository;
    private final AccountRepository accountRepository;
    private final SchoolRepresentativeProfileRepository profileRepository;
    private final ProofDocumentStorageService storageService;
    private final RateLimitService rateLimitService;
    private final OtpService otpService;
    private final SmsClient smsClient;
    private final PasswordEncoder passwordEncoder;
    private final PhoneNumberValidator phoneNumberValidator;

    public SchoolRepresentativeRegistrationService(
            SchoolRepresentativeRegistrationRequestRepository requestRepository,
            SchoolRepository schoolRepository,
            AccountRepository accountRepository,
            SchoolRepresentativeProfileRepository profileRepository,
            ProofDocumentStorageService storageService,
            RateLimitService rateLimitService,
            OtpService otpService,
            SmsClient smsClient,
            PasswordEncoder passwordEncoder,
            PhoneNumberValidator phoneNumberValidator) {
        this.requestRepository = requestRepository;
        this.schoolRepository = schoolRepository;
        this.accountRepository = accountRepository;
        this.profileRepository = profileRepository;
        this.storageService = storageService;
        this.rateLimitService = rateLimitService;
        this.otpService = otpService;
        this.smsClient = smsClient;
        this.passwordEncoder = passwordEncoder;
        this.phoneNumberValidator = phoneNumberValidator;
    }

    @Transactional
    public RegistrationRequestResponse submitRequest(SubmitSchoolRepresentativeRegistrationRequest command, MultipartFile proofDocument, String clientIp) {
        String normalizedPhone = phoneNumberValidator.requireE164(command.phone());

        // 1. Rate Limit Checks
        rateLimitService.check("submit_registration_ip:" + clientIp, 5, 3600);
        rateLimitService.check("submit_registration_phone:" + normalizedPhone, 3, 3600);

        // Check if phone already registered in Accounts
        if (accountRepository.existsByPhoneNumber(normalizedPhone)) {
            throw new AppException("AUTH_PHONE_EXISTS", "Phone number already registered", HttpStatus.CONFLICT);
        }
        if (accountRepository.existsByEmailIgnoreCase(command.email())) {
            throw new AppException("AUTH_EMAIL_EXISTS", "Email already registered", HttpStatus.CONFLICT);
        }

        boolean existingSchoolSelected = command.existingSchoolId() != null;
        School school = resolveSchool(command);

        // 2. Upload Document
        DocumentMetadata document = storageService.uploadDocument(proofDocument);

        // 3. Save Account
        Account account = new Account();
        account.setEmail(command.email());
        account.setPhoneNumber(normalizedPhone);
        account.setFullName(command.fullName());
        account.setPasswordHash(passwordEncoder.encode(command.password()));
        account.setAuthProvider(AuthProvider.LOCAL);
        account.setStatus(AccountStatus.PHONE_VERIFICATION_PENDING);
        accountRepository.save(account);

        // 4. Save Profile
        SchoolRepresentativeProfile profile = new SchoolRepresentativeProfile();
        profile.setAccount(account);
        profile.setSchool(school);
        profile.setFullName(command.fullName());
        profile.setPositionTitle(command.positionTitle());
        profile.setDepartment(command.department());
        profile.setParticipationReason(command.reason());
        profile.setContactEmail(command.email());
        profile.setContactPhone(normalizedPhone);
        profileRepository.save(profile);

        // 5. Save Request
        SchoolRepresentativeRegistrationRequest request = new SchoolRepresentativeRegistrationRequest();
        request.setAccount(account);
        request.setProfile(profile);
        request.setSchool(school);
        request.setProofDocument(document);
        request.setStatus(RegistrationRequestStatus.PENDING_PHONE_VERIFICATION);
        request.setExistingSchoolSelected(existingSchoolSelected);
        
        request = requestRepository.save(request);

        // 6. Generate and Send OTP
        String otp = otpService.createRegisterOtp(normalizedPhone);
        try {
            smsClient.sendOtp(normalizedPhone, otp);
        } catch (RuntimeException e) {
            otpService.clearPendingAfterDeliveryFailure(normalizedPhone);
            throw e;
        }

        return new RegistrationRequestResponse(request.getId(), request.getStatus(), "OTP sent to phone");
    }

    private School resolveSchool(SubmitSchoolRepresentativeRegistrationRequest command) {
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

        School school = new School();
        school.setName(command.schoolName().trim());
        school.setAddressLine(command.schoolAddressLine().trim());
        school.setPhone(command.schoolPhone().trim());
        school.setEmail(command.schoolEmail());
        school.setWebsiteUrl(command.schoolWebsiteUrl());
        school.setStatus(SchoolStatus.PENDING_VERIFICATION);
        return schoolRepository.save(school);
    }

    @Transactional
    public RegistrationRequestResponse verifyPhoneOtp(UUID requestId, String phone, String otpCode) {
        String normalizedPhone = phoneNumberValidator.requireE164(phone);
        
        SchoolRepresentativeRegistrationRequest request = requestRepository.findById(requestId)
                .orElseThrow(() -> new AppException("REQUEST_NOT_FOUND", "Registration request not found", HttpStatus.NOT_FOUND));
                
        if (request.getStatus() != RegistrationRequestStatus.PENDING_PHONE_VERIFICATION) {
            throw new AppException("INVALID_STATE", "Request is not pending phone verification", HttpStatus.BAD_REQUEST);
        }
        
        if (!request.getAccount().getPhoneNumber().equals(normalizedPhone)) {
            throw new AppException("PHONE_MISMATCH", "Phone number does not match request", HttpStatus.BAD_REQUEST);
        }

        otpService.verifyRegisterOtp(normalizedPhone, otpCode);

        // Update Account Status
        Account account = request.getAccount();
        account.setStatus(AccountStatus.ADMIN_APPROVAL_PENDING);
        accountRepository.save(account);

        // Update Request Status
        request.setStatus(RegistrationRequestStatus.PENDING_ADMIN_APPROVAL);
        requestRepository.save(request);

        otpService.clearRegisterOtp(normalizedPhone);

        return new RegistrationRequestResponse(request.getId(), request.getStatus(), "Phone verified, awaiting admin approval");
    }

    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public RegistrationStatusResponse getStatusByRequestId(UUID requestId) {
        SchoolRepresentativeRegistrationRequest request = requestRepository.findById(requestId)
                .orElseThrow(() -> new AppException("REQUEST_NOT_FOUND", "Registration request not found", HttpStatus.NOT_FOUND));
        return new RegistrationStatusResponse(request.getId(), request.getStatus());
    }
}
