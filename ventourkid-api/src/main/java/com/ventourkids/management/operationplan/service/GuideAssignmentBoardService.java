package com.ventourkids.management.operationplan.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.roster.dto.AccompanyingAdultResponse;
import com.ventourkids.features.roster.entity.AccompanyingParticipantRole;
import com.ventourkids.features.roster.entity.AccompanyingRosterStatus;
import com.ventourkids.features.roster.entity.BookingRosterAccompanying;
import com.ventourkids.features.roster.repository.BookingRosterAccompanyingRepository;
import com.ventourkids.features.roster.service.AccompanyingQueryService;
import com.ventourkids.management.operationplan.dto.GuideAssignmentBoardResponse;
import com.ventourkids.management.operationplan.dto.GuideAssignmentBoardResponse.GuideOnPlan;
import com.ventourkids.management.operationplan.dto.GuideAssignmentBoardResponse.GuideRef;
import com.ventourkids.management.operationplan.dto.GuideAssignmentBoardResponse.Summary;
import com.ventourkids.management.operationplan.dto.GuideAssignmentBoardResponse.VehicleSlot;
import com.ventourkids.management.operationplan.dto.GuideAssignmentCoverage;
import com.ventourkids.management.operationplan.dto.GuideAssignmentCoverage.LoadedVehicle;
import com.ventourkids.management.operationplan.dto.TourGuideAvailabilityResponse;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationVehicle;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class GuideAssignmentBoardService {

    private final OperationPlanRepository planRepository;
    private final OperationVehicleRepository vehicleRepository;
    private final BookingRosterAccompanyingRepository accompanyingRepository;
    private final AccompanyingQueryService accompanyingQueryService;
    private final GuideAssignmentCoverageService coverageService;
    private final TourGuideAvailabilityService availabilityService;

    public GuideAssignmentBoardService(
            OperationPlanRepository planRepository,
            OperationVehicleRepository vehicleRepository,
            BookingRosterAccompanyingRepository accompanyingRepository,
            AccompanyingQueryService accompanyingQueryService,
            GuideAssignmentCoverageService coverageService,
            TourGuideAvailabilityService availabilityService) {
        this.planRepository = planRepository;
        this.vehicleRepository = vehicleRepository;
        this.accompanyingRepository = accompanyingRepository;
        this.accompanyingQueryService = accompanyingQueryService;
        this.coverageService = coverageService;
        this.availabilityService = availabilityService;
    }

    @Transactional(readOnly = true)
    public GuideAssignmentBoardResponse getBoard(UUID planId) {
        OperationPlan plan = planRepository.findById(planId)
                .orElseThrow(() -> new AppException("OPPLAN_NOT_FOUND",
                        "Operation plan not found", HttpStatus.NOT_FOUND));

        GuideAssignmentCoverage coverage = coverageService.evaluate(plan);
        Map<UUID, LoadedVehicle> loadedById = coverage.loadedVehicles().stream()
                .collect(Collectors.toMap(LoadedVehicle::vehicleId, v -> v, (a, b) -> a));

        List<OperationVehicle> allVehicles =
                vehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(planId);
        Map<UUID, OperationVehicle> vehicleById = allVehicles.stream()
                .collect(Collectors.toMap(OperationVehicle::getId, v -> v, (a, b) -> a));

        List<BookingRosterAccompanying> guideRows = accompanyingRepository
                .findByOperationPlan_IdAndParticipantRoleAndRosterStatus(
                        planId,
                        AccompanyingParticipantRole.TOUR_GUIDE,
                        AccompanyingRosterStatus.ACTIVE);

        List<UUID> profileIds = guideRows.stream()
                .map(BookingRosterAccompanying::getUserProfileId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<UUID, TourGuideAvailabilityResponse> availabilityByProfile =
                availabilityService.availabilityForGuideIds(planId, profileIds, "PLACE");

        Map<UUID, AccompanyingAdultResponse> decodedById = new HashMap<>();
        for (BookingRosterAccompanying row : guideRows) {
            decodedById.put(row.getId(), accompanyingQueryService.toResponse(row));
        }

        List<VehicleSlot> vehicleSlots = new ArrayList<>();
        for (LoadedVehicle loaded : coverage.loadedVehicles()) {
            GuideRef guideRef = resolveGuideOnVehicle(loaded.vehicleId(), guideRows, decodedById);
            vehicleSlots.add(new VehicleSlot(
                    loaded.vehicleId(),
                    vehicleLabel(loaded),
                    loaded.vehicleType(),
                    loaded.plateNumber(),
                    loaded.studentCount(),
                    guideRef,
                    loaded.coverageOk()));
        }

        List<GuideOnPlan> guidesOnPlan = new ArrayList<>();
        for (BookingRosterAccompanying row : guideRows) {
            AccompanyingAdultResponse decoded = decodedById.get(row.getId());
            UUID vehicleId = row.getOperationVehicleId();
            String vehicleLabel = null;
            if (vehicleId != null) {
                LoadedVehicle loaded = loadedById.get(vehicleId);
                if (loaded != null) {
                    vehicleLabel = vehicleLabel(loaded);
                } else {
                    OperationVehicle vehicle = vehicleById.get(vehicleId);
                    if (vehicle != null) {
                        vehicleLabel = vehicleLabel(vehicle);
                    }
                }
            }
            TourGuideAvailabilityResponse avail = row.getUserProfileId() == null
                    ? null
                    : availabilityByProfile.get(row.getUserProfileId());
            guidesOnPlan.add(new GuideOnPlan(
                    row.getId(),
                    row.getUserProfileId(),
                    decoded != null ? decoded.fullName() : row.getFullNameMasked(),
                    decoded != null ? decoded.phone() : null,
                    decoded != null ? decoded.phoneMasked() : row.getPhoneMasked(),
                    vehicleId,
                    vehicleLabel,
                    avail != null ? avail.availabilityStatus() : "AVAILABLE",
                    avail != null && avail.placeBlocked(),
                    avail != null ? avail.summary() : "Rảnh"));
        }

        Summary summary = new Summary(
                coverage.totalLoadedVehicles(),
                coverage.assignedCount(),
                coverage.missingCount(),
                coverage.missingVehicleIds());

        return new GuideAssignmentBoardResponse(vehicleSlots, guidesOnPlan, summary);
    }

    private GuideRef resolveGuideOnVehicle(
            UUID vehicleId,
            List<BookingRosterAccompanying> guideRows,
            Map<UUID, AccompanyingAdultResponse> decodedById) {
        return guideRows.stream()
                .filter(g -> vehicleId.equals(g.getOperationVehicleId()))
                .findFirst()
                .map(g -> {
                    AccompanyingAdultResponse decoded = decodedById.get(g.getId());
                    return new GuideRef(
                            g.getId(),
                            g.getUserProfileId(),
                            decoded != null ? decoded.fullName() : g.getFullNameMasked(),
                            decoded != null ? decoded.phone() : g.getPhone(),
                            decoded != null ? decoded.phoneMasked() : g.getPhoneMasked());
                })
                .orElse(null);
    }

    private static String vehicleLabel(LoadedVehicle loaded) {
        if (StringUtils.hasText(loaded.externalLabel())) {
            return loaded.externalLabel();
        }
        if (StringUtils.hasText(loaded.plateNumber())) {
            return loaded.vehicleType() + " (" + loaded.plateNumber() + ")";
        }
        return loaded.vehicleType();
    }

    private static String vehicleLabel(OperationVehicle vehicle) {
        if (StringUtils.hasText(vehicle.getExternalLabel())) {
            return vehicle.getExternalLabel();
        }
        if (StringUtils.hasText(vehicle.getPlateNumber())) {
            return vehicle.getVehicleType() + " (" + vehicle.getPlateNumber() + ")";
        }
        return vehicle.getVehicleType();
    }
}
