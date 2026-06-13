package com.ktbms.iam.domain.entity;

import com.ktbms.iam.domain.enums.AnonymizationRequestStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.UUID;

/**
 * UC-AUTH-07: Data anonymization request entity.
 * ADR-004: parent scope vs school roster scope enforced at service layer.
 */
@Entity
@Table(
    name = "data_anonymization_requests",
    indexes = {
        @Index(name = "idx_anon_req_target_status", columnList = "target_user_id, status")
    }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DataAnonymizationRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "requester_user_id", nullable = false)
    private UUID requesterUserId;

    @Column(name = "target_user_id", nullable = false)
    private UUID targetUserId;

    /**
     * Scope of anonymization: PARENT_ACCOUNT | OWN_ACCOUNT | SCHOOL_ROSTER.
     * BR-83: Parent request does NOT automatically anonymize school-managed student roster.
     */
    @Column(nullable = false)
    private String scope;

    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private AnonymizationRequestStatus status = AnonymizationRequestStatus.REQUESTED;

    @Column(name = "legal_hold_checked_at")
    private Instant legalHoldCheckedAt;

    @Column(name = "resolved_by")
    private UUID resolvedBy;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;
}
