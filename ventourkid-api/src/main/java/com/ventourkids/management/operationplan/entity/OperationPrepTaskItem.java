package com.ventourkids.management.operationplan.entity;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.Instant;
import java.util.UUID;

/**
 * A checklist/prep item for an operation plan (EDS-002 §2/§4) — either SEEDED from a
 * {@code booking_additional_items} line marked {@code ops_relevant=true}, or MANUAL (operator-added).
 * {@code important=true} tasks must be DONE before the plan can reach READY (gate G-PREP); regular
 * tasks left un-DONE only warn, they don't block.
 *
 * <p>Plain value object (NOT a JPA {@code @Entity}) — stored as one element of the
 * {@code operation_plans.prep_tasks} jsonb array (see {@link OperationPlan#getPrepTasks()}), not a
 * dedicated table. Each item is addressed by its own {@code id} for individual status updates.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class OperationPrepTaskItem {
    private UUID id;
    private String title;
    private String description;
    private String note;
    private OperationPrepTaskCategory category;
    private Integer quantity;
    private OperationPrepTaskStatus status = OperationPrepTaskStatus.TODO;
    private OperationPrepTaskSource source = OperationPrepTaskSource.MANUAL;
    /** Link về booking_additional_items khi source=SEEDED — null khi MANUAL. */
    private UUID sourceServiceItemId;
    private boolean important;
    private Integer dueOffsetDays;
    private UUID assigneeAccountId;
    private Instant createdAt;
    private Instant updatedAt;

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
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

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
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

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
