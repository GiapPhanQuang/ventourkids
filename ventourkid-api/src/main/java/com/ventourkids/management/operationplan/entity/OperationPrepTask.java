package com.ventourkids.management.operationplan.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * A checklist/prep item for an operation plan (EDS-002 §2/§4) — either SEEDED from a
 * {@code booking_additional_items} line marked {@code ops_relevant=true}, or MANUAL (operator-added).
 * {@code important=true} tasks must be DONE before the plan can reach READY (gate G-PREP); regular
 * tasks left un-DONE only warn, they don't block.
 */
@Entity
@Table(name = "operation_prep_tasks")
public class OperationPrepTask {
    @Id
    private UUID id;

    @Column(name = "operation_plan_id", nullable = false)
    private UUID operationPlanId;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(length = 1000)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private OperationPrepTaskCategory category;

    private Integer quantity;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OperationPrepTaskStatus status = OperationPrepTaskStatus.TODO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OperationPrepTaskSource source = OperationPrepTaskSource.MANUAL;

    /** Link về booking_additional_items khi source=SEEDED — null khi MANUAL. */
    @Column(name = "source_service_item_id")
    private UUID sourceServiceItemId;

    @Column(nullable = false)
    private boolean important = false;

    @Column(name = "due_offset_days")
    private Integer dueOffsetDays;

    @Column(name = "assignee_account_id")
    private UUID assigneeAccountId;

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

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public OperationPrepTaskCategory getCategory() {
        return category;
    }

    public void setCategory(OperationPrepTaskCategory category) {
        this.category = category;
    }

    public Integer getQuantity() {
        return quantity;
    }

    public void setQuantity(Integer quantity) {
        this.quantity = quantity;
    }

    public OperationPrepTaskStatus getStatus() {
        return status;
    }

    public void setStatus(OperationPrepTaskStatus status) {
        this.status = status;
    }

    public OperationPrepTaskSource getSource() {
        return source;
    }

    public void setSource(OperationPrepTaskSource source) {
        this.source = source;
    }

    public UUID getSourceServiceItemId() {
        return sourceServiceItemId;
    }

    public void setSourceServiceItemId(UUID sourceServiceItemId) {
        this.sourceServiceItemId = sourceServiceItemId;
    }

    public boolean isImportant() {
        return important;
    }

    public void setImportant(boolean important) {
        this.important = important;
    }

    public Integer getDueOffsetDays() {
        return dueOffsetDays;
    }

    public void setDueOffsetDays(Integer dueOffsetDays) {
        this.dueOffsetDays = dueOffsetDays;
    }

    public UUID getAssigneeAccountId() {
        return assigneeAccountId;
    }

    public void setAssigneeAccountId(UUID assigneeAccountId) {
        this.assigneeAccountId = assigneeAccountId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
