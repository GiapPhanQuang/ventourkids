package com.ventourkids.features.booking.entity;

import com.fasterxml.jackson.databind.JsonNode;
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

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "tour_cancellations")
public class TourCancellation {

    @Id
    private UUID id;

    @Column(name = "booking_id", nullable = false)
    private UUID bookingId;

    @Column(name = "operation_plan_id")
    private UUID operationPlanId;

    @Column(name = "contract_id")
    private UUID contractId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private TourCancellationStatus status = TourCancellationStatus.REQUESTED;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private TourCancellationGrounds grounds = TourCancellationGrounds.SCHOOL;

    @Column(name = "days_until_tour")
    private Integer daysUntilTour;

    @Enumerated(EnumType.STRING)
    @Column(name = "policy_band", length = 16)
    private TourCancellationPolicyBand policyBand;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "policy_snapshot", columnDefinition = "jsonb", nullable = false)
    private JsonNode policySnapshot;

    @Column(name = "deposit_amount", precision = 14, scale = 2)
    private BigDecimal depositAmount;

    @Column(name = "amount_paid", precision = 14, scale = 2)
    private BigDecimal amountPaid;

    @Column(name = "fixed_fee", precision = 14, scale = 2, nullable = false)
    private BigDecimal fixedFee = BigDecimal.ZERO;

    @Column(name = "non_refundable_cost", precision = 14, scale = 2, nullable = false)
    private BigDecimal nonRefundableCost = BigDecimal.ZERO;

    @Column(name = "suggested_refund", precision = 14, scale = 2)
    private BigDecimal suggestedRefund;

    @Column(name = "actual_refund", precision = 14, scale = 2)
    private BigDecimal actualRefund;

    @Column(length = 3000)
    private String reason;

    @Column(name = "requested_by", length = 255)
    private String requestedBy;

    @Column(name = "request_channel", length = 40)
    private String requestChannel;

    @Column(name = "requested_by_account_id")
    private UUID requestedByAccountId;

    @Column(name = "executed_by_account_id")
    private UUID executedByAccountId;

    @Column(name = "rejected_by_account_id")
    private UUID rejectedByAccountId;

    @Column(name = "rejection_reason", length = 2000)
    private String rejectionReason;

    @Column(name = "executed_at")
    private Instant executedAt;

    @Column(name = "rejected_at")
    private Instant rejectedAt;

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
        if (fixedFee == null) {
            fixedFee = BigDecimal.ZERO;
        }
        if (nonRefundableCost == null) {
            nonRefundableCost = BigDecimal.ZERO;
        }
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

    public UUID getBookingId() {
        return bookingId;
    }

    public void setBookingId(UUID bookingId) {
        this.bookingId = bookingId;
    }

    public UUID getOperationPlanId() {
        return operationPlanId;
    }

    public void setOperationPlanId(UUID operationPlanId) {
        this.operationPlanId = operationPlanId;
    }

    public UUID getContractId() {
        return contractId;
    }

    public void setContractId(UUID contractId) {
        this.contractId = contractId;
    }

    public TourCancellationStatus getStatus() {
        return status;
    }

    public void setStatus(TourCancellationStatus status) {
        this.status = status;
    }

    public TourCancellationGrounds getGrounds() {
        return grounds;
    }

    public void setGrounds(TourCancellationGrounds grounds) {
        this.grounds = grounds;
    }

    public Integer getDaysUntilTour() {
        return daysUntilTour;
    }

    public void setDaysUntilTour(Integer daysUntilTour) {
        this.daysUntilTour = daysUntilTour;
    }

    public TourCancellationPolicyBand getPolicyBand() {
        return policyBand;
    }

    public void setPolicyBand(TourCancellationPolicyBand policyBand) {
        this.policyBand = policyBand;
    }

    public JsonNode getPolicySnapshot() {
        return policySnapshot;
    }

    public void setPolicySnapshot(JsonNode policySnapshot) {
        this.policySnapshot = policySnapshot;
    }

    public BigDecimal getDepositAmount() {
        return depositAmount;
    }

    public void setDepositAmount(BigDecimal depositAmount) {
        this.depositAmount = depositAmount;
    }

    public BigDecimal getAmountPaid() {
        return amountPaid;
    }

    public void setAmountPaid(BigDecimal amountPaid) {
        this.amountPaid = amountPaid;
    }

    public BigDecimal getFixedFee() {
        return fixedFee;
    }

    public void setFixedFee(BigDecimal fixedFee) {
        this.fixedFee = fixedFee;
    }

    public BigDecimal getNonRefundableCost() {
        return nonRefundableCost;
    }

    public void setNonRefundableCost(BigDecimal nonRefundableCost) {
        this.nonRefundableCost = nonRefundableCost;
    }

    public BigDecimal getSuggestedRefund() {
        return suggestedRefund;
    }

    public void setSuggestedRefund(BigDecimal suggestedRefund) {
        this.suggestedRefund = suggestedRefund;
    }

    public BigDecimal getActualRefund() {
        return actualRefund;
    }

    public void setActualRefund(BigDecimal actualRefund) {
        this.actualRefund = actualRefund;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public String getRequestedBy() {
        return requestedBy;
    }

    public void setRequestedBy(String requestedBy) {
        this.requestedBy = requestedBy;
    }

    public String getRequestChannel() {
        return requestChannel;
    }

    public void setRequestChannel(String requestChannel) {
        this.requestChannel = requestChannel;
    }

    public UUID getRequestedByAccountId() {
        return requestedByAccountId;
    }

    public void setRequestedByAccountId(UUID requestedByAccountId) {
        this.requestedByAccountId = requestedByAccountId;
    }

    public UUID getExecutedByAccountId() {
        return executedByAccountId;
    }

    public void setExecutedByAccountId(UUID executedByAccountId) {
        this.executedByAccountId = executedByAccountId;
    }

    public UUID getRejectedByAccountId() {
        return rejectedByAccountId;
    }

    public void setRejectedByAccountId(UUID rejectedByAccountId) {
        this.rejectedByAccountId = rejectedByAccountId;
    }

    public String getRejectionReason() {
        return rejectionReason;
    }

    public void setRejectionReason(String rejectionReason) {
        this.rejectionReason = rejectionReason;
    }

    public Instant getExecutedAt() {
        return executedAt;
    }

    public void setExecutedAt(Instant executedAt) {
        this.executedAt = executedAt;
    }

    public Instant getRejectedAt() {
        return rejectedAt;
    }

    public void setRejectedAt(Instant rejectedAt) {
        this.rejectedAt = rejectedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
