package com.ventourkids.features.tourclosing.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * JSONB {@code gates} payload. Report gate is tracked but does <strong>not</strong> block READY (Phase A / BR-105).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class ClosingGates {

    private FinalAttendanceGate finalAttendance = FinalAttendanceGate.empty();
    private HandoverGate handover = HandoverGate.empty();
    private DevicesGate devices = DevicesGate.empty();
    private IncidentsGate incidents = IncidentsGate.empty();
    private ReportGate report = ReportGate.empty();

    public static ClosingGates template() {
        return new ClosingGates();
    }

    @JsonIgnore
    public boolean hardGatesOk() {
        return finalAttendance.isOk()
                && handover.isOk()
                && devices.isOk()
                && incidents.isOk();
    }

    public FinalAttendanceGate getFinalAttendance() {
        return finalAttendance;
    }

    public void setFinalAttendance(FinalAttendanceGate finalAttendance) {
        this.finalAttendance = finalAttendance != null ? finalAttendance : FinalAttendanceGate.empty();
    }

    public HandoverGate getHandover() {
        return handover;
    }

    public void setHandover(HandoverGate handover) {
        this.handover = handover != null ? handover : HandoverGate.empty();
    }

    public DevicesGate getDevices() {
        return devices;
    }

    public void setDevices(DevicesGate devices) {
        this.devices = devices != null ? devices : DevicesGate.empty();
    }

    public IncidentsGate getIncidents() {
        return incidents;
    }

    public void setIncidents(IncidentsGate incidents) {
        this.incidents = incidents != null ? incidents : IncidentsGate.empty();
    }

    public ReportGate getReport() {
        return report;
    }

    public void setReport(ReportGate report) {
        this.report = report != null ? report : ReportGate.empty();
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class FinalAttendanceGate {
        private boolean ok;
        private UUID sessionId;
        private int expected;
        private int present;
        private int absent;
        private int pending;
        private List<Map<String, Object>> discrepancies = new ArrayList<>();
        private Instant confirmedAt;
        private UUID confirmedBy;

        public static FinalAttendanceGate empty() {
            return new FinalAttendanceGate();
        }

        public boolean isOk() {
            return ok;
        }

        public void setOk(boolean ok) {
            this.ok = ok;
        }

        public UUID getSessionId() {
            return sessionId;
        }

        public void setSessionId(UUID sessionId) {
            this.sessionId = sessionId;
        }

        public int getExpected() {
            return expected;
        }

        public void setExpected(int expected) {
            this.expected = expected;
        }

        public int getPresent() {
            return present;
        }

        public void setPresent(int present) {
            this.present = present;
        }

        public int getAbsent() {
            return absent;
        }

        public void setAbsent(int absent) {
            this.absent = absent;
        }

        public int getPending() {
            return pending;
        }

        public void setPending(int pending) {
            this.pending = pending;
        }

        public List<Map<String, Object>> getDiscrepancies() {
            return discrepancies;
        }

        public void setDiscrepancies(List<Map<String, Object>> discrepancies) {
            this.discrepancies = discrepancies != null ? discrepancies : new ArrayList<>();
        }

        public Instant getConfirmedAt() {
            return confirmedAt;
        }

        public void setConfirmedAt(Instant confirmedAt) {
            this.confirmedAt = confirmedAt;
        }

        public UUID getConfirmedBy() {
            return confirmedBy;
        }

        public void setConfirmedBy(UUID confirmedBy) {
            this.confirmedBy = confirmedBy;
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class HandoverGate {
        private boolean ok;
        private List<HandoverVehicleEntry> byVehicle = new ArrayList<>();

        public static HandoverGate empty() {
            return new HandoverGate();
        }

        public boolean isOk() {
            return ok;
        }

        public void setOk(boolean ok) {
            this.ok = ok;
        }

        public List<HandoverVehicleEntry> getByVehicle() {
            return byVehicle;
        }

        public void setByVehicle(List<HandoverVehicleEntry> byVehicle) {
            this.byVehicle = byVehicle != null ? byVehicle : new ArrayList<>();
        }

        public void recomputeOk() {
            // Accepted confirmation: DROPOFF (auto) or MANUAL (operator fallback).
            // Legacy confirmed rows without source are treated as MANUAL after normalize.
            this.ok = !byVehicle.isEmpty()
                    && byVehicle.stream().allMatch(HandoverVehicleEntry::isAcceptedConfirmation);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class HandoverVehicleEntry {
        private UUID operationVehicleId;
        private String label;
        private String plateNumber;
        private boolean confirmed;
        /** {@code DROPOFF} auto from guide checkpoint, or {@code MANUAL} operator/teacher confirm. */
        private String confirmedSource;
        private Instant confirmedAt;
        private UUID confirmedBy;

        public UUID getOperationVehicleId() {
            return operationVehicleId;
        }

        public void setOperationVehicleId(UUID operationVehicleId) {
            this.operationVehicleId = operationVehicleId;
        }

        public String getLabel() {
            return label;
        }

        public void setLabel(String label) {
            this.label = label;
        }

        public String getPlateNumber() {
            return plateNumber;
        }

        public void setPlateNumber(String plateNumber) {
            this.plateNumber = plateNumber;
        }

        public boolean isConfirmed() {
            return confirmed;
        }

        public void setConfirmed(boolean confirmed) {
            this.confirmed = confirmed;
        }

        public String getConfirmedSource() {
            return confirmedSource;
        }

        public void setConfirmedSource(String confirmedSource) {
            this.confirmedSource = confirmedSource;
        }

        /** Computed helper — must not be persisted into JSONB (Jackson would write {@code dropoffConfirmed}). */
        @JsonIgnore
        public boolean isDropoffConfirmed() {
            return confirmed && "DROPOFF".equalsIgnoreCase(confirmedSource);
        }

        /** Computed helper — must not be persisted into JSONB. */
        @JsonIgnore
        public boolean isAcceptedConfirmation() {
            if (!confirmed) {
                return false;
            }
            if (confirmedSource == null || confirmedSource.isBlank()) {
                // Legacy rows confirmed before confirmedSource existed — count as MANUAL, not DROPOFF.
                return true;
            }
            return "DROPOFF".equalsIgnoreCase(confirmedSource)
                    || "MANUAL".equalsIgnoreCase(confirmedSource);
        }

        public Instant getConfirmedAt() {
            return confirmedAt;
        }

        public void setConfirmedAt(Instant confirmedAt) {
            this.confirmedAt = confirmedAt;
        }

        public UUID getConfirmedBy() {
            return confirmedBy;
        }

        public void setConfirmedBy(UUID confirmedBy) {
            this.confirmedBy = confirmedBy;
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class DevicesGate {
        private boolean ok;
        private List<String> expectedCodes = new ArrayList<>();
        private List<String> returnedCodes = new ArrayList<>();
        private List<UUID> returnedAssignmentIds = new ArrayList<>();
        /** Per-device return progress (seeded from active assignments / vehicle tracker codes). */
        private List<DeviceReturnEntry> byDevice = new ArrayList<>();
        private UUID inspectedBy;
        private Instant inspectedAt;

        public static DevicesGate empty() {
            return new DevicesGate();
        }

        public boolean isOk() {
            return ok;
        }

        public void setOk(boolean ok) {
            this.ok = ok;
        }

        public List<String> getExpectedCodes() {
            return expectedCodes;
        }

        public void setExpectedCodes(List<String> expectedCodes) {
            this.expectedCodes = expectedCodes != null ? expectedCodes : new ArrayList<>();
        }

        public List<String> getReturnedCodes() {
            return returnedCodes;
        }

        public void setReturnedCodes(List<String> returnedCodes) {
            this.returnedCodes = returnedCodes != null ? returnedCodes : new ArrayList<>();
        }

        public List<UUID> getReturnedAssignmentIds() {
            return returnedAssignmentIds;
        }

        public void setReturnedAssignmentIds(List<UUID> returnedAssignmentIds) {
            this.returnedAssignmentIds = returnedAssignmentIds != null ? returnedAssignmentIds : new ArrayList<>();
        }

        public List<DeviceReturnEntry> getByDevice() {
            return byDevice;
        }

        public void setByDevice(List<DeviceReturnEntry> byDevice) {
            this.byDevice = byDevice != null ? byDevice : new ArrayList<>();
        }

        public void recomputeOk() {
            if (byDevice.isEmpty()) {
                // No GPS expected on this tour — gate passes.
                this.ok = expectedCodes.isEmpty();
                return;
            }
            this.ok = byDevice.stream().allMatch(DeviceReturnEntry::isReturned);
        }

        public UUID getInspectedBy() {
            return inspectedBy;
        }

        public void setInspectedBy(UUID inspectedBy) {
            this.inspectedBy = inspectedBy;
        }

        public Instant getInspectedAt() {
            return inspectedAt;
        }

        public void setInspectedAt(Instant inspectedAt) {
            this.inspectedAt = inspectedAt;
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class DeviceReturnEntry {
        private UUID assignmentId;
        private UUID deviceId;
        private String deviceCode;
        private String label;
        private UUID operationVehicleId;
        private boolean returned;
        /** {@code QR} scan or {@code MANUAL} typed code. */
        private String returnedSource;
        private Instant returnedAt;
        private UUID returnedBy;

        public UUID getAssignmentId() {
            return assignmentId;
        }

        public void setAssignmentId(UUID assignmentId) {
            this.assignmentId = assignmentId;
        }

        public UUID getDeviceId() {
            return deviceId;
        }

        public void setDeviceId(UUID deviceId) {
            this.deviceId = deviceId;
        }

        public String getDeviceCode() {
            return deviceCode;
        }

        public void setDeviceCode(String deviceCode) {
            this.deviceCode = deviceCode;
        }

        public String getLabel() {
            return label;
        }

        public void setLabel(String label) {
            this.label = label;
        }

        public UUID getOperationVehicleId() {
            return operationVehicleId;
        }

        public void setOperationVehicleId(UUID operationVehicleId) {
            this.operationVehicleId = operationVehicleId;
        }

        public boolean isReturned() {
            return returned;
        }

        public void setReturned(boolean returned) {
            this.returned = returned;
        }

        public String getReturnedSource() {
            return returnedSource;
        }

        public void setReturnedSource(String returnedSource) {
            this.returnedSource = returnedSource;
        }

        public Instant getReturnedAt() {
            return returnedAt;
        }

        public void setReturnedAt(Instant returnedAt) {
            this.returnedAt = returnedAt;
        }

        public UUID getReturnedBy() {
            return returnedBy;
        }

        public void setReturnedBy(UUID returnedBy) {
            this.returnedBy = returnedBy;
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class IncidentsGate {
        private boolean ok;
        private int openCount;
        private List<UUID> openIncidentIds = new ArrayList<>();
        private Instant refreshedAt;

        public static IncidentsGate empty() {
            return new IncidentsGate();
        }

        public boolean isOk() {
            return ok;
        }

        public void setOk(boolean ok) {
            this.ok = ok;
        }

        public int getOpenCount() {
            return openCount;
        }

        public void setOpenCount(int openCount) {
            this.openCount = openCount;
        }

        public List<UUID> getOpenIncidentIds() {
            return openIncidentIds;
        }

        public void setOpenIncidentIds(List<UUID> openIncidentIds) {
            this.openIncidentIds = openIncidentIds != null ? openIncidentIds : new ArrayList<>();
        }

        public Instant getRefreshedAt() {
            return refreshedAt;
        }

        public void setRefreshedAt(Instant refreshedAt) {
            this.refreshedAt = refreshedAt;
        }
    }

    /** Tracked for Phase C; never included in {@link ClosingGates#hardGatesOk()}. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ReportGate {
        private boolean ok;
        private UUID approvedBy;
        private Instant approvedAt;
        private String rejectionReason;

        public static ReportGate empty() {
            return new ReportGate();
        }

        public boolean isOk() {
            return ok;
        }

        public void setOk(boolean ok) {
            this.ok = ok;
        }

        public UUID getApprovedBy() {
            return approvedBy;
        }

        public void setApprovedBy(UUID approvedBy) {
            this.approvedBy = approvedBy;
        }

        public Instant getApprovedAt() {
            return approvedAt;
        }

        public void setApprovedAt(Instant approvedAt) {
            this.approvedAt = approvedAt;
        }

        public String getRejectionReason() {
            return rejectionReason;
        }

        public void setRejectionReason(String rejectionReason) {
            this.rejectionReason = rejectionReason;
        }
    }

    /** Helper for ready-check API payloads. */
    @JsonIgnore
    public Map<String, Boolean> hardGateFlags() {
        Map<String, Boolean> map = new LinkedHashMap<>();
        map.put("finalAttendance", finalAttendance.isOk());
        map.put("handover", handover.isOk());
        map.put("devices", devices.isOk());
        map.put("incidents", incidents.isOk());
        return map;
    }
}
