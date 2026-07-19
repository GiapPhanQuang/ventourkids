package com.ventourkids.features.tracking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.tracking.dto.CheckpointConfirmationRequest;
import com.ventourkids.features.tracking.dto.CheckpointEventDto;
import com.ventourkids.features.tracking.dto.OperationCheckpointDto;
import com.ventourkids.features.tracking.dto.VehicleJourneyDto;
import com.ventourkids.features.tracking.entity.OperationCheckpoint;
import com.ventourkids.features.tracking.entity.OperationCheckpointEvent;
import com.ventourkids.features.tracking.entity.OperationVehicle;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.entity.TrackingAlertSeverity;
import com.ventourkids.features.tracking.entity.TrackingAlertType;
import com.ventourkids.features.tracking.entity.VehicleJourney;
import com.ventourkids.features.tracking.repository.OperationCheckpointEventRepository;
import com.ventourkids.features.tracking.repository.OperationCheckpointRepository;
import com.ventourkids.features.tracking.repository.OperationVehicleRepository;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import com.ventourkids.features.tracking.repository.TrackingOperationAccessRepository;
import com.ventourkids.features.tracking.repository.VehicleJourneyRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class VehicleJourneyService {
    private static final List<String> ACTIVE_STATES = List.of(
            "READY", "BOARDING", "IN_TRANSIT", "AT_CHECKPOINT", "ARRIVED");
    private final VehicleJourneyRepository journeyRepository;
    private final OperationVehicleRepository vehicleRepository;
    private final OperationCheckpointRepository checkpointRepository;
    private final OperationCheckpointEventRepository checkpointEventRepository;
    private final TrackerAssignmentRepository assignmentRepository;
    private final TrackingOperationAccessRepository accessRepository;
    private final TrackingAlertService alertService;
    private final TrackingRealtimeEventPublisher realtimePublisher;

    public VehicleJourneyService(
            VehicleJourneyRepository journeyRepository,
            OperationVehicleRepository vehicleRepository,
            OperationCheckpointRepository checkpointRepository,
            OperationCheckpointEventRepository checkpointEventRepository,
            TrackerAssignmentRepository assignmentRepository,
            TrackingOperationAccessRepository accessRepository,
            TrackingAlertService alertService,
            TrackingRealtimeEventPublisher realtimePublisher) {
        this.journeyRepository = journeyRepository;
        this.vehicleRepository = vehicleRepository;
        this.checkpointRepository = checkpointRepository;
        this.checkpointEventRepository = checkpointEventRepository;
        this.assignmentRepository = assignmentRepository;
        this.accessRepository = accessRepository;
        this.alertService = alertService;
        this.realtimePublisher = realtimePublisher;
    }

    @Transactional(readOnly = true)
    public List<OperationCheckpointDto> checkpoints(UUID operationPlanId, Authentication authentication) {
        requireOperationAccess(operationPlanId, authentication);
        return checkpointRepository.findByOperationPlanIdOrderBySequenceNo(operationPlanId)
                .stream().map(OperationCheckpointDto::from).toList();
    }

    @Transactional
    public VehicleJourneyDto confirmDeparture(
            UUID operationPlanId,
            UUID vehicleId,
            Authentication authentication) {
        TrackingPrincipal guide = requireGuide(operationPlanId, authentication);
        requireVehicle(operationPlanId, vehicleId);
        VehicleJourney journey = activeJourney(operationPlanId, vehicleId, guide.accountId());
        if ("ARRIVED".equals(journey.getStatus()) || "COMPLETED".equals(journey.getStatus())) {
            throw new AppException("TRK_JOURNEY_STATE_INVALID",
                    "An arrived journey cannot depart again", HttpStatus.CONFLICT);
        }
        if (!"IN_TRANSIT".equals(journey.getStatus())) {
            journey.setStatus("IN_TRANSIT");
            if (journey.getDepartedAt() == null) {
                journey.setDepartedAt(Instant.now());
            }
        }
        VehicleJourney saved = journeyRepository.save(journey);
        emitJourney(saved, "DEPARTED");
        return VehicleJourneyDto.from(saved);
    }

    @Transactional
    public VehicleJourneyDto confirmArrival(
            UUID operationPlanId,
            UUID vehicleId,
            Authentication authentication) {
        TrackingPrincipal guide = requireGuide(operationPlanId, authentication);
        VehicleJourney journey = journeyRepository
                .findFirstByOperationVehicleIdAndStatusInOrderByCreatedAtDesc(vehicleId, ACTIVE_STATES)
                .filter(value -> operationPlanId.equals(value.getOperationPlanId()))
                .orElseThrow(() -> new AppException("TRK_JOURNEY_NOT_FOUND",
                        "Active vehicle journey was not found", HttpStatus.NOT_FOUND));
        journey.setStatus("ARRIVED");
        journey.setArrivedAt(Instant.now());
        journey.setCompletedByAccountId(guide.accountId());
        VehicleJourney saved = journeyRepository.save(journey);
        emitJourney(saved, "ARRIVED");
        return VehicleJourneyDto.from(saved);
    }

    @Transactional
    public CheckpointEventDto confirmCheckpoint(
            UUID operationPlanId,
            UUID journeyId,
            CheckpointConfirmationRequest request,
            Authentication authentication) {
        TrackingPrincipal guide = requireGuide(operationPlanId, authentication);
        OperationCheckpointEvent duplicate = checkpointEventRepository
                .findByIdempotencyKey(request.idempotencyKey()).orElse(null);
        if (duplicate != null) {
            if (!journeyId.equals(duplicate.getJourneyId())) {
                throw new AppException("TRK_IDEMPOTENCY_CONFLICT",
                        "Idempotency key belongs to another journey", HttpStatus.CONFLICT);
            }
            return CheckpointEventDto.from(duplicate);
        }
        VehicleJourney journey = journeyRepository.findByIdAndOperationPlanId(journeyId, operationPlanId)
                .orElseThrow(() -> new AppException("TRK_JOURNEY_NOT_FOUND",
                        "Vehicle journey was not found", HttpStatus.NOT_FOUND));
        OperationCheckpoint checkpoint = checkpointRepository
                .findByIdAndOperationPlanId(request.checkpointId(), operationPlanId)
                .orElseThrow(() -> new AppException("TRK_CHECKPOINT_NOT_FOUND",
                        "Operation checkpoint was not found", HttpStatus.NOT_FOUND));

        Instant occurredAt = request.occurredAt() == null ? Instant.now() : request.occurredAt();
        OperationCheckpointEvent event = new OperationCheckpointEvent();
        event.setJourneyId(journeyId);
        event.setCheckpointId(checkpoint.getId());
        event.setActorAccountId(guide.accountId());
        event.setEventType(request.eventType());
        event.setSource("GUIDE");
        event.setIdempotencyKey(request.idempotencyKey());
        event.setOccurredAt(occurredAt);

        if ("ARRIVAL".equals(request.eventType())) {
            journey.setStatus("AT_CHECKPOINT");
        } else {
            journey.setStatus("IN_TRANSIT");
            if (journey.getDepartedAt() == null) {
                journey.setDepartedAt(occurredAt);
            }
        }
        journeyRepository.save(journey);
        OperationCheckpointEvent saved = checkpointEventRepository.save(event);
        emitCheckpoint(operationPlanId, journey, checkpoint, saved);
        return CheckpointEventDto.from(saved);
    }

    private VehicleJourney activeJourney(UUID operationPlanId, UUID vehicleId, UUID guideId) {
        return journeyRepository.findFirstByOperationVehicleIdAndStatusInOrderByCreatedAtDesc(vehicleId, ACTIVE_STATES)
                .filter(value -> operationPlanId.equals(value.getOperationPlanId()))
                .orElseGet(() -> {
                    VehicleJourney value = new VehicleJourney();
                    value.setOperationPlanId(operationPlanId);
                    value.setOperationVehicleId(vehicleId);
                    value.setServiceDate(LocalDate.now(ZoneOffset.UTC));
                    value.setStatus("READY");
                    value.setStartedByAccountId(guideId);
                    return value;
                });
    }

    private void emitJourney(VehicleJourney journey, String state) {
        TrackerAssignment assignment = assignmentRepository
                .findByOperationVehicleIdAndActiveTrue(journey.getOperationVehicleId()).orElse(null);
        if (assignment != null) {
            TrackingAlertType type = "ARRIVED".equals(state)
                    ? TrackingAlertType.ARRIVED : TrackingAlertType.DEPARTED;
            alertService.openOrUpdate(journey.getOperationPlanId(), assignment.getId(),
                    assignment.getDevice().getId(), type, TrackingAlertSeverity.INFO,
                    "Vehicle " + state.toLowerCase(java.util.Locale.ROOT),
                    "The tour guide confirmed the vehicle state.",
                    Map.of("journeyId", journey.getId(), "state", state), Instant.now());
        }
        realtimePublisher.publish(journey.getOperationPlanId(), "checkpoint.updated",
                Map.of("journeyId", journey.getId(), "operationVehicleId", journey.getOperationVehicleId(),
                        "state", state));
    }

    private void emitCheckpoint(
            UUID operationPlanId,
            VehicleJourney journey,
            OperationCheckpoint checkpoint,
            OperationCheckpointEvent event) {
        TrackerAssignment assignment = assignmentRepository
                .findByOperationVehicleIdAndActiveTrue(journey.getOperationVehicleId()).orElse(null);
        if (assignment != null) {
            TrackingAlertType type = "ARRIVAL".equals(event.getEventType())
                    ? TrackingAlertType.ARRIVED : TrackingAlertType.DEPARTED;
            alertService.openOrUpdate(operationPlanId, assignment.getId(), assignment.getDevice().getId(),
                    type, TrackingAlertSeverity.INFO,
                    "Checkpoint " + event.getEventType().toLowerCase(java.util.Locale.ROOT),
                    "The tour guide confirmed " + checkpoint.getName() + ".",
                    Map.of("checkpointId", checkpoint.getId(), "journeyId", journey.getId()),
                    event.getOccurredAt());
        }
        realtimePublisher.publish(operationPlanId, "checkpoint.updated",
                Map.of("assignmentId", assignment == null ? "" : assignment.getId().toString(),
                        "journeyId", journey.getId(), "checkpointId", checkpoint.getId(),
                        "state", event.getEventType(), "confirmed", true));
    }

    private TrackingPrincipal requireOperationAccess(UUID operationPlanId, Authentication authentication) {
        TrackingPrincipal principal = TrackingPrincipal.from(authentication)
                .orElseThrow(() -> denied("Tracking scope denied"));
        if (!accessRepository.hasOperationAccess(principal, operationPlanId)) {
            throw denied("Account is not assigned to this operation");
        }
        return principal;
    }

    private TrackingPrincipal requireGuide(UUID operationPlanId, Authentication authentication) {
        TrackingPrincipal principal = TrackingPrincipal.from(authentication)
                .filter(value -> value.hasRole("TOUR_GUIDE"))
                .orElseThrow(() -> denied("Tour guide role is required"));
        if (!accessRepository.hasActiveStaffDuty(principal.accountId(), operationPlanId, "TOUR_GUIDE")) {
            throw denied("Tour guide is not assigned to this operation");
        }
        return principal;
    }

    private OperationVehicle requireVehicle(UUID operationPlanId, UUID vehicleId) {
        return vehicleRepository.findByIdAndOperationPlanId(vehicleId, operationPlanId)
                .orElseThrow(() -> new AppException("TRK_OPERATION_VEHICLE_NOT_FOUND",
                        "Operation vehicle was not found", HttpStatus.NOT_FOUND));
    }

    private AppException denied(String message) {
        return new AppException(TrackingErrorCodes.LOCATION_SCOPE_DENIED, message, HttpStatus.FORBIDDEN);
    }
}
