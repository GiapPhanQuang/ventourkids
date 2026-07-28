package com.ventourkids.features.roster.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.roster.dto.RosterErrorCode;
import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.roster.entity.RosterImportBatch;
import com.ventourkids.features.roster.entity.RosterImportStatus;
import com.ventourkids.features.roster.repository.RosterImportBatchRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RosterImportBatchServiceTest {

    @Mock
    private RosterImportBatchRepository batchRepository;

    @InjectMocks
    private RosterImportBatchService rosterImportBatchService;

    private Booking booking;
    private UUID schoolId;
    private UUID accountId;
    private String fileHash;

    @BeforeEach
    void setUp() {
        schoolId = UUID.randomUUID();
        accountId = UUID.randomUUID();
        fileHash = "dummyhash";
        booking = new Booking(UUID.randomUUID(), UUID.randomUUID(), "2026-2027");
    }

    @Test
    void createStartedBatch_Success() {
        when(batchRepository.findByBookingIdAndSchoolIdAndFileHash(booking.getId(), schoolId, fileHash))
                .thenReturn(Optional.empty());
        
        RosterImportBatch savedBatch = new RosterImportBatch(booking, schoolId, accountId, "file.xlsx", fileHash,
                Instant.now());
        when(batchRepository.save(any(RosterImportBatch.class))).thenReturn(savedBatch);

        RosterImportBatch result = rosterImportBatchService.createStartedBatch(booking, schoolId, accountId,
                "file.xlsx", fileHash, Instant.now());
        
        assertThat(result).isNotNull();
        verify(batchRepository).save(any(RosterImportBatch.class));
    }

    @Test
    void createStartedBatch_DuplicateHash_ThrowsException() {
        RosterImportBatch existingBatch = new RosterImportBatch(booking, schoolId, accountId, "file.xlsx", fileHash,
                Instant.now());
        when(batchRepository.findByBookingIdAndSchoolIdAndFileHash(booking.getId(), schoolId, fileHash))
                .thenReturn(Optional.of(existingBatch));

        assertThatThrownBy(() -> rosterImportBatchService.createStartedBatch(booking, schoolId, accountId,
                "file.xlsx", fileHash, Instant.now()))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("already processed")
                .hasFieldOrPropertyWithValue("code", RosterErrorCode.ROSTER_IMPORT_ALREADY_EXISTS.name());
    }

    // Batch FAILED trước đó chưa lưu dòng dữ liệu nào (parseWorkbook lỗi dừng sớm) — retry cùng file
    // sau khi sửa lỗi (vd sửa template) phải cho phép. Phải reuse batch cũ (không insert dòng mới)
    // vì uk_roster_import_file (booking_id, school_id, file_hash) là unique constraint ở DB không
    // phân biệt status — insert mới cùng hash sẽ vi phạm constraint (DataIntegrityViolationException).
    @Test
    void createStartedBatch_DuplicateHashButPreviousFailed_ReusesExistingBatch() {
        RosterImportBatch existingBatch = new RosterImportBatch(booking, schoolId, accountId, "file.xlsx", fileHash,
                Instant.now());
        existingBatch.complete(RosterImportStatus.FAILED, 0, 0, 0, RosterErrorCode.ROSTER_TEMPLATE_MISMATCH.name());
        UUID existingId = existingBatch.getId();
        when(batchRepository.findByBookingIdAndSchoolIdAndFileHash(booking.getId(), schoolId, fileHash))
                .thenReturn(Optional.of(existingBatch));
        when(batchRepository.save(any(RosterImportBatch.class))).thenAnswer(i -> i.getArgument(0));

        RosterImportBatch result = rosterImportBatchService.createStartedBatch(booking, schoolId, accountId,
                "file.xlsx", fileHash, Instant.now());

        assertThat(result.getId()).isEqualTo(existingId);
        assertThat(result.getStatus()).isEqualTo(RosterImportStatus.STARTED);
        assertThat(result.getFailedRows()).isZero();
        assertThat(result.getFailureCode()).isNull();
        verify(batchRepository).save(existingBatch);
    }

    @Test
    void complete_SuccessStatus() {
        RosterImportBatch batch = new RosterImportBatch(booking, schoolId, accountId, "file.xlsx", fileHash,
                Instant.now());
        when(batchRepository.save(any(RosterImportBatch.class))).thenAnswer(i -> i.getArgument(0));

        RosterImportBatch result = rosterImportBatchService.complete(batch, RosterImportStatus.SUCCESS, 10, 10, 0, null);

        assertThat(result.getStatus()).isEqualTo(RosterImportStatus.SUCCESS);
        assertThat(result).hasFieldOrPropertyWithValue("totalRows", 10);
        assertThat(result).hasFieldOrPropertyWithValue("successRows", 10);
        assertThat(result).hasFieldOrPropertyWithValue("failedRows", 0);
        verify(batchRepository).save(batch);
    }

    @Test
    void complete_PartialSuccessStatus() {
        RosterImportBatch batch = new RosterImportBatch(booking, schoolId, accountId, "file.xlsx", fileHash,
                Instant.now());
        when(batchRepository.save(any(RosterImportBatch.class))).thenAnswer(i -> i.getArgument(0));

        RosterImportBatch result = rosterImportBatchService.complete(batch, RosterImportStatus.PARTIAL_SUCCESS, 10, 8, 2, null);

        assertThat(result.getStatus()).isEqualTo(RosterImportStatus.PARTIAL_SUCCESS);
        assertThat(result).hasFieldOrPropertyWithValue("successRows", 8);
        assertThat(result).hasFieldOrPropertyWithValue("failedRows", 2);
        verify(batchRepository).save(batch);
    }

    @Test
    void complete_FailedStatus() {
        RosterImportBatch batch = new RosterImportBatch(booking, schoolId, accountId, "file.xlsx", fileHash,
                Instant.now());
        when(batchRepository.save(any(RosterImportBatch.class))).thenAnswer(i -> i.getArgument(0));

        RosterImportBatch result = rosterImportBatchService.complete(batch, RosterImportStatus.FAILED, 10, 0, 10,
                RosterErrorCode.ROSTER_ALL_ROWS_INVALID.name());

        assertThat(result.getStatus()).isEqualTo(RosterImportStatus.FAILED);
        assertThat(result).hasFieldOrPropertyWithValue("failedRows", 10);
        verify(batchRepository).save(batch);
    }
}
