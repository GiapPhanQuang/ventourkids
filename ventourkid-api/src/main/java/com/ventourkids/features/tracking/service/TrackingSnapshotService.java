package com.ventourkids.features.tracking.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.identity.entity.AccountRole;
import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.features.tracking.dto.CheckpointProgressResponse;
import com.ventourkids.features.tracking.dto.CheckpointProgressResponse.CheckpointStopStatus;
import com.ventourkids.features.tracking.dto.TrackingContractDto.*;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.entity.TrackingAlert;
import com.ventourkids.features.tracking.repository.CheckpointVehicleArrivalProjection;
import com.ventourkids.features.tracking.repository.GpsDeviceRepository;
import com.ventourkids.features.tracking.repository.OperationCheckpointEventRepository;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import com.ventourkids.features.tracking.repository.TrackingAlertRepository;
import com.ventourkids.management.activity.entity.Activity;
import com.ventourkids.management.activity.repository.ActivityRepository;
import com.ventourkids.management.operationplan.entity.OperationCheckpoint;
import com.ventourkids.management.operationplan.entity.OperationVehicle;
import com.ventourkids.management.operationplan.entity.OperationVehicleRoster;
import com.ventourkids.management.operationplan.repository.OperationCheckpointRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRosterRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TrackingSnapshotService {

    private static final Set<String> STAFF_ROLES = Set.of(
            AccountRole.ADMIN.name(),
            AccountRole.SALES_STAFF.name(),
            AccountRole.TOUR_OPERATOR_STAFF.name(),
            AccountRole.TOUR_MANAGER.name(),
            AccountRole.TOUR_GUIDE.name(),
            AccountRole.TEACHER.name()
    );

    private final TrackerAssignmentRepository trackerAssignmentRepository;
    private final GpsDeviceRepository gpsDeviceRepository;
    private final ActivityRepository activityRepository;
    private final OperationCheckpointRepository operationCheckpointRepository;
    private final OperationVehicleRepository operationVehicleRepository;
    private final OperationVehicleRosterRepository operationVehicleRosterRepository;
    private final OperationCheckpointEventRepository operationCheckpointEventRepository;
    private final TrackingAlertRepository trackingAlertRepository;
    private final BookingRosterStudentRepository bookingRosterStudentRepository;
    private final StudentVehicleLocationProxyService studentVehicleLocationProxyService;
    private final CheckpointProgressService checkpointProgressService;
    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public TrackingSnapshotResponse snapshot(UUID operationPlanId) {
        return snapshot(operationPlanId, null);
    }

    public TrackingSnapshotResponse snapshot(UUID operationPlanId, Authentication authentication) {
        ParentVisibilityScope scope = resolveParentScope(authentication, operationPlanId);
        List<TrackerLocationView> locations = locationsForPlanScoped(operationPlanId, scope);
        Set<UUID> visibleAssignmentIds = locations.stream()
                .map(TrackerLocationView::getAssignmentId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        List<OperationCheckpoint> planCheckpoints = operationCheckpointRepository
                .findByOperationPlanIdOrderBySortOrderAsc(operationPlanId);
        Map<UUID, Activity> activitiesById = new HashMap<>();
        activityRepository.findAllById(planCheckpoints.stream()
                        .map(OperationCheckpoint::getActivityId)
                        .filter(Objects::nonNull)
                        .distinct()
                        .toList())
                .forEach(activity -> activitiesById.put(activity.getId(), activity));

        UUID progressVehicleId = preferredVehicleId(scope, locations);
        Map<UUID, CheckpointStopStatus> progressByCheckpointId =
                loadCheckpointProgress(operationPlanId, progressVehicleId);
        Map<UUID, List<CheckpointVehicleArrivalView>> arrivalsByCheckpointId =
                loadVehicleArrivals(operationPlanId);
        List<CheckpointView> checkpoints = planCheckpoints.stream()
                .map(checkpoint -> toCheckpoint(
                        checkpoint,
                        activitiesById.get(checkpoint.getActivityId()),
                        progressByCheckpointId.get(checkpoint.getId()),
                        arrivalsByCheckpointId.getOrDefault(checkpoint.getId(), List.of())))
                .toList();
        List<AlertView> alerts = trackingAlertRepository
                .findByOperationPlanIdAndStatus(operationPlanId, "OPEN")
                .stream()
                .filter(alert -> !scope.restricted()
                        || alert.getAssignmentId() == null
                        || visibleAssignmentIds.contains(alert.getAssignmentId()))
                .map(this::toAlert)
                .toList();

        List<Map<String, Object>> etas = new ArrayList<>();
        for (TrackerLocationView location : locations) {
            if (location.getAssignmentId() == null) {
                continue;
            }
            TrackerAssignment assignment = trackerAssignmentRepository.findById(location.getAssignmentId())
                    .orElse(null);
            if (assignment == null
                    || assignment.getEtaByCheckpoint() == null
                    || assignment.getEtaByCheckpoint().isBlank()
                    || "{}".equals(assignment.getEtaByCheckpoint())) {
                continue;
            }
            try {
                var root = objectMapper.readTree(assignment.getEtaByCheckpoint());
                var next = root.has("_next") ? root.get("_next") : root;
                if (next != null && next.isObject()) {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> parsed = objectMapper.convertValue(next, Map.class);
                    parsed.putIfAbsent("assignmentId", assignment.getId().toString());
                    etas.add(parsed);
                }
            } catch (Exception ignored) {
                // skip malformed eta json
            }
        }

        return TrackingSnapshotResponse.builder()
                .operationPlanId(operationPlanId)
                .generatedAt(Instant.now())
                .locations(locations)
                .etas(etas)
                .checkpoints(checkpoints)
                .activeAlerts(alerts)
                .build();
    }

    public List<TrackerLocationView> locationsForPlan(UUID operationPlanId) {
        return locationsForPlan(operationPlanId, null);
    }

    public List<TrackerLocationView> locationsForPlan(UUID operationPlanId, Authentication authentication) {
        return locationsForPlanScoped(operationPlanId, resolveParentScope(authentication, operationPlanId));
    }

    /**
     * Live assignments plus reserved/roster vehicles that do not yet have telemetry.
     * Parents still only see their child's bus and personal GPS.
     */
    private List<TrackerLocationView> locationsForPlanScoped(
            UUID operationPlanId,
            ParentVisibilityScope scope) {
        List<TrackerAssignment> assignments = activeAssignmentsVisibleTo(operationPlanId, scope);
        List<TrackerLocationView> locations = new ArrayList<>(
                locationsForAssignments(operationPlanId, assignments, scope));

        Set<UUID> vehicleIdsPresent = locations.stream()
                .filter(location -> "VEHICLE".equalsIgnoreCase(location.getTargetType()))
                .map(TrackerLocationView::getTargetId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(HashSet::new));

        for (OperationVehicle vehicle : operationVehicleRepository
                .findByOperationPlanIdOrderByCreatedAtAsc(operationPlanId)) {
            if (vehicleIdsPresent.contains(vehicle.getId())) {
                continue;
            }
            if (scope.restricted() && !scope.vehicleIds().contains(vehicle.getId())) {
                continue;
            }
            if (!scope.restricted()) {
                boolean reserved = vehicle.getTrackerDeviceCode() != null
                        && !vehicle.getTrackerDeviceCode().isBlank();
                boolean hasRoster = operationVehicleRosterRepository
                        .countByOperationVehicleIdAndActiveTrue(vehicle.getId()) > 0;
                if (!reserved && !hasRoster) {
                    continue;
                }
            }
            locations.add(placeholderVehicleLocation(vehicle));
            vehicleIdsPresent.add(vehicle.getId());
        }
        return locations;
    }

    private TrackerLocationView placeholderVehicleLocation(OperationVehicle vehicle) {
        String reservedCode = vehicle.getTrackerDeviceCode() == null
                ? null
                : vehicle.getTrackerDeviceCode().trim();
        GpsDevice device = null;
        if (reservedCode != null && !reservedCode.isBlank()) {
            device = gpsDeviceRepository.findByDeviceCode(reservedCode).orElse(null);
        }
        Instant seenAt = device != null ? device.getLastSeenAt() : null;
        Long age = seenAt == null ? null : Duration.between(seenAt, Instant.now()).getSeconds();
        // Stable synthetic id so mobile can select the row before live assignment exists.
        UUID syntheticAssignmentId = UUID.nameUUIDFromBytes(
                ("reserved-vehicle:" + vehicle.getId()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return TrackerLocationView.builder()
                .assignmentId(syntheticAssignmentId)
                .targetType("VEHICLE")
                .targetId(vehicle.getId())
                .deviceId(device != null ? device.getId() : null)
                .deviceCode(device != null ? device.getDeviceCode() : reservedCode)
                .vehicleLabel(vehicleDisplayLabel(vehicle))
                .driverName(vehicle.getDriverName())
                .driverPhone(vehicle.getDriverPhone())
                .locationSource(StudentVehicleLocationProxyService.LOCATION_SOURCE_DEVICE)
                .signalStatus(device != null ? device.getSignalStatus() : "UNKNOWN")
                .deviceStatus(device != null ? device.getDeviceStatus() : null)
                // No live fix yet — do not invent battery/signal quality from registry defaults.
                .lastSeenAgeSeconds(age)
                .build();
    }

    private List<TrackerLocationView> locationsForAssignments(
            UUID operationPlanId,
            List<TrackerAssignment> assignments,
            ParentVisibilityScope scope) {
        StudentVehicleLocationProxyService.PlanContext proxyContext =
                studentVehicleLocationProxyService.loadPlanContext(operationPlanId);
        Map<UUID, String> studentNames = loadStudentNames(assignments, scope);
        Map<UUID, OperationVehicle> vehiclesById = loadVehicles(assignments, proxyContext);
        return assignments.stream()
                .map(assignment -> toLocation(assignment, proxyContext, studentNames, vehiclesById))
                .toList();
    }

    private List<TrackerAssignment> activeAssignmentsVisibleTo(
            UUID operationPlanId,
            ParentVisibilityScope scope) {
        return trackerAssignmentRepository.findByOperationPlanIdAndActiveTrue(operationPlanId)
                .stream()
                .filter(assignment -> isVisibleToParent(assignment, scope))
                .toList();
    }

    /**
     * Parents only see:
     * <ul>
     *   <li>the bus their linked child is rostered onto ({@code operation_vehicle_rosters})</li>
     *   <li>personal GPS for that child when a {@code SELECTED_STUDENT} tracker exists</li>
     * </ul>
     */
    private ParentVisibilityScope resolveParentScope(Authentication authentication, UUID operationPlanId) {
        if (authentication == null || authentication.getName() == null || authentication.getName().isBlank()) {
            return ParentVisibilityScope.unrestricted();
        }
        Set<String> roles = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .map(code -> code.startsWith("ROLE_") ? code.substring(5) : code)
                .collect(Collectors.toSet());
        boolean parentCaller = roles.contains(AccountRole.PARENT.name())
                || roles.stream().noneMatch(STAFF_ROLES::contains);

        UUID accountId;
        try {
            accountId = UUID.fromString(authentication.getName());
        } catch (IllegalArgumentException ex) {
            return ParentVisibilityScope.unrestricted();
        }

        if (parentCaller) {
            List<UUID> linkedStudentIds = jdbc.query("""
                            SELECT DISTINCT ptl.roster_student_id
                            FROM parent_links ptl
                            JOIN user_profiles pp
                              ON pp.id = ptl.parent_profile_id
                             AND pp.role_type = 'PARENT'
                            WHERE pp.account_id = :accountId
                              AND ptl.operation_plan_id = :operationPlanId
                              AND ptl.status = 'ACTIVE'
                              AND (ptl.expires_at IS NULL OR ptl.expires_at > now())
                              AND ptl.roster_student_id IS NOT NULL
                            """,
                    new MapSqlParameterSource()
                            .addValue("accountId", accountId)
                            .addValue("operationPlanId", operationPlanId),
                    (rs, rowNum) -> rs.getObject("roster_student_id", UUID.class));

            Set<UUID> studentIds = new HashSet<>(linkedStudentIds);
            Set<UUID> vehicleIds = new HashSet<>();
            for (UUID studentId : studentIds) {
                operationVehicleRosterRepository
                        .findFirstByOperationPlanIdAndRosterStudentIdAndActiveTrue(operationPlanId, studentId)
                        .map(OperationVehicleRoster::getOperationVehicleId)
                        .ifPresent(vehicleIds::add);
            }
            return ParentVisibilityScope.restricted(studentIds, vehicleIds);
        }

        boolean isGuide = roles.contains(AccountRole.TOUR_GUIDE.name());
        if (isGuide) {
            List<UUID> assignedVehicleIds = jdbc.queryForList("""
                    SELECT ov.id
                    FROM operation_vehicles ov
                    WHERE ov.operation_plan_id = :operationPlanId
                      AND (
                          EXISTS (
                              SELECT 1
                              FROM user_profiles guide
                              WHERE guide.id = ov.tour_guide_profile_id
                                AND guide.account_id = :accountId
                                AND guide.role_type = 'TOUR_GUIDE'
                                AND COALESCE(guide.status, 'ACTIVE') = 'ACTIVE'
                          )
                          OR EXISTS (
                              SELECT 1
                              FROM booking_roster_accompanying bra
                              JOIN user_profiles guide ON guide.id = bra.user_profile_id
                              WHERE bra.operation_plan_id = ov.operation_plan_id
                                AND bra.operation_vehicle_id = ov.id
                                AND bra.participant_role = 'TOUR_GUIDE'
                                AND bra.roster_status = 'ACTIVE'
                                AND guide.account_id = :accountId
                                AND guide.role_type = 'TOUR_GUIDE'
                                AND COALESCE(guide.status, 'ACTIVE') = 'ACTIVE'
                          )
                      )
                    """,
                    new MapSqlParameterSource()
                            .addValue("accountId", accountId)
                            .addValue("operationPlanId", operationPlanId),
                    UUID.class);

            if (!assignedVehicleIds.isEmpty()) {
                Set<UUID> vehicleIds = new HashSet<>(assignedVehicleIds);
                Set<UUID> studentIds = new HashSet<>();
                operationVehicleRosterRepository.findByOperationPlanIdAndActiveTrue(operationPlanId)
                        .forEach(r -> {
                            if (vehicleIds.contains(r.getOperationVehicleId())) {
                                studentIds.add(r.getRosterStudentId());
                            }
                        });
                return ParentVisibilityScope.restricted(studentIds, vehicleIds);
            }
        }

        return ParentVisibilityScope.unrestricted();
    }

    private static boolean isVisibleToParent(TrackerAssignment assignment, ParentVisibilityScope scope) {
        if (!scope.restricted()) {
            return true;
        }
        String targetType = assignment.getTargetType() == null ? "" : assignment.getTargetType().trim();
        if ("VEHICLE".equalsIgnoreCase(targetType)) {
            UUID vehicleId = assignment.getOperationVehicleId() != null
                    ? assignment.getOperationVehicleId()
                    : assignment.getTargetId();
            return vehicleId != null && scope.vehicleIds().contains(vehicleId);
        }
        if ("SELECTED_STUDENT".equalsIgnoreCase(targetType)) {
            UUID studentId = assignment.getRosterStudentId() != null
                    ? assignment.getRosterStudentId()
                    : assignment.getTargetId();
            return studentId != null && scope.studentIds().contains(studentId);
        }
        return false;
    }

    private static UUID preferredVehicleId(
            ParentVisibilityScope scope,
            List<TrackerLocationView> locations) {
        if (scope.restricted() && !scope.vehicleIds().isEmpty()) {
            return scope.vehicleIds().iterator().next();
        }
        return locations.stream()
                .filter(location -> "VEHICLE".equalsIgnoreCase(location.getTargetType()))
                .map(TrackerLocationView::getTargetId)
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(null);
    }

    private record ParentVisibilityScope(
            boolean restricted,
            Set<UUID> studentIds,
            Set<UUID> vehicleIds
    ) {
        static ParentVisibilityScope unrestricted() {
            return new ParentVisibilityScope(false, Set.of(), Set.of());
        }

        static ParentVisibilityScope restricted(Set<UUID> studentIds, Set<UUID> vehicleIds) {
            return new ParentVisibilityScope(
                    true,
                    Set.copyOf(studentIds),
                    Set.copyOf(vehicleIds));
        }
    }

    public TrackerLocationView locationForAssignment(UUID assignmentId) {
        return locationForAssignment(assignmentId, null);
    }

    public TrackerLocationView locationForAssignment(UUID assignmentId, Authentication authentication) {
        TrackerAssignment assignment = trackerAssignmentRepository.findById(assignmentId)
                .orElseThrow(() -> new IllegalArgumentException("Assignment not found"));
        ParentVisibilityScope scope = resolveParentScope(authentication, assignment.getOperationPlanId());
        if (!isVisibleToParent(assignment, scope)) {
            throw new IllegalArgumentException("Assignment not found");
        }
        StudentVehicleLocationProxyService.PlanContext proxyContext =
                assignment.getOperationPlanId() == null
                        ? new StudentVehicleLocationProxyService.PlanContext(
                                Map.of(), Map.of())
                        : studentVehicleLocationProxyService.loadPlanContext(assignment.getOperationPlanId());
        Map<UUID, String> studentNames = loadStudentNames(List.of(assignment), scope);
        Map<UUID, OperationVehicle> vehiclesById = loadVehicles(List.of(assignment), proxyContext);
        return toLocation(assignment, proxyContext, studentNames, vehiclesById);
    }

    private TrackerLocationView toLocation(
            TrackerAssignment assignment,
            StudentVehicleLocationProxyService.PlanContext proxyContext,
            Map<UUID, String> studentNames,
            Map<UUID, OperationVehicle> vehiclesById) {
        GpsDevice device = gpsDeviceRepository.findById(assignment.getDeviceId()).orElse(null);
        BigDecimal lat = null;
        BigDecimal lng = null;
        Integer battery = null;
        Instant recordedAt = null;
        if (assignment.getLastLocation() != null) {
            try {
                JsonNode node = objectMapper.readTree(assignment.getLastLocation());
                if (node.hasNonNull("latitude")) lat = node.get("latitude").decimalValue();
                if (node.hasNonNull("longitude")) lng = node.get("longitude").decimalValue();
                if (node.hasNonNull("batteryLevel")) battery = node.get("batteryLevel").asInt();
                if (node.hasNonNull("recordedAt")) recordedAt = Instant.parse(node.get("recordedAt").asText());
            } catch (Exception ignored) {
                // leave nulls
            }
        }
        Instant seenAt = device != null ? device.getLastSeenAt() : null;
        Long age = seenAt == null ? null : Duration.between(seenAt, Instant.now()).getSeconds();
        UUID targetId = assignment.getOperationVehicleId() != null
                ? assignment.getOperationVehicleId()
                : assignment.getRosterStudentId() != null
                ? assignment.getRosterStudentId()
                : assignment.getTargetId();

        String locationSource = StudentVehicleLocationProxyService.LOCATION_SOURCE_DEVICE;
        UUID coLocatedVehicleId = null;
        String signalStatus = device != null ? device.getSignalStatus() : "UNKNOWN";
        String vehicleLabel = null;
        String driverName = null;
        String driverPhone = null;

        OperationVehicle ownVehicle = assignment.getOperationVehicleId() == null
                ? null
                : vehiclesById.get(assignment.getOperationVehicleId());
        if (ownVehicle != null) {
            vehicleLabel = vehicleDisplayLabel(ownVehicle);
            driverName = ownVehicle.getDriverName();
            driverPhone = ownVehicle.getDriverPhone();
        }

        StudentVehicleLocationProxyService.ProxyDecision proxy =
                studentVehicleLocationProxyService.resolveWithContext(assignment, proxyContext);
        if (proxy.proxy() && proxy.vehicleCoordinates() != null) {
            locationSource = StudentVehicleLocationProxyService.LOCATION_SOURCE_VEHICLE_PROXY;
            coLocatedVehicleId = proxy.coLocatedVehicleId();
            lat = proxy.vehicleCoordinates().latitude();
            lng = proxy.vehicleCoordinates().longitude();
            if (proxy.vehicleSignalStatus() != null) {
                signalStatus = proxy.vehicleSignalStatus();
            }
            OperationVehicle colocated = vehiclesById.get(proxy.coLocatedVehicleId());
            if (colocated != null) {
                vehicleLabel = vehicleDisplayLabel(colocated);
                driverName = colocated.getDriverName();
                driverPhone = colocated.getDriverPhone();
            }
        }

        String studentName = assignment.getRosterStudentId() == null
                ? null
                : studentNames.get(assignment.getRosterStudentId());

        boolean hasFix = lat != null && lng != null;
        String resolvedSignal = signalStatus == null ? "UNKNOWN" : signalStatus;
        boolean liveSignal = hasFix && isLiveSignalStatus(resolvedSignal);
        Integer resolvedBattery = null;
        Integer resolvedSignalQuality = null;
        if (liveSignal) {
            resolvedBattery = battery != null
                    ? battery
                    : (device != null ? device.getBatteryLevel() : null);
            resolvedSignalQuality = device != null ? device.getSignalQuality() : null;
        }

        return TrackerLocationView.builder()
                .assignmentId(assignment.getId())
                .targetType(assignment.getTargetType())
                .targetId(targetId)
                .deviceId(assignment.getDeviceId())
                .deviceCode(device != null ? device.getDeviceCode() : null)
                .vehicleLabel(vehicleLabel)
                .driverName(driverName)
                .driverPhone(driverPhone)
                .studentName(studentName)
                .locationSource(locationSource)
                .coLocatedVehicleId(coLocatedVehicleId)
                .latitude(lat)
                .longitude(lng)
                .signalStatus(resolvedSignal)
                .deviceStatus(device != null ? device.getDeviceStatus() : null)
                .batteryLevel(resolvedBattery)
                .signalQuality(resolvedSignalQuality)
                .recordedAt(recordedAt)
                .lastSeenAgeSeconds(age)
                .build();
    }

    private static boolean isLiveSignalStatus(String signalStatus) {
        if (signalStatus == null || signalStatus.isBlank()) {
            return false;
        }
        return switch (signalStatus.trim().toUpperCase()) {
            case "OFFLINE", "UNKNOWN", "NO_SIGNAL", "LOST", "INACTIVE", "DISCONNECTED" -> false;
            default -> true;
        };
    }

    private Map<UUID, String> loadStudentNames(
            List<TrackerAssignment> assignments,
            ParentVisibilityScope scope) {
        List<UUID> studentIds = assignments.stream()
                .map(TrackerAssignment::getRosterStudentId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (studentIds.isEmpty()) {
            return Map.of();
        }
        // JPA @Convert decrypts full_name_encrypted — never expose full_name_masked on the live map.
        return bookingRosterStudentRepository.findAllById(studentIds).stream()
                .map(student -> Map.entry(student.getId(), displayStudentName(student)))
                .filter(entry -> entry.getValue() != null && !entry.getValue().isBlank())
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue, (a, b) -> a));
    }

    private static String displayStudentName(BookingRosterStudent student) {
        String fullName = student.getFullName();
        if (fullName != null && !fullName.isBlank()) {
            return fullName.trim();
        }
        return "Học sinh " + student.getRowNumber();
    }

    private Map<UUID, OperationVehicle> loadVehicles(
            List<TrackerAssignment> assignments,
            StudentVehicleLocationProxyService.PlanContext proxyContext) {
        java.util.Set<UUID> vehicleIds = new java.util.HashSet<>();
        for (TrackerAssignment assignment : assignments) {
            if (assignment.getOperationVehicleId() != null) {
                vehicleIds.add(assignment.getOperationVehicleId());
            }
        }
        vehicleIds.addAll(proxyContext.vehicleAssignments().keySet());
        if (vehicleIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, OperationVehicle> map = new HashMap<>();
        operationVehicleRepository.findAllById(vehicleIds)
                .forEach(vehicle -> map.put(vehicle.getId(), vehicle));
        return map;
    }

    private static String vehicleDisplayLabel(OperationVehicle vehicle) {
        if (vehicle.getPlateNumber() != null && !vehicle.getPlateNumber().isBlank()) {
            return vehicle.getPlateNumber();
        }
        if (vehicle.getExternalLabel() != null && !vehicle.getExternalLabel().isBlank()) {
            return vehicle.getExternalLabel();
        }
        return vehicle.getVehicleType();
    }

    /**
     * Older plans were seeded before checkpoint coordinates were persisted.  Keep
     * the plan's explicitly saved coordinate authoritative, but expose the
     * activity destination as a read-only fallback so those planned stops still
     * appear on the tracking map.
     */
    private CheckpointView toCheckpoint(
            OperationCheckpoint checkpoint,
            Activity activity,
            CheckpointStopStatus progress,
            List<CheckpointVehicleArrivalView> vehicleArrivals) {
        Double latitude = checkpoint.getLatitude();
        Double longitude = checkpoint.getLongitude();
        if ((latitude == null || longitude == null)
                && activity != null && activity.getDestination() != null) {
            latitude = activity.getDestination().getLatitude();
            longitude = activity.getDestination().getLongitude();
        }
        return CheckpointView.builder()
                .id(checkpoint.getId())
                .sortOrder(checkpoint.getSortOrder())
                .kind(checkpoint.getKind())
                .name(checkpoint.getName())
                .latitude(latitude)
                .longitude(longitude)
                .plannedStart(checkpoint.getPlannedStart())
                .progressStatus(progress == null ? null : progress.status())
                .arrivedAt(progress == null ? null : progress.arrivedAt())
                .completedAt(progress == null ? null : progress.completedAt())
                .vehicleArrivals(vehicleArrivals)
                .build();
    }

    private Map<UUID, List<CheckpointVehicleArrivalView>> loadVehicleArrivals(UUID operationPlanId) {
        return operationCheckpointEventRepository.findVehicleArrivalsByOperationPlanId(operationPlanId)
                .stream()
                .collect(Collectors.groupingBy(
                        CheckpointVehicleArrivalProjection::getCheckpointId,
                        Collectors.mapping(arrival -> CheckpointVehicleArrivalView.builder()
                                .operationVehicleId(arrival.getOperationVehicleId())
                                .vehicleLabel(arrival.getVehicleLabel())
                                .arrivedAt(arrival.getArrivedAt())
                                .source(arrival.getSource())
                                .build(), Collectors.toList())));
    }

    private Map<UUID, CheckpointStopStatus> loadCheckpointProgress(
            UUID operationPlanId,
            UUID preferredVehicleId) {
        UUID primaryVehicleId = preferredVehicleId;
        if (primaryVehicleId == null) {
            primaryVehicleId = trackerAssignmentRepository.findByOperationPlanIdAndActiveTrue(operationPlanId)
                    .stream()
                    .filter(assignment -> "VEHICLE".equalsIgnoreCase(assignment.getTargetType()))
                    .map(TrackerAssignment::getOperationVehicleId)
                    .filter(Objects::nonNull)
                    .findFirst()
                    .orElse(null);
        }
        if (primaryVehicleId == null) {
            return Map.of();
        }
        try {
            CheckpointProgressResponse progress = checkpointProgressService.getProgress(
                    operationPlanId, primaryVehicleId);
            Map<UUID, CheckpointStopStatus> byId = new HashMap<>();
            for (CheckpointStopStatus stop : progress.checkpoints()) {
                byId.put(stop.id(), stop);
            }
            return byId;
        } catch (RuntimeException ignored) {
            return Map.of();
        }
    }

    private AlertView toAlert(TrackingAlert alert) {
        return AlertView.builder()
                .id(alert.getId())
                .operationPlanId(alert.getOperationPlanId())
                .assignmentId(alert.getAssignmentId())
                .alertType(alert.getAlertType())
                .severity(alert.getSeverity())
                .status(alert.getStatus())
                .title(alert.getTitle())
                .message(alert.getMessage())
                .firstOccurredAt(alert.getFirstOccurredAt())
                .lastOccurredAt(alert.getLastOccurredAt())
                .build();
    }
}
