package com.ventourkids.features.roster.service;

import com.ventourkids.features.roster.dto.RosterRow;
import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.entity.RosterImportBatch;
import com.ventourkids.features.roster.entity.RosterStatus;
import com.ventourkids.features.roster.repository.BookingRosterJdbcRepository;
import com.ventourkids.features.roster.repository.BookingRosterJdbcRepository.RosterInsertRow;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class BookingRosterService {

    private final BookingRosterStudentRepository bookingRosterStudentRepository;
    private final BookingRosterJdbcRepository rosterJdbcRepository;
    private final AesStringConverter stringConverter = new AesStringConverter();

    public BookingRosterService(BookingRosterStudentRepository bookingRosterStudentRepository,
                                BookingRosterJdbcRepository rosterJdbcRepository) {
        this.bookingRosterStudentRepository = bookingRosterStudentRepository;
        this.rosterJdbcRepository = rosterJdbcRepository;
    }

    public List<UUID> createRows(List<BookingRosterRow> rows) {
        if (rows == null || rows.isEmpty()) {
            return List.of();
        }
        List<RosterInsertRow> insertRows = new ArrayList<>(rows.size());
        for (BookingRosterRow row : rows) {
            RosterRow rosterRow = row.rosterRow();
            insertRows.add(new RosterInsertRow(
                    row.operationPlan().getId(),
                    row.schoolId(),
                    row.importBatch().getId(),
                    rosterRow.rowNumber(),
                    encrypt(rosterRow.fullName()),
                    maskName(rosterRow.fullName()),
                    encrypt(rosterRow.dateOfBirth() == null ? null : rosterRow.dateOfBirth().toString()),
                    blankToNull(rosterRow.gender()),
                    blankToNull(row.studentCodeHash()),
                    row.rosterIdentityHash(),
                    rosterRow.className().trim(),
                    row.normalizedClassName(),
                    encrypt(rosterRow.parentName()),
                    encrypt(rosterRow.parentPhone()),
                    maskPhone(rosterRow.parentPhone()),
                    blankToNull(row.parentPhoneHash()),
                    encrypt(rosterRow.parentEmail()),
                    blankToNull(row.parentEmailHash()),
                    blankToNull(row.identityNumberHash()),
                    blankToNull(row.fallbackKeyHash()),
                    encrypt(rosterRow.notes()),
                    RosterStatus.ACTIVE.name(),
                    row.retentionExpiresAt()));
        }
        return rosterJdbcRepository.batchInsertRosterRows(insertRows);
    }

    public void updateRows(List<BookingRosterUpdate> updates) {
        if (updates == null || updates.isEmpty()) {
            return;
        }
        updates.forEach(update -> apply(update.existing(), update.row()));
        bookingRosterStudentRepository.saveAll(updates.stream().map(BookingRosterUpdate::existing).toList());
    }

    public void markActiveRowsDeleted(UUID operationPlanId, Instant deletedAt) {
        bookingRosterStudentRepository.markRowsDeletedByOperationPlanId(
                operationPlanId, RosterStatus.ACTIVE, RosterStatus.DELETED, deletedAt);
    }

    public BookingRosterStudent referenceById(UUID rosterStudentId) {
        return bookingRosterStudentRepository.getReferenceById(rosterStudentId);
    }

    private String encrypt(String value) {
        return stringConverter.convertToDatabaseColumn(blankToNull(value));
    }

    private String maskName(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return null;
        }
        String normalized = fullName.trim().replaceAll("\\s+", " ");
        if (normalized.length() <= 2) {
            return "*".repeat(normalized.length());
        }
        return normalized.charAt(0) + "***" + normalized.charAt(normalized.length() - 1);
    }

    private String maskPhone(String phone) {
        if (phone == null || phone.isBlank()) {
            return null;
        }
        String digits = phone.replaceAll("\\D", "");
        if (digits.length() <= 4) {
            return "****";
        }
        return "*".repeat(Math.max(0, digits.length() - 4)) + digits.substring(digits.length() - 4);
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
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
                row.rosterRow().parentEmail(),
                row.parentEmailHash(),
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
            String parentEmailHash,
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
                    parentPhoneHash, null, null, null, retentionExpiresAt);
        }
    }

    public record BookingRosterUpdate(BookingRosterStudent existing, BookingRosterRow row) {
    }
}
