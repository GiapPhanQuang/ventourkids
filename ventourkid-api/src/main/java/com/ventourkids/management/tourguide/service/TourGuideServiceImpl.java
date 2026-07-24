package com.ventourkids.management.tourguide.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.entity.AccountRoleAssignment;
import com.ventourkids.features.identity.entity.AccountRoleId;
import com.ventourkids.features.identity.entity.AccountStatus;
import com.ventourkids.features.identity.entity.AuthProvider;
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
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class TourGuideServiceImpl implements TourGuideService {

    private static final String ROLE_TOUR_GUIDE = "TOUR_GUIDE";

    private final TourGuideProfileRepository tourGuideProfileRepository;
    private final AccountRepository accountRepository;
    private final AccountRoleAssignmentRepository accountRoleAssignmentRepository;
    private final RoleRepository roleRepository;
    private final ApplicationEventPublisher eventPublisher;

    public TourGuideServiceImpl(TourGuideProfileRepository tourGuideProfileRepository,
            AccountRepository accountRepository,
            AccountRoleAssignmentRepository accountRoleAssignmentRepository,
            RoleRepository roleRepository,
            ApplicationEventPublisher eventPublisher) {
        this.tourGuideProfileRepository = tourGuideProfileRepository;
        this.accountRepository = accountRepository;
        this.accountRoleAssignmentRepository = accountRoleAssignmentRepository;
        this.roleRepository = roleRepository;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional
    public TourGuideResponse quickAdd(QuickAddTourGuideRequest req, UUID actorAccountId) {
        String phone = req.getPhone().trim();
        if (accountRepository.existsByPhoneNumber(phone)) {
            throw new AppException("TGD_PHONE_ALREADY_EXISTS",
                    "Phone number already registered — assign the existing guide instead of adding a new one",
                    HttpStatus.CONFLICT);
        }
        String requestedGuideCode = StringUtils.hasText(req.getGuideCode()) ? req.getGuideCode().trim() : null;
        if (requestedGuideCode != null && tourGuideProfileRepository.findByGuideCode(requestedGuideCode).isPresent()) {
            throw new AppException("TGD_GUIDE_CODE_ALREADY_EXISTS",
                    "Guide code already used by another tour guide", HttpStatus.CONFLICT);
        }
        Role role = roleRepository.findByCode(ROLE_TOUR_GUIDE)
                .orElseThrow(() -> new AppException("IAM_ROLE_INVALID", "TOUR_GUIDE role not found",
                        HttpStatus.INTERNAL_SERVER_ERROR));

        Account account = new Account();
        account.setId(UUID.randomUUID());
        account.setPhoneNumber(phone);
        account.setFullName(req.getFullName().trim());
        account.setAuthProvider(AuthProvider.LOCAL);
        account.setStatus(AccountStatus.ACTIVE);
        // passwordHash/email/termsAcceptedAt để trống có chủ đích — HDV tự hoàn thiện tài khoản
        // (đặt mật khẩu, xác nhận điều khoản) qua lời mời gửi sau, chưa làm ở bước này.
        Account savedAccount = accountRepository.save(account);

        AccountRoleAssignment assignment = new AccountRoleAssignment();
        assignment.setAccount(savedAccount);
        assignment.setRole(role);
        assignment.setId(new AccountRoleId(savedAccount.getId(), role.getId()));
        accountRoleAssignmentRepository.save(assignment);

        TourGuideProfile profile = new TourGuideProfile();
        profile.setAccount(savedAccount);
        profile.setGuideCode(requestedGuideCode != null
                ? requestedGuideCode
                : String.format("TG-%04d", tourGuideProfileRepository.nextGuideCodeSeq()));
        profile.setStatus(TourGuideStatus.ACTIVE);
        if (req.getAttrs() != null) {
            profile.setAttrs(req.getAttrs());
        }
        TourGuideProfile savedProfile = tourGuideProfileRepository.save(profile);

        eventPublisher.publishEvent(new TourGuideEvents.Registered(
                savedProfile.getId(), savedAccount.getId(), savedProfile.getGuideCode(), actorAccountId,
                Instant.now()));
        return toResponse(savedProfile);
    }

    @Override
    @Transactional
    public TourGuideResponse register(RegisterTourGuideRequest req, UUID actorAccountId) {
        Account account = accountRepository.findById(req.getAccountId())
                .orElseThrow(() -> new AppException("TGD_ACCOUNT_NOT_FOUND",
                        "Account not found", HttpStatus.NOT_FOUND));
        if (!accountRoleAssignmentRepository.existsByAccount_IdAndRole_Code(account.getId(), ROLE_TOUR_GUIDE)) {
            throw new AppException("TGD_ACCOUNT_NOT_TOUR_GUIDE",
                    "Account does not have the TOUR_GUIDE role", HttpStatus.UNPROCESSABLE_ENTITY);
        }
        tourGuideProfileRepository.findByAccount_Id(account.getId()).ifPresent(p -> {
            throw new AppException("TGD_PROFILE_ALREADY_EXISTS",
                    "Tour guide profile already exists for this account", HttpStatus.CONFLICT);
        });

        TourGuideProfile profile = new TourGuideProfile();
        profile.setAccount(account);
        profile.setGuideCode(String.format("TG-%04d", tourGuideProfileRepository.nextGuideCodeSeq()));
        profile.setLicenseUrl(StringUtils.hasText(req.getLicenseUrl()) ? req.getLicenseUrl().trim() : null);
        profile.setStatus(TourGuideStatus.ACTIVE);
        TourGuideProfile saved = tourGuideProfileRepository.save(profile);

        eventPublisher.publishEvent(new TourGuideEvents.Registered(
                saved.getId(), account.getId(), saved.getGuideCode(), actorAccountId, Instant.now()));
        return toResponse(saved);
    }

    @Override
    @Transactional
    public TourGuideResponse update(UUID id, UpdateTourGuideRequest req, UUID actorAccountId) {
        TourGuideProfile profile = getOrThrow(id);
        profile.setLicenseUrl(StringUtils.hasText(req.getLicenseUrl()) ? req.getLicenseUrl().trim() : null);
        if (req.getAttrs() != null) {
            profile.setAttrs(req.getAttrs());
        }
        if (StringUtils.hasText(req.getGuideCode())) {
            String newCode = req.getGuideCode().trim();
            if (!newCode.equals(profile.getGuideCode())) {
                tourGuideProfileRepository.findByGuideCode(newCode).ifPresent(existing -> {
                    throw new AppException("TGD_GUIDE_CODE_ALREADY_EXISTS",
                            "Guide code already used by another tour guide", HttpStatus.CONFLICT);
                });
                profile.setGuideCode(newCode);
            }
        }
        return toResponse(tourGuideProfileRepository.save(profile));
    }

    @Override
    @Transactional(readOnly = true)
    public TourGuideResponse findById(UUID id) {
        return toResponse(getOrThrow(id));
    }

    @Override
    @Transactional(readOnly = true)
    public List<TourGuideResponse> findAll(TourGuideStatus statusFilter, String keyword) {
        // Pattern "%...%" viết thường đã dựng sẵn ở Java — xem TourGuideProfileRepository.search.
        String kw = StringUtils.hasText(keyword) ? "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%" : null;
        return tourGuideProfileRepository.search(statusFilter, kw).stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<UnregisteredAccountResponse> findUnregisteredAccounts() {
        return tourGuideProfileRepository.findUnregisteredTourGuideAccounts().stream()
                .map(a -> new UnregisteredAccountResponse(a.getId(), a.getFullName(), a.getEmail(), a.getPhoneNumber()))
                .toList();
    }

    @Override
    @Transactional
    public TourGuideResponse activate(UUID id, UUID actorAccountId) {
        return changeStatus(id, TourGuideStatus.ACTIVE, actorAccountId, "TGD_ALREADY_ACTIVE",
                "Tour guide is already active");
    }

    @Override
    @Transactional
    public TourGuideResponse deactivate(UUID id, UUID actorAccountId) {
        return changeStatus(id, TourGuideStatus.INACTIVE, actorAccountId, "TGD_ALREADY_INACTIVE",
                "Tour guide is already inactive");
    }

    private TourGuideResponse changeStatus(UUID id, TourGuideStatus target, UUID actorAccountId,
            String redundantCode, String redundantMsg) {
        TourGuideProfile profile = getOrThrow(id);
        if (profile.getStatus() == target) {
            throw new AppException(redundantCode, redundantMsg, HttpStatus.CONFLICT);
        }
        String from = profile.getStatus().name();
        profile.setStatus(target);
        TourGuideProfile saved = tourGuideProfileRepository.save(profile);
        eventPublisher.publishEvent(new TourGuideEvents.StatusChanged(
                saved.getId(), from, target.name(), actorAccountId, Instant.now()));
        return toResponse(saved);
    }

    private TourGuideProfile getOrThrow(UUID id) {
        return tourGuideProfileRepository.findById(id)
                .orElseThrow(() -> new AppException("TGD_GUIDE_NOT_FOUND",
                        "Tour guide not found", HttpStatus.NOT_FOUND));
    }

    private TourGuideResponse toResponse(TourGuideProfile p) {
        Account a = p.getAccount();
        return new TourGuideResponse(
                p.getId(), p.getGuideCode(), p.getStatus(), p.getLicenseUrl(), p.getAttrs(),
                a.getId(), a.getFullName(), a.getEmail(), a.getPhoneNumber(),
                p.getCreatedAt(), p.getUpdatedAt());
    }
}
