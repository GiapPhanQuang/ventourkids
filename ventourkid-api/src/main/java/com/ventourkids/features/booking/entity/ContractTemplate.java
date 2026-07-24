package com.ventourkids.features.booking.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Enumerated;
import jakarta.persistence.EnumType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Template hợp đồng versioned (ADR-ALT-03). Nội dung nằm ở {@link ContractTemplateClause}
 * (cấu trúc theo điều khoản, body chứa {{placeholder}}); cột {@code content} cũ giữ lại
 * cho tương thích dữ liệu nhưng không còn là nguồn chính. Template đã có Contract tham
 * chiếu là BẤT BIẾN — mọi chỉnh sửa tạo version mới (BR-ALT-07).
 */
@Entity
@Table(name = "contract_templates", uniqueConstraints = @UniqueConstraint(columnNames = { "name", "version" }))
public class ContractTemplate {
    @Id
    private UUID id;

    @Column(nullable = false, length = 200)
    private String name;

    /** Legacy — nội dung phẳng; nguồn chính giờ là contract_template_clauses. */
    @Column(columnDefinition = "text")
    private String content;

    @Column(nullable = false)
    @org.hibernate.annotations.ColumnDefault("1")
    private int version = 1;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @org.hibernate.annotations.ColumnDefault("'ACTIVE'")
    private ContractTemplateStatus status = ContractTemplateStatus.ACTIVE;

    /** Structured clauses (replaces contract_template_clauses table). */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private List<ContractTemplateClause> clauses = new ArrayList<>();

    @Column(name = "created_at")
    private Instant createdAt;

    @Column(name = "updated_at")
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

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public int getVersion() {
        return version;
    }

    public void setVersion(int version) {
        this.version = version;
    }

    public ContractTemplateStatus getStatus() {
        return status;
    }

    public void setStatus(ContractTemplateStatus status) {
        this.status = status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public List<ContractTemplateClause> getClauses() {
        return clauses;
    }

    public void setClauses(List<ContractTemplateClause> clauses) {
        this.clauses = clauses != null ? clauses : new ArrayList<>();
    }
}
