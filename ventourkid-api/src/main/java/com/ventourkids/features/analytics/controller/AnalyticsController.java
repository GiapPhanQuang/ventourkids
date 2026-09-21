package com.ventourkids.features.analytics.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.analytics.dto.AnalyticsOverviewResponse;
import com.ventourkids.features.analytics.dto.FeedbackAnalyticsResponse;
import com.ventourkids.features.analytics.dto.MonthlyRevenueResponse;
import com.ventourkids.features.analytics.dto.RevenueDrilldownResponse;
import com.ventourkids.features.analytics.dto.TourManagerDailyOpsResponse;
import com.ventourkids.features.analytics.dto.TourPackageStatsResponse;
import com.ventourkids.features.analytics.dto.TourStatusAnalyticsResponse;
import com.ventourkids.features.analytics.service.AnalyticsAudience;
import com.ventourkids.features.analytics.service.AnalyticsScope;
import com.ventourkids.features.analytics.service.AnalyticsService;
import com.ventourkids.features.booking.controller.BookingActor;
import com.ventourkids.features.booking.controller.BookingActorResolver;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/analytics")
@Tag(name = "Analytics", description = "Role-scoped analytics for Sales vs Tour Manager")
public class AnalyticsController {

    private final AnalyticsService analyticsService;
    private final BookingActorResolver actorResolver;

    public AnalyticsController(AnalyticsService analyticsService, BookingActorResolver actorResolver) {
        this.analyticsService = analyticsService;
        this.actorResolver = actorResolver;
    }

    @GetMapping("/overview")
    @PreAuthorize("hasAnyAuthority('CONTRACT_MANAGE', 'BOOKING_VIEW', 'OPERATIONPLAN_VIEW', 'OPERATIONPLAN_APPROVE')")
    @Operation(summary = "KPI overview (audience=sales|tour_manager)")
    public ResponseEntity<ApiResponse<AnalyticsOverviewResponse>> overview(
            Authentication authentication,
            @RequestParam String audience,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        AnalyticsScope scope = resolveScope(authentication, audience);
        return ResponseEntity.ok(ApiResponse.success("Analytics overview", analyticsService.overview(from, to, scope)));
    }

    @GetMapping("/revenue/monthly")
    @PreAuthorize("hasAnyAuthority('CONTRACT_MANAGE', 'BOOKING_VIEW', 'OPERATIONPLAN_VIEW', 'OPERATIONPLAN_APPROVE')")
    @Operation(summary = "Recognized revenue by month (Sales: finalize date; TM: tour date)")
    public ResponseEntity<ApiResponse<MonthlyRevenueResponse>> monthlyRevenue(
            Authentication authentication,
            @RequestParam(defaultValue = "sales") String audience,
            @RequestParam(required = false) Integer year) {
        AnalyticsScope scope = resolveScope(authentication, audience);
        int y = year != null ? year : LocalDate.now(AnalyticsService.VN_ZONE).getYear();
        return ResponseEntity.ok(ApiResponse.success("Monthly revenue", analyticsService.monthlyRevenue(y, scope)));
    }

    @GetMapping("/revenue/monthly/detail")
    @PreAuthorize("hasAnyAuthority('CONTRACT_MANAGE', 'BOOKING_VIEW', 'OPERATIONPLAN_VIEW', 'OPERATIONPLAN_APPROVE')")
    @Operation(summary = "Revenue month drill-down (Sales: finalize date; TM: tour date)")
    public ResponseEntity<ApiResponse<RevenueDrilldownResponse>> revenueDetail(
            Authentication authentication,
            @RequestParam(defaultValue = "sales") String audience,
            @RequestParam int year,
            @RequestParam int month) {
        AnalyticsScope scope = resolveScope(authentication, audience);
        return ResponseEntity.ok(ApiResponse.success(
                "Monthly revenue detail", analyticsService.revenueDrilldown(year, month, scope)));
    }

    @GetMapping("/tour-status")
    @PreAuthorize("hasAnyAuthority('CONTRACT_MANAGE', 'BOOKING_VIEW', 'OPERATIONPLAN_VIEW', 'OPERATIONPLAN_APPROVE')")
    @Operation(summary = "Sales: booking statuses; TM: operation-plan statuses")
    public ResponseEntity<ApiResponse<TourStatusAnalyticsResponse>> tourStatus(
            Authentication authentication,
            @RequestParam String audience,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        AnalyticsScope scope = resolveScope(authentication, audience);
        return ResponseEntity.ok(ApiResponse.success(
                "Tour status analytics", analyticsService.tourStatus(from, to, scope)));
    }

    @GetMapping("/tour-packages")
    @PreAuthorize("hasAnyAuthority('CONTRACT_MANAGE', 'BOOKING_VIEW', 'OPERATIONPLAN_VIEW', 'OPERATIONPLAN_APPROVE')")
    @Operation(summary = "Package popularity (Sales: own portfolio; TM: org-wide + ratings)")
    public ResponseEntity<ApiResponse<TourPackageStatsResponse>> tourPackages(
            Authentication authentication,
            @RequestParam String audience,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false, defaultValue = "20") int limit) {
        AnalyticsScope scope = resolveScope(authentication, audience);
        return ResponseEntity.ok(ApiResponse.success(
                "Tour package stats", analyticsService.tourPackages(from, to, limit, scope)));
    }

    @GetMapping("/feedback")
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_VIEW', 'OPERATIONPLAN_APPROVE')")
    @Operation(summary = "Tour Manager-only: post-tour feedback analytics")
    public ResponseEntity<ApiResponse<FeedbackAnalyticsResponse>> feedback(
            Authentication authentication,
            @RequestParam(defaultValue = "tour_manager") String audience,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) UUID tourPackageId) {
        AnalyticsScope scope = resolveScope(authentication, audience);
        return ResponseEntity.ok(ApiResponse.success(
                "Feedback analytics", analyticsService.feedback(from, to, tourPackageId, scope)));
    }

    @GetMapping("/tour-manager/daily-ops")
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_VIEW', 'OPERATIONPLAN_APPROVE')")
    @Operation(summary = "Tour Manager dashboard: action required, SLA, 7-day load, quality")
    public ResponseEntity<ApiResponse<TourManagerDailyOpsResponse>> tourManagerDailyOps(
            Authentication authentication,
            @RequestParam(defaultValue = "tour_manager") String audience,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        AnalyticsScope scope = resolveScope(authentication, audience);
        return ResponseEntity.ok(ApiResponse.success(
                "Tour manager daily ops", analyticsService.tourManagerDailyOps(from, to, scope)));
    }

    private AnalyticsScope resolveScope(Authentication authentication, String audienceParam) {
        AnalyticsAudience requested;
        try {
            requested = AnalyticsAudience.fromParam(audienceParam);
        } catch (IllegalArgumentException ex) {
            throw new AppException("ANALYTICS_BAD_AUDIENCE", ex.getMessage(), HttpStatus.BAD_REQUEST);
        }
        if (requested == null) {
            throw new AppException("ANALYTICS_BAD_AUDIENCE", "audience is required (sales|tour_manager)",
                    HttpStatus.BAD_REQUEST);
        }

        BookingActor actor = actorResolver.resolve(authentication);
        boolean isSalesStaff = actor.roles().contains("SALES_STAFF");
        boolean isTourManager = actor.roles().contains("TOUR_MANAGER");
        boolean isAdmin = actor.roles().contains("ADMIN");
        boolean isTourOperator = actor.roles().contains("TOUR_OPERATOR_STAFF");

        // Analytics is only for Sales Staff / Tour Manager (not Admin or Operator).
        if (isAdmin || (isTourOperator && !isTourManager && !isSalesStaff)) {
            throw new AppException("ANALYTICS_SCOPE_DENIED",
                    "This role cannot open analytics", HttpStatus.FORBIDDEN);
        }

        // Pure Sales Staff cannot open TM analytics (and vice versa).
        if (isSalesStaff && !isTourManager && requested == AnalyticsAudience.TOUR_MANAGER) {
            throw new AppException("ANALYTICS_SCOPE_DENIED",
                    "Sales Staff cannot open Tour Manager analytics", HttpStatus.FORBIDDEN);
        }
        if (isTourManager && !isSalesStaff && requested == AnalyticsAudience.SALES) {
            throw new AppException("ANALYTICS_SCOPE_DENIED",
                    "Tour Manager cannot open Sales analytics", HttpStatus.FORBIDDEN);
        }

        if (requested == AnalyticsAudience.SALES) {
            if (!isSalesStaff) {
                throw new AppException("ANALYTICS_SCOPE_DENIED",
                        "Only Sales Staff can open Sales analytics", HttpStatus.FORBIDDEN);
            }
            return AnalyticsScope.sales(actor.profileId());
        }
        if (!isTourManager) {
            throw new AppException("ANALYTICS_SCOPE_DENIED",
                    "Only Tour Manager can open Tour Manager analytics", HttpStatus.FORBIDDEN);
        }
        return AnalyticsScope.tourManager();
    }
}
