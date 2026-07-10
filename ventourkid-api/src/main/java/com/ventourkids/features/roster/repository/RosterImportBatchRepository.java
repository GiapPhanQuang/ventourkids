package com.ventourkids.features.roster.repository;

import com.ventourkids.features.roster.entity.RosterImportBatch;
import com.ventourkids.features.roster.entity.RosterImportStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Persists roster import batch state.
 */
public interface RosterImportBatchRepository extends JpaRepository<RosterImportBatch, UUID> {
    /**
     * Finds an existing import for idempotency by booking, school, and file hash.
     *
     * @param bookingId booking identifier
     * @param schoolId  school identifier
     * @param fileHash  SHA-256 file hash
     * @return matching batch when present
     */
    @Query("select b from RosterImportBatch b where b.booking.id = :bookingId and b.schoolId = :schoolId and b.fileHash = :fileHash")
    Optional<RosterImportBatch> findByBookingIdAndSchoolIdAndFileHash(UUID bookingId, UUID schoolId, String fileHash);

    List<RosterImportBatch> findByRetentionExpiresAtBeforeAndAnonymizedAtIsNullAndStatusNot(
            Instant cutoff, RosterImportStatus status);
}
