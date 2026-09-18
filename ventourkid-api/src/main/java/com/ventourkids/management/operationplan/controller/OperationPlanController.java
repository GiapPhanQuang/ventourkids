package com.ventourkids.management.operationplan.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.attendance.dto.VehicleInspectionOpenFailureResponse;
import com.ventourkids.features.attendance.service.VehicleInspectionService;
import com.ventourkids.features.booking.controller.BookingActor;
import com.ventourkids.features.booking.controller.BookingActorResolver;
import com.ventourkids.management.operationplan.dto.AssignAccompanyingVehicleRequest;
import com.ventourkids.management.operationplan.dto.AssignLeadRequest;
import com.ventourkids.management.operationplan.dto.AssignStudentVehicleRequest;
import com.ventourkids.management.operationplan.dto.CreateCheckpointRequest;
import com.ventourkids.management.operationplan.dto.GuideAssignmentBoardResponse;
import com.ventourkids.management.operationplan.dto.LockRosterRequest;
import com.ventourkids.management.operationplan.dto.OperationCheckpointResponse;
import com.ventourkids.management.operationplan.dto.OperationPlanDetailResponse;
import com.ventourkids.management.operationplan.dto.OperationPlanSummaryResponse;
import com.ventourkids.management.operationplan.dto.ReadyCheckResponse;
import com.ventourkids.management.operationplan.dto.ReviewDecisionRequest;
import com.ventourkids.management.operationplan.dto.StartPlanRequest;
import com.ventourkids.management.operationplan.dto.UpdateCheckpointRequest;
import com.ventourkids.management.operationplan.entity.OperationPlanStatus;
import com.ventourkids.management.operationplan.service.GuideAssignmentBoardService;
import com.ventourkids.management.operationplan.service.OperationPlanService;
import com.ventourkids.management.operationplan.service.OperationVehicleService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Operation Plan core endpoints (KTBMS-OPPLAN-EDS-002 §7). Permission-based (ADR-05):
 * OPERATIONPLAN_VIEW (đọc), OPERATIONPLAN_MANAGE (operator: claim/sửa/submit/lock khi là lead),
 * OPERATIONPLAN_APPROVE (TM: assign/review/lock-override-sau-READY). Submit/lock cho phép CẢ 2
 * permission vì EDS-000 §4 liệt kê TM cũng thao tác được các bước này (V44 seed MANAGE cho operator,
 * APPROVE cho TM riêng biệt — union lại ở đây để không phải sửa migration).
 */
@RestController
@RequestMapping("/api/v1/operation-plans")
public class OperationPlanController {

    private final OperationPlanService operationPlanService;
    private final OperationVehicleService operationVehicleService;
    private final GuideAssignmentBoardService guideAssignmentBoardService;
    private final OperationPlanActorResolver actorResolver;
    private final BookingActorResolver bookingActorResolver;
    private final VehicleInspectionService vehicleInspectionService;

    public OperationPlanController(OperationPlanService operationPlanService,
            OperationVehicleService operationVehicleService,
            GuideAssignmentBoardService guideAssignmentBoardService,
            OperationPlanActorResolver actorResolver,
            BookingActorResolver bookingActorResolver,
            VehicleInspectionService vehicleInspectionService) {
        this.operationPlanService = operationPlanService;
        this.operationVehicleService = operationVehicleService;
        this.guideAssignmentBoardService = guideAssignmentBoardService;
        this.actorResolver = actorResolver;
        this.bookingActorResolver = bookingActorResolver;
        this.vehicleInspectionService = vehicleInspectionService;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_VIEW', 'OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE')")
    public ResponseEntity<ApiResponse<List<OperationPlanSummaryResponse>>> findQueue(
            @RequestParam(required = false) OperationPlanStatus status,
            @RequestParam(required = false, defaultValue = "false") boolean unassigned,
            @RequestParam(required = false, defaultValue = "false") boolean mine,
            Authentication authentication) {
        OperationPlanActor actor = actorResolver.resolve(authentication);
        UUID mineProfileId = mine ? actor.operatorProfileId() : null;
        // `mine=true` is an ownership filter, not a request for the global queue.  Manager/admin
        // accounts do not have an operator profile, so passing null to the service would otherwise
        // fall through to findAll() and expose plans claimed by other operators in "Của tôi".
        if (mine && mineProfileId == null) {
            return ResponseEntity.ok(ApiResponse.success("Operation plans", List.of()));
        }
        return ResponseEntity.ok(ApiResponse.success("Operation plans",
                operationPlanService.findQueue(status, unassigned, mineProfileId)));
    }

    @GetMapping("/vehicle-inspection-failures")
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_VIEW', 'OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE')")
    public ResponseEntity<ApiResponse<List<VehicleInspectionOpenFailureResponse>>>
            listVehicleInspectionFailures(Authentication authentication) {
        OperationPlanActor actor = actorResolver.resolve(authentication);
        // Lead operators only see their own plans; TM/Admin see all open failures.
        UUID leadFilter = actor.isManagerOrAdmin() ? null : actor.operatorProfileId();
        if (!actor.isManagerOrAdmin() && leadFilter == null) {
            return ResponseEntity.ok(ApiResponse.success("Vehicle inspection failures", List.of()));
        }
        return ResponseEntity.ok(ApiResponse.success(
                "Vehicle inspection failures",
                vehicleInspectionService.listOpenFailures(leadFilter)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_VIEW', 'OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE')")
    public ResponseEntity<ApiResponse<OperationPlanDetailResponse>> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.success("Operation plan detail",
                operationPlanService.getDetail(id)));
    }

    @GetMapping("/by-booking/{bookingId}")
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_VIEW', 'ROSTER_VIEW', 'BOOKING_VIEW')")
    public ResponseEntity<ApiResponse<OperationPlanDetailResponse>> getByBooking(
            @PathVariable UUID bookingId, Authentication authentication) {
        UUID accountId = UUID.fromString(authentication.getName());
        Set<String> authorities = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toSet());
        return ResponseEntity.ok(ApiResponse.success("Operation plan detail",
                operationPlanService.getDetailByBooking(bookingId, accountId, authorities)));
    }

    @PatchMapping("/{id}/claim")
    @PreAuthorize("hasAuthority('OPERATIONPLAN_MANAGE')")
    public ResponseEntity<ApiResponse<OperationPlanDetailResponse>> claim(@PathVariable UUID id,
            Authentication authentication) {
        OperationPlanActor actor = actorResolver.resolve(authentication);
        return ResponseEntity.ok(ApiResponse.success("Operation plan claimed",
                operationPlanService.claim(id, actor.accountId(), actor.operatorProfileId())));
    }

    @PatchMapping("/{id}/assign")
    @PreAuthorize("hasAuthority('OPERATIONPLAN_APPROVE')")
    public ResponseEntity<ApiResponse<OperationPlanDetailResponse>> assign(@PathVariable UUID id,
            @Valid @RequestBody AssignLeadRequest req, Authentication authentication) {
        OperationPlanActor actor = actorResolver.resolve(authentication);
        return ResponseEntity.ok(ApiResponse.success("Lead reassigned",
                operationPlanService.assignLead(id, req, actor.accountId())));
    }

    @PatchMapping("/{id}/submit")
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE')")
    public ResponseEntity<ApiResponse<OperationPlanDetailResponse>> submit(@PathVariable UUID id,
            Authentication authentication) {
        OperationPlanActor actor = actorResolver.resolve(authentication);
        return ResponseEntity.ok(ApiResponse.success("Operation plan submitted for review",
                operationPlanService.submitForReview(id, actor.accountId(), actor.operatorProfileId(),
                        actor.isManagerOrAdmin())));
    }

    @PatchMapping("/{id}/review")
    @PreAuthorize("hasAuthority('OPERATIONPLAN_APPROVE')")
    public ResponseEntity<ApiResponse<OperationPlanDetailResponse>> review(@PathVariable UUID id,
            @Valid @RequestBody ReviewDecisionRequest req, Authentication authentication) {
        OperationPlanActor actor = actorResolver.resolve(authentication);
        return ResponseEntity.ok(ApiResponse.success("Operation plan reviewed",
                operationPlanService.review(id, req, actor.accountId())));
    }

    @PatchMapping("/{id}/lock")
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE')")
    public ResponseEntity<ApiResponse<OperationPlanDetailResponse>> lock(@PathVariable UUID id,
            Authentication authentication) {
        OperationPlanActor actor = actorResolver.resolve(authentication);
        return ResponseEntity.ok(ApiResponse.success("Operation plan locked to READY",
                operationPlanService.lockToReady(id, actor.accountId(), actor.operatorProfileId(),
                        actor.isManagerOrAdmin())));
    }

    // SRS note (audit 2026-08-15): this is UC-28 "Confirm Operation Plan Roster" (shown in the
    // UI as "Lock Operation Plan Roster" / LockRosterButton.jsx). The former UC-85 was a
    // duplicate of this exact endpoint and has been removed from the use case list.
    @PatchMapping("/{id}/lock-roster")
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE')")
    public ResponseEntity<ApiResponse<OperationPlanDetailResponse>> lockRoster(@PathVariable UUID id,
            @RequestBody(required = false) LockRosterRequest req, Authentication authentication) {
        OperationPlanActor actor = actorResolver.resolve(authentication);
        return ResponseEntity.ok(ApiResponse.success("Roster locked",
                operationPlanService.lockRoster(id, actor.accountId(), actor.operatorProfileId(),
                        actor.isManagerOrAdmin(), req)));
    }

    @PostMapping("/{id}/confirm-roster")
    @PreAuthorize("hasRole('SCHOOL_REPRESENTATIVE')")
    public ResponseEntity<ApiResponse<OperationPlanDetailResponse>> confirmRoster(@PathVariable UUID id,
            Authentication authentication) {
        BookingActor actor = bookingActorResolver.resolve(authentication);
        return ResponseEntity.ok(ApiResponse.success("School roster confirmed",
                operationPlanService.confirmRoster(id, actor.profileId(), actor.accountId())));
    }

    @PatchMapping("/{id}/start")
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE')")
    public ResponseEntity<ApiResponse<OperationPlanDetailResponse>> start(@PathVariable UUID id,
            @RequestBody(required = false) StartPlanRequest req, Authentication authentication) {
        OperationPlanActor actor = actorResolver.resolve(authentication);
        String reason = req == null ? null : req.getReason();
        return ResponseEntity.ok(ApiResponse.success("Operation plan started manually",
                operationPlanService.startManually(id, actor.accountId(), actor.operatorProfileId(),
                        actor.isManagerOrAdmin(), reason)));
    }

    @PatchMapping("/{id}/complete")
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE')")
    public ResponseEntity<ApiResponse<OperationPlanDetailResponse>> complete(@PathVariable UUID id,
            @RequestBody(required = false) StartPlanRequest req, Authentication authentication) {
        OperationPlanActor actor = actorResolver.resolve(authentication);
        String reason = req == null ? null : req.getReason();
        boolean overrideRequiredItems = req != null && req.isOverrideRequiredItems();
        return ResponseEntity.ok(ApiResponse.success("Operation plan completed",
                operationPlanService.completeManually(id, actor.accountId(), actor.operatorProfileId(),
                        actor.isManagerOrAdmin(), reason, overrideRequiredItems)));
    }

    @GetMapping("/{id}/ready-check")
    @PreAuthorize("hasAuthority('OPERATIONPLAN_VIEW')")
    public ResponseEntity<ApiResponse<ReadyCheckResponse>> readyCheck(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.success("Ready check", operationPlanService.checkReady(id)));
    }

    @GetMapping("/{id}/guide-assignment-board")
    @PreAuthorize("hasAuthority('OPERATIONPLAN_VIEW')")
    public ResponseEntity<ApiResponse<GuideAssignmentBoardResponse>> guideAssignmentBoard(
            @PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.success(
                "Guide assignment board", guideAssignmentBoardService.getBoard(id)));
    }

    @PostMapping("/{id}/students/{rosterStudentId}/vehicle")
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE')")
    public ResponseEntity<ApiResponse<Void>> assignStudentVehicle(@PathVariable UUID id,
            @PathVariable UUID rosterStudentId, @RequestBody AssignStudentVehicleRequest req,
            Authentication authentication) {
        OperationPlanActor actor = actorResolver.resolve(authentication);
        operationVehicleService.assignStudent(id, rosterStudentId, req, actor.accountId(), actor.isManagerOrAdmin());
        return ResponseEntity.ok(ApiResponse.success("Student assigned to vehicle", null));
    }

    @PostMapping("/{id}/accompanying/{accompanyingId}/vehicle")
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE')")
    public ResponseEntity<ApiResponse<Void>> assignAccompanyingVehicle(@PathVariable UUID id,
            @PathVariable UUID accompanyingId, @RequestBody AssignAccompanyingVehicleRequest req,
            Authentication authentication) {
        OperationPlanActor actor = actorResolver.resolve(authentication);
        operationVehicleService.assignAccompanying(id, accompanyingId, req, actor.accountId(),
                actor.isManagerOrAdmin());
        return ResponseEntity.ok(ApiResponse.success("Accompanying adult assigned to vehicle", null));
    }

    @PostMapping("/{id}/checkpoints")
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE')")
    public ResponseEntity<ApiResponse<OperationCheckpointResponse>> createCheckpoint(@PathVariable UUID id,
            @RequestBody CreateCheckpointRequest req, Authentication authentication) {
        OperationPlanActor actor = actorResolver.resolve(authentication);
        return ResponseEntity.ok(ApiResponse.success("Checkpoint created",
                operationPlanService.createCheckpoint(id, req, actor.accountId(), actor.isManagerOrAdmin())));
    }

    @PatchMapping("/{id}/checkpoints/{checkpointId}")
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE')")
    public ResponseEntity<ApiResponse<OperationCheckpointResponse>> updateCheckpoint(@PathVariable UUID id,
            @PathVariable UUID checkpointId, @RequestBody UpdateCheckpointRequest req,
            Authentication authentication) {
        OperationPlanActor actor = actorResolver.resolve(authentication);
        return ResponseEntity.ok(ApiResponse.success("Checkpoint updated",
                operationPlanService.updateCheckpoint(id, checkpointId, req, actor.accountId(),
                        actor.isManagerOrAdmin())));
    }

    @DeleteMapping("/{id}/checkpoints/{checkpointId}")
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE')")
    public ResponseEntity<ApiResponse<Void>> deleteCheckpoint(@PathVariable UUID id,
            @PathVariable UUID checkpointId, Authentication authentication) {
        OperationPlanActor actor = actorResolver.resolve(authentication);
        operationPlanService.deleteCheckpoint(id, checkpointId, actor.accountId(), actor.isManagerOrAdmin());
        return ResponseEntity.ok(ApiResponse.success("Checkpoint deleted", null));
    }
}
