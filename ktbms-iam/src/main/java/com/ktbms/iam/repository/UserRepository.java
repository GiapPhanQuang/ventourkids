package com.ktbms.iam.repository;

import com.ktbms.iam.domain.entity.User;
import com.ktbms.iam.domain.enums.AccountStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

/**
 * User data access.
 * BR-13: no deleteById override — hard delete is forbidden.
 */
@Repository
public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByEmailHash(String emailHash);

    Optional<User> findByPhoneHash(String phoneHash);

    boolean existsByEmailHash(String emailHash);

    boolean existsByPhoneHash(String phoneHash);

    /** UC-AUTH-03/04: update account status atomically. */
    @Modifying
    @Query("UPDATE User u SET u.status = :status, u.updatedAt = :updatedAt WHERE u.id = :id")
    int updateStatus(@Param("id") UUID id, @Param("status") AccountStatus status, @Param("updatedAt") java.time.Instant updatedAt);

    /**
     * UC-AUTH-07: replace direct identifiers with anonymized ref.
     * ADR-004: never delete — only blank out PII fields.
     */
    @Modifying
    @Query("""
        UPDATE User u SET
            u.emailHash      = NULL,
            u.emailEncrypted = NULL,
            u.phoneHash      = NULL,
            u.phoneEncrypted = NULL,
            u.displayName    = NULL,
            u.passwordHash   = NULL,
            u.anonymizedRef  = :anonymizedRef,
            u.anonymizedAt   = :timestamp,
            u.status         = com.ktbms.iam.domain.enums.AccountStatus.ANONYMIZED,
            u.updatedAt      = :timestamp
        WHERE u.id = :id
        """)
    int anonymizeDirectIdentifiers(@Param("id") UUID id,
                                   @Param("anonymizedRef") String anonymizedRef,
                                   @Param("timestamp") java.time.Instant timestamp);

    /**
     * UC-AUTH-06: update only allowed profile fields.
     * Protected fields (role, status, identity) are NOT touched here.
     */
    @Modifying
    @Query("""
        UPDATE User u SET
            u.displayName    = COALESCE(:displayName, u.displayName),
            u.emailEncrypted = COALESCE(:emailEncrypted, u.emailEncrypted),
            u.emailHash      = COALESCE(:emailHash, u.emailHash),
            u.phoneEncrypted = COALESCE(:phoneEncrypted, u.phoneEncrypted),
            u.phoneHash      = COALESCE(:phoneHash, u.phoneHash),
            u.updatedAt      = :updatedAt
        WHERE u.id = :id
        """)
    int updateAllowedProfileFields(
        @Param("id")            UUID id,
        @Param("displayName")   String displayName,
        @Param("emailEncrypted") String emailEncrypted,
        @Param("emailHash")     String emailHash,
        @Param("phoneEncrypted") String phoneEncrypted,
        @Param("phoneHash")     String phoneHash,
        @Param("updatedAt")     java.time.Instant updatedAt
    );
}
