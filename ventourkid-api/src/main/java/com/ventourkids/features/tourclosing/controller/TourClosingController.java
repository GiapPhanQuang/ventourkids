package com.ventourkids.features.tourclosing.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.tourclosing.dto.ClosingReadyCheckResponse;
import com.ventourkids.features.tourclosing.dto.CompleteTourRequest;
import com.ventourkids.features.tourclosing.dto.CompleteTourResponse;
import com.ventourkids.features.tourclosing.dto.ConfirmFinalAttendanceRequest;
import com.ventourkids.features.tourclosing.dto.ConfirmHandoverRequest;
import com.ventourkids.features.tourclosing.dto.RejectReportRequest;
import com.ventourkids.features.tourclosing.dto.ReturnDevicesRequest;
import com.ventourkids.features.tourclosing.dto.SubmitFeedbackRequest;
import com.ventourkids.features.tourclosing.dto.TourClosingChecklistResponse;
import com.ventourkids.features.tourclosing.service.TourClosingService;
import com.ventourkids.management.operationplan.controller.OperationPlanActor;
import com.ventourkids.management.operationplan.controller.OperationPlanActorResolver;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * WF5 Tour closing checklist APIs (Phase A gates + Phase B complete + Phase C report/feedback).
 */
@RestController
@RequestMapping("/api/v1/operation-plans/{operationPlanId}/closing")
public class TourClosingController {

    private final TourClosingService tourClosingService;
    private final OperationPlanActorResolver operationPlanActorResolver;

    public TourClosingController(
            TourClosingService tourClosingService,
            OperationPlanActorResolver operationPlanActorResolver) {
        this.tourClosingService = tourClosingService;
        this.operationPlanActorResolver = operationPlanActorResolver;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_VIEW', 'OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE') "
            + "or hasAnyRole('TOUR_GUIDE', 'TEACHER', 'SCHOOL_REPRESENTATIVE', 'PARENT')")
    public ResponseEntity<ApiResponse<TourClosingChecklistResponse>> getChecklist(
            @PathVariable UUID operationPlanId,
            Authentication authentication) {
        UUID actorId = authentication != null ? resolveAccountId(authentication) : null;
        return ResponseEntity.ok(ApiResponse.success("Tour closing checklist",
                tourClosingService.getOrCreate(operationPlanId, actorId)));
    }

    @GetMapping("/ready-check")
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_VIEW', 'OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE') "
            + "or hasAnyRole('TOUR_GUIDE', 'TEACHER')")
    public ResponseEntity<ApiResponse<ClosingReadyCheckResponse>> readyCheck(
            @PathVariable UUID operationPlanId) {
        return ResponseEntity.ok(ApiResponse.success("Closing ready check",
                tourClosingService.readyCheck(operationPlanId)));
    }

    @PostMapping("/final-attendance")
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE') or hasRole('TOUR_GUIDE')")
    public ResponseEntity<ApiResponse<TourClosingChecklistResponse>> confirmFinalAttendance(
            @PathVariable UUID operationPlanId,
            @Valid @RequestBody ConfirmFinalAttendanceRequest request,
            Authentication authentication) {
        UUID actorId = resolveAccountId(authentication);
        return ResponseEntity.ok(ApiResponse.success("Final attendance confirmed",
                tourClosingService.confirmFinalAttendance(operationPlanId, actorId, request)));
    }

    // LEGACY (SRS audit 2026-08-15): removed from use case list as UC-78 "Tour Closing Confirm
    // Handover" — no web or mobile screen calls this endpoint; handover is computed
    // automatically from DROPOFF checkpoint/attendance events instead. Kept live for direct
    // API consumers.
    @PostMapping("/handover")
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE') "
            + "or hasAnyRole('TEACHER', 'TOUR_GUIDE')")
    public ResponseEntity<ApiResponse<TourClosingChecklistResponse>> confirmHandover(
            @PathVariable UUID operationPlanId,
            @Valid @RequestBody ConfirmHandoverRequest request,
            Authentication authentication) {
        OperationPlanActor actor = operationPlanActorResolver.resolve(authentication);
        return ResponseEntity.ok(ApiResponse.success("Handover confirmed",
                tourClosingService.confirmHandover(operationPlanId, actor.accountId(), actor.isManagerOrAdmin(), request)));
    }

    @PostMapping("/devices/return")
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE') or hasRole('TOUR_GUIDE')")
    public ResponseEntity<ApiResponse<TourClosingChecklistResponse>> returnDevices(
            @PathVariable UUID operationPlanId,
            @RequestBody ReturnDevicesRequest request,
            Authentication authentication) {
        OperationPlanActor actor = operationPlanActorResolver.resolve(authentication);
        return ResponseEntity.ok(ApiResponse.success("Devices returned",
                tourClosingService.returnDevices(operationPlanId, actor.accountId(), actor.isManagerOrAdmin(), request)));
    }

    @PostMapping("/devices/inspect")
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE')")
    public ResponseEntity<ApiResponse<TourClosingChecklistResponse>> inspectDevices(
            @PathVariable UUID operationPlanId,
            Authentication authentication) {
        UUID actorId = resolveAccountId(authentication);
        return ResponseEntity.ok(ApiResponse.success("Devices inspected",
                tourClosingService.inspectDevices(operationPlanId, actorId)));
    }

    @PostMapping("/incidents/refresh")
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_VIEW', 'OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE') "
            + "or hasRole('TOUR_GUIDE')")
    public ResponseEntity<ApiResponse<TourClosingChecklistResponse>> refreshIncidents(
            @PathVariable UUID operationPlanId) {
        return ResponseEntity.ok(ApiResponse.success("Incidents gate refreshed",
                tourClosingService.refreshIncidents(operationPlanId)));
    }

    @PostMapping("/complete")
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE')")
    public ResponseEntity<ApiResponse<CompleteTourResponse>> completeTour(
            @PathVariable UUID operationPlanId,
            @RequestBody(required = false) CompleteTourRequest request,
            Authentication authentication) {
        OperationPlanActor actor = operationPlanActorResolver.resolve(authentication);
        return ResponseEntity.ok(ApiResponse.success("Tour completed via closing checklist",
                tourClosingService.completeTour(
                        operationPlanId,
                        actor.accountId(),
                        actor.operatorProfileId(),
                        actor.isManagerOrAdmin(),
                        request)));
    }

    @PostMapping("/report/generate")
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE')")
    public ResponseEntity<ApiResponse<TourClosingChecklistResponse>> generateReport(
            @PathVariable UUID operationPlanId,
            Authentication authentication) {
        UUID actorId = resolveAccountId(authentication);
        return ResponseEntity.ok(ApiResponse.success("Tour report snapshot generated",
                tourClosingService.generateReport(operationPlanId, actorId)));
    }

    @GetMapping("/report/export")
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_VIEW', 'OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE')")
    public ResponseEntity<byte[]> exportReport(
            @PathVariable UUID operationPlanId) {
        byte[] doc = tourClosingService.exportReportDoc(operationPlanId);
        return ResponseEntity.ok()
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"tour-closing-report-" + operationPlanId + ".doc\"")
                .contentType(org.springframework.http.MediaType.parseMediaType("application/msword"))
                .body(doc);
    }

    @PostMapping("/report/approve")
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE')")
    public ResponseEntity<ApiResponse<TourClosingChecklistResponse>> approveReport(
            @PathVariable UUID operationPlanId,
            Authentication authentication) {
        UUID actorId = resolveAccountId(authentication);
        return ResponseEntity.ok(ApiResponse.success("Tour report approved",
                tourClosingService.approveReport(operationPlanId, actorId)));
    }

    @PostMapping("/report/reject")
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE')")
    public ResponseEntity<ApiResponse<TourClosingChecklistResponse>> rejectReport(
            @PathVariable UUID operationPlanId,
            @RequestBody(required = false) RejectReportRequest request,
            Authentication authentication) {
        UUID actorId = resolveAccountId(authentication);
        return ResponseEntity.ok(ApiResponse.success("Tour report rejected",
                tourClosingService.rejectReport(operationPlanId, actorId, request)));
    }

    @PostMapping("/feedback")
    @PreAuthorize("hasAnyRole('SCHOOL_REPRESENTATIVE', 'PARENT', 'TEACHER', 'HOMEROOM_TEACHER')")
    public ResponseEntity<ApiResponse<TourClosingChecklistResponse>> submitFeedback(
            @PathVariable UUID operationPlanId,
            @Valid @RequestBody SubmitFeedbackRequest request,
            Authentication authentication) {
        OperationPlanActor actor = operationPlanActorResolver.resolve(authentication);
        String jwtRole = actor.roles().stream()
                .filter(r -> r.equals("SCHOOL_REPRESENTATIVE")
                        || r.equals("PARENT")
                        || r.equals("TEACHER")
                        || r.equals("HOMEROOM_TEACHER"))
                .findFirst()
                .orElse(actor.roles().stream().findFirst().orElse(""));
        return ResponseEntity.ok(ApiResponse.success("Feedback submitted",
                tourClosingService.submitFeedback(operationPlanId, actor.accountId(), jwtRole, request)));
    }

    private UUID resolveAccountId(Authentication authentication) {
        OperationPlanActor actor = operationPlanActorResolver.resolve(authentication);
        if (actor.accountId() != null) {
            return actor.accountId();
        }
        return UUID.fromString(authentication.getName());
    }
}
