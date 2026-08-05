package com.ventourkids.features.booking.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Enumerated;
import jakarta.persistence.EnumType;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Contract linked to a specific BookingVersion (not the Booking directly) — see ADR-02, ADR-04.
 * Status is independent from BookingStatus. A rejected Contract is kept (not deleted/updated);
 * a re-upload after rejection creates a NEW Contract row for the same bookingVersionId.
 */
@Entity
@Table(name = "contracts")
public class Contract {
    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "booking_version_id", nullable = false)
    private BookingVersion bookingVersion;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "contract_template_id")
    private ContractTemplate contractTemplate;

    /** Version của template lúc sinh hợp đồng — cặp (contract_template_id, template_version) là mốc đối chiếu diff (ADR-ALT-03). */
    @Column(name = "template_version")
    private Integer templateVersion;

    /** Snapshot điều khoản (body còn nguyên {{placeholder}}) — nguồn để diff với template. Null = hợp đồng tự soạn/legacy. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "clauses", columnDefinition = "jsonb")
    private List<ContractClauseSnapshot> clauses;

    /** Giá trị merge từ booking/đề xuất (ten_truong, don_gia...) — render lúc xuất file, không nằm trong diff. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "variables", columnDefinition = "jsonb")
    private Map<String, String> variables;

    @Column(columnDefinition = "text")
    private String content;

    /**
     * References {@code DocumentMetadata.id} (identity feature) for the uploaded signed file.
     * NOT a raw URL — presigned S3 URLs expire after 15 minutes (see AwsS3ContractStorageService),
     * so the URL must always be regenerated on read, never persisted.
     */
    @Column(name = "signed_document_id")
    private UUID signedDocumentId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private ContractStatus status = ContractStatus.DRAFT;

    @Column(name = "rejection_reason", length = 2000)
    private String rejectionReason;

    @Column(name = "submitted_at")
    private Instant submittedAt;

    @Column(name = "reviewed_by_tour_manager_profile_id")
    private UUID reviewedByTourManagerProfileId;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** OCR suggestion — not authoritative. */
    @Column(name = "ocr_total_amount", precision = 14, scale = 2)
    private BigDecimal ocrTotalAmount;

    @Column(name = "ocr_deposit_amount", precision = 14, scale = 2)
    private BigDecimal ocrDepositAmount;

    @Column(name = "ocr_currency", length = 8)
    private String ocrCurrency;

    @Column(name = "ocr_confidence", precision = 5, scale = 4)
    private BigDecimal ocrConfidence;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "ocr_raw_json", columnDefinition = "jsonb")
    private Map<String, Object> ocrRawJson;

    @Column(name = "ocr_extracted_at")
    private Instant ocrExtractedAt;

    /** Sales-confirmed amounts — source of truth for revenue. */
    @Column(name = "confirmed_total_amount", precision = 14, scale = 2)
    private BigDecimal confirmedTotalAmount;

    @Column(name = "confirmed_deposit_amount", precision = 14, scale = 2)
    private BigDecimal confirmedDepositAmount;

    @Column(name = "confirmed_currency", length = 8)
    private String confirmedCurrency;

    @Column(name = "amounts_confirmed_at")
    private Instant amountsConfirmedAt;

    @Column(name = "amounts_confirmed_by")
    private UUID amountsConfirmedBy;

    /** Set when finalize recognizes revenue from confirmed_total_amount. */
    @Column(name = "revenue_recognized_at")
    private Instant revenueRecognizedAt;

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

    public BookingVersion getBookingVersion() {
        return bookingVersion;
    }

    public void setBookingVersion(BookingVersion bookingVersion) {
        this.bookingVersion = bookingVersion;
    }

    public ContractTemplate getContractTemplate() {
        return contractTemplate;
    }

    public void setContractTemplate(ContractTemplate contractTemplate) {
        this.contractTemplate = contractTemplate;
    }

    public Integer getTemplateVersion() {
        return templateVersion;
    }

    public void setTemplateVersion(Integer templateVersion) {
        this.templateVersion = templateVersion;
    }

    public List<ContractClauseSnapshot> getClauses() {
        return clauses;
    }

    public void setClauses(List<ContractClauseSnapshot> clauses) {
        this.clauses = clauses;
    }

    public Map<String, String> getVariables() {
        return variables;
    }

    public void setVariables(Map<String, String> variables) {
        this.variables = variables;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public UUID getSignedDocumentId() {
        return signedDocumentId;
    }

    public void setSignedDocumentId(UUID signedDocumentId) {
        this.signedDocumentId = signedDocumentId;
    }

    public ContractStatus getStatus() {
        return status;
    }

    public void setStatus(ContractStatus status) {
        this.status = status;
    }

    public String getRejectionReason() {
        return rejectionReason;
    }

    public void setRejectionReason(String rejectionReason) {
        this.rejectionReason = rejectionReason;
    }

    public Instant getSubmittedAt() {
        return submittedAt;
    }

    public void setSubmittedAt(Instant submittedAt) {
        this.submittedAt = submittedAt;
    }

    public UUID getReviewedByTourManagerProfileId() {
        return reviewedByTourManagerProfileId;
    }

    public void setReviewedByTourManagerProfileId(UUID reviewedByTourManagerProfileId) {
        this.reviewedByTourManagerProfileId = reviewedByTourManagerProfileId;
    }

    public Instant getReviewedAt() {
        return reviewedAt;
    }

    public void setReviewedAt(Instant reviewedAt) {
        this.reviewedAt = reviewedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public BigDecimal getOcrTotalAmount() {
        return ocrTotalAmount;
    }

    public void setOcrTotalAmount(BigDecimal ocrTotalAmount) {
        this.ocrTotalAmount = ocrTotalAmount;
    }

    public BigDecimal getOcrDepositAmount() {
        return ocrDepositAmount;
    }

    public void setOcrDepositAmount(BigDecimal ocrDepositAmount) {
        this.ocrDepositAmount = ocrDepositAmount;
    }

    public String getOcrCurrency() {
        return ocrCurrency;
    }

    public void setOcrCurrency(String ocrCurrency) {
        this.ocrCurrency = ocrCurrency;
    }

    public BigDecimal getOcrConfidence() {
        return ocrConfidence;
    }

    public void setOcrConfidence(BigDecimal ocrConfidence) {
        this.ocrConfidence = ocrConfidence;
    }

    public Map<String, Object> getOcrRawJson() {
        return ocrRawJson;
    }

    public void setOcrRawJson(Map<String, Object> ocrRawJson) {
        this.ocrRawJson = ocrRawJson;
    }

    public Instant getOcrExtractedAt() {
        return ocrExtractedAt;
    }

    public void setOcrExtractedAt(Instant ocrExtractedAt) {
        this.ocrExtractedAt = ocrExtractedAt;
    }

    public BigDecimal getConfirmedTotalAmount() {
        return confirmedTotalAmount;
    }

    public void setConfirmedTotalAmount(BigDecimal confirmedTotalAmount) {
        this.confirmedTotalAmount = confirmedTotalAmount;
    }

    public BigDecimal getConfirmedDepositAmount() {
        return confirmedDepositAmount;
    }

    public void setConfirmedDepositAmount(BigDecimal confirmedDepositAmount) {
        this.confirmedDepositAmount = confirmedDepositAmount;
    }

    public String getConfirmedCurrency() {
        return confirmedCurrency;
    }

    public void setConfirmedCurrency(String confirmedCurrency) {
        this.confirmedCurrency = confirmedCurrency;
    }

    public Instant getAmountsConfirmedAt() {
        return amountsConfirmedAt;
    }

    public void setAmountsConfirmedAt(Instant amountsConfirmedAt) {
        this.amountsConfirmedAt = amountsConfirmedAt;
    }

    public UUID getAmountsConfirmedBy() {
        return amountsConfirmedBy;
    }

    public void setAmountsConfirmedBy(UUID amountsConfirmedBy) {
        this.amountsConfirmedBy = amountsConfirmedBy;
    }

    public Instant getRevenueRecognizedAt() {
        return revenueRecognizedAt;
    }

    public void setRevenueRecognizedAt(Instant revenueRecognizedAt) {
        this.revenueRecognizedAt = revenueRecognizedAt;
    }
}
