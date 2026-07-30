package com.ventourkids.management.tourguide.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.entity.AccountRoleAssignment;
import com.ventourkids.features.identity.entity.Role;
import com.ventourkids.features.identity.entity.TourGuideProfile;
import com.ventourkids.features.identity.repository.AccountRepository;
import com.ventourkids.features.identity.repository.AccountRoleAssignmentRepository;
import com.ventourkids.features.identity.repository.RoleRepository;
import com.ventourkids.features.identity.repository.TourGuideProfileRepository;
import com.ventourkids.management.tourguide.dto.QuickAddTourGuideRequest;
import com.ventourkids.management.tourguide.dto.RegisterTourGuideRequest;
import com.ventourkids.management.tourguide.dto.TourGuideResponse;
import com.ventourkids.management.tourguide.dto.UnregisteredAccountResponse;
import com.ventourkids.management.tourguide.dto.UpdateTourGuideRequest;
import com.ventourkids.management.tourguide.entity.TourGuideStatus;
import com.ventourkids.management.tourguide.event.TourGuideEvents;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests per KTBMS-RESOURCE-TDD-001 (TGD-TC-001..007). Bám implementation thật:
 * events là nested record {@code TourGuideEvents.Registered/StatusChanged}, DTO request là POJO
 * (setter). Oracle: ADR-RESOURCE-01 (guideCode TG-%04d từ sequence, 2-state ACTIVE/INACTIVE),
 * EDS-001 (register không tự gán role; update chỉ licenseUrl).
 */
@ExtendWith(MockitoExtension.class)
class TourGuideServiceImplTest {

    private static final UUID ACTOR_ACCOUNT_ID = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    private static final String ROLE_TOUR_GUIDE = "TOUR_GUIDE";

    @Mock
    private TourGuideProfileRepository tourGuideProfileRepository;
    @Mock
    private AccountRepository accountRepository;
    @Mock
    private AccountRoleAssignmentRepository accountRoleAssignmentRepository;
    @Mock
    private RoleRepository roleRepository;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    private TourGuideService service;

    @BeforeEach
    void setUp() {
        service = new TourGuideServiceImpl(tourGuideProfileRepository, accountRepository,
                accountRoleAssignmentRepository, roleRepository, eventPublisher);
    }

    private Account makeTourGuideAccount() {
        Account a = new Account();
        a.setId(UUID.randomUUID());
        a.setFullName("Trần Văn B");
        a.setEmail("guide.b@ventourkids.vn");
        a.setPhoneNumber("0900000002");
        return a;
    }

    private TourGuideProfile makeProfile(Account account, TourGuideStatus status) {
        TourGuideProfile p = new TourGuideProfile();
        p.setId(UUID.randomUUID());
        p.setAccount(account);
        p.setGuideCode("TG-0007");
        p.setStatus(status);
        return p;
    }

    private RegisterTourGuideRequest registerRequest(UUID accountId, String licenseUrl) {
        RegisterTourGuideRequest req = new RegisterTourGuideRequest();
        req.setAccountId(accountId);
        req.setLicenseUrl(licenseUrl);
        return req;
    }

    // TGD-TC-001 — Oracle: ADR-RESOURCE-01 §Decision (TG-%04d từ sequence, status ACTIVE)
    @Test
    void register_shouldCreateProfileWithSequenceCodeAndPublishEvent() {
        Account account = makeTourGuideAccount();
        when(accountRepository.findById(account.getId())).thenReturn(Optional.of(account));
        when(accountRoleAssignmentRepository.existsByAccount_IdAndRole_Code(account.getId(), ROLE_TOUR_GUIDE))
                .thenReturn(true);
        when(tourGuideProfileRepository.findByAccount_Id(account.getId())).thenReturn(Optional.empty());
        when(tourGuideProfileRepository.nextGuideCodeSeq()).thenReturn(7L);
        when(tourGuideProfileRepository.save(any(TourGuideProfile.class))).thenAnswer(inv -> inv.getArgument(0));

        TourGuideResponse res = service.register(registerRequest(account.getId(), null), ACTOR_ACCOUNT_ID);

        assertThat(res.guideCode()).isEqualTo("TG-0007");
        assertThat(res.status()).isEqualTo(TourGuideStatus.ACTIVE);
        assertThat(res.accountId()).isEqualTo(account.getId());
        ArgumentCaptor<TourGuideEvents.Registered> captor = ArgumentCaptor.forClass(TourGuideEvents.Registered.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertThat(captor.getValue().guideCode()).isEqualTo("TG-0007");
        assertThat(captor.getValue().actorAccountId()).isEqualTo(ACTOR_ACCOUNT_ID);
    }

    // TGD-TC-001 (companion) — licenseUrl trim, guideCode KHÔNG lấy từ request
    @Test
    void register_shouldTrimLicenseUrlAndIgnoreClientGuideCode() {
        Account account = makeTourGuideAccount();
        when(accountRepository.findById(account.getId())).thenReturn(Optional.of(account));
        when(accountRoleAssignmentRepository.existsByAccount_IdAndRole_Code(account.getId(), ROLE_TOUR_GUIDE))
                .thenReturn(true);
        when(tourGuideProfileRepository.findByAccount_Id(account.getId())).thenReturn(Optional.empty());
        when(tourGuideProfileRepository.nextGuideCodeSeq()).thenReturn(1L);
        when(tourGuideProfileRepository.save(any(TourGuideProfile.class))).thenAnswer(inv -> inv.getArgument(0));

        TourGuideResponse res = service.register(registerRequest(account.getId(), "  https://x/license.pdf  "),
                ACTOR_ACCOUNT_ID);

        assertThat(res.licenseUrl()).isEqualTo("https://x/license.pdf");
        assertThat(res.guideCode()).isEqualTo("TG-0001");
    }

    // ===== quickAdd (2026-07-24) — HDV không thuộc biên chế, chỉ tên+SĐT, account chưa có mật khẩu =====

    @Test
    void quickAdd_createsAccountRoleAndProfileWithoutPassword() {
        Role tourGuideRole = new Role();
        tourGuideRole.setId(UUID.randomUUID());
        tourGuideRole.setCode(ROLE_TOUR_GUIDE);
        when(accountRepository.existsByPhoneNumber("0911222333")).thenReturn(false);
        when(roleRepository.findByCode(ROLE_TOUR_GUIDE)).thenReturn(Optional.of(tourGuideRole));
        when(accountRepository.save(any(Account.class))).thenAnswer(inv -> inv.getArgument(0));
        when(tourGuideProfileRepository.nextGuideCodeSeq()).thenReturn(9L);
        when(tourGuideProfileRepository.save(any(TourGuideProfile.class))).thenAnswer(inv -> inv.getArgument(0));

        QuickAddTourGuideRequest req = new QuickAddTourGuideRequest();
        req.setFullName("Nguyễn Văn Hùng");
        req.setPhone("0911222333");
        TourGuideResponse res = service.quickAdd(req, ACTOR_ACCOUNT_ID);

        assertThat(res.guideCode()).isEqualTo("TG-0009");
        assertThat(res.status()).isEqualTo(TourGuideStatus.ACTIVE);
        assertThat(res.fullName()).isEqualTo("Nguyễn Văn Hùng");
        assertThat(res.phoneNumber()).isEqualTo("0911222333");

        ArgumentCaptor<Account> accountCaptor = ArgumentCaptor.forClass(Account.class);
        verify(accountRepository).save(accountCaptor.capture());
        assertThat(accountCaptor.getValue().getPasswordHash()).isNull();
        assertThat(accountCaptor.getValue().getEmail()).isNull();

        ArgumentCaptor<AccountRoleAssignment> assignmentCaptor = ArgumentCaptor.forClass(AccountRoleAssignment.class);
        verify(accountRoleAssignmentRepository).save(assignmentCaptor.capture());
        assertThat(assignmentCaptor.getValue().getRole()).isEqualTo(tourGuideRole);
    }

    // attrs (2026-07-24) — bucket jsonb tự do cho thông tin ngoài guideCode/licenseUrl
    @Test
    void quickAdd_withAttrs_savesThemOnProfile() {
        Role tourGuideRole = new Role();
        tourGuideRole.setId(UUID.randomUUID());
        tourGuideRole.setCode(ROLE_TOUR_GUIDE);
        when(accountRepository.existsByPhoneNumber("0911222333")).thenReturn(false);
        when(roleRepository.findByCode(ROLE_TOUR_GUIDE)).thenReturn(Optional.of(tourGuideRole));
        when(accountRepository.save(any(Account.class))).thenAnswer(inv -> inv.getArgument(0));
        when(tourGuideProfileRepository.nextGuideCodeSeq()).thenReturn(9L);
        when(tourGuideProfileRepository.save(any(TourGuideProfile.class))).thenAnswer(inv -> inv.getArgument(0));

        QuickAddTourGuideRequest req = new QuickAddTourGuideRequest();
        req.setFullName("Nguyễn Văn Hùng");
        req.setPhone("0911222333");
        req.setAttrs(java.util.Map.of("dateOfBirth", "1990-01-01", "languages", "Tiếng Anh"));
        TourGuideResponse res = service.quickAdd(req, ACTOR_ACCOUNT_ID);

        assertThat(res.attrs()).containsEntry("dateOfBirth", "1990-01-01").containsEntry("languages", "Tiếng Anh");
    }

    @Test
    void update_withNullAttrs_keepsExistingAttrs() {
        Account account = makeTourGuideAccount();
        TourGuideProfile profile = makeProfile(account, TourGuideStatus.ACTIVE);
        profile.setAttrs(java.util.Map.of("idNumber", "001099012345"));
        when(tourGuideProfileRepository.findById(profile.getId())).thenReturn(Optional.of(profile));
        when(tourGuideProfileRepository.save(any(TourGuideProfile.class))).thenAnswer(inv -> inv.getArgument(0));

        UpdateTourGuideRequest req = new UpdateTourGuideRequest();
        req.setLicenseUrl("https://new/license.pdf");
        TourGuideResponse res = service.update(profile.getId(), req, ACTOR_ACCOUNT_ID);

        assertThat(res.attrs()).containsEntry("idNumber", "001099012345");
    }

    @Test
    void update_withAttrs_overwritesExistingAttrs() {
        Account account = makeTourGuideAccount();
        TourGuideProfile profile = makeProfile(account, TourGuideStatus.ACTIVE);
        profile.setAttrs(java.util.Map.of("idNumber", "old"));
        when(tourGuideProfileRepository.findById(profile.getId())).thenReturn(Optional.of(profile));
        when(tourGuideProfileRepository.save(any(TourGuideProfile.class))).thenAnswer(inv -> inv.getArgument(0));

        UpdateTourGuideRequest req = new UpdateTourGuideRequest();
        req.setAttrs(java.util.Map.of("idNumber", "new", "note", "Ưu tiên tuyến miền Trung"));
        TourGuideResponse res = service.update(profile.getId(), req, ACTOR_ACCOUNT_ID);

        assertThat(res.attrs()).containsEntry("idNumber", "new").containsEntry("note", "Ưu tiên tuyến miền Trung");
    }

    @Test
    void quickAdd_withGuideCode_usesProvidedCodeInsteadOfSequence() {
        Role tourGuideRole = new Role();
        tourGuideRole.setId(UUID.randomUUID());
        tourGuideRole.setCode(ROLE_TOUR_GUIDE);
        when(accountRepository.existsByPhoneNumber("0911222444")).thenReturn(false);
        when(tourGuideProfileRepository.findByGuideCode("HDV-QT-005")).thenReturn(Optional.empty());
        when(roleRepository.findByCode(ROLE_TOUR_GUIDE)).thenReturn(Optional.of(tourGuideRole));
        when(accountRepository.save(any(Account.class))).thenAnswer(inv -> inv.getArgument(0));
        when(tourGuideProfileRepository.save(any(TourGuideProfile.class))).thenAnswer(inv -> inv.getArgument(0));

        QuickAddTourGuideRequest req = new QuickAddTourGuideRequest();
        req.setFullName("Đỗ Văn Kiên");
        req.setPhone("0911222444");
        req.setGuideCode("HDV-QT-005");
        TourGuideResponse res = service.quickAdd(req, ACTOR_ACCOUNT_ID);

        assertThat(res.guideCode()).isEqualTo("HDV-QT-005");
        verify(tourGuideProfileRepository, never()).nextGuideCodeSeq();
    }

    @Test
    void quickAdd_withGuideCodeAlreadyTaken_throwsConflictAndNeverCreatesAccount() {
        when(accountRepository.existsByPhoneNumber("0911222555")).thenReturn(false);
        when(tourGuideProfileRepository.findByGuideCode("HDV-QT-005"))
                .thenReturn(Optional.of(makeProfile(makeTourGuideAccount(), TourGuideStatus.ACTIVE)));

        QuickAddTourGuideRequest req = new QuickAddTourGuideRequest();
        req.setFullName("Đỗ Văn Kiên");
        req.setPhone("0911222555");
        req.setGuideCode("HDV-QT-005");

        AppException ex = assertThrows(AppException.class, () -> service.quickAdd(req, ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("TGD_GUIDE_CODE_ALREADY_EXISTS");
        assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
        verify(accountRepository, never()).save(any());
        verify(tourGuideProfileRepository, never()).save(any());
    }

    @Test
    void quickAdd_whenPhoneAlreadyRegistered_throwsConflictAndNeverSaves() {
        when(accountRepository.existsByPhoneNumber("0911222333")).thenReturn(true);

        QuickAddTourGuideRequest req = new QuickAddTourGuideRequest();
        req.setFullName("Nguyễn Văn Hùng");
        req.setPhone("0911222333");

        AppException ex = assertThrows(AppException.class, () -> service.quickAdd(req, ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("TGD_PHONE_ALREADY_EXISTS");
        assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
        verify(accountRepository, never()).save(any());
        verify(tourGuideProfileRepository, never()).save(any());
    }

    // TGD-TC-002 — Oracle: ADR-RESOURCE-01 §AI Constraint 4 (registry không tự gán role) → 422
    @Test
    void register_whenAccountNotTourGuide_shouldThrowAndNeverSave() {
        Account account = makeTourGuideAccount();
        when(accountRepository.findById(account.getId())).thenReturn(Optional.of(account));
        when(accountRoleAssignmentRepository.existsByAccount_IdAndRole_Code(account.getId(), ROLE_TOUR_GUIDE))
                .thenReturn(false);

        AppException ex = assertThrows(AppException.class,
                () -> service.register(registerRequest(account.getId(), null), ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("TGD_ACCOUNT_NOT_TOUR_GUIDE");
        assertThat(ex.getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        verify(tourGuideProfileRepository, never()).save(any());
    }

    // TGD-TC-003 — Oracle: EDS-001 §6.3 (account_id UNIQUE) → 409
    @Test
    void register_whenProfileAlreadyExists_shouldThrowConflict() {
        Account account = makeTourGuideAccount();
        when(accountRepository.findById(account.getId())).thenReturn(Optional.of(account));
        when(accountRoleAssignmentRepository.existsByAccount_IdAndRole_Code(account.getId(), ROLE_TOUR_GUIDE))
                .thenReturn(true);
        when(tourGuideProfileRepository.findByAccount_Id(account.getId()))
                .thenReturn(Optional.of(makeProfile(account, TourGuideStatus.ACTIVE)));

        AppException ex = assertThrows(AppException.class,
                () -> service.register(registerRequest(account.getId(), null), ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("TGD_PROFILE_ALREADY_EXISTS");
        assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
        verify(tourGuideProfileRepository, never()).save(any());
    }

    @Test
    void register_whenAccountNotFound_shouldThrowNotFound() {
        UUID missing = UUID.randomUUID();
        when(accountRepository.findById(missing)).thenReturn(Optional.empty());

        AppException ex = assertThrows(AppException.class,
                () -> service.register(registerRequest(missing, null), ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("TGD_ACCOUNT_NOT_FOUND");
        assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
        verify(tourGuideProfileRepository, never()).save(any());
    }

    // TGD-TC-004 — Oracle: ADR-RESOURCE-01 §Decision 4 (2-state) + event payload
    @Test
    void deactivate_whenActive_shouldSetInactiveAndPublishEvent() {
        Account account = makeTourGuideAccount();
        TourGuideProfile active = makeProfile(account, TourGuideStatus.ACTIVE);
        when(tourGuideProfileRepository.findById(active.getId())).thenReturn(Optional.of(active));
        when(tourGuideProfileRepository.save(any(TourGuideProfile.class))).thenAnswer(inv -> inv.getArgument(0));

        TourGuideResponse res = service.deactivate(active.getId(), ACTOR_ACCOUNT_ID);

        assertThat(res.status()).isEqualTo(TourGuideStatus.INACTIVE);
        ArgumentCaptor<TourGuideEvents.StatusChanged> captor =
                ArgumentCaptor.forClass(TourGuideEvents.StatusChanged.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertThat(captor.getValue().fromStatus()).isEqualTo("ACTIVE");
        assertThat(captor.getValue().toStatus()).isEqualTo("INACTIVE");
    }

    // TGD-TC-004 (companion) — redundant transition → 409, không save
    @Test
    void deactivate_whenAlreadyInactive_shouldThrowConflict() {
        Account account = makeTourGuideAccount();
        TourGuideProfile inactive = makeProfile(account, TourGuideStatus.INACTIVE);
        when(tourGuideProfileRepository.findById(inactive.getId())).thenReturn(Optional.of(inactive));

        AppException ex = assertThrows(AppException.class,
                () -> service.deactivate(inactive.getId(), ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("TGD_ALREADY_INACTIVE");
        verify(tourGuideProfileRepository, never()).save(any());
    }

    @Test
    void activate_whenAlreadyActive_shouldThrowConflict() {
        Account account = makeTourGuideAccount();
        TourGuideProfile active = makeProfile(account, TourGuideStatus.ACTIVE);
        when(tourGuideProfileRepository.findById(active.getId())).thenReturn(Optional.of(active));

        AppException ex = assertThrows(AppException.class,
                () -> service.activate(active.getId(), ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("TGD_ALREADY_ACTIVE");
        verify(tourGuideProfileRepository, never()).save(any());
    }

    // TGD-TC-005 — Oracle: EDS-001 §8.2 (chỉ đổi licenseUrl, guideCode/account bất biến)
    @Test
    void update_shouldChangeOnlyLicenseUrl() {
        Account account = makeTourGuideAccount();
        TourGuideProfile profile = makeProfile(account, TourGuideStatus.ACTIVE);
        profile.setLicenseUrl("old");
        when(tourGuideProfileRepository.findById(profile.getId())).thenReturn(Optional.of(profile));
        when(tourGuideProfileRepository.save(any(TourGuideProfile.class))).thenAnswer(inv -> inv.getArgument(0));

        UpdateTourGuideRequest req = new UpdateTourGuideRequest();
        req.setLicenseUrl("https://new/license.pdf");
        TourGuideResponse res = service.update(profile.getId(), req, ACTOR_ACCOUNT_ID);

        assertThat(res.licenseUrl()).isEqualTo("https://new/license.pdf");
        assertThat(res.guideCode()).isEqualTo("TG-0007");
        assertThat(res.accountId()).isEqualTo(account.getId());
    }

    // guideCode editable (2026-07-24) — operator ghi đè mã hệ thống bằng số thẻ HDV thật khi đã biết
    @Test
    void update_withNewGuideCode_savesIt() {
        Account account = makeTourGuideAccount();
        TourGuideProfile profile = makeProfile(account, TourGuideStatus.ACTIVE);
        when(tourGuideProfileRepository.findById(profile.getId())).thenReturn(Optional.of(profile));
        when(tourGuideProfileRepository.findByGuideCode("HDV-QT-001234")).thenReturn(Optional.empty());
        when(tourGuideProfileRepository.save(any(TourGuideProfile.class))).thenAnswer(inv -> inv.getArgument(0));

        UpdateTourGuideRequest req = new UpdateTourGuideRequest();
        req.setGuideCode("HDV-QT-001234");
        TourGuideResponse res = service.update(profile.getId(), req, ACTOR_ACCOUNT_ID);

        assertThat(res.guideCode()).isEqualTo("HDV-QT-001234");
    }

    @Test
    void update_withGuideCodeTakenByAnotherProfile_throwsConflictAndNeverSaves() {
        Account account = makeTourGuideAccount();
        TourGuideProfile profile = makeProfile(account, TourGuideStatus.ACTIVE);
        TourGuideProfile other = makeProfile(makeTourGuideAccount(), TourGuideStatus.ACTIVE);
        other.setGuideCode("HDV-QT-001234");
        when(tourGuideProfileRepository.findById(profile.getId())).thenReturn(Optional.of(profile));
        when(tourGuideProfileRepository.findByGuideCode("HDV-QT-001234")).thenReturn(Optional.of(other));

        UpdateTourGuideRequest req = new UpdateTourGuideRequest();
        req.setGuideCode("HDV-QT-001234");

        AppException ex = assertThrows(AppException.class,
                () -> service.update(profile.getId(), req, ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("TGD_GUIDE_CODE_ALREADY_EXISTS");
        assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
        verify(tourGuideProfileRepository, never()).save(any());
    }

    @Test
    void update_withBlankGuideCode_keepsExisting() {
        Account account = makeTourGuideAccount();
        TourGuideProfile profile = makeProfile(account, TourGuideStatus.ACTIVE);
        when(tourGuideProfileRepository.findById(profile.getId())).thenReturn(Optional.of(profile));
        when(tourGuideProfileRepository.save(any(TourGuideProfile.class))).thenAnswer(inv -> inv.getArgument(0));

        UpdateTourGuideRequest req = new UpdateTourGuideRequest();
        TourGuideResponse res = service.update(profile.getId(), req, ACTOR_ACCOUNT_ID);

        assertThat(res.guideCode()).isEqualTo("TG-0007");
        verify(tourGuideProfileRepository, never()).findByGuideCode(any());
    }

    // TGD-TC-006 — Oracle: EDS-001 §6.2 (nguồn cho màn đăng ký; query đẩy xuống repository)
    @Test
    void findUnregisteredAccounts_shouldMapAccountsFromRepositoryQuery() {
        Account a = makeTourGuideAccount();
        when(tourGuideProfileRepository.findUnregisteredTourGuideAccounts()).thenReturn(List.of(a));

        List<UnregisteredAccountResponse> res = service.findUnregisteredAccounts();

        assertThat(res).hasSize(1);
        assertThat(res.get(0).accountId()).isEqualTo(a.getId());
        assertThat(res.get(0).email()).isEqualTo("guide.b@ventourkids.vn");
        verify(tourGuideProfileRepository).findUnregisteredTourGuideAccounts();
    }

    // TGD-TC-007 — status+keyword (trim) đẩy xuống search()
    @Test
    void findAll_shouldPassTrimmedKeywordAndStatusToRepository() {
        when(tourGuideProfileRepository.search(any(), any())).thenReturn(List.of());

        service.findAll(TourGuideStatus.ACTIVE, "  an  ");

        ArgumentCaptor<TourGuideStatus> status = ArgumentCaptor.forClass(TourGuideStatus.class);
        ArgumentCaptor<String> keyword = ArgumentCaptor.forClass(String.class);
        verify(tourGuideProfileRepository).search(status.capture(), keyword.capture());
        assertThat(status.getValue()).isEqualTo(TourGuideStatus.ACTIVE);
        assertThat(keyword.getValue()).isEqualTo("%an%");
    }

    @Test
    void findAll_blankKeyword_shouldPassNull() {
        when(tourGuideProfileRepository.search(any(), any())).thenReturn(List.of());

        service.findAll(null, "   ");

        ArgumentCaptor<String> keyword = ArgumentCaptor.forClass(String.class);
        verify(tourGuideProfileRepository).search(any(), keyword.capture());
        assertThat(keyword.getValue()).isNull();
    }
}
