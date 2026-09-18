package com.ventourkids.features.attendance.controller;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.attendance.dto.ActiveAttendanceCheckpointResponse;
import com.ventourkids.features.attendance.dto.ActiveAttendanceItineraryResponse;
import com.ventourkids.features.attendance.dto.ActiveAttendanceSessionResponse;
import com.ventourkids.features.attendance.dto.ActiveAttendanceStudentResponse;
import com.ventourkids.features.attendance.dto.ActiveAttendanceTourResponse;
import com.ventourkids.features.attendance.dto.AttendanceRecordResponse;
import com.ventourkids.features.attendance.dto.AttendanceSessionResultsResponse;
import com.ventourkids.features.attendance.dto.CloseAttendanceSessionResponse;
import com.ventourkids.features.attendance.dto.FieldAllergyAlertResponse;
import com.ventourkids.features.attendance.dto.OverrideAttendanceRecordRequest;
import com.ventourkids.features.attendance.dto.StartAttendanceSessionRequest;
import com.ventourkids.features.attendance.dto.StartAttendanceSessionResponse;
import com.ventourkids.features.attendance.dto.TourAttendanceHistoryResponse;
import com.ventourkids.features.attendance.dto.VehicleInspectionConfirmRequest;
import com.ventourkids.features.attendance.dto.VehicleInspectionConfirmResponse;
import com.ventourkids.features.attendance.dto.VehicleInspectionFailRequest;
import com.ventourkids.features.attendance.dto.VehicleInspectionFailResponse;
import com.ventourkids.features.attendance.dto.VehicleInspectionOtpRequest;
import com.ventourkids.features.attendance.dto.VehicleInspectionOtpResponse;
import com.ventourkids.features.attendance.security.AttendanceSecurityExpressions;
import com.ventourkids.features.attendance.dto.ActualHeadcountSubmitResponse;
import com.ventourkids.features.attendance.dto.ActualHeadcountViewResponse;
import com.ventourkids.features.attendance.service.ActualHeadcountService;
import com.ventourkids.features.attendance.service.AttendanceSessionService;
import com.ventourkids.features.attendance.service.FieldAllergyAlertService;
import com.ventourkids.features.attendance.service.VehicleInspectionService;
import com.ventourkids.features.tracking.dto.CompleteCheckpointResponse;
import com.ventourkids.features.tracking.dto.CheckpointProgressResponse;
import com.ventourkids.features.tracking.dto.ManualCheckpointArrivalRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Tag(name = "Attendance", description = "Face-assisted attendance session workflow")
@RestController
@RequestMapping("/api/v1")
@PreAuthorize(AttendanceSecurityExpressions.CAN_OPERATE_ATTENDANCE)
public class AttendanceSessionController {
    private final AttendanceSessionService attendanceSessionService;
    private final FieldAllergyAlertService fieldAllergyAlertService;
    private final VehicleInspectionService vehicleInspectionService;
    private final ActualHeadcountService actualHeadcountService;
    private final ObjectMapper objectMapper;

    public AttendanceSessionController(
            AttendanceSessionService attendanceSessionService,
            FieldAllergyAlertService fieldAllergyAlertService,
            VehicleInspectionService vehicleInspectionService,
            ActualHeadcountService actualHeadcountService,
            ObjectMapper objectMapper) {
        this.attendanceSessionService = attendanceSessionService;
        this.fieldAllergyAlertService = fieldAllergyAlertService;
        this.vehicleInspectionService = vehicleInspectionService;
        this.actualHeadcountService = actualHeadcountService;
        this.objectMapper = objectMapper;
    }

    @Operation(summary = "List active tours available for attendance")
    @GetMapping("/attendance/active-tours")
    public ApiResponse<List<ActiveAttendanceTourResponse>> listActiveTours(Authentication authentication) {
        return ApiResponse.success(
                "Active attendance tours retrieved",
                attendanceSessionService.listActiveTours(actorId(authentication)));
    }

    @Operation(summary = "List upcoming assigned tours (default 30 days ahead)")
    @GetMapping("/attendance/upcoming-tours")
    public ApiResponse<List<ActiveAttendanceTourResponse>> listUpcomingTours(
            @RequestParam(defaultValue = "30") int days,
            Authentication authentication) {
        return ApiResponse.success(
                "Upcoming attendance tours retrieved",
                attendanceSessionService.listUpcomingTours(actorId(authentication), days));
    }

    @Operation(summary = "List completed tour history (default last 30 days)")
    @GetMapping("/attendance/tour-history")
    public ApiResponse<List<ActiveAttendanceTourResponse>> listTourHistory(
            @RequestParam(defaultValue = "30") int days,
            Authentication authentication) {
        return ApiResponse.success(
                "Tour history retrieved",
                attendanceSessionService.listTourHistory(actorId(authentication), days));
    }

    @Operation(summary = "List students assigned to an active attendance tour")
    @GetMapping("/attendance/active-tours/{tourId}/students")
    public ApiResponse<List<ActiveAttendanceStudentResponse>> listActiveTourStudents(
            @PathVariable UUID tourId,
            @RequestParam(required = false) UUID operationVehicleId,
            Authentication authentication) {
        return ApiResponse.success(
                "Active tour students retrieved",
                attendanceSessionService.listActiveTourStudents(
                        actorId(authentication), tourId, operationVehicleId));
    }

    @Operation(summary = "List food-allergy alerts for the authenticated field user's assigned vehicles")
    @GetMapping("/attendance/active-tours/{tourId}/food-allergy-alerts")
    public ApiResponse<List<FieldAllergyAlertResponse>> listFoodAllergyAlerts(
            @PathVariable UUID tourId,
            Authentication authentication) {
        return ApiResponse.success(
                "Assigned vehicle food-allergy alerts retrieved",
                fieldAllergyAlertService.listForAssignedVehicles(actorId(authentication), tourId));
    }

    @Operation(summary = "List checkpoints assigned to an active attendance tour")
    @GetMapping("/attendance/active-tours/{tourId}/checkpoints")
    public ApiResponse<List<ActiveAttendanceCheckpointResponse>> listActiveTourCheckpoints(
            @PathVariable UUID tourId,
            Authentication authentication) {
        return ApiResponse.success(
                "Active tour checkpoints retrieved",
                attendanceSessionService.listActiveTourCheckpoints(actorId(authentication), tourId));
    }

    @Operation(summary = "List full tour itinerary for the authenticated guide's vehicle")
    @GetMapping("/attendance/active-tours/{tourId}/itinerary")
    public ApiResponse<ActiveAttendanceItineraryResponse> getActiveTourItinerary(
            @PathVariable UUID tourId,
            @RequestParam(required = false) UUID operationVehicleId,
            Authentication authentication) {
        return ApiResponse.success(
                "Active tour itinerary retrieved",
                attendanceSessionService.getActiveTourItinerary(
                        actorId(authentication), tourId, operationVehicleId));
    }

    @Operation(summary = "Mark a checkpoint complete for the guide's vehicle and advance to the next stop")
    @PostMapping("/attendance/active-tours/{tourId}/vehicles/{operationVehicleId}/checkpoints/{checkpointId}/complete")
    public ApiResponse<CompleteCheckpointResponse> completeCheckpoint(
            @PathVariable UUID tourId,
            @PathVariable UUID operationVehicleId,
            @PathVariable UUID checkpointId,
            Authentication authentication) {
        return ApiResponse.success(
                "Checkpoint completed",
                attendanceSessionService.completeActiveTourCheckpoint(
                        actorId(authentication), tourId, operationVehicleId, checkpointId));
    }

    @Operation(summary = "Manually confirm vehicle arrival when GPS/geofence cannot confirm it")
    @PostMapping("/attendance/active-tours/{tourId}/vehicles/{operationVehicleId}/checkpoints/{checkpointId}/manual-arrival")
    public ApiResponse<CheckpointProgressResponse> confirmManualArrival(
            @PathVariable UUID tourId,
            @PathVariable UUID operationVehicleId,
            @PathVariable UUID checkpointId,
            @Valid @RequestBody ManualCheckpointArrivalRequest request,
            Authentication authentication) {
        return ApiResponse.success(
                "Manual checkpoint arrival recorded",
                attendanceSessionService.recordManualCheckpointArrival(
                        actorId(authentication), tourId, operationVehicleId, checkpointId, request));
    }

    @Operation(summary = "Mark the catalog activity at a destination checkpoint as done")
    @PostMapping("/attendance/active-tours/{tourId}/vehicles/{operationVehicleId}/checkpoints/{checkpointId}/activity-done")
    public ApiResponse<CheckpointProgressResponse> markCheckpointActivityDone(
            @PathVariable UUID tourId,
            @PathVariable UUID operationVehicleId,
            @PathVariable UUID checkpointId,
            Authentication authentication) {
        return ApiResponse.success(
                "Checkpoint activity marked done",
                attendanceSessionService.markCheckpointActivityDone(
                        actorId(authentication), tourId, operationVehicleId, checkpointId));
    }

    @Operation(summary = "Send OTP for teacher vehicle inspection confirmation")
    @PostMapping("/attendance/active-tours/{tourId}/vehicle-inspection/otp")
    public ApiResponse<VehicleInspectionOtpResponse> sendVehicleInspectionOtp(
            @PathVariable UUID tourId,
            @Valid @RequestBody VehicleInspectionOtpRequest request,
            Authentication authentication) {
        return ApiResponse.success(
                "Vehicle inspection OTP sent",
                vehicleInspectionService.sendOtp(
                        actorId(authentication),
                        tourId,
                        request.planItemId(),
                        request.operationVehicleId()));
    }

    @Operation(summary = "Confirm vehicle inspection checklist with OTP signature")
    @PostMapping("/attendance/active-tours/{tourId}/vehicle-inspection/confirm")
    public ApiResponse<VehicleInspectionConfirmResponse> confirmVehicleInspection(
            @PathVariable UUID tourId,
            @Valid @RequestBody VehicleInspectionConfirmRequest request,
            Authentication authentication) {
        return ApiResponse.success(
                "Vehicle inspection confirmed",
                vehicleInspectionService.confirm(actorId(authentication), tourId, request));
    }

    @Operation(summary = "Sign vehicle inspection as failed (unsafe) with OTP and evidence photos")
    @PostMapping(
            value = "/attendance/active-tours/{tourId}/vehicle-inspection/fail",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<VehicleInspectionFailResponse> failVehicleInspection(
            @PathVariable UUID tourId,
            @RequestParam UUID planItemId,
            @RequestParam(required = false) UUID operationVehicleId,
            @RequestParam String otpCode,
            @RequestParam String reason,
            @RequestParam String checks,
            @RequestParam("photoCheckKeys") List<String> photoCheckKeys,
            @RequestParam("photos") List<MultipartFile> photos,
            Authentication authentication) {
        Map<String, Boolean> checkMap = parseChecksJson(checks);
        VehicleInspectionFailRequest request = new VehicleInspectionFailRequest(
                planItemId, operationVehicleId, otpCode, checkMap, reason);
        return ApiResponse.success(
                "Vehicle inspection marked failed",
                vehicleInspectionService.fail(
                        actorId(authentication), tourId, request, photos, photoCheckKeys));
    }

    @Operation(summary = "View planned vs submitted actual headcount for a vehicle")
    @GetMapping("/attendance/active-tours/{tourId}/actual-headcount")
    public ApiResponse<ActualHeadcountViewResponse> getActualHeadcount(
            @PathVariable UUID tourId,
            @RequestParam UUID planItemId,
            @RequestParam UUID operationVehicleId,
            Authentication authentication) {
        return ApiResponse.success(
                "Actual headcount retrieved",
                actualHeadcountService.view(
                        actorId(authentication), tourId, planItemId, operationVehicleId));
    }

    @Operation(summary = "Submit actual headcount with signed confirmation photo")
    @PostMapping(value = "/attendance/active-tours/{tourId}/actual-headcount",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<ActualHeadcountSubmitResponse> submitActualHeadcount(
            @PathVariable UUID tourId,
            @RequestParam UUID planItemId,
            @RequestParam UUID operationVehicleId,
            @RequestParam int studentCount,
            @RequestParam int teacherCount,
            @RequestParam int parentCount,
            @RequestPart("photo") MultipartFile photo,
            Authentication authentication) {
        return ApiResponse.success(
                "Actual headcount submitted",
                actualHeadcountService.submit(
                        actorId(authentication),
                        tourId,
                        planItemId,
                        operationVehicleId,
                        studentCount,
                        teacherCount,
                        parentCount,
                        photo));
    }

    @Operation(summary = "List attendance sessions for an active attendance tour")
    @GetMapping("/attendance/active-tours/{tourId}/sessions")
    public ApiResponse<List<ActiveAttendanceSessionResponse>> listActiveTourSessions(
            @PathVariable UUID tourId,
            Authentication authentication) {
        return ApiResponse.success(
                "Active tour attendance sessions retrieved",
                attendanceSessionService.listActiveTourSessions(actorId(authentication), tourId));
    }

    @Operation(summary = "Get student attendance history grouped by tour activity")
    @GetMapping("/attendance/active-tours/{tourId}/history")
    public ApiResponse<TourAttendanceHistoryResponse> getTourAttendanceHistory(
            @PathVariable UUID tourId,
            @RequestParam(required = false) UUID planItemId,
            @RequestParam(required = false) UUID checkpointId,
            Authentication authentication) {
        return ApiResponse.success(
                "Tour attendance history retrieved",
                attendanceSessionService.getTourAttendanceHistory(
                        actorId(authentication), tourId, planItemId, checkpointId));
    }

    @Operation(summary = "Start a checkpoint attendance session")
    @PostMapping("/attendance/sessions/start")
    public ApiResponse<StartAttendanceSessionResponse> startSession(
            @Valid @RequestBody StartAttendanceSessionRequest request,
            Authentication authentication) {
        return ApiResponse.success(
                "Attendance session started",
                attendanceSessionService.startSession(actorId(authentication), request));
    }

    @Operation(summary = "Review attendance session results")
    @GetMapping("/attendance/sessions/{sessionId}/results")
    public ApiResponse<AttendanceSessionResultsResponse> getResults(@PathVariable UUID sessionId) {
        return ApiResponse.success("Attendance results retrieved", attendanceSessionService.getResults(sessionId));
    }

    @Operation(summary = "Override one attendance record manually")
    @PutMapping("/attendance/sessions/{sessionId}/records/{rosterStudentId}/override")
    public ApiResponse<AttendanceRecordResponse> overrideRecord(
            @PathVariable UUID sessionId,
            @PathVariable UUID rosterStudentId,
            @Valid @RequestBody OverrideAttendanceRecordRequest request,
            Authentication authentication) {
        return ApiResponse.success(
                "Attendance record overridden",
                attendanceSessionService.overrideRecord(actorId(authentication), sessionId, rosterStudentId, request));
    }

    @Operation(summary = "Close an attendance session")
    @PostMapping("/attendance/sessions/{sessionId}/close")
    public ApiResponse<CloseAttendanceSessionResponse> closeSession(
            @PathVariable UUID sessionId,
            Authentication authentication) {
        return ApiResponse.success(
                "Attendance session closed",
                attendanceSessionService.closeSession(actorId(authentication), sessionId));
    }

    private UUID actorId(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }

    private Map<String, Boolean> parseChecksJson(String checks) {
        try {
            return objectMapper.readValue(checks, new TypeReference<>() {});
        } catch (Exception ex) {
            throw new AppException(
                    "VEHICLE_INSPECTION_CHECKS_INVALID",
                    "Checklist không hợp lệ.",
                    HttpStatus.BAD_REQUEST);
        }
    }
}
