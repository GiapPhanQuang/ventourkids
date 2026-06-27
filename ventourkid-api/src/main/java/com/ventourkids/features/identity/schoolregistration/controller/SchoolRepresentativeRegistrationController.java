package com.ventourkids.features.identity.schoolregistration.controller;

import com.ventourkids.features.identity.schoolregistration.dto.RegistrationRequestResponse;
import com.ventourkids.features.identity.schoolregistration.dto.RevisionAccessResponse;
import com.ventourkids.features.identity.schoolregistration.dto.SubmitRegistrationCommand;
import com.ventourkids.features.identity.schoolregistration.dto.VerifyPhoneOtpCommand;
import com.ventourkids.features.identity.schoolregistration.service.RegistrationRevisionService;
import com.ventourkids.features.identity.schoolregistration.service.SchoolRepresentativeRegistrationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/auth/school-registration")
@Tag(name = "School Registration", description = "Endpoints for school representative self-registration")
public class SchoolRepresentativeRegistrationController {

    private final SchoolRepresentativeRegistrationService registrationService;
    private final RegistrationRevisionService revisionService;

    public SchoolRepresentativeRegistrationController(
            SchoolRepresentativeRegistrationService registrationService,
            RegistrationRevisionService revisionService) {
        this.registrationService = registrationService;
        this.revisionService = revisionService;
    }

    @PostMapping(value = "/submit", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Submit a new school representative registration request")
    public ResponseEntity<RegistrationRequestResponse> submitRegistration(
            @ModelAttribute SubmitRegistrationCommand command,
            HttpServletRequest request) {
        
        String clientIp = getClientIp(request);
        RegistrationRequestResponse response = registrationService.submitRequest(command, clientIp);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/verify-otp")
    @Operation(summary = "Verify phone OTP to confirm registration request")
    public ResponseEntity<RegistrationRequestResponse> verifyPhoneOtp(@RequestBody VerifyPhoneOtpCommand command) {
        RegistrationRequestResponse response = registrationService.verifyPhoneOtp(command.requestId(), command.phone(), command.otpCode());
        return ResponseEntity.ok(response);
    }

    @PostMapping("/revision/otp")
    @Operation(summary = "Request a new OTP to access a revision session")
    public ResponseEntity<Void> requestRevisionOtp(@RequestParam String phone) {
        revisionService.requestRevisionOtp(phone);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/revision/verify-otp")
    @Operation(summary = "Verify OTP to obtain a revision token")
    public ResponseEntity<RevisionAccessResponse> verifyRevisionOtp(
            @RequestParam String phone,
            @RequestParam String otpCode) {
        RevisionAccessResponse response = revisionService.verifyRevisionOtp(phone, otpCode);
        return ResponseEntity.ok(response);
    }

    @PutMapping(value = "/revision/{sessionId}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Resubmit a registration request with updated details")
    public ResponseEntity<Void> resubmitRevision(
            @PathVariable UUID sessionId,
            @RequestHeader("X-Revision-Token") String token,
            @ModelAttribute SubmitRegistrationCommand command) {
        
        revisionService.resubmitRevision(sessionId, token, command);
        return ResponseEntity.ok().build();
    }

    private String getClientIp(HttpServletRequest request) {
        String xForwardedFor = request.getHeader("X-Forwarded-For");
        if (xForwardedFor != null && !xForwardedFor.isEmpty()) {
            return xForwardedFor.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
