package com.ventourkids.features.schoolregistration.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.common.validation.PhoneNumberValidator;
import com.ventourkids.features.identity.entity.*;
import com.ventourkids.features.identity.repository.*;
import com.ventourkids.features.identity.service.OtpService;
import com.ventourkids.features.identity.service.RateLimitService;
import com.ventourkids.features.identity.service.SchoolDedupeService;
import com.ventourkids.features.schoolregistration.dto.RegistrationRequestResponse;
import com.ventourkids.features.schoolregistration.dto.SubmitSchoolRepresentativeRegistrationRequest;
import com.ventourkids.integration.email.EmailClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Collections;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SchoolRepresentativeRegistrationServiceTest {

    @Mock
    private SchoolRepresentativeRegistrationRequestRepository requestRepository;
    @Mock
    private SchoolRepository schoolRepository;
    @Mock
    private AccountRepository accountRepository;
    @Mock
    private SchoolRepresentativeProfileRepository profileRepository;
    @Mock
    private AccountRoleAssignmentRepository accountRoleAssignmentRepository;
    @Mock
    private RoleRepository roleRepository;
    @Mock
    private RateLimitService rateLimitService;
    @Mock
    private OtpService otpService;
    @Mock
    private EmailClient emailClient;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private SchoolDedupeService schoolDedupeService;
    @Spy
    private PhoneNumberValidator phoneNumberValidator = new PhoneNumberValidator();

    @InjectMocks
    private SchoolRepresentativeRegistrationService service;

    private UUID existingSchoolId;

    @BeforeEach
    void setUp() {
        existingSchoolId = UUID.randomUUID();
    }

    private SubmitSchoolRepresentativeRegistrationRequest newSchoolCommand() {
        return new SubmitSchoolRepresentativeRegistrationRequest(
                "Nguyễn Văn Minh",
                "minh.nguyen@dienthanh.example.edu.vn",
                "0987654321",
                "StrongPass@123",
                "StrongPass@123",
                null,
                "Trường Tiểu học Diễn Thành",
                "Xã Diễn Thành, Nghệ An",
                "0238388888",
                "vanphong@dienthanh.example.edu.vn",
                null,
                18.67,
                105.68,
                null,
                null,
                null,
                true);
    }

    private SubmitSchoolRepresentativeRegistrationRequest existingSchoolCommand() {
        return new SubmitSchoolRepresentativeRegistrationRequest(
                "Nguyễn Văn Minh",
                "minh.nguyen@dienthanh.example.edu.vn",
                "0987654321",
                "StrongPass@123",
                "StrongPass@123",
                existingSchoolId,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                "Phó Hiệu trưởng",
                null,
                null,
                true);
    }

    private void stubNoIdentifiersTaken() {
        when(accountRepository.findByEmailIgnoreCase(anyString())).thenReturn(Optional.empty());
        when(accountRepository.findByPhoneNumber(anyString())).thenReturn(Optional.empty());
    }

    private void stubSuccessfulSubmitPersistence() {
        when(passwordEncoder.encode(anyString())).thenReturn("encoded-password");
        when(accountRepository.save(any(Account.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(profileRepository.save(any(SchoolRepresentativeProfile.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(requestRepository.save(any(SchoolRepresentativeRegistrationRequest.class))).thenAnswer(invocation -> {
            SchoolRepresentativeRegistrationRequest request = invocation.getArgument(0);
            if (request.getId() == null) {
                request.setId(UUID.randomUUID());
            }
            return request;
        });
        when(otpService.createRegisterOtp(anyString())).thenReturn("123456");
        doNothing().when(emailClient).sendOtp(anyString(), anyString());
    }

    private void stubNoDuplicates() {
        when(schoolDedupeService.findMatches(any())).thenReturn(Collections.emptyList());
    }

    @Test
    void submitRequest_withNewSchool_createsPendingPhoneVerificationRequest() {
        stubNoDuplicates();
        stubNoIdentifiersTaken();
        stubSuccessfulSubmitPersistence();
        when(schoolRepository.save(any(School.class))).thenAnswer(invocation -> {
            School school = invocation.getArgument(0);
            school.setId(UUID.randomUUID());
            return school;
        });

        RegistrationRequestResponse response = service.submitRequest(newSchoolCommand(), "127.0.0.1");

        assertThat(response.status()).isEqualTo(RegistrationRequestStatus.PENDING_PHONE_VERIFICATION);

        ArgumentCaptor<Account> accountCaptor = ArgumentCaptor.forClass(Account.class);
        verify(accountRepository).save(accountCaptor.capture());
        assertThat(accountCaptor.getValue().getStatus()).isEqualTo(AccountStatus.PHONE_VERIFICATION_PENDING);

        ArgumentCaptor<School> schoolCaptor = ArgumentCaptor.forClass(School.class);
        verify(schoolRepository).save(schoolCaptor.capture());
        assertThat(schoolCaptor.getValue().getStatus()).isEqualTo(SchoolStatus.ACTIVE);
        assertThat(schoolCaptor.getValue().getPhone()).isEqualTo("+84238388888");
        assertThat(schoolCaptor.getValue().getEmail()).isEqualTo("vanphong@dienthanh.example.edu.vn");
        assertThat(schoolCaptor.getValue().getLatitude()).isEqualTo(18.67);
        assertThat(schoolCaptor.getValue().getLongitude()).isEqualTo(105.68);

        ArgumentCaptor<SchoolRepresentativeProfile> profileCaptor =
                ArgumentCaptor.forClass(SchoolRepresentativeProfile.class);
        verify(profileRepository).save(profileCaptor.capture());
        assertThat(profileCaptor.getValue().getPositionTitle()).isEqualTo("Người đại diện");
    }

    @Test
    void submitRequest_withExistingSchool_linksWithoutCreating() {
        School existing = new School();
        existing.setId(existingSchoolId);
        existing.setStatus(SchoolStatus.ACTIVE);
        when(schoolRepository.findById(existingSchoolId)).thenReturn(Optional.of(existing));
        stubNoIdentifiersTaken();
        stubSuccessfulSubmitPersistence();

        RegistrationRequestResponse response = service.submitRequest(existingSchoolCommand(), "127.0.0.1");

        assertThat(response.status()).isEqualTo(RegistrationRequestStatus.PENDING_PHONE_VERIFICATION);
        verify(schoolRepository, never()).save(any());
    }

    @Test
    void submitRequest_failsWhenPasswordConfirmationDoesNotMatch() {
        SubmitSchoolRepresentativeRegistrationRequest command =
                new SubmitSchoolRepresentativeRegistrationRequest(
                        "School Rep",
                        "rep@example.edu.vn",
                        "0987654321",
                        "StrongPass@123",
                        "Different@123",
                        existingSchoolId,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        true);

        assertThatThrownBy(() -> service.submitRequest(command, "127.0.0.1"))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> assertThat(((AppException) ex).getCode())
                        .isEqualTo("AUTH_PASSWORD_CONFIRM_MISMATCH"));
        verifyNoInteractions(accountRepository, requestRepository, schoolRepository);
    }

    @Test
    void submitRequest_failsWhenPhoneAlreadyRegistered() {
        Account active = new Account();
        active.setStatus(AccountStatus.ACTIVE);
        when(accountRepository.findByEmailIgnoreCase(anyString())).thenReturn(Optional.empty());
        when(accountRepository.findByPhoneNumber(anyString())).thenReturn(Optional.of(active));

        assertThatThrownBy(() -> service.submitRequest(newSchoolCommand(), "127.0.0.1"))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> assertThat(((AppException) ex).getCode()).isEqualTo("AUTH_PHONE_EXISTS"));
    }

    @Test
    void submitRequest_failsWhenEmailAlreadyRegistered() {
        Account active = new Account();
        active.setStatus(AccountStatus.ACTIVE);
        when(accountRepository.findByEmailIgnoreCase(anyString())).thenReturn(Optional.of(active));

        assertThatThrownBy(() -> service.submitRequest(newSchoolCommand(), "127.0.0.1"))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> assertThat(((AppException) ex).getCode()).isEqualTo("AUTH_EMAIL_EXISTS"));
    }

    @Test
    void submitRequest_failsWhenExistingSchoolNotFound() {
        when(schoolRepository.findById(existingSchoolId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.submitRequest(existingSchoolCommand(), "127.0.0.1"))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> assertThat(((AppException) ex).getCode()).isEqualTo("SCHOOL_NOT_FOUND"));
    }

    @Test
    void submitRequest_failsWhenNewSchoolPhoneMissing() {
        SubmitSchoolRepresentativeRegistrationRequest command =
                new SubmitSchoolRepresentativeRegistrationRequest(
                        "A", "a@b.com", "0987654321", "StrongPass@123", "StrongPass@123",
                        null, "Trường A", "Địa chỉ A", null, null, null, 1.0, 2.0, null, null, null, true);

        assertThatThrownBy(() -> service.submitRequest(command, "127.0.0.1"))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> assertThat(((AppException) ex).getCode()).isEqualTo("SCHOOL_PHONE_REQUIRED"));
    }

    @Test
    void submitRequest_failsWhenNewSchoolRequiredFieldsMissing() {
        SubmitSchoolRepresentativeRegistrationRequest command =
                new SubmitSchoolRepresentativeRegistrationRequest(
                        "A", "a@b.com", "0987654321", "StrongPass@123", "StrongPass@123",
                        null, null, null, null, null, null, null, null, null, null, null, true);

        assertThatThrownBy(() -> service.submitRequest(command, "127.0.0.1"))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> assertThat(((AppException) ex).getCode()).isEqualTo("SCHOOL_REQUIRED"));
    }

    @Test
    void submitRequest_clearsOtpWhenSmsDeliveryFails() {
        stubNoDuplicates();
        stubNoIdentifiersTaken();
        when(passwordEncoder.encode(anyString())).thenReturn("encoded-password");
        when(accountRepository.save(any(Account.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(profileRepository.save(any(SchoolRepresentativeProfile.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(requestRepository.save(any(SchoolRepresentativeRegistrationRequest.class))).thenAnswer(invocation -> {
            SchoolRepresentativeRegistrationRequest request = invocation.getArgument(0);
            if (request.getId() == null) {
                request.setId(UUID.randomUUID());
            }
            return request;
        });
        when(otpService.createRegisterOtp(anyString())).thenReturn("123456");
        when(schoolRepository.save(any(School.class))).thenAnswer(i -> {
            School s = i.getArgument(0);
            s.setId(UUID.randomUUID());
            return s;
        });
        doThrow(new RuntimeException("Email down")).when(emailClient).sendOtp(anyString(), anyString());

        assertThatThrownBy(() -> service.submitRequest(newSchoolCommand(), "127.0.0.1"))
                .isInstanceOf(RuntimeException.class);
        verify(otpService).clearPendingAfterDeliveryFailure(anyString());
    }

    @Test
    void submitRequest_resumesPendingRegistrationInsteadOfConflict() {
        UUID accountId = UUID.randomUUID();
        UUID requestId = UUID.randomUUID();

        Account pending = new Account();
        pending.setId(accountId);
        pending.setEmail("minh.nguyen@dienthanh.example.edu.vn");
        pending.setPhoneNumber("+84987654321");
        pending.setStatus(AccountStatus.PHONE_VERIFICATION_PENDING);

        School school = new School();
        school.setId(existingSchoolId);
        school.setStatus(SchoolStatus.ACTIVE);

        SchoolRepresentativeProfile profile = new SchoolRepresentativeProfile();
        profile.setAccount(pending);
        profile.setSchool(school);

        SchoolRepresentativeRegistrationRequest request = new SchoolRepresentativeRegistrationRequest();
        request.setId(requestId);
        request.setAccount(pending);
        request.setProfile(profile);
        request.setSchool(school);
        request.setStatus(RegistrationRequestStatus.PENDING_PHONE_VERIFICATION);

        when(accountRepository.findByEmailIgnoreCase(anyString())).thenReturn(Optional.of(pending));
        when(accountRepository.findByPhoneNumber(anyString())).thenReturn(Optional.of(pending));
        when(requestRepository.findFirstByAccount_IdAndStatus(accountId, RegistrationRequestStatus.PENDING_PHONE_VERIFICATION))
                .thenReturn(Optional.of(request));
        when(schoolRepository.findById(existingSchoolId)).thenReturn(Optional.of(school));
        when(passwordEncoder.encode(anyString())).thenReturn("encoded-password");
        when(accountRepository.save(any(Account.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(profileRepository.save(any(SchoolRepresentativeProfile.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(requestRepository.save(any(SchoolRepresentativeRegistrationRequest.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(otpService.createRegisterOtp(anyString())).thenReturn("123456");
        doNothing().when(emailClient).sendOtp(anyString(), anyString());

        RegistrationRequestResponse response = service.submitRequest(existingSchoolCommand(), "127.0.0.1");

        assertThat(response.requestId()).isEqualTo(requestId);
        assertThat(response.status()).isEqualTo(RegistrationRequestStatus.PENDING_PHONE_VERIFICATION);
        verify(accountRepository, never()).save(argThat(a -> a.getId() == null));
        verify(otpService).createRegisterOtp("minh.nguyen@dienthanh.example.edu.vn");
    }

    @Test
    void resendEmailOtp_sendsNewOtpForPendingRequest() {
        UUID requestId = UUID.randomUUID();
        Account account = new Account();
        account.setEmail("representative@example.com");
        account.setStatus(AccountStatus.PHONE_VERIFICATION_PENDING);

        SchoolRepresentativeRegistrationRequest request = new SchoolRepresentativeRegistrationRequest();
        request.setId(requestId);
        request.setAccount(account);
        request.setStatus(RegistrationRequestStatus.PENDING_PHONE_VERIFICATION);

        when(requestRepository.findById(requestId)).thenReturn(Optional.of(request));
        when(otpService.createRegisterOtp("representative@example.com")).thenReturn("654321");
        doNothing().when(emailClient).sendOtp("representative@example.com", "654321");

        RegistrationRequestResponse response = service.resendEmailOtp(requestId, "representative@example.com");

        assertThat(response.requestId()).isEqualTo(requestId);
        assertThat(response.message()).contains("resent");
        verify(emailClient).sendOtp("representative@example.com", "654321");
    }

    @Test
    void verifyEmailOtp_activatesAccountAndAssignsRole() {
        UUID requestId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        Account account = new Account();
        account.setId(accountId);
        account.setEmail("representative@example.com");
        account.setStatus(AccountStatus.PHONE_VERIFICATION_PENDING);

        SchoolRepresentativeRegistrationRequest request = new SchoolRepresentativeRegistrationRequest();
        request.setId(requestId);
        request.setAccount(account);
        request.setStatus(RegistrationRequestStatus.PENDING_PHONE_VERIFICATION);

        Role role = new Role();
        role.setId(UUID.randomUUID());
        role.setCode(AccountRole.SCHOOL_REPRESENTATIVE.name());

        when(requestRepository.findById(requestId)).thenReturn(Optional.of(request));
        when(accountRoleAssignmentRepository.existsByAccount_IdAndRole_Code(accountId, AccountRole.SCHOOL_REPRESENTATIVE.name()))
                .thenReturn(false);
        when(roleRepository.findByCode(AccountRole.SCHOOL_REPRESENTATIVE.name())).thenReturn(Optional.of(role));
        when(accountRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        when(requestRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        when(accountRoleAssignmentRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        RegistrationRequestResponse response = service.verifyPhoneOtp(requestId, "representative@example.com", "123456");

        assertThat(response.status()).isEqualTo(RegistrationRequestStatus.APPROVED);
        assertThat(account.getStatus()).isEqualTo(AccountStatus.ACTIVE);
        verify(accountRoleAssignmentRepository).save(any(AccountRoleAssignment.class));
        verify(otpService).verifyRegisterOtp("representative@example.com", "123456");
        verify(otpService).clearRegisterOtp("representative@example.com");
    }

    @Test
    void verifyPhoneOtp_failsWhenRequestNotFound() {
        UUID requestId = UUID.randomUUID();
        when(requestRepository.findById(requestId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.verifyPhoneOtp(requestId, "0987654321", "123456"))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> {
                    assertThat(((AppException) ex).getCode()).isEqualTo("REQUEST_NOT_FOUND");
                    assertThat(((AppException) ex).getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                });
    }

    @Test
    void verifyPhoneOtp_failsWhenWrongState() {
        UUID requestId = UUID.randomUUID();
        Account account = new Account();
        account.setPhoneNumber("+84987654321");
        SchoolRepresentativeRegistrationRequest request = new SchoolRepresentativeRegistrationRequest();
        request.setId(requestId);
        request.setAccount(account);
        request.setStatus(RegistrationRequestStatus.APPROVED);
        when(requestRepository.findById(requestId)).thenReturn(Optional.of(request));

        assertThatThrownBy(() -> service.verifyPhoneOtp(requestId, "0987654321", "123456"))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> assertThat(((AppException) ex).getCode()).isEqualTo("INVALID_STATE"));
    }
}
