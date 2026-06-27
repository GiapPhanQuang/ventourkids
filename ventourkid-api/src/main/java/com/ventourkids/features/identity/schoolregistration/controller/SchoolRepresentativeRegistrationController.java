package com.ventourkids.features.identity.schoolregistration.controller;

import com.ventourkids.features.identity.schoolregistration.dto.*;
import org.springframework.http.HttpStatus;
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
@RequestMapping("/api/v1/auth/school-representative-requests")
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

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Submit a new school representative registration request")
    public ResponseEntity<RegistrationRequestResponse> submitRegistration(
            @RequestPart("payload") SubmitSchoolRepresentativeRegistrationRequest payload,
            @RequestPart("proofDocument") org.springframework.web.multipart.MultipartFile proofDocument,
            HttpServletRequest request) {
        
        String clientIp = getClientIp(request);
        RegistrationRequestResponse response = registrationService.submitRequest(payload, proofDocument, clientIp);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/phone-verification")
    @Operation(summary = "Verify phone OTP to confirm registration request")
    public ResponseEntity<RegistrationRequestResponse> verifyPhoneOtp(@RequestBody VerifySchoolRepresentativePhoneRequest payload) {
        RegistrationRequestResponse response = registrationService.verifyPhoneOtp(payload.requestId(), payload.phone(), payload.otpCode());
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{requestId}/status")
    @Operation(summary = "Get registration request status")
    public ResponseEntity<RegistrationStatusResponse> getStatus(@PathVariable UUID requestId) {
        return ResponseEntity.ok(registrationService.getStatusByRequestId(requestId));
    }

    @PostMapping("/revision/otp/request")
    @Operation(summary = "Request a new OTP to access a revision session")
    public ResponseEntity<Void> requestRevisionOtp(@RequestBody RequestRegistrationRevisionOtpRequest request) {
        revisionService.requestRevisionOtp(request.phone());
        return ResponseEntity.accepted().build();
    }

    @PostMapping("/revision/otp/verify")
    @Operation(summary = "Verify OTP to obtain a revision token")
    public ResponseEntity<RevisionAccessResponse> verifyRevisionOtp(
            @RequestBody VerifyRegistrationRevisionOtpRequest request) {
        RevisionAccessResponse response = revisionService.verifyRevisionOtp(request.phone(), request.otpCode());
        return ResponseEntity.ok(response);
    }

    @PatchMapping(value = "/{id}/revision", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Resubmit a registration request with updated details")
    public ResponseEntity<RegistrationRequestResponse> resubmitRevision(
            @PathVariable UUID id,
            @RequestHeader("Authorization") String authorization,
            @RequestPart("payload") ResubmitSchoolRepresentativeRegistrationRequest payload,
            @RequestPart(value = "proofDocument", required = false) org.springframework.web.multipart.MultipartFile proofDocument) {
        
        String token = authorization != null && authorization.startsWith("Bearer ") ? authorization.substring(7) : authorization;
        revisionService.resubmitRevision(id, token, payload, proofDocument);
        return ResponseEntity.ok(new RegistrationRequestResponse(id, com.ventourkids.features.identity.entity.RegistrationRequestStatus.PENDING_ADMIN_APPROVAL, "Resubmitted"));
    }

    private String getClientIp(HttpServletRequest request) {
        String xForwardedFor = request.getHeader("X-Forwarded-For");
        if (xForwardedFor != null && !xForwardedFor.isEmpty()) {
            return xForwardedFor.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
