package com.ventourkids.management.operationplan.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

/**
 * Operational item on the op-plan itinerary spine
 * (ATTENDANCE / LIVESTREAM / VEHICLE_INSPECTION / ACTUAL_HEADCOUNT).
 * Kind-specific JSON lives in dedicated columns — not a shared config bag.
 */
@Entity
@Table(name = "operation_plan_items")
public class OperationPlanItem {
    @Id
    private UUID id;

    @Column(name = "operation_plan_id", nullable = false)
    private UUID operationPlanId;

    /** ATTENDANCE | LIVESTREAM | VEHICLE_INSPECTION | ACTUAL_HEADCOUNT */
    @Column(name = "item_kind", nullable = false, length = 20)
    private String itemKind;

    @Column(name = "anchor_checkpoint_id")
    private UUID anchorCheckpointId;

    @Column(name = "activity_id")
    private UUID activityId;

    @Column(name = "operation_vehicle_id")
    private UUID operationVehicleId;

    @Column(name = "required", nullable = false)
    private boolean required;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "planned_start")
    private Instant plannedStart;

    @Column(name = "planned_end")
    private Instant plannedEnd;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "attendance_config", columnDefinition = "jsonb", nullable = false)
    private String attendanceConfig = "{}";

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "livestream_config", columnDefinition = "jsonb", nullable = false)
    private String livestreamConfig = "{}";

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "vehicle_inspection_config", columnDefinition = "jsonb", nullable = false)
    private String vehicleInspectionConfig = "{}";

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "actual_headcount_config", columnDefinition = "jsonb", nullable = false)
    private String actualHeadcountConfig = "{}";

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void prePersist() {
        Instant now = Instant.now();
        if (id == null) {
            id = UUID.randomUUID();
        }
        attendanceConfig = blankToEmptyJson(attendanceConfig);
        livestreamConfig = blankToEmptyJson(livestreamConfig);
        vehicleInspectionConfig = blankToEmptyJson(vehicleInspectionConfig);
        actualHeadcountConfig = blankToEmptyJson(actualHeadcountConfig);
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = Instant.now();
        attendanceConfig = blankToEmptyJson(attendanceConfig);
        livestreamConfig = blankToEmptyJson(livestreamConfig);
        vehicleInspectionConfig = blankToEmptyJson(vehicleInspectionConfig);
        actualHeadcountConfig = blankToEmptyJson(actualHeadcountConfig);
    }

    /** Active JSON for this item's kind (API / callers that don't care about the column name). */
    public String getActiveConfig() {
        if ("ATTENDANCE".equalsIgnoreCase(itemKind)) {
            return blankToEmptyJson(attendanceConfig);
        }
        if ("LIVESTREAM".equalsIgnoreCase(itemKind)) {
            return blankToEmptyJson(livestreamConfig);
        }
        if ("VEHICLE_INSPECTION".equalsIgnoreCase(itemKind)) {
            return blankToEmptyJson(vehicleInspectionConfig);
        }
        if ("ACTUAL_HEADCOUNT".equalsIgnoreCase(itemKind)) {
            return blankToEmptyJson(actualHeadcountConfig);
        }
        return "{}";
    }

    public void setActiveConfig(String configJson) {
        String normalized = blankToEmptyJson(configJson);
        if ("ATTENDANCE".equalsIgnoreCase(itemKind)) {
            attendanceConfig = normalized;
            return;
        }
        if ("LIVESTREAM".equalsIgnoreCase(itemKind)) {
            livestreamConfig = normalized;
            return;
        }
        if ("VEHICLE_INSPECTION".equalsIgnoreCase(itemKind)) {
            vehicleInspectionConfig = normalized;
            return;
        }
        if ("ACTUAL_HEADCOUNT".equalsIgnoreCase(itemKind)) {
            actualHeadcountConfig = normalized;
        }
    }

    private static String blankToEmptyJson(String value) {
        return value == null || value.isBlank() ? "{}" : value;
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public UUID getOperationPlanId() {
        return operationPlanId;
    }

    public void setOperationPlanId(UUID operationPlanId) {
        this.operationPlanId = operationPlanId;
    }

    public String getItemKind() {
        return itemKind;
    }

    public void setItemKind(String itemKind) {
        this.itemKind = itemKind;
    }

    public UUID getAnchorCheckpointId() {
        return anchorCheckpointId;
    }

    public void setAnchorCheckpointId(UUID anchorCheckpointId) {
        this.anchorCheckpointId = anchorCheckpointId;
    }

    public UUID getActivityId() {
        return activityId;
    }

    public void setActivityId(UUID activityId) {
        this.activityId = activityId;
    }

    public UUID getOperationVehicleId() {
        return operationVehicleId;
    }

    public void setOperationVehicleId(UUID operationVehicleId) {
        this.operationVehicleId = operationVehicleId;
    }

    public boolean isRequired() {
        return required;
    }

    public void setRequired(boolean required) {
        this.required = required;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public Instant getPlannedStart() {
        return plannedStart;
    }

    public void setPlannedStart(Instant plannedStart) {
        this.plannedStart = plannedStart;
    }

    public Instant getPlannedEnd() {
        return plannedEnd;
    }

    public void setPlannedEnd(Instant plannedEnd) {
        this.plannedEnd = plannedEnd;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(int sortOrder) {
        this.sortOrder = sortOrder;
    }

    public String getAttendanceConfig() {
        return blankToEmptyJson(attendanceConfig);
    }

    public void setAttendanceConfig(String attendanceConfig) {
        this.attendanceConfig = blankToEmptyJson(attendanceConfig);
    }

    public String getLivestreamConfig() {
        return blankToEmptyJson(livestreamConfig);
    }

    public void setLivestreamConfig(String livestreamConfig) {
        this.livestreamConfig = blankToEmptyJson(livestreamConfig);
    }

    public String getVehicleInspectionConfig() {
        return blankToEmptyJson(vehicleInspectionConfig);
    }

    public void setVehicleInspectionConfig(String vehicleInspectionConfig) {
        this.vehicleInspectionConfig = blankToEmptyJson(vehicleInspectionConfig);
    }

    public String getActualHeadcountConfig() {
        return blankToEmptyJson(actualHeadcountConfig);
    }

    public void setActualHeadcountConfig(String actualHeadcountConfig) {
        this.actualHeadcountConfig = blankToEmptyJson(actualHeadcountConfig);
    }

    /** @deprecated use {@link #getActiveConfig()} or kind-specific getters */
    @Deprecated
    public String getConfig() {
        return getActiveConfig();
    }

    /** @deprecated use {@link #setActiveConfig(String)} or kind-specific setters */
    @Deprecated
    public void setConfig(String config) {
        setActiveConfig(config);
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
