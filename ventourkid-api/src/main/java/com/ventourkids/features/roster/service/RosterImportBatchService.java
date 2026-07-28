package com.ventourkids.features.roster.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.roster.dto.RosterErrorCode;
import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.roster.entity.RosterImportBatch;
import com.ventourkids.features.roster.entity.RosterImportStatus;
import com.ventourkids.features.roster.repository.RosterImportBatchRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Manages import batch creation, idempotency, and final status transitions.
 */
@Service
public class RosterImportBatchService {
    private final RosterImportBatchRepository batchRepository;

    /**
     * Creates an import batch service.
     *
     * @param batchRepository import batch repository
     */
    public RosterImportBatchService(RosterImportBatchRepository batchRepository) {
        this.batchRepository = batchRepository;
    }

    /**
     * Creates a new batch after checking the duplicate file hash constraint.
     *
     * @param booking             booking context
     * @param schoolId            school identifier
     * @param uploadedByAccountId uploader account identifier
     * @param fileName            safe file name
     * @param fileHash            SHA-256 file hash
     * @return created batch
     */
    public RosterImportBatch createStartedBatch(Booking booking, UUID schoolId, UUID uploadedByAccountId,
                                                String fileName, String fileHash, Instant retentionExpiresAt) {
        Optional<RosterImportBatch> existingBatch = batchRepository
                .findByBookingIdAndSchoolIdAndFileHash(booking.getId(), schoolId, fileHash);
        if (existingBatch.isPresent()) {
            RosterImportBatch existing = existingBatch.get();
            if (existing.getStatus() != RosterImportStatus.FAILED) {
                throw new AppException(RosterErrorCode.ROSTER_IMPORT_ALREADY_EXISTS.name(),
                        "Roster import file was already processed", HttpStatus.CONFLICT);
            }
            // Batch FAILED cũ chưa lưu dòng dữ liệu nào (processStartedImport dừng ngay khi
            // parseWorkbook lỗi). uk_roster_import_file (booking_id, school_id, file_hash) là unique
            // constraint ở DB không phân biệt status, nên phải reuse/reset dòng cũ để retry — insert
            // dòng mới cùng hash sẽ vi phạm constraint đó.
            existing.resetForRetry(uploadedByAccountId, fileName, retentionExpiresAt);
            return batchRepository.save(existing);
        }
        return batchRepository.save(new RosterImportBatch(
                booking, schoolId, uploadedByAccountId, fileName, fileHash, retentionExpiresAt));
    }

    /**
     * Completes a batch with final counters.
     *
     * @param batch          import batch
     * @param status         final status
     * @param totalRows      total row count
     * @param successRows    success row count
     * @param failedRows     failed row count
     * @param failureCode    optional failure code
     * @return saved batch
     */
    public RosterImportBatch complete(RosterImportBatch batch, RosterImportStatus status, int totalRows,
                                      int successRows, int failedRows, String failureCode) {
        batch.complete(status, totalRows, successRows, failedRows, failureCode);
        return batchRepository.save(batch);
    }

    public RosterImportBatch save(RosterImportBatch batch) {
        return batchRepository.save(batch);
    }

    public RosterImportBatch findById(UUID batchId) {
        return batchRepository.findById(batchId)
                .orElseThrow(() -> new AppException(RosterErrorCode.ROSTER_TEMPLATE_MISMATCH.name(),
                        "Roster import batch not found", HttpStatus.NOT_FOUND));
    }
}
