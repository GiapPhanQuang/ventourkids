package com.ktbms.iam.domain.entity;

import com.ktbms.iam.domain.enums.AccountStatus;
import com.ktbms.iam.domain.enums.AuthProvider;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Core IAM User entity.
 * PII fields are stored encrypted/hashed (BR-65, ADR-001).
 * No hard delete allowed (BR-13, ADR-004).
 */
@Entity
@Table(
    name = "users",
    indexes = {
        @Index(name = "idx_users_status", columnList = "status")
    }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /** SHA-256 hash of normalized email for uniqueness lookup. */
    @Column(name = "email_hash", unique = true)
    private String emailHash;

    /** AES-256 encrypted email — only decrypted when explicitly needed. */
    @Column(name = "email_encrypted")
    private String emailEncrypted;

    /** SHA-256 hash of normalized phone number. */
    @Column(name = "phone_hash", unique = true)
    private String phoneHash;

    /** AES-256 encrypted phone number. */
    @Column(name = "phone_encrypted")
    private String phoneEncrypted;

    /**
     * Argon2id / bcrypt hashed password.
     * NEVER store plaintext (ADR-001, Security & Privacy).
     */
    @Column(name = "password_hash")
    private String passwordHash;

    @Column(name = "display_name")
    private String displayName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private AccountStatus status = AccountStatus.PENDING_VERIFICATION;

    @Enumerated(EnumType.STRING)
    @Column(name = "auth_provider", nullable = false)
    @Builder.Default
    private AuthProvider authProvider = AuthProvider.LOCAL;

    /** Timestamp when anonymization was completed (UC-AUTH-07). */
    @Column(name = "anonymized_at")
    private Instant anonymizedAt;

    /**
     * Non-identifying reference kept after anonymization (BR-71).
     * Allows audit history to reference the user without exposing PII.
     */
    @Column(name = "anonymized_ref")
    private String anonymizedRef;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;

    @Column(name = "created_by")
    private String createdBy;

    @OneToMany(mappedBy = "user", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<UserSession> sessions = new ArrayList<>();

    @OneToMany(mappedBy = "user", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<UserRole> roles = new ArrayList<>();

    /** Helper: check if account allows login (BR-14, ADR-002). */
    public boolean isLoginAllowed() {
        return status == AccountStatus.ACTIVE || status == AccountStatus.PENDING_VERIFICATION;
    }

    /** Helper: check if account is in a terminal state. */
    public boolean isAnonymized() {
        return status == AccountStatus.ANONYMIZED;
    }
}
