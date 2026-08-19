package com.ventourkids.features.roster.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.booking.entity.BookingVersion;
import com.ventourkids.features.booking.entity.BookingVersionStatus;
import com.ventourkids.features.booking.repository.BookingVersionRepository;
import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.entity.TourGuideProfile;
import com.ventourkids.features.identity.repository.AccountRepository;
import com.ventourkids.features.identity.repository.TourGuideProfileRepository;
import com.ventourkids.features.roster.config.RosterRetentionProperties;
import com.ventourkids.features.roster.dto.AccompanyingRow;
import com.ventourkids.features.roster.dto.RosterErrorCode;
import com.ventourkids.features.roster.dto.AddPlanGuideRequest;
import com.ventourkids.features.roster.entity.AccompanyingParticipantRole;
import com.ventourkids.features.roster.entity.AccompanyingProvisionStatus;
import com.ventourkids.features.roster.entity.AccompanyingRosterStatus;
import com.ventourkids.features.roster.entity.BookingRosterAccompanying;
import com.ventourkids.features.roster.entity.RosterImportBatch;
import com.ventourkids.features.roster.repository.BookingRosterAccompanyingRepository;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import com.ventourkids.management.tourguide.dto.QuickAddTourGuideRequest;
import com.ventourkids.management.tourguide.dto.TourGuideResponse;
import com.ventourkids.management.tourguide.service.TourGuideService;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Persists operation-plan-scoped accompanying adults.
 */
@Service
public class BookingRosterAccompanyingService {
    private static final String INSERT_SQL = """
            insert into booking_roster_accompanying (
                id,
                school_id,
                import_batch_id,
                operation_plan_id,
                row_number,
                participant_role,
                full_name_encrypted,
                full_name_masked,
                phone_encrypted,
                phone_masked,
                phone_hash,
                email_encrypted,
                accompanying_identity_hash,
                assigned_class_name,
                roster_status,
                account_provision_status,
                retention_expires_at,
                created_at,
                updated_at
            ) values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;

    private final BookingRosterAccompanyingRepository accompanyingRepository;
    private final BookingVersionRepository bookingVersionRepository;
    private final JdbcTemplate jdbcTemplate;
    private final StudentIdentityService identityService;
    private final RosterRetentionProperties retentionProperties;
    private final AccountRepository accountRepository;
    private final TourGuideProfileRepository tourGuideProfileRepository;
    private final TourGuideService tourGuideService;
    private final OperationVehicleRepository operationVehicleRepository;
    private final AesStringConverter stringConverter = new AesStringConverter();

    public BookingRosterAccompanyingService(BookingRosterAccompanyingRepository accompanyingRepository,
                                            BookingVersionRepository bookingVersionRepository,
                                            JdbcTemplate jdbcTemplate,
                                            StudentIdentityService identityService,
                                            RosterRetentionProperties retentionProperties,
                                            AccountRepository accountRepository,
                                            TourGuideProfileRepository tourGuideProfileRepository,
                                            TourGuideService tourGuideService,
                                            OperationVehicleRepository operationVehicleRepository) {
        this.accompanyingRepository = accompanyingRepository;
        this.bookingVersionRepository = bookingVersionRepository;
        this.jdbcTemplate = jdbcTemplate;
        this.identityService = identityService;
        this.retentionProperties = retentionProperties;
        this.accountRepository = accountRepository;
        this.tourGuideProfileRepository = tourGuideProfileRepository;
        this.tourGuideService = tourGuideService;
        this.operationVehicleRepository = operationVehicleRepository;
    }

    /**
     * Thêm 1 người lớn đi kèm nhập tay (HDV không thuộc biên chế công ty, hoặc GV/PH bổ sung
     * ngoài file import) — không gắn với batch import nào (V55, {@code importBatch = null}).
     */
    public BookingRosterAccompanying createManual(OperationPlan operationPlan, UUID schoolId,
            LocalDate desiredTourDate, AccompanyingParticipantRole participantRole, String fullName, String phone,
            String email, String assignedClassName, UUID operationVehicleId) {
        BookingVersion acceptedVersion = bookingVersionRepository.findByBooking_IdAndStatus(operationPlan.getBookingId(), BookingVersionStatus.ACCEPTED)
                .orElse(null);
        if (acceptedVersion != null) {
            if (participantRole == AccompanyingParticipantRole.TEACHER || participantRole == AccompanyingParticipantRole.HOMEROOM_TEACHER) {
                long currentTeachers = accompanyingRepository.countByOperationPlan_IdAndParticipantRoleAndRosterStatus(
                        operationPlan.getId(), AccompanyingParticipantRole.TEACHER, AccompanyingRosterStatus.ACTIVE)
                        + accompanyingRepository.countByOperationPlan_IdAndParticipantRoleAndRosterStatus(
                        operationPlan.getId(), AccompanyingParticipantRole.HOMEROOM_TEACHER, AccompanyingRosterStatus.ACTIVE);
                if (currentTeachers >= acceptedVersion.getNumberOfTeachers()) {
                    throw new AppException(RosterErrorCode.ROSTER_CONTRACT_TEACHER_COUNT_MISMATCH.name(),
                            "Số lượng giáo viên vượt quá giới hạn trên hợp đồng", HttpStatus.CONFLICT);
                }
            } else if (participantRole == AccompanyingParticipantRole.ACCOMPANYING_PARENT) {
                long currentParents = accompanyingRepository.countByOperationPlan_IdAndParticipantRoleAndRosterStatus(
                        operationPlan.getId(), AccompanyingParticipantRole.ACCOMPANYING_PARENT, AccompanyingRosterStatus.ACTIVE);
                if (currentParents >= acceptedVersion.getNumberOfParents()) {
                    throw new AppException(RosterErrorCode.ROSTER_CONTRACT_PARENT_COUNT_MISMATCH.name(),
                            "Số lượng phụ huynh đi cùng vượt quá giới hạn trên hợp đồng", HttpStatus.CONFLICT);
                }
            }
        }

        fullName = fullName.trim();
        phone = blankToNull(phone);
        email = blankToNull(email);
        assignedClassName = blankToNull(assignedClassName);
        String phoneHash = identityService.accompanyingPhoneHash(phone);
        String identityHash = identityService.accompanyingIdentityHash(operationPlan.getId(), participantRole,
                fullName, phone);
        assertNoDuplicate(operationPlan.getId(), identityHash, null);
        BookingRosterAccompanying adult = new BookingRosterAccompanying(operationPlan, schoolId, null, null,
                participantRole, fullName, phone, email, phoneHash, identityHash, assignedClassName,
                retentionDeadline(desiredTourDate));
        adult.setOperationVehicleId(resolveVehicleId(operationPlan.getId(), operationVehicleId));
        return accompanyingRepository.save(adult);
    }

    /** Edits a teacher/accompanying-parent roster row while preserving its account and vehicle links. */
    @Transactional
    public BookingRosterAccompanying updateManual(UUID operationPlanId, UUID accompanyingId,
            AccompanyingParticipantRole participantRole, String fullName, String phone, String email,
            String assignedClassName, UUID operationVehicleId) {
        BookingRosterAccompanying adult = accompanyingRepository.findById(accompanyingId)
                .filter(row -> operationPlanId.equals(row.getOperationPlanId()))
                .orElseThrow(() -> new AppException("ACCOMPANYING_NOT_FOUND",
                        "Accompanying adult not found", HttpStatus.NOT_FOUND));
        if (adult.getRosterStatus() != AccompanyingRosterStatus.ACTIVE) {
            throw new AppException("ACCOMPANYING_NOT_ACTIVE",
                    "Chỉ có thể cập nhật người đi cùng đang hoạt động", HttpStatus.CONFLICT);
        }

        fullName = fullName.trim();
        phone = blankToNull(phone);
        email = blankToNull(email);
        assignedClassName = blankToNull(assignedClassName);
        String phoneHash = identityService.accompanyingPhoneHash(phone);
        String identityHash = identityService.accompanyingIdentityHash(operationPlanId, participantRole,
                fullName, phone);
        assertNoDuplicate(operationPlanId, identityHash, accompanyingId);
        adult.updateManualDetails(participantRole, fullName, phone, email, phoneHash, identityHash, assignedClassName);
        adult.setOperationVehicleId(resolveVehicleId(operationPlanId, operationVehicleId));
        return accompanyingRepository.save(adult);
    }

    private UUID resolveVehicleId(UUID operationPlanId, UUID operationVehicleId) {
        if (operationVehicleId == null) {
            return null;
        }
        return operationVehicleRepository.findById(operationVehicleId)
                .filter(vehicle -> operationPlanId.equals(vehicle.getOperationPlanId()))
                .map(vehicle -> vehicle.getId())
                .orElseThrow(() -> new AppException("OPVEH_NOT_FOUND",
                        "Operation vehicle does not belong to this plan", HttpStatus.NOT_FOUND));
    }

    /**
     * Thêm 1 HDV vào plan (GuideAssignmentTab, 2026-07-24) — {@code registryGuideId} thì liên kết
     * thẳng 1 HDV có sẵn trong danh mục; ngược lại tra theo SĐT: khớp HDV có sẵn thì liên kết, không
     * khớp thì tự tạo Account+profile mới qua {@link TourGuideService#quickAdd} (giống hành vi
     * TourGuideServiceImpl.quickAdd — không mật khẩu, hoàn thiện sau).
     *
     * <p>{@code @Transactional} bắt buộc: {@code profile.getAccount()} là quan hệ LAZY —
     * open-in-view=false nên session đóng ngay sau {@code findById}/{@code findByPhoneNumber} nếu
     * không có transaction bao ngoài, truy cập account sau đó ném LazyInitializationException.
     */
    @Transactional
    public BookingRosterAccompanying addGuideToPlan(OperationPlan operationPlan, UUID schoolId,
            LocalDate desiredTourDate, AddPlanGuideRequest req, UUID actorAccountId) {
        if (req.getRegistryGuideId() != null) {
            TourGuideProfile profile = tourGuideProfileRepository.findById(req.getRegistryGuideId())
                    .orElseThrow(() -> new AppException("TGD_GUIDE_NOT_FOUND", "Tour guide not found",
                            HttpStatus.NOT_FOUND));
            return linkGuideRow(operationPlan, schoolId, desiredTourDate, profile,
                    AccompanyingProvisionStatus.LINKED_EXISTING);
        }

        String phone = blankToNull(req.getPhone());
        if (phone != null) {
            Optional<TourGuideProfile> existing = accountRepository.findByPhoneNumber(phone)
                    .flatMap(account -> tourGuideProfileRepository.findByAccount_Id(account.getId()));
            if (existing.isPresent()) {
                return linkGuideRow(operationPlan, schoolId, desiredTourDate, existing.get(),
                        AccompanyingProvisionStatus.LINKED_EXISTING);
            }
        }

        QuickAddTourGuideRequest quickAdd = new QuickAddTourGuideRequest();
        quickAdd.setFullName(req.getFullName());
        quickAdd.setPhone(req.getPhone());
        quickAdd.setGuideCode(req.getGuideCode());
        TourGuideResponse provisioned = tourGuideService.quickAdd(quickAdd, actorAccountId);

        String phoneHash = identityService.accompanyingPhoneHash(provisioned.phoneNumber());
        String identityHash = identityService.accompanyingIdentityHash(operationPlan.getId(),
                AccompanyingParticipantRole.TOUR_GUIDE, provisioned.fullName(), provisioned.phoneNumber());
        BookingRosterAccompanying adult = new BookingRosterAccompanying(operationPlan, schoolId, null, null,
                AccompanyingParticipantRole.TOUR_GUIDE, provisioned.fullName(), provisioned.phoneNumber(), phoneHash,
                identityHash, null, retentionDeadline(desiredTourDate));
        adult.linkAccount(provisioned.accountId(), provisioned.id(), AccompanyingProvisionStatus.PROVISIONED);
        return accompanyingRepository.save(adult);
    }

    private BookingRosterAccompanying linkGuideRow(OperationPlan operationPlan, UUID schoolId,
            LocalDate desiredTourDate, TourGuideProfile profile, AccompanyingProvisionStatus status) {
        boolean alreadyAdded = accompanyingRepository
                .findByOperationPlan_IdAndRosterStatus(operationPlan.getId(), AccompanyingRosterStatus.ACTIVE)
                .stream()
                .anyMatch(row -> profile.getId().equals(row.getUserProfileId()));
        if (alreadyAdded) {
            throw new AppException("ACCOMPANYING_GUIDE_ALREADY_ADDED",
                    "Hướng dẫn viên này đã được thêm vào danh sách", HttpStatus.CONFLICT);
        }

        Account account = profile.getAccount();
        String phoneHash = identityService.accompanyingPhoneHash(account.getPhoneNumber());
        String identityHash = identityService.accompanyingIdentityHash(operationPlan.getId(),
                AccompanyingParticipantRole.TOUR_GUIDE, account.getFullName(), account.getPhoneNumber());
        BookingRosterAccompanying adult = new BookingRosterAccompanying(operationPlan, schoolId, null, null,
                AccompanyingParticipantRole.TOUR_GUIDE, account.getFullName(), account.getPhoneNumber(), phoneHash,
                identityHash, null, retentionDeadline(desiredTourDate));
        adult.linkAccount(account.getId(), profile.getId(), status);
        return accompanyingRepository.save(adult);
    }

    /** Xoá mềm — dùng cho cả dòng nhập tay lẫn dòng import, đúng cơ chế rosterStatus đã có sẵn. */
    @Transactional
    public void softDelete(UUID operationPlanId, UUID accompanyingId, Instant deletedAt) {
        BookingRosterAccompanying adult = accompanyingRepository.findById(accompanyingId)
                .filter(row -> operationPlanId.equals(row.getOperationPlanId()))
                .orElseThrow(() -> new AppException("ACCOMPANYING_NOT_FOUND",
                        "Accompanying adult not found", HttpStatus.NOT_FOUND));
        adult.markDeleted(deletedAt);
        accompanyingRepository.save(adult);
    }

    private void assertNoDuplicate(UUID operationPlanId, String identityHash, UUID excludeId) {
        Optional<BookingRosterAccompanying> conflict = accompanyingRepository
                .findFirstByOperationPlan_IdAndAccompanyingIdentityHashAndRosterStatus(
                        operationPlanId, identityHash, AccompanyingRosterStatus.ACTIVE);
        if (conflict.isPresent() && (excludeId == null || !excludeId.equals(conflict.get().getId()))) {
            throw new AppException("ACCOMPANYING_DUPLICATE",
                    "Người đi cùng này đã tồn tại trong danh sách", HttpStatus.CONFLICT);
        }
    }

    private Instant retentionDeadline(LocalDate desiredTourDate) {
        if (desiredTourDate == null) {
            return Instant.now().plusSeconds(retentionProperties.getDays() * 24L * 60L * 60L);
        }
        return desiredTourDate.plusDays(retentionProperties.getDays()).atStartOfDay().toInstant(ZoneOffset.UTC);
    }

    public List<UUID> createRows(List<AccompanyingPersistRow> rows) {
        if (rows == null || rows.isEmpty()) {
            return List.of();
        }
        List<UUID> createdIds = new java.util.ArrayList<>(rows.size());
        for (int i = 0; i < rows.size(); i++) {
            createdIds.add(UUID.randomUUID());
        }
        jdbcTemplate.batchUpdate(INSERT_SQL, new BatchPreparedStatementSetter() {
            @Override
            public void setValues(PreparedStatement ps, int index) throws SQLException {
                setInsertValues(ps, rows.get(index), createdIds.get(index), Instant.now());
            }

            @Override
            public int getBatchSize() {
                return rows.size();
            }
        });
        return createdIds;
    }

    public void updateRows(List<AccompanyingUpdate> updates) {
        if (updates == null || updates.isEmpty()) {
            return;
        }
        updates.forEach(update -> apply(update.existing(), update.row()));
        accompanyingRepository.saveAll(updates.stream().map(AccompanyingUpdate::existing).toList());
    }

    /**
     * Soft-delete ACTIVE school-roster adults on REPLACE import.
     * Keeps {@link AccompanyingParticipantRole#TOUR_GUIDE} (Ops gán HDV vào xe).
     */
    public void markActiveRowsDeleted(UUID operationPlanId, Instant deletedAt) {
        accompanyingRepository.markSchoolRosterRowsDeletedByOperationPlanId(
                operationPlanId,
                AccompanyingRosterStatus.ACTIVE,
                AccompanyingRosterStatus.DELETED,
                deletedAt,
                AccompanyingParticipantRole.TOUR_GUIDE);
    }

    public BookingRosterAccompanying referenceById(UUID id) {
        return accompanyingRepository.getReferenceById(id);
    }

    private void setInsertValues(PreparedStatement ps, AccompanyingPersistRow row, UUID id, Instant now)
            throws SQLException {
        AccompanyingRow source = row.row();
        ps.setObject(1, id);
        ps.setObject(2, row.schoolId());
        ps.setObject(3, row.importBatch().getId());
        ps.setObject(4, row.operationPlan().getId());
        ps.setObject(5, source.rowNumber());
        ps.setString(6, source.participantRole().name());
        ps.setString(7, encrypt(source.fullName()));
        ps.setString(8, maskName(source.fullName()));
        ps.setString(9, encrypt(source.phone()));
        ps.setString(10, maskPhone(source.phone()));
        ps.setString(11, blankToNull(row.phoneHash()));
        ps.setString(12, encrypt(source.email()));
        ps.setString(13, row.accompanyingIdentityHash());
        ps.setString(14, blankToNull(source.assignedClassName()));
        ps.setString(15, AccompanyingRosterStatus.ACTIVE.name());
        ps.setString(16, AccompanyingProvisionStatus.PENDING.name());
        ps.setTimestamp(17, Timestamp.from(row.retentionExpiresAt()));
        ps.setTimestamp(18, Timestamp.from(now));
        ps.setTimestamp(19, Timestamp.from(now));
    }

    private void apply(BookingRosterAccompanying existing, AccompanyingPersistRow row) {
        existing.updateFromImport(
                row.importBatch(),
                row.row().rowNumber(),
                row.row().participantRole(),
                row.row().fullName(),
                row.row().phone(),
                row.row().email(),
                row.phoneHash(),
                row.accompanyingIdentityHash(),
                row.row().assignedClassName(),
                row.retentionExpiresAt());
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

    public record AccompanyingPersistRow(
            OperationPlan operationPlan,
            UUID schoolId,
            RosterImportBatch importBatch,
            AccompanyingRow row,
            String phoneHash,
            String accompanyingIdentityHash,
            Instant retentionExpiresAt) {
    }

    public record AccompanyingUpdate(BookingRosterAccompanying existing, AccompanyingPersistRow row) {
    }
}
