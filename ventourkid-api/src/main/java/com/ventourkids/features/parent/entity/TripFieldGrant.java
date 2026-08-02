package com.ventourkids.features.parent.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

/**
 * Represents a trip-scoped capability grant for a TEACHER or ACCOMPANYING_PARENT
 * on a specific operation plan (Track B of the Parent SMS Invitation feature).
 * <p>
 * Capabilities are stored as a JSON array in {@code capabilities} (PostgreSQL jsonb).
 * Supported values: LIVESTREAM_VIEW, LIVESTREAM_PUBLISH, ATTENDANCE_OPERATE, MEDIA_UPLOAD,
 * FACE_ENROLLMENT_CAPTURE.
 * </p>
 */
@Entity
@Table(name = "trip_field_grants")
public class TripFieldGrant {

    public static final String STATUS_ACTIVE  = "ACTIVE";
    public static final String STATUS_EXPIRED = "EXPIRED";
    public static final String STATUS_REVOKED = "REVOKED";

    public static final String SCOPE_ASSIGNED_VEHICLE = "ASSIGNED_VEHICLE";
    public static final String SCOPE_ALL_PLAN         = "ALL_PLAN";

    public static final String CAP_LIVESTREAM_VIEW    = "LIVESTREAM_VIEW";
    public static final String CAP_LIVESTREAM_PUBLISH = "LIVESTREAM_PUBLISH";
    public static final String CAP_ATTENDANCE_OPERATE = "ATTENDANCE_OPERATE";
    public static final String CAP_MEDIA_UPLOAD       = "MEDIA_UPLOAD";
    /** Granted only to HOMEROOM_TEACHER rows, restricted to their assigned class at runtime. */
    public static final String CAP_FACE_ENROLLMENT_CAPTURE = "FACE_ENROLLMENT_CAPTURE";

    @Id
    private UUID id;

    @Column(name = "account_id", nullable = false)
    private UUID accountId;

    @Column(name = "operation_plan_id", nullable = false)
    private UUID operationPlanId;

    @Column(name = "accompanying_id", nullable = false)
    private UUID accompanyingId;

    /** TEACHER, HOMEROOM_TEACHER, or ACCOMPANYING_PARENT. */
    @Column(name = "participant_role", nullable = false, length = 40)
    private String participantRole;

    /** Nullable — null means vehicle not yet assigned (scope=ALL_PLAN). */
    @Column(name = "operation_vehicle_id")
    private UUID operationVehicleId;

    /** ASSIGNED_VEHICLE | ALL_PLAN */
    @Column(name = "vehicle_scope", nullable = false, length = 20)
    private String vehicleScope;

    /**
     * JSON array of capability codes, e.g. ["LIVESTREAM_VIEW","LIVESTREAM_PUBLISH","ATTENDANCE_OPERATE","MEDIA_UPLOAD"].
     * Stored as PostgreSQL jsonb; accessed as plain String for simplicity.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "capabilities", nullable = false, columnDefinition = "jsonb")
    private String capabilities;

    @Column(name = "status", nullable = false, length = 20)
    private String status = STATUS_ACTIVE;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    /** Optional reference to the parent_invitations record that seeded this grant. */
    @Column(name = "invitation_id")
    private UUID invitationId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void prePersist() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        Instant now = Instant.now();
        if (startsAt == null) {
            startsAt = now;
        }
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = Instant.now();
    }

    /** Convenience: grant is effectively active right now. */
    public boolean isEffectivelyActive() {
        Instant now = Instant.now();
        return STATUS_ACTIVE.equals(status) && !now.isBefore(startsAt) && now.isBefore(expiresAt);
    }

    // --- Getters & Setters ---

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public UUID getAccountId() { return accountId; }
    public void setAccountId(UUID accountId) { this.accountId = accountId; }

    public UUID getOperationPlanId() { return operationPlanId; }
    public void setOperationPlanId(UUID operationPlanId) { this.operationPlanId = operationPlanId; }

    public UUID getAccompanyingId() { return accompanyingId; }
    public void setAccompanyingId(UUID accompanyingId) { this.accompanyingId = accompanyingId; }

    public String getParticipantRole() { return participantRole; }
    public void setParticipantRole(String participantRole) { this.participantRole = participantRole; }

    public UUID getOperationVehicleId() { return operationVehicleId; }
    public void setOperationVehicleId(UUID operationVehicleId) { this.operationVehicleId = operationVehicleId; }

    public String getVehicleScope() { return vehicleScope; }
    public void setVehicleScope(String vehicleScope) { this.vehicleScope = vehicleScope; }

    public String getCapabilities() { return capabilities; }
    public void setCapabilities(String capabilities) { this.capabilities = capabilities; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public Instant getStartsAt() { return startsAt; }
    public void setStartsAt(Instant startsAt) { this.startsAt = startsAt; }

    public Instant getExpiresAt() { return expiresAt; }
    public void setExpiresAt(Instant expiresAt) { this.expiresAt = expiresAt; }

    public UUID getInvitationId() { return invitationId; }
    public void setInvitationId(UUID invitationId) { this.invitationId = invitationId; }

    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
