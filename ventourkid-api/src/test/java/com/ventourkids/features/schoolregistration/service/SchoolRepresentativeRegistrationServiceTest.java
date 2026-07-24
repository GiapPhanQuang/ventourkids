package com.ventourkids.features.schoolregistration.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.common.validation.PhoneNumberValidator;
import com.ventourkids.features.identity.entity.*;
import com.ventourkids.features.identity.repository.*;
import com.ventourkids.features.identity.service.OtpService;
import com.ventourkids.features.identity.service.RateLimitService;
import com.ventourkids.features.schoolregistration.dto.RegistrationRequestResponse;
import com.ventourkids.features.schoolregistration.dto.RegistrationStatusResponse;
import com.ventourkids.features.schoolregistration.dto.SubmitSchoolRepresentativeRegistrationRequest;
import com.ventourkids.integration.sms.SmsClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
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
    private ProofDocumentStorageService storageService;
    @Mock
    private RateLimitService rateLimitService;
    @Mock
    private OtpService otpService;
    @Mock
    private SmsClient smsClient;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Spy
    private PhoneNumberValidator phoneNumberValidator = new PhoneNumberValidator();

    @InjectMocks
    private SchoolRepresentativeRegistrationService service;

    private MultipartFile proofDocument;
    private DocumentMetadata documentMetadata;
    private UUID existingSchoolId;

    @BeforeEach
    void setUp() {
        existingSchoolId = UUID.randomUUID();
        proofDocument = new MockMultipartFile(
                "proofDocument",
                "school_authorization.pdf",
                "application/pdf",
                "synthetic pdf content".getBytes(StandardCharsets.UTF_8));
        documentMetadata = new DocumentMetadata();
        documentMetadata.setId(UUID.randomUUID());
    }

    private SubmitSchoolRepresentativeRegistrationRequest newSchoolCommand() {
        return new SubmitSchoolRepresentativeRegistrationRequest(
                "Nguyễn Văn Minh",
                "minh.nguyen@dienthanh.example.edu.vn",
                "0987654321",
                "StrongPass@123",
                null,
                "Trường Tiểu học Diễn Thành",
                "Xã Diễn Thành, Nghệ An",
                "02383888888",
                "contact@dienthanh.example.edu.vn",
                "https://dienthanh.example.edu.vn",
                "Phó Hiệu trưởng",
                "Ban giám hiệu",
                "Đăng kí tài khoản để gửi yêu cầu tổ chức tour trải nghiệm.",
                true);
    }

    private SubmitSchoolRepresentativeRegistrationRequest existingSchoolCommand() {
        return new SubmitSchoolRepresentativeRegistrationRequest(
                "Nguyễn Văn Minh",
                "minh.nguyen@dienthanh.example.edu.vn",
                "0987654321",
                "StrongPass@123",
                existingSchoolId,
                null,
                null,
                null,
                null,
                null,
                "Phó Hiệu trưởng",
                "Ban giám hiệu",
                "Đăng kí tài khoản để gửi yêu cầu tổ chức tour trải nghiệm.",
                true);
    }

    private void stubSuccessfulSubmitPersistence() {
        when(storageService.uploadDocument(any())).thenReturn(documentMetadata);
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
        doNothing().when(smsClient).sendOtp(anyString(), anyString());
    }

    @Test
    void submitRequest_withNewSchool_createsPendingPhoneVerificationRequest() {
        SubmitSchoolRepresentativeRegistrationRequest command = newSchoolCommand();
        stubSuccessfulSubmitPersistence();
        when(schoolRepository.save(any(School.class))).thenAnswer(invocation -> {
            School school = invocation.getArgument(0);
            school.setId(UUID.randomUUID());
            return school;
        });

        RegistrationRequestResponse response = service.submitRequest(command, proofDocument, "127.0.0.1");

        assertThat(response.status()).isEqualTo(RegistrationRequestStatus.PENDING_PHONE_VERIFICATION);
        assertThat(response.message()).isEqualTo("OTP sent to phone");

        ArgumentCaptor<Account> accountCaptor = ArgumentCaptor.forClass(Account.class);
        verify(accountRepository).save(accountCaptor.capture());
        assertThat(accountCaptor.getValue().getStatus()).isEqualTo(AccountStatus.PHONE_VERIFICATION_PENDING);

        ArgumentCaptor<School> schoolCaptor = ArgumentCaptor.forClass(School.class);
        verify(schoolRepository).save(schoolCaptor.capture());
        assertThat(schoolCaptor.getValue().getStatus()).isEqualTo(SchoolStatus.PENDING_VERIFICATION);

        verify(rateLimitService).check("submit_registration_ip:127.0.0.1", 5, 3600);
        verify(rateLimitService).check(eq("submit_registration_phone:+84987654321"), eq(3), eq(3600L));
        verify(otpService).createRegisterOtp("+84987654321");
        verify(smsClient).sendOtp("+84987654321", "123456");
    }

    @Test
    void submitRequest_withExistingActiveSchool_linksSchoolWithoutCreatingNewOne() {
        SubmitSchoolRepresentativeRegistrationRequest command = existingSchoolCommand();
        School existingSchool = new School();
        existingSchool.setId(existingSchoolId);
        existingSchool.setStatus(SchoolStatus.ACTIVE);
        stubSuccessfulSubmitPersistence();
        when(schoolRepository.findById(existingSchoolId)).thenReturn(Optional.of(existingSchool));

        RegistrationRequestResponse response = service.submitRequest(command, proofDocument, "127.0.0.1");

        assertThat(response.status()).isEqualTo(RegistrationRequestStatus.PENDING_PHONE_VERIFICATION);
        verify(schoolRepository, never()).save(any(School.class));
    }

    @Test
    void submitRequest_withMinimumPasswordLength_succeeds() {
        SubmitSchoolRepresentativeRegistrationRequest command = new SubmitSchoolRepresentativeRegistrationRequest(
                "Nguyễn Văn Minh",
                "minh.nguyen@dienthanh.example.edu.vn",
                "0987654321",
                "12345678",
                null,
                "Trường Tiểu học Diễn Thành",
                "Xã Diễn Thành, Nghệ An",
                "02383888888",
                null,
                null,
                "Phó Hiệu trưởng",
                null,
                null,
                true);
        stubSuccessfulSubmitPersistence();
        when(schoolRepository.save(any(School.class))).thenAnswer(invocation -> {
            School school = invocation.getArgument(0);
            school.setId(UUID.randomUUID());
            return school;
        });

        RegistrationRequestResponse response = service.submitRequest(command, proofDocument, "127.0.0.1");

        assertThat(response.status()).isEqualTo(RegistrationRequestStatus.PENDING_PHONE_VERIFICATION);
    }

    @Test
    void submitRequest_failsWhenPhoneAlreadyRegistered() {
        when(accountRepository.existsByPhoneNumber("+84987654321")).thenReturn(true);

        assertThatThrownBy(() -> service.submitRequest(newSchoolCommand(), proofDocument, "127.0.0.1"))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> {
                    AppException appException = (AppException) ex;
                    assertThat(appException.getCode()).isEqualTo("AUTH_PHONE_EXISTS");
                    assertThat(appException.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                });

        verify(accountRepository, never()).save(any());
        verify(requestRepository, never()).save(any());
    }

    @Test
    void submitRequest_failsWhenEmailAlreadyRegistered() {
        when(accountRepository.existsByEmailIgnoreCase("minh.nguyen@dienthanh.example.edu.vn")).thenReturn(true);

        assertThatThrownBy(() -> service.submitRequest(newSchoolCommand(), proofDocument, "127.0.0.1"))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> {
                    AppException appException = (AppException) ex;
                    assertThat(appException.getCode()).isEqualTo("AUTH_EMAIL_EXISTS");
                    assertThat(appException.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                });
    }

    @Test
    void submitRequest_failsWhenExistingSchoolAndNewSchoolDataBothProvided() {
        SubmitSchoolRepresentativeRegistrationRequest command = new SubmitSchoolRepresentativeRegistrationRequest(
                "Nguyễn Văn Minh",
                "minh.nguyen@dienthanh.example.edu.vn",
                "0987654321",
                "StrongPass@123",
                existingSchoolId,
                "Trường Tiểu học Diễn Thành",
                "Xã Diễn Thành, Nghệ An",
                "02383888888",
                null,
                null,
                "Phó Hiệu trưởng",
                null,
                null,
                true);

        assertThatThrownBy(() -> service.submitRequest(command, proofDocument, "127.0.0.1"))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> {
                    AppException appException = (AppException) ex;
                    assertThat(appException.getCode()).isEqualTo("SCHOOL_SELECTION_CONFLICT");
                    assertThat(appException.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                });
    }

    @Test
    void submitRequest_failsWhenExistingSchoolNotFound() {
        when(schoolRepository.findById(existingSchoolId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.submitRequest(existingSchoolCommand(), proofDocument, "127.0.0.1"))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> {
                    AppException appException = (AppException) ex;
                    assertThat(appException.getCode()).isEqualTo("SCHOOL_NOT_FOUND");
                    assertThat(appException.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                });
    }

    @Test
    void submitRequest_failsWhenExistingSchoolNotActive() {
        School inactiveSchool = new School();
        inactiveSchool.setId(existingSchoolId);
        inactiveSchool.setStatus(SchoolStatus.SUSPENDED);
        when(schoolRepository.findById(existingSchoolId)).thenReturn(Optional.of(inactiveSchool));

        assertThatThrownBy(() -> service.submitRequest(existingSchoolCommand(), proofDocument, "127.0.0.1"))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> {
                    AppException appException = (AppException) ex;
                    assertThat(appException.getCode()).isEqualTo("SCHOOL_NOT_ACTIVE");
                    assertThat(appException.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                });
    }

    @Test
    void submitRequest_failsWhenNewSchoolRequiredFieldsMissing() {
        SubmitSchoolRepresentativeRegistrationRequest command = new SubmitSchoolRepresentativeRegistrationRequest(
                "Nguyễn Văn Minh",
                "minh.nguyen@dienthanh.example.edu.vn",
                "0987654321",
                "StrongPass@123",
                null,
                "Trường Tiểu học Diễn Thành",
                null,
                null,
                null,
                null,
                "Phó Hiệu trưởng",
                null,
                null,
                true);

        assertThatThrownBy(() -> service.submitRequest(command, proofDocument, "127.0.0.1"))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> {
                    AppException appException = (AppException) ex;
                    assertThat(appException.getCode()).isEqualTo("SCHOOL_REQUIRED");
                    assertThat(appException.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                });
    }

    @Test
    void submitRequest_clearsOtpWhenSmsDeliveryFails() {
        when(storageService.uploadDocument(any())).thenReturn(documentMetadata);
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
        when(schoolRepository.save(any(School.class))).thenAnswer(invocation -> {
            School school = invocation.getArgument(0);
            school.setId(UUID.randomUUID());
            return school;
        });
        when(otpService.createRegisterOtp(anyString())).thenReturn("123456");
        doThrow(new RuntimeException("SMS unavailable")).when(smsClient).sendOtp(anyString(), anyString());

        assertThatThrownBy(() -> service.submitRequest(newSchoolCommand(), proofDocument, "127.0.0.1"))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("SMS unavailable");

        verify(otpService).clearPendingAfterDeliveryFailure("+84987654321");
    }

    @Test
    void submitRequest_failsWhenRateLimitExceeded() {
        doThrow(new AppException("AUTH_RATE_LIMITED", "Too many requests", HttpStatus.TOO_MANY_REQUESTS))
                .when(rateLimitService).check(eq("submit_registration_ip:127.0.0.1"), eq(5), eq(3600L));

        assertThatThrownBy(() -> service.submitRequest(newSchoolCommand(), proofDocument, "127.0.0.1"))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> {
                    AppException appException = (AppException) ex;
                    assertThat(appException.getCode()).isEqualTo("AUTH_RATE_LIMITED");
                });
    }

    @Test
    void submitRequest_failsWhenPhoneInvalid() {
        SubmitSchoolRepresentativeRegistrationRequest command = new SubmitSchoolRepresentativeRegistrationRequest(
                "Nguyễn Văn Minh",
                "minh.nguyen@dienthanh.example.edu.vn",
                "abc",
                "StrongPass@123",
                null,
                "Trường Tiểu học Diễn Thành",
                "Xã Diễn Thành, Nghệ An",
                "02383888888",
                null,
                null,
                "Phó Hiệu trưởng",
                null,
                null,
                true);

        assertThatThrownBy(() -> service.submitRequest(command, proofDocument, "127.0.0.1"))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> {
                    AppException appException = (AppException) ex;
                    assertThat(appException.getCode()).isEqualTo("AUTH_PHONE_INVALID");
                });
    }

    @Test
    void verifyPhoneOtp_withValidOtp_updatesStatuses() {
        UUID requestId = UUID.randomUUID();
        Account account = new Account();
        account.setPhoneNumber("+84987654321");
        account.setStatus(AccountStatus.PHONE_VERIFICATION_PENDING);

        SchoolRepresentativeRegistrationRequest request = new SchoolRepresentativeRegistrationRequest();
        request.setId(requestId);
        request.setAccount(account);
        request.setStatus(RegistrationRequestStatus.PENDING_PHONE_VERIFICATION);

        when(requestRepository.findById(requestId)).thenReturn(Optional.of(request));
        doNothing().when(otpService).verifyRegisterOtp("+84987654321", "123456");

        RegistrationRequestResponse response = service.verifyPhoneOtp(requestId, "0987654321", "123456");

        assertThat(response.status()).isEqualTo(RegistrationRequestStatus.PENDING_ADMIN_APPROVAL);
        assertThat(response.message()).isEqualTo("Phone verified, awaiting admin approval");
        assertThat(account.getStatus()).isEqualTo(AccountStatus.ADMIN_APPROVAL_PENDING);
        verify(otpService).clearRegisterOtp("+84987654321");
        verify(requestRepository).save(request);
        verify(accountRepository).save(account);
    }

    @Test
    void verifyPhoneOtp_failsWhenRequestNotFound() {
        UUID requestId = UUID.randomUUID();
        when(requestRepository.findById(requestId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.verifyPhoneOtp(requestId, "0987654321", "123456"))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> {
                    AppException appException = (AppException) ex;
                    assertThat(appException.getCode()).isEqualTo("REQUEST_NOT_FOUND");
                    assertThat(appException.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                });
    }

    @Test
    void verifyPhoneOtp_failsWhenRequestNotPendingPhoneVerification() {
        UUID requestId = UUID.randomUUID();
        Account account = new Account();
        account.setPhoneNumber("+84987654321");
        SchoolRepresentativeRegistrationRequest request = new SchoolRepresentativeRegistrationRequest();
        request.setId(requestId);
        request.setAccount(account);
        request.setStatus(RegistrationRequestStatus.PENDING_ADMIN_APPROVAL);
        when(requestRepository.findById(requestId)).thenReturn(Optional.of(request));

        assertThatThrownBy(() -> service.verifyPhoneOtp(requestId, "0987654321", "123456"))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> {
                    AppException appException = (AppException) ex;
                    assertThat(appException.getCode()).isEqualTo("INVALID_STATE");
                });
    }

    @Test
    void verifyPhoneOtp_failsWhenPhoneMismatch() {
        UUID requestId = UUID.randomUUID();
        Account account = new Account();
        account.setPhoneNumber("+84901111111");
        SchoolRepresentativeRegistrationRequest request = new SchoolRepresentativeRegistrationRequest();
        request.setId(requestId);
        request.setAccount(account);
        request.setStatus(RegistrationRequestStatus.PENDING_PHONE_VERIFICATION);
        when(requestRepository.findById(requestId)).thenReturn(Optional.of(request));

        assertThatThrownBy(() -> service.verifyPhoneOtp(requestId, "0987654321", "123456"))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> {
                    AppException appException = (AppException) ex;
                    assertThat(appException.getCode()).isEqualTo("PHONE_MISMATCH");
                });
    }

    @Test
    void verifyPhoneOtp_failsWhenOtpInvalid() {
        UUID requestId = UUID.randomUUID();
        Account account = new Account();
        account.setPhoneNumber("+84987654321");
        SchoolRepresentativeRegistrationRequest request = new SchoolRepresentativeRegistrationRequest();
        request.setId(requestId);
        request.setAccount(account);
        request.setStatus(RegistrationRequestStatus.PENDING_PHONE_VERIFICATION);
        when(requestRepository.findById(requestId)).thenReturn(Optional.of(request));
        doThrow(new AppException("AUTH_OTP_INVALID", "Invalid OTP", HttpStatus.BAD_REQUEST))
                .when(otpService).verifyRegisterOtp("+84987654321", "000000");

        assertThatThrownBy(() -> service.verifyPhoneOtp(requestId, "0987654321", "000000"))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> {
                    AppException appException = (AppException) ex;
                    assertThat(appException.getCode()).isEqualTo("AUTH_OTP_INVALID");
                });
    }

    @Test
    void getStatusByRequestId_returnsStatusForExistingRequest() {
        UUID requestId = UUID.randomUUID();
        SchoolRepresentativeRegistrationRequest request = new SchoolRepresentativeRegistrationRequest();
        request.setId(requestId);
        request.setStatus(RegistrationRequestStatus.PENDING_PHONE_VERIFICATION);
        when(requestRepository.findById(requestId)).thenReturn(Optional.of(request));

        RegistrationStatusResponse response = service.getStatusByRequestId(requestId);

        assertThat(response.requestId()).isEqualTo(requestId);
        assertThat(response.status()).isEqualTo(RegistrationRequestStatus.PENDING_PHONE_VERIFICATION);
    }

    @Test
    void getStatusByRequestId_failsWhenRequestNotFound() {
        UUID requestId = UUID.randomUUID();
        when(requestRepository.findById(requestId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getStatusByRequestId(requestId))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> {
                    AppException appException = (AppException) ex;
                    assertThat(appException.getCode()).isEqualTo("REQUEST_NOT_FOUND");
                    assertThat(appException.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                });
    }

    @Test
    void getStatusByRequestId_returnsPendingAdminApprovalStatus() {
        UUID requestId = UUID.randomUUID();
        SchoolRepresentativeRegistrationRequest request = new SchoolRepresentativeRegistrationRequest();
        request.setId(requestId);
        request.setStatus(RegistrationRequestStatus.PENDING_ADMIN_APPROVAL);
        when(requestRepository.findById(requestId)).thenReturn(Optional.of(request));

        RegistrationStatusResponse response = service.getStatusByRequestId(requestId);

        assertThat(response.status()).isEqualTo(RegistrationRequestStatus.PENDING_ADMIN_APPROVAL);
    }
}
