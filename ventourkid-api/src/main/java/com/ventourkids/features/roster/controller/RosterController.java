package com.ventourkids.features.roster.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.roster.dto.AccompanyingAdultResponse;
import com.ventourkids.features.roster.dto.AddPlanGuideRequest;
import com.ventourkids.features.roster.dto.BookingOperationPlanRefResponse;
import com.ventourkids.features.roster.dto.CreateAccompanyingRequest;
import com.ventourkids.features.roster.dto.RosterImportScope;
import com.ventourkids.features.roster.dto.RosterReImportMode;
import com.ventourkids.features.roster.dto.RosterImportRequest;
import com.ventourkids.features.roster.dto.RosterImportResponse;
import com.ventourkids.features.roster.dto.RosterStudentPageResponse;
import com.ventourkids.features.roster.dto.RosterStudentNoteResponse;
import com.ventourkids.features.roster.dto.RosterStudentMedicalResponse;
import com.ventourkids.features.roster.dto.RosterStudentResponse;
import com.ventourkids.features.roster.dto.UpsertRosterMedicalRequest;
import com.ventourkids.features.roster.dto.UpsertRosterStudentRequest;
import com.ventourkids.features.roster.service.RosterStudentCommandService;
import com.ventourkids.features.roster.service.RosterStudentMedicalService;
import com.ventourkids.features.roster.service.RosterTemplateDownloadService;
import org.springframework.web.bind.annotation.PutMapping;
import com.ventourkids.features.roster.entity.AccompanyingRosterStatus;
import com.ventourkids.features.roster.entity.BookingRosterAccompanying;
import com.ventourkids.features.roster.entity.RosterStatus;
import com.ventourkids.features.roster.service.AccompanyingQueryService;
import com.ventourkids.features.roster.service.BookingRosterAccompanyingService;
import com.ventourkids.features.roster.service.RosterAuthorizationService;
import com.ventourkids.features.roster.service.RosterImportException;
import com.ventourkids.features.roster.service.RosterImportService;
import com.ventourkids.features.roster.service.RosterStudentQueryService;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * REST API for importing student rosters into a booking.
 */
@RestController
@RequestMapping("/api/v1/bookings/{bookingId}/rosters")
public class RosterController {
    private final RosterImportService rosterImportService;
    private final RosterStudentQueryService rosterStudentQueryService;
    private final RosterStudentCommandService rosterStudentCommandService;
    private final AccompanyingQueryService accompanyingQueryService;
    private final BookingRosterAccompanyingService accompanyingService;
    private final RosterAuthorizationService authorizationService;
    private final BookingRepository bookingRepository;
    private final OperationPlanRepository operationPlanRepository;
    private final RosterStudentMedicalService medicalService;
    private final RosterTemplateDownloadService templateDownloadService;

    /**
     * Creates a roster controller.
     */
    public RosterController(RosterImportService rosterImportService,
                            RosterStudentQueryService rosterStudentQueryService,
                            RosterStudentCommandService rosterStudentCommandService,
                            AccompanyingQueryService accompanyingQueryService,
                            BookingRosterAccompanyingService accompanyingService,
                            RosterAuthorizationService authorizationService,
                            BookingRepository bookingRepository,
                            OperationPlanRepository operationPlanRepository,
                            RosterStudentMedicalService medicalService,
                            RosterTemplateDownloadService templateDownloadService) {
        this.rosterImportService = rosterImportService;
        this.rosterStudentQueryService = rosterStudentQueryService;
        this.rosterStudentCommandService = rosterStudentCommandService;
        this.accompanyingQueryService = accompanyingQueryService;
        this.accompanyingService = accompanyingService;
        this.authorizationService = authorizationService;
        this.bookingRepository = bookingRepository;
        this.operationPlanRepository = operationPlanRepository;
        this.medicalService = medicalService;
        this.templateDownloadService = templateDownloadService;
    }

    /**
     * Imports a roster file into a booking.
     *
     * @param bookingId    booking identifier
     * @param schoolId     school identifier
     * @param academicYear academic year label
     * @param file         roster file
     * @param authentication current authentication
     * @return import result response
     */
    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<RosterImportResponse>> importRoster(
            @PathVariable UUID bookingId,
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "replaceAll", defaultValue = "false") boolean replaceAll,
            @RequestParam(value = "importScope", defaultValue = "STUDENTS") RosterImportScope importScope,
            Authentication authentication) {
        Authentication currentAuthentication = resolveAuthentication(authentication);
        if (currentAuthentication == null || !currentAuthentication.isAuthenticated()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new ApiResponse<>(
                    false, "Authentication is required", null, Instant.now()));
        }
        if (!authorizationService.canImportRoster(currentAuthentication)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(new ApiResponse<>(
                    false, "School roster import is not allowed", null, Instant.now()));
        }
        try {
            RosterImportResponse response = rosterImportService.startAsyncImport(new RosterImportRequest(
                    bookingId, actorId(currentAuthentication), authorities(currentAuthentication), file,
                    replaceAll ? RosterReImportMode.REPLACE : RosterReImportMode.SKIP_EXISTING,
                    importScope));
            return ResponseEntity.status(HttpStatus.ACCEPTED).body(ApiResponse.success("Roster import started", response));
        } catch (RosterImportException exception) {
            return ResponseEntity.status(exception.getStatus()).body(new ApiResponse<>(
                    false, exception.getMessage(), exception.getResponse(), Instant.now()));
        }
    }

    @GetMapping("/imports/{batchId}")
    public ResponseEntity<ApiResponse<RosterImportResponse>> getImportStatus(
            @PathVariable UUID bookingId,
            @PathVariable UUID batchId,
            Authentication authentication) {
        Authentication currentAuthentication = resolveAuthentication(authentication);
        if (currentAuthentication == null || !currentAuthentication.isAuthenticated()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new ApiResponse<>(
                    false, "Authentication is required", null, Instant.now()));
        }
        Booking booking = bookingRepository.findById(bookingId).orElse(null);
        if (booking == null || !authorizationService.canImportRosterForBooking(
                actorId(currentAuthentication), authorities(currentAuthentication), booking)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(new ApiResponse<>(
                    false, "Booking roster is not available", null, Instant.now()));
        }
        return ResponseEntity.ok(ApiResponse.success("Roster import status retrieved",
                rosterImportService.getImportStatus(bookingId, batchId)));
    }

    @GetMapping("/students")
    public ResponseEntity<ApiResponse<RosterStudentPageResponse>> listStudents(
            @PathVariable UUID bookingId,
            @RequestParam(value = "status", defaultValue = "ACTIVE") RosterStatus status,
            @RequestParam(value = "className", required = false) String className,
            @RequestParam(value = "query", required = false) String query,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "50") int size,
            Authentication authentication) {
        Authentication currentAuthentication = resolveAuthentication(authentication);
        if (currentAuthentication == null || !currentAuthentication.isAuthenticated()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new ApiResponse<>(
                    false, "Authentication is required", null, Instant.now()));
        }
        Booking booking = bookingRepository.findById(bookingId).orElse(null);
        if (booking == null || !authorizationService.canImportRosterForBooking(
                actorId(currentAuthentication), authorities(currentAuthentication), booking)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(new ApiResponse<>(
                    false, "Booking roster is not available", null, Instant.now()));
        }
        return ResponseEntity.ok(ApiResponse.success("Roster students retrieved",
                rosterStudentQueryService.list(bookingId, status, className, query, page, size)));
    }

    /**
     * Students with special notes (decrypted notes only for flagged rows).
     * Must be declared before {@code /students/{studentId}} to avoid path capture.
     */
    @GetMapping("/students/notes")
    public ResponseEntity<ApiResponse<List<RosterStudentNoteResponse>>> listStudentNotes(
            @PathVariable UUID bookingId,
            Authentication authentication) {
        Authentication currentAuthentication = resolveAuthentication(authentication);
        if (currentAuthentication == null || !currentAuthentication.isAuthenticated()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new ApiResponse<>(
                    false, "Authentication is required", null, Instant.now()));
        }
        Booking booking = bookingRepository.findById(bookingId).orElse(null);
        if (booking == null || !authorizationService.canImportRosterForBooking(
                actorId(currentAuthentication), authorities(currentAuthentication), booking)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(new ApiResponse<>(
                    false, "Booking roster is not available", null, Instant.now()));
        }
        return ResponseEntity.ok(ApiResponse.success("Roster student notes retrieved",
                rosterStudentQueryService.listSpecialNotes(bookingId)));
    }

    /**
     * Structured medical / food-allergy flags + free-text notes for opplan health tab.
     * Must be declared before {@code /students/{studentId}}.
     */
    @GetMapping("/students/medical")
    public ResponseEntity<ApiResponse<List<RosterStudentMedicalResponse>>> listStudentMedical(
            @PathVariable UUID bookingId,
            Authentication authentication) {
        Authentication currentAuthentication = resolveAuthentication(authentication);
        if (currentAuthentication == null || !currentAuthentication.isAuthenticated()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new ApiResponse<>(
                    false, "Authentication is required", null, Instant.now()));
        }
        Booking booking = bookingRepository.findById(bookingId).orElse(null);
        if (booking == null || !authorizationService.canImportRosterForBooking(
                actorId(currentAuthentication), authorities(currentAuthentication), booking)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(new ApiResponse<>(
                    false, "Booking roster is not available", null, Instant.now()));
        }
        return ResponseEntity.ok(ApiResponse.success("Roster student medical flags",
                medicalService.listHealthFlags(bookingId)));
    }

    @PutMapping("/students/{studentId}/medical")
    public ResponseEntity<ApiResponse<RosterStudentMedicalResponse>> upsertStudentMedical(
            @PathVariable UUID bookingId,
            @PathVariable UUID studentId,
            @Valid @RequestBody UpsertRosterMedicalRequest request,
            Authentication authentication) {
        Authentication currentAuthentication = resolveAuthentication(authentication);
        if (currentAuthentication == null || !currentAuthentication.isAuthenticated()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new ApiResponse<>(
                    false, "Authentication is required", null, Instant.now()));
        }
        Booking booking = bookingRepository.findById(bookingId).orElse(null);
        if (booking == null || !authorizationService.canImportRosterForBooking(
                actorId(currentAuthentication), authorities(currentAuthentication), booking)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(new ApiResponse<>(
                    false, "Booking roster is not available", null, Instant.now()));
        }
        return ResponseEntity.ok(ApiResponse.success("Roster student medical updated",
                medicalService.upsert(studentId, request, actorId(currentAuthentication))));
    }

    /**
     * Decrypts and returns one student for the detail modal. Prefer this over list PII.
     */
    @GetMapping("/students/{studentId}")
    public ResponseEntity<ApiResponse<RosterStudentResponse>> getStudentDetail(
            @PathVariable UUID bookingId,
            @PathVariable UUID studentId,
            Authentication authentication) {
        Authentication currentAuthentication = resolveAuthentication(authentication);
        if (currentAuthentication == null || !currentAuthentication.isAuthenticated()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new ApiResponse<>(
                    false, "Authentication is required", null, Instant.now()));
        }
        Booking booking = bookingRepository.findById(bookingId).orElse(null);
        if (booking == null || !authorizationService.canImportRosterForBooking(
                actorId(currentAuthentication), authorities(currentAuthentication), booking)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(new ApiResponse<>(
                    false, "Booking roster is not available", null, Instant.now()));
        }
        return ResponseEntity.ok(ApiResponse.success("Roster student retrieved",
                rosterStudentQueryService.getDetail(bookingId, studentId)));
    }

    /**
     * Returns the operation plan id for a booking (roster-authorized).
     * Used by invite UI for roles that have ROSTER_VIEW but not OPERATIONPLAN_VIEW
     * (e.g. SCHOOL_REPRESENTATIVE).
     */
    @GetMapping("/operation-plan")
    public ResponseEntity<ApiResponse<BookingOperationPlanRefResponse>> getOperationPlanRef(
            @PathVariable UUID bookingId,
            Authentication authentication) {
        Authentication currentAuthentication = resolveAuthentication(authentication);
        if (currentAuthentication == null || !currentAuthentication.isAuthenticated()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new ApiResponse<>(
                    false, "Authentication is required", null, Instant.now()));
        }
        Booking booking = bookingRepository.findById(bookingId).orElse(null);
        if (booking == null || !authorizationService.canImportRosterForBooking(
                actorId(currentAuthentication), authorities(currentAuthentication), booking)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(new ApiResponse<>(
                    false, "Booking roster is not available", null, Instant.now()));
        }
        return operationPlanRepository.findByBookingId(bookingId)
                .map(plan -> ResponseEntity.ok(ApiResponse.success(
                        "Operation plan reference",
                        new BookingOperationPlanRefResponse(plan.getId(), plan.getRosterLockedAt()))))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND).body(new ApiResponse<>(
                        false, "Operation plan not found for booking", null, Instant.now())));
    }

    /**
     * Excel template for school/operator roster import (Vietnamese headers + example rows).
     */
    @GetMapping("/template")
    public ResponseEntity<byte[]> downloadTemplate(
            @PathVariable UUID bookingId,
            Authentication authentication) {
        Authentication currentAuthentication = resolveAuthentication(authentication);
        if (currentAuthentication == null || !currentAuthentication.isAuthenticated()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        Booking booking = bookingRepository.findById(bookingId).orElse(null);
        if (booking == null || !authorizationService.canImportRosterForBooking(
                actorId(currentAuthentication), authorities(currentAuthentication), booking)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        byte[] bytes = templateDownloadService.buildStudentRosterTemplate();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"ventourkids-roster-template-v3.xlsx\"")
                .header(HttpHeaders.CACHE_CONTROL, "no-store, no-cache, must-revalidate")
                .header(HttpHeaders.PRAGMA, "no-cache")
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(bytes);
    }

    @PostMapping("/students")
    public ResponseEntity<ApiResponse<RosterStudentResponse>> createStudent(
            @PathVariable UUID bookingId,
            @Valid @RequestBody UpsertRosterStudentRequest request,
            Authentication authentication) {
        Authentication currentAuthentication = resolveAuthentication(authentication);
        if (currentAuthentication == null || !currentAuthentication.isAuthenticated()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new ApiResponse<>(
                    false, "Authentication is required", null, Instant.now()));
        }
        Booking booking = bookingRepository.findById(bookingId).orElse(null);
        if (booking == null || !authorizationService.canImportRosterForBooking(
                actorId(currentAuthentication), authorities(currentAuthentication), booking)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(new ApiResponse<>(
                    false, "Booking roster is not available", null, Instant.now()));
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(
                "Roster student created",
                rosterStudentCommandService.create(bookingId, request, actorId(currentAuthentication))));
    }

    @PutMapping("/students/{studentId}")
    public ResponseEntity<ApiResponse<RosterStudentResponse>> updateStudent(
            @PathVariable UUID bookingId,
            @PathVariable UUID studentId,
            @Valid @RequestBody UpsertRosterStudentRequest request,
            Authentication authentication) {
        Authentication currentAuthentication = resolveAuthentication(authentication);
        if (currentAuthentication == null || !currentAuthentication.isAuthenticated()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new ApiResponse<>(
                    false, "Authentication is required", null, Instant.now()));
        }
        Booking booking = bookingRepository.findById(bookingId).orElse(null);
        if (booking == null || !authorizationService.canImportRosterForBooking(
                actorId(currentAuthentication), authorities(currentAuthentication), booking)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(new ApiResponse<>(
                    false, "Booking roster is not available", null, Instant.now()));
        }
        return ResponseEntity.ok(ApiResponse.success(
                "Roster student updated",
                rosterStudentCommandService.update(bookingId, studentId, request)));
    }

    @DeleteMapping("/students/{studentId}")
    public ResponseEntity<ApiResponse<Void>> deleteStudent(
            @PathVariable UUID bookingId,
            @PathVariable UUID studentId,
            Authentication authentication) {
        Authentication currentAuthentication = resolveAuthentication(authentication);
        if (currentAuthentication == null || !currentAuthentication.isAuthenticated()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new ApiResponse<>(
                    false, "Authentication is required", null, Instant.now()));
        }
        Booking booking = bookingRepository.findById(bookingId).orElse(null);
        if (booking == null || !authorizationService.canImportRosterForBooking(
                actorId(currentAuthentication), authorities(currentAuthentication), booking)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(new ApiResponse<>(
                    false, "Booking roster is not available", null, Instant.now()));
        }
        rosterStudentCommandService.softDelete(bookingId, studentId);
        return ResponseEntity.ok(ApiResponse.success("Roster student removed", null));
    }

    @GetMapping("/accompanying")
    public ResponseEntity<ApiResponse<List<AccompanyingAdultResponse>>> listAccompanying(
            @PathVariable UUID bookingId,
            @RequestParam(value = "status", defaultValue = "ACTIVE") AccompanyingRosterStatus status,
            @RequestParam(value = "query", required = false) String query,
            Authentication authentication) {
        Authentication currentAuthentication = resolveAuthentication(authentication);
        if (currentAuthentication == null || !currentAuthentication.isAuthenticated()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new ApiResponse<>(
                    false, "Authentication is required", null, Instant.now()));
        }
        Booking booking = bookingRepository.findById(bookingId).orElse(null);
        if (booking == null || !authorizationService.canImportRosterForBooking(
                actorId(currentAuthentication), authorities(currentAuthentication), booking)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(new ApiResponse<>(
                    false, "Booking roster is not available", null, Instant.now()));
        }
        return ResponseEntity.ok(ApiResponse.success("Roster accompanying adults retrieved",
                accompanyingQueryService.list(bookingId, status, query)));
    }

    /**
     * Thêm tay 1 người lớn đi kèm (không qua Excel) — vd HDV không thuộc biên chế công ty mà
     * operator cần thêm/bớt linh động ngay trong Operation Plan (2026-07-24).
     */
    @PostMapping("/accompanying")
    public ResponseEntity<ApiResponse<AccompanyingAdultResponse>> createAccompanying(
            @PathVariable UUID bookingId,
            @Valid @RequestBody CreateAccompanyingRequest req,
            Authentication authentication) {
        Authentication currentAuthentication = resolveAuthentication(authentication);
        if (currentAuthentication == null || !currentAuthentication.isAuthenticated()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new ApiResponse<>(
                    false, "Authentication is required", null, Instant.now()));
        }
        Booking booking = bookingRepository.findById(bookingId).orElse(null);
        if (booking == null || !authorizationService.canImportRosterForBooking(
                actorId(currentAuthentication), authorities(currentAuthentication), booking)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(new ApiResponse<>(
                    false, "Booking roster is not available", null, Instant.now()));
        }
        OperationPlan plan = editableRosterPlan(bookingId);
        BookingRosterAccompanying created = accompanyingService.createManual(plan, booking.getSchoolId(),
                booking.getDesiredTourDate(), req.getParticipantRole(), req.getFullName(), req.getPhone(),
                req.getEmail(), req.getAssignedClassName(), req.getOperationVehicleId());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Accompanying adult added",
                accompanyingQueryService.toResponse(created)));
    }

    @PutMapping("/accompanying/{accompanyingId}")
    public ResponseEntity<ApiResponse<AccompanyingAdultResponse>> updateAccompanying(
            @PathVariable UUID bookingId,
            @PathVariable UUID accompanyingId,
            @Valid @RequestBody CreateAccompanyingRequest req,
            Authentication authentication) {
        Authentication currentAuthentication = resolveAuthentication(authentication);
        if (currentAuthentication == null || !currentAuthentication.isAuthenticated()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new ApiResponse<>(
                    false, "Authentication is required", null, Instant.now()));
        }
        Booking booking = bookingRepository.findById(bookingId).orElse(null);
        if (booking == null || !authorizationService.canImportRosterForBooking(
                actorId(currentAuthentication), authorities(currentAuthentication), booking)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(new ApiResponse<>(
                    false, "Booking roster is not available", null, Instant.now()));
        }
        OperationPlan plan = editableRosterPlan(bookingId);
        BookingRosterAccompanying updated = accompanyingService.updateManual(plan.getId(), accompanyingId,
                req.getParticipantRole(), req.getFullName(), req.getPhone(), req.getEmail(),
                req.getAssignedClassName(), req.getOperationVehicleId());
        return ResponseEntity.ok(ApiResponse.success("Accompanying adult updated",
                accompanyingQueryService.toResponse(updated)));
    }

    /**
     * Thêm 1 HDV vào plan (GuideAssignmentTab) — chọn HDV có sẵn trong danh mục (registryGuideId)
     * hoặc khai tên+SĐT cho HDV mới; backend tự liên kết/tạo Account theo SĐT (2026-07-24).
     */
    @PostMapping("/accompanying/guide")
    public ResponseEntity<ApiResponse<AccompanyingAdultResponse>> addPlanGuide(
            @PathVariable UUID bookingId,
            @RequestBody AddPlanGuideRequest req,
            Authentication authentication) {
        Authentication currentAuthentication = resolveAuthentication(authentication);
        if (currentAuthentication == null || !currentAuthentication.isAuthenticated()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new ApiResponse<>(
                    false, "Authentication is required", null, Instant.now()));
        }
        Booking booking = bookingRepository.findById(bookingId).orElse(null);
        if (booking == null || !authorizationService.canImportRosterForBooking(
                actorId(currentAuthentication), authorities(currentAuthentication), booking)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(new ApiResponse<>(
                    false, "Booking roster is not available", null, Instant.now()));
        }
        OperationPlan plan = operationPlanRepository.findByBookingId(bookingId)
                .orElseThrow(() -> new AppException("OPPLAN_NOT_FOUND",
                        "Operation plan not found for booking", HttpStatus.NOT_FOUND));
        BookingRosterAccompanying created = accompanyingService.addGuideToPlan(plan, booking.getSchoolId(),
                booking.getDesiredTourDate(), req, actorId(currentAuthentication));
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Guide added to plan",
                accompanyingQueryService.toResponse(created)));
    }

    @DeleteMapping("/accompanying/{accompanyingId}")
    public ResponseEntity<ApiResponse<Void>> deleteAccompanying(
            @PathVariable UUID bookingId,
            @PathVariable UUID accompanyingId,
            Authentication authentication) {
        Authentication currentAuthentication = resolveAuthentication(authentication);
        if (currentAuthentication == null || !currentAuthentication.isAuthenticated()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new ApiResponse<>(
                    false, "Authentication is required", null, Instant.now()));
        }
        Booking booking = bookingRepository.findById(bookingId).orElse(null);
        if (booking == null || !authorizationService.canImportRosterForBooking(
                actorId(currentAuthentication), authorities(currentAuthentication), booking)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(new ApiResponse<>(
                    false, "Booking roster is not available", null, Instant.now()));
        }
        OperationPlan plan = operationPlanRepository.findByBookingId(bookingId)
                .orElseThrow(() -> new AppException("OPPLAN_NOT_FOUND",
                        "Operation plan not found for booking", HttpStatus.NOT_FOUND));
        accompanyingService.removeFromPlan(plan, accompanyingId, Instant.now());
        return ResponseEntity.ok(ApiResponse.success("Accompanying adult removed", null));
    }

    private OperationPlan editableRosterPlan(UUID bookingId) {
        OperationPlan plan = operationPlanRepository.findByBookingId(bookingId)
                .orElseThrow(() -> new AppException("OPPLAN_NOT_FOUND",
                        "Operation plan not found for booking", HttpStatus.NOT_FOUND));
        if (plan.getRosterLockedAt() != null) {
            throw new AppException("ROSTER_LOCKED",
                    "Roster has been locked and can no longer be changed", HttpStatus.CONFLICT);
        }
        return plan;
    }

    private Authentication resolveAuthentication(Authentication authentication) {
        if (authentication != null) {
            return authentication;
        }
        return SecurityContextHolder.getContext().getAuthentication();
    }

    private UUID actorId(Authentication authentication) {
        try {
            return UUID.fromString(authentication.getName());
        } catch (Exception exception) {
            return null;
        }
    }

    private Set<String> authorities(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .map(authority -> authority.getAuthority())
                .collect(Collectors.toSet());
    }
}
