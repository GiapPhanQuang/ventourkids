package com.ventourkids.features.roster.service;

import com.ventourkids.features.roster.dto.RosterRow;
import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.entity.RosterImportBatch;
import com.ventourkids.features.roster.entity.RosterStatus;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Persists operation-plan-scoped roster rows.
 */
@Service
public class BookingRosterService {
    private final BookingRosterStudentRepository bookingRosterStudentRepository;

    public BookingRosterService(BookingRosterStudentRepository bookingRosterStudentRepository) {
        this.bookingRosterStudentRepository = bookingRosterStudentRepository;
    }

    public void createRows(List<BookingRosterRow> rows) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        bookingRosterStudentRepository.saveAll(rows.stream().map(this::toEntity).toList());
    }

    public void updateRows(List<BookingRosterUpdate> updates) {
        if (updates == null || updates.isEmpty()) {
            return;
        }
        updates.forEach(update -> apply(update.existing(), update.row()));
        bookingRosterStudentRepository.saveAll(updates.stream().map(BookingRosterUpdate::existing).toList());
    }

    public void markActiveRowsDeleted(UUID operationPlanId, Instant deletedAt) {
        List<BookingRosterStudent> activeRows =
                bookingRosterStudentRepository.findByOperationPlan_IdAndRosterStatus(operationPlanId, RosterStatus.ACTIVE);
        if (activeRows.isEmpty()) {
            return;
        }
        activeRows.forEach(row -> row.markDeleted(deletedAt));
        bookingRosterStudentRepository.saveAll(activeRows);
    }

    private BookingRosterStudent toEntity(BookingRosterRow row) {
        return new BookingRosterStudent(
                row.operationPlan(),
                row.schoolId(),
                row.importBatch(),
                row.rosterRow().rowNumber(),
                row.rosterRow().fullName(),
                row.rosterRow().dateOfBirth() == null ? null : row.rosterRow().dateOfBirth().toString(),
                row.rosterRow().gender(),
                row.studentCodeHash(),
                row.rosterIdentityHash(),
                row.rosterRow().className().trim(),
                row.normalizedClassName(),
                row.rosterRow().parentName(),
                row.rosterRow().parentPhone(),
                row.parentPhoneHash(),
                row.identityNumberHash(),
                row.fallbackKeyHash(),
                row.rosterRow().notes(),
                row.retentionExpiresAt());
    }

    private void apply(BookingRosterStudent existing, BookingRosterRow row) {
        existing.updateFromImport(
                row.importBatch(),
                row.rosterRow().rowNumber(),
                row.rosterRow().fullName(),
                row.rosterRow().dateOfBirth() == null ? null : row.rosterRow().dateOfBirth().toString(),
                row.rosterRow().gender(),
                row.studentCodeHash(),
                row.rosterIdentityHash(),
                row.rosterRow().className().trim(),
                row.normalizedClassName(),
                row.rosterRow().parentName(),
                row.rosterRow().parentPhone(),
                row.parentPhoneHash(),
                row.identityNumberHash(),
                row.fallbackKeyHash(),
                row.rosterRow().notes(),
                row.retentionExpiresAt());
    }

    public record BookingRosterRow(
            OperationPlan operationPlan,
            UUID schoolId,
            RosterImportBatch importBatch,
            RosterRow rosterRow,
            String normalizedClassName,
            String studentCodeHash,
            String rosterIdentityHash,
            String parentPhoneHash,
            String identityNumberHash,
            String fallbackKeyHash,
            Instant retentionExpiresAt) {
        public BookingRosterRow(
                OperationPlan operationPlan,
                UUID schoolId,
                RosterImportBatch importBatch,
                RosterRow rosterRow,
                String normalizedClassName,
                String studentCodeHash,
                String rosterIdentityHash,
                String parentPhoneHash,
                Instant retentionExpiresAt) {
            this(operationPlan, schoolId, importBatch, rosterRow, normalizedClassName, studentCodeHash, rosterIdentityHash,
                    parentPhoneHash, null, null, retentionExpiresAt);
        }
    }

    public record BookingRosterUpdate(BookingRosterStudent existing, BookingRosterRow row) {
    }
}
