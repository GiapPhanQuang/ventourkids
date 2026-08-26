package com.ventourkids.management.operationplan.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * A concrete stop in an operation plan's timeline. Seeded from {@code booking_itinerary_items}
 * of the accepted booking version when the plan is created (ADR-OPPLAN-state-machine-and-seed §D2),
 * then fine-tuned by the operator. {@code id} is the system-wide {@code checkpoint_id} (F1).
 * Cross-context references (plan, activity) are raw UUIDs per ADR-01.
 */
@Entity
@Table(name = "operation_checkpoints")
public class OperationCheckpoint {
    @Id
    private UUID id;

    @Column(name = "operation_plan_id", nullable = false)
    private UUID operationPlanId;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    /** NORMAL / PICKUP / DROPOFF / MEAL (khớp CHECK ở V44). */
    @Column(name = "kind", nullable = false, length = 20)
    private String kind = "NORMAL";

    /** null cho slot PICKUP/DROPOFF/MEAL phi-catalog. */
    @Column(name = "activity_id")
    private UUID activityId;

    /**
     * Destination this stop belongs to. Seeded from activity; required for free-form
     * operator-added CONTENT (activity_id may be null).
     */
    @Column(name = "destination_id")
    private UUID destinationId;

    @Column(name = "name", nullable = false, length = 200)
    private String name;

    @Column(name = "description", columnDefinition = "text")
    private String description;

    @Column(name = "planned_start")
    private Instant plannedStart;

    @Column(name = "latitude")
    private Double latitude;

    @Column(name = "longitude")
    private Double longitude;

    /** G17 — xác nhận đã kiểm tra dị ứng thực phẩm tại checkpoint MEAL. */
    @Column(name = "meal_allergy_confirmed_at")
    private Instant mealAllergyConfirmedAt;

    @Column(name = "meal_allergy_confirmed_by")
    private UUID mealAllergyConfirmedBy;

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
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = Instant.now();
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

    public int getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(int sortOrder) {
        this.sortOrder = sortOrder;
    }

    public String getKind() {
        return kind;
    }

    public void setKind(String kind) {
        this.kind = kind;
    }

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

    public Instant getPlannedStart() {
        return plannedStart;
    }

    public void setPlannedStart(Instant plannedStart) {
        this.plannedStart = plannedStart;
    }

    public Double getLatitude() {
        return latitude;
    }

    public void setLatitude(Double latitude) {
        this.latitude = latitude;
    }

    public Double getLongitude() {
        return longitude;
    }

    public void setLongitude(Double longitude) {
        this.longitude = longitude;
    }

    public Instant getMealAllergyConfirmedAt() {
        return mealAllergyConfirmedAt;
    }

    public void setMealAllergyConfirmedAt(Instant mealAllergyConfirmedAt) {
        this.mealAllergyConfirmedAt = mealAllergyConfirmedAt;
    }

    public UUID getMealAllergyConfirmedBy() {
        return mealAllergyConfirmedBy;
    }

    public void setMealAllergyConfirmedBy(UUID mealAllergyConfirmedBy) {
        this.mealAllergyConfirmedBy = mealAllergyConfirmedBy;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
