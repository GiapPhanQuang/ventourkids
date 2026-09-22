package com.ventourkids.features.roster.repository;

import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.entity.RosterStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Persists the students attached to an operation plan roster.
 */
public interface BookingRosterStudentRepository extends JpaRepository<BookingRosterStudent, UUID> {
    boolean existsByOperationPlan_IdAndRosterIdentityHashAndRosterStatus(
            UUID operationPlanId, String rosterIdentityHash, RosterStatus rosterStatus);

    boolean existsByOperationPlan_IdAndStudentCodeHashAndRosterStatus(
            UUID operationPlanId, String studentCodeHash, RosterStatus rosterStatus);

    Optional<BookingRosterStudent> findFirstByOperationPlan_IdAndRosterIdentityHashAndRosterStatus(
            UUID operationPlanId, String rosterIdentityHash, RosterStatus rosterStatus);

    Optional<BookingRosterStudent> findFirstByOperationPlan_IdAndStudentCodeHashAndRosterStatus(
            UUID operationPlanId, String studentCodeHash, RosterStatus rosterStatus);

    @Query("""
            select student.id as id,
                   student.rosterIdentityHash as rosterIdentityHash,
                   student.studentCodeHash as studentCodeHash
              from BookingRosterStudent student
             where student.operationPlan.id = :operationPlanId
               and student.rosterStatus = :rosterStatus
            """)
    List<ExistingRosterKey> findActiveRosterKeysByOperationPlanId(UUID operationPlanId, RosterStatus rosterStatus);

    List<BookingRosterStudent> findByOperationPlan_Id(UUID operationPlanId);

    List<BookingRosterStudent> findByOperationPlan_IdAndRosterStatus(UUID operationPlanId, RosterStatus rosterStatus);

    @Query("""
            select student
              from BookingRosterStudent student
             where student.operationPlan.id = :operationPlanId
               and student.rosterStatus = :status
               and student.notesEncrypted is not null
            """)
    List<BookingRosterStudent> findWithNotesByOperationPlanIdAndStatus(
            @Param("operationPlanId") UUID operationPlanId,
            @Param("status") RosterStatus status);

    long countByOperationPlan_IdAndRosterStatus(UUID operationPlanId, RosterStatus rosterStatus);

    @Query("""
            select coalesce(max(student.rowNumber), 0)
              from BookingRosterStudent student
             where student.operationPlan.id = :operationPlanId
            """)
    Integer findMaxRowNumberByOperationPlanId(@Param("operationPlanId") UUID operationPlanId);

    Optional<BookingRosterStudent> findByIdAndOperationPlan_Id(UUID id, UUID operationPlanId);

    boolean existsByIdAndOperationPlan_Id(UUID id, UUID operationPlanId);

    /**
     * List projection: only non-encrypted columns so AttributeConverter AES decrypt is skipped.
     */
    @Query("""
            select student.id as id,
                   student.importBatch.id as importBatchId,
                   student.rowNumber as rowNumber,
                   student.fullNameMasked as fullNameMasked,
                   student.gender as gender,
                   student.className as className,
                   student.normalizedClassName as normalizedClassName,
                   student.parentPhoneMasked as parentPhoneMasked,
                   student.rosterStatus as rosterStatus,
                   student.createdAt as createdAt,
                   student.updatedAt as updatedAt
              from BookingRosterStudent student
             where student.operationPlan.id = :operationPlanId
               and (:status is null or student.rosterStatus = :status)
               and (cast(:className as string) is null
                    or lower(student.className) = lower(cast(:className as string))
                    or lower(student.normalizedClassName) = lower(cast(:className as string)))
               and (cast(:query as string) is null
                    or lower(coalesce(student.fullNameMasked, '')) like concat('%', lower(cast(:query as string)), '%')
                    or lower(coalesce(student.parentPhoneMasked, '')) like concat('%', lower(cast(:query as string)), '%')
                    or lower(student.className) like concat('%', lower(cast(:query as string)), '%')
                    or lower(coalesce(student.gender, '')) like concat('%', lower(cast(:query as string)), '%')
                    or (cast(:phoneHash as string) is not null and student.parentPhoneHash = cast(:phoneHash as string)))
             order by student.className asc, student.rowNumber asc
            """)
    Page<StudentListRow> searchMaskedPage(
            @Param("operationPlanId") UUID operationPlanId,
            @Param("status") RosterStatus status,
            @Param("className") String className,
            @Param("query") String query,
            @Param("phoneHash") String phoneHash,
            Pageable pageable);

    /** Internal roster list for authorized staff: loads encrypted columns so JPA converters decrypt PII. */
    @Query("""
            select student
              from BookingRosterStudent student
             where student.operationPlan.id = :operationPlanId
               and (
                    :status is null
                    or student.rosterStatus = :status
                    or (
                        :includeAnonymized = true
                        and student.rosterStatus = com.ventourkids.features.roster.entity.RosterStatus.ANONYMIZED
                    )
               )
               and (cast(:className as string) is null
                    or lower(student.className) = lower(cast(:className as string))
                    or lower(student.normalizedClassName) = lower(cast(:className as string)))
               and (cast(:query as string) is null
                    or lower(coalesce(student.fullNameMasked, '')) like concat('%', lower(cast(:query as string)), '%')
                    or lower(coalesce(student.parentPhoneMasked, '')) like concat('%', lower(cast(:query as string)), '%')
                    or lower(student.className) like concat('%', lower(cast(:query as string)), '%')
                    or lower(coalesce(student.gender, '')) like concat('%', lower(cast(:query as string)), '%')
                    or (cast(:phoneHash as string) is not null and student.parentPhoneHash = cast(:phoneHash as string)))
             order by student.className asc, student.rowNumber asc
            """)
    Page<BookingRosterStudent> searchInternalPage(
            @Param("operationPlanId") UUID operationPlanId,
            @Param("status") RosterStatus status,
            @Param("includeAnonymized") boolean includeAnonymized,
            @Param("className") String className,
            @Param("query") String query,
            @Param("phoneHash") String phoneHash,
            Pageable pageable);

    @Query("""
            select distinct student.className
              from BookingRosterStudent student
             where student.operationPlan.id = :operationPlanId
               and (
                    :status is null
                    or student.rosterStatus = :status
                    or (
                        :includeAnonymized = true
                        and student.rosterStatus = com.ventourkids.features.roster.entity.RosterStatus.ANONYMIZED
                    )
               )
               and student.className is not null
               and student.className <> ''
             order by student.className asc
            """)
    List<String> findDistinctClassNames(
            @Param("operationPlanId") UUID operationPlanId,
            @Param("status") RosterStatus status,
            @Param("includeAnonymized") boolean includeAnonymized);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update BookingRosterStudent student
               set student.rosterStatus = :deletedStatus,
                   student.updatedAt = :deletedAt
             where student.operationPlan.id = :operationPlanId
               and student.rosterStatus = :activeStatus
            """)
    int markRowsDeletedByOperationPlanId(
            UUID operationPlanId,
            RosterStatus activeStatus,
            RosterStatus deletedStatus,
            Instant deletedAt);

    List<BookingRosterStudent> findByRetentionExpiresAtBeforeAndAnonymizedAtIsNullAndRosterStatus(
            Instant cutoff, RosterStatus rosterStatus);

    @Query("""
            select student.id as id,
                   student.className as className
              from BookingRosterStudent student
             where student.operationPlan.id = :operationPlanId
               and student.rosterStatus = :rosterStatus
            """)
    List<ActiveClassKey> findActiveClassKeysByOperationPlanId(
            UUID operationPlanId, RosterStatus rosterStatus);

    interface ExistingRosterKey {
        UUID getId();

        String getRosterIdentityHash();

        String getStudentCodeHash();
    }

    /** Lightweight projection for class→vehicle mapping (no AES decrypt). */
    interface ActiveClassKey {
        UUID getId();

        String getClassName();
    }

    /**
     * Masked-only student list projection (no encrypted columns → no AES decrypt on load).
     */
    interface StudentListRow {
        UUID getId();

        UUID getImportBatchId();

        int getRowNumber();

        String getFullNameMasked();

        String getGender();

        String getClassName();

        String getNormalizedClassName();

        String getParentPhoneMasked();

        RosterStatus getRosterStatus();

        Instant getCreatedAt();

        Instant getUpdatedAt();
    }
}
