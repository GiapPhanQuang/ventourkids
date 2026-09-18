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
import java.util.UUID;

@Entity
@Table(name = "tour_settlements")
public class TourSettlement {

    @Id
    private UUID id;

    @Column(name = "operation_plan_id", nullable = false, unique = true)
    private UUID operationPlanId;

    @Column(name = "booking_id", nullable = false)
    private UUID bookingId;

    @Column(name = "contract_id")
    private UUID contractId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "contracted", columnDefinition = "jsonb", nullable = false)
    private SettlementMoneySnapshot contracted = new SettlementMoneySnapshot();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "actual", columnDefinition = "jsonb", nullable = false)
    private SettlementMoneySnapshot actual = new SettlementMoneySnapshot();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "billed", columnDefinition = "jsonb", nullable = false)
    private SettlementMoneySnapshot billed = new SettlementMoneySnapshot();

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private TourSettlementStatus status = TourSettlementStatus.DRAFT;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private TourSettlementOutcome outcome = TourSettlementOutcome.PENDING;

    @Column(length = 3000)
    private String note;

    @Column(name = "confirmed_by")
    private UUID confirmedBy;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    @Column(name = "appendix_html", columnDefinition = "text")
    private String appendixHtml;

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
        if (status == null) {
            status = TourSettlementStatus.DRAFT;
        }
        if (outcome == null) {
            outcome = TourSettlementOutcome.PENDING;
        }
        if (contracted == null) {
            contracted = new SettlementMoneySnapshot();
        }
        if (actual == null) {
            actual = new SettlementMoneySnapshot();
        }
        if (billed == null) {
            billed = new SettlementMoneySnapshot();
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

    public UUID getBookingId() {
        return bookingId;
    }

    public void setBookingId(UUID bookingId) {
        this.bookingId = bookingId;
    }

    public UUID getContractId() {
        return contractId;
    }

    public void setContractId(UUID contractId) {
        this.contractId = contractId;
    }

    public SettlementMoneySnapshot getContracted() {
        return contracted;
    }

    public void setContracted(SettlementMoneySnapshot contracted) {
        this.contracted = contracted;
    }

    public SettlementMoneySnapshot getActual() {
        return actual;
    }

    public void setActual(SettlementMoneySnapshot actual) {
        this.actual = actual;
    }

    public SettlementMoneySnapshot getBilled() {
        return billed;
    }

    public void setBilled(SettlementMoneySnapshot billed) {
        this.billed = billed;
    }

    public TourSettlementStatus getStatus() {
        return status;
    }

    public void setStatus(TourSettlementStatus status) {
        this.status = status;
    }

    public TourSettlementOutcome getOutcome() {
        return outcome;
    }

    public void setOutcome(TourSettlementOutcome outcome) {
        this.outcome = outcome;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }

    public UUID getConfirmedBy() {
        return confirmedBy;
    }

    public void setConfirmedBy(UUID confirmedBy) {
        this.confirmedBy = confirmedBy;
    }

    public Instant getConfirmedAt() {
        return confirmedAt;
    }

    public void setConfirmedAt(Instant confirmedAt) {
        this.confirmedAt = confirmedAt;
    }

    public String getAppendixHtml() {
        return appendixHtml;
    }

    public void setAppendixHtml(String appendixHtml) {
        this.appendixHtml = appendixHtml;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
