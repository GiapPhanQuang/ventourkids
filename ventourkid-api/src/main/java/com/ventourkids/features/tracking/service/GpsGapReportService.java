package com.ventourkids.features.tracking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.entity.TourGuideProfile;
import com.ventourkids.features.identity.repository.TourGuideProfileRepository;
import com.ventourkids.features.tracking.dto.GpsGapReportRequest;
import com.ventourkids.features.tracking.entity.TrackingAlert;
import com.ventourkids.management.operationplan.entity.OperationVehicle;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.UUID;

@Service
public class GpsGapReportService {

    private final TourGuideProfileRepository tourGuideProfileRepository;
    private final OperationVehicleRepository operationVehicleRepository;
    private final TrackingAlertService trackingAlertService;

    public GpsGapReportService(
            TourGuideProfileRepository tourGuideProfileRepository,
            OperationVehicleRepository operationVehicleRepository,
            TrackingAlertService trackingAlertService) {
        this.tourGuideProfileRepository = tourGuideProfileRepository;
        this.operationVehicleRepository = operationVehicleRepository;
        this.trackingAlertService = trackingAlertService;
    }

    @Transactional
    public TrackingAlert report(UUID operationPlanId, UUID actorAccountId, GpsGapReportRequest request) {
        if (actorAccountId == null) {
            throw new AppException("UNAUTHORIZED", "User must be authenticated", HttpStatus.UNAUTHORIZED);
        }
        TourGuideProfile guide = tourGuideProfileRepository.findByAccount_Id(actorAccountId)
                .orElseThrow(() -> new AppException("TELEMETRY_FORBIDDEN",
                        "Only an assigned tour guide can report a GPS gap", HttpStatus.FORBIDDEN));
        OperationVehicle vehicle = operationVehicleRepository
                .findByOperationPlanIdAndTourGuideProfileId(operationPlanId, guide.getId())
                .orElseThrow(() -> new AppException("TELEMETRY_FORBIDDEN",
                        "Tour guide is not assigned to a vehicle on this operation plan",
                        HttpStatus.FORBIDDEN));

        String guideName = GpsSignalWatchService.displayGuideName(
                guide.getAccount() != null ? guide.getAccount().getFullName() : null);
        String vehicleLabel = GpsSignalWatchService.displayVehicleLabel(
                vehicle.getPlateNumber(), vehicle.getExternalLabel(), vehicle.getVehicleType());
        String reason = request.reason().trim();
        String action = StringUtils.hasText(request.action()) ? request.action().trim() : "thao tác lịch trình";

        return trackingAlertService.raiseOrRefresh(
                operationPlanId,
                guide.getId(),
                TrackingAlertService.TYPE_GPS_GAP_OVERRIDE,
                "WARNING",
                GpsSignalWatchService.gapOverrideTitle(guideName, vehicleLabel),
                GpsSignalWatchService.gapOverrideMessage(guideName, vehicleLabel, action, reason));
    }
}
