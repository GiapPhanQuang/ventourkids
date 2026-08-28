package com.ventourkids.features.schoolregistration.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.identity.service.RateLimitService;
import com.ventourkids.features.schoolregistration.dto.RegistrationRequestResponse;
import com.ventourkids.features.schoolregistration.dto.RegistrationStatusResponse;
import com.ventourkids.features.schoolregistration.dto.ResendSchoolRepresentativeOtpRequest;
import com.ventourkids.features.schoolregistration.dto.SubmitSchoolRepresentativeRegistrationRequest;
import com.ventourkids.features.schoolregistration.dto.VerifySchoolRepresentativePhoneRequest;
import com.ventourkids.features.schoolregistration.service.SchoolRepresentativeRegistrationService;
import com.ventourkids.integration.map4d.Map4dClient;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;

@Validated
@RestController
@RequestMapping("/api/v1/auth/school-representative-requests")
@Tag(name = "School Registration", description = "Soft-onboard school representative self-registration (OTP only)")
public class SchoolRepresentativeRegistrationController {

    private final SchoolRepresentativeRegistrationService registrationService;
    private final Map4dClient map4dClient;
    private final RateLimitService rateLimitService;

    public SchoolRepresentativeRegistrationController(
            SchoolRepresentativeRegistrationService registrationService,
            Map4dClient map4dClient,
            RateLimitService rateLimitService) {
        this.registrationService = registrationService;
        this.map4dClient = map4dClient;
        this.rateLimitService = rateLimitService;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Submit school representative registration (no proof document)")
    public ResponseEntity<RegistrationRequestResponse> submitRegistration(
            @Valid @RequestBody SubmitSchoolRepresentativeRegistrationRequest payload,
            HttpServletRequest request) {
        RegistrationRequestResponse response = registrationService.submitRequest(payload, clientIp(request));
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/email-verification")
    @Operation(summary = "Verify phone OTP — activates account immediately")
    public ResponseEntity<RegistrationRequestResponse> verifyPhoneOtp(
            @Valid @RequestBody VerifySchoolRepresentativePhoneRequest payload) {
        return ResponseEntity.ok(registrationService.verifyPhoneOtp(
                payload.requestId(), payload.email(), payload.otpCode()));
    }

    @PostMapping("/email-verification/resend")
    @Operation(summary = "Resend registration OTP email for a pending request")
    public ResponseEntity<RegistrationRequestResponse> resendEmailOtp(
            @Valid @RequestBody ResendSchoolRepresentativeOtpRequest payload,
            HttpServletRequest request) {
        rateLimitService.check("resend_reg_otp_ip:" + clientIp(request), 10, 3600);
        return ResponseEntity.ok(registrationService.resendEmailOtp(payload.requestId(), payload.email()));
    }

    @GetMapping("/{requestId}/status")
    @Operation(summary = "Get registration request status")
    public ResponseEntity<RegistrationStatusResponse> getStatus(@PathVariable UUID requestId) {
        return ResponseEntity.ok(registrationService.getStatusByRequestId(requestId));
    }

    /** Public Map4D autocomplete for creating a new school during registration (rate-limited). */
    @GetMapping("/place/autocomplete")
    @Operation(summary = "Map4D place autocomplete for school registration")
    public ResponseEntity<ApiResponse<Map<String, Object>>> autocompletePlace(
            @RequestParam @NotBlank @Size(max = 200) String input,
            @RequestParam(required = false) Integer size,
            HttpServletRequest request) {
        rateLimitService.check("reg_map4d_autocomplete:" + clientIp(request), 30, 3600);
        return ResponseEntity.ok(ApiResponse.success(
                "Map4D autocomplete retrieved successfully",
                map4dClient.autocomplete(input, size)));
    }

    @GetMapping("/place/details")
    @Operation(summary = "Map4D place details for school registration")
    public ResponseEntity<ApiResponse<Map<String, Object>>> placeDetails(
            @RequestParam("place_id") @NotBlank @Size(max = 200) String placeId,
            HttpServletRequest request) {
        rateLimitService.check("reg_map4d_details:" + clientIp(request), 30, 3600);
        return ResponseEntity.ok(ApiResponse.success(
                "Map4D place detail retrieved successfully",
                map4dClient.details(placeId)));
    }

    private static String clientIp(HttpServletRequest request) {
        String xForwardedFor = request.getHeader("X-Forwarded-For");
        if (xForwardedFor != null && !xForwardedFor.isEmpty()) {
            return xForwardedFor.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
