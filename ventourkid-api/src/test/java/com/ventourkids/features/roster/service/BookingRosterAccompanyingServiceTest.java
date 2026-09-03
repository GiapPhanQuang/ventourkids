package com.ventourkids.features.roster.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.booking.repository.BookingVersionRepository;
import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.entity.TourGuideProfile;
import com.ventourkids.features.identity.repository.AccountRepository;
import com.ventourkids.features.identity.repository.TourGuideProfileRepository;
import com.ventourkids.features.roster.config.RosterRetentionProperties;
import com.ventourkids.features.roster.dto.AddPlanGuideRequest;
import com.ventourkids.features.roster.entity.AccompanyingParticipantRole;
import com.ventourkids.features.roster.entity.AccompanyingProvisionStatus;
import com.ventourkids.features.roster.entity.AccompanyingRosterStatus;
import com.ventourkids.features.roster.entity.BookingRosterAccompanying;
import com.ventourkids.features.roster.repository.AccompanyingJdbcRepository;
import com.ventourkids.features.roster.repository.BookingRosterAccompanyingRepository;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.tourguide.dto.QuickAddTourGuideRequest;
import com.ventourkids.management.tourguide.dto.TourGuideResponse;
import com.ventourkids.management.tourguide.entity.TourGuideStatus;
import com.ventourkids.management.tourguide.service.TourGuideService;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import com.ventourkids.management.operationplan.entity.OperationVehicle;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookingRosterAccompanyingServiceTest {

    @Mock
    private BookingRosterAccompanyingRepository accompanyingRepository;
    @Mock
    private BookingVersionRepository bookingVersionRepository;
    @Mock
    private AccompanyingJdbcRepository accompanyingJdbcRepository;
    @Mock
    private RosterRetentionProperties retentionProperties;
    @Mock
    private AccountRepository accountRepository;
    @Mock
    private TourGuideProfileRepository tourGuideProfileRepository;
    @Mock
    private TourGuideService tourGuideService;
    @Mock
    private OperationVehicleRepository operationVehicleRepository;

    private BookingRosterAccompanyingService service;
    private OperationPlan plan;
    private final UUID schoolId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new BookingRosterAccompanyingService(accompanyingRepository, bookingVersionRepository,
                accompanyingJdbcRepository,
                new StudentIdentityService(), retentionProperties, accountRepository, tourGuideProfileRepository,
                tourGuideService, operationVehicleRepository, mock(com.ventourkids.features.notification.service.GuideTourAssignmentNotifier.class));
        plan = new OperationPlan();
        plan.setId(UUID.randomUUID());
        Mockito.lenient().when(retentionProperties.getDays()).thenReturn(30);
        Mockito.lenient().when(accompanyingRepository.save(any(BookingRosterAccompanying.class)))
                .thenAnswer(inv -> inv.getArgument(0));
    }

    private TourGuideProfile registryGuide(String fullName, String phone) {
        Account account = new Account();
        account.setId(UUID.randomUUID());
        account.setFullName(fullName);
        account.setPhoneNumber(phone);
        TourGuideProfile profile = new TourGuideProfile();
        profile.setId(UUID.randomUUID());
        profile.setAccount(account);
        profile.setGuideCode("TG-0099");
        profile.setStatus(TourGuideStatus.ACTIVE);
        return profile;
    }

    @Test
    void createManual_withVehicleInPlan_assignsVehicleImmediately() {
        OperationVehicle vehicle = new OperationVehicle();
        vehicle.setId(UUID.randomUUID());
        vehicle.setOperationPlanId(plan.getId());
        vehicle.setVehicleType("Xe 45 chỗ");
        when(operationVehicleRepository.findById(vehicle.getId())).thenReturn(Optional.of(vehicle));

        BookingRosterAccompanying result = service.createManual(
                plan, schoolId, LocalDate.of(2026, 8, 15), AccompanyingParticipantRole.TEACHER,
                "Nguyễn Thị Mai", "0908000002", null, "5A", vehicle.getId());

        assertThat(result.getOperationVehicleId()).isEqualTo(vehicle.getId());
    }

    @Test
    void createManual_withVehicleFromAnotherPlan_rejectsRequest() {
        OperationVehicle vehicle = new OperationVehicle();
        vehicle.setId(UUID.randomUUID());
        vehicle.setOperationPlanId(UUID.randomUUID());
        vehicle.setVehicleType("Xe 29 chỗ");
        when(operationVehicleRepository.findById(vehicle.getId())).thenReturn(Optional.of(vehicle));

        assertThatThrownBy(() -> service.createManual(
                plan, schoolId, LocalDate.of(2026, 8, 15), AccompanyingParticipantRole.ACCOMPANYING_PARENT,
                "Lê Thị Hương", "0908000001", null, "5A", vehicle.getId()))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("code", "OPVEH_NOT_FOUND");
    }

    @Test
    void addGuideToPlan_withRegistryGuideId_linksExistingProfileWithoutProvisioning() {
        TourGuideProfile guide = registryGuide("Nguyễn Văn A", "0900000001");
        when(tourGuideProfileRepository.findById(guide.getId())).thenReturn(Optional.of(guide));
        when(accompanyingRepository.findByOperationPlan_IdAndRosterStatus(plan.getId(),
                AccompanyingRosterStatus.ACTIVE)).thenReturn(List.of());

        AddPlanGuideRequest req = new AddPlanGuideRequest();
        req.setRegistryGuideId(guide.getId());

        BookingRosterAccompanying result = service.addGuideToPlan(plan, schoolId, LocalDate.of(2026, 8, 15), req,
                UUID.randomUUID());

        assertThat(result.getParticipantRole()).isEqualTo(AccompanyingParticipantRole.TOUR_GUIDE);
        assertThat(result.getFullName()).isEqualTo("Nguyễn Văn A");
        assertThat(result.getUserProfileId()).isEqualTo(guide.getId());
        assertThat(result.getAccountId()).isEqualTo(guide.getAccount().getId());
        assertThat(result.getAccountProvisionStatus()).isEqualTo(AccompanyingProvisionStatus.LINKED_EXISTING);
        verify(tourGuideService, never()).quickAdd(any(), any());
    }

    @Test
    void addGuideToPlan_withRegistryGuideId_whenAlreadyAddedToPlan_throwsConflict() {
        TourGuideProfile guide = registryGuide("Nguyễn Văn A", "0900000001");
        when(tourGuideProfileRepository.findById(guide.getId())).thenReturn(Optional.of(guide));

        BookingRosterAccompanying alreadyLinked = new BookingRosterAccompanying(plan, schoolId, null, null,
                AccompanyingParticipantRole.TOUR_GUIDE, "Nguyễn Văn A", "0900000001", "hash", "identity", null,
                java.time.Instant.now());
        alreadyLinked.linkAccount(guide.getAccount().getId(), guide.getId(), AccompanyingProvisionStatus.LINKED_EXISTING);
        when(accompanyingRepository.findByOperationPlan_IdAndRosterStatus(plan.getId(),
                AccompanyingRosterStatus.ACTIVE)).thenReturn(List.of(alreadyLinked));

        AddPlanGuideRequest req = new AddPlanGuideRequest();
        req.setRegistryGuideId(guide.getId());

        assertThatThrownBy(() -> service.addGuideToPlan(plan, schoolId, LocalDate.of(2026, 8, 15), req,
                UUID.randomUUID()))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("code", "ACCOMPANYING_GUIDE_ALREADY_ADDED");
    }

    @Test
    void addGuideToPlan_withPhoneMatchingExistingGuide_linksWithoutProvisioning() {
        TourGuideProfile guide = registryGuide("Trần Thị B", "0900000002");
        when(accountRepository.findByPhoneNumber("0900000002")).thenReturn(Optional.of(guide.getAccount()));
        when(tourGuideProfileRepository.findByAccount_Id(guide.getAccount().getId())).thenReturn(Optional.of(guide));
        when(accompanyingRepository.findByOperationPlan_IdAndRosterStatus(plan.getId(),
                AccompanyingRosterStatus.ACTIVE)).thenReturn(List.of());

        AddPlanGuideRequest req = new AddPlanGuideRequest();
        req.setFullName("Trần Thị B (nhập tay)");
        req.setPhone("0900000002");

        BookingRosterAccompanying result = service.addGuideToPlan(plan, schoolId, LocalDate.of(2026, 8, 15), req,
                UUID.randomUUID());

        assertThat(result.getUserProfileId()).isEqualTo(guide.getId());
        assertThat(result.getAccountProvisionStatus()).isEqualTo(AccompanyingProvisionStatus.LINKED_EXISTING);
        assertThat(result.getFullName()).isEqualTo("Trần Thị B");
        verify(tourGuideService, never()).quickAdd(any(), any());
    }

    @Test
    void addGuideToPlan_withUnknownPhone_provisionsNewGuideAndLinks() {
        when(accountRepository.findByPhoneNumber("0900000003")).thenReturn(Optional.empty());
        UUID newAccountId = UUID.randomUUID();
        UUID newProfileId = UUID.randomUUID();
        TourGuideResponse provisioned = new TourGuideResponse(newProfileId, "TG-0100", TourGuideStatus.ACTIVE, null,
                Map.of(), newAccountId, "Lê Văn C", null, "0900000003", null, null);
        when(tourGuideService.quickAdd(any(QuickAddTourGuideRequest.class), any())).thenReturn(provisioned);

        AddPlanGuideRequest req = new AddPlanGuideRequest();
        req.setFullName("Lê Văn C");
        req.setPhone("0900000003");

        BookingRosterAccompanying result = service.addGuideToPlan(plan, schoolId, LocalDate.of(2026, 8, 15), req,
                UUID.randomUUID());

        assertThat(result.getUserProfileId()).isEqualTo(newProfileId);
        assertThat(result.getAccountId()).isEqualTo(newAccountId);
        assertThat(result.getAccountProvisionStatus()).isEqualTo(AccompanyingProvisionStatus.PROVISIONED);
        assertThat(result.getFullName()).isEqualTo("Lê Văn C");
    }

    @Test
    void addGuideToPlan_withGuideCode_passesItThroughToQuickAdd() {
        when(accountRepository.findByPhoneNumber("0900000004")).thenReturn(Optional.empty());
        TourGuideResponse provisioned = new TourGuideResponse(UUID.randomUUID(), "HDV-QT-009",
                TourGuideStatus.ACTIVE, null, Map.of(), UUID.randomUUID(), "Vũ Thị D", null, "0900000004", null,
                null);
        when(tourGuideService.quickAdd(any(QuickAddTourGuideRequest.class), any())).thenReturn(provisioned);

        AddPlanGuideRequest req = new AddPlanGuideRequest();
        req.setFullName("Vũ Thị D");
        req.setPhone("0900000004");
        req.setGuideCode("HDV-QT-009");

        service.addGuideToPlan(plan, schoolId, LocalDate.of(2026, 8, 15), req, UUID.randomUUID());

        ArgumentCaptor<QuickAddTourGuideRequest> captor = ArgumentCaptor.forClass(QuickAddTourGuideRequest.class);
        verify(tourGuideService).quickAdd(captor.capture(), any());
        assertThat(captor.getValue().getGuideCode()).isEqualTo("HDV-QT-009");
    }

    @Test
    void removeFromPlan_tourGuideWhenRosterLocked_succeeds() {
        plan.setRosterLockedAt(Instant.parse("2026-09-01T00:00:00Z"));
        TourGuideProfile guide = registryGuide("Nguyễn Văn A", "0900000001");
        BookingRosterAccompanying row = new BookingRosterAccompanying(plan, schoolId, null, null,
                AccompanyingParticipantRole.TOUR_GUIDE, "Nguyễn Văn A", "0900000001", "hash", "identity", null,
                Instant.now());
        row.linkAccount(guide.getAccount().getId(), guide.getId(), AccompanyingProvisionStatus.LINKED_EXISTING);
        when(accompanyingRepository.findById(row.getId())).thenReturn(Optional.of(row));

        service.removeFromPlan(plan, row.getId(), Instant.parse("2026-09-03T08:00:00Z"));

        assertThat(row.getRosterStatus()).isEqualTo(AccompanyingRosterStatus.DELETED);
        verify(accompanyingRepository).save(row);
    }

    @Test
    void removeFromPlan_teacherWhenRosterLocked_throwsConflict() {
        plan.setRosterLockedAt(Instant.parse("2026-09-01T00:00:00Z"));
        BookingRosterAccompanying teacher = new BookingRosterAccompanying(plan, schoolId, null, null,
                AccompanyingParticipantRole.TEACHER, "Nguyễn Thị Mai", "0908000002", "hash", "identity", "5A",
                Instant.now());
        when(accompanyingRepository.findById(teacher.getId())).thenReturn(Optional.of(teacher));

        assertThatThrownBy(() -> service.removeFromPlan(plan, teacher.getId(), Instant.now()))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("code", "ROSTER_LOCKED");
        verify(accompanyingRepository, never()).save(any());
    }

    @Test
    void removeFromPlan_tourGuideOnVehicle_clearsVehicleSlot() {
        plan.setRosterLockedAt(Instant.parse("2026-09-01T00:00:00Z"));
        TourGuideProfile guide = registryGuide("Nguyễn Văn A", "0900000001");
        OperationVehicle vehicle = new OperationVehicle();
        vehicle.setId(UUID.randomUUID());
        vehicle.setOperationPlanId(plan.getId());
        vehicle.setTourGuideProfileId(guide.getId());

        BookingRosterAccompanying row = new BookingRosterAccompanying(plan, schoolId, null, null,
                AccompanyingParticipantRole.TOUR_GUIDE, "Nguyễn Văn A", "0900000001", "hash", "identity", null,
                Instant.now());
        row.linkAccount(guide.getAccount().getId(), guide.getId(), AccompanyingProvisionStatus.LINKED_EXISTING);
        row.setOperationVehicleId(vehicle.getId());
        when(accompanyingRepository.findById(row.getId())).thenReturn(Optional.of(row));
        when(operationVehicleRepository.findById(vehicle.getId())).thenReturn(Optional.of(vehicle));

        service.removeFromPlan(plan, row.getId(), Instant.now());

        assertThat(row.getOperationVehicleId()).isNull();
        assertThat(row.getRosterStatus()).isEqualTo(AccompanyingRosterStatus.DELETED);
        assertThat(vehicle.getTourGuideProfileId()).isNull();
        verify(operationVehicleRepository).save(vehicle);
    }
}
