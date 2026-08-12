package com.ventourkids.features.roster.service;

import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.roster.dto.RosterErrorCode;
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
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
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
        when(batchRepository.save(any(RosterImportBatch.class))).thenAnswer(i -> i.getArgument(0));

        RosterImportBatch result = rosterImportBatchService.createStartedBatch(booking, schoolId, accountId,
                "file.xlsx", fileHash, Instant.now());
        
        assertThat(result).isNotNull();
        assertThat(result.getFileHash()).startsWith(fileHash + ":");
        verify(batchRepository).save(any(RosterImportBatch.class));
    }

    @Test
    void createStartedBatch_SameFileCreatesIndependentBatches() {
        when(batchRepository.save(any(RosterImportBatch.class))).thenAnswer(i -> i.getArgument(0));

        RosterImportBatch first = rosterImportBatchService.createStartedBatch(booking, schoolId, accountId,
                "file.xlsx", fileHash, Instant.now());
        RosterImportBatch second = rosterImportBatchService.createStartedBatch(booking, schoolId, accountId,
                "file.xlsx", fileHash, Instant.now());

        assertThat(second.getId()).isNotEqualTo(first.getId());
        assertThat(second.getFileHash()).isNotEqualTo(first.getFileHash());
        verify(batchRepository, org.mockito.Mockito.times(2)).save(any(RosterImportBatch.class));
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
