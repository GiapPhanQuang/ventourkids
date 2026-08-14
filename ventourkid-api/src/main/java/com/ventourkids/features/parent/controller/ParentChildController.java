package com.ventourkids.features.parent.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.authorization.dto.AuthorizationRecordResponse;
import com.ventourkids.features.parent.dto.ParentTripConsentRequest;
import com.ventourkids.features.parent.dto.ChildProfileResponse;
import com.ventourkids.features.parent.dto.CreateParentTripLinkRequest;
import com.ventourkids.features.parent.dto.LinkChildByFaceRequest;
import com.ventourkids.features.parent.dto.LinkChildByFaceResponse;
import com.ventourkids.features.parent.dto.LinkChildDetailsRequest;
import com.ventourkids.features.parent.dto.LinkChildRequest;
import com.ventourkids.features.parent.dto.LinkChildResponse;
import com.ventourkids.features.parent.dto.ParentFaceSampleRequest;
import com.ventourkids.features.parent.dto.ParentFaceSampleResponse;
import com.ventourkids.features.parent.dto.ParentFaceAuthorizationRequest;
import com.ventourkids.features.parent.dto.ParentLinkPrerequisiteResponse;
import com.ventourkids.features.parent.dto.ParentStudentSearchResponse;
import com.ventourkids.features.parent.dto.ParentTripLinkActivityResponse;
import com.ventourkids.features.parent.dto.ParentTripLinkOtpResponse;
import com.ventourkids.features.parent.dto.ParentTripLinkStudentRequest;
import com.ventourkids.features.parent.dto.ParentTripLinkVerifyResponse;
import com.ventourkids.features.parent.dto.ParentTourPackagePreviewResponse;
import com.ventourkids.features.parent.dto.UpsertParentMedicalNoteRequest;
import com.ventourkids.features.parent.dto.VerifyParentTripLinkOtpRequest;
import com.ventourkids.features.parent.service.ParentChildService;
import com.ventourkids.features.parent.service.ParentTripLinkService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Tag(name = "Parent Children", description = "Parent-child linking, consent, media, and tour history")
@RestController
@RequestMapping("/api/v1/parents")
public class ParentChildController {
    private final ParentChildService parentChildService;
    private final ParentTripLinkService parentTripLinkService;

    public ParentChildController(
            ParentChildService parentChildService,
            ParentTripLinkService parentTripLinkService) {
        this.parentChildService = parentChildService;
        this.parentTripLinkService = parentTripLinkService;
    }

    @Operation(summary = "Deprecated: use trip-links OTP flow instead of identifier CHILD link")
    @PostMapping("/link-child")
    public ApiResponse<LinkChildResponse> linkChild(
            @Valid @RequestBody LinkChildRequest request,
            Authentication authentication) {
        throw deprecatedChildLink();
    }

    @Operation(summary = "Search students by ID, student code, or name before parent linking")
    @GetMapping("/link-child/search")
    public ApiResponse<List<ParentStudentSearchResponse>> searchChildren(
            @RequestParam(required = false) String query,
            @RequestParam(required = false) String studentId,
            @RequestParam(required = false) String name,
            @RequestParam(defaultValue = "10") int size,
            Authentication authentication) {
        return ApiResponse.success(
                "Students retrieved",
                parentChildService.searchChildren(actorId(authentication), query, studentId, name, size));
    }

    @Operation(summary = "Check whether current parent can start child linking")
    @GetMapping("/link-child/prerequisites")
    public ApiResponse<ParentLinkPrerequisiteResponse> getLinkPrerequisites(Authentication authentication) {
        return ApiResponse.success(
                "Parent linking prerequisites retrieved",
                parentChildService.getLinkPrerequisites(actorId(authentication)));
    }

    @Operation(summary = "Deprecated: use trip-links OTP verify instead of direct link-by-id")
    @PostMapping("/link-child/{studentId}")
    public ApiResponse<LinkChildResponse> linkChildByStudentId(
            @PathVariable UUID studentId,
            @RequestBody(required = false) LinkChildDetailsRequest request,
            Authentication authentication) {
        throw tripLinkOtpRequired();
    }

    @Operation(summary = "Deprecated: create trip links only via OTP verify (/trip-links/{rosterStudentId}/verify)")
    @PostMapping("/trip-links")
    public ApiResponse<LinkChildResponse> createParentTripLink(
            @Valid @RequestBody CreateParentTripLinkRequest request,
            Authentication authentication) {
        throw tripLinkOtpRequired();
    }

    @Operation(summary = "List trip candidates waiting for parent OTP verification")
    @GetMapping("/trip-links/candidates")
    public ApiResponse<List<ParentTripLinkActivityResponse>> listTripLinkCandidates(Authentication authentication) {
        return ApiResponse.success(
                "Parent trip link activities retrieved",
                parentTripLinkService.listPendingActivities(actorId(authentication)));
    }

    @Operation(summary = "View the tour package route for a pending parent trip link")
    @GetMapping("/trip-links/activities/{operationPlanId}/tour-package")
    public ApiResponse<ParentTourPackagePreviewResponse> getPendingTourPackage(
            @PathVariable UUID operationPlanId,
            Authentication authentication) {
        return ApiResponse.success(
                "Parent tour package retrieved",
                parentTripLinkService.getPendingTourPackage(actorId(authentication), operationPlanId));
    }

    @Operation(summary = "Find a student in a pending activity and send OTP to the roster parent phone")
    @PostMapping("/trip-links/activities/{operationPlanId}/otp")
    public ApiResponse<ParentTripLinkOtpResponse> sendTripLinkOtp(
            @PathVariable UUID operationPlanId,
            @Valid @RequestBody ParentTripLinkStudentRequest request,
            Authentication authentication) {
        return ApiResponse.success(
                "Parent trip link OTP sent",
                parentTripLinkService.sendOtp(actorId(authentication), operationPlanId, request));
    }

    @Operation(summary = "Verify OTP and create parent trip link")
    @PostMapping("/trip-links/{rosterStudentId}/verify")
    public ApiResponse<ParentTripLinkVerifyResponse> verifyTripLinkOtp(
            @PathVariable UUID rosterStudentId,
            @Valid @RequestBody VerifyParentTripLinkOtpRequest request,
            Authentication authentication) {
        return ApiResponse.success(
                "Parent trip link verified",
                parentTripLinkService.verifyOtp(actorId(authentication), rosterStudentId, request.otpCode()));
    }

    @Operation(summary = "Deprecated: use trip-links OTP flow instead of face CHILD link")
    @PostMapping("/link-child/face")
    public ApiResponse<LinkChildByFaceResponse> linkChildByFace(
            @Valid @RequestBody LinkChildByFaceRequest request,
            Authentication authentication) {
        throw deprecatedChildLink();
    }

    @Operation(summary = "View linked child profile")
    @GetMapping("/children/{studentId}")
    public ApiResponse<ChildProfileResponse> getChildProfile(
            @PathVariable UUID studentId,
            Authentication authentication) {
        return ApiResponse.success(
                "Child profile retrieved",
                parentChildService.getChildProfile(actorId(authentication), studentId));
    }

    @Operation(summary = "List linked child profiles for the current parent")
    @GetMapping("/children")
    public ApiResponse<List<ChildProfileResponse>> getLinkedChildren(Authentication authentication) {
        return ApiResponse.success(
                "Linked child profiles retrieved",
                parentChildService.getLinkedChildren(actorId(authentication)));
    }

    @Operation(summary = "Add or update the parent's own free-text medical note for a linked child trip")
    @PutMapping("/children/{studentId}/medical-note")
    public ApiResponse<ChildProfileResponse> upsertMedicalNote(
            @PathVariable UUID studentId,
            @Valid @RequestBody UpsertParentMedicalNoteRequest request,
            Authentication authentication) {
        return ApiResponse.success(
                "Medical note updated",
                parentChildService.upsertMedicalNote(actorId(authentication), studentId, request));
    }

    @Operation(summary = "Authorize face attendance for a linked child trip")
    @PostMapping("/children/{studentId}/face/authorization")
    public ApiResponse<AuthorizationRecordResponse> authorizeFaceAttendance(
            @PathVariable UUID studentId,
            @Valid @RequestBody ParentFaceAuthorizationRequest request,
            Authentication authentication) {
        return ApiResponse.success(
                "Face attendance authorization recorded",
                parentChildService.authorizeFaceAttendance(actorId(authentication), studentId, request));
    }

    @PostMapping("/children/{studentId}/trip-consents")
    public ApiResponse<List<AuthorizationRecordResponse>> submitTripConsents(
            @PathVariable UUID studentId, @Valid @RequestBody ParentTripConsentRequest request,
            Authentication authentication) {
        return ApiResponse.success("Parent trip consents recorded",
                parentChildService.submitTripConsents(actorId(authentication), studentId, request));
    }

    @Operation(summary = "View current parent consent choices for a linked child trip")
    @GetMapping("/children/{studentId}/trip-consents")
    public ApiResponse<List<AuthorizationRecordResponse>> getTripConsents(
            @PathVariable UUID studentId, @RequestParam UUID operationPlanId, Authentication authentication) {
        return ApiResponse.success("Parent trip consents retrieved",
                parentChildService.getTripConsents(actorId(authentication), studentId, operationPlanId));
    }

    @Operation(summary = "Send OTP before submitting parent trip consents")
    @PostMapping("/children/{studentId}/trip-consents/otp")
    public ApiResponse<ParentTripLinkOtpResponse> sendTripConsentOtp(
            @PathVariable UUID studentId, @RequestParam UUID operationPlanId, Authentication authentication) {
        return ApiResponse.success("Parent consent OTP sent",
                parentChildService.sendTripConsentOtp(actorId(authentication), studentId, operationPlanId));
    }

    @Operation(summary = "Submit a child face sample for teacher review")
    @PostMapping("/children/{studentId}/face/samples")
    public ApiResponse<ParentFaceSampleResponse> submitFaceSample(
            @PathVariable UUID studentId,
            @Valid @RequestBody ParentFaceSampleRequest request,
            Authentication authentication) {
        return ApiResponse.success(
                "Face sample submitted",
                parentChildService.submitFaceSample(actorId(authentication), studentId, request));
    }

    @Operation(summary = "Upload and submit a child face sample for attendance enrollment")
    @PostMapping(value = "/children/{studentId}/face/samples/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<ParentFaceSampleResponse> uploadFaceSample(
            @PathVariable UUID studentId,
            @RequestParam("file") MultipartFile file,
            @RequestParam(required = false) Instant capturedAt,
            Authentication authentication) {
        return ApiResponse.success(
                "Face sample uploaded",
                parentChildService.uploadFaceSample(actorId(authentication), studentId, file, capturedAt));
    }

    @Operation(summary = "View current or upcoming tour for a linked child")
    @GetMapping("/children/{studentId}/tours/current")
    public ApiResponse<Map<String, Object>> getCurrentTour(
            @PathVariable UUID studentId,
            @RequestParam(required = false) UUID tourId,
            Authentication authentication) {
        return ApiResponse.success(
                "Current tour retrieved",
                parentChildService.getCurrentTour(actorId(authentication), studentId, tourId));
    }

    @Operation(summary = "View post-tour history for a linked child")
    @GetMapping("/children/{studentId}/tours/history")
    public ApiResponse<List<Map<String, Object>>> getTourHistory(
            @PathVariable UUID studentId,
            @RequestParam(required = false) Integer year,
            Authentication authentication) {
        return ApiResponse.success(
                "Tour history retrieved",
                parentChildService.getTourHistory(actorId(authentication), studentId, year));
    }

    @Operation(summary = "List linked tours for a child (upcoming, live, and past)")
    @GetMapping("/children/{studentId}/tours")
    public ApiResponse<Map<String, Object>> listChildTours(
            @PathVariable UUID studentId,
            @RequestParam(required = false) Integer year,
            Authentication authentication) {
        return ApiResponse.success(
                "Child tours retrieved",
                parentChildService.listChildTours(actorId(authentication), studentId, year));
    }

    @Operation(summary = "View approved media tagged to a linked child")
    @GetMapping("/children/{studentId}/media")
    public ApiResponse<Map<String, Object>> getApprovedMedia(
            @PathVariable UUID studentId,
            @RequestParam(required = false) UUID tourId,
            @RequestParam(required = false) String studentName,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            Authentication authentication) {
        return ApiResponse.success(
                "Child media retrieved",
                parentChildService.getApprovedMedia(actorId(authentication), studentId, tourId, studentName, page, size));
    }

    private UUID actorId(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }

    private static AppException tripLinkOtpRequired() {
        return new AppException(
                "PAR_TRIP_LINK_OTP_REQUIRED",
                "Parent trip links must be created via OTP verification "
                        + "(POST /trip-links/activities/{operationPlanId}/otp then "
                        + "POST /trip-links/{rosterStudentId}/verify)",
                HttpStatus.GONE);
    }

    private static AppException deprecatedChildLink() {
        return new AppException(
                "PAR_CHILD_LINK_DEPRECATED",
                "Long-term CHILD linking is deprecated. Use the trip OTP flow "
                        + "(/trip-links/candidates → OTP → verify) instead.",
                HttpStatus.GONE);
    }
}
