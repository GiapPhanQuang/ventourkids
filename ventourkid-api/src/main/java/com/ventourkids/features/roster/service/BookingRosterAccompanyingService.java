package com.ventourkids.features.roster.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.booking.repository.BookingVersionRepository;
import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.entity.TourGuideProfile;
import com.ventourkids.features.identity.repository.AccountRepository;
import com.ventourkids.features.identity.repository.TourGuideProfileRepository;
import com.ventourkids.features.notification.service.GuideTourAssignmentNotifier;
import com.ventourkids.features.roster.config.RosterRetentionProperties;
import com.ventourkids.features.roster.dto.AccompanyingRow;
import com.ventourkids.features.roster.dto.AddPlanGuideRequest;
import com.ventourkids.features.roster.entity.AccompanyingParticipantRole;
import com.ventourkids.features.roster.entity.AccompanyingProvisionStatus;
import com.ventourkids.features.roster.entity.AccompanyingRosterStatus;
import com.ventourkids.features.roster.entity.BookingRosterAccompanying;
import com.ventourkids.features.roster.entity.RosterImportBatch;
import com.ventourkids.features.roster.repository.AccompanyingJdbcRepository;
import com.ventourkids.features.roster.repository.AccompanyingJdbcRepository.AccompanyingInsertRow;
import com.ventourkids.features.roster.repository.BookingRosterAccompanyingRepository;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import com.ventourkids.management.tourguide.dto.QuickAddTourGuideRequest;
import com.ventourkids.management.tourguide.dto.TourGuideResponse;
import com.ventourkids.management.tourguide.service.TourGuideService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class BookingRosterAccompanyingService {

    private final BookingRosterAccompanyingRepository accompanyingRepository;
    private final BookingVersionRepository bookingVersionRepository;
    private final AccompanyingJdbcRepository accompanyingJdbcRepository;
    private final StudentIdentityService identityService;
    private final RosterRetentionProperties retentionProperties;
    private final AccountRepository accountRepository;
    private final TourGuideProfileRepository tourGuideProfileRepository;
    private final TourGuideService tourGuideService;
    private final OperationVehicleRepository operationVehicleRepository;
    private final GuideTourAssignmentNotifier guideTourAssignmentNotifier;
    private final AesStringConverter stringConverter = new AesStringConverter();

    public BookingRosterAccompanyingService(BookingRosterAccompanyingRepository accompanyingRepository,
                                            BookingVersionRepository bookingVersionRepository,
                                            AccompanyingJdbcRepository accompanyingJdbcRepository,
                                            StudentIdentityService identityService,
                                            RosterRetentionProperties retentionProperties,
                                            AccountRepository accountRepository,
                                            TourGuideProfileRepository tourGuideProfileRepository,
                                            TourGuideService tourGuideService,
                                            OperationVehicleRepository operationVehicleRepository,
                                            GuideTourAssignmentNotifier guideTourAssignmentNotifier) {
        this.accompanyingRepository = accompanyingRepository;
        this.bookingVersionRepository = bookingVersionRepository;
        this.accompanyingJdbcRepository = accompanyingJdbcRepository;
        this.identityService = identityService;
        this.retentionProperties = retentionProperties;
        this.accountRepository = accountRepository;
        this.tourGuideProfileRepository = tourGuideProfileRepository;
        this.tourGuideService = tourGuideService;
        this.operationVehicleRepository = operationVehicleRepository;
        this.guideTourAssignmentNotifier = guideTourAssignmentNotifier;
    }

    public BookingRosterAccompanying createManual(OperationPlan operationPlan, UUID schoolId,
            LocalDate desiredTourDate, AccompanyingParticipantRole participantRole, String fullName, String phone,
            String email, String assignedClassName, UUID operationVehicleId) {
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
        BookingRosterAccompanying saved = accompanyingRepository.save(adult);
        guideTourAssignmentNotifier.notifyIfPlanReady(operationPlan, provisioned.id());
        return saved;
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
        BookingRosterAccompanying saved = accompanyingRepository.save(adult);
        guideTourAssignmentNotifier.notifyIfPlanReady(operationPlan, profile.getId());
        return saved;
    }

    /**
     * Remove an accompanying row. Roster lock (chốt HS/GV/PH) does not apply to TOUR_GUIDE —
     * guide assignment continues after lock-roster (SW1). Teachers/parents stay locked.
     */
    @Transactional
    public void removeFromPlan(OperationPlan plan, UUID accompanyingId, Instant deletedAt) {
        BookingRosterAccompanying adult = accompanyingRepository.findById(accompanyingId)
                .filter(row -> plan.getId().equals(row.getOperationPlanId()))
                .orElseThrow(() -> new AppException("ACCOMPANYING_NOT_FOUND",
                        "Accompanying adult not found", HttpStatus.NOT_FOUND));
        boolean tourGuide = adult.getParticipantRole() == AccompanyingParticipantRole.TOUR_GUIDE;
        if (!tourGuide && plan.getRosterLockedAt() != null) {
            throw new AppException("ROSTER_LOCKED",
                    "Roster has been locked and can no longer be changed", HttpStatus.CONFLICT);
        }
        if (tourGuide) {
            detachGuideFromVehicle(adult);
        }
        adult.markDeleted(deletedAt);
        accompanyingRepository.save(adult);
    }

    @Transactional
    public void softDelete(UUID operationPlanId, UUID accompanyingId, Instant deletedAt) {
        BookingRosterAccompanying adult = accompanyingRepository.findById(accompanyingId)
                .filter(row -> operationPlanId.equals(row.getOperationPlanId()))
                .orElseThrow(() -> new AppException("ACCOMPANYING_NOT_FOUND",
                        "Accompanying adult not found", HttpStatus.NOT_FOUND));
        adult.markDeleted(deletedAt);
        accompanyingRepository.save(adult);
    }

    private void detachGuideFromVehicle(BookingRosterAccompanying adult) {
        UUID vehicleId = adult.getOperationVehicleId();
        UUID profileId = adult.getUserProfileId();
        if (vehicleId == null && profileId == null) {
            return;
        }
        adult.setOperationVehicleId(null);
        if (vehicleId == null || profileId == null) {
            return;
        }
        operationVehicleRepository.findById(vehicleId).ifPresent(vehicle -> {
            if (adult.getOperationPlanId().equals(vehicle.getOperationPlanId())
                    && profileId.equals(vehicle.getTourGuideProfileId())) {
                vehicle.setTourGuideProfileId(null);
                operationVehicleRepository.save(vehicle);
            }
        });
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
        List<AccompanyingInsertRow> insertRows = new ArrayList<>(rows.size());
        for (AccompanyingPersistRow row : rows) {
            AccompanyingRow source = row.row();
            insertRows.add(new AccompanyingInsertRow(
                    row.schoolId(),
                    row.importBatch().getId(),
                    row.operationPlan().getId(),
                    source.rowNumber(),
                    source.participantRole().name(),
                    encrypt(source.fullName()),
                    maskName(source.fullName()),
                    encrypt(source.phone()),
                    maskPhone(source.phone()),
                    blankToNull(row.phoneHash()),
                    encrypt(source.email()),
                    row.accompanyingIdentityHash(),
                    blankToNull(source.assignedClassName()),
                    AccompanyingRosterStatus.ACTIVE.name(),
                    AccompanyingProvisionStatus.PENDING.name(),
                    row.retentionExpiresAt()));
        }
        return accompanyingJdbcRepository.batchInsertAccompanyingRows(insertRows);
    }

    public void updateRows(List<AccompanyingUpdate> updates) {
        if (updates == null || updates.isEmpty()) {
            return;
        }
        updates.forEach(update -> apply(update.existing(), update.row()));
        accompanyingRepository.saveAll(updates.stream().map(AccompanyingUpdate::existing).toList());
    }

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
