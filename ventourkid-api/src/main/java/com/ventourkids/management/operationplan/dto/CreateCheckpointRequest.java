package com.ventourkids.management.operationplan.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Operator thêm CONTENT checkpoint vào điểm đến đã có trên plan.
 * <ul>
 *   <li>Catalog: {@code activityId} (ACTIVE, cùng destination đã có trên plan).</li>
 *   <li>Tự do: {@code destinationId} + {@code name} (không tạo destination mới).</li>
 * </ul>
 */
public class CreateCheckpointRequest {
    private UUID activityId;
    /** Bắt buộc khi không chọn catalog activity — phải là destination đã có trên plan. */
    private UUID destinationId;
    private Instant plannedStart;
    private String name;
    private String description;
    /** Chèn ngay sau checkpoint này (cùng destination). Null = sau CONTENT cuối của destination. */
    private UUID afterCheckpointId;

    public UUID getActivityId() {
        return activityId;
    }

    public void setActivityId(UUID activityId) {
        this.activityId = activityId;
    }

    public UUID getDestinationId() {
        return destinationId;
    }

    public void setDestinationId(UUID destinationId) {
        this.destinationId = destinationId;
    }

    public Instant getPlannedStart() {
        return plannedStart;
    }

    public void setPlannedStart(Instant plannedStart) {
        this.plannedStart = plannedStart;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public UUID getAfterCheckpointId() {
        return afterCheckpointId;
    }

    public void setAfterCheckpointId(UUID afterCheckpointId) {
        this.afterCheckpointId = afterCheckpointId;
    }
}
