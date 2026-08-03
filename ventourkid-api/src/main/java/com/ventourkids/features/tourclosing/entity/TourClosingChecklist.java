package com.ventourkids.features.tourclosing.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "tour_closing_checklists")
public class TourClosingChecklist {

    @Id
    private UUID id;

    @Column(name = "operation_plan_id", nullable = false, unique = true)
    private UUID operationPlanId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private TourClosingStatus status = TourClosingStatus.IN_PROGRESS;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "gates", columnDefinition = "jsonb", nullable = false)
    private ClosingGates gates = ClosingGates.template();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "report_snapshot", columnDefinition = "jsonb")
    private Map<String, Object> reportSnapshot;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "feedbacks", columnDefinition = "jsonb", nullable = false)
    private List<Map<String, Object>> feedbacks = new ArrayList<>();

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "completed_by")
    private UUID completedBy;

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
        if (gates == null) {
            gates = ClosingGates.template();
        }
        if (feedbacks == null) {
            feedbacks = new ArrayList<>();
        }
        if (status == null) {
            status = TourClosingStatus.IN_PROGRESS;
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

    public TourClosingStatus getStatus() {
        return status;
    }

    public void setStatus(TourClosingStatus status) {
        this.status = status;
    }

    public ClosingGates getGates() {
        return gates;
    }

    public void setGates(ClosingGates gates) {
        this.gates = gates != null ? gates : ClosingGates.template();
    }

    public Map<String, Object> getReportSnapshot() {
        return reportSnapshot;
    }

    public void setReportSnapshot(Map<String, Object> reportSnapshot) {
        this.reportSnapshot = reportSnapshot;
    }

    public List<Map<String, Object>> getFeedbacks() {
        return feedbacks;
    }

    public void setFeedbacks(List<Map<String, Object>> feedbacks) {
        this.feedbacks = feedbacks != null ? feedbacks : new ArrayList<>();
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(Instant completedAt) {
        this.completedAt = completedAt;
    }

    public UUID getCompletedBy() {
        return completedBy;
    }

    public void setCompletedBy(UUID completedBy) {
        this.completedBy = completedBy;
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
